package com.fridgewise.app.domain.repository

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.JoinFridgeResult

interface FridgeRepository {
    suspend fun getFridges(): Result<List<Fridge>>

    suspend fun getActiveFridgeId(): Result<String?>

    suspend fun setActiveFridgeId(fridgeId: String?): Result<String?>

    suspend fun createFridge(
        name: String,
        idempotencyKey: String,
    ): Result<Fridge>

    suspend fun renameFridge(
        fridgeId: String,
        name: String,
    ): Result<Fridge>

    suspend fun joinFridgeByInviteCode(inviteCode: String): Result<JoinFridgeResult>

    suspend fun getInviteCode(fridgeId: String): Result<FridgeInviteCode>

    suspend fun rotateInviteCode(
        fridgeId: String,
        ttlDays: Int = 7,
    ): Result<FridgeInviteCode>
}
