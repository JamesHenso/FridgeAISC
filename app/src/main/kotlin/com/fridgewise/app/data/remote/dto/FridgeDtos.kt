package com.fridgewise.app.data.remote.dto

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.model.JoinFridgeStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.time.Instant
import java.util.Locale

@Serializable
data class ApiSuccessEnvelope<T>(
    val success: Boolean,
    val data: T,
)

@Serializable
data class ApiErrorEnvelope(
    val success: Boolean = false,
    val error: ApiErrorBody? = null,
)

@Serializable
data class ApiErrorBody(
    val code: String = "INTERNAL_ERROR",
    val message: String = "",
    val details: JsonElement? = null,
    val requestId: String? = null,
)

@Serializable
data class FridgeSummaryDto(
    val id: String,
    val name: String,
    val role: String,
)

@Serializable
data class CreateFridgeRequestDto(
    val name: String,
)

@Serializable
data class CreateFridgeResponseDto(
    @SerialName("fridge_id")
    val fridgeId: String,
    val name: String,
    val role: String,
)

@Serializable
data class RenameFridgeRequestDto(
    val name: String,
)

@Serializable
data class JoinFridgeRequestDto(
    @SerialName("invite_code")
    val inviteCode: String,
)

@Serializable
data class JoinFridgeResponseDto(
    val status: String,
    @SerialName("fridge_id")
    val fridgeId: String,
    val name: String,
    val role: String,
)

@Serializable
data class FridgeInviteCodeDto(
    @SerialName("fridge_id")
    val fridgeId: String,
    @SerialName("invite_code")
    val inviteCode: String? = null,
    @SerialName("expires_at")
    val expiresAt: String? = null,
    @SerialName("rotated_at")
    val rotatedAt: String? = null,
    @SerialName("is_expired")
    val isExpired: Boolean = false,
)

@Serializable
data class RotateInviteCodeRequestDto(
    @SerialName("ttl_days")
    val ttlDays: Int,
)

@Serializable
data class UserSettingsDto(
    @SerialName("user_id")
    val userId: String,
    @SerialName("active_fridge_id")
    val activeFridgeId: String? = null,
    val timezone: String = "Asia/Ho_Chi_Minh",
)

@Serializable
data class UpdateActiveFridgeRequestDto(
    @SerialName("active_fridge_id")
    val activeFridgeId: String?,
)

fun FridgeSummaryDto.toDomain(): Fridge =
    Fridge(
        id = id,
        name = name,
        role = parseFridgeRole(role),
    )

fun CreateFridgeResponseDto.toDomain(): Fridge =
    Fridge(
        id = fridgeId,
        name = name,
        role = parseFridgeRole(role),
    )

fun JoinFridgeResponseDto.toDomain(): JoinFridgeResult {
    val parsedStatus =
        when (status.uppercase(Locale.ROOT)) {
            "JOINED" -> {
                JoinFridgeStatus.JOINED
            }

            "ALREADY_MEMBER" -> {
                JoinFridgeStatus.ALREADY_MEMBER
            }

            else -> {
                throw FridgeError.Unknown("Phản hồi không hợp lệ khi tham gia tủ lạnh.")
            }
        }
    return JoinFridgeResult(
        status = parsedStatus,
        fridge =
            Fridge(
                id = fridgeId,
                name = name,
                role = parseFridgeRole(role),
            ),
    )
}

fun FridgeInviteCodeDto.toDomain(): FridgeInviteCode =
    FridgeInviteCode(
        fridgeId = fridgeId,
        code = inviteCode?.takeIf { !isExpired },
        expiresAt = expiresAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
        isExpired = isExpired,
    )

private fun parseFridgeRole(raw: String): FridgeRole =
    when (raw.uppercase(Locale.ROOT)) {
        "OWNER" -> FridgeRole.OWNER
        "EDITOR" -> FridgeRole.EDITOR
        else -> FridgeRole.VIEWER
    }
