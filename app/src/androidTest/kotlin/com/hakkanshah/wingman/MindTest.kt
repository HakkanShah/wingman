package com.hakkanshah.wingman

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hakkanshah.wingman.ui.brand.Glow
import com.hakkanshah.wingman.ui.brand.Mind
import com.hakkanshah.wingman.ui.brand.Mind.Mood
import com.hakkanshah.wingman.ui.brand.Opening
import com.hakkanshah.wingman.ui.brand.PuppyLook
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How the mark behaves, a sixtieth of a second at a time. */
@RunWith(AndroidJUnit4::class)
class MindTest {
    private fun Mind.live(seconds: Float) = repeat((seconds * 60).toInt()) { step(1 / 60f) }
    private fun Mind.front() = abs(Math.IEEEremainder((turn.v - Mind.REST).toDouble(), Mind.FULL.toDouble()))

    @Test fun looksAtTheFingerAndBack() {
        val m = Mind(random = Random(1)); m.live(1f)
        repeat(60) { m.watch(-1f, 1f); m.step(1 / 60f) }
        assertTrue(m.turn.v < -.4f); assertTrue(m.tilt.v > Mind.TILT + .15f)
    }
    @Test fun sulksWhenPokedTooMuchAndForgives() {
        val m = Mind(random = Random(1)); m.live(1f)
        repeat(7) { m.tap(true, .5f); m.live(.15f) }
        m.live(1f); assertEquals(Mood.SULKING, m.mood); m.live(.6f); assertTrue(m.front() > 2)
        m.live(6f); assertNotEquals(Mood.SULKING, m.mood); assertTrue(m.front() < 1.2)
    }
    @Test fun strokingMakesItGladAndEndsASulk() {
        val m = Mind(random = Random(1)); m.live(1f)
        repeat(7) { m.tap(true, .5f); m.live(.15f) }; m.live(1f)
        m.grab(); repeat(6) { i -> repeat(10) { m.drag(if (i % 2 == 0) .02f else -.02f, .016f); m.step(1 / 60f) } }
        assertEquals(Mood.PURRING, m.mood); assertTrue(m.joy > .3f); m.release()
    }
    @Test fun aFlingSpinsAndEndsFacingTheFront() {
        val m = Mind(random = Random(1)); m.live(1f)
        m.grab(); repeat(10) { m.drag(.09f, .016f); m.step(1 / 60f) }; m.release()
        assertTrue(m.turn.goal > Mind.FULL); m.live(5f); assertTrue(m.front() < 1.2)
    }
    @Test fun howeverOftenItIsSpunItStops() {
        val m = Mind(random = Random(1)); m.live(1f)
        val said = mutableListOf<String>(); val heard = mutableListOf<Mind.Say>(); m.tell = { said += it }; m.say = { s, _ -> heard += s }
        for (way in listOf(1, -1, 1, 1, 1, -1)) { m.grab(); repeat(8) { m.drag(.11f * way, .012f); m.step(1 / 60f) }; m.release(); m.live(.4f) }
        assertTrue(said.any { it.startsWith("Wheee") }); assertTrue(Mind.Say.WEE in heard)
        // Also when it is cross and has its back turned.
        repeat(7) { m.tap(true, .5f); m.live(.15f) }
        m.grab(); repeat(8) { m.drag(.11f, .012f); m.step(1 / 60f) }; m.release()
        m.live(9f); assertTrue(m.front() < 1.2); assertTrue(abs(m.turn.speed) < 1f)
    }
    @Test fun saysWhatItFeelsAndOnlyWhenTouched() {
        val m = Mind(random = Random(1)); val said = mutableListOf<String>(); m.tell = { said += it }
        m.live(5f); assertTrue(said.isEmpty())
        repeat(7) { m.tap(true, .5f); m.live(.15f) }
        assertEquals("Hey", said.first()); assertTrue("Careful" in said); assertEquals("Too much. It turned its back", said.last { it.startsWith("Too") })
    }
    @Test fun dozesOffAndIsStartledAwake() {
        val m = Mind(random = Random(1)); m.live(Mind.DOZE + 1); assertEquals(Mood.DOZING, m.mood)
        m.watch(0f, 0f); assertNotEquals(Mood.DOZING, m.mood); assertTrue(m.hop.speed > 50)
    }
    @Test fun restsWhenOffAndOnlyStirs() {
        val m = Mind(random = Random(1)); m.live(1f); m.awake = false; m.live(5f)
        assertTrue("nothing to draw", m.still); assertTrue(m.life < .01f)
        m.tap(false, 0f); assertTrue(!m.still); m.live(4f); assertTrue(m.still)
        m.awake = true; m.live(2f); assertTrue(m.life > .99f)
    }
    @Test fun holdsStillWithAnimationsOff() {
        val m = Mind(lively = false); m.tap(true, 0f); m.live(2f); assertTrue(m.still); m.awake = false; assertTrue(m.still)
    }
    @Test fun theOpeningJoinsThemAndLeavesThemWhole() {
        val o = Opening(Mind(random = Random(1))); val m = o.mind
        val glow = Glow(310f)
        assertTrue("starts far away", m.lead.z.v < -400 && m.wing.z.v < -400)
        var before = m.turn.v
        while (!o.over) { o.step(1 / 60f); o.shine(glow); assertTrue("${glow.pieces}", glow.pieces < Glow.MAX); assertTrue(glow.corners.all { it.isFinite() }); assertTrue("jump at ${o.time}", abs(m.turn.v - before) < .5f); before = m.turn.v; for (f in listOf(m.lead, m.wing)) assertTrue(f.z.v < 200) }
        assertEquals(1f, o.way, .001f)
        for (f in listOf(m.lead, m.wing)) { assertTrue("${f.x.v}", abs(f.x.v) < 14); assertTrue("${f.y.v}", abs(f.y.v) < 3) }
        m.live(4f); assertTrue(m.front() < 1.2)
    }
    @Test fun speaksOnlyWhenSpokenTo() {
        val said = mutableListOf<Mind.Say>()
        val m = Mind(random = Random(1)); m.say = { what, pitch -> said += what; assertTrue("$pitch", pitch in .5f..2f) }
        m.arrive(); m.live(60f); m.greet(); m.news(); m.live(3f); assertTrue("$said", said.isEmpty())
        m.tap(true, .5f); m.live(2f); m.hold(); m.live(1f); m.letGo(); m.live(3f)
        // It may be either shape by then, and the puppy has more than one answer.
        assertTrue("$said", said.first() == Mind.Say.BOOP || said.first() == Mind.Say.GIGGLE)
        assertEquals(listOf(Mind.Say.CROUCH, Mind.Say.LEAP), said.dropWhile { it != Mind.Say.CROUCH })
    }
    /** Everything of it that is drawn can be drawn. */
    private fun whole(m: Mind) {
        val glow = Glow(310f); m.puppy.shine(glow, false); assertTrue("${glow.pieces}", glow.pieces < Glow.MAX)
        for (p in PuppyLook(m, 1f).pieces) { assertTrue("${p.part} at ${m.puppy.since}", p.place.all { it.isFinite() && abs(it) < 400 }); assertTrue(p.color.all { it in 0f..1f }) }
    }
    @Test fun becomesAPuppyAndTheWAgain() {
        val m = Mind(random = Random(1)); m.live(1f); val p = m.puppy
        for (puppy in listOf(true, false, true, false)) {
            m.change(true); var before = p.shape
            while (p.changing) { m.step(1 / 60f); whole(m); assertTrue("jump from $before to ${p.shape}", abs(p.shape - before) < .08f); before = p.shape }
            assertEquals(if (puppy) 1f else 0f, p.shape, 0f); assertEquals(p.shape, p.face, 0f); assertEquals(0f, p.whirl, 0f)
            m.live(3f); assertTrue(m.front() < 1.2); assertEquals(puppy, p.on)
        }
    }
    @Test fun answersEvenWhileItChanges() {
        val said = mutableListOf<Mind.Say>(); val m = Mind(random = Random(1)); m.live(1f); m.say = { s, _ -> said += s }
        m.change(false); m.live(.6f); m.tap(true, .5f); assertEquals(listOf(Mind.Say.BOOP), said); m.live(2f); assertTrue(m.puppy.on && !m.puppy.changing)
    }
    @Test fun changesByItselfAndKeepsQuietAboutIt() {
        val said = mutableListOf<String>(); val m = Mind(random = Random(1)); m.tell = { said += it }; m.say = { s, _ -> said += "$s" }
        m.live(16f); assertTrue(m.puppy.on); assertTrue("$said", said.isEmpty())
        // Off it sleeps as what it is, and takes no more power than the W.
        m.awake = false; m.live(8f); assertTrue(m.puppy.on); assertTrue("nothing to draw", m.still)
    }
    @Test fun thePuppyAnswersEveryTouch() {
        fun fresh(): Pair<Mind, MutableList<String>> { val m = Mind(random = Random(1)); m.change(false); m.live(4f); return m to mutableListOf<String>().also { l -> m.tell = { l += it } } }
        fresh().let { (m, said) -> m.tap(true, 0f, .8f); m.live(.4f); assertEquals("High five", said.last()); assertTrue(m.puppy.paw.v > .8f) }
        fresh().let { (m, said) -> m.tap(true, -1f, .45f); assertEquals("Boop", said.last()) }
        fresh().let { (m, said) -> m.flick(); m.live(.35f); assertEquals("Wheeeee", said.last()); assertTrue(m.puppy.flip < -1) }
        fresh().let { (m, _) -> repeat(40) { m.watch(1f, -1f); m.step(1 / 60f) }; assertTrue(m.puppy.headTurn.v > .4f); assertTrue(m.puppy.lookY.v > .5f) }
        fresh().let { (m, _) -> m.grab(); repeat(6) { i -> repeat(10) { m.drag(if (i % 2 == 0) .02f else -.02f, .016f); m.step(1 / 60f) } }; assertTrue("eyes shut for joy", m.puppy.lid.v > .7f && !m.puppy.asleep); m.release() }
        fresh().let { (m, _) -> repeat(7) { m.tap(true, .5f); m.live(.15f) }; m.live(1.4f); assertEquals(Mood.SULKING, m.mood); assertTrue(m.front() > 2) }
        // Held until it can wait no longer, it is the W again.
        fresh().let { (m, _) -> m.hold(); m.live(1.3f); m.letGo(); m.live(2f); assertTrue(!m.puppy.on && !m.puppy.changing) }
    }
    /** Whatever is done to it in whatever order, it stays in one piece and in the picture. */
    @Test fun survivesAnything() {
        val r = Random(7); val m = Mind(random = Random(3)); m.arrive()
        repeat(6000) {
            when (r.nextInt(60)) {
                0, 1 -> m.tap(r.nextBoolean(), r.nextFloat() * 2 - 1); 2 -> m.hold(); 3 -> m.letGo(); 4 -> m.grab(); 5 -> m.release(); 6 -> m.news(); 7 -> m.greet()
                8 -> if (r.nextInt(6) == 0) m.awake = !m.awake; 9 -> m.watch(r.nextFloat() * 4 - 2, r.nextFloat() * 4 - 2); in 10..20 -> m.drag(r.nextFloat() * .2f - .1f, .016f); 21 -> m.change(r.nextBoolean()); 22 -> m.flick(); 23, 24 -> m.tap(r.nextBoolean(), 0f, r.nextFloat())
            }
            m.step(if (r.nextInt(20) == 0) .05f else .016f)
            for (f in listOf(m.lead, m.wing)) for (s in listOf(f.x, f.y, f.z)) assertTrue("${s.v} at ${m.time}", abs(s.v) < 90)
            whole(m)
            assertTrue("hop ${m.hop.v}", abs(m.hop.v) < 60); assertTrue("squash ${m.squash.v}", abs(m.squash.v) < 1.2f); assertTrue(abs(m.roll.v) < 1.5f)
        }
        m.release(); m.letGo(); m.awake = true; m.live(9f); assertTrue(m.front() < 1.2)
    }
}
