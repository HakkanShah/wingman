package com.hakkanshah.wingman.core.capture

import com.hakkanshah.wingman.core.model.Platform

data class KnownConversation(
    val id: Long,
    val platform: Platform,
    /** Stable id from the notification shortcut, when the messaging app supplies one. */
    val externalKey: String?,
    val title: String,
    val recentTexts: List<String> = emptyList(),
)

data class ConversationSighting(
    val platform: Platform,
    val title: String,
    val externalKey: String? = null,
    val visibleTexts: List<String> = emptyList(),
)

sealed interface Resolution {
    data class Existing(val id: Long, val attachKey: Boolean = false) : Resolution
    data object CreateNew : Resolution

    /** Two or more contacts share this name and nothing tells them apart yet. Do not store or guess. */
    data class Ambiguous(val candidates: List<Long>) : Resolution
}

/** Decides which stored conversation a sighting belongs to without merging people who share a name. */
object ConversationResolver {
    fun resolve(sighting: ConversationSighting, known: List<KnownConversation>): Resolution {
        val samePlatform = known.filter { it.platform == sighting.platform }
        sighting.externalKey?.let { key ->
            samePlatform.firstOrNull { it.externalKey == key }?.let { return Resolution.Existing(it.id) }
        }
        val sameName = samePlatform.filter { normalize(it.title) == normalize(sighting.title) }

        if (sighting.externalKey != null) {
            // A keyed sighting may claim a screen-only record, but only when messages prove the link
            // or when it is the sole holder of that name.
            val unkeyed = sameName.filter { it.externalKey == null }
            val proven = unkeyed.filter { overlap(it, sighting) > 0 }
            return when {
                proven.size == 1 -> Resolution.Existing(proven.single().id, attachKey = true)
                unkeyed.size == 1 && sameName.size == 1 -> Resolution.Existing(unkeyed.single().id, attachKey = true)
                else -> Resolution.CreateNew
            }
        }
        return when (sameName.size) {
            0 -> Resolution.CreateNew
            1 -> Resolution.Existing(sameName.single().id)
            else -> {
                val ranked = sameName.map { it to overlap(it, sighting) }.sortedByDescending { it.second }
                if (ranked[0].second > ranked[1].second) Resolution.Existing(ranked[0].first.id)
                else Resolution.Ambiguous(sameName.map { it.id })
            }
        }
    }

    private fun overlap(k: KnownConversation, s: ConversationSighting): Int {
        val recent = k.recentTexts.filterNot(Media::only).map(::normalize).filter { it.length >= 4 }.toSet()
        return s.visibleTexts.map(::normalize).toSet().count { it in recent }
    }

    fun normalize(s: String): String = ClockText.normalizeSpaces(s).replace(Regex("\\s+"), " ").trim().lowercase()
}
