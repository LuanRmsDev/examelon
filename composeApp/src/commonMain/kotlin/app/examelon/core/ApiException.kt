package app.examelon.core

/** A call to the Examelon server failed. The message is written for the learner and can be shown as it is. */
class ApiException(message: String) : Exception(message)
