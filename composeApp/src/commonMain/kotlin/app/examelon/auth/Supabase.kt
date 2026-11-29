package app.examelon.auth

import app.examelon.AppConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

/**
 * The app-wide Supabase client. Auth keeps the session on the device and refreshes the
 * access token automatically; send `auth.currentAccessTokenOrNull()` to our backend as a Bearer token.
 */
val supabase: SupabaseClient by lazy {
    createSupabaseClient(
        supabaseUrl = AppConfig.SUPABASE_URL,
        supabaseKey = AppConfig.SUPABASE_PUBLISHABLE_KEY,
    ) {
        install(Auth)
        install(Postgrest)
    }
}
