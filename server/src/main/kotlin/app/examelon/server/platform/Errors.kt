package app.examelon.server.platform

import kotlinx.serialization.Serializable

/** The one error shape every endpoint answers with. */
@Serializable
data class ApiError(val error: String)

/**
 * What a service says when it refuses or fails, without knowing about HTTP. One handler in `Application.kt` turns each
 * kind into a status and an [ApiError]. The message is written for the person using the app and is sent as it is,
 * so it must never carry internals.
 */
sealed class DomainException(message: String) : Exception(message)

/** The thing asked for does not exist (or is not available to this caller). 404. */
class NotFound(message: String) : DomainException(message)

/** The request is well-formed JSON but not acceptable. 400. */
class InvalidInput(message: String) : DomainException(message)

/** Our own data is in a state we cannot serve (for example content missing a part). 500, with a fixed safe message. */
class ServerProblem(message: String) : DomainException(message)
