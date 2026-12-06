package com.permguard.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.permguard.shizuku.ShizukuManager
import kotlinx.coroutines.flow.MutableStateFlow

object Ui {
    /** Bumped on every resume so screens re-check permissions/status. */
    val resumeTick = MutableStateFlow(0)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GuardTheme {
                Surface { Root() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ShizukuManager.refresh()
        Ui.resumeTick.value++
    }
}

@Composable
private fun GuardTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(ctx)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun Root() {
    // "home", "settings", "log" or "app:<package>"
    var route by rememberSaveable { mutableStateOf("home") }
    BackHandler(enabled = route != "home") { route = "home" }
    when {
        route == "settings" -> SettingsScreen(onBack = { route = "home" })
        route == "log" -> LogScreen(onBack = { route = "home" })
        route.startsWith("app:") -> DetailScreen(route.removePrefix("app:"), onBack = { route = "home" })
        else -> HomeScreen(
            onOpenApp = { route = "app:$it" },
            onSettings = { route = "settings" },
            onLog = { route = "log" },
        )
    }
}
