package com.hakkanshah.wingman.data

import kotlinx.coroutines.flow.onEach
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hakkanshah.wingman.core.context.Spice
import com.hakkanshah.wingman.core.context.Tone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.settingsData by preferencesDataStore("settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class SoundStyle(val label: String) { SOFT("Soft"), DROP("Drop"), WOOD("Wood"), OFF("Off") }

data class Settings(
    val onboarded: Boolean = false,
    val paused: Boolean = false,
    /** Nothing is captured until the user switches an app on. */
    val enabledPackages: Set<String> = emptySet(),
    val readNotifications: Boolean = true,
    val bubble: Boolean = true,
    /** Offer one reply without being asked. Off by default because it sends chat to the provider on its own. */
    val peek: Boolean = false,
    /** A tap on a reply also presses send. Off by default: a sent message cannot be looked over first. */
    val sendOnTap: Boolean = false,
    val bubbleSizeDp: Int = 52,
    /** The gestures have been explained. That happens once and never again. */
    val guided: Boolean = false,
    val bubbleRight: Boolean = true,
    val bubbleY: Float = 0.45f,
    val haptics: Boolean = true,
    val sounds: SoundStyle = SoundStyle.SOFT,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** 0 keeps messages until the user deletes them. */
    val retentionDays: Int = 180,
    val tokenBudget: Int = 1800,
    val allowFallback: Boolean = true,
    val autoSummary: Boolean = true,
    val tone: Tone = Tone.NATURAL,
    val spice: Spice = Spice.FITS,
    /** Empty means "follow the chat". */
    val replyLanguage: String = "",
)

class SettingsStore(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val paused = booleanPreferencesKey("paused")
        val packages = stringSetPreferencesKey("packages")
        val notifications = booleanPreferencesKey("notifications")
        val bubble = booleanPreferencesKey("bubble")
        val bubbleSize = intPreferencesKey("bubble_size")
        val bubbleRight = booleanPreferencesKey("bubble_right")
        val bubbleY = floatPreferencesKey("bubble_y")
        val spice = stringPreferencesKey("spice")
        val peek = booleanPreferencesKey("peek")
        val guided = booleanPreferencesKey("guided")
        val haptics = booleanPreferencesKey("haptics")
        val sounds = stringPreferencesKey("sound_style")
        val sendOnTap = booleanPreferencesKey("send_on_tap")
        val theme = stringPreferencesKey("theme")
        val retention = intPreferencesKey("retention")
        val budget = intPreferencesKey("budget")
        val fallback = booleanPreferencesKey("fallback")
        val autoSummary = booleanPreferencesKey("auto_summary")
        val tone = stringPreferencesKey("tone")
        val language = stringPreferencesKey("language")
    }

    val settings: Flow<Settings> = context.settingsData.data.map(::read).distinctUntilChanged().onEach { latest = it }

    /** What was read last, so that a screen can open with the right values instead of correcting itself a moment later. */
    @Volatile var latest: Settings? = null
        private set

    suspend fun update(change: (Settings) -> Settings) {
        context.settingsData.edit { p ->
            val s = change(read(p))
            p[K.onboarded] = s.onboarded
            p[K.paused] = s.paused
            p[K.packages] = s.enabledPackages
            p[K.notifications] = s.readNotifications
            p[K.bubble] = s.bubble
            p[K.peek] = s.peek
            p[K.guided] = s.guided
            p[K.bubbleSize] = s.bubbleSizeDp
            p[K.bubbleRight] = s.bubbleRight
            p[K.bubbleY] = s.bubbleY
            p[K.haptics] = s.haptics
            p[K.sounds] = s.sounds.name
            p[K.sendOnTap] = s.sendOnTap
            p[K.theme] = s.theme.name
            p[K.retention] = s.retentionDays
            p[K.budget] = s.tokenBudget
            p[K.fallback] = s.allowFallback
            p[K.autoSummary] = s.autoSummary
            p[K.tone] = s.tone.name
            p[K.spice] = s.spice.name
            p[K.language] = s.replyLanguage
        }
    }

    suspend fun clear() { context.settingsData.edit { it.clear() } }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            onboarded = p[K.onboarded] ?: d.onboarded,
            paused = p[K.paused] ?: d.paused,
            enabledPackages = p[K.packages] ?: d.enabledPackages,
            readNotifications = p[K.notifications] ?: d.readNotifications,
            bubble = p[K.bubble] ?: d.bubble,
            peek = p[K.peek] ?: d.peek,
            guided = p[K.guided] ?: d.guided,
            bubbleSizeDp = p[K.bubbleSize] ?: d.bubbleSizeDp,
            bubbleRight = p[K.bubbleRight] ?: d.bubbleRight,
            bubbleY = p[K.bubbleY] ?: d.bubbleY,
            haptics = p[K.haptics] ?: d.haptics,
            sounds = SoundStyle.entries.firstOrNull { it.name == p[K.sounds] } ?: d.sounds,
            sendOnTap = p[K.sendOnTap] ?: d.sendOnTap,
            theme = ThemeMode.entries.firstOrNull { it.name == p[K.theme] } ?: d.theme,
            retentionDays = p[K.retention] ?: d.retentionDays,
            tokenBudget = p[K.budget] ?: d.tokenBudget,
            allowFallback = p[K.fallback] ?: d.allowFallback,
            autoSummary = p[K.autoSummary] ?: d.autoSummary,
            tone = Tone.entries.firstOrNull { it.name == p[K.tone] } ?: d.tone,
            spice = Spice.entries.firstOrNull { it.name == p[K.spice] } ?: d.spice,
            replyLanguage = p[K.language] ?: d.replyLanguage,
        )
    }
}
