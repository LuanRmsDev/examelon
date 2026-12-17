package app.examelon.feature.mocktest

import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.MockChecked
import app.examelon.shared.api.PlacementPart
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

/** What the play counts mean (the same numbers as the exam profile's). */
object ExamTaskPlays {
    /** A block whose recordings play as often as the learner wants. */
    const val UNLIMITED = 99
}

/** What the play button of a question plays, and the key its plays are counted under: the address, plus the stretch if only part of it plays. */
fun playKey(q: MockQuestion): String? = when (q) {
    is SpeakQuestion -> q.item.audioUrl
    is ItemQuestion -> q.item.audioUrl?.let { url -> if (q.item.audioStartMs != null && q.item.audioEndMs != null) "$url#${q.item.audioStartMs}-${q.item.audioEndMs}" else url }
}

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
    /**
     * How many times each recording has been started, by [playKey] (its address, and the stretch when a question plays only part of it).
     * The rule is the block's [PlacementPart.audioPlays] or the section's [MockSectionInfo.audioPlays] (see [playsAllowed]).
     */
    val plays: Map<String, Int> = emptyMap(),
    /** When the section ends, in the ViewModel's clock (epoch milliseconds). 0 when no section is open. */
    val deadlineMs: Long = 0,
    /** When the question on screen ends, for a block with a time per question ([PlacementPart.itemSeconds]). 0: no such limit. */
    val itemDeadlineMs: Long = 0,
    /** When the block on screen ends, for a block with a time of its own ([PlacementPart.partSeconds]). 0: no such limit. */
    val partDeadlineMs: Long = 0,
    /** Choices marked as they were made ([PlacementPart.feedback]), by answer key: right or wrong, and the right option. */
    val checked: Map<String, MockChecked> = emptyMap(),
    /** Choices on their way to be marked. */
    val checking: Set<String> = emptySet(),
    val checkMessage: String? = null,
    val result: MockResult? = null,
    val message: String? = null,
) {
    val info: MockSectionInfo? get() = (session?.sections ?: exam?.sections)?.getOrNull(section)
    val sections: List<MockSectionInfo> get() = session?.sections ?: exam?.sections.orEmpty()
    val isLastSection: Boolean get() = section >= sections.lastIndex

    fun partOf(q: MockQuestion): PlacementPart? = (q as? ItemQuestion)?.let { stage?.parts?.getOrNull(it.part) }

    /** A choice marked as it is made: in a block with feedback, a choice question. */
    fun marksAsItGoes(q: MockQuestion): Boolean =
        q is ItemQuestion && partOf(q)?.feedback == true && (q.item.engine == ExerciseEngine.MULTIPLE_CHOICE || q.item.engine == ExerciseEngine.TRUE_FALSE_NG)

    /**
     * How many times the question's recording may play: once for a choice marked as it goes (a line of a conversation), else the
     * block's rule, else the section's, else once. [ExamTaskPlays.UNLIMITED] or more means as often as wanted.
     */
    fun playsAllowed(q: MockQuestion): Int = when {
        marksAsItGoes(q) -> 1
        else -> partOf(q)?.audioPlays ?: info?.audioPlays ?: 1
    }

    /** Plays the question's recording still has. */
    fun playsLeft(q: MockQuestion): Int {
        val allowed = playsAllowed(q)
        if (allowed >= ExamTaskPlays.UNLIMITED) return allowed
        return (allowed - (plays[playKey(q) ?: return 0] ?: 0)).coerceAtLeast(0)
    }

    /** When the question on screen must end: the sooner of its own limit and its block's (0 when it has neither). */
    val questionDeadlineMs: Long get() = listOf(itemDeadlineMs, partDeadlineMs).filter { it > 0 }.minOrNull() ?: 0

    val questions: List<MockQuestion> = stage?.let { s ->
        s.parts.flatMapIndexed { i, p -> p.set.items.map { ItemQuestion(i, p.task, it) } } + s.speaking.map { SpeakQuestion(it) }
    }.orEmpty()
    val current: MockQuestion? get() = questions.getOrNull(position)
    val isLastQuestion: Boolean get() = questions.isNotEmpty() && position == questions.lastIndex

    fun isAnswered(q: MockQuestion): Boolean = when {
        q is SpeakQuestion -> speak[q.item.index] == SpeakStatus.SENT
        marksAsItGoes(q) -> q.key in checked
        q is ItemQuestion -> ExerciseAnswers.answered(q.item, answers[q.key])
        else -> false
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

    /** The recording of the question on screen has been started: it counts as played. [key] is its [playKey]. */
    data class Played(val key: String) : MockIntent

    /** The question on screen ran out of time (its own, or its block's): the app moves on. [position] guards against a late tick. */
    data class QuestionTimeUp(val position: Int) : MockIntent
    class Speak(val index: Int, val wav: ByteArray) : MockIntent

    /** The learner sends this stage (or this section, when it is the last stage). */
    data object FinishStage : MockIntent

    /** The section's time ran out: whatever was answered is sent. */
    data object TimeUp : MockIntent

    /** After sending (or opening) failed again and again: leaves this section behind and goes on. */
    data object SkipSection : MockIntent
}
