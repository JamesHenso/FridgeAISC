package com.fridgewise.app.domain.model

import java.time.Instant

enum class FridgeRole {
    OWNER,
    EDITOR,
    VIEWER,
}

data class Fridge(
    val id: String,
    val name: String,
    val role: FridgeRole,
) {
    val canRename: Boolean
        get() = role == FridgeRole.OWNER

    val canAddFood: Boolean
        get() = role == FridgeRole.OWNER || role == FridgeRole.EDITOR
}

enum class JoinFridgeStatus {
    JOINED,
    ALREADY_MEMBER,
}

data class FridgeInviteCode(
    val fridgeId: String,
    val code: String?,
    val expiresAt: Instant?,
    val isExpired: Boolean,
)

data class JoinFridgeResult(
    val status: JoinFridgeStatus,
    val fridge: Fridge,
    val activated: Boolean = false,
)

data class FridgeWorkspace(
    val fridges: List<Fridge>,
    val activeFridgeId: String?,
    val fallbackFromUnavailableFridge: Boolean = false,
)

sealed class FridgeError(
    override val message: String,
) : Exception(message) {
    class Validation(
        message: String,
    ) : FridgeError(message)

    class DuplicateName(
        message: String,
    ) : FridgeError(message)

    class Forbidden(
        message: String,
    ) : FridgeError(message)

    class NotFound(
        message: String,
    ) : FridgeError(message)

    class Unauthorized(
        message: String,
    ) : FridgeError(message)

    class RateLimited(
        message: String,
    ) : FridgeError(message)

    class Network(
        message: String,
    ) : FridgeError(message)

    class Unknown(
        message: String,
    ) : FridgeError(message)
}
