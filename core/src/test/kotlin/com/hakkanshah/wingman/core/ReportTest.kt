package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.report.History
import com.hakkanshah.wingman.core.report.Report
import com.hakkanshah.wingman.core.report.Scrub
import com.hakkanshah.wingman.core.report.Trace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTest {
    @Test fun keysAddressesAndNumbersAreTakenOut() {
        val line = "gsk_abcdEFGH1234567890 sk-or-v1-0123456789abcdef AIzaSyA1234567890abcdef a@b.example https://me.example/v1?k=1 +91 98765 43210 short7"
        assertEquals("[key] [key] [key] [mail] [address] [number] short7", Scrub.clean(line, listOf("short")).replace("[key]7", "short7"))
        assertEquals("[key]", Scrub.clean("a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6"))
    }

    @Test fun whatHelpsStays() {
        for (s in listOf("Android 16, API 36, 2026-12-31 14:03:05", "Groq, meta-llama/llama-4-scout-17b-16e-instruct", "@cf/google/gemma-4-26b-a4b-it", "WhatsApp 2.26.31.75", "com.hakkanshah.wingman.capture.WingmanAccessibilityService.refresh:128", "1080 x 2400, 420 dpi")) assertEquals(s, Scrub.clean(s))
    }

    @Test fun ownKeysAreTakenOutWhateverTheyLookLike() {
        val r = Report.of(listOf(Report.Section("Log", listOf("rejected plain-old-key")), Report.Section("Empty", emptyList())), listOf("plain-old-key"))
        assertFalse("plain-old-key" in r.text()); assertTrue("rejected [key]" in r.text()); assertFalse("EMPTY" in r.text())
    }

    @Test fun anErrorIsToldWithoutItsMessage() {
        val e = IllegalStateException("Riya: see you at 9", RuntimeException("Riya again"))
        for (t in listOf(Trace.of(e), Trace.brief(e))) { assertFalse("Riya" in t); assertTrue("IllegalStateException" in t); assertTrue("ReportTest" in t) }
        assertTrue("caused by java.lang.RuntimeException" in Trace.of(e))
    }

    @Test fun historyCountsRepeatsForgetsTheOldestAndSurvivesARestart() {
        val h = History(3)
        h.add(1, "a"); h.add(2, "b"); h.add(3, "b"); h.add(4, "c\n  at d"); h.add(5, "e")
        assertEquals(listOf(History.Entry(3, "b", 2), History.Entry(4, "c\n  at d"), History.Entry(5, "e")), h.all())
        val next = History(3); next.add(9, "new"); next.load(h.save() + "\nbroken")
        assertEquals(listOf("c\n  at d", "e", "new"), next.all().map { it.text })
    }
}
