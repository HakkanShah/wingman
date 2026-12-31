package com.hakkanshah.wingman.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.LocalBar
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.theme.Type

/** The three places of the app. Everything else is one step away from one of them. */
enum class Place(val label: String, val icon: ImageVector) { CHATS("Chats", Icons.Chat), STYLE("Style", Icons.Pen), SETTINGS("Settings", Icons.Settings) }

@Composable
fun MainScreen(content: @Composable (Place, go: (Place) -> Unit) -> Unit) {
    var place by rememberSaveable { mutableStateOf(Place.CHATS) }
    BackHandler(place != Place.CHATS) { place = Place.CHATS }
    MainLayout(place, { place = it }) { content(it) { to -> place = to } }
}

@Composable
fun MainLayout(place: Place, onPlace: (Place) -> Unit, content: @Composable (Place) -> Unit) {
    val c = LocalWing.current
    // Each place keeps how far it was scrolled while another one is open.
    val kept = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(c.ground)) {
        CompositionLocalProvider(LocalBar provides 72.dp) {
            AnimatedContent(place, transitionSpec = { fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) }, label = "place") { at -> kept.SaveableStateProvider(at) { content(at) } }
        }
        val under = if (place == Place.SETTINGS) c.ground else c.sheet
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(128.dp).background(Brush.verticalGradient(0f to under.copy(alpha = 0f), .75f to under)))
        GlassBar(place, onPlace)
    }
}

/** Dark glass that floats over the page. The open place is the red drop with its name on it. */
@Composable
private fun BoxScope.GlassBar(place: Place, onPlace: (Place) -> Unit) {
    val c = LocalWing.current
    val (top, bottom) = if (c.dark) Color(0xFF45454B) to Color(0xFF29292D) else Color(0xFFFBFBFD) to Color(0xFFE6E6EB)
    val rim = if (c.dark) listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .07f)) else listOf(Color.White, Color.Black.copy(alpha = .10f))
    Row(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp).shadow(18.dp, Soft.pill, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(Soft.pill).background(Brush.verticalGradient(listOf(top, bottom))).border(1.dp, Brush.verticalGradient(rim), Soft.pill).padding(6.dp).selectableGroup(),
        Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
    ) {
        Place.entries.forEach { p ->
            val on = p == place
            val fill by animateColorAsState(if (on) c.accent else c.accent.copy(alpha = 0f), tween(Motion.STANDARD), label = "drop")
            val ink by animateColorAsState(if (on) c.onAccent else if (c.dark) Color(0xFFD2D2D7) else Color(0xFF45454A), tween(Motion.STANDARD), label = "ink")
            Row(
                Modifier.clip(Soft.pill).drawBehind { drawRect(fill) }.selectable(on, role = Role.Tab) { onPlace(p) }.semantics { contentDescription = p.label }
                    .height(50.dp).widthIn(min = 62.dp).padding(horizontal = 18.dp),
                Arrangement.Center, Alignment.CenterVertically,
            ) {
                Icon(p.icon, null, Modifier.size(24.dp), tint = ink)
                AnimatedVisibility(on, enter = expandHorizontally(tween(Motion.STANDARD, easing = Motion.level)) + fadeIn(tween(Motion.STANDARD)), exit = shrinkHorizontally(tween(Motion.STANDARD, easing = Motion.level)) + fadeOut(tween(90))) {
                    Text(p.label, Modifier.padding(start = 9.dp), style = Type.badge, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** Keeps the clock and the battery readable once a list has moved up behind them. */
@Composable
fun BoxScope.TopCover(color: Color, shown: Boolean) {
    AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(Motion.QUICK)), exit = fadeOut(tween(Motion.QUICK))) {
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).background(color))
    }
}
