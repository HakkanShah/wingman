package com.hakkanshah.wingman.ui.home

import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.ui.theme.WingmanTheme
import com.hakkanshah.wingman.ui.components.pane
import com.hakkanshah.wingman.ui.components.backdrop
import com.hakkanshah.wingman.ui.components.Arriving
import com.hakkanshah.wingman.ui.components.TopAction
import com.hakkanshah.wingman.ui.components.Page
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.components.Group
import com.hakkanshah.wingman.ui.components.SwitchRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.SectionTitle
import com.hakkanshah.wingman.overlay.LineSample
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.onboarding.SUPPORTED_APPS
import com.hakkanshah.wingman.ui.rememberAccess
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.ui.update.UpdateCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(val settings: Settings = Settings(), val provider: String? = null, val recent: List<ConversationRow> = emptyList(), val loaded: Boolean = false)

@HiltViewModel
class HomeViewModel @Inject constructor(private val store: SettingsStore, providers: ProviderStore, db: WingmanDatabase) : ViewModel() {
    val state = combine(store.settings, providers.providers, db.conversations().list("", null, 30)) { s, p, c ->
        HomeState(s, p.firstOrNull { it.usable }?.id?.label, c.filter { it.messageCount > 0 }.take(5), true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())

    fun pause(on: Boolean) = viewModelScope.launch { store.update { it.copy(paused = on) } }
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel(), onChats: () -> Unit, onChat: (Long) -> Unit, onProviders: () -> Unit, onSettings: () -> Unit, onUpdate: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    HomeLayout(s, rememberAccess(), vm::pause, onChats, onChat, onProviders, onSettings) { UpdateCard(onUpdate) }
}

@Composable
fun HomeLayout(s: HomeState, access: Access, pause: (Boolean) -> Unit, onChats: () -> Unit, onChat: (Long) -> Unit, onProviders: () -> Unit, onSettings: () -> Unit, news: @Composable () -> Unit = {}) {
    val c = LocalWing.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().backdrop().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = Space.tight), verticalAlignment = Alignment.CenterVertically) {
            Wordmark(122.dp)
            Spacer(Modifier.weight(1f))
            TopAction(Icons.Settings, "Settings", onClick = onSettings)
        }
        Arriving(s.takeIf { it.loaded }) { s -> Page(arrangement = LastAtBottom) {
            // The headline says the one thing that matters now, and the button under it fixes it.
            val (headline, detail) = when {
                !access.screen -> "Not flying yet" to "Wingman can't read your chats until you turn on its accessibility service."
                s.settings.enabledPackages.isEmpty() -> "No apps turned on" to "Choose the messaging apps Wingman should help in."
                s.settings.paused -> "Standing by" to "Nothing is being read or remembered."
                s.provider == null -> "Needs a brain" to "Add an AI provider to get replies. Groq and Gemini both have free keys."
                else -> "On your wing" to "Open a chat in ${watching(s.settings)}, tap the W, and pick a reply."
            }
            Text(headline, Modifier.padding(top = Space.edge).semantics { heading() }, style = Type.hero)
            Text(detail, Modifier.padding(top = Space.snug, bottom = Space.edge), style = Type.body, color = c.muted)
            when {
                !access.screen -> PrimaryButton("Turn it on", Modifier.fillMaxWidth()) { SystemAccess.openAccessibility(context) }
                s.settings.enabledPackages.isEmpty() -> PrimaryButton("Choose apps", Modifier.fillMaxWidth(), onClick = onSettings)
                s.provider == null && !s.settings.paused -> PrimaryButton("Add a provider", Modifier.fillMaxWidth(), onClick = onProviders)
            }
            // The same switch in the same place, whether Wingman is working or resting.
            if (access.screen && s.settings.enabledPackages.isNotEmpty()) {
                Group(if (s.provider == null && !s.settings.paused) Modifier.padding(top = Space.snug) else Modifier) {
                    SwitchRow("Help me in chats", !s.settings.paused, detail = s.provider?.let { "Replies by $it" }) { pause(!it) }
                    if (!access.notifications) { Rule(); LinkRow("Notification access is off", detail = "Messages that arrive while a chat is closed won't be remembered") { SystemAccess.openNotifications(context) } }
                }
            }

            // Finishing the setup comes first. After that there is room for news about Wingman itself.
            if (access.screen && s.settings.enabledPackages.isNotEmpty()) news()

            if (s.recent.isEmpty()) {
                // Until there are chats to list, show what a tap on the button looks like.
                SectionTitle("How it looks in a chat")
                Text("Running late?", Modifier.padding(bottom = Space.snug).pane(Soft.reply).padding(horizontal = Space.inset, vertical = Space.snug), style = Type.body)
                // The button is dark glass whatever the theme, so its text is too.
                WingmanTheme(ThemeMode.DARK) { LineSample(listOf("5 more minutes, promise", "Start without me", "Define late")) }
            } else {
                SectionTitle("Recent chats") { TextAction("See all", strong = true, onClick = onChats) }
                Group { s.recent.forEachIndexed { i, chat -> if (i > 0) Rule(); ChatRow(chat) { onChat(chat.id) } } }
            }
            Credit(Modifier.align(Alignment.CenterHorizontally)) { SystemAccess.openWeb(context, "https://hakkan.is-a.dev") }
        } }
    }
}

/** Who made this. The whole line can be tapped, the name looks like the link it is. */
@Composable
private fun Credit(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalWing.current
    val line = buildAnnotatedString {
        append("Made with ")
        withStyle(SpanStyle(color = c.accentText)) { append("\u2665\uFE0E") }
        append(" by ")
        withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)) { append("Hakkan") }
    }
    Box(
        modifier.padding(top = Space.edge).heightIn(min = 48.dp).clip(Soft.pill).clickable(onClickLabel = "Open Hakkan's website", role = Role.Button, onClick = onClick).padding(horizontal = Space.base),
        contentAlignment = Alignment.Center,
    ) { Text(line, Modifier.semantics { contentDescription = "Made with love by Hakkan" }, style = Type.small, color = c.muted) }
}

/** Everything from the top, except the last thing, which stands at the bottom of the page when there is room. */
private val LastAtBottom = object : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var y = 0
        sizes.forEachIndexed { i, h -> outPositions[i] = if (i == sizes.lastIndex) maxOf(y, totalSize - h) else y; y += h }
    }
}

private fun watching(s: Settings) = SUPPORTED_APPS.filter { (_, p) -> s.enabledPackages.containsAll(p) }.map { it.first }.let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " or " + it.last() else it.firstOrNull() ?: "WhatsApp" }
