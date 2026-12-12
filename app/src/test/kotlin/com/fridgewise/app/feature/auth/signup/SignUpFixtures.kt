package com.fridgewise.app.feature.auth.signup

import com.fridgewise.app.feature.auth.domain.model.SignUpException
import com.fridgewise.app.feature.auth.domain.model.SignUpForm
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Fixtures from docs/contracts/F02_SIGN_UP.md §7.1. */
object SignUpFixtures {
    val VALID_FORM =
        SignUpForm(
            name = "Nguyễn Hoàng Nam",
            fridgeName = "Tủ nhà Nam",
            email = "nam@example.com",
            password = "matkhau123",
            confirmPassword = "matkhau123",
            acceptedTerms = true,
        )

    val VALID_REQUEST =
        SignUpRequest(
            name = "Nguyễn Hoàng Nam",
            fridgeName = "Tủ nhà Nam",
            email = "nam@example.com",
            password = "matkhau123",
        )
}

class FakeSignUpAuthRepository(
    private val result: suspend () -> SignUpOutcome = { SignUpOutcome.SignedIn },
) : AuthRepository {
    var signUpCalls = 0
    var lastRequest: SignUpRequest? = null
    var ensureActiveFridgeCalls = 0
    var ensureActiveFridgeError: Exception? = null

    /** When set, signUp suspends until completed (to observe the Submitting state). */
    var gate: CompletableDeferred<Unit>? = null

    override val sessionState: Flow<AuthSessionState> = flowOf(AuthSessionState.SignedOut)

    override suspend fun signIn(
        email: String,
        password: String,
    ) = Unit

    override suspend fun signInWithGoogle() = Unit

    override suspend fun signUp(request: SignUpRequest): SignUpOutcome {
        signUpCalls++
        lastRequest = request
        gate?.await()
        return result()
    }

    override suspend fun sendPasswordResetEmail(email: String) = Unit

    override suspend fun updatePassword(newPassword: String) = Unit

    override suspend fun ensureActiveFridge() {
        ensureActiveFridgeCalls++
        ensureActiveFridgeError?.let { throw it }
    }

    override suspend fun signOut() = Unit

    companion object {
        fun failing(exception: Exception) = FakeSignUpAuthRepository(result = { throw exception })

        fun failingWith(error: com.fridgewise.app.feature.auth.domain.model.SignUpError) =
            failing(SignUpException(error))
    }
}
