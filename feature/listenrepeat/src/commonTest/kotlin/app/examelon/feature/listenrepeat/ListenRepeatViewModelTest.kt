package app.examelon.feature.listenrepeat

import app.examelon.core.ApiException
import app.examelon.core.audio.pcm16ToWav
import app.examelon.domain.listenrepeat.ListenRepeatBackend
import app.examelon.domain.listenrepeat.MAX_RECORDING_MS
import app.examelon.shared.api.AccentOption
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.api.LengthOption
import app.examelon.shared.api.Rating
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
class ListenRepeatViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val allClips = (1..5).map { ClipSummary("c$it", 2000, "https://cdn/c$it.mp3") }

    private class FakeBackend(val clips: List<ClipSummary>) : ListenRepeatBackend {
        var clipsFail = false
        var attemptFail = false
        val clipRequests = mutableListOf<Pair<Set<String>, Int>>()
        val attempts = mutableListOf<String>()
        override fun audioUrl(clip: ClipSummary) = clip.audioUrl ?: "https://api/${clip.id}"
        override suspend fun filterOptions() = FilterOptions(listOf(AccentOption("American", 3), AccentOption("British", 2)), listOf(LengthOption(ClipLength.SHORT, 5)))
        override suspend fun clips(accents: Set<String>, lengths: Set<ClipLength>, seed: Long?, offset: Int, limit: Int): ClipListResponse {
            clipRequests += accents to offset
            if (clipsFail) throw ApiException("offline")
            val page = clips.drop(offset).take(limit)
            return ClipListResponse(page, seed = 7, total = clips.size, nextOffset = (offset + limit).takeIf { it < clips.size })
        }
        override suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse {
            if (attemptFail) throw ApiException("scoring failed")
            attempts += clipId
            return AttemptResponse(clipId, "hello world", "hello world", 95, Rating.EXCELLENT, emptyList(), 0, "American")
        }
    }

    private fun sound() = pcm16ToWav(ByteArray(3200) { if (it % 2 == 1) 0x20 else 0 }) // loud enough not to count as silence
    private fun silence() = pcm16ToWav(ByteArray(3200))

    private fun TestScope.vm(backend: FakeBackend = FakeBackend(allClips.take(3)), accents: Set<String> = emptySet()) =
        ListenRepeatViewModel(backend, accents).also { it.onIntent(ListenRepeatIntent.Open); runCurrent() }

    /** Plays the part of the screen: collects the effects and answers the recorder the way real hardware would. */
    private fun TestScope.screen(vm: ListenRepeatViewModel, micAllowed: Boolean = true, recording: ByteArray? = sound()): MutableList<ListenRepeatEffect> {
        val seen = mutableListOf<ListenRepeatEffect>()
        backgroundScope.launch(dispatcher) {
            vm.effects.collect {
                seen += it
                when (it) {
                    ListenRepeatEffect.StartRecorder -> vm.onIntent(ListenRepeatIntent.RecorderStarted(micAllowed))
                    ListenRepeatEffect.StopRecorder -> vm.onIntent(ListenRepeatIntent.RecorderStopped(recording))
                    else -> {}
                }
            }
        }
        return seen
    }

    @Test
    fun openingLoadsTheFirstClipAndPrefetchesTheNext() = runTest(dispatcher) {
        val vm = vm()
        val seen = screen(vm); runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
        assertEquals(1, vm.state.value.number)
        assertEquals(3, vm.state.value.total)
        assertEquals(listOf("American", "British"), vm.state.value.options!!.accents.map { it.name })
        vm.onIntent(ListenRepeatIntent.Open); runCurrent() // a rotation
        assertEquals(Step.READY, vm.state.value.step)
        assertEquals(1, (vm.state.value.number))
    }

    @Test
    fun aLoadFailureCanBeRetried() = runTest(dispatcher) {
        val backend = FakeBackend(allClips).also { it.clipsFail = true }
        val vm = vm(backend)
        assertEquals(Step.LOAD_FAILED, vm.state.value.step)
        backend.clipsFail = false
        vm.onIntent(ListenRepeatIntent.Reload); runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
    }

    @Test
    fun aSavedAccentTheCatalogNoLongerHasIsDropped() = runTest(dispatcher) {
        val vm = vm(accents = setOf("British", "Klingon"))
        assertEquals(setOf("British"), vm.state.value.accents)
    }

    @Test
    fun changingAFilterReloadsWithIt() = runTest(dispatcher) {
        val backend = FakeBackend(allClips.take(3))
        val vm = vm(backend)
        vm.onIntent(ListenRepeatIntent.ToggleAccent("British")); runCurrent()
        assertEquals(setOf("British"), backend.clipRequests.last().first)
        vm.onIntent(ListenRepeatIntent.ClearFilters); runCurrent()
        assertTrue(backend.clipRequests.last().first.isEmpty())
    }

    @Test
    fun recordingStaysLockedUntilTheWholeClipHasPlayed() = runTest(dispatcher) {
        val vm = vm()
        val seen = screen(vm); runCurrent()
        assertTrue(!vm.state.value.hasListened)
        vm.onIntent(ListenRepeatIntent.TogglePlay(playing = false)); runCurrent()
        assertTrue(seen.any { it == ListenRepeatEffect.PlayAudio("https://cdn/c1.mp3", "c1") })
        vm.onIntent(ListenRepeatIntent.ClipFinished("someone-else")); runCurrent()
        assertTrue(!vm.state.value.hasListened, "another clip finishing does not count")
        vm.onIntent(ListenRepeatIntent.ClipFinished("c1")); runCurrent()
        assertTrue(vm.state.value.hasListened)
    }

    @Test
    fun aRecordingIsScoredAndShown() = runTest(dispatcher) {
        val backend = FakeBackend(allClips.take(3))
        val vm = vm(backend)
        screen(vm); runCurrent()
        vm.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        assertEquals(Step.RECORDING, vm.state.value.step)
        advanceTimeBy(550)
        assertEquals(500, vm.state.value.elapsedMs)
        vm.onIntent(ListenRepeatIntent.StopRecording); runCurrent()
        assertEquals(Step.RESULT, vm.state.value.step)
        assertEquals(95, vm.state.value.result!!.score)
        assertEquals(listOf("c1"), backend.attempts)
    }

    @Test
    fun theRecordingStopsByItselfAtTheLimit() = runTest(dispatcher) {
        val vm = vm()
        screen(vm); runCurrent()
        vm.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        advanceTimeBy(MAX_RECORDING_MS + 500L); runCurrent()
        assertEquals(Step.RESULT, vm.state.value.step)
    }

    @Test
    fun aDeniedMicrophoneSaysSoAndStaysReady() = runTest(dispatcher) {
        val vm = vm()
        screen(vm, micAllowed = false); runCurrent()
        vm.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
        assertTrue(vm.state.value.message!!.contains("microphone"))
    }

    @Test
    fun silenceAndEmptyRecordingsAreNotUploaded() = runTest(dispatcher) {
        val backend = FakeBackend(allClips.take(3))
        val vm = vm(backend)
        val quiet = screen(vm, recording = silence()); runCurrent()
        vm.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        vm.onIntent(ListenRepeatIntent.StopRecording); runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
        assertTrue(vm.state.value.message!!.contains("any sound"))
        assertTrue(backend.attempts.isEmpty())
        quiet.clear()
        val vm2 = vm(FakeBackend(allClips.take(3)))
        screen(vm2, recording = null); runCurrent()
        vm2.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        vm2.onIntent(ListenRepeatIntent.StopRecording); runCurrent()
        assertTrue(vm2.state.value.message!!.contains("didn't catch"))
    }

    @Test
    fun aScoringFailureReturnsToReadyWithTheMessage() = runTest(dispatcher) {
        val backend = FakeBackend(allClips.take(3)).also { it.attemptFail = true }
        val vm = vm(backend)
        screen(vm); runCurrent()
        vm.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        vm.onIntent(ListenRepeatIntent.StopRecording); runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
        assertEquals("scoring failed", vm.state.value.message)
    }

    @Test
    fun recordingInterruptedByARotationIsReportedNotLeftHanging() = runTest(dispatcher) {
        val vm = vm()
        screen(vm); runCurrent()
        vm.onIntent(ListenRepeatIntent.StartRecording); runCurrent()
        assertEquals(Step.RECORDING, vm.state.value.step)
        // The screen is recreated: its recorder is gone, and the new screen opens on the same ViewModel.
        vm.onIntent(ListenRepeatIntent.Open); runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
        assertTrue(vm.state.value.message!!.contains("interrupted"))
        assertEquals(0, vm.state.value.elapsedMs)
    }

    @Test
    fun nextMovesOnPlaysAndFetchesTheNextBatchWhenNeeded() = runTest(dispatcher) {
        val backend = FakeBackend(allClips) // 5 clips, batches of BATCH_SIZE (10) would hold all: force two batches
        val vm = vm(backend)
        val seen = screen(vm); runCurrent()
        repeat(2) { vm.onIntent(ListenRepeatIntent.Next); runCurrent() }
        assertEquals(3, vm.state.value.number)
        assertTrue(seen.any { it == ListenRepeatEffect.PlayAudio("https://cdn/c3.mp3", "c3") }, "the new clip plays at once")
        assertTrue(seen.any { it == ListenRepeatEffect.Prefetch("https://cdn/c4.mp3") })
    }

    @Test
    fun closingStartsTheSessionOverButKeepsTheChosenFilters() = runTest(dispatcher) {
        val backend = FakeBackend(allClips.take(3))
        val vm = vm(backend)
        vm.onIntent(ListenRepeatIntent.ToggleAccent("British")); runCurrent()
        vm.onIntent(ListenRepeatIntent.Close)
        assertEquals(Step.READY, vm.state.value.step, "the screen sliding out keeps what it shows: no spinner flash")
        vm.onIntent(ListenRepeatIntent.Open)
        assertEquals(Step.LOADING, vm.state.value.step)
        assertEquals(setOf("British"), vm.state.value.accents)
        assertNull(vm.state.value.result)
        runCurrent()
        assertEquals(Step.READY, vm.state.value.step)
    }
}
