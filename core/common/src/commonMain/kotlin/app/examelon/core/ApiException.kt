package app.examelon.core

/**
 * A call to the Examelon server failed. The message is written for the learner and can be shown as it is.
 * [status] is the HTTP status when the server answered (401 means the saved sign-in is no longer accepted), null when it did not.
 */
class ApiException(message: String, val status: Int? = null) : Exception(message) {
    /** The server no longer accepts this sign-in (it ended, was revoked, or the account is gone): signing in again is the only way on. */
    val sessionEnded: Boolean get() = status == 401

    /** The free plan does not allow this (403: a retake is Premium) or today's free allowance is used up (429). Trying again changes nothing. */
    val planLimit: Boolean get() = status == 403 || status == 429
}
