package com.mediaflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.mediaflow.domain.usecase.media.GetAppStartStateUseCase
import com.mediaflow.ui.navigation.AppNavGraph
import com.mediaflow.ui.theme.MediaFlowTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var getAppStartState: GetAppStartStateUseCase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MediaFlowTheme {
                val startState = remember { getAppStartState() }
                AppNavGraph(startState = startState)
            }
        }
    }
}
