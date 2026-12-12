package com.fridgewise.app

import com.fridgewise.app.domain.model.FoundationMessage
import com.fridgewise.app.domain.repository.FoundationRepository
import com.fridgewise.app.domain.usecase.GetFoundationMessageUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FoundationUseCaseTest {
    @Test
    fun `returns repository message`() =
        runTest {
            val expected = FoundationMessage("FridgeWise", "Test")
            val repository =
                object : FoundationRepository {
                    override suspend fun getMessage(): FoundationMessage = expected
                }
            assertEquals(expected, GetFoundationMessageUseCase(repository)())
        }
}
