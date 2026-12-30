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
    private val gap = Regex("""\[[^\]]{1,40}]""")

    /**
     * @param typed what was in the message box before. It may have been meant to stay.
     * @param shownMs how long the reply had been on screen. A tap that was already on its way was meant for something else.
     */
    fun allows(text: String, typed: String?, shownMs: Long) = text.isNotBlank() && typed.isNullOrBlank() && !gap.containsMatchIn(text) && shownMs >= SETTLED_MS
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
