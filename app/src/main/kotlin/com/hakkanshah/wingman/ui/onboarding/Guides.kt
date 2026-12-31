package com.hakkanshah.wingman.ui.onboarding

import com.hakkanshah.wingman.ui.components.Icons
import androidx.compose.material3.Icon
import androidx.compose.animation.core.LinearEasing
import com.hakkanshah.wingman.ui.theme.Flare
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.spring
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.graphics.Brush
import com.hakkanshah.wingman.ui.brand.AppLogo
import com.hakkanshah.wingman.core.model.Platform
import androidx.compose.animation.AnimatedContent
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
/** A chat with the button beside it. */
data class ChatShot(override val caption: String) : Shot

object Guides {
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
        ChatShot("The W now sits beside your chat"),
    )
}

private val PHONE_W = 256.dp
private val PHONE_H = 212.dp
private val BAR = 46.dp
private val ROW = 44.dp

/** A small phone that acts out the steps in a loop, with a finger to follow and one numbered line of text. */
@Composable
fun Guide(shots: List<Shot>, modifier: Modifier = Modifier, size: Float = 1f) {
    // The whole drawing grows on roomy screens. It is laid out in fixed sizes, so scaling its density is enough.
    val d = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val scale = with(d) { minOf(window.width.toDp() / 330.dp, window.height.toDp() / 640.dp) }.coerceIn(1f, 1.14f) * size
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
        Box(Modifier.size(PHONE_W, PHONE_H).clip(RoundedCornerShape(26.dp)).background(c.raised).border(1.5.dp, Brush.linearGradient(listOf(c.text.copy(alpha = .75f), c.text.copy(alpha = .22f), c.text.copy(alpha = .5f))), RoundedCornerShape(26.dp))) {
            AnimatedContent(
                shot, Modifier.fillMaxSize().padding(1.5.dp),
                transitionSpec = { slideInHorizontally(tween(Motion.STANDARD, easing = Motion.level)) { it / 4 } + fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) },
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
                        // The page behind the question, further back.
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = .4f }) { SettingsPage("Wingman", listOf("Allow access"), null, 0, true) }
                        Column(Modifier.fillMaxWidth().padding(12.dp).clip(Soft.reply).background(c.card).border(1.dp, c.line, Soft.reply).padding(14.dp)) {
                            Mini(s.question, c.text, Type.strong)
                            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.End, Alignment.CenterVertically) {
                                Mini("Deny", c.muted, modifier = Modifier.padding(end = 14.dp))
                                Box(Modifier.clip(Soft.pill).background(if (live && tapped) c.accent else c.raised).padding(horizontal = 16.dp, vertical = 9.dp)) { Mini(s.button, if (live && tapped) c.onAccent else c.text, Type.strong) }
                            }
                        }
                    }
                    is ChatShot -> ChatPage()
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
    is ListShot -> (if (s.switch) 222.dp else 226.dp) to BAR + ROW * s.target + ROW / 2 + (if (s.switch) 10.dp else 0.dp)
    is MenuShot -> if (s.open) 196.dp to 58.dp else 234.dp to 24.dp
    is DialogShot -> 216.dp to 190.dp
    is ChatShot -> null
}

/** The same fingertip as in the films: it glides to its place, dips, and rings run out from it. */
@Composable
private fun Finger(at: Pair<Dp, Dp>?, down: Boolean) {
    val x by animateDpAsState(at?.first ?: 150.dp, tween(750, easing = Motion.level), label = "x")
    val y by animateDpAsState(at?.second ?: (PHONE_H + 30.dp), tween(750, easing = Motion.level), label = "y")
    val touch by animateFloatAsState(if (down && at != null) 1f else 0f, tween(if (down) 620 else 0, easing = LinearEasing), label = "touch")
    Canvas(Modifier.fillMaxSize()) {
        val at = Offset(x.toPx(), y.toPx())
        if (touch > 0f && touch < 1f) {
            drawCircle(Flare, (10f + 24f * touch).dp.toPx(), at, (1f - touch) * .45f)
            drawCircle(Flare, (10f + 34f * touch).dp.toPx(), at, (1f - touch) * .7f, style = Stroke(1.5.dp.toPx()))
        }
        val r = (11f - 2.4f * sin(PI.toFloat() * touch)).dp.toPx()
        drawCircle(Color.Black, r + 1.5.dp.toPx(), at + Offset(0f, 2.dp.toPx()), .22f)
        drawCircle(Color.White, r, at)
        drawCircle(Color.Black, r, at, .25f, style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun SettingsPage(title: String, rows: List<String>, lit: Int?, switchAt: Int?, on: Boolean, dots: Boolean = false) {
    val c = LocalWing.current
    Column(Modifier.fillMaxSize().background(c.ground)) {
        Row(Modifier.fillMaxWidth().height(BAR).background(c.raised).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Mini(title, c.text, Type.strong, Modifier.weight(1f))
            if (dots) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { repeat(3) { Box(Modifier.size(4.dp).background(c.text, CircleShape)) } }
        }
        rows.forEachIndexed { i, r ->
            val glow by animateFloatAsState(if (lit == i && switchAt == null) .24f else 0f, tween(Motion.STANDARD), label = "row")
            Row(Modifier.fillMaxWidth().height(ROW).drawBehind { drawRect(c.accent, alpha = glow) }.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (switchAt != i) if ("Wingman" in r) AppTile(24.dp) else Box(Modifier.size(24.dp).background(c.raised, CircleShape))
                Mini(r, if ("Wingman" in r || switchAt == i || lit == i) c.text else c.muted, modifier = Modifier.weight(1f))
                if (switchAt == i) SoftSwitch(on)
            }
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        }
        // The rest of such a page is a picture of the app and a few lines about it.
        if (switchAt != null) Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            AppTile(56.dp)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { listOf(1f, .9f, .6f).forEach { Box(Modifier.fillMaxWidth(it).height(7.dp).clip(Soft.pill).background(c.raised)) } }
        }
        else repeat(4 - rows.size) {
            Row(Modifier.fillMaxWidth().height(ROW).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).background(c.raised, CircleShape))
                Box(Modifier.width(if (it % 2 == 0) 96.dp else 72.dp).height(7.dp).clip(Soft.pill).background(c.raised))
            }
        }
    }
}

@Composable
private fun AppTile(size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * .28f)).background(Ink), Alignment.Center) { Image(painterResource(R.drawable.w_front), null, Modifier.size(size * .74f)) }

@Composable
private fun ChatPage() {
    val c = LocalWing.current
    Box(Modifier.fillMaxSize().background(c.ground).padding(12.dp)) {
        Box(Modifier.clip(Soft.pill).background(c.raised).padding(horizontal = 14.dp, vertical = 8.dp)) { Mini("Running late?", c.text) }
        Box(Modifier.align(Alignment.TopEnd).offset(y = 62.dp).size(46.dp).clip(Soft.pill).background(Ink).border(1.dp, c.muted, Soft.pill), Alignment.Center) { Image(painterResource(R.drawable.w_front), null, Modifier.size(32.dp)) }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp).clip(Soft.pill).background(c.raised).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Mini("Message", c.muted) }
    }
}

/** Text inside the drawing. It keeps its size when the system font grows, like the rest of the picture. */
@Composable
private fun Mini(text: String, color: Color, style: TextStyle = Type.body, modifier: Modifier = Modifier) {
    val size = with(LocalDensity.current) { 13.dp.toSp() }
    val line = with(LocalDensity.current) { 18.dp.toSp() }
    Text(text, modifier, style = style.copy(fontSize = size, lineHeight = line), color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The supported apps side by side. Each comes forward and gets a tick as it is switched on. */
@Composable
fun AppFormation(on: List<Pair<Platform, Boolean>>, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(vertical = Space.base).clearAndSetSemantics {}, Arrangement.spacedBy(Space.base, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    val c = LocalWing.current
    val idle = clock(4200, .25f)
    on.forEachIndexed { i, (app, lit) ->
        val up by animateFloatAsState(if (lit) 1f else 0f, spring(dampingRatio = .6f, stiffness = 320f), label = app.id)
        // They fly side by side, each a moment behind the one before it, and the ones that are on move more.
        Box(Modifier.graphicsLayer {
            val wave = sin(2 * PI.toFloat() * (idle.value - i * .16f))
            translationY = ((1f - up) * 10f + wave * (2f + 3f * up)).dp.toPx(); rotationZ = wave * 2.2f * up
            scaleX = .8f + .2f * up; scaleY = scaleX
        }) {
            AppLogo(app, 84.dp)
            Box(Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).graphicsLayer { scaleX = up.coerceAtLeast(0f); scaleY = scaleX }.size(30.dp).background(c.ground, CircleShape).padding(3.dp).background(c.accent, CircleShape), Alignment.Center) {
                Icon(Icons.Check, null, Modifier.size(15.dp), tint = c.onAccent)
            }
        }
    }
}
