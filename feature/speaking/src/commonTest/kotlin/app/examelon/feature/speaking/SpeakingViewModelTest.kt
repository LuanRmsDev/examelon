package app.examelon.feature.speaking

import app.examelon.core.ApiException
import app.examelon.core.audio.pcm16ToWav
import app.examelon.domain.speaking.SpeakingBackend
import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask
import app.examelon.shared.api.SpeechStats
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SpeakingViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val read = SpeakingPrompt("read-1", SpeakingTask.READ_ALOUD, "Library", "The library opens at nine.", "B1", emptyList(), 0, 20)
    private val topic = SpeakingPrompt("topic-1", SpeakingTask.SPEAK_TOPIC, "Free time", "Describe your free time.", "B1", emptyList(), 5, 10)

    private class FakeBackend(val prompts: Map<SpeakingTask, List<SpeakingPrompt>>) : SpeakingBackend {
        var promptsFail = false
        var attemptFail: String? = null
        val sent = mutableListOf<String>()
        val requests = mutableListOf<Triple<Long?, Int, Int>>()
        override suspend fun prompts(task: SpeakingTask, seed: Long?, offset: Int, limit: Int): SpeakingPromptList {
            requests += Triple(seed, offset, limit)
            if (promptsFail) throw ApiException("offline")
            val all = prompts[task].orEmpty()
            return SpeakingPromptList(all.drop(offset).take(limit), all.size, seed ?: 7, (offset + limit).takeIf { it < all.size })
        }
        override suspend fun attempt(promptId: String, wav: ByteArray): SpeakingFeedback {
            attemptFail?.let { throw ApiException(it) }
            sent += promptId
            val task = prompts.values.flatten().first { it.id == promptId }.task
            return SpeakingFeedback("a-${sent.size}", promptId, task, "hello", 70, "C1", emptyList(), SpeechStats(4000, 0, 0), 1, 10)
        }
        override suspend fun history(): List<SpeakingAttemptSummary> = emptyList()
        override suspend fun deleteAttempt(id: String) {}
    }

    private fun sound() = pcm16ToWav(ByteArray(3200) { if (it % 2 == 1) 0x20 else 0 })
    private fun silence() = pcm16ToWav(ByteArray(3200))

    private fun TestScope.vm(backend: FakeBackend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read), SpeakingTask.SPEAK_TOPIC to listOf(topic))), batch: Int = 10) =
        SpeakingViewModel(backend, batchSize = batch).also { it.onIntent(SpeakingIntent.Open); runCurrent() }

    /** Plays the part of the screen: collects the effects and answers the recorder like real hardware would. */
    private fun TestScope.screen(vm: SpeakingViewModel, micAllowed: Boolean = true, recording: ByteArray? = sound()): MutableList<SpeakingEffect> {
        val seen = mutableListOf<SpeakingEffect>()
        backgroundScope.launch(dispatcher) {
            vm.effects.collect {
                seen += it
                when (it) {
                    SpeakingEffect.StartRecorder -> vm.onIntent(SpeakingIntent.RecorderStarted(micAllowed))
                    SpeakingEffect.StopRecorder -> vm.onIntent(SpeakingIntent.RecorderStopped(recording))
                    else -> {}
                }
            }
        }
        return seen
    }

    @Test fun startsOnTheTaskChoice() = runTest(dispatcher) {
        assertEquals(SpeakingStep.CHOOSE, vm().state.value.step)
    }

    @Test fun choosingATaskLoadsItsFirstPrompt() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        assertEquals(SpeakingStep.READY, vm.state.value.step)
        assertEquals(read, vm.state.value.prompt)
        assertEquals(1, vm.state.value.number)
        assertEquals(1, vm.state.value.total)
    }

    @Test fun aTaskWithoutPromptsSaysSo() = runTest(dispatcher) {
        val vm = vm(FakeBackend(emptyMap()))
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        assertEquals(SpeakingStep.NO_PROMPTS, vm.state.value.step)
    }

    @Test fun aFailedLoadIsStateAndCanBeRetried() = runTest(dispatcher) {
        val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read))).also { it.promptsFail = true }
        val vm = vm(backend)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        assertEquals(SpeakingStep.LOAD_FAILED, vm.state.value.step)
        assertEquals("offline", vm.state.value.message)
        backend.promptsFail = false
        vm.onIntent(SpeakingIntent.Reload); runCurrent()
        assertEquals(SpeakingStep.READY, vm.state.value.step)
        assertNull(vm.state.value.message)
    }

    @Test fun readAloudRecordsScoresAndShowsTheFeedback() = runTest(dispatcher) {
        val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read)))
        val vm = vm(backend); val effects = screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        assertEquals(SpeakingStep.RECORDING, vm.state.value.step)
        advanceTimeBy(1_000); runCurrent()
        assertTrue(vm.state.value.elapsedMs >= 900)
        vm.onIntent(SpeakingIntent.StopRecording); runCurrent()
        assertEquals(SpeakingStep.RESULT, vm.state.value.step)
        assertEquals(listOf("read-1"), backend.sent)
        assertNotNull(vm.state.value.feedback)
        assertEquals(listOf<SpeakingEffect>(SpeakingEffect.StartRecorder, SpeakingEffect.StopRecorder), effects)
    }

    @Test fun aTopicPreparesFirstAndThenRecordsByItself() = runTest(dispatcher) {
        val vm = vm(); val effects = screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.SPEAK_TOPIC)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        assertEquals(SpeakingStep.PREPARING, vm.state.value.step)
        assertEquals(5_000, vm.state.value.prepRemainingMs)
        advanceTimeBy(2_000); runCurrent()
        assertTrue(vm.state.value.prepRemainingMs in 2_900..3_100)
        assertTrue(effects.isEmpty(), "the microphone stays off while preparing")
        advanceTimeBy(3_200); runCurrent()
        assertEquals(SpeakingStep.RECORDING, vm.state.value.step)
        assertEquals(listOf<SpeakingEffect>(SpeakingEffect.StartRecorder), effects)
    }

    private fun prompt(id: String, task: SpeakingTask, prep: Int) = SpeakingPrompt(id, task, "T", "Some text to say.", "B1", emptyList(), prep, 10)

    @Test fun everyTaskThatNeedsPreparationPreparesAndTheQuickOnesRecordAtOnce() = runTest(dispatcher) {
        val preparing = listOf(SpeakingTask.SPEAK_TOPIC, SpeakingTask.INTERVIEW, SpeakingTask.CUE_CARD, SpeakingTask.SITUATION, SpeakingTask.RETELL)
        val direct = listOf(SpeakingTask.READ_ALOUD, SpeakingTask.SHORT_ANSWER, SpeakingTask.OPPOSITE, SpeakingTask.SENTENCE_BUILD)
        for (task in preparing + direct) {
            val backend = FakeBackend(mapOf(task to listOf(prompt("p-${task.wire}", task, prep = 6))))
            val vm = vm(backend); screen(vm)
            vm.onIntent(SpeakingIntent.ChooseTask(task)); runCurrent()
            vm.onIntent(SpeakingIntent.Begin); runCurrent()
            val expected = if (task in preparing) SpeakingStep.PREPARING else SpeakingStep.RECORDING
            assertEquals(expected, vm.state.value.step, "for $task")
        }
    }

    @Test fun theAnswerKeyOfAQuickTaskArrivesWithTheFeedback() = runTest(dispatcher) {
        val drill = prompt("op-1", SpeakingTask.OPPOSITE, prep = 0)
        val backend = object : SpeakingBackend by FakeBackend(mapOf(SpeakingTask.OPPOSITE to listOf(drill))) {
            override suspend fun attempt(promptId: String, wav: ByteArray) =
                SpeakingFeedback("a-1", promptId, SpeakingTask.OPPOSITE, "hot", 0, "B1", emptyList(), SpeechStats(2000, 0, 0), 1, 30, correct = false, answerKey = listOf("cold"))
        }
        val vm = SpeakingViewModel(backend).also { it.onIntent(SpeakingIntent.Open); runCurrent() }; screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.OPPOSITE)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.StopRecording); runCurrent()
        assertEquals(SpeakingStep.RESULT, vm.state.value.step)
        assertEquals(false, vm.state.value.feedback?.correct)
        assertEquals(listOf("cold"), vm.state.value.feedback?.answerKey)
        assertTrue(SpeakingTask.OPPOSITE.isDrill)
        assertTrue(SpeakingTask.RETELL.hidesTextWhileAnswering)
    }

    @Test fun aSentenceBuildShowsItsPartsInTheWrittenOrder() {
        val p = SpeakingPrompt("sb", SpeakingTask.SENTENCE_BUILD, "T", "to work / every day / she goes / by bus", "B1", emptyList(), 0, 20)
        assertEquals(listOf("to work", "every day", "she goes", "by bus"), p.parts())
    }

    @Test fun everyTaskHasATitleAndExams() {
        SpeakingTask.entries.forEach {
            assertTrue(it.info().title.isNotBlank() && it.info().exams.isNotEmpty(), "for $it")
        }
        assertEquals(SpeakingTask.entries.toSet(), taskGroups.flatMap { it.second }.toSet(), "every task is offered on the choose screen")
    }

    @Test fun preparationCanBeSkipped() = runTest(dispatcher) {
        val vm = vm(); screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.SPEAK_TOPIC)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.SkipPreparation); runCurrent()
        assertEquals(SpeakingStep.RECORDING, vm.state.value.step)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(SpeakingStep.RESULT, vm.state.value.step, "recording stops by itself at the time limit")
    }

    @Test fun aDeniedMicrophoneIsExplainedAndNothingIsSent() = runTest(dispatcher) {
        val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read)))
        val vm = vm(backend); screen(vm, micAllowed = false)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        assertEquals(SpeakingStep.READY, vm.state.value.step)
        assertTrue(vm.state.value.message!!.contains("microphone"))
        assertTrue(backend.sent.isEmpty())
    }

    @Test fun aSilentOrEmptyRecordingIsNotSent() = runTest(dispatcher) {
        for (recording in listOf(silence(), null)) {
            val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read)))
            val vm = vm(backend); screen(vm, recording = recording)
            vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
            vm.onIntent(SpeakingIntent.Begin); runCurrent()
            vm.onIntent(SpeakingIntent.StopRecording); runCurrent()
            assertEquals(SpeakingStep.READY, vm.state.value.step)
            assertNotNull(vm.state.value.message)
            assertTrue(backend.sent.isEmpty())
        }
    }

    @Test fun aServerRefusalComesBackAsAMessage() = runTest(dispatcher) {
        val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read))).also { it.attemptFail = "We could not hear enough speech" }
        val vm = vm(backend); screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.StopRecording); runCurrent()
        assertEquals(SpeakingStep.READY, vm.state.value.step)
        assertEquals("We could not hear enough speech", vm.state.value.message)
        assertNull(vm.state.value.feedback)
    }

    @Test fun tryAgainAndNextReturnToAFreshPrompt() = runTest(dispatcher) {
        val second = read.copy(id = "read-2")
        val vm = vm(FakeBackend(mapOf(SpeakingTask.READ_ALOUD to listOf(read, second)))); screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.StopRecording); runCurrent()
        vm.onIntent(SpeakingIntent.TryAgain)
        assertEquals(SpeakingStep.READY, vm.state.value.step)
        assertEquals("read-1", vm.state.value.prompt?.id)
        assertNull(vm.state.value.feedback)
        vm.onIntent(SpeakingIntent.Next)
        assertEquals("read-2", vm.state.value.prompt?.id)
        assertEquals(2, vm.state.value.number)
        vm.onIntent(SpeakingIntent.Next); runCurrent()
        assertEquals("read-1", vm.state.value.prompt?.id, "after the last prompt a new order starts")
        assertEquals(1, vm.state.value.number)
    }

    @Test fun morePromptsAreFetchedAsTheLearnerGoesAndInTheSameOrder() = runTest(dispatcher) {
        val pool = (1..12).map { read.copy(id = "read-$it") }
        val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to pool))
        val vm = vm(backend, batch = 5)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        assertEquals(1, backend.requests.size, "only a small batch to start with")
        assertEquals(5, backend.requests.single().third)
        assertEquals(12, vm.state.value.total, "the total is what the database holds, not what was downloaded")
        val seen = mutableListOf(vm.state.value.prompt!!.id)
        repeat(11) { vm.onIntent(SpeakingIntent.Next); runCurrent(); seen += vm.state.value.prompt!!.id }
        assertEquals(pool.map { it.id }, seen, "every prompt once, across batches")
        assertEquals(listOf(0, 5, 10), backend.requests.map { it.second }, "three requests, never the whole pool at once")
        assertTrue(backend.requests.drop(1).all { it.first == 7L }, "later requests send the seed back")
    }

    @Test fun aFailedBatchDoesNotStopThePromptsAlreadyLoaded() = runTest(dispatcher) {
        val pool = (1..6).map { read.copy(id = "read-$it") }
        val backend = FakeBackend(mapOf(SpeakingTask.READ_ALOUD to pool))
        val vm = vm(backend, batch = 3)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        backend.promptsFail = true
        vm.onIntent(SpeakingIntent.Next); runCurrent()
        vm.onIntent(SpeakingIntent.Next); runCurrent()
        assertEquals("read-3", vm.state.value.prompt?.id, "still practising with what was already downloaded")
        assertEquals(SpeakingStep.READY, vm.state.value.step)
    }

    @Test fun reopeningWhileStillRecordingKeepsTheRecording() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.RecorderStarted(true)); runCurrent()
        vm.onIntent(SpeakingIntent.Open)
        assertEquals(SpeakingStep.RECORDING, vm.state.value.step, "a live timer means it is still recording")
    }

    @Test fun closingStartsOverAndReleasesTheMicrophone() = runTest(dispatcher) {
        val vm = vm(); val effects = screen(vm)
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.Close); runCurrent()
        assertTrue(vm.state.value.step != SpeakingStep.CHOOSE, "the screen sliding out keeps what it shows")
        vm.onIntent(SpeakingIntent.Open); runCurrent()
        assertEquals(SpeakingState(), vm.state.value)
        assertTrue(SpeakingEffect.CancelRecorder in effects)
    }

    @Test fun nothingHappensWhileAnswerIsBeingAnalyzed() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(SpeakingIntent.ChooseTask(SpeakingTask.READ_ALOUD)); runCurrent()
        vm.onIntent(SpeakingIntent.Begin); runCurrent()
        vm.onIntent(SpeakingIntent.RecorderStarted(true)); runCurrent()
        vm.onIntent(SpeakingIntent.StopRecording); runCurrent()
        assertEquals(SpeakingStep.SCORING, vm.state.value.step)
        vm.onIntent(SpeakingIntent.Next); vm.onIntent(SpeakingIntent.BackToTasks); vm.onIntent(SpeakingIntent.Begin)
        assertEquals(SpeakingStep.SCORING, vm.state.value.step)
    }
}
