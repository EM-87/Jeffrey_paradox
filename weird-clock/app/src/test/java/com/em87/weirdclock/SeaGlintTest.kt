package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The sun in the sea — see [SeaGlint] — by itself first: where on the world
 * it is, how much of the light, and of what colour. Then on the glass, where
 * there must be none on the land, by night, or in the day's photograph.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SeaGlintTest {

    private val context: android.content.Context get() = ApplicationProvider.getApplicationContext()

    private val size = 512
    private val half = size / 2.0
    private val disc = DiscProjection.of(Hemisphere.View.NORTH, size)

    /** A world that is all sea, with the sun [apart] degrees from behind the eye, off to the right. */
    private fun ocean(apart: Double): IntArray {
        val a = Math.toRadians(apart)
        return SeaGlint.paint(size, doubleArrayOf(Math.sin(a), 0.0, Math.cos(a)))
    }

    private fun strength(pixel: Int) = pixel ushr 24

    /** Half way between the sun and the eye, which is how a mirror has to lean, and evenly round it. */
    @Test
    fun `the patch is half way to the sun`() {
        for (apart in listOf(0.0, 30.0, 66.6, 90.0)) {
            val pixels = ocean(apart)
            var most = 0
            var x = 0.0
            var y = 0.0
            var n = 0
            for (i in pixels.indices) most = maxOf(most, strength(pixels[i]))
            for (i in pixels.indices) if (strength(pixels[i]) >= most - 1) {
                x += (i % size + 0.5 - half) / half
                y += (i / size + 0.5 - half) / half
                n++
            }
            println("MEASURE the sun $apart degrees from the eye is brightest in the sea at %.3f, %.3f, %d of 255".format(x / n, y / n, most))
            assertEquals("across at $apart", Math.sin(Math.toRadians(apart / 2.0)), x / n, if (apart < 80) 0.02 else 0.05)
            assertEquals("down at $apart", 0.0, y / n, 0.003)
            // The same above as below.
            for (py in 0 until 256 step 5) for (px in 0 until size step 5) assertEquals(pixels[py * size + px], pixels[(size - 1 - py) * size + px])
        }
    }

    /** Fresnel's law: a fiftieth straight on, all of it skimming, and what the books have between. */
    @Test
    fun `water turns a fiftieth of the light straight on and all of it at a graze`() {
        assertEquals((0.34 / 2.34) * (0.34 / 2.34), SeaGlint.mirrored(1.0), 1e-9)
        assertEquals(1.0, SeaGlint.mirrored(0.0), 1e-9)
        // At sixty degrees six parts in a hundred, at eighty a third and more.
        assertEquals(0.060, SeaGlint.mirrored(Math.cos(Math.toRadians(60.0))), 0.002)
        assertEquals(0.35, SeaGlint.mirrored(Math.cos(Math.toRadians(80.0))), 0.01)
        for (degrees in 1..90) assertTrue(SeaGlint.mirrored(Math.cos(Math.toRadians(degrees.toDouble()))) >= SeaGlint.mirrored(Math.cos(Math.toRadians(degrees - 1.0))) - 1e-9)
    }

    /**
     * Every bit of the sea leans some way: added up over all the ways there
     * are, what is painted comes to one sea, after the air, the mirror and
     * the eye have been taken back out of it. With the sun right behind the
     * eye, where a point of the world as far out as the sine of an angle is
     * sea that would have to lean by that angle.
     */
    @Test
    fun `the light painted is the light of one sea`() {
        val pixels = ocean(0.0)
        val sums = DoubleArray(3)
        for (i in pixels.indices) {
            val rho = disc.rho[i].toDouble()
            if (rho > 0.7 || strength(pixels[i]) == 0) continue
            val up = Math.sqrt(1.0 - rho * rho)
            val degrees = Math.toDegrees(Math.asin(up))
            for (c in 0..2) {
                val drawn = strength(pixels[i]) / 255.0 * ((pixels[i] shr (16 - 8 * c)) and 0xFF) / 255.0
                val left = Math.exp(-GlobeLight.TAKEN[c] * GlobeLight.masses(degrees))
                // As the picture has it, against white ground there: back to light, and to what the sea sent up.
                val light = Math.pow(drawn, 2.2) * GlobeLight.white(degrees)[c] / (left * left)
                val leaning = light * 4.0 * up * Math.pow(up, 4.0) / SeaGlint.mirrored(1.0) / Math.PI
                // A pixel of the disc is this much of all the ways a slope can be.
                sums[c] += leaning / (half * half) / Math.pow(up, 4.0)
            }
        }
        println("MEASURE the sea added up over all the ways it leans, by its red, its green and its blue: " + sums.joinToString { "%.3f".format(it) })
        for (sum in sums) assertEquals(1.0, sum, 0.04)
    }

    /** A dull silver in the middle of the world, brighter towards the edge, and gold where the sun is setting. */
    @Test
    fun `the patch is silver in the middle and gold near the evening`() {
        fun heart(apart: Double): Int = ocean(apart).let { pixels -> pixels[pixels.indices.maxByOrNull { i -> strength(pixels[i]) }!!] }
        fun redder(c: Int) = Color.red(c).toDouble() / Color.blue(c)
        val high = heart(20.0)
        val low = heart(110.0)
        println("MEASURE the heart of the patch: ${strength(high)} of 255 and %.2f redder than blue with the sun 20 degrees off, ${strength(low)} and %.2f with it 110".format(redder(high), redder(low)))
        // What it comes to on paper, under every wind from none to thirty metres a second as often as it blows: with the mean wind everywhere it is 97.
        assertEquals("the heart of the patch in the middle of the world", 111.0, strength(heart(0.0)).toDouble(), 3.0)
        assertTrue("not silver", redder(high) in 1.0..1.15)
        assertTrue("no brighter near the edge", strength(low) > strength(high) * 3 / 2)
        assertTrue("no warmer near the edge", redder(low) > redder(high) + 0.05)
        // Low over the edge of the night it is orange.
        val pixels = ocean(150.0)
        val dusk = pixels.indices.filter { i ->
            val x = (i % size + 0.5 - half) / half
            strength(pixels[i]) > 40 && Math.sqrt(1.0 - disc.rho[i] * disc.rho[i]) * Math.cos(Math.toRadians(150.0)) + x * 0.5 in 0.03..0.07
        }
        assertTrue("no sea with the sun going down over it", dusk.size > 50)
        assertTrue("the sea is not orange at dusk", dusk.map { redder(pixels[it]) }.average() > 2.0)
        // And none of it where the sun is down.
        for (i in pixels.indices) {
            val x = (i % size + 0.5 - half) / half
            if (disc.onWorld(i) && Math.sqrt(1.0 - disc.rho[i] * disc.rho[i]) * Math.cos(Math.toRadians(150.0)) + x * 0.5 < 0.0) assertEquals("the sun in the sea by night", 0, pixels[i])
        }
    }

    /** It dies away: no edge to the patch anywhere, and nothing with the sun right behind the world. */
    @Test
    fun `there is no edge to the patch`() {
        for (apart in listOf(0.0, 45.0, 80.0)) {
            val pixels = ocean(apart)
            var steepest = 0
            for (i in pixels.indices) if (i % size < size - 1 && disc.rho[i] < 0.85 && disc.rho[i + 1] < 0.85) {
                steepest = maxOf(steepest, Math.abs(strength(pixels[i]) - strength(pixels[i + 1])))
            }
            assertTrue("a step of $steepest in the patch with the sun $apart off", steepest <= 4)
        }
        // With the sun right behind the world, where no way of leaning would do, there is none.
        assertTrue(SeaGlint.paint(size, doubleArrayOf(0.0, 0.0, -1.0)).all { it == 0 })
    }

    private fun map(month: Int): Bitmap =
        BitmapFactory.decodeResource(context.resources, context.resources.getIdentifier("earth_day_%02d".format(month), "drawable", context.packageName), BitmapFactory.Options().apply { inScaled = false })

    /** How much of a stretch of a month's map is water. */
    private fun wet(map: Bitmap, south: Int, north: Int, west: Int, east: Int): Double {
        var n = 0
        var wet = 0
        for (y in (90 - north) * map.height / 180 until (90 - south) * map.height / 180) for (x in (west + 180) * map.width / 360 until (east + 180) * map.width / 360) {
            n++
            if (SeaGlint.water(map.getPixel(x, y))) wet++
        }
        return wet / n.toDouble()
    }

    /** In every month's map: the open sea is water, and so are the shallows and the great lakes; and no forest and no desert is. */
    @Test
    fun `water is told from land in every month's map`() {
        for (month in 1..12) {
            val map = map(month)
            assertEquals("the Pacific in month $month", 1.0, wet(map, -20, 10, -140, -110), 0.01)
            assertTrue("the Baltic in month $month", wet(map, 56, 60, 18, 21) > 0.6 || month in 1..3)
            assertTrue("the East China Sea in month $month", wet(map, 28, 33, 122, 126) > 0.75)
            assertEquals("the Amazon in month $month", 0.0, wet(map, -10, 0, -70, -55), 0.01)
            assertEquals("the Congo in month $month", 0.0, wet(map, -4, 4, 16, 28), 0.01)
            assertEquals("the Sahara in month $month", 0.0, wet(map, 18, 28, 0, 25), 0.001)
        }
        // And right up to the shore: across the coast of Senegal one point is sea and the next is sand.
        val november = map(11)
        val y = (90 - 14) * november.height / 180
        val coast = ((-22 + 180) * november.width / 360 until (-12 + 180) * november.width / 360).map { SeaGlint.water(november.getPixel(it, y)) }
        assertTrue(coast.first() && !coast.last())
        assertEquals("the shore is not one line: $coast", 1, coast.zipWithNext().count { it.first != it.second })
    }

    // ------------------------------------------------------------ the glass

    private fun globe(hour: Int, which: Hemisphere.View, dress: HemisphereView.() -> Unit = {}): HemisphereView = HemisphereView(context).apply {
        view = which
        atMs = DailyImageStore.msOf("2026-11-22")!! + hour * 3_600_000L
        hourRing = false
        showSun = false
        showMoon = false
        moonlight = false
        located = false
        dress()
        measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        layout(0, 0, 720, 720)
    }

    private fun draw(v: View): IntArray {
        val b = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        return IntArray(720 * 720).also { b.getPixels(it, 0, 720, 0, 0, 720, 720) }
    }

    private fun grey(c: Int) = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3.0

    /** Where on the glass the point of the ball half way to the sun is. */
    private fun heart(which: Hemisphere.View, ms: Long): Pair<Int, Int> {
        val sun = Hemisphere.project(which, Hemisphere.subsolar(ms)[0], 0.0, 0.0, 0.0)
        val long = Math.sqrt(2.0 + 2.0 * sun[2])
        val r = 720 * Hemisphere.worldRadius(Hemisphere.ZOOM_MIN, ringed = false, moonOutside = false)
        return (360 + sun[0] / long * r).toInt() to (360 + sun[1] / long * r).toInt()
    }

    /**
     * On the ball at fourteen hours, with the sun over the middle, the heart
     * of the patch is off Ecuador, over the Pacific: bright there, and the
     * land beside it as it was. Seven hours on the same place on the glass is
     * Borneo's, or the sea's by it, as the map has it. And from under the
     * world, where it is in the Southern Ocean and at the end of the
     * afternoon over the last of South America.
     */
    @Test
    fun `the sun is in the sea on the glass and not on the land`() {
        // Of a world with no mountains, whose slopes have more of the sun than the flat of the land has, and by day.
        HemisphereView.level = true
        try {
            seaAndLand()
        } finally {
            HemisphereView.level = false
        }
    }

    private fun seaAndLand() {
        for ((which, hours) in listOf(Hemisphere.View.GLOBE to listOf(14, 17, 19, 23, 3, 9), Hemisphere.View.SOUTH to listOf(3, 9, 16, 17))) {
            var seas = 0
            var lands = 0
            for (hour in hours) {
                val world = globe(hour, which)
                val (hx, hy) = heart(which, world.atMs!!)
                val shining = draw(world)
                val flat = draw(globe(hour, which) { lit = false })
                for (py in hy - 60..hy + 60 step 3) for (px in hx - 60..hx + 60 step 3) {
                    val was = flat[py * 720 + px]
                    // Well inside one or the other.
                    val near = listOf(-6, 0, 6).flatMap { dy -> listOf(-6, 0, 6).map { dx -> flat[(py + dy) * 720 + px + dx] } }
                    val gained = grey(shining[py * 720 + px]) - grey(was)
                    if (near.all { SeaGlint.water(it) }) {
                        if (Math.hypot(px - hx.toDouble(), py - hy.toDouble()) < 25) {
                            assertTrue("no sun in the sea at $px, $py of the ${which.key} view at $hour: $gained", gained > 45)
                            seas++
                        }
                    } else if (near.none { SeaGlint.water(it) } && Math.hypot(px - 360.0, py - 360.0) < 205.0) {
                        // Short of the edge of the world, where there is air over the land.
                        assertTrue("the sun is on the land at $px, $py of the ${which.key} view at $hour: $gained", gained <= 1.0)
                        lands++
                    }
                }
            }
            println("MEASURE the sun in the sea on the ${which.key} view: asked at $seas places of sea and $lands of land")
            assertTrue("only $seas and $lands", seas > 50 && lands > 50)
        }
    }

    /** The day's photograph has the sun in its own sea, and is given no other; half gone, there is half of the map's. */
    @Test
    fun `there is none in the photograph, and it comes back as that goes`() {
        val dark = SatellitePhoto.Picture(1024, 512, IntArray(1024 * 512) { 0xFF08102C.toInt() })
        val which = Hemisphere.View.SOUTH
        val noon = DailyImageStore.msOf("2026-11-22")!! + 9 * 3_600_000L
        val (hx, hy) = heart(which, noon)
        fun at(v: HemisphereView) = grey(draw(v)[hy * 720 + hx])
        val none = at(globe(9, which) { lit = false; photo = dark })
        val worn = at(globe(9, which) { photo = dark })
        val map = at(globe(9, which))
        val half = at(globe(6, which) { photo = dark; windForTest(3 * 3_600_000L) })
        println("MEASURE the heart of the patch: $map on the map, $worn under a photograph, $half with it half gone")
        assertTrue("there is no sea there: $map", map > 90)
        assertTrue("the sun was put in the photograph's sea: $worn", worn <= none)
        assertEquals("half gone", (map + worn) / 2.0, half, 4.0)
        // One that comes to a world that was wearing the map: the sun that was in the map's sea goes, and no land is looked for in the photograph.
        val late = globe(9, which)
        draw(late)
        val looked = late.paintedForTest()[4]
        late.photo = dark
        assertEquals("the map's sun was left in the photograph's sea", worn, at(late), 0.0)
        assertEquals("land was looked for in a photograph", looked, late.paintedForTest()[4])
        late.photo = null
        assertEquals("the map came back without its sun", map, at(late), 0.0)
        // One that is not the map's size is not laid, and the sea is the map's.
        assertEquals(map, at(globe(9, which) { photo = SatellitePhoto.Picture(720, 360, IntArray(720 * 360) { 0xFFFFFFFF.toInt() }) }), 0.0)
    }

    /** With the world on its way round a pole the sun stands still on the glass and the land goes by under it: the patch is cut to the sea there is there now. */
    @Test
    fun `the patch is cut to the sea that has come round to it`() {
        val kept = globe(3, Hemisphere.View.SOUTH)
        val first = draw(kept)
        for (hour in listOf(6, 11, 20)) {
            kept.atMs = DailyImageStore.msOf("2026-11-22")!! + hour * 3_600_000L
            val now = draw(kept)
            assertNotEquals("nothing moved", first.toList(), now.toList())
            val made = draw(globe(hour, Hemisphere.View.SOUTH))
            val (hx, hy) = heart(Hemisphere.View.SOUTH, kept.atMs!!)
            var worst = 0.0
            for (py in hy - 90..hy + 90) for (px in hx - 90..hx + 90) worst = maxOf(worst, Math.abs(grey(now[py * 720 + px]) - grey(made[py * 720 + px])))
            assertEquals("at $hour the globe that was kept is not the one made then", 0.0, worst, 2.0)
        }
        assertEquals("the world was painted again for its turning", 1, kept.bakesForTest())
        assertFalse(kept.photo != null)
    }
}
