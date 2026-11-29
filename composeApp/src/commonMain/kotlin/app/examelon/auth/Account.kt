package app.examelon.auth

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Who is signed in, as far as we know. The name is optional: sign-up only asks for an email and password. */
data class Account(val name: String?, val email: String?) {
    val firstName: String? get() = name?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() }
}

fun UserInfo?.toAccount(): Account {
    val meta = this?.userMetadata
    val name = (meta?.get("full_name") ?: meta?.get("name"))?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
    return Account(name?.takeIf { it.isNotBlank() }, this?.email)
}

fun currentAccount(): Account = supabase.auth.currentUserOrNull().toAccount()

/**
 * Permanently deletes the signed-in account (the `delete_own_account` database function, see migration V5), then
 * forgets the session on this device so the app returns to Sign in. Throws if the server refused or is unreachable,
 * and in that case the account is still there.
 */
suspend fun deleteOwnAccount() {
    supabase.postgrest.rpc("delete_own_account")
    // The user no longer exists, so a server-side sign-out would fail: just drop the local session.
    supabase.auth.clearSession()
}
