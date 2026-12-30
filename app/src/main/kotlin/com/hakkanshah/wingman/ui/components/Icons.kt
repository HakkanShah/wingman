package com.hakkanshah.wingman.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The few icons the app needs, drawn with square ends and mitred corners to match the wordmark. */
object Icons {
    val Back = icon("M20 12H5M11 5L4 12L11 19")
    val Settings = icon("M4 7H20M4 17H20M16.5 3.5L14.5 10.5M9.5 13.5L7.5 20.5")
    val Close = icon("M5 5L19 19M19 5L5 19")
    val Refresh = icon("M20 4V10H14M20 10L16.5 6.2L12 4.5L6.5 6.5L4.2 12L6.5 17.5L12 19.8L17.5 17.5")
    val Pen = icon("M4 20L5.2 15.2L16.5 4L20 7.5L8.8 18.8ZM14 6.5L17.5 10")
    val Up = icon("M12 20V5M5 11L12 4L19 11")
    val Add = icon("M12 5V19M5 12H19")
    val Next = icon("M9 5L16 12L9 19")
    val Fold = icon("M5 9L12 16L19 9")
    val Down = icon("M12 4V19M5 13L12 20L19 13")
    val Show = icon("M2 12L7 6H17L22 12L17 18H7ZM12 9V15M9 12H15")

    private fun icon(d: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).addPath(
        PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Butt, strokeLineJoin = StrokeJoin.Miter,
    ).build()
}
