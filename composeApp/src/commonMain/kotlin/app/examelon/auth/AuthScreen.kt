package app.examelon.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.examelon.shared.auth.CredentialsError
import app.examelon.shared.auth.MIN_PASSWORD_LENGTH
import app.examelon.shared.auth.validateCredentials
import app.examelon.ui.components.AlertMark
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.ExamelonLogo
import app.examelon.ui.components.LevelRamp
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SegmentedControl
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// TODO: move strings to resources (i18n-ready, decision 3).

/** Email and password sign-in and sign-up. Google and Apple buttons come later. */
@Composable
fun AuthScreen() {
    val c = Examelon.colors
    val t = Examelon.type
    val focus = LocalFocusManager.current

    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var fieldErrors by remember { mutableStateOf(emptyList<CredentialsError>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (loading) return
        error = null
        notice = null
        fieldErrors = validateCredentials(email, password, isSignUp)
        if (fieldErrors.isNotEmpty()) return
        val address = email.trim()
        loading = true
        scope.launch {
            try {
                if (isSignUp) {
                    supabase.auth.signUpWith(Email) {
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
        ) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = Space.s6, vertical = Space.s8)) {
                // Brand and promise. One display-xl per screen.
                ExamelonLogo(height = 36.dp)
                Spacer(Modifier.height(Space.s10))
                Text("Ready for\ntest day.", style = t.displayXl, color = c.ink, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(Space.s3))
                Text(
                    "One app for every English exam. Practice each skill and pick up where you left off.",
                    style = t.bodyL,
                    color = c.inkMuted,
                )
                Spacer(Modifier.height(Space.s8))
                LevelRamp()
                Spacer(Modifier.height(Space.s6))

                // The form card.
                val cardShape = RoundedCornerShape(Radius.xl)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .shadow(1.dp, cardShape, ambientColor = c.shadowKey.copy(alpha = 0.10f), spotColor = c.shadowKey.copy(alpha = 0.10f))
                        .background(c.surface, cardShape)
                        .border(1.dp, c.border, cardShape)
                        // Animate before padding so the focus ring, drawn outside controls, is not clipped.
                        .animateContentSize(tween(200))
                        .padding(Space.s5),
                    verticalArrangement = Arrangement.spacedBy(Space.s4),
                ) {
                    SegmentedControl(
                        options = listOf("Sign in", "Create account"),
                        selectedIndex = if (isSignUp) 1 else 0,
                        onSelect = {
                            isSignUp = it == 1
                            fieldErrors = emptyList()
                            error = null
                            notice = null
                        },
                        enabled = !loading,
                    )

                    val emailError = fieldErrors.firstOrNull { it == CredentialsError.EmailMissing || it == CredentialsError.EmailInvalid }
                    ExTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = "Email",
                        error = emailError?.message(),
                        enabled = !loading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                    )

                    val passwordError = fieldErrors.firstOrNull { it == CredentialsError.PasswordMissing || it == CredentialsError.PasswordTooShort }
                    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                        ExTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Password",
                            error = passwordError?.message(),
                            enabled = !loading,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            trailing = { QuietAction(if (showPassword) "Hide" else "Show", { showPassword = !showPassword }, enabled = !loading) },
                        )
                        if (isSignUp && passwordError == null) {
                            Text("Use at least $MIN_PASSWORD_LENGTH characters.", style = t.caption, color = c.inkSubtle)
                        }
                    }

                    Banner(error, kind = BannerKind.Error)
                    Banner(notice, kind = BannerKind.Notice)

                    PrimaryButton(
                        text = if (isSignUp) "Create account" else "Sign in",
                        onClick = ::submit,
                        loading = loading,
                    )
                }
            }
        }
    }
}

private enum class BannerKind { Error, Notice }

/** A short status message above the primary action. Always carries an icon and words, never color alone. */
@Composable
private fun Banner(message: String?, kind: BannerKind) {
    val c = Examelon.colors
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(200)) + expandVertically(tween(200)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
    ) {
        val isError = kind == BannerKind.Error
        // Keep the last message on screen while the exit animation runs.
        val shown = remember { mutableStateOf("") }
        if (message != null) shown.value = message
        val fill = if (isError) c.dangerSoft else c.brandSoft
        val ink = if (isError) c.danger else c.onBrandSoft
        Row(
            Modifier
                .fillMaxWidth()
                .background(fill, RoundedCornerShape(Radius.md))
                .padding(Space.s3)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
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
        val check = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.29f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.66f)
            lineTo(size.width * 0.72f, size.height * 0.36f)
        }
        drawPath(check, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
