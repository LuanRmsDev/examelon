package app.examelon.shared.exercise

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem

/** How many typed gaps an item has: its labels, or one for each ___ in the prompt. */
val ExerciseItem.slotCount: Int
    get() = when (engine) {
        ExerciseEngine.MATCHING -> slotLabels.size
        ExerciseEngine.FILL_BLANKS -> maxOf(1, slotLabels.size.takeIf { it > 0 } ?: prompt.windowed(3).count { it == "___" })
        // The selected words, then where they are in the passage ("first:last" word index) so the selection can be shown again.
        ExerciseEngine.HIGHLIGHT -> 2
        else -> 1
    }

/** Pure rules for building an answer; the ViewModel applies them and the tests cover them. */
object ExerciseAnswers {
    fun choose(item: ExerciseItem, current: List<String>, optionId: String): List<String> = when {
        item.engine == ExerciseEngine.SELECT_WORDS -> optionId.toIntOrNull()?.let { toggleWord(current, it) } ?: current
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
        ExerciseEngine.WRITTEN_RESPONSE, ExerciseEngine.DICTATION, ExerciseEngine.HIGHLIGHT -> answer.firstOrNull().orEmpty()
        ExerciseEngine.MATCHING ->
            answer.mapIndexedNotNull { i, id -> item.options.firstOrNull { it.id == id }?.let { "${item.slotLabels.getOrNull(i).orEmpty()} → ${it.text}" } }.joinToString("; ")
        ExerciseEngine.SELECT_WORDS -> selectedWords(item.prompt, answer)
    }

    /** A select-words answer with word [index] tapped: added when it was not selected, taken away when it was. Kept in text order. */
    fun toggleWord(current: List<String>, index: Int): List<String> {
        val id = index.toString()
        return (if (id in current) current - id else current + id).sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
    }

    /** The words of [text] at the [positions] of a select-words answer or key, as words: "cheap, Tuesday". */
    fun selectedWords(text: String, positions: List<String>): String {
        val words = passageWords(text)
        return positions.mapNotNull { it.toIntOrNull() }.sorted().mapNotNull { words.getOrNull(it) }.joinToString(", ")
    }

    /** A highlight answer: the passage's words [first]..[last] (word indexes, either order) as text, and the range itself. */
    fun highlight(passage: String, first: Int, last: Int): List<String> {
        val words = passageWords(passage)
        val from = minOf(first, last).coerceIn(0, (words.size - 1).coerceAtLeast(0))
        val to = maxOf(first, last).coerceIn(from, (words.size - 1).coerceAtLeast(0))
        if (words.isEmpty()) return emptyList()
        return listOf(words.subList(from, to + 1).joinToString(" "), "$from:$to")
    }

    /** The selected range of a highlight answer, or null when nothing is selected. */
    fun highlightRange(answer: List<String>): IntRange? =
        answer.getOrNull(1)?.split(':')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 && it[0] <= it[1] }?.let { it[0]..it[1] }

    /** A passage as the words a learner taps, split at spaces (punctuation stays with its word). */
    fun passageWords(passage: String): List<String> = passage.split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** The right answer as words, for the review. */
    fun describeKey(item: ExerciseItem, key: AnswerKey): String = when (item.engine) {
        ExerciseEngine.MULTIPLE_CHOICE, ExerciseEngine.TRUE_FALSE_NG -> describe(item, key.correct)
        ExerciseEngine.ORDERING -> describe(item, key.correct)
        ExerciseEngine.FILL_BLANKS -> key.slots.joinToString(" · ") { it.firstOrNull().orEmpty() }
        ExerciseEngine.WRITTEN_RESPONSE, ExerciseEngine.DICTATION -> key.correct.firstOrNull().orEmpty()
        ExerciseEngine.HIGHLIGHT -> key.slots.firstOrNull()?.firstOrNull().orEmpty()
        ExerciseEngine.MATCHING -> describe(item, key.slots.map { it.firstOrNull().orEmpty() })
        ExerciseEngine.SELECT_WORDS -> selectedWords(item.prompt, key.correct)
    }
}
