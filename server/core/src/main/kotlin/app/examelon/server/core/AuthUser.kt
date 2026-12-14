package app.examelon.server.core

/** The authenticated user, available inside `authenticate(SUPABASE_AUTH)` routes. */
data class AuthUser(val id: String, val email: String?)
