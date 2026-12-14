package app.examelon.feature.auth

import app.examelon.shared.auth.CredentialsError
import app.examelon.shared.auth.MIN_PASSWORD_LENGTH

fun CredentialsError.message(): String = when (this) {
    CredentialsError.EmailMissing -> "Enter your email."
    CredentialsError.EmailInvalid -> "That email doesn't look right."
    CredentialsError.PasswordMissing -> "Enter your password."
    CredentialsError.PasswordTooShort -> "Use at least $MIN_PASSWORD_LENGTH characters."
}
