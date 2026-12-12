package com.fridgewise.app.feature.profile

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.auth.data.SupabaseAuthRepositoryImpl
import com.fridgewise.app.feature.profile.data.SupabaseProfileRepositoryImpl
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import kotlin.random.Random

/**
 * FW-F04-C live profile tests against the real Supabase project.
 *
 * Opt-in: requires instrumentation args `f04Email` / `f04Password` for the shared
 * test account. L3 performs a real password change and restores the original in
 * `finally`; L6 toggles airplane mode and restores networking in `finally`.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ProfileLiveTest {
    private val args = InstrumentationRegistry.getArguments()
    private val email: String?
        get() = args.getString("f04Email")
    private val password: String?
        get() = args.getString("f04Password")

    private fun credentials(): Pair<String, String> {
        assumeNotNull("Pass -e f04Email <email> -e f04Password <pwd> to run F04 live tests", email)
        assumeNotNull("Pass -e f04Email <email> -e f04Password <pwd> to run F04 live tests", password)
        return requireNotNull(email) to requireNotNull(password)
    }

    private suspend fun signedIn(): TestEnv {
        val (mail, pwd) = credentials()
        val provider = SupabaseClientProvider()
        val client = provider.get()
        if (client.auth.currentSessionOrNull() == null) {
            // Retry: L6 restores connectivity in finally but the radio takes a
            // few seconds to come back before the next test signs in.
            withTimeout(45_000) {
                var signedIn = false
                while (!signedIn) {
                    try {
                        client.auth.signInWith(Email) {
                            this.email = mail
                            this.password = pwd
                        }
                        signedIn = true
                    } catch (_: Exception) {
                        delay(2_000)
                    }
                }
            }
        }
        val profileRepo = SupabaseProfileRepositoryImpl(provider)
        val authRepo = SupabaseAuthRepositoryImpl(provider, OAuthDeeplinkCoordinator())
        return TestEnv(provider, profileRepo, authRepo, mail, pwd)
    }

    private class TestEnv(
        val provider: SupabaseClientProvider,
        val profileRepo: SupabaseProfileRepositoryImpl,
        val authRepo: SupabaseAuthRepositoryImpl,
        val email: String,
        val password: String,
    ) {
        val client get() = provider.get()

        suspend fun trySignIn(
            mail: String,
            pwd: String,
        ): Boolean =
            try {
                client.auth.signInWith(Email) {
                    email = mail
                    password = pwd
                }
                true
            } catch (_: Exception) {
                false
            }
    }

    @Test
    fun l1_getProfileReturnsTestAccount() {
        runBlocking {
            val env = signedIn()
            val profile = withTimeout(30_000) { env.profileRepo.getProfile() }.getOrThrow()
            assertEquals(env.email, profile.email)
            assertTrue("Email account must allow password change", profile.canChangePassword)
            Log.i(EVIDENCE_TAG, "L1 PASS email=match canChangePassword=${profile.canChangePassword}")
        }
    }

    @Test
    fun l2_updateNameRoundTripAndRestore() {
        runBlocking {
            val env = signedIn()
            val original = withTimeout(30_000) { env.profileRepo.getProfile() }.getOrThrow().name
            val temp = "F04C Smoke ${Random.nextInt(1000, 9999)}"
            try {
                val updated = withTimeout(30_000) { env.profileRepo.updateName(temp) }.getOrThrow()
                assertEquals(temp, updated.name)
                val reread = withTimeout(30_000) { env.profileRepo.getProfile() }.getOrThrow()
                assertEquals(temp, reread.name)
            } finally {
                val restored = withTimeout(30_000) { env.profileRepo.updateName(original) }.getOrThrow()
                assertEquals("Original name must be restored", original, restored.name)
                val reread = withTimeout(30_000) { env.profileRepo.getProfile() }.getOrThrow()
                assertEquals(original, reread.name)
            }
            Log.i(EVIDENCE_TAG, "L2 PASS rename=verified restore=verified")
        }
    }

    @Test
    fun l3_changePasswordRoundTripAndRestore() {
        runBlocking {
            val env = signedIn()
            val temp = "${env.password}-F04c!"
            var changed = false
            var tempVerified = false
            try {
                try {
                    withTimeout(30_000) { env.profileRepo.changePassword(env.password, temp) }.getOrThrow()
                    changed = true
                } catch (e: Exception) {
                    // The call may still have applied the change on the server;
                    // detect that via a temp-password sign-in before rethrowing.
                    changed = env.trySignIn(env.email, temp)
                    throw e
                }
                assertTrue("Fresh sign-in with the temp password must work", env.trySignIn(env.email, temp))
                tempVerified = true
                assertTrue("Sign-in with the old password must now fail", !env.trySignIn(env.email, env.password))
            } finally {
                // Restore whenever the password may have changed.
                if (changed) {
                    // changePassword re-authenticates internally; trySignIn only
                    // primes the client session, so its result is ignored.
                    env.trySignIn(env.email, temp)
                    withTimeout(30_000) { env.profileRepo.changePassword(temp, env.password) }.getOrThrow()
                    assertTrue(
                        "RESTORE FAILED: original password must sign in again",
                        env.trySignIn(env.email, env.password),
                    )
                }
            }
            Log.i(EVIDENCE_TAG, "L3 PASS changed=true tempSignIn=$tempVerified restored=verified")
        }
    }

    @Test
    fun l4_wrongCurrentPasswordRejected() {
        runBlocking {
            val env = signedIn()
            val result =
                withTimeout(30_000) {
                    env.profileRepo.changePassword("definitely-wrong-F04c!", "irrelevant-9x!")
                }
            val error = result.exceptionOrNull()
            assertTrue(
                "Expected WrongCurrentPassword, got ${error?.javaClass?.simpleName}: ${error?.message}",
                error is ProfileError.WrongCurrentPassword,
            )
            assertTrue("Original password must still sign in", env.trySignIn(env.email, env.password))
            Log.i(EVIDENCE_TAG, "L4 PASS wrongCurrent=WrongCurrentPassword originalStillWorks=true")
        }
    }

    @Test
    fun l5_samePasswordRejected() {
        runBlocking {
            val env = signedIn()
            val result =
                withTimeout(30_000) {
                    env.profileRepo.changePassword(env.password, env.password)
                }
            val error = result.exceptionOrNull()
            assertTrue(
                "Expected SamePassword per contract 3.6, got ${error?.javaClass?.simpleName}: ${error?.message}",
                error is ProfileError.SamePassword,
            )
            Log.i(EVIDENCE_TAG, "L5 PASS samePassword=SamePassword")
        }
    }

    @Test
    fun l6_signOutWhileOfflineClearsSession() {
        runBlocking {
            val env = signedIn()
            val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
            try {
                // Best-effort connectivity kill; airplane mode alone does not always
                // cut emulator networking, so wifi/data are toggled too.
                uiAutomation.executeShellCommand("cmd connectivity airplane-mode enable").close()
                uiAutomation.executeShellCommand("svc wifi disable").close()
                uiAutomation.executeShellCommand("svc data disable").close()
                withTimeout(30_000) { env.authRepo.signOut() }
                assertNull(env.client.auth.currentSessionOrNull())
                val status =
                    withTimeout(30_000) {
                        env.client.auth.sessionStatus
                            .first { it !is SessionStatus.Initializing }
                    }
                assertTrue("Expected NotAuthenticated, got $status", status is SessionStatus.NotAuthenticated)
            } finally {
                uiAutomation.executeShellCommand("cmd connectivity airplane-mode disable").close()
                uiAutomation.executeShellCommand("svc wifi enable").close()
                uiAutomation.executeShellCommand("svc data enable").close()
            }
            Log.i(EVIDENCE_TAG, "L6 PASS offlineSignOut sessionCleared=true status=NotAuthenticated")
        }
    }

    @Test
    fun l7_getProfileAfterSignOutIsUnauthorized() {
        runBlocking {
            val env = signedIn()
            // Ensure a clean signed-out state (covers running L7 standalone too).
            try {
                env.authRepo.signOut()
            } catch (_: Exception) {
            }
            val result = withTimeout(30_000) { env.profileRepo.getProfile() }
            val error = result.exceptionOrNull()
            assertTrue(
                "Expected Unauthorized, got ${error?.javaClass?.simpleName}: ${error?.message}",
                error is ProfileError.Unauthorized,
            )
            // Leave the account signed in for later manual checks.
            assertTrue(env.trySignIn(env.email, env.password))
            Log.i(EVIDENCE_TAG, "L7 PASS getProfileAfterSignOut=Unauthorized reSignIn=true")
        }
    }

    private companion object {
        const val EVIDENCE_TAG = "F04C_EVIDENCE"
    }
}
