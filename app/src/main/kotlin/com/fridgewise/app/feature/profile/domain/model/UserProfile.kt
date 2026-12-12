package com.fridgewise.app.feature.profile.domain.model

data class UserProfile(
    val id: String,
    val email: String,
    val name: String,
    val avatarUrl: String?,
    val canChangePassword: Boolean,
)

sealed class ProfileError(
    message: String,
) : Exception(message) {
    class Network(
        message: String,
    ) : ProfileError(message)

    class Unauthorized(
        message: String,
    ) : ProfileError(message)

    class WrongCurrentPassword(
        message: String,
    ) : ProfileError(message)

    class WeakPassword(
        message: String,
    ) : ProfileError(message)

    class SamePassword(
        message: String,
    ) : ProfileError(message)

    class RateLimited(
        message: String,
    ) : ProfileError(message)

    class Unknown(
        message: String,
    ) : ProfileError(message)
}
