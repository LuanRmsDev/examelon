package app.examelon.shared.scoring

import app.examelon.shared.api.WordStatus

/** What a dictation scored: a fraction of the marks, a flag for each word of the original, and lines of feedback. */
data class DictationAssessment(val fraction: Double, val wordCorrect: List<Boolean>, val feedback: List<String>)

/**
 * Scores a dictation (the learner types what they heard) by aligning the typed words with the original sentence, like
 * [RepeatScoring] does for speech: a right word counts fully, a near miss (a spelling slip) half, a missing or wrong
 * word nothing, and extra words cost half a word each. Case and punctuation do not matter. [alternatives] are other
 * accepted texts; the best match wins.
 */
object DictationScoring {
    fun assess(reference: String, typed: String, alternatives: List<String> = emptyList()): DictationAssessment {
        if (typed.isBlank()) return DictationAssessment(0.0, reference.split(Regex("\\s+")).filter { it.isNotBlank() }.map { false }, listOf("You did not type anything."))
        val best = (listOf(reference) + alternatives).map { it to RepeatScoring.score(it, typed) }.maxBy { it.second.score }
        val r = best.second
        val notes = mutableListOf<String>()
        val missed = r.words.filter { it.status == WordStatus.MISSED }.map { it.word }
        val wrong = r.words.filter { it.status == WordStatus.WRONG }
        val close = r.words.filter { it.status == WordStatus.CLOSE }
        notes += if (r.score >= 100) "Perfect: every word is right." else "You got ${r.score}% of the sentence."
        if (missed.isNotEmpty()) notes += "Missing: ${missed.joinToString(", ")}."
        if (wrong.isNotEmpty()) notes += "Different words: " + wrong.joinToString("; ") { "${it.word} (you wrote ${it.heard ?: "something else"})" } + "."
        if (close.isNotEmpty()) notes += "Check the spelling: " + close.joinToString("; ") { "${it.word} (you wrote ${it.heard ?: ""})" } + "."
        if (r.extraWords > 0) notes += "You added ${r.extraWords} extra word${if (r.extraWords == 1) "" else "s"}."
        return DictationAssessment(r.score / 100.0, r.words.map { it.status == WordStatus.CORRECT }, notes)
    }
}
