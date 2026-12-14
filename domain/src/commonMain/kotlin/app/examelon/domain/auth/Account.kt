package app.examelon.domain.auth

/** Who is signed in, as far as we know. The name is optional: sign-up only asks for an email and password. */
data class Account(val name: String?, val email: String?) {
    val firstName: String? get() = name?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() }
}
