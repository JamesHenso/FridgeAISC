package com.fridgewise.app.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute

/**
 * Auth graph: SignIn (start) -> ForgotPassword | SignUp.
 * Screens are slots so the graph can be tested without Hilt or network.
 * Leaving this graph happens implicitly once the session becomes Authenticated.
 */
@Composable
fun AuthNavHost(
    signIn: @Composable (
        onNavigateToSignUp: () -> Unit,
        onNavigateToForgotPassword: (email: String) -> Unit,
    ) -> Unit,
    forgotPassword: @Composable (
        initialEmail: String,
        onBackToSignIn: () -> Unit,
    ) -> Unit,
    signUp: @Composable (onBackToSignIn: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val currentSignIn by rememberUpdatedState(signIn)
    val currentForgotPassword by rememberUpdatedState(forgotPassword)
    val currentSignUp by rememberUpdatedState(signUp)

    NavHost(
        navController = navController,
        startDestination = SignInDestination,
        modifier = modifier,
    ) {
        composable<SignInDestination>(
            exitTransition = {
                if (targetState.destination.hasRoute<ForgotPasswordDestination>()) {
                    scaleOut(
                        animationSpec = tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing),
                        targetScale = 0.96f,
                    ) + fadeOut(tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing))
                } else {
                    slideOutHorizontally(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing)) { -it / 4 } +
                        fadeOut(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing))
                }
            },
            popEnterTransition = {
                if (initialState.destination.hasRoute<ForgotPasswordDestination>()) {
                    scaleIn(
                        animationSpec = tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing),
                        initialScale = 0.96f,
                    ) + fadeIn(tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing))
                } else {
                    slideInHorizontally(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing)) { -it / 4 } +
                        fadeIn(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing))
                }
            },
        ) {
            currentSignIn(
                { navController.navigate(SignUpDestination) { launchSingleTop = true } },
                { email ->
                    navController.navigate(ForgotPasswordDestination(initialEmail = email.trim())) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<ForgotPasswordDestination>(
            enterTransition = {
                scaleIn(
                    animationSpec = tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing),
                    initialScale = 0.94f,
                ) +
                    slideInVertically(tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing)) { it / 12 } +
                    fadeIn(tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing))
            },
            popExitTransition = {
                scaleOut(
                    animationSpec = tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing),
                    targetScale = 0.94f,
                ) +
                    slideOutVertically(tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing)) { it / 12 } +
                    fadeOut(tween(FORGOT_TRANSITION_MS, easing = FastOutSlowInEasing))
            },
        ) { backStackEntry ->
            val route = backStackEntry.toRoute<ForgotPasswordDestination>()
            currentForgotPassword(route.initialEmail) {
                navController.popBackStack()
            }
        }

        composable<SignUpDestination>(
            enterTransition = {
                slideInHorizontally(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing)) { it / 3 } +
                    fadeIn(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing))
            },
            popExitTransition = {
                slideOutHorizontally(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing)) { it / 3 } +
                    fadeOut(tween(SIGNUP_TRANSITION_MS, easing = FastOutSlowInEasing))
            },
        ) {
            currentSignUp {
                navController.popBackStack(SignInDestination, inclusive = false)
            }
        }
    }
}

private const val SIGNUP_TRANSITION_MS = 380
private const val FORGOT_TRANSITION_MS = 350
