package com.hakkanshah.wingman.ui.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.hakkanshah.wingman.ui.theme.Flare
import com.hakkanshah.wingman.ui.theme.LocalWing

@Composable
fun Wordmark(width: Dp, modifier: Modifier = Modifier, color: Color = LocalWing.current.text) {
    Canvas(modifier.width(width).aspectRatio(BrandPaths.WIDTH / BrandPaths.HEIGHT).semantics { contentDescription = "Wingman" }) {
        val s = size.width / BrandPaths.WIDTH
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(BrandPaths.lead, color)
            drawPath(BrandPaths.wing, Flare)
            BrandPaths.letters.forEach { drawPath(it, color) }
        }
    }
}
