package com.hakkanshah.wingman.core.ai

import kotlinx.serialization.Serializable

@Serializable
data class SavedKey(val name: String, val key: String) {
    /** Enough to tell two keys apart, and useless to anybody who reads it over a shoulder. */
    val masked: String get() = if (key.length < 12) "••••" else "${key.take(4)}••••${key.takeLast(4)}"
    override fun toString() = "SavedKey($name)"
}

/** Several keys of one provider. One is in use, and only the user changes which. */
object Keys {
    /** The list after [active] was saved in place of [before]. */
    fun settle(all: List<SavedKey>, active: String, before: String): List<SavedKey> = when {
        active.isBlank() -> all.filter { it.key != before }
        all.any { it.key == active } -> all
        all.any { it.key == before } -> all.map { if (it.key == before) it.copy(key = active) else it }
        else -> all + SavedKey(freeName(all), active)
    }

    /** Null when the key is empty or already there. */
    fun add(all: List<SavedKey>, name: String, key: String): List<SavedKey>? {
        val k = key.trim()
        if (k.isEmpty() || all.any { it.key == k }) return null
        return all + SavedKey(name.trim().take(30).ifEmpty { freeName(all) }, k)
    }

    fun freeName(all: List<SavedKey>): String = generateSequence(1) { it + 1 }.map { "Key $it" }.first { n -> all.none { it.name == n } }
}
