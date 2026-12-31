package com.hakkanshah.wingman.ui.brand

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * The other shape of the mark. The white half melts into its head and the red one into its body. The [Mind] stays the
 * same in both shapes: it moves the whole, and this adds what only a puppy has, a face, ears, a tail and a paw.
 */
class Puppy(private val random: Random) {
    /** The shape it has, or is on its way to. */
    var on = false; private set
    var changing = false; private set
    /** Seconds since the change began. */
    var since = 0f; private set

    val headTurn = Spring(75f, 9.5f); val headNod = Spring(75f, 9.5f); val headBank = Spring(80f, 8f)
    val earLeft = Spring(120f, 6.5f); val earRight = Spring(105f, 6.5f); val earLift = Spring(110f, 8f)
    val lookX = Spring(160f, 18f); val lookY = Spring(160f, 18f)
    val lid = Spring(420f, 34f); val low = Spring(260f, 28f)
    val mouth = Spring(170f, 15f); val tongue = Spring(110f, 11f)
    val paw = Spring(95f, 10f); val tail = Spring(70f, 8f); val wag = Spring(14f, 7f)
    val springs = listOf(headTurn, headNod, headBank, earLeft, earRight, earLift, lookX, lookY, lid, low, mouth, tongue, paw, tail, wag)

    private var time = 0f
    var wagging = 0f; private set
    /** Eyes that are shut: asleep, or for joy. */
    var asleep = false; private set
    private var blinkAt = 2f
    private var blinkGap = 1f
    private var shakeAt = -9f
    private var flipAt = -9f
    private var mouthUntil = -1f
    private var pantUntil = -1f
    private var pawUntil = -1f
    private var joyUntil = -1f
    private var bankUntil = -1f
    private var bank = 0f
    private var wagUntil = -1f

    // -- The change

    /** [from] skips the crouch when it already crouches. */
    fun change(from: Float = 0f) { on = !on; changing = true; since = from; mouthUntil = -1f; pantUntil = -1f; pawUntil = -1f; joyUntil = -1f; sparks.clear(); rings.clear() }

    private val back get() = changing && !on
    private fun bell(a: Float, b: Float) = if (since > a && since < b) sin(PI.toFloat() * (since - a) / (b - a)).pow(2) else 0f
    private fun over(a: Float, b: Float) = ease((since - a) / (b - a))
    private val rest get() = if (on) 1f else 0f

    /** 0 is the W, 1 the puppy. */
    val shape get() = if (!changing) rest else if (back) 1 - over(.42f, 1.06f) else over(.46f, 1.1f)
    val paint get() = if (!changing) rest else if (back) 1 - over(.12f, .62f) else over(1.05f, 1.62f)
    val face get() = if (!changing) rest else if (back) 1 - unit((since - .28f) / .26f) else unit((since - 1.1f) / .26f)
    /** How molten it is. */
    val melt get() = if (!changing) 0f else if (back) bell(.34f, 1.2f) else bell(.4f, 1.2f)
    /** How far the two halves are apart. */
    val apart get() = if (!changing) 0f else if (back) bell(.8f, 1.42f) else bell(.36f, .95f)
    val air get() = if (!changing) 0f else if (back) bell(.3f, 1.42f) * 14f else bell(.38f, 1.34f) * 26f
    val edge get() = if (!changing) 0f else if (back) bell(.1f, .66f) else bell(1f, 1.66f)
    val hot get() = melt * .75f + (if (changing && on && since < .4f) since * .3f * sin(since * 95f) else 0f)
    val tremble get() = if (changing && on && since < .4f) sin(since * 95f) * since * 3f else 0f
    /** Extra turns on the way. They end where they began. */
    val whirl: Float get() = when {
        !changing -> 0f
        back -> { val q = unit(since / 1.5f); Mind.FULL * 3 * if (q < .6f) 1.45f * q * q else 1 - (1 - q).pow(2) * 2.98f }
        else -> Mind.FULL * 2 * over(.36f, 1.42f)
    }
    private fun limb(comes: Float, goes: Float) = if (!changing) rest else if (back) 1 - unit((since - goes) / .22f) else unit((since - comes) / .3f)
    val legs get() = limb(.86f, .42f)
    val tailOut get() = limb(.94f, .36f)
    val earsOut get() = limb(1.02f, .32f)
    val hairOut get() = limb(1.12f, .26f)

    // -- What it does

    /** As a wet dog does. */
    fun shake() { shakeAt = time }
    val shaking get() = (time - shakeAt).let { if (it in 0f.. .55f) sin(it * 46f) * sin(PI.toFloat() * it / .55f).pow(2) else 0f }
    fun somersault() { flipAt = time + .04f }
    val flip get() = (time - flipAt).let { if (it in 0f.. .68f) -Mind.FULL * ease(it / .68f) else 0f }
    fun flap(by: Float) { earLeft.speed += by; earRight.speed += by * .93f }
    fun bark() { mouthUntil = time + .16f; headNod.speed -= 2.6f; flap(4f) }
    fun pant(seconds: Float) { pantUntil = time + seconds }
    fun paw() { pawUntil = time + 1.3f; bank(.16f, 1.3f); pant(1.1f) }
    fun smile(seconds: Float) { joyUntil = time + seconds }
    fun bank(by: Float, seconds: Float) { bank = by; bankUntil = time + seconds }
    fun gladly(seconds: Float) { wagUntil = time + seconds }
    fun blink() { blinkAt = time }
    val shut get() = (time - blinkAt).let { if (it in 0f.. .2f) 1 - abs(it - .1f) / .1f else 0f } * .7f
    /** Moves quickly enough to need every frame. */
    val lively get() = changing || on && (wag.v > .8f || abs(flip) > 0f || time - shakeAt < .6f || paw.v > .1f)
    val still get() = !changing && (!on || springs.all { it.still } && time - shakeAt > .6f && time - flipAt > .8f && shut == 0f)

    fun feel(mood: Mind.Mood, looking: Boolean, x: Float, y: Float, joy: Float, charge: Float, hold: Boolean) {
        val out = mood == Mind.Mood.OFF; val nap = mood == Mind.Mood.DOZING; val dizzy = mood == Mind.Mood.DIZZY
        val purr = mood == Mind.Mood.PURRING; val cross = mood == Mind.Mood.SULKING
        val eager = time < pantUntil || joy > .8f && !cross || purr
        asleep = out || nap
        lid.goal = if (asleep || purr || time < joyUntil) 1f else 0f
        low.goal = if (dizzy) .8f else if (cross) .55f else if (hold) .3f else 0f
        mouth.goal = if (asleep || cross) 0f else if (eager || dizzy) .95f else if (time < mouthUntil) .8f else 0f
        tongue.goal = if ((eager || dizzy) && !asleep && !cross) 1f else 0f
        headTurn.goal = if (looking && !asleep) x * .6f else 0f
        headNod.goal = if (asleep) .36f else if (cross) .16f else if (hold) .12f * charge else if (looking) y * (if (y < 0) .2f else .28f) else 0f
        headBank.goal = if (asleep) .13f else if (dizzy) sin(time * 7f) * .22f else if (time < bankUntil) bank else 0f
        lookX.goal = if (looking) x * 1.1f else 0f; lookY.goal = if (looking) -y else 0f
        earLift.goal = if (hold) -.22f * charge else 0f
        paw.goal = if (time < pawUntil && !asleep) 1.42f else 0f
        tail.goal = if (purr) .18f else 0f
        wag.goal = when { out -> 0f; nap -> .06f; cross -> 0f; purr || hold -> 2.1f; time < wagUntil -> 1.9f; else -> (.4f + joy * 1.5f).coerceAtMost(2f) }
    }

    /** What happened in the last moment, for the mind to answer: it jumps up to change, it has landed. */
    fun step(dt: Float, awake: Boolean, hopSpeed: Float, happens: (Moment) -> Unit) {
        time += dt
        if (changing) {
            val before = since
            since += dt
            fun at(t: Float) = before < t && since >= t
            if (on) {
                if (at(.38f)) { burst(14, -46f, 90f, 30f); rings += Ring(-46f); happens(Moment.LEAP) }
                if (at(1.32f)) { burst(22, -46f, 150f, 50f); rings += Ring(-46f); flap(13f); shakeAt = time + .1f; happens(Moment.LAND) }
                if (since > 2f) { changing = false; pant(1.3f); gladly(1.6f) }
            } else {
                if (at(.1f)) happens(Moment.LEAP)
                if (at(1.42f)) { burst(20, 0f, 150f, 30f); rings += Ring(-44f); happens(Moment.LAND) }
                if (since > 1.6f) changing = false
            }
        }
        if (sparks.isNotEmpty() || rings.isNotEmpty()) fly(dt)
        if (!on && !changing) { for (s in springs) { s.goal = 0f; s.rest() }; return }
        if (awake && time > blinkAt + 1.6f + blinkGap) { blinkAt = time; blinkGap = random.nextFloat() * 3.4f }
        wagging += dt * (5f + wag.v * 8.5f)
        earLift.speed -= hopSpeed * dt * .05f
        repeat(5) { for (s in springs) s.step(dt / 5) }
        if (changing && on && abs(shaking) > .8f && sparks.size < 60) repeat(2) {
            val side = if (shaking > 0) 1f else -1f
            sparks += Spark(floatArrayOf(side * 34f, 8f + random.nextFloat() * 26f, 8f), floatArrayOf(side * (90f + 90f * random.nextFloat()), 60f + 60f * random.nextFloat(), 30f * random.nextFloat()), .35f + .3f * random.nextFloat(), random.nextBoolean())
        }
    }
    enum class Moment { LEAP, LAND }

    // -- Light

    private class Spark(val at: FloatArray, val v: FloatArray, val life: Float, val red: Boolean) { var age = 0f }
    private class Ring(val y: Float) { var age = 0f }
    private val sparks = ArrayList<Spark>()
    private val rings = ArrayList<Ring>()

    private fun burst(many: Int, y: Float, speed: Float, up: Float) = repeat(many) {
        val a = random.nextFloat() * Mind.FULL; val v = speed * (.45f + .55f * random.nextFloat())
        sparks += Spark(floatArrayOf(cos(a) * 24, y, sin(a) * 20), floatArrayOf(cos(a) * v, up * (.4f + random.nextFloat()), sin(a) * v * .7f), .45f + .4f * random.nextFloat(), random.nextFloat() < .55f)
    }

    /** Touched on its way. */
    fun glitter() { if (sparks.size < 60) burst(12, air, 120f, 60f) }

    private fun fly(dt: Float) {
        for (s in sparks) {
            s.age += dt; s.v[1] -= 190 * dt
            for (i in 0..2) { s.at[i] += s.v[i] * dt; s.v[i] *= 1 - 1.6f * dt }
            if (s.at[1] < -47) { s.at[1] = -47f; s.v[1] *= -.45f }
        }
        for (r in rings) r.age += dt
        sparks.removeAll { it.age >= it.life }; rings.removeAll { it.age >= .6f }
    }

    /** Bands that wind around it while it changes, rings where it jumps and lands, sparks. */
    fun shine(out: Glow, dark: Boolean) {
        out.clear()
        fun tint(red: Boolean) = if (red) RED else if (dark) WHITE else ROSE
        val wind = if (!changing) 0f else if (back) bell(.1f, 1.35f) else bell(.16f, 1.42f)
        if (wind > .02f) for (r in 0..2) {
            var last: FloatArray? = null
            val c = tint(r != 1)
            for (i in 0..BAND) {
                val q = i / BAND.toFloat()
                val a = time * 11 - q * 3.4f + r * 2.094f
                val high = unit((if (back) since / 1.4f else since / 1.3f) - q * .25f)
                val y = (if (back) -1 else 1) * (92 * high - 46) + r * 7 - 7 + air + sin(a * 1.5f + r) * 7
                val wide = 66 - 24 * (q * .3f + melt * .5f)
                val p = floatArrayOf(cos(a) * wide, y, sin(a) * wide)
                last?.let { out.ribbon(it, p, (2.6f * (1 - q) + .3f) * unit(q * 7), c[0], c[1], c[2], wind * (1 - q).pow(1.6f) * (if (p[2] > 0) 1.5f else .8f)) }
                last = p
            }
        }
        for (s in sparks) {
            val left = 1 - s.age / s.life; val c = tint(s.red)
            out.streak(s.at[0], s.at[1], s.at[2], s.at[0] - s.v[0] * .022f, s.at[1] - s.v[1] * .022f, s.at[2] - s.v[2] * .022f, 1.5f * left + .4f, .3f, c[0], c[1], c[2], 1.9f * left)
        }
        for (r in rings) {
            val k = r.age / .6f; val wide = 20 + 72 * (1 - (1 - k).pow(3))
            fun on(i: Int) = (i * Mind.FULL / ROUND).let { floatArrayOf(cos(it) * wide, r.y, sin(it) * wide * .8f) }
            for (i in 0 until ROUND) out.ribbon(on(i), on(i + 1), 2.4f * (1 - k) + .4f, RED[0], RED[1], RED[2], 1.1f * (1 - k).pow(1.5f))
        }
        if (melt > .05f) out.dot(0f, air - 4, -40f, 70f, 1f, .25f, .1f, melt * .5f)
    }

    companion object {
        /** How it stands when nobody asks for anything. */
        const val REST = .2f
        const val TILT = .07f
        private const val BAND = 26
        private const val ROUND = 36
        private val RED = floatArrayOf(1f, .2f, .08f)
        private val WHITE = floatArrayOf(1f, .86f, .78f)
        private val ROSE = floatArrayOf(1f, .5f, .38f)
        internal fun unit(x: Float) = x.coerceIn(0f, 1f)
        internal fun ease(x: Float) = unit(x).let { it * it * (3 - 2 * it) }
        /** Shoots a little over its goal, so that things pop out rather than grow. */
        internal fun pop(x: Float) = unit(x).let { 1 + 3.4f * (it - 1).pow(3) + 2.4f * (it - 1).pow(2) }
    }
}

/** In the order of res/raw/puppy_mesh.bin, which video/puppy.py makes. */
internal enum class Part { W_LEAD, W_WING, HEAD, BODY, ARM_LEFT, ARM_RIGHT, TAIL, EAR_LEFT, EAR_RIGHT, HAIR, COLLAR, BALL, LID, NOSE, LIP_LEFT, LIP_RIGHT, GLAD_LEFT, GLAD_RIGHT, NAP_LEFT, NAP_RIGHT, MOUTH, TONGUE }

/** One part as it is drawn. What the numbers mean stands in puppy_vert.glsl and puppy_frag.glsl. */
internal class Piece(val part: Part, val place: FloatArray, val color: FloatArray, val skin: Float = 0f, val kind: Float = 0f, val paint: Float = 99f, val melt: Float = 0f, val wave: Float = 0f, val cheek: Float = 0f, val gloss: Float)

/** One frame of the puppy, or of anything between it and the W. */
internal class PuppyLook(m: Mind, shade: Float) {
    private val p = m.puppy
    val time = m.time
    val ground = p.face
    val edge = p.edge
    val hot = p.hot
    val lookX = p.lookX.v
    val lookY = p.lookY.v
    val ears = floatArrayOf(soft(p.earLeft.v + p.shaking.coerceAtLeast(0f) * .6f), soft(p.earRight.v + (-p.shaking).coerceAtLeast(0f) * .6f), soft(p.earLift.v), 0f)
    val limbs = floatArrayOf(sin(p.wagging) * .16f * p.wag.v.coerceIn(0f, 2f), p.tail.v + .05f * cos(p.wagging * 2) * p.wag.v, 0f, p.paw.v * (1 + (if (p.paw.goal > 0) .1f * sin(m.time * 12) else 0f)))
    /** Where its shadow is, how wide and how dark. */
    val shadow: FloatArray
    val pieces = ArrayList<Piece>(28)

    init {
        val t = p.shape; val face = p.face
        val gloss = 1 - .8f * t
        val flat = (m.squash.v + (if (p.changing && p.on && p.since < .38f) Puppy.ease(p.since / .3f) * .2f else 0f)).coerceIn(-.35f, .35f)
        val size = 1 - .13f * t
        val high = m.hop.v + p.air
        shadow = floatArrayOf(m.tremble + p.tremble, -55 + 7 * t, 50 + (1 - 1 / (1 + high.coerceAtLeast(0f) * .03f)) * 20, .62f * t / (1 + high.coerceAtLeast(0f) * .03f))

        val root = here().move(m.tremble * .7f + p.tremble, high - flat * 30, 0f).size((1 + flat * .55f) * size, (1 - flat) * size, (1 + flat * .55f) * size)
            .turn(m.roll.v + p.shaking * .09f, 0f, 0f, 1f).turn(m.tilt.v + p.flip, 1f, 0f, 0f)
        val w = (1 - t * 2).coerceAtLeast(0f)
        fun half(f: Flyer, yaw: Float, cx: Float, cy: Float, side: Float): FloatArray {
            val own = 1 - t; val a = p.apart * side
            return root.copyOf().turn(yaw + p.whirl, 0f, 1f, 0f).move(cx * w + f.x.v * own + a * 20, cy * w + f.y.v * own, f.z.v * own - a * 24)
                .turn(f.lean.v * own - a * .35f, 0f, 0f, 1f).turn(f.flip.v * own - a * 1.1f, 0f, 1f, 0f).move(-cx * w, -cy * w, 0f)
        }
        val k = Puppy.unit((t - .55f) / .45f)
        val head = half(m.lead, m.behind.v + (m.turn.v - m.behind.v) * t, -24f, -8f, -1f).move(0f, m.hop.speed * -.012f * k, 0f)
            .about(0f, -10f, -3f) { turn((p.headTurn.v + p.shaking * .42f) * k, 0f, 1f, 0f).turn((p.headNod.v + (if (p.asleep && m.awake) sin(m.time * 2.2f) * .04f else 0f)) * k, 1f, 0f, 0f).turn((p.headBank.v + p.shaking * .34f) * k, 0f, 0f, 1f) }
        val body = half(m.wing, m.turn.v, 20f, 2f, 1f)

        val lead = .007f + .913f * shade * shade
        // White in the light too, whatever the colour of the W was.
        val c = lead + (.92f - lead) * (t * 2).coerceAtMost(1f)
        val white = floatArrayOf(c, c * .985f, c * .955f)
        val wave = p.melt * 2.1f

        if (t < .5f) {
            pieces += Piece(Part.W_LEAD, head, white, melt = t * 2, wave = wave, gloss = gloss)
            pieces += Piece(Part.W_WING, body, RED, melt = t * 2, wave = wave, gloss = gloss)
        } else {
            val solid = (1 - t) * 2; val paint = (1 - p.paint) * 34
            // The head starts white and the red runs over it. With the body it is the other way round.
            pieces += Piece(Part.HEAD, head, white, melt = solid, wave = wave, paint = paint, cheek = .75f * face, gloss = gloss)
            pieces += Piece(Part.BODY, body, white, melt = solid, wave = wave, paint = -paint, gloss = gloss)
            fun grow(part: Part, out: Float, on: FloatArray, x: Float, y: Float, z: Float, color: FloatArray, kind: Float, paint: Float = 99f) {
                if (out < .02f) return
                val s = Puppy.pop(out)
                pieces += Piece(part, on.copyOf().about(x, y, z) { size(s * (1 + .35f * (1 - out)), s, s) }, color, kind = kind, paint = paint, wave = wave * .6f, gloss = gloss)
            }
            grow(Part.ARM_LEFT, p.legs, body, -9.5f, -27f, 8f, white, 0f, -paint); grow(Part.ARM_RIGHT, p.legs, body, 9.5f, -27f, 8f, white, 4f, -paint)
            grow(Part.TAIL, p.tailOut, body, 0f, -38f, -20f, white, 3f, -paint)
            grow(Part.EAR_LEFT, p.earsOut, head, -25f, 37f, -2f, RED, 1f); grow(Part.EAR_RIGHT, p.earsOut, head, 25f, 37f, -2f, RED, 2f)
            grow(Part.HAIR, p.hairOut, head, 0f, 42f, 2f, white, 0f)
            if (face > .03f) face(p, head, body, white, Puppy.pop(face), gloss, m.time)
        }
    }

    private fun face(p: Puppy, head: FloatArray, body: FloatArray, white: FloatArray, f: Float, gloss: Float, time: Float) {
        fun add(part: Part, at: FloatArray, color: FloatArray, skin: Float, melt: Float = 0f) { pieces += Piece(part, at, color, skin = skin, melt = melt, gloss = gloss) }
        pieces += Piece(Part.COLLAR, body.copyOf().about(0f, -14f, 0f) { size(f, f, f) }, COLLAR, gloss = .6f)
        val tag = body.copyOf().move(0f, TAG_Y, TAG_Z).turn(-.12f, 1f, 0f, 0f).size(f, f, f)
        add(Part.BALL, tag.copyOf().size(5.6f, 5.6f, 1.5f), GOLD, 6f)
        val w = tag.move(0f, 0f, 1.7f).size(.082f, .082f, .09f)
        add(Part.W_LEAD, w, SNOW, 0f); add(Part.W_WING, w, RED, 0f)

        val shut = maxOf(p.lid.v.coerceIn(0f, 1f), p.shut)
        for (left in listOf(true, false)) {
            if (shut > .72f) { add(if (p.asleep) { if (left) Part.NAP_LEFT else Part.NAP_RIGHT } else { if (left) Part.GLAD_LEFT else Part.GLAD_RIGHT }, head.copyOf().size(f, f, f), INK, 6f); continue }
            val side = if (left) -1f else 1f
            val at = head.copyOf().move(side * 16.2f, 12.6f, EYE_Z - 1.5f).turn(side * .34f, 0f, 1f, 0f).turn(-.06f, 1f, 0f, 0f).size(f, f, f)
            add(Part.BALL, at.copyOf().size(8.3f, 9.1f, 4.2f), INK, 1f)
            fun lid(angle: Float, below: Boolean) = add(Part.LID, at.copyOf().turn(if (below) PI.toFloat() else 0f, 0f, 0f, 1f).turn(angle, 1f, 0f, 0f).size(8.7f, 9.6f, 4.9f), if (left) white else RED, 2f)
            if (shut > .05f) lid(-.95f + shut * 1.9f, false)
            if (p.low.v > .02f) lid(-1f + p.low.v, true)
        }
        add(Part.NOSE, head.copyOf().about(0f, 8f, 30f) { size(f, f, f) }, INK, 4f)
        for (part in listOf(Part.LIP_LEFT, Part.LIP_RIGHT)) add(part, head.copyOf().about(0f, 0f, 20f) { size(f, f, f) }, INK, 6f)
        val open = (p.mouth.v * (1 + .05f * sin(time * 15))).coerceIn(0f, 1f)
        if (open > .03f) {
            add(Part.MOUTH, head.copyOf().size(f, f, f), INK, 3f, 1 - open)
            val out = p.tongue.v.coerceIn(0f, 1.15f) * (1 + .12f * sin(time * 15))
            if (out > .05f) add(Part.TONGUE, head.copyOf().about(0f, -6.6f, MOUTH_Z - 1) { size(.75f + .25f * out.coerceAtMost(1f), out * open.coerceAtLeast(.3f), 1f) }, INK, 5f)
        }
    }

    private companion object {
        const val EYE_Z = 25.56f
        const val MOUTH_Z = 30.57f
        const val TAG_Y = -25.13f
        const val TAG_Z = 22.76f
        val RED = floatArrayOf(1f, .027f, .005f)
        val COLLAR = floatArrayOf(.55f, .009f, .004f)
        val GOLD = floatArrayOf(1f, .55f, .14f)
        val SNOW = floatArrayOf(.92f, .906f, .88f)
        val INK = floatArrayOf(.035f, .012f, .010f)
        /** Ears swing far, not round. */
        fun soft(a: Float) = .5f * tanh(a / .5f)
        fun here() = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
        fun FloatArray.move(x: Float, y: Float, z: Float) = also { Matrix.translateM(it, 0, x, y, z) }
        fun FloatArray.size(x: Float, y: Float, z: Float) = also { Matrix.scaleM(it, 0, x, y, z) }
        fun FloatArray.turn(a: Float, x: Float, y: Float, z: Float) = also { Matrix.rotateM(it, 0, a * 57.29578f, x, y, z) }
        inline fun FloatArray.about(x: Float, y: Float, z: Float, act: FloatArray.() -> Unit) = move(x, y, z).also(act).move(-x, -y, -z)
    }
}
