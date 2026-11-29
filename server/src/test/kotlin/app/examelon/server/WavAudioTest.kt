package app.examelon.server

import app.examelon.server.listenrepeat.WavAudio
import app.examelon.server.listenrepeat.WhisperCliTranscriber
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WavAudioTest {
    private val rate = 16_000

    private fun quiet(seconds: Double) = ShortArray((seconds * rate).toInt()) { 0 }
    private fun tone(seconds: Double) = ShortArray((seconds * rate).toInt()) { (8000 * sin(2 * PI * 440 * it / rate)).toInt().toShort() }

    @Test
    fun roundTripsThroughAWavFile() {
        val audio = WavAudio(tone(0.5), rate)
        val back = assertNotNull(WavAudio.parse(audio.toWav()))
        assertEquals(rate, back.sampleRate)
        assertContentEquals(audio.samples, back.samples)
    }

    @Test
    fun trimsTheQuietAroundSpeechButKeepsAMargin() {
        val audio = WavAudio(quiet(2.0) + tone(1.0) + quiet(3.0), rate)
        val trimmed = audio.trimmed(paddingMs = 250)
        assertEquals(1.5, trimmed.seconds, 0.05) // 1 s of tone and 250 ms either side
    }

    @Test
    fun aRecordingWithNoSpeechTrimsToNothing() {
        assertEquals(0, WavAudio(quiet(3.0), rate).trimmed().samples.size)
    }

    @Test
    fun hissBelowTheFloorIsNotSpeech() {
        val hiss = ShortArray(rate) { if (it % 2 == 0) 120 else (-120).toShort() }
        assertEquals(0, WavAudio(hiss, rate).trimmed().samples.size)
    }

    @Test
    fun readsAWavThatHasExtraChunksBeforeTheData() {
        val plain = WavAudio(tone(0.2), rate).toWav()
        val extra = byteArrayOf('L'.code.toByte(), 'I'.code.toByte(), 'S'.code.toByte(), 'T'.code.toByte(), 4, 0, 0, 0, 1, 2, 3, 4)
        val withExtra = plain.copyOfRange(0, 36) + extra + plain.copyOfRange(36, plain.size)
        assertEquals(tone(0.2).size, assertNotNull(WavAudio.parse(withExtra)).samples.size)
    }

    @Test
    fun refusesWhatIsNotMono16BitPcm() {
        val stereo = WavAudio(tone(0.2), rate).toWav().also { it[22] = 2 }
        assertNull(WavAudio.parse(stereo))
        assertNull(WavAudio.parse(ByteArray(10)))
    }

    @Test
    fun audioContextFollowsTheLengthWithinWhispersLimits() {
        assertEquals(256, WhisperCliTranscriber.audioContext(0.5))
        assertEquals(300, WhisperCliTranscriber.audioContext(3.0)) // 150 frames + 150 spare
        assertEquals(1500, WhisperCliTranscriber.audioContext(40.0))
    }

    @Test
    fun theCommandCarriesTheContextAndThreads() {
        val args = WhisperCliTranscriber("whisper-cli", "/m.bin", threads = 3).arguments("/a.wav", 3.0)
        assertTrue(args.zipWithNext().contains("-ac" to "300"))
        assertTrue(args.zipWithNext().contains("-t" to "3"))
        assertTrue("-ac" !in WhisperCliTranscriber("whisper-cli", "/m.bin").arguments("/a.wav", null))
    }
}
