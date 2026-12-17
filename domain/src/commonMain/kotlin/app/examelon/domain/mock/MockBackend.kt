package app.examelon.domain.mock

import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockChecked
import app.examelon.shared.api.MockExamList
import app.examelon.shared.api.MockResult
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSession
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.MockSubmitted

/** What a mock test needs from the server. A fake stands in for it in tests. */
interface MockBackend {
    suspend fun exams(): MockExamList

    /** Starts a test. It counts as the day's test from here, so call it only when the learner chose to start. No questions yet. */
    suspend fun start(exam: String): MockSession

    /** Starts section [section]: the server hands out its questions and starts its clock. Again while it is open, it hands out the stage in progress. */
    suspend fun startSection(sessionId: String, section: Int): MockSectionStart

    /** The answers of the stage in progress. An adaptive section's first stage answers with the second. */
    suspend fun submit(sessionId: String, section: Int, request: MockSubmit): MockSubmitted

    /** Marks one choice of a block marked as it goes. The choice is fixed from then on; the answer says whether it was right and which was. */
    suspend fun check(sessionId: String, section: Int, request: MockCheck): MockChecked

    /** Sends the recording (16 kHz mono WAV) of speaking question [index]. It is kept with the test; no score comes back. */
    suspend fun speak(sessionId: String, index: Int, wav: ByteArray)

    /** Ends the test and gives the result on the exam's scale. */
    suspend fun finish(sessionId: String): MockResult
}
