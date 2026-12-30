package com.hakkanshah.wingman.ui.onboarding

import com.hakkanshah.wingman.ui.components.Group
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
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
import com.hakkanshah.wingman.ui.components.ButtonRow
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

@Composable
fun OnboardingLayout(step: Int, settings: Settings, access: Access, go: (Int) -> Unit, toggle: (Set<String>, Boolean) -> Unit, finish: () -> Unit) {
    val context = LocalContext.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    AnimatedContent(
        step, Modifier.fillMaxSize().background(LocalWing.current.ground),
        transitionSpec = { slideInHorizontally(tween(Motion.STANDARD, easing = Motion.level)) { if (targetState > initialState) it / 4 else -it / 4 } + fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) },
        label = "step",
    ) { s ->
        when (s) {
            0 -> Step("Know what to say", "Next", { go(1) }, showName = true, guide = { Guide(Guides.hello) }) {
                Lead("Wingman remembers your chats and suggests what to write back, right inside WhatsApp and Telegram.")
                Lead("Your chats stay on this phone. When you ask for a reply, recent messages and memories from that one chat go to an AI provider you choose.")
            }
            1 -> Step("Pick your apps", "Next", { go(2) }, enabled = settings.enabledPackages.isNotEmpty(), back = { go(0) }, guide = { AppFormation(SUPPORTED_APPS.map { (name, p) -> name to settings.enabledPackages.containsAll(p) }, Modifier.padding(vertical = Space.wide)) }) {
                Lead("Wingman only looks at the apps you turn on here.")
                Group { SUPPORTED_APPS.forEachIndexed { i, (name, packages) ->
                    val installed = packages.any { SystemAccess.installed(context, it) }
                    if (i > 0) Rule()
                    SwitchRow(name, settings.enabledPackages.containsAll(packages), detail = if (installed) null else "Not installed", enabled = installed) { toggle(packages, it) }
                } }
            }
            2 -> if (blocked && !access.screen) Step("Unlock the setting", "Open App info", { SystemAccess.openAppInfo(context) }, skip = { blocked = false }, skipLabel = "I've done this", guide = { Guide(Guides.restricted) }) {
                Lead("Android locks this setting for every app that wasn't installed from a store. You only need to unlock it once.")
                Note("No three dots? Try to turn Wingman on in Accessibility first, then look again.")
            } else Step("Let it read the chat", if (access.screen) "Next" else "I agree, open settings", { if (access.screen) go(3) else SystemAccess.openAccessibility(context) }, back = { go(1) }, skip = if (access.screen) null else ({ go(3) }), guide = { if (!access.screen) Guide(Guides.reading) }) {
                Lead("Wingman uses Android's accessibility service to read the messages on screen in ${appNames(settings)}, save them on this phone, and type the reply you pick.")
                Lead("It never presses send. It ignores passwords, one-time codes and every other app.")
                if (access.screen) Done("Screen reading is on") else TextAction("Does Android say it's restricted?", strong = true) { blocked = true }
            }
            3 -> Step("Catch new messages", if (access.notifications) "Next" else "Open settings", { if (access.notifications) go(4) else SystemAccess.openNotifications(context) }, back = { go(2) }, skip = if (access.notifications) null else ({ go(4) }), guide = { if (!access.notifications) Guide(Guides.notifications) }) {
                Lead("Optional. Wingman also remembers messages that arrive while a chat is closed, only from the apps you picked.")
                if (access.notifications) Done("Notification access is on")
            }
            else -> Step("Show the button", if (access.overlay) "Finish" else "Open settings", { if (access.overlay) finish() else SystemAccess.openOverlay(context) }, back = { go(3) }, skip = if (access.overlay) null else finish, skipLabel = "Finish without it", guide = { Guide(if (access.overlay) Guides.hello else Guides.button) }) {
                Lead("This lets the W sit beside your chat. Drag it anywhere, or throw it to the bottom to hide it.")
                if (access.overlay) Done("Ready to show the button")
            }
        }
    }
}

private fun appNames(s: Settings) = SUPPORTED_APPS.filter { (_, p) -> s.enabledPackages.containsAll(p) }.map { it.first }.let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " and " + it.last() else it.firstOrNull() ?: "the apps you turn on" }

@Composable private fun Lead(text: String) = Text(text, Modifier.padding(bottom = Space.base), style = Type.body)
@Composable private fun Note(text: String) = Text(text, Modifier.padding(bottom = Space.snug), style = Type.small, color = LocalWing.current.muted)
@Composable private fun Done(text: String) = Text(text, style = Type.strong, color = LocalWing.current.accentText)

@Composable
private fun Step(title: String, action: String, onAction: () -> Unit, enabled: Boolean = true, back: (() -> Unit)? = null, skip: (() -> Unit)? = null, skipLabel: String = "Not now", showName: Boolean = false, guide: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Space.edge)) {
        if (showName) Wordmark(132.dp, Modifier.padding(top = Space.base))
        // The guide takes the upper part and the words sit at the bottom, near the button. Small screens scroll.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.SpaceBetween) {
            Spacer(Modifier)
            Box(Modifier.padding(top = Space.edge)) { guide() }
            Column {
                Text(title, Modifier.padding(top = Space.edge, bottom = Space.snug).semantics { heading() }, style = Type.hero)
                content()
            }
        }
        ButtonRow(Modifier.fillMaxWidth().padding(vertical = Space.edge)) {
            PrimaryButton(action, enabled = enabled, onClick = onAction)
            if (skip != null) TextAction(skipLabel, onClick = skip)
            if (back != null && skip == null) TextAction("Back", onClick = back)
        }
    }
}
