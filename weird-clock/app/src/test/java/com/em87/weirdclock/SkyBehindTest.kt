package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The sky behind the world: that the stars there are the ones that are there,
 * where they are; that the world hides them, and goes round in front of them;
 * the moon in its phase; and what the edge of the world is by night.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyBehindTest {

    private val wide = 900
    private val high = 1600
    private val day = DailyImageStore.msOf("2026-12-28")!!
    private val hour = 3_600_000L

    private fun globe(which: Hemisphere.View, ms: Long, starred: Boolean = true): HemisphereView =
        HemisphereView(ApplicationProvider.getApplicationContext()).apply {
            theme = ClockThemes.MIDNIGHT
            view = which
            latitude = 40.4
            longitude = -3.7
            atMs = ms
            stars = starred
            hourRing = false
            showSun = false
            showMoon = false
            moonlight = false
            located = false
            measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(high, View.MeasureSpec.EXACTLY))
            layout(0, 0, wide, high)
        }

    private fun picture(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun level(c: Int): Int = maxOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)

    private fun away(ra: Double, dec: Double) = doubleArrayOf(cos(dec) * cos(ra), cos(dec) * sin(ra), sin(dec))

    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    /**
     * Where a direction of the sky is on the glass behind the ball, the sun to
     * the right: by who looks being over 24° north, a quarter of the way round
     * to the west of the sun.
     */
    private fun behindTheBall(ms: Long, star: DoubleArray): Pair<Float, Float>? {
        val eye = Math.toRadians(Ephemeris.sunRightAscensionDeg(ms) - 90.0)
        val over = Math.toRadians(Hemisphere.TILT)
        val from = away(eye, over)
        val up = away(eye + Math.PI, Math.PI / 2.0 - over)
        val right = away(eye + Math.PI / 2.0, 0.0)
        val ahead = -dot(star, from)
        if (ahead < 0.2) return null
        val glass = wide * Hemisphere.WORLD_BARE / Math.tan(Math.toRadians(SkyBehind.WORLD_DEG / 4.0)) / (1.0 + ahead)
        return (wide / 2f + glass * dot(star, right)).toFloat() to (high / 2f - glass * dot(star, up)).toFloat()
    }

    private fun star(hr: Int, ms: Long): DoubleArray {
        val out = DoubleArray(3)
        Nocturnal.meanPlace(Nocturnal.indexOf(hr), Nocturnal.centuriesTt(ms), out)
        return away(out[0], out[1])
    }

    @Test
    fun `a star is behind the place it is overhead at, on every view`() {
        val out = DoubleArray(9)
        for (view in Hemisphere.View.values()) for ((sunRa, pin) in listOf(276.0 to 0.0, 12.0 to -90.0, 130.0 to 77.0)) {
            Hemisphere.amongStars(view, sunRa, pin, 40.4, out)
            for ((ra, dec) in listOf(10.0 to 5.0, 344.4 to -29.6, 101.3 to -16.7, 279.2 to 38.8)) {
                val s = away(Math.toRadians(ra), Math.toRadians(dec))
                val at = Hemisphere.project(view, dec, ra, sunRa, pin, 40.4)
                assertEquals("$view right", at[0], dot(doubleArrayOf(out[0], out[1], out[2]), s), 1e-9)
                assertEquals("$view up", -at[1], dot(doubleArrayOf(out[3], out[4], out[5]), s), 1e-9)
                assertEquals("$view ahead", -at[2], dot(doubleArrayOf(out[6], out[7], out[8]), s), 1e-9)
            }
        }
    }

    @Test
    fun `the brightest behind it in December are the Whale's and the Phoenix's, where they are`() {
        val ms = day + 4 * hour
        val v = globe(Hemisphere.View.GLOBE, ms)
        val b = picture(v)
        val r = v.worldRadiusForTest()
        var seen = 0
        // Diphda, Ankaa, Achernar, Fomalhaut, Alpheratz, Hamal, Markab, Acamar.
        for (hr in listOf(188, 99, 472, 8728, 15, 617, 8781, 897)) {
            val (x, y) = behindTheBall(ms, star(hr, ms)) ?: continue
            if (x < 4 || y < 4 || x > wide - 5 || y > high - 5 || hypot(x - wide / 2f, y - high / 2f) < r * 1.05f) continue
            seen++
            assertTrue("HR $hr at $x, $y: ${level(b.getPixel(x.toInt(), y.toInt()))}", level(b.getPixel(x.toInt(), y.toInt())) > 110)
            for ((dx, dy) in listOf(9 to 0, -9 to 0, 0 to 9, 0 to -9)) {
                val beside = level(b.getPixel((x.toInt() + dx).coerceIn(0, wide - 1), (y.toInt() + dy).coerceIn(0, high - 1)))
                assertTrue("HR $hr: beside it $beside", beside < 80)
            }
        }
        assertTrue("$seen of them", seen >= 3)
    }

    @Test
    fun `the world hides them, and there are none unless they are asked for`() {
        val ms = day + 4 * hour
        val with = globe(Hemisphere.View.GLOBE, ms)
        val a = picture(with)
        val b = picture(globe(Hemisphere.View.GLOBE, ms, starred = false))
        val r = with.worldRadiusForTest()
        var stars = 0
        for (y in 0 until high) for (x in 0 until wide) {
            if (a.getPixel(x, y) == b.getPixel(x, y)) continue
            assertTrue("a star on the world at $x, $y", hypot(x + 0.5f - wide / 2f, y + 0.5f - high / 2f) > r - 2f)
            stars++
        }
        assertTrue("$stars", stars > 1000)
        // And with what is behind it somebody else's, as on a widget, none either.
        val c = picture(globe(Hemisphere.View.GLOBE, ms).apply { ground = false })
        for (y in 0 until high step 3) for (x in 0 until wide step 3) if (hypot(x - wide / 2f, y - high / 2f) > r * 1.05f) assertEquals(0, c.getPixel(x, y))
        // Nor with the solar system beside it, which has none behind it: half
        // the glass with stars is a line down the middle. And by itself again, all of them.
        with.dayBeside = { null }
        assertTrue("stars behind the world and none behind the sky beside it", picture(with).sameAs(b))
        with.dayBeside = null
        assertTrue("by itself again, and not all its stars", picture(with).sameAs(a))
    }

    /** How many of the points of [a] that are bright, off the world, are as bright in [b], there or at the next point: in an hour the sun has gone on by half of one. */
    private fun kept(a: Bitmap, b: Bitmap, r: Float): Double {
        var all = 0
        var still = 0
        for (y in 0 until high) for (x in 0 until wide) {
            if (level(a.getPixel(x, y)) < 60 || hypot(x - wide / 2f, y - high / 2f) < r * 1.06f) continue
            all++
            val was = level(a.getPixel(x, y))
            if ((-1..1).any { dy -> (-1..1).any { dx -> abs(was - level(b.getPixel((x + dx).coerceIn(0, wide - 1), (y + dy).coerceIn(0, high - 1)))) < 30 } }) still++
        }
        return still / all.toDouble()
    }

    @Test
    fun `it goes round in front of them, and from over you they go round`() {
        val on = globe(Hemisphere.View.GLOBE, day)
        val before = picture(on)
        on.windForTest(hour)
        assertTrue("the ball: ${kept(before, picture(on), on.worldRadiusForTest())}", kept(before, picture(on), on.worldRadiusForTest()) > 0.9)
        // A quarter of a year on they are others.
        on.windForTest(91 * 24 * hour)
        assertTrue("in spring", kept(before, picture(on), on.worldRadiusForTest()) < 0.2)
        val here = globe(Hemisphere.View.HERE, day)
        val then = picture(here)
        here.windForTest(hour)
        assertTrue("from over you", kept(then, picture(here), here.worldRadiusForTest()) < 0.3)
        // And in a day of the stars they have come round.
        here.windForTest(86_164_091L)
        assertTrue("a day of the stars after", kept(then, picture(here), here.worldRadiusForTest()) > 0.9)
    }

    @Test
    fun `the moon goes by with its lit side to the sun`() {
        // When it is on the glass and off the world, in the next six weeks.
        var found = 0
        var h = 0
        while (h < 45 * 24) {
            val ms = day + h * hour
            h += 3
            val moon = away(Math.toRadians(Ephemeris.moonRightAscensionDeg(ms)), Math.toRadians(Ephemeris.moonDeclinationDeg(ms)))
            val (x, y) = behindTheBall(ms, moon) ?: continue
            val v = globe(Hemisphere.View.GLOBE, ms)
            if (x < 20 || y < 20 || x > wide - 20 || y > high - 20 || hypot(x - wide / 2f, y - high / 2f) < v.worldRadiusForTest() * 1.1f) continue
            val b = picture(v)
            // The sun is to the right, and the moon's half that is lit is on that side.
            assertTrue("the lit side at $x, $y", level(b.getPixel((x + 6).toInt(), y.toInt())) > 200)
            assertTrue("the dark one", level(b.getPixel((x - 7).toInt(), y.toInt())) in 30..90)
            // Where there is a mark for it on the rim there are not two of them.
            found++
            h += 24
        }
        assertTrue("it went by $found times", found >= 1)
    }

    @Test
    fun `the edge of the world by night is a thin green line a little way off it, and by day blue`() {
        val v = globe(Hemisphere.View.GLOBE, day + 4 * hour, starred = false)
        val b = picture(v)
        val r = v.worldRadiusForTest()
        // To the left it is the middle of the night, and to the right the middle of the day.
        fun at(side: Int, far: Double): Int = b.getPixel((wide / 2f + side * r * far).toInt(), high / 2)
        val line = (0..60).map { 0.98 + it * 0.001 }.maxByOrNull { (at(-1, it) shr 8) and 0xFF }!!
        assertEquals("where it is", GlobeLight.GLOW_AT, line, 0.004)
        val c = at(-1, line)
        assertTrue("green: ${Integer.toHexString(c)}", ((c shr 8) and 0xFF) > ((c shr 16) and 0xFF) + 15 && ((c shr 8) and 0xFF) > (c and 0xFF) + 15)
        assertTrue("and thin", level(at(-1, line + 0.012)) < 40 && level(at(-1, line - 0.012)) < 70)
        assertTrue("the edge itself is dark: ${Integer.toHexString(at(-1, 1.0))}", level(at(-1, 1.0)) < 75)
        val blue = at(1, 1.0)
        assertTrue("blue: ${Integer.toHexString(blue)}", (blue and 0xFF) > 150 && (blue and 0xFF) > ((blue shr 16) and 0xFF) + 60)
        // On a widget it is the line there was, and its night has no light over it.
        val w = picture(globe(Hemisphere.View.GLOBE, day + 4 * hour).apply { ground = false })
        val flat = picture(globe(Hemisphere.View.GLOBE, day + 4 * hour).apply { ground = false; lit = false })
        for (far in listOf(0.5, 0.9, 0.97, 0.985, 1.01, GlobeLight.GLOW_AT, 1.02)) {
            val x = (wide / 2f - r * far).toInt()
            assertEquals("a widget's night at $far", flat.getPixel(x, high / 2), w.getPixel(x, high / 2))
        }
        val rim = w.getPixel((wide / 2f - r).toInt(), high / 2)
        assertTrue("a widget's: ${Integer.toHexString(rim)}", level(rim) > 60 && abs(((rim shr 8) and 0xFF) - ((rim shr 16) and 0xFF)) < 20)
    }
}
