package com.fridgewise.app.core.network

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OAuthDeeplinkCoordinatorTest {
    @Test
    fun `matches only configured FridgeWise OAuth scheme and host`() {
        assertTrue(OAuthDeeplinkCoordinator.isOAuthCallbackUri("fridgewise", "com.fridgewise.app"))
        assertFalse(OAuthDeeplinkCoordinator.isOAuthCallbackUri("https", "com.fridgewise.app"))
        assertFalse(OAuthDeeplinkCoordinator.isOAuthCallbackUri("fridgewise", "other.host"))
        assertFalse(OAuthDeeplinkCoordinator.isOAuthCallbackUri(null, null))
        assertTrue(OAuthDeeplinkCoordinator.isSupportedCallbackUri("fridgewise", "reset-password"))
        assertFalse(OAuthDeeplinkCoordinator.isSupportedCallbackUri("https", "reset-password"))
    }

    @Test
    fun `detects password recovery URIs by path, query type, or fragment type`() {
        assertTrue(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "fridgewise",
                host = "reset-password",
                path = null,
            ),
        )
        assertTrue(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "fridgewise",
                host = "com.fridgewise.app",
                path = "/reset-password",
            ),
        )
        assertTrue(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "fridgewise",
                host = "com.fridgewise.app",
                path = "/reset-password/",
            ),
        )
        assertTrue(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "fridgewise",
                host = "com.fridgewise.app",
                path = "",
                queryType = "recovery",
            ),
        )
        assertTrue(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "fridgewise",
                host = "com.fridgewise.app",
                path = null,
                fragment = "access_token=abc&type=recovery",
            ),
        )
        assertFalse(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "fridgewise",
                host = "com.fridgewise.app",
                path = "",
                queryType = "signup",
            ),
        )
        assertFalse(
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = "https",
                host = "com.fridgewise.app",
                path = "/reset-password",
            ),
        )
    }

    @Test
    fun `extracts callback error from query, error_code, or fragment`() {
        assertEquals(
            "Email link has expired",
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = "access_denied",
                queryErrorDescription = "Email link has expired",
                fragment = null,
            ),
        )
        assertEquals(
            "access_denied",
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = "access_denied",
                queryErrorDescription = "",
                fragment = null,
            ),
        )
        assertEquals(
            "otp_expired",
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = null,
                queryErrorDescription = null,
                fragment = null,
                queryErrorCode = "otp_expired",
            ),
        )
        assertEquals(
            "otp_expired",
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = null,
                queryErrorDescription = null,
                fragment = "error=access_denied&error_description=otp_expired",
            ),
        )
        assertEquals(
            "otp_expired",
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = null,
                queryErrorDescription = null,
                fragment = "error_code=otp_expired",
            ),
        )
        assertNull(
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = null,
                queryErrorDescription = null,
                fragment = "access_token=abc",
            ),
        )
    }

    @Test
    fun `tracks password recovery Exchanging, Ready, Failed, Idle transitions and ignores stale attempts`() {
        val coordinator = OAuthDeeplinkCoordinator()
        assertEquals(PasswordRecoveryDeeplinkState.Idle, coordinator.passwordRecoveryState.value)

        val firstAttempt = coordinator.onPasswordRecoveryStarted()
        assertEquals(
            PasswordRecoveryDeeplinkState.Exchanging(firstAttempt),
            coordinator.passwordRecoveryState.value,
        )

        val secondAttempt = coordinator.onPasswordRecoveryStarted()
        assertEquals(
            PasswordRecoveryDeeplinkState.Exchanging(secondAttempt),
            coordinator.passwordRecoveryState.value,
        )

        // Stale callbacks from firstAttempt are ignored
        coordinator.onPasswordRecoveryReady(firstAttempt)
        assertEquals(
            PasswordRecoveryDeeplinkState.Exchanging(secondAttempt),
            coordinator.passwordRecoveryState.value,
        )
        coordinator.onPasswordRecoveryError(IllegalStateException("stale"), firstAttempt)
        assertEquals(
            PasswordRecoveryDeeplinkState.Exchanging(secondAttempt),
            coordinator.passwordRecoveryState.value,
        )

        coordinator.onPasswordRecoveryReady(secondAttempt)
        assertEquals(
            PasswordRecoveryDeeplinkState.Ready(secondAttempt),
            coordinator.passwordRecoveryState.value,
        )

        coordinator.onPasswordRecoveryCompleted()
        assertEquals(PasswordRecoveryDeeplinkState.Idle, coordinator.passwordRecoveryState.value)

        val thirdAttempt = coordinator.onPasswordRecoveryStarted()
        val failure = IllegalStateException("expired")
        coordinator.onPasswordRecoveryError(failure, thirdAttempt)
        assertEquals(PasswordRecoveryDeeplinkState.Failed(failure), coordinator.passwordRecoveryState.value)

        coordinator.clearPasswordRecoveryError()
        assertEquals(PasswordRecoveryDeeplinkState.Idle, coordinator.passwordRecoveryState.value)
    }

    @Test
    fun `rejects a duplicate recovery callback digest without restarting exchange`() {
        val coordinator = OAuthDeeplinkCoordinator()
        val attemptId = coordinator.tryStartPasswordRecovery("digest-1")

        assertEquals(
            PasswordRecoveryDeeplinkState.Exchanging(requireNotNull(attemptId)),
            coordinator.passwordRecoveryState.value,
        )
        assertNull(coordinator.tryStartPasswordRecovery("digest-1"))
        assertEquals(
            PasswordRecoveryDeeplinkState.Exchanging(attemptId),
            coordinator.passwordRecoveryState.value,
        )

        assertNull(coordinator.tryStartPasswordRecovery("digest-2"))
        coordinator.onPasswordRecoveryCompleted()
        assertNull(coordinator.tryStartPasswordRecovery("digest-1"))
        val secondAttempt = coordinator.tryStartPasswordRecovery("digest-2")
        assertTrue(requireNotNull(secondAttempt) > attemptId)
    }

    @Test
    fun `supersedes Ready state when a new recovery callback digest arrives`() {
        val coordinator = OAuthDeeplinkCoordinator()
        val firstAttempt = requireNotNull(coordinator.tryStartPasswordRecovery("digest-1"))
        coordinator.onPasswordRecoveryReady(firstAttempt)
        assertEquals(PasswordRecoveryDeeplinkState.Ready(firstAttempt), coordinator.passwordRecoveryState.value)

        // Same digest remains deduplicated while Ready
        assertNull(coordinator.tryStartPasswordRecovery("digest-1"))

        val secondAttempt = coordinator.tryStartPasswordRecovery("digest-2")
        assertTrue(requireNotNull(secondAttempt) > firstAttempt)
        assertEquals(PasswordRecoveryDeeplinkState.Exchanging(secondAttempt), coordinator.passwordRecoveryState.value)
    }

    @Test
    fun `allows retrying the same recovery callback digest after a network failure`() {
        val coordinator = OAuthDeeplinkCoordinator()
        val firstAttempt = requireNotNull(coordinator.tryStartPasswordRecovery("digest-net"))

        coordinator.onPasswordRecoveryError(java.io.IOException("offline"), firstAttempt)
        assertTrue(coordinator.passwordRecoveryState.value is PasswordRecoveryDeeplinkState.Failed)

        val retryAttempt = coordinator.tryStartPasswordRecovery("digest-net")
        assertTrue(requireNotNull(retryAttempt) > firstAttempt)
        assertEquals(PasswordRecoveryDeeplinkState.Exchanging(retryAttempt), coordinator.passwordRecoveryState.value)

        coordinator.onPasswordRecoveryError(IllegalStateException("otp_expired"), retryAttempt)
        assertNull(coordinator.tryStartPasswordRecovery("digest-net"))
    }

    @Test
    fun `allows error callback to override Ready only after attempt is invalidated`() {
        val coordinator = OAuthDeeplinkCoordinator()
        val attemptId = requireNotNull(coordinator.tryStartPasswordRecovery("digest-lock"))
        coordinator.onPasswordRecoveryReady(attemptId)

        coordinator.onPasswordRecoveryError(IllegalStateException("ignored_while_active"))
        assertEquals(PasswordRecoveryDeeplinkState.Ready(attemptId), coordinator.passwordRecoveryState.value)

        coordinator.invalidatePasswordRecovery(attemptId)
        val error = IllegalStateException("otp_expired")
        coordinator.onPasswordRecoveryError(error)
        assertEquals(PasswordRecoveryDeeplinkState.Failed(error), coordinator.passwordRecoveryState.value)
    }

    @Test
    fun `emits callback errors to subscribers`() =
        runTest(UnconfinedTestDispatcher()) {
            val coordinator = OAuthDeeplinkCoordinator()
            var received: Throwable? = null
            val job = launch { received = coordinator.callbackErrors.first() }

            val failure = IllegalStateException("PKCE exchange failed")
            coordinator.onCallbackError(failure)
            job.join()

            assertEquals(failure, received)
        }
}
