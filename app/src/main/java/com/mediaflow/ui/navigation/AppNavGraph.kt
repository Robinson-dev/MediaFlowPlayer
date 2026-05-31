package com.mediaflow.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.mediaflow.domain.model.AppStartState
import com.mediaflow.ui.components.MiniPlayer
import com.mediaflow.ui.feature.library.LibraryScreen
import com.mediaflow.ui.feature.player.PlayerScreen
import com.mediaflow.ui.feature.player.PlayerViewModel
import com.mediaflow.ui.feature.radio.RadioScreen
import com.mediaflow.ui.feature.settings.SettingsScreen
import com.mediaflow.ui.feature.welcome.WelcomeScreen

@Composable
fun AppNavGraph(startState: AppStartState) {
    val startRoute: Any = if (startState.canStart) LibraryRoute else WelcomeRoute
    val backStack = remember(startRoute) { mutableStateListOf<Any>(startRoute) }

    // PlayerViewModel vive a nivel de Activity — persiste entre pantallas
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val playerState by playerViewModel.playerState.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            entryProvider = { key ->
                when (key) {
                    WelcomeRoute -> NavEntry(key) {
                        WelcomeScreen(
                            onSignInSuccess = {
                                backStack.clear()
                                backStack.add(LibraryRoute)
                            },
                            onSkipSignIn = {
                                backStack.add(LibraryRoute)
                            },
                        )
                    }
                    LibraryRoute -> NavEntry(key) {
                        LibraryScreen(
                            onNavigateUp = if (backStack.size > 1) {
                                { backStack.removeLastOrNull() }
                            } else null,
                            onNavigateToRadio    = { backStack.add(RadioRoute) },
                            onNavigateToSettings = { backStack.add(SettingsRoute) },
                        )
                    }
                    PlayerRoute -> NavEntry(key) {
                        PlayerScreen(
                            onNavigateUp = { backStack.removeLastOrNull() },
                        )
                    }
                    RadioRoute -> NavEntry(key) {
                        RadioScreen(
                            onNavigateUp = { backStack.removeLastOrNull() },
                        )
                    }
                    SettingsRoute -> NavEntry(key) {
                        SettingsScreen(
                            onNavigateUp = { backStack.removeLastOrNull() },
                        )
                    }
                    else -> NavEntry(Unit) {}
                }
            }
        )

        AnimatedVisibility(
            visible = playerState.currentItem != null
                && backStack.lastOrNull() != PlayerRoute
                && !playerState.isFullscreen,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            MiniPlayer(
                playerState = playerState,
                onPlayPause = playerViewModel::togglePlayPause,
                onExpand = {
                    if (backStack.lastOrNull() != PlayerRoute) {
                        backStack.add(PlayerRoute)
                    }
                },
            )
        }
    }
}
