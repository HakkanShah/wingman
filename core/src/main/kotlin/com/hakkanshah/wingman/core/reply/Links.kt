package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.ai.ProviderId

/** Where a button outside the app leads to inside it. Each one is also the route of that screen. */
object Links {
    /** The field of a provider's page that has to be changed. */
    enum class Field { KEY, MODEL, ADDRESS, LIMIT }

    const val UPDATES = "update"
    const val PROVIDERS = "providers"
    fun provider(id: ProviderId, field: Field) = "provider/${id.id}?at=${field.name}"
    /** The page of a chat, at the switch for its memory. */
    fun chatOptions(id: Long) = "chat/$id?tab=OPTIONS"

    private val chat = Regex("""chat/\d{1,18}\?tab=OPTIONS""")
    private val all = setOf(UPDATES, PROVIDERS) + ProviderId.entries.flatMap { id -> Field.entries.map { provider(id, it) } }

    /** Any app can ask Wingman to open something, so only what is made here counts. */
    fun known(link: String?): String? = link?.takeIf { it in all || chat.matches(it) }
}
