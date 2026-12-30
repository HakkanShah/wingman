package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.Fixtures.telegram
import com.hakkanshah.wingman.core.Fixtures.waRow
import com.hakkanshah.wingman.core.Fixtures.whatsApp
import com.hakkanshah.wingman.core.capture.*
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.Platform
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CaptureTest {
    private val wa = WhatsAppAdapter(Platform.WHATSAPP, "com.whatsapp")
    private val tg = TelegramAdapter()

    @Test fun `whatsapp reads title, direction, time and day`() {
        val r = wa.read(whatsApp(rows = listOf(waRow("kal ka plan?", false, day = "Yesterday"), waRow("haan pakka", true, "7:15\u202FPM"))), "com.whatsapp")!!
        assertEquals("Rohan", r.title)
        assertFalse(r.isGroup)
        assertEquals(listOf(Direction.INCOMING, Direction.OUTGOING), r.messages.map { it.direction })
        assertEquals(listOf(19 * 60 + 12, 19 * 60 + 15), r.messages.map { it.minuteOfDay })
        assertEquals("Yesterday", r.messages[1].dayLabel)
        assertNull(r.draft)
        assertTrue(r.hasInput)
    }

    @Test fun `whatsapp keeps group senders apart`() {
        val r = wa.read(whatsApp("Trip", "Asha, Ravi, You", listOf(waRow("who books?", false, sender = "Asha"), waRow("me", false, sender = "~ Ravi"))), "com.whatsapp")!!
        assertTrue(r.isGroup)
        assertEquals(listOf("Asha", "Ravi"), r.messages.map { it.sender })
    }

    @Test fun `whatsapp messages are found even if the list container changes`() {
        fun rename(n: UiNode): UiNode = n.copy(
            className = n.className.replace("ListView", "ViewGroup").replace("RecyclerView", "ViewGroup"),
            viewId = n.viewId?.takeUnless { it.endsWith("/list") }, children = n.children.map(::rename),
        )
        val rows = listOf(waRow("hey", false, day = "Yesterday"), waRow("yes", true), waRow("dinner?", false))
        val r = wa.read(rename(whatsApp(rows = rows)), "com.whatsapp")!!
        assertEquals(listOf("hey", "yes", "dinner?"), r.messages.map { it.text })
        assertEquals(listOf(Direction.INCOMING, Direction.OUTGOING, Direction.INCOMING), r.messages.map { it.direction })
        assertEquals("Yesterday", r.messages.last().dayLabel)
    }

    @Test fun `whatsapp presence line with a comma is not a group`() {
        assertFalse(wa.read(whatsApp(subtitle = "last seen today, 7:10 PM", rows = listOf(waRow("hi there", false))), "com.whatsapp")!!.isGroup)
    }

    @Test fun `existing draft is reported and hint is not mistaken for one`() {
        assertEquals("ruk", wa.read(whatsApp(rows = emptyList(), draft = "ruk"), "com.whatsapp")!!.draft)
        assertNull(tg.read(telegram(cells = emptyList()), "org.telegram.messenger")!!.draft)
    }

    @Test fun `placeholder reported as plain text is not a draft`() {
        fun box(text: String, button: String) = whatsApp(rows = emptyList()).let { r ->
            r.copy(children = r.children.filterNot { it.editable } +
                UiNode("android.widget.EditText", "com.whatsapp:id/entry", text = text, editable = true, bounds = Bounds(120, 2180, 900, 2280)) +
                UiNode("android.widget.ImageButton", "com.whatsapp:id/$button", bounds = Bounds(920, 2180, 1060, 2280)))
        }
        fun draft(text: String, button: String) = wa.read(box(text, button), "com.whatsapp")!!.draft
        assertNull(draft("Message", "voice_note_btn"))
        assertNull(draft("Message", "some_new_button"))
        assertNull(draft("Beskjed", "voice_note_btn"))
        assertEquals("message me later", draft("message me later", "send"))
    }

    @Test fun `screens that are not conversations yield nothing`() {
        assertNull(wa.read(UiNode("android.widget.FrameLayout", children = listOf(UiNode(text = "Chats"))), "com.whatsapp"))
        assertNull(tg.read(UiNode("android.widget.FrameLayout", children = listOf(UiNode(text = "Telegram"))), "org.telegram.messenger"))
    }

    @Test fun `password fields are never an input target`() {
        assertFalse(wa.isInput(UiNode("android.widget.EditText", editable = true, password = true)))
        assertFalse(tg.isInput(UiNode("android.widget.EditText", editable = true, password = true)))
    }

    @Test fun `telegram parses spoken descriptions`() {
        val r = tg.read(telegram(cells = listOf("December 28", "are you coming?\nReceived at 10:32 AM", "yes, at 6\nSent at 10:33 AM, Seen", "Photo, Received at 10:35 AM")), "org.telegram.messenger")!!
        assertEquals("Asha", r.title)
        assertEquals(listOf("are you coming?" to Direction.INCOMING, "yes, at 6" to Direction.OUTGOING, "[photo]" to Direction.INCOMING), r.messages.map { it.text to it.direction })
        assertEquals("December 28", r.messages[0].dayLabel)
        assertEquals(633, r.messages[1].minuteOfDay)
    }

    @Test fun `telegram group gets senders`() {
        val r = tg.read(telegram("Design", "12 members", listOf("Asha\nfinal files by Monday\nReceived at 17:03")), "org.telegram.messenger")!!
        assertTrue(r.isGroup)
        assertEquals("Asha", r.messages.single().sender)
        assertEquals("final files by Monday", r.messages.single().text)
    }

    @Test fun `registry only knows supported packages`() {
        val reg = AdapterRegistry.default()
        assertNotNull(reg.forPackage("com.whatsapp.w4b"))
        assertNull(reg.forPackage("com.some.bank"))
    }

    private val zone = ZoneId.of("Asia/Kolkata")
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test fun `timestamps step back over midnight and stay ordered`() {
        val out = TimestampResolver.resolve(
            listOf(ObservedMessage("a", Direction.INCOMING, minuteOfDay = 23 * 60 + 58), ObservedMessage("b", Direction.INCOMING, minuteOfDay = 5), ObservedMessage("c", Direction.INCOMING, minuteOfDay = 5)),
            ms("2026-12-29T00:10:00"), zone,
        )
        assertEquals(ms("2026-12-28T23:58:00"), out[0].timestamp)
        assertTrue(out[1].timestamp < out[2].timestamp)
    }

    @Test fun `missing clock is marked inexact`() {
        assertFalse(TimestampResolver.resolve(listOf(ObservedMessage("a", Direction.INCOMING)), ms("2026-12-29T10:00:00"), zone).single().timestampExact)
    }

    @Test fun `day labels resolve`() {
        val tue = LocalDate.of(2026, 12, 29)
        assertEquals(LocalDate.of(2026, 12, 27), TimestampResolver.parseDay("SUNDAY", tue))
        assertEquals(LocalDate.of(2026, 12, 25), TimestampResolver.parseDay("25 December 2026", tue))
        assertEquals(LocalDate.of(2025, 12, 31), TimestampResolver.parseDay("December 31", tue))
        assertNull(TimestampResolver.parseDay("hello", tue))
    }

    private fun known(id: Long, title: String, key: String? = null, texts: List<String> = emptyList()) = KnownConversation(id, Platform.WHATSAPP, key, title, texts)

    @Test fun `two contacts with one name are never merged`() {
        val two = listOf(known(1, "Rahul", "k1", listOf("bhai cricket kal")), known(2, "Rahul", "k2", listOf("invoice attached")))
        assertEquals(Resolution.Ambiguous(listOf(1, 2)), ConversationResolver.resolve(ConversationSighting(Platform.WHATSAPP, "Rahul"), two))
        assertEquals(Resolution.Existing(2), ConversationResolver.resolve(ConversationSighting(Platform.WHATSAPP, "Rahul", visibleTexts = listOf("Invoice attached")), two))
        assertEquals(Resolution.CreateNew, ConversationResolver.resolve(ConversationSighting(Platform.WHATSAPP, "Rahul", "k3"), two))
    }

    @Test fun `platforms stay separate and keys attach once`() {
        val one = listOf(known(1, "Rahul"))
        assertEquals(Resolution.CreateNew, ConversationResolver.resolve(ConversationSighting(Platform.TELEGRAM, "Rahul"), one))
        assertEquals(Resolution.Existing(1, attachKey = true), ConversationResolver.resolve(ConversationSighting(Platform.WHATSAPP, "rahul ", "k1"), one))
    }

    @Test fun `import handles android layout, multiline, system lines and media`() {
        val p = WhatsAppExportParser.parse(sequenceOf(
            "25/12/24, 9:05\u202Fpm - Messages and calls are end-to-end encrypted.",
            "25/12/24, 9:06\u202Fpm - Rohan: movie kal?", "seven works", "25/12/24, 9:07\u202Fpm - Me: haan: done", "25/12/24, 9:08\u202Fpm - Rohan: <Media omitted>",
        ))
        assertEquals(listOf("movie kal?\nseven works", "haan: done"), p.lines.map { it.text })
        assertEquals(LocalDateTime.of(2024, 12, 25, 21, 6), p.lines[0].at)
        assertEquals(2, p.skipped)
        assertEquals(listOf(Direction.INCOMING, Direction.OUTGOING), p.toMessages("Me", zone).map { it.direction })
    }

    @Test fun `import handles ios layout and month first dates`() {
        val p = WhatsAppExportParser.parse(sequenceOf("\u200E[12/25/2024, 10:32:11 PM] Asha: hi", "[1/2/2025, 08:00:00 AM] Asha: new year"))
        assertEquals(LocalDate.of(2024, 12, 25), p.lines[0].at.toLocalDate())
        assertEquals(LocalDate.of(2025, 1, 2), p.lines[1].at.toLocalDate())
    }

    @Test fun `what telegram shows while it loads is not a chat`() {
        for (t in listOf("Updating...", "Connecting…", "September 14", "December 3, 2025", "14 September", "Today", "Обновление...")) assertNull(t, tg.read(telegram(t, cells = emptyList()), "org.telegram.messenger"))
        for (t in listOf("April", "Asha", "May 24ers", "Saved Messages")) assertEquals(t, tg.read(telegram(t, cells = emptyList()), "org.telegram.messenger")!!.title)
        assertEquals("Wait...", tg.read(telegram("Wait...", cells = listOf("hi\nReceived at 10:32 AM")), "org.telegram.messenger")!!.title)
    }
}
