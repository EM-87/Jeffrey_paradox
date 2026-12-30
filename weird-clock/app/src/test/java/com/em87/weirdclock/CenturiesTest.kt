package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * The sky gone about by centuries — see [Centuries] — on the card the
 * turning world keeps its solar system on, with a finger.
 *
 * "Esto debería funcionar avanzando miles o cientos de años." The card
 * comes in to the year's calendar, with nothing further out than the Earth
 * to turn, and from there the year three thousand, and everything that is
 * built past it, was a thousand turns of a finger away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CenturiesTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val day = CivilDays.DAY_MS

    /** Noon in Madrid on the 22nd of December of 2026. */
    private val now = AstroCalendar.msOf(2026, 12, 22) + 11 * 3_600_000L

    @Before
    fun theGlobe() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
        PhoneZone.move("Europe/Madrid")
        TimeKeeper.standingAtForTest = now
    }

    @After
    fun clean() {
        PhoneZone.goHome()
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
    }

    // ------------------------------------------------------- where a touch goes

    private fun yearAt(atMs: Long, zone: Int = 0) = AstroCalendar.dateAt(atMs, zone).year

    /** From one turn of a century to the next, either way, from the ends of the count to the ends of it; and the two days something fell on the way — see [BlowsTest]. */
    @Test
    fun `a touch goes to the turn of the next century, and back to the last`() {
        val madrid = 3_600_000
        var at = now
        val on = ArrayList<Int>()
        while (true) {
            at = Centuries.from(at, back = false, madrid) ?: break
            on += yearAt(at, madrid)
            val date = AstroCalendar.dateAt(at, madrid)
            assertEquals("not the first of January: ${date.day}/${date.month}/${date.year}", 1 to 1, date.day to date.month)
        }
        assertEquals((2100..Centuries.LAST_YEAR step 100).toList(), on)
        val back = ArrayList<Int>()
        while (true) {
            at = Centuries.from(at, back = true, madrid) ?: break
            back += yearAt(at, madrid)
        }
        val fell = listOf(1994, 1908)
        assertEquals(((Centuries.LAST_YEAR - 100 downTo Centuries.FIRST_YEAR step 100) + fell).sortedDescending(), back)
        // From past an end, back in to it; and not on.
        val long = 3_000L * Centuries.YEAR_MS
        val first = Centuries.turnMs(Centuries.FIRST_YEAR, madrid)
        val last = Centuries.turnMs(Centuries.LAST_YEAR, madrid)
        assertEquals(first, Centuries.from(first - long, back = false, madrid))
        assertEquals(null, Centuries.from(first - long, back = true, madrid))
        assertEquals(last, Centuries.from(last + long, back = true, madrid))
        assertEquals(null, Centuries.from(last + long, back = false, madrid))
        // From inside one, back is to its own beginning.
        assertEquals(2000, yearAt(Centuries.from(now, back = true, madrid)!!, madrid))
    }

    /** At each turn past three thousand the work of the century before is all up, wherever on earth it is midnight. */
    @Test
    fun `at every turn past three thousand a work is finished`() {
        for (hours in -12..14) {
            val zone = hours * 3_600_000
            assertEquals("begun already at three thousand", null, Future.latestAt(Centuries.turnMs(3000, zone)))
            for (stage in Future.Stage.entries) {
                val turn = Centuries.turnMs(3000 + 100 * (stage.ordinal + 1), zone)
                assertEquals("$stage at $hours hours", 1f, Future.progress(stage, turn), 0f)
                assertEquals("$stage at $hours hours is not the one spoken of", stage, Future.latestAt(turn))
            }
        }
    }

    // --------------------------------------------------------- how fast a hold runs

    /** How long a finger holds from [from] to reach [to], a frame at a time, and the most years a frame went. */
    private fun heldTo(from: Long, to: Long, future: Boolean = true): Pair<Double, Double> {
        var at = from.toDouble()
        var ms = 0L
        var most = 0.0
        val way = if (to > from) 1 else -1
        while ((to - at) * way > 0 && ms < 200_000) {
            val years = Centuries.pace(ms, at.toLong(), future) * 0.016
            most = maxOf(most, years)
            at += way * years * Centuries.YEAR_MS
            ms += 16
        }
        return ms / 1000.0 to most
    }

    /**
     * A little hold is a few years and a long one a millennium; each work
     * is two seconds and more going up; and it slows to that and gathers
     * way again without a jerk.
     */
    @Test
    fun `held, it runs a millennium in seconds and slows for what is being built`() {
        val year = Centuries.YEAR_MS
        val (tenYears, _) = heldTo(now, now + 10 * year)
        val (to3000, _) = heldTo(now, Future.STARTS_MS)
        val (all, _) = heldTo(now, Future.endOfStretchMs(Future.COUNT))
        println("MEASURE held: ten years in %.2f s, the year 3000 in %.2f s, everything built in %.2f s".format(tenYears, to3000, all))
        assertTrue("ten years took $tenYears s", tenYears in 0.4..1.2)
        assertTrue("the year 3000 took $to3000 s", to3000 in 3.0..8.0)
        for (k in 1..Future.COUNT) {
            val (work, _) = heldTo(Future.endOfStretchMs(k - 1), Future.endOfStretchMs(k))
            assertTrue("work $k went up in $work s", work in 2.0..4.0)
            // Set off from its beginning, that is; and gone past at the
            // most a finger has got it to, it is slowed for as well.
            assertEquals(
                "work $k, held a long while", Centuries.BUILDING,
                Centuries.pace(20_000L, Future.endOfStretchMs(k) - 50 * year, future = true), 0.0
            )
        }
        // With the future off there is nothing to slow for.
        assertEquals(Centuries.MOST, Centuries.pace(20_000L, Future.endOfStretchMs(3), future = false), 0.0)
        assertEquals(Centuries.MOST, Centuries.pace(20_000L, now, future = true), 0.0)
        assertEquals(Centuries.MOST, Centuries.pace(20_000L, Future.endOfStretchMs(20), future = true), 0.0)
        // For whoever is after a year it is no faster than that; for whoever is after the end of them, three times as fast.
        assertEquals(Centuries.BRISK, Centuries.pace(5_900L, now, future = true), 0.0)
        assertEquals(Centuries.MOST, Centuries.pace(9_000L, now, future = true), 0.0)
        // No jerk: from one year to the next the pace changes by no more than a fifteenth.
        var was = Centuries.pace(20_000L, Future.STARTS_MS - 200 * year, true)
        for (y in -199..1600) {
            val pace = Centuries.pace(20_000L, Future.STARTS_MS + y * year, true)
            assertTrue("a jerk ${y} years past 3000: $was to $pace", Math.abs(pace - was) <= was / 15 + 0.5)
            was = pace
        }
    }

    // ------------------------------------------------------------- with a finger

    private fun idle(ms: Long, sky: ClockView? = null) {
        var left = ms
        while (left > 0) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(16L, left)))
            sky?.drawn()
            left -= 16
        }
    }

    /** One glass for all the frames: a phone's worth of pixels for each would be the machine's memory in a minute. */
    private var glass: Bitmap? = null

    private fun ClockView.drawn(): Bitmap {
        val map = glass?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { glass = it }
        map.eraseColor(0)
        draw(Canvas(map))
        return map
    }

    private var downAt = 0L

    private fun ClockView.touch(action: Int, x: Float, y: Float) {
        val at = android.os.SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downAt = at
        val e = MotionEvent.obtain(downAt, at, action, x, y, 0)
        dispatchTouchEvent(e)
        e.recycle()
    }

    /** The middle of the arrow on, or back, as it is on the glass. */
    private fun ClockView.arrow(on: Boolean): Pair<Float, Float> =
        arrowsForTest().let { if (on) it.second else it.first }.let { it.centerX() to it.centerY() }

    private fun ClockView.tap(at: Pair<Float, Float>, forMs: Long = 48) {
        touch(MotionEvent.ACTION_DOWN, at.first, at.second)
        idle(forMs, this)
        touch(MotionEvent.ACTION_UP, at.first, at.second)
    }

    private fun ClockView.year() = AstroCalendar.dateAt(orreryMsForTest(), 3_600_000).year

    /** The card with the solar system on it, come in to the year's calendar. */
    private fun onTheSky(then: (ClockView) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            idle(100)
            app.goToForTest(Card.CALENDAR)
            val sky = app.orreryCardForTest()!!
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 300)
            sky.drawn()
            assertEquals("not at the year's calendar", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
            then(sky)
        }
    }

    private fun shoot(sky: ClockView, name: String) {
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { sky.drawn().compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name")
    }

    /**
     * From today, touch by touch: the centuries to the year three thousand,
     * and then a work at every one, each told of by its name and who
     * imagined it; seen whole on the way, and home at the calendar again.
     */
    @Test
    fun `touch by touch to the year three thousand, and a work at every touch after`() = onTheSky { sky ->
        shoot(sky, "centuries-today")
        val turns = ArrayList<Int>()
        repeat(10) {
            sky.tap(sky.arrow(on = true))
            idle(1_600, sky)
            turns += sky.year()
        }
        assertEquals((2100..3000 step 100).toList(), turns)
        assertEquals("the whole system is not seen", 1f, sky.orreryZoomForTest(), 0f)
        assertEquals("something told of before there is anything", null, sky.markBubbleForTest())
        for (stage in Future.Stage.entries) {
            sky.tap(sky.arrow(on = true))
            idle(1_600, sky)
            assertEquals("${3100 + 100 * stage.ordinal} · " + context.getString(FutureDial.creditOf(stage)), sky.markBubbleForTest())
            if (stage.ordinal in listOf(0, 1, 2, 5, 7, 11, 12)) shoot(sky, "centuries-work-${stage.ordinal + 1}")
        }
        assertEquals(4300, sky.year())
        // The Sun is the way home, and home is the calendar.
        sky.tap(sky.width / 2f to sky.height / 2f)
        idle(2_400, sky)
        assertEquals(2026, sky.year())
        assertEquals("not at the year's calendar again", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
    }

    /** Five quick touches are five centuries: each counts from where the last is going, and none is lost to a double tap. */
    @Test
    fun `quick touches add up`() = onTheSky { sky ->
        repeat(5) {
            sky.tap(sky.arrow(on = true), forMs = 32)
            idle(48, sky)
        }
        assertEquals("on its way to", 2500, AstroCalendar.dateAt(sky.orreryTargetForTest(), 3_600_000).year)
        idle(1_600, sky)
        assertEquals(2500, sky.year())
        sky.tap(sky.arrow(on = false), forMs = 32)
        idle(48, sky)
        sky.tap(sky.arrow(on = false), forMs = 32)
        idle(1_600, sky)
        assertEquals(2300, sky.year())
    }

    /** And the date, pressed twice quickly, goes on to the second thing the sky does and not the first. */
    @Test
    fun `the date pressed twice is twice`() = onTheSky { sky ->
        val row = sky.dateRowForTest()
        val date = row.centerX() to row.centerY()
        sky.tap(date, forMs = 32)
        val first = sky.orreryTargetForTest()
        assertTrue("the date waits to see whether it is one tap or two", first > now)
        idle(48, sky)
        sky.tap(date, forMs = 32)
        val second = sky.orreryTargetForTest()
        assertTrue("the second press was lost", second > first)
        // Not again when the tap is at last sure to have been one.
        idle(600, sky)
        assertEquals("pressed once more by itself", second, sky.orreryTargetForTest())
    }

    /** Held, the centuries run for as long as it is held, and stop where they are when it is let go. */
    @Test
    fun `an arrow held runs the centuries until it is let go`() = onTheSky { sky ->
        val (x, y) = sky.arrow(on = true)
        sky.touch(MotionEvent.ACTION_DOWN, x, y)
        idle(Centuries.HOLD_MS - 50, sky)
        assertEquals("off before it was held", 0, sky.runningWayForTest())
        assertEquals(now, sky.orreryMsForTest())
        var ms = 0L
        val seen = ArrayList<Int>()
        while (sky.year() < 3000 && ms < 20_000) {
            idle(16, sky)
            ms += 16
            seen += sky.year()
        }
        println("MEASURE held from today to the year 3000: %.2f s, %d frames".format(ms / 1000.0, seen.size))
        assertEquals(1, sky.runningWayForTest())
        assertTrue("the year 3000 is $ms ms away", ms in 3_000L..9_000L)
        for ((a, b) in seen.zipWithNext()) assertTrue("the years ran back: $a, $b", b >= a)
        // A finger that wanders is still holding it.
        sky.touch(MotionEvent.ACTION_MOVE, x - 300f, y - 200f)
        idle(200, sky)
        assertEquals("let go by a finger that wandered", 1, sky.runningWayForTest())
        shoot(sky, "centuries-running")
        sky.touch(MotionEvent.ACTION_UP, x - 300f, y - 200f)
        val left = sky.orreryMsForTest()
        idle(1_600, sky)
        assertEquals("it went on after it was let go", left, sky.orreryMsForTest())
        assertEquals(0, sky.runningWayForTest())
        assertEquals("letting go was taken for a touch", left, sky.orreryTargetForTest())
        // And the other way, back past now to where the sky was nearly empty, and to the end of the count:
        // past which there is another, of all there was before it — see [DeepSkyTest].
        val (bx, by) = sky.arrow(on = false)
        sky.touch(MotionEvent.ACTION_DOWN, bx, by)
        ms = 0L
        while (!sky.inDeepTime() && ms < 40_000) {
            idle(16, sky)
            ms += 16
        }
        println("MEASURE held back from the year 3000: to the first of the centuries in %.1f s".format(ms / 1000.0))
        assertTrue("$ms ms to the first of them", ms < 16_000L)
        idle(900, sky)
        sky.touch(MotionEvent.ACTION_UP, bx, by)
        idle(1_600, sky)
        assertEquals("not past the beginning of it", -1.0, sky.deepForTest().road.at(), 0.0)
        sky.tap(sky.arrow(on = true))
        idle(1_600, sky)
        assertFalse(sky.inDeepTime())
        val end = Centuries.turnMs(Centuries.FIRST_YEAR, 3_600_000)
        assertEquals("not at the beginning of the count", end.toDouble(), sky.orreryMsForTest().toDouble(), day.toDouble())
        assertTrue("no way on from the beginning", sky.arrowsForTest().second.width() > 0f)
        assertTrue("there is a date before there was writing", sky.dateRowForTest().isEmpty)
        sky.tap(sky.arrow(on = true))
        idle(1_600, sky)
        assertEquals("no way back from before writing", Centuries.FIRST_YEAR + 100, sky.year())
    }

    /** A finger that goes off sideways was a swipe: no century, and no running. */
    @Test
    fun `a finger that goes off is not a touch`() = onTheSky { sky ->
        for (at in listOf(sky.arrow(on = true), sky.arrow(on = false), sky.dateRowForTest().let { it.centerX() to it.centerY() })) {
            sky.touch(MotionEvent.ACTION_DOWN, at.first, at.second)
            idle(48, sky)
            sky.touch(MotionEvent.ACTION_MOVE, at.first - 120f, at.second)
            idle(600, sky)
            sky.touch(MotionEvent.ACTION_UP, at.first - 120f, at.second)
            idle(600, sky)
            assertEquals("it went somewhere", now, sky.orreryTargetForTest())
        }
        // Nor one taken away from it, as the pager takes a swipe.
        val (x, y) = sky.arrow(on = true)
        sky.touch(MotionEvent.ACTION_DOWN, x, y)
        idle(Centuries.HOLD_MS + 200, sky)
        assertEquals(1, sky.runningWayForTest())
        sky.touch(MotionEvent.ACTION_CANCEL, x, y)
        assertEquals("still running with no finger on it", 0, sky.runningWayForTest())
    }

    /**
     * While the centuries go by nothing is said of a day, and no line is
     * drawn through planets that stand in one for a sixtieth of a second:
     * those are of a day, and a frame is weeks and then years.
     *
     * But which year it is is said, where the date does not say it in our
     * figures: "que entiendan la fecha". Here that is before 1600.
     */
    @Test
    fun `on the run nothing is said of a day`() = onTheSky { sky ->
        sky.nudgeOrreryForTest(AstroCalendar.msOf(1400, 3, 1) - sky.orreryMsForTest())
        sky.drawn()
        assertTrue("there is nothing to say at rest", sky.captionsForTest().second != null)
        sky.nudgeOrreryForTest(AstroCalendar.msOf(1640, 3, 1) - sky.orreryMsForTest())
        sky.drawn()
        val (x, y) = sky.arrow(on = false)
        sky.touch(MotionEvent.ACTION_DOWN, x, y)
        idle(Centuries.HOLD_MS + 100, sky)
        var lines = 0
        var figures = 0
        var said = 0
        repeat(120) {
            idle(16, sky)
            assertEquals("not on the run", -1, sky.runningWayForTest())
            if (sky.orreryAligned().isNotEmpty()) lines++
            assertEquals("a line through planets in passing", emptyList<Orrery.Body>(), sky.inLineForTest())
            val year = AstroCalendar.dateAt(sky.orreryMsForTest(), java.util.TimeZone.getDefault().getOffset(sky.orreryMsForTest())).year
            assertEquals("said in passing in $year", null to (if (year >= 1600) null else "AD $year"), sky.captionsForTest())
            if (year >= 1600) figures++ else said++
        }
        sky.touch(MotionEvent.ACTION_UP, x, y)
        assertTrue("there was never a line to leave out", lines > 0)
        assertTrue("it went by $figures frames of one and $said of the other", figures > 10 && said > 10)
    }

    /** And so it is in every century before that: the year alone while it goes by, and the day of it again when it is let go. */
    @Test
    fun `the year is said while the centuries go by`() = onTheSky { sky ->
        for ((year, said) in listOf(200 to "AD ", -1249 to " BC", -3100 to " BC", -3700 to " BC")) {
            sky.nudgeOrreryForTest(AstroCalendar.msOf(year, 3, 1) - sky.orreryMsForTest())
            sky.drawn()
            assertTrue("at rest in $year it says ${sky.captionsForTest()}", "Mar" in sky.captionsForTest().second!!)
            val (x, y) = sky.arrow(on = false)
            sky.touch(MotionEvent.ACTION_DOWN, x, y)
            idle(Centuries.HOLD_MS + 1200, sky)
            repeat(3) {
                idle(16, sky)
                val now = AstroCalendar.dateAt(sky.orreryMsForTest(), java.util.TimeZone.getDefault().getOffset(sky.orreryMsForTest())).year
                assertEquals(null to (if (now > 0) "AD $now" else "${1 - now} BC"), sky.captionsForTest())
                assertTrue("from $year it is in $now", said in sky.captionsForTest().second!!)
            }
            sky.touch(MotionEvent.ACTION_UP, x, y)
            idle(400, sky)
            assertTrue("let go it says ${sky.captionsForTest()}", sky.captionsForTest().second!!.endsWith(", Julian"))
        }
    }

    /**
     * A frame is of one instant however long it takes to draw: at years to
     * a frame a millisecond is a month, and the Moon stood round an Earth
     * that had gone on.
     */
    @Test
    fun `a frame that takes long to draw is of one instant`() = onTheSky { sky ->
        val (x, y) = sky.arrow(on = true)
        sky.touch(MotionEvent.ACTION_DOWN, x, y)
        idle(Centuries.HOLD_MS + 2000, sky)
        val asked = ArrayList<Long>()
        val slow = object : Canvas(Bitmap.createBitmap(sky.width, sky.height, Bitmap.Config.ARGB_8888)) {
            override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: android.graphics.Paint) {
                super.drawCircle(cx, cy, radius, paint)
                android.os.SystemClock.sleep(3)
                asked += sky.orreryMsForTest()
            }
        }
        val before = sky.orreryMsForTest()
        sky.draw(slow)
        sky.touch(MotionEvent.ACTION_UP, x, y)
        assertTrue("nothing round was drawn", asked.size > 8)
        assertEquals("one frame was of ${asked.distinct().size} instants", listOf(before), asked.distinct())
        assertTrue("it had stopped", sky.orreryMsForTest() > before)
    }

    /**
     * The arrows stand where they are whatever the date is written in, the
     * width of a fingertip and more, on the glass and clear of what is
     * written: a century's figures are as wide as they are.
     */
    @Test
    fun `the arrows stand still, and nothing is written on them`() = onTheSky { sky ->
        val first = sky.arrowsForTest()
        val dp = context.resources.displayMetrics.density
        for (it in listOf(first.first, first.second)) {
            assertTrue("$it is off the glass", it.left >= 0f && it.right <= sky.width && it.top >= 0f && it.bottom <= sky.height)
            assertTrue("$it is no fingertip: %.0f by %.0f dp".format(it.width() / dp, it.height() / dp), it.width() >= 48 * dp && it.height() >= 48 * dp)
        }
        // From before writing to after it: wedges, Egypt, Rome with the
        // longest of its years, print, the lit bars, the phone's, and glyphs.
        for ((y, m, d) in listOf(
            Triple(-3900, 1, 1), Triple(-3200, 12, 28), Triple(-1500, 12, 28), Triple(1388, 12, 28), Triple(1588, 12, 28),
            Triple(1750, 12, 28), Triple(1985, 12, 28), Triple(2026, 12, 28), Triple(3444, 12, 28)
        )) {
            sky.nudgeOrreryForTest(AstroCalendar.msOf(y, m, d) + day / 2 - sky.orreryMsForTest())
            val map = sky.drawn()
            assertEquals("the arrows moved in $y", first, sky.arrowsForTest())
            // Whatever is drawn by an arrow is the arrow: past the mark
            // itself there is nothing in all of its room.
            val back = first.first
            val on = first.second
            val ground = map.getPixel(2, back.centerY().toInt())
            fun bare(x: Int) = (back.top.toInt() + 1 until back.bottom.toInt() - 1).all { map.getPixel(x, it) == ground }
            var x = back.centerX().toInt()
            while (!bare(x)) x++
            assertTrue("in $y something is written in the arrow back's room", (x..back.right.toInt()).all { bare(it) })
            x = on.centerX().toInt()
            while (!bare(x)) x--
            assertTrue("in $y something is written in the arrow on's room", (on.left.toInt() + 1..x).all { bare(it) })
            assertFalse("no arrow back in $y", (back.left.toInt()..back.right.toInt()).all { bare(it) })
            assertFalse("no arrow on in $y", (on.left.toInt()..on.right.toInt() - 1).all { bare(it) })
        }
    }

    /**
     * "Dichas flechas, ¿son dos líneas solapadas? Me da la sensación de que
     * la punta es algo más luminosa, pero puede ser cosa mía." They were
     * two, half let through each, and the point was where both were. One
     * stroke is as light at its point as along it.
     */
    @Test
    fun `an arrow is no lighter at its point`() = onTheSky { sky ->
        val map = sky.drawn()
        for (room in sky.arrowsForTest().let { listOf(it.first, it.second) }) {
            val seen = ArrayList<Int>()
            for (y in room.top.toInt() + 1 until room.bottom.toInt() - 1) for (x in room.left.toInt() + 1 until room.right.toInt() - 1) seen += map.getPixel(x, y)
            // Whatever there is behind it, dark or light, is most of the
            // room it has; and how strong the arrow is is how far from that.
            val ground = seen.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
            fun part(p: Int, of: Int) = (p shr of and 0xFF) * (p ushr 24) / 255
            val far = seen.map { p -> intArrayOf(16, 8, 0).maxOf { kotlin.math.abs(part(p, it) - part(ground, it)) } }
            val most = far.max()
            // Its own light is what most of it has, its edges aside.
            val stroke = far.filter { it > most / 3 }.groupingBy { it }.eachCount().maxByOrNull { it.value }!!
            println("MEASURE an arrow: ${stroke.value} points of its stroke at ${stroke.key} from the ${"%08x".format(ground)} behind it, and the strongest of it at $most")
            assertTrue("no arrow to look at", stroke.key > 60 && stroke.value > 100)
            assertTrue("stronger at its point: $most, on a stroke of ${stroke.key}", most <= stroke.key + 4)
        }
    }

    /** With the future off the date past three thousand is a date like any other: on to what the sky does next. */
    @Test
    fun `with the future off, the date goes on to what the sky does next`() {
        prefs.edit().putBoolean(Prefs.ORRERY_FUTURE, false).commit()
        onTheSky { sky ->
            repeat(11) { sky.tap(sky.arrow(on = true), forMs = 32); idle(48, sky) }
            idle(1_600, sky)
            assertEquals(3100, sky.year())
            assertEquals("told of though it is off", null, sky.markBubbleForTest())
            val from = sky.orreryTargetForTest()
            val row = sky.dateRowForTest()
            sky.tap(row.centerX() to row.centerY())
            val went = (sky.orreryTargetForTest() - from) / day
            assertTrue("the date went on $went days", went in 1..40)
        }
        prefs.edit().putBoolean(Prefs.ORRERY_FUTURE, true).commit()
        onTheSky { sky ->
            repeat(11) { sky.tap(sky.arrow(on = true), forMs = 32); idle(48, sky) }
            idle(1_600, sky)
            val row = sky.dateRowForTest()
            sky.tap(row.centerX() to row.centerY())
            idle(1_600, sky)
            assertEquals("the date does not go on to the next work", 3200, sky.year())
        }
    }
}
