package com.fridgewise.app.feature.profile.password

import com.fridgewise.app.core.ui.UiText

/** UiState per docs/contracts/F04_PROFILE_LOGOUT.md §5. */
data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val currentError: UiText? = null,
    val newError: UiText? = null,
    val confirmError: UiText? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: UiText? = null,
)
