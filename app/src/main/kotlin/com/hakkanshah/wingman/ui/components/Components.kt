package com.hakkanshah.wingman.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Gives way a little under the finger, so a tap is felt before anything else happens. */
@Composable
fun Modifier.gives(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed) .96f else 1f, tween(if (pressed) 70 else Motion.QUICK, easing = Motion.level), label = "press")
    return graphicsLayer { scaleX = size; scaleY = size }
}

/** Fades whichever end of a sideways row has more to show. Goes before the scroll itself. */
fun Modifier.fadingEnds(scroll: ScrollState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val w = 28.dp.toPx()
    if (scroll.canScrollBackward) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
    if (scroll.canScrollForward) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height), blendMode = BlendMode.DstIn)
}

/** The one thing to do here. Red glass. */
@Composable
fun PrimaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalWing.current
    Pill(label, modifier, enabled, if (enabled) c.accent else null, if (enabled) c.onAccent else c.muted, onClick)
}

/** The other thing to do, next to a [PrimaryButton] and of the same size. */
@Composable
fun QuietButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Pill(label, modifier, enabled, null, LocalWing.current.let { if (enabled) it.text else it.muted }, onClick)

@Composable
private fun Pill(label: String, modifier: Modifier, enabled: Boolean, tint: Color?, text: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.gives(source).defaultMinSize(minHeight = 52.dp).pane(Soft.pill, tint = tint)
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.strong, color = text, textAlign = TextAlign.Center) }
}

/** Two buttons that share the width, or stand under each other when large text needs the room. */
@Composable
fun ButtonPair(modifier: Modifier = Modifier, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.tight)) { first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth()) }
    else Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.snug)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
}

/** A plain-text action. Quiet by default; [strong] marks the one that matters most nearby. Its words stand on the grid, the area to tap is larger. */
@Composable
fun TextAction(label: String, modifier: Modifier = Modifier, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalWing.current
    Box(
        modifier.bleed(12.dp).defaultMinSize(minHeight = 44.dp).clip(Soft.pill).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(label, style = Type.label, color = if (!enabled) c.muted.copy(alpha = .5f) else if (strong) c.accentText else c.text) }
}

/** Buttons side by side, moving to a new line when large text leaves no room. */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    modifier, horizontalArrangement = Arrangement.spacedBy(Space.edge), verticalArrangement = Arrangement.spacedBy(Space.tight),
    itemVerticalAlignment = Alignment.CenterVertically, content = content,
)

@Composable
fun Rule(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(LocalWing.current.line))

/** Rows that belong together. They lie on the page itself: their words stand on its edge, and a touch lights them from side to side. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth(), content = content)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(top = Space.base).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = Type.label, color = LocalWing.current.accentText)
        action()
    }

@Composable
fun SoftSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val c = LocalWing.current
    val track by animateColorAsState(if (on) c.accent else c.text.copy(alpha = .16f), tween(Motion.QUICK), label = "track")
    val x by animateDpAsState(if (on) 23.dp else 3.dp, spring(dampingRatio = .72f, stiffness = 700f), label = "thumb")
    Box(modifier.size(48.dp, 28.dp).clip(Soft.pill).background(track)) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 3.dp.roundToPx()) }.size(22.dp).clip(Soft.pill).background(Color.White))
    }
}

@Composable
fun SwitchRow(title: String, on: Boolean, modifier: Modifier = Modifier, detail: String? = null, enabled: Boolean = true, icon: ImageVector? = null, leading: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) {
    Row(
        modifier.bleed(Space.edge).fillMaxWidth().alpha(if (enabled) 1f else .5f).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = Space.edge, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        if (leading != null) Box(Modifier.padding(end = 14.dp)) { leading() }
        Column(Modifier.weight(1f).padding(end = Space.base)) {
            Text(title, style = Type.row)
            if (detail != null) Text(detail, Modifier.padding(top = Space.hair), style = Type.small, color = LocalWing.current.muted)
        }
        SoftSwitch(on)
    }
}

@Composable
fun LinkRow(title: String, modifier: Modifier = Modifier, detail: String? = null, value: String? = null, danger: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = LocalWing.current
    Row(modifier.bleed(Space.edge).fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = Space.edge, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RowIcon(icon)
        Column(Modifier.weight(1f).padding(end = Space.base)) {
            Text(title, style = Type.row, color = if (danger) c.accentText else c.text)
            if (detail != null) Text(detail, Modifier.padding(top = Space.hair), style = Type.small, color = c.muted)
        }
        if (value != null) Text(value, style = Type.body, color = c.muted)
        if (!danger) Icon(Icons.Next, null, Modifier.padding(start = Space.tight).size(16.dp), tint = c.muted)
    }
}

/**
 * Up to three things in a row, all of the same width, so that they line up with each other and with both sides of the
 * card. One that needs more room, such as "Same as phone", gets a row to itself. What is left over at the end shares its row.
 */
@Composable
private fun Even(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { all, space ->
    val gap = Space.tight.roundToPx()
    val full = space.maxWidth
    fun cell(n: Int) = (full - gap * (n - 1)) / n
    val wants = all.map { it.maxIntrinsicWidth(Constraints.Infinity) }
    val columns = (3 downTo 1).first { n -> n == 1 || wants.count { it > cell(n) } <= 1 }
    val rows = mutableListOf<MutableList<Int>>()
    var alone = true
    all.indices.forEach { i ->
        val wide = wants[i] > cell(columns)
        if (alone || wide || rows.last().size == columns) rows += mutableListOf(i) else rows.last() += i
        alone = wide
    }
    val placed = rows.map { row ->
        val w = cell(row.size)
        val h = row.maxOf { all[it].minIntrinsicHeight(w) }
        row.map { all[it].measure(Constraints.fixed(w, h)) }
    }
    layout(full, placed.sumOf { it[0].height } + gap * (placed.size - 1).coerceAtLeast(0)) {
        var y = 0
        placed.forEach { row -> row.forEachIndexed { i, p -> p.placeRelative(i * (p.width + gap), y) }; y += row[0].height + gap }
    }
}

/** What a row is about, as a drawing of thin lines with nothing around it. */
@Composable
private fun RowIcon(icon: ImageVector?) { if (icon != null) Icon(icon, null, Modifier.padding(end = Space.base).size(23.dp), tint = LocalWing.current.muted) }

/** A row that opens in place, so nothing needs a page of its own. */
@Composable
fun FoldRow(title: String, value: String, icon: ImageVector? = null, startOpen: Boolean = false, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val c = LocalWing.current
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(Motion.STANDARD, easing = Motion.level), label = "turn")
    Column {
        Row(Modifier.bleed(Space.edge).fillMaxWidth().clickable(role = Role.DropdownList, onClickLabel = if (open) "Close" else "Change") { open = !open }.heightIn(min = 56.dp).padding(horizontal = Space.edge, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            Text(title, Modifier.weight(1f).padding(end = Space.base), style = Type.row)
            Text(value, style = Type.body, color = c.muted)
            Icon(Icons.Fold, null, Modifier.padding(start = Space.tight).size(16.dp).graphicsLayer { rotationZ = turn }, tint = c.muted)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(Motion.STANDARD, easing = Motion.level)) + fadeIn(tween(Motion.QUICK)), exit = shrinkVertically(tween(Motion.STANDARD, easing = Motion.level)) + fadeOut(tween(Motion.QUICK))) {
            // On the line of the title, so it is plain what belongs to it.
            Column(Modifier.padding(start = if (icon != null) 39.dp else 0.dp, bottom = 14.dp)) { content { open = false } }
        }
    }
}

/** Shows the current choice on one line and opens to all of them. */
@Composable
fun <T> ChoiceRow(title: String, items: List<Pair<T, String>>, selected: T, detail: String? = null, startOpen: Boolean = false, icon: ImageVector? = null, onSelect: (T) -> Unit) =
    FoldRow(title, items.firstOrNull { it.first == selected }?.second.orEmpty(), icon, startOpen) { close ->
        val c = LocalWing.current
        if (detail != null) Text(detail, Modifier.padding(bottom = Space.snug), style = Type.small, color = c.muted)
        Even(Modifier.fillMaxWidth()) {
            items.forEach { (key, label) ->
                val on = key == selected
                val source = remember { MutableInteractionSource() }
                Box(Modifier.gives(source).clip(Soft.pill).background(if (on) c.accent else c.well).selectable(on, source, LocalIndication.current, role = Role.RadioButton) { onSelect(key); close() }.heightIn(min = 46.dp).padding(horizontal = 7.dp), Alignment.Center) {
                    Text(label, style = Type.choice, textAlign = TextAlign.Center, color = if (on) c.onAccent else c.text)
                }
            }
        }
    }

/** Tabs on a strip of glass. A lens slides to the open one, which is moved while drawing and so never lays anything out again. */
@Composable
fun <T> Tabs(items: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val c = LocalWing.current
    val scroll = rememberScrollState()
    val at = items.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val places = remember(items.size) { mutableStateListOf<Rect>().apply { repeat(items.size) { add(Rect.Zero) } } }
    val left = remember { Animatable(-1f) }
    val right = remember { Animatable(-1f) }
    val place = places[at]
    LaunchedEffect(place) {
        if (place == Rect.Zero) return@LaunchedEffect
        if (left.value < 0f) { left.snapTo(place.left); right.snapTo(place.right); return@LaunchedEffect }
        // The side in front hurries and the other one follows, so the lens stretches like a drop on its way.
        val on = place.left > left.value
        val fast = spring<Float>(dampingRatio = .85f, stiffness = 700f)
        val slow = spring<Float>(dampingRatio = .9f, stiffness = 380f)
        launch { left.animateTo(place.left, if (on) slow else fast) }
        launch { right.animateTo(place.right, if (on) fast else slow) }
        launch { scroll.animateScrollTo((place.center.x - scroll.viewportSize / 2f).roundToInt().coerceAtLeast(0), tween(Motion.STANDARD, easing = Motion.level)) }
    }
    Box(modifier.padding(horizontal = Space.edge).fillMaxWidth().pane(Soft.pill)) {
        Row(
            Modifier.fadingEnds(scroll).horizontalScroll(scroll).drawBehind {
                if (left.value < 0f) return@drawBehind
                val gap = 4.dp.toPx()
                drawRoundRect(c.text, Offset(left.value, gap), Size(right.value - left.value, size.height - 2 * gap), CornerRadius(size.height))
            }.padding(horizontal = 4.dp),
        ) {
            items.forEachIndexed { i, (key, label) ->
                val on = i == at
                val ink by animateColorAsState(if (on) c.ground else c.muted, tween(Motion.QUICK), label = "tab")
                Box(Modifier.onPlaced { places[i] = it.boundsInParent() }.clip(Soft.pill).selectable(on, role = Role.Tab) { onSelect(key) }.heightIn(min = 48.dp).padding(horizontal = Space.base), Alignment.Center) {
                    Text(label, style = Type.label, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** Each person keeps their colour, because it comes from their name. Dark enough at every point for a white letter. */
private val Paints = listOf(0xFFE8583A to 0xFF9E210C, 0xFF6C82E8 to 0xFF3443A6, 0xFF2F9C87 to 0xFF14594E, 0xFFB277D6 to 0xFF6A3390, 0xFFC98524 to 0xFF85500B, 0xFF7C8AA0 to 0xFF434F61, 0xFFD6608E to 0xFF8C2653, 0xFF4793C4 to 0xFF1C5680)
    .map { (a, b) -> Brush.linearGradient(listOf(Color(a), Color(b))) }

@Composable
fun Monogram(name: String, modifier: Modifier = Modifier) {
    val paint = Paints[name.hashCode().mod(Paints.size)]
    val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"
    Box(modifier.size(50.dp).clip(Soft.pill).background(paint).semantics { contentDescription = "" }, contentAlignment = Alignment.Center) {
        Text(letter, style = Type.lead, color = Color.White)
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, placeholder: String = "", singleLine: Boolean = true,
    transform: VisualTransformation = VisualTransformation.None, keyboard: KeyboardOptions = KeyboardOptions.Default, trailing: (@Composable () -> Unit)? = null,
    /** Ready to type in as soon as the screen is there. */
    focused: Boolean = false,
) {
    val c = LocalWing.current
    val requester = remember { FocusRequester() }
    if (focused) LaunchedEffect(Unit) { delay(Motion.TRAVEL.toLong()); runCatching { requester.requestFocus() } }
    val source = remember { MutableInteractionSource() }
    val active by source.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        if (label.isNotEmpty()) Text(label, Modifier.padding(bottom = Space.tight), style = Type.label, color = c.muted)
        Row(
            Modifier.fillMaxWidth().pane(Soft.field).border(2.dp, if (active) c.accent else Color.Transparent, Soft.field).heightIn(min = 54.dp).padding(horizontal = Space.inset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value, onChange, Modifier.weight(1f).focusRequester(requester).padding(vertical = 14.dp).semantics { contentDescription = label.ifEmpty { placeholder } },
                textStyle = Type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent), singleLine = singleLine, maxLines = if (singleLine) 1 else 6,
                visualTransformation = transform, keyboardOptions = keyboard, interactionSource = source,
                decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = Type.body, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() } },
            )
            trailing?.invoke()
        }
    }
}

/** A screen with its title. The content passes under the title and behind the navigation bar, and fades out at the top. */
@Composable
fun Screen(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().background(LocalWing.current.ground).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = Space.tight), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) TopAction(Icons.Back, "Back", Modifier.padding(end = Space.base), onBack)
            Text(title, Modifier.weight(1f).semantics { heading() }, style = if (onBack == null) Type.hero else Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
    }
}

/** Below the clock and any camera hole. The two can differ, and every part of a page has to use the same one. */
@Composable
fun Modifier.belowTop(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))

/** How much of the bottom the bar of the main screens covers. */
val LocalBar = compositionLocalOf { 0.dp }

/** The part of a screen that scrolls. It keeps everything on the same two lines and clear of the keyboard and the navigation bar. */
@Composable
fun Page(modifier: Modifier = Modifier, arrangement: Arrangement.Vertical = Arrangement.Top, scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().imePadding().underTitle { scroll.value }.verticalScroll(scroll).padding(horizontal = Space.edge).navigationBarsPadding().padding(bottom = Space.wide + LocalBar.current), arrangement, content = content)

/** What a list needs at its ends to match [Page]. */
@Composable
fun pageEnds(top: Dp = Space.snug): PaddingValues = PaddingValues(start = Space.edge, end = Space.edge, top = top, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Space.wide + LocalBar.current)

/** How far a list has moved, as far as [underTitle] cares. */
fun LazyListState.scrolled(): Int = if (firstVisibleItemIndex > 0) Int.MAX_VALUE else firstVisibleItemScrollOffset

/** Lets what scrolls dissolve before it reaches the title. Off while nothing is scrolled, because the extra layer has a price. */
fun Modifier.underTitle(scrolled: () -> Int): Modifier = graphicsLayer { compositingStrategy = if (scrolled() > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
    drawContent()
    val by = scrolled()
    if (by > 0) { val h = minOf(20.dp.toPx(), by.toFloat()); drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, h), size = Size(size.width, h), blendMode = BlendMode.DstIn) }
}

/** A question or a small task over the screen, on glass that nothing shows through. */
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, buttons: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onDismiss) {
    CompositionLocalProvider(LocalContentColor provides LocalWing.current.text) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().pane(Soft.sheet, solid = true).padding(Space.edge)) {
            Text(title, Modifier.padding(bottom = Space.snug).semantics { heading() }, style = Type.title)
            Column(Modifier.weight(1f, fill = false), content = content)
            Spacer(Modifier.height(Space.edge))
            buttons()
        }
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = Sheet(
    title, onDismiss, { ButtonPair(first = { QuietButton("Cancel", it, onClick = onDismiss) }, second = { PrimaryButton(action, it) { onDismiss(); onConfirm() } }) },
) { Text(text, Modifier.verticalScroll(rememberScrollState()), style = Type.body) }

@Composable
fun Empty(title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) = Column(modifier.fillMaxWidth().padding(vertical = Space.wide)) {
    Text(title, style = Type.title)
    Text(text, Modifier.padding(top = Space.tight, bottom = Space.base), style = Type.body, color = LocalWing.current.muted)
    action()
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, label, tint = LocalWing.current.text) }

/** An icon at the top of a screen: nothing around it, its strokes on the line of the page, and room for a finger. */
@Composable
fun TopAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 70 else Motion.STANDARD, easing = Motion.level), label = "press")
    Box(
        modifier.bleed(14.dp).size(48.dp).clickable(source, null, role = Role.Button, onClick = onClick)
            .graphicsLayer { scaleX = 1f - .16f * press; scaleY = scaleX; alpha = 1f - .45f * press },
        Alignment.Center,
    ) { Icon(icon, label, Modifier.size(28.dp), tint = LocalWing.current.text) }
}
