package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import java.time.Duration
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor

/**
 * All of time on the planetarium's card, with a finger: past the last of the
 * centuries, by the ring round it and back home — see [DeepSky].
 *
 * "Llegar hasta el nacimiento del universo… y sería un buen toque que al
 * llegar al final o al principio se reiniciara."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeepSkyTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val now = AstroCalendar.msOf(2026, 12, 29) + 11 * 3_600_000L

    @Before
    fun theGlobe() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        PhoneZone.move("Europe/Madrid")
        TimeKeeper.standingAtForTest = now
        MainActivity.allOfTimeAsked = false
    }

    @After
    fun clean() {
        PhoneZone.goHome()
        TimeKeeper.standingAtForTest = null
        MainActivity.allOfTimeAsked = false
        prefs.edit().clear().commit()
    }

    private fun idle(ms: Long, sky: ClockView? = null) {
        var left = ms
        while (left > 0) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(16L, left)))
            sky?.drawn()
            left -= 16
        }
    }

    private var glass: Bitmap? = null

    private fun ClockView.drawn(): Bitmap {
        val map = glass?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { glass = it }
        map.eraseColor(0)
        draw(Canvas(map))
        return map
    }

    private var downAt = 0L

    private fun ClockView.touch(action: Int, at: Spot) {
        val time = android.os.SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downAt = time
        val e = MotionEvent.obtain(downAt, time, action, at.x, at.y, 0)
        dispatchTouchEvent(e)
        e.recycle()
    }

    private fun ClockView.tap(at: Spot) {
        touch(MotionEvent.ACTION_DOWN, at)
        idle(48, this)
        touch(MotionEvent.ACTION_UP, at)
    }

    private fun ClockView.place() = deepForTest().road.at()
    private fun ClockView.year() = AstroCalendar.dateAt(orreryMsForTest(), 3_600_000).year
    private fun ClockView.middle() = Spot(width / 2f, height / 2f)

    private fun onTheSky(then: (ClockView) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(100)
            c.get().goToForTest(Card.CALENDAR)
            val sky = c.get().orreryCardForTest()!!
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 300)
            sky.drawn()
            assertEquals("not at the year's calendar", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
            then(sky)
        }
    }

    /** At the turn of the first of its centuries, or of the last. */
    private fun ClockView.atTheEnd(way: Int) {
        val year = if (way < 0) Centuries.FIRST_YEAR else Centuries.LAST_YEAR
        standOff(Centuries.turnMs(year, TimeZone.getDefault().getOffset(now)) - now)
        idle(64, this)
        assertEquals(year, year())
        assertFalse(inDeepTime())
    }

    // ----------------------------------------------------------- by the arrows

    /** One more touch than there are centuries, and it is in all of time; and back again it is where it was. */
    @Test
    fun `past the last of the centuries an arrow goes on`() = onTheSky { sky ->
        for (way in intArrayOf(-1, 1)) {
            sky.atTheEnd(way)
            sky.tap(sky.spotOfArrow(on = way > 0))
            idle(2_000, sky)
            assertTrue("it did not go on", sky.inDeepTime())
            assertEquals(way.toDouble(), sky.place(), 0.0)
            assertEquals("the calendar has gone from its end", if (way < 0) Centuries.FIRST_YEAR else Centuries.LAST_YEAR, sky.year())
            // Three quick ones add up.
            repeat(3) {
                sky.tap(sky.spotOfArrow(on = way > 0))
                idle(32, sky)
            }
            assertEquals(4.0 * way, sky.deepForTest().road.goesTo(), 0.0)
            idle(3_200, sky)
            assertEquals(4.0 * way, sky.place(), 0.0)
            repeat(4) {
                sky.tap(sky.spotOfArrow(on = way < 0))
                idle(32, sky)
            }
            idle(4_000, sky)
            assertFalse("not back in the calendar", sky.inDeepTime())
            assertEquals(if (way < 0) Centuries.FIRST_YEAR else Centuries.LAST_YEAR, sky.year())
            sky.tap(sky.spotOfArrow(on = way < 0))
            idle(1_600, sky)
            assertEquals("and on through its centuries", if (way < 0) Centuries.FIRST_YEAR + 100 else Centuries.LAST_YEAR - 100, sky.year())
        }
    }

    /**
     * An arrow held goes from the centuries into all of time, over the
     * beginning of it to the end, and back in to the centuries by the other
     * side: "al llegar al final o al principio, se reiniciara".
     */
    @Test
    fun `held it goes all the way round`() = onTheSky { sky ->
        sky.atTheEnd(-1)
        sky.standOff(Centuries.turnMs(Centuries.FIRST_YEAR + 100, 3_600_000) - now)
        idle(64, sky)
        val back = sky.spotOfArrow(on = false)
        sky.touch(MotionEvent.ACTION_DOWN, back)
        val by = ArrayList<Int>()
        var ms = 0L
        var white = false
        var black = false
        while (ms < 60_000 && !(by.contains(1) && !sky.inDeepTime())) {
            idle(16, sky)
            ms += 16
            assertEquals("it stopped by itself at ${sky.place()}", -1, if (ms > 500) sky.runningWayForTest() else -1)
            if (!sky.inDeepTime()) continue
            val place = floor(sky.place() + 0.5).toInt().let { if (it == 13) -18 else it }
            if (by.lastOrNull() != place) by += place
            if (abs(sky.place() + 18) < 0.05) white = white || brightness(glass!!, sky) > 0.9f
            if (abs(sky.place() - 12) < 0.05) black = black || brightness(glass!!, sky) < 0.03f
        }
        println("MEASURE all of time by an arrow held: %.1f s".format(ms / 1000.0))
        assertEquals("what it went by", (0 downTo -18) + (12 downTo 0), by.let { if (it.first() == 0) it else listOf(0) + it }.let { if (it.last() == 0) it else it + 0 })
        assertTrue("it does not begin in white", white)
        assertTrue("nor end in black", black)
        // And on through the centuries, from the far end of them.
        idle(700, sky)
        assertFalse(sky.inDeepTime())
        assertTrue("it is at ${sky.year()}", sky.year() in 9_000 until Centuries.LAST_YEAR)
        assertEquals(-1, sky.runningWayForTest())
        sky.touch(MotionEvent.ACTION_UP, back)
        val left = sky.year()
        idle(1_000, sky)
        assertEquals("it went on after it was let go", left, sky.year())
    }

    /** How light the middle of the sky is, nought to one. */
    private fun brightness(map: Bitmap, sky: ClockView): Float {
        var sum = 0
        for (dx in -3..3) for (dy in -3..3) {
            val c = map.getPixel(sky.width / 2 + dx * 17, sky.height / 2 + dy * 17)
            sum += (c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)
        }
        return sum / (49f * 765f)
    }

    /** Let go of between two of them it settles on one, and what happens there happens; and then it asks for no more frames. */
    @Test
    fun `let go it comes to rest on one of them, and rests`() = onTheSky { sky ->
        sky.atTheEnd(-1)
        val back = sky.spotOfArrow(on = false)
        sky.touch(MotionEvent.ACTION_DOWN, back)
        idle(2_600, sky)
        sky.touch(MotionEvent.ACTION_UP, back)
        idle(1_800, sky)
        val at = sky.place()
        assertEquals("between two", floor(at), at, 0.0)
        assertTrue("no further than $at", at <= -2.0)
        assertTrue("nothing happens there", sky.deepForTest().asksForFrames())
        idle(DeepDial.EVENT_MS.toLong() + 400, sky)
        assertFalse("it never comes to rest", sky.deepForTest().asksForFrames())
        assertEquals(at, sky.place(), 0.0)
        shadowOf(sky as View).clearWasInvalidated()
        idle(400)
        assertFalse("something draws it over and over", shadowOf(sky as View).wasInvalidated())
        // Touched, it is told again.
        sky.tap(sky.spotOnTheRing(0).let { Spot(it.x, it.y + sky.currentDialRadius() * 0.3f) })
        idle(450, sky)
        assertTrue("it is not told again", sky.deepForTest().asksForFrames())
        assertEquals(at, sky.place(), 0.0)
    }

    /** The date, which there is not, is pressed for the next of them. */
    @Test
    fun `what is written where the date was is pressed for the next`() = onTheSky { sky ->
        sky.standInDeepTime(-6)
        idle(64, sky)
        sky.tap(sky.spotOfDate())
        idle(2_400, sky)
        assertEquals(-5.0, sky.place(), 0.0)
    }

    // ------------------------------------------------------------- by the ring

    /** Touched, the ring is a way to wherever it was touched; carried round, it takes all of time with it. */
    @Test
    fun `the ring round it is all of time`() = onTheSky { sky ->
        // There is no such ring where the calendar is.
        assertFalse(sky.inDeepTime())
        sky.atTheEnd(1)
        sky.tap(sky.spotOfArrow(on = true))
        idle(2_000, sky)
        sky.tap(sky.spotOnTheRing(DeepTime.Station.GIANT.place))
        idle(3_600, sky)
        assertEquals(DeepTime.Station.GIANT.place.toDouble(), sky.place(), 0.0)
        assertEquals("the calendar behind it is not at today", now, sky.orreryMsForTest())
        // Round by the end of it to the beginning.
        sky.touch(MotionEvent.ACTION_DOWN, sky.spotOnTheRing(6))
        for (place in listOf(7, 8, 9, 10, 11, 12, -18, -17, -16)) {
            sky.touch(MotionEvent.ACTION_MOVE, sky.spotOnTheRing(place))
            idle(160, sky)
        }
        assertEquals("it is not under the finger", -16.0, sky.place(), 0.2)
        sky.touch(MotionEvent.ACTION_UP, sky.spotOnTheRing(-16))
        idle(1_500, sky)
        assertEquals(-16.0, sky.place(), 0.0)
        assertNull("a planet came with it", sky.orreryGrabbedForTest())
    }

    /** A finger on the ring is the ring's from the moment it is down, and the pager's anywhere else. */
    @Test
    fun `the page is not turned by a finger on the ring`() {
        var kept = 0
        val page = object : android.widget.FrameLayout(context) {
            override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
                if (disallowIntercept) kept++
                super.requestDisallowInterceptTouchEvent(disallowIntercept)
            }
        }
        val sky = ClockView(context).apply { skyOnly = true }
        page.addView(sky)
        sky.layout(0, 0, 411, 780)
        idle(1_000, sky)
        sky.standInDeepTime(-4)
        idle(64, sky)
        sky.touch(MotionEvent.ACTION_DOWN, Spot(20f, 60f))
        assertEquals("a finger on nothing was kept from the pager", 0, kept)
        sky.touch(MotionEvent.ACTION_CANCEL, Spot(20f, 60f))
        sky.touch(MotionEvent.ACTION_DOWN, sky.spotOnTheRing(-9))
        assertTrue("the pager may have it", kept > 0)
        sky.touch(MotionEvent.ACTION_CANCEL, sky.spotOnTheRing(-9))
        idle(2_000, sky)
        assertEquals("a finger that was taken away was a touch", -4.0, sky.place(), 0.0)
    }

    // -------------------------------------------------------------------- home

    /** The Sun is the way home, by way of all there was, and home is today, at the calendar. */
    @Test
    fun `the Sun brings it home`() = onTheSky { sky ->
        for (from in listOf(-18, 6)) {
            sky.standInDeepTime(from)
            idle(64, sky)
            sky.tap(sky.middle())
            idle(5_400, sky)
            assertFalse("not home from $from", sky.inDeepTime())
            assertEquals(now, sky.orreryMsForTest())
            assertFalse(sky.isWound())
        }
        sky.atTheEnd(-1)
        assertEquals("seen whole", 1f, sky.orreryZoomForTest(), 0f)
        sky.standOff(0L)
        sky.goInDeepTime()
        idle(5_000, sky)
        assertEquals(-18.0, sky.place(), 0.0)
        sky.tap(sky.middle())
        idle(6_400, sky)
        assertEquals("not at the year's calendar again", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
    }

    /** What there was cannot be carried round, knocked down or drawn nearer; and left, it is left. */
    @Test
    fun `nothing of it is to be taken hold of`() = onTheSky { sky ->
        sky.standInDeepTime(-2)
        idle(64, sky)
        val r = sky.currentDialRadius()
        for (body in Orrery.planets) {
            val out = Orrery.ringFraction(body) * DeepDial.ZOOM * r
            for (n in 0 until 12) {
                val angle = n * Math.PI / 6
                val spot = Spot(sky.width / 2f + (out * Math.cos(angle)).toFloat(), sky.height / 2f - (out * Math.sin(angle)).toFloat())
                sky.touch(MotionEvent.ACTION_DOWN, spot)
                sky.touch(MotionEvent.ACTION_MOVE, Spot(spot.x + 30f, spot.y + 30f))
                assertNull("$body was taken hold of", sky.orreryGrabbedForTest())
                sky.touch(MotionEvent.ACTION_CANCEL, spot)
            }
        }
        sky.knockHandsOff()
        idle(100, sky)
        assertFalse("they fell", sky.isDisarranged())
        val zoom = sky.orreryZoomForTest()
        sky.zoomOrrery(1.7f)
        assertEquals(zoom, sky.orreryZoomForTest(), 0f)
        sky.backToNow()
        assertFalse(sky.inDeepTime())
        assertFalse(sky.isWound())
    }

    /** Planets lying in the case are not left in it when the sky goes where there were none, or others. */
    @Test
    fun `what had been knocked down is put back on the way`() = onTheSky { sky ->
        sky.knockHandsOff()
        idle(200, sky)
        assertTrue("nothing fell", sky.isDisarranged())
        sky.goInDeepTime(-5)
        idle(200, sky)
        assertFalse(sky.isDisarranged())
    }

    /** The planets' song is of their own years, and there are none of those there. */
    @Test
    fun `nobody sings there`() = onTheSky { sky ->
        var sung = 0
        sky.standInDeepTime(-9)
        idle(64, sky)
        sky.singers = object : SkySong.Singers {
            override fun ready() = Unit
            override fun sing(part: SkySong.Part) { sung++ }
            override fun rest(holdMs: Long) = Unit
            override fun hush() = Unit
        }
        sky.tap(sky.spotOfArrow(on = true))
        idle(2_000, sky)
        assertEquals(-8.0, sky.place(), 0.0)
        assertEquals(0, sung)
    }

    // -------------------------------------------------------- what is said of it

    /** Read out, it is told as it is written: when, what and the story of it. */
    @Test
    fun `it is said to whoever does not see it`() = onTheSky { sky ->
        sky.standInDeepTime(-5)
        sky.tap(sky.spotOfArrow(on = true))
        idle(2_000, sky)
        val node = sky.createAccessibilityNodeInfo()
        val said = node.contentDescription?.toString() ?: node.text?.toString() ?: ""
        assertTrue("said: $said", said.contains("66 million") && said.contains(context.getString(DeepWords.name(DeepTime.Station.CHICXULUB))))
    }

    /** There is room under the dial for the whole story of every one of them, in both languages. */
    @Test
    @Config(sdk = [33], qualifiers = "w411dp-h891dp-420dpi")
    fun `every story fits under the sky`() = everyStoryFits()

    @Test
    @Config(sdk = [33], qualifiers = "es-rES-w411dp-h891dp-420dpi")
    fun `y en español`() = everyStoryFits()

    private fun everyStoryFits() {
        val r = 495.9f
        val canvas = Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        val sky = DeepSky { 100_000L }
        val under = 1_169f + r * 1.0f + r * 0.13f * 1.35f
        for (station in DeepTime.Station.entries) {
            val at = DeepDial.Moment(station.place.toDouble(), 0.0, station, 9_000f, 1f)
            assertTrue(
                "$station does not fit: ${context.getString(DeepWords.story(station))}",
                sky.drawUnder(canvas, context.resources, 539f, under, 2_100f, r, 1_078f * 0.74f, 1_078f * 0.93f, ClockThemes.SKY, at, 1f)
            )
            assertNotNull(context.getString(DeepWords.name(station)))
            if (station != DeepTime.Station.DARK) assertNotNull("$station has no time", DeepWords.time(context.resources, station.place.toDouble()))
        }
    }

    /** Whether there is room under the sky for all of it, for its name alone or for neither, everything of it is written, and written once: whose the coasts are too. */
    @Test
    @Config(sdk = [33], qualifiers = "es-rES-w411dp-h891dp-420dpi")
    fun `whatever room there is, each thing is written once`() {
        val r = 495.9f
        val under = 1_169f + r * 1.0f + r * 0.13f * 1.35f
        val credited = ArrayList<DeepTime.Station>()
        for (station in DeepTime.Station.entries) for (floor in listOf(2_100f, under + r * 0.2f, under + r * 0.05f)) {
            val said = ArrayList<String>()
            val canvas = object : Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)) {
                override fun drawText(text: String, x: Float, y: Float, paint: android.graphics.Paint) {
                    if (paint.alpha > 0) said += text
                }
            }
            val sky = DeepSky { 5_000L }
            val at = DeepDial.Moment(station.place.toDouble(), 0.0, station, 9_000f, 1f)
            val all = sky.drawUnder(canvas, context.resources, 539f, under, floor, r, 1_078f * 0.74f, 1_078f * 0.93f, ClockThemes.SKY, at, 1f)
            if (!all) sky.drawOver(canvas, context.resources, 539f, 1_169f, r, ClockThemes.SKY, at, 1f, above = true)
            val written = said.joinToString(" ")
            val credit = DeepWords.credit(station)?.let { context.getString(it) }
            if (credit != null && credit in written) credited += station
            for (what in listOfNotNull(
                DeepWords.time(context.resources, station.place.toDouble()), context.getString(DeepWords.name(station)),
                context.getString(DeepWords.story(station)), credit
            )) assertEquals("«$what» of $station, with the floor at $floor, in: $written", 1, written.split(what).size - 1)
        }
        assertEquals("the Earth somebody else drew is not said to be", listOf("ANIMALS", "CHICXULUB"), credited.map { it.name }.distinct().sorted())
        assertEquals(6, credited.size)
    }

    /** By night the white of the beginning is not a lamp in anybody's eyes. */
    @Test
    fun `the white of it goes down with the dial at night`() {
        val face = android.graphics.Path().apply { addCircle(100f, 100f, 100f, android.graphics.Path.Direction.CW) }
        fun middle(theme: ClockTheme): Int {
            val map = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
            DeepDial.draw(Canvas(map), context.resources, 100f, 100f, 100f, theme, face, 1f, DeepDial.Moment(-18.0)) { 0.0 }
            return map.getPixel(100, 100) and 0xFF
        }
        assertEquals(255, middle(ClockThemes.SKY))
        assertTrue("as white as by day: ${middle(ClockThemes.dim(ClockThemes.SKY))}", middle(ClockThemes.dim(ClockThemes.SKY)) < 100)
    }

    // ------------------------------------------------------ from the settings

    /** The row that goes there, on the face that has the planets and no other. */
    @Test
    fun `asked for in the settings, the sky sets out for the beginning`() {
        for (face in Face.entries) assertEquals("$face", face == Face.HEMISPHERE, FaceOptions.shows(face, Prefs.ALL_OF_TIME))
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(200)
            val sky = c.get().orreryCardForTest()!!
            assertFalse(sky.inDeepTime())
            MainActivity.allOfTimeAsked = true
            idle(1_000)
            assertFalse("asked for twice", MainActivity.allOfTimeAsked)
            assertEquals(Card.CALENDAR, c.get().showingCardForTest())
            idle(5_600, sky)
            assertEquals(-18.0, sky.place(), 0.0)
        }
    }

    // ------------------------------------------------------ what a hand feels

    /** One of them gone by is one tick, whichever way it is gone by, as it is reached and not as it is left. */
    @Test
    fun `each is felt as it is come to`() {
        for (way in intArrayOf(-1, 1)) {
            var clock = 1_000L
            val deep = DeepSky { clock }
            deep.road.run(way)
            val felt = ArrayList<Double>()
            repeat(500) {
                clock += 16
                deep.moment()
                if (deep.goneBy()) felt += deep.road.at()
            }
            assertTrue("hardly any", felt.size > 6)
            for ((n, at) in felt.withIndex()) {
                val meant = way * (n + 1.0)
                assertEquals("felt at $at", meant, at, 0.06)
                assertTrue("before it was there", (at - meant) * way >= -1e-6)
            }
        }
    }
}
