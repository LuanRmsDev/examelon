package app.examelon.server.domain.admin

/** The HTTP statuses a dashboard action can answer with, as plain numbers: the domain knows nothing of Ktor. */
object AdminStatus {
    const val BadRequest = 400
    const val NotFound = 404
    const val Conflict = 409
    const val PreconditionFailed = 412
    const val PayloadTooLarge = 413
    const val InternalServerError = 500
    const val BadGateway = 502
    const val ServiceUnavailable = 503
}

/** A dashboard action that cannot be done. [status] is the HTTP status the dashboard shows with [message]. */
class AdminException(val status: Int, message: String) : Exception(message)
