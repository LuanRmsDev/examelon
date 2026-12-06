package app.examelon.storage

import platform.Foundation.NSUserDefaults

internal object DefaultsStore : KeyValueStore {
    private val defaults get() = NSUserDefaults.standardUserDefaults
    override fun getString(key: String): String? = defaults.stringForKey(key)
    override fun putString(key: String, value: String) = defaults.setObject(value, forKey = key)
    override fun remove(key: String) = defaults.removeObjectForKey(key)
}
