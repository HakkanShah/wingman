package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale

/**
 * Turns on-screen clock labels into instants. A label only has a minute, so the date comes from the
 * nearest divider. Whatever cannot be read is marked inexact instead of being presented as fact.
 */
object TimestampResolver {
    private val formats = listOf("d MMMM yyyy", "MMMM d, yyyy", "MMMM d yyyy", "d MMM yyyy", "MMM d, yyyy").map {
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH)
    }
    private val yearless = listOf("d MMMM", "MMMM d", "d MMM", "MMM d")

    fun resolve(messages: List<ObservedMessage>, now: Long, zone: ZoneId): List<ChatMessage> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val out = arrayOfNulls<ChatMessage>(messages.size)
        var day = messages.lastOrNull()?.dayLabel?.let { parseDay(it, today) }
        var ceiling = now
        for (i in messages.indices.reversed()) {
            val m = messages[i]
            val labelled = m.dayLabel?.let { parseDay(it, today) }
            if (labelled != null) day = labelled
            var exact = labelled != null
            val stamp = if (m.minuteOfDay == null) {
                exact = false
                ceiling - 1
            } else {
                val base = labelled ?: day ?: today
                var t = at(base, m.minuteOfDay, zone)
                // Reading upwards, time can only go back. A later clock means we crossed midnight.
                if (labelled == null && t > ceiling + 59_999) t = at(base.minusDays(1), m.minuteOfDay, zone).also { day = base.minusDays(1) }
                if (labelled == null && Instant.ofEpochMilli(t).atZone(zone).toLocalDate() == today) exact = true
                t
            }
            ceiling = minOf(ceiling, stamp)
            out[i] = ChatMessage(
                text = m.text, direction = m.direction, sender = m.sender.takeIf { m.direction != Direction.OUTGOING },
                timestamp = stamp, timestampExact = exact, source = MessageSource.SCREEN,
            )
        }
        // Several messages can share a printed minute; keep them in reading order.
        var last = Long.MIN_VALUE
        return out.filterNotNull().map { m ->
            val t = if (m.timestamp <= last) last + 1 else m.timestamp
            last = t
            m.copy(timestamp = t)
        }
    }

    private fun at(d: LocalDate, minute: Int, zone: ZoneId) =
        d.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

    fun parseDay(raw: String, today: LocalDate): LocalDate? {
        val s = raw.trim()
        if (s.equals("today", true)) return today
        if (s.equals("yesterday", true)) return today.minusDays(1)
        DayOfWeek.entries.firstOrNull { it.name.equals(s, true) }?.let { dow ->
            var d = today.minusDays(1)
            while (d.dayOfWeek != dow) d = d.minusDays(1)
            return d
        }
        for (f in formats) runCatching { return LocalDate.parse(s, f) }
        for (p in yearless) {
            val f = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p)
                .parseDefaulting(ChronoField.YEAR, today.year.toLong()).toFormatter(Locale.ENGLISH)
            runCatching {
                val d = LocalDate.parse(s, f)
                return if (d.isAfter(today)) d.minusYears(1) else d
            }
        }
        return null
    }
}
