package com.hakkanshah.wingman.ui.brand

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** A value that is pulled to its goal and swings on the way there. */
class Spring(private val pull: Float, private val drag: Float, var v: Float = 0f, var goal: Float = v) {
    var speed = 0f
    fun step(h: Float) { speed += (-pull * (v - goal) - drag * speed) * h; v += speed * h }
    fun rest() { v = goal; speed = 0f }
    val still get() = abs(v - goal) < .003f && abs(speed) < .02f
}

/** One of the two flyers. They hold formation by springs, so each can be pushed out of it alone. */
class Flyer {
    val x = Spring(70f, 8f); val y = Spring(70f, 8f); val z = Spring(70f, 8f)
    /** Around its own long axis, and leaning in the plane of the screen. */
    val flip = Spring(20f, 6f); val lean = Spring(60f, 7f)
    val all = listOf(x, y, z, flip, lean)
}

/**
 * What makes the mark seem alive. As a W it has no face, so everything it feels is told by how it holds itself: it turns
 * to the finger, likes to be stroked, plays when it is tapped, turns its back when it is poked too much, gets dizzy, gets
 * bored and dozes off. Now and then it turns into a [puppy], which feels the same and shows it with its whole body, and
 * back again. It knows nothing about chats and keeps nothing.
 *
 * No Android in here, so its behaviour can be tested one second at a time.
 */
class Mind(private val lively: Boolean = true, private val random: Random = Random.Default) {
    enum class Mood { CALM, PLAYFUL, PURRING, SULKING, DIZZY, DOZING, OFF }
    enum class Feel { TICK, SOFT, FIRM }
    /** In the order of the files w_*.ogg, see video/sounds.py. */
    enum class Say { BOOP, GIGGLE, WEE, PURR, CROUCH, LEAP, HUFF, DIZZY, WAKE, SIGH }

    /** Asks for a touch of vibration. */
    var feel: (Feel) -> Unit = {}
    /** Asks for a sound, at a pitch around 1. Only ever in answer to a touch: on its own it keeps quiet. */
    var say: (Say, Float) -> Unit = { _, _ -> }
    /** Says it in words too, for the line under it. The same rule. */
    var tell: (String) -> Unit = {}

    // -- The body. Angles in radians, lengths in units of the mark, which is about 100 wide.
    val turn = Spring(26f, 5.6f, REST); val tilt = Spring(45f, 8f, TILT); val roll = Spring(60f, 7f)
    val hop = Spring(85f, 8.5f); val squash = Spring(200f, 12f)
    val lead = Flyer(); val wing = Flyer()
    /** The one behind comes after the other, a moment late. */
    val behind = Spring(60f, 11f, REST)
    /** Its other shape. */
    val puppy = Puppy(random)
    private val springs = listOf(turn, tilt, roll, hop, squash, behind) + lead.all + wing.all
    /** 0 grey and asleep, 1 in full colour. */
    var life = 1f; private set
    /** How glad it is, for the light around it. */
    var joy = 0f; private set
    var tremble = 0f; private set
    /** Where it looks, from -1 to 1 to the right and down. */
    var gazeX = 0f; private set
    var gazeY = 0f; private set

    var time = 0f; private set
    private var turns = 0
    private var held = false
    private var charge = 0f
    private var holding = false
    private var lookUntil = 0f
    private var lookX = 0f
    private var lookY = 0f
    private var idleAt = 2.5f
    private var lastIdle = -1
    private var touchedAt = 0f
    private var poked = 0f
    private var sulkUntil = -1f
    private var dizzyUntil = -1f
    private var wound = 0f
    private var trick = 0
    private var way = 0f
    private var strokes = 0
    private var purrUntil = -1f
    private var purrTick = 0f
    private var purrSound = 0f
    private var half = 0
    private var leanX = 0f
    private var leanY = 0f
    /** When it next changes its shape by itself, and after how many more taps it does. */
    private var changeAt = 7f + random.nextFloat() * 5f
    private var tapsLeft = 3 + random.nextInt(2)
    private var asked = false
    private val later = ArrayList<Pair<Float, () -> Unit>>()

    var awake = true
        set(on) {
            if (field == on) return
            field = on
            if (!lively) { life = if (on) 1f else 0f; pose(); springs.forEach(Spring::rest); return }
            touchedAt = time; sulkUntil = -1f; dizzyUntil = -1f; purrUntil = -1f; poked = 0f; later.clear()
            // Up with a stretch and a leap, down with a sigh.
            say(if (on) Say.WAKE else Say.SIGH, 1f)
            if (on) { squash.speed += 2.2f; after(.18f) { leap(.75f) } } else { squash.speed += 1.6f; part(-3f) }
        }

    val mood: Mood get() = when {
        !awake -> Mood.OFF
        time < sulkUntil -> Mood.SULKING
        time < dizzyUntil -> Mood.DIZZY
        time < purrUntil -> Mood.PURRING
        time - touchedAt > DOZE -> Mood.DOZING
        joy > .35f || held -> Mood.PLAYFUL
        else -> Mood.CALM
    }

    /** Nothing moves and nothing will by itself. */
    val still get() = (!lively || !awake) && !held && !holding && later.isEmpty() && abs(life - (if (awake) 1f else 0f)) < .004f && springs.all { it.still } && puppy.still

    // -- What happens to it

    /** The app was opened: both fly in and find each other. */
    fun arrive() {
        if (!lively) return
        turn.v = REST - 2.4f; behind.v = REST - 3.1f
        lead.x.v = -46f; lead.y.v = -30f; lead.z.v = -50f; wing.x.v = 40f; wing.y.v = 34f; wing.z.v = 40f
        joy = .5f
        after(.75f) { glance(0f, 0f, 1.4f) }
    }

    /** Once around, for the joy of it. */
    internal fun twirl() { turns++; touchedAt = time; joy = .6f }

    /** Someone is back after a while. */
    fun greet() { if (lively && awake) { touchedAt = time; glance(0f, 0f, 1.6f); if (puppy.on) { jump(150f); puppy.pant(1.6f) } else leap(.55f); joy = .6f } }

    /** Something new came in: it pricks up and looks down to the list. */
    fun news() { if (lively && awake) { touchedAt = time; joy = (joy + .3f).coerceAtMost(1f); glance(-.3f, 1f, 1.8f); hop.speed += 55f; if (puppy.on) { puppy.flap(12f); puppy.gladly(1.8f) }; feel(Feel.TICK) } }

    /** A finger is somewhere on the page. */
    fun watch(x: Float, y: Float) {
        if (!awake) return
        if (mood == Mood.DOZING) startle()
        touchedAt = time
        glance(x, y, 1.1f)
    }

    fun lean(x: Float, y: Float) { leanX = x; leanY = y }

    fun grab() { held = true; strokes = 0; way = 0f; turn.speed = 0f; touchedAt = time }

    /** [by] in widths of the mark. */
    fun drag(by: Float, seconds: Float) {
        val angle = by * 4.2f * (if (awake) 1f else .25f)
        turn.v += angle
        turn.speed = turn.speed * .6f + angle / seconds.coerceAtLeast(.004f) * .4f
        touchedAt = time
        // To and fro is stroking. One long pull is a spin.
        if (sign(by) != sign(way) && abs(way) > .05f) { strokes++; way = 0f }
        way += by
        if (awake && strokes >= 2) {
            if (mood == Mood.SULKING) tell("Friends again") else if (mood != Mood.PURRING) tell("It likes that")
            purrUntil = time + 1.2f; sulkUntil = -1f; poked = 0f
            joy = (joy + abs(by) * .8f).coerceAtMost(1f)
            roll.speed -= by * 5f
        }
    }

    fun release() {
        if (!held) return
        held = false
        turn.speed = turn.speed.coerceIn(-24f, 24f)
        val front = ((turn.v + turn.speed * .32f - REST) / FULL).roundToInt()
        val spun = abs(front - turns)
        wound += spun
        turns = front
        // The harder the push, the higher its "wee".
        if (awake && spun > 0) { say(Say.WEE, (.92f + spun * .05f).coerceAtMost(1.15f)); tell(if (spun > 1) "Wheeeee" else "Wheee") }
        if (awake && wound > 6f) { wound = 0f; after(1.1f) { dizzyUntil = time + 2.6f; say(Say.DIZZY, 1f); tell("Dizzy now") } }
        pose()
    }

    /** [onWing] when the red one was touched, [side] from -1 to 1 where on it, [down] from 0 to 1 how far down. */
    fun tap(onWing: Boolean, side: Float, down: Float = .3f) {
        if (!lively) return
        if (puppy.changing) { puppy.glitter(); squash.speed += 1.6f; feel(Feel.SOFT); say(Say.BOOP, 1.2f + random.nextFloat() * .2f); return }
        val me = if (onWing) wing else lead
        val other = if (onWing) lead else wing
        val away = if (side > 0) -1f else 1f
        // Asleep it only stirs.
        if (!awake) { me.lean.speed += away * 1.6f; squash.speed += .7f; feel(Feel.TICK); say(Say.BOOP, .7f); tell("Asleep"); return }
        if (mood == Mood.DOZING) { startle(); say(Say.WAKE, 1.1f); tell("Awake, awake"); touchedAt = time; return }
        touchedAt = time
        if (mood == Mood.SULKING) { roll.speed += away * 3f; sulkUntil = maxOf(sulkUntil, time + 1.4f); feel(Feel.TICK); say(Say.HUFF, .92f); tell("It needs a minute"); return }
        poked += 1f
        if (poked > 5.5f) { sulk(); return }
        joy = (joy + .3f).coerceAtMost(1f)
        // After a while of playing it shows what else it can be. Not while it is being pestered.
        if (--tapsLeft <= 0 && poked < 2.6f) after(.7f) { change(true) }
        if (puppy.on) { pet((if (onWing) .75f else .25f) + side / 4, down, away); return }
        // First the one that was touched gives way, then they make a game of it.
        me.x.speed += away * 90f; me.z.speed -= 130f; me.lean.speed += away * 3f; squash.speed += 1.5f
        feel(Feel.SOFT)
        // The red one has the higher voice, and no two sound quite the same.
        val pitch = (if (onWing) 1.1f else .94f) + random.nextFloat() * .1f
        say(if (trick % 3 == 1) Say.GIGGLE else Say.BOOP, pitch)
        tell(when { poked > 4f -> "Careful"; trick % 3 == 0 -> "Hey"; trick % 3 == 1 -> "That tickles"; else -> "Now swipe it" })
        when (trick++ % 3) {
            0 -> { flip(me, away); after(.16f) { other.y.speed += 90f; other.lean.speed -= away * 2.5f } }
            1 -> { flip(wing, 1f); wing.y.speed += 110f; after(.14f) { flip(lead, 1f); lead.y.speed += 110f } }
            else -> if (abs(turn.goal - turn.v) < FULL * .6f) { turns += if (away > 0) 1 else -1; part(11f); hop.speed += 45f }
        }
        pose()
    }

    private fun pet(x: Float, down: Float, away: Float) {
        feel(Feel.SOFT)
        val pitch = 1.02f + random.nextFloat() * .12f
        squash.speed += 1.6f
        when {
            down > .68f -> { puppy.paw(); hop.speed += 40f; say(Say.GIGGLE, pitch); tell("High five") }
            abs(x - .5f) < .08f && down in .36f.. .54f -> { puppy.blink(); puppy.headNod.speed += 3f; after(.3f) { puppy.shake() }; say(Say.BOOP, 1.3f); tell("Boop") }
            else -> {
                when (trick % 3) {
                    0 -> { puppy.bark(); hop.speed += 60f; after(.3f) { puppy.bark() }; say(Say.BOOP, pitch) }
                    1 -> { after(.1f) { jump(215f) }; puppy.pant(1f); say(Say.GIGGLE, pitch) }
                    else -> { puppy.smile(.9f); puppy.bank(away * .3f, .9f); puppy.shake(); say(Say.GIGGLE, pitch) }
                }
                tell(if (poked > 4f) "Careful" else when (trick % 3) { 0 -> "Woof"; 1 -> "Boing"; else -> "That tickles" })
                trick++
            }
        }
        puppy.gladly(1.4f)
        pose()
    }

    /** A swipe upwards. The page scrolls all the same. */
    fun flick() {
        if (!lively || !awake || puppy.changing || mood == Mood.SULKING || mood == Mood.DOZING) return
        touchedAt = time; joy = (joy + .3f).coerceAtMost(1f)
        if (puppy.on) { somersault(); say(Say.WEE, 1.1f); tell("Wheeeee") } else { leap(.7f); say(Say.LEAP, 1f); tell("Hop") }
    }

    /** From the W to the puppy, or back. [touched] when someone made it do so: by itself it keeps quiet. */
    fun change(touched: Boolean, crouched: Boolean = false) {
        if (!lively || !awake || held || holding || puppy.changing || mood == Mood.SULKING || mood == Mood.DIZZY) return
        asked = touched
        if (touched) { touchedAt = time; joy = (joy + .3f).coerceAtMost(1f) }
        lookUntil = time
        puppy.change(if (crouched) .3f else 0f)
        changeAt = time + if (puppy.on) 28f + random.nextFloat() * 25f else 11f + random.nextFloat() * 8f
        tapsLeft = if (puppy.on) 7 + random.nextInt(4) else 3 + random.nextInt(3)
        if (touched) { if (!crouched) say(Say.CROUCH, 1.1f); tell(if (puppy.on) "Watch this" else "And back") }
    }

    private fun changes(m: Puppy.Moment) {
        when (m) {
            Puppy.Moment.LEAP -> { squash.speed -= if (puppy.on) 6f else 2f; if (asked) { feel(Feel.SOFT); say(Say.LEAP, 1.1f) } }
            Puppy.Moment.LAND -> {
                squash.speed += if (puppy.on) 4.6f else 3.4f
                if (asked) { feel(Feel.FIRM); say(Say.WAKE, if (puppy.on) 1.2f else 1f); tell(if (puppy.on) "Woof" else "Me again") }
            }
        }
    }

    /** The finger stays on it: it crouches, more and more eager. */
    fun hold() { if (lively && awake && !puppy.changing && mood != Mood.SULKING) { holding = true; charge = 0f; touchedAt = time; say(Say.CROUCH, 1f); tell("Ready") } }

    fun letGo() {
        if (!holding) return
        holding = false
        val c = charge
        charge = 0f; tremble = 0f
        touchedAt = time
        if (awake) {
            say(Say.LEAP, .85f + c * .25f)
            // Held until it can wait no longer, it jumps into its other shape.
            if (c > .97f) change(true, crouched = true)
            else { if (!puppy.on) leap(.35f + c * .85f) else if (c > .45f) somersault() else jump(120f); tell(if (c > .7f) "Up it goes" else "Hop") }
        }
        joy = (joy + c * .6f).coerceAtMost(1f)
        pose()
    }

    // -- What it does

    private fun after(seconds: Float, act: () -> Unit) { later += time + seconds to act }
    private fun glance(x: Float, y: Float, seconds: Float) { lookX = x.coerceIn(-1f, 1f); lookY = y.coerceIn(-1f, 1f); lookUntil = time + seconds }
    private fun flip(f: Flyer, way: Float) { if (abs(f.flip.goal - f.flip.v) < FULL * .8f) f.flip.goal += FULL * (if (way > 0) 1 else -1) }
    private fun part(speed: Float) {
        wing.x.speed += speed * 12f; wing.y.speed += speed * 7f; wing.z.speed += speed * 13f
        lead.x.speed -= speed * 12f; lead.y.speed -= speed * 5f; lead.z.speed -= speed * 13f
    }
    private fun leap(power: Float) {
        hop.speed += 150f * power; squash.speed -= 2.4f * power; part(12f * power)
        if (power > .5f) after(.1f) { flip(wing, 1f); if (power > .9f) after(.12f) { flip(lead, -1f) } }
        feel(if (power > .7f) Feel.FIRM else Feel.SOFT)
    }
    private fun jump(speed: Float) { hop.speed = (hop.speed + speed).coerceAtMost(430f); squash.speed -= 2.6f; puppy.flap(14f); after(.42f) { squash.speed += 2.6f; puppy.flap(-6f) } }
    private fun somersault() { jump(400f); puppy.somersault(); puppy.pant(1.4f); feel(Feel.FIRM) }
    private fun startle() { hop.speed += 95f; squash.speed -= 2.4f; part(7f); if (puppy.on) puppy.flap(18f); joy = .3f; feel(Feel.SOFT) }
    private fun sulk() {
        poked = 0f; joy = 0f; later.clear()
        say(Say.HUFF, 1f); tell("Too much. It turned its back")
        // A shake of the head, then its back.
        for (i in 0..3) after(i * .11f) { turn.speed += if (i % 2 == 0) 9f else -9f; feel(Feel.TICK) }
        after(.5f) { sulkUntil = time + 3f }
    }

    /** What it does when nobody asks for anything, never the same twice in a row. */
    private fun idle() {
        if (puppy.on) { play(); return }
        var next = random.nextInt(6)
        if (next == lastIdle) next = (next + 1) % 6
        lastIdle = next
        when (next) {
            0 -> glance(random.nextFloat() * 2 - 1, random.nextFloat() * 1.4f - .6f, 1.3f)
            1 -> glance(0f, 0f, 2f) // At whoever holds the phone.
            2 -> { glance(-.8f, .7f, 1.1f); after(.9f) { glance(.7f, .1f, .9f) } }
            3 -> { squash.speed -= 1.3f; part(4f) } // A stretch.
            4 -> { lead.x.speed += 70f; after(.13f) { wing.x.speed += 55f; wing.lean.speed -= 2.2f; wing.y.speed += 45f }; after(.5f) { glance(-.7f, 0f, .8f) } } // One nudges the other.
            5 -> { roll.speed += 1.6f; after(.16f) { roll.speed -= 2.6f }; after(.34f) { roll.speed += 1.6f } }
        }
        idleAt = time + 2.4f + random.nextFloat() * 3.4f
    }

    /** The same for the puppy. */
    private fun play() {
        var next = random.nextInt(7)
        if (next == lastIdle) next = (next + 1) % 7
        lastIdle = next
        when (next) {
            0 -> glance(random.nextFloat() * 2 - 1, random.nextFloat() * 1.4f - .6f, 1.4f)
            1 -> { glance(0f, 0f, 1.8f); puppy.bank(if (random.nextBoolean()) .28f else -.28f, 1.3f); puppy.flap(5f) } // What do you mean?
            2 -> { glance(-.8f, .6f, 1.1f); after(.9f) { glance(.8f, .1f, 1f) } }
            3 -> puppy.shake()
            4 -> { glance(0f, 0f, 1.9f); puppy.pant(1.8f); puppy.gladly(1.8f) }
            5 -> { jump(110f); puppy.gladly(1.2f) }
            6 -> { glance(1f, .5f, 1.5f); puppy.gladly(1.6f) } // There is something behind it that wags.
        }
        idleAt = time + 2.2f + random.nextFloat() * 2.8f
    }

    /** Where everything wants to be, from what it feels now. */
    private fun pose() {
        val now = mood
        val looking = time < lookUntil && now != Mood.DOZING
        val tx = if (looking) lookX else 0f
        val ty = if (looking) lookY else 0f
        val dog = puppy.shape
        val front = REST + (Puppy.REST - REST) * dog
        val nose = TILT + (Puppy.TILT - TILT) * dog
        gazeX += (tx - gazeX) * .1f; gazeY += (ty - gazeY) * .1f
        // A puppy looks with its head, the W has to turn all of itself.
        var yaw = if (looking) lookX * .75f * (1 - dog * .7f) else front
        var pitch = nose + (if (looking) lookY * .26f * (1 - dog * .7f) else 0f)
        var bank = 0f
        var height = 0f
        var flat = 0f
        val breath = sin(time * 1.5f)
        if (lively) when (now) {
            Mood.OFF -> { yaw = front; pitch = nose + .24f * (1 - dog * .6f); height = -4f * (1 - dog * .7f); bank = .05f * (1 - dog) }
            Mood.DOZING -> { yaw = front; pitch = nose + (.16f + sin(time * .9f) * .05f) * (1 - dog * .8f); height = (-2.5f + sin(time * .9f) * 1.6f) * (1 - dog); bank = .07f * (1 - dog); flat = sin(time * .9f) * .018f + .05f * dog }
            // Its back, with a look over the shoulder at the end to see whether you are still there.
            Mood.SULKING -> { yaw = REST + (if (sulkUntil - time < .9f) 2.1f else PI.toFloat()); pitch = nose + .12f; height = -2f * (1 - dog) }
            Mood.DIZZY -> { val left = ((dizzyUntil - time) / 2.6f).coerceIn(0f, 1f); bank = sin(time * 7f) * .24f * left; pitch += cos(time * 7f) * .22f * left }
            Mood.PURRING -> { height = sin(time * 9f) * .5f * (1 - dog); flat = .03f + sin(time * 26f) * .008f; pitch -= .06f }
            else -> { yaw += sin(time * .85f) * .1f; pitch += sin(time * 1.15f) * .03f; height = breath * 1.2f * (1 - dog); flat = breath * .008f * (1 + dog) }
        }
        if (holding) { flat += .16f * charge; pitch += .1f * charge; height -= 3f * charge }
        turn.goal = turns * FULL + yaw + leanX * life
        tilt.goal = pitch + leanY * life
        roll.goal = bank; hop.goal = height; squash.goal = flat
        behind.goal = turn.v
        // Turning fast drives them apart, holding still pulls them together.
        if (puppy.on) puppy.feel(now, looking, lookX, lookY, joy, charge, holding)
        val out = (abs(turn.speed) * .7f).coerceAtMost(9f) - (if (holding) 1.5f * charge else 0f)
        wing.x.goal = out; lead.x.goal = -out
        wing.z.goal = if (now == Mood.OFF) -3f else 0f
        lead.lean.goal = if (now == Mood.OFF || now == Mood.DOZING) .07f else 0f
    }

    fun step(dt: Float) {
        time += dt
        life += ((if (awake) 1f else 0f) - life) * (1 - exp(-dt * 5f))
        joy *= exp(-dt * .45f)
        poked = (poked - dt * .9f).coerceAtLeast(0f)
        wound = (wound - dt * .7f).coerceAtLeast(0f)
        if (held || holding) touchedAt = time
        if (holding) { charge = (charge + dt / 1.1f).coerceAtMost(1f); tremble = charge * sin(time * 70f) }
        if (later.isNotEmpty()) { val due = later.filter { it.first <= time }; later.removeAll(due); due.forEach { it.second() } }
        val now = mood
        if (lively && time > changeAt && !held && !holding && !puppy.changing && now == Mood.CALM && time > lookUntil) change(false)
        if (lively && time > idleAt && !puppy.changing && !held && !holding && now == Mood.CALM && time > lookUntil) idle()
        if (now == Mood.PURRING && time > purrTick) { purrTick = time + .09f; feel(Feel.TICK) }
        if (now == Mood.PURRING && held && time > purrSound) { purrSound = time + .42f; say(Say.PURR, .95f + joy * .15f) }
        // Small steps, so that a slow phone gets the same movement as a fast one.
        repeat(5) {
            pose()
            for (s in springs) if (s !== turn || !held) s.step(dt / 5)
        }
        puppy.step(dt, awake, hop.speed, ::changes)
        // The one behind may be late, not through the other one.
        behind.v = behind.v.coerceIn(turn.v - .32f, turn.v + .32f)
        // A tick each time its back or its front comes round.
        val at = ((turn.v - REST) / PI.toFloat()).roundToInt()
        if (at != half) { half = at; if (now != Mood.SULKING && abs(turn.speed) > 5f) feel(Feel.TICK) }
    }

    companion object {
        const val REST = .46f
        const val TILT = .24f
        const val DOZE = 22f
        const val FULL = (2 * PI).toFloat()
    }
}
