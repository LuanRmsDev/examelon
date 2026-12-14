package app.examelon.core.storage

/**
 * Small values kept on the device between launches: settings and cached API answers. Each platform has its own
 * (`SharedPreferences`, `NSUserDefaults`, `localStorage`) and hands it to [app.examelon.di.initKoin] at start-up.
 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}
