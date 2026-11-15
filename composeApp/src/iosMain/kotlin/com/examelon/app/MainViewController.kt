package com.examelon.app

import androidx.compose.ui.window.ComposeUIViewController

/** Entry point called from the Swift wrapper in iosApp/. */
fun MainViewController() = ComposeUIViewController { App() }
