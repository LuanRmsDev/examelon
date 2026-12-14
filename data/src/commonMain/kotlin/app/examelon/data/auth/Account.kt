package app.examelon.data.auth

import app.examelon.domain.auth.Account
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

fun UserInfo?.toAccount(): Account {
    val meta = this?.userMetadata
    val name = (meta?.get("full_name") ?: meta?.get("name"))?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
    return Account(name?.takeIf { it.isNotBlank() }, this?.email)
}
