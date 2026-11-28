@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.examelon.audio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSLock
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

/** MP3s in the app's Caches folder. Never trimmed silently: when [limitBytes] would be passed, the learner is asked first. */
internal object IosAudioCache : AudioCache {
    private val limitBytes = AUDIO_CACHE_LIMIT_BYTES
    private val fm = NSFileManager.defaultManager
    private val dir: String = run {
        val base = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
        "$base/clips".also { fm.createDirectoryAtPath(it, withIntermediateDirectories = true, attributes = null, error = null) }
    }
    private val inFlight = mutableSetOf<String>()
    private val lock = NSLock()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override var needsSpace by mutableStateOf(false)
        private set
    private var declined = false

    /** A file name that is safe for any URL: its characters, with the rest replaced. */
    private fun path(url: String) = "$dir/" + url.map { if (it.isLetterOrDigit() || it == '.' || it == '-') it else '_' }.joinToString("").takeLast(120) + ".mp3"

    /** The stored file path, downloading first when needed. Null when it cannot be had: the caller streams instead. */
    suspend fun get(url: String): String? = withContext(Dispatchers.Default) {
        val file = path(url)
        if (fm.fileExistsAtPath(file)) { touch(file); file } else download(url, file)
    }

    override fun prefetch(url: String) {
        val file = path(url)
        if (fm.fileExistsAtPath(file)) return
        scope.launch { download(url, file) }
    }

    private fun download(url: String, file: String): String? {
        // Two requests for the same clip (a prefetch and a play) share one download.
        val mine = lock.withLock { inFlight.add(file) }
        if (!mine) return null
        try {
            val data = NSURL.URLWithString(url)?.let { NSData.dataWithContentsOfURL(it) } ?: return null
            if (data.length.toLong() == 0L) return null
            if (entries().sumOf { it.size } + data.length.toLong() > limitBytes) {
                // Full: keep what is there, stream this clip, and ask the learner whether we may make room.
                if (!declined) needsSpace = true
                return null
            }
            if (!data.writeToFile(file, atomically = true)) return null
            return file
        } finally { lock.withLock { inFlight.remove(file) } }
    }

    private fun touch(file: String) {
        fm.setAttributes(mapOf(NSFileModificationDate to NSDate()), ofItemAtPath = file, error = null)
    }

    private class Entry(val path: String, val size: Long, val modified: Double)

    private fun entries(): List<Entry> =
        (fm.contentsOfDirectoryAtPath(dir, error = null) as? List<*>).orEmpty().mapNotNull { name ->
            val p = "$dir/$name"
            val attrs = fm.attributesOfItemAtPath(p, error = null) ?: return@mapNotNull null
            Entry(p, (attrs[NSFileSize] as? NSNumber)?.longLongValue ?: 0L, (attrs[NSFileModificationDate] as? NSDate)?.timeIntervalSince1970 ?: 0.0)
        }

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.Default) { entries().sumOf { it.size } }

    override suspend fun freeSpace() = withContext(Dispatchers.Default) {
        entries().forEach { fm.removeItemAtPath(it.path, error = null) }
        needsSpace = false
    }

    override fun notNow() { declined = true; needsSpace = false }
}

private inline fun <T> NSLock.withLock(block: () -> T): T { lock(); try { return block() } finally { unlock() } }
