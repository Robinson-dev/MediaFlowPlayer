package com.mediaflow.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.mediaflow.domain.model.AppStartState
import com.mediaflow.ui.feature.library.LibraryScreen
import com.mediaflow.ui.feature.welcome.WelcomeScreen

@Composable
fun AppNavGraph(startState: AppStartState) {
    val startRoute: Any = if (startState.canStart) LibraryRoute else WelcomeRoute
    val backStack = remember(startRoute) { mutableStateListOf<Any>(startRoute) }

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
                            backStack.clear()
                            backStack.add(LibraryRoute)
                        },
                    )
                }
                LibraryRoute -> NavEntry(key) {
                    LibraryScreen()
                }
                else -> NavEntry(Unit) {}
            }
        }
    )
}
