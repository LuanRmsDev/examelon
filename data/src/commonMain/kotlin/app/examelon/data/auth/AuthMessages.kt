package app.examelon.data.auth

import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException

/** Turns a Supabase or network failure into something a learner can act on. */
fun Throwable.authMessage(): String = when (this) {
    is AuthRestException -> when (errorCode) {
        AuthErrorCode.InvalidCredentials -> "Wrong email or password."
        AuthErrorCode.EmailNotConfirmed -> "Confirm your email first. Check your inbox for the link."
        AuthErrorCode.UserAlreadyExists, AuthErrorCode.EmailExists -> "An account with this email already exists. Sign in instead."
        AuthErrorCode.WeakPassword -> "Choose a stronger password."
        AuthErrorCode.EmailAddressInvalid -> "That email address can't be used."
        AuthErrorCode.OverEmailSendRateLimit, AuthErrorCode.OverRequestRateLimit -> "Too many attempts. Wait a minute and try again."
        else -> "Something went wrong. Try again."
    }
    is HttpRequestException, is HttpRequestTimeoutException -> "Can't reach Examelon. Check your connection."
    else -> "Something went wrong. Try again."
}
