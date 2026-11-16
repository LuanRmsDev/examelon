package app.examelon

/**
 * Public client configuration. These values ship inside the app and are safe to commit:
 * the publishable key only allows what Supabase Auth and row-level security permit.
 * Never put a secret (`sb_secret_...`) or `service_role` key here.
 */
object AppConfig {
    const val SUPABASE_URL = "https://tqccgyfxxbafcuwyxtgz.supabase.co"
    const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_1uWfRtJo2p5gZM5uL1m6mg_wF2LXa2I"
}
