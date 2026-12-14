package app.examelon.core.audio

import androidx.compose.runtime.Composable

/**
 * Clip audio kept on the device so a clip is downloaded once, not every time it is played, which keeps the app's
 * use of the server low. Learners cannot browse or empty it. When it is full nothing is thrown away on its own:
 * [needsSpace] turns true and the app asks the learner for permission before calling [freeSpace].
 * Meanwhile clips that do not fit simply stream. The web leaves caching to the browser's HTTP cache, which the
 * CDN's `Cache-Control` headers already fill, and never needs space.
 */
interface AudioCache {
    /** Downloads the clip in the background so the next [AudioPlayer.play] starts at once. Does nothing if already stored. */
    fun prefetch(url: String)

    /** True when a clip did not fit and the learner has not yet been asked (or has not said "not now"). */
    val needsSpace: Boolean

    suspend fun sizeBytes(): Long

    /** Deletes the stored clips. Call only after the learner agreed. */
    suspend fun freeSpace()

    /** The learner declined: stop asking until the app is restarted. Clips keep streaming. */
    fun notNow()
}

/** Most audio we keep on a phone. A clip is about 40 KB, so this holds over a thousand. */
const val AUDIO_CACHE_LIMIT_BYTES = 50L * 1024 * 1024

@Composable
expect fun rememberAudioCache(): AudioCache
