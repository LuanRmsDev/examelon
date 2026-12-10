package app.examelon.server.listenrepeat

import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/** Turns a recording (16 kHz mono WAV) into the English text that was said. */
fun interface Transcriber {
    /** Returns the recognized text (empty when nothing intelligible was said). */
    fun transcribe(wav: ByteArray): String
}

class TranscriptionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Runs a local [whisper.cpp](https://github.com/ggml-org/whisper.cpp) `whisper-cli`. Free, offline, no API key.
 *
 * Settings: `WHISPER_MODEL` (path to a ggml model such as `ggml-base.en.bin`, required) and
 * `WHISPER_CLI` (executable, default `whisper-cli`).
 */
class WhisperCliTranscriber(
    private val executable: String,
    private val modelPath: String,
    private val timeoutSeconds: Long = 30,
    private val threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 8),
) : Transcriber {
    override fun transcribe(wav: ByteArray): String {
        // Cut the quiet either side of the speech; whisper's time depends on the length it is given.
        val audio = WavAudio.parse(wav)?.trimmed()
        if (audio != null && audio.samples.isEmpty()) return ""
        val input = audio?.toWav() ?: wav
        val file = Files.createTempFile("examelon-attempt-", ".wav")
        try {
            Files.write(file, input)
            val process = try {
                // -nt: no timestamps, -np: print only the result, -l en: the exercises are English.
                ProcessBuilder(arguments(file.toString(), audio?.seconds))
                    .redirectErrorStream(false)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            } catch (e: java.io.IOException) {
                throw TranscriptionException("Could not start '$executable'. Is whisper.cpp installed?", e)
            }
            // Read before waiting so a full pipe cannot block the process.
            val output = process.inputStream.bufferedReader().readText()
            if (!process.waitFor(timeoutFor(audio?.seconds), TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw TranscriptionException("Speech recognition timed out")
            }
            if (process.exitValue() != 0) throw TranscriptionException("whisper-cli exited with ${process.exitValue()}")
            return collapseRepeats(clean(output))
        } finally {
            Files.deleteIfExists(file)
        }
    }

    /** Short clips get the base limit; a long answer (Speaking, up to two minutes) gets time in proportion to its length. */
    private fun timeoutFor(seconds: Double?): Long =
        if (seconds == null || seconds <= LONG_AUDIO_SECONDS) timeoutSeconds else maxOf(timeoutSeconds, (seconds * 1.5).toLong() + 30)

    /** `-nt`: no timestamps, `-np`: print only the result, `-l en`: the exercises are English. */
    internal fun arguments(file: String, seconds: Double?): List<String> = buildList {
        addAll(listOf(executable, "-m", modelPath, "-f", file, "-l", "en", "-nt", "-np", "-t", threads.toString()))
        // Whisper encodes a padded 30 s window by default, however short the clip. Telling it the real length is
        // several times faster with the same words out.
        if (seconds != null) addAll(listOf("-ac", audioContext(seconds).toString()))
    }

    companion object {
        private val log = LoggerFactory.getLogger(WhisperCliTranscriber::class.java)
        private const val LONG_AUDIO_SECONDS = 15.0

        /** Whisper's encoder works in 50 frames per second, to at most 1500 (30 s). Keeps 3 s spare and never goes under 256. */
        internal fun audioContext(seconds: Double): Int = (kotlin.math.ceil(seconds * 50).toInt() + 150).coerceIn(256, 1500)

        /** Null when `WHISPER_MODEL` is not set. */
        fun fromEnv(): Transcriber? {
            val model = System.getenv("WHISPER_MODEL")?.takeIf { it.isNotBlank() }
            if (model == null) {
                log.warn("WHISPER_MODEL is not set: speaking attempts will be rejected. See README.")
                return null
            }
            require(Files.isReadable(java.nio.file.Path.of(model))) { "WHISPER_MODEL file not found: $model" }
            return WhisperCliTranscriber(System.getenv("WHISPER_CLI")?.takeIf { it.isNotBlank() } ?: "whisper-cli", model)
        }

        /**
         * Whisper sometimes says the whole sentence again ("It was used for baseball and football. It was used for baseball
         * and football."), most often on short clips, however once it was said. When the transcript is nothing but the same
         * run of words repeated 2 to 4 times (ignoring case and punctuation), keep one. A learner who really says the
         * sentence twice is scored on one go, which is what the exercise asks for.
         */
        internal fun collapseRepeats(text: String): String {
            val words = text.split(' ').filter { it.isNotEmpty() }
            val key = words.map { w -> w.lowercase().filter { it.isLetterOrDigit() || it == '\'' } }
            for (times in 4 downTo 2) {
                if (words.size % times != 0 || words.size / times < 2) continue
                val size = words.size / times
                val first = key.subList(0, size)
                if ((1 until times).all { key.subList(it * size, (it + 1) * size) == first }) return words.subList(0, size).joinToString(" ")
            }
            return text
        }

        /** Drops whisper's non-speech markers such as `[BLANK_AUDIO]` or `(music)`. */
        internal fun clean(raw: String): String =
            raw.replace(Regex("\\[[^\\]]*]|\\([^)]*\\)|\\*[^*]*\\*"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
