package app.examelon.core.audio

/** Wraps raw little-endian 16-bit mono PCM in a 44-byte WAV header. */
fun pcm16ToWav(pcm: ByteArray, sampleRate: Int = RECORDING_SAMPLE_RATE): ByteArray {
    val out = ByteArray(44 + pcm.size)
    fun str(at: Int, s: String) = s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
    fun int32(at: Int, v: Int) = repeat(4) { out[at + it] = (v shr (8 * it)).toByte() }
    fun int16(at: Int, v: Int) = repeat(2) { out[at + it] = (v shr (8 * it)).toByte() }
    str(0, "RIFF"); int32(4, 36 + pcm.size); str(8, "WAVE")
    str(12, "fmt "); int32(16, 16); int16(20, 1); int16(22, 1)
    int32(24, sampleRate); int32(28, sampleRate * 2); int16(32, 2); int16(34, 16)
    str(36, "data"); int32(40, pcm.size)
    pcm.copyInto(out, 44)
    return out
}

/** Recordings whose loudest sample is below this carry no sound at all: a muted or unconnected microphone. About 0.6% of full scale. */
private const val SILENT_PEAK = 200

/** True when the recording is silence, so there is nothing for the server to hear and no reason to upload it. */
fun isSilentWav(wav: ByteArray): Boolean {
    var peak = 0
    var i = 44 // after the standard header; a longer header only adds a little silence to the front
    while (i + 1 < wav.size) {
        val sample = (wav[i].toInt() and 0xFF) or (wav[i + 1].toInt() shl 8) // signed 16-bit, little-endian
        val magnitude = if (sample < 0) -sample else sample
        if (magnitude > peak) { peak = magnitude; if (peak >= SILENT_PEAK) return false }
        i += 2
    }
    return true
}
