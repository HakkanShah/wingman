package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.Fixtures.msg
import com.hakkanshah.wingman.core.capture.MessageMerger
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class MergerTest {
    private val m = 60_000L
    private fun merge(a: List<com.hakkanshah.wingman.core.model.ChatMessage>, b: List<com.hakkanshah.wingman.core.model.ChatMessage>) = MessageMerger.merge(a, b, ZoneOffset.UTC)

    @Test fun `same window twice adds nothing`() {
        val w = listOf(msg("hi", at = m), msg("ok", true, 2 * m), msg("ok", true, 2 * m + 1))
        assertTrue(merge(w, w).inserts.isEmpty())
    }

    @Test fun `genuine repeats survive`() {
        assertEquals(1, merge(listOf(msg("ok", at = m)), listOf(msg("ok", at = m), msg("ok", at = m + 1))).inserts.size)
    }

    @Test fun `notification and screen copies of one message collapse`() {
        val stored = listOf(msg("coming?", at = 10 * m + 42_000, source = MessageSource.NOTIFICATION))
        assertTrue(merge(stored, listOf(msg("coming?", at = 10 * m))).inserts.isEmpty())
    }

    @Test fun `only new tail is inserted after scrolling`() {
        val stored = (1..5).map { msg("m$it", at = it * m) }
        assertEquals(listOf("m6"), merge(stored, (3..6).map { msg("m$it", at = it * m) }).inserts.map { it.text })
        assertEquals(listOf("m0"), merge(stored, (0..2).map { msg("m$it", at = it * m) }).inserts.map { it.text })
    }

    @Test fun `same text on another day is a new message`() {
        assertEquals(1, merge(listOf(msg("good morning", at = 0)), listOf(msg("good morning", at = 24 * 60 * m))).inserts.size)
    }

    @Test fun `unknown direction is filled in and truncated text completed`() {
        val long = "this is a rather long message that the notification shade decided to cut"
        val stored = listOf(msg("$long…", at = m).copy(id = 7, direction = Direction.UNKNOWN))
        val r = merge(stored, listOf(msg("$long short of the end", at = m)))
        assertTrue(r.inserts.isEmpty())
        assertEquals(7, r.updates.single().id)
        assertEquals(Direction.INCOMING, r.updates.single().direction)
        assertTrue(r.updates.single().text.endsWith("end"))
    }

    @Test fun `opposite directions never merge`() {
        assertEquals(1, merge(listOf(msg("hey", at = m)), listOf(msg("hey", true, m))).inserts.size)
    }
}
