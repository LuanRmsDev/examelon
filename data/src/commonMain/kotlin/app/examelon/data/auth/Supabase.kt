package app.examelon.data.auth

import app.examelon.core.AppConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

/**
 * Builds the app's Supabase client; the DI module keeps the only instance. Auth keeps the session on the device and
 * refreshes the access token automatically; the API client sends `auth.currentAccessTokenOrNull()` as a Bearer token.
 */
fun createSupabase(): SupabaseClient = createSupabaseClient(
    supabaseUrl = AppConfig.SUPABASE_URL,
    supabaseKey = AppConfig.SUPABASE_PUBLISHABLE_KEY,
) {
    install(Auth)
    install(Postgrest)
}
