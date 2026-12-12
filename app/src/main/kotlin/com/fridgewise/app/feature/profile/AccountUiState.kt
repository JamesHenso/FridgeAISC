package com.fridgewise.app.feature.profile

import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.profile.domain.model.UserProfile

/** UiState shapes per docs/contracts/F04_PROFILE_LOGOUT.md §5. */
data class AccountUiState(
    val profile: ProfileSection = ProfileSection.Loading,
    val fridgeSummary: FridgeSummary? = null,
    val isSignOutDialogVisible: Boolean = false,
    val isSigningOut: Boolean = false,
)

sealed interface ProfileSection {
    data object Loading : ProfileSection

    data class Loaded(
        val profile: UserProfile,
    ) : ProfileSection

    data class Error(
        val message: UiText,
        val isUnauthorized: Boolean,
    ) : ProfileSection
}

data class FridgeSummary(
    val activeFridgeName: String?,
    val fridgeCount: Int,
)
