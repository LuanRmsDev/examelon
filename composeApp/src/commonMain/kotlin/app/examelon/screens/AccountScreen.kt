package app.examelon.screens

import app.examelon.ui.components.DialogText
import app.examelon.ui.components.DialogBody
import app.examelon.data.auth.authMessage
import app.examelon.domain.auth.Account
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Account options, one tap from Profile: the place where the account can be deleted. */
@Composable
fun AccountScreen(account: Account, onDeleteAccount: suspend () -> Unit, onBack: () -> Unit) {
    var step by remember { mutableStateOf(DeleteStep.None) }
    FeatureScaffold(title = "Account", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
            account.email?.let { Text(it, style = Examelon.type.body, color = Examelon.colors.inkMuted) }
            SectionHeader("Delete your account")
            ListGroup(listOf("Delete my account")) {
                ListRow(it, description = "Permanently removes your account and progress", onClick = { step = DeleteStep.Warning })
            }
        }
    }
    when (step) {
        DeleteStep.None -> Unit
        DeleteStep.Warning -> DeleteWarningDialog(account, onContinue = { step = DeleteStep.Phrase }, onDismiss = { step = DeleteStep.None })
        DeleteStep.Phrase -> DeleteAccountDialog(onDelete = onDeleteAccount, onDismiss = { step = DeleteStep.None })
    }
}

/** The steps to deleting an account: nothing, the warning, then typing the phrase. */
private enum class DeleteStep { None, Warning, Phrase }

/** What a learner types to confirm the deletion. Case and surrounding spaces do not matter. */
internal const val DELETE_PHRASE = "delete my account"

internal fun matchesDeletePhrase(typed: String): Boolean = typed.trim().equals(DELETE_PHRASE, ignoreCase = true)

/** Step one: says what goes away. Nothing is deleted here. */
@Composable
private fun DeleteWarningDialog(account: Account, onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete your account?") },
        text = {
            DialogText(
                "This permanently deletes the account${account.email?.let { " for $it" } ?: ""}, along with your settings and progress. " +
                    "It can't be undone. You can sign up again later, but you'll start from the beginning.",
            )
        },
        confirmButton = { TextButton(onClick = onContinue) { Text("Continue", color = Examelon.colors.danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep my account") } },
    )
}

/** Step two: the account is deleted only after the phrase is typed. A failure keeps the dialog open with the reason. */
@Composable
private fun DeleteAccountDialog(onDelete: suspend () -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Type \"$DELETE_PHRASE\" to confirm") },
        text = {
            DialogBody {
                Text("This is the last step. Your account and its progress will be deleted for good.")
                ExTextField(typed, { typed = it }, DELETE_PHRASE, labelInside = true, enabled = !working)
                error?.let { Text(it, color = Examelon.colors.danger) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working && matchesDeletePhrase(typed),
                onClick = {
                    working = true
                    error = null
                    scope.launch {
                        try {
                            onDelete() // On success the session ends and the app returns to Sign in.
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            error = e.authMessage().takeUnless { it == "Something went wrong. Try again." } ?: "Couldn't delete the account. Try again."
                            working = false
                        }
                    }
                },
            ) { Text(if (working) "Deleting…" else "Delete account", color = Examelon.colors.danger) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text("Cancel") } },
    )
}
