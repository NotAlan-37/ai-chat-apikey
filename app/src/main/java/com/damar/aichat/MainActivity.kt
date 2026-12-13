package com.damar.aichat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        setContent { AiApp(store) }
    }
}

@Composable
fun AiApp(store: Store) {
    val vm: ChatState = viewModel(factory = ChatStateFactory(store))
    val systemDark = isSystemInDarkTheme()
    val dark = when (vm.themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    AiTheme(dark = dark) {
        SyncSystemBars(dark)
        Crossfade(
            targetState = vm.screen,
            animationSpec = tween(220),
            label = "screen"
        ) { scr ->
            when (scr) {
                "settings" -> SettingsScreen(vm)
                "history" -> HistoryScreen(vm)
                else -> ChatScreen(vm)
            }
        }
    }
}

@Composable
private fun SyncSystemBars(dark: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(dark, view) {
        if (!view.isInEditMode) {
            val window = (context as? android.app.Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        onDispose { }
    }
}