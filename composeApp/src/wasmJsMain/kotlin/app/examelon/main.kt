
package app.examelon

import app.examelon.core.storage.LocalStorageStore
import app.examelon.di.initKoin
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initKoin(LocalStorageStore)
    ComposeViewport { App() }
}
