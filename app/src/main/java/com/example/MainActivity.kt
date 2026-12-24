package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AuraApp
import com.example.ui.theme.AuraAudioTheme
import com.example.ui.viewmodel.MusicViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val startTime = System.currentTimeMillis()
        Log.d("StartupTiming", "[MainActivity.onCreate] Activity Started at $startTime ms")

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        Log.d("StartupTiming", "[MainActivity.onCreate] enableEdgeToEdge completed in ${System.currentTimeMillis() - startTime} ms")

        setContent {
            val setContentStart = System.currentTimeMillis()
            Log.d("StartupTiming", "[MainActivity.setContent] Starting Compose view hierarchy at +${setContentStart - startTime} ms")

            val musicViewModel: MusicViewModel = viewModel()
            val isLightTheme by musicViewModel.isLightTheme.collectAsStateWithLifecycle()

            SideEffect {
                Log.d("StartupTiming", "[MainActivity.setContent] First Compose Frame Rendered at +${System.currentTimeMillis() - startTime} ms")
            }

            AuraAudioTheme(isLightTheme = isLightTheme) {
                AuraApp(viewModel = musicViewModel)
            }
        }
        Log.d("StartupTiming", "[MainActivity.onCreate] Activity onCreate returned in ${System.currentTimeMillis() - startTime} ms")
    }
}

