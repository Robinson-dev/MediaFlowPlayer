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
                            // Sign-In real: limpia el stack, no hay vuelta atrás a WelcomeScreen
                            backStack.clear()
                            backStack.add(LibraryRoute)
                        },
                        onSkipSignIn = {
                            // Debug skip: deja WelcomeRoute en el stack para poder volver
                            backStack.add(LibraryRoute)
                        },
                    )
                }
                LibraryRoute -> NavEntry(key) {
                    LibraryScreen(
                        onNavigateUp = if (backStack.size > 1) {
                            { backStack.removeLastOrNull() }
                        } else null,
                    )
                }
                else -> NavEntry(Unit) {}
            }
        }
    )
}
