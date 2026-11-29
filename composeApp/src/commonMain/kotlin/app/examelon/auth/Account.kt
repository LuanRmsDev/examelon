package app.examelon.auth

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserInfo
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
