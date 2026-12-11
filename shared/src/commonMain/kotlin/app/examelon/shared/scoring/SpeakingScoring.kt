package app.examelon.shared.scoring

import app.examelon.shared.api.SpeakingCriterion
import app.examelon.shared.api.SpeechStats
import app.examelon.shared.api.WordResult
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The criteria and the overall score of one spoken answer. */
data class SpeakingScore(
    val overall: Int,
    val level: String,
    val criteria: List<SpeakingCriterion>,
    val wordCount: Int,
    val wordsPerMinute: Int,
    val words: List<WordResult> = emptyList(),
    val extraWords: Int = 0,
    /** False when too little was said to judge: nothing should be stored or shown as a score. */
    val enoughSpeech: Boolean = true,
    /** Quick tasks: right or wrong. Null where it does not apply. */
    val correct: Boolean? = null,
    /** What to show after the answer: accepted answers, the model sentence or the missed ideas. */
    val answerKey: List<String> = emptyList(),
)

/**
 * Scores what can be measured without a language model: how fast and how smoothly the learner spoke, how varied the
 * words were, how much was said, and (reading aloud) how close the words were to the text.
 *
 * Every threshold here is a first guess, **not calibrated** against real learners or an exam. The apps call the
 * result an estimate. Deterministic: the same transcript and statistics always give the same score.
 */
object SpeakingScoring {
    const val MIN_TOPIC_WORDS = 5

    /** A comfortable speaking rate for a learner: between these, the rate scores full marks. */
    private const val RATE_LOW = 100
    private const val RATE_HIGH = 180

    fun scoreTopic(transcript: String, stats: SpeechStats, targetSeconds: Int): SpeakingScore {
        val words = wordsOf(transcript)
        if (words.size < MIN_TOPIC_WORDS) return notEnough(words.size, stats)
        val wpm = wordsPerMinute(words.size, stats.durationMs)
        val fluency = fluencyCriterion(wpm, stats)
        val vocabulary = vocabularyCriterion(words)
        val amount = amountCriterion(words.size, targetSeconds)
        val criteria = listOf(fluency, vocabulary, amount)
        val overall = weighted(criteria, mapOf("fluency" to 0.4, "vocabulary" to 0.3, "amount" to 0.3))
        return SpeakingScore(overall, levelFor(overall), criteria, words.size, wpm)
    }

    fun scoreReadAloud(reference: String, transcript: String, stats: SpeechStats): SpeakingScore {
        val said = wordsOf(transcript)
        if (said.isEmpty()) return notEnough(0, stats)
        val repeat = RepeatScoring.score(reference, transcript)
        val wpm = wordsPerMinute(said.size, stats.durationMs)
        val accuracy = SpeakingCriterion("accuracy", "Accuracy", repeat.score, accuracyNote(repeat.score, repeat.words.count { it.status.name == "MISSED" }, repeat.extraWords))
        val fluency = fluencyCriterion(wpm, stats)
        val criteria = listOf(accuracy, fluency)
        val overall = weighted(criteria, mapOf("accuracy" to 0.7, "fluency" to 0.3))
        return SpeakingScore(overall, levelFor(overall), criteria, said.size, wpm, repeat.words, repeat.extraWords)
    }

    /**
     * A one-word or short answer (short question, opposite). Right when the transcript holds one of the [accepted]
     * answers as whole words in order, so "it is a pen" matches "pen" and "happen" does not match "hap".
     */
    fun scoreAnswer(accepted: List<String>, transcript: String, stats: SpeechStats): SpeakingScore {
        val words = wordsOf(transcript)
        if (words.isEmpty()) return notEnough(0, stats)
        val right = accepted.any { containsPhrase(words, wordsOf(it)) }
        val score = if (right) 100 else 0
        val note = if (right) "That is a correct answer" else "That was not one of the accepted answers"
        val criteria = listOf(SpeakingCriterion("accuracy", "Correct answer", score, note))
        return SpeakingScore(score, levelFor(score), criteria, words.size, wordsPerMinute(words.size, stats.durationMs), correct = right, answerKey = accepted.take(4))
    }

    /** Put the parts in order and say the sentence: the closest of the [references] counts. */
    fun scoreSentenceBuild(references: List<String>, transcript: String, stats: SpeechStats): SpeakingScore {
        val best = references.maxByOrNull { RepeatScoring.score(it, transcript).score } ?: return notEnough(0, stats)
        return scoreReadAloud(best, transcript, stats).let { it.copy(answerKey = listOf(best)) }
    }

    /**
     * Re-tell what was read. Each of the [ideas] is written as `what it says :: keyword|another keyword`; it counts as
     * covered when one of its keywords is in the transcript. Fluency and word variety are scored as for a topic.
     */
    fun scoreRetell(ideas: List<String>, transcript: String, stats: SpeechStats): SpeakingScore {
        val words = wordsOf(transcript)
        if (words.size < MIN_TOPIC_WORDS) return notEnough(words.size, stats)
        val parsed = ideas.map(::parseIdea)
        val covered = parsed.map { (_, keywords) -> keywords.any { containsPhrase(words, wordsOf(it)) } }
        val coveredCount = covered.count { it }
        val content = SpeakingCriterion(
            "content", "Key ideas", (coveredCount * 100.0 / parsed.size.coerceAtLeast(1)).roundToInt(),
            "You covered $coveredCount of ${parsed.size} key ideas",
        )
        val wpm = wordsPerMinute(words.size, stats.durationMs)
        val criteria = listOf(content, fluencyCriterion(wpm, stats), vocabularyCriterion(words))
        val overall = weighted(criteria, mapOf("content" to 0.5, "fluency" to 0.3, "vocabulary" to 0.2))
        val missed = parsed.filterIndexed { i, _ -> !covered[i] }.map { it.first }
        return SpeakingScore(overall, levelFor(overall), criteria, words.size, wpm, answerKey = missed)
    }

    /** Splits `what it says :: keyword|another` into the text and its keywords. */
    fun parseIdea(idea: String): Pair<String, List<String>> {
        val at = idea.indexOf("::")
        if (at < 0) return idea.trim() to listOf(idea.trim())
        return idea.substring(0, at).trim() to idea.substring(at + 2).split('|').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** True when [phrase] appears in [words] as consecutive whole words. */
    fun containsPhrase(words: List<String>, phrase: List<String>): Boolean {
        if (phrase.isEmpty() || phrase.size > words.size) return false
        return (0..words.size - phrase.size).any { start -> phrase.indices.all { words[start + it] == phrase[it] } }
    }

    /** Words per minute over the whole recording, pauses included (the usual "speaking rate"). */
    fun wordsPerMinute(wordCount: Int, durationMs: Int): Int =
        if (durationMs <= 0) 0 else (wordCount * 60_000.0 / durationMs).roundToInt()

    fun wordsOf(text: String): List<String> =
        text.replace('’', '\'').split(Regex("[^\\p{L}\\p{N}']+")).map { it.trim('\'').lowercase() }.filter { it.isNotEmpty() }

    /** Internal 0–100 to a CEFR band. Bands are guesses until there is real data. */
    fun levelFor(overall: Int): String = when {
        overall < 30 -> "A2"
        overall < 50 -> "B1"
        overall < 70 -> "B2"
        overall < 85 -> "C1"
        else -> "C2"
    }

    private fun fluencyCriterion(wpm: Int, stats: SpeechStats): SpeakingCriterion {
        val rate = when {
            wpm in RATE_LOW..RATE_HIGH -> 100.0
            wpm < RATE_LOW -> (wpm - 40) / (RATE_LOW - 40) * 100.0
            else -> 100.0 - (wpm - RATE_HIGH) * 1.5
        }.coerceIn(0.0, 100.0)
        val minutes = stats.durationMs / 60_000.0
        val perMinute = if (minutes > 0) stats.pauseCount / minutes else 0.0
        var pauses = 100.0 - perMinute * 12
        if (stats.longestPauseMs > 3_000) pauses -= 15
        pauses = pauses.coerceIn(0.0, 100.0)
        val score = (rate * 0.6 + pauses * 0.4).roundToInt()
        val pauseText = when (stats.pauseCount) {
            0 -> "no long pauses"
            1 -> "1 long pause"
            else -> "${stats.pauseCount} long pauses"
        }
        return SpeakingCriterion("fluency", "Fluency", score, "$wpm words per minute, $pauseText")
    }

    private fun vocabularyCriterion(words: List<String>): SpeakingCriterion {
        val distinct = words.toSet().size
        // Root type-token ratio, so a longer answer is not punished for repeating "the" and "and".
        val rttr = distinct / sqrt(words.size.toDouble())
        val averageLength = words.sumOf { it.length } / words.size.toDouble()
        val variety = ((rttr - 3.0) / 4.0 * 100).coerceIn(0.0, 100.0)
        val length = ((averageLength - 3.8) / 1.7 * 100).coerceIn(0.0, 100.0)
        val score = (variety * 0.7 + length * 0.3).roundToInt()
        return SpeakingCriterion("vocabulary", "Vocabulary range", score, "$distinct different words out of ${words.size}")
    }

    private fun amountCriterion(count: Int, targetSeconds: Int): SpeakingCriterion {
        // About 110 words a minute is a realistic goal; reaching 60% of that for the time given scores full marks.
        val goal = (targetSeconds * 110 / 60.0 * 0.6).coerceAtLeast(1.0)
        val score = (count / goal * 100).roundToInt().coerceIn(0, 100)
        return SpeakingCriterion("amount", "Amount said", score, "$count words; aim for about ${goal.roundToInt()} or more")
    }

    private fun accuracyNote(score: Int, missed: Int, extra: Int): String = when {
        score >= 90 && missed == 0 && extra == 0 -> "Every word was recognized"
        else -> "$missed word${if (missed == 1) "" else "s"} missed, $extra extra"
    }

    private fun weighted(criteria: List<SpeakingCriterion>, weights: Map<String, Double>): Int =
        criteria.sumOf { it.score * (weights[it.key] ?: 0.0) }.roundToInt().coerceIn(0, 100)

    private fun notEnough(count: Int, stats: SpeechStats) =
        SpeakingScore(0, "A2", emptyList(), count, wordsPerMinute(count, stats.durationMs), enoughSpeech = false)
}
