package app.examelon.shared.scoring

import app.examelon.shared.api.WordResult
import app.examelon.shared.api.WordStatus
import kotlin.math.roundToInt

/**
 * Pronunciation from a "listen and repeat" attempt: how clearly the words that were said came out, judged by what a speech
 * recognizer understood. Pure and deterministic. An estimate, not an official score.
 *
 * Each word that was said counts 1 when it was recognized as the right word, [CLOSE_CREDIT] when it was close (a slip such as
 * "color"/"colour"), and 0 when it was taken for another word. A word that was not said at all weighs [MISSED_WEIGHT] of a
 * word in the total, so leaving words out costs a little here (it is mostly fluency's business) but cannot hide a bad word.
 */
object PronunciationScoring {
    const val CLOSE_CREDIT = 0.6
    const val MISSED_WEIGHT = 0.5

    fun score(words: List<WordResult>): Int {
        val said = words.filter { it.status != WordStatus.MISSED }
        if (said.isEmpty()) return 0
        val missed = words.size - said.size
        val earned = said.sumOf { if (it.status == WordStatus.CORRECT) 1.0 else if (it.status == WordStatus.CLOSE) CLOSE_CREDIT else 0.0 }
        return (100 * earned / (said.size + MISSED_WEIGHT * missed)).roundToInt().coerceIn(0, 100)
    }
}

/** What the recording itself shows: how long the speech lasted and the silences inside it. Measured by the server from the audio. */
data class SpeechTiming(
    /** From the first to the last sound, in milliseconds. The quiet before and after is not counted. */
    val speechMs: Int,
    /** Silences of at least [FluencyScoring.PAUSE_MS] between stretches of speech. */
    val pauseCount: Int,
    val longestPauseMs: Int,
)

/**
 * Fluency from a "listen and repeat" attempt: how smoothly the sentence was said. Pure and deterministic. An estimate, not an
 * official score, and it is only as good as a repetition can be: it measures pace, hesitation and completeness, not free speech.
 *
 * Starts from 100 and loses points for being slower than the recording was ([PACE_FREE]x as long is fine, 2.5x is a halting
 * delivery), for each pause of [PAUSE_MS] or more and for a very long one. The result is then scaled by how much of the sentence
 * was said, because a missing word breaks the flow as much as a pause does.
 */
object FluencyScoring {
    const val PAUSE_MS = 500
    const val PACE_FREE = 1.3
    private const val PACE_SLOW = 2.5
    private const val PACE_LOSS = 50.0
    private const val PAUSE_LOSS = 12
    private const val PAUSE_LOSS_MAX = 48
    private const val LONG_PAUSE_MS = 1500
    private const val LONG_PAUSE_LOSS = 8

    fun score(timing: SpeechTiming, referenceMs: Int, words: List<WordResult>): Int {
        if (words.isEmpty() || timing.speechMs <= 0 || referenceMs <= 0) return 0
        val said = words.count { it.status != WordStatus.MISSED }
        if (said == 0) return 0
        val ratio = timing.speechMs.toDouble() / referenceMs
        val paceLoss = if (ratio <= PACE_FREE) 0.0 else PACE_LOSS * ((ratio - PACE_FREE) / (PACE_SLOW - PACE_FREE)).coerceAtMost(1.0)
        val pauseLoss = (timing.pauseCount * PAUSE_LOSS).coerceAtMost(PAUSE_LOSS_MAX) + if (timing.longestPauseMs >= LONG_PAUSE_MS) LONG_PAUSE_LOSS else 0
        val smooth = (100 - paceLoss - pauseLoss).coerceAtLeast(0.0)
        val completeness = said.toDouble() / words.size
        return (smooth * (0.5 + 0.5 * completeness)).roundToInt().coerceIn(0, 100)
    }

    /** What to tell the learner about how it went, one short line each, for the review. */
    fun notes(timing: SpeechTiming, referenceMs: Int, words: List<WordResult>): List<String> = buildList {
        if (timing.speechMs <= 0 || words.all { it.status == WordStatus.MISSED }) { add("We could not hear you say the sentence."); return@buildList }
        val ratio = timing.speechMs.toDouble() / referenceMs
        if (ratio > PACE_FREE) add("It took about ${(ratio * 10).roundToInt() / 10.0} times as long as the recording. Try saying it in one smooth go.")
        if (timing.pauseCount > 0) add(if (timing.pauseCount == 1) "You paused once in the middle." else "You paused ${timing.pauseCount} times in the middle.")
        val missed = words.count { it.status == WordStatus.MISSED }
        if (missed > 0) add(if (missed == 1) "One word was not said." else "$missed words were not said.")
        if (isEmpty()) add("Smooth and at a natural pace.")
    }
}
