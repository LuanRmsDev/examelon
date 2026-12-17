package app.examelon.feature.mocktest

import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.MockExam
import app.examelon.shared.api.MockResult
import app.examelon.shared.api.MockSectionInfo
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSession
import app.examelon.shared.api.MockSpeakingItem
import app.examelon.shared.exercise.ExerciseAnswers

/**
 * Where a mock test is. The test is a list of sections; each one has an introduction, its own clock, and its questions.
 * [LIMIT_REACHED] is the free plan's test for the day: not a failure, so there is nothing to retry.
 */
enum class MockStep {
    LOADING, LOAD_FAILED, INTRO, STARTING, START_FAILED, LIMIT_REACHED,
    SECTION_INTRO, OPENING, OPEN_FAILED, PLAYING, SUBMITTING, SUBMIT_FAILED, FINISHING, FINISH_FAILED, RESULT,
}

/** One question of the section on screen, whatever its kind. */
sealed interface MockQuestion {
    val key: String
}

/** A question from a block of the stage. [task] is the exam's name for the block ("Read in Daily Life"). */
data class ItemQuestion(val part: Int, val task: String, val item: ExerciseItem) : MockQuestion {
    override val key: String get() = answerKey(part, item.id)
}

/** A speaking question: repeat a sentence, or answer an interview question. The answer is a recording, sent as soon as it is made. */
data class SpeakQuestion(val item: MockSpeakingItem) : MockQuestion {
    override val key: String get() = "speaking/${item.index}"
}

enum class SpeakStatus { SENDING, SENT, FAILED }

/** Item ids repeat from one set to the next, so an answer is kept under the block's index and the item's id. */
fun answerKey(part: Int, itemId: String) = "$part/$itemId"

data class MockState(
    val step: MockStep = MockStep.LOADING,
    val exam: MockExam? = null,
    val session: MockSession? = null,
    /** The section being taken (or about to be). */
    val section: Int = 0,
    /** The stage of the section on screen: its questions and how long is left. */
    val stage: MockSectionStart? = null,
    /** The question on screen, counted inside the stage. */
    val position: Int = 0,
    val answers: Map<String, List<String>> = emptyMap(),
    val speak: Map<Int, SpeakStatus> = emptyMap(),
    val speakMessage: String? = null,
    /** How many times each recording has been started, by its address. The exam's rule (once, or twice for Cambridge) is [MockSectionInfo.audioPlays]. */
    val plays: Map<String, Int> = emptyMap(),
    /** When the section ends, in the ViewModel's clock (epoch milliseconds). 0 when no section is open. */
    val deadlineMs: Long = 0,
    val result: MockResult? = null,
    val message: String? = null,
) {
    val info: MockSectionInfo? get() = (session?.sections ?: exam?.sections)?.getOrNull(section)
    val sections: List<MockSectionInfo> get() = session?.sections ?: exam?.sections.orEmpty()
    val isLastSection: Boolean get() = section >= sections.lastIndex

    /** Plays a recording still has: the section's rule minus the plays used (a section without a rule allows one). */
    fun playsLeft(url: String): Int = ((info?.audioPlays ?: 1) - (plays[url] ?: 0)).coerceAtLeast(0)

    val questions: List<MockQuestion> = stage?.let { s ->
        s.parts.flatMapIndexed { i, p -> p.set.items.map { ItemQuestion(i, p.task, it) } } + s.speaking.map { SpeakQuestion(it) }
    }.orEmpty()
    val current: MockQuestion? get() = questions.getOrNull(position)
    val isLastQuestion: Boolean get() = questions.isNotEmpty() && position == questions.lastIndex

    fun isAnswered(q: MockQuestion): Boolean = when (q) {
        is SpeakQuestion -> speak[q.item.index] == SpeakStatus.SENT
        is ItemQuestion -> ExerciseAnswers.answered(q.item, answers[q.key])
    }
    val unanswered: Int get() = questions.count { !isAnswered(it) }
    /** A spoken answer is still being sent and processed: the section cannot be finished until the server has it. */
    val sending: Boolean get() = speak.values.any { it == SpeakStatus.SENDING }
}

sealed interface MockIntent {
    /** Looks at what the exam is and whether it can be taken now. */
    data object Load : MockIntent
    data object Retry : MockIntent

    /** The learner chose to begin. The server counts the test from this moment. */
    data object Start : MockIntent

    /** Opens the section: the server starts its clock. */
    data object BeginSection : MockIntent
    data class Choose(val part: Int, val item: ExerciseItem, val optionId: String) : MockIntent
    data class SetSlot(val part: Int, val item: ExerciseItem, val slot: Int, val text: String) : MockIntent
    data class AddPiece(val part: Int, val item: ExerciseItem, val optionId: String) : MockIntent
    data class RemovePiece(val part: Int, val item: ExerciseItem, val optionId: String) : MockIntent

    /** Next question. There is no way back: the exam does not allow it. */
    data object Next : MockIntent

    /** A recording has been started: it counts as played. */
    data class Played(val url: String) : MockIntent
    class Speak(val index: Int, val wav: ByteArray) : MockIntent

    /** The learner sends this stage (or this section, when it is the last stage). */
    data object FinishStage : MockIntent

    /** The section's time ran out: whatever was answered is sent. */
    data object TimeUp : MockIntent

    /** After sending (or opening) failed again and again: leaves this section behind and goes on. */
    data object SkipSection : MockIntent
}
