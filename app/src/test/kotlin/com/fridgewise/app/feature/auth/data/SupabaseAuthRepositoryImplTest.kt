package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.network.PasswordRecoveryDeeplinkState
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.auth.AuthUiState
import com.fridgewise.app.feature.auth.AuthViewModel
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordError
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordException
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import com.sun.net.httpserver.HttpServer
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.ExperimentalTime

class SupabaseAuthRepositoryImplTest {
    @OptIn(ExperimentalTime::class)
    @Test
    fun `updatePassword succeeds once per Ready attempt and endPasswordRecovery clears sessions without Loading`() =
        runBlocking {
            val requests = CopyOnWriteArrayList<String>()
            val server =
                startAuthServer { method, path ->
                    requests.add("$method $path")
                    when {
                        method == "PUT" && path.endsWith("/auth/v1/user") -> {
                            200 to """{"id":"user-1","aud":"authenticated","email":"user@example.com"}"""
                        }

                        else -> {
                            404 to """{"error":"unexpected"}"""
                        }
                    }
                }
            try {
                val baseUrl = "http://127.0.0.1:${server.address.port}"
                val provider = testClientProvider(baseUrl)
                val coordinator = OAuthDeeplinkCoordinator()
                val repo = SupabaseAuthRepositoryImpl(provider, coordinator)
                val normalAuth = requireNotNull(provider.getOrNull()).auth
                val recoveryAuth = requireNotNull(provider.getRecoveryOrNull()).auth

                normalAuth.importSession(testSession("normal-user"), autoRefresh = false)
                val attemptId = requireNotNull(coordinator.tryStartPasswordRecovery("digest-happy"))
                recoveryAuth.importSession(testSession("recovery-user"), autoRefresh = false)
                coordinator.onPasswordRecoveryReady(attemptId)

                repo.updatePassword("NewStrongPass123")
                assertEquals(listOf("PUT /auth/v1/user"), requests)

                val replayError = runCatching { repo.updatePassword("AnotherPass123") }.exceptionOrNull()
                assertEquals(ResetPasswordError.SessionExpired, (replayError as? ResetPasswordException)?.error)
                assertEquals(1, requests.size)

                val observedStates = CopyOnWriteArrayList<AuthSessionState>()
                val sawRecovery = CompletableDeferred<Unit>()
                val sawSignedOut = CompletableDeferred<Unit>()
                val collectJob =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        repo.sessionState.collect { state ->
                            observedStates.add(state)
                            if (state is AuthSessionState.Authenticated && state.isRecovery) {
                                sawRecovery.complete(Unit)
                            }
                            if (state == AuthSessionState.SignedOut) {
                                sawSignedOut.complete(Unit)
                            }
                        }
                    }
                withTimeout(5_000L) { sawRecovery.await() }

                repo.endPasswordRecovery()
                withTimeout(5_000L) { sawSignedOut.await() }
                collectJob.cancel()

                assertNull(normalAuth.currentSessionOrNull())
                assertNull(recoveryAuth.currentSessionOrNull())
                assertEquals(PasswordRecoveryDeeplinkState.Idle, coordinator.passwordRecoveryState.value)
                assertEquals(AuthSessionState.SignedOut, observedStates.last())
                assertFalse(observedStates.contains(AuthSessionState.Loading))
                assertTrue(requests.none { it.contains("logout") })
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `sendPasswordResetEmail returns generic success on user_not_found`() =
        runBlocking {
            val requests = CopyOnWriteArrayList<String>()
            val server =
                startAuthServer { method, path ->
                    requests.add("$method $path")
                    400 to """{"error_code":"user_not_found","msg":"User not found"}"""
                }
            try {
                val provider = testClientProvider("http://127.0.0.1:${server.address.port}")
                val repo = SupabaseAuthRepositoryImpl(provider, OAuthDeeplinkCoordinator())

                repo.sendPasswordResetEmail("missing@example.com")
                assertEquals(1, requests.size)
                assertTrue(requests.single().startsWith("POST /auth/v1/recover"))
            } finally {
                server.stop(0)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
    @Test
    fun `AuthViewModel with SupabaseAuthRepositoryImpl completes recovery without Loading flicker`() =
        runBlocking {
            val dispatcher = StandardTestDispatcher()
            Dispatchers.setMain(dispatcher)
            val server = startAuthServer { _, _ -> 404 to """{"error":"unexpected"}""" }
            try {
                runTest(dispatcher) {
                    val provider = testClientProvider("http://127.0.0.1:${server.address.port}")
                    val coordinator = OAuthDeeplinkCoordinator()
                    val repo = SupabaseAuthRepositoryImpl(provider, coordinator)
                    val normalAuth = requireNotNull(provider.getOrNull()).auth
                    val recoveryAuth = requireNotNull(provider.getRecoveryOrNull()).auth

                    normalAuth.clearSession()
                    val attemptId = requireNotNull(coordinator.tryStartPasswordRecovery("digest-vm"))
                    recoveryAuth.importSession(testSession("recovery-user"), autoRefresh = false)
                    coordinator.onPasswordRecoveryReady(attemptId)

                    val viewModel = AuthViewModel(repo, oauthDeeplinkCoordinator = coordinator)
                    val observed = CopyOnWriteArrayList<AuthUiState>()
                    val collectJob =
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            viewModel.uiState.collect { observed.add(it) }
                        }
                    advanceUntilIdle()
                    assertTrue(viewModel.uiState.value is AuthUiState.PasswordRecovery)

                    val statesBeforeComplete = observed.size
                    viewModel.completePasswordRecovery()
                    advanceUntilIdle()
                    collectJob.cancel()

                    val transitionStates = observed.drop(statesBeforeComplete)
                    assertEquals(AuthUiState.SignedOut(), viewModel.uiState.value)
                    assertFalse(transitionStates.contains(AuthUiState.Loading))
                }
            } finally {
                Dispatchers.resetMain()
                server.stop(0)
            }
        }

    private fun testClientProvider(url: String): SupabaseClientProvider =
        SupabaseClientProvider(
            url = url,
            publishableKey = "test-publishable-key",
            clientFactory = { targetUrl, key -> testSupabaseClient(targetUrl, key) },
            recoveryClientFactory = { targetUrl, key -> testSupabaseClient(targetUrl, key) },
        )

    private fun testSupabaseClient(
        url: String,
        key: String,
    ): SupabaseClient =
        createSupabaseClient(url, key) {
            install(Auth) {
                flowType = FlowType.PKCE
                host = SupabaseClientProvider.PASSWORD_RESET_HOST
                scheme = SupabaseClientProvider.OAUTH_SCHEME
                autoSaveToStorage = false
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
                enableLifecycleCallbacks = false
                sessionManager = MemorySessionManager()
                codeVerifierCache = MemoryCodeVerifierCache()
            }
        }

    private fun startAuthServer(handler: (method: String, path: String) -> Pair<Int, String>): HttpServer =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                val method = exchange.requestMethod
                val path = exchange.requestURI.path
                exchange.requestBody.use { it.readBytes() }
                val (status, body) = handler(method, path)
                val bytes = body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }

    @OptIn(ExperimentalTime::class)
    private fun testSession(userId: String): UserSession =
        UserSession(
            accessToken = "test-access-$userId",
            refreshToken = "test-refresh-$userId",
            expiresIn = 3600,
            tokenType = "bearer",
            user = UserInfo(id = userId, aud = "authenticated", email = "$userId@example.com"),
        )
}
