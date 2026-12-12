package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Characterization test for supabase-kt 3.5.0 Auth.signOut(): proves whether the
 * local session survives when the remote /auth/v1/logout call fails.
 */
class SupabaseSignOutBehaviorTest {
    private class Fixture(
        val auth: Auth,
        val sessionManager: MemorySessionManager,
    ) {
        var logoutCalls = 0
    }

    private suspend fun fixtureWithSession(
        respondToLogout: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Fixture {
        lateinit var fixture: Fixture
        val client =
            SupabaseTestClient.create { request ->
                if (request.url.encodedPath.endsWith("/auth/v1/logout")) {
                    fixture.logoutCalls++
                    respondToLogout(request)
                } else {
                    json("""{"code":404,"msg":"not found"}""", HttpStatusCode.NotFound)
                }
            }
        val manager = client.auth.sessionManager as MemorySessionManager
        fixture = Fixture(client.auth, manager)
        fixture.auth.importSession(SupabaseTestClient.session(), autoRefresh = false)
        assertNotNull(fixture.auth.currentSessionOrNull())
        assertNotNull(fixture.sessionManager.loadSession())
        return fixture
    }

    @Test
    fun `signOut throws on offline network failure and keeps the local session`() =
        runTest {
            val fixture =
                fixtureWithSession { throw IOException("no network") }

            val thrown =
                runCatching { fixture.auth.signOut() }.exceptionOrNull()

            assertNotNull("signOut should throw when the network fails", thrown)
            assertEquals(1, fixture.logoutCalls)
            assertNotNull(
                "local session must still be present after a failed remote logout",
                fixture.auth.currentSessionOrNull(),
            )
            assertNotNull(fixture.sessionManager.loadSession())
        }

    @Test
    fun `signOut throws on HTTP 500 and keeps the local session`() =
        runTest {
            val fixture =
                fixtureWithSession {
                    json("""{"code":500,"msg":"internal error"}""", HttpStatusCode.InternalServerError)
                }

            val thrown =
                runCatching { fixture.auth.signOut() }.exceptionOrNull()

            assertNotNull("signOut should throw on 5xx", thrown)
            assertEquals(1, fixture.logoutCalls)
            assertNotNull(fixture.auth.currentSessionOrNull())
            assertNotNull(fixture.sessionManager.loadSession())
        }

    @Test
    fun `signOut swallows 401 403 and 404 and clears the local session`() =
        runTest {
            for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden, HttpStatusCode.NotFound)) {
                val fixture =
                    fixtureWithSession {
                        json("""{"code":${status.value},"msg":"ignored"}""", status)
                    }

                fixture.auth.signOut()

                assertEquals(1, fixture.logoutCalls)
                assertNull("session should be cleared for $status", fixture.auth.currentSessionOrNull())
                assertNull(fixture.sessionManager.loadSession())
            }
        }

    @Test
    fun `signOut succeeds on HTTP 204 and reports NotAuthenticated`() =
        runTest {
            val fixture =
                fixtureWithSession {
                    respond(content = "", status = HttpStatusCode.NoContent)
                }

            fixture.auth.signOut()

            assertEquals(1, fixture.logoutCalls)
            assertNull(fixture.auth.currentSessionOrNull())
            assertNull(fixture.sessionManager.loadSession())
            assertTrue(fixture.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
        }

    @Test
    fun `clearSession after a failed signOut clears local session and reports NotAuthenticated`() =
        runTest {
            val fixture =
                fixtureWithSession { throw IOException("no network") }

            runCatching { fixture.auth.signOut() }
            assertNotNull(fixture.auth.currentSessionOrNull())

            fixture.auth.clearSession()

            assertNull(fixture.auth.currentSessionOrNull())
            assertNull(fixture.sessionManager.loadSession())
            assertTrue(fixture.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
        }
}
