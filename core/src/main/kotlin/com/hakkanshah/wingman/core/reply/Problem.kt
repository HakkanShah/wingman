package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.ai.LlmError
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.ai.ProviderId

/**
 * Why there are no replies, in words that can be taken in at a glance.
 *
 * @param note one short line under the title, for the kinds where it never changes.
 * @param retryAt when a provider is available again, if that is known.
 * @param since when this was found out, so a countdown knows how far it is.
 * @param link the screen where it can be put right, see [Links].
 * @param auto whether Wingman tries again by itself at [retryAt].
 */
data class Problem(val kind: Kind, val title: String, val note: String? = null, val retryAt: Long? = null, val since: Long = 0, val auto: Boolean = false, val link: String? = null) {
    enum class Kind { BUSY, LIMIT, DAILY, NO_PROVIDER, KEY, SETUP, OFFLINE, FAILED, MEMORY_OFF, MEMORY_LOST, SAME_NAME }
    /** The one thing there is to do about it. */
    enum class Fix { RETRY, OPEN }

    fun waiting(now: Long) = retryAt != null && now < retryAt
    /** A wait that is short enough to watch. */
    fun counting(now: Long) = kind == Kind.BUSY && waiting(now)
    fun seconds(now: Long): Int = (((retryAt ?: now) - now + 999) / 1000).toInt().coerceAtLeast(0)
    /** How much of the wait is left, from 1 to 0. */
    fun left(now: Long): Float = if (retryAt == null || retryAt <= since) 0f else ((retryAt - now).toFloat() / (retryAt - since)).coerceIn(0f, 1f)
    /** How long until what is shown changes: a second in a countdown, a minute in a long wait. */
    fun tick(now: Long): Long = (((retryAt ?: now) - now - 1).coerceAtLeast(0) % (if (kind == Kind.BUSY) 1_000 else 60_000)) + 1

    fun fix(now: Long): Fix? = when (kind) {
        // Asking a provider that is still resting does nothing, so there is no button for it.
        Kind.BUSY -> if (auto || waiting(now)) null else Fix.RETRY
        // Another provider is the only way to a reply before then.
        Kind.LIMIT -> if (waiting(now)) Fix.OPEN else Fix.RETRY
        Kind.DAILY, Kind.NO_PROVIDER, Kind.KEY, Kind.SETUP, Kind.MEMORY_OFF -> Fix.OPEN
        Kind.OFFLINE, Kind.FAILED -> Fix.RETRY
        Kind.MEMORY_LOST, Kind.SAME_NAME -> null
    }

    /** What the button says. */
    fun action(now: Long): String? = when (fix(now)) {
        null -> null
        Fix.RETRY -> "Retry"
        Fix.OPEN -> when (kind) { Kind.LIMIT -> "Providers"; Kind.DAILY -> "Raise it"; Kind.NO_PROVIDER -> "Set up"; Kind.MEMORY_OFF -> "Turn on"; else -> "Fix" }
    }

    fun detail(now: Long): String? = when (kind) {
        Kind.BUSY -> if (auto) "Trying again for you" else if (waiting(now)) "Try again in a moment" else "You can try again"
        Kind.LIMIT -> if (waiting(now)) "Back in ${time(seconds(now))}" else "You can try again"
        else -> note
    }

    /** All of it as one sentence, to be read out once and not with every second. */
    fun spoken(now: Long): String = when {
        counting(now) -> "$title. ${if (auto) "Trying again for you" else "You can try again"} in ${count(seconds(now), "second")}"
        else -> listOfNotNull(title, detail(now)).joinToString(". ")
    }

    companion object {
        /** Longer than this, nobody keeps the replies open. */
        const val WATCHABLE_MS = 90_000L

        private val keyRejected = LlmError.InvalidKey().message
        private val offline = LlmError.Network().message
        private val slow = LlmError.Timeout().message
        private val declined = LlmError.Blocked().message
        private val noModel = LlmError.ModelUnavailable("").message.orEmpty().substringAfterLast('"')

        fun memoryOff(chat: Long) = Problem(Kind.MEMORY_OFF, "Memory is off", "For this chat", link = Links.chatOptions(chat))
        val sameName = Problem(Kind.SAME_NAME, "Two chats, same name", "Scroll up a little")
        val noMemory = Problem(Kind.MEMORY_LOST, "Couldn't open memory", "Close this and try again")
        val failed = Problem(Kind.FAILED, "Couldn't write a reply")

        /** @param again Wingman has already tried again by itself, and must not go on doing so. */
        fun of(e: NoProviderException, now: Long, again: Boolean = false): Problem {
            if (e.kind == NoProviderException.Kind.NOT_CONFIGURED) return Problem(Kind.NO_PROVIDER, "Add an AI provider", "Groq is free", link = Links.PROVIDERS)
            if (e.kind == NoProviderException.Kind.DAILY_LIMIT) return Problem(Kind.DAILY, "Daily limit reached", "The one you set", link = e.attempts.firstOrNull()?.let { Links.provider(it.provider, Links.Field.LIMIT) } ?: Links.PROVIDERS)
            val back = e.retryAt?.takeIf { it > now }
            // A provider that is back in seconds gets there sooner than the user can repair another one.
            if (back != null && back - now <= WATCHABLE_MS) return Problem(Kind.BUSY, if (again) "Still busy" else "Busy right now", retryAt = back, since = now, auto = !again)
            e.attempts.firstNotNullOfOrNull { broken(it.provider, it.reason) }?.let { return it }
            if (back != null) return Problem(Kind.LIMIT, "Limit reached", retryAt = back, since = now, link = Links.PROVIDERS)
            // It was resting when it was asked, and has come back since.
            if (e.kind == NoProviderException.Kind.COOLING_DOWN) return Problem(Kind.BUSY, if (again) "Still busy" else "Busy right now")
            if (e.attempts.isNotEmpty() && e.attempts.all { it.reason == offline }) return Problem(Kind.OFFLINE, "No connection")
            val last = e.attempts.lastOrNull() ?: return failed
            val who = short(last.provider) ?: "Your provider"
            return failed.copy(note = when (last.reason) { slow -> "$who took too long"; declined -> "$who declined this chat"; offline -> "Couldn't reach ${short(last.provider) ?: "your provider"}"; else -> null })
        }

        /** What only the user can put right. */
        private fun broken(id: ProviderId, reason: String): Problem? = when {
            reason == keyRejected -> Problem(Kind.KEY, short(id)?.let { "$it key rejected" } ?: "Key rejected", "Paste it again", link = Links.provider(id, Links.Field.KEY))
            reason.endsWith(noModel) -> Problem(Kind.SETUP, "Model not available", listOfNotNull("Pick another", short(id)?.let { "for $it" }).joinToString(" "), link = Links.provider(id, Links.Field.MODEL))
            "address" in reason -> Problem(Kind.SETUP, "Wrong address", "Check your endpoint", link = Links.provider(id, Links.Field.ADDRESS))
            else -> null
        }

        /** The name people use, short enough for a title. */
        private fun short(id: ProviderId): String? = when (id) {
            ProviderId.GEMINI -> "Gemini"
            ProviderId.CLOUDFLARE -> "Cloudflare"
            ProviderId.CUSTOM -> null
            else -> id.label
        }

        private fun count(n: Int, unit: String) = "$n $unit${if (n == 1) "" else "s"}"
        private fun time(seconds: Int): String {
            val minutes = (seconds + 59) / 60
            return if (minutes < 90) count(minutes, "minute") else count((minutes + 30) / 60, "hour")
        }
    }
}
