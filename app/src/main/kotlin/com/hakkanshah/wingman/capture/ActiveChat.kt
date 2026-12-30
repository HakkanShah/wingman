package com.hakkanshah.wingman.capture

import com.hakkanshah.wingman.core.capture.ScreenReading
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/** The conversation on screen at this moment, or null when there is none. */
data class ActiveChat(
    val reading: ScreenReading,
    val conversationId: Long?,
    val captureEnabled: Boolean,
    val ambiguous: Boolean,
    /** Top edge of the keyboard or the message box, whichever is higher. The bubble stays above it. */
    val floorY: Int,
)

sealed interface InsertResult {
    /** [replaced] is what the user had typed before, if anything, so that it can be put back. */
    data class Inserted(val replaced: String?, /** Also true when the same text was there already. */ val hadDraft: Boolean = false) : InsertResult
    data object WrongChat : InsertResult

    /** Typing was not possible. The text is on the clipboard and the user can paste it. */
    data object Copied : InsertResult
}

/** Shared state between the services, the overlay and the app's own screens. */
@Singleton
class CaptureState @Inject constructor() {
    val chat = MutableStateFlow<ActiveChat?>(null)
    val accessibilityRunning = MutableStateFlow(false)
    val notificationsRunning = MutableStateFlow(false)

    /** Set when a supported app is open but its layout was not recognised. Shown in Diagnostics. */
    val unreadableSince = MutableStateFlow<Long?>(null)
}

/** What became of pressing the messaging app's send button. */
enum class SendResult {
    SENT,
    /** Not pressed, or without effect. The reply is still in the message box. */
    WAITING,
    WRONG_CHAT,
    /** Pressed, but the chat was gone before the result could be seen. */
    UNSURE,
}
