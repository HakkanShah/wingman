package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.Platform

/**
 * WhatsApp and WhatsApp Business share a layout. Views keep stable resource names, so the adapter
 * leans on those and uses bubble position only as a second opinion on message direction.
 */
class WhatsAppAdapter(override val platform: Platform, packageName: String) : PlatformAdapter {
    override val packages = setOf(packageName)

    override fun read(root: UiNode, packageName: String): ScreenReading? {
        val title = root.findId("conversation_contact_name")?.text?.clean() ?: return null
        if (title.isEmpty()) return null
        val input = root.walk().firstOrNull(::isInput)
        val subtitle = root.findId("conversation_contact_status")?.text.orEmpty()

        val messages = mutableListOf<ObservedMessage>()
        var day: String? = null
        var sawGroupSender = false
        val listBounds = root.walk().firstOrNull { it.className.endsWith("ListView") || it.className.endsWith("RecyclerView") }
            ?.bounds ?: root.bounds

        for (row in rows(root)) {
            row.findId(*DAY_IDS)?.text?.clean()?.takeIf { it.isNotEmpty() }?.let { day = it }
            val bodies = row.walk().filter { it.shortId == "message_text" || it.shortId == "caption" }.toList()
            // Long answers, such as those of an AI, can be split over several pieces.
            val text = bodies.mapNotNull { it.text?.clean()?.takeIf(String::isNotEmpty) }.joinToString("\n")
            val sender = row.findId(*SENDER_IDS)?.text?.clean()?.trimStart('~', ' ')
            if (!sender.isNullOrEmpty()) sawGroupSender = true
            val (words, place) = if (text.isNotEmpty()) text.replace(MORE, "…") to bodies.first() else loose(row) ?: continue
            if (GONE.matches(words)) continue
            messages += ObservedMessage(
                text = words,
                direction = direction(row, place, listBounds, sender),
                sender = sender?.takeIf { it.isNotEmpty() },
                minuteOfDay = ClockText.minuteOfDay(clock(row)?.text),
                dayLabel = day,
            )
        }

        return ScreenReading(
            platform = platform,
            packageName = packageName,
            title = title,
            // A group header lists members ("Asha, Ravi, You") where a contact shows presence.
            isGroup = sawGroupSender || subtitle.count { it == ',' } >= 1 && !subtitle.contains("last seen", ignoreCase = true),
            messages = messages,
            // The microphone gives way to a send button as soon as anything is typed.
            draft = input?.draftText(looksEmpty = root.findId("voice_note_btn") != null && root.findId("send") == null),
            hasInput = input != null,
        )
    }

    override fun isInput(node: UiNode): Boolean =
        node.editable && !node.password && (node.shortId == "entry" || node.shortId == null && node.className.endsWith("EditText"))

    /** Each row is the smallest subtree holding exactly one message body or a day divider. */
    private fun rows(root: UiNode): List<UiNode> {
        val list = root.walk().firstOrNull {
            it.shortId == "list" || it.className.endsWith("ListView") || it.className.endsWith("RecyclerView")
        }
        val known = list?.children.orEmpty()
        return if (known.any { bodies(it) > 0 || clock(it) != null }) known else split(root)
    }

    /** Finds rows without knowing the container, in case an update swaps the list for something else. */
    private fun split(node: UiNode): List<UiNode> = if (bodies(node) <= 1) listOf(node) else node.children.flatMap(::split)

    private fun bodies(node: UiNode) = node.walk().count { it.shortId == "message_text" || it.shortId == "caption" }

    /**
     * A bubble without the usual text view: an answer from an AI, a photo, a voice message, or a layout that is new.
     * A printed time is what makes it a message rather than a notice. The text is whatever is not part of the frame,
     * and when there is none a label says what it was, because a skipped message would look like silence.
     */
    private fun loose(row: UiNode): Pair<String, UiNode>? {
        if (clock(row) == null || row.walk().any { it.editable }) return null
        val found = mutableListOf<UiNode>()
        fun collect(n: UiNode) {
            if (n.shortId?.let(FRAME::containsMatchIn) == true || n.className.contains("Button") || n.className.contains("Image")) return
            val said = n.words()
            if (said != null) { if (found.none { it.words() == said }) found += n } else n.children.forEach(::collect)
        }
        collect(row)
        val hints = row.walk().joinToString(" ") { "${it.shortId.orEmpty()} ${it.description.orEmpty()}" }
        val kind = Media.label(hints)
        // An answer can be nothing but a number, which otherwise is a size or a counter.
        val text = found.joinToString("\n") { it.words()!! }.ifEmpty {
            val time = clock(row)
            row.walk().filter { it !== time && !it.className.contains("Button") && it.shortId?.let(FRAME::containsMatchIn) != true }
                .mapNotNull { it.text?.clean() }.firstOrNull { kind == null && it.any(Char::isLetterOrDigit) && !DURATION.matches(it) }.orEmpty()
        }.replace(MORE, "…")
        val place = found.maxByOrNull { it.bounds.width } ?: UiNode()
        return when {
            text.isEmpty() -> kind ?: Media.UNREADABLE
            CALLED.containsMatchIn(text) -> if (text.startsWith("missed", ignoreCase = true)) Media.MISSED_CALL else Media.CALL
            // Descriptions of buttons and sliders, not words.
            kind != null && found.none { !it.text.isNullOrBlank() } -> kind
            kind == "[document]" -> "$kind $text"
            else -> text
        } to place
    }

    private fun UiNode.words(): String? = (text?.clean()?.takeIf { it.isNotEmpty() } ?: description?.clean()?.takeIf { it.isNotEmpty() && children.isEmpty() })
        ?.takeIf { t -> !ClockText.isClock(t) && !LABEL.matches(t) }

    private fun clock(row: UiNode): UiNode? = row.walk().firstOrNull { it.shortId == "date" && !it.text.isNullOrBlank() } ?: row.walk().lastOrNull { n -> n.text?.let(ClockText::isClock) == true }

    private fun direction(row: UiNode, body: UiNode, list: Bounds, sender: String?): Direction {
        // Delivery ticks exist only on messages the user sent.
        if (row.findId("status") != null) return Direction.OUTGOING
        if (!sender.isNullOrEmpty()) return Direction.INCOMING
        if (list.width <= 0 || body.bounds.width <= 0) return if (clock(row) != null) Direction.INCOMING else Direction.UNKNOWN
        val leftGap = body.bounds.left - list.left
        val rightEdge = clock(row)?.bounds?.right?.let { maxOf(it, body.bounds.right) } ?: body.bounds.right
        val rightGap = list.right - rightEdge
        val margin = list.width / 12
        return when {
            leftGap + margin < rightGap -> Direction.INCOMING
            rightGap + margin < leftGap -> Direction.OUTGOING
            // Wide bubble with no ticks. Sent messages always carry a status view, so this is received.
            leftGap < rightGap || clock(row) != null -> Direction.INCOMING
            else -> Direction.UNKNOWN
        }
    }

    private companion object {
        val DAY_IDS = arrayOf("conversation_row_date_divider", "conversation_text_date_divider", "date_divider")
        /** Parts of a row that are not what was said. */
        val FRAME = Regex("(?i)quoted|reaction|^date$|status|name_in_group|divider|avatar|profile|button|btn|forward|starred|edited|duration|size")
        val LABEL = Regex("""(?i)HD|GIF|\+?\d+|[\d.,]+\s?[km]?b|[\d.]+\s?[x×]|\W+""")
        val DURATION = Regex("""\d+:\d{2}(:\d{2})?""")
        val CALLED = Regex("(?i)^(missed |incoming |outgoing )?(group )?(voice|video|audio) call\\b")
        val GONE = Regex("(?i)(this message was deleted|you deleted this message)\\.?")
        /** A long message is folded up behind this. The dots tell the merger that there is more. */
        val MORE = Regex("(?i)\\s*(…|\\.\\.\\.)\\s*(read more|और पढ़ें)$")
        val SENDER_IDS = arrayOf("name_in_group_tv", "name_in_group")
    }
}

internal fun String.clean(): String = ClockText.normalizeSpaces(this).trim()

/**
 * What the user typed, or null. Some apps report the grey "Message" placeholder as ordinary text with
 * no hint attached, so a known placeholder, or a short text while the app itself shows an
 * empty message box ([looksEmpty]), is not a draft.
 */
internal fun UiNode.draftText(looksEmpty: Boolean = false): String? {
    if (showingHint) return null
    val value = text?.clean().orEmpty()
    if (value.isEmpty() || value == hint?.clean() || value.lowercase().trimEnd('.', '…', ' ') in PLACEHOLDERS) return null
    return value.takeUnless { looksEmpty && it.length <= 24 }
}

private val PLACEHOLDERS = setOf(
    "message", "type a message", "write a message", "मैसेज", "मैसेज लिखें", "संदेश", "मेसेज", "মেসেজ", "মেসেজ লিখুন", "বার্তা",
    "پیغام", "رسالة", "mensaje", "mensagem", "nachricht", "messaggio", "pesan", "செய்தி", "సందేశం",
)
