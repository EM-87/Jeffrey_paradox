package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The imagined future on the orrery — FUTURO.md — held to the scenarios
 * its design gives as the test of it (section 3.11), each by its number.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImaginedFutureTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    /** The wall clock, which the build rule reads: a Monday evening. */
    private val wall = 1_767_200_000_000L

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = wall
    }

    @After
    fun free() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    private fun built(n: Int, seen: Int = (1 shl n) - 1) {
        prefs.edit().putInt(Prefs.FUTURE_BUILT, n).putLong(Prefs.FUTURE_BUILT_AT, wall).putInt(Prefs.FUTURE_SEEN, seen).commit()
    }

    /** The middle of stretch [k], counted from one. */
    private fun middleOf(k: Int): Long = Future.endOfStretchMs(k - 1) + Future.STRETCH_MS / 2

    private fun sky(): ClockView {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        val clock = controller.get().clockForTest()
        clock.toggleOrrery()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(900))
        clock.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        )
        clock.layout(0, 0, 1080, 2000)
        return clock
    }

    /** The sky wound to the instant [atMs], and come to rest there. */
    private fun ClockView.windTo(atMs: Long) {
        nudgeOrreryForTest(atMs - orreryMsForTest())
        settleOrreryForTest()
    }

    // ------------------------------------------------------------ the model

    /** 1. The year 2999 with all thirteen built: nothing of the future, Mercury whole, a date to read. */
    @Test
    fun `1, before the year three thousand there is nothing of it`() {
        val utc = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(3000, java.util.Calendar.JANUARY, 1)
        }
        assertEquals("the year three thousand is not where it begins", utc.timeInMillis, Future.STARTS_MS)
        assertEquals(200 * 365.2425 * 86_400_000.0, Future.STRETCH_MS.toDouble(), 0.5)
        val late2999 = Future.STARTS_MS - 86_400_000L
        for (stage in Future.Stage.entries) assertEquals("$stage in 2999", 0f, Future.progress(stage, late2999, Future.COUNT), 0f)
        assertTrue(Future.goneAt(late2999, Future.COUNT).isEmpty())
        assertEquals(1f, Future.mercuryLeft(late2999, Future.COUNT), 0f)
        assertEquals(OrreryYear.Script.SCREEN, OrreryYear.scriptFor(2999))
        assertEquals(OrreryYear.Script.YAUTJA, OrreryYear.scriptFor(3000))
    }

    /** Stretch by stretch: each stage across its own, the ones before it whole, none past what is built. */
    @Test
    fun `each stage is built across its own stretch, and none past what is built`() {
        for (k in 1..Future.COUNT) {
            val at = middleOf(k)
            for (stage in Future.Stage.entries) {
                val want = when {
                    stage.ordinal < k - 1 -> 1f
                    stage.ordinal == k - 1 -> 0.5f
                    else -> 0f
                }
                assertEquals("$stage in the middle of stretch $k", want, Future.progress(stage, at, Future.COUNT), 1e-4f)
            }
        }
        // Three built, wound seven stretches on: the three, and the sky stays as it is.
        val far = middleOf(7)
        for (stage in Future.Stage.entries) {
            assertEquals("$stage with three built", if (stage.ordinal < 3) 1f else 0f, Future.progress(stage, far, 3), 0f)
        }
    }

    /** 5, 6 and 7: Mercury taken apart — gone and not to be taken hold of; half way, a volume halved; back below 3000, whole. */
    @Test
    fun `5 6 7, Mercury is taken apart as a volume, and is whole again before 3000`() {
        val r = 400f
        val end8 = Future.endOfStretchMs(8)
        assertTrue("Mercury is still there with the swarm built", Orrery.Body.MERCURY in Future.goneAt(end8, 8))
        val there = OrreryDial.positionOf(Orrery.Body.MERCURY, 500f, 500f, r, end8, 0.0)
        assertEquals("Mercury taken apart was taken hold of", null, OrreryDial.bodyAt(there.x, there.y, 500f, 500f, r, end8, 0.0, built = 8).takeIf { it == Orrery.Body.MERCURY })
        val half = middleOf(8)
        assertEquals("half way, Mercury is not a volume halved", Math.cbrt(0.5).toFloat(), Future.mercuryLeft(half, 8), 1e-4f)
        assertEquals(0.794f, Future.mercuryLeft(half, 8), 1e-3f)
        val atHalf = OrreryDial.positionOf(Orrery.Body.MERCURY, 500f, 500f, r, half, 0.0)
        assertEquals("half taken apart, Mercury cannot be taken hold of", Orrery.Body.MERCURY, OrreryDial.bodyAt(atHalf.x, atHalf.y, 500f, 500f, r, half, 0.0, built = 8))
        val below = Future.STARTS_MS - 400L * 86_400_000L
        assertTrue(Future.goneAt(below, 8).isEmpty())
        assertEquals(1f, Future.mercuryLeft(below, 8), 0f)
    }

    /** 8. The Earth moved out: its ring at 0.406 of the dial; at the year of days, where it was. */
    @Test
    fun `8, the Earth moved out, and back where it was with the year of days on the rim`() {
        val end9 = Future.endOfStretchMs(9)
        val ring = OrreryDial.ringRadius(Orrery.Body.EARTH, 1f, 1f, end9, 9)
        println("MEASURE the Earth's ring moved out: %.4f of the dial, from %.4f".format(ring, Orrery.ringFraction(Orrery.Body.EARTH)))
        assertEquals(0.406f, ring, 0.001f)
        assertEquals(
            "with the year of days on the rim the Earth is not where the calendar has it",
            OrreryDial.ringRadius(Orrery.Body.EARTH, 1f, Orrery.MAX_ZOOM, end9, 0),
            OrreryDial.ringRadius(Orrery.Body.EARTH, 1f, Orrery.MAX_ZOOM, end9, 9), 1e-6f
        )
    }

    /** 9. O'Neill's habitats sixty degrees either side of the Moon, wherever the Moon has been let go. */
    @Test
    fun `9, the habitats stand sixty degrees either side of the Moon`() {
        for (moon in listOf(0.0, 123.4, 271.0)) {
            val points = FutureDial.lagrangePoints(300f, 300f, 50f, moon)
            for ((point, side) in points.zip(listOf(60.0, -60.0))) {
                val at = OrreryDial.longitudeOf(300f, 300f, point.first, point.second)
                assertEquals("a habitat off its sixty degrees", 0.0, Orrery.shortWay(Orrery.wrap(moon + side), at), 1e-3)
                assertEquals(50.0, Math.hypot(point.first - 300.0, point.second - 300.0), 1e-3)
            }
        }
    }

    /** 10. The mirror at 280° whenever it is looked at: the one thing that goes round nothing. */
    @Test
    fun `10, the mirror stands at 280 degrees at any instant`() {
        val mirrors = listOf(middleOf(11), middleOf(11) + 37L * 86_400_000L, Future.endOfStretchMs(13)).map { at ->
            OrreryDial.futureSpots(500f, 500f, 400f, at, 0.0, 1f, Future.COUNT).first { it.stage == Future.Stage.SHKADOV_MIRROR }
        }
        for (m in mirrors) {
            assertEquals(mirrors[0].x, m.x, 1e-3f)
            assertEquals(mirrors[0].y, m.y, 1e-3f)
            assertEquals(280.0, OrreryDial.longitudeOf(500f, 500f, m.x, m.y), 1e-3)
        }
    }

    /** 11. The Sun is still the way out under the shells: nothing of the future answers a finger on it. */
    @Test
    fun `11, the Sun is still the way out with the shells built`() {
        val end = Future.endOfStretchMs(13)
        assertTrue(OrreryDial.futureAt(500f, 500f, 500f, 500f, 400f, end, 0.0, 1f, 13).isEmpty())
        assertTrue(OrreryDial.futureAt(500f + 400f * 0.11f, 500f, 500f, 500f, 400f, end, 0.0, 1f, 13).isEmpty())
        val swarm = OrreryDial.futureAt(500f, 500f - 400f * 0.15f, 500f, 500f, 400f, end, 0.0, 1f, 13)
        assertTrue("the swarm is not there to be asked about: $swarm", Future.Stage.MERCURY_TO_SWARM in swarm)
    }

    /** 12. No dates: no number of four figures in any of the future's words, in either language. */
    @Test
    fun `12, the future's words name nobody's year`() {
        val four = Regex("\\d{4}")
        for (locale in listOf("en", "es")) {
            val res = context.createConfigurationContext(
                android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale(locale)) }
            ).resources
            for (stage in Future.Stage.entries) {
                val words = res.getString(FutureDial.creditOf(stage))
                assertFalse("$locale: $stage says a year: $words", four.containsMatchIn(words))
            }
            assertFalse(four.containsMatchIn(res.getString(R.string.future_tomorrow)))
        }
    }

    /** 13. Started again: nothing built, nothing seen. */
    @Test
    fun `13, starting again takes everything down`() {
        built(5, seen = 0b101)
        FutureLog.restart(prefs)
        assertEquals(0, FutureLog.built(prefs))
        assertEquals(0, FutureLog.seen(prefs))
        assertEquals(0L, FutureLog.builtAt(prefs))
    }

    // ------------------------------------------------------- on the clock

    /** 2, 3 and 4: built at the front, one a day, and travelled to; the date says why not. */
    @Test
    fun `2 3 4, the future is built one day at a time`() {
        val clock = sky()
        clock.windTo(Future.STARTS_MS + Future.STRETCH_MS / 400)
        clock.restForTest()
        assertEquals("not built on the first visit", 1, FutureLog.built(prefs))
        assertTrue("not travelling to the end of its stretch", clock.orreryTravellingForTest())
        assertEquals(Future.endOfStretchMs(1).toDouble(), clock.orreryTargetForTest().toDouble(), 86_400_000.0)
        assertEquals("the new piece does not breathe", 1, FutureLog.unseen(prefs))
        // Arrived, the same day: nothing more.
        clock.settleOrreryForTest()
        clock.restForTest()
        assertEquals("built twice in a day", 1, FutureLog.built(prefs))
        assertTrue(clock.pressDateForTest())
        assertEquals(context.getString(R.string.future_tomorrow), clock.bubbleForTest().first)
        // Twenty hours and a minute later, at the front: the next.
        TimeKeeper.standingAtForTest = wall + Future.BUILD_EVERY_MS + 60_000L
        clock.restForTest()
        assertEquals("not built the next day", 2, FutureLog.built(prefs))
    }

    /** Not at the front — wound back inside what is built — nothing is built, whatever the day. */
    @Test
    fun `behind the front nothing is built`() {
        built(2)
        TimeKeeper.standingAtForTest = wall + 2 * Future.BUILD_EVERY_MS
        val clock = sky()
        clock.windTo(middleOf(1))
        clock.restForTest()
        assertEquals("built behind the front", 2, FutureLog.built(prefs))
    }

    /** The date pressed inside what is built: on to the end of the next stretch built, travelling. */
    @Test
    fun `the date goes on to the end of the next stretch built`() {
        built(3)
        val clock = sky()
        clock.windTo(middleOf(1))
        assertTrue(clock.pressDateForTest())
        assertTrue(clock.orreryTravellingForTest())
        assertEquals(Future.endOfStretchMs(1).toDouble(), clock.orreryTargetForTest().toDouble(), 86_400_000.0)
        assertEquals("built by a press inside what is built", 3, FutureLog.built(prefs))
    }

    /**
     * Every stage is seen: at one instant, the sky with it built and the
     * sky with it not differ in more than fifty pixels: the two habitats
     * at the Moon's Lagrange points, the least of them, are a hundred and more.
     */
    @Test
    fun `every stage draws something of its own`() {
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(13))
        fun shot(n: Int): IntArray {
            built(n)
            clock.invalidate()
            val map = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(map))
            val px = IntArray(1080 * 2000)
            map.getPixels(px, 0, 1080, 0, 0, 1080, 2000)
            return px
        }
        var before = shot(0)
        val seen = StringBuilder()
        for (k in 1..Future.COUNT) {
            val after = shot(k)
            var changed = 0
            for (i in after.indices) if (after[i] != before[i]) changed++
            seen.append(" ${Future.Stage.entries[k - 1]}=$changed")
            assertTrue("${Future.Stage.entries[k - 1]} draws nothing: $changed pixels", changed > 50)
            before = after
        }
        println("MEASURE pixels each stage changes, built at one instant:$seen")
    }

    /** 14. Turned off: past 3000 the real sky, nothing built, and what was built kept. */
    @Test
    fun `14, turned off it builds nothing and keeps what was built`() {
        built(5)
        prefs.edit().putBoolean(Prefs.ORRERY_FUTURE, false).commit()
        TimeKeeper.standingAtForTest = wall + 3 * Future.BUILD_EVERY_MS
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(5) + Future.STRETCH_MS / 10)
        clock.restForTest()
        assertEquals(5, FutureLog.built(prefs))
        val end = Future.endOfStretchMs(5)
        val earth = OrreryDial.positionOf(Orrery.Body.EARTH, 540f, 1000f, clock.dialRadiusForTest(), end, clock.orreryMoonLongitude(), 1f, 5)
        clock.windTo(end)
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        assertEquals("the Earth turned off still names its ring", context.getString(R.string.body_earth), clock.bubbleForTest().first)
    }

    /** A piece asked about: its name, who imagined it, under the body's; four seconds; and it stops breathing. */
    @Test
    fun `a piece asked about is named with who imagined it, and stops breathing`() {
        built(1, seen = 0)
        val clock = sky()
        val end = Future.endOfStretchMs(1)
        clock.windTo(end)
        assertEquals(1, FutureLog.unseen(prefs))
        val earth = OrreryDial.positionOf(Orrery.Body.EARTH, 540f, 1000f, clock.dialRadiusForTest(), clock.orreryMsForTest(), clock.orreryMoonLongitude(), 1f, 1)
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        val (words, life) = clock.bubbleForTest()
        println("MEASURE asked about the Earth with its ring built: \"$words\", ${life} ms")
        assertEquals(context.getString(R.string.body_earth) + "\n" + context.getString(R.string.future_orbital_ring), words)
        assertEquals(ClockView.FUTURE_BUBBLE_MS, life)
        assertEquals("it still breathes", 0, FutureLog.unseen(prefs))
    }

    /**
     * A piece built and not asked about breathes — two frames a fraction of
     * its 1.6 s apart are not the same picture — and asked about, it is
     * still.
     */
    @Test
    fun `a piece not asked about breathes, and is still once asked about`() {
        fun twoFrames(clock: ClockView): Int {
            val a = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(a))
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500))
            val b = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(b))
            var changed = 0
            for (y in 0 until 2000 step 2) for (x in 0 until 1080 step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) changed++
            return changed
        }
        built(1, seen = 0)
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(1))
        val breathing = twoFrames(clock)
        built(1)
        val still = twoFrames(clock)
        println("MEASURE half a second apart: $breathing pixels change with the ring not asked about, $still once it is")
        assertTrue("the new piece does not breathe", breathing > 20)
        assertEquals("a piece asked about still breathes", 0, still)
    }

    /** Pictures, at the end of stretches two, eight and thirteen: what has been imagined, on the glass. */
    @Test
    fun `the future on the glass`() {
        built(13)
        val clock = sky()
        val dir = File("build/screenshots").apply { mkdirs() }
        var sunBare = 0
        for (k in listOf(0, 2, 8, 13)) {
            clock.windTo(if (k == 0) Future.STARTS_MS - 86_400_000L else Future.endOfStretchMs(k))
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            val map = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(map))
            File(dir, "future-$k.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT future-$k")
            // How far the Sun stands out from the sky round it, in each
            // channel: a covered Sun is nearly the sky, on any theme.
            val sun = map.getPixel(540, 1000)
            val r = clock.dialRadiusForTest()
            val sky = map.getPixel((540 + r * 0.148f).toInt(), (1000 - r * 0.148f).toInt())
            val apart = Math.abs((sun shr 16 and 0xFF) - (sky shr 16 and 0xFF)) +
                Math.abs((sun shr 8 and 0xFF) - (sky shr 8 and 0xFF)) + Math.abs((sun and 0xFF) - (sky and 0xFF))
            if (k == 0) sunBare = apart
            println("MEASURE the Sun at the end of stretch $k: $apart apart from the sky round it")
            if (k == 13) assertTrue("the shells do not cover the Sun: $apart against $sunBare", apart < sunBare * 0.5)
        }
    }
}
