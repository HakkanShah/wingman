package com.hakkanshah.wingman.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The few icons the app needs, drawn with round ends and joins. */
object Icons {
    val Back = icon("M20 12H5M11 5L4 12L11 19")
    val Settings = icon("M4 8H12M18 8H20M18 8A3 3 0 1 1 12 8A3 3 0 1 1 18 8M4 16H6M12 16H20M12 16A3 3 0 1 1 6 16A3 3 0 1 1 12 16")
    val Close = icon("M6 6L18 18M18 6L6 18")
    val Refresh = icon("M20 12A8 8 0 1 1 17.6 6.3L20 8.6M20 4V8.6H15.4")
    val Pen = icon("M4.5 19.5L5.6 15.2L15.9 4.9A2.2 2.2 0 0 1 19.1 8.1L8.8 18.4ZM13.8 7L17 10.2")
    val Up = icon("M12 20V5M5 11L12 4L19 11")
    val Add = icon("M12 5V19M5 12H19")
    val Next = icon("M9 5L16 12L9 19")
    val Fold = icon("M5 9L12 16L19 9")
    val Check = icon("M5 12.5L10 17.5L19.5 7")
    val Eye = icon("M2.5 12C5 7.5 8.3 5.5 12 5.5S19 7.5 21.5 12C19 16.5 15.7 18.5 12 18.5S5 16.5 2.5 12M12 9A3 3 0 1 1 12 15A3 3 0 1 1 12 9")
    val Lock = icon("M7 10.5H17A2.5 2.5 0 0 1 19.5 13V17.5A2.5 2.5 0 0 1 17 20H7A2.5 2.5 0 0 1 4.5 17.5V13A2.5 2.5 0 0 1 7 10.5M8 10.5V7.5A4 4 0 0 1 16 7.5V10.5")
    val Down = icon("M12 4V19M5 13L12 20L19 13")

    private fun icon(d: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).addPath(
        PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}
