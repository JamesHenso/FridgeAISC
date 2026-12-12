package com.fridgewise.app.domain.usecase

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeWorkspace
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.repository.FridgeRepository
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

class LoadFridgeWorkspaceUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
    ) {
        suspend operator fun invoke(): Result<FridgeWorkspace> {
            val fridges = repository.getFridges().getOrElse { return Result.failure(it) }
            if (fridges.isEmpty()) {
                return Result.success(
                    FridgeWorkspace(
                        fridges = emptyList(),
                        activeFridgeId = null,
                        fallbackFromUnavailableFridge = false,
                    ),
                )
            }

            val savedActiveId = repository.getActiveFridgeId().getOrElse { return Result.failure(it) }
            val isSavedValid = savedActiveId != null && fridges.any { it.id == savedActiveId }
            if (isSavedValid) {
                return Result.success(
                    FridgeWorkspace(
                        fridges = fridges,
                        activeFridgeId = savedActiveId,
                        fallbackFromUnavailableFridge = false,
                    ),
                )
            }

            val fallbackId = fridges.first().id
            repository.setActiveFridgeId(fallbackId).getOrElse { return Result.failure(it) }
            return Result.success(
                FridgeWorkspace(
                    fridges = fridges,
                    activeFridgeId = fallbackId,
                    fallbackFromUnavailableFridge = savedActiveId != null,
                ),
            )
        }
    }

class CreateFridgeUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
        private val validateName: ValidateFridgeNameUseCase,
    ) {
        suspend operator fun invoke(
            rawName: String,
            existingFridges: List<Fridge>,
            idempotencyKey: String = UUID.randomUUID().toString(),
        ): Result<Fridge> {
            val cleanName =
                validateName(rawName, existingFridges).getOrElse { return Result.failure(it) }
            val created =
                repository.createFridge(cleanName, idempotencyKey).getOrElse {
                    return Result.failure(it)
                }
            repository.setActiveFridgeId(created.id)
            return Result.success(created)
        }
    }

class RenameFridgeUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
        private val validateName: ValidateFridgeNameUseCase,
    ) {
        suspend operator fun invoke(
            fridge: Fridge,
            rawName: String,
            existingFridges: List<Fridge>,
        ): Result<Fridge> {
            if (!fridge.canRename) {
                return Result.failure(
                    FridgeError.Forbidden("Chỉ chủ tủ (OWNER) mới có quyền đổi tên tủ lạnh"),
                )
            }

            val cleanName =
                validateName(
                    rawName = rawName,
                    existingFridges = existingFridges,
                    excludeFridgeId = fridge.id,
                ).getOrElse { return Result.failure(it) }

            return repository.renameFridge(fridge.id, cleanName)
        }
    }

class SwitchActiveFridgeUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
    ) {
        suspend operator fun invoke(fridgeId: String): Result<String> =
            repository.setActiveFridgeId(fridgeId).map { it ?: fridgeId }
    }

class JoinFridgeByInviteCodeUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
    ) {
        suspend operator fun invoke(rawCode: String): Result<JoinFridgeResult> {
            val cleanCode = normalize(rawCode)
            if (cleanCode.length !in MIN_LENGTH..MAX_LENGTH) {
                return Result.failure(
                    FridgeError.Validation("Mã mời phải từ $MIN_LENGTH đến $MAX_LENGTH ký tự."),
                )
            }

            val joined =
                repository.joinFridgeByInviteCode(cleanCode).getOrElse {
                    return Result.failure(it)
                }
            val activated =
                repository
                    .setActiveFridgeId(joined.fridge.id)
                    .map { activeId -> activeId == joined.fridge.id }
                    .getOrDefault(false)
            return Result.success(joined.copy(activated = activated))
        }

        companion object {
            const val MIN_LENGTH = 6
            const val MAX_LENGTH = 16
            private val WHITESPACE_REGEX = Regex("\\s+")

            fun normalize(rawCode: String): String =
                rawCode
                    .trim()
                    .replace(WHITESPACE_REGEX, "")
                    .uppercase(Locale.ROOT)
        }
    }

class GetFridgeInviteCodeUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
    ) {
        suspend operator fun invoke(fridgeId: String): Result<FridgeInviteCode> = repository.getInviteCode(fridgeId)
    }

class RotateFridgeInviteCodeUseCase
    @Inject
    constructor(
        private val repository: FridgeRepository,
    ) {
        suspend operator fun invoke(
            fridgeId: String,
            ttlDays: Int = DEFAULT_TTL_DAYS,
        ): Result<FridgeInviteCode> = repository.rotateInviteCode(fridgeId, ttlDays)

        companion object {
            const val DEFAULT_TTL_DAYS = 7
        }
    }
