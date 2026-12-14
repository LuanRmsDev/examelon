package app.examelon.server.core

/**
 * Whether the login session a token belongs to still exists. A signed token stays valid until it expires (up to an
 * hour), so without this a deleted or signed-out account could keep calling the API until then.
 */
fun interface SessionCheck {
    fun isActive(sessionId: String): Boolean
}
