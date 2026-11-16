package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** The signed-in user, as the server sees them. `id` is the Supabase Auth user ID. */
@Serializable
data class MeResponse(val id: String, val email: String?)
