package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.capture.Media
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction

/** What is known about how the user talks in one chat. */
class Twin(val own: StyleProfile, val style: StyleProfile, val samples: List<String>, val exchanges: List<Exchange>) {
    companion object {
        private const val ENOUGH = 8

        /**
         * @param chat this chat, oldest first.
         * @param others the user's other chats, oldest first.
         * @param written replies that came from Wingman. They are left out, or it would slowly learn to sound like itself.
         */
        fun of(chat: List<ChatMessage>, others: List<List<ChatMessage>> = emptyList(), written: (ChatMessage) -> Boolean = { false }): Twin {
            fun byHand(all: List<ChatMessage>) = all.filter { it.direction != Direction.OUTGOING || !written(it) }
            val own = StyleAnalyzer.analyze(byHand(chat).takeLast(800))
            val lines = byHand(chat).filter { it.direction == Direction.OUTGOING && usable(it.text) }.map { it.text }.takeLast(40).asReversed().distinctBy(Exchanges::key).take(12).asReversed()
            val exchanges = Exchanges.of(chat, written)
            if (own.reliable) return Twin(own, own, lines, exchanges)
            // A chat that is new or hardly seen. People talk alike to people of the same kind, so those chats stand in.
            val here = Register.of(chat)
            val near = others.map { byHand(it) }.map { it to here.likeness(Register.of(it)) }.filter { it.second >= 2 }.sortedByDescending { it.second }.map { it.first }
            val kindred = StyleAnalyzer.analyze(near.take(5).flatten()).let { k ->
                // Nothing is assumed about how close these two are until the chat itself shows it.
                val h = k.habits
                k.copy(expressions = emptyList(), general = true, habits = h.copy(
                    closeness = here.closeness, address = if (here.closeness == null) emptyList() else h.address,
                    cuss = if (here.swears) h.cuss else emptyList(), cussRate = if (here.swears) h.cussRate else 0.0, swears = here.swears && h.swears,
                ))
            }
            val style = if (kindred.reliable) kindred else StyleAnalyzer.general(others.flatMap(::byHand)).takeIf { it.reliable } ?: own
            return Twin(own, style, if (kindred.reliable) (everyday(near, others.map(::byHand), here.swears) + lines).takeLast(12) else lines, exchanges)
        }

        private fun usable(text: String) = text.length in 2..160 && !Media.only(text)

        /**
         * Lines from other chats that say nothing about anyone: short, without numbers, and made only of words the user
         * says to at least three people. What was told to one person never turns up in the chat with another.
         */
        internal fun everyday(near: List<List<ChatMessage>>, all: List<List<ChatMessage>>, rough: Boolean): List<String> {
            fun sent(c: List<ChatMessage>) = c.filter { it.direction == Direction.OUTGOING }.map { it.text.trim() }.filter(::usable)
            val spread = all.map { c -> sent(c).flatMap(TextTokens::words).toSet() }.flatten().groupingBy { it }.eachCount()
            return near.take(5).flatMap { c ->
                sent(c).filter { t -> TextTokens.words(t).let { w -> w.size in 2..7 && w.none { it.any(Char::isDigit) } && (rough || !Swearing.isIn(t)) && w.all { (spread[it] ?: 0) >= 3 || Swearing.isIn(it) || !TextTokens.telling(it) } } }.takeLast(8)
            }.distinctBy(Exchanges::key).take(8)
        }
    }
}
