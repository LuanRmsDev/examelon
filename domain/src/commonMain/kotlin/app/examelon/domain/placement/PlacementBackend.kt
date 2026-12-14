package app.examelon.domain.placement

import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSubmit

/** What the placement test needs from the server. A fake stands in for it in tests. */
interface PlacementBackend {
    /** Builds the test. It counts as the day's test from here, so call it only when the learner chose to start. */
    suspend fun start(): PlacementSession
    suspend fun submit(sessionId: String, request: PlacementSubmit): PlacementResult

    /** Sends the recording (16 kHz mono WAV) of speaking question [index]. It is kept with the test; no score comes back. */
    suspend fun speak(sessionId: String, index: Int, wav: ByteArray)
}
