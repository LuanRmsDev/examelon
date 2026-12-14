package app.examelon.shared.exercise

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem

/** How many typed gaps an item has: its labels, or one for each ___ in the prompt. */
val ExerciseItem.slotCount: Int
    get() = when (engine) {
        ExerciseEngine.MATCHING -> slotLabels.size
        ExerciseEngine.FILL_BLANKS -> maxOf(1, slotLabels.size.takeIf { it > 0 } ?: prompt.windowed(3).count { it == "___" })
        else -> 1
    }

/** Pure rules for building an answer; the ViewModel applies them and the tests cover them. */
object ExerciseAnswers {
    fun choose(item: ExerciseItem, current: List<String>, optionId: String): List<String> = when {
        item.selectCount <= 1 -> listOf(optionId)
        optionId in current -> current - optionId
        current.size < item.selectCount -> current + optionId
        else -> current
    }

    fun setSlot(item: ExerciseItem, current: List<String>, slot: Int, text: String): List<String> {
        val slots = MutableList(item.slotCount) { current.getOrElse(it) { "" } }
        if (slot in slots.indices) slots[slot] = text
        return slots
    }

    fun addPiece(current: List<String>, optionId: String): List<String> = if (optionId in current) current else current + optionId

    fun removePiece(current: List<String>, optionId: String): List<String> = current - optionId

    /** True when the learner has given the item an answer worth sending. Unanswered items are still allowed. */
    fun answered(item: ExerciseItem, answer: List<String>?): Boolean = when (item.engine) {
        ExerciseEngine.ORDERING -> answer.orEmpty().size == item.options.size
        else -> answer.orEmpty().any { it.isNotBlank() }
    }

    /** The learner's answer as words: option texts for choices and orders, the typed text for gaps. */
    fun describe(item: ExerciseItem, answer: List<String>): String = when (item.engine) {
        ExerciseEngine.MULTIPLE_CHOICE, ExerciseEngine.TRUE_FALSE_NG ->
            answer.mapNotNull { id -> item.options.firstOrNull { it.id == id }?.text }.joinToString(", ")
        ExerciseEngine.ORDERING -> answer.mapNotNull { id -> item.options.firstOrNull { it.id == id }?.text }.joinToString(" ")
        ExerciseEngine.FILL_BLANKS -> answer.filter { it.isNotBlank() }.joinToString(" · ")
        ExerciseEngine.WRITTEN_RESPONSE, ExerciseEngine.DICTATION -> answer.firstOrNull().orEmpty()
        ExerciseEngine.MATCHING ->
            answer.mapIndexedNotNull { i, id -> item.options.firstOrNull { it.id == id }?.let { "${item.slotLabels.getOrNull(i).orEmpty()} → ${it.text}" } }.joinToString("; ")
    }

    /** The right answer as words, for the review. */
    fun describeKey(item: ExerciseItem, key: AnswerKey): String = when (item.engine) {
        ExerciseEngine.MULTIPLE_CHOICE, ExerciseEngine.TRUE_FALSE_NG -> describe(item, key.correct)
        ExerciseEngine.ORDERING -> describe(item, key.correct)
        ExerciseEngine.FILL_BLANKS -> key.slots.joinToString(" · ") { it.firstOrNull().orEmpty() }
        ExerciseEngine.WRITTEN_RESPONSE, ExerciseEngine.DICTATION -> key.correct.firstOrNull().orEmpty()
        ExerciseEngine.MATCHING -> describe(item, key.slots.map { it.firstOrNull().orEmpty() })
    }
}
