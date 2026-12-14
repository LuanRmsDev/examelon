
package app.examelon.server

import app.examelon.server.data.speech.WhisperCliTranscriber
import app.examelon.server.domain.listenrepeat.WavAudio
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

    @Test
    fun aSentenceWhisperSaidTwiceIsKeptOnce() {
        val once = "It was used for baseball and football."
        assertEquals(once, WhisperCliTranscriber.collapseRepeats("$once $once"))
        assertEquals("It was used for baseball and football.", WhisperCliTranscriber.collapseRepeats("It was used for baseball and football. it was used for Baseball and football"))
        assertEquals("go home", WhisperCliTranscriber.collapseRepeats("go home go home go home"))
    }

    @Test
    fun otherTranscriptsAreLeftAlone() {
        assertEquals("It was used for baseball and football.", WhisperCliTranscriber.collapseRepeats("It was used for baseball and football."))
        assertEquals("", WhisperCliTranscriber.collapseRepeats(""))
        // one word said twice is not a repeated sentence, and a different second half is not a repeat
        assertEquals("no no", WhisperCliTranscriber.collapseRepeats("no no"))
        assertEquals("the cat sat the dog sat", WhisperCliTranscriber.collapseRepeats("the cat sat the dog sat"))
        assertEquals("I like it very much I like it", WhisperCliTranscriber.collapseRepeats("I like it very much I like it"))
    }

    @Test
    fun countsLongSilencesInsideSpeechAsPauses() {
        val audio = WavAudio(tone(1.0) + quiet(1.0) + tone(1.0) + quiet(0.3) + tone(1.0) + quiet(2.5) + tone(0.5), rate)
        val (count, longest) = audio.pauses(minPauseMs = 700)
        assertEquals(2, count, "the 0.3 s gap is a breath, not a pause")
        assertTrue(longest in 2_400..2_600, "longest was $longest")
    }

    @Test
    fun theQuietAroundAnAnswerIsNotAPause() {
        val trimmed = WavAudio(quiet(3.0) + tone(2.0) + quiet(3.0), rate).trimmed()
        assertEquals(0 to 0, trimmed.pauses())
        assertEquals(0 to 0, WavAudio(ShortArray(0), rate).pauses())
    }
}
