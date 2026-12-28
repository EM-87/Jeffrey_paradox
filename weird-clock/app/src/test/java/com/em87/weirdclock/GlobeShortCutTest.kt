package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The four small pictures stretched over the world — the night, the
 * moon's veil and what it puts on the cloud tops, and the air — held
 * against the long way of working each of them out.
 *
 * They are made from the point's own direction on the ball against the
 * sun's or the moon's, which is three multiplications a point. The long
 * way is which place of the world is at that point and how high the sun
 * or the moon stands over it: eight trigonometric functions, and two
 * powers more for the moon. It is the one that can be read and believed,
 * and it is what the app did, in the frame that opens it and, from over
 * you, in every frame of a turn; so it is kept here, as the answer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobeShortCutTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun utc(y: Int, m: Int, d: Int, h: Int): Long =
        java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, d, h, 0, 0)
        }.timeInMillis

    /** A summer's full moon, a winter's, a half one at the equinox, and a thin one in the spring. */
    private val nights = listOf(utc(2026, 6, 29, 3), utc(2026, 12, 23, 20), utc(2026, 9, 18, 11), utc(2026, 4, 20, 6))

    /**
     * The edge of the world, less so little that no rounding puts a point
     * of it outside. The ground there leans towards the eye by a millionth
     * of its own height, and past the edge that is the most the two ways
     * have between them: a hundredth of a level at the steepest, which
     * turns one level into the next at a point in a thousand.
     */
    private val EDGE = 1.0 - 1e-12

    private val here = 41.4
    private val east = 2.2

    private fun globe(which: Hemisphere.View, ms: Long, pinned: Double, space: Boolean = true): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = which
            atMs = ms
            sunAt = pinned
            ground = space
            located = true
            latitude = here
            longitude = east
            moonlight = true
            measure(
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 300, 300)
            draw(Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)))
        }

    /** How much of its colour each point of a picture has. */
    private fun shares(picture: Bitmap): IntArray {
        val out = IntArray(picture.width * picture.height)
        picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
        return IntArray(out.size) { out[it] ushr 24 }
    }

    /** How many points have been found with anything on them, by the picture they were on: the moon is not always in sight. */
    private val seen = java.util.TreeMap<String, Int>()

    /** Every point of [picture] against what [long] says of it, off by one level at the most and that at next to none. */
    private fun same(what: String, picture: Bitmap?, long: (x: Double, y: Double) -> Int) {
        assertNotNull("$what: not made", picture)
        val size = picture!!.width
        val has = shares(picture)
        var off = 0
        var worst = 0
        var something = 0
        for (py in 0 until size) for (px in 0 until size) {
            val wanted = long((px + 0.5 - size / 2.0) / (size / 2.0), (py + 0.5 - size / 2.0) / (size / 2.0))
            val apart = abs(has[py * size + px] - wanted)
            if (wanted > 0) something++
            if (apart > 0) off++
            worst = maxOf(worst, apart)
        }
        println("MEASURE $what: $something of ${size * size} points with anything on them, $off apart, by $worst at the most")
        seen.merge(what.substringBefore(" view"), something, Int::plus)
        assertTrue("$what: $off points apart, by $worst", worst <= 1 && off <= size * size / 1000)
    }

    @Test
    fun `the lights over the world are what the map says they are, point by point`() {
        for (which in Hemisphere.View.entries) for (ms in nights) for (pinned in listOf(0.0, 90.0, 217.0)) {
            // From over you the sun is not pinned: it is where it has got to.
            if (which == Hemisphere.View.HERE && pinned != 0.0) continue
            val world = globe(which, ms, pinned)
            val (night, veil, tops, air) = world.lightsForTest()
            val sub = Hemisphere.subsolar(ms)
            val moon = Hemisphere.sublunarPoint(ms)
            val pin = if (which == Hemisphere.View.HERE) Hemisphere.hereSunAt(sub[1], east) else pinned
            val over = if (which == Hemisphere.View.HERE) here else 0.0
            val full = SolarTime.moonIllumination(ms)
            val fromSun = Hemisphere.wrap(moon[1] - sub[1])
            val name = "${which.key} view, $ms, the sun at $pinned"

            /** How high a light overhead at [lat] and [lon] from the sun stands over the place drawn at a point. */
            fun up(x: Double, y: Double, lat: Double, lon: Double): Double? =
                Hemisphere.unproject(which, x, y, pin, over)?.let { Hemisphere.cosZenith(it[0], it[1] - lon, lat) }

            /** The point itself, or off the world the point of its edge nearest. */
            fun edged(x: Double, y: Double, then: (Double, Double) -> Double): Double {
                val far = Math.hypot(x, y)
                return if (far <= EDGE) then(x, y) else then(x / far * EDGE, y / far * EDGE)
            }

            same("the night, $name", night) { x, y ->
                val sun = edged(x, y) { a, b -> up(a, b, sub[0], 0.0)!! }
                (((HemisphereView.DAWN - sun) / (HemisphereView.DAWN - HemisphereView.DUSK)).coerceIn(0.0, 1.0) * 255).toInt()
            }
            val reach = 1.0 + GlobeLight.AIR_REACH

            /** The air at a point: what the sun makes of it, and what it has [byItself] where the sun does not. */
            fun airy(x: Double, y: Double, byItself: Boolean): Int {
                val far = Math.hypot(x, y) * reach
                if (far > reach) return 0
                val sun = edged(x * reach, y * reach) { a, b -> up(a, b, sub[0], 0.0)!! }
                val rise = ((sun - GlobeLight.AIR_DARK) / (GlobeLight.AIR_LIT - GlobeLight.AIR_DARK)).coerceIn(0.0, 1.0)
                val lit = rise * rise * (3.0 - 2.0 * rise)
                val depth = if (far <= 1.0) Math.pow(1.0 - Math.sqrt(1.0 - far * far), GlobeLight.AIR_INWARD)
                else Math.pow(1.0 - (far - 1.0) / GlobeLight.AIR_REACH, 2.0)
                val sunlit = Math.round(GlobeLight.AIR_THICKEST * depth * lit * 255.0).toInt()
                return if (byItself) Math.round(sunlit + GlobeLight.GLOW_SHARE * GlobeLight.haze(far) * (1.0 - lit) * 255.0).toInt() else sunlit
            }
            same("the air, $name", air) { x, y -> airy(x, y, byItself = true) }
            // On a widget it has only the sun's: what is behind it is not space.
            if (pinned == 0.0) {
                val onPaper = globe(which, ms, pinned, space = false).lightsForTest()[3]
                same("the air on paper, $name", onPaper) { x, y -> airy(x, y, byItself = false) }
            }
            val light = Moonlight.phase(full)
            if (Moonlight.alpha(light) * 255 < 1.0) continue
            same("the moon's veil, $name", veil) { x, y ->
                val a = Moonlight.alpha(light * Moonlight.up(up(x, y, moon[0], fromSun) ?: -1.0))
                Math.round(a * 255.0).toInt()
            }
            same("the cloud tops, $name", tops) { x, y ->
                val a = Moonlight.alpha(light * Moonlight.up(up(x, y, moon[0], fromSun) ?: -1.0))
                Math.round((Moonlight.CLOUD_ALBEDO - 1.0) * a / (1.0 - a) * 255.0).toInt()
            }
        }
        // Each of the four, and the air again, on each of the four views, was there to judge by.
        assertEquals(seen.keys.toString(), 20, seen.size)
        for ((what, points) in seen) assertTrue("$what: nothing to judge by, $points points", points > 1000)
    }
}
