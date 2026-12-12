package com.fridgewise.app.core.network

import io.github.jan.supabase.exceptions.HttpRequestException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PasswordRecoveryDeeplinkState {
    data object Idle : PasswordRecoveryDeeplinkState

    data class Exchanging(
        val attemptId: Long,
    ) : PasswordRecoveryDeeplinkState

    data class Ready(
        val attemptId: Long,
    ) : PasswordRecoveryDeeplinkState

    data class Failed(
        val error: Throwable,
    ) : PasswordRecoveryDeeplinkState
}

@Singleton
class OAuthDeeplinkCoordinator
    @Inject
    constructor() {
        private val attemptCounter = AtomicLong(0L)
        private val processedRecoveryCallbacks = LinkedHashSet<String>()
        private var inFlightRecoveryAttempt: Pair<Long, String>? = null
        private var invalidatedReadyAttemptId: Long? = null

        private val _callbackErrors = MutableSharedFlow<Throwable>(extraBufferCapacity = 4)
        val callbackErrors: SharedFlow<Throwable> = _callbackErrors.asSharedFlow()

        private val _passwordRecoveryState =
            MutableStateFlow<PasswordRecoveryDeeplinkState>(PasswordRecoveryDeeplinkState.Idle)
        val passwordRecoveryState: StateFlow<PasswordRecoveryDeeplinkState> =
            _passwordRecoveryState.asStateFlow()

        fun onCallbackError(error: Throwable) {
            _callbackErrors.tryEmit(error)
        }

        @Synchronized
        fun onPasswordRecoveryStarted(): Long {
            val attemptId = attemptCounter.incrementAndGet()
            inFlightRecoveryAttempt = null
            invalidatedReadyAttemptId = null
            _passwordRecoveryState.value = PasswordRecoveryDeeplinkState.Exchanging(attemptId)
            return attemptId
        }

        /**
         * Starts a one-time recovery exchange unless an exchange is already in flight or this
         * callback was already processed in this app process.
         * The caller supplies a non-reversible digest, never the authorization code itself.
         */
        @Synchronized
        fun tryStartPasswordRecovery(callbackDigest: String): Long? {
            val current = _passwordRecoveryState.value
            if (current is PasswordRecoveryDeeplinkState.Exchanging) {
                return null
            }
            if (!processedRecoveryCallbacks.add(callbackDigest)) return null
            if (processedRecoveryCallbacks.size > MAX_TRACKED_RECOVERY_CALLBACKS) {
                processedRecoveryCallbacks.remove(processedRecoveryCallbacks.first())
            }
            val attemptId = onPasswordRecoveryStarted()
            inFlightRecoveryAttempt = attemptId to callbackDigest
            return attemptId
        }

        @Synchronized
        fun onPasswordRecoveryReady(attemptId: Long) {
            val current = _passwordRecoveryState.value
            if (current is PasswordRecoveryDeeplinkState.Exchanging && current.attemptId == attemptId) {
                inFlightRecoveryAttempt = null
                invalidatedReadyAttemptId = null
                _passwordRecoveryState.value = PasswordRecoveryDeeplinkState.Ready(attemptId)
            }
        }

        /**
         * Marks an active [PasswordRecoveryDeeplinkState.Ready] session as invalidated so incoming
         * error links can override it.
         */
        @Synchronized
        fun invalidatePasswordRecovery(attemptId: Long) {
            val current = _passwordRecoveryState.value
            if (current is PasswordRecoveryDeeplinkState.Ready && current.attemptId == attemptId) {
                invalidatedReadyAttemptId = attemptId
            }
        }

        @Synchronized
        fun onPasswordRecoveryCompleted() {
            inFlightRecoveryAttempt = null
            invalidatedReadyAttemptId = null
            _passwordRecoveryState.value = PasswordRecoveryDeeplinkState.Idle
        }

        @Synchronized
        fun onPasswordRecoveryError(
            error: Throwable,
            attemptId: Long? = null,
        ) {
            val current = _passwordRecoveryState.value
            if (current is PasswordRecoveryDeeplinkState.Exchanging && current.attemptId != attemptId) return
            if (current !is PasswordRecoveryDeeplinkState.Exchanging && attemptId != null) return
            if (current is PasswordRecoveryDeeplinkState.Ready && invalidatedReadyAttemptId != current.attemptId) return
            val activeAttempt = inFlightRecoveryAttempt
            if (attemptId != null && activeAttempt?.first == attemptId && error.isRetryableNetworkError()) {
                processedRecoveryCallbacks.remove(activeAttempt.second)
            }
            inFlightRecoveryAttempt = null
            invalidatedReadyAttemptId = null
            _passwordRecoveryState.value = PasswordRecoveryDeeplinkState.Failed(error)
        }

        @Synchronized
        fun clearPasswordRecoveryError() {
            if (_passwordRecoveryState.value is PasswordRecoveryDeeplinkState.Failed) {
                _passwordRecoveryState.value = PasswordRecoveryDeeplinkState.Idle
            }
        }

        private fun Throwable.isRetryableNetworkError(): Boolean = this is HttpRequestException || this is IOException

        companion object {
            fun isOAuthCallbackUri(
                scheme: String?,
                host: String?,
            ): Boolean =
                scheme == SupabaseClientProvider.OAUTH_SCHEME &&
                    host == SupabaseClientProvider.OAUTH_HOST

            fun isSupportedCallbackUri(
                scheme: String?,
                host: String?,
            ): Boolean =
                isOAuthCallbackUri(scheme, host) ||
                    (
                        scheme == SupabaseClientProvider.OAUTH_SCHEME &&
                            host == SupabaseClientProvider.PASSWORD_RESET_HOST
                    )

            fun isPasswordRecoveryUri(
                scheme: String?,
                host: String?,
                path: String?,
                queryType: String? = null,
                fragment: String? = null,
            ): Boolean {
                if (
                    scheme == SupabaseClientProvider.OAUTH_SCHEME &&
                    host == SupabaseClientProvider.PASSWORD_RESET_HOST
                ) {
                    return true
                }
                if (!isOAuthCallbackUri(scheme, host)) return false
                val normalizedPath = path?.trimEnd('/')
                if (normalizedPath == SupabaseClientProvider.PASSWORD_RESET_PATH) return true
                if (queryType.equals("recovery", ignoreCase = true)) return true
                val fragmentParams = parseKeyValues(fragment)
                return fragmentParams["type"].equals("recovery", ignoreCase = true)
            }

            fun extractCallbackError(
                queryError: String?,
                queryErrorDescription: String?,
                fragment: String?,
                queryErrorCode: String? = null,
            ): String? {
                val cleanQueryError = queryError?.takeIf { it.isNotBlank() }
                val cleanQueryErrorCode = queryErrorCode?.takeIf { it.isNotBlank() }
                if (cleanQueryError != null || cleanQueryErrorCode != null) {
                    return queryErrorDescription?.takeIf { it.isNotBlank() }
                        ?: cleanQueryError
                        ?: cleanQueryErrorCode
                }
                val fragmentParams = parseKeyValues(fragment)
                val fragmentError = fragmentParams["error"]?.takeIf { it.isNotBlank() }
                val fragmentErrorCode = fragmentParams["error_code"]?.takeIf { it.isNotBlank() }
                if (fragmentError == null && fragmentErrorCode == null) return null
                return fragmentParams["error_description"]?.takeIf { it.isNotBlank() }
                    ?: fragmentError
                    ?: fragmentErrorCode
            }

            private fun parseKeyValues(raw: String?): Map<String, String> {
                if (raw.isNullOrBlank()) return emptyMap()
                return raw
                    .split('&')
                    .mapNotNull { entry ->
                        val separator = entry.indexOf('=')
                        if (separator <= 0) {
                            null
                        } else {
                            entry.substring(0, separator) to entry.substring(separator + 1)
                        }
                    }.toMap()
            }

            private const val MAX_TRACKED_RECOVERY_CALLBACKS = 16
        }
    }
