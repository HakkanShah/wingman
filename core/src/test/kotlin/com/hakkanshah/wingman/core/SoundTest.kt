package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.sound.Arrival
import com.hakkanshah.wingman.core.sound.Pace
import org.junit.Assert.*
import org.junit.Test

class SoundTest {
    @Test fun `a slow turn ticks for every mode and a fast one does not rattle`() {
        assertEquals(5, Pace(50).let { p -> (0L..4L).count { p.allows(it * 120) } })
        assertEquals(4, Pace(50).let { p -> (0L..19L).count { p.allows(it * 10) } })
    }

    @Test fun `replies are announced once however many times they change`() {
        val a = Arrival()
        assertFalse(a.due(1, readable = false, ready = false))
        assertTrue(a.due(1, readable = true, ready = false))
        repeat(5) { assertFalse(a.due(1, readable = true, ready = false)) }
        // Held to be changed, let go again, and then other replies.
        assertFalse(a.due(1, readable = false, ready = false))
        assertFalse(a.due(1, readable = true, ready = false))
        assertTrue(a.due(2, readable = true, ready = false))
    }

    @Test fun `replies that were already written come back in silence`() {
        val a = Arrival()
        assertFalse(a.due(0, readable = true, ready = true))
        assertTrue(a.due(1, readable = true, ready = false))
        assertFalse(a.due(2, readable = true, ready = true))
    }

    @Test fun `a suggestion nobody asked for is announced, and only the first`() {
        val a = Arrival(unasked = true)
        assertTrue(a.due(0, readable = true, ready = true))
        assertFalse(a.due(0, readable = true, ready = true))
        assertFalse(a.due(1, readable = true, ready = true))
    }
}
