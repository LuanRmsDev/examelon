@file:OptIn(ExperimentalWasmJsInterop::class)

package app.examelon.core.storage

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString

@JsFun("(key) => window.localStorage.getItem(key)")
private external fun jsGet(key: String): JsString?

@JsFun("(key, value) => { try { window.localStorage.setItem(key, value); } catch (e) { /* storage full or blocked */ } }")
private external fun jsPut(key: String, value: String)

@JsFun("(key) => window.localStorage.removeItem(key)")
private external fun jsRemove(key: String)

object LocalStorageStore : KeyValueStore {
    override fun getString(key: String): String? = jsGet(key)?.toString()
    override fun putString(key: String, value: String) = jsPut(key, value)
    override fun remove(key: String) = jsRemove(key)
}
