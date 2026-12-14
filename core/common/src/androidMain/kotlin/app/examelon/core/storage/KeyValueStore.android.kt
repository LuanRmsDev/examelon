package app.examelon.core.storage

import android.content.Context

private class PreferencesStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("examelon", Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun remove(key: String) = prefs.edit().remove(key).apply()
}

/** The store for this app; made once, by the `Application`. */
fun androidKeyValueStore(context: Context): KeyValueStore = PreferencesStore(context.applicationContext)
