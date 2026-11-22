package app.examelon.audio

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
