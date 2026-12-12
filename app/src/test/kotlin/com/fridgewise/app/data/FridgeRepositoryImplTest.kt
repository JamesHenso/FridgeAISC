package com.fridgewise.app.data

import com.fridgewise.app.data.remote.FridgeApiService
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
import com.fridgewise.app.domain.model.FridgeRole
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class FridgeRepositoryImplTest {
    @Test
    fun `getFridges drops duplicate fridge ids keeping the first row`() =
        runTest {
            val api =
                FakeFridgeApiService(
                    listOf(
                        FridgeSummaryDto(id = "f-1", name = "Tủ bếp", role = "OWNER"),
                        FridgeSummaryDto(id = "f-2", name = "Tủ chung", role = "EDITOR"),
                        FridgeSummaryDto(id = "f-1", name = "Tủ bếp", role = "OWNER"),
                    ),
                )
            val repository = FridgeRepositoryImpl(api, Json { ignoreUnknownKeys = true })

            val result = repository.getFridges()

            val fridges = result.getOrThrow()
            assertEquals(2, fridges.size)
            assertEquals(listOf("f-1", "f-2"), fridges.map { it.id })
            assertEquals(FridgeRole.OWNER, fridges[0].role)
            assertEquals(FridgeRole.EDITOR, fridges[1].role)
        }

    private class FakeFridgeApiService(
        private val fridgeRows: List<FridgeSummaryDto>,
    ) : FridgeApiService {
        override suspend fun listMyFridges(): ApiSuccessEnvelope<List<FridgeSummaryDto>> =
            ApiSuccessEnvelope(success = true, data = fridgeRows)

        override suspend fun createFridge(
            idempotencyKey: String,
            body: CreateFridgeRequestDto,
        ): ApiSuccessEnvelope<CreateFridgeResponseDto> = throw UnsupportedOperationException()

        override suspend fun renameFridge(
            fridgeId: String,
            body: RenameFridgeRequestDto,
        ): ApiSuccessEnvelope<FridgeSummaryDto> = throw UnsupportedOperationException()

        override suspend fun joinFridge(body: JoinFridgeRequestDto): ApiSuccessEnvelope<JoinFridgeResponseDto> =
            throw UnsupportedOperationException()

        override suspend fun getInviteCode(fridgeId: String): ApiSuccessEnvelope<FridgeInviteCodeDto> =
            throw UnsupportedOperationException()

        override suspend fun rotateInviteCode(
            fridgeId: String,
            body: RotateInviteCodeRequestDto,
        ): ApiSuccessEnvelope<FridgeInviteCodeDto> = throw UnsupportedOperationException()

        override suspend fun getSettings(): ApiSuccessEnvelope<UserSettingsDto> = throw UnsupportedOperationException()

        override suspend fun updateActiveFridge(
            body: UpdateActiveFridgeRequestDto,
        ): ApiSuccessEnvelope<UserSettingsDto> = throw UnsupportedOperationException()
    }
}
