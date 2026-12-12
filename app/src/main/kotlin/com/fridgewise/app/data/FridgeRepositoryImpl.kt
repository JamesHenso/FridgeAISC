package com.fridgewise.app.data

import com.fridgewise.app.data.remote.FridgeApiService
import com.fridgewise.app.data.remote.dto.ApiErrorEnvelope
import com.fridgewise.app.data.remote.dto.CreateFridgeRequestDto
import com.fridgewise.app.data.remote.dto.JoinFridgeRequestDto
import com.fridgewise.app.data.remote.dto.RenameFridgeRequestDto
import com.fridgewise.app.data.remote.dto.RotateInviteCodeRequestDto
import com.fridgewise.app.data.remote.dto.UpdateActiveFridgeRequestDto
import com.fridgewise.app.data.remote.dto.toDomain
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.repository.FridgeRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FridgeRepositoryImpl
    @Inject
    constructor(
        private val api: FridgeApiService,
        private val json: Json,
    ) : FridgeRepository {
        override suspend fun getFridges(): Result<List<Fridge>> =
            runApiCall {
                api
                    .listMyFridges()
                    .data
                    .map { it.toDomain() }
                    .distinctBy { it.id }
            }

        override suspend fun getActiveFridgeId(): Result<String?> =
            runApiCall {
                api.getSettings().data.activeFridgeId
            }

        override suspend fun setActiveFridgeId(fridgeId: String?): Result<String?> =
            runApiCall {
                api
                    .updateActiveFridge(UpdateActiveFridgeRequestDto(activeFridgeId = fridgeId))
                    .data
                    .activeFridgeId
            }

        override suspend fun createFridge(
            name: String,
            idempotencyKey: String,
        ): Result<Fridge> =
            runApiCall {
                api
                    .createFridge(
                        idempotencyKey = idempotencyKey,
                        body = CreateFridgeRequestDto(name = name),
                    ).data
                    .toDomain()
            }

        override suspend fun renameFridge(
            fridgeId: String,
            name: String,
        ): Result<Fridge> =
            runApiCall {
                api
                    .renameFridge(
                        fridgeId = fridgeId,
                        body = RenameFridgeRequestDto(name = name),
                    ).data
                    .toDomain()
            }

        override suspend fun joinFridgeByInviteCode(inviteCode: String): Result<JoinFridgeResult> =
            runApiCall {
                api
                    .joinFridge(JoinFridgeRequestDto(inviteCode = inviteCode))
                    .data
                    .toDomain()
            }

        override suspend fun getInviteCode(fridgeId: String): Result<FridgeInviteCode> =
            runApiCall {
                api
                    .getInviteCode(fridgeId = fridgeId)
                    .data
                    .toDomain()
            }

        override suspend fun rotateInviteCode(
            fridgeId: String,
            ttlDays: Int,
        ): Result<FridgeInviteCode> =
            runApiCall {
                api
                    .rotateInviteCode(
                        fridgeId = fridgeId,
                        body = RotateInviteCodeRequestDto(ttlDays = ttlDays),
                    ).data
                    .toDomain()
            }

        private suspend fun <T> runApiCall(block: suspend () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (e: HttpException) {
                Result.failure(mapHttpException(e))
            } catch (_: IOException) {
                Result.failure(
                    FridgeError.Network("Không thể kết nối máy chủ. Vui lòng kiểm tra mạng và thử lại."),
                )
            } catch (e: FridgeError) {
                Result.failure(e)
            } catch (_: Exception) {
                Result.failure(
                    FridgeError.Unknown("Đã xảy ra lỗi không mong muốn. Vui lòng thử lại."),
                )
            }

        private fun mapHttpException(exception: HttpException): FridgeError {
            val rawBody = exception.response()?.errorBody()?.string()
            val parsed =
                rawBody?.let {
                    runCatching { json.decodeFromString<ApiErrorEnvelope>(it) }.getOrNull()
                }
            val code = parsed?.error?.code
            val serverMessage = parsed?.error?.message?.takeIf { it.isNotBlank() }
            val reason =
                runCatching {
                    parsed
                        ?.error
                        ?.details
                        ?.jsonObject
                        ?.get("reason")
                        ?.jsonPrimitive
                        ?.content
                }.getOrNull()

            return when {
                exception.code() == 401 || code == "UNAUTHORIZED" -> {
                    FridgeError.Unauthorized(
                        serverMessage ?: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
                    )
                }

                exception.code() == 403 || code == "FORBIDDEN" -> {
                    FridgeError.Forbidden(
                        serverMessage ?: "Bạn không có quyền thực hiện thao tác này.",
                    )
                }

                exception.code() == 404 || code == "NOT_FOUND" -> {
                    FridgeError.NotFound(serverMessage ?: "Không tìm thấy tủ lạnh.")
                }

                exception.code() == 409 && reason == "FRIDGE_NAME_DUPLICATE" -> {
                    FridgeError.DuplicateName(
                        serverMessage ?: "Tên tủ lạnh đã tồn tại. Vui lòng chọn tên khác.",
                    )
                }

                exception.code() == 409 || code == "CONFLICT" -> {
                    FridgeError.DuplicateName(serverMessage ?: "Yêu cầu bị xung đột dữ liệu.")
                }

                exception.code() == 429 || code == "RATE_LIMITED" -> {
                    FridgeError.RateLimited(
                        serverMessage ?: "Bạn đã nhập sai mã mời quá nhiều lần. Vui lòng thử lại sau.",
                    )
                }

                exception.code() == 400 || code == "VALIDATION_ERROR" -> {
                    FridgeError.Validation(serverMessage ?: "Dữ liệu nhập không hợp lệ.")
                }

                else -> {
                    FridgeError.Unknown(serverMessage ?: "Lỗi máy chủ (${exception.code()}).")
                }
            }
        }
    }
