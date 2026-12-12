package com.fridgewise.app.navigation

import com.fridgewise.app.ui.components.TopLevelDestination
import kotlinx.serialization.Serializable

/*
 * Typed destinations (Navigation Compose 2.10), FW-PL-04.
 *
 * Root (`FridgeWiseRootHost` in `FridgeWiseNavHost.kt`):
 *   Auto-splash (`ChompSplashRoute`) ->
 *     SignedOut       -> auth graph (SignIn -> SignUp / ForgotPassword)
 *     Authenticated   -> main graph (5 bottom tabs)
 * Feature screens reachable from a tab live inside that tab's nested graph so the
 * bottom bar keeps the tab selected (e.g. F20 categories go under RecipesGraph).
 */

// Auth graph
@Serializable data object SignInDestination

@Serializable data class ForgotPasswordDestination(
    val initialEmail: String = "",
)

@Serializable data object SignUpDestination

// Main graph: one nested graph per tab
@Serializable data object RecipesGraph

@Serializable data object RecipesHomeDestination

@Serializable data object FavoritesDestination

@Serializable data object ScanDestination

@Serializable data object InventoryDestination

@Serializable data object ReportDestination

@Serializable data object MainTabsDestination

@Serializable data object FridgeManagementDestination

// F04 account hub (root-level overlays, same pattern as FridgeManagementDestination)
@Serializable data object AccountDestination

@Serializable data object EditProfileDestination

@Serializable data object ChangePasswordDestination

@Serializable
data class ScanFlowDestination(
    val fridgeId: String,
    val fridgeName: String,
    val sourceType: String,
)

@Serializable
data class RecipeDetailDestination(
    val recipeId: String,
) {
    companion object {
        const val ARG_RECIPE_ID = "recipeId"
    }
}

/** F23: full-screen lot detail opened from the Inventory dashboard (F05). */
@Serializable
data class FoodDetailDestination(
    val foodId: String,
) {
    companion object {
        const val ARG_FOOD_ID = "foodId"
    }
}

/** Route object used to navigate to (and detect) each tab. */
val TopLevelDestination.route: Any
    get() =
        when (this) {
            TopLevelDestination.RECIPES -> RecipesGraph
            TopLevelDestination.FAVORITES -> FavoritesDestination
            TopLevelDestination.SCAN -> ScanDestination
            TopLevelDestination.INVENTORY -> InventoryDestination
            TopLevelDestination.REPORT -> ReportDestination
        }
