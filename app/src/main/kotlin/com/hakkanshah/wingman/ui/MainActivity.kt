package com.hakkanshah.wingman.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.ui.brand.Intro
import com.hakkanshah.wingman.ui.theme.Ink
import com.hakkanshah.wingman.ui.theme.WingmanTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var store: SettingsStore
    private val destination = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        destination.value = intent.getStringExtra(OPEN)
        // The film plays on a cold start from the launcher, not on rotation or when jumping to a screen.
        val play = savedInstanceState == null && destination.value == null
        enableEdgeToEdge()
        setContent {
            val settings by store.settings.collectAsStateWithLifecycle(null as Settings?)
            val s = settings
            if (s == null) {
                Box(Modifier.fillMaxSize().background(Ink))
            } else {
                val dark = when (s.theme) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
                LaunchedEffect(dark) {
                    val clear = android.graphics.Color.TRANSPARENT
                    val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                    enableEdgeToEdge(style, style)
                    // Otherwise phones with navigation buttons get a white strip behind them.
                    window.isNavigationBarContrastEnforced = false
                }
                val open by destination.collectAsStateWithLifecycle()
                WingmanTheme(s.theme) { Intro(play) { AppNavigation(s.onboarded, open) { destination.value = null } } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destination.value = intent.getStringExtra(OPEN)
    }

    companion object { const val OPEN = "open" }
}
