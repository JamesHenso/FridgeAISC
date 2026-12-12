package com.fridgewise.app.feature.profile.edit

import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.profile.domain.usecase.ValidateProfileNameUseCase

/** UiState per docs/contracts/F04_PROFILE_LOGOUT.md §5. */
data class EditProfileUiState(
    val isLoading: Boolean = true,
    val hasProfile: Boolean = false,
    val loadError: UiText? = null,
    val email: String = "",
    val avatarUrl: String? = null,
    val originalName: String = "",
    val name: String = "",
    val nameError: UiText? = null,
    val isSaving: Boolean = false,
    val errorMessage: UiText? = null,
    val isNameValid: Boolean = false,
) {
    /** Dirty vs originalName, valid, not saving — spec §5. */
    val canSave: Boolean
        get() =
            hasProfile && !isLoading && !isSaving && isNameValid &&
                ValidateProfileNameUseCase.normalize(name) != originalName
}
