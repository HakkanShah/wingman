package com.hakkanshah.wingman.ui.providers

import androidx.compose.ui.semantics.Role
import com.hakkanshah.wingman.ui.components.QuietButton
import com.hakkanshah.wingman.ui.components.ButtonPair
import com.hakkanshah.wingman.ui.components.Sheet
import com.hakkanshah.wingman.ui.components.Arriving
import com.hakkanshah.wingman.ui.components.inset
import com.hakkanshah.wingman.ui.components.Page
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.Group
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.LlmError
import com.hakkanshah.wingman.core.ai.LlmRequest
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderHealth
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.ai.Keys
import com.hakkanshah.wingman.core.ai.SavedKey
import com.hakkanshah.wingman.core.reply.Links
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import com.hakkanshah.wingman.core.context.PromptMessage
import com.hakkanshah.wingman.core.reply.ReplyParser
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.di.ProviderClients
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.components.Confirm
import com.hakkanshah.wingman.ui.components.Field
import com.hakkanshah.wingman.ui.components.IconAction
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.Screen
import com.hakkanshah.wingman.ui.components.SwitchRow
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class ProviderRow(val config: ProviderConfig, val health: ProviderHealth, val used: Int)
data class ProvidersState(val rows: List<ProviderRow> = emptyList(), val fallback: Boolean = true, val loaded: Boolean = false)
data class Check(val ok: Boolean, val text: String)

@HiltViewModel
class ProvidersViewModel @Inject constructor(
    private val store: ProviderStore,
    private val settings: SettingsStore,
    private val clients: ProviderClients,
    private val repo: ConversationRepository,
    db: WingmanDatabase,
    health: HealthTracker,
) : ViewModel() {
    val state = combine(store.providers, health.health, db.usage().observe(repo.usageDay()), settings.settings) { p, h, u, s ->
        ProvidersState(p.map { c -> ProviderRow(c, h[c.id] ?: ProviderHealth(), u.firstOrNull { it.provider == c.id.id }?.count ?: 0) }, s.allowFallback, true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProvidersState())

    val check = MutableStateFlow<Check?>(null)
    val models = MutableStateFlow<List<String>?>(null)
    val busy = MutableStateFlow(false)
    private var job: Job? = null

    fun move(id: ProviderId, up: Boolean) = viewModelScope.launch { store.move(id, up) }
    fun setFallback(on: Boolean) = viewModelScope.launch { settings.update { it.copy(allowFallback = on) } }
    fun save(c: ProviderConfig, then: () -> Unit) = viewModelScope.launch { store.save(c); then() }
    fun useKey(id: ProviderId, key: String, then: () -> Unit) = viewModelScope.launch { check.value = null; store.useKey(id, key); then() }
    fun removeKey(id: ProviderId, key: String) = viewModelScope.launch { store.removeKey(id, key) }
    fun addKey(id: ProviderId, name: String, key: String, then: (Boolean) -> Unit) = viewModelScope.launch { then(store.addKey(id, name, key)) }
    fun remove(id: ProviderId, then: () -> Unit) = viewModelScope.launch { store.remove(id); then() }

    /** Sends a made-up message, never the user's chats. */
    fun test(c: ProviderConfig) = run {
        repo.record(c.id)
        val prompt = LlmRequest(
            listOf(
                PromptMessage(PromptMessage.Role.SYSTEM, "Reply only with JSON: {\"replies\":[{\"text\":\"...\"},{\"text\":\"...\"},{\"text\":\"...\"}]}"),
                PromptMessage(PromptMessage.Role.USER, "Three short, different replies to: Are you free for lunch tomorrow?"),
            ),
        )
        val started = System.currentTimeMillis()
        val text = withTimeoutOrNull(45_000) { clients.of(c.id).stream(c, prompt).toList().joinToString("") } ?: throw LlmError.Timeout()
        val seconds = (System.currentTimeMillis() - started) / 1000.0
        check.value = if (ReplyParser.parse(text).isEmpty()) Check(false, "It answered, but not in a form Wingman can use. Try another model.") else Check(true, "Works. It answered in %.1f seconds.".format(seconds))
    }

    fun loadModels(c: ProviderConfig) = run {
        val list = clients.of(c.id).models(c)
        if (list.isEmpty()) check.value = Check(false, "This provider did not list any models. Type the name instead.") else models.value = list
    }

    private fun run(block: suspend () -> Unit) {
        job?.cancel()
        check.value = null
        busy.value = true
        job = viewModelScope.launch {
            try { block() } catch (e: LlmError) { check.value = Check(false, e.message.orEmpty() + if (e is LlmError.BadRequest) " (${e.detail.take(160)})" else "") } finally { busy.value = false }
        }
    }
}

@Composable
fun ProvidersScreen(onBack: () -> Unit, vm: ProvidersViewModel = hiltViewModel(), onOpen: (ProviderId) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    ProvidersLayout(s, onBack, onOpen, vm::move, vm::setFallback)
}

@Composable
fun ProvidersLayout(s: ProvidersState, onBack: () -> Unit, onOpen: (ProviderId) -> Unit, onMove: (ProviderId, Boolean) -> Unit, onFallback: (Boolean) -> Unit) = Screen("AI providers", onBack) {
    val c = LocalWing.current
    Arriving(s.takeIf { it.loaded }, Modifier.weight(1f)) { s -> Page {
        Text("Replies are written by an AI service using your own key. Wingman tries them from the top down.", Modifier.inset().padding(top = Space.tight, bottom = Space.base), style = Type.body, color = c.muted)
        // The ones that can answer come first, numbered in the order they are asked.
        val ready = s.rows.count { it.config.usable }
        Group { s.rows.sortedByDescending { it.config.usable }.forEachIndexed { i, r ->
            if (i > 0) Rule()
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(r.config.id) }.heightIn(min = 72.dp).padding(start = Space.inset, end = Space.tight), verticalAlignment = Alignment.CenterVertically) {
                val first = i == 0 && ready > 0
                Box(Modifier.size(44.dp).clip(Soft.pill).background(if (first) c.accent else c.well), Alignment.Center) {
                    if (r.config.usable) Text("${i + 1}", style = Type.badge, color = if (first) c.onAccent else c.text)
                    else if (!r.config.complete) Icon(Icons.Add, null, Modifier.size(16.dp), tint = c.muted)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp, top = 13.dp, bottom = 13.dp), Arrangement.Center) {
                    Text(r.config.id.label, style = Type.strong)
                    val (text, alert) = status(r)
                    Text(text, Modifier.padding(top = 2.dp), style = Type.small, color = if (alert) c.accentText else c.muted)
                }
                if (r.config.usable) {
                    if (i > 0) IconAction(Icons.Up, "Move ${r.config.id.label} up") { onMove(r.config.id, true) }
                    if (i < ready - 1) IconAction(Icons.Down, "Move ${r.config.id.label} down") { onMove(r.config.id, false) }
                }
                if (!r.config.usable) Icon(Icons.Next, null, Modifier.padding(end = Space.inset - Space.tight).size(16.dp), tint = c.muted)
            }
        } }
        Group(Modifier.padding(top = Space.base)) { SwitchRow("Try the next one if one fails", s.fallback, detail = "Only moves on to providers you have set up and agreed to", onChange = onFallback) }
    } }
}

private fun status(r: ProviderRow): Pair<String, Boolean> {
    val c = r.config
    val now = System.currentTimeMillis()
    val used = if (c.dailyLimit > 0) "${r.used} of ${c.dailyLimit} today" else "${r.used} requests today"
    return when {
        !c.complete -> "Not set up" to false
        !c.enabled || !c.consented -> "Off" to false
        r.health.needsAttention -> r.health.lastError.orEmpty() to true
        c.dailyLimit in 1..r.used -> "Daily limit reached, $used" to true
        r.health.cooldownUntil > now -> ((if (r.health.rateLimited) "At its rate limit" else "Having trouble") + ", trying again in ${waitText(r.health.cooldownUntil - now)}") to true
        else -> "${c.model.substringAfterLast('/')}, $used" to false
    }
}

private fun waitText(ms: Long): String = (ms / 1000 + 1).let { if (it < 90) "$it s" else if (it < 5400) "${it / 60} min" else "${it / 3600} h" }

@Composable
fun ProviderScreen(id: ProviderId, onBack: () -> Unit, at: Links.Field? = null, vm: ProvidersViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val check by vm.check.collectAsStateWithLifecycle()
    val models by vm.models.collectAsStateWithLifecycle()
    val saved = s.rows.firstOrNull { it.config.id == id }?.config
    var draft by remember { mutableStateOf<ProviderConfig?>(null) }
    LaunchedEffect(saved) { if (draft == null) draft = saved }
    val d = draft ?: return Screen(id.label, onBack) {}
    ProviderLayout(d, saved, { draft = it }, busy, check, onBack, { vm.test(d) }, { vm.loadModels(d) }, { vm.save(d.copy(enabled = true), onBack) }, { vm.remove(id, onBack) }, { on -> vm.save(d.copy(enabled = on)) { draft = d.copy(enabled = on) } },
        at, KeyActions({ k -> vm.useKey(id, k) { draft = d.copy(apiKey = k) } }, { vm.removeKey(id, it) }, { name, k, done -> vm.addKey(id, name, k, done) }))
    models?.let { ModelPicker(it, { vm.models.value = null }) { m -> draft = d.copy(model = m); vm.models.value = null } }
}

class KeyActions(val use: (String) -> Unit = {}, val remove: (String) -> Unit = {}, val add: (String, String, (Boolean) -> Unit) -> Unit = { _, _, _ -> })

@Composable
fun ProviderLayout(
    d: ProviderConfig, saved: ProviderConfig?, edit: (ProviderConfig) -> Unit, busy: Boolean, check: Check?, onBack: () -> Unit,
    onTest: () -> Unit, onModels: () -> Unit, onSave: () -> Unit, onRemove: () -> Unit, onEnabled: (Boolean) -> Unit,
    /** What has to be changed here, when the user was sent for it. */
    at: Links.Field? = null, keys: KeyActions = KeyActions(),
) = Screen(d.id.label, onBack) {
    val c = LocalWing.current
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    Page(arrangement = Arrangement.spacedBy(Space.base)) {
        if (d.id == ProviderId.CUSTOM) Field(d.baseUrl, { edit(d.copy(baseUrl = it.trim())) }, "Address", placeholder = "https://example.com/v1", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), focused = at == Links.Field.ADDRESS)
        if (d.id == ProviderId.CLOUDFLARE) Field(d.accountId, { edit(d.copy(accountId = it.trim())) }, "Account ID", placeholder = "Shown in your Cloudflare dashboard", keyboard = KeyboardOptions(autoCorrectEnabled = false))
        Field(
            d.apiKey, { edit(d.copy(apiKey = it.trim())) }, if (d.id == ProviderId.CLOUDFLARE) "API token" else if (d.id == ProviderId.CUSTOM) "API key, if it needs one" else "API key",
            transform = if (show) VisualTransformation.None else PasswordVisualTransformation(), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailing = { if (d.apiKey.isNotEmpty()) TextAction(if (show) "Hide" else "Show") { show = !show } },
            focused = at == Links.Field.KEY,
        )
        if (d.id.keyPage.isNotEmpty()) TextAction(if (d.id == ProviderId.CLOUDFLARE) "Create a token with Workers AI access" else "Get a key from ${d.id.label}", Modifier.inset(), strong = true) { SystemAccess.openWeb(context, d.id.keyPage) }
        Text("Kept encrypted on this phone and sent only to ${if (d.id == ProviderId.CUSTOM) "this address" else d.id.label}.", Modifier.inset(), style = Type.small, color = c.muted)
        // A Cloudflare token belongs to one account ID, so there a second one alone would not work.
        if (saved != null && saved.apiKey.isNotEmpty() && d.id != ProviderId.CLOUDFLARE) SavedKeys(d.id, saved, keys)
        val reachable = if (d.id == ProviderId.CUSTOM) d.baseUrl.isNotBlank() else d.apiKey.isNotBlank() && (d.id != ProviderId.CLOUDFLARE || d.accountId.isNotBlank())
        Field(d.model, { edit(d.copy(model = it.trim())) }, "Model", trailing = { TextAction("Browse", enabled = reachable && !busy, onClick = onModels) }, focused = at == Links.Field.MODEL)
        Field(if (d.dailyLimit == 0) "" else d.dailyLimit.toString(), { t -> edit(d.copy(dailyLimit = t.filter(Char::isDigit).take(5).toIntOrNull() ?: 0)) }, "Stop after this many requests a day", placeholder = "No limit", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number), focused = at == Links.Field.LIMIT)
        Group {
            Text(d.id.dataNote, Modifier.inset().padding(vertical = Space.base), style = Type.body)
            Rule()
            SwitchRow("Send my chat context here when I ask for replies", d.consented) { edit(d.copy(consented = it)) }
        }
        check?.let { Text(it.text, Modifier.inset(), style = Type.strong, color = if (it.ok) c.text else c.accentText) }
        ButtonPair(
            first = { QuietButton(if (busy) "Checking…" else "Test", it, enabled = d.complete && !busy, onClick = onTest) },
            second = { PrimaryButton("Save", it, enabled = d.complete && d.consented && !busy, onClick = onSave) },
        )
        if (saved?.complete == true) {
            Group {
                SwitchRow("Use ${d.id.label}", saved.enabled, enabled = saved.consented, onChange = onEnabled)
                Rule()
                LinkRow("Remove key and settings", danger = true) { remove = true }
            }
        }
    }
    if (remove) Confirm("Remove ${d.id.label}?", "The key is deleted from this phone. It stays valid at ${d.id.label} until you revoke it there.", "Remove", { remove = false }, onRemove)
}

/** The keys the user keeps for one provider. A tap changes to another one, at once and only then. */
@Composable
private fun SavedKeys(id: ProviderId, saved: ProviderConfig, a: KeyActions) {
    val c = LocalWing.current
    var adding by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf<SavedKey?>(null) }
    Group {
        if (saved.keys.size > 1) saved.keys.forEach { k ->
            val on = k.key == saved.apiKey
            Row(
                Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton) { if (!on) a.use(k.key) }.heightIn(min = 58.dp).padding(start = Space.inset, end = Space.tight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 13.dp)) {
                    Text(k.name, style = Type.body)
                    Text(k.masked + if (on) ", in use" else "", Modifier.padding(top = Space.hair), style = Type.small, color = if (on) c.accentText else c.muted)
                }
                if (on) Box(Modifier.size(48.dp), Alignment.Center) { Icon(Icons.Check, null, Modifier.size(18.dp), tint = c.accentText) }
                else IconAction(Icons.Close, "Remove ${k.name}") { remove = k }
            }
            Rule()
        }
        LinkRow("Add another key", detail = if (saved.keys.size > 1) "Tap a key to use it. Wingman never changes it by itself." else "Such as one for work and one for yourself. You choose which is used.") { adding = true }
    }
    if (adding) AddKey(id, saved.keys, { adding = false }, a.add)
    remove?.let { k -> Confirm("Remove ${k.name}?", "The key is deleted from this phone. It stays valid at ${id.label} until you revoke it there.", "Remove", { remove = null }) { a.remove(k.key) } }
}

@Composable
private fun AddKey(id: ProviderId, all: List<SavedKey>, onDismiss: () -> Unit, add: (String, String, (Boolean) -> Unit) -> Unit) {
    val c = LocalWing.current
    var name by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var twice by remember { mutableStateOf(false) }
    Sheet("Add a key", onDismiss, {
        ButtonPair(first = { QuietButton("Cancel", it, onClick = onDismiss) }, second = { PrimaryButton("Add", it, enabled = key.isNotBlank()) { add(name, key) { ok -> if (ok) onDismiss() else twice = true } } })
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Space.base)) {
            Field(name, { name = it.take(30) }, "Name", placeholder = Keys.freeName(all))
            Field(key, { key = it.trim(); twice = false }, "API key", transform = PasswordVisualTransformation(), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
            Text(if (twice) "You already have this key." else "Keys of one ${id.label} account usually share one limit, so a second key does not add more. Another provider does.", Modifier.inset(), style = Type.small, color = if (twice) c.accentText else c.muted)
        }
    }
}

@Composable
private fun ModelPicker(all: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = remember(q, all) { all.filter { it.contains(q.trim(), ignoreCase = true) } }
    Sheet("Models", onDismiss, { QuietButton("Cancel", Modifier.fillMaxWidth(), onClick = onDismiss) }) {
        Field(q, { q = it }, "", placeholder = "Search ${all.size} models")
        LazyColumn(Modifier.padding(top = Space.tight).heightIn(max = 360.dp)) { items(list) { m -> Text(m, Modifier.fillMaxWidth().clickable { onPick(m) }.inset().padding(vertical = 13.dp), style = Type.body); Rule() } }
    }
}
