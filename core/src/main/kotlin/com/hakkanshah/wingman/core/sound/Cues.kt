package com.hakkanshah.wingman.core.sound

/** Lets a sound through only so often, so that a fast spin of the wheel is a purr and not a rattle. */
class Pace(private val gapMs: Long) {
    private var last: Long? = null

    fun allows(now: Long): Boolean {
        if (last?.let { now - it < gapMs } == true) return false
        last = now
        return true
    }
}

/**
 * Decides when replies are announced: once for each set, when the first of them can be read.
 *
 * @param unasked the replies open by themselves. The first set is then announced even though it was written before.
 */
class Arrival(private var unasked: Boolean = false) {
    private var heard: Int? = null

    /**
     * @param set changes with every new set of replies, and stays the same while they stream in.
     * @param ready the set had been written before. Someone who taps to see it again is not told that it arrived.
     */
    fun due(set: Int, readable: Boolean, ready: Boolean): Boolean {
        if (!readable || set == heard) return false
        heard = set
        return (!ready || unasked).also { unasked = false }
    }
}
