package com.fridgewise.app.feature.profile.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import com.fridgewise.app.feature.profile.domain.usecase.ProfileNameValidation
import com.fridgewise.app.feature.profile.domain.usecase.ValidateProfileNameUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface EditProfileUiEffect {
    data object Saved : EditProfileUiEffect
}

@HiltViewModel
class EditProfileViewModel
    @Inject
    constructor(
        private val profileRepository: ProfileRepository,
        private val validateName: ValidateProfileNameUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(EditProfileUiState())
        val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<EditProfileUiEffect>(extraBufferCapacity = 2)
        val effects: SharedFlow<EditProfileUiEffect> = _effects.asSharedFlow()

        private var loading = false

        init {
            load()
        }

        private fun seedProfile(profile: UserProfile) {
            _uiState.update {
                it.copy(
                    hasProfile = true,
                    email = profile.email,
                    avatarUrl = profile.avatarUrl,
                    originalName = ValidateProfileNameUseCase.normalize(profile.name),
                    name = profile.name,
                )
            }
            onNameChange(profile.name)
        }

        fun load() {
            if (loading) return
            loading = true
            profileRepository.profile.value?.let { seedProfile(it) }
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            viewModelScope.launch {
                profileRepository
                    .getProfile()
                    .onSuccess { profile ->
                        seedProfile(profile)
                        _uiState.update { it.copy(isLoading = false) }
                    }.onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                loadError = error.toUiText(),
                                errorMessage = if (it.hasProfile) error.toUiText() else null,
                            )
                        }
                    }
                loading = false
            }
        }

        fun onNameChange(value: String) {
            val error =
                when (validateName(value)) {
                    is ProfileNameValidation.Valid -> {
                        null
                    }

                    ProfileNameValidation.Invalid.EMPTY -> {
                        UiText.Resource(R.string.profile_name_required)
                    }

                    ProfileNameValidation.Invalid.TOO_LONG -> {
                        UiText.Resource(
                            R.string.profile_name_too_long,
                            listOf(ValidateProfileNameUseCase.NAME_MAX_LENGTH),
                        )
                    }
                }
            _uiState.update {
                it.copy(
                    name = value,
                    nameError = error,
                    isNameValid = error == null,
                )
            }
        }

        fun save() {
            val current = _uiState.value
            if (!current.canSave) return
            when (val validation = validateName(current.name)) {
                is ProfileNameValidation.Valid -> {
                    viewModelScope.launch {
                        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
                        profileRepository
                            .updateName(validation.name)
                            .onSuccess {
                                _effects.tryEmit(EditProfileUiEffect.Saved)
                            }.onFailure { error ->
                                _uiState.update {
                                    it.copy(
                                        isSaving = false,
                                        errorMessage = error.toUiText(),
                                    )
                                }
                            }
                    }
                }

                ProfileNameValidation.Invalid.EMPTY -> {
                    _uiState.update {
                        it.copy(nameError = UiText.Resource(R.string.profile_name_required))
                    }
                }

                ProfileNameValidation.Invalid.TOO_LONG -> {
                    _uiState.update {
                        it.copy(
                            nameError =
                                UiText.Resource(
                                    R.string.profile_name_too_long,
                                    listOf(ValidateProfileNameUseCase.NAME_MAX_LENGTH),
                                ),
                        )
                    }
                }
            }
        }

        private fun Throwable.toUiText(): UiText =
            when (this) {
                is ProfileError.Network -> UiText.Resource(R.string.profile_error_network)
                is ProfileError.Unauthorized -> UiText.Resource(R.string.account_error_session_expired)
                else -> UiText.Resource(R.string.profile_error_generic)
            }
    }
