package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/**
 * T2: `SupabaseAuthRepositoryImpl.signOut()` must never throw on remote failure and must
 * always clear the local session (contract D5 / EC-2).
 */
class SupabaseAuthRepositoryImplSignOutTest {
    private suspend fun fixture(
        respondToLogout: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Pair<SupabaseAuthRepositoryImpl, SupabaseClient> {
        val client =
            SupabaseTestClient.create { request ->
                if (request.url.encodedPath.endsWith("/auth/v1/logout")) {
                    respondToLogout(request)
                } else {
                    json("""{"code":404,"msg":"not found"}""", HttpStatusCode.NotFound)
                }
            }
        client.auth.importSession(SupabaseTestClient.session(), autoRefresh = false)
        assertNotNull(client.auth.currentSessionOrNull())
        return SupabaseAuthRepositoryImpl(SupabaseClientProvider(client), OAuthDeeplinkCoordinator()) to client
    }

    @Test
    fun `signOut does not throw on offline failure and still clears the local session`() =
        runTest {
            val (repository, client) = fixture { throw IOException("no network") }

            repository.signOut()

            assertNull(client.auth.currentSessionOrNull())
            assertNull(client.auth.sessionManager.loadSession())
        }

    @Test
    fun `signOut does not throw on HTTP 500 and still clears the local session`() =
        runTest {
            val (repository, client) =
                fixture {
                    json("""{"code":500,"msg":"internal error"}""", HttpStatusCode.InternalServerError)
                }

            repository.signOut()

            assertNull(client.auth.currentSessionOrNull())
            assertNull(client.auth.sessionManager.loadSession())
        }
}
