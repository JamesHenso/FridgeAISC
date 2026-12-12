package com.fridgewise.app.feature.inventory

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.R
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.inventory.domain.InventorySummary
import com.fridgewise.app.feature.inventory.domain.ManualFood
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class ManualFoodFlowTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun rejectsInvalidDateThenAddsNormalizedFoodAndRefreshesInventory() {
        val repository = TestInventory()
        val viewModel = InventoryViewModel(repository)
        composeRule.setContent {
            FridgeWiseTheme { InventoryRoute(viewModel = viewModel) }
        }

        composeRule.onNodeWithText(text(R.string.manual_food_title)).performClick()
        enter(R.string.manual_food_name, "Sữa")
        enter(R.string.manual_food_quantity, "2")
        enter(R.string.food_unit, " ML ")
        enter(R.string.food_expiry_date, "31/02/2028")
        enter(R.string.food_price, "25.000 đ")
        composeRule.onNodeWithText(text(R.string.manual_food_save)).performClick()
        composeRule.onNodeWithText(text(R.string.food_date_invalid)).performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { assertNull(repository.saved) }

        enter(R.string.food_expiry_date, "29/02/2028")
        composeRule.onNodeWithText(text(R.string.manual_food_save)).performClick()
        composeRule.onNodeWithText("Sữa").assertIsDisplayed()
        composeRule.runOnIdle {
            val saved = requireNotNull(repository.saved)
            assertEquals("ml", saved.unit)
            assertEquals(LocalDate.of(2028, 2, 29), saved.expiryDate)
            assertEquals(25_000L, saved.price)
        }
    }

    private fun enter(
        label: Int,
        value: String,
    ) {
        composeRule
            .onNode(hasSetTextAction() and hasText(text(label)))
            .performScrollTo()
            .performTextReplacement(value)
    }

    private fun text(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private class TestInventory : InventoryRepository {
        var saved: ManualFood? = null
            private set

        override suspend fun loadDashboard(): InventoryDashboard {
            val foods =
                listOfNotNull(
                    saved?.let {
                        InventoryFood(
                            "food",
                            "fridge",
                            it.name,
                            null,
                            it.quantity.toDouble(),
                            it.unit,
                            it.expiryDate,
                        )
                    },
                )
            return InventoryDashboard(
                Fridge("fridge", "Tủ kiểm thử", FridgeRole.OWNER),
                InventorySummary(foods.size, foods.size, 0, 0, 0, LocalDate.of(2026, 12, 2), 3),
                foods,
            )
        }

        override suspend fun addManualFood(
            fridgeId: String,
            food: ManualFood,
            idempotencyKey: String,
        ) {
            saved = food
        }
    }
}
