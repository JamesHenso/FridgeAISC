package com.fridgewise.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.network.PasswordRecoveryDeeplinkState
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.domain.usecase.ValidateAuthInputUseCase
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.auth.domain.repository.AuthSessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel
    @Inject
    constructor(
        private val repository: AuthRepository,
        private val validator: ValidateAuthInputUseCase,
        private val oauthDeeplinkCoordinator: OAuthDeeplinkCoordinator,
    ) : ViewModel() {
        internal constructor(
            repository: AuthRepository,
            oauthDeeplinkCoordinator: OAuthDeeplinkCoordinator = OAuthDeeplinkCoordinator(),
        ) : this(repository, ValidateAuthInputUseCase(), oauthDeeplinkCoordinator)

        private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Loading)
        val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()
        private var ensureFridgeJob: Job? = null

        init {
            viewModelScope.launch {
                var preparedSessionId: String? = null
                var previousSession: AuthSessionState? = null
                combine(
                    repository.sessionState,
                    oauthDeeplinkCoordinator.passwordRecoveryState,
                ) { session, recoveryState ->
                    session to recoveryState
                }.collect { (session, recoveryState) ->
                    val currentUi = _uiState.value
                    _uiState.value =
                        when (session) {
                            AuthSessionState.Loading -> {
                                AuthUiState.Loading
                            }

                            AuthSessionState.SignedOut -> {
                                preparedSessionId = null
                                ensureFridgeJob?.cancel()
                                ensureFridgeJob = null
                                when (recoveryState) {
                                    is PasswordRecoveryDeeplinkState.Exchanging,
                                    is PasswordRecoveryDeeplinkState.Ready,
                                    -> {
                                        AuthUiState.Loading
                                    }

                                    is PasswordRecoveryDeeplinkState.Failed -> {
                                        AuthUiState.SignedOut(
                                            errorMessage = UiText.Resource(R.string.auth_reset_link_invalid_error),
                                            isRecoveryLinkError = true,
                                        )
                                    }

                                    PasswordRecoveryDeeplinkState.Idle -> {
                                        if (previousSession == AuthSessionState.SignedOut &&
                                            currentUi is AuthUiState.SignedOut
                                        ) {
                                            currentUi.copy(isRecoveryLinkError = false)
                                        } else {
                                            AuthUiState.SignedOut()
                                        }
                                    }
                                }
                            }

                            AuthSessionState.ConfigurationError -> {
                                preparedSessionId = null
                                ensureFridgeJob?.cancel()
                                ensureFridgeJob = null
                                AuthUiState.Unavailable(UiText.Resource(R.string.auth_configuration_error))
                            }

                            AuthSessionState.RefreshFailure -> {
                                preparedSessionId = null
                                ensureFridgeJob?.cancel()
                                ensureFridgeJob = null
                                AuthUiState.SignedOut(
                                    errorMessage = UiText.Resource(R.string.auth_refresh_failure),
                                )
                            }

                            is AuthSessionState.Authenticated -> {
                                when (recoveryState) {
                                    is PasswordRecoveryDeeplinkState.Exchanging -> {
                                        AuthUiState.Loading
                                    }

                                    is PasswordRecoveryDeeplinkState.Ready -> {
                                        if (session.isRecovery) {
                                            (currentUi as? AuthUiState.PasswordRecovery)
                                                ?.takeIf { it.attemptId == recoveryState.attemptId }
                                                ?: AuthUiState.PasswordRecovery(
                                                    sessionId = session.sessionId,
                                                    email = session.email,
                                                    attemptId = recoveryState.attemptId,
                                                )
                                        } else {
                                            AuthUiState.Loading
                                        }
                                    }

                                    is PasswordRecoveryDeeplinkState.Failed -> {
                                        ensureDefaultFridgeOnce(session.sessionId, preparedSessionId)?.let {
                                            preparedSessionId = it
                                        }
                                        AuthUiState.Authenticated(
                                            sessionId = session.sessionId,
                                            email = session.email,
                                            errorMessage = UiText.Resource(R.string.auth_reset_link_invalid_error),
                                        )
                                    }

                                    PasswordRecoveryDeeplinkState.Idle -> {
                                        if (session.isRecovery) {
                                            // Keep PasswordRecovery(isCancelling = true) until sessionState emits SignedOut
                                            // so combine() does not flash AuthUiState.Loading on completion/cancellation.
                                            (currentUi as? AuthUiState.PasswordRecovery)
                                                ?.takeIf { it.isCancelling }
                                                ?: AuthUiState.Loading
                                        } else {
                                            ensureDefaultFridgeOnce(session.sessionId, preparedSessionId)?.let {
                                                preparedSessionId = it
                                            }
                                            AuthUiState.Authenticated(session.sessionId, session.email)
                                        }
                                    }
                                }
                            }
                        }
                    previousSession = session
                }
            }

            viewModelScope.launch {
                oauthDeeplinkCoordinator.callbackErrors.collect { error ->
                    if (_uiState.value is AuthUiState.SignedOut) {
                        val isCancelled = error.message?.contains("cancel", ignoreCase = true) == true
                        _uiState.value =
                            AuthUiState.SignedOut(
                                isSubmitting = false,
                                errorMessage =
                                    if (isCancelled) {
                                        null
                                    } else {
                                        UiText.Resource(R.string.auth_google_sign_in_error)
                                    },
                            )
                    }
                }
            }
        }

        fun clearFieldError(
            clearEmail: Boolean = false,
            clearPassword: Boolean = false,
        ) {
            val current = _uiState.value as? AuthUiState.SignedOut ?: return
            if (current.isSubmitting) return
            if (clearEmail || clearPassword) {
                oauthDeeplinkCoordinator.clearPasswordRecoveryError()
            }
            val next =
                current.copy(
                    emailError = if (clearEmail) null else current.emailError,
                    passwordError = if (clearPassword) null else current.passwordError,
                    errorMessage = if (clearEmail || clearPassword) null else current.errorMessage,
                    isRecoveryLinkError = if (clearEmail || clearPassword) false else current.isRecoveryLinkError,
                )
            if (next != current) {
                _uiState.value = next
            }
        }

        fun signIn(
            email: String,
            password: String,
        ) {
            val current = _uiState.value as? AuthUiState.SignedOut ?: return
            if (current.isSubmitting) return
            oauthDeeplinkCoordinator.clearPasswordRecoveryError()

            val normalizedEmail = email.trim()
            val emailError =
                if (validator.validateEmail(normalizedEmail) != null) {
                    UiText.Resource(R.string.auth_invalid_email)
                } else {
                    null
                }
            val passwordError =
                if (validator.validatePassword(password) != null || password.length < MIN_PASSWORD_LENGTH) {
                    UiText.Resource(
                        R.string.auth_password_too_short,
                        listOf(MIN_PASSWORD_LENGTH),
                    )
                } else {
                    null
                }

            if (emailError != null || passwordError != null) {
                _uiState.value =
                    AuthUiState.SignedOut(
                        errorMessage = emailError ?: passwordError,
                        emailError = emailError,
                        passwordError = passwordError,
                    )
                return
            }

            viewModelScope.launch {
                _uiState.value = AuthUiState.SignedOut(isSubmitting = true)
                try {
                    repository.signIn(normalizedEmail, password)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    _uiState.value =
                        AuthUiState.SignedOut(
                            errorMessage = UiText.Resource(R.string.auth_sign_in_error),
                        )
                }
            }
        }

        fun signInWithGoogle() {
            val current = _uiState.value as? AuthUiState.SignedOut ?: return
            if (current.isSubmitting) return
            oauthDeeplinkCoordinator.clearPasswordRecoveryError()

            viewModelScope.launch {
                _uiState.value = AuthUiState.SignedOut(isSubmitting = true)
                try {
                    repository.signInWithGoogle()
                    if (_uiState.value is AuthUiState.SignedOut) {
                        _uiState.value = AuthUiState.SignedOut(isSubmitting = false)
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    val isCancelled = exception.message?.contains("cancel", ignoreCase = true) == true
                    _uiState.value =
                        AuthUiState.SignedOut(
                            isSubmitting = false,
                            errorMessage =
                                if (isCancelled) {
                                    null
                                } else {
                                    UiText.Resource(R.string.auth_google_sign_in_error)
                                },
                        )
                }
            }
        }

        fun completePasswordRecovery() {
            finishPasswordRecovery()
        }

        fun clearPasswordRecoveryBannerError() {
            val current = _uiState.value as? AuthUiState.PasswordRecovery ?: return
            if (current.errorMessage != null) {
                _uiState.value = current.copy(errorMessage = null)
            }
        }

        fun clearAuthenticatedError() {
            val current = _uiState.value as? AuthUiState.Authenticated ?: return
            oauthDeeplinkCoordinator.clearPasswordRecoveryError()
            if (current.errorMessage != null) {
                _uiState.value = current.copy(errorMessage = null)
            }
        }

        fun cancelPasswordRecovery() {
            finishPasswordRecovery()
        }

        private fun finishPasswordRecovery() {
            val current = _uiState.value as? AuthUiState.PasswordRecovery ?: return
            if (current.isCancelling) return
            _uiState.value = current.copy(isCancelling = true, errorMessage = null)
            viewModelScope.launch {
                try {
                    repository.endPasswordRecovery()
                    oauthDeeplinkCoordinator.onPasswordRecoveryCompleted()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    val latest = _uiState.value as? AuthUiState.PasswordRecovery ?: return@launch
                    _uiState.value =
                        latest.copy(
                            isCancelling = false,
                            errorMessage = UiText.Resource(R.string.auth_sign_out_error),
                        )
                }
            }
        }

        fun signOut() {
            viewModelScope.launch {
                try {
                    repository.signOut()
                    oauthDeeplinkCoordinator.onPasswordRecoveryCompleted()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    val current = _uiState.value as? AuthUiState.Authenticated ?: return@launch
                    _uiState.value =
                        current.copy(errorMessage = UiText.Resource(R.string.auth_sign_out_error))
                }
            }
        }

        private fun ensureDefaultFridgeOnce(
            sessionId: String,
            preparedSessionId: String?,
        ): String? {
            if (preparedSessionId == sessionId) return null
            ensureFridgeJob?.cancel()
            ensureFridgeJob =
                viewModelScope.launch {
                    try {
                        repository.ensureActiveFridge()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Auth remains valid; default fridge can be retried later.
                    }
                }
            return sessionId
        }

        companion object {
            const val MIN_PASSWORD_LENGTH = 6
        }
    }
