package com.em87.weirdclock

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.em87.weirdclock.DeepGlobe.World
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The worlds of deep time as globes, and the maps that are on them — see [DeepGlobe]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeepGlobeTest {

    private val sheet by lazy { DeepGlobe.sheet(ApplicationProvider.getApplicationContext<Context>().resources) }

    private fun red(c: Int) = (c shr 16) and 0xFF
    private fun green(c: Int) = (c shr 8) and 0xFF
    private fun blue(c: Int) = c and 0xFF
    private fun light(c: Int) = red(c) + green(c) + blue(c)

    /** What the map of [world] has at so many degrees north and east. */
    private fun on(world: World, lat: Double, lon: Double): Int {
        val u = ((lon + 180) / 360 * DeepGlobe.WIDE).toInt().coerceIn(0, DeepGlobe.WIDE - 1)
        val v = ((90 - lat) / 180 * DeepGlobe.HIGH).toInt().coerceIn(0, DeepGlobe.HIGH - 1)
        return sheet[(world.ordinal * DeepGlobe.HIGH + v) * DeepGlobe.WIDE + u]
    }

    private fun isSea(c: Int) = blue(c) > red(c) + 25

    /** Each world is on the row it is asked for by: what everybody knows is there, is there. */
    @Test
    fun `the maps are the right way up and in their places`() {
        assertTrue("no Atlantic", isSea(on(World.TODAY, 0.0, -28.0)))
        assertTrue("no Sahara", on(World.TODAY, 23.0, 12.0).let { red(it) > 170 && red(it) > blue(it) + 40 })
        assertTrue("the Antarctic is not white", light(on(World.TODAY, -82.0, 60.0)) > 600)
        assertTrue("no ice over Hudson Bay fifty thousand years ago", light(on(World.ICE_AGE, 62.0, -88.0)) > 560)
        assertTrue("today there is", light(on(World.TODAY, 58.0, -85.0)) < 420)
        // The Atlantic was narrower and India by itself in the sea, south of the line.
        assertTrue("no India", !isSea(on(World.DINOSAURS, -24.0, 69.0)))
        assertTrue("India is where it is now", isSea(on(World.DINOSAURS, 14.0, 78.0)))
        assertTrue("nothing round the south pole before there were animals on it", !isSea(on(World.ANIMALS, -75.0, 60.0)))
        assertTrue("land in the north then", isSea(on(World.ANIMALS, 60.0, 0.0)))
        assertTrue("Mars is not red", on(World.MARS, 10.0, -100.0).let { red(it) > blue(it) + 40 })
        assertTrue("no frost on Mars", light(on(World.MARS, 87.0, 0.0)) > 450)
        assertTrue("the Moon has no seas", light(on(World.MOON, 35.0, -15.0)) < light(on(World.MOON, -45.0, -10.0)) - 90)
        assertTrue("the seas have not dried", !isSea(on(World.DRY, 0.0, 60.0)) && isSea(on(World.FUTURE, 0.0, 60.0)))
    }

    /** The rock of the dinosaurs falls by the sea, at the edge of the land it fell on. */
    @Test
    fun `the crater is on the coast of the Yucatan of then`() {
        val near = ArrayList<Boolean>()
        for (dLat in -8..8 step 2) for (dLon in -8..8 step 2) near += isSea(on(World.DINOSAURS, 24.9 + dLat, -62.1 + dLon))
        assertTrue("nothing but sea about it", near.any { !it })
        assertTrue("nothing but land about it", near.count { it } > near.size / 3)
    }

    /** From over where it is told to, a place is where it was to be; and north of it is up and east to the right. */
    @Test
    fun `a globe is turned for a place to be where it is wanted`() {
        for (lat in listOf(-42.4, 0.0, 24.9, 37.2)) for (lon in listOf(-111.0, 38.9, 162.7)) {
            for ((right, down) in listOf(0.0 to 0.0, 0.3 to -0.2, -0.45 to 0.35, 0.1 to 0.55)) {
                val over = DeepGlobe.facing(lat, lon, right, down)
                val (x, y, z) = DeepGlobe.spotOf(lat, lon, over[0], over[1])
                assertEquals("across, $lat $lon", right, x.toDouble(), 2e-3)
                assertEquals("down, $lat $lon", down, y.toDouble(), 2e-3)
                assertTrue("on the far side of it", z > 0f)
            }
        }
        val north = DeepGlobe.spotOf(30.0, 10.0, 20.0, 10.0)
        assertTrue("north is down", north[1] < 0f && abs(north[0]) < 1e-4f)
        assertTrue("east is to the left", DeepGlobe.spotOf(0.0, 20.0, 0.0, 10.0)[0] > 0f)
    }

    /** What is painted is what is on the map at the place each pixel is of. */
    @Test
    fun `a globe has its own map on it`() {
        val ball = DeepGlobe.Ball(64)
        val seen = ball.paintForTest(DeepGlobe.Look(World.TODAY, lat = 10f, lon = -20f, flat = true), sheet)
        var alike = 0
        var asked = 0
        for (lat in -40..60 step 10) for (lon in -70..30 step 10) {
            val (x, y, z) = DeepGlobe.spotOf(lat.toDouble(), lon.toDouble(), 10.0, -20.0)
            if (z < 0.35f) continue
            val c = seen[((y + 1) * 32).toInt().coerceIn(0, 63) * 64 + ((x + 1) * 32).toInt().coerceIn(0, 63)]
            asked++
            if (isSea(c) == isSea(on(World.TODAY, lat.toDouble(), lon.toDouble()))) alike++
        }
        assertTrue("$alike of $asked places are what they are on the map", alike > asked * 0.88)
    }

    /** Lit from where the Sun is, dark on the side that is not, and nothing at all outside of it. */
    @Test
    fun `it is day on the side of the Sun`() {
        val seen = DeepGlobe.Ball(64).paintForTest(DeepGlobe.Look(World.URANUS, sunX = -0.86f, sunZ = 0.51f), sheet)
        fun at(x: Int, y: Int) = seen[y * 64 + x]
        assertTrue("no day", light(at(16, 32)) > 420)
        assertTrue("no night: ${light(at(60, 32))}", light(at(60, 32)) < 70)
        assertEquals("it has corners", 0, at(1, 1) ushr 24)
        assertEquals("it can be seen through", 255, at(32, 32) ushr 24)
        // And what shines by itself is as light on one side as on the other.
        val star = DeepGlobe.Ball(64).paintForTest(DeepGlobe.Look(World.URANUS), sheet)
        assertEquals(light(star[32 * 64 + 6]).toDouble(), light(star[32 * 64 + 57]).toDouble(), 12.0)
    }

    /** One world turns into another by degrees, and is seen through a haze by as much as there is of it. */
    @Test
    fun `the seas go as far as they have gone`() {
        val sea = DeepGlobe.Look(World.FUTURE, World.DRY, 0f, 0f, 60f, flat = true)
        fun middle(look: DeepGlobe.Look) = DeepGlobe.Ball(32).paintForTest(look, sheet)[16 * 32 + 16]
        val from = middle(sea)
        val to = middle(sea.copy(share = 1f))
        val half = middle(sea.copy(share = 0.5f))
        assertEquals((red(from) + red(to)) / 2.0, red(half).toDouble(), 2.0)
        assertEquals((blue(from) + blue(to)) / 2.0, blue(half).toDouble(), 2.0)
        val hazy = middle(sea.copy(tint = 0xFFFF0000.toInt(), tinted = 1f))
        assertEquals(0xFF0000, hazy and 0xFFFFFF)
    }

    /** It is asked for at every frame, and painted only when it is to look different. */
    @Test
    fun `a globe that has not turned is not painted again`() {
        val ball = DeepGlobe.Ball(16)
        val look = DeepGlobe.Look(World.MARS, lon = 10f, sunZ = 1f)
        val first = ball.look(look, sheet)
        val was = first.getPixel(8, 8)
        first.setPixel(8, 8, 0xFF123456.toInt())
        assertSame(first, ball.look(look.copy(), sheet))
        assertEquals("painted again for nothing", 0xFF123456.toInt(), first.getPixel(8, 8))
        ball.look(look.copy(lon = 10.5f), sheet)
        assertTrue("not painted again when it had turned", first.getPixel(8, 8) != 0xFF123456.toInt())
        ball.look(look, sheet)
        assertEquals(was, first.getPixel(8, 8))
        assertNotSame("one glass for two of them", first, DeepGlobe.Ball(16).look(look, sheet))
    }

    /** The first animals are in the water, by the shore. */
    @Test
    fun `what swims is not on land`() {
        val where = DeepGlobe.shallows(World.ANIMALS, sheet, 90)
        assertEquals("not enough shore", 180, where.size)
        for (n in 0 until 90) {
            val c = on(World.ANIMALS, where[n * 2].toDouble(), where[n * 2 + 1].toDouble())
            assertTrue("one of them at ${where[n * 2]}, ${where[n * 2 + 1]} is on ${Integer.toHexString(c)}", isSea(c))
        }
    }
}
