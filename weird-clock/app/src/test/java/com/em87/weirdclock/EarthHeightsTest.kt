package com.em87.weirdclock

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How high the ground stands: that the map of it is the right way up, on the maps' own lines, and as high as the ground is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EarthHeightsTest {

    private val map = EarthHeights.read(ApplicationProvider.getApplicationContext<Context>().resources)

    private fun at(lat: Double, lon: Double): Float = EarthHeights.over(map, (lon + 180.0) / 360.0, (90.0 - lat) / 180.0)

    /** The highest within a degree of a place. */
    private fun about(lat: Double, lon: Double): Float {
        var most = 0f
        for (a in -4..4) for (b in -4..4) most = maxOf(most, at(lat + a / 4.0, lon + b / 4.0))
        return most
    }

    @Test
    fun `the high places are where they are, and as high as a mean of ten miles of them is`() {
        for ((name, place) in mapOf(
            "the Everest" to Triple(27.99, 86.93, 5000f..6400f), "the Aconcagua" to Triple(-32.65, -70.01, 3300f..5500f),
            "the Mont Blanc" to Triple(45.83, 6.86, 1900f..3500f), "the Mulhacén" to Triple(37.05, -3.31, 1200f..2900f),
            "the Kilimanjaro" to Triple(-3.07, 37.35, 2200f..4800f), "the south pole" to Triple(-89.5, 0.0, 2500f..3000f),
            "the ice of Greenland" to Triple(72.5, -38.5, 2900f..3400f), "Madrid" to Triple(40.4, -3.7, 600f..1900f)
        )) assertTrue("$name: ${about(place.first, place.second)}", about(place.first, place.second) in place.third)
    }

    @Test
    fun `the sea is level and the low lands are low`() {
        for ((lat, lon) in listOf(0.0 to -30.0, 35.5 to -20.0, -40.0 to 80.0, 88.0 to 10.0, 45.0 to -40.0)) assertEquals("$lat, $lon", 0f, at(lat, lon), 0.5f)
        assertTrue("the Amazon ${at(-3.0, -60.0)}", at(-3.0, -60.0) in 1f..150f)
        assertTrue("Holland ${at(52.3, 5.0)}", at(52.3, 5.0) < 30f)
    }

    @Test
    fun `it is on the same lines as the map of the day`() {
        // Where the one says land the other has no water on it: they are two pictures of the same coasts.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val options = android.graphics.BitmapFactory.Options().apply { inScaled = false }
        val day = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.earth_fine_08, options)
        fun apart(byX: Int, byY: Int): Double {
            var other = 0
            var all = 0
            for (y in 200 until 824 step 3) for (x in 20 until 2028 step 3) {
                val high = (map[(y + byY) * EarthHeights.WIDTH + x + byX].toInt() and 0xFF) > 0
                if (high == SeaGlint.water(day.getPixel(x, y))) other++
                all++
            }
            return other / all.toDouble()
        }
        val here = apart(0, 0)
        assertTrue("$here", here < 0.05)
        for ((dx, dy) in listOf(4 to 0, -4 to 0, 0 to 4, 0 to -4)) assertTrue("moved $dx, $dy: ${apart(dx, dy)} and $here", apart(dx, dy) > here)
    }

    @Test
    fun `between its points it is between them, and it goes round the back`() {
        val x = 1500
        val y = 340
        val a = EarthHeights.over(map, (x + 0.5) / EarthHeights.WIDTH, (y + 0.5) / EarthHeights.HEIGHT)
        val b = EarthHeights.over(map, (x + 1.5) / EarthHeights.WIDTH, (y + 0.5) / EarthHeights.HEIGHT)
        assertEquals((a + b) / 2, EarthHeights.over(map, (x + 1.0) / EarthHeights.WIDTH, (y + 0.5) / EarthHeights.HEIGHT), 0.6f)
        // The date line goes through the end of Siberia.
        assertEquals(at(67.5, 179.99), at(67.5, -179.99), 25f)
    }
}
