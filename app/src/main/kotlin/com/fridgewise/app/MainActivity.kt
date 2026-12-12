package com.fridgewise.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.fridgewise.app.core.network.OAuthDeeplinkCoordinator
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.navigation.FridgeWiseNavHost
import com.fridgewise.app.ui.theme.FridgeWiseTheme
import dagger.hilt.android.AndroidEntryPoint
import io.github.jan.supabase.auth.handleDeeplinks
import java.security.MessageDigest
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var supabaseClientProvider: SupabaseClientProvider

    @Inject lateinit var oauthDeeplinkCoordinator: OAuthDeeplinkCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            consumeOAuthDeeplinkIfPresent(intent)
        }
        enableEdgeToEdge(
            statusBarStyle =
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
            navigationBarStyle =
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
        )
        setContent {
            FridgeWiseTheme {
                // No outer Scaffold or solid Cream fill: windowBackground (#F1FAF3)
                // seamlessly matches the Splash screen on Frame 1 before each root stage paints.
                Box(Modifier.fillMaxSize()) {
                    FridgeWiseNavHost()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOAuthDeeplinkIfPresent(intent)
    }

    private fun consumeOAuthDeeplinkIfPresent(incoming: Intent?) {
        val data = incoming?.data ?: return
        if (!OAuthDeeplinkCoordinator.isSupportedCallbackUri(data.scheme, data.host)) return
        val isPasswordRecovery =
            OAuthDeeplinkCoordinator.isPasswordRecoveryUri(
                scheme = data.scheme,
                host = data.host,
                path = data.path,
                queryType = data.getQueryParameter("type"),
                fragment = data.fragment,
            )
        val callbackError =
            OAuthDeeplinkCoordinator.extractCallbackError(
                queryError = data.getQueryParameter("error"),
                queryErrorDescription = data.getQueryParameter("error_description"),
                fragment = data.fragment,
                queryErrorCode = data.getQueryParameter("error_code"),
            )
        val hasPkceCode = !data.getQueryParameter("code").isNullOrBlank()

        val callbackCopy = Intent(incoming)
        // Strip the one-time PKCE callback URI immediately so config changes never replay it.
        incoming.data = null
        setIntent(incoming)

        if (callbackError != null) {
            val error = IllegalStateException(callbackError)
            if (isPasswordRecovery) {
                oauthDeeplinkCoordinator.onPasswordRecoveryError(error)
            } else {
                oauthDeeplinkCoordinator.onCallbackError(error)
            }
            return
        }

        if (isPasswordRecovery) {
            if (!hasPkceCode) {
                oauthDeeplinkCoordinator.onPasswordRecoveryError(
                    IllegalArgumentException("Missing password recovery authorization code."),
                )
                return
            }
            val client = supabaseClientProvider.getRecoveryOrNull()
            if (client == null) {
                oauthDeeplinkCoordinator.onPasswordRecoveryError(
                    IllegalStateException("Supabase client is not configured."),
                )
                return
            }
            val callbackDigest =
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(requireNotNull(data.getQueryParameter("code")).toByteArray(Charsets.UTF_8))
                    .joinToString(separator = "") { byte ->
                        (byte.toInt() and 0xff).toString(16).padStart(2, '0')
                    }
            val attemptId = oauthDeeplinkCoordinator.tryStartPasswordRecovery(callbackDigest) ?: return
            callbackCopy.data = data.buildUpon().authority(SupabaseClientProvider.PASSWORD_RESET_HOST).build()
            client.handleDeeplinks(
                intent = callbackCopy,
                onSessionSuccess = { oauthDeeplinkCoordinator.onPasswordRecoveryReady(attemptId) },
                onError = { error -> oauthDeeplinkCoordinator.onPasswordRecoveryError(error, attemptId) },
            )
            return
        }

        supabaseClientProvider.getOrNull()?.handleDeeplinks(
            intent = callbackCopy,
            onError = { error -> oauthDeeplinkCoordinator.onCallbackError(error) },
        )
    }
}
