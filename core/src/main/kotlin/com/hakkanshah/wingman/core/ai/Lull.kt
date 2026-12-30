package com.hakkanshah.wingman.core.ai

/**
 * Finds a quiet moment for work nobody waits for. Free plans count tokens per minute, so a summary sent
 * right after a reply takes the room the next reply needs.
 */
class Lull(private val quietMs: Long = 75_000, private val clock: () -> Long = System::currentTimeMillis) {
    @Volatile private var last = 0L

    /** Call whenever something is asked of a provider. */
    fun busy() { last = clock() }

    /** How long until it has been quiet for long enough, or 0. A clock that was set back does not make it wait longer. */
    fun remaining(): Long = (last + quietMs - clock()).coerceIn(0, quietMs)
}
