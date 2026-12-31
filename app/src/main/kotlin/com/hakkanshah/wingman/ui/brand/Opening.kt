package com.hakkanshah.wingman.ui.brand

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The opening shot. Two lights come out of the dark, winding around each other, and turn out to be the two flyers. They
 * strike together, sparks fly, and the W they make goes to its place on Home. From the moment they lock it is the
 * [mind] that moves them, and Home goes on with the same one, so nothing jumps when it takes over.
 */
class Opening(val mind: Mind) {
    @Volatile var time = 0f
        private set
    private var locked = false
    private var left = false
    /** The light of the strike, from 1 back to 0. */
    var flash = 0f; private set
    /** How much of the way to its place on Home it has gone. */
    var way = 0f; private set
    /** How far the blow throws the picture aside, in parts of the screen's width. */
    val shake get() = if (time < LOCK) 0f else sin((time - LOCK) * 75f) * exp(-(time - LOCK) * 9f) * .016f
    val over get() = time >= END

    private val random = Random(11)
    private val stars = List(STARS) { floatArrayOf(random.around(330f), random.around(420f), random.nextFloat() * DEEP) }
    private val sparks = List(SPARKS) {
        val a = random.nextFloat() * TURN; val up = random.around(1f); val flat = sqrt(1 - up * up); val v = 130f + 420f * random.nextFloat().pow(2)
        floatArrayOf(cos(a) * flat * v, up * v, sin(a) * flat * v * .6f, .45f + random.nextFloat() * .65f, random.nextFloat())
    }

    init { fly() }

    fun step(dt: Float) {
        time += dt
        if (time < LOCK) { fly(); return }
        if (!locked) {
            locked = true
            for (s in mind.lead.all + mind.wing.all) s.rest()
            mind.turn.rest(); mind.behind.v = mind.turn.v
            mind.squash.speed = 3.4f; mind.hop.speed = 45f
            mind.lead.x.speed = -60f; mind.wing.x.speed = 60f; mind.lead.lean.speed = -2.4f; mind.wing.lean.speed = 2.4f
            flash = 1f
        }
        flash *= exp(-dt * 5f)
        if (!left && time > LEAVE) { left = true; mind.twirl() }
        mind.step(dt)
        way = ease(((time - LEAVE) / (END - LEAVE)).coerceIn(0f, 1f))
    }

    private fun fly() {
        for ((f, side) in listOf(mind.lead to -1f, mind.wing to 1f)) {
            val p = path(side, time)
            // The path is as seen, the body lives in the turned mark: turn it back.
            val y = p[1] * cos(Mind.TILT) + p[2] * sin(Mind.TILT); val z = p[2] * cos(Mind.TILT) - p[1] * sin(Mind.TILT)
            f.x.v = p[0] * cos(Mind.REST) - z * sin(Mind.REST); f.y.v = y; f.z.v = z * cos(Mind.REST) + p[0] * sin(Mind.REST)
            val left = 1 - ease((time / (LOCK * .8f)).coerceAtMost(1f))
            f.flip.v = side * 2 * Mind.FULL * left
            f.lean.v = side * .9f * left
        }
    }

    /** As the viewer sees it: a coil out of the deep that swings past once, draws back at the end, and strikes. */
    private fun path(side: Float, t: Float): FloatArray {
        val p = (t / LOCK).coerceIn(0f, 1f)
        val q = (1 - p / .84f).coerceAtLeast(0f)
        val a = q.pow(1.4f) * 10f + (if (side > 0) 0f else PI.toFloat())
        val r = 120f * q.pow(.8f) * (.5f + .5f * sin(PI.toFloat() * p.pow(.7f)))
        val u = ((p - .62f) / .38f).coerceIn(0f, 1f)
        val pull = 37f * (if (u < .62f) (u / .62f).let { it * it * (3 - 2 * it) } else 1 - ((u - .62f) / .38f).pow(2.4f))
        return floatArrayOf(cos(a) * r + side * pull, sin(a) * r * .9f + side * pull * .22f, -DEEP * .85f * q.pow(1.6f) + 85f * sin(PI.toFloat() * p.pow(1.5f)).pow(2) * q.pow(.3f) + pull * .5f)
    }

    // -- Light

    /** Everything that glows, for this moment. */
    fun shine(out: Glow) {
        out.clear()
        val fly = (time / LOCK).coerceAtMost(1f)
        val since = time - LOCK
        // Dust that rushes past, faster and faster, and is gone after the strike.
        val rush = (fly * 2.5f).coerceAtMost(1f) * (if (since > 0) exp(-since * 7f) else 1f)
        if (rush > .02f) for (s in stars) {
            val far = DEEP * .5f * time + DEEP * 1.1f * fly * fly
            val z = 230f - ((s[2] + DEEP * 8 - far) % DEEP)
            val seen = ((z + DEEP) / 500f).coerceIn(0f, 1f) * ((230f - z) / 60f).coerceAtMost(1f)
            out.streak(s[0], s[1], z, s[0], s[1], z - 14f - 60f * fly, .9f, .5f, 1f, .62f, .5f, .5f * rush * seen)
        }
        // What the two leave behind them.
        for (side in listOf(-1f, 1f)) {
            var a = placed(side, time)
            for (i in 1..TRAIL) {
                val b = placed(side, time - i * .013f)
                if (time - i * .013f < 0f || time - i * .013f > LOCK) { a = b; continue }
                val k = 1 - i / (TRAIL + 1f)
                val dim = (time / .25f).coerceAtMost(1f) * k * k
                if (side > 0) out.ribbon(a, b, 9f * k + 1.5f, 1f, .24f, .10f, .75f * dim) else out.ribbon(a, b, 7f * k + 1.2f, 1f, .86f, .74f, .5f * dim)
                out.ribbon(a, b, 2.2f * k, 1f, .9f, .8f, .7f * dim)
                a = b
            }
            // Far away they are only lights.
            val at = placed(side, time)
            val far = (-at[2] / 260f).coerceIn(0f, 1f)
            if (time < LOCK && far > 0) out.dot(at[0], at[1], at[2], 46f, 1f, if (side > 0) .35f else .8f, if (side > 0) .18f else .65f, far * (time / .2f).coerceAtMost(1f))
        }
        if (since < 0) return
        out.dot(0f, 0f, 20f, 60f + 260f * (1 - flash), 1f, .55f, .32f, flash * flash)
        out.dot(0f, 0f, 30f, 90f, 1f, .95f, .85f, flash * flash * flash * .9f)
        for (s in sparks) {
            val left = 1 - since / s[3]
            if (left <= 0) continue
            fun at(t: Float, axis: Int) = s[axis] * (1 - exp(-3.2f * t)) / 3.2f * 1.5f - (if (axis == 1) 95f * t * t else 0f)
            val before = (since - .03f).coerceAtLeast(0f)
            out.streak(at(since, 0), at(since, 1), at(since, 2), at(before, 0), at(before, 1), at(before, 2), 1.5f * left + .5f, .3f, 1f, .45f + .5f * s[4], .15f + .6f * s[4], left)
        }
    }

    /** Where the middle of a flyer is seen, turned the way the whole mark is. */
    private fun placed(side: Float, t: Float): FloatArray {
        val p = path(side, t)
        val x = if (side > 0) 20f else -24f; val y = if (side > 0) 2f else -8f; val z = -x * sin(Mind.REST)
        return floatArrayOf(p[0] + x * cos(Mind.REST), p[1] + y * cos(Mind.TILT) - z * sin(Mind.TILT), p[2] + y * sin(Mind.TILT) + z * cos(Mind.TILT))
    }

    companion object {
        const val LOCK = 1.35f
        const val LEAVE = 2.1f
        const val END = 2.8f
        private const val DEEP = 700f
        private const val STARS = 70
        private const val SPARKS = 90
        private const val TRAIL = 34
        private const val TURN = (2 * PI).toFloat()
        private fun ease(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (2 - 2 * x).let { it * it * it } / 2
        private fun Random.around(r: Float) = (nextFloat() * 2 - 1) * r
    }
}

/** Soft strokes of light, as corners of flat pieces that face the viewer. Each corner: place, where on the piece, colour. */
class Glow(private val eye: Float) {
    val corners = FloatArray(MAX * 4 * SIZE)
    var pieces = 0; private set

    fun clear() { pieces = 0 }

    /** A round light. */
    fun dot(x: Float, y: Float, z: Float, r: Float, red: Float, green: Float, blue: Float, bright: Float) {
        if (pieces == MAX || bright < .01f) return
        for ((u, v) in CORNERS) corner(x + u * r, y + v * r, z, u, v, red, green, blue, bright)
        pieces++
    }

    /** From one place to another, soft at both ends. */
    fun streak(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, wa: Float, wb: Float, red: Float, green: Float, blue: Float, bright: Float) =
        piece(ax, ay, az, bx, by, bz, wa, wb, 1f, red, green, blue, bright)

    /** A part of a longer band: soft only at its sides, so that the parts join. */
    fun ribbon(a: FloatArray, b: FloatArray, wide: Float, red: Float, green: Float, blue: Float, bright: Float) = piece(a[0], a[1], a[2], b[0], b[1], b[2], wide, wide, 0f, red, green, blue, bright)

    private fun piece(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, wa: Float, wb: Float, ends: Float, red: Float, green: Float, blue: Float, bright: Float) {
        if (pieces == MAX || bright < .01f) return
        // Which way it runs on the screen, to widen it across that.
        val ka = eye / (eye - az); val kb = eye / (eye - bz)
        var dx = ax * ka - bx * kb; var dy = ay * ka - by * kb
        val l = sqrt(dx * dx + dy * dy)
        if (l < .01f) { dx = 0f; dy = 1f } else { dx /= l; dy /= l }
        corner(ax - dy * wa, ay + dx * wa, az, -1f, ends, red, green, blue, bright); corner(ax + dy * wa, ay - dx * wa, az, 1f, ends, red, green, blue, bright)
        corner(bx + dy * wb, by - dx * wb, bz, 1f, -ends, red, green, blue, bright); corner(bx - dy * wb, by + dx * wb, bz, -1f, -ends, red, green, blue, bright)
        pieces++
    }

    private var next = 0
    private fun corner(x: Float, y: Float, z: Float, u: Float, v: Float, r: Float, g: Float, b: Float, bright: Float) {
        if (next >= 4) next = 0
        val i = (pieces * 4 + next++) * SIZE
        corners[i] = x; corners[i + 1] = y; corners[i + 2] = z; corners[i + 3] = u; corners[i + 4] = v
        corners[i + 5] = r * bright; corners[i + 6] = g * bright; corners[i + 7] = b * bright
    }

    companion object {
        const val MAX = 340
        const val SIZE = 8
        private val CORNERS = listOf(-1f to 1f, 1f to 1f, 1f to -1f, -1f to -1f)
    }
}
