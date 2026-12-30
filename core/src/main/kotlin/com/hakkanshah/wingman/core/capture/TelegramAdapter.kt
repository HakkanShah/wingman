package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.Platform

/**
 * Telegram draws message cells itself, so there are no resource names to rely on. What it does
 * provide is a spoken description per cell that ends in "Sent at 10:32" or "Received at 10:32".
 * That suffix is the only trustworthy direction signal; cells without it are kept as UNKNOWN when
 * they still carry a clock label and skipped otherwise.
 */
class TelegramAdapter : PlatformAdapter {
    override val platform = Platform.TELEGRAM
    override val packages = setOf("org.telegram.messenger", "org.telegram.messenger.web")

    override fun read(root: UiNode, packageName: String): ScreenReading? {
        val input = root.walk().firstOrNull(::isInput) ?: return null
        val list = root.walk()
            .filter { it.className.endsWith("RecyclerView") || it.className.endsWith("ListView") }
            .maxByOrNull { it.bounds.height } ?: return null
        val header = header(root, list, input) ?: return null

        var day: String? = null
        var sawSender = false
        val messages = list.children.mapNotNull { cell ->
            val raw = cell.spokenText() ?: return@mapNotNull null
            val parsed = parseCell(raw)
            if (parsed == null) {
                if (raw.length <= 24 && !raw.contains('\n') && looksLikeDay(raw)) day = raw
                return@mapNotNull null
            }
            if (parsed.sender != null) sawSender = true
            parsed.copy(dayLabel = day)
        }
        // While a chat is still sliding in, its name is not there yet and something else is found in its place.
        if (isPassing(header.first, messages.isEmpty())) return null
        val group = MEMBER_WORDS.any { header.second.contains(it, ignoreCase = true) }
        // Channels expose no input to subscribers, so anything here is a direct chat or a group.
        return ScreenReading(
            platform, packageName, header.first, group || sawSender,
            if (group || sawSender) messages else messages.map { it.copy(sender = null) },
            input.draftText(), hasInput = true,
        )
    }

    override fun isInput(node: UiNode): Boolean =
        node.editable && !node.password && node.className.contains("EditText")

    /** The title is the first text above the message list; the status line sits under it. */
    private fun header(root: UiNode, list: UiNode, input: UiNode): Pair<String, String>? {
        val limit = minOf(input.bounds.top, list.bounds.top + root.bounds.height / 6)
        val listNodes = list.walk().toHashSet()
        val texts = root.walk().filter { it !in listNodes && !it.editable }
            .filter { it.bounds.height > 0 && it.bounds.bottom <= limit }
            .filter { !it.className.contains("Button") && it.children.isEmpty() }
            .mapNotNull { n -> n.text?.clean()?.takeIf { it.isNotEmpty() && !ClockText.isClock(it) }?.let { n to it } }
            .sortedWith(compareBy({ it.first.bounds.top }, { it.first.bounds.left }))
            .toList()
        val title = texts.firstOrNull() ?: return null
        val subtitle = texts.drop(1).firstOrNull { it.first.bounds.top >= title.first.bounds.top }?.second.orEmpty()
        return title.second to subtitle
    }

    private fun UiNode.spokenText(): String? =
        (text?.clean()?.takeIf { it.isNotEmpty() } ?: description?.clean()?.takeIf { it.isNotEmpty() })

    internal fun parseCell(raw: String): ObservedMessage? {
        val m = STAMP.findAll(raw).lastOrNull() ?: return null
        val direction = if (m.groupValues[1].equals("Sent", ignoreCase = true)) Direction.OUTGOING else Direction.INCOMING
        val minute = ClockText.minuteOfDay(m.groupValues[2])
        var body = raw.substring(0, m.range.first).trim().trimEnd(',', '\n', ' ')
        body = body.removeSuffix("edited").trimEnd(',', '\n', ' ')
        var sender: String? = null
        if (direction == Direction.INCOMING) {
            SENDER.find(body)?.let {
                sender = it.groupValues[1].trim()
                body = body.substring(it.range.last + 1).trim()
            }
        }
        if (body.isEmpty()) return null
        // A photo or voice message still counts as something said. A caption is kept behind the label.
        MEDIA.matchEntire(body)?.let { body = ((Media.label(it.groupValues[1]) ?: Media.UNREADABLE) + " " + it.groupValues[2].split(',').map(String::trim).filterNot(LENGTH::matches).filter(String::isNotEmpty).joinToString(", ")).trim() }
        return ObservedMessage(body, direction, sender, minute)
    }

    /** "Connecting…" and the like in any language, or the date that floats over the messages. Never the name of a chat. */
    private fun isPassing(title: String, empty: Boolean): Boolean =
        DATE.matches(title) || STATUS.matches(title) || empty && (title.endsWith("...") || title.endsWith("…"))

    private fun looksLikeDay(s: String): Boolean =
        s.equals("today", true) || s.equals("yesterday", true) || DAY.containsMatchIn(s)

    private companion object {
        val STAMP = Regex("""(?i)\b(Sent|Received)\s+at\s+(\d{1,2}[:.]\d{2}(?:\s*[ap]\.?m\.?)?)""")
        val SENDER = Regex("""^([^\n:]{1,40}):?\n""")
        val MEDIA = Regex("""(?i)(photo|video|sticker|voice message|gif|music|file|location|poll)(,.*)?""", RegexOption.DOT_MATCHES_ALL)
        val LENGTH = Regex("""(?i)(\d+ (hours?|minutes?|seconds?)\s*)+|\d+:\d{2}|[\d.]+ ?[KMG]B""")
        val DAY = Regex("""(?i)\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\b""")
        val DATE = Regex("""(?i)today|yesterday|(january|february|march|april|may|june|july|august|september|october|november|december) \d{1,2}(, \d{4})?|\d{1,2} (january|february|march|april|may|june|july|august|september|october|november|december)( \d{4})?""")
        val STATUS = Regex("""(?i)(connecting|updating|connecting to proxy|waiting for network)(\.{3}|…)""")
        val MEMBER_WORDS = listOf("members", "member", "subscribers")
    }
}
