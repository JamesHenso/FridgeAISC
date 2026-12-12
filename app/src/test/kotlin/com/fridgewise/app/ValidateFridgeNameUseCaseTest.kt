package com.fridgewise.app

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.usecase.ValidateFridgeNameUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateFridgeNameUseCaseTest {
    private val validate = ValidateFridgeNameUseCase()
    private val existing =
        listOf(
            Fridge(id = "f-1", name = "Tủ bếp chính", role = FridgeRole.OWNER),
            Fridge(id = "f-2", name = "Tủ chung", role = FridgeRole.EDITOR),
        )

    @Test
    fun `rejects blank or whitespace-only names`() {
        val result = validate("   \t  ", existing)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is FridgeError.Validation)
    }

    @Test
    fun `rejects names longer than 100 characters`() {
        val result = validate("a".repeat(101), existing)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is FridgeError.Validation)
    }

    @Test
    fun `normalizes extra spaces for valid names`() {
        val result = validate("   Tủ   phòng   trọ  ", existing)
        assertEquals("Tủ phòng trọ", result.getOrThrow())
    }

    @Test
    fun `rejects case-insensitive duplicate name`() {
        val result = validate("  tủ BẾP chính ", existing)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is FridgeError.DuplicateName)
    }

    @Test
    fun `allows keeping or changing case of same fridge on rename`() {
        val result = validate("tủ bếp chính", existing, excludeFridgeId = "f-1")
        assertEquals("tủ bếp chính", result.getOrThrow())
    }
}
