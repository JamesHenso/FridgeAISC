package com.fridgewise.app.feature.profile.data

import com.fridgewise.app.feature.profile.domain.model.UserProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Row shape of PostgREST `public.profiles` (docs/contracts/F04_PROFILE_LOGOUT.md §3.1). */
@Serializable
internal data class ProfileDto(
    val id: String,
    val email: String,
    val name: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

internal fun ProfileDto.toDomain(
    canChangePassword: Boolean,
    avatarUrl: String? = this.avatarUrl,
): UserProfile =
    UserProfile(
        id = id,
        email = email,
        name = name,
        avatarUrl = avatarUrl,
        canChangePassword = canChangePassword,
    )
