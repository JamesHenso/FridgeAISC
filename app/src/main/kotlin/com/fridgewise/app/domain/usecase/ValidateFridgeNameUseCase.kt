package com.fridgewise.app.domain.usecase

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import java.util.Locale
import javax.inject.Inject

class ValidateFridgeNameUseCase
    @Inject
    constructor() {
        operator fun invoke(
            rawName: String,
            existingFridges: List<Fridge>,
            excludeFridgeId: String? = null,
        ): Result<String> {
            val normalized = normalize(rawName)
            if (normalized.isEmpty()) {
                return Result.failure(FridgeError.Validation("Tên tủ lạnh không được để trống"))
            }
            if (normalized.length > MAX_LENGTH) {
                return Result.failure(
                    FridgeError.Validation("Tên tủ lạnh tối đa $MAX_LENGTH ký tự"),
                )
            }

            val targetKey = normalized.lowercase(VIETNAMESE_LOCALE)
            val isDuplicate =
                existingFridges.any { fridge ->
                    fridge.id != excludeFridgeId &&
                        normalize(fridge.name).lowercase(VIETNAMESE_LOCALE) == targetKey
                }
            if (isDuplicate) {
                return Result.failure(
                    FridgeError.DuplicateName("Tên tủ lạnh đã tồn tại. Vui lòng chọn tên khác."),
                )
            }

            return Result.success(normalized)
        }

        fun normalize(rawName: String): String = rawName.trim().replace(MULTI_SPACE_REGEX, " ")

        companion object {
            const val MAX_LENGTH = 100
            private val MULTI_SPACE_REGEX = Regex("\\s+")
            private val VIETNAMESE_LOCALE: Locale = Locale.forLanguageTag("vi-VN")
        }
    }
