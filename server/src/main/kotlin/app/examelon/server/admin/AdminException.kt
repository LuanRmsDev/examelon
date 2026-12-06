package app.examelon.server.admin

import io.ktor.http.HttpStatusCode

/** A refusal with the HTTP status to answer and a message that is safe to show to the admin. */
class AdminException(val status: HttpStatusCode, message: String) : Exception(message)
