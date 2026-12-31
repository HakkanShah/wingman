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
    val Clock = icon("M12 4A8 8 0 1 1 12 20A8 8 0 1 1 12 4M12 8V12.4L15 14.2")
    val Key = icon("M8 11.5A4 4 0 1 1 8 19.5A4 4 0 1 1 8 11.5M10.9 12.6L19 4.5M15.5 8L18.5 11")
    val Offline = icon("M12 19V19.1M8.6 15.4A5 5 0 0 1 12 14M5.2 11.8A10 10 0 0 1 9 9.6M13.6 9.2A10 10 0 0 1 18.8 11.8M4.5 4.5L19.5 19.5")
    /** A message with something wrong. */
    val Alert = icon("M8 5H16A4 4 0 0 1 20 9V12.5A4 4 0 0 1 16 16.5H12.5L8.5 20V16.5H8A4 4 0 0 1 4 12.5V9A4 4 0 0 1 8 5M12 8.2V11M12 13.4V13.5")
    val People = icon("M9.5 4.5A3.2 3.2 0 1 1 9.5 10.9A3.2 3.2 0 1 1 9.5 4.5M3.5 19A6 6 0 0 1 15.5 19M15.8 5.2A3 3 0 0 1 15.8 10.4M18 14.6A6 6 0 0 1 20.5 19")
    val Hidden = icon("M9.6 6A9.6 9.6 0 0 1 12 5.5C15.7 5.5 19 7.5 21.5 12A15 15 0 0 1 19 15.4M15.4 17.9A9 9 0 0 1 12 18.5C8.3 18.5 5 16.5 2.5 12A14 14 0 0 1 5.9 7.8M10 10A3 3 0 0 0 14 14M4 4L20 20")
    val Chat = icon("M5 18.5L4 21L8 19.6A9 8 0 1 0 5 18.5Z")
    val Search = icon("M10.5 4.5A6 6 0 1 1 10.5 16.5A6 6 0 1 1 10.5 4.5M15 15L20 20")
    val Spark = icon("M12 3C12.6 8.6 15.4 11.4 21 12C15.4 12.6 12.6 15.4 12 21C11.4 15.4 8.6 12.6 3 12C8.6 11.4 11.4 8.6 12 3Z")
    val Stack = icon("M12 4L20 8.5L12 13L4 8.5ZM4 12.5L12 17L20 12.5M4 16.5L12 21L20 16.5")
    val Dot = icon("M12 5A7 7 0 1 1 12 19A7 7 0 1 1 12 5M12 10A2 2 0 1 1 12 14A2 2 0 1 1 12 10")
    val Resize = icon("M14 4.5H19.5V10M10 19.5H4.5V14M19.5 4.5L13.5 10.5M4.5 19.5L10.5 13.5")
    val Sound = icon("M4 10V14H7.5L12 18V6L7.5 10ZM15.5 9.5Q17.5 12 15.5 14.5M18 7Q21.8 12 18 17")
    val Buzz = icon("M9.6 5H14.4A2 2 0 0 1 16.4 7V17A2 2 0 0 1 14.4 19H9.6A2 2 0 0 1 7.6 17V7A2 2 0 0 1 9.6 5M4 9.5V14.5M20 9.5V14.5")
    val Moon = icon("M19.5 14.2A8 8 0 1 1 9.8 4.5A6.4 6.4 0 0 0 19.5 14.2Z")
    val Bell = icon("M6.5 16.5V11A5.5 5.5 0 0 1 17.5 11V16.5L19 18H5ZM10.5 20.5H13.5")
    val Lines = icon("M4.500 7H19.500M4.500 12H19.500M4.500 17H13")
    val Box = icon("M12 4V14M8 10.5L12 14.5L16 10.5M5 16.5V18A2 2 0 0 0 7 20H17A2 2 0 0 0 19 18V16.5")
    val Pulse = icon("M3.5 12H7.5L10 5.5L14 18.5L16.5 12H20.5")
    val Down = icon("M12 4V19M5 13L12 20L19 13")

    private fun icon(d: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).addPath(
        PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}
