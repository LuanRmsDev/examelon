
package app.examelon

import app.examelon.core.storage.DefaultsStore
import app.examelon.di.initKoin
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Entry point called from the Swift wrapper in iosApp/. The container starts once, however often the controller is made. */
fun MainViewController(): UIViewController {
    initKoin(DefaultsStore)
    return ComposeUIViewController { App() }
}
