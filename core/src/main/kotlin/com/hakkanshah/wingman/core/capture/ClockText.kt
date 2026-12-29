package com.hakkanshah.wingman.core.capture

/** Reads the short clock labels messaging apps print next to messages. */
object ClockText {
    private val pattern = Regex("""(?<!\d)(\d{1,2})[:.](\d{2})(?::\d{2})?\s*([AaPp])?\.?\s?([Mm])?\.?(?!\d)""")

    fun minuteOfDay(raw: String?): Int? {
        val m = pattern.find(normalizeSpaces(raw ?: return null)) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        val half = m.groupValues[3].lowercase().takeIf { m.groupValues[4].isNotEmpty() }
        if (hour > 23 || minute > 59) return null
        if (half == "p" && hour < 12) hour += 12
        if (half == "a" && hour == 12) hour = 0
        return hour * 60 + minute
    }

    /** True when the whole string is a clock label and nothing else. */
    fun isClock(raw: String): Boolean = pattern.matchEntire(normalizeSpaces(raw).trim()) != null

    /** Newer Android locales put a narrow no-break space before AM/PM. */
    fun normalizeSpaces(s: String): String = s
        .replace('\u202F', ' ').replace('\u00A0', ' ')
        .replace("\u200E", "").replace("\u200F", "")
}
