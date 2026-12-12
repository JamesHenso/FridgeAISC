package com.fridgewise.app.core.network

import com.fridgewise.app.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.SettingsCodeVerifierCache
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseClientProvider private constructor(
    private val configuration: SupabaseConfiguration,
    private val clientFactory: (String, String) -> SupabaseClient,
    private val recoveryClientFactory: (String, String) -> SupabaseClient,
) {
    @Inject
    constructor() : this(
        SupabaseConfiguration(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY),
        ::createClient,
        ::createRecoveryClient,
    )

    internal constructor(
        url: String,
        publishableKey: String,
    ) : this(SupabaseConfiguration(url, publishableKey), ::createClient, ::createRecoveryClient)

    internal constructor(
        url: String,
        publishableKey: String,
        clientFactory: (String, String) -> SupabaseClient,
        recoveryClientFactory: (String, String) -> SupabaseClient,
    ) : this(SupabaseConfiguration(url, publishableKey), clientFactory, recoveryClientFactory)

    internal constructor(
        client: SupabaseClient,
    ) : this(
        SupabaseConfiguration("https://test.supabase.co", "test-key"),
        { _, _ -> client },
        { _, _ -> client },
    )

    val configurationError: String? = configuration.validationError

    private val client: SupabaseClient? by lazy {
        if (configurationError == null) {
            clientFactory(configuration.normalizedUrl, configuration.publishableKey.trim())
        } else {
            null
        }
    }

    fun getOrNull(): SupabaseClient? = client

    private val recoveryClient: SupabaseClient? by lazy {
        if (configurationError == null) {
            recoveryClientFactory(configuration.normalizedUrl, configuration.publishableKey.trim())
        } else {
            null
        }
    }

    fun getRecoveryOrNull(): SupabaseClient? = recoveryClient

    fun get(): SupabaseClient = client ?: throw SupabaseConfigurationException(requireNotNull(configurationError))

    companion object {
        const val OAUTH_SCHEME = "fridgewise"
        const val OAUTH_HOST = "com.fridgewise.app"
        const val PASSWORD_RESET_HOST = "reset-password"
        const val PASSWORD_RESET_PATH = "/reset-password"
        const val PASSWORD_RESET_REDIRECT_URL = "$OAUTH_SCHEME://$PASSWORD_RESET_HOST"

        private fun createClient(
            url: String,
            publishableKey: String,
        ): SupabaseClient =
            createSupabaseClient(
                supabaseUrl = url,
                supabaseKey = publishableKey,
            ) {
                install(Auth) {
                    flowType = FlowType.PKCE
                    host = OAUTH_HOST
                    scheme = OAUTH_SCHEME
                }
                install(Postgrest)
                install(Storage)
            }

        private fun createRecoveryClient(
            url: String,
            publishableKey: String,
        ): SupabaseClient =
            createSupabaseClient(
                supabaseUrl = url,
                supabaseKey = publishableKey,
            ) {
                install(Auth) {
                    flowType = FlowType.PKCE
                    host = PASSWORD_RESET_HOST
                    scheme = OAUTH_SCHEME
                    autoSaveToStorage = false
                    autoLoadFromStorage = false
                    alwaysAutoRefresh = false
                    enableLifecycleCallbacks = false
                    sessionManager = MemorySessionManager()
                    codeVerifierCache = SettingsCodeVerifierCache(key = "fridgewise_password_recovery_pkce")
                }
            }
    }
}

internal data class SupabaseConfiguration(
    val url: String,
    val publishableKey: String,
) {
    val normalizedUrl: String
        get() = normalizeSupabaseUrl(url)

    val validationError: String?
        get() =
            when {
                normalizedUrl.isBlank() && publishableKey.isBlank() -> {
                    "Thiếu SUPABASE_URL và SUPABASE_PUBLISHABLE_KEY."
                }

                normalizedUrl.isBlank() -> {
                    "Thiếu SUPABASE_URL."
                }

                publishableKey.isBlank() -> {
                    "Thiếu SUPABASE_PUBLISHABLE_KEY."
                }

                else -> {
                    null
                }
            }
}

internal fun normalizeSupabaseUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim().trimEnd('/')
    return if (trimmed.endsWith("/rest/v1", ignoreCase = true)) {
        trimmed.dropLast("/rest/v1".length).trimEnd('/')
    } else {
        trimmed
    }
}

class SupabaseConfigurationException(
    message: String,
) : IllegalStateException(message)
