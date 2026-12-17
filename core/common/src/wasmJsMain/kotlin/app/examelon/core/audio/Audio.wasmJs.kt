@file:OptIn(ExperimentalWasmJsInterop::class)

package app.examelon.core.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.coroutines.resume
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlinx.coroutines.suspendCancellableCoroutine

// The browser work (HTMLAudioElement, getUserMedia, resampling to 16 kHz, WAV encoding) lives in
// resources/examelon-audio.js, loaded by index.html.
@JsFun("(url) => window.examelonAudio.prefetch(url)")
private external fun jsPrefetch(url: String)

@JsFun("(url, onEnd) => window.examelonAudio.play(url, onEnd)")
private external fun jsPlay(url: String, onEnd: (Boolean) -> Unit)

@JsFun("(url, startMs, endMs, onEnd) => window.examelonAudio.playRange(url, startMs, endMs, onEnd)")
private external fun jsPlayRange(url: String, startMs: Int, endMs: Int, onEnd: (Boolean) -> Unit)

@JsFun("() => window.examelonAudio.stopPlayback()")
private external fun jsStopPlayback()

@JsFun("(onResult) => window.examelonAudio.startRecording(onResult)")
private external fun jsStartRecording(onResult: (Boolean) -> Unit)

/** Calls back with the recording as base64, or an empty string when nothing was recording. */
@JsFun("(onResult) => window.examelonAudio.stopRecording(onResult)")
private external fun jsStopRecording(onResult: (String) -> Unit)

@JsFun("() => window.examelonAudio.cancelRecording()")
private external fun jsCancelRecording()

private class WebPlayer : AudioPlayer {
    override var isPlaying by mutableStateOf(false)
        private set
    private var generation = 0

    override fun play(url: String, onCompleted: () -> Unit) {
        val mine = ++generation
        isPlaying = true
        jsPlay(url) { completed ->
            if (mine != generation) return@jsPlay
            isPlaying = false
            if (completed) onCompleted()
        }
    }

    override fun playRange(url: String, startMs: Int, endMs: Int, onCompleted: () -> Unit) {
        val mine = ++generation
        isPlaying = true
        jsPlayRange(url, startMs, endMs) { completed ->
            if (mine != generation) return@jsPlayRange
            isPlaying = false
            if (completed) onCompleted()
        }
    }

    override fun prefetch(url: String) = jsPrefetch(url)

    override fun stop() {
        generation++
        isPlaying = false
        jsStopPlayback()
    }
}

private class WebRecorder : AudioRecorder {
    override suspend fun start(): Boolean = suspendCancellableCoroutine { cont -> jsStartRecording { cont.resume(it) } }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun stop(): ByteArray? {
        val base64 = suspendCancellableCoroutine { cont -> jsStopRecording { cont.resume(it) } }
        return if (base64.isEmpty()) null else Base64.decode(base64)
    }

    override fun cancel() = jsCancelRecording()
}

/** The browser keeps the audio in its own HTTP cache, which we cannot measure or empty from here. */
private object BrowserAudioCache : AudioCache {
    override fun prefetch(url: String) = jsPrefetch(url)
    override val needsSpace = false
    override suspend fun sizeBytes() = 0L
    override suspend fun freeSpace() {}
    override fun notNow() {}
}

@Composable
actual fun rememberAudioCache(): AudioCache = BrowserAudioCache

@Composable
actual fun rememberAudioPlayer(): AudioPlayer {
    val player = remember { WebPlayer() }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}

@Composable
actual fun rememberAudioRecorder(): AudioRecorder {
    val recorder = remember { WebRecorder() }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    return recorder
}
