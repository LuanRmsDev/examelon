package app.examelon.shared.scoring

import app.examelon.shared.api.Rating
import app.examelon.shared.api.WordResult
import app.examelon.shared.api.WordStatus
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Outcome of comparing what was said with the original sentence. */
data class RepeatScore(
    val score: Int,
    val rating: Rating,
    val words: List<WordResult>,
    val extraWords: Int,
)

/**
 * Scores a "listen and repeat" attempt by aligning the recognized words with the original sentence.
 *
 * Every original word is correct, close (a likely slip such as "color"/"colour", half credit),
 * wrong or missed. Extra words cost half a word each. The result is an estimate of intelligibility:
 * what a speech recognizer could understand, not an official exam score.
 */
object RepeatScoring {
    private const val CLOSE_SIMILARITY = 0.75
    private const val EXTRA_WORD_COST = 0.5
    private const val CLOSE_COST = 0.5

    fun score(reference: String, transcript: String): RepeatScore {
        val ref = tokenize(reference)
        val said = tokenize(transcript)
        require(ref.isNotEmpty()) { "Reference sentence has no words" }
        if (said.isEmpty()) {
            return RepeatScore(0, Rating.RETRY, ref.map { WordResult(it.display, WordStatus.MISSED) }, 0)
        }

        // cost[i][j]: cheapest way to align the first i reference words with the first j spoken words.
        val cost = Array(ref.size + 1) { DoubleArray(said.size + 1) }
        for (i in 1..ref.size) cost[i][0] = i.toDouble()
        for (j in 1..said.size) cost[0][j] = j * EXTRA_WORD_COST
        for (i in 1..ref.size) for (j in 1..said.size) {
            cost[i][j] = minOf(
                cost[i - 1][j - 1] + substitutionCost(ref[i - 1].norm, said[j - 1].norm),
                cost[i - 1][j] + 1.0,
                cost[i][j - 1] + EXTRA_WORD_COST,
            )
        }

        val words = ArrayList<WordResult>(ref.size)
        var extra = 0
        var i = ref.size
        var j = said.size
        while (i > 0 || j > 0) {
            val here = cost[i][j]
            if (i > 0 && j > 0 && near(here, cost[i - 1][j - 1] + substitutionCost(ref[i - 1].norm, said[j - 1].norm))) {
                val r = ref[i - 1]
                val s = said[j - 1]
                words += when {
                    r.norm == s.norm -> WordResult(r.display, WordStatus.CORRECT)
                    similarity(r.norm, s.norm) >= CLOSE_SIMILARITY -> WordResult(r.display, WordStatus.CLOSE, s.display)
                    else -> WordResult(r.display, WordStatus.WRONG, s.display)
                }
                i--; j--
            } else if (i > 0 && near(here, cost[i - 1][j] + 1.0)) {
                words += WordResult(ref[i - 1].display, WordStatus.MISSED)
                i--
            } else {
                extra++
                j--
            }
        }
        words.reverse()

        val score = (100 * (1 - cost[ref.size][said.size] / ref.size)).roundToInt().coerceIn(0, 100)
        return RepeatScore(score, ratingFor(score), words, extra)
    }

    fun ratingFor(score: Int): Rating = when {
        score >= 90 -> Rating.EXCELLENT
        score >= 75 -> Rating.GOOD
        score >= 50 -> Rating.ALMOST
        else -> Rating.RETRY
    }

    private fun near(a: Double, b: Double) = kotlin.math.abs(a - b) < 1e-9

    private fun substitutionCost(a: String, b: String): Double = when {
        a == b -> 0.0
        similarity(a, b) >= CLOSE_SIMILARITY -> CLOSE_COST
        else -> 1.0
    }

    private class Token(val display: String, val norm: String)

    private val numberWords = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty",
    )

    private fun tokenize(text: String): List<Token> =
        text.replace('’', '\'').replace('‘', '\'')
            .split(Regex("[\\s\\u2014\\u2013-]+"))
            .map { raw -> raw.filter { it.isLetterOrDigit() || it == '\'' }.trim('\'') }
            .filter { it.isNotEmpty() }
            .map { w ->
                val lower = w.lowercase()
                // "6" and "six" are the same answer.
                val norm = lower.toIntOrNull()?.takeIf { it in numberWords.indices }?.let { numberWords[it] } ?: lower
                Token(display = w, norm = norm)
            }

    /** 1.0 for identical words down to 0.0 for nothing in common (edit distance over the longer length). */
    private fun similarity(a: String, b: String): Double {
        val longest = max(a.length, b.length)
        if (longest == 0) return 1.0
        return 1.0 - editDistance(a, b).toDouble() / longest
    }

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
