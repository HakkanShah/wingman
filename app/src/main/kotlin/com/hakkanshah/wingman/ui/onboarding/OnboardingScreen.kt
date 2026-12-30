package com.hakkanshah.wingman.ui.onboarding

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import com.hakkanshah.wingman.ui.components.underTitle
import com.hakkanshah.wingman.ui.components.inset
import com.hakkanshah.wingman.ui.components.RoundAction
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.brand.AppLogo
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.ui.components.backdrop
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.remember
import androidx.compose.animation.slideOutHorizontally
import com.hakkanshah.wingman.ui.components.Group
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.brand.Wordmark
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.SwitchRow
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.rememberAccess
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Apps the user can switch on. One row can cover several builds of the same app. */
val SUPPORTED_APPS = listOf(
    "WhatsApp" to setOf("com.whatsapp"),
    "WhatsApp Business" to setOf("com.whatsapp.w4b"),
    "Telegram" to setOf("org.telegram.messenger", "org.telegram.messenger.web"),
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val store: SettingsStore) : ViewModel() {
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    fun toggle(packages: Set<String>, on: Boolean) = viewModelScope.launch { store.update { it.copy(enabledPackages = if (on) it.enabledPackages + packages else it.enabledPackages - packages) } }
    fun finish(then: () -> Unit) = viewModelScope.launch { store.update { it.copy(onboarded = true) }; then() }
}

@Composable
fun OnboardingScreen(vm: OnboardingViewModel = hiltViewModel(), onDone: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    OnboardingLayout(step, settings, rememberAccess(), { step = it }, vm::toggle) { vm.finish(onDone) }
}

/** The logo that belongs to a name in [SUPPORTED_APPS]. */
fun platformOf(name: String): Platform = Platform.entries.first { it.label == name }

/** What the buttons under a step do. The buttons themselves stay where they are while the steps slide past. */
private class Doing(val action: String, val enabled: Boolean = true, val skipLabel: String? = null, val skip: () -> Unit = {}, val run: () -> Unit)

private const val STEPS = 5

@Composable
fun OnboardingLayout(step: Int, settings: Settings, access: Access, go: (Int) -> Unit, toggle: (Set<String>, Boolean) -> Unit, finish: () -> Unit) {
    val context = LocalContext.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    val unlock = step == 2 && blocked && !access.screen
    BackHandler(unlock) { blocked = false }
    val doing = when {
        step == 0 -> Doing("Get started") { go(1) }
        step == 1 -> Doing("Next", enabled = settings.enabledPackages.isNotEmpty()) { go(2) }
        unlock -> Doing("Open App info", skipLabel = "I've done this", skip = { blocked = false }) { SystemAccess.openAppInfo(context) }
        step == 2 && !access.screen -> Doing("I agree, open settings", skipLabel = "Not now", skip = { go(3) }) { SystemAccess.openAccessibility(context) }
        step == 2 -> Doing("Next") { go(3) }
        step == 3 && !access.notifications -> Doing("Open settings", skipLabel = "Not now", skip = { go(4) }) { SystemAccess.openNotifications(context) }
        step == 3 -> Doing("Next") { go(4) }
        !access.overlay -> Doing("Open settings", skipLabel = "Finish without it", skip = finish) { SystemAccess.openOverlay(context) }
        else -> Doing("Finish", run = finish)
    }
    Column(Modifier.fillMaxSize().backdrop().safeDrawingPadding()) {
        Progress(step, back = if (unlock) ({ blocked = false }) else if (step > 0) ({ go(step - 1) }) else null)
        AnimatedContent(
            step * 2 + (if (unlock) 1 else 0), Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { val on = if (targetState > initialState) 1 else -1; slideInHorizontally(tween(Motion.TRAVEL, easing = Motion.level)) { it * on } togetherWith slideOutHorizontally(tween(Motion.TRAVEL, easing = Motion.level)) { -it * on } },
            label = "step",
        ) { page -> Steps(page, settings, access, toggle) { blocked = true } }
        // Always in the same place and as wide as the page, so the thumb does not have to look for them.
        PrimaryButton(doing.action, Modifier.fillMaxWidth().padding(horizontal = Space.edge).padding(top = Space.snug), enabled = doing.enabled, onClick = doing.run)
        Box(Modifier.fillMaxWidth().padding(vertical = Space.hair).heightIn(min = 48.dp), Alignment.Center) { doing.skipLabel?.let { TextAction(it, onClick = doing.skip) } }
    }
}

@Composable
private fun Steps(page: Int, settings: Settings, access: Access, toggle: (Set<String>, Boolean) -> Unit, onBlocked: () -> Unit) {
    val context = LocalContext.current
    when (page) {
        0 -> Step("Know what to say", "Wingman remembers your chats and suggests what to write back, right inside WhatsApp and Telegram.", { ChatFilm() }) {
            Group { Point(Icons.Lock, "Your chats stay on this phone", "When you ask for a reply, recent messages and memories from that one chat go to an AI provider you choose.") }
        }
        2 -> Step("Pick your apps", "Wingman only looks at the apps you turn on here.", { AppFormation(SUPPORTED_APPS.map { (name, p) -> platformOf(name) to settings.enabledPackages.containsAll(p) }) }) {
            Group { SUPPORTED_APPS.forEachIndexed { i, (name, packages) ->
                val installed = remember { packages.any { SystemAccess.installed(context, it) } }
                if (i > 0) Rule()
                SwitchRow(name, settings.enabledPackages.containsAll(packages), detail = if (installed) null else "Not installed", enabled = installed, leading = { AppLogo(platformOf(name), 40.dp) }) { toggle(packages, it) }
            } }
        }
        4 -> Step("Let it read the chat", "This uses Android's accessibility service.", { if (access.screen) ReadingFilm(Modifier.fillMaxWidth(.86f)) else Guide(Guides.reading, size = .88f) }) {
            // Said before the user agrees, so it has to be on the page and not behind a scroll.
            Group {
                Point(Icons.Eye, "Reads your open chat", "Only in ${appNames(settings)}. Saved on this phone.")
                Rule()
                Point(Icons.Pen, "Types the reply you pick", "It never presses send.")
                Rule()
                Point(Icons.Lock, "Ignores the rest", "Passwords, one-time codes, other apps.")
            }
            if (!access.screen) Box(Modifier.fillMaxWidth(), Alignment.Center) { TextAction("Does Android say it's restricted?", strong = true, onClick = onBlocked) }
        }
        5 -> Step("Unlock the setting", "Android locks this setting for every app that wasn't installed from a store. You only need to unlock it once.", { Guide(Guides.restricted) }) {
            Note("No three dots? Try to turn Wingman on in Accessibility first, then look again.")
        }
        6 -> Step("Catch new messages", "Optional. Wingman also remembers messages that arrive while a chat is closed, only from the apps you picked.", { if (access.notifications) CatchingFilm() else Guide(Guides.notifications) }) {
            if (access.notifications) Done("Notification access is on")
        }
        else -> Step("Show the button", "This lets the W sit beside your chat. Drag it anywhere, or throw it to the bottom to hide it.", { if (access.overlay) ChatFilm() else Guide(Guides.button) }) {
            if (access.overlay) Done("Ready to show the button")
        }
    }
}

private fun appNames(s: Settings) = SUPPORTED_APPS.filter { (_, p) -> s.enabledPackages.containsAll(p) }.map { it.first }.let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " and " + it.last() else it.firstOrNull() ?: "the apps you turn on" }

/** The way back, and how far along this is. Neither moves while the steps slide. */
@Composable
private fun Progress(step: Int, back: (() -> Unit)?) = Row(Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = Space.tight).heightIn(min = 44.dp), Arrangement.spacedBy(Space.base), Alignment.CenterVertically) {
    val c = LocalWing.current
    if (back != null) RoundAction(Icons.Back, "Back", onClick = back) else Wordmark(112.dp)
    Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Step ${step + 1} of $STEPS" }, Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) { i ->
            val done by animateFloatAsState(if (i <= step) 1f else 0f, tween(Motion.TRAVEL, easing = Motion.level), label = "progress")
            Box(Modifier.weight(1f).height(5.dp).clip(Soft.pill).background(c.text.copy(alpha = .14f)).drawBehind { drawRoundRect(c.accent, size = size.copy(width = size.width * done), cornerRadius = CornerRadius(size.height)) })
        }
    }
}

/** One fact about what Wingman does, with a sign to find it by. */
@Composable
private fun Point(icon: ImageVector, title: String, text: String) = Row(Modifier.fillMaxWidth().inset().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    val c = LocalWing.current
    Box(Modifier.size(40.dp).clip(Soft.pill).background(c.well), Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = c.accentText) }
    Column(Modifier.weight(1f).padding(start = 14.dp)) {
        Text(title, style = Type.strong)
        Text(text, Modifier.padding(top = 2.dp), style = Type.small, color = c.muted)
    }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.fillMaxWidth(), style = Type.small, color = LocalWing.current.muted, textAlign = TextAlign.Center)

@Composable
private fun Done(text: String) = Group {
    Row(Modifier.fillMaxWidth().inset().padding(vertical = Space.base), verticalAlignment = Alignment.CenterVertically) {
        val c = LocalWing.current
        Box(Modifier.size(40.dp).clip(Soft.pill).background(c.accent), Alignment.Center) { Icon(Icons.Check, null, Modifier.size(20.dp), tint = c.onAccent) }
        Text(text, Modifier.padding(start = 14.dp), style = Type.strong)
    }
}

/** The words are always at the top, what there is to do or read stands at the bottom, and the picture has the room between. Small screens scroll. */
@Composable
private fun Step(title: String, lead: String, picture: @Composable () -> Unit, last: @Composable () -> Unit = {}) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().underTitle { scroll.value }.verticalScroll(scroll).padding(horizontal = Space.edge), Arrangement.SpaceBetween) {
        Column {
            Text(title, Modifier.padding(top = Space.base, bottom = Space.tight).semantics { heading() }, style = Type.hero)
            Text(lead, Modifier.padding(bottom = Space.base), style = Type.body, color = LocalWing.current.muted)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = Space.snug), Alignment.Center) { picture() }
        Column(Modifier.padding(bottom = Space.tight)) { last() }
    }
}
