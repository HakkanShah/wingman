package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.capture.ConversationResolver
import com.hakkanshah.wingman.core.capture.ScreenReading

/** Pins a set of suggestions to the chat they were written for. */
data class InsertionTicket(val conversationId: Long, val packageName: String, val title: String)

sealed interface InsertionCheck {
    /** [draft] is text the user had typed, which the reply will replace and Undo brings back. */
    data class Ok(val draft: String?) : InsertionCheck
    data object WrongConversation : InsertionCheck
    data object NoInput : InsertionCheck
}

/** Decides whether a tap on a reply may also press send, for users who switched that on. */
object SendRule {
    /** Longer than it takes to notice that what is under the finger has changed. */
    const val SETTLED_MS = 450L
    /** Anything longer may be cut off on the glass, and nobody should send what they could not read. */
    const val READABLE = 180
    private val gap = Regex("""\[[^\]]{1,40}]""")
    private val spaces = Regex("[\\s\\u00A0\\u202F\\u200E\\u200F]+")

    /** @param hadDraft something was in the message box before. It may have been meant to stay. */
    fun allows(text: String, hadDraft: Boolean) = text.isNotBlank() && !hadDraft && text.length <= READABLE && !gap.containsMatchIn(text)

    /** @param shownMs how long the reply had been on screen. A tap that was already on its way was meant for something else. */
    fun settled(shownMs: Long) = shownMs >= SETTLED_MS

    /** Message boxes change unusual spaces, which does not make it another text. */
    fun same(a: String?, b: String?) = a.orEmpty().replace(spaces, " ").trim() == b.orEmpty().replace(spaces, " ").trim()
}

/** Last check before typing. Compares the ticket with what is on screen now, not with cached state. */
object InsertionGuard {
    fun check(ticket: InsertionTicket, liveConversationId: Long?, reading: ScreenReading?): InsertionCheck = when {
        reading == null -> InsertionCheck.NoInput
        reading.packageName != ticket.packageName ||
            ConversationResolver.normalize(reading.title) != ConversationResolver.normalize(ticket.title) ||
            liveConversationId != ticket.conversationId -> InsertionCheck.WrongConversation
        !reading.hasInput -> InsertionCheck.NoInput
        else -> InsertionCheck.Ok(reading.draft?.takeIf { it.isNotBlank() })
    }
}
