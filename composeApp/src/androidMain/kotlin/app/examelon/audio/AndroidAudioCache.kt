package app.examelon.audio

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** MP3s in the app's cache folder. Never trimmed silently: when [limitBytes] would be passed, the learner is asked first. */
internal class AndroidAudioCache(context: Context, private val limitBytes: Long = AUDIO_CACHE_LIMIT_BYTES) : AudioCache {
    private val dir = File(context.cacheDir, "clips").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = HashSet<String>()
    private val lock = Any()

    override var needsSpace by mutableStateOf(false)
        private set
    @Volatile private var declined = false

    private fun fileFor(url: String) =
        File(dir, MessageDigest.getInstance("SHA-256").digest(url.encodeToByteArray()).joinToString("") { "%02x".format(it) } + ".mp3")

    /** The stored file, downloading it first when needed. Null when it cannot be had (offline): the caller streams instead. */
    suspend fun get(url: String): File? = withContext(Dispatchers.IO) {
        val file = fileFor(url)
        if (file.exists() && file.length() > 0) { file.setLastModified(System.currentTimeMillis()); return@withContext file }
        download(url, file)
    }

    override fun prefetch(url: String) {
        val file = fileFor(url)
        if (file.exists()) return
        scope.launch { download(url, file) }
    }

    private fun download(url: String, file: File): File? {
        // Two requests for the same clip (a prefetch and a play) share one download.
        val mine = synchronized(lock) { inFlight.add(file.name) }
        if (!mine) return null
        val part = File(dir, file.name + ".part")
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000; conn.readTimeout = 15_000
            try {
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            } finally { conn.disconnect() }
            if (part.length() == 0L) return null
            if (usedBytes() + part.length() > limitBytes) {
                // Full: keep what is there, stream this clip, and ask the learner whether we may make room.
                if (!declined) needsSpace = true
                return null
            }
            if (!part.renameTo(file)) return null
            return file
        } catch (e: Exception) {
            return null
        } finally {
            part.delete()
            synchronized(lock) { inFlight.remove(file.name) }
        }
    }

    private fun usedBytes() = dir.listFiles { f -> f.name.endsWith(".mp3") }?.sumOf { it.length() } ?: 0L

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.listFiles()?.sumOf { it.length() } ?: 0L }

    override suspend fun freeSpace() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
        needsSpace = false
    }

    override fun notNow() { declined = true; needsSpace = false }
}
