package com.hakkanshah.wingman.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.ui.components.SoftSwitch
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.theme.Ink
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import kotlinx.coroutines.delay

/** Null plays the guides. A number holds that shot after its tap, for tests. */
val LocalHeldShot = staticCompositionLocalOf<Int?> { null }

/** One moment of a guide: what the little phone shows, what gets tapped, and the words underneath. */
sealed interface Shot { val caption: String }

/** A settings list. [target] is the row to tap, and [switch] puts a switch there that the tap turns on. */
data class ListShot(override val caption: String, val title: String, val rows: List<String>, val target: Int, val switch: Boolean = false) : Shot
/** The three dots in the corner of a settings page, and then the menu they open. */
data class MenuShot(override val caption: String, val title: String, val rows: List<String>, val item: String, val open: Boolean) : Shot
data class DialogShot(override val caption: String, val question: String, val button: String) : Shot
/** A chat: 0 a message arrives, 1 the button is tapped, 2 the button holds a reply, 3 it is in the message box, 4 the button opens the modes. */
data class ChatShot(override val caption: String, val stage: Int) : Shot

object Guides {
    val hello = listOf(ChatShot("A message comes in", 0), ChatShot("Tap the W", 1), ChatShot("Tap the reply, or swipe up for another", 2), ChatShot("Check it and send it yourself", 3), ChatShot("Hold the W to change the mode", 4))
    val reading = listOf(
        ListShot("Tap Downloaded apps", "Accessibility", listOf("Vision", "Hearing", "Downloaded apps"), 2),
        ListShot("Choose Wingman reply assistant", "Downloaded apps", listOf("Another app", "Wingman reply assistant"), 1),
        ListShot("Turn it on", "Wingman reply assistant", listOf("Use service"), 0, switch = true),
        DialogShot("Tap Allow, then come back here", "Allow Wingman to have full control?", "Allow"),
    )
    val restricted = listOf(
        MenuShot("Tap the three dots at the top", "App info", listOf("Notifications", "Permissions", "Storage"), "Allow restricted settings", open = false),
        MenuShot("Choose Allow restricted settings", "App info", listOf("Notifications", "Permissions", "Storage"), "Allow restricted settings", open = true),
        ListShot("Go back and turn Wingman on again", "Wingman reply assistant", listOf("Use service"), 0, switch = true),
    )
    val notifications = listOf(
        ListShot("Turn on the switch for Wingman", "Notification access", listOf("Allow for Wingman"), 0, switch = true),
        DialogShot("Tap Allow, then come back here", "Allow notification access for Wingman?", "Allow"),
    )
    val button = listOf(
        ListShot("Find Wingman if you see a list", "Display over other apps", listOf("Another app", "Wingman"), 1),
        ListShot("Turn on the switch", "Wingman", listOf("Allow display over other apps"), 0, switch = true),
        ChatShot("The W now sits beside your chat", 0),
    )
}

private val PHONE_W = 256.dp
private val PHONE_H = 212.dp
private val BAR = 46.dp
private val ROW = 44.dp

/** A small phone that acts out the steps in a loop, with a finger to follow and one numbered line of text. */
@Composable
fun Guide(shots: List<Shot>, modifier: Modifier = Modifier) {
    // The whole drawing grows on roomy screens. It is laid out in fixed sizes, so scaling its density is enough.
    val d = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val scale = with(d) { minOf(window.width.toDp() / 330.dp, window.height.toDp() / 640.dp) }.coerceIn(1f, 1.3f)
    CompositionLocalProvider(LocalDensity provides Density(d.density * scale, d.fontScale / scale)) { Film(shots, modifier) }
}

@Composable
private fun Film(shots: List<Shot>, modifier: Modifier) {
    val c = LocalWing.current
    val held = LocalHeldShot.current
    var at by remember(shots) { mutableIntStateOf(held ?: 0) }
    var tapped by remember(shots) { mutableStateOf(held != null) }
    if (held == null) LaunchedEffect(shots) {
        while (true) {
            tapped = false
            delay(1100)
            tapped = true
            delay(1300)
            at = (at + 1) % shots.size
        }
    }
    val shot = shots[at]
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "How to do it. " + shots.mapIndexed { i, s -> "${i + 1}. ${s.caption}." }.joinToString(" ") },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(PHONE_W, PHONE_H).clip(RoundedCornerShape(26.dp)).background(c.raised).border(2.dp, c.text, RoundedCornerShape(26.dp))) {
            AnimatedContent(
                shot, Modifier.fillMaxSize().padding(2.dp),
                // Chat shots build on each other, so only settings pages slide.
                transitionSpec = { (if (targetState is ChatShot && initialState is ChatShot) fadeIn(tween(0)) else slideInHorizontally(tween(Motion.STANDARD, easing = Motion.level)) { it / 4 } + fadeIn(tween(Motion.QUICK))) togetherWith fadeOut(tween(if (targetState is ChatShot) 0 else Motion.QUICK)) },
                label = "shot",
            ) { s ->
                val live = s == shot
                when (s) {
                    is ListShot -> SettingsPage(s.title, s.rows, s.target.takeIf { live && tapped }, s.target.takeIf { s.switch }, live && tapped)
                    is MenuShot -> Box {
                        SettingsPage(s.title, s.rows, null, null, false, dots = true)
                        if (s.open) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(Soft.field).background(if (live && tapped) c.accent else c.card).border(1.dp, c.line, Soft.field).padding(horizontal = 12.dp, vertical = 11.dp)) { Mini(s.item, if (live && tapped) c.onAccent else c.text) }
                    }
                    is DialogShot -> Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                        Column(Modifier.fillMaxWidth().padding(12.dp).clip(Soft.reply).background(c.card).border(1.dp, c.line, Soft.reply).padding(14.dp)) {
                            Mini(s.question, c.text, Type.strong)
                            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.End, Alignment.CenterVertically) {
                                Mini("Deny", c.muted, modifier = Modifier.padding(end = 14.dp))
                                Box(Modifier.clip(Soft.pill).background(if (live && tapped) c.accent else c.raised).padding(horizontal = 16.dp, vertical = 9.dp)) { Mini(s.button, if (live && tapped) c.onAccent else c.text, Type.strong) }
                            }
                        }
                    }
                    is ChatShot -> ChatPage(s.stage)
                }
            }
            Finger(target(shot), tapped)
        }
        AnimatedContent(at to shot.caption, transitionSpec = { fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) }, label = "caption") { (i, text) ->
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Text("${i + 1}", style = Type.badge, color = c.accentText)
                Text(text, style = Type.label)
            }
        }
    }
}

private fun target(s: Shot): Pair<Dp, Dp>? = when (s) {
    is ListShot -> (if (s.switch) 214.dp else 226.dp) to BAR + ROW * s.target + ROW / 2
    is MenuShot -> if (s.open) 226.dp to 48.dp else 234.dp to 24.dp
    is DialogShot -> 224.dp to 188.dp
    is ChatShot -> when (s.stage) { 1 -> 230.dp to 96.dp; 2 -> 120.dp to 84.dp; 4 -> 214.dp to 104.dp; else -> null }
}

@Composable
private fun Finger(at: Pair<Dp, Dp>?, down: Boolean) {
    val c = LocalWing.current
    val x by animateDpAsState(at?.first ?: 150.dp, tween(650, easing = Motion.level), label = "x")
    val y by animateDpAsState(at?.second ?: (PHONE_H + 30.dp), tween(650, easing = Motion.level), label = "y")
    val press by animateFloatAsState(if (down && at != null) 1f else 0f, tween(Motion.QUICK), label = "press")
    Box(Modifier.offset { IntOffset((x - 24.dp).roundToPx(), (y - 24.dp).roundToPx()) }.size(48.dp), Alignment.Center) {
        Box(Modifier.size(46.dp).graphicsLayer { alpha = press * .35f; scaleX = .4f + press * .6f; scaleY = scaleX }.background(c.accent, CircleShape))
        Box(Modifier.size(24.dp).graphicsLayer { scaleX = 1f - press * .2f; scaleY = scaleX }.background(c.text.copy(alpha = .8f), CircleShape).border(2.dp, c.ground, CircleShape))
    }
}

@Composable
private fun SettingsPage(title: String, rows: List<String>, lit: Int?, switchAt: Int?, on: Boolean, dots: Boolean = false) {
    val c = LocalWing.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(BAR).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Mini(title, c.text, Type.strong, Modifier.weight(1f))
            if (dots) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { repeat(3) { Box(Modifier.size(4.dp).background(c.text, CircleShape)) } }
        }
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().height(ROW).background(if (lit == i && switchAt == null) c.accent.copy(alpha = .22f) else c.ground).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Mini(r, if ("Wingman" in r || switchAt == i || lit == i) c.text else c.muted, modifier = Modifier.weight(1f))
                if (switchAt == i) SoftSwitch(on)
            }
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        }
    }
}

@Composable
private fun ChatPage(stage: Int) {
    val c = LocalWing.current
    Box(Modifier.fillMaxSize().background(c.ground).padding(10.dp)) {
        Box(Modifier.clip(Soft.pill).background(c.raised).padding(horizontal = 14.dp, vertical = 8.dp)) { Mini("Running late?", c.text) }
        AnimatedVisibility(stage < 2 || stage == 3, Modifier.align(Alignment.TopEnd).offset(y = 62.dp), fadeIn(), fadeOut()) {
            Box(Modifier.size(42.dp).clip(Soft.pill).background(Ink).border(1.dp, c.muted, Soft.pill), Alignment.Center) { Image(painterResource(R.drawable.ic_mark), null, Modifier.size(23.dp)) }
        }
        if (stage == 2) Row(Modifier.align(Alignment.TopEnd).offset(y = 62.dp).height(42.dp).clip(Soft.pill).background(Ink).border(1.dp, c.muted, Soft.pill).padding(start = 16.dp, end = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Mini("5 more minutes", Color.White)
            Image(painterResource(R.drawable.ic_mark), null, Modifier.size(23.dp))
        }
        if (stage == 4) Column(Modifier.align(Alignment.TopEnd).offset(y = 38.dp).width(104.dp).clip(RoundedCornerShape(20.dp)).background(Ink).border(1.dp, c.muted, RoundedCornerShape(20.dp)).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            listOf("Short", "Funny", "Sarcastic").forEachIndexed { i, t ->
                Box(Modifier.fillMaxWidth().height(28.dp).clip(Soft.pill).background(Color.White.copy(alpha = if (i == 1) .2f else 0f)), Alignment.Center) { Mini(t, if (i == 1) c.accent else Color.White.copy(alpha = .6f)) }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp).clip(Soft.pill).background(c.raised).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (stage == 3) Mini("5 more minutes", c.text) else Mini("Message", c.muted)
        }
    }
}

/** Text inside the drawing. It keeps its size when the system font grows, like the rest of the picture. */
@Composable
private fun Mini(text: String, color: Color, style: TextStyle = Type.body, modifier: Modifier = Modifier) {
    val size = with(LocalDensity.current) { 13.dp.toSp() }
    val line = with(LocalDensity.current) { 18.dp.toSp() }
    Text(text, modifier, style = style.copy(fontSize = size, lineHeight = line), color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The supported apps side by side. Each lights up as it is switched on. */
@Composable
fun AppFormation(on: List<Pair<String, Boolean>>, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    val c = LocalWing.current
    on.forEachIndexed { i, (name, lit) ->
        val rise by animateDpAsState(if (lit) 0.dp else 18.dp, tween(Motion.STANDARD, easing = Motion.level), label = name)
        Box(Modifier.offset { IntOffset(0, (rise - (i * 12).dp + 12.dp).roundToPx()) }.size(76.dp).clip(Soft.card).background(if (lit) c.accent else c.raised), Alignment.Center) {
            Text(name.split(' ').joinToString("") { it.first().uppercase() }.let { if (it == "WB") "WB" else name.take(1) }, style = Type.title, color = if (lit) c.onAccent else c.muted)
        }
    }
}
