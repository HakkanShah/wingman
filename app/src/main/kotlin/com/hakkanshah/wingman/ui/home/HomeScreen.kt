package com.hakkanshah.wingman.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.ui.brand.Attention
import com.hakkanshah.wingman.ui.brand.Emblem3D
import com.hakkanshah.wingman.ui.brand.Reply3D
import com.hakkanshah.wingman.ui.brand.noticedBy
import com.hakkanshah.wingman.ui.components.SoftSwitch
import com.hakkanshah.wingman.ui.components.bleed
import com.hakkanshah.wingman.ui.components.belowTop
import com.hakkanshah.wingman.ui.components.pageEnds
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.data.SoundStyle
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.ui.theme.WingmanTheme
import com.hakkanshah.wingman.ui.components.pane
import com.hakkanshah.wingman.ui.components.TopAction
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import com.hakkanshah.wingman.ui.theme.Soft
import androidx.compose.foundation.clickable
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
import com.hakkanshah.wingman.overlay.LineSample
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
    val state = combine(store.settings, providers.providers, db.conversations().list("", null, 500)) { s, p, c ->
        HomeState(s, p.firstOrNull { it.usable }?.id?.label, c.filter { it.messageCount > 0 }, true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())

    fun pause(on: Boolean) = viewModelScope.launch { store.update { it.copy(paused = on) } }
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel(), onSearch: () -> Unit, onChat: (Long) -> Unit, onProviders: () -> Unit, onSettings: () -> Unit, onUpdate: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    HomeLayout(s, rememberAccess(), vm::pause, onSearch, onChat, onProviders, onSettings) { UpdateCard(onUpdate) }
}

/** The mark over a warm light, and the chats on a sheet below it that slides up over both. */
@Composable
fun HomeLayout(s: HomeState, access: Access, pause: (Boolean) -> Unit, onSearch: () -> Unit, onChat: (Long) -> Unit, onProviders: () -> Unit, onSettings: () -> Unit, news: @Composable () -> Unit = {}) {
    val c = LocalWing.current
    val context = LocalContext.current
    val list = rememberLazyListState()
    val attention = remember { Attention() }
    val covered by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    var app by rememberSaveable { mutableStateOf<Platform?>(null) }
    val apps = remember(s.recent) { s.recent.map { it.platform }.distinct().sorted() }
    val shown = remember(s.recent, app, apps) { if (app in apps) s.recent.filter { it.platform == app } else s.recent }
    val ready = access.screen && s.settings.enabledPackages.isNotEmpty()
    Box(Modifier.fillMaxSize().background(c.sheet).noticedBy(attention)) {
        if (s.loaded) LazyColumn(Modifier.fillMaxSize(), list, pageEnds(0.dp).let { PaddingValues(bottom = it.calculateBottomPadding()) }) {
            item(contentType = "top") { Top(s, access, ready, attention, { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else 0 }, pause, onSearch, onProviders, onSettings) }
            item(contentType = "news") {
                Column(Modifier.padding(horizontal = Space.edge)) {
                    if (ready && !access.notifications && !s.settings.paused) LinkRow("Notification access is off", detail = "Messages that arrive while a chat is closed won't be remembered", icon = Icons.Bell) { SystemAccess.openNotifications(context) }
                    // Finishing the setup comes first. After that there is room for news about Wingman itself.
                    if (ready) news()
                    if (s.recent.isEmpty()) Sample()
                }
            }
            if (apps.size > 1) item(contentType = "apps") { AppFilter(apps, app.takeIf { it in apps }) { app = it } }
            items(shown, { it.id }, { "chat" }) { chat -> Box(Modifier.animateItem().padding(horizontal = Space.edge)) { ChatRow(chat) { onChat(chat.id) } } }
            item(contentType = "credit") { Box(Modifier.fillMaxWidth(), Alignment.Center) { Credit { SystemAccess.openWeb(context, "https://hakkan.is-a.dev") } } }
        }
        TopCover(c.sheet, covered)
    }
}

@Composable
private fun Top(s: HomeState, access: Access, ready: Boolean, attention: Attention, scrolled: () -> Int, pause: (Boolean) -> Unit, onSearch: () -> Unit, onProviders: () -> Unit, onSettings: () -> Unit) {
    val c = LocalWing.current
    val context = LocalContext.current
    // The headline says the one thing that matters now, and what stands under it fixes it.
    val (headline, detail) = when {
        !access.screen -> "Not flying yet" to "Wingman can't read your chats until you turn on its accessibility service."
        s.settings.enabledPackages.isEmpty() -> "No apps yet" to "Choose the messaging apps Wingman should help in."
        s.settings.paused -> "Standing by" to "Nothing is being read or remembered"
        s.provider == null -> "Needs a brain" to "Add an AI provider to get replies. Groq and Gemini both have free keys."
        else -> "With you" to "${s.provider} writes, you decide"
    }
    val awake = ready && !s.settings.paused && s.provider != null
    val glow by animateFloatAsState(if (awake) 1f else .25f, tween(Motion.TRAVEL * 2, easing = Motion.level), label = "glow")
    Box(Modifier.fillMaxWidth().drawWithCache {
        val warm = Brush.radialGradient(0f to Color(if (c.dark) 0xFFB23219 else 0xFFFF8A70), .55f to Color(if (c.dark) 0xFF4A1209 else 0xFFF6C4B8).copy(alpha = if (c.dark) .8f else .55f), 1f to Color.Transparent, center = Offset(size.width * .5f, size.height * .37f), radius = size.width * .86f)
        onDrawBehind { drawRect(c.ground); drawRect(warm, alpha = glow * (.82f + .18f * attention.joy)) }
    }) {
        // Farther away than the sheet, so it moves more slowly.
        Emblem3D(awake, s.settings.haptics, s.settings.sounds != SoundStyle.OFF, attention, s.recent.firstOrNull()?.let { it.id to it.messageCount }, Modifier.align(Alignment.TopCenter).graphicsLayer { translationY = scrolled() * .45f }.belowTop().padding(top = 10.dp))
        Column(Modifier.fillMaxWidth().graphicsLayer { translationY = scrolled() * .3f }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = Space.edge).padding(top = Space.tight, bottom = CURVE + 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Wordmark(132.dp)
                Spacer(Modifier.weight(1f))
                TopAction(Icons.Search, "Search chats", onClick = onSearch)
            }
            Box(Modifier.fillMaxWidth().height(200.dp), Alignment.BottomCenter) { Reply3D(attention, Modifier.padding(bottom = 6.dp)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(headline, Modifier.weight(1f).semantics { heading() }, style = Type.hero)
                // The same switch in the same place, whether Wingman is working or resting.
                if (ready) SoftSwitch(!s.settings.paused, Modifier.bleed(12.dp).clip(Soft.pill).toggleable(!s.settings.paused, role = Role.Switch) { pause(!it) }.semantics { contentDescription = "Help me in chats" }.padding(horizontal = 12.dp, vertical = 10.dp))
            }
            Text(detail, Modifier.padding(top = 2.dp), style = Type.body, color = if (c.dark) Color(0xFFD9C9C5) else Color(0xFF4C4042))
            when {
                !access.screen -> PrimaryButton("Turn it on", Modifier.padding(top = Space.base).fillMaxWidth()) { SystemAccess.openAccessibility(context) }
                s.settings.enabledPackages.isEmpty() -> PrimaryButton("Choose apps", Modifier.padding(top = Space.base).fillMaxWidth(), onClick = onSettings)
                s.provider == null && !s.settings.paused -> PrimaryButton("Add a provider", Modifier.padding(top = Space.base).fillMaxWidth(), onClick = onProviders)
            }
        }
        SheetEdge(Modifier.align(Alignment.BottomCenter))
    }
}

private val CURVE = 32.dp

/** The round shoulders of the sheet below. */
@Composable
fun SheetEdge(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(CURVE).background(LocalWing.current.sheet, RoundedCornerShape(topStart = CURVE, topEnd = CURVE)))

@Composable
private fun AppFilter(apps: List<Platform>, on: Platform?, onPick: (Platform?) -> Unit) {
    val c = LocalWing.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp).padding(bottom = 6.dp).selectableGroup()) {
        (listOf(null) + apps).forEach { p ->
            Box(Modifier.clip(Soft.pill).selectable(p == on, role = Role.Tab) { onPick(p) }.heightIn(min = 44.dp).padding(horizontal = 10.dp), Alignment.Center) {
                Text(p?.label ?: "All", style = if (p == on) Type.badge else Type.body, color = if (p == on) c.text else c.muted)
            }
        }
    }
}

/** Until there are chats to list, what a tap on the button looks like. */
@Composable
private fun Sample() {
    Text("How it looks in a chat", Modifier.padding(bottom = Space.base).semantics { heading() }, style = Type.lead)
    Text("Running late?", Modifier.padding(bottom = Space.snug).pane(Soft.reply).padding(horizontal = Space.inset, vertical = Space.snug), style = Type.body)
    // The button is dark glass whatever the theme, so its text is too.
    WingmanTheme(ThemeMode.DARK) { LineSample(listOf("5 more minutes, promise", "Start without me", "Define late")) }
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
