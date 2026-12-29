package com.hakkanshah.wingman.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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

@Composable
fun OnboardingLayout(step: Int, settings: Settings, access: Access, go: (Int) -> Unit, toggle: (Set<String>, Boolean) -> Unit, finish: () -> Unit) {
    val context = LocalContext.current
    AnimatedContent(
        step, Modifier.fillMaxSize().background(LocalWing.current.ground),
        transitionSpec = { slideInHorizontally(tween(Motion.STANDARD, easing = Motion.level)) { if (targetState > initialState) it / 4 else -it / 4 } + fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) },
        label = "step",
    ) { s ->
        when (s) {
            0 -> Step("Know what to say", "Next", { go(1) }, showName = true) {
                Lead("Wingman remembers your chats and suggests what to write back, right inside WhatsApp and Telegram. You pick a reply, change it if you like, and send it yourself.")
                Lead("Your chats stay on this phone. When you ask for a reply, the recent messages and what Wingman remembers about that chat go to an AI provider you choose. Nothing goes anywhere until you ask.")
            }
            1 -> Step("Pick your apps", "Next", { go(2) }, enabled = settings.enabledPackages.isNotEmpty(), back = { go(0) }) {
                Lead("Wingman only looks at the apps you turn on here.")
                SUPPORTED_APPS.forEach { (name, packages) ->
                    val installed = packages.any { SystemAccess.installed(context, it) }
                    Rule()
                    SwitchRow(name, settings.enabledPackages.containsAll(packages), detail = if (installed) null else "Not installed", enabled = installed) { toggle(packages, it) }
                }
                Rule()
            }
            2 -> Step("Let it read the chat", if (access.screen) "Next" else "I agree, open settings", { if (access.screen) go(3) else SystemAccess.openAccessibility(context) }, back = { go(1) }, skip = if (access.screen) null else ({ go(3) })) {
                Lead("Wingman uses Android's accessibility service to read the messages on screen in ${appNames(settings)}, save them on this phone, and type the reply you pick into the message box.")
                Lead("It never presses send. It never reads password fields, and it ignores one-time codes and every other app.")
                if (access.screen) Done("Screen reading is on") else {
                    Note("In the settings screen, open “Wingman reply assistant” under downloaded apps and turn it on.")
                    Note("If Android says the setting is restricted: open App info, tap the three dots in the corner, choose “Allow restricted settings”, then come back. Android asks this for every app installed from a file.")
                    TextAction("Open App info", strong = true) { SystemAccess.openAppInfo(context) }
                }
            }
            3 -> Step("Catch new messages", if (access.notifications) "Next" else "Open settings", { if (access.notifications) go(4) else SystemAccess.openNotifications(context) }, back = { go(2) }, skip = if (access.notifications) null else ({ go(4) })) {
                Lead("With notification access, Wingman also remembers messages that arrive while a chat is closed. It keeps notifications from the apps you picked and ignores the rest.")
                Lead("This one is optional.")
                if (access.notifications) Done("Notification access is on")
            }
            else -> Step("Show the button", if (access.overlay) "Finish" else "Open settings", { if (access.overlay) finish() else SystemAccess.openOverlay(context) }, back = { go(3) }, skip = if (access.overlay) null else finish, skipLabel = "Finish without it") {
                Lead("Allow Wingman to display over other apps so its button can sit beside your chat. You can drag it anywhere, or throw it to the bottom to hide it.")
                Lead("Without this, Wingman shows the button through the accessibility service, which some phones handle less smoothly.")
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
private fun Step(title: String, action: String, onAction: () -> Unit, enabled: Boolean = true, back: (() -> Unit)? = null, skip: (() -> Unit)? = null, skipLabel: String = "Not now", showName: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Space.edge)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.Bottom) {
            if (showName) Wordmark(150.dp, Modifier.padding(top = Space.wide, bottom = 90.dp))
            Text(title.uppercase(), Modifier.padding(top = Space.wide, bottom = Space.edge).semantics { heading() }, style = Type.hero)
            content()
        }
        Row(Modifier.fillMaxWidth().padding(vertical = Space.edge), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.edge)) {
            PrimaryButton(action, enabled = enabled, onClick = onAction)
            if (skip != null) TextAction(skipLabel, onClick = skip)
            if (back != null && skip == null) TextAction("Back", onClick = back)
        }
    }
}
