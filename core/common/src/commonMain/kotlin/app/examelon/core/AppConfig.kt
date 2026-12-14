package app.examelon.core

/**
 * Public client configuration. These values ship inside the app and are safe to commit:
 * the publishable key only allows what Supabase Auth and row-level security permit.
 * Never put a secret (`sb_secret_...`) or `service_role` key here.
 */
object AppConfig {
    const val SUPABASE_URL = "https://tqccgyfxxbafcuwyxtgz.supabase.co"
    const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_1uWfRtJo2p5gZM5uL1m6mg_wF2LXa2I"

    /** The public web app. Auth e-mail links come back here, whatever platform the account was made on. */
    const val WEB_URL = "https://examelon.app"

    /** Where the link in the confirmation e-mail lands: a static page in the web build (`confirmed.html`). */
    const val EMAIL_CONFIRMED_URL = "$WEB_URL/confirmed"

    /** Where the link in the password-reset e-mail lands: a static page in the web build (`reset-password.html`). */
    const val PASSWORD_RESET_URL = "$WEB_URL/reset-password"

    /** The public legal pages (static files in the web build, `composeApp/src/wasmJsMain/resources/legal`). Stores link to the same addresses. */
    const val LEGAL_URL = "$WEB_URL/legal"
    const val TERMS_URL = "$LEGAL_URL/terms"
    const val PRIVACY_URL = "$LEGAL_URL/privacy"

    /** The deployed backend. */
    private const val PRODUCTION_API = "https://api.examelon.app"

    /**
     * Set to true to use a server on the development machine (`./gradlew :server:run`) instead of production:
     * `localhost` for web and the iOS simulator, `10.0.2.2` (the host) for the Android emulator.
     * A physical device needs your computer's LAN address in [localApiHost] instead.
     */
    private const val USE_LOCAL_API = false

    /**
     * The Examelon backend. Native apps reach production directly. A web build is only allowed by the server's
     * `CORS_ORIGINS`, so the deployed web app works, while `localhost:3000` needs that origin added or [USE_LOCAL_API].
     */
    val apiBaseUrl: String get() = if (USE_LOCAL_API) "http://${localApiHost()}:8080" else PRODUCTION_API
}

/** Where the dev backend is reachable from this platform. */
expect fun localApiHost(): String
