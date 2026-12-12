package com.fridgewise.app.feature.auth.signup

import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.usecase.SignUpUseCase
import com.fridgewise.app.feature.auth.signup.SignUpFixtures.VALID_REQUEST
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Contract D6 / E10: ensure an active fridge after a session, never block on it. */
class SignUpUseCaseTest {
    @Test
    fun `signed in triggers ensureActiveFridge`() =
        runTest {
            val repository = FakeSignUpAuthRepository()

            val outcome = SignUpUseCase(repository)(VALID_REQUEST)

            assertEquals(SignUpOutcome.SignedIn, outcome)
            assertEquals(1, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `confirmation required does not touch fridges`() =
        runTest {
            val repository = FakeSignUpAuthRepository(result = { SignUpOutcome.ConfirmationRequired("a@b.co") })

            SignUpUseCase(repository)(VALID_REQUEST)

            assertEquals(0, repository.ensureActiveFridgeCalls)
        }

    @Test
    fun `E10 ensureActiveFridge failure still returns SignedIn`() =
        runTest {
            val repository = FakeSignUpAuthRepository().apply { ensureActiveFridgeError = IllegalStateException() }

            val outcome = SignUpUseCase(repository)(VALID_REQUEST)

            assertEquals(SignUpOutcome.SignedIn, outcome)
        }
}
