package project.alan.aichat

import android.os.Build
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
import androidx.compose.runtime.LaunchedEffect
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
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            val perm = android.Manifest.permission.POST_NOTIFICATIONS
            if (androidx.core.content.ContextCompat.checkSelfPermission(context, perm) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                (context as? android.app.Activity)?.let {
                    androidx.core.app.ActivityCompat.requestPermissions(it, arrayOf(perm), 91)
                }
            }
        }
        vm.startupUpdateCheck(context)
    }
    val systemDark = isSystemInDarkTheme()
    val dark = when (vm.themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    AiTheme(dark = dark) {
        SyncSystemBars(dark)
        UpdatePrompt(vm)
        when (vm.screen) {
            "settings" -> SettingsScreen(vm)
            "providers" -> ProvidersScreen(vm)
            else -> ChatScreen(vm)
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