package app.examelon

import androidx.compose.ui.window.ComposeUIViewController
import app.examelon.di.initKoin
import app.examelon.storage.DefaultsStore
import platform.UIKit.UIViewController

/** Entry point called from the Swift wrapper in iosApp/. The container starts once, however often the controller is made. */
fun MainViewController(): UIViewController {
    initKoin(DefaultsStore)
    return ComposeUIViewController { App() }
}
