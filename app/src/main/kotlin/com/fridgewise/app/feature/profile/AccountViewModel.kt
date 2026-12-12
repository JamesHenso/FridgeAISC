package com.fridgewise.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountViewModel
    @Inject
    constructor(
        private val profileRepository: ProfileRepository,
        private val fridgeRepository: FridgeRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(AccountUiState())
        val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

        private var isLoading = false

        init {
            refresh()
        }

        fun refresh() {
            if (isLoading) return
            isLoading = true
            viewModelScope.launch {
                coroutineScope {
                    val profileDeferred = async { profileRepository.getProfile() }
                    val fridgeDeferred = async { loadFridgeSummary() }
                    val profileResult = profileDeferred.await()
                    val fridgeSummary = fridgeDeferred.await()
                    _uiState.update { current ->
                        current.copy(
                            profile =
                                profileResult.fold(
                                    onSuccess = { ProfileSection.Loaded(it) },
                                    onFailure = { error -> error.toProfileSection() },
                                ),
                            fridgeSummary = fridgeSummary,
                        )
                    }
                }
                isLoading = false
            }
        }

        private suspend fun loadFridgeSummary(): FridgeSummary? =
            try {
                coroutineScope {
                    val fridgesDeferred = async { fridgeRepository.getFridges() }
                    val activeIdDeferred = async { fridgeRepository.getActiveFridgeId() }
                    val fridges = fridgesDeferred.await().getOrThrow()
                    val activeId = activeIdDeferred.await().getOrThrow()
                    FridgeSummary(
                        activeFridgeName = fridges.firstOrNull { it.id == activeId }?.name,
                        fridgeCount = fridges.size,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

        fun requestSignOut() {
            _uiState.update { it.copy(isSignOutDialogVisible = true) }
        }

        fun dismissSignOut() {
            _uiState.update { it.copy(isSignOutDialogVisible = false) }
        }

        fun confirmSignOut(onSignOut: () -> Unit) {
            val current = _uiState.value
            if (current.isSigningOut) return
            _uiState.update { it.copy(isSigningOut = true, isSignOutDialogVisible = false) }
            onSignOut()
        }

        private fun Throwable.toProfileSection(): ProfileSection.Error =
            when (this) {
                is ProfileError.Unauthorized -> {
                    ProfileSection.Error(
                        message = UiText.Resource(R.string.account_error_session_expired),
                        isUnauthorized = true,
                    )
                }

                is ProfileError.Network -> {
                    ProfileSection.Error(
                        message = UiText.Resource(R.string.profile_error_network),
                        isUnauthorized = false,
                    )
                }

                else -> {
                    ProfileSection.Error(
                        message = UiText.Resource(R.string.account_error_load),
                        isUnauthorized = false,
                    )
                }
            }
    }
