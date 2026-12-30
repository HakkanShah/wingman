package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.Platform

data class ObservedMessage(
    val text: String,
    val direction: Direction,
    val sender: String? = null,
    /** Minutes since midnight as printed in the bubble, or null when the app did not expose it. */
    val minuteOfDay: Int? = null,
    /** Text of the closest date divider above the message, e.g. "Yesterday". */
    val dayLabel: String? = null,
)

data class ScreenReading(
    val platform: Platform,
    val packageName: String,
    val title: String,
    val isGroup: Boolean,
    val messages: List<ObservedMessage>,
    /** Text the user has typed but not sent. Null when there is no draft. */
    val draft: String?,
    val hasInput: Boolean,
)

/**
 * Knows how one messaging app lays out a conversation. Returning null means "this is not a
 * conversation screen I recognise"; adapters must never guess.
 */
interface PlatformAdapter {
    val platform: Platform
    val packages: Set<String>

    fun read(root: UiNode, packageName: String): ScreenReading?

    /** True for the node that takes the reply text. Used on the live tree at insertion time. */
    fun isInput(node: UiNode): Boolean

    /** True for the button that sends what is in [input]. Only buttons in the same row count, never one inside a message. */
    fun isSend(node: UiNode, input: Bounds): Boolean {
        val named = node.shortId == "send" || listOf(node.description, node.text).any { it?.trim()?.lowercase() in SEND }
        return named && !node.editable && node.bounds.width > 0 && node.bounds.left >= input.left + input.width / 2 && node.bounds.bottom > input.top && node.bounds.top < input.bottom
    }

    private companion object {
        /** Telegram has no ids, only what a screen reader says. */
        val SEND = setOf("send", "send message", "भेजें", "পাঠান")
    }
}

class AdapterRegistry(val adapters: List<PlatformAdapter>) {
    fun forPackage(packageName: String): PlatformAdapter? = adapters.firstOrNull { packageName in it.packages }
    val packages: Set<String> get() = adapters.flatMap { it.packages }.toSet()

    companion object {
        fun default() = AdapterRegistry(
            listOf(
                WhatsAppAdapter(Platform.WHATSAPP, "com.whatsapp"),
                WhatsAppAdapter(Platform.WHATSAPP_BUSINESS, "com.whatsapp.w4b"),
                TelegramAdapter(),
            ),
        )
    }
}
