package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.BuildConfig

/**
 * Configuration constants for Supabase backend and Google OAuth deep linking.
 */
object SupabaseConfig {
    /**
     * Projam Supabase project endpoint
     */
    const val SUPABASE_URL: String = BuildConfig.SUPABASE_URL

    /**
     * Projam Supabase publishable/anon key.
     * Service-role or secret keys are NEVER exposed in client code.
     */
    val SUPABASE_ANON_KEY: String = BuildConfig.SUPABASE_ANON_KEY

    /**
     * Android Custom Deep Link scheme and host for Google OAuth redirection.
     * URI: projam://auth-callback
     */
    const val AUTH_SCHEME = "projam"
    const val AUTH_HOST = "auth-callback"
    const val REDIRECT_URI = "$AUTH_SCHEME://$AUTH_HOST"

    /**
     * Supabase server-side auth callback URL (kept distinct from Android deep link)
     */
    const val SUPABASE_CALLBACK_URL = "https://vkxczffcvdpsybyeidhx.supabase.co/auth/v1/callback"
}
