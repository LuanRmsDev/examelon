package app.examelon

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import app.examelon.di.initKoin
import app.examelon.storage.LocalStorageStore

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initKoin(LocalStorageStore)
    ComposeViewport { App() }
}
