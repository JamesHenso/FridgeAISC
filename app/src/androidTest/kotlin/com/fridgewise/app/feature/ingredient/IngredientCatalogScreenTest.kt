package com.fridgewise.app.feature.ingredient

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.ui.components.FridgeWiseStateTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class IngredientCatalogScreenTest {
    @get:Rule val compose = createComposeRule()
    private val ingredient = CatalogIngredient("ingredient-1", "Đậu đen", "Rau củ", null, "g")

    @Test
    fun selectingCatalogRowPassesIngredientId() {
        var selected: String? = null
        catalog(CatalogListState(listOf(ingredient), loading = false), onOpen = { selected = it })
        compose.onNodeWithText("Đậu đen").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ingredient.id, selected) }
    }

    @Test
    fun detailsExposeAddAndRelatedRecipeActions() {
        val actions = mutableListOf<IngredientAction>()
        compose.setContent {
            MaterialTheme { IngredientDetails(IngredientSelection(ingredient, listOf("g", "kg"))) { actions += it } }
        }
        compose.onNodeWithText("g · kg").assertIsDisplayed()
        compose.onNodeWithText("Thêm vào tủ lạnh").performClick()
        compose.onNodeWithText("Xem công thức liên quan").performClick()
        compose.runOnIdle { assertEquals(listOf(IngredientAction.ADD, IngredientAction.RECIPES), actions) }
    }

    @Test
    fun loadingIndicatorIsVisible() {
        catalog(CatalogListState())
        compose.onNodeWithTag(FridgeWiseStateTags.LOADING).assertIsDisplayed()
        capture("compose-loading.png")
    }

    @Test
    fun emptyStateDistinguishesNoMatchesFromAnError() {
        catalog(CatalogListState(loading = false))
        compose.onNodeWithTag(FridgeWiseStateTags.EMPTY).assertIsDisplayed()
        capture("compose-empty.png")
    }

    @Test
    fun networkErrorOffersRetry() {
        var retries = 0
        catalog(CatalogListState(loading = false, error = FoodError.Network()), onRetry = { retries++ })
        compose.onNodeWithText("Thử lại").assertIsDisplayed()
        capture("compose-error-retry.png")
        compose.onNodeWithText("Thử lại").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun expiredSessionOffersSignIn() {
        var signIns = 0
        catalog(CatalogListState(loading = false, error = FoodError.Unauthorized()), onSignInAgain = { signIns++ })
        compose.onNodeWithText("Đăng nhập lại").assertIsDisplayed()
        capture("compose-session-expired.png")
        compose.onNodeWithText("Đăng nhập lại").performClick()
        compose.runOnIdle { assertEquals(1, signIns) }
    }

    private fun catalog(
        state: CatalogListState<CatalogIngredient>,
        onOpen: (String) -> Unit = {},
        onRetry: () -> Unit = {},
        onSignInAgain: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                IngredientCatalogScreen("đậu", state, {}, onOpen, {}, {}, onRetry, {}, onSignInAgain)
            }
        }
    }

    private fun capture(fileName: String) {
        if (InstrumentationRegistry.getArguments().getString("captureF21Evidence") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "f21-ui-evidence").apply { mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(directory, fileName).outputStream().use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
    }
}
