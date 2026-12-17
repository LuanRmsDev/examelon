package app.examelon.core.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class AndroidPlayer(private val cache: AndroidAudioCache) : AudioPlayer {
    private var player: MediaPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loading: Job? = null
    override var isPlaying by mutableStateOf(false)
        private set

    override fun play(url: String, onCompleted: () -> Unit) {
        stop()
        isPlaying = true
        // From the device when the clip was heard or prefetched, otherwise fetched now (a clip is tens of KB), and streamed if that fails.
        loading = scope.launch { start(cache.get(url)?.path ?: url, onCompleted) }
    }

    override fun playRange(url: String, startMs: Int, endMs: Int, onCompleted: () -> Unit) {
        stop()
        isPlaying = true
        loading = scope.launch { start(cache.get(url)?.path ?: url, onCompleted, startMs, endMs) }
    }

    private fun start(source: String, onCompleted: () -> Unit, startMs: Int = 0, endMs: Int = 0) {
        val mp = MediaPlayer()
        player = mp
        fun finished() { if (player === mp) { release(); isPlaying = false } }
        try {
            mp.setDataSource(source)
            mp.setOnPreparedListener {
                if (startMs > 0) it.seekTo(startMs)
                it.start()
                // A stretch ends at its last millisecond: stop there, as if the clip had ended.
                if (endMs > startMs) scope.launch {
                    delay((endMs - startMs).toLong())
                    if (player === mp) { finished(); onCompleted() }
                }
            }
            mp.setOnCompletionListener { val mine = player === mp; finished(); if (mine) onCompleted() }
            mp.setOnErrorListener { _, _, _ -> finished(); true }
            mp.prepareAsync()
        } catch (e: Exception) {
            finished()
        }
    }

    override fun stop() {
        loading?.cancel()
        loading = null
        release()
        isPlaying = false
    }

    override fun prefetch(url: String) = cache.prefetch(url)

    private fun release() {
        player?.let { runCatching { it.release() } }
        player = null
    }
}

private class AndroidRecorder(
    private val hasPermission: () -> Boolean,
    private val requestPermission: suspend () -> Boolean,
) : AudioRecorder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var pcm: ByteArrayOutputStream? = null

    @SuppressLint("MissingPermission") // checked just above
    override suspend fun start(): Boolean {
        cancel()
        if (!hasPermission() && !requestPermission()) return false
        val minBuffer = AudioRecord.getMinBufferSize(RECORDING_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return false
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                RECORDING_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 2,
            )
        } catch (e: Exception) {
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) { record.release(); return false }
        val out = ByteArrayOutputStream()
        pcm = out
        record.startRecording()
        job = scope.launch {
            val buffer = ByteArray(minBuffer)
            try {
                while (isActive) {
                    val n = record.read(buffer, 0, buffer.size)
                    if (n > 0) out.write(buffer, 0, n) else if (n < 0) break
                }
            } finally {
                runCatching { record.stop() }
                record.release()
            }
        }
        return true
    }

    override suspend fun stop(): ByteArray? {
        val out = pcm ?: return null
        job?.cancelAndJoin()
        job = null
        pcm = null
        return withContext(Dispatchers.Default) { pcm16ToWav(out.toByteArray()) }
    }

    override fun cancel() {
        job?.cancel()
        job = null
        pcm = null
    }
}

private var sharedCache: AndroidAudioCache? = null

/** One cache per process, so the player, prefetching and Settings all see the same files. */
private fun audioCache(context: android.content.Context): AndroidAudioCache =
    sharedCache ?: synchronized(AndroidAudioCache::class) { sharedCache ?: AndroidAudioCache(context.applicationContext).also { sharedCache = it } }

@Composable
actual fun rememberAudioCache(): AudioCache {
    val context = LocalContext.current
    return remember(context) { audioCache(context) }
}

@Composable
actual fun rememberAudioPlayer(): AudioPlayer {
    val context = LocalContext.current
    val player = remember(context) { AndroidPlayer(audioCache(context)) }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}

@Composable
actual fun rememberAudioRecorder(): AudioRecorder {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.complete(granted)
        pending = null
    }
    val recorder = remember {
        AndroidRecorder(
            hasPermission = { ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED },
            requestPermission = {
                val answer = CompletableDeferred<Boolean>()
                pending = answer
                launcher.launch(Manifest.permission.RECORD_AUDIO)
                answer.await()
            },
        )
    }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    return recorder
}
