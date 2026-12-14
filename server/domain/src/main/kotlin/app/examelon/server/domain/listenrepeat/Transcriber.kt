package app.examelon.server.domain.listenrepeat

/** Turns a recording (16 kHz mono WAV) into the English text that was said. */
fun interface Transcriber {
    /** Returns the recognized text (empty when nothing intelligible was said). */
    fun transcribe(wav: ByteArray): String
}

class TranscriptionException(message: String, cause: Throwable? = null) : Exception(message, cause)
