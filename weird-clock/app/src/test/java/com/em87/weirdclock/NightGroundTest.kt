package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The night map taken apart into its ground and its lights — see
 * [NightGround] — so that cloud by night can put out the cities and leave
 * the land under them as it is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NightGroundTest {

    private val map: Triple<Int, Int, IntArray> by lazy {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val night = BitmapFactory.decodeResource(context.resources, R.drawable.earth_night, BitmapFactory.Options().apply { inScaled = false })
        val pixels = IntArray(night.width * night.height)
        night.getPixels(pixels, 0, night.width, 0, 0, night.width, night.height)
        Triple(night.width, night.height, pixels)
    }

    private fun at(w: Int, h: Int, latitude: Double, longitude: Double): Int =
        (((90.0 - latitude) / 180.0 * h).toInt().coerceIn(0, h - 1)) * w + Math.floorMod(((longitude + 180.0) / 360.0 * w).toInt(), w)

    private fun channels(argb: Int) = intArrayOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    /**
     * The two add up to the map, every channel of every pixel; the bare
     * ground — the sea, the Sahara, Greenland's ice — is all ground and
     * no light; and a city is nearly all light, with the ground under it
     * what the country round it is.
     */
    @Test
    fun `the ground and the lights add up to the map`() {
        val (w, h, pixels) = map
        val (ground, lights) = NightGround.split(pixels, w, h)
        var apart = 0
        var bare = 0
        for (i in pixels.indices) {
            val p = channels(pixels[i])
            val g = channels(ground[i])
            val l = channels(lights[i])
            if ((0..2).any { g[it] + l[it] != p[it] || g[it] < 0 || l[it] < 0 }) apart++
            if ((ground[i] ushr 24) != 0xFF || (lights[i] ushr 24) != 0xFF) apart++
            if (NightGround.bare(pixels[i])) {
                bare++
                if (lights[i] and 0xFFFFFF != 0) apart++
            }
        }
        assertEquals("pixels whose ground and lights do not add up to the map", 0, apart)
        for ((name, place) in listOf("the Atlantic" to (20.0 to -40.0), "the Sahara" to (23.0 to 10.0), "Greenland" to (72.0 to -40.0))) {
            val i = at(w, h, place.first, place.second)
            assertTrue("$name is not bare ground: ${channels(pixels[i]).joinToString()}", NightGround.bare(pixels[i]))
        }
        // Cities, and the bare country round each, a degree and a half to
        // two out: Paris in its dark fields, and two in the desert, whose
        // ground is lighter.
        for ((name, place) in listOf("Paris" to (48.85 to 2.35), "Riyadh" to (24.71 to 46.68), "Las Vegas" to (36.17 to -115.14))) {
            val city = at(w, h, place.first, place.second)
            val light = channels(lights[city])
            val under = channels(ground[city])
            val round = ArrayList<IntArray>()
            for (dy in -6..6) for (dx in -6..6) {
                if (dx * dx + dy * dy < 16) continue
                val j = city + dy * w + dx
                if (NightGround.bare(pixels[j])) round += channels(pixels[j])
            }
            val country = IntArray(3) { c -> round.map { it[c] }.sorted()[round.size / 2] }
            println("MEASURE $name on the night map: ${channels(pixels[city]).joinToString()} = ground ${under.joinToString()} + light ${light.joinToString()}; the bare country round it ${country.joinToString()}, ${round.size} pixels")
            assertTrue("$name's light is not light: ${light.joinToString()}", light.all { it > 150 })
            for (c in 0..2) assertTrue("the ground under $name is not the country's: ${under.joinToString()} against ${country.joinToString()}", Math.abs(under[c] - country[c]) <= 12)
            if (name != "Paris") assertTrue("the desert under $name is black: ${under.joinToString()}", under[2] > 40)
        }
        println("MEASURE the night map, $w by $h: ${pixels.size - bare} pixels with light in them")
        assertTrue("most of the map has light in it", pixels.size - bare < pixels.size / 10)
    }

    /**
     * The globe by night with no cloud is the night map as it was: the
     * ground and the lights drawn apart and added, under the same scrim,
     * against the map drawn whole under it — to within a grey or two of
     * rounding, the night side of the glass; and taken apart once for
     * every globe there is.
     */
    @Test
    fun `the night with no cloud is the map as it was`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val (w, h, pixels) = map
        val whole = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        val (ground, lights) = NightGround.split(pixels, w, h)
        val g = Bitmap.createBitmap(ground, w, h, Bitmap.Config.ARGB_8888)
        val l = Bitmap.createBitmap(lights, w, h, Bitmap.Config.ARGB_8888)
        // As the night layer draws it: the map, the scrim over it, and
        // the map's lights added as much as the scrim leaves.
        fun scrimmed(base: Bitmap, add: Bitmap?): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            canvas.drawBitmap(base, 0f, 0f, null)
            canvas.drawColor(((0xFF - HemisphereView.SCRIM_LEAVES) shl 24))
            if (add != null) canvas.drawBitmap(add, 0f, 0f, android.graphics.Paint().apply {
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
                alpha = HemisphereView.SCRIM_LEAVES
            })
            return out
        }
        val was = scrimmed(whole, null)
        val now = scrimmed(g, l)
        var worst = 0
        var off = 0
        for (y in 0 until h) for (x in 0 until w) {
            val a = channels(was.getPixel(x, y))
            val b = channels(now.getPixel(x, y))
            val d = (0..2).maxOf { Math.abs(a[it] - b[it]) }
            worst = maxOf(worst, d)
            if (d > 1) off++
        }
        File("build/screenshots").mkdirs()
        File("build/screenshots/night-ground.png").outputStream().use { g.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File("build/screenshots/night-lights.png").outputStream().use { l.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("MEASURE the night map drawn whole and drawn apart under the scrim: $worst greys apart at worst, $off pixels more than one")
        assertTrue("the night map drawn apart is not the map: $worst", worst <= 2)
        // Taken apart once, for as many globes as there are.
        val before = HemisphereView.nightSplits
        repeat(3) {
            HemisphereView(context).apply {
                view = Hemisphere.View.GLOBE
                measure(android.view.View.MeasureSpec.makeMeasureSpec(300, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(300, android.view.View.MeasureSpec.EXACTLY))
                layout(0, 0, 300, 300)
                draw(android.graphics.Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)))
            }
        }
        assertTrue("the night map taken apart more than once: ${HemisphereView.nightSplits - before} times", HemisphereView.nightSplits - before <= 1)
    }

    /**
     * A blur of half a million pixels, which a world on a screen does not
     * wait for: it is done where the weather is looked up, and the lights
     * are drawn on the ground they came with until it has been.
     */
    @Test
    fun `a world on a screen has it taken apart somewhere else`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        org.robolectric.util.ReflectionHelpers.setStaticField(HemisphereView::class.java, "nightPartsHeld", null)
        val before = HemisphereView.nightSplits
        val queue = ArrayDeque<Runnable>()
        val world = HemisphereView(context).apply {
            view = Hemisphere.View.GLOBE
            lookUp = java.util.concurrent.Executor { queue.addLast(it) }
            measure(android.view.View.MeasureSpec.makeMeasureSpec(300, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(300, android.view.View.MeasureSpec.EXACTLY))
            layout(0, 0, 300, 300)
        }
        fun frame() = world.draw(android.graphics.Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)))
        frame()
        assertEquals("taken apart by the thread that draws", before, HemisphereView.nightSplits)
        while (queue.isNotEmpty()) {
            queue.removeFirst().run()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        assertEquals("never taken apart", before + 1, HemisphereView.nightSplits)
        frame()
        assertTrue("taken apart again", queue.isEmpty() && HemisphereView.nightSplits == before + 1)
    }
}
