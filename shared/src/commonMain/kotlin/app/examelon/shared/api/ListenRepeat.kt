package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** One clip the learner can listen to. The transcript is withheld until they answer. */
@Serializable
data class ClipSummary(
    val id: String,
    val durationMs: Int,
    /** Where to play the audio from (the CDN). Null when the server serves it itself: use the clip's `/audio` endpoint. */
    val audioUrl: String? = null,
)

/**
 * One batch of clips from a random order that is fixed by [seed]. To continue the same session ask again with the
 * same seed and `offset = nextOffset`; `nextOffset` is null on the last batch.
 */
@Serializable
data class ClipListResponse(
    val clips: List<ClipSummary>,
    val seed: Long = 0,
    /** How many clips match the filters in all, so the app can show progress without downloading them. */
    val total: Int = clips.size,
    val nextOffset: Int? = null,
)

/** How one word of the original sentence came out in the learner's attempt. */
@Serializable
enum class WordStatus { CORRECT, CLOSE, WRONG, MISSED }

@Serializable
data class WordResult(
    /** The word as written in the original sentence. */
    val word: String,
    val status: WordStatus,
    /** What the speech recognizer heard instead, for [WordStatus.CLOSE] and [WordStatus.WRONG]. */
    val heard: String? = null,
)

@Serializable
enum class Rating { EXCELLENT, GOOD, ALMOST, RETRY }

/** Result of one "listen, then say it back" attempt. */
@Serializable
data class AttemptResponse(
    val clipId: String,
    /** The original sentence, revealed now that the learner has answered. */
    val referenceText: String,
    /** What the speech recognizer heard. */
    val transcript: String,
    /** 0–100. An estimate of how intelligible the repetition was, not an official exam score. */
    val score: Int,
    val rating: Rating,
    val words: List<WordResult>,
    /** Number of words the learner said that are not in the original sentence. */
    val extraWords: Int,
    val accent: String,
)

/** How long the sentence is, a rough stand-in for difficulty. */
@Serializable
enum class ClipLength {
    SHORT, MEDIUM, LONG;

    companion object {
        /** Up to 5 words is short, 6 to 8 medium, 9 or more long. */
        fun ofWordCount(words: Int) = when {
            words <= 5 -> SHORT
            words <= 8 -> MEDIUM
            else -> LONG
        }
    }
}

@Serializable
data class AccentOption(val name: String, val count: Int)

@Serializable
data class LengthOption(val length: ClipLength, val count: Int)

/** What the learner can filter by, with how many clips each choice has. */
@Serializable
data class FilterOptions(val accents: List<AccentOption>, val lengths: List<LengthOption>)
