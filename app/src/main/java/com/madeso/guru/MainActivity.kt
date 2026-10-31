package com.madeso.guru

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.ThemeMode
import com.madeso.guru.ui.GuruApp
import com.madeso.guru.ui.Routes
import com.madeso.guru.ui.theme.GuruTheme

class MainActivity : ComponentActivity() {
    private var deepLinkRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) deepLinkRoute = routeFor(intent)
        enableEdgeToEdge()
        val settingsFlow = (application as GuruApplication).container.settingsRepository.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            GuruTheme(darkTheme = darkTheme) {
                // Match system bar icon contrast to the app theme rather than the system theme.
                DisposableEffect(darkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                        navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { darkTheme },
                    )
                    onDispose {}
                }
                GuruApp(deepLinkRoute = deepLinkRoute, onDeepLinkHandled = { deepLinkRoute = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        routeFor(intent)?.let { deepLinkRoute = it }
    }

    /** Health Connect opens Guru with this action to show how health data is used. */
    private fun routeFor(intent: Intent?): String? =
        if (intent?.action == Intent.ACTION_VIEW_PERMISSION_USAGE) Routes.HEALTH_PRIVACY else null

    private companion object {
        // Default scrims used by enableEdgeToEdge for three-button navigation.
        val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
