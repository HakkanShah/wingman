package com.hakkanshah.wingman.core.context

/** Rough token counts, rounded up. Indic scripts cost far more tokens per character than Latin. */
object TokenEstimator {
    fun estimate(text: String): Int {
        var units = 0.0
        for (c in text) units += if (c.code < 0x250) 0.27 else 0.75
        return units.toInt() + 1
    }
}
