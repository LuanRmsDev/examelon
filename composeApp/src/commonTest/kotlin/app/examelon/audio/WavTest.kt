package app.examelon.audio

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
}
