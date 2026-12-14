package app.examelon.core

/**
 * A call to the Examelon server failed. The message is written for the learner and can be shown as it is.
 * [status] is the HTTP status when the server answered (401 means the saved sign-in is no longer accepted), null when it did not.
 */
class ApiException(message: String, val status: Int? = null) : Exception(message) {
    /** The server no longer accepts this sign-in (it ended, was revoked, or the account is gone): signing in again is the only way on. */
    val sessionEnded: Boolean get() = status == 401
}
