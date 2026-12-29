package com.hakkanshah.wingman.ui.settings

import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.Exporter
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.ThemeMode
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
import com.hakkanshah.wingman.ui.components.Tabs
import com.hakkanshah.wingman.ui.onboarding.SUPPORTED_APPS
import com.hakkanshah.wingman.ui.rememberAccess
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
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
    val capture: CaptureState,
) : ViewModel() {
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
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
        then()
    }
}

private val RETENTION = listOf(30 to "30 days", 90 to "3 months", 180 to "6 months", 365 to "1 year", 0 to "Until I delete them")
private val LANGUAGES = listOf("" to "Follow the chat", "English" to "English", "Hindi" to "Hindi", "Hinglish" to "Hinglish", "Bengali" to "Bengali", "Banglish" to "Banglish")

@Composable
fun SettingsScreen(onBack: () -> Unit, onProviders: () -> Unit, onDiagnostics: () -> Unit, onErased: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) vm.export(it) }
    LaunchedEffect(notice) { notice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.notice.value = null } }
    SettingsLayout(s, rememberAccess(), onBack, vm::update, vm::retention, onProviders, onDiagnostics, { export.launch("wingman-export.json") }, vm::deleteChats) { vm.erase(onErased) }
}

@Composable
fun SettingsLayout(
    s: Settings, access: Access, onBack: () -> Unit, update: ((Settings) -> Settings) -> Unit, onRetention: (Int) -> Unit,
    onProviders: () -> Unit, onDiagnostics: () -> Unit, onExport: () -> Unit, onDeleteChats: () -> Unit, onErase: () -> Unit,
) = Screen("Settings", onBack) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf<String?>(null) }
    var retention by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.edge).padding(bottom = 48.dp)) {
        SectionTitle("Replies", Modifier.padding(top = 0.dp))
        LinkRow("AI providers", detail = "Keys, models, order and limits", onClick = onProviders); Rule()
        Label("Default tone"); Tabs(Tone.entries.map { it to it.label }, s.tone) { t -> update { it.copy(tone = t) } }; Rule()
        Label("Language"); Tabs(LANGUAGES, s.replyLanguage) { l -> update { it.copy(replyLanguage = l) } }; Rule()
        Label("How much of the chat to send", "More gives better replies and uses more of your provider's quota.")
        Tabs(listOf(900 to "Less", 1800 to "Balanced", 3500 to "More"), s.tokenBudget) { b -> update { it.copy(tokenBudget = b) } }; Rule()
        SwitchRow("Keep summaries up to date", s.autoSummary, detail = "After a reply, long chats get one extra request to fold new messages into the summary") { on -> update { it.copy(autoSummary = on) } }

        SectionTitle("Button")
        SwitchRow("Show it in chats", s.bubble) { on -> update { it.copy(bubble = on) } }; Rule()
        Label("Size"); Tabs(listOf(44 to "Small", 52 to "Medium", 62 to "Large"), s.bubbleSizeDp) { d -> update { it.copy(bubbleSizeDp = d) } }; Rule()
        SwitchRow("Vibrate on touch", s.haptics) { on -> update { it.copy(haptics = on) } }

        SectionTitle("Look")
        Tabs(listOf(ThemeMode.SYSTEM to "Same as phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.theme) { m -> update { it.copy(theme = m) } }

        SectionTitle("What it reads")
        SwitchRow("Pause everything", s.paused) { on -> update { it.copy(paused = on) } }
        SUPPORTED_APPS.forEach { (name, p) -> Rule(); SwitchRow(name, s.enabledPackages.containsAll(p)) { on -> update { it.copy(enabledPackages = if (on) it.enabledPackages + p else it.enabledPackages - p) } } }
        Rule(); SwitchRow("Read their notifications", s.readNotifications) { on -> update { it.copy(readNotifications = on) } }

        SectionTitle("Permissions")
        LinkRow("Accessibility", value = onOff(access.screen)) { SystemAccess.openAccessibility(context) }; Rule()
        LinkRow("Notification access", value = onOff(access.notifications)) { SystemAccess.openNotifications(context) }; Rule()
        LinkRow("Display over other apps", value = onOff(access.overlay)) { SystemAccess.openOverlay(context) }; Rule()
        LinkRow("Battery", detail = "If Wingman keeps switching off, let it run without battery limits") { SystemAccess.openBattery(context) }

        SectionTitle("Your data")
        Label("Forget messages after"); Tabs(RETENTION, s.retentionDays) { d -> if (d != 0 && (s.retentionDays == 0 || d < s.retentionDays)) retention = d else onRetention(d) }; Rule()
        LinkRow("Export everything", detail = "A readable JSON file. API keys are not included.", onClick = onExport); Rule()
        LinkRow("Delete all chats and memories", danger = true) { ask = "chats" }; Rule()
        LinkRow("Erase Wingman completely", detail = "Chats, memories, API keys and settings", danger = true) { ask = "all" }

        SectionTitle("Help")
        LinkRow("Diagnostics", detail = "Check what is working and what isn't", onClick = onDiagnostics); Rule()
        LinkRow("Version", value = BuildConfig.VERSION_NAME) {}
    }
    retention?.let { d -> Confirm("Delete older messages?", "Messages older than ${RETENTION.first { it.first == d }.second} are deleted now, and from then on as they age. Memories you wrote or edited stay.", "Delete", { retention = null }) { onRetention(d) } }
    when (ask) {
        "chats" -> Confirm("Delete all chats?", "Wingman forgets every message, summary and memory. Your chats in WhatsApp and Telegram are not touched.", "Delete", { ask = null }, onDeleteChats)
        "all" -> Confirm("Erase everything?", "Deletes all chats, memories, API keys and settings from this phone. This can't be undone.", "Erase", { ask = null }, onErase)
    }
}

private fun onOff(on: Boolean) = if (on) "On" else "Off"

@Composable
private fun Label(text: String, detail: String? = null) = Column(Modifier.padding(top = 13.dp)) {
    Text(text, style = Type.body)
    if (detail != null) Text(detail, style = Type.small, color = LocalWing.current.muted)
}

@Composable
fun DiagnosticsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val access = rememberAccess()
    val s by vm.settings.collectAsStateWithLifecycle()
    val screen by vm.capture.accessibilityRunning.collectAsStateWithLifecycle()
    val notifications by vm.capture.notificationsRunning.collectAsStateWithLifecycle()
    val unreadable by vm.capture.unreadableSince.collectAsStateWithLifecycle()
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
        SUPPORTED_APPS.forEach { (name, p) -> p.firstNotNullOfOrNull { SystemAccess.version(context, it) }?.let { v -> add(Finding(name, "Version $v, " + if (s.enabledPackages.containsAll(p)) "turned on" else "turned off")) } }
        add(Finding("Phone", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"))
        add(Finding("Wingman", BuildConfig.VERSION_NAME))
    }
    DiagnosticsLayout(checks, onBack)
}

data class Finding(val name: String, val text: String, val problem: Boolean = false)

@Composable
fun DiagnosticsLayout(checks: List<Finding>, onBack: () -> Unit) = Screen("Diagnostics", onBack) {
    val c = LocalWing.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.edge).padding(bottom = 48.dp)) {
        Text("This page stays on your phone. Wingman does not collect reports.", Modifier.padding(bottom = Space.base), style = Type.body, color = c.muted)
        checks.forEach { f ->
            Rule()
            Column(Modifier.padding(vertical = Space.snug)) { Text(f.name, style = Type.strong); Text(f.text, style = Type.body, color = if (f.problem) c.accentText else c.muted) }
        }
    }
}
