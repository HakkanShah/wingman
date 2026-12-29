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
            val body = row.findId("message_text", "caption") ?: continue
            val text = body.text?.clean().orEmpty()
            if (text.isEmpty()) continue
            val sender = row.findId(*SENDER_IDS)?.text?.clean()?.trimStart('~', ' ')
            if (!sender.isNullOrEmpty()) sawGroupSender = true
            messages += ObservedMessage(
                text = text,
                direction = direction(row, body, listBounds, sender),
                sender = sender?.takeIf { it.isNotEmpty() },
                minuteOfDay = ClockText.minuteOfDay(row.findId("date")?.text),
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
        return if (known.any { bodies(it) > 0 }) known else split(root)
    }

    /** Finds rows without knowing the container, in case an update swaps the list for something else. */
    private fun split(node: UiNode): List<UiNode> = if (bodies(node) <= 1) listOf(node) else node.children.flatMap(::split)

    private fun bodies(node: UiNode) = node.walk().count { it.shortId == "message_text" || it.shortId == "caption" }

    private fun direction(row: UiNode, body: UiNode, list: Bounds, sender: String?): Direction {
        // Delivery ticks exist only on messages the user sent.
        if (row.findId("status") != null) return Direction.OUTGOING
        if (!sender.isNullOrEmpty()) return Direction.INCOMING
        if (list.width <= 0 || body.bounds.width <= 0) return Direction.UNKNOWN
        val leftGap = body.bounds.left - list.left
        val rightEdge = row.findId("date")?.bounds?.right?.let { maxOf(it, body.bounds.right) } ?: body.bounds.right
        val rightGap = list.right - rightEdge
        val margin = list.width / 12
        return when {
            leftGap + margin < rightGap -> Direction.INCOMING
            rightGap + margin < leftGap -> Direction.OUTGOING
            // Wide bubble with no ticks. Sent messages always carry a status view, so this is received.
            leftGap < rightGap -> Direction.INCOMING
            else -> Direction.UNKNOWN
        }
    }

    private companion object {
        val DAY_IDS = arrayOf("conversation_row_date_divider", "conversation_text_date_divider", "date_divider")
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
