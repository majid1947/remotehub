package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.RemoteViewModel
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.TvRemoteTheme

object Routes {
    const val REMOTE = "remote"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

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
