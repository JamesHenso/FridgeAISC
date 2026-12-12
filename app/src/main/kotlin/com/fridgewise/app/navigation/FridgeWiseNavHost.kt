package com.fridgewise.app.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fridgewise.app.R
import com.fridgewise.app.core.ui.asString
import com.fridgewise.app.feature.auth.AuthRoute
import com.fridgewise.app.feature.auth.AuthUiState
import com.fridgewise.app.feature.auth.AuthViewModel
import com.fridgewise.app.feature.auth.forgot.ForgotPasswordRoute
import com.fridgewise.app.feature.auth.reset.ResetPasswordRoute
import com.fridgewise.app.feature.auth.signup.SignUpRoute
import com.fridgewise.app.feature.chomp.ChompColors
import com.fridgewise.app.feature.chomp.ChompSplashRoute
import com.fridgewise.app.feature.chomp.ChompSystemBarsEffect
import com.fridgewise.app.feature.fridge.FridgeManagementRoute
import com.fridgewise.app.feature.ingredient.IngredientCatalogDestination
import com.fridgewise.app.feature.ingredient.IngredientCatalogRoute
import com.fridgewise.app.feature.ingredient.IngredientDestination
import com.fridgewise.app.feature.ingredient.IngredientDetailRoute
import com.fridgewise.app.feature.intake.ScanFlowRoute
import com.fridgewise.app.feature.intake.ScanModeChooserSheet
import com.fridgewise.app.feature.inventory.InventoryRoute
import com.fridgewise.app.feature.inventory.detail.FoodDetailRoute
import com.fridgewise.app.feature.profile.ACCOUNT_RESULT_KEY
import com.fridgewise.app.feature.profile.AccountAvatarViewModel
import com.fridgewise.app.feature.profile.AccountRoute
import com.fridgewise.app.feature.profile.edit.EditProfileRoute
import com.fridgewise.app.feature.profile.password.ChangePasswordRoute
import com.fridgewise.app.feature.recipe.RecipeRoute
import com.fridgewise.app.feature.recipe.categories.CategoryRecipesDestination
import com.fridgewise.app.feature.recipe.categories.CategoryRecipesRoute
import com.fridgewise.app.feature.recipe.categories.RecipeCategoriesDestination
import com.fridgewise.app.feature.recipe.categories.RecipeCategoriesRoute
import com.fridgewise.app.feature.recipe.detail.RecipeDetailRoute
import com.fridgewise.app.feature.recipe.favorites.FavoritesHost
import com.fridgewise.app.feature.recipe.favorites.FavoritesScreen
import com.fridgewise.app.feature.recipe.favorites.FavoritesViewModel
import com.fridgewise.app.feature.report.ReportRoute
import com.fridgewise.app.ui.components.FridgeWiseLoadingState

/** Coarse root routing stages so transient auth form updates never recreate child NavHosts. */
enum class RootStage {
    SPLASH,
    LOADING,
    UNAVAILABLE,
    AUTH,
    PASSWORD_RECOVERY,
    MAIN,
}

private class RootStageStateCache {
    var lastAuthenticated: AuthUiState.Authenticated? = null
    var lastPasswordRecovery: AuthUiState.PasswordRecovery? = null
    var lastUnavailable: AuthUiState.Unavailable? = null
}

/**
 * Slot-based root host managing the one-time cold-start auto-splash and smooth crossfade/scale
 * transitions into Auth, Password Recovery, Main workspace, Loading, or Unavailable without requiring Hilt/network.
 */
@Composable
fun FridgeWiseRootHost(
    authState: AuthUiState,
    splash: @Composable (isSessionReady: Boolean, onSplashComplete: () -> Unit) -> Unit,
    authGraph: @Composable () -> Unit,
    mainGraph: @Composable (session: AuthUiState.Authenticated) -> Unit,
    unavailableScreen: @Composable (state: AuthUiState.Unavailable) -> Unit,
    modifier: Modifier = Modifier,
    passwordRecoveryScreen: @Composable (session: AuthUiState.PasswordRecovery) -> Unit = {},
    loadingScreen: @Composable () -> Unit = {
        ChompSystemBarsEffect(
            lightStatusBars = true,
            lightNavigationBars = true,
            enforceNavContrast = true,
        )
        FridgeWiseLoadingState(Modifier.safeDrawingPadding())
    },
) {
    val currentSplash by rememberUpdatedState(splash)
    val currentAuthGraph by rememberUpdatedState(authGraph)
    val currentMainGraph by rememberUpdatedState(mainGraph)
    val currentUnavailable by rememberUpdatedState(unavailableScreen)
    val currentPasswordRecovery by rememberUpdatedState(passwordRecoveryScreen)
    val currentLoading by rememberUpdatedState(loadingScreen)

    var splashFinished by rememberSaveable { mutableStateOf(false) }
    val stateCache = remember { RootStageStateCache() }
    SideEffect {
        when (authState) {
            is AuthUiState.Authenticated -> stateCache.lastAuthenticated = authState
            is AuthUiState.PasswordRecovery -> stateCache.lastPasswordRecovery = authState
            is AuthUiState.Unavailable -> stateCache.lastUnavailable = authState
            else -> Unit
        }
    }

    val stage =
        if (!splashFinished) {
            RootStage.SPLASH
        } else {
            when (authState) {
                AuthUiState.Loading -> RootStage.LOADING
                is AuthUiState.Unavailable -> RootStage.UNAVAILABLE
                is AuthUiState.SignedOut -> RootStage.AUTH
                is AuthUiState.PasswordRecovery -> RootStage.PASSWORD_RECOVERY
                is AuthUiState.Authenticated -> RootStage.MAIN
            }
        }

    val rootBackground =
        if (!splashFinished) {
            ChompColors.current.splashBgTop
        } else {
            MaterialTheme.colorScheme.background
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(rootBackground),
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                if (initialState == RootStage.SPLASH) {
                    (
                        fadeIn(tween(durationMillis = 460, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                initialScale = 0.98f,
                                animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
                            )
                    ) togetherWith (
                        fadeOut(tween(durationMillis = 420, easing = FastOutSlowInEasing)) +
                            scaleOut(
                                targetScale = 1.03f,
                                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                            )
                    )
                } else {
                    fadeIn(tween(durationMillis = 260, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing))
                }
            },
            label = "FridgeWiseRootTransition",
        ) { currentStage ->
            when (currentStage) {
                RootStage.SPLASH -> {
                    currentSplash(authState !is AuthUiState.Loading) {
                        splashFinished = true
                    }
                }

                RootStage.LOADING -> {
                    currentLoading()
                }

                RootStage.UNAVAILABLE -> {
                    val unavailable = (authState as? AuthUiState.Unavailable) ?: stateCache.lastUnavailable
                    if (unavailable != null) {
                        currentUnavailable(unavailable)
                    }
                }

                RootStage.AUTH -> {
                    currentAuthGraph()
                }

                RootStage.PASSWORD_RECOVERY -> {
                    val recovery =
                        (authState as? AuthUiState.PasswordRecovery) ?: stateCache.lastPasswordRecovery
                    if (recovery != null) {
                        key(recovery.sessionId, recovery.attemptId) {
                            currentPasswordRecovery(recovery)
                        }
                    }
                }

                RootStage.MAIN -> {
                    val session = (authState as? AuthUiState.Authenticated) ?: stateCache.lastAuthenticated
                    if (session != null) {
                        key(session.sessionId) {
                            currentMainGraph(session)
                        }
                    }
                }
            }
        }
    }
}

/**
 * App root: plays the FridgeWise auto-splash once on cold start while Supabase session resolves,
 * then transitions cleanly into either `MainScaffold` (when authenticated) or `AuthNavHost`.
 */
@Composable
fun FridgeWiseNavHost(
    authViewModel: AuthViewModel = hiltViewModel(),
    favoritesViewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by authViewModel.uiState.collectAsStateWithLifecycle()
    val activeSessionId = (state as? AuthUiState.Authenticated)?.sessionId
    LaunchedEffect(activeSessionId) { favoritesViewModel.selectSession(activeSessionId) }

    FridgeWiseRootHost(
        authState = state,
        splash = { isSessionReady, onSplashComplete ->
            ChompSplashRoute(
                isSessionReady = isSessionReady,
                onSplashComplete = onSplashComplete,
            )
        },
        unavailableScreen = { session ->
            ChompSystemBarsEffect(
                lightStatusBars = true,
                lightNavigationBars = true,
                enforceNavContrast = true,
            )
            Box(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = session.message.asString(),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        authGraph = {
            val authNavController = rememberNavController()
            val signedOutState = authViewModel.uiState.collectAsStateWithLifecycle().value as? AuthUiState.SignedOut
            val hasRecoveryLinkError = signedOutState?.isRecoveryLinkError == true
            LaunchedEffect(hasRecoveryLinkError) {
                if (hasRecoveryLinkError) {
                    authNavController.popBackStack(SignInDestination, inclusive = false)
                }
            }
            AuthNavHost(
                navController = authNavController,
                signIn = { onNavigateToSignUp, onNavigateToForgotPassword ->
                    val signedOut = authViewModel.uiState.collectAsStateWithLifecycle().value
                    AuthRoute(
                        state = signedOut as? AuthUiState.SignedOut ?: AuthUiState.SignedOut(),
                        onSignIn = authViewModel::signIn,
                        onNavigateToSignUp = {
                            authViewModel.clearFieldError(clearEmail = true, clearPassword = true)
                            onNavigateToSignUp()
                        },
                        onNavigateToForgotPassword = { email ->
                            authViewModel.clearFieldError(clearEmail = true, clearPassword = true)
                            onNavigateToForgotPassword(email)
                        },
                        onSignInWithGoogle = authViewModel::signInWithGoogle,
                        onClearFieldError = authViewModel::clearFieldError,
                    )
                },
                forgotPassword = { initialEmail, onBackToSignIn ->
                    ForgotPasswordRoute(
                        initialEmail = initialEmail,
                        onBackToSignIn = onBackToSignIn,
                    )
                },
                signUp = { onBackToSignIn ->
                    val signedOut =
                        authViewModel.uiState.collectAsStateWithLifecycle().value as? AuthUiState.SignedOut
                    val googleError =
                        signedOut?.takeIf { it.emailError == null && it.passwordError == null }?.errorMessage
                    SignUpRoute(
                        onSignedUp = onBackToSignIn,
                        onNavigateToSignIn = onBackToSignIn,
                        isGoogleSubmitting = signedOut?.isSubmitting == true,
                        googleErrorMessage = googleError,
                        onSignUpWithGoogle = authViewModel::signInWithGoogle,
                    )
                },
            )
        },
        passwordRecoveryScreen = { recovery ->
            ResetPasswordRoute(
                email = recovery.email,
                attemptId = recovery.attemptId,
                isCancelling = recovery.isCancelling,
                externalErrorMessage = recovery.errorMessage,
                onClearExternalError = authViewModel::clearPasswordRecoveryBannerError,
                onPasswordUpdated = authViewModel::completePasswordRecovery,
                onCancelRecovery = authViewModel::cancelPasswordRecovery,
            )
        },
        mainGraph = { session ->
            ChompSystemBarsEffect(
                lightStatusBars = true,
                lightNavigationBars = true,
                enforceNavContrast = true,
            )
            val rootNavController = rememberNavController()
            var isRecipeSearchVisible by rememberSaveable { mutableStateOf(false) }
            var isRecipeCategoriesVisible by rememberSaveable { mutableStateOf(false) }
            var hasActiveSearchQuery by rememberSaveable { mutableStateOf(false) }
            var hasActiveCategory by rememberSaveable { mutableStateOf(false) }
            val openRecipe: (String) -> Unit = { recipeId ->
                rootNavController.navigate(RecipeDetailDestination(recipeId)) {
                    launchSingleTop = true
                }
            }
            val accountAvatarViewModel: AccountAvatarViewModel =
                hiltViewModel(key = "account-avatar-${session.sessionId}")
            val accountAvatar by accountAvatarViewModel.avatar.collectAsStateWithLifecycle()
            LaunchedEffect(session.sessionId) {
                accountAvatarViewModel.ensureLoaded()
            }
            val withFavorites: @Composable (@Composable () -> Unit) -> Unit = { content ->
                FavoritesHost(
                    viewModel = favoritesViewModel,
                    activeSessionId = activeSessionId,
                    screenSessionId = session.sessionId,
                    onSignInAgain = authViewModel::signOut,
                    content = content,
                )
            }
            MainScaffold(
                accountEmail = session.email,
                accountAvatar = accountAvatar,
                errorMessage = session.errorMessage?.asString(),
                onErrorShown = authViewModel::clearAuthenticatedError,
                recipeTopBarState =
                    RecipeTopBarState(
                        isSearchVisible = isRecipeSearchVisible,
                        isCategoriesVisible = isRecipeCategoriesVisible,
                        hasActiveSearchQuery = hasActiveSearchQuery,
                        hasActiveCategory = hasActiveCategory,
                        onToggleSearch = { isRecipeSearchVisible = !isRecipeSearchVisible },
                        onToggleCategories = { isRecipeCategoriesVisible = !isRecipeCategoriesVisible },
                    ),
                recipesHome = {
                    withFavorites {
                        RecipeRoute(
                            sessionId = session.sessionId,
                            isSearchVisible = isRecipeSearchVisible,
                            isCategoriesVisible = isRecipeCategoriesVisible,
                            onDismissSearch = { isRecipeSearchVisible = false },
                            onToggleCategories = { isRecipeCategoriesVisible = !isRecipeCategoriesVisible },
                            onActiveFilterStateChanged = { hasQuery, hasCategory ->
                                hasActiveSearchQuery = hasQuery
                                hasActiveCategory = hasCategory
                            },
                            onOpenRecipe = openRecipe,
                            onSignInAgain = authViewModel::signOut,
                        )
                    }
                },
                recipesGraph = { nav ->
                    composable<RecipeCategoriesDestination> {
                        RecipeCategoriesRoute(
                            onOpenCategory = { category ->
                                nav.navigate(
                                    CategoryRecipesDestination(
                                        category = category.name,
                                        methodCounts = CategoryRecipesDestination.encodeMethods(category.methods),
                                    ),
                                )
                            },
                            onSignInAgain = authViewModel::signOut,
                        )
                    }
                    composable<CategoryRecipesDestination> {
                        CategoryRecipesRoute(
                            onSignInAgain = authViewModel::signOut,
                            onOpenRecipe = openRecipe,
                        )
                    }
                },
                accountGraph = { nav ->
                    composable<AccountDestination> { entry ->
                        AccountRoute(
                            onBack = { nav.popBackStack<AccountDestination>(inclusive = true) },
                            onSignOut = authViewModel::signOut,
                            onEditProfile = {
                                nav.navigate(EditProfileDestination) {
                                    launchSingleTop = true
                                }
                            },
                            onChangePassword = {
                                nav.navigate(ChangePasswordDestination) {
                                    launchSingleTop = true
                                }
                            },
                            onManageFridges = {
                                nav.navigate(FridgeManagementDestination) {
                                    launchSingleTop = true
                                }
                            },
                            resultMessages = entry.savedStateHandle,
                        )
                    }
                    composable<EditProfileDestination> {
                        EditProfileRoute(
                            onBack = { nav.popBackStack<EditProfileDestination>(inclusive = true) },
                            onSaved = {
                                nav.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(ACCOUNT_RESULT_KEY, R.string.account_updated_message)
                                nav.popBackStack<EditProfileDestination>(inclusive = true)
                            },
                        )
                    }
                    composable<ChangePasswordDestination> {
                        ChangePasswordRoute(
                            onBack = { nav.popBackStack<ChangePasswordDestination>(inclusive = true) },
                            onSaved = {
                                nav.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(ACCOUNT_RESULT_KEY, R.string.password_change_success)
                                nav.popBackStack<ChangePasswordDestination>(inclusive = true)
                            },
                        )
                    }
                },
                fridgesScreen = { onBack -> FridgeManagementRoute(onBack = onBack) },
                inventoryScreen = { onOpenFridgeManagement ->
                    InventoryRoute(
                        onOpenFridgeManagement = onOpenFridgeManagement,
                        onSignInAgain = authViewModel::signOut,
                        onOpenIngredientCatalog = {
                            rootNavController.navigate(IngredientCatalogDestination) { launchSingleTop = true }
                        },
                        onOpenFood = { foodId ->
                            rootNavController.navigate(FoodDetailDestination(foodId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSettings = {
                            rootNavController.navigate(AccountDestination) { launchSingleTop = true }
                        },
                    )
                },
                inventoryGraph = { nav ->
                    composable<IngredientCatalogDestination> {
                        IngredientCatalogRoute(
                            onBack = { nav.popBackStack() },
                            onOpen = { id -> nav.navigate(IngredientDestination(id)) { launchSingleTop = true } },
                            onSignInAgain = authViewModel::signOut,
                        )
                    }
                    composable<IngredientDestination> { entry ->
                        val destination = entry.toRoute<IngredientDestination>()
                        IngredientDetailRoute(
                            onBack = { nav.popBackStack() },
                            onAction = { action ->
                                nav.navigate(destination.copy(action = action))
                            },
                            onRecipe = openRecipe,
                            onSaved = { nav.popBackStack<MainTabsDestination>(inclusive = false) },
                            onSignInAgain = authViewModel::signOut,
                        )
                    }
                },
                recipeDetailScreen = { _, onBack -> withFavorites { RecipeDetailRoute(onBack = onBack) } },
                foodDetailScreen = { _, onBack ->
                    FoodDetailRoute(onBack = onBack, onSignInAgain = authViewModel::signOut)
                },
                scanModeChooserSheet = { onDismiss, onSelectMode, onManageFridges ->
                    ScanModeChooserSheet(
                        onDismiss = onDismiss,
                        onSelectMode = onSelectMode,
                        onManageFridges = onManageFridges,
                    )
                },
                scanFlowScreen = { onClose, onCompleted ->
                    ScanFlowRoute(
                        onClose = onClose,
                        onCompleted = onCompleted,
                    )
                },
                rootNavController = rootNavController,
                favoritesScreen = { withFavorites { FavoritesScreen(onOpenRecipe = openRecipe) } },
                reportScreen = { onOpenFridgeManagement, onOpenFood ->
                    ReportRoute(
                        onOpenFridgeManagement = onOpenFridgeManagement,
                        onOpenFood = onOpenFood,
                        onSignInAgain = authViewModel::signOut,
                    )
                },
            )
        },
    )
}
