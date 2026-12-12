package com.fridgewise.app.feature.recipe.favorites

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.ui.components.FridgeWiseStateTags
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.OffsetDateTime

@RunWith(AndroidJUnit4::class)
class FavoritesScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsLoadingRetryContentAndEmptyAfterRemoval() {
        val recipe = Recipe(id = "recipe-test", name = "Món thử yêu thích")
        val state = mutableStateOf(FavoritesState(sessionId = "session", isRefreshing = true))
        var requestedRecipe: String? = null
        compose.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(
                    LocalFavorites provides
                        FavoritesActions(
                            state = state.value,
                            refresh = {
                                state.value = FavoritesState("session", listOf(recipe), favoriteIds = setOf(recipe.id))
                            },
                            refreshStatus = {},
                            ensurePage = {},
                            loadMore = {},
                            setFavorite = { selected, desired, _ ->
                                if (!desired && selected.id == recipe.id) {
                                    state.value = FavoritesState("session", emptyList(), favoriteIds = emptySet())
                                }
                            },
                        ),
                ) {
                    FavoritesScreen(onOpenRecipe = { requestedRecipe = it })
                }
            }
        }

        compose.onNodeWithTag(FridgeWiseStateTags.LOADING).assertIsDisplayed()
        compose.runOnIdle { state.value = FavoritesState("session", pageError = FavoriteError.Network) }
        compose.onNodeWithTag(FridgeWiseStateTags.ERROR).assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        compose.onNodeWithTag("favoritesList").assertIsDisplayed()
        compose.onNodeWithTag("recipeCard_recipe-test").performClick()
        compose.runOnIdle { assertEquals(recipe.id, requestedRecipe) }
        compose.onNodeWithTag("recipeFavorite_recipe-test").performClick()
        compose.onNodeWithTag("recipeCard_recipe-test").assertDoesNotExist()
        compose.onNodeWithTag(FridgeWiseStateTags.EMPTY).assertIsDisplayed()
    }

    @Test
    fun exposesCountFromMembershipAndRoutesPullAndLoadMoreSeparately() {
        val cursor = FavoriteCursor(OffsetDateTime.parse("2026-11-30T08:00:00Z"), "r1")
        val state = mutableStateOf(FavoritesState("session", emptyList(), cursor, favoriteIds = setOf("r1", "r2")))
        var refreshes = 0
        var more = 0
        compose.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(
                    LocalFavorites provides
                        FavoritesActions(
                            state.value,
                            { refreshes++ },
                            {},
                            {},
                            { more++ },
                            { _, _, _ -> },
                        ),
                ) {
                    FavoritesScreen(onOpenRecipe = {})
                }
            }
        }
        compose.onNodeWithText("Yêu thích · 2 món").assertIsDisplayed()
        compose.onNodeWithTag("favoritesRefresh").performTouchInput { swipeDown() }
        compose.runOnIdle {
            assertEquals(1, refreshes)
            state.value = state.value.copy(recipes = emptyList(), loadMoreError = FavoriteError.Network)
        }
        // The retry belongs to pagination, so it must not trigger a refresh.
        compose.onNodeWithText("Thử lại").performClick()
        compose.runOnIdle { assertEquals(1, more) }
    }

    @Test
    fun unknownHeartStaysVisibleAndErrorRetriesMembership() {
        val recipe = Recipe(id = "recipe-test")
        val state = mutableStateOf(FavoritesState(sessionId = "session", isLoadingIds = true))
        var retries = 0
        compose.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(
                    LocalFavorites provides
                        FavoritesActions(
                            state.value,
                            {},
                            { retries++ },
                            {},
                            {},
                            { _, _, _ -> error("Unknown favorite mutated") },
                        ),
                ) {
                    FavoriteCardButton(recipe)
                }
            }
        }
        val heart = compose.onNodeWithTag("recipeFavorite_recipe-test")
        heart.assertIsDisplayed().assertIsNotEnabled()
        compose.runOnIdle { state.value = FavoritesState("session", statusError = FavoriteError.Network) }
        heart.assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun mutationErrorUsesOriginSnackbarOnlyWhileDestinationIsResumed() {
        lateinit var owner: LifecycleOwner
        lateinit var report: (FavoriteError) -> Unit
        lateinit var host: SnackbarHostState
        compose.runOnUiThread {
            owner =
                object : LifecycleOwner {
                    override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
                }
        }
        compose.setContent {
            FridgeWiseTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    val snackbar = remember { SnackbarHostState() }
                    val onError = favoriteMutationError(snackbar)
                    SideEffect {
                        host = snackbar
                        report = onError
                    }
                    SnackbarHost(snackbar)
                }
            }
        }
        compose.runOnIdle { report(FavoriteError.RecipeNotFound) }
        compose.onNodeWithText("Công thức này không còn tồn tại.").assertIsDisplayed()
        compose.runOnIdle {
            (owner.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.STARTED
        }
        compose.runOnIdle {
            report(FavoriteError.Network)
            assertEquals(null, host.currentSnackbarData)
            (owner.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.RESUMED
        }
        compose.runOnIdle { assertEquals(null, host.currentSnackbarData) }
    }
}
