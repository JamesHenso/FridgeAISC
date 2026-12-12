package com.fridgewise.app.data.remote

import com.fridgewise.app.data.remote.dto.ApiSuccessEnvelope
import com.fridgewise.app.data.remote.dto.CreateFridgeRequestDto
import com.fridgewise.app.data.remote.dto.CreateFridgeResponseDto
import com.fridgewise.app.data.remote.dto.FridgeInviteCodeDto
import com.fridgewise.app.data.remote.dto.FridgeSummaryDto
import com.fridgewise.app.data.remote.dto.JoinFridgeRequestDto
import com.fridgewise.app.data.remote.dto.JoinFridgeResponseDto
import com.fridgewise.app.data.remote.dto.RenameFridgeRequestDto
import com.fridgewise.app.data.remote.dto.RotateInviteCodeRequestDto
import com.fridgewise.app.data.remote.dto.UpdateActiveFridgeRequestDto
import com.fridgewise.app.data.remote.dto.UserSettingsDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface FridgeApiService {
    @GET("fridges")
    suspend fun listMyFridges(): ApiSuccessEnvelope<List<FridgeSummaryDto>>

    @POST("fridges")
    suspend fun createFridge(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreateFridgeRequestDto,
    ): ApiSuccessEnvelope<CreateFridgeResponseDto>

    @PATCH("fridges/{fridge_id}")
    suspend fun renameFridge(
        @Path("fridge_id") fridgeId: String,
        @Body body: RenameFridgeRequestDto,
    ): ApiSuccessEnvelope<FridgeSummaryDto>

    @POST("fridges/join")
    suspend fun joinFridge(
        @Body body: JoinFridgeRequestDto,
    ): ApiSuccessEnvelope<JoinFridgeResponseDto>

    @GET("fridges/{fridge_id}/invite-code")
    suspend fun getInviteCode(
        @Path("fridge_id") fridgeId: String,
    ): ApiSuccessEnvelope<FridgeInviteCodeDto>

    @POST("fridges/{fridge_id}/invite-code")
    suspend fun rotateInviteCode(
        @Path("fridge_id") fridgeId: String,
        @Body body: RotateInviteCodeRequestDto,
    ): ApiSuccessEnvelope<FridgeInviteCodeDto>

    @GET("settings")
    suspend fun getSettings(): ApiSuccessEnvelope<UserSettingsDto>

    @PATCH("settings")
    suspend fun updateActiveFridge(
        @Body body: UpdateActiveFridgeRequestDto,
    ): ApiSuccessEnvelope<UserSettingsDto>
}
