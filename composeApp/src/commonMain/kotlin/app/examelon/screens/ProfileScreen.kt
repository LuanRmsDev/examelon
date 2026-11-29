package app.examelon.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.examelon.auth.Account
import app.examelon.settings.ThemeMode
import app.examelon.ui.components.Avatar
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.components.ThemeSelector
import app.examelon.ui.components.initialsOf
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space

/** Details the learner sets themselves. Each stays "Not set" until the screens that edit them exist. */
data class YourDetails(val nativeLanguage: String? = null, val targetExam: String? = null, val targetScore: String? = null, val examDate: String? = null)

@Composable
fun ProfileScreen(
    account: Account,
    details: YourDetails,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenPracticeSettings: () -> Unit,
    onOpenLegal: (String) -> Unit,
    onLogOut: () -> Unit,
) {
    val accountCard = @Composable { AccountCard(account) }
    val rest = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s6)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Your details")
                ListGroup(
                    listOf("Native language" to details.nativeLanguage, "Target exam" to details.targetExam, "Target score" to details.targetScore, "Exam date" to details.examDate),
                ) { (label, value) -> ListRow(label, value = value ?: "Not set") }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Appearance")
                ThemeSelector(themeMode, onThemeChange)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Practice")
                ListGroup(listOf("Listen & repeat accents")) { ListRow(it, description = "Which accents a session starts with", onClick = onOpenPracticeSettings) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Legal")
                ListGroup(listOf("Terms of Service", "Privacy Policy", "Open-source licenses")) { ListRow(it, onClick = { onOpenLegal(it) }) }
            }
            ExButton("Log out", onLogOut)
        }
    }
    ScreenScaffold("Profile") {
        if (LocalWideLayout.current) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                Column(Modifier.weight(1f)) { accountCard() }
                Column(Modifier.weight(2f)) { rest() }
            }
        } else {
            accountCard()
            rest()
        }
    }
}

@Composable
private fun AccountCard(account: Account) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
            Avatar(initialsOf(account.name, account.email))
            Column(Modifier.weight(1f)) {
                if (account.name != null) Text(account.name, style = Examelon.type.heading2, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (account.email != null) Text(account.email, style = Examelon.type.body, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Preview
@Composable
private fun ProfilePreview() = PhoneScreens {
    ProfileScreen(Account("Alex Doe", "alex@example.com"), YourDetails(), ThemeMode.System, {}, {}, {}, {})
}

@Preview
@Composable
private fun ProfileWidePreview() = WideScreen {
    ProfileScreen(Account(null, "alex@example.com"), YourDetails(nativeLanguage = "Portuguese"), ThemeMode.Dark, {}, {}, {}, {})
}
