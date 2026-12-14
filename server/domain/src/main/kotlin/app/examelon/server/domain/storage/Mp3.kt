package app.examelon.server.domain.storage

/**
 * Reads just enough of an MP3 to trust an upload: that it really is MPEG audio, Layer III, and how long it plays.
 * The duration is worked out from the frames, so it never depends on what the browser claims.
 */
object Mp3 {
    private val BITRATES_V1 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
    private val BITRATES_V2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
    private val RATES_V1 = intArrayOf(44100, 48000, 32000)
    private val RATES_V2 = intArrayOf(22050, 24000, 16000)
    private val RATES_V25 = intArrayOf(11025, 12000, 8000)

    /** Playing time in milliseconds, or null when this is not a clean Layer III file. */
    fun durationMs(bytes: ByteArray): Int? {
        var pos = id3v2Length(bytes)
        val end = bytes.size - id3v1Length(bytes)
        var frames = 0
        var samples = 0L
        var rate = 0
        var skipped = 0
        while (pos + 4 <= end) {
            val header = frameHeader(bytes, pos)
            if (header == null || pos + header.length > end) {
                // Resynchronise, but a file that is mostly junk is not an MP3 worth keeping.
                pos++; skipped++
                if (skipped > bytes.size / 10 + 64) return null
                continue
            }
            if (frames > 0 && header.sampleRate != rate) return null
            rate = header.sampleRate
            samples += header.samples
            frames++
            pos += header.length
        }
        if (frames < 3 || rate == 0) return null
        return (samples * 1000 / rate).toInt()
    }

    private class Frame(val length: Int, val sampleRate: Int, val samples: Int)

    private fun frameHeader(b: ByteArray, p: Int): Frame? {
        val h = ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or
            ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)
        if (h ushr 21 != 0x7FF) return null
        val version = (h ushr 19) and 3          // 0 = MPEG 2.5, 2 = MPEG 2, 3 = MPEG 1
        val layer = (h ushr 17) and 3            // 1 = Layer III
        val bitrateIndex = (h ushr 12) and 15
        val rateIndex = (h ushr 10) and 3
        val padding = (h ushr 9) and 1
        if (version == 1 || layer != 1 || bitrateIndex == 0 || bitrateIndex == 15 || rateIndex == 3) return null
        val v1 = version == 3
        val bitrate = (if (v1) BITRATES_V1 else BITRATES_V2)[bitrateIndex] * 1000
        val rate = (if (v1) RATES_V1 else if (version == 2) RATES_V2 else RATES_V25)[rateIndex]
        val samples = if (v1) 1152 else 576
        val length = (if (v1) 144 else 72) * bitrate / rate + padding
        return Frame(length, rate, samples)
    }

    private fun id3v2Length(b: ByteArray): Int {
        if (b.size < 10 || b[0] != 'I'.code.toByte() || b[1] != 'D'.code.toByte() || b[2] != '3'.code.toByte()) return 0
        val size = ((b[6].toInt() and 0x7F) shl 21) or ((b[7].toInt() and 0x7F) shl 14) or ((b[8].toInt() and 0x7F) shl 7) or (b[9].toInt() and 0x7F)
        return 10 + size
    }

    private fun id3v1Length(b: ByteArray): Int =
        if (b.size >= 128 && b[b.size - 128] == 'T'.code.toByte() && b[b.size - 127] == 'A'.code.toByte() && b[b.size - 126] == 'G'.code.toByte()) 128 else 0
}
