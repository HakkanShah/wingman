package com.hakkanshah.wingman.ui.settings

import com.hakkanshah.wingman.ui.onboarding.platformOf
import com.hakkanshah.wingman.ui.brand.AppLogo
import androidx.compose.foundation.layout.fillMaxWidth
import com.hakkanshah.wingman.ui.components.inset
import com.hakkanshah.wingman.ui.components.Page
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.hakkanshah.wingman.ui.components.Group
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hakkanshah.wingman.BuildConfig
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.core.context.Spice
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.Exporter
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.SoundStyle
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.overlay.Sound
import com.hakkanshah.wingman.overlay.Sounds
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.engine.ReplyEngine
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.components.Confirm
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.Screen
import com.hakkanshah.wingman.ui.components.SectionTitle
import com.hakkanshah.wingman.ui.components.SwitchRow
import com.hakkanshah.wingman.ui.components.ChoiceRow
import com.hakkanshah.wingman.ui.onboarding.SUPPORTED_APPS
import com.hakkanshah.wingman.ui.rememberAccess
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.update.Stage
import com.hakkanshah.wingman.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val app: Context,
    private val store: SettingsStore,
    private val providers: ProviderStore,
    private val repo: ConversationRepository,
    private val engine: ReplyEngine,
    private val db: WingmanDatabase,
    private val updater: Updater,
    val capture: CaptureState,
) : ViewModel() {
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, store.latest ?: Settings())
    val provider = providers.providers.map { list -> list.firstOrNull { it.usable }?.id?.label }.stateIn(viewModelScope, SharingStarted.Eagerly, providers.latest?.firstOrNull { it.usable }?.id?.label)
    val update = updater.state
    val notice = MutableStateFlow<String?>(null)

    fun update(change: (Settings) -> Settings) = viewModelScope.launch { store.update(change) }

    fun retention(days: Int) = viewModelScope.launch { store.update { it.copy(retentionDays = days) }; repo.applyRetention(days); engine.forget() }

    fun export(to: Uri) = viewModelScope.launch {
        notice.value = try { Exporter(db).export(app.contentResolver.openOutputStream(to) ?: throw IOException()); "Everything exported" } catch (_: IOException) { "The file could not be written" }
    }

    fun deleteChats() = viewModelScope.launch { repo.deleteEverything(); engine.forget(); notice.value = "All chats and memories deleted" }

    /** Leaves the app as it was on first launch. */
    fun erase(then: () -> Unit) = viewModelScope.launch {
        store.update { it.copy(paused = true) }
        repo.deleteEverything()
        engine.forget()
        ProviderId.entries.forEach { providers.remove(it) }
        providers.clear()
        store.clear()
        updater.clear()
        then()
    }
}

private val RETENTION = listOf(30 to "30 days", 90 to "3 months", 180 to "6 months", 365 to "1 year", 0 to "Never")
private val LANGUAGES = listOf("" to "Follow the chat", "English" to "English", "Hindi" to "Hindi", "Hinglish" to "Hinglish", "Bengali" to "Bengali", "Banglish" to "Banglish")

@Composable
fun SettingsScreen(onBack: () -> Unit, onProviders: () -> Unit, onMore: () -> Unit, onUpdate: () -> Unit, onErased: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val provider by vm.provider.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) vm.export(it) }
    LaunchedEffect(notice) { notice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.notice.value = null } }
    SettingsLayout(s, provider, onBack, vm::update, onProviders, onMore, { export.launch("wingman-export.json") }, vm::deleteChats, { vm.erase(onErased) }, if (update.stage == Stage.CURRENT) BuildConfig.VERSION_NAME else "New version", onUpdate)
}

/** The few things people change. Everything set once and forgotten lives under "More settings". */
@Composable
fun SettingsLayout(
    s: Settings, provider: String?, onBack: () -> Unit, update: ((Settings) -> Settings) -> Unit,
    onProviders: () -> Unit, onMore: () -> Unit, onExport: () -> Unit, onDeleteChats: () -> Unit, onErase: () -> Unit,
    version: String = BuildConfig.VERSION_NAME, onUpdate: () -> Unit = {},
) = Screen("Settings", onBack) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf<String?>(null) }
    Page {
        SectionTitle("Replies")
        Group {
            LinkRow("AI provider", value = provider ?: "Add one", onClick = onProviders); Rule()
            SwitchRow("Suggest before I ask", s.peek, detail = "The W opens with a reply when a new message arrives in an open chat. Each one sends that chat to your AI provider and uses a request.") { on -> update { it.copy(peek = on) } }; Rule()
            SwitchRow("Send when I tap a reply", s.sendOnTap, detail = "A tap also presses send, so check the reply first. If you had already typed something, or it has a gap like [time], it waits for you.") { on -> update { it.copy(sendOnTap = on) } }; Rule()
            ChoiceRow("How replies sound", Tone.entries.map { it to it.label }, s.tone) { t -> update { it.copy(tone = t) } }; Rule()
            ChoiceRow("Slang and swearing", Spice.entries.map { it to it.label }, s.spice, "Unfiltered is for adults. Your AI provider may still refuse some things.") { x -> update { it.copy(spice = x) } }; Rule()
            ChoiceRow("Language", LANGUAGES, s.replyLanguage) { l -> update { it.copy(replyLanguage = l) } }
        }

        SectionTitle("Works in")
        // Asked once. Every switch on this page redraws it, and asking Android each time would cost frames.
        val apps = remember { SUPPORTED_APPS.filter { (_, p) -> p.any { SystemAccess.installed(context, it) } } }
        Group {
            if (apps.isEmpty()) Text("Install WhatsApp or Telegram to use Wingman.", Modifier.inset().padding(vertical = Space.base), style = Type.body, color = LocalWing.current.muted)
            apps.forEachIndexed { i, (name, p) -> if (i > 0) Rule(); SwitchRow(name, s.enabledPackages.containsAll(p), leading = { AppLogo(platformOf(name), 32.dp) }) { on -> update { it.copy(enabledPackages = if (on) it.enabledPackages + p else it.enabledPackages - p) } } }
        }

        SectionTitle("Your data")
        Group {
            LinkRow("Export everything", detail = "A readable file. API keys are not included.", onClick = onExport); Rule()
            LinkRow("Delete all chats and memories", danger = true) { ask = "chats" }; Rule()
            LinkRow("Erase Wingman completely", danger = true) { ask = "all" }
        }

        SectionTitle("Everything else")
        Group {
            LinkRow("Updates", value = version, onClick = onUpdate); Rule()
            LinkRow("More settings", detail = "Button, theme, memory, permissions and help", onClick = onMore)
        }
    }
    when (ask) {
        "chats" -> Confirm("Delete all chats?", "Wingman forgets every message, summary and memory. Your chats in WhatsApp and Telegram are not touched.", "Delete", { ask = null }, onDeleteChats)
        "all" -> Confirm("Erase everything?", "Deletes all chats, memories, API keys and settings from this phone. This can't be undone.", "Erase", { ask = null }, onErase)
    }
}

@Composable
fun MoreSettingsScreen(onBack: () -> Unit, onDiagnostics: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    MoreSettingsLayout(s, rememberAccess(), onBack, vm::update, vm::retention, onDiagnostics)
}

@Composable
fun MoreSettingsLayout(s: Settings, access: Access, onBack: () -> Unit, update: ((Settings) -> Settings) -> Unit, onRetention: (Int) -> Unit, onDiagnostics: () -> Unit) = Screen("More settings", onBack) {
    val context = LocalContext.current
    var retention by remember { mutableStateOf<Int?>(null) }
    Page {
        SectionTitle("Look and feel")
        Group {
            ChoiceRow("Theme", listOf(ThemeMode.SYSTEM to "Same as phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.theme) { m -> update { it.copy(theme = m) } }; Rule()
            SwitchRow("Show the button in chats", s.bubble) { on -> update { it.copy(bubble = on) } }; Rule()
            ChoiceRow("Button size", listOf(44 to "Small", 52 to "Medium", 62 to "Large"), s.bubbleSizeDp) { d -> update { it.copy(bubbleSizeDp = d) } }; Rule()
            SwitchRow("Vibrate on touch", s.haptics) { on -> update { it.copy(haptics = on) } }; Rule()
            // A name says little about a sound, so choosing one plays it.
            var heard by remember { mutableStateOf<Sounds?>(null) }
            DisposableEffect(heard) { onDispose { heard?.release() } }
            ChoiceRow("Sounds", SoundStyle.entries.map { it to it.label }, s.sounds, "Tap one to hear it. Quiet when your phone is on silent or Do Not Disturb.") { style ->
                heard = if (style == SoundStyle.OFF) null else Sounds(context.applicationContext, style).also { it.play(Sound.READY) }
                update { it.copy(sounds = style) }
            }
        }

        SectionTitle("Memory")
        Group {
            ChoiceRow("Chat sent with each request", listOf(900 to "Less", 1800 to "Balanced", 3500 to "More"), s.tokenBudget, "More gives better replies and uses more of your provider's quota.") { b -> update { it.copy(tokenBudget = b) } }; Rule()
            SwitchRow("Keep summaries up to date", s.autoSummary, detail = "Long chats use one extra request now and then") { on -> update { it.copy(autoSummary = on) } }; Rule()
            SwitchRow("Remember from notifications", s.readNotifications, detail = "Messages that arrive while the chat is closed") { on -> update { it.copy(readNotifications = on) } }; Rule()
            ChoiceRow("Forget messages after", RETENTION, s.retentionDays) { d -> if (d != 0 && (s.retentionDays == 0 || d < s.retentionDays)) retention = d else onRetention(d) }
        }

        SectionTitle("Permissions")
        Group {
            LinkRow("Accessibility", value = onOff(access.screen)) { SystemAccess.openAccessibility(context) }; Rule()
            LinkRow("Notification access", value = onOff(access.notifications)) { SystemAccess.openNotifications(context) }; Rule()
            LinkRow("Display over other apps", value = onOff(access.overlay)) { SystemAccess.openOverlay(context) }; Rule()
            LinkRow("Battery", detail = "If Wingman keeps switching off, let it run without battery limits") { SystemAccess.openBattery(context) }
        }

        SectionTitle("Help")
        Group {
            LinkRow("Diagnostics", detail = "Check what is working and what isn't", value = BuildConfig.VERSION_NAME, onClick = onDiagnostics)
        }
    }
    retention?.let { d -> Confirm("Delete older messages?", "Messages older than ${RETENTION.first { it.first == d }.second} are deleted now, and from then on as they age. Memories you wrote or edited stay.", "Delete", { retention = null }) { onRetention(d) } }
}

private fun onOff(on: Boolean) = if (on) "On" else "Off"

@Composable
fun DiagnosticsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val access = rememberAccess()
    val s by vm.settings.collectAsStateWithLifecycle()
    val screen by vm.capture.accessibilityRunning.collectAsStateWithLifecycle()
    val notifications by vm.capture.notificationsRunning.collectAsStateWithLifecycle()
    val unreadable by vm.capture.unreadableSince.collectAsStateWithLifecycle()
    val versions = remember { SUPPORTED_APPS.mapNotNull { app -> app.second.firstNotNullOfOrNull { SystemAccess.version(context, it) }?.let { app to it } } }
    val checks = buildList {
        add(when {
            screen -> Finding("Screen reading", "Running")
            access.screen -> Finding("Screen reading", "Turned on, but Android has stopped it. Turn it off and on again in Accessibility.", true)
            else -> Finding("Screen reading", "Off", true)
        })
        add(when {
            notifications -> Finding("Notifications", "Connected")
            access.notifications -> Finding("Notifications", "Allowed, but not connected. Turn the access off and on again.", true)
            else -> Finding("Notifications", "Off. Only messages you see on screen are remembered.")
        })
        add(Finding("Button", if (access.overlay) "Shown over other apps" else "Shown through the accessibility service"))
        if (unreadable != null) add(Finding("Chat layout", "The last screen had a message box, but Wingman could not read the chat around it. The app may have changed its design.", true))
        if (s.paused) add(Finding("Status", "Paused", true))
        versions.forEach { (app, v) -> add(Finding(app.first, "Version $v, " + if (s.enabledPackages.containsAll(app.second)) "turned on" else "turned off")) }
        add(Finding("Phone", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"))
        add(Finding("Wingman", BuildConfig.VERSION_NAME))
    }
    DiagnosticsLayout(checks, onBack)
}

data class Finding(val name: String, val text: String, val problem: Boolean = false)

@Composable
fun DiagnosticsLayout(checks: List<Finding>, onBack: () -> Unit) = Screen("Diagnostics", onBack) {
    val c = LocalWing.current
    Page {
        Text("This page stays on your phone. Wingman does not collect reports.", Modifier.inset().padding(top = Space.tight, bottom = Space.base), style = Type.body, color = c.muted)
        Group {
            checks.forEachIndexed { i, f ->
                if (i > 0) Rule()
                Column(Modifier.fillMaxWidth().inset().padding(vertical = Space.snug)) { Text(f.name, style = Type.strong); Text(f.text, Modifier.padding(top = 2.dp), style = Type.small, color = if (f.problem) c.accentText else c.muted) }
            }
        }
    }
}
