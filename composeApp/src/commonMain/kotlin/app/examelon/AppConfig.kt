package app.examelon

/**
 * Public client configuration. These values ship inside the app and are safe to commit:
 * the publishable key only allows what Supabase Auth and row-level security permit.
 * Never put a secret (`sb_secret_...`) or `service_role` key here.
 */
object AppConfig {
    const val SUPABASE_URL = "https://tqccgyfxxbafcuwyxtgz.supabase.co"
    const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_1uWfRtJo2p5gZM5uL1m6mg_wF2LXa2I"

    /**
     * The Examelon backend. Defaults to a server on the development machine (`./gradlew :server:run`):
     * `localhost` for web and the iOS simulator, `10.0.2.2` (the host) for the Android emulator.
     * A physical device needs your computer's LAN address here instead.
     */
    val apiBaseUrl: String get() = "http://${localApiHost()}:8080"
}

/** Where the dev backend is reachable from this platform. */
internal expect fun localApiHost(): String
