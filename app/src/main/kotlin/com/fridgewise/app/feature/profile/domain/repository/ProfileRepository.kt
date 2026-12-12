package com.fridgewise.app.feature.profile.domain.repository

import com.fridgewise.app.feature.profile.domain.model.UserProfile
import kotlinx.coroutines.flow.StateFlow

interface ProfileRepository {
    /**
     * In-memory cache of the current user's profile (never another user's).
     * Updated by [getProfile]/[updateName] success, cleared on sign-out.
     */
    val profile: StateFlow<UserProfile?>

    suspend fun getProfile(): Result<UserProfile>

    suspend fun updateName(name: String): Result<UserProfile>

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit>
}
