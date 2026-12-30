package com.hakkanshah.wingman.ui.home

import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.components.Group
import androidx.compose.ui.draw.clip
import com.hakkanshah.wingman.ui.components.SwitchRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.ConversationRow
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.brand.Wordmark
import com.hakkanshah.wingman.ui.chats.ChatRow
import com.hakkanshah.wingman.ui.components.IconAction
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.SectionTitle
import com.hakkanshah.wingman.overlay.FormationSample
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.onboarding.SUPPORTED_APPS
import com.hakkanshah.wingman.ui.rememberAccess
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(val settings: Settings = Settings(), val provider: String? = null, val recent: List<ConversationRow> = emptyList(), val loaded: Boolean = false)

@HiltViewModel
class HomeViewModel @Inject constructor(private val store: SettingsStore, providers: ProviderStore, db: WingmanDatabase) : ViewModel() {
    val state = combine(store.settings, providers.providers, db.conversations().list("", null, 5)) { s, p, c ->
        HomeState(s, p.firstOrNull { it.usable }?.id?.label, c, true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())

    fun pause(on: Boolean) = viewModelScope.launch { store.update { it.copy(paused = on) } }
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel(), onChats: () -> Unit, onChat: (Long) -> Unit, onProviders: () -> Unit, onSettings: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    HomeLayout(s, rememberAccess(), vm::pause, onChats, onChat, onProviders, onSettings)
}

@Composable
fun HomeLayout(s: HomeState, access: Access, pause: (Boolean) -> Unit, onChats: () -> Unit, onChat: (Long) -> Unit, onProviders: () -> Unit, onSettings: () -> Unit) {
    val c = LocalWing.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.edge, end = 10.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark(122.dp)
            Spacer(Modifier.weight(1f))
            IconAction(Icons.Settings, "Settings", onSettings)
        }
        if (!s.loaded) return@Column
        Column(Modifier.padding(horizontal = Space.edge)) {
            // The headline says the one thing that matters now, and the button under it fixes it.
            val (headline, detail) = when {
                !access.screen -> "Not flying yet" to "Wingman can't read your chats until you turn on its accessibility service."
                s.settings.enabledPackages.isEmpty() -> "No apps turned on" to "Choose the messaging apps Wingman should help in."
                s.settings.paused -> "Standing by" to "Nothing is being read or remembered."
                s.provider == null -> "Needs a brain" to "Add an AI provider to get replies. Groq and Gemini both have free keys."
                else -> "On your wing" to "Open a chat in ${watching(s.settings)}, tap the W, and pick a reply."
            }
            Text(headline, Modifier.padding(top = 36.dp).semantics { heading() }, style = Type.hero)
            Text(detail, Modifier.padding(top = Space.snug, bottom = Space.base), style = Type.body, color = c.muted)
            when {
                !access.screen -> PrimaryButton("Turn it on") { SystemAccess.openAccessibility(context) }
                s.settings.enabledPackages.isEmpty() -> PrimaryButton("Choose apps", onClick = onSettings)
                s.provider == null && !s.settings.paused -> PrimaryButton("Add a provider", onClick = onProviders)
            }
            // The same switch in the same place, whether Wingman is working or resting.
            if (access.screen && s.settings.enabledPackages.isNotEmpty()) {
                Group(Modifier.padding(top = Space.tight)) {
                    SwitchRow("Help me in chats", !s.settings.paused, detail = s.provider?.let { "Replies by $it" }) { pause(!it) }
                    if (!access.notifications) { Rule(); LinkRow("Notification access is off", detail = "Messages that arrive while a chat is closed won't be remembered") { SystemAccess.openNotifications(context) } }
                }
            }


            if (s.recent.isEmpty()) {
                // Until there are chats to list, show what a tap on the button looks like.
                SectionTitle("How it looks in a chat")
                Text("Running late?", Modifier.padding(top = Space.tight, bottom = Space.snug).clip(Soft.reply).background(c.card).padding(horizontal = 18.dp, vertical = 12.dp), style = Type.body)
                FormationSample(listOf("5 more minutes, promise", "Start without me", "Define late"))
            } else Row(Modifier.padding(start = 18.dp, end = 18.dp, top = Space.base), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent chats", Modifier.weight(1f).semantics { heading() }, style = Type.label, color = c.muted)
                TextAction("See all", strong = true, onClick = onChats)
            }
        }
        if (s.recent.isNotEmpty()) Column(Modifier.padding(horizontal = Space.edge).fillMaxWidth().clip(Soft.card).background(c.card).padding(5.dp)) { s.recent.forEach { ChatRow(it) { onChat(it.id) } } }
        Spacer(Modifier.padding(Space.edge))
    }
}

private fun watching(s: Settings) = SUPPORTED_APPS.filter { (_, p) -> s.enabledPackages.containsAll(p) }.map { it.first }.let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " or " + it.last() else it.firstOrNull() ?: "WhatsApp" }
