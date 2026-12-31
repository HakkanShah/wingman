package com.hakkanshah.wingman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.ImageReader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hakkanshah.wingman.ui.brand.Glow
import com.hakkanshah.wingman.ui.brand.Mind
import com.hakkanshah.wingman.ui.brand.Painter
import com.hakkanshah.wingman.ui.brand.Pose
import com.hakkanshah.wingman.ui.brand.Spot
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Draws the puppy and the way to it with the phone's own graphics, as Home does. */
@RunWith(AndroidJUnit4::class)
class PuppyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val wide = 480
    private val high = 440

    private fun film(name: String, dark: Boolean, moments: List<Pair<Float, (Mind) -> Unit>>) {
        val reader = ImageReader.newInstance(wide, high, PixelFormat.RGBA_8888, 3)
        val made = CountDownLatch(1); var works = false
        val painter = Painter(context, reader.surface, wide, high, glows = true) { works = it; made.countDown() }
        assertTrue(made.await(60, TimeUnit.SECONDS)); assertTrue("the graphics driver takes the shaders", works)
        val mind = Mind(random = Random(2)); val glow = Glow(Painter.EYE)
        val sheet = Bitmap.createBitmap(wide * 4, high * ((moments.size + 3) / 4), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(if (dark) Color.rgb(70, 22, 13) else Color.rgb(245, 224, 219)) }
        moments.forEachIndexed { i, (seconds, act) ->
            act(mind); repeat((seconds * 60).toInt()) { mind.step(1 / 60f) }
            mind.puppy.shine(glow, dark)
            painter.draw(Pose(mind, if (dark) 1f else 0f, spot = Spot(wide / 2f, high / 2f, high * 230f / 330f, wide.toFloat(), high.toFloat()), glow = glow, cover = if (dark) 0f else 1f))
            val until = System.nanoTime() + 20_000_000_000
            while (painter.busy && System.nanoTime() < until) Thread.sleep(5)
            val image = reader.acquireLatestImage(); assertNotNull("a picture at $i", image)
            val plane = image.planes[0]
            val shot = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, high, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }
            image.close()
            val pixels = IntArray(wide * high); shot.getPixels(pixels, 0, wide, 0, 0, wide, high)
            assertTrue("something to see at $i", pixels.count { Color.alpha(it) == 255 } > wide * high / 20)
            assertTrue("nothing cut off at $i", (0 until wide).none { Color.alpha(pixels[it]) == 255 })
            canvas.drawBitmap(shot, (i % 4 * wide).toFloat(), (i / 4 * high).toFloat(), null)
        }
        painter.close(); reader.close()
        File(context.getExternalFilesDir("screens"), "$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private val nothing: (Mind) -> Unit = {}
    private val change = listOf<Pair<Float, (Mind) -> Unit>>(1f to nothing, .3f to { it.change(true) }, .3f to nothing, .2f to nothing, .2f to nothing, .2f to nothing, .16f to nothing, .16f to nothing)

    @Test fun changesInTheDark() = film("puppy-change-dark", true, change)
    @Test fun changesInTheLight() = film("puppy-change-light", false, change)
    @Test fun playsInTheDark() = film("puppy-plays-dark", true, listOf(
        4f to { it.change(true) }, .3f to { it.flick() }, .9f to nothing, .45f to { it.tap(true, 0f, .8f) }, 2f to nothing,
        .6f to { m -> m.grab(); repeat(6) { i -> repeat(10) { m.drag(if (i % 2 == 0) .02f else -.02f, .016f); m.step(1 / 60f) } } }, .5f to { it.release(); it.watch(1f, -1f) }, 26f to nothing))
    @Test fun playsInTheLightAndGoesBack() = film("puppy-plays-light", false, listOf(
        4f to { it.change(true) }, 1f to { m -> repeat(6) { m.tap(true, .5f); repeat(9) { m.step(1 / 60f) } } }, 5f to nothing, .8f to { it.hold() },
        2f to { it.letGo(); it.awake = false }, 4f to { it.awake = true }, .5f to { it.change(true) }, .2f to nothing, .2f to nothing, .25f to nothing, .25f to nothing, 1.5f to nothing))
}
