package com.hakkanshah.wingman.ui

import com.hakkanshah.wingman.ui.theme.LightWing
import com.hakkanshah.wingman.ui.theme.DarkWing
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.core.content.ContextCompat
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
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.update.Updater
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
    @Inject lateinit var updater: Updater
    private val destination = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Not again after a rotation, or when the app is brought back from the list of recent ones.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) destination.value = asked(intent)
        // The film plays on a cold start from the launcher, not on rotation or when jumping to a screen.
        val play = savedInstanceState == null && destination.value == null
        enableEdgeToEdge()
        runAtFullSpeed()
        setContent {
            val settings by store.settings.collectAsStateWithLifecycle(store.latest)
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
                    window.setBackgroundDrawable((if (dark) DarkWing else LightWing).ground.toArgb().toDrawable())
                }
                val open by destination.collectAsStateWithLifecycle()
                WingmanTheme(s.theme) { Intro(play) { AppNavigation(s.onboarded, open, updater::update) { destination.value = null } } }
            }
        }
    }

    override fun onStart() { super.onStart(); updater.shown() }

    override fun onStop() { super.onStop(); updater.hidden() }

    /** Many phones keep apps they do not know at 60 frames a second unless they ask for more. */
    private fun runAtFullSpeed() {
        val screen = ContextCompat.getDisplayOrDefault(this)
        val now = screen.mode
        val best = screen.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate > now.refreshRate + 1) window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destination.value = asked(intent)
    }

    /** Any app can start this one, so only what Wingman's own notifications ask for counts. */
    private fun asked(intent: Intent) = intent.getStringExtra(OPEN)?.takeIf { it == UPDATES || it == UPDATE_NOW }

    companion object {
        const val OPEN = "open"
        const val UPDATES = "update"
        const val UPDATE_NOW = "update-now"
    }
}
