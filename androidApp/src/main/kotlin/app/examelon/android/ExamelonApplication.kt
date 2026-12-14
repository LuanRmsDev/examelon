package app.examelon.android

import android.app.Application
import app.examelon.di.initKoin
import app.examelon.core.storage.androidKeyValueStore

/** Starts the dependency container once per process, so it outlives every activity (rotation included). */
class ExamelonApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin(androidKeyValueStore(this))
    }
}
