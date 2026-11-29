@file:OptIn(ExperimentalForeignApi::class)

package app.examelon.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVEncoderAudioQualityKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.currentItem
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun configureSession(): Boolean {
    val session = AVAudioSession.sharedInstance()
    return session.setCategory(AVAudioSessionCategoryPlayAndRecord, mode = AVAudioSessionModeDefault, options = AVAudioSessionCategoryOptionDefaultToSpeaker, error = null) &&
        session.setActive(true, error = null)
}

private class IosPlayer : AudioPlayer {
    private var player: AVPlayer? = null
    private var observer: Any? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loading: Job? = null
    override var isPlaying by mutableStateOf(false)
        private set

    override fun play(url: String, onCompleted: () -> Unit) {
        stop()
        isPlaying = true
        // From the device when the clip was heard or prefetched, otherwise fetched now (a clip is tens of KB), and streamed if that fails.
        loading = scope.launch {
            val local = IosAudioCache.get(url)
            start(if (local != null) NSURL.fileURLWithPath(local) else NSURL.URLWithString(url), onCompleted)
        }
    }

    private fun start(nsUrl: NSURL?, onCompleted: () -> Unit) {
        if (nsUrl == null) { isPlaying = false; return }
        configureSession()
        val p = AVPlayer(uRL = nsUrl)
        player = p
        observer = NSNotificationCenter.defaultCenter.addObserverForName(
            AVPlayerItemDidPlayToEndTimeNotification, p.currentItem, NSOperationQueue.mainQueue,
        ) { if (player === p) { isPlaying = false; onCompleted() } }
        p.play()
    }

    override fun prefetch(url: String) = IosAudioCache.prefetch(url)

    override fun stop() {
        loading?.cancel()
        loading = null
        observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observer = null
        player?.pause()
        player = null
        isPlaying = false
    }
}

private class IosRecorder : AudioRecorder {
    private var recorder: AVAudioRecorder? = null
    private val file = NSURL.fileURLWithPath(NSTemporaryDirectory() + "examelon-attempt.wav")

    override suspend fun start(): Boolean {
        cancel()
        val granted = suspendCancellableCoroutine { cont ->
            AVAudioSession.sharedInstance().requestRecordPermission { cont.resume(it) }
        }
        if (!granted || !configureSession()) return false
        val settings = mapOf<Any?, Any?>(
            AVFormatIDKey to NSNumber(unsignedInt = kAudioFormatLinearPCM),
            AVSampleRateKey to NSNumber(double = RECORDING_SAMPLE_RATE.toDouble()),
            AVNumberOfChannelsKey to NSNumber(int = 1),
            AVLinearPCMBitDepthKey to NSNumber(int = 16),
            AVLinearPCMIsFloatKey to NSNumber(bool = false),
            AVLinearPCMIsBigEndianKey to NSNumber(bool = false),
        )
        val r = runCatching { AVAudioRecorder(uRL = file, settings = settings, error = null) }.getOrNull() ?: return false
        if (!r.record()) return false
        recorder = r
        return true
    }

    override suspend fun stop(): ByteArray? {
        val r = recorder ?: return null
        r.stop()
        recorder = null
        val data = NSData.dataWithContentsOfURL(file) ?: return null
        NSFileManager.defaultManager.removeItemAtURL(file, error = null)
        return ByteArray(data.length.toInt()).also { bytes ->
            if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        }
    }

    override fun cancel() {
        recorder?.stop()
        recorder?.deleteRecording()
        recorder = null
    }
}

@Composable
actual fun rememberAudioCache(): AudioCache = IosAudioCache

@Composable
actual fun rememberAudioPlayer(): AudioPlayer {
    val player = remember { IosPlayer() }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}

@Composable
actual fun rememberAudioRecorder(): AudioRecorder {
    val recorder = remember { IosRecorder() }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    return recorder
}
