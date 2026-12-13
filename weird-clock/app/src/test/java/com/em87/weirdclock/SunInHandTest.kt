package com.em87.weirdclock

import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The sun carried round the world from over you.
 *
 * "Vista nueva «Sobre ti, quieta»… Sin probarlo espero que se pueda girar
 * el sol alrededor de la tierra a modo interactivo." From over you the
 * ground stands still and the sun goes round it once a day, so the sun's
 * mark is what a finger takes hold of: carried round the rim, the clock
 * is wound to wherever that puts the sun, the day and the night going
 * with it, and let go it goes home to now — as the moon's mark does on
 * the views down a pole.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SunInHandTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 1000

    private fun utc(year: Int, month: Int, day: Int, hour: Int): Long =
        java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(year, month, day, hour, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun overYou(lat: Double, lon: Double, at: Long): HemisphereView = HemisphereView(context).apply {
        theme = ClockThemes.MIDNIGHT
        view = Hemisphere.View.HERE
        latitude = lat
        longitude = lon
        located = true
        showSun = true
        showMoon = false
        atMs = at
        measure(
            View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, side, side)
    }

    private fun touch(v: HemisphereView, action: Int, x: Float, y: Float) {
        val at = android.os.SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(at, at, action, x, y, 0)
        v.onTouchEvent(e)
        e.recycle()
    }

    /** The point [degrees] further round the middle than ([x], [y]), anticlockwise. */
    private fun round(x: Float, y: Float, degrees: Double): Pair<Float, Float> {
        val c = side / 2f
        val radius = hypot(x - c, y - c)
        val angle = atan2((c - y).toDouble(), (x - c).toDouble()) + Math.toRadians(degrees)
        return (c + radius * cos(angle).toFloat()) to (c - radius * sin(angle).toFloat())
    }

    private fun carry(v: HemisphereView, x: Float, y: Float, degrees: Double): Pair<Float, Float> {
        val steps = abs(degrees).toInt().coerceAtLeast(1)
        var last = x to y
        for (i in 1..steps) {
            last = round(x, y, degrees * i / steps)
            touch(v, MotionEvent.ACTION_MOVE, last.first, last.second)
        }
        return last
    }

    /**
     * Madrid in November: the sun goes round clockwise, east to south to
     * west, and carried a quarter of the way round it is under the finger
     * and the clock is some hours on. From the tropics in June it goes the
     * other way, north of you at noon, and the mark still goes where it is
     * carried.
     */
    @Test
    fun `the sun goes where it is carried, and the clock with it`() {
        // The hours are worked out apart from the app, from the sun's
        // azimuth followed minute by minute from the start until it has
        // gone round by what the finger carried it (Meeus' low-precision
        // sun): a quarter turn clockwise in Madrid is a morning and an
        // afternoon gone; in Dakar the sun is nearly as far east as it
        // gets, and seventy degrees on is noon, when it stands due north.
        // Dakar is also where carrying it back in time could find it: the
        // same bearing comes round in the night, 8.74 hours back. And in
        // the afternoon there, carried back towards the north, the sun is
        // where it was 1.36 hours before — not where it will be again on
        // its way back from the west at night, 8.21 hours on.
        data class Case(val what: String, val lat: Double, val lon: Double, val at: Long, val degrees: Double, val hours: Double)
        for (case in listOf(
            Case("Madrid in November", 40.42, -3.70, utc(2026, java.util.Calendar.NOVEMBER, 22, 9), -90.0, 6.208),
            Case("Madrid in November, the other way", 40.42, -3.70, utc(2026, java.util.Calendar.NOVEMBER, 22, 9), 60.0, -5.963),
            Case("Dakar in June", 14.69, -17.44, utc(2026, java.util.Calendar.JUNE, 21, 10), 70.0, 3.178),
            Case("Dakar in a June afternoon, carried back", 14.69, -17.44, utc(2026, java.util.Calendar.JUNE, 21, 15) + 150_000L, -30.0, -1.360)
        )) {
            val v = overYou(case.lat, case.lon, case.at)
            val mark = v.sunMarkForTest()
            // Taken a little way round from its middle, as a finger does.
            val (gx, gy) = round(mark.x, mark.y, 2.0)
            touch(v, MotionEvent.ACTION_DOWN, gx, gy)
            assertTrue("${case.what}: the sun was not taken hold of", v.sunHeldForTest())
            assertEquals("${case.what}: taking hold of the sun moved the clock", 0L, v.woundForTest())
            val finger = carry(v, gx, gy, case.degrees)
            // Where the mark should be: as far round from the finger as it was taken.
            val now = v.sunMarkForTest()
            val (wx, wy) = round(finger.first, finger.second, -2.0)
            val off = hypot(now.x - wx, now.y - wy)
            println("MEASURE ${case.what}: carried %.0f degrees, the clock %+.2f h, the mark %.1f px from the finger".format(
                case.degrees, v.woundForTest() / 3_600_000.0, off
            ))
            assertTrue("${case.what}: the sun is not under the finger that carries it", off < 2f)
            assertEquals("${case.what}: the clock is not where the sun is", case.hours, v.woundForTest() / 3_600_000.0, 0.02)
            touch(v, MotionEvent.ACTION_UP, finger.first, finger.second)
            assertFalse("${case.what}: the sun is still held", v.sunHeldForTest())
            assertTrue(
                "${case.what}: let go, the clock does not go home",
                v.spinningForTest() || v.glidingForTest() || v.woundForTest() == 0L
            )
        }
    }

    /**
     * A finger does not always crawl: flicked a quarter of the way round
     * in one movement, the sun is under it all the same, and the clock is
     * where it would have been had it been carried there slowly. Flicked a
     * third of the way, the point opposite the finger is nearer in time
     * than the finger is — the sun was there under six hours ago — and
     * the sun still goes to the finger, nine hours on.
     */
    @Test
    fun `flicked round in one movement, the sun lands under the finger`() {
        data class Case(val what: String, val lat: Double, val lon: Double, val at: Long, val degrees: Double, val hours: Double)
        for (case in listOf(
            Case("Madrid in November", 40.42, -3.70, utc(2026, java.util.Calendar.NOVEMBER, 22, 9), -90.0, 6.208),
            Case("Madrid in November, a third of the way", 40.42, -3.70, utc(2026, java.util.Calendar.NOVEMBER, 22, 9), -120.0, 9.210),
            Case("Dakar in June", 14.69, -17.44, utc(2026, java.util.Calendar.JUNE, 21, 10), 70.0, 3.178)
        )) {
            val v = overYou(case.lat, case.lon, case.at)
            val mark = v.sunMarkForTest()
            touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
            val (fx, fy) = round(mark.x, mark.y, case.degrees)
            touch(v, MotionEvent.ACTION_MOVE, fx, fy)
            val now = v.sunMarkForTest()
            val off = hypot(now.x - fx, now.y - fy)
            println("MEASURE ${case.what}, flicked %.0f degrees at once: the clock %+.3f h, the mark %.1f px from the finger".format(
                case.degrees, v.woundForTest() / 3_600_000.0, off
            ))
            assertTrue("${case.what}: flicked, the sun is not under the finger", off < 2f)
            assertEquals("${case.what}: flicked, the clock is not where the sun is", case.hours, v.woundForTest() / 3_600_000.0, 0.02)
        }
    }

    /**
     * From Dakar in June the sun does not go round you: north of you at
     * noon, it swings out to the east-north-east in the morning and back,
     * and out to the west-north-west in the afternoon. Carried on past
     * its farthest east, it waits there — the clock at the moment it
     * turns — until the finger comes back to it; then it goes with the
     * finger again. Flicked past at once, the same; and past its farthest
     * west, ahead of the clock in the afternoon, the same again.
     *
     * Worked out apart from the app (Meeus' low-precision sun, golden
     * section on the azimuth): on 21 June 2026 the sun stands farthest
     * east from Dakar at 9:40:25 UTC, azimuth 71.535°, which is 18.465°
     * anticlockwise from the right of the picture, north up — 22 minutes
     * 5 seconds before the clock starts here; and farthest west at
     * 16:42:46, azimuth 288.465°, 161.535° round the picture — 1.671
     * hours after a clock started at 15:02:30.
     *
     * Brought back, it goes back the way it came, whichever side of its
     * turn that was. From 8:32:30 it is carried forwards to its turn at
     * 9:40:25, 1.132 hours on; and there the nearer time it stands at
     * each bearing on the way back is the far side of the turn, where
     * it hurries north towards noon — so nearest is not the rule.
     */
    @Test
    fun `carried past where it turns, the sun waits there for the finger`() {
        val morning = utc(2026, java.util.Calendar.JUNE, 21, 10) + 150_000L
        val earlier = utc(2026, java.util.Calendar.JUNE, 21, 8) + 1_950_000L
        val afternoon = utc(2026, java.util.Calendar.JUNE, 21, 15) + 150_000L
        data class Case(val what: String, val at: Long, val degrees: Double, val flicked: Boolean, val bearing: Double, val hours: Double)
        for (case in listOf(
            Case("carried past its farthest east", morning, -25.0, false, 18.465, -0.368),
            Case("flicked past its farthest east", morning, -25.0, true, 18.465, -0.368),
            Case("carried past its farthest east from earlier", earlier, -25.0, false, 18.465, 1.132),
            Case("flicked past its farthest west", afternoon, 30.0, true, 161.535, 1.671)
        )) {
            val v = overYou(14.69, -17.44, case.at)
            val mark = v.sunMarkForTest()
            touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
            val past = if (case.flicked) {
                round(mark.x, mark.y, case.degrees).also { touch(v, MotionEvent.ACTION_MOVE, it.first, it.second) }
            } else {
                carry(v, mark.x, mark.y, case.degrees)
            }
            val bearing = v.sunBearingForTest()
            val hours = v.woundForTest() / 3_600_000.0
            println("MEASURE ${case.what}, the sun stands at %.3f degrees, the clock %+.3f h".format(bearing, hours))
            assertEquals("${case.what}: the sun is not where it turns", case.bearing, bearing, 0.05)
            assertEquals("${case.what}: the clock is not where the sun turns", case.hours, hours, 0.01)
            // Back to where it was taken: the sun is under the finger again.
            carry(v, past.first, past.second, -case.degrees)
            val back = v.sunMarkForTest()
            val off = hypot(back.x - mark.x, back.y - mark.y)
            println("MEASURE ${case.what} and back, the mark is %.1f px from the finger, the clock %+.3f h".format(off, v.woundForTest() / 3_600_000.0))
            assertTrue("${case.what} and back, the sun is not under the finger", off < 2f)
            // And the way it went: the clock where it started, not where
            // the sun stands at the same bearing on the far side of its turn.
            assertEquals("${case.what} and back, the clock is not where it started", 0.0, v.woundForTest() / 3_600_000.0, 0.01)
        }
    }

    /**
     * Waiting at its farthest east, having come up to it from earlier in
     * the morning, and flicked across to the west-north-west: the way it
     * came does not get there for more than half a day — the evening
     * before — so it goes on to the afternoon, the nearer.
     *
     * Worked out apart from the app: from Dakar on 21 June 2026 the
     * bearing 150° — azimuth 300° — at 14:23:27 UTC, 5.849 hours after
     * the clock here starts, and before that at 20:49:53 the evening
     * before, 12.8 hours before the sun turns.
     */
    @Test
    fun `waiting at its turn and flicked across the sky, the sun goes the nearer way`() {
        val v = overYou(14.69, -17.44, utc(2026, java.util.Calendar.JUNE, 21, 8) + 1_950_000L)
        val mark = v.sunMarkForTest()
        touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
        val past = carry(v, mark.x, mark.y, -25.0)
        val (fx, fy) = round(past.first, past.second, 150.0 - Math.toDegrees(atan2((side / 2f - past.second).toDouble(), (past.first - side / 2f).toDouble())))
        touch(v, MotionEvent.ACTION_MOVE, fx, fy)
        val hours = v.woundForTest() / 3_600_000.0
        println("MEASURE waiting at its turn, flicked to 150 degrees: the sun at %.3f, the clock %+.3f h".format(v.sunBearingForTest(), hours))
        assertEquals("the sun is not where it was flicked", 150.0, v.sunBearingForTest(), 0.05)
        assertEquals("the clock is not at the afternoon", 5.849, hours, 0.01)
    }

    /**
     * Carried to just short of its farthest east, the sun stands there
     * twice, either side of its turn: on its way out, 10.7 minutes before
     * the clock here starts, and on its way back, 33.9 minutes before —
     * eleven minutes apart, so two looks five minutes apart hold them
     * apart. It goes to the nearer, the way it was going; not to where it
     * turns.
     *
     * Worked out apart from the app, Meeus' sun again: from Dakar on 21
     * June 2026, the bearing 18.50° — azimuth 71.50° — at 9:51:48 and
     * 9:28:36 UTC.
     */
    @Test
    fun `carried to just short of where it turns, the sun goes there and not to the turn`() {
        val v = overYou(14.69, -17.44, utc(2026, java.util.Calendar.JUNE, 21, 10) + 150_000L)
        val mark = v.sunMarkForTest()
        touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
        val (fx, fy) = round(mark.x, mark.y, 18.50 - v.sunBearingForTest())
        touch(v, MotionEvent.ACTION_MOVE, fx, fy)
        val hours = v.woundForTest() / 3_600_000.0
        println("MEASURE carried to 18.50 degrees, the sun stands at %.4f, the clock %+.4f h".format(v.sunBearingForTest(), hours))
        assertEquals("the sun is not where it was carried", 18.50, v.sunBearingForTest(), 0.005)
        assertEquals("the clock is not at the nearer time the sun stands there", -0.178, hours, 0.01)
    }

    /**
     * Under the tropic, on the day the sun stands straight overhead at
     * noon, it does not go round you at all at noon: it comes up the
     * east, is overhead, and goes down the west, and from over you its
     * bearing turns from east to west in an instant. Carried from the
     * east to the north it has nowhere to stand but there, so it goes
     * over the top: the clock goes to the moment it is overhead — not to
     * midnight, the next time it is to the north.
     */
    @Test
    fun `where the sun passes overhead it is carried over the top`() {
        // The moment, near noon at Greenwich on 21 June 2026, the sun is
        // over the meridian: the place is put right under it then.
        var lo = utc(2026, java.util.Calendar.JUNE, 21, 11)
        var hi = utc(2026, java.util.Calendar.JUNE, 21, 13)
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (Hemisphere.subsolar(mid)[1] > 0.0) lo = mid else hi = mid
        }
        val overhead = hi
        val lat = Hemisphere.subsolar(overhead)[0]
        // To the north, and from the same start to the south: the sun
        // swings across through both at once.
        for ((way, degrees) in listOf("north" to 90.0, "south" to -90.0)) {
            val v = overYou(lat, 0.0, overhead - 7 * 60_000L)
            val mark = v.sunMarkForTest()
            val before = v.sunBearingForTest()
            touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
            carry(v, mark.x, mark.y, degrees)
            val minutes = v.woundForTest() / 60_000.0
            println("MEASURE overhead: the sun from %.2f degrees carried to the %s, the clock %+.4f min (overhead at +7)".format(before, way, minutes))
            assertEquals("carried to the $way, the sun did not go over the top", 7.0, minutes, 1.0 / 60.0)
        }
    }

    /** Clockwise from the east in Madrid: a quarter of the way round is most of a morning. */
    @Test
    fun `in Madrid a quarter of the way round is hours on`() {
        val v = overYou(40.42, -3.70, utc(2026, java.util.Calendar.NOVEMBER, 22, 9))
        val mark = v.sunMarkForTest()
        touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
        carry(v, mark.x, mark.y, -90.0)
        val hours = v.woundForTest() / 3_600_000.0
        println("MEASURE a quarter turn of the sun clockwise from over Madrid at nine in November: %+.2f h".format(hours))
        assertTrue("a quarter turn clockwise is not forwards by hours: $hours", hours in 3.0..9.0)
    }

    /** A tap on the sun is not a tap on nothing: the buttons are not brought back for it. */
    @Test
    fun `a tap on the sun is not a tap beside the world`() {
        val v = overYou(40.42, -3.70, utc(2026, java.util.Calendar.NOVEMBER, 22, 9))
        var tapped = 0
        v.onMarginTapped = { tapped++ }
        val mark = v.sunMarkForTest()
        touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
        touch(v, MotionEvent.ACTION_UP, mark.x, mark.y)
        assertEquals("a tap on the sun was taken for a tap on nothing", 0, tapped)
        // Beside the world and away from the sun, it is.
        touch(v, MotionEvent.ACTION_DOWN, 20f, 20f)
        touch(v, MotionEvent.ACTION_UP, 20f, 20f)
        assertEquals("a tap on nothing was not heard", 1, tapped)
    }

    /** Only from over you: on the views down a pole the sun stands still and the world turns. */
    @Test
    fun `down a pole the sun is not carried`() {
        val v = HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = Hemisphere.View.NORTH
            showSun = true
            showMoon = false
            atMs = utc(2026, java.util.Calendar.NOVEMBER, 22, 9)
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
        }
        val mark = v.sunMarkForTest()
        touch(v, MotionEvent.ACTION_DOWN, mark.x, mark.y)
        carry(v, mark.x, mark.y, -40.0)
        assertFalse("the sun was taken hold of down a pole", v.sunHeldForTest())
    }
}
