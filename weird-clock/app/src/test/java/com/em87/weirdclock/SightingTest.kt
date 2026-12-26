package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The nocturnal held up to the sky, and the pole star looked for with it —
 * see [Sighting].
 *
 * "Que tuvieras que buscar tú la estrella como con el reloj solar el norte.
 * Un modo así interactivo como el reloj solar, y en horizontal desactivado."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SightingTest {

    @After
    fun tidy() {
        TimeKeeper.standingAtForTest = null
    }

    private val christmasEve = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(2026, 11, 24, 22, 0, 0) }.timeInMillis

    /** What a phone's sensor says of it held up to the azimuth and the altitude, and turned about that way by the third, clockwise. */
    private fun phone(azDeg: Double, altDeg: Double, rollDeg: Double = 0.0): FloatArray {
        val az = Math.toRadians(azDeg)
        val alt = Math.toRadians(altDeg)
        val roll = Math.toRadians(rollDeg)
        val away = doubleArrayOf(sin(az) * cos(alt), cos(az) * cos(alt), sin(alt))
        val up = doubleArrayOf(-sin(az) * sin(alt), -cos(az) * sin(alt), cos(alt))
        val right = doubleArrayOf(cos(az), -sin(az), 0.0)
        return FloatArray(9) { i ->
            val row = i / 3
            when (i % 3) {
                0 -> right[row] * cos(roll) - up[row] * sin(roll)
                1 -> up[row] * cos(roll) + right[row] * sin(roll)
                else -> -away[row]
            }.toFloat()
        }
    }

    /** Held for [ms], a frame of a sixtieth at a time; the last of what there was to draw. */
    private var nanos = 1_000_000_000L
    private fun Sighting.held(phone: FloatArray?, ms: Int, latitude: Double = 40.4, stands: Double = 1.0): Sighting.Shown? {
        var last: Sighting.Shown? = null
        repeat(ms / 16) {
            nanos += 16_000_000L
            last = step(phone, latitude, stands, nanos)
        }
        return last
    }

    /** How far apart two directions are, in degrees. */
    private fun apart(a: DoubleArray, b: DoubleArray) = Math.toDegrees(acos((a[0] * b[0] + a[1] * b[1] + a[2] * b[2]).coerceIn(-1.0, 1.0)))
    private fun Sighting.Shown.ahead() = doubleArrayOf(axes[6], axes[7], axes[8])
    private fun turned(a: Double) = a - 2 * Math.PI * Math.rint(a / (2 * Math.PI))

    // --------------------------------------------------------- the holding

    /** A hand: how high it holds the back of the phone, a degree more or less as hands do, for so long. */
    private fun Sighting.handed(azDeg: Double, altDeg: Double, ms: Int, latitude: Double = 40.4): Sighting.Shown? {
        var last: Sighting.Shown? = null
        for (i in 0 until ms / 16) last = held(phone(azDeg + 0.4 * sin(i * 0.11), altDeg + 0.5 * sin(i * 0.07)), 16, latitude)
        return last
    }

    /**
     * "Y si el seguimiento a lo skymaps se activaba con hold it in your
     * hands pues no me funciona." It waited for the back of the phone to be
     * well over the horizon, and with the phone held to be looked at, or
     * upright, nothing moved. Taken up off the table it goes with the hand.
     */
    @Test
    fun `it goes with the phone as soon as it is in a hand`() {
        for (altitude in listOf(-50.0, -35.0, -20.0, -5.0, 0.0, 5.0, 40.0)) {
            val it = Sighting()
            assertNull("on the table", it.held(phone(30.0, -89.0), 1_000))
            // Taken up off it in half a second.
            for (i in 1..30) it.held(phone(30.0, -89.0 + (altitude + 89.0) * i / 30), 16)
            val there = it.handed(30.0, altitude, 2_000)
            assertNotNull("held at $altitude nothing moves", there)
            assertEquals("held at $altitude it is half there", 1f, there!!.live, 0f)
            assertEquals("held at $altitude it is another sky", 0.0, apart(there.ahead(), doubleArrayOf(0.5 * cos(Math.toRadians(altitude)), Math.sqrt(0.75) * cos(Math.toRadians(altitude)), sin(Math.toRadians(altitude)))), 1.5)
            // And round with it, whichever way it is turned.
            val round = it.handed(210.0, altitude, 1_000)!!
            assertEquals("turned about at $altitude", 0.0, apart(round.ahead(), doubleArrayOf(-0.5 * cos(Math.toRadians(altitude)), -Math.sqrt(0.75) * cos(Math.toRadians(altitude)), sin(Math.toRadians(altitude)))), 1.5)
        }
    }

    /** On a stand by the bed it is a clock: nobody's hand is as still, and it tells the time; until it is taken up. A nudge is not that. And held up at the sky with the breath held it stays where it is. */
    @Test
    fun `left leaning on something it stands and tells the time`() {
        val it = Sighting()
        assertNull("set up on a stand it looks for a hand", it.held(phone(10.0, -25.0), 1_000))
        assertNull("a nudge wakes it", it.held(phone(10.0, -24.0), 1_000))
        // The compass wanders by itself on any table.
        for (i in 0 until 40) assertNull("the compass wakes it", it.held(phone(10.0 + 6.0 * sin(i * 0.5), -24.0), 160))
        for (i in 1..10) it.held(phone(10.0, -24.0 + i), 16)
        assertNotNull("taken up it stands", it.handed(10.0, -14.0, 1_000))
        assertNotNull("in the hand it stands", it.handed(10.0, -14.0, 20_000))
        // Put back.
        assertNotNull("it stands before anybody has let go", it.held(phone(10.0, -25.0), 3_000))
        assertNull("put back on its stand it does not stand", it.held(phone(10.0, -25.0), 6_000))
        assertFalse(it.moving)
        // Up at the sky.
        for (i in 1..30) it.held(phone(10.0, -25.0 + 2.0 * i), 16)
        assertEquals("it lets go of the sky", 1f, it.held(phone(10.0, 35.0), 30_000)!!.live, 0f)
    }

    /** On a table it stands as it always did; lifted to the sky it is where the phone is, and put down it stands again. */
    @Test
    fun `it is lifted to the sky and put down again`() {
        for (latitude in listOf(40.4, -34.6)) {
            val it = Sighting()
            for (altitude in listOf(-90.0, -80.0, -72.0)) assertNull("held at $altitude", it.held(phone(130.0, altitude), 1_000, latitude))
            val up = phone(130.0, 35.0)
            val first = it.held(up, 100, latitude)!!
            assertTrue("it jumped there: ${first.live}", first.live < 0.2f)
            val there = it.held(up, 1_500, latitude)!!
            assertEquals(1f, there.live, 0f)
            assertEquals("the sky in it is another", 0.0, apart(there.ahead(), doubleArrayOf(sin(Math.toRadians(130.0)) * cos(Math.toRadians(35.0)), cos(Math.toRadians(130.0)) * cos(Math.toRadians(35.0)), sin(Math.toRadians(35.0)))), 0.05)
            // A hand that sinks a little has not put it down.
            assertEquals(1f, it.held(phone(130.0, 0.0), 1_000, latitude)!!.live, 0f)
            assertNotNull("it went at once", it.held(phone(130.0, -80.0), 300, latitude))
            assertNull("put down it does not stand", it.held(phone(130.0, -80.0), 2_000, latitude))
            assertFalse(it.moving)
        }
    }

    /** From where it stands to where the phone is there is no jump, in the sky, the ring or the arm. */
    @Test
    fun `nothing in it jumps`() {
        val it = Sighting()
        var last: Sighting.Shown? = null
        val poses = listOf(phone(200.0, 20.0), phone(100.0, 60.0, 30.0), phone(2.0, 40.0, -20.0), phone(359.0, 41.0, 40.0), phone(60.0, 30.0), phone(60.0, -40.0))
        for (pose in poses) repeat(90) { _ ->
            val now = it.held(pose, 16)
            val before = last
            if (now != null && before != null) {
                assertTrue("the ring jumped", Math.abs(turned(now.ring - before.ring)) < 0.25)
                assertTrue("the arm jumped", Math.abs(turned(now.arm - before.arm)) < 0.35)
            }
            last = now
        }
    }

    /** The star comes into the hole, takes hold, and says so once; let go of it is lost, but not by a tremble. */
    @Test
    fun `the star is found, held and lost`() {
        for (latitude in listOf(40.4, -34.6)) {
            val it = Sighting()
            var found = 0
            var read = 0
            it.onFound = { found++ }
            it.onRead = { read++ }
            // The pole that is up: due north at the latitude, or due south at it.
            val az = if (latitude > 0) 0.0 else 180.0
            val alt = Math.abs(latitude)
            it.held(phone(az + 25.0, alt + 5.0), 2_000, latitude)
            assertFalse("twenty degrees away", it.found)
            assertEquals(0, found)
            val on = it.held(phone(az + 2.0, alt - 1.5, 12.0), 2_000, latitude)!!
            assertTrue("two degrees away", it.found)
            assertEquals("it is found once", 1, found)
            assertEquals("and read once", 1, read)
            assertEquals("the sky is not taken hold of", 0.0, apart(on.ahead(), Sighting.pole(latitude)), 0.01)
            assertEquals(1f, on.held, 0f)
            // A hand that trembles does not lose it, and does not find it again.
            for (i in 0 until 40) it.held(phone(az + 4.0 * sin(i * 0.9), alt + 3.0 * cos(i * 1.3)), 48, latitude)
            assertTrue(it.found)
            assertEquals(1, found)
            it.held(phone(az + 15.0, alt), 1_000, latitude)
            assertFalse("fifteen degrees away", it.found)
            it.held(phone(az, alt), 1_000, latitude)
            assertEquals("found again", 2, found)
        }
    }

    /** Loose, the arm hangs, whichever way up the phone is; with the star in the hole it is on the hour, whichever way up the phone is. */
    @Test
    fun `the arm hangs until there is something to read`() {
        val stands = 1.0
        for (roll in listOf(-60.0, -20.0, 0.0, 35.0, 80.0)) {
            val it = Sighting()
            val loose = it.held(phone(90.0, 30.0, roll), 4_000, stands = stands)!!
            // Down is away from where overhead is on the glass.
            val down = atan2(-loose.axes[2], -loose.axes[5])
            assertEquals("turned $roll it does not hang", 0.0, Math.toDegrees(turned(loose.arm - down)), 0.5)
            val on = it.held(phone(0.0, 40.4, roll), 4_000, stands = stands)!!
            assertEquals("turned $roll, what the ring reads under the arm", 0.0, Math.toDegrees(turned(on.arm - on.ring - stands)), 0.2)
            // And the ring is upright: its top where overhead is.
            assertEquals("turned $roll the ring is not upright", 0.0, Math.toDegrees(turned(on.ring - atan2(on.axes[2], on.axes[5]))), 0.2)
        }
    }

    /** The window goes with the hand: turned at a walk it is a few degrees behind, and stopped it is there before anybody has noticed, where the shadow would still be on its way. */
    @Test
    fun `the window stops when the hand does`() {
        fun behind(steady: Steady): Pair<Double, Double> {
            var at = 1_000_000_000L
            fun off(m: FloatArray, az: Double): Double = apart(
                doubleArrayOf(-m[2].toDouble(), -m[5].toDouble(), -m[8].toDouble()), phone(az, 40.0).let { doubleArrayOf(-it[2].toDouble(), -it[5].toDouble(), -it[8].toDouble()) }
            )
            fun hold(az: (Double) -> Double, seconds: Double): Double {
                var last = 0.0
                for (frame in 0 until (seconds * 60).toInt()) {
                    at += 16_666_667L
                    val now = az(frame / 60.0)
                    if (frame % 4 == 0) steady.hear(phone(now, 40.0), at)
                    last = off(steady.at(at)!!, now)
                }
                return last
            }
            hold({ 0.0 }, 1.0)
            val going = hold({ 20.0 * it }, 2.0)
            return going to hold({ 40.0 }, 0.5)
        }
        val (going, stopped) = behind(Steady.window())
        val (_, shadow) = behind(Steady())
        println("MEASURE the window %.1f degrees behind a hand at 20 degrees a second and %.2f half a second after it stops; the shadow %.1f".format(going, stopped, shadow))
        assertTrue("$going degrees behind", going < 4.0)
        assertTrue("$stopped degrees out, half a second after", stopped < 0.5)
        assertTrue("the shadow has lost its weight", shadow > 1.0)
    }

    // ---------------------------------------------------------- the glass

    /** On the glass the stars are where they are in the sky: the one the phone is held up to in the middle, and round it the ones round it. */
    @Test
    fun `the star the phone is held up to is in the middle of the glass`() {
        for ((latitude, longitude) in listOf(40.4 to -3.7, -34.6 to -58.4)) {
            val sky = Nocturnal.Sky(christmasEve, latitude, longitude)
            val place = DoubleArray(3)
            val turn = DoubleArray(9)
            var looked = 0
            for (i in 0 until Nocturnal.everywhere step 7) {
                // Its azimuth from its altitude and hour angle, by themselves.
                val radec = DoubleArray(2)
                Nocturnal.meanPlace(i, sky.t, radec)
                sky.placeOf(radec[0], radec[1], place)
                val phi = Math.toRadians(latitude)
                val h = sky.lst - radec[0]
                val az = atan2(-cos(radec[1]) * sin(h), cos(phi) * sin(radec[1]) - sin(phi) * cos(radec[1]) * cos(h))
                if (place[2] < Math.toRadians(5.0)) continue
                looked++
                val m = phone(Math.toDegrees(az), Math.toDegrees(place[2]), 17.0)
                val axes = doubleArrayOf(m[0].toDouble(), m[3].toDouble(), m[6].toDouble(), m[1].toDouble(), m[4].toDouble(), m[7].toDouble(), -m[2].toDouble(), -m[5].toDouble(), -m[8].toDouble())
                sky.turnedTo(axes, turn)
                val v = doubleArrayOf(cos(radec[1]) * cos(radec[0]), cos(radec[1]) * sin(radec[0]), sin(radec[1]))
                assertEquals("HR ${Nocturnal.hr(i)} to the right", 0.0, turn[0] * v[0] + turn[1] * v[1] + turn[2] * v[2], 1e-6)
                assertEquals("HR ${Nocturnal.hr(i)} up", 0.0, turn[3] * v[0] + turn[4] * v[1] + turn[5] * v[2], 1e-6)
                assertEquals("HR ${Nocturnal.hr(i)} ahead", 1.0, turn[6] * v[0] + turn[7] * v[1] + turn[8] * v[2], 1e-6)
            }
            assertTrue("$looked stars were up", looked > 30)
        }
    }

    private fun dial(across: Int = 640) = SundialView(ApplicationProvider.getApplicationContext()).apply {
        TimeKeeper.standingAtForTest = christmasEve
        compass = true
        latitude = 40.4
        longitude = -3.7
        theme = ClockThemes.MIDNIGHT
        instruments = false
        val spec = View.MeasureSpec.makeMeasureSpec(across, View.MeasureSpec.EXACTLY)
        measure(spec, spec)
        layout(0, 0, across, across)
    }

    private fun SundialView.hold(m: FloatArray?, ms: Int): Bitmap {
        val on = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        repeat(ms / 16) { frame ->
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            if (frame % 4 == 0) phoneOrientation = m
            draw(Canvas(on))
        }
        return on
    }

    private fun light(argb: Int) = (argb shr 16 and 0xFF) + (argb shr 8 and 0xFF) + (argb and 0xFF)

    /** Drawn: Capella straight ahead is a light in the hole; the ground is dark and where it is; and put down it is the picture it always was. */
    @Test
    fun `held up it is a window, and put down it is what it was`() {
        val still = dial().apply { compass = false }.hold(null, 32)
        val v = dial()
        val down = v.hold(phone(70.0, -80.0), 200)
        assertFalse("nothing is drawn", still.sameAs(down) && light(down.getPixel(320, 320)) == 0)
        val sky = Nocturnal.Sky(christmasEve, 40.4, -3.7)
        val place = DoubleArray(3)
        val radec = DoubleArray(2)
        val capella = Nocturnal.indexOf(1708)
        Nocturnal.meanPlace(capella, sky.t, radec)
        sky.placeOf(radec[0], radec[1], place)
        val h = sky.lst - radec[0]
        val phi = Math.toRadians(40.4)
        val az = Math.toDegrees(atan2(-cos(radec[1]) * sin(h), cos(phi) * sin(radec[1]) - sin(phi) * cos(radec[1]) * cos(h)))
        val at = v.hold(phone(az, Math.toDegrees(place[2])), 2_500)
        assertTrue("Capella is not in the hole: ${light(at.getPixel(320, 320))}", light(at.getPixel(320, 320)) > 500)
        // Held level, the sky is over the middle of the window and the ground under it.
        val level = v.hold(phone(100.0, 1.0), 2_500)
        val r = 640 * SundialView.PLATE * Nocturnal.WINDOW
        fun mean(y0: Int, y1: Int): Double {
            var sum = 0.0
            var n = 0
            for (y in y0 until y1 step 3) for (x in (320 - r * 0.5f).toInt() until (320 - r * 0.2f).toInt() step 3) { sum += light(level.getPixel(x, y)); n++ }
            return sum / n
        }
        val above = mean((320 - r * 0.6f).toInt(), (320 - r * 0.2f).toInt())
        val below = mean((320 + r * 0.2f).toInt(), (320 + r * 0.6f).toInt())
        println("MEASURE held level: the sky %.0f, the ground %.0f, of 765".format(above, below))
        assertTrue("the ground is as light as the sky: $below, $above", below < above * 0.6)
        val again = v.hold(phone(100.0, -80.0), 2_500)
        assertTrue("put down it is another picture", down.sameAs(again))
    }

    /** The stars are carried to the date once a day, and not kept at the first they were asked for. */
    @Test
    fun `the stars are those of the date`() {
        val then = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(3500, 5, 10, 23, 0, 0) }.timeInMillis
        val kept = dial(400)
        kept.hold(phone(30.0, 40.0), 1_200)
        TimeKeeper.standingAtForTest = then
        val on = kept.hold(phone(30.0, 40.0), 64)
        val fresh = dial(400)
        TimeKeeper.standingAtForTest = then
        val of = fresh.hold(phone(30.0, 40.0), 1_264)
        assertTrue("the stars of another age", on.sameAs(of))
    }

    /** Where the arm lies in the picture, in degrees clockwise from up: half way out on the glass its brass is what is redder than it is blue, a star or two apart. */
    private fun armIn(on: Bitmap): Double {
        val r = on.width * SundialView.PLATE * Nocturnal.WINDOW * 0.5f
        val brass = (0 until 720).filter {
            val p = on.getPixel((on.width / 2 + r * sin(Math.toRadians(it / 2.0))).toInt(), (on.height / 2 - r * cos(Math.toRadians(it / 2.0))).toInt())
            (p shr 16 and 0xFF) - (p and 0xFF) > 30
        }
        fun from(at: Int) = brass.map { Math.IEEEremainder(it - at.toDouble(), 720.0) }.filter { Math.abs(it) <= 8 }
        val about = (0 until 720).maxByOrNull { from(it).size }!!
        assertTrue("there is no arm on the glass", from(about).size > 2)
        return (about + from(about).average()) / 2
    }

    /** Found, the hour under the arm on the glass is the hour it is by the sun, however the phone is turned: read off the picture's own angles. */
    @Test
    fun `found, it tells the time`() {
        for (roll in listOf(0.0, 30.0)) {
            val v = dial()
            val looking = armIn(v.hold(phone(150.0, 40.0, roll), 3_000))
            val on = v.hold(phone(1.0, 41.0, roll), 3_000)
            assertTrue(v.sightingForTest().found)
            val sky = Nocturnal.Sky(christmasEve, 40.4, -3.7)
            val stands = Nocturnal.armAngle(sky, DoubleArray(3))
            val shown = v.sightingForTest().held(phone(1.0, 41.0, roll), 1_600, stands = stands)!!
            val hours = Nocturnal.hoursAt(shown.arm - shown.ring, stands, Nocturnal.solarHours(christmasEve, -3.7), true)
            assertEquals("turned $roll", Nocturnal.solarHours(christmasEve, -3.7), hours, 0.02)
            // And that is where it is drawn, by its edge as they are read, which is half its width from the middle of it; and until there is something to read it is straight down.
            println("MEASURE turned %.0f, the arm in the picture: looking for the star at %.1f, found at %.1f, to be at %.1f".format(roll, looking, armIn(on), Math.toDegrees(shown.arm)))
            assertEquals("the arm is not where it says, turned $roll", 0.0, Math.IEEEremainder(armIn(on) - Math.toDegrees(shown.arm), 360.0), 4.0)
            assertEquals("the arm does not hang, turned $roll", 0.0, Math.abs(Math.IEEEremainder(looking - 180.0, 360.0)) - roll, 4.0)
        }
    }

    /** With the dial not in the hand, or the phone on its side, or by a phone that does not say how it is held, it stands. */
    @Test
    fun `it stands with the dial out of the hand, and on its side`() {
        val up = phone(100.0, 40.0)
        val v = dial()
        v.hold(up, 1_500)
        assertTrue(v.sightingForTest().moving || v.hold(up, 1_500).let { true })
        val inHand = v.hold(up, 64)
        v.held = false
        val onItsSide = v.hold(up, 64)
        assertFalse("on its side it goes with the phone", inHand.sameAs(onItsSide))
        assertTrue("and goes on asking for frames", !v.sightingForTest().moving)
        v.held = true
        v.compass = false
        // Out of the hand, however the phone is held it is as if nothing said how.
        val out = v.hold(up, 1_500)
        assertTrue("out of the hand it goes with the phone", out.sameAs(v.hold(null, 64)))
        v.compass = true
        assertFalse(out.sameAs(v.hold(up, 1_500)))
        v.hold(null, 64)
        assertFalse(v.sightingForTest().moving)
    }

    /** The app's own: on its side the sundial's nocturnal is not to be held up, and upright it is. */
    @Test
    @Config(sdk = [33], qualifiers = "w891dp-h411dp-land-hdpi")
    fun `on its side it is put out of reach, and upright it is not`() {
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).putString(Prefs.FACE, Face.SUNDIAL.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val looper = shadowOf(android.os.Looper.getMainLooper())
            looper.idle()
            val app = c.get()
            app.applyExhibitForTest()
            looper.idle()
            val dial = app.findViewById<SundialView>(R.id.sundial_view)
            assertTrue(app.exhibitForTest())
            assertFalse("on its side it can be held up", dial.held)
            val screen = app.findViewById<View>(android.R.id.content)
            val (w, h) = screen.width to screen.height
            screen.measure(View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY))
            screen.layout(0, 0, h, w)
            app.applyExhibitForTest()
            looper.idle()
            assertFalse(app.exhibitForTest())
            assertTrue("upright it cannot", dial.held)
        }
        prefs.edit().clear().commit()
    }

    /** The moon is among the stars where it is, as large as it is drawn and lit from where the sun is. */
    @Test
    fun `the moon is in the sky it is held up to`() {
        fun moonAt(ms: Long): Triple<Double, Double, Double> {
            val sky = Nocturnal.Sky(ms, 40.4, -3.7)
            val place = DoubleArray(3)
            val ra = Math.toRadians(Ephemeris.moonRightAscensionDeg(ms))
            val dec = Math.toRadians(Ephemeris.moonDeclinationDeg(ms))
            sky.placeOf(ra, dec, place)
            val h = sky.lst - ra
            val phi = Math.toRadians(40.4)
            return Triple(Math.toDegrees(atan2(-cos(dec) * sin(h), cos(phi) * sin(dec) - sin(phi) * cos(dec) * cos(h))), Math.toDegrees(place[2]), SolarTime.moonIllumination(ms))
        }
        // The full moon of Christmas Eve; and a week later, just past the last quarter, before the dawn.
        for ((ms, half) in listOf(christmasEve to false, christmasEve + 6L * 86_400_000L + 8L * 3_600_000L to true)) {
            val (az, alt, lit) = moonAt(ms)
            assertTrue("the moon is down", alt > 20.0)
            val v = dial(900)
            TimeKeeper.standingAtForTest = ms
            // A little to one side, clear of the instrument's own hole and arm.
            val on = v.hold(phone(az - 12.0 / cos(Math.toRadians(alt)), alt - 2.0), 2_500)
            val size = 900 * SundialView.PLATE * Nocturnal.WINDOW * 0.034
            var bright = 0
            for (y in 200 until 700) for (x in 460 until 700) {
                val p = on.getPixel(x, y)
                if ((p shr 16 and 0xFF) > 235 && (p shr 8 and 0xFF) > 228 && (p and 0xFF) in 205..232) bright++
            }
            val whole = Math.PI * size * size
            println("MEASURE the moon %.0f%% lit: %.2f of its disc on the glass".format(lit * 100, bright / whole))
            assertEquals("as lit as it is", lit, bright / whole, 0.14)
            assertEquals(half, lit < 0.75)
        }
    }
}
