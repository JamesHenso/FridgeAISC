package com.fridgewise.app.domain.repository

import com.fridgewise.app.domain.model.ConfirmScanResult
import com.fridgewise.app.domain.model.ScanItem
import com.fridgewise.app.domain.model.ScanItemPatch
import com.fridgewise.app.domain.model.ScanReview
import com.fridgewise.app.domain.model.ScanSourceType
import com.fridgewise.app.domain.model.ScanUploadProgress

interface ScanRepository {
    suspend fun startScan(
        fridgeId: String,
        sourceType: ScanSourceType,
        imageUris: List<String>,
        onScanCreated: (String) -> Unit = {},
        onProgress: (ScanUploadProgress) -> Unit = {},
    ): Result<ScanReview>

    suspend fun retryScan(
        scanId: String,
        onProgress: (ScanUploadProgress) -> Unit = {},
    ): Result<ScanReview>

    suspend fun getScanReview(scanId: String): Result<ScanReview>

    suspend fun updateScanItem(
        scanId: String,
        itemId: String,
        patch: ScanItemPatch,
    ): Result<ScanItem>

    suspend fun confirmScan(
        scanId: String,
        idempotencyKey: String,
    ): Result<ConfirmScanResult>

    suspend fun cancelScan(scanId: String): Result<Unit>
}
