package com.fridgewise.app.feature.profile

import com.fridgewise.app.feature.profile.data.SupabaseProfileRepositoryImpl
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.github.jan.supabase.auth.auth
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * T4: `SupabaseProfileRepositoryImpl` against a real supabase-kt client + MockEngine
 * (contract Â§3.1â€“3.3, Â§3.6).
 */
class SupabaseProfileRepositoryImplTest {
    private class Captured {
        var lastPatchBody: String? = null
        var lastProfilesUrl: String? = null
        lateinit var client: io.github.jan.supabase.SupabaseClient
    }

    private fun readFixture(path: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream(path)
        assertNotNull("Missing fixture resource: $path", stream)
        return stream!!.bufferedReader().use { it.readText() }
    }

    private fun profileRowsJson(): String = readFixture("profile/profile_row.json")

    private fun sessionBody(): String =
        """{"access_token":"new-access","refresh_token":"new-refresh","expires_in":3600,
            "token_type":"bearer","user":${SupabaseTestClient.userJson(listOf("email"))}}"""

    private suspend fun repository(
        sessionProviders: List<String> = listOf("email"),
        userId: String = SupabaseTestClient.TEST_USER_ID,
        userMetadata: String? = null,
        respond: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Pair<SupabaseProfileRepositoryImpl, Captured> {
        val captured = Captured()
        val client =
            SupabaseTestClient.create { request ->
                val path = request.url.encodedPath
                val url = request.url.toString()
                when {
                    path.endsWith("/rest/v1/profiles") && request.method == HttpMethod.Patch -> {
                        captured.lastProfilesUrl = url
                        captured.lastPatchBody =
                            (request.body as? OutgoingContent.ByteArrayContent)
                                ?.bytes()
                                ?.decodeToString()
                        json(profileRowsJson())
                    }

                    path.endsWith("/rest/v1/profiles") && request.method == HttpMethod.Get -> {
                        captured.lastProfilesUrl = url
                        respond(request)
                    }

                    path.endsWith("/auth/v1/token") || path.endsWith("/auth/v1/user") -> {
                        respond(request)
                    }

                    else -> {
                        json("""{"code":404,"msg":"not found"}""", HttpStatusCode.NotFound)
                    }
                }
            }
        client.auth.importSession(
            SupabaseTestClient.session(
                SupabaseTestClient.userJson(
                    providers = sessionProviders,
                    userId = userId,
                    userMetadata = userMetadata,
                ),
            ),
            autoRefresh = false,
        )
        captured.client = client
        return SupabaseProfileRepositoryImpl(client) to captured
    }

    @Test
    fun `getProfile returns the profile row mapped to domain`() =
        runTest {
            val (repo) =
                repository {
                    json(profileRowsJson())
                }

            val result = repo.getProfile()

            val profile = result.getOrThrow()
            assertEquals("user-1", profile.id)
            assertEquals("test@example.com", profile.email)
            assertEquals("Đặng Quang Huy", profile.name)
            assertNull(profile.avatarUrl)
            assertTrue(profile.canChangePassword)
        }

    @Test
    fun `getProfile reports canChangePassword false for google-only identity`() =
        runTest {
            val (repo) =
                repository(sessionProviders = listOf("google")) {
                    json(profileRowsJson())
                }

            val profile = repo.getProfile().getOrThrow()
            assertTrue(!profile.canChangePassword)
        }

    @Test
    fun `updateName patches only the name column and filters on user id`() =
        runTest {
            val (repo, captured) =
                repository {
                    json(profileRowsJson())
                }

            val result = repo.updateName("Huy Đặng")

            assertTrue(result.isSuccess)
            val body = Json.parseToJsonElement(captured.lastPatchBody!!).jsonObject
            assertEquals(setOf("name"), body.keys)
            val decodedUrl = java.net.URLDecoder.decode(captured.lastProfilesUrl, "UTF-8")
            assertTrue(
                "expected id=eq.${SupabaseTestClient.TEST_USER_ID} in $decodedUrl",
                decodedUrl.contains("id=eq") &&
                    decodedUrl.contains(SupabaseTestClient.TEST_USER_ID),
            )
        }

    @Test
    fun `changePassword maps invalid_credentials to WrongCurrentPassword`() =
        runTest {
            val (repo) =
                repository {
                    json(
                        readFixture("profile/error_invalid_credentials.json"),
                        HttpStatusCode.BadRequest,
                    )
                }

            val result = repo.changePassword("wrong-current", "newpassword123")

            assertTrue(result.exceptionOrNull() is ProfileError.WrongCurrentPassword)
        }

    @Test
    fun `changePassword maps weak_password to WeakPassword`() =
        runTest {
            val (repo) =
                repository { request ->
                    if (request.url.encodedPath.endsWith("/auth/v1/user")) {
                        json(readFixture("profile/error_weak_password.json"), HttpStatusCode.UnprocessableEntity)
                    } else {
                        json(sessionBody())
                    }
                }

            val result = repo.changePassword("current-pass", "weak")

            assertTrue(result.exceptionOrNull() is ProfileError.WeakPassword)
        }

    @Test
    fun `changePassword maps same_password to SamePassword`() =
        runTest {
            val (repo) =
                repository { request ->
                    if (request.url.encodedPath.endsWith("/auth/v1/user")) {
                        json(readFixture("profile/error_same_password.json"), HttpStatusCode.UnprocessableEntity)
                    } else {
                        json(sessionBody())
                    }
                }

            val result = repo.changePassword("same-pass", "same-pass")

            assertTrue(result.exceptionOrNull() is ProfileError.SamePassword)
        }

    @Test
    fun `getProfile maps IOException to Network`() =
        runTest {
            val (repo) = repository { throw IOException("no network") }

            val result = repo.getProfile()

            assertTrue(result.exceptionOrNull() is ProfileError.Network)
        }

    @Test
    fun `getProfile maps HTTP 401 to Unauthorized`() =
        runTest {
            val (repo) =
                repository {
                    json("""{"code":401,"msg":"jwt expired"}""", HttpStatusCode.Unauthorized)
                }

            val result = repo.getProfile()

            assertTrue(result.exceptionOrNull() is ProfileError.Unauthorized)
        }

    @Test
    fun `changePassword maps HTTP 429 to RateLimited`() =
        runTest {
            val (repo) =
                repository {
                    json(
                        """{"code":429,"error_code":"over_request_rate_limit","msg":"too many"}""",
                        HttpStatusCode.TooManyRequests,
                    )
                }

            val result = repo.changePassword("current-pass", "newpassword123")

            assertTrue(result.exceptionOrNull() is ProfileError.RateLimited)
        }

    @Test
    fun `changePassword succeeds when re-auth and update both succeed`() =
        runTest {
            val (repo) =
                repository { request ->
                    if (request.url.encodedPath.endsWith("/auth/v1/user")) {
                        json(SupabaseTestClient.userJson(listOf("email")))
                    } else {
                        json(sessionBody())
                    }
                }

            val result = repo.changePassword("current-pass", "newpassword123")

            assertTrue(result.isSuccess)
        }

    @Test
    fun `getProfile falls back to user_metadata picture when row avatar is null`() =
        runTest {
            val (repo) =
                repository(
                    userMetadata = """{"picture":"https://cdn.example.com/google.png"}""",
                ) {
                    json(profileRowsJson())
                }

            val profile = repo.getProfile().getOrThrow()

            assertEquals("https://cdn.example.com/google.png", profile.avatarUrl)
        }

    @Test
    fun `getProfile prefers row avatar_url over metadata picture`() =
        runTest {
            val (repo) =
                repository(
                    userMetadata = """{"picture":"https://cdn.example.com/google.png"}""",
                ) {
                    json(
                        """{"id":"user-1","email":"test@example.com","name":"Huy","avatar_url":"https://cdn.example.com/row.png"}""",
                    )
                }

            val profile = repo.getProfile().getOrThrow()

            assertEquals("https://cdn.example.com/row.png", profile.avatarUrl)
        }

    @Test
    fun `getProfile populates the shared profile cache`() =
        runTest {
            val (repo) = repository { json(profileRowsJson()) }

            assertNull(repo.profile.value)
            repo.getProfile().getOrThrow()

            assertEquals(SupabaseTestClient.TEST_USER_ID, repo.profile.value?.id)
        }

    @Test
    fun `sign-out clears the profile cache`() =
        runTest {
            val (repo, captured) = repository { json(profileRowsJson()) }
            repo.getProfile().getOrThrow()
            assertNotNull(repo.profile.value)

            captured.client.auth.clearSession()
            awaitCache(repo, expectNull = true)

            assertNull(repo.profile.value)
        }

    @Test
    fun `profile cache does not leak to a different user`() =
        runTest {
            val (repo, captured) = repository { json(profileRowsJson()) }
            repo.getProfile().getOrThrow()
            assertNotNull(repo.profile.value)

            captured.client.auth.importSession(
                SupabaseTestClient.session(
                    SupabaseTestClient.userJson(
                        providers = listOf("email"),
                        userId = "other-user",
                    ),
                ),
                autoRefresh = false,
            )
            awaitCache(repo, expectNull = true)

            assertNull(repo.profile.value)
        }

    private suspend fun awaitCache(
        repo: SupabaseProfileRepositoryImpl,
        expectNull: Boolean,
    ) {
        // The cache is cleared by a collector on a real dispatcher, so wait in real time:
        // inside runTest, withTimeout/delay use virtual time and could expire before it runs.
        withContext(Dispatchers.Default) {
            withTimeout(5_000) {
                repo.profile.first { (it == null) == expectNull }
            }
        }
    }
}
