package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * The world and the sky beside it, one instant between the two — see
 * [Geared].
 *
 * "En el modo horizontal orrery|globo deberían estar interconectados, al
 * menos la luna, el sol también estaría bien."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GearedTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val hour = 3_600_000L
    private val day = 24 * hour

    @Before
    fun clean() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    // ------------------------------------------------------------ the wheels

    /** Frames of a sixtieth of a second, the sky at [sky] of the frame's number. */
    private fun run(geared: Geared, from: Long, frames: Int, sky: (Int) -> Long): Long {
        var now = from
        for (i in 0 until frames) {
            now += 16L
            geared.follow(sky(i), now)
        }
        return now
    }

    /** Taken along at a pace it can be seen to go at, the world goes with the sky: a moment late to start, as a thing with a weight is, and from then on where the sky is. */
    @Test
    fun `at a pace that can be followed the world is at the sky's instant`() {
        val geared = Geared()
        var now = 1_000L
        geared.follow(0L, now)
        var late = 0L
        for (i in 1..600) {
            now += 16L
            // A quarter of a day of the sky to a second.
            val off = i * 16L * 21_600L
            geared.follow(off, now)
            for (at in listOf(geared.earthAt, geared.moonAt, geared.sunAt)) {
                assertTrue("it goes before the sky", at <= off + 60_000L)
                late = maxOf(late, off - at)
                if (i > 120) assertEquals("after two seconds it is not with it", off.toDouble(), at.toDouble(), 60_000.0)
            }
        }
        println("MEASURE the sky set off at a quarter of a day a second: the world is at most %.0f minutes behind it, which is %.1f degrees".format(late / 60_000.0, late / 240_000.0))
        assertTrue("it is left behind: $late", late < hour)
    }

    /** Faster than that each is let go of on its own: the earth past ten hours a second, the moon past a month and a half, the edge of the night past a year and a half; and comes to a stand in less than a second. */
    @Test
    fun `each lets go when it would only flicker, and stands as it stood`() {
        fun stood(perSecond: Double): Triple<Boolean, Boolean, Boolean> {
            val geared = Geared()
            var now = run(geared, 1_000L, 3) { 0L }
            var off = 0.0
            fun frames(n: Int) = repeat(n) {
                now += 16L
                off += perSecond * 0.016 * day
                geared.follow(off.toLong(), now)
            }
            frames(75)
            val was = Triple(geared.earthAt, geared.moonAt, geared.sunAt)
            frames(200)
            /** Whether a wheel is where it was in its round, as far as can be seen. */
            fun same(at: Long, before: Long, round: Double): Boolean {
                val turns = (at - before) / (round * day)
                return Math.abs(turns - Math.rint(turns)) < 0.002
            }
            return Triple(
                same(geared.earthAt, was.first, 1.0), same(geared.moonAt, was.second, 29.530589), same(geared.sunAt, was.third, 365.2422)
            )
        }
        assertEquals("a third of a day a second", Triple(false, false, false), stood(0.31))
        assertEquals("a day and a quarter a second", Triple(true, false, false), stood(1.27))
        assertEquals("ten days a second", Triple(true, false, false), stood(10.3))
        assertEquals("sixty days a second", Triple(true, true, false), stood(61.0))
        assertEquals("two years a second", Triple(true, true, true), stood(777.0))
    }

    /** A finger on a moon goes by whole points of the glass: some hours of the sky in one frame, and none in the next two. The world is let go of once for all of it, and taken up once. */
    @Test
    fun `a hand that goes by jerks lets go of the world once`() {
        val world = Geared.Wheel(day.toDouble(), Geared.WORLD_MOST)
        var was = false
        val changes = mutableListOf<Int>()
        for (frame in 0 until 240) {
            world.follow(if (frame < 120 && frame % 3 == 0) 4.0 * hour else 0.0, 0.016)
            if (world.loose != was) changes += frame
            was = world.loose
        }
        println("MEASURE carried by jerks for two seconds, the world is let go of and taken up at the frames $changes")
        assertEquals("$changes", 2, changes.size)
        assertTrue("it is not taken up until the hand has been still a moment: $changes", changes[1] in 125..160)
    }

    /** And never shown more than half a round from where it should be, whatever the sky does. */
    @Test
    fun `nothing is ever half a round out`() {
        val random = java.util.Random(7)
        val geared = Geared()
        var now = 1_000L
        var off = 0L
        repeat(4_000) {
            now += 5L + random.nextInt(60)
            off += (random.nextGaussian() * Math.pow(10.0, random.nextInt(8).toDouble()) * 100_000).toLong()
            geared.follow(off, now)
            assertTrue(Math.abs(geared.earthAt - off) <= day / 2 + 1)
            assertTrue(Math.abs(geared.moonAt - off) <= 29.6 / 2 * day)
            assertTrue(Math.abs(geared.sunAt - off) <= 365.3 / 2 * day)
        }
    }

    /** Taken up again, each comes round by the short way, without a jump and without going past; and is there in under three seconds, and to the eye a second sooner. */
    @Test
    fun `when the sky stands the world comes round to it`() {
        val geared = Geared()
        val leap = 1234L * 365 * day + 9 * hour
        var now = run(geared, 1_000L, 3) { 0L }
        // A journey, eased at both ends, as the sky's are.
        val frames = 50
        now = run(geared, now, frames) { i ->
            val t = (i + 1.0) / frames
            (leap * (t * t * (3 - 2 * t))).toLong()
        }
        var last = Math.abs(geared.earthAt - leap)
        assertTrue("the hour came along with the centuries", last > hour)
        var frame = 0
        var near = 0
        while (geared.follow(leap, now + 16L)) {
            now += 16L
            frame++
            val gap = Math.abs(geared.earthAt - leap)
            assertTrue("it went away from its place at frame $frame", gap <= last)
            assertTrue("it jumped ${(last - gap) / 60_000} minutes at frame $frame", last - gap < hour)
            last = gap
            if (gap > hour / 15) near = frame
            assertTrue("it never gets there", frame < 200)
        }
        println("MEASURE the world is at the sky's hour ${frame * 16} ms after the sky stands, and within a degree of it in ${near * 16}")
        assertTrue("in ${frame * 16} ms", frame * 16 in 300..2_900)
        assertTrue("near in ${near * 16} ms", near * 16 in 300..1_800)
        assertEquals(leap, geared.earthAt)
        assertEquals(leap, geared.moonAt)
        assertEquals(leap, geared.sunAt)
        assertFalse(geared.follow(leap, now + 16L))
    }

    /** What takes long to make waits for the sky to stand, and a finger that stops for a frame is not a sky that stands. */
    @Test
    fun `the sky is going until it has stood a moment`() {
        val geared = Geared()
        geared.follow(0L, 1_000L)
        assertFalse("nothing has moved", geared.going)
        geared.follow(day, 1_016L)
        assertTrue(geared.going)
        geared.follow(day, 1_100L)
        assertTrue("a finger stopped for a frame or two", geared.going)
        geared.follow(day, 1_016L + Geared.STANDS_MS)
        assertFalse(geared.going)
    }

    /** The sky's moon, let go of there, is let go of here. */
    @Test
    fun `the moon is held where the sky holds its own`() {
        val geared = Geared()
        var now = run(geared, 1_000L, 3) { 0L }
        for (i in 1..100) {
            now += 16L
            geared.follow(i * day / 10, now, moonHeld = true)
            assertEquals("the moon went on", 0L, geared.moonAt)
            assertEquals("and the season did not", (i * day / 10).toDouble(), geared.sunAt.toDouble(), 2.0 * day)
        }
        now = run(geared, now, 200) { 10 * day }
        assertEquals(10 * day, geared.moonAt)
        assertEquals(10 * day, geared.sunAt)
    }

    // --------------------------------------------------------- the one moon

    /** The two drawn at one instant show one moon: as far round from the sun on the world as in the sky, in any age. */
    @Test
    fun `the moon is as far from the sun on the world as in the sky, in any age`() {
        for (year in listOf(-3999, -2000, -500, 1, 1000, 1600, 2026, 3000, 5000, 9000)) {
            val from = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
                if (year < 1) set(Calendar.ERA, GregorianCalendar.BC)
                set(if (year < 1) 1 - year else year, 5, 15, 12, 0, 0)
            }.timeInMillis
            for (half in 0 until 60) {
                val at = from + half * 12 * hour
                val sky = Orrery.longitude(Orrery.Body.MOON, at) - Orrery.longitude(Orrery.Body.EARTH, at) - 180.0
                val out = Hemisphere.wrap(sky - Hemisphere.moonEastOfSunDeg(at))
                // One measured along the ecliptic and the other along the
                // equator, which are apart by up to seven degrees.
                assertTrue("in the year $year the two moons are $out degrees apart", Math.abs(out) < 8.0)
            }
        }
    }

    // ------------------------------------------------------------- the desk

    private fun idle(ms: Long = 1_000L) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private class Two(val app: MainActivity, val sky: ClockView, val world: HemisphereView)

    private fun opened(look: (Two, ActivityController<MainActivity>) -> Unit) {
        TimeKeeper.standingAtForTest = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(2026, 11, 24, 12, 0, 0) }.timeInMillis
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyExhibitForTest()
            idle()
            val app = c.get()
            look(Two(app, app.deskSkyForTest()!!, app.hemisphereForTest()!!), c)
        }
    }

    /** Both drawn once: a frame. */
    private fun Two.frame(ms: Long = 33L) {
        idle(ms)
        val screen = app.findViewById<View>(android.R.id.content)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
    }

    private fun Two.settled() = repeat(90) { frame() }

    private fun Two.skyOff(): Long = sky.orreryMsForTest() - TimeKeeper.nowMs()

    /** A planet carried round in the sky takes the world with it: its season, its moon and, once it stands, its hour. */
    @Test
    fun `the world goes with the sky`() = opened { two, _ ->
        with(two) {
            frame()
            assertEquals(0L, world.offNowForTest())
            for ((body, degrees) in listOf(Orrery.Body.MOON to 40.0, Orrery.Body.EARTH to 90.0, Orrery.Body.MARS to -200.0, Orrery.Body.SATURN to 30.0)) {
                sky.windOrreryForTest(body, degrees)
                settled()
                val at = TimeKeeper.nowMs() + skyOff()
                assertTrue("$body was not carried anywhere", Math.abs(skyOff()) > day)
                assertEquals("$body: the world is at another instant", skyOff(), world.offNowForTest())
                val sun = Hemisphere.subsolar(at)
                assertEquals("$body: the season", sun[0], world.underSunForTest()[0], 1e-6)
                assertEquals("$body: the hour", sun[1], world.underSunForTest()[1], 1e-6)
                assertEquals("$body: the moon", Hemisphere.moonBearing(world.view, at), world.moonBearingForTest(), 1e-6)
            }
            // And home.
            assertTrue(sky.glideOrreryHome())
            settled()
            assertEquals(0L, world.offNowForTest())
        }
    }

    private fun touch(view: View, action: Int, x: Float, y: Float, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    /** What is long to make waits for the sky to stand: the month's map is not changed at every month of a year that goes by, nor the weather looked up at every day; and then they are the day's it stands at. */
    @Test
    fun `the world is dressed for the day the sky stops at`() = opened { two, _ ->
        with(two) {
            settled()
            assertEquals(12, world.dayMapMonthForTest())
            var asked = 0
            world.lookUp = null
            world.photoOn = null
            world.lightsOn = null
            world.cloudsDayOn = null
            world.cloudsOn = { asked++; null }
            frame()
            asked = 0
            for (i in 0 until 60) {
                sky.windOrreryForTest(Orrery.Body.EARTH, 4.0)
                frame(16L)
                assertEquals("another month's map on the way", 12, world.dayMapMonthForTest())
            }
            assertTrue("the weather of $asked days was looked up in a second", asked <= 6)
            settled()
            val month = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { timeInMillis = TimeKeeper.nowMs() + skyOff() }.get(Calendar.MONTH) + 1
            assertTrue("it went round to December", month != 12)
            assertEquals("the map is not the month's it stands in", month, world.dayMapMonthForTest())
        }
    }

    /** And the world turned by a finger takes the sky with it, while it is turned; let go, the two go back to where the sky stands. */
    @Test
    fun `the sky goes with the world`() = opened { two, _ ->
        with(two) {
            for (away in listOf(0L, 400L * day)) {
                if (away != 0L) {
                    sky.windOrreryForTest(Orrery.Body.EARTH, 170.0)
                    settled()
                }
                val stands = skyOff()
                val moon = sky.orreryMoonLongitude()
                val cx = world.width / 2f
                val cy = world.height / 2f
                val r = world.worldShare() * minOf(world.width, world.height) * 0.6f
                val down = android.os.SystemClock.uptimeMillis()
                touch(world, MotionEvent.ACTION_DOWN, cx + r, cy, down)
                for (i in 1..12) {
                    idle(16)
                    val a = Math.toRadians(i * 10.0)
                    touch(world, MotionEvent.ACTION_MOVE, cx + r * Math.cos(a).toFloat(), cy + r * Math.sin(a).toFloat(), down)
                }
                val turned = world.woundForTest()
                assertTrue("the world was not turned: $turned", Math.abs(turned) in 7 * hour..9 * hour)
                assertEquals("the sky did not go with it", stands + turned, skyOff())
                // Half a degree an hour, and the moon is at its nearest and quickest.
                assertEquals("nor its moon", turned.toDouble() / hour * 0.57, Hemisphere.wrap(sky.orreryMoonLongitude() - moon), 1.0)
                touch(world, MotionEvent.ACTION_UP, cx, cy, down)
                repeat(400) { frame(16L) }
                assertEquals("the world did not come home", 0L, world.woundForTest())
                assertEquals("the sky is not where it stood", stands, skyOff())
            }
        }
    }

    /** Jupiter carried round lets go of the sky's moon, and of the world's; let go of, both come back. */
    @Test
    fun `the world's moon waits while the sky's does`() = opened { two, _ ->
        with(two) {
            frame()
            val r = sky.dialRadiusForTest()
            val at = OrreryDial.positionOf(Orrery.Body.JUPITER, sky.width / 2f, sky.height / 2f, r, sky.orreryMsForTest(), sky.orreryMoonLongitude(), 1f, false)
            val before = world.moonBearingForTest()
            val down = android.os.SystemClock.uptimeMillis()
            touch(sky, MotionEvent.ACTION_DOWN, at.x, at.y, down)
            for (i in 1..20) {
                val a = Math.toRadians(i * 0.02)
                val dx = at.x - sky.width / 2f
                val dy = at.y - sky.height / 2f
                touch(
                    sky, MotionEvent.ACTION_MOVE,
                    sky.width / 2f + (dx * Math.cos(a) - dy * Math.sin(a)).toFloat(), sky.height / 2f + (dx * Math.sin(a) + dy * Math.cos(a)).toFloat(), down
                )
                frame(16L)
            }
            // The world is drawn before the sky is, and has the last of it in the next frame.
            frame(16L)
            assertTrue("Jupiter was not carried: ${skyOff()}", Math.abs(skyOff()) > 3 * day)
            assertEquals("the world's moon went on without the sky's", before, world.moonBearingForTest(), 0.01)
            touch(sky, MotionEvent.ACTION_UP, at.x, at.y, down)
            settled()
            assertEquals(Hemisphere.moonBearing(world.view, TimeKeeper.nowMs() + skyOff()), world.moonBearingForTest(), 1e-6)
        }
    }

    /**
     * "Al ajustar la posición de la luna desde el orrery el globo pendula
     * como un loco tratando de encontrar su posición." The moon goes round
     * the earth of that sky at a finger's breadth from it, and the world goes
     * round once for each day of hers: what a finger moves in a frame, by
     * whole points of the glass and not keeping still, is a third of a turn
     * of the world, and then nothing, and then a third of a turn back.
     */
    @Test
    fun `the world does not swing about while the moon is put in her place`() = opened { two, _ ->
        with(two) {
            settled()
            fun spot(body: Orrery.Body) =
                OrreryDial.positionOf(body, sky.width / 2f, sky.height / 2f, sky.dialRadiusForTest(), sky.orreryMsForTest(), sky.orreryMoonLongitude(), sky.orreryZoomForTest(), false)
            val earth = spot(Orrery.Body.EARTH)
            val moon = spot(Orrery.Body.MOON)
            val r = Math.hypot((moon.x - earth.x).toDouble(), (moon.y - earth.y).toDouble())
            val from = Math.atan2((moon.y - earth.y).toDouble(), (moon.x - earth.x).toDouble())
            val shake = java.util.Random(3)
            val down = android.os.SystemClock.uptimeMillis()
            touch(sky, MotionEvent.ACTION_DOWN, moon.x, moon.y, down)
            // Round a quarter of her way in a second and a half, a second of trying to hold her still, a little back, and still again.
            val turned = ArrayList<Double>()
            var was = world.underSunForTest()[1]
            var all = 0.0
            fun hand(turns: Double, still: Double) {
                val a = from - turns * 2 * Math.PI
                val x = Math.rint(earth.x + r * Math.cos(a) + shake.nextGaussian() * still).toFloat()
                val y = Math.rint(earth.y + r * Math.sin(a) + shake.nextGaussian() * still).toFloat()
                touch(sky, MotionEvent.ACTION_MOVE, x, y, down)
                frame(16L)
                val now = world.underSunForTest()[1]
                all += Hemisphere.wrap(now - was)
                was = now
                turned += all
            }
            for (i in 1..90) hand(i / 90.0 / 4, 0.5)
            for (i in 1..60) hand(0.25, 0.5)
            for (i in 1..30) hand(0.25 - i / 30.0 / 20, 0.5)
            repeat(90) { hand(0.2, 0.0) }
            val at = TimeKeeper.nowMs() + skyOff()
            touch(sky, MotionEvent.ACTION_UP, moon.x, moon.y, down)
            settled()
            // How it went: how often it turned the other way, of any turn the eye would call one, and how fast at the most.
            var ways = 0
            var way = 0.0
            var stood = turned.first()
            for (now in turned) if (Math.abs(now - stood) > 3) {
                if (way != 0.0 && Math.signum(now - stood) != way) ways++
                way = Math.signum(now - stood)
                stood = now
            }
            val steps = turned.zipWithNext { a, b -> b - a }
            val jerk = steps.zipWithNext { a, b -> Math.abs(b - a) }.maxOrNull()!!
            println(
                "MEASURE the moon %.0f points from the earth, carried %.1f days: the world turned %.0f degrees to end up %.0f from where it was, %d times the other way, at most %.1f in a frame, and %.1f more or less than in the one before".format(
                    r, skyOff().toDouble() / day, steps.sumOf { Math.abs(it) }, turned.last() - turned.first(), ways, steps.maxOf { Math.abs(it) }, jerk
                )
            )
            assertTrue("it swings about: $ways times the other way", ways <= 2)
            assertTrue("it is knocked about: $jerk degrees more in a frame than in the one before", jerk < 1.5)
            assertEquals("and does not end up at the sky's hour", 0.0, Hemisphere.wrap(Hemisphere.subsolar(at)[1] - world.underSunForTest()[1]), 0.1)
        }
    }

    /** Stood up, left for another app, or left alone for three minutes, the two are at now again. */
    @Test
    fun `the two do not stay away from now when they are left`() = opened { two, c ->
        with(two) {
            fun away() {
                sky.windOrreryForTest(Orrery.Body.EARTH, 120.0)
                settled()
                assertTrue(Math.abs(world.offNowForTest()) > 100 * day)
            }
            // Left alone; a touch on the screen is somebody there.
            away()
            idle(Desk.HOME_AFTER_MS / 2)
            touch(app.window.decorView, MotionEvent.ACTION_DOWN, 3f, 3f, android.os.SystemClock.uptimeMillis())
            touch(app.window.decorView, MotionEvent.ACTION_CANCEL, 3f, 3f, android.os.SystemClock.uptimeMillis())
            idle(Desk.HOME_AFTER_MS / 2 + 1_000L)
            frame()
            assertTrue("it went home from under a hand", Math.abs(world.offNowForTest()) > 100 * day)
            idle(Desk.HOME_AFTER_MS)
            settled()
            assertEquals("left alone, it is still away", 0L, world.offNowForTest())
            assertEquals(0L, skyOff())
            // And with nobody having touched anything since it was wound.
            away()
            idle(Desk.HOME_AFTER_MS + 1_000L)
            settled()
            assertEquals("left as it was wound, it is still away", 0L, world.offNowForTest())
            // Left for another app.
            away()
            c.pause().stop()
            app.window.decorView.dispatchWindowVisibilityChanged(View.GONE)
            c.restart().start().resume()
            app.window.decorView.dispatchWindowVisibilityChanged(View.VISIBLE)
            idle()
            frame()
            assertEquals("come back to, the world is still away", 0L, world.offNowForTest())
            assertEquals(0L, skyOff())
        }
    }

    /** Stood up the world is by itself: nothing that is done to it or to a sky moves the other. */
    @Test
    fun `stood up the world is by itself again, at now`() = opened { two, _ ->
        with(two) {
            sky.windOrreryForTest(Orrery.Body.EARTH, 120.0)
            settled()
            val screen = app.findViewById<View>(android.R.id.content)
            fun lay(w: Int, h: Int) {
                screen.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                screen.layout(0, 0, w, h)
            }
            val (w, h) = screen.width to screen.height
            lay(h, w)
            app.applyExhibitForTest()
            idle()
            lay(h, w)
            assertEquals("stood up, the world is still where the sky was", 0L, world.offNowForTest())
            assertNull(world.onTurned)
            world.windForTest(6 * hour)
            assertEquals(0L, skyOff())
            // And laid down again the two begin at now.
            world.windForTest(0L)
            lay(w, h)
            app.applyExhibitForTest()
            idle()
            lay(w, h)
            frame()
            assertEquals(0L, world.offNowForTest())
            assertEquals(0L, skyOff())
        }
    }

    /** The day the two are at is said once: by the sky under it, or on the world where the sky has no room to. */
    @Test
    fun `the day is said once`() = opened { two, _ ->
        with(two) {
            sky.windOrreryToYearForTest(-500)
            settled()
            app.sizeTheDeskForTest(Desk.WORLD_LEAST)
            assertTrue(sky.dateShare > 0.5f)
            assertNull("the world says the day the sky has under it", world.legendForTest())
            app.sizeTheDeskForTest(Desk.WORLD_MOST)
            assertEquals(0f, sky.dateShare, 0f)
            assertEquals("no day anywhere", "15 Jun 501 BC, Julian", world.legendForTest())
            // The year the test helper winds to is the astronomers' -500, five hundred and one before our era.
            sky.windOrreryToYearForTest(3400)
            settled()
            assertEquals("15 Jun 3400", world.legendForTest())
        }
    }

    // ------------------------------------------------------------- the lamps

    /** The cities are lit as they are photographed from the year they were on, and less and less before, to the first street lamp. */
    @Test
    fun `there are no electric lights in Babylon`() {
        for (year in listOf(-4000, -500, 1000, 1877, 1878)) assertEquals("in $year", 0f, NightLights.lampsBy(year), 0f)
        for (year in listOf(2017, 2026, 9900)) assertEquals("in $year", 1f, NightLights.lampsBy(year), 0f)
        println("MEASURE the cities' light as painted: " + listOf(1880, 1900, 1925, 1950, 1975, 1992, 2005, 2017).joinToString(" ") { "$it:%.2f".format(NightLights.lampsBy(it)) })
        var last = 0f
        for (year in 1878..2017) {
            val now = NightLights.lampsBy(year)
            assertTrue("in $year", now > last || year == 1878)
            assertTrue("a step in $year", now - last < 0.03f)
            last = now
        }
        // By the satellites, half as much again from 1992 to 2017, as light and not as painted.
        assertEquals(1.49, Math.pow((NightLights.lampsBy(2017) / NightLights.lampsBy(1992)).toDouble(), 2.0), 0.01)
    }

    /** Nor the lights of last night's photograph, nor a word of which night they are of, on a world of another age. */
    @Test
    fun `last night's photograph is not of another age`() {
        val w = 1440
        val h = 720
        val bright = ByteArray(w * h) { if ((it % w) % 40 < 6 && (it / w) % 30 < 4) 200.toByte() else 0 }
        val at = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(2026, 11, 24, 22, 0, 0) }.timeInMillis
        val photographed = NightLightStore.Sky(NightLights.Mode.CLEAN, NightLightStore.Layer(w, h, bright, "2026-12-14", 10), null, 32)
        fun world(off: Long, lights: NightLightStore.Sky?): HemisphereView = HemisphereView(context).apply {
            mapLights = false
            moonlight = false
            view = Hemisphere.View.NORTH
            atMs = at
            goAfter(off, false)
            this.lights = lights
            val spec = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
            measure(spec, spec)
            layout(0, 0, 400, 400)
        }
        fun shot(of: HemisphereView): Bitmap {
            val on = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
            // Until what it goes after has been caught up with.
            repeat(80) {
                org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(33))
                of.draw(Canvas(on))
            }
            return on
        }
        val now = world(0L, photographed)
        assertFalse("the photograph is nowhere", shot(now).sameAs(shot(world(0L, null))))
        assertTrue("it does not own up to a photograph ten days old: ${now.legendForTest()}", now.legendForTest() != null)
        val then = -1500L * 365 * day
        val old = world(then, photographed)
        assertTrue("last night's lamps in the year 526", shot(old).sameAs(shot(world(then, null))))
        assertNull(old.legendForTest())
    }

    /** The years going by at ten a second, the edge of the night does not swing from pole to pole at every one of them: it stands, as the hour does. */
    @Test
    fun `the night does not flap through the years`() {
        val v = HemisphereView(context).apply {
            atMs = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(2026, 5, 21, 12, 0, 0) }.timeInMillis
            val spec = View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY)
            measure(spec, spec)
            layout(0, 0, 200, 200)
        }
        val on = Canvas(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888))
        val seen = (0..60).map {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            v.goAfter((it * 10 * 365.25 * day / 60).toLong(), false)
            v.draw(on)
            v.underSunForTest()[0]
        }
        val most = seen.zipWithNext { a, b -> Math.abs(a - b) }.maxOrNull()!!
        println("MEASURE at ten years a second the sun goes up or down by %.2f degrees a frame at the most".format(most))
        assertTrue("it flaps, by $most degrees in a frame", most < 1.0)
    }

    /** And on the glass: the night side of a world five hundred years before our era is as dark as one with no lamps on its map. */
    @Test
    fun `the world of an old sky has no lamps on it`() {
        fun world(at: Long, lamps: Boolean): Bitmap {
            val v = HemisphereView(context)
            v.mapLights = lamps
            v.moonlight = false
            v.view = Hemisphere.View.NORTH
            v.atMs = at
            val spec = View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY)
            v.measure(spec, spec)
            v.layout(0, 0, 500, 500)
            return Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        fun light(at: Long): Long {
            val with = world(at, true)
            val without = world(at, false)
            var sum = 0L
            for (y in 0 until 500 step 2) for (x in 0 until 500 step 2) sum += Math.abs((with.getPixel(x, y) shr 16 and 0xFF) - (without.getPixel(x, y) shr 16 and 0xFF))
            return sum
        }
        fun on(year: Int, bc: Boolean = false) = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            if (bc) set(Calendar.ERA, GregorianCalendar.BC)
            set(year, 0, 10, 22, 0, 0)
        }.timeInMillis
        val now = light(on(2026))
        val then = light(on(1950))
        println("MEASURE the lamps on the world, in reds: $now in 2026, $then in 1950, ${light(on(501, bc = true))} in 501 BC")
        assertTrue("there are no lamps now", now > 5_000)
        assertTrue("in 1950 there were as many", then in now / 10..now * 6 / 10)
        assertEquals("electric light in 501 BC", 0L, light(on(501, bc = true)))
    }
}
