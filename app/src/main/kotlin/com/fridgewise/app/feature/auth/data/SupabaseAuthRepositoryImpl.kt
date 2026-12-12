package com.fridgewise.app.feature.auth.data

import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.network.PasswordRecoveryDeeplinkState
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordError
import com.fridgewise.app.feature.auth.domain.model.ForgotPasswordException
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordError
import com.fridgewise.app.feature.auth.domain.model.ResetPasswordException
import com.fridgewise.app.feature.auth.domain.model.SignUpError
import com.fridgewise.app.feature.auth.domain.model.SignUpException
import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthSessionMissingException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.exception.SessionRequiredException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.ExperimentalTime

@Singleton
class SupabaseAuthRepositoryImpl
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
        private val recoveryCoordinator: OAuthDeeplinkCoordinator,
    ) : AuthRepository {
        private val auth = clientProvider.getOrNull()?.auth
        private val recoveryAuth by lazy { clientProvider.getRecoveryOrNull()?.auth }
        private val recoveryOperations = Mutex()
        private var updatedRecoveryAttempt: Long? = null
        private val configurationError = clientProvider.configurationError

        override val sessionState: Flow<AuthSessionState> =
            auth
                ?.sessionStatus
                ?.let { normalStatus ->
                    combine(
                        normalStatus,
                        requireNotNull(recoveryAuth).sessionStatus,
                        recoveryCoordinator.passwordRecoveryState,
                    ) { normal, recovery, attempt ->
                        if (attempt is PasswordRecoveryDeeplinkState.Ready) recovery to true else normal to false
                    }
                }?.map { (status, isRecovery) ->
                    when (status) {
                        SessionStatus.Initializing -> {
                            AuthSessionState.Loading
                        }

                        is SessionStatus.Authenticated -> {
                            val user = status.session.user
                            val stableUserId =
                                user?.id?.takeIf { it.isNotBlank() }
                                    ?: user?.email.orEmpty()
                            AuthSessionState.Authenticated(
                                sessionId = stableUserId,
                                email = user?.email.orEmpty(),
                                isRecovery = isRecovery,
                            )
                        }

                        is SessionStatus.NotAuthenticated -> {
                            AuthSessionState.SignedOut
                        }

                        is SessionStatus.RefreshFailure -> {
                            AuthSessionState.RefreshFailure
                        }
                    }
                } ?: flowOf(AuthSessionState.ConfigurationError)

        override suspend fun signIn(
            email: String,
            password: String,
        ) {
            val configuredAuth =
                auth
                    ?: throw IllegalStateException(configurationError ?: "Invalid Supabase configuration.")
            configuredAuth.signInWith(Email) {
                this.email = email
                this.password = password
            }
        }

        override suspend fun signInWithGoogle() {
            val configuredAuth =
                auth
                    ?: throw IllegalStateException(configurationError ?: "Invalid Supabase configuration.")
            configuredAuth.signInWith(Google)
        }

        override suspend fun signUp(request: SignUpRequest): SignUpOutcome {
            val configuredAuth =
                auth
                    ?: throw SignUpException(
                        SignUpError.Unknown,
                        IllegalStateException(configurationError ?: "Invalid Supabase configuration."),
                    )
            try {
                configuredAuth.signUpWith(Email) {
                    email = request.email
                    password = request.password
                    // Read by private.handle_new_user(); never put role/ids here.
                    data =
                        buildJsonObject {
                            put(METADATA_NAME, request.name)
                            put(METADATA_FRIDGE_NAME, request.fridgeName)
                        }
                }
            } catch (exception: AuthWeakPasswordException) {
                throw SignUpException(
                    SignUpErrorMapper.map(exception.errorCode?.value, exception.statusCode, exception.reasons),
                    exception,
                )
            } catch (exception: AuthRestException) {
                throw SignUpException(
                    SignUpErrorMapper.map(exception.errorCode?.value, exception.statusCode),
                    exception,
                )
            } catch (exception: RestException) {
                throw SignUpException(SignUpErrorMapper.map(null, exception.statusCode), exception)
            } catch (exception: HttpRequestException) {
                throw SignUpException(SignUpError.Network, exception)
            } catch (exception: IOException) {
                throw SignUpException(SignUpError.Network, exception)
            }
            // With "Confirm email" enabled Supabase returns no session (contract D5 / E2).
            return if (configuredAuth.currentSessionOrNull() != null) {
                SignUpOutcome.SignedIn
            } else {
                SignUpOutcome.ConfirmationRequired(request.email)
            }
        }

        override suspend fun sendPasswordResetEmail(email: String) {
            val configuredAuth =
                recoveryAuth
                    ?: throw ForgotPasswordException(
                        ForgotPasswordError.ConfigurationError,
                        IllegalStateException(configurationError ?: "Invalid Supabase configuration."),
                    )
            try {
                configuredAuth.resetPasswordForEmail(
                    email = email,
                    redirectUrl = SupabaseClientProvider.PASSWORD_RESET_REDIRECT_URL,
                )
            } catch (exception: AuthRestException) {
                if (ForgotPasswordErrorMapper.shouldReturnGenericSuccess(exception.errorCode?.value)) {
                    return
                }
                throw ForgotPasswordException(
                    ForgotPasswordErrorMapper.map(exception.errorCode?.value, exception.statusCode),
                    exception,
                )
            } catch (exception: RestException) {
                throw ForgotPasswordException(
                    ForgotPasswordErrorMapper.map(null, exception.statusCode),
                    exception,
                )
            } catch (exception: HttpRequestException) {
                throw ForgotPasswordException(ForgotPasswordError.Network, exception)
            } catch (exception: IOException) {
                throw ForgotPasswordException(ForgotPasswordError.Network, exception)
            }
        }

        @OptIn(ExperimentalTime::class)
        override suspend fun updatePassword(newPassword: String) =
            recoveryOperations.withLock {
                val configuredAuth =
                    recoveryAuth
                        ?: throw ResetPasswordException(
                            ResetPasswordError.ConfigurationError,
                            IllegalStateException(configurationError ?: "Invalid Supabase configuration."),
                        )
                val session = configuredAuth.currentSessionOrNull()
                val attempt = recoveryCoordinator.passwordRecoveryState.value as? PasswordRecoveryDeeplinkState.Ready
                if (attempt == null ||
                    attempt.attemptId == updatedRecoveryAttempt ||
                    session == null ||
                    session.expiresAt.toEpochMilliseconds() <= System.currentTimeMillis()
                ) {
                    throw ResetPasswordException(ResetPasswordError.SessionExpired)
                }
                try {
                    configuredAuth.updateUser {
                        password = newPassword
                    }
                    updatedRecoveryAttempt = attempt.attemptId
                    Unit
                } catch (exception: SessionRequiredException) {
                    throw ResetPasswordException(ResetPasswordError.SessionExpired, exception)
                } catch (exception: AuthSessionMissingException) {
                    throw ResetPasswordException(ResetPasswordError.SessionExpired, exception)
                } catch (exception: AuthWeakPasswordException) {
                    throw ResetPasswordException(
                        ResetPasswordErrorMapper.map(
                            errorCode = exception.errorCode?.value,
                            statusCode = exception.statusCode,
                            weakPasswordReasons = exception.reasons,
                        ),
                        exception,
                    )
                } catch (exception: AuthRestException) {
                    throw ResetPasswordException(
                        ResetPasswordErrorMapper.map(exception.errorCode?.value, exception.statusCode),
                        exception,
                    )
                } catch (exception: RestException) {
                    throw ResetPasswordException(
                        ResetPasswordErrorMapper.map(null, exception.statusCode),
                        exception,
                    )
                } catch (exception: HttpRequestException) {
                    throw ResetPasswordException(ResetPasswordError.Network, exception)
                } catch (exception: IOException) {
                    throw ResetPasswordException(ResetPasswordError.Network, exception)
                }
            }

        override suspend fun endPasswordRecovery() =
            recoveryOperations.withLock {
                // Clear the normal session first and end the recovery coordinator state before
                // clearing recoveryAuth so combine() transitions directly to SignedOut without
                // flashing AuthSessionState.Loading.
                auth?.clearSession()
                recoveryCoordinator.onPasswordRecoveryCompleted()
                recoveryAuth?.clearSession()
                updatedRecoveryAttempt = null
                Unit
            }

        override suspend fun ensureActiveFridge() {
            clientProvider.get().postgrest.rpc(ENSURE_DEFAULT_FRIDGE_RPC)
        }

        override suspend fun signOut() {
            val configuredAuth =
                auth
                    ?: throw IllegalStateException(configurationError ?: "Invalid Supabase configuration.")
            // D5: best-effort remote logout, mandatory local wipe. supabase-kt throws
            // before clearing the session on offline/5xx (proven by SupabaseSignOutBehaviorTest).
            try {
                configuredAuth.signOut(SignOutScope.LOCAL)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Remote logout failed; the local session is still cleared below.
            }
            configuredAuth.clearSession()
        }

        private companion object {
            const val METADATA_NAME = "name"
            const val METADATA_FRIDGE_NAME = "fridge_name"
            const val ENSURE_DEFAULT_FRIDGE_RPC = "ensure_default_fridge"
        }
    }
