package com.hakkanshah.wingman.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.data.ThemeMode

val Ink = Color(0xFF0B0B0C)
val Paper = Color(0xFFE8E8EB)
val Flare = Color(0xFFFF3B1F)

/** One red, one black, one paper. Everything else is a step between them. */
@Immutable
data class WingColors(
    val ground: Color,
    /** What the lists of Home and Style lie on, a step up from [ground]. */
    val sheet: Color,
    /** Groups of rows, and replies over a chat. */
    val card: Color,
    /** Fields, badges and quiet buttons, on [ground] or on [card]. */
    val raised: Color,
    /** Fields, badges and tracks set into a pane of glass. It lets the glass show. */
    val well: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    /** Red dark enough to read as small text on [ground]. */
    val accentText: Color,
    val onAccent: Color,
    val dark: Boolean,
)

val LightWing = WingColors(Paper, Color(0xFFF1F1F4), Color(0xFFF3F3F6), Color(0xFFDEDEE2), Ink.copy(alpha = .07f), Ink.copy(alpha = .09f), Ink, Color(0xFF55555A), Flare, Color(0xFFB92610), Ink, false)
val DarkWing = WingColors(Ink, Color(0xFF111113), Color(0xFF1B1B1E), Color(0xFF2A2A2E), Color.White.copy(alpha = .09f), Color.White.copy(alpha = .10f), Color(0xFFF6F6F4), Color(0xFFA2A2A8), Flare, Color(0xFFFF6B52), Ink, true)

val LocalWing = staticCompositionLocalOf { LightWing }

private val Body = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_medium, FontWeight.Medium),
    Font(R.font.archivo_semibold, FontWeight.SemiBold),
)

object Type {
    val hero = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 38.sp, lineHeight = 42.sp, letterSpacing = (-0.03).em)
    val title = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = (-0.015).em)
    val badge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
    val lead = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp)
    val body = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 23.sp)
    /** The name of a setting or a person in a list. */
    val row = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = (-0.005).em)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = Body, fontSize = 13.5.sp, lineHeight = 19.sp)
    /** On the small buttons of a choice, three of which share a row. */
    val choice = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)
    val label = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
}

object Space {
    val hair = 4.dp
    val tight = 8.dp
    val snug = 12.dp
    val base = 16.dp
    /** From the side of the screen to everything on it. */
    val edge = 20.dp
    /** From the side of a field or a bubble to its text. */
    val inset = 18.dp
    val wide = 32.dp
}

object Motion {
    /** Fast away, long settle: how an aircraft levels off. */
    val level = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val climb = CubicBezierEasing(0.7f, 0f, 0.84f, 0f)
    const val QUICK = 160
    const val STANDARD = 280
    /** One screen sliding over another. */
    const val TRAVEL = 380
}

/** Every corner in the app is one of these. Nothing has a hard edge. */
object Soft {
    val pill: Shape = CircleShape
    val card: Shape = RoundedCornerShape(24.dp)
    val sheet: Shape = RoundedCornerShape(30.dp)
    val reply: Shape = RoundedCornerShape(22.dp)
    val field: Shape = RoundedCornerShape(16.dp)
}

@Composable
fun WingmanTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val c = if (dark) DarkWing else LightWing
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accent, onPrimaryContainer = c.onAccent,
        secondary = c.text, onSecondary = c.ground, secondaryContainer = c.raised, onSecondaryContainer = c.text,
        background = c.ground, onBackground = c.text, surface = c.ground, onSurface = c.text, surfaceVariant = c.raised,
        onSurfaceVariant = c.muted, outline = c.muted, outlineVariant = c.line, error = c.accentText, onError = c.ground,
        surfaceContainer = c.raised, surfaceContainerHigh = c.raised, surfaceContainerHighest = c.raised, surfaceContainerLow = c.ground,
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )
    val type = Typography(bodyLarge = Type.body, bodyMedium = Type.body, bodySmall = Type.small, labelLarge = Type.label, titleLarge = Type.title, headlineSmall = Type.title)
    MaterialTheme(scheme, shapes, type) {
        CompositionLocalProvider(LocalWing provides c, LocalContentColor provides c.text, LocalTextStyle provides Type.body, content = content)
    }
}
