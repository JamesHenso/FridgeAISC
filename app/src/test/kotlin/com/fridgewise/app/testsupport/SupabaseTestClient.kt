package com.fridgewise.app.testsupport

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime

/**
 * Shared JVM-test helper: a real SupabaseClient + Auth + Postgrest wired to a MockEngine
 * with in-memory session storage so nothing touches Android Context or the network.
 */
@OptIn(ExperimentalTime::class)
object SupabaseTestClient {
    const val TEST_USER_ID = "user-1"
    const val TEST_USER_EMAIL = "test@example.com"

    fun create(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): SupabaseClient =
        createSupabaseClient(
            supabaseUrl = "https://test.supabase.co",
            supabaseKey = "test-anon-key",
        ) {
            httpEngine = MockEngine(handler)
            install(Auth) {
                sessionManager = MemorySessionManager()
                codeVerifierCache = MemoryCodeVerifierCache()
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
                enableLifecycleCallbacks = false
            }
            install(Postgrest)
        }

    fun session(userJson: String = userJson(providers = listOf("email"))): UserSession =
        UserSession(
            accessToken = "fake-access-token",
            refreshToken = "fake-refresh-token",
            expiresIn = 3600,
            tokenType = "bearer",
            user = Json { ignoreUnknownKeys = true }.decodeFromString<UserInfo>(userJson),
            expiresAt = Clock.System.now() + 1.hours,
        )

    fun userJson(
        providers: List<String>,
        userId: String = TEST_USER_ID,
        userMetadata: String? = null,
    ): String {
        val providerList = providers.joinToString(",") { "\"$it\"" }
        val identities =
            providers.joinToString(",") { provider ->
                """{"id":"id-$provider","identity_id":"idid-$provider","identity_data":{"sub":"$userId"},
                    "provider":"$provider","user_id":"$userId",
                    "last_sign_in_at":"2026-01-01T00:00:00Z","created_at":"2026-01-01T00:00:00Z",
                    "updated_at":"2026-01-01T00:00:00Z"}"""
            }
        val metadataField = userMetadata?.let { ",\"user_metadata\":$it" } ?: ""
        return """
            {"id":"$userId","aud":"authenticated","email":"$TEST_USER_EMAIL",
             "app_metadata":{"providers":[$providerList]},
             "identities":[$identities]$metadataField}
            """.trimIndent()
    }

    fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpResponseData =
        respond(
            content = body,
            status = status,
            headers = headersOf(HttpHeaders.ContentType, "application/json"),
        )
}
