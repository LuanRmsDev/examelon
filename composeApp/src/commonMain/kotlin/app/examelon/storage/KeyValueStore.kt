package app.examelon.storage

import androidx.compose.runtime.Composable

/** Small values kept on the device between launches: settings and cached API answers. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/** The store for this platform: SharedPreferences, NSUserDefaults or the browser's localStorage. */
@Composable
expect fun rememberKeyValueStore(): KeyValueStore
