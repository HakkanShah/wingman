package com.hakkanshah.wingman.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.data.ThemeMode

val Ink = Color(0xFF0B0B0C)
val Paper = Color(0xFFF4F4F1)
val Flare = Color(0xFFFF3B1F)

/** One red, one black, one paper. Everything else is a step between them. */
@Immutable
data class WingColors(
    val ground: Color,
    val raised: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    /** Red dark enough to read as small text on [ground]. */
    val accentText: Color,
    val onAccent: Color,
    val dark: Boolean,
)

val LightWing = WingColors(Paper, Color(0xFFE9E9E5), Color(0xFFD9D9D4), Ink, Color(0xFF5C5C60), Flare, Color(0xFFC42B12), Ink, false)
val DarkWing = WingColors(Ink, Color(0xFF19191B), Color(0xFF2A2A2D), Color(0xFFF6F6F4), Color(0xFF9D9DA2), Flare, Color(0xFFFF6147), Ink, true)

val LocalWing = staticCompositionLocalOf { LightWing }

private val Display = FontFamily(Font(R.font.archivo_display, FontWeight.ExtraBold))
private val Body = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_medium, FontWeight.Medium),
    Font(R.font.archivo_semibold, FontWeight.SemiBold),
)

object Type {
    /** The heavy slanted face speaks for the app, so it only ever sets a few words. */
    val hero = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 42.sp, lineHeight = 40.sp, letterSpacing = (-0.03).em)
    val title = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp, lineHeight = 27.sp, letterSpacing = (-0.02).em)
    val badge = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 18.sp)
    val lead = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp)
    val body = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 23.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = Body, fontSize = 13.5.sp, lineHeight = 19.sp)
    val label = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
}

object Space {
    val hair = 4.dp
    val tight = 8.dp
    val snug = 12.dp
    val base = 16.dp
    val edge = 22.dp
    val wide = 32.dp
}

object Motion {
    /** Fast away, long settle: how an aircraft levels off. */
    val level = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val climb = CubicBezierEasing(0.7f, 0f, 0.84f, 0f)
    const val QUICK = 160
    const val STANDARD = 280
}

/** Every slanted edge in the app leans by the same amount as the wordmark. */
const val LEAN = 0.2f

/** A parallelogram whose sides follow [LEAN]. */
val FlightShape: Shape = GenericShape { size, _ ->
    val cut = (size.height * LEAN).coerceAtMost(size.width / 3)
    moveTo(cut, 0f); lineTo(size.width, 0f); lineTo(size.width - cut, size.height); lineTo(0f, size.height); close()
}

/** Straight on the left, leaning on the right. Used for primary buttons. */
val WingShape: Shape = GenericShape { size, _ ->
    val cut = (size.height * LEAN * 1.6f).coerceAtMost(size.width / 3)
    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width - cut, size.height); lineTo(0f, size.height); close()
}

/** [FlightShape] for things that can grow tall: the lean stops at [most], so text never meets the edge. */
fun leanShape(most: Dp): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cut = (size.height * LEAN).coerceAtMost(with(density) { most.toPx() })
        return Outline.Generic(Path().apply { moveTo(cut, 0f); lineTo(size.width, 0f); lineTo(size.width - cut, size.height); lineTo(0f, size.height); close() })
    }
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
    val square = Shapes(
        extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(2.dp),
        medium = RoundedCornerShape(3.dp), large = RoundedCornerShape(3.dp),
        extraLarge = RoundedCornerShape(3.dp),
    )
    val type = Typography(bodyLarge = Type.body, bodyMedium = Type.body, bodySmall = Type.small, labelLarge = Type.label, titleLarge = Type.title, headlineSmall = Type.title)
    MaterialTheme(scheme, square, type) {
        CompositionLocalProvider(LocalWing provides c, LocalContentColor provides c.text, LocalTextStyle provides Type.body, content = content)
    }
}
