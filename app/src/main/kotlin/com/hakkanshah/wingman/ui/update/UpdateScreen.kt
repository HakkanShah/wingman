package com.hakkanshah.wingman.ui.update

import android.Manifest
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hakkanshah.wingman.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hakkanshah.wingman.BuildConfig
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.components.ButtonPair
import com.hakkanshah.wingman.ui.components.Group
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.Page
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.QuietButton
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.Screen
import com.hakkanshah.wingman.ui.components.SectionTitle
import com.hakkanshah.wingman.ui.components.SwitchRow
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.components.gives
import com.hakkanshah.wingman.ui.components.pane
import com.hakkanshah.wingman.ui.onboarding.clock
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.update.Stage
import com.hakkanshah.wingman.update.UpdateState
import com.hakkanshah.wingman.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(private val updater: Updater) : ViewModel() {
    val state = updater.state
    fun check() = updater.check()
    fun update() = updater.update()
    fun cancel() = updater.cancel()
    fun auto(on: Boolean) = updater.setAuto(on)
    fun answerOffer() = updater.answerOffer()
}

/** What Android lets Wingman do about its own updates. */
data class UpdateAccess(val install: Boolean, val notify: Boolean)

@Composable
fun rememberUpdateAccess(): UpdateAccess {
    val context = LocalContext.current
    fun now() = UpdateAccess(SystemAccess.mayInstall(context), SystemAccess.mayNotify(context))
    var access by remember { mutableStateOf(now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = now() }
    return access
}

/** Asks for notifications in Android's own way, and then goes on. */
@Composable
private fun rememberAsk(then: () -> Unit): () -> Unit {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then() }
    return { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else then() }
}

@Composable
fun UpdateScreen(onBack: () -> Unit, vm: UpdateViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    // Android stops showing its question after two refusals. Only then the settings are the way.
    val notify = rememberAsk {
        val canAskAgain = Build.VERSION.SDK_INT >= 33 && activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
        if (!canAskAgain && !SystemAccess.mayNotify(context)) SystemAccess.openOwnNotifications(context)
    }
    UpdateLayout(s, rememberUpdateAccess(), onBack, vm::check, vm::update, vm::cancel, vm::auto, { SystemAccess.openInstalls(context) }, notify)
}

@Composable
fun UpdateLayout(
    s: UpdateState, access: UpdateAccess, onBack: () -> Unit, onCheck: () -> Unit, onUpdate: () -> Unit, onCancel: () -> Unit,
    onAuto: (Boolean) -> Unit, onAllowInstall: () -> Unit, onAllowNotify: () -> Unit,
) = Screen("Updates", onBack) {
    val c = LocalWing.current
    val version = s.release?.version.orEmpty()
    Page {
        Emblem(s, Modifier.padding(top = Space.edge, bottom = Space.wide).align(Alignment.CenterHorizontally))
        val headline = if (s.stage == Stage.CURRENT) "You're up to date" else "Wingman $version"
        val detail = when (s.stage) {
            Stage.CURRENT -> "Version ${BuildConfig.VERSION_NAME}  ·  " + if (s.checking) "Looking for a newer one" else checked(s.checkedAt)
            Stage.AVAILABLE -> "A new version is here. Your chats and keys stay."
            Stage.DOWNLOADING -> "Getting it now. You can leave this page."
            Stage.READY -> if (access.install) "Downloaded and ready. Your chats and keys stay." else "Downloaded. Android asks you once to let Wingman install its own updates."
            Stage.INSTALLING -> "Installing. Wingman closes for a moment and opens again."
        }
        AnimatedContent(headline to detail, transitionSpec = { fadeIn(tween(Motion.STANDARD)) togetherWith fadeOut(tween(Motion.QUICK)) }, label = "words") { (h, d) ->
            Column(Modifier.fillMaxWidth().heightIn(min = 116.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(h, Modifier.semantics { heading() }, style = Type.hero, textAlign = TextAlign.Center)
                Text(d, Modifier.padding(top = Space.tight), style = Type.body, color = c.muted, textAlign = TextAlign.Center)
            }
        }
        FillingButton(s, access.install, if (s.stage == Stage.CURRENT) onCheck else onUpdate)
        // The line under the button is always there, so nothing below it moves.
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = Space.hair), contentAlignment = Alignment.Center) {
            when {
                s.problem != null -> Text(s.problem, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.small, color = c.accentText, textAlign = TextAlign.Center)
                s.stage == Stage.DOWNLOADING -> TextAction("Cancel", onClick = onCancel)
                s.release != null && s.stage != Stage.CURRENT -> Text("%.1f MB".format(s.release.size / 1e6), style = Type.small, color = c.muted)
            }
        }

        val notes = s.release?.notes.orEmpty()
        if (notes.isNotEmpty()) {
            SectionTitle("What's new" + if (s.stage == Stage.CURRENT) " in this version" else "")
            Group(Modifier.animateContentSize()) {
                Column(Modifier.padding(vertical = Space.base), Arrangement.spacedBy(Space.snug)) {
                    notes.forEach { note ->
                        Row {
                            Box(Modifier.padding(top = 7.dp, end = Space.snug).size(6.dp).drawBehind { drawCircle(c.accent) })
                            Text(note, style = Type.body)
                        }
                    }
                }
            }
        }

        SectionTitle("From now on")
        Group {
            val quiet = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            SwitchRow("Update automatically", s.auto, detail = if (quiet) "Downloads on Wi-Fi and installs while you're not using Wingman" else "Downloads on Wi-Fi, then asks you to install", onChange = onAuto)
            if (!access.install && s.auto) { Rule(); LinkRow("Allow installs", detail = "Android wants your OK once. Turn on \"Allow from this source\".", onClick = onAllowInstall) }
            if (!access.notify) { Rule(); LinkRow("Turn on notifications", detail = "To hear when a new version is out", onClick = onAllowNotify) }
        }
    }
}

private fun checked(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        at == 0L -> "Not checked yet"
        minutes < 2 -> "Checked just now"
        minutes < 60 -> "Checked $minutes minutes ago"
        minutes < 120 -> "Checked an hour ago"
        minutes < 48 * 60 -> "Checked ${minutes / 60} hours ago"
        else -> "Checked ${minutes / 1440} days ago"
    }
}

/** The mark in a glass disc. The ring around it fills during a download and circles while something is going on. */
@Composable
private fun Emblem(s: UpdateState, modifier: Modifier = Modifier) {
    val c = LocalWing.current
    val turning = s.checking || s.stage == Stage.INSTALLING
    val filled by animateFloatAsState(when (s.stage) { Stage.CURRENT, Stage.READY -> 1f; Stage.DOWNLOADING -> s.progress; else -> 0f }, tween(Motion.STANDARD, easing = Motion.level), label = "ring")
    val color by animateColorAsState(if (s.stage == Stage.CURRENT) c.text.copy(alpha = .14f) else c.accent, tween(Motion.STANDARD), label = "ring color")
    val round = if (turning) clock(1300, .2f) else null
    val breath = if (s.stage == Stage.AVAILABLE) clock(2600, .5f) else null
    Box(
        modifier.size(148.dp).drawBehind {
            val line = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
            val half = line.width / 2
            val box = Size(size.width - line.width, size.height - line.width)
            drawArc(c.line, 0f, 360f, false, Offset(half, half), box, style = line)
            if (breath != null) { val t = breath.value; drawCircle(c.accent.copy(alpha = .35f * (1 - t)), size.minDimension / 2 * (.86f + .3f * t), style = Stroke(2.dp.toPx())) }
            if (round != null) drawArc(c.accent, round.value * 360f - 90f, 80f, false, Offset(half, half), box, style = line)
            else if (filled > .001f) drawArc(color, -90f, 360f * filled, false, Offset(half, half), box, style = line)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(118.dp).pane(CircleShape), contentAlignment = Alignment.Center) { Image(painterResource(if (LocalWing.current.dark) R.drawable.w_front else R.drawable.w_day), null, Modifier.size(78.dp)) }
        // A tick on the rim says at a glance that there is nothing to do.
        val done = s.stage == Stage.CURRENT && !s.checking && s.problem == null
        val tick by animateFloatAsState(if (done) 1f else 0f, if (done) spring(dampingRatio = .6f, stiffness = 420f) else tween(Motion.QUICK), label = "tick")
        Box(
            Modifier.align(Alignment.BottomEnd).padding(6.dp).graphicsLayer { scaleX = tick; scaleY = tick; alpha = tick.coerceIn(0f, 1f) }
                .size(38.dp).background(c.ground, CircleShape).padding(4.dp).background(c.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Check, null, Modifier.size(17.dp), tint = c.onAccent) }
    }
}

/** One button for the whole way. During the download it fills up instead of being replaced by a bar. */
@Composable
private fun FillingButton(s: UpdateState, mayInstall: Boolean, onClick: () -> Unit) {
    val c = LocalWing.current
    val waiting = s.stage == Stage.INSTALLING || (s.stage == Stage.CURRENT && s.checking)
    val fill by animateFloatAsState(if (s.stage == Stage.DOWNLOADING) s.progress else 1f, tween(Motion.QUICK), label = "fill")
    val solid = s.stage == Stage.AVAILABLE || s.stage == Stage.READY
    val text by animateColorAsState(if (solid) c.onAccent else c.text, tween(Motion.QUICK), label = "label")
    val label = when (s.stage) {
        Stage.CURRENT -> if (s.checking) "Checking…" else if (s.problem != null) "Try again" else "Check for updates"
        Stage.AVAILABLE -> if (s.problem != null) "Try again" else "Update"
        Stage.DOWNLOADING -> "${(s.progress * 100).toInt()}%"
        Stage.READY -> if (mayInstall) "Install" else "Allow and install"
        Stage.INSTALLING -> "Installing…"
    }
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().gives(source).height(52.dp).pane(Soft.pill, tint = if (solid) c.accent else null)
            .drawBehind { if (s.stage == Stage.DOWNLOADING) drawRect(c.accent.copy(alpha = .6f), size = Size(size.width * fill, size.height)) }
            .clickable(source, LocalIndication.current, enabled = !waiting && s.stage != Stage.DOWNLOADING, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.strong, color = text) }
}

/** What Home says about updates: a new version, or once, the offer to have them installed by themselves. */
@Composable
fun UpdateCard(onOpen: () -> Unit, vm: UpdateViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val access = rememberUpdateAccess()
    val context = LocalContext.current
    val ask = rememberAsk { vm.answerOffer(); if (!SystemAccess.mayInstall(context)) SystemAccess.openInstalls(context) }
    UpdateCardLayout(s, access, onOpen, vm::answerOffer, ask)
}

@Composable
fun UpdateCardLayout(s: UpdateState, access: UpdateAccess, onOpen: () -> Unit, onLater: () -> Unit, onAllow: () -> Unit) {
    val c = LocalWing.current
    val offer = !s.offered && !(access.install && access.notify)
    val new = s.stage != Stage.CURRENT
    AnimatedVisibility(offer || new, enter = expandVertically(tween(Motion.STANDARD, easing = Motion.level)) + fadeIn(tween(Motion.STANDARD)), exit = shrinkVertically(tween(Motion.STANDARD, easing = Motion.level)) + fadeOut(tween(Motion.QUICK))) {
        Column {
            Spacer(Modifier.height(Space.snug))
            Group {
                if (new) LinkRow(
                    "Wingman ${s.release?.version.orEmpty()} is here",
                    detail = when (s.stage) { Stage.DOWNLOADING -> "Downloading, ${(s.progress * 100).toInt()}%"; Stage.INSTALLING -> "Installing"; Stage.READY -> "Downloaded. Tap to install."; else -> "Tap to see what's new and update" }, onClick = onOpen,
                )
                else Column(Modifier.padding(vertical = Space.base)) {
                    Text("Keep Wingman fresh", style = Type.lead)
                    Text("New versions can install by themselves. Android asks for your OK once.", Modifier.padding(top = Space.hair, bottom = Space.base), style = Type.small, color = c.muted)
                    ButtonPair(first = { QuietButton("Not now", it, onClick = onLater) }, second = { PrimaryButton("Allow", it, onClick = onAllow) })
                }
            }
        }
    }
}
