package app.examelon.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.examelon.AppConfig
import app.examelon.shared.auth.CredentialsError
import app.examelon.shared.auth.MIN_PASSWORD_LENGTH
import app.examelon.shared.auth.validateCredentials
import app.examelon.ui.components.AlertMark
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.ExamelonLogo
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// TODO: move strings to resources (i18n-ready, decision 3).

/** Email and password sign-in and sign-up: centered logo, two fields, one action. Google and Apple buttons come later. */
@Composable
fun AuthScreen() {
    val c = Examelon.colors
    val focus = LocalFocusManager.current

    var isSignUp by remember { mutableStateOf(false) }
    // The "Forgot password?" step: only an email field, and a link is sent to it.
    var isForgot by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fieldErrors by remember { mutableStateOf(emptyList<CredentialsError>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (loading) return
        error = null
        notice = null
        fieldErrors = validateCredentials(email, if (isForgot) "-" else password, isSignUp && !isForgot)
        if (fieldErrors.isNotEmpty()) return
        val address = email.trim()
        loading = true
        scope.launch {
            try {
                if (isForgot) {
                    supabase.auth.resetPasswordForEmail(address, redirectUrl = AppConfig.PASSWORD_RESET_URL)
                    // Same answer whether or not the address has an account, so this can't be used to find out who does.
                    notice = "If $address has an Examelon account, we sent a link to reset the password. It works for an hour."
                } else if (isSignUp) {
                    supabase.auth.signUpWith(Email, redirectUrl = AppConfig.EMAIL_CONFIRMED_URL) {
                        this.email = address
                        this.password = password
                    }
                    // With email confirmation on, sign-up returns no session until the link is clicked.
                    if (supabase.auth.currentSessionOrNull() == null) {
                        notice = "Check your inbox at $address and tap the link to confirm your account. Then sign in."
                        isSignUp = false
                        password = ""
                    }
                } else {
                    supabase.auth.signInWith(Email) {
                        this.email = address
                        this.password = password
                    }
                }
                // On success the session status changes and App() shows the signed-in screen.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = e.authMessage()
            } finally {
                loading = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(c.canvas)) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(horizontal = Space.s5, vertical = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s3),
            ) {
                ExamelonLogo(height = 32.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(Space.s8))

                val emailError = fieldErrors.firstOrNull { it == CredentialsError.EmailMissing || it == CredentialsError.EmailInvalid }
                if (isForgot) {
                    Text("Reset your password", style = Examelon.type.heading2, color = c.ink)
                    Text("Enter the email you signed up with and we'll send you a link to choose a new password.", style = Examelon.type.body, color = c.inkMuted)
                }
                ExTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "Email",
                    labelInside = true,
                    error = emailError?.message(),
                    enabled = !loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = if (isForgot) ImeAction.Done else ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { submit() }),
                )

                if (!isForgot) {
                    val passwordError = fieldErrors.firstOrNull { it == CredentialsError.PasswordMissing || it == CredentialsError.PasswordTooShort }
                    ExTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password",
                        labelInside = true,
                        error = passwordError?.message(),
                        enabled = !loading,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                    )

                    if (isSignUp && passwordError == null) {
                        Text("Use at least $MIN_PASSWORD_LENGTH characters.", style = Examelon.type.caption, color = c.inkSubtle)
                    }
                    if (!isSignUp) {
                        QuietAction(
                            text = "Forgot password?",
                            onClick = { fieldErrors = emptyList(); error = null; notice = null; isForgot = true },
                            enabled = !loading,
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                }

                Banner(error, isError = true)
                Banner(notice, isError = false)

                Spacer(Modifier.height(Space.s1))
                PrimaryButton(text = if (isForgot) "Send reset link" else if (isSignUp) "Create account" else "Sign in", onClick = ::submit, loading = loading)
                QuietAction(
                    text = if (isForgot) "Back to sign in" else if (isSignUp) "Have an account? Sign in" else "New to Examelon? Create account",
                    onClick = {
                        if (isForgot) isForgot = false else isSignUp = !isSignUp
                        fieldErrors = emptyList()
                        error = null
                        notice = null
                    },
                    enabled = !loading,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/** A short status message above the primary action. Carries an icon and words, never color alone. */
@Composable
private fun Banner(message: String?, isError: Boolean) {
    val c = Examelon.colors
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(200)) + expandVertically(tween(200)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
    ) {
        // Keep the last message on screen while the exit animation runs.
        val shown = remember { mutableStateOf("") }
        if (message != null) shown.value = message
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (isError) c.dangerSoft else c.brandSoft, RoundedCornerShape(Radius.md))
                .padding(Space.s3)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            val ink = if (isError) c.danger else c.onBrandSoft
            if (isError) AlertMark(ink, Modifier.padding(top = 3.dp)) else CheckMark(ink, Modifier.padding(top = 3.dp))
            Text(shown.value, style = Examelon.type.body, color = ink)
        }
    }
}

@Composable
private fun CheckMark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(16.dp)) {
        val w = 1.75.dp.toPx()
        drawCircle(color, radius = size.minDimension / 2 - w / 2, style = Stroke(w))
        val check = Path().apply {
            moveTo(size.width * 0.29f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.66f)
            lineTo(size.width * 0.72f, size.height * 0.36f)
        }
        drawPath(check, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
