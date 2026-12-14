
package app.examelon.di

import app.examelon.core.storage.KeyValueStore
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform

/**
 * Starts the app's dependency container, once per process. Each platform calls it from its entry point (Android's
 * `Application`, the iOS view controller factory, the web `main`), never from a composition: a composition is rebuilt
 * when the window changes, and the container, and the ViewModels built from it, must not be.
 * Calling it again is harmless.
 */
fun initKoin(store: KeyValueStore) {
    if (KoinPlatform.getKoinOrNull() != null) return
    startKoin { modules(appModule(store)) }
}
