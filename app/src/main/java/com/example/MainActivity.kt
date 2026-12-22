package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import com.example.ui.screens.AuthWelcomeScreen
import com.example.ui.screens.CookieLoginScreen
import com.example.ui.screens.MainShellScreen
import com.example.ui.screens.RobloxWebLoginScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.RuBloxTheme
import com.example.ui.viewmodel.AppRoute
import com.example.ui.viewmodel.RuBloxViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            RuBloxTheme {
                val vm: RuBloxViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(vm.imageLoader) {
                    Coil.setImageLoader(vm.imageLoader)
                }

                Crossfade(
                    targetState = uiState.route,
                    animationSpec = tween(durationMillis = 240),
                    label = "rublox_route_crossfade",
                ) { route ->
                    when (route) {
                        AppRoute.SPLASH -> SplashScreen()

                        AppRoute.AUTH_WELCOME -> AuthWelcomeScreen(
                            onLoginWithCookies = vm::navigateToCookieLogin,
                            onLoginWithRoblox = vm::navigateToRobloxWebLogin,
                            onBrowsePublicCatalog = vm::enterGuestCatalog,
                        )

                        AppRoute.COOKIE_LOGIN -> CookieLoginScreen(
                            feedbackState = uiState.cookieAuthFeedback,
                            onAuthenticate = vm::authenticateWithCookie,
                            onBack = vm::navigateBackToAuthOrMain,
                        )

                        AppRoute.ROBLOX_WEB_LOGIN -> RobloxWebLoginScreen(
                            feedbackState = uiState.webAuthFeedback,
                            onVerifySession = vm::verifyWebViewSession,
                            onDismissFeedback = vm::clearWebAuthFeedback,
                            onBack = vm::navigateBackToAuthOrMain,
                        )

                        AppRoute.MAIN -> MainShellScreen(
                            uiState = uiState,
                            vm = vm,
                        )
                    }
                }
            }
        }
    }
}
