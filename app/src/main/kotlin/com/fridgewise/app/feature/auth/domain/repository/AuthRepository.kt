package com.fridgewise.app.feature.auth.domain.repository

import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import kotlinx.coroutines.flow.Flow

sealed interface AuthSessionState {
    data object Loading : AuthSessionState

    data object SignedOut : AuthSessionState

    data object ConfigurationError : AuthSessionState

    data object RefreshFailure : AuthSessionState

    data class Authenticated(
        val sessionId: String,
        val email: String,
        val isRecovery: Boolean = false,
    ) : AuthSessionState
}

interface AuthRepository {
    val sessionState: Flow<AuthSessionState>

    suspend fun signIn(
        email: String,
        password: String,
    )

    suspend fun signInWithGoogle()

    /** @throws com.fridgewise.app.feature.auth.domain.model.SignUpException on a mapped Auth error. */
    suspend fun signUp(request: SignUpRequest): SignUpOutcome

    /** @throws com.fridgewise.app.feature.auth.domain.model.ForgotPasswordException on a mapped Auth error. */
    suspend fun sendPasswordResetEmail(email: String)

    /** @throws com.fridgewise.app.feature.auth.domain.model.ResetPasswordException on a mapped Auth error. */
    suspend fun updatePassword(newPassword: String)

    suspend fun endPasswordRecovery() = signOut()

    /** Calls the idempotent `ensure_default_fridge` RPC for the signed-in user. */
    suspend fun ensureActiveFridge()

    suspend fun signOut()
}
