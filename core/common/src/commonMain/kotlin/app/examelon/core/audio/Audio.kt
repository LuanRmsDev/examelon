package app.examelon.core.audio

import androidx.compose.runtime.Composable

/** Plays a clip from a URL. One clip at a time: starting a new one stops the previous. */
interface AudioPlayer {
    /** True from the moment [play] is called until the clip ends or [stop] is called. */
    val isPlaying: Boolean
    /** Plays the clip. [onCompleted] runs only when it plays to the end, not when it is stopped, replaced or fails. */
    fun play(url: String, onCompleted: () -> Unit = {})

    /**
     * Plays only the stretch from [startMs] to [endMs] of the clip (one line of a conversation). [onCompleted] runs when the stretch
     * has played. A platform that cannot seek plays the whole clip.
     */
    fun playRange(url: String, startMs: Int, endMs: Int, onCompleted: () -> Unit = {}) = play(url, onCompleted)
    fun stop()

    /** Warms the [AudioCache] for a clip the learner is about to reach. */
    fun prefetch(url: String)
}

/** Records the microphone as a WAV file: 16 kHz, mono, 16-bit PCM (what the server's speech recognizer expects). */
interface AudioRecorder {
    /** Starts recording. Returns false when the microphone is unavailable or the learner denied access. */
    suspend fun start(): Boolean

    /** Stops and returns the WAV file, or null if nothing was being recorded. */
    suspend fun stop(): ByteArray?

    fun cancel()
}

/** What the server's speech recognizer expects; every platform recorder must produce it. */
const val RECORDING_SAMPLE_RATE = 16_000

@Composable
expect fun rememberAudioPlayer(): AudioPlayer

@Composable
expect fun rememberAudioRecorder(): AudioRecorder
