package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.view.MotionEvent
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * The beads a countdown with a screen in it is set by.
 *
 * Reported from a phone, on the clock made of digits: the stopwatch is
 * fine, a reset and a start, but there is a problem setting the countdown
 * — there is a ghost of a minute hand, and of an hour hand. A dial with a
 * screen for a movement draws no hands, and its length was set by
 * dragging at the place where one of them, unseen, was pointing. Asked
 * for: a ball or something, and the hour hand taken away.
 *
 * So: a bead that can be seen, on a track round the screen, for the
 * minutes, and a smaller one for the seconds; nothing where the hour hand
 * was; and nothing anywhere else on the dial that takes hold of anything.
 * Each of those is a claim about a finger and a picture, and is tested
 * with a finger and a picture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BezelBeadsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val w = 1000
    private val h = 1400

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    /** What the countdown stands at, and what it was last set to by hand. */
    private var standing = 5 * 60_000L
    private var set: Long? = null

    /** A countdown with a screen in it, standing still to be set. */
    private fun countdown(screen: Boolean = true, dress: ClockView.() -> Unit = {}): ClockView {
        standing = 5 * 60_000L
        set = null
        return ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            chronoProvider = { standing }
            chronoButtons = true
            chronoSettable = true
            touchHandsEnabled = true
            lcdChrono = screen
            bezelBeads = true
            onChronoAdjusted = { ms ->
                set = ms
                standing = ms
            }
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
            handAngleForTest(ClockView.Hand.HOUR)
            draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        }
    }

    private fun shoot(view: View, name: String? = null): Bitmap {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${view.width}x${view.height}")
        }
        return map
    }

    /** A point [out] dial radii from the middle of the dial, [degrees] clockwise from the top. */
    private fun at(dial: ClockView, degrees: Double, out: Float): PointF {
        val a = Math.toRadians(degrees)
        val r = dial.dialRadiusForTest()
        return PointF(w / 2f + Math.sin(a).toFloat() * r * out, h / 2f - Math.cos(a).toFloat() * r * out)
    }

    private fun touch(dial: View, action: Int, p: PointF, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, p.x, p.y, 0)
        dial.dispatchTouchEvent(e)
        e.recycle()
    }

    /** A finger put down at [from] and taken round the dial to [toDegrees], at the distance it came down at. */
    private fun drag(dial: ClockView, from: PointF, toDegrees: Double, turns: Int = 0) {
        val down = android.os.SystemClock.uptimeMillis()
        val r = dial.dialRadiusForTest()
        val out = Math.hypot((from.x - w / 2f).toDouble(), (from.y - h / 2f).toDouble()).toFloat() / r
        val fromDegrees = Math.toDegrees(Math.atan2((from.x - w / 2f).toDouble(), (h / 2f - from.y).toDouble()))
        var sweep = (toDegrees - fromDegrees) % 360.0
        if (sweep < 0) sweep += 360.0
        sweep += turns * 360.0
        touch(dial, MotionEvent.ACTION_DOWN, from, down)
        val steps = maxOf(12, (sweep / 6.0).toInt())
        for (i in 1..steps) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            touch(dial, MotionEvent.ACTION_MOVE, at(dial, fromDegrees + sweep * i / steps, out), down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(120))
        touch(dial, MotionEvent.ACTION_UP, at(dial, fromDegrees + sweep, out), down)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    }

    private fun apart(p: Int, q: Int): Int =
        intArrayOf(0, 8, 16).sumOf { kotlin.math.abs(((p shr it) and 0xFF) - ((q shr it) and 0xFF)) }

    // ------------------------------------------------------------ the picture

    @Test
    fun `there is a bead where the minutes are, and the track is lit round to it`() {
        val dial = countdown()
        val map = shoot(dial, "beads-five-minutes")
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        // How far out the track is at each bearing, as a share of the
        // radius: on a case that is not round it is not one number.
        fun track(degrees: Double) = dial.beadTrackForTest(degrees) / dial.dialRadiusForTest()
        // Five minutes is a twelfth of the way round: thirty degrees.
        val expected = at(dial, 30.0, track(30.0))
        assertEquals("the bead's place, across", expected.x, bead.x, 2f)
        assertEquals("the bead's place, down", expected.y, bead.y, 2f)
        val lit = ClockThemes.MIDNIGHT.decimal
        val face = ClockThemes.MIDNIGHT.face
        val out = Math.hypot((bead.x - w / 2f).toDouble(), (bead.y - h / 2f).toDouble()).toFloat() / dial.dialRadiusForTest()
        // The bead itself: a pearl, the display's colour round the face's.
        val edge = at(dial, 30.0, out + 0.038f)
        assertTrue("there is no bead at five minutes", apart(map.getPixel(edge.x.toInt(), edge.y.toInt()), lit) < 30)
        assertTrue("the bead has no middle", apart(map.getPixel(bead.x.toInt(), bead.y.toInt()), face) < 30)
        // The track is lit from the top round to it…
        for (degrees in listOf(4.0, 12.0, 20.0)) {
            val p = at(dial, degrees, track(degrees))
            assertTrue("the track is dark at $degrees degrees, short of the bead", apart(map.getPixel(p.x.toInt(), p.y.toInt()), lit) < 40)
        }
        // …and not past it.
        for (degrees in listOf(50.0, 100.0, 200.0, 310.0)) {
            val p = at(dial, degrees + 5.0, track(degrees + 5.0))
            assertTrue("the track is lit at $degrees degrees, past the bead", apart(map.getPixel(p.x.toInt(), p.y.toInt()), lit) > 150)
        }
        println("MEASURE the minutes' bead: %.3f of the dial's radius out, on a screen that reaches %.2f".format(out, 0.79f))
        // It is outside the screen and inside the rim.
        assertTrue("the beads' track is at $out of the radius", out > 0.82f && out < 0.95f)
    }

    @Test
    fun `a dial with hands wears none, and a stopwatch with a screen wears none`() {
        val hands = shoot(countdown(screen = false))
        val handsPlain = shoot(countdown(screen = false) { bezelBeads = false })
        assertTrue("the countdown with hands changed", hands.sameAs(handsPlain))
        assertEquals(null, countdown(screen = false).beadForTest(ClockView.Hand.MINUTE))
        // The stopwatch is not asked to: there is nothing on it to set.
        val stopwatch = countdown { bezelBeads = false; chronoSettable = false }
        assertEquals(null, stopwatch.beadForTest(ClockView.Hand.MINUTE))
        val beaded = shoot(countdown())
        assertFalse("the beads are not in the picture at all", beaded.sameAs(shoot(countdown { bezelBeads = false })))
    }

    // ------------------------------------------------------------- the finger

    @Test
    fun `the bead is taken round to twenty minutes, and the countdown is twenty minutes`() {
        val dial = countdown()
        drag(dial, dial.beadForTest(ClockView.Hand.MINUTE)!!, 120.0)
        assertEquals("what the countdown was set to", 20 * 60_000L, set)
        // And the bead is where it was left.
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val out = Math.hypot((bead.x - w / 2f).toDouble(), (bead.y - h / 2f).toDouble()).toFloat() / dial.dialRadiusForTest()
        assertEquals(at(dial, 120.0, out).x, bead.x, 3f)
        shoot(dial, "beads-twenty-minutes")
    }

    @Test
    fun `once round is an hour, and the screen counts it`() {
        val heard = Heard()
        val dial = countdown { soundListener = heard }
        // From five minutes, on round past the top to ten past: an hour and ten.
        drag(dial, dial.beadForTest(ClockView.Hand.MINUTE)!!, 60.0, turns = 1)
        assertEquals("what the countdown was set to", 70 * 60_000L, set)
        assertEquals("what the screen says", "01:10:00", dial.readoutText())
        // Past the top on a slider is not an hour struck; it is a beep,
        // as a watch with a screen in it gives one.
        assertEquals("bells asked for on the way round", 0, heard.hours)
        assertEquals("no beep passing the hour", 1, heard.beeps)
        // And back the other way to nothing, where it stops.
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val down = android.os.SystemClock.uptimeMillis()
        val out = Math.hypot((bead.x - w / 2f).toDouble(), (bead.y - h / 2f).toDouble()).toFloat() / dial.dialRadiusForTest()
        touch(dial, MotionEvent.ACTION_DOWN, bead, down)
        for (i in 1..200) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            touch(dial, MotionEvent.ACTION_MOVE, at(dial, 60.0 - i * 4.0, out), down)
        }
        // Let go still moving, and moving sideways, a long way to the
        // side of where it was picked up: which is what a swipe to the
        // next card looks like, and it is not one.
        touch(dial, MotionEvent.ACTION_UP, at(dial, 60.0 - 800.0, out), down)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertEquals("wound back past nothing", 0L, set)
        // And back past the hour on the way down, a beep again.
        assertEquals("no beep passing the hour on the way back", 2, heard.beeps)
        assertEquals("bells asked for on the way back", 0, heard.hours)
    }

    /** Every bell and tick asked for while a finger winds. */
    private class Heard : ClockView.SoundListener {
        var hours = 0
        var ticks = 0
        var beeps = 0
        override fun onTickCrossed() { ticks++ }
        override fun onHourCrossed() { hours++ }
        override fun onBeadHourCrossed() { beeps++ }
        override fun onDayCrossed() = Unit
        override fun onHandMounted() = Unit
        override fun onExploded() = Unit
        override fun onCheater() = Unit
    }

    /** Where on the dial [p] is, in degrees clockwise from the top. */
    private fun degreesOf(p: PointF): Double {
        val d = Math.toDegrees(Math.atan2((p.x - w / 2f).toDouble(), (h / 2f - p.y).toDouble()))
        return (d + 360.0) % 360.0
    }

    /**
     * A bead is a slider. Asked for from a phone, of the turning world's
     * flat countdown: the minutes' bead taken back past the top rang the
     * bell of an hour, went on down past 00:00 and sprang back up when let
     * go, because under it was still the engine of a pair of hands.
     *
     * Held down at the top, from five minutes back a quarter of the way
     * round beyond it: the bead stays at the top and the screen at nothing,
     * no bell is asked for, and let go there is no spring to come back on.
     * The same on the countdown of the clock made of digits, which is set
     * by the same bead. The countdown with hands is still a pair of hands.
     */
    @Test
    fun `a bead stops at nothing, rings nothing and does not spring`() {
        for (flat in listOf(true, false)) {
            val heard = Heard()
            val dial = countdown { flatChrono = flat; soundListener = heard }
            val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
            val out = Math.hypot((bead.x - w / 2f).toDouble(), (bead.y - h / 2f).toDouble()).toFloat() / dial.dialRadiusForTest()
            val down = android.os.SystemClock.uptimeMillis()
            touch(dial, MotionEvent.ACTION_DOWN, bead, down)
            // From thirty degrees, five minutes, back to minus ninety.
            for (i in 1..30) {
                ShadowSystemClock.advanceBy(Duration.ofMillis(16))
                touch(dial, MotionEvent.ACTION_MOVE, at(dial, 30.0 - i * 4.0, out), down)
            }
            val held = dial.beadForTest(ClockView.Hand.MINUTE)!!
            val where = degreesOf(held)
            val what = if (flat) "the flat countdown" else "the digits' countdown"
            println("MEASURE $what wound back past the top: the bead at %.1f degrees, the screen at ${dial.readoutText()}, ${heard.hours} bells".format(where))
            assertEquals("$what: where the bead is held", 0.0, minOf(where, 360.0 - where), 1.5)
            assertEquals("$what: the screen", "00:00:00", dial.readoutText())
            assertEquals("$what: bells asked for", 0, heard.hours)
            // Held at nothing it has passed no hour, so it beeps for none.
            assertEquals("$what: beeps asked for at nothing", 0, heard.beeps)
            touch(dial, MotionEvent.ACTION_UP, at(dial, -90.0, out), down)
            assertEquals("$what: what it was set to", 0L, set)
            assertFalse("$what: springs back", dial.handInPlay())
        }
        // The dial with hands keeps its hands' ways: past the top is an
        // hour gone by, and below nothing they spring back up to it.
        val heard = Heard()
        val hands = countdown(screen = false) { soundListener = heard }
        // Taken by its body, beyond the hour hand's reach: at its tip is
        // the band the second hand is caught in.
        val r = 0.62f
        val minute = at(hands, degreesOf(hands.handTipForTest(ClockView.Hand.MINUTE)), r)
        val down = android.os.SystemClock.uptimeMillis()
        touch(hands, MotionEvent.ACTION_DOWN, minute, down)
        for (i in 1..30) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            touch(hands, MotionEvent.ACTION_MOVE, at(hands, 30.0 - i * 4.0, r), down)
        }
        assertEquals("the hand taken", ClockView.Hand.MINUTE, hands.grabbedHandForTest())
        println("MEASURE the hands wound back past the top: the screen at ${hands.readoutText()}, ${heard.hours} bells")
        assertTrue("the hands wound back past the top asked for no bell", heard.hours >= 1)
        touch(hands, MotionEvent.ACTION_UP, at(hands, -90.0, r), down)
        assertTrue("the hands below nothing do not spring back", hands.handInPlay())
    }

    @Test
    fun `the small bead is the seconds`() {
        val dial = countdown()
        val seconds = dial.beadForTest(ClockView.Hand.SECOND)!!
        // It stands at the top, on five minutes and no seconds.
        assertEquals("the seconds' bead, across", w / 2f, seconds.x, 2f)
        // Away from the top, where the crown is, to a quarter past.
        drag(dial, seconds, 90.0)
        assertEquals("what the countdown was set to", 5 * 60_000L + 15_000L, set)
        // And a dial told to have no second hand has no bead for one.
        assertEquals(null, countdown { showSecondHand = false }.beadForTest(ClockView.Hand.SECOND))
    }

    @Test
    fun `there is no hour hand to take hold of, and no hand anywhere but a bead`() {
        val dial = countdown()
        // Where the hands nobody could see were: the minute hand pointing
        // at thirty degrees, the hour hand a little way round from the top.
        for ((what, p) in listOf(
            "where the minute hand was, half-way along" to at(dial, 30.0, 0.40f),
            "where the hour hand was" to at(dial, 2.5, 0.35f),
            "the middle of the screen" to at(dial, 90.0, 0.30f),
            "the other side of the dial" to at(dial, 200.0, 0.60f),
            "the track, a long way from either bead" to at(dial, 200.0, dial.beadTrackForTest(200.0) / dial.dialRadiusForTest())
        )) {
            dial.grabHandNear(p.x, p.y)
            assertEquals("what a finger on $what takes hold of", null, dial.grabbedHandForTest())
            // And a real one dragged from there sets nothing.
            drag(dial, p, 250.0)
            assertEquals("what a drag from $what set", null, set)
        }
        // The same places on a dial with hands, which is how it was: the
        // first of them is a hand.
        val hands = countdown(screen = false)
        val along = at(hands, 30.0, 0.40f)
        hands.grabHandNear(along.x, along.y)
        assertTrue("a dial with hands has stopped giving them to a finger", hands.grabbedHandForTest() != null)
        // On the bead it is the bead, and nowhere is it the hour: there
        // is no third bead, for the hours, to be drawn or taken.
        assertEquals("the bead of the hours", null, dial.beadForTest(ClockView.Hand.HOUR))
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        dial.grabHandNear(bead.x, bead.y)
        assertEquals(ClockView.Hand.MINUTE, dial.grabbedHandForTest())
        dial.releaseForTest()
        for (degrees in 0 until 360 step 5) {
            for (out in listOf(0.2f, 0.4f, 0.6f, 0.8f, 0.875f, 0.95f)) {
                val p = at(dial, degrees.toDouble(), out)
                dial.grabHandNear(p.x, p.y)
                assertFalse("a finger at $degrees degrees, $out out, took the hour hand", dial.grabbedHandForTest() == ClockView.Hand.HOUR)
                dial.releaseForTest()
            }
        }
    }

    @Test
    fun `running, the ring is what is left and nothing on it can be moved`() {
        val dial = countdown()
        dial.chronoSettable = false
        dial.chronoRunning = true
        standing = 12 * 60_000L + 20_000L
        val twelve = shoot(dial, "beads-running")
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        dial.grabHandNear(bead.x, bead.y)
        assertEquals("what a finger on the bead of a running countdown takes", null, dial.grabbedHandForTest())
        drag(dial, bead, 200.0)
        assertEquals(null, set)
        // Three minutes on there is less of the track lit.
        standing = 9 * 60_000L + 20_000L
        val nine = shoot(dial)
        val lit = ClockThemes.MIDNIGHT.decimal
        // How much of the track is lit, counted along the track itself:
        // the digits in the middle are lit too, and say something else.
        fun litDegrees(map: Bitmap): Int =
            (0 until 360).count { degrees ->
                val p = at(dial, degrees + 0.5, dial.beadTrackForTest(degrees + 0.5) / dial.dialRadiusForTest())
                apart(map.getPixel(p.x.toInt(), p.y.toInt()), lit) < 40
            }
        println("MEASURE degrees of the track lit with 12:20 left: ${litDegrees(twelve)}; with 9:20: ${litDegrees(nine)}")
        // Six degrees to the minute, and a bead's width at the end of it.
        assertEquals("degrees lit with 12:20 left", 74f, litDegrees(twelve).toFloat(), 6f)
        assertEquals("degrees lit with 9:20 left", 56f, litDegrees(nine).toFloat(), 6f)
        // And the halo that says a bead can be taken is not there to say it.
        dial.chronoSettable = true
        dial.chronoRunning = false
        val still = shoot(dial)
        assertFalse("a bead that can be moved looks like one that cannot", still.sameAs(nine))
        // Looked for where it is: just outside the bead, towards the
        // middle of the dial, on the bare face. The two pictures differ
        // in other things too — a pusher changes colour — and were
        // saying nothing about this one.
        val now = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val r = dial.dialRadiusForTest()
        val far = Math.hypot((now.x - w / 2f).toDouble(), (now.y - h / 2f).toDouble()).toFloat()
        val inX = (now.x + (w / 2f - now.x) / far * r * 0.052f * 1.35f).toInt()
        val inY = (now.y + (h / 2f - now.y) / far * r * 0.052f * 1.35f).toInt()
        val face = ClockThemes.MIDNIGHT.face
        println("MEASURE beside the bead: ${apart(still.getPixel(inX, inY), face)} from the face's colour standing still, ${apart(nine.getPixel(inX, inY), face)} running")
        assertTrue("no halo round a bead that can be taken", apart(still.getPixel(inX, inY), face) > 50)
        assertTrue("a halo round a bead that cannot", apart(nine.getPixel(inX, inY), face) < 20)
    }

    /**
     * Where the two beads are together a finger gets the larger, which
     * is the one most countdowns are set with; the smaller is taken
     * where it stands apart.
     */
    @Test
    fun `where the two beads are together it is the minutes' that is taken`() {
        val dial = countdown()
        standing = 5 * 60_000L + 5_000L
        shoot(dial)
        val minutes = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val seconds = dial.beadForTest(ClockView.Hand.SECOND)!!
        val between = Math.hypot((minutes.x - seconds.x).toDouble(), (minutes.y - seconds.y).toDouble())
        assertTrue("the two beads are $between apart, which is not together", between < 12.0)
        assertEquals(ClockView.Hand.MINUTE, dial.beadNearForTest(minutes.x, minutes.y))
        // And half-way between the two of them, where it could be
        // either. Squarely on the smaller it is the smaller still, which
        // nobody could do on purpose with the two this close.
        assertEquals(
            ClockView.Hand.MINUTE,
            dial.beadNearForTest((minutes.x + seconds.x) / 2f, (minutes.y + seconds.y) / 2f)
        )
        // Apart, each is its own.
        standing = 5 * 60_000L + 20_000L
        shoot(dial)
        val apartNow = dial.beadForTest(ClockView.Hand.SECOND)!!
        assertEquals(ClockView.Hand.SECOND, dial.beadNearForTest(apartNow.x, apartNow.y))
        val own = dial.beadForTest(ClockView.Hand.MINUTE)!!
        assertEquals(ClockView.Hand.MINUTE, dial.beadNearForTest(own.x, own.y))
    }

    @Test
    fun `a pusher under the track is still a pusher, unless the bead is on it`() {
        var started = 0
        // Seven and a half minutes: the bead at forty-five degrees, a
        // thumb's width inside the pusher that starts the countdown.
        val dial = countdown { onChronoStartStop = { started++ } }
        standing = 7 * 60_000L + 30_000L
        shoot(dial)
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        drag(dial, bead, 120.0)
        assertEquals("the countdown was started by a finger on the bead", 0, started)
        assertEquals(20 * 60_000L, set)
        // The pusher itself, out on the case, with the bead gone elsewhere.
        val pusher = at(dial, 45.0, 1.03f)
        val down = android.os.SystemClock.uptimeMillis()
        touch(dial, MotionEvent.ACTION_DOWN, pusher, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        touch(dial, MotionEvent.ACTION_UP, pusher, down)
        assertEquals("presses of the pusher", 1, started)
    }

    // ---------------------------------------------------------------- the app

    @Test
    fun `the countdown of the clock made of digits is set by its bead`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putString(Prefs.THEME, "terminal")
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            app.goToForTest(Card.REVERSE)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            val dial = app.countdownForTest()!!
            assertTrue("the digits' countdown has hands", dial.lcdChrono)
            val bead = dial.beadForTest(ClockView.Hand.MINUTE)
            assertTrue("the digits' countdown has no bead", bead != null)
            val before = app.countdownRemainingForTest()
            // Round to twenty-five minutes.
            val down = android.os.SystemClock.uptimeMillis()
            val cx = dial.width / 2f
            val cy = dial.height / 2f
            val out = Math.hypot((bead!!.x - cx).toDouble(), (bead.y - cy).toDouble())
            val from = Math.toDegrees(Math.atan2((bead.x - cx).toDouble(), (cy - bead.y).toDouble()))
            fun on(degrees: Double) = PointF(
                cx + (Math.sin(Math.toRadians(degrees)) * out).toFloat(),
                cy - (Math.cos(Math.toRadians(degrees)) * out).toFloat()
            )
            touch(dial, MotionEvent.ACTION_DOWN, bead, down)
            var sweep = (150.0 - from) % 360.0
            if (sweep < 0) sweep += 360.0
            for (i in 1..40) {
                ShadowSystemClock.advanceBy(Duration.ofMillis(16))
                touch(dial, MotionEvent.ACTION_MOVE, on(from + sweep * i / 40), down)
            }
            ShadowSystemClock.advanceBy(Duration.ofMillis(120))
            touch(dial, MotionEvent.ACTION_UP, on(150.0), down)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            println("MEASURE the digits' countdown: ${before / 1000} s before the bead was moved, ${app.countdownRemainingForTest() / 1000} s after")
            assertEquals("what the app's countdown stands at", 25 * 60_000L, app.countdownRemainingForTest())
            val screen = app.findViewById<View>(android.R.id.content)
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, screen.width, screen.height)
            shoot(screen, "digital-countdown-beads")
        }
        // On the dial that has hands the same card has none.
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().goToForTest(Card.REVERSE)
            assertEquals(null, c.get().countdownForTest()!!.beadForTest(ClockView.Hand.MINUTE))
        }
    }
}
