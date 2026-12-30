package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

data class MergeResult(val inserts: List<ChatMessage>, val updates: List<ChatMessage>)

/**
 * Lines an observed window of messages up with what is already stored. The same message can arrive
 * from a notification, from the screen, and from the screen again after scrolling, while a genuine
 * repeat ("ok", "ok") must survive. Longest-common-subsequence alignment gives both.
 */
object MessageMerger {
    private const val CLOCK_SLACK_MS = 90_000L
    private const val GROWS_MS = 3 * 60_000L

    fun merge(stored: List<ChatMessage>, observed: List<ChatMessage>, zone: ZoneId): MergeResult {
        if (observed.isEmpty()) return MergeResult(emptyList(), emptyList())
        val a = stored.sortedWith(compareBy({ it.timestamp }, { it.id }))
        val n = a.size
        val m = observed.size
        // Only the newest message can still be growing, and only if neither text is there as a message of its own.
        val growing = a.lastOrNull()?.takeIf { old ->
            val new = observed.last()
            old.source == MessageSource.SCREEN && old.direction != Direction.OUTGOING && new.direction == Direction.INCOMING && abs(old.timestamp - new.timestamp) <= GROWS_MS &&
                grew(old.text, new.text) && observed.none { sameText(it.text, old.text) } && a.none { sameText(it.text, new.text) }
        }
        fun same(i: Int, j: Int) = same(a[i], observed[j], zone) || growing != null && i == n - 1 && j == m - 1
        val table = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            table[i][j] = if (same(i, j)) table[i + 1][j + 1] + 1 else maxOf(table[i + 1][j], table[i][j + 1])
        }
        val updates = mutableListOf<ChatMessage>()
        val match = arrayOfNulls<ChatMessage>(m)
        var i = 0
        var j = 0
        while (j < m) {
            when {
                i < n && same(i, j) && table[i][j] == table[i + 1][j + 1] + 1 -> {
                    enrich(a[i], observed[j])?.let { updates += it }
                    match[j] = updates.lastOrNull { it.id == a[i].id && it.id != 0L } ?: a[i]
                    i++; j++
                }
                i < n && table[i + 1][j] >= table[i][j + 1] -> i++
                else -> j++
            }
        }
        return MergeResult(place(observed, match), updates)
    }

    /**
     * Gives new messages a time that keeps them in reading order next to their stored neighbours. Screens
     * show whole minutes and notifications seconds, so by clock alone a message sent at 10:05 would land
     * before one that came in at 10:05:42, and replies would answer the wrong one.
     */
    private fun place(observed: List<ChatMessage>, match: Array<ChatMessage?>): List<ChatMessage> {
        fun near(o: ChatMessage, other: Long) = !o.timestampExact || abs(o.timestamp - other) <= CLOCK_SLACK_MS
        val times = LongArray(observed.size) { match[it]?.timestamp ?: observed[it].timestamp }
        for (k in observed.indices.reversed()) if (match[k] == null && k + 1 < times.size) {
            // Only a stored message, or one already pushed back by it, can push. Otherwise the clocks agree.
            if (times[k] >= times[k + 1] && near(observed[k], times[k + 1])) times[k] = times[k + 1] - 1
        }
        for (k in 1 until times.size) if (match[k] == null && times[k] <= times[k - 1] && near(observed[k], times[k - 1])) times[k] = times[k - 1] + 1
        return observed.indices.filter { match[it] == null }.map { observed[it].copy(timestamp = times[it]) }
    }

    private fun same(a: ChatMessage, b: ChatMessage, zone: ZoneId): Boolean {
        if (a.direction != Direction.UNKNOWN && b.direction != Direction.UNKNOWN && a.direction != b.direction) return false
        val gap = abs(a.timestamp - b.timestamp)
        if (!sameText(a.text, b.text)) return false
        if (a.timestampExact && b.timestampExact) {
            if (a.source == MessageSource.NOTIFICATION && b.source == MessageSource.NOTIFICATION) return gap < 1_000
            return gap <= CLOCK_SLACK_MS
        }
        // At least one side was inferred. If both know the printed minute it must still agree.
        return gap < 36L * 3_600_000 && (minute(a, zone) == minute(b, zone) || !a.timestampExact && !b.timestampExact || gap <= 2 * 3_600_000)
    }

    /** Notifications can cut long messages short, so a clear truncated prefix also counts. */
    fun sameText(x: String, y: String): Boolean {
        val a = key(x)
        val b = key(y)
        if (a == b) return true
        val (short, long) = if (a.length < b.length) a to b else b to a
        return short.endsWith("…") && short.length > 40 && long.startsWith(short.dropLast(1).trim())
    }

    /** An AI writes its answer on screen word by word. Each look sees a longer piece of the same message. */
    private fun grew(old: String, new: String) = key(old).let { it.length >= 12 && key(new).startsWith(it) }

    private fun key(s: String) = Media.normalize(s).replace(Regex("\\s+"), " ").trim().replace("...", "…")

    private fun minute(m: ChatMessage, zone: ZoneId): Int =
        Instant.ofEpochMilli(m.timestamp).atZone(zone).let { it.hour * 60 + it.minute }

    private fun enrich(old: ChatMessage, new: ChatMessage): ChatMessage? {
        val out = old.copy(
            direction = if (old.direction == Direction.UNKNOWN) new.direction else old.direction,
            sender = old.sender ?: new.sender,
            text = if (new.text.length > old.text.length && (old.text.trimEnd().endsWith("…") || grew(old.text, new.text))) new.text else old.text,
            timestamp = if (!old.timestampExact && new.timestampExact) new.timestamp else old.timestamp,
            timestampExact = old.timestampExact || new.timestampExact,
        )
        return out.takeIf { it != old }
    }
}
