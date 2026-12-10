package app.examelon.server.listenrepeat

import kotlin.math.abs
import kotlin.math.max

/** The PCM inside a 16 kHz mono 16-bit WAV, and what the speech recognizer needs to know about it. */
internal class WavAudio(val samples: ShortArray, val sampleRate: Int) {
    val seconds: Double get() = samples.size.toDouble() / sampleRate

    /**
     * Drops the silence before and after the speech, keeping [paddingMs] on each side so word edges survive.
     * Whisper's cost grows with the length it is given, and learners leave a second or two of quiet either side.
     * Returns an empty clip when nothing rises above the noise: there is nothing to recognize.
     */
    fun trimmed(paddingMs: Int = 250): WavAudio {
        val frame = sampleRate / 50 // 20 ms
        val frames = samples.size / frame
        if (frames == 0) return WavAudio(ShortArray(0), sampleRate)
        val energy = IntArray(frames) { f ->
            var peak = 0
            for (i in f * frame until (f + 1) * frame) peak = max(peak, abs(samples[i].toInt()))
            peak
        }
        // Relative to the loudest part, with a floor so a quiet room's hiss is not mistaken for speech.
        val threshold = max(SPEECH_FLOOR, energy.max() / 10)
        val first = energy.indexOfFirst { it >= threshold }
        if (first < 0) return WavAudio(ShortArray(0), sampleRate)
        val last = energy.indexOfLast { it >= threshold }
        val pad = paddingMs / 20
        val from = max(0, first - pad) * frame
        val to = minOf(frames, last + 1 + pad) * frame
        return WavAudio(samples.copyOfRange(from, to), sampleRate)
    }

    /**
     * Silences of at least [minPauseMs] between stretches of speech, as (how many, the longest in ms).
     * Call it on [trimmed] audio: the quiet before and after the answer is not a pause.
     */
    fun pauses(minPauseMs: Int = 700): Pair<Int, Int> {
        val frame = sampleRate / 50 // 20 ms
        val frames = samples.size / frame
        if (frames == 0) return 0 to 0
        val energy = IntArray(frames) { f ->
            var peak = 0
            for (i in f * frame until (f + 1) * frame) peak = max(peak, abs(samples[i].toInt()))
            peak
        }
        val threshold = max(SPEECH_FLOOR, energy.max() / 10)
        val minFrames = minPauseMs / 20
        var count = 0
        var longest = 0
        var run = 0
        for (loud in energy.map { it >= threshold }) {
            if (loud) {
                if (run >= minFrames) { count++; longest = max(longest, run * 20) }
                run = 0
            } else run++
        }
        // A silence still running at the end is trailing quiet, not a pause.
        return count to longest
    }

    fun toWav(): ByteArray {
        val data = samples.size * 2
        val out = ByteArray(44 + data)
        fun int32(at: Int, v: Int) { for (i in 0..3) out[at + i] = (v shr (8 * i)).toByte() }
        fun int16(at: Int, v: Int) { out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte() }
        "RIFF".encodeToByteArray().copyInto(out, 0); int32(4, 36 + data)
        "WAVEfmt ".encodeToByteArray().copyInto(out, 8); int32(16, 16); int16(20, 1); int16(22, 1)
        int32(24, sampleRate); int32(28, sampleRate * 2); int16(32, 2); int16(34, 16)
        "data".encodeToByteArray().copyInto(out, 36); int32(40, data)
        samples.forEachIndexed { i, s -> int16(44 + i * 2, s.toInt()) }
        return out
    }

    companion object {
        /** Frames quieter than this peak are treated as silence (about 1% of full scale). */
        private const val SPEECH_FLOOR = 300

        /** Reads a PCM WAV by walking its chunks (some recorders add extra ones), or null when it is not 16-bit mono PCM. */
        fun parse(wav: ByteArray): WavAudio? {
            if (wav.size < 44) return null
            fun int16(at: Int) = (wav[at].toInt() and 0xFF) or ((wav[at + 1].toInt() and 0xFF) shl 8)
            fun int32(at: Int) = int16(at) or (int16(at + 2) shl 16)
            var at = 12
            var rate = 0
            var ok = false
            while (at + 8 <= wav.size) {
                val id = wav.decodeToString(at, at + 4)
                val size = int32(at + 4)
                val body = at + 8
                if (id == "fmt " && body + 16 <= wav.size) {
                    ok = int16(body) == 1 && int16(body + 2) == 1 && int16(body + 14) == 16
                    rate = int32(body + 4)
                } else if (id == "data") {
                    if (!ok || rate <= 0) return null
                    // A recorder that streams may leave the size as 0 or too big: take what is there.
                    val end = if (size <= 0 || body + size > wav.size) wav.size else body + size
                    val count = (end - body) / 2
                    return WavAudio(ShortArray(count) { i -> int16(body + i * 2).toShort() }, rate)
                }
                if (size < 0) return null
                at = body + size + (size and 1)
            }
            return null
        }
    }
}
