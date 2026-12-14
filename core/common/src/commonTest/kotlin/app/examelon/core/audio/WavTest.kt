package app.examelon.core.audio

import kotlin.test.Test
import kotlin.test.assertEquals

class WavTest {
    @Test
    fun headerDescribes16kMono16BitPcm() {
        val wav = pcm16ToWav(ByteArray(100))
        assertEquals(144, wav.size)
        assertEquals("RIFF", wav.decodeToString(0, 4))
        assertEquals("WAVE", wav.decodeToString(8, 12))
        assertEquals("data", wav.decodeToString(36, 40))
        assertEquals(100, wav[40].toInt()) // data length, little-endian
        assertEquals(16_000 and 0xFF, wav[24].toInt() and 0xFF)
        assertEquals(16_000 shr 8, wav[25].toInt() and 0xFF)
    }

    private fun wavOf(vararg samples: Int) = pcm16ToWav(ByteArray(samples.size * 2).also { b ->
        samples.forEachIndexed { i, v -> b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() }
    })

    @Test
    fun aRecordingOfPureSilenceIsSilent() = assertEquals(true, isSilentWav(wavOf(0, 0, 0, 0)))

    @Test
    fun faintHissIsStillSilent() = assertEquals(true, isSilentWav(wavOf(90, -120, 60, -150)))

    @Test
    fun quietSpeechIsNotSilent() = assertEquals(false, isSilentWav(wavOf(0, 1500, -2000, 300)))

    @Test
    fun aNegativePeakCounts() = assertEquals(false, isSilentWav(wavOf(0, 0, -4000, 0)))

    @Test
    fun anEmptyRecordingIsSilent() = assertEquals(true, isSilentWav(pcm16ToWav(ByteArray(0))))
}
