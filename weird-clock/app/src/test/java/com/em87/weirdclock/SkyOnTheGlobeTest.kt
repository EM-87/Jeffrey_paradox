package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * The sky of an instant on the glass: that it goes on as the world is turned
 * and as the time goes by, that a world on the move is painted fast and one
 * that stands is painted fine, and that nothing the world has on is changed
 * for another under the eye — "sin salto".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyOnTheGlobeTest {

    private val noon = DailyImageStore.msOf("2026-06-21")!! + 12 * 3_600_000L
    private val minute = 60_000L
    private val flat = listOf(Hemisphere.View.NORTH, Hemisphere.View.SOUTH, Hemisphere.View.HERE)

    /** A cloud a quarter of the world wide with a soft edge, that goes round it in ten days. */
    private inner class Bank(val from: Double = 0.4, val asks: MutableList<Long> = mutableListOf()) : Sky {
        override val moves get() = true
        override fun at(ms: Long): Sky.Reading {
            asks += ms
            val middle = from + (ms - noon) / 864_000_000.0
            return Sky.Reading { u, _ ->
                val off = Math.abs(((u - middle) % 1.0 + 1.5) % 1.0 - 0.5)
                ((0.2 - off) * 1500).coerceIn(0.0, 240.0).toInt()
            }
        }
    }

    private class Still(val then: Sky.Reading) : Sky {
        override val moves get() = false
        override fun at(ms: Long) = then
    }

    private fun plain(level: Int) = SatelliteClouds.Field(720, 360, ByteArray(720 * 360) { level.toByte() })

    private fun globe(which: Hemisphere.View): HemisphereView = HemisphereView(ApplicationProvider.getApplicationContext()).apply {
        theme = ClockThemes.MIDNIGHT
        view = which
        latitude = 40.4
        longitude = -3.7
        atMs = noon
        hourRing = false
        showSun = false
        showMoon = false
        moonlight = false
        located = false
        measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        layout(0, 0, 600, 600)
    }

    private fun picture(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun pass(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(ms))

    /** How far apart two pictures are, of 255, on average over their middles; and the most any point of them is. */
    private fun apart(a: Bitmap, b: Bitmap): Pair<Double, Int> {
        var sum = 0L
        var n = 0
        var most = 0
        for (y in 40 until a.height - 40 step 2) for (x in 40 until a.width - 40 step 2) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            val off = maxOf(Math.abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)), Math.abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)), Math.abs((p and 0xFF) - (q and 0xFF)))
            sum += off
            most = maxOf(most, off)
            n++
        }
        return sum.toDouble() / n to most
    }

    /** Where questions wait until they are let through. */
    private val queue = ArrayDeque<Runnable>()
    private fun answer() {
        while (queue.isNotEmpty()) {
            queue.removeFirst().run()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    @Before
    fun aPhoneThatHasBeenOnForAWhile() = pass(60_000L)

    @After
    fun tidy() {
        TimeKeeper.standingAtForTest = null
    }

    // ------------------------------------------------------- as it is turned

    /**
     * Wound three hours on, six minutes at a time, it is at every one of them
     * the picture of a world that stood there all along; and on the views
     * whose picture does not turn nothing else has been painted for it.
     */
    @Test
    fun `the cloud goes on as the world is turned`() {
        for (which in Hemisphere.View.entries) {
            val sky = Bank()
            val world = globe(which).apply { clouds = sky }
            picture(world)
            val before = world.paintedForTest()
            val turns = 30
            for (step in 1..turns) {
                world.atMs = noon + step * 6 * minute
                picture(world)
            }
            val after = world.paintedForTest()
            assertEquals("${which.key}: the cloud was not painted at each step", before[2] + turns, after[2])
            if (which in flat) for (n in listOf(0, 1, 3, 4)) assertEquals("${which.key}: disc $n painted again for the cloud", before[n], after[n])
            assertEquals("read at another instant", noon + turns * 6 * minute, sky.asks.last())
            // The sun's light and the night are only worked out again as the
            // sun goes, so against one that has come the same way.
            val still = globe(which).apply { clouds = Still(sky.at(noon + turns * 6 * minute)) }
            for (step in 0..turns) picture(still.apply { atMs = noon + step * 6 * minute })
            assertEquals("${which.key}: not the cloud of that instant", 0, apart(picture(world), picture(still)).second)
        }
    }

    /** Between two steps of it nothing is painted, and a sky that does not move is painted once. */
    @Test
    fun `it is not painted again for less than six minutes, nor for a sky that stands`() {
        for (which in flat) {
            val world = globe(which).apply { clouds = Bank() }
            picture(world)
            val before = world.paintedForTest()[2]
            for (n in 1..5) picture(world.apply { atMs = noon + n * minute })
            assertEquals("${which.key}: painted again inside the six minutes", before, world.paintedForTest()[2])
            picture(world.apply { atMs = noon + 6 * minute })
            assertEquals(before + 1, world.paintedForTest()[2])
            picture(world.apply { atMs = noon })
            assertEquals("${which.key}: not going back", before + 2, world.paintedForTest()[2])
            world.clouds = plain(120)
            picture(world)
            val stands = world.paintedForTest()[2]
            for (n in 1..5) picture(world.apply { atMs = noon + n * 3_600_000L })
            assertEquals("${which.key}: a sky that stands was painted again", stands, world.paintedForTest()[2])
        }
    }

    /**
     * On the move it is read at one point in four, and once it has stood for
     * a moment at every one: the picture then of a world that never moved.
     */
    @Test
    fun `on the move it is painted fast and at rest it is painted fine`() {
        for (which in Hemisphere.View.entries) {
            val sky = Bank()
            val world = globe(which).apply {
                clouds = sky
                finer = java.util.concurrent.Executor { }
            }
            picture(world)
            assertFalse("${which.key}: coarse from the first", world.coverRoughForTest())
            // And while it goes no more than a little further it is the one there was.
            val stands = world.paintedForTest()[2]
            for (back in listOf(5, 8)) {
                pass(16)
                picture(world.apply { windForTest(-back * minute) })
            }
            assertEquals("${which.key}: painted for a nudge", stands, world.paintedForTest()[2])
            pass(16)
            val moving = picture(world.apply { windForTest(-30 * minute) })
            assertTrue("${which.key}: not coarse on the move", world.coverRoughForTest())
            pass(HemisphereView.STILL_MS)
            val rest = picture(world)
            assertFalse("${which.key}: coarse at rest", world.coverRoughForTest())
            val stood = globe(which).apply { clouds = sky }
            for (back in listOf(0, 5, 8, 30)) picture(stood.apply { windForTest(-back * minute) })
            assertEquals("${which.key}: not the picture of a world that stood", 0, apart(rest, picture(stood)).second)
            val (mean, _) = apart(moving, rest)
            println("MEASURE ${which.key}: on the move %.2f levels from what it is at rest".format(mean))
            // The ball's is over a net — see [BallTurn] — and its ground was read at other points of the map; and the mountains are half as fine on the move.
            assertTrue("${which.key}: on the move it is another sky: $mean", mean < if (which in flat) 1.3 else 2.5)
            assertTrue("${which.key}: as fine on the move as at rest", mean > 0.0)
        }
    }

    // ------------------------------------------------------ one into another

    /** A world with [sky] on that has stood with it for a while, on a screen. */
    private fun standing(which: Hemisphere.View, sky: Sky?): Pair<HemisphereView, Array<Sky?>> {
        TimeKeeper.standingAtForTest = noon
        val worn = arrayOf(sky)
        val world = globe(which).apply {
            atMs = null
            cloudsOn = { worn[0] }
            lookUp = java.util.concurrent.Executor { queue.addLast(it) }
        }
        picture(world)
        answer()
        picture(world)
        pass(5_000L)
        picture(world)
        answer()
        picture(world)
        return world to worn
    }

    /**
     * Another sky comes for a world that stands: it begins at the one it had
     * on, goes half way through half of each, and ends at the new — and it is
     * at no moment further from both than they are from one another.
     */
    @Test
    fun `a world that stands turns from one sky into the next`() {
        for (which in Hemisphere.View.entries) {
            val (world, worn) = standing(which, plain(40))
            val old = picture(world)
            worn[0] = plain(220)
            pass(1_100L)
            picture(world)
            answer()
            val first = picture(world)
            assertSame(worn[0], world.clouds)
            assertEquals("${which.key}: it did not begin where it was", 0.0, apart(first, old).first, 0.6)
            pass((HemisphereView.TURNING_MS / 2).toLong())
            val half = picture(world)
            assertEquals(0.5f, world.turningForTest(), 0.02f)
            pass(HemisphereView.TURNING_MS.toLong())
            val last = picture(world)
            assertEquals(1f, world.turningForTest(), 0f)
            val whole = apart(last, old).first
            assertTrue("${which.key}: the new sky looks like the old: $whole", whole > 15.0)
            assertEquals("${which.key}: half way it is not half way", 0.5, apart(half, old).first / whole, 0.08)
            assertEquals(0.5, apart(half, last).first / whole, 0.08)
            // And what it ends in is a world that never wore another.
            val (fresh, _) = standing(which, worn[0])
            assertEquals("${which.key}: something is left of the old", 0, apart(last, picture(fresh)).second)
        }
    }

    /** It clears the same way, and another that comes half way through it is gone into from where it is. */
    @Test
    fun `it clears by degrees, and changes its mind without a jump`() {
        val (world, worn) = standing(Hemisphere.View.NORTH, plain(200))
        val old = picture(world)
        worn[0] = null
        pass(1_100L)
        picture(world)
        answer()
        assertEquals("cleared at once", 0.0, apart(picture(world), old).first, 0.6)
        pass(600L)
        val half = picture(world)
        // Half cleared, and here comes another.
        world.clouds = plain(255)
        assertEquals("it jumped", 0.0, apart(picture(world), half).first, 0.6)
        pass(2_000L)
        val last = picture(world)
        val (fresh, _) = standing(Hemisphere.View.NORTH, plain(255))
        assertEquals("something is left of the others", 0, apart(last, picture(fresh)).second)
        world.clouds = null
        picture(world)
        pass(2_000L)
        val bare = picture(world)
        assertEquals("not clear", 0, apart(bare, picture(globe(Hemisphere.View.NORTH))).second)
    }

    /** A picture of the world that is not on a screen, which is the widget's, is of the new one at once. */
    @Test
    fun `off a screen there is nothing to turn into`() {
        val world = globe(Hemisphere.View.NORTH).apply { clouds = plain(40) }
        picture(world)
        world.clouds = plain(220)
        assertEquals(0, apart(picture(world), picture(globe(Hemisphere.View.NORTH).apply { clouds = plain(220) })).second)
    }

    /**
     * Turned from one hour into the next it goes on by itself, and there is
     * nothing to turn into: the next hour's sky begins as the one before it
     * ends. Only what would be seen to be another sky is gone into.
     */
    @Test
    fun `on the move only another sky is turned into`() {
        for (which in flat) {
            TimeKeeper.standingAtForTest = noon
            val world = globe(which).apply {
                atMs = null
                clouds = Bank()
                lookUp = java.util.concurrent.Executor { }
                finer = java.util.concurrent.Executor { }
            }
            picture(world)
            fun step(n: Int) = picture(world.apply { pass(16); windForTest(-n * 6 * minute) })
            for (n in 1..4) step(n)
            // The hour's turned, and it has the next one's: the same bank.
            world.clouds = Bank()
            step(5)
            assertEquals("${which.key}: a ghost of the same cloud", 1f, world.turningForTest(), 0f)
            // A day further on, which had not been read in time: another place altogether.
            world.clouds = Bank(from = 0.9)
            step(6)
            assertTrue("${which.key}: it jumped to another sky", world.turningForTest() < 1f)
        }
    }

    /** The clouds half gone from one sky to another are where the ball was: painted turned, it has them no more. */
    @Test
    fun `the old clouds do not stay where the ball was`() {
        val (world, worn) = standing(Hemisphere.View.GLOBE, plain(40))
        worn[0] = plain(220)
        pass(1_100L)
        picture(world)
        answer()
        picture(world)
        pass(200L)
        picture(world)
        assertTrue("it is not on its way to another sky", world.turningForTest() < 1f)
        picture(world.apply { windForTest(-60 * minute) })
        assertEquals("the old clouds went on with the ball", 1f, world.turningForTest(), 0f)
    }

    // ------------------------------------------------------- the photographs

    private fun photograph(argb: Int) = SatellitePhoto.Picture(1024, 512, IntArray(1024 * 512) { argb })

    /** The day's photograph comes in over the one before it, on a clock that is looked at when it does. */
    @Test
    fun `a new photograph comes in over the old`() {
        for (which in Hemisphere.View.entries) {
            TimeKeeper.standingAtForTest = noon
            val worn = arrayOf<SatellitePhoto.Ground?>(photograph(0xFF802020.toInt()))
            val world = globe(which).apply {
                atMs = null
                photoOn = { worn[0] }
                lookUp = java.util.concurrent.Executor { queue.addLast(it) }
            }
            fun ask() { pass(1_100L); picture(world); answer() }
            ask()
            pass(5_000L)
            val old = picture(world)
            worn[0] = photograph(0xFF2020C0.toInt())
            ask()
            assertSame(worn[0], world.photo)
            assertEquals("${which.key}: it was changed at once", 0.0, apart(picture(world), old).first, 0.6)
            pass(600L)
            val half = picture(world)
            pass(2_000L)
            val last = picture(world)
            val whole = apart(last, old).first
            assertTrue("${which.key}: $whole", whole > 15.0)
            assertEquals("${which.key}: half way", 0.5, apart(half, old).first / whole, 0.08)
            val fresh = globe(which).apply { photo = worn[0] }
            assertEquals("${which.key}: something is left of the old", 0, apart(last, picture(fresh)).second)
        }
    }

    /** The days' photographs go over the world with the night, a photograph laid once each, and by day nothing changes. */
    @Test
    fun `a day of photographs goes by and nothing is seen to change`() {
        val first = Math.floorDiv(noon, DailyImageStore.DAY_MS) - 2
        val colours = listOf(0xFF902020, 0xFF209020, 0xFF202090).map { photograph(it.toInt()) }
        for (which in listOf(Hemisphere.View.GLOBE, Hemisphere.View.HERE)) {
            val world = globe(which).apply { photo = PhotoDays(first, colours) }
            // Madrid is a quarter of an hour behind Greenwich: from six in the
            // morning to six in the evening of the second day it is green.
            val dayAndNight = (0..24).map { h ->
                val ms = (first + 1) * DailyImageStore.DAY_MS + h * 3_600_000L
                world.atMs = ms
                val shot = picture(world)
                val middle = shot.getPixel(300, 300)
                listOf(middle shr 16 and 0xFF, middle shr 8 and 0xFF, middle and 0xFF)
            }
            if (which == Hemisphere.View.HERE) for (h in 7..18) {
                val (r, g, b) = dayAndNight[h]
                assertTrue("at $h h it is $r $g $b", g > 1.5 * r && g > 1.5 * b)
            }
            assertEquals("${which.key}: a photograph was laid again", 3, world.groundsForTest())
        }
    }

    // -------------------------------------------------------- and the asking

    /** What was asked for while an answer was on its way is asked for after it when it is another hour, and not only an hour off. */
    @Test
    fun `the hour the world is left at is the one it is dressed for`() {
        TimeKeeper.standingAtForTest = noon
        val asked = mutableListOf<Long>()
        val world = globe(Hemisphere.View.NORTH).apply {
            atMs = null
            cloudsOn = { at -> asked += at; plain(100) }
            lookUp = java.util.concurrent.Executor { queue.addLast(it) }
        }
        picture(world)
        answer()
        // Ten past eleven, and before that is answered twenty past: the same
        // hour. And then ten to eleven, which is not, and is twenty minutes off.
        for (back in listOf(50, 40, 70)) picture(world.apply { windForTest(-back * minute) })
        answer()
        assertEquals(listOf(noon, noon - 50 * minute, noon - 70 * minute), asked)
        assertNotNull(world.clouds)
    }
}
