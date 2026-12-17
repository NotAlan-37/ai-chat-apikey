package project.alan.aichat

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableStateOf(0)
    private var openUpdateTick by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        if (wantsOpenUpdate(intent)) openUpdateTick += 1
        setContent { AiApp(store, resumeTick, openUpdateTick) }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (wantsOpenUpdate(intent)) openUpdateTick += 1
    }

    private fun wantsOpenUpdate(intent: Intent?): Boolean =
        intent?.getBooleanExtra(UpdateService.EXTRA_OPEN_UPDATE, false) == true
}

@Composable
fun AiApp(store: Store, resumeTick: Int = 0, openUpdateTick: Int = 0) {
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
    // Sinkronkan status unduhan pembaruan saat app kembali ke depan.
    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) vm.refreshUpdateState()
    }
    // Notifikasi "siap dipasang" atau intent pembaruan langsung membuka dialog pasang.
    LaunchedEffect(openUpdateTick) {
        if (openUpdateTick > 0) vm.showReadyUpdate()
    }
    // Progres unduhan pembaruan tampil di bar atas header; selesai = tombol Install.
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: Intent?) {
                when (intent?.action) {
                    UpdateService.ACTION_DOWNLOADED -> vm.refreshUpdateState()
                    UpdateService.ACTION_PROGRESS -> vm.onUpdateProgress(
                        intent.getStringExtra(UpdateService.EXTRA_VERSION) ?: "",
                        intent.getIntExtra(UpdateService.EXTRA_PROGRESS, -1),
                        intent.getBooleanExtra(UpdateService.EXTRA_DOWNLOADING, false)
                    )
                }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(UpdateService.ACTION_DOWNLOADED)
            addAction(UpdateService.ACTION_PROGRESS)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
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
        AnimatedContent(
            targetState = vm.screen,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 }) togetherWith
                    (fadeOut(tween(140)) + slideOutHorizontally(tween(140)) { -it / 18 })
            },
            modifier = Modifier.fillMaxSize(),
            label = "screen"
        ) { screen ->
            when (screen) {
                "settings" -> SettingsScreen(vm)
                "providers" -> ProvidersScreen(vm)
                "memory" -> MemoryScreen(vm)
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