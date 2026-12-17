package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.security.AppIntegrity
import com.example.security.IntegrityBlockedScreen
import com.example.ui.RemoteViewModel
import com.example.ui.screens.AppLoadingScreen
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.TvRemoteTheme
import kotlinx.coroutines.delay

object Routes {
    const val REMOTE = "remote"
    const val SETTINGS = "settings"
}

/** Shortest time the branded loading page stays up, so it never just flickers. */
private const val MIN_LOADING_MS = 1400L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate: shows the system splash (logo on dark bg)
        // instead of a black screen, then hands over to Theme.TvRemote.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (!AppIntegrity.isTrusted(this)) {
            setContent {
                TvRemoteTheme {
                    IntegrityBlockedScreen(onClose = { finishAffinity() })
                }
            }
            return
        }

        val appContainer = (application as TvRemoteApplication).container

        setContent {
            TvRemoteTheme {
                TvRemoteAppNav(appContainer = appContainer)
            }
        }
    }
}

@Composable
private fun TvRemoteAppNav(appContainer: AppContainer) {
    val navController = rememberNavController()
    val remoteViewModel: RemoteViewModel = viewModel(
        factory = RemoteViewModel.Factory(appContainer)
    )

    val uiState by remoteViewModel.uiState.collectAsStateWithLifecycle()
    var minTimePassed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(MIN_LOADING_MS)
        minTimePassed = true
    }
    val showLoading = !(uiState.isLoaded && minTimePassed)

    Crossfade(
        targetState = showLoading,
        animationSpec = tween(durationMillis = 350),
        label = "loading_to_app"
    ) { loading ->
        if (loading) {
            AppLoadingScreen()
        } else {
            NavHost(
                navController = navController,
                startDestination = Routes.REMOTE
            ) {
                composable(Routes.REMOTE) {
                    RemoteScreen(
                        viewModel = remoteViewModel,
                        onNavigateToSettings = {
                            navController.navigate(Routes.SETTINGS)
                        }
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        viewModel = remoteViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
