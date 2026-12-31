package com.hakkanshah.wingman.ui.settings

import com.hakkanshah.wingman.ui.onboarding.platformOf
import com.hakkanshah.wingman.ui.brand.AppLogo
import androidx.compose.foundation.layout.fillMaxWidth
import com.hakkanshah.wingman.ui.components.Page
import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.hakkanshah.wingman.ui.components.Group
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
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
import com.hakkanshah.wingman.core.report.Report
import com.hakkanshah.wingman.engine.ReplyEngine
import com.hakkanshah.wingman.feedback.Checks
import com.hakkanshah.wingman.feedback.Feedback
import com.hakkanshah.wingman.feedback.Finding
import com.hakkanshah.wingman.feedback.Mail
import com.hakkanshah.wingman.feedback.Reporter
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.components.Confirm
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.FoldRow
import com.hakkanshah.wingman.ui.components.Icons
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
    private val reporter: Reporter,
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

    val report = MutableStateFlow<Report?>(null)
    fun look() = viewModelScope.launch { report.value = reporter.report() }

    /** [from] is the screen, so that going back from the mail returns to it. */
    fun write(what: Feedback, from: Context) = viewModelScope.launch {
        val file = try { reporter.file() } catch (_: IOException) { notice.value = "The report could not be written"; return@launch }
        if (!Mail.write(from, what, file)) notice.value = "Install Gmail to write to the developer"
    }

    /** Leaves the app as it was on first launch. */
    fun erase(then: () -> Unit) = viewModelScope.launch {
        store.update { it.copy(paused = true) }
        repo.deleteEverything()
        engine.forget()
        ProviderId.entries.forEach { providers.remove(it) }
        providers.clear()
        store.clear()
        updater.clear()
        reporter.forget()
        then()
    }
}

private val RETENTION = listOf(30 to "30 days", 90 to "3 months", 180 to "6 months", 365 to "1 year", 0 to "Never")
internal val LANGUAGES = listOf("" to "Follow the chat", "English" to "English", "Hindi" to "Hindi", "Hinglish" to "Hinglish", "Bengali" to "Bengali", "Banglish" to "Banglish")

@Composable
fun SettingsScreen(onProviders: () -> Unit, onUpdate: () -> Unit, onDiagnostics: () -> Unit, onReport: () -> Unit, onErased: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val provider by vm.provider.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) vm.export(it) }
    LaunchedEffect(notice) { notice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.notice.value = null } }
    SettingsLayout(
        s, provider, rememberAccess(), vm::update,
        SettingsActions(onProviders, onUpdate, onDiagnostics, vm::retention, { export.launch("wingman-export.json") }, vm::deleteChats, { vm.erase(onErased) }, { vm.write(it, context) }, onReport),
        if (update.stage == Stage.CURRENT) BuildConfig.VERSION_NAME else "New version",
    )
}

class SettingsActions(
    val providers: () -> Unit = {}, val update: () -> Unit = {}, val diagnostics: () -> Unit = {}, val retention: (Int) -> Unit = {},
    val export: () -> Unit = {}, val deleteChats: () -> Unit = {}, val erase: () -> Unit = {},
    val write: (Feedback) -> Unit = {}, val report: () -> Unit = {},
)

/** Everything that is not about how replies sound, on one page. What has parts of its own opens in place. */
@Composable
fun SettingsLayout(s: Settings, provider: String?, access: Access, update: ((Settings) -> Settings) -> Unit, a: SettingsActions, version: String = BuildConfig.VERSION_NAME) = Screen("Settings", null) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf<String?>(null) }
    var retention by remember { mutableStateOf<Int?>(null) }
    Page {
        SectionTitle("Works in", Modifier.padding(top = 0.dp))
        // Asked once. Every switch on this page redraws it, and asking Android each time would cost frames.
        val apps = remember { SUPPORTED_APPS.filter { (_, p) -> p.any { SystemAccess.installed(context, it) } } }
        if (apps.isEmpty()) Text("Install WhatsApp or Telegram to use Wingman.", Modifier.padding(vertical = Space.tight), style = Type.body, color = LocalWing.current.muted)
        apps.forEach { (name, p) -> SwitchRow(name, s.enabledPackages.containsAll(p), leading = { AppLogo(platformOf(name), 25.dp) }) { on -> update { it.copy(enabledPackages = if (on) it.enabledPackages + p else it.enabledPackages - p) } } }

        SectionTitle("Replies")
        LinkRow("AI providers", value = provider ?: "Add one", icon = Icons.Spark, onClick = a.providers)
        ChoiceRow("Chat sent with each request", listOf(900 to "Less", 1800 to "Balanced", 3500 to "More"), s.tokenBudget, "More gives better replies and uses more of your provider's quota.", icon = Icons.Stack) { b -> update { it.copy(tokenBudget = b) } }

        SectionTitle("The button")
        SwitchRow("Show it in chats", s.bubble, icon = Icons.Dot) { on -> update { it.copy(bubble = on) } }
        ChoiceRow("Size", listOf(44 to "Small", 52 to "Medium", 62 to "Large"), s.bubbleSizeDp, icon = Icons.Resize) { d -> update { it.copy(bubbleSizeDp = d) } }
        // A name says little about a sound, so choosing one plays it.
        var heard by remember { mutableStateOf<Sounds?>(null) }
        DisposableEffect(heard) { onDispose { heard?.release() } }
        ChoiceRow("Sounds", SoundStyle.entries.map { it to it.label }, s.sounds, "Tap one to hear it. Quiet when your phone is on silent or Do Not Disturb.", icon = Icons.Sound) { style ->
            heard = if (style == SoundStyle.OFF) null else Sounds(context.applicationContext, style).also { it.play(Sound.READY) }
            update { it.copy(sounds = style) }
        }
        SwitchRow("Vibrate on touch", s.haptics, icon = Icons.Buzz) { on -> update { it.copy(haptics = on) } }

        SectionTitle("Memory")
        SwitchRow("Remember from notifications", s.readNotifications, detail = "Messages that arrive while the chat is closed", icon = Icons.Bell) { on -> update { it.copy(readNotifications = on) } }
        SwitchRow("Keep summaries up to date", s.autoSummary, detail = "Long chats use one extra request now and then", icon = Icons.Lines) { on -> update { it.copy(autoSummary = on) } }
        ChoiceRow("Forget messages after", RETENTION, s.retentionDays, icon = Icons.Clock) { d -> if (d != 0 && (s.retentionDays == 0 || d < s.retentionDays)) retention = d else a.retention(d) }

        SectionTitle("App")
        ChoiceRow("Theme", listOf(ThemeMode.SYSTEM to "Same as phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), s.theme, icon = Icons.Moon) { m -> update { it.copy(theme = m) } }
        val missing = listOf(access.screen, access.notifications, access.overlay).count { !it }
        FoldRow("Permissions", if (missing == 0) "All on" else "$missing off", Icons.Lock) {
            LinkRow("Accessibility", value = onOff(access.screen)) { SystemAccess.openAccessibility(context) }
            LinkRow("Notification access", value = onOff(access.notifications)) { SystemAccess.openNotifications(context) }
            LinkRow("Display over other apps", value = onOff(access.overlay)) { SystemAccess.openOverlay(context) }
            LinkRow("Battery", detail = "If Wingman keeps switching off, let it run without battery limits") { SystemAccess.openBattery(context) }
        }
        FoldRow("Your data", "Export or delete", Icons.Box) {
            LinkRow("Export everything", detail = "A readable file. API keys are not included.", onClick = a.export)
            LinkRow("Delete all chats and memories", danger = true) { ask = "chats" }
            LinkRow("Erase Wingman completely", danger = true) { ask = "all" }
        }
        LinkRow("Updates", value = version, icon = Icons.Down, onClick = a.update)
        LinkRow("Diagnostics", detail = "Check what is working and what isn't", icon = Icons.Pulse, onClick = a.diagnostics)

        SectionTitle("Talk to the developer")
        LinkRow("Something went wrong", detail = "Opens Gmail, ready to write", icon = Icons.Alert) { a.write(Feedback.PROBLEM) }
        LinkRow("Request a feature", detail = "Tell what Wingman should do next", icon = Icons.Pen) { a.write(Feedback.IDEA) }
        LinkRow("What is attached", detail = "App and phone details. Never your chats, names or keys.", icon = Icons.Eye, onClick = a.report)
    }
    when (ask) {
        "chats" -> Confirm("Delete all chats?", "Wingman forgets every message, summary and memory. Your chats in WhatsApp and Telegram are not touched.", "Delete", { ask = null }, a.deleteChats)
        "all" -> Confirm("Erase everything?", "Deletes all chats, memories, API keys and settings from this phone. This can't be undone.", "Erase", { ask = null }, a.erase)
    }
    retention?.let { d -> Confirm("Delete older messages?", "Messages older than ${RETENTION.first { it.first == d }.second} are deleted now, and from then on as they age. Memories you wrote or edited stay.", "Delete", { retention = null }) { a.retention(d) } }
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
    val versions = remember { Checks.versions(context) }
    DiagnosticsLayout(Checks.of(access, s, screen, notifications, unreadable != null, versions), onBack)
}

@Composable
fun DiagnosticsLayout(checks: List<Finding>, onBack: () -> Unit) = Screen("Diagnostics", onBack) {
    val c = LocalWing.current
    Page {
        Text("Wingman sends none of this by itself. You can mail it with Something went wrong in Settings.", Modifier.padding(top = Space.tight, bottom = Space.base), style = Type.body, color = c.muted)
        Group {
            checks.forEachIndexed { i, f ->
                if (i > 0) Rule()
                Column(Modifier.fillMaxWidth().padding(vertical = Space.snug)) { Text(f.name, style = Type.strong); Text(f.text, Modifier.padding(top = 2.dp), style = Type.small, color = if (f.problem) c.accentText else c.muted) }
            }
        }
    }
}

@Composable
fun ReportScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    LaunchedEffect(vm) { vm.look() }
    val report by vm.report.collectAsStateWithLifecycle()
    ReportLayout(report, onBack)
}

/** The attachment, line by line as the developer gets it. */
@Composable
fun ReportLayout(report: Report?, onBack: () -> Unit) = Screen("What is attached", onBack) {
    val c = LocalWing.current
    Page {
        Text("${Report.PROMISE} It goes only with a mail you send yourself, and you can remove it there.", Modifier.padding(top = Space.tight), style = Type.body, color = c.muted)
        SelectionContainer {
            Column {
                report?.sections?.forEach { s ->
                    SectionTitle(s.title)
                    s.lines.forEach { Text(it, Modifier.padding(bottom = Space.tight), style = Type.small, color = c.muted) }
                }
            }
        }
    }
}
