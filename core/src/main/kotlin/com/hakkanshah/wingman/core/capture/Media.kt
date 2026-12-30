package com.hakkanshah.wingman.core.capture

/**
 * Photos, voice messages and the like have no words to read, but they are still something that was said.
 * Leaving them out makes the user look like the last one to speak, so a short label takes their place.
 */
object Media {
    const val MISSED_CALL = "[missed call]"
    const val CALL = "[call]"
    const val UNREADABLE = "[a message that can't be read]"
    private val kinds = listOf(
        "voice message" to Regex("(?i)voice|audio|ptt"),
        "sticker" to Regex("(?i)sticker"),
        "GIF" to Regex("(?i)\\bgif\\b"),
        "video" to Regex("(?i)video"),
        "document" to Regex("(?i)document"),
        "location" to Regex("(?i)location"),
        "contact card" to Regex("(?i)vcard|contact_card"),
        "poll" to Regex("(?i)poll"),
        "photo" to Regex("(?i)photo|image|picture"),
    )
    private val label = Regex("""\[(?:${kinds.joinToString("|") { it.first }}|missed call|call|a message that can't be read)]""")

    /** WhatsApp writes "📷 Photo" or "🎤 Voice message (0:12)" in notifications. */
    private val notified = Regex("""(?i)^[^\p{L}\p{N}\s]+\s*(?:\d+\s+)?(photo|video|sticker|gif|voice message|audio|document|location)s?\s*(?:\(\d+:\d{2}\))?$""")

    fun label(hints: String): String? = kinds.firstOrNull { it.second.containsMatchIn(hints) }?.let { "[${it.first}]" }

    /** True when the text is only a label, with no words anyone wrote. */
    fun only(text: String): Boolean = label.matches(normalize(text).trim())

    fun normalize(text: String): String = notified.matchEntire(text.trim())?.let { label(it.groupValues[1]) } ?: text
}
