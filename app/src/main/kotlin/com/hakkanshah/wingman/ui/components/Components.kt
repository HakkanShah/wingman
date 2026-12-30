package com.hakkanshah.wingman.ui.components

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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hakkanshah.wingman.ui.theme.FlightShape
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.ui.theme.WingShape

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

@Composable
fun PrimaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalWing.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.gives(source).defaultMinSize(minHeight = 52.dp).clip(WingShape).background(if (enabled) c.accent else c.raised)
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).padding(start = 20.dp, end = 34.dp, top = 14.dp, bottom = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(label, style = Type.strong, color = if (enabled) c.onAccent else c.muted) }
}

/** A plain-text action. Quiet by default; [strong] marks the one that matters most nearby. */
@Composable
fun TextAction(label: String, modifier: Modifier = Modifier, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalWing.current
    Box(
        modifier.defaultMinSize(minHeight = 44.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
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

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = Space.wide, bottom = Space.tight).semantics { heading() }, style = Type.label, color = LocalWing.current.muted)

@Composable
fun FlightSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val c = LocalWing.current
    val track by animateColorAsState(if (on) c.accent else c.line, tween(Motion.QUICK), label = "track")
    val x by animateDpAsState(if (on) 24.dp else 4.dp, tween(Motion.QUICK, easing = Motion.level), label = "thumb")
    Box(modifier.size(48.dp, 24.dp).clip(FlightShape).background(track)) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 4.dp.roundToPx()) }.size(20.dp, 16.dp).clip(FlightShape).background(if (on) Color.White else c.muted))
    }
}

@Composable
fun SwitchRow(title: String, on: Boolean, modifier: Modifier = Modifier, detail: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else .5f).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange).heightIn(min = 54.dp).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Space.base)) {
            Text(title, style = Type.body)
            if (detail != null) Text(detail, Modifier.padding(top = 2.dp), style = Type.small, color = LocalWing.current.muted)
        }
        FlightSwitch(on)
    }
}

@Composable
fun LinkRow(title: String, modifier: Modifier = Modifier, detail: String? = null, value: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    val c = LocalWing.current
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Space.base)) {
            Text(title, style = Type.body, color = if (danger) c.accentText else c.text)
            if (detail != null) Text(detail, Modifier.padding(top = 2.dp), style = Type.small, color = c.muted)
        }
        if (value != null) Text(value, style = Type.label, color = c.muted)
        if (!danger) Icon(Icons.Next, null, Modifier.padding(start = Space.tight).size(16.dp), tint = c.muted)
    }
}

/** Shows the current choice on one line and opens to all of them, wrapped so that none are cut off. */
@Composable
fun <T> ChoiceRow(title: String, items: List<Pair<T, String>>, selected: T, detail: String? = null, startOpen: Boolean = false, onSelect: (T) -> Unit) {
    val c = LocalWing.current
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(Motion.STANDARD, easing = Motion.level), label = "turn")
    Column(Modifier.animateContentSize(tween(Motion.QUICK))) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.DropdownList, onClickLabel = if (open) "Close" else "Change") { open = !open }.heightIn(min = 54.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(end = Space.base), style = Type.body)
            Text(items.firstOrNull { it.first == selected }?.second.orEmpty(), style = Type.label, color = c.muted)
            Icon(Icons.Fold, null, Modifier.padding(start = Space.tight).size(16.dp).graphicsLayer { rotationZ = turn }, tint = c.muted)
        }
        if (open) {
            if (detail != null) Text(detail, Modifier.padding(bottom = Space.tight), style = Type.small, color = c.muted)
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(2.dp), Arrangement.spacedBy(6.dp)) {
                items.forEach { (key, label) ->
                    val on = key == selected
                    val source = remember { MutableInteractionSource() }
                    Box(Modifier.gives(source).clip(FlightShape).background(if (on) c.accent else c.raised).selectable(on, source, LocalIndication.current, role = Role.RadioButton) { onSelect(key); open = false }.heightIn(min = 44.dp).padding(horizontal = 20.dp), Alignment.Center) {
                        Text(label, style = Type.label, color = if (on) c.onAccent else c.text)
                    }
                }
            }
        }
    }
}

/** Text tabs with a red underline. Used for tones, filters and the panels of a chat. */
@Composable
fun <T> Tabs(items: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(0.dp), onSelect: (T) -> Unit) {
    val c = LocalWing.current
    val scroll = rememberScrollState()
    Row(modifier.fillMaxWidth().fadingEnds(scroll).horizontalScroll(scroll).padding(padding), Arrangement.spacedBy(20.dp)) {
        items.forEach { (key, label) ->
            val on = key == selected
            val mark by animateColorAsState(if (on) c.accent else c.accent.copy(alpha = 0f), tween(Motion.QUICK), label = "mark")
            Column(Modifier.width(IntrinsicSize.Max).selectable(on, role = Role.Tab) { onSelect(key) }.heightIn(min = 44.dp), Arrangement.Center) {
                Text(label, style = if (on) Type.label else Type.label.copy(fontWeight = FontWeight.Medium), color = if (on) c.text else c.muted, maxLines = 1)
                Spacer(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(FlightShape).background(mark))
            }
        }
    }
}

@Composable
fun Monogram(name: String, modifier: Modifier = Modifier) {
    val c = LocalWing.current
    val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"
    Box(modifier.size(44.dp).clip(FlightShape).background(if (c.dark) c.raised else c.text).semantics { contentDescription = "" }, contentAlignment = Alignment.Center) {
        Text(letter, style = Type.badge, color = if (c.dark) c.text else c.ground)
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, placeholder: String = "", singleLine: Boolean = true,
    transform: VisualTransformation = VisualTransformation.None, keyboard: KeyboardOptions = KeyboardOptions.Default, trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalWing.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        if (label.isNotEmpty()) Text(label, Modifier.padding(bottom = 6.dp), style = Type.label)
        Row(
            Modifier.fillMaxWidth().background(c.raised).border(BorderStroke(if (focused) 2.dp else 1.dp, if (focused) c.accent else c.line)).heightIn(min = 50.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value, onChange, Modifier.weight(1f).padding(vertical = 14.dp).semantics { contentDescription = label.ifEmpty { placeholder } },
                textStyle = Type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent), singleLine = singleLine, maxLines = if (singleLine) 1 else 6,
                visualTransformation = transform, keyboardOptions = keyboard, interactionSource = source,
                decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = Type.body, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() } },
            )
            trailing?.invoke()
        }
    }
}

@Composable
fun Screen(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalWing.current
    Column(modifier.fillMaxSize().background(c.ground).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (onBack != null) 8.dp else Space.edge, end = Space.edge, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(Icons.Back, "Back", tint = c.text) }
            Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
        content()
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, containerColor = LocalWing.current.ground,
    title = { Text(title, style = Type.title) }, text = { Text(text, style = Type.body) },
    confirmButton = { TextAction(action, strong = true) { onDismiss(); onConfirm() } },
    dismissButton = { TextAction("Cancel", onClick = onDismiss, modifier = Modifier.padding(end = Space.base)) },
)

@Composable
fun Empty(title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) = Column(modifier.fillMaxWidth().padding(vertical = Space.wide)) {
    Text(title, style = Type.title)
    Text(text, Modifier.padding(top = Space.tight, bottom = Space.base), style = Type.body, color = LocalWing.current.muted)
    action()
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, label, tint = LocalWing.current.text) }
