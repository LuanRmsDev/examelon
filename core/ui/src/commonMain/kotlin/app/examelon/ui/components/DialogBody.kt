package app.examelon.ui.components

import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The `text` of an `AlertDialog`. It scrolls when the window is too short for it (a phone on its side, a low browser
 * window), so the whole message can be read and the buttons under it stay on screen. Use it for every dialog's body.
 */
@Composable
fun DialogBody(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.s3), content = content)
}

/** A dialog body that is one paragraph. */
@Composable
fun DialogText(text: String, modifier: Modifier = Modifier) {
    DialogBody(modifier) { Text(text) }
}
