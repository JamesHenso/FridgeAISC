package com.fridgewise.app.data.remote

import com.fridgewise.app.data.remote.dto.ApiSuccessEnvelope
import com.fridgewise.app.data.remote.dto.ConfirmScanResultDto
import com.fridgewise.app.data.remote.dto.CreateScanRequestDto
import com.fridgewise.app.data.remote.dto.ScanItemDto
import com.fridgewise.app.data.remote.dto.ScanRecordDto
import com.fridgewise.app.data.remote.dto.ScanReviewDto
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface ScanApiService {
    @POST("fridges/{fridge_id}/scans")
    suspend fun createScan(
        @Path("fridge_id") fridgeId: String,
        @Body body: CreateScanRequestDto,
    ): ApiSuccessEnvelope<ScanRecordDto>

    @POST("scans/{scan_id}/process")
    suspend fun processScan(
        @Path("scan_id") scanId: String,
    ): ApiSuccessEnvelope<ScanReviewDto>

    @GET("scans/{scan_id}")
    suspend fun getScan(
        @Path("scan_id") scanId: String,
    ): ApiSuccessEnvelope<ScanReviewDto>

    @PATCH("scans/{scan_id}/items/{item_id}")
    suspend fun updateScanItem(
        @Path("scan_id") scanId: String,
        @Path("item_id") itemId: String,
        @Body body: JsonObject,
    ): ApiSuccessEnvelope<ScanItemDto>

    @POST("scans/{scan_id}/confirm")
    suspend fun confirmScan(
        @Path("scan_id") scanId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
    ): ApiSuccessEnvelope<ConfirmScanResultDto>

    @POST("scans/{scan_id}/cancel")
    suspend fun cancelScan(
        @Path("scan_id") scanId: String,
    ): ApiSuccessEnvelope<ScanRecordDto>
}
