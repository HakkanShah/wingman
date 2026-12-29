package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class ExportedLine(val at: LocalDateTime, val sender: String, val text: String)

data class ParsedExport(val lines: List<ExportedLine>, val participants: List<String>, val skipped: Int) {
    /** Export files name the user like any other participant, so the user has to say which one they are. */
    fun toMessages(me: String, zone: ZoneId): List<ChatMessage> {
        var last = Long.MIN_VALUE
        return lines.map { l ->
            val t = maxOf(l.at.atZone(zone).toInstant().toEpochMilli(), last + 1).also { last = it }
            ChatMessage(
                text = l.text,
                direction = if (l.sender == me) Direction.OUTGOING else Direction.INCOMING,
                sender = l.sender.takeIf { it != me },
                timestamp = t,
                source = MessageSource.IMPORT,
            )
        }
    }
}

/** Parses the .txt that WhatsApp's "Export chat" produces, in both the Android and iOS layouts. */
object WhatsAppExportParser {
    private val header = Regex(
        """^\[?(\d{1,4})[/.\-](\d{1,2})[/.\-](\d{2,4}),?\s+(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?\s*([AaPp])?\.?\s?[Mm]?\.?\]?\s*(?:[-–]\s*)?(.*)$""",
    )
    private val omitted = Regex("""(?i)^<?(media omitted|(image|video|audio|sticker|gif|document|contact card) omitted)>?$|^<attached: .*>$|^null$""")
    private val deleted = Regex("""(?i)^(this message was deleted|you deleted this message)\.?$""")

    private class Raw(val m: MatchResult) { val body = StringBuilder(m.groupValues[8]) }

    fun parse(lines: Sequence<String>): ParsedExport {
        val raws = mutableListOf<Raw>()
        for (line in lines) {
            val clean = ClockText.normalizeSpaces(line.removePrefix("\uFEFF"))
            val m = header.matchEntire(clean)
            if (m != null) raws += Raw(m) else raws.lastOrNull()?.body?.append('\n')?.append(clean)
        }
        val dayFirst = dayFirst(raws)
        var skipped = 0
        val out = raws.mapNotNull { raw ->
            val body = raw.body.toString()
            val colon = body.indexOf(": ")
            // No sender means a system line such as "Messages are end-to-end encrypted".
            val at = if (colon in 1..80) dateTime(raw.m, dayFirst) else null
            val text = if (at == null) "" else body.substring(colon + 2).replace("<This message was edited>", "").trim()
            if (at == null || text.isEmpty() || omitted.matches(text) || deleted.matches(text)) {
                skipped++
                null
            } else {
                ExportedLine(at, body.substring(0, colon).trim(), text)
            }
        }
        val people = out.groupingBy { it.sender }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        return ParsedExport(out, people, skipped)
    }

    /** Date order follows the phone's locale and is not stated in the file, so it is inferred. */
    private fun dayFirst(raws: List<Raw>): Boolean {
        val pairs = raws.map { it.m.groupValues[1].toInt() to it.m.groupValues[2].toInt() }
        if (pairs.any { it.first in 13..31 }) return true
        if (pairs.any { it.second > 12 }) return false
        // Both orders are valid everywhere: pick the one that keeps the file in chronological order.
        fun breaks(f: Boolean) = raws.mapNotNull { dateTime(it.m, f) }.zipWithNext().count { (a, b) -> b < a }
        return breaks(true) <= breaks(false)
    }

    private fun dateTime(m: MatchResult, dayFirst: Boolean): LocalDateTime? = runCatching {
        val g = m.groupValues
        val a = g[1].toInt()
        val b = g[2].toInt()
        val c = g[3].toInt()
        val date = when {
            a > 31 -> LocalDate.of(a, b, c)
            else -> {
                val year = if (c < 100) 2000 + c else c
                if (dayFirst) LocalDate.of(year, b, a) else LocalDate.of(year, a, b)
            }
        }
        var hour = g[4].toInt()
        if (g[7].equals("p", true) && hour < 12) hour += 12
        if (g[7].equals("a", true) && hour == 12) hour = 0
        LocalDateTime.of(date, LocalTime.of(hour, g[5].toInt(), g[6].toIntOrNull() ?: 0))
    }.getOrNull()
}
