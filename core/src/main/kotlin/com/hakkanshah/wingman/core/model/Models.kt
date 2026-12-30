package com.hakkanshah.wingman.core.model

enum class Platform(val id: String, val label: String) {
    WHATSAPP("whatsapp", "WhatsApp"),
    WHATSAPP_BUSINESS("whatsapp_business", "WhatsApp Business"),
    TELEGRAM("telegram", "Telegram"),
    ;

    companion object {
        fun fromId(id: String): Platform? = entries.firstOrNull { it.id == id }
    }
}

enum class Direction { INCOMING, OUTGOING, UNKNOWN }

/** Where a stored message came from. Shown to the user so partial history is never passed off as complete. */
enum class MessageSource { SCREEN, NOTIFICATION, IMPORT }

data class ChatMessage(
    val id: Long = 0,
    val text: String,
    val direction: Direction,
    val sender: String? = null,
    val timestamp: Long,
    /** False when the clock time was inferred from neighbouring messages rather than read. */
    val timestampExact: Boolean = true,
    val source: MessageSource = MessageSource.SCREEN,
)

enum class MemoryKind { FACT, PREFERENCE, COMMITMENT, TOPIC, CORRECTION,
    /** How the user talks to this person, in words. One per chat. */
    VOICE }

data class MemoryItem(
    val id: Long = 0,
    val kind: MemoryKind,
    val text: String,
    val createdAt: Long,
    val userEdited: Boolean = false,
)

enum class HistoryCoverage {
    /** Nothing stored yet. */
    NONE,

    /** Only what arrived in notifications: the user's own side is missing. */
    NOTIFICATIONS_ONLY,

    /** Messages seen on screen while Wingman was running. Gaps are possible. */
    OBSERVED,

    /** The user imported an exported chat file. */
    IMPORTED,
    ;

    companion object {
        fun of(sources: Set<MessageSource>): HistoryCoverage = when {
            MessageSource.IMPORT in sources -> IMPORTED
            MessageSource.SCREEN in sources -> OBSERVED
            MessageSource.NOTIFICATION in sources -> NOTIFICATIONS_ONLY
            else -> NONE
        }
    }
}
