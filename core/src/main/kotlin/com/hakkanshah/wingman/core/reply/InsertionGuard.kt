package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.capture.ConversationResolver
import com.hakkanshah.wingman.core.capture.ScreenReading

/** Pins a set of suggestions to the chat they were written for. */
data class InsertionTicket(val conversationId: Long, val packageName: String, val title: String)

sealed interface InsertionCheck {
    data object Ok : InsertionCheck
    data class NeedsDraftDecision(val draft: String) : InsertionCheck
    data object WrongConversation : InsertionCheck
    data object NoInput : InsertionCheck
}

/** Last check before typing. Compares the ticket with what is on screen now, not with cached state. */
object InsertionGuard {
    fun check(ticket: InsertionTicket, liveConversationId: Long?, reading: ScreenReading?): InsertionCheck = when {
        reading == null -> InsertionCheck.NoInput
        reading.packageName != ticket.packageName ||
            ConversationResolver.normalize(reading.title) != ConversationResolver.normalize(ticket.title) ||
            liveConversationId != ticket.conversationId -> InsertionCheck.WrongConversation
        !reading.hasInput -> InsertionCheck.NoInput
        !reading.draft.isNullOrBlank() -> InsertionCheck.NeedsDraftDecision(reading.draft)
        else -> InsertionCheck.Ok
    }
}
