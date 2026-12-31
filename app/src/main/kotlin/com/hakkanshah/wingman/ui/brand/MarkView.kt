package com.hakkanshah.wingman.ui.brand

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.ui.geometry.Offset
import com.hakkanshah.wingman.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The mark in three dimensions, moved by its [Mind]. Thinking and springs run on the main thread, drawing on one of its
 * own, and nothing runs while it is not in front.
 */
@SuppressLint("ViewConstructor") // Only made in code.
class MarkView(context: Context, given: Mind?, private val onFailure: () -> Unit) : TextureView(context), TextureView.SurfaceTextureListener, Choreographer.FrameCallback {
    private val lively = ValueAnimator.areAnimatorsEnabled()
    val mind = given ?: Mind(lively)
    /** Where a finger is on the page, as seen from the mark, or null. */
    var finger: () -> Offset? = { null }
    /** Told how glad it is, now and then. */
    var onJoy: (Float) -> Unit = {}
    private var painter: Painter? = null
    private var running = false
    private var last = 0L
    private var even = false
    private var stale = true
    private var told = 0f

    var dark = true
        set(on) { if (field != on) { field = on; stale = true } }

    private val glow = Glow(Painter.EYE)

    init { isOpaque = false; surfaceTextureListener = this }

    fun wake() { stale = true }

    fun resume() {
        if (running) return
        running = true
        last = 0
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        if (lively) sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensors.registerListener(gravity, it, SensorManager.SENSOR_DELAY_GAME) }
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun pause() {
        running = false
        mind.release(); mind.letGo()
        (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(gravity)
        Choreographer.getInstance().removeFrameCallback(this)
    }

    private val gravity = object : SensorEventListener {
        private var x = 0f
        private var y = 0f
        override fun onSensorChanged(e: SensorEvent) {
            // People hold a phone so that about 6 of the 9.8 pull along its length.
            x += ((e.values[0] * .055f).coerceIn(-.3f, .3f) - x) * .12f
            y += (((e.values[1] - 6f) * .035f).coerceIn(-.16f, .16f) - y) * .12f
            mind.lean(x, y)
        }
        override fun onAccuracyChanged(s: Sensor, accuracy: Int) = Unit
    }

    override fun doFrame(now: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        // Not before the first picture can be drawn, or half of the arrival would be over unseen.
        val painter = painter?.takeIf { it.ready } ?: return
        // The opening shot is moving it.
        if (Shot.playing) { last = 0L; return }
        val calm = !mind.puppy.lively && (mind.mood == Mind.Mood.CALM || mind.mood == Mind.Mood.DOZING)
        // Slow movements look the same at half the frames and take half the battery.
        even = !even
        if (calm && even && finger() == null) return
        if (mind.still && !stale) { last = 0L; return }
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f)
        last = now
        finger()?.let { mind.watch(it.x, it.y) }
        mind.step(dt)
        if (abs(mind.joy - told) > .02f) { told = mind.joy; onJoy(told) }
        if (painter.busy) return
        stale = false
        mind.puppy.shine(glow, dark)
        painter.draw(Pose(mind, if (dark) 1f else 0f, spot = Spot(width / 2f, height / 2f, height * TALL.toFloat() / HIGH, width.toFloat(), height.toFloat()), glow = glow, cover = if (dark) 0f else 1f))
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stale = true
        painter = Painter(context, surface, width, height, glows = true) { ok -> post { if (ok) animate().alpha(1f).setDuration(160).start() else onFailure() } }
        alpha = 0f
    }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) { painter?.size(width, height); stale = true }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    // The painter may be in the middle of a frame, so it lets go of the surface itself.
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean { painter?.close(); painter = null; return false }

    companion object {
        /** How much room the mark takes on a page, and how much more is drawn around it for its leaps and sparks. In dp. */
        const val TALL = 230
        const val HIGH = 330
    }
}

/** Where on a larger surface the mark is drawn: its middle, how tall its picture is, and the size of the surface. */
internal class Spot(val x: Float, val y: Float, val tall: Float, val width: Float, val height: Float)

/** One frame: where each of the two is, worked out here so that the painter's thread never reads what is moving. */
internal class Pose(m: Mind, val shade: Float, val flash: Float = 0f, val spot: Spot? = null, val glow: Glow? = null, val cover: Float = 0f) {
    val life = m.life
    val gazeX = m.gazeX
    val gazeY = m.gazeY
    /** Null while it is nothing but the W. */
    val puppy = if (m.puppy.on || m.puppy.changing) PuppyLook(m, shade) else null
    val places = listOf(place(m, m.lead, m.behind.v, -24f, -8f), place(m, m.wing, m.turn.v, 20f, 2f))

    private fun place(m: Mind, f: Flyer, turn: Float, cx: Float, cy: Float) = FloatArray(16).also { a ->
        fun deg(r: Float) = r * 57.29578f
        val flat = m.squash.v.coerceIn(-.3f, .3f)
        Matrix.setIdentityM(a, 0)
        Matrix.translateM(a, 0, m.tremble * .7f, m.hop.v - flat * 30f, 0f)
        Matrix.scaleM(a, 0, 1 + flat * .55f, 1 - flat, 1 + flat * .55f)
        Matrix.rotateM(a, 0, deg(m.roll.v), 0f, 0f, 1f)
        Matrix.rotateM(a, 0, deg(m.tilt.v), 1f, 0f, 0f)
        Matrix.rotateM(a, 0, deg(turn), 0f, 1f, 0f)
        Matrix.translateM(a, 0, cx + f.x.v, cy + f.y.v, f.z.v)
        Matrix.rotateM(a, 0, deg(f.lean.v), 0f, 0f, 1f)
        Matrix.rotateM(a, 0, deg(f.flip.v), 0f, 1f, 0f)
        Matrix.translateM(a, 0, -cx, -cy, 0f)
    }
}

/** Draws the mark on a thread of its own with OpenGL ES 2, which every phone has. */
internal class Painter(context: Context, private val surface: Any, private var width: Int, private var height: Int, private val glows: Boolean = false, onReady: (Boolean) -> Unit) {
    private val thread = HandlerThread("mark").apply { start() }
    private val gl = Handler(thread.looper)
    @Volatile var busy = true
        private set
    @Volatile var ready = false
        private set
    private var scale = 1f
    private var slow = 0

    private var display = EGL14.EGL_NO_DISPLAY
    private var egl = EGL14.EGL_NO_CONTEXT
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var glowProgram = 0
    private var glowView = 0
    private var glowCover = 0
    private var puppyProgram = 0
    private var shadowProgram = 0
    private var puppyParts = emptyList<IntArray>()
    private var square = 0
    private val glowCorners by lazy { ByteBuffer.allocateDirect(Glow.MAX * 4 * Glow.SIZE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer() }
    private val glowOrder by lazy {
        ByteBuffer.allocateDirect(Glow.MAX * 12).order(ByteOrder.nativeOrder()).asShortBuffer().apply { for (i in 0 until Glow.MAX) for (k in intArrayOf(0, 1, 2, 0, 2, 3)) put((i * 4 + k).toShort()); position(0) }
    }
    private var parts = emptyList<IntArray>()
    private var works = false
    private val places = HashMap<Int, HashMap<String, Int>>()
    private var using = 0
    private val wide = IntArray(1)
    private val high = IntArray(1)

    init {
        val app = context.applicationContext
        gl.post {
            works = runCatching { open(); load(app) }.isSuccess
            ready = works
            busy = false
            onReady(works)
        }
    }

    fun size(w: Int, h: Int) { gl.post { width = w; height = h; if (scale < 1f) shrink() } }

    fun draw(p: Pose) {
        busy = true
        gl.post {
            val from = System.nanoTime()
            if (works) runCatching { paint(p) }
            // Fewer dots rather than fewer frames: a phone that keeps being late draws it smaller and stretches it.
            slow = if (System.nanoTime() - from > LATE) slow + 1 else (slow - 1).coerceAtLeast(0)
            if (slow > 12 && scale > .5f) { slow = 0; scale *= .75f; shrink() }
            busy = false
        }
    }

    private fun shrink() = (surface as? SurfaceTexture)?.setDefaultBufferSize((width * scale).toInt(), (height * scale).toInt())

    fun close() {
        gl.post {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
                if (egl != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, egl)
            }
            (surface as? SurfaceTexture)?.release()
        }
        thread.quitSafely()
    }

    @Volatile private var playing = false

    /** Draws one frame after the other by itself, each from what [next] gives for the seconds that went by, until that is null. */
    fun play(next: (Float) -> Pose?) {
        playing = true
        gl.post {
            if (!works) return@post
            var last = 0L
            Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
                override fun doFrame(now: Long) {
                    if (!playing) return
                    val pose = next(if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f)) ?: run { playing = false; return }
                    last = now
                    runCatching { paint(pose) }
                    Choreographer.getInstance().postFrameCallback(this)
                }
            })
        }
    }

    /** Stops [play] and waits for the frame it may be in. */
    fun finish() {
        playing = false
        val done = CountDownLatch(1)
        if (gl.post { done.countDown() }) done.await(100, TimeUnit.MILLISECONDS)
    }

    /** The system takes the surface away as soon as this returns. */
    fun closeNow() { playing = false; close(); thread.join(500) }

    private fun open() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0))
        // Smooth edges where the phone can, plain ones where it cannot.
        val config = config(4) ?: config(0) ?: error("no config")
        egl = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, window, window, egl))
        // The screen already sets the pace. Waiting for it a second time would only add delay.
        EGL14.eglSwapInterval(display, 0)
    }

    private fun config(samples: Int): EGLConfig? {
        val wish = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
        )
        val found = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        return if (EGL14.eglChooseConfig(display, wish, 0, found, 0, 1, count, 0) && count[0] > 0) found[0] else null
    }

    private fun load(context: Context) {
        fun raw(id: Int) = context.resources.openRawResource(id).use { it.readBytes() }
        fun shader(type: Int, id: Int): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, String(raw(id)))
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(s) }
            return s
        }
        fun program(vertex: Int, fragment: Int, vararg inputs: String): Int {
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vertex))
            GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            inputs.forEachIndexed { i, name -> GLES20.glBindAttribLocation(p, i, name) }
            GLES20.glLinkProgram(p)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(p) }
            return p
        }
        if (glows) {
            glowProgram = program(R.raw.glow_vert, R.raw.glow_frag, "position", "on", "tint")
            glowView = GLES20.glGetUniformLocation(glowProgram, "view")
            glowCover = GLES20.glGetUniformLocation(glowProgram, "cover")
        }
        program = program(R.raw.mark_vert, R.raw.mark_frag, "position", "normal")
        use(program)

        fun upload(target: Int, from: ByteBuffer, bytes: Int): Int {
            val id = IntArray(1)
            GLES20.glGenBuffers(1, id, 0)
            val direct = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
            val part = ByteArray(bytes)
            from.get(part)
            direct.put(part).position(0)
            GLES20.glBindBuffer(target, id[0])
            GLES20.glBufferData(target, bytes, direct, GLES20.GL_STATIC_DRAW)
            return id[0]
        }
        // Per part: how many points and corners, the points as place and normal in shorts, the corners.
        val mesh = ByteBuffer.wrap(raw(R.raw.mark_mesh)).order(ByteOrder.LITTLE_ENDIAN)
        parts = List(2) {
            val points = mesh.int * POINT
            val corners = mesh.int
            intArrayOf(upload(GLES20.GL_ARRAY_BUFFER, mesh, points), upload(GLES20.GL_ELEMENT_ARRAY_BUFFER, mesh, corners * 2), corners)
        }
        if (glows) {
            // The same with the shade and the bend of each point, and for some a second shape to melt into.
            puppyProgram = program(R.raw.puppy_vert, R.raw.puppy_frag, "a0", "n0", "a1", "n1", "mask", "more")
            shadowProgram = program(R.raw.shadow_vert, R.raw.shadow_frag, "position")
            val puppy = ByteBuffer.wrap(raw(R.raw.puppy_mesh)).order(ByteOrder.LITTLE_ENDIAN)
            puppyParts = List(Part.entries.size) {
                val points = puppy.int
                val corners = puppy.int
                val size = if (puppy.int == 1) 32 else 16
                intArrayOf(upload(GLES20.GL_ARRAY_BUFFER, puppy, points * size), upload(GLES20.GL_ELEMENT_ARRAY_BUFFER, puppy, corners * 2), corners, size)
            }
            square = upload(GLES20.GL_ARRAY_BUFFER, ByteBuffer.wrap(byteArrayOf(-1, 1, 1, 1, -1, -1, 1, -1)), 8)
            use(puppyProgram)
            GLES20.glUniform3f(at("room"), .02f, .02f, .025f)
            GLES20.glUniform1f(at("eye"), EYE)
        }
        use(program)
        GLES20.glUniform3f(at("room"), .012f, .012f, .016f)
        GLES20.glUniform1f(at("eye"), EYE)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glEnableVertexAttribArray(1)
    }

    private fun use(program: Int) { using = program; GLES20.glUseProgram(program) }
    private fun at(name: String) = places.getOrPut(using) { HashMap() }.getOrPut(name) { GLES20.glGetUniformLocation(using, name) }

    /** Six soft boxes as in a photo studio: over it, at both sides, a blue one from below and two thin ones for the gleam, of which one goes where it looks. */
    private fun lamps(x: Float, y: Float, bright: Float) {
        val all = arrayOf(
            floatArrayOf(0f, 140f, 40f, 300f, 50f, 8f, 8f, 8f), floatArrayOf(-150f, 20f, 90f, 50f, 240f, 4f, 4f, 4f), floatArrayOf(170f, 10f, 50f, 30f, 260f, 4.5f, .45f, .19f),
            floatArrayOf(0f, -130f, 40f, 260f, 50f, .3f, .24f, 1.2f), floatArrayOf(70f + 90f * x, 90f - 70f * y, 150f, 120f, 10f, 9f, 9f, 9f), floatArrayOf(-60f, -40f, 170f, 60f, 8f, 3f, 3f, 3f),
        )
        fun FloatArray.unit(): FloatArray { val l = sqrt(this[0] * this[0] + this[1] * this[1] + this[2] * this[2]); return floatArrayOf(this[0] / l, this[1] / l, this[2] / l) }
        fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        val lamp = FloatArray(18); val across = FloatArray(18); val up = FloatArray(18); val light = FloatArray(18)
        all.forEachIndexed { i, l ->
            val to = floatArrayOf(l[0], l[1], l[2]).unit()
            val x = cross(floatArrayOf(0f, 1f, 0f), to).unit()
            val y = cross(to, x)
            for (a in 0..2) { lamp[i * 3 + a] = l[a]; across[i * 3 + a] = x[a] * l[3] / 2; up[i * 3 + a] = y[a] * l[4] / 2; light[i * 3 + a] = l[5 + a] * bright }
        }
        GLES20.glUniform3fv(at("lamp"), 6, lamp, 0)
        GLES20.glUniform3fv(at("across"), 6, across, 0)
        GLES20.glUniform3fv(at("up"), 6, up, 0)
        GLES20.glUniform3fv(at("light"), 6, light, 0)
    }

    private fun paint(p: Pose) {
        // The new size counts from the next picture on, so ask for the one this picture has.
        EGL14.eglQuerySurface(display, window, EGL14.EGL_WIDTH, wide, 0)
        EGL14.eglQuerySurface(display, window, EGL14.EGL_HEIGHT, high, 0)
        GLES20.glViewport(0, 0, wide[0], high[0])
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val near = 100f; val far = 1300f
        val depth = (far + near) / (near - far)
        // Drawn as if alone on a picture of its own, then moved to its spot. So it looks the same in both places.
        val spot = p.spot ?: Spot(width / 2f, height / 2f, height.toFloat(), width.toFloat(), height.toFloat())
        val f = EYE / (TALL / 2) * spot.tall
        val ox = 2 * spot.x / spot.width - 1
        val oy = 1 - 2 * spot.y / spot.height
        val view = floatArrayOf(f / spot.width, 0f, 0f, 0f, 0f, f / spot.height, 0f, 0f, -ox, -oy, depth, -1f, ox * EYE, oy * EYE, -EYE * depth + 2 * far * near / (near - far), EYE)
        if (p.puppy != null && puppyParts.isNotEmpty()) puppy(p, p.puppy, view) else mark(p, view)
        p.glow?.let { shine(it, view, p.cover) }
        EGL14.eglSwapBuffers(display, window)
    }

    private fun mark(p: Pose, view: FloatArray) {
        GLES20.glUniformMatrix4fv(at("view"), 1, false, view, 0)
        GLES20.glUniform1f(at("life"), p.life)
        lamps(p.gazeX, p.gazeY, 1 + 1.4f * p.flash)
        parts.forEachIndexed { i, (points, corners, count) ->
            GLES20.glUniformMatrix4fv(at("turn"), 1, false, p.places[i], 0)
            if (i == 1) GLES20.glUniform3f(at("color"), 1f, .027f, .005f) else { val c = .007f + .913f * p.shade * p.shade; GLES20.glUniform3f(at("color"), c, c, c * .98f) }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, points)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, corners)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_SHORT, false, POINT, 0)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_SHORT, true, POINT, 6)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
        }
    }

    private fun puppy(p: Pose, look: PuppyLook, view: FloatArray) {
        // Its shadow lies under everything.
        use(shadowProgram)
        GLES20.glUniformMatrix4fv(at("view"), 1, false, view, 0)
        val (x, y, wide, deep) = look.shadow
        GLES20.glUniform4f(at("spot"), x, y, wide, deep * (.4f + .6f * p.life))
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisableVertexAttribArray(1)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, square)
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_BYTE, false, 2, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glEnable(GLES20.GL_CULL_FACE); GLES20.glDisable(GLES20.GL_BLEND)

        use(puppyProgram)
        GLES20.glUniformMatrix4fv(at("view"), 1, false, view, 0)
        lamps(p.gazeX, p.gazeY, 1f)
        for ((name, value) in listOf("life" to p.life, "time" to look.time % 100f, "ground" to look.ground, "edge" to look.edge, "hot" to look.hot)) GLES20.glUniform1f(at(name), value)
        GLES20.glUniform2f(at("look"), look.lookX, look.lookY)
        GLES20.glUniform4fv(at("ear"), 1, look.ears, 0)
        GLES20.glUniform4fv(at("limb"), 1, look.limbs, 0)
        for (i in 1..5) GLES20.glEnableVertexAttribArray(i)
        for (piece in look.pieces) {
            val (points, corners, count, size) = puppyParts[piece.part.ordinal]
            GLES20.glUniformMatrix4fv(at("turn"), 1, false, piece.place, 0)
            GLES20.glUniform3fv(at("color"), 1, piece.color, 0)
            GLES20.glUniform1f(at("skin"), piece.skin); GLES20.glUniform1f(at("kind"), piece.kind); GLES20.glUniform1f(at("paint"), piece.paint)
            GLES20.glUniform1f(at("melt"), piece.melt); GLES20.glUniform1f(at("wave"), piece.wave); GLES20.glUniform1f(at("cheek"), piece.cheek); GLES20.glUniform1f(at("gloss"), piece.gloss)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, points)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, corners)
            // Those with only one shape melt into themselves.
            val other = if (size == 32) 16 else 0
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_SHORT, false, size, 0)
            GLES20.glVertexAttribPointer(5, 2, GLES20.GL_UNSIGNED_BYTE, true, size, 6)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_SHORT, true, size, 8)
            GLES20.glVertexAttribPointer(4, 1, GLES20.GL_SHORT, true, size, 14)
            GLES20.glVertexAttribPointer(2, 3, GLES20.GL_SHORT, false, size, other)
            GLES20.glVertexAttribPointer(3, 3, GLES20.GL_SHORT, true, size, other + 8)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        for (i in 2..5) GLES20.glDisableVertexAttribArray(i)
        use(program)
    }

    /** Light is added on top. The mark hides what is behind it, light hides nothing. */
    private fun shine(glow: Glow, view: FloatArray, cover: Float) {
        if (glow.pieces == 0) return
        GLES20.glUseProgram(glowProgram)
        GLES20.glUniformMatrix4fv(glowView, 1, false, view, 0)
        GLES20.glUniform1f(glowCover, cover)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        glowCorners.position(0)
        glowCorners.put(glow.corners, 0, glow.pieces * 4 * Glow.SIZE)
        GLES20.glEnableVertexAttribArray(2)
        for ((input, size, from) in listOf(Triple(0, 3, 0), Triple(1, 2, 3), Triple(2, 3, 5))) {
            glowCorners.position(from)
            GLES20.glVertexAttribPointer(input, size, GLES20.GL_FLOAT, false, Glow.SIZE * 4, glowCorners)
        }
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, glow.pieces * 6, GLES20.GL_UNSIGNED_SHORT, glowOrder)
        GLES20.glDisableVertexAttribArray(2)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(program)
    }

    companion object {
        private const val POINT = 12
        private const val LATE = 11_000_000L
        /** How far away it is looked at from, and how much of the world fits into the height of the view. */
        const val EYE = 310f
        private const val TALL = 150f
    }
}
