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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The chronographs of the face that is a turning world, which are charts
 * and not a drawing of a watch.
 *
 * Asked for from a phone, of a stopwatch that had just been given a bar
 * under its screen: better to keep to flat graphics there, and have done
 * with the illusion of a device with buttons and a crown. That face is
 * supposed to be the most advanced way of showing the time, the one
 * with the most in it, and a bar of progress has pixels enough — it can
 * change scale, be logarithmic, be bent into a circle to be longer.
 *
 * So: three rings for the three hands, a bar on a logarithmic scale,
 * digits on nothing and two signs to touch. Everything here is measured
 * off the picture: what is lit and how far, what is drawn where the
 * watch was, what a finger on a sign does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FlatChronographTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val w = 1000
    private val h = 1400
    private val page = 0xFF0E1118.toInt()
    private val night = ClockThemes.MIDNIGHT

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

    /** What a dial is reading: each its own, so that one made later does not move one made before. */
    private class Reading(var ms: Long)

    private var latest = Reading(0L)

    /** The reading of the dial made last, which is the one a test is working. */
    private var reading: Long
        get() = latest.ms
        set(value) {
            latest.ms = value
        }

    private var started = 0
    private var cleared = 0
    private var crowned = 0

    /** A chronograph on a card by itself: charts, unless [watch] asks for the drawing of one. */
    private fun chrono(at: Long, watch: Boolean = false, dress: ClockView.() -> Unit = {}): ClockView {
        val mine = Reading(at)
        latest = mine
        started = 0
        cleared = 0
        crowned = 0
        return ClockView(context).apply {
            theme = night
            chronoProvider = { mine.ms }
            chronoButtons = true
            lcdChrono = true
            flatChrono = !watch
            onChronoStartStop = { started++ }
            onChronoReset = { cleared++ }
            onCrownTap = { crowned++ }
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

    private fun countdown(at: Long, dress: ClockView.() -> Unit = {}): ClockView =
        chrono(at) {
            bezelBeads = true
            chronoSettable = true
            onChronoAdjusted = { ms -> reading = ms }
            dress()
        }

    /** The view drawn on [on], which is the page's colour unless it is nothing at all. */
    private fun shoot(view: View, name: String? = null, on: Int = page): Bitmap {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(map)
        if (on != 0) canvas.drawColor(on)
        view.draw(canvas)
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${view.width}x${view.height}")
        }
        return map
    }

    private fun apart(p: Int, q: Int): Int =
        intArrayOf(0, 8, 16).sumOf { abs(((p shr it) and 0xFF) - ((q shr it) and 0xFF)) }

    /** A point [out] pixels from the middle of the dial, [degrees] clockwise from the top. */
    private fun round(dial: View, degrees: Double, out: Float): PointF {
        val a = Math.toRadians(degrees)
        return PointF(dial.width / 2f + sin(a).toFloat() * out, dial.height / 2f - cos(a).toFloat() * out)
    }

    private fun touch(dial: View, action: Int, p: PointF, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, p.x, p.y, 0)
        dial.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun tap(dial: View, p: PointF) {
        val down = android.os.SystemClock.uptimeMillis()
        touch(dial, MotionEvent.ACTION_DOWN, p, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        touch(dial, MotionEvent.ACTION_UP, p, down)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    /** A finger put down at [from] and taken round the dial to [toDegrees], at the distance it came down at. */
    private fun drag(dial: ClockView, from: PointF, toDegrees: Double) {
        val down = android.os.SystemClock.uptimeMillis()
        val out = hypot(from.x - dial.width / 2f, from.y - dial.height / 2f)
        val fromDegrees = Math.toDegrees(
            Math.atan2((from.x - dial.width / 2f).toDouble(), (dial.height / 2f - from.y).toDouble())
        )
        var sweep = (toDegrees - fromDegrees) % 360.0
        if (sweep < 0) sweep += 360.0
        touch(dial, MotionEvent.ACTION_DOWN, from, down)
        val steps = maxOf(12, (sweep / 6.0).toInt())
        for (i in 1..steps) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            touch(dial, MotionEvent.ACTION_MOVE, round(dial, fromDegrees + sweep * i / steps, out), down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(120))
        touch(dial, MotionEvent.ACTION_UP, round(dial, fromDegrees + sweep, out), down)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    }

    private fun colourOf(hand: ClockView.Hand): Int = when (hand) {
        ClockView.Hand.SECOND -> night.secondHand
        ClockView.Hand.MINUTE -> night.decimal
        ClockView.Hand.HOUR -> night.tick
    }

    /**
     * How a ring looks in [map], walked round its middle a twentieth of
     * a degree at a time: the angle of the last place it is lit, and
     * how many degrees of it are lit in all.
     */
    private fun lit(dial: ClockView, map: Bitmap, hand: ClockView.Hand): Pair<Double, Double> {
        val ring = dial.ringForTest(hand)!!
        var last = 0.0
        var count = 0
        for (step in 0 until 7200) {
            val degrees = step * 0.05
            val p = round(dial, degrees, ring[0])
            if (apart(map.getPixel(p.x.roundToInt(), p.y.roundToInt()), colourOf(hand)) < 70) {
                last = degrees
                count++
            }
        }
        return last to count * 0.05
    }

    /**
     * Where a ring that should be lit to [degrees] is seen to stop: there,
     * unless that is in one of the twelve cuts, where there is nothing to
     * be lit, and then at the near edge of the cut.
     */
    private fun seenTo(dial: ClockView, hand: ClockView.Hand, degrees: Double): Double {
        val ring = dial.ringForTest(hand)!!
        val half = Math.toDegrees(dial.dialRadiusForTest() * 0.012 / ring[0]) / 2.0
        val cut = Math.round(degrees / 30.0) * 30.0
        return if (abs(degrees - cut) <= half) (cut - half).coerceAtLeast(0.0) else degrees
    }

    /** Where the bar stops being lit in [map], along its middle line. */
    private fun barLitTo(dial: ClockView, map: Bitmap): Float {
        val bar = dial.logBarForTest()!!
        val y = ((bar.top + bar.bottom) / 2f).roundToInt()
        var last = bar.left
        for (x in bar.left.toInt()..bar.right.toInt()) {
            if (apart(map.getPixel(x, y), night.decimal) < 70) last = x.toFloat()
        }
        return last
    }

    // ------------------------------------------------------- no watch

    @Test
    fun `there is no case, no rim, no crown, no pusher and no glass`() {
        // On nothing at all, so that whatever is drawn can be told from
        // whatever is not.
        val charts = chrono(11 * 60_000L + 11_110L)
        val watch = chrono(11 * 60_000L + 11_110L, watch = true)
        val r = charts.dialRadiusForTest()
        val drawn = shoot(charts, on = 0)
        val drawnWatch = shoot(watch, on = 0)
        // Where the watch has them, asked of the watch: its case is the
        // shape of a stopwatch with a screen, not of the circle the
        // charts are drawn in.
        val places = listOf(
            "the crown" to watch.pusherForTest(3),
            "the pusher that started it" to watch.pusherForTest(1),
            "the pusher that cleared it" to watch.pusherForTest(2),
            "the rim" to round(charts, 100.0, watch.caseEdgeForTest(100.0).toFloat()),
            "the face, over the digits" to round(charts, 0.0, r * 0.45f),
            "the face, beside the bar" to round(charts, 200.0, r * 0.62f),
            "the glass under the digits" to PointF(w / 2f, h / 2f + r * 0.13f)
        )
        for ((what, p) in places) {
            val x = p.x.roundToInt()
            val y = p.y.roundToInt()
            assertEquals("a chronograph that is charts has something drawn where $what was", 0, drawn.getPixel(x, y) ushr 24)
            // And the same place on the drawing of a watch, which is
            // what says these are the places.
            assertEquals("the drawing of a watch has nothing at $what", 255, drawnWatch.getPixel(x, y) ushr 24)
        }
        // And no unlit bars behind the digits: every pixel of the row is
        // the colour the digits are lit in. A row of ones is mostly
        // unlit bars, on a screen.
        //
        // Told by colour, among the pixels with enough in them to have
        // one: an unlit bar is grey, and a fifth as strong as a lit one.
        val top = h / 2f - r * 0.10f
        var ink = 0
        var other = 0
        for (y in (top - r * 0.12f).toInt()..(top + r * 0.12f).toInt()) {
            for (x in (w / 2f - r * 0.66f).toInt()..(w / 2f + r * 0.66f).toInt()) {
                val p = drawn.getPixel(x, y)
                if (p ushr 24 < 20) continue
                if (apart(p, night.decimal) < 100) ink++ else other++
            }
        }
        // And there are unlit bars to find, on the drawing of a watch:
        // the pixels of its screen that are neither its glass nor the lit
        // colour. Counted over its own screen, whose case is sized by a
        // radius of its own. (Counted first as whatever was near the
        // colour of the minute marks, which on this theme the unlit bars
        // are not — it was finding the soft edges of the lit ones.)
        val glass = ScreenFrame.glass(night.face)
        var unlit = 0
        val rw = watch.dialRadiusForTest()
        for (y in (h / 2f - rw * 0.12f).toInt()..(h / 2f + rw * 0.12f).toInt()) {
            for (x in (w / 2f - rw * 0.66f).toInt()..(w / 2f + rw * 0.66f).toInt()) {
                val p = drawnWatch.getPixel(x, y)
                if (apart(p, glass) > 30 && apart(p, night.decimal) >= 100) unlit++
            }
        }
        println("MEASURE the unlit bars on the screen of a watch: $unlit pixels")
        assertTrue("the count would find unlit bars: $unlit on a screen", unlit > 5_000)
        println("MEASURE the row of digits on nothing: $ink pixels lit, $other of any other colour")
        assertTrue("the digits are drawn: $ink", ink > 2_000)
        assertEquals("pixels in the row that are not the lit colour", 0, other)
        shoot(charts, "flat-stopwatch-elevens")
    }

    @Test
    fun `the digits are as large as the rings leave room for, and inside them`() {
        // Eleven seconds: nothing of the minutes' ring is lit but a
        // sliver at the top, so whatever is the digits' colour across
        // the middle is the digits.
        val dial = chrono(11_110L)
        val map = shoot(dial)
        val r = dial.dialRadiusForTest()
        val hours = dial.ringForTest(ClockView.Hand.HOUR)!!
        val inner = hours[0] - hours[1] / 2f
        var farthest = 0f
        var left = w
        var right = 0
        var top = h
        var bottom = 0
        for (y in (h / 2f - r * 0.4f).toInt()..(h / 2f + r * 0.2f).toInt()) {
            for (x in 0 until w) {
                if (apart(map.getPixel(x, y), night.decimal) > 40) continue
                farthest = maxOf(farthest, hypot(x - w / 2f, y - h / 2f))
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
        }
        println("MEASURE the digits: ${right - left} across and ${bottom - top} tall, reaching %.3f of the radius; the rings begin at %.3f".format(farthest / r, inner / r))
        assertTrue("the digits reach $farthest and the rings begin at $inner", farthest < inner - r * 0.04f)
        assertTrue("the row is ${right - left} across on a dial of radius $r", right - left > r * 1.15f)
        assertTrue("the digits are ${bottom - top} tall", bottom - top > r * 0.2f)
    }

    @Test
    fun `nothing of a clock's face is on it either`() {
        // The token of the sky hangs where the bar is, on a dial that
        // has one, and a chronograph can be asked to wear it.
        val plain = shoot(chrono(83_450L), on = 0)
        val asked = shoot(chrono(83_450L) { showMoonPhase = true; showDate = true }, on = 0)
        var differ = 0
        for (y in 0 until h) for (x in 0 until w) if (plain.getPixel(x, y) != asked.getPixel(x, y)) differ++
        assertEquals("pixels the sky's token and the date have put on the charts", 0, differ)
        // On the drawing of a watch the token is there.
        val watch = shoot(chrono(83_450L, watch = true), on = 0)
        val watchAsked = shoot(chrono(83_450L, watch = true) { showMoonPhase = true }, on = 0)
        var token = 0
        for (y in 0 until h) for (x in 0 until w) if (watch.getPixel(x, y) != watchAsked.getPixel(x, y)) token++
        assertTrue("the token on a watch: $token pixels", token > 200)
    }

    // ---------------------------------------------------------- rings

    @Test
    fun `each ring is lit as far round as its hand would point`() {
        for ((ms, name) in listOf(
            15_000L to "fifteen seconds",
            16_400L to "sixteen seconds and four tenths",
            20 * 60_000L + 33_000L to "twenty minutes and thirty-three seconds",
            5 * 3_600_000L + 42 * 60_000L + 17_000L to "five hours forty-two and seventeen",
            11 * 3_600_000L + 59 * 60_000L + 59_900L to "a tenth of a second short of twelve hours"
        )) {
            val dial = chrono(ms)
            val map = shoot(dial, "flat-rings-${ms / 1000}".takeIf { ms == 15_000L })
            val seconds = ms / 1000.0
            val expected = mapOf(
                ClockView.Hand.SECOND to seconds % 60.0 / 60.0 * 360.0,
                ClockView.Hand.MINUTE to seconds / 60.0 % 60.0 / 60.0 * 360.0,
                ClockView.Hand.HOUR to seconds / 3600.0 % 12.0 / 12.0 * 360.0
            )
            for ((hand, degrees) in expected) {
                val (end, sum) = lit(dial, map, hand)
                println("MEASURE at $name the ${hand.name.lowercase()}s' ring is lit to %.2f° (%.2f° wanted), %.1f° of it in all".format(end, degrees, sum))
                assertEquals("what the ${hand.name}'s ring says it is lit to at $name", degrees.toFloat(), dial.ringForTest(hand)!![2], 0.05f)
                // Under half a degree there is not a pixel of it to find.
                if (seenTo(dial, hand, degrees) >= 0.5) {
                    assertEquals("where the ${hand.name}'s ring stops being lit at $name", seenTo(dial, hand, degrees), end, 0.3)
                } else {
                    assertEquals("the ${hand.name}'s ring, lit at $name", 0.0, sum, 0.3)
                }
                // All of it up to there but the twelve cuts, each under a degree.
                assertTrue("how much of the ${hand.name}'s ring is lit at $name: $sum of $degrees", sum <= degrees + 0.3 && sum >= degrees - 12.5)
            }
        }
    }

    @Test
    fun `the rings are three, the seconds outermost, and each is cut in twelve`() {
        val dial = chrono(59_900L + 59 * 60_000L + 11 * 3_600_000L)
        val map = shoot(dial)
        val r = dial.dialRadiusForTest()
        val rings = ClockView.Hand.entries.associateWith { dial.ringForTest(it)!! }
        val s = rings[ClockView.Hand.SECOND]!!
        val m = rings[ClockView.Hand.MINUTE]!!
        val hr = rings[ClockView.Hand.HOUR]!!
        println("MEASURE the rings: seconds %.3f of the radius out and %.3f thick, minutes %.3f and %.3f, hours %.3f and %.3f".format(s[0] / r, s[1] / r, m[0] / r, m[1] / r, hr[0] / r, hr[1] / r))
        assertTrue("the seconds' ring is the outermost", s[0] > m[0] && m[0] > hr[0])
        // They do not touch one another, and the outermost is inside
        // where the rim was.
        assertTrue("the seconds' ring reaches the rim", s[0] + s[1] / 2f < r * 0.96f)
        assertTrue("the seconds' and minutes' rings touch", s[0] - s[1] / 2f > m[0] + m[1] / 2f + r * 0.015f)
        assertTrue("the minutes' and hours' rings touch", m[0] - m[1] / 2f > hr[0] + hr[1] / 2f + r * 0.015f)
        // And a turn of the outermost is the longest bar there is room
        // for: how many pixels a second is, and a tenth.
        val perSecond = 2.0 * Math.PI * s[0] / 60.0
        println("MEASURE a second on the outer ring is %.1f pixels here, a tenth %.1f; on a phone 1080 across, %.1f and %.1f".format(perSecond, perSecond / 10, perSecond * 1080 / w, perSecond * 108 / w))
        assertTrue("a second is $perSecond pixels of the outer ring", perSecond > 40.0)
        // Twelve cuts in each, where the page shows through.
        for ((hand, ring) in rings) {
            var cuts = 0
            var inCut = false
            for (step in 0 until 7200) {
                val p = round(dial, step * 0.05 + 2.0, ring[0])
                val here = apart(map.getPixel(p.x.roundToInt(), p.y.roundToInt()), page) < 12
                if (here && !inCut) cuts++
                inCut = here
            }
            assertEquals("cuts in the ${hand.name}'s ring", 12, cuts)
        }
    }

    @Test
    fun `a tenth of a second can be seen on the outer ring`() {
        // Twelve seconds and not ten, which is where a cut is.
        val before = chrono(12_000L)
        val after = chrono(12_100L)
        val a = lit(before, shoot(before), ClockView.Hand.SECOND).first
        val b = lit(after, shoot(after), ClockView.Hand.SECOND).first
        val ring = before.ringForTest(ClockView.Hand.SECOND)!!
        val pixels = Math.toRadians(b - a) * ring[0]
        println("MEASURE a tenth of a second moves the end of the outer ring %.2f° — %.1f pixels".format(b - a, pixels))
        assertEquals("degrees a tenth of a second is", 0.6, b - a, 0.11)
        assertTrue("pixels a tenth of a second is: $pixels", pixels >= 3.5)
    }

    @Test
    fun `a ring whose hand is switched off is not drawn`() {
        val dial = chrono(15_000L) { showSecondHand = false }
        assertNull(dial.ringForTest(ClockView.Hand.SECOND))
        assertNotNull(dial.ringForTest(ClockView.Hand.MINUTE))
        val map = shoot(dial, on = 0)
        val with = chrono(15_000L)
        val out = with.ringForTest(ClockView.Hand.SECOND)!![0]
        for (degrees in listOf(10.0, 45.0, 200.0)) {
            val p = round(dial, degrees, out)
            assertEquals("the seconds' ring at $degrees°", 0, map.getPixel(p.x.roundToInt(), p.y.roundToInt()) ushr 24)
        }
    }

    @Test
    fun `a dial that runs the other way has rings and a bar that do`() {
        val dial = chrono(15_000L) { mirrored = true }
        val map = shoot(dial)
        val ring = dial.ringForTest(ClockView.Hand.SECOND)!!
        val left = round(dial, 315.0, ring[0])
        val right = round(dial, 45.0, ring[0])
        assertTrue("lit on the left", apart(map.getPixel(left.x.roundToInt(), left.y.roundToInt()), night.secondHand) < 70)
        assertFalse("lit on the right", apart(map.getPixel(right.x.roundToInt(), right.y.roundToInt()), night.secondHand) < 70)
        val bar = dial.logBarForTest()!!
        val y = ((bar.top + bar.bottom) / 2f).roundToInt()
        assertTrue("the bar lit at its right end", apart(map.getPixel(bar.right.toInt() - 20, y), night.decimal) < 70)
        assertFalse("the bar lit at its left end", apart(map.getPixel(bar.left.toInt() + 20, y), night.decimal) < 70)
        assertTrue("a second is at the right end", dial.logMarkForTest(1_000L)!! > dial.logMarkForTest(60_000L)!!)
    }

    // ------------------------------------------------------------ bar

    @Test
    fun `every tenfold is the same step along the bar`() {
        val ends = ArrayList<Float>()
        var bar = android.graphics.RectF()
        for (ms in listOf(1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L)) {
            val dial = chrono(ms)
            bar = dial.logBarForTest()!!
            ends += barLitTo(dial, shoot(dial, "flat-bar-${ms / 1000}".takeIf { ms == 100_000L }))
        }
        val steps = ends.zipWithNext { a, b -> b - a }
        println("MEASURE the bar is ${bar.width().roundToInt()} pixels; lit to ${ends.map { (it - bar.left).roundToInt() }} at 1, 10, 100, 1000 and 10000 s; steps ${steps.map { it.roundToInt() }}")
        assertEquals("lit at one second", bar.left, ends[0], 1.5f)
        // To the pixel each end is found at.
        val tenfold = (ends.last() - ends.first()) / steps.size
        for (step in steps) assertEquals("a tenfold, in pixels", tenfold, step, 2f)
        assertTrue("a tenfold is $tenfold pixels", tenfold > 80f)
        // Under a second nothing, a day and over all of it.
        val under = chrono(900L)
        assertEquals("lit under a second", bar.left, barLitTo(under, shoot(under)), 0.5f)
        for (ms in listOf(86_400_000L, 90 * 3_600_000L)) {
            val full = chrono(ms)
            assertEquals("lit at ${ms / 3_600_000} hours", bar.right, barLitTo(full, shoot(full)), 2.5f)
        }
        // And the bar is clear of the digits above it and inside the
        // innermost ring at both ends.
        val dial = chrono(0L)
        val hours = dial.ringForTest(ClockView.Hand.HOUR)!!
        val inner = hours[0] - hours[1] / 2f
        for (corner in listOf(PointF(bar.left, bar.bottom), PointF(bar.right, bar.bottom))) {
            val out = hypot(corner.x - w / 2f, corner.y - h / 2f)
            assertTrue("a corner of the bar is $out out and the rings begin at $inner", out < inner - 20f)
        }
    }

    @Test
    fun `the lengths that have names are marked and named under it`() {
        val dial = chrono(0L)
        val map = shoot(dial, on = 0)
        val bar = dial.logBarForTest()!!
        val r = dial.dialRadiusForTest()
        val places = LogScale.NAMED.map { (ms, name) -> name to dial.logMarkForTest(ms)!! }
        println("MEASURE names under the bar at ${places.map { "${it.first} ${(it.second - bar.left).roundToInt()}" }}")
        assertEquals(listOf("1s", "10s", "1m", "10m", "1h", "10h"), places.map { it.first })
        for ((name, x) in places) {
            // A notch right under the bar, and type under the notch.
            val notch = (bar.bottom + r * 0.03f).roundToInt()
            assertTrue("a notch at $name", map.getPixel(x.roundToInt(), notch) ushr 24 > 100)
            var ink = 0
            for (y in (bar.bottom + r * 0.062f).toInt()..(bar.bottom + r * 0.13f).toInt()) {
                for (dx in -22..22) if (map.getPixel(x.roundToInt() + dx, y) ushr 24 > 100) ink++
            }
            assertTrue("the name $name under its notch: $ink pixels of it", ink > 40)
        }
        // No name runs into the next.
        for ((a, b) in places.zipWithNext()) assertTrue("${a.first} and ${b.first} are ${b.second - a.second} apart", b.second - a.second > 70f)
    }

    @Test
    fun `the scale is a second to a day, and the same both ways`() {
        assertEquals(0f, LogScale.along(0L), 0f)
        assertEquals(0f, LogScale.along(1_000L), 0f)
        assertEquals(1f, LogScale.along(86_400_000L), 0f)
        assertEquals(1f, LogScale.along(Long.MAX_VALUE / 2), 0f)
        // A length is a length whichever way it is counted.
        assertEquals(LogScale.along(90_000L), LogScale.along(-90_000L), 0f)
        var last = -1f
        for (ms in listOf(1_001L, 2_000L, 9_999L, 60_000L, 3_599_999L, 3_600_000L, 86_399_999L)) {
            val here = LogScale.along(ms)
            assertTrue("the scale goes on rising at $ms", here > last)
            last = here
            assertEquals("and back from $ms", ms.toDouble(), LogScale.at(here).toDouble(), ms * 0.001 + 1.0)
        }
        val step = LogScale.along(10_000L) - LogScale.along(1_000L)
        assertEquals(step, LogScale.along(600_000L) - LogScale.along(60_000L), 1e-6f)
        assertEquals(step, LogScale.along(36_000_000L) - LogScale.along(3_600_000L), 1e-6f)
        // The notches between the names: all inside the scale, rising,
        // and none of them a name.
        val notches = LogScale.NOTCHES.toList()
        assertEquals(notches.sorted(), notches)
        assertEquals(notches.distinct(), notches)
        assertTrue(notches.all { it > LogScale.FIRST_MS && it < LogScale.LAST_MS })
        assertTrue(LogScale.NAMED.none { it.first in notches })
        assertTrue("twenty hours is notched and fifty is not", 20 * 3_600_000L in notches && 50 * 3_600_000L !in notches)
        // Two to nine and twenty to fifty of seconds and of minutes,
        // and of hours as far as a day goes: thirty-three.
        assertEquals(2_000L, notches.first())
        assertEquals(20 * 3_600_000L, notches.last())
        for (unit in listOf(1_000L, 60_000L, 3_600_000L)) {
            for (n in 2..9) assertTrue("$n of $unit is not notched", unit * n in notches)
        }
        for (unit in listOf(1_000L, 60_000L)) {
            for (n in listOf(20, 30, 40, 50)) assertTrue("$n of $unit is not notched", unit * n in notches)
        }
        assertEquals(33, notches.size)
    }

    @Test
    fun `laps are marked over the bar, and the length a countdown was set to`() {
        val watch = chrono(0L) { chronoLaps = true; chronoRunning = true }
        reading = 31_200L
        watch.recordLap()
        reading = 95_400L
        watch.recordLap()
        reading = 754_860L
        val map = shoot(watch, "flat-stopwatch-running")
        val bar = watch.logBarForTest()!!
        val r = watch.dialRadiusForTest()
        val over = (bar.top - r * 0.03f).roundToInt()
        fun marked(m: Bitmap, x: Float): Boolean =
            (-2..2).any { apart(m.getPixel(x.roundToInt() + it, over), night.tick) < 110 }
        for (lap in listOf(31_200L, 95_400L)) {
            assertTrue("a mark over the bar at the lap taken at $lap", marked(map, watch.logMarkForTest(lap)!!))
        }
        for (other in listOf(10_000L, 60_000L, 754_860L, 3_600_000L)) {
            assertFalse("a mark over the bar at $other, where no lap was", marked(map, watch.logMarkForTest(other)!!))
        }
        // A countdown: one mark, at what it was set to, and it is
        // not the shape a lap is.
        val running = countdown(192_000L) {
            chronoSettable = false
            chronoRunning = true
            chronoTotal = { 300_000L }
            secondReadout = { 108_000L }
        }
        val counting = shoot(running, "flat-countdown-running")
        assertTrue("a mark at the length set", marked(counting, running.logMarkForTest(300_000L)!!))
        assertFalse("a mark at what is left", marked(counting, running.logMarkForTest(192_000L)!!))
        val wide = (-12..12).count { apart(counting.getPixel(running.logMarkForTest(300_000L)!!.roundToInt() + it, (bar.top - r * 0.045f).roundToInt()), night.tick) < 110 }
        val thin = (-12..12).count { apart(map.getPixel(watch.logMarkForTest(31_200L)!!.roundToInt() + it, (bar.top - r * 0.045f).roundToInt()), night.tick) < 110 }
        println("MEASURE across the top of a mark: the length set $wide pixels, a lap $thin")
        assertTrue("the length set is a wedge ($wide across its top) and a lap a line ($thin)", wide >= thin + 6)
        // And none where it has not been told one.
        val untold = countdown(192_000L)
        assertFalse(marked(shoot(untold), untold.logMarkForTest(300_000L)!!))
    }

    // ---------------------------------------------------------- signs

    @Test
    fun `the two signs say what they will do`() {
        val running = chrono(12_000L) { chronoLaps = true; chronoRunning = true }
        assertEquals(FlatGlyph.PAUSE, running.flatGlyphForTest(1))
        assertEquals(FlatGlyph.LAP, running.flatGlyphForTest(2))
        val held = chrono(12_000L) { chronoLaps = true }
        assertEquals(FlatGlyph.START, held.flatGlyphForTest(1))
        assertEquals(FlatGlyph.RESET, held.flatGlyphForTest(2))
        val cleared = chrono(0L) { chronoLaps = true; secondThoughts = { true } }
        assertEquals(FlatGlyph.START, cleared.flatGlyphForTest(1))
        assertEquals(FlatGlyph.RESTORE, cleared.flatGlyphForTest(2))
        val new = chrono(0L) { chronoLaps = true; secondThoughts = { false } }
        assertEquals(null, new.flatGlyphForTest(2))
        // A countdown takes no laps: running, its second sign clears it.
        val counting = countdown(12_000L) { chronoSettable = false; chronoRunning = true }
        assertEquals(FlatGlyph.PAUSE, counting.flatGlyphForTest(1))
        assertEquals(FlatGlyph.RESET, counting.flatGlyphForTest(2))
        // And a drawing of a watch has none.
        assertEquals(null, chrono(12_000L, watch = true).flatGlyphForTest(1))

        // Each is its own picture, and the two are where the thumbs
        // are: under the rings, one to each side.
        val size = (held.dialRadiusForTest() * 0.11f).roundToInt()
        fun cut(dial: ClockView, which: Int): Bitmap {
            val at = dial.flatControlForTest(which)!!
            return Bitmap.createBitmap(shoot(dial), at.x.roundToInt() - size, at.y.roundToInt() - size, 2 * size, 2 * size)
        }
        val pictures = mapOf(
            FlatGlyph.PAUSE to cut(running, 1), FlatGlyph.LAP to cut(running, 2),
            FlatGlyph.START to cut(held, 1), FlatGlyph.RESET to cut(held, 2),
            FlatGlyph.RESTORE to cut(cleared, 2)
        )
        val names = pictures.keys.toList()
        for (i in names.indices) for (j in i + 1 until names.size) {
            val a = pictures[names[i]]!!
            val b = pictures[names[j]]!!
            var differ = 0
            for (y in 0 until a.height) for (x in 0 until a.width) if (apart(a.getPixel(x, y), b.getPixel(x, y)) > 60) differ++
            assertTrue("${names[i]} and ${names[j]} are $differ pixels apart", differ > 250)
        }
        // Nothing where the second would be, with nothing for it to do.
        val bare = shoot(new, on = 0)
        val at = new.flatControlForTest(2)!!
        var drawn = 0
        for (y in -size..size) for (x in -size..size) if (bare.getPixel(at.x.roundToInt() + x, at.y.roundToInt() + y) ushr 24 != 0) drawn++
        assertEquals("pixels drawn where a sign would do nothing", 0, drawn)
        val start = held.flatControlForTest(1)!!
        val other = held.flatControlForTest(2)!!
        val ring = held.ringForTest(ClockView.Hand.SECOND)!!
        assertTrue("the sign that starts it is on the right", start.x > w / 2f && other.x < w / 2f)
        assertTrue("both are under the middle", start.y > h / 2f && other.y > h / 2f)
        for (p in listOf(start, other)) {
            val out = hypot(p.x - w / 2f, p.y - h / 2f)
            assertTrue("a sign $out out is clear of rings that reach ${ring[0] + ring[1] / 2f}", out - size > ring[0] + ring[1] / 2f)
            assertTrue("a sign is inside the view", p.x - size > 0 && p.x + size < w && p.y + size < h)
        }
        shoot(cleared, "flat-stopwatch-nothing")
        shoot(held, "flat-stopwatch-held")
    }

    @Test
    fun `and a finger on one does it`() {
        val running = chrono(12_000L) { chronoLaps = true; chronoRunning = true }
        tap(running, running.flatControlForTest(1)!!)
        assertEquals("started or held", 1, started)
        tap(running, running.flatControlForTest(2)!!)
        assertEquals("lapped or cleared", 1, cleared)
        assertEquals("the crown", 0, crowned)

        // At nought the second brings the last one back, which was the
        // crown's to do.
        val nothing = chrono(0L) { chronoLaps = true; secondThoughts = { true } }
        tap(nothing, nothing.flatControlForTest(2)!!)
        assertEquals("cleared, at nought", 0, cleared)
        assertEquals("the last one brought back", 1, crowned)

        // And with no last one there is nothing there to touch.
        val new = chrono(0L) { chronoLaps = true }
        tap(new, new.flatControlForTest(2)!!)
        assertEquals(0, cleared + crowned + started)

        // Where the crown and the pushers were there is nothing either.
        val held = chrono(12_000L)
        val r = held.dialRadiusForTest()
        for (degrees in listOf(0.0, 45.0, 315.0)) tap(held, round(held, degrees, r * 1.04f))
        assertEquals("touches where the watch's controls were", 0, started + cleared + crowned)
        // They are still there on the drawing of a watch.
        val watch = chrono(12_000L, watch = true)
        tap(watch, round(watch, 45.0, r * 1.04f))
        tap(watch, round(watch, 315.0, r * 1.04f))
        tap(watch, round(watch, 0.0, r * 1.04f))
        assertEquals(Triple(1, 1, 1), Triple(started, cleared, crowned))
        // And a watch has nothing where the signs are.
        tap(watch, held.flatControlForTest(1)!!)
        tap(watch, held.flatControlForTest(2)!!)
        assertEquals(Triple(1, 1, 1), Triple(started, cleared, crowned))

        // Not while the card is somebody else's.
        val away = chrono(12_000L) { chronoButtons = false }
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        tap(away, away.flatControlForTest(1)!!)
        assertEquals(0, started)
    }

    @Test
    fun `a touch on the digits of a countdown that is running is its second row`() {
        val counting = countdown(192_000L) {
            chronoSettable = false
            chronoRunning = true
            secondReadout = { null }
        }
        val digits = PointF(w / 2f, h / 2f - counting.dialRadiusForTest() * 0.10f)
        tap(counting, digits)
        assertEquals("the crown's other job", 1, crowned)
        assertEquals(0, started + cleared)
        // Not standing still, when there is no second row to show.
        val still = countdown(192_000L) { secondReadout = { null } }
        tap(still, digits)
        assertEquals(0, crowned)
        // And not on a stopwatch, which has none.
        val watch = chrono(192_000L) { chronoLaps = true; chronoRunning = true }
        tap(watch, digits)
        assertEquals(0, crowned + started + cleared)
    }

    @Test
    fun `the second row hangs under the digits and over the bar`() {
        val with = countdown(192_000L) {
            chronoSettable = false
            chronoRunning = true
            secondReadout = { 108_000L }
        }
        val without = countdown(192_000L) { chronoSettable = false; chronoRunning = true }
        val a = shoot(with, on = 0)
        val b = shoot(without, on = 0)
        var top = h
        var bottom = 0
        var count = 0
        for (y in 0 until h) for (x in 0 until w) if (a.getPixel(x, y) != b.getPixel(x, y)) {
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
            count++
        }
        val r = with.dialRadiusForTest()
        val bar = with.logBarForTest()!!
        println("MEASURE the second row: $count pixels, from ${top - h / 2} to ${bottom - h / 2} below the middle; the bar's marks begin at ${(bar.top - r * 0.06f - h / 2).roundToInt()}")
        assertTrue("a second row is drawn: $count pixels", count > 600)
        assertTrue("it starts under the first, at ${top - h / 2}", top > h / 2f - r * 0.005f)
        assertTrue("and ends over the bar's marks, at ${bottom - h / 2}", bottom < bar.top - r * 0.06f)
    }

    // ---------------------------------------------------------- beads

    @Test
    fun `a countdown's beads ride its rings, and it is set by them`() {
        val dial = countdown(5 * 60_000L)
        val minutes = dial.ringForTest(ClockView.Hand.MINUTE)!!
        val seconds = dial.ringForTest(ClockView.Hand.SECOND)!!
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val small = dial.beadForTest(ClockView.Hand.SECOND)!!
        assertEquals("how far out the minutes' bead is", minutes[0], hypot(bead.x - w / 2f, bead.y - h / 2f), 0.5f)
        assertEquals("how far out the seconds' bead is", seconds[0], hypot(small.x - w / 2f, small.y - h / 2f), 0.5f)
        val wanted = round(dial, 30.0, minutes[0])
        assertEquals(wanted.x, bead.x, 0.5f)
        assertEquals(wanted.y, bead.y, 0.5f)
        shoot(dial, "flat-countdown-set")

        drag(dial, bead, 120.0)
        assertEquals("what the countdown is set to", 20 * 60_000L.toDouble(), reading.toDouble(), 20_000.0)
        val (end, _) = lit(dial, shoot(dial), ClockView.Hand.MINUTE)
        assertEquals("where the minutes' ring is lit to, in degrees", reading / 60_000.0 * 6.0, end, 4.0)

        // The small one is the seconds, on the ring outside it.
        val second = countdown(5 * 60_000L)
        drag(second, second.beadForTest(ClockView.Hand.SECOND)!!, 90.0)
        assertEquals("seconds set by the small bead", 15_000.0, (reading % 60_000L).toDouble(), 1_500.0)

        // And nothing is taken hold of anywhere else on a ring.
        val elsewhere = countdown(5 * 60_000L)
        drag(elsewhere, round(elsewhere, 200.0, minutes[0]), 260.0)
        assertEquals(5 * 60_000L, reading)

        // Running, nothing can be moved.
        val counting = countdown(5 * 60_000L) { chronoSettable = false; chronoRunning = true }
        drag(counting, counting.beadForTest(ClockView.Hand.MINUTE)!!, 120.0)
        assertEquals(5 * 60_000L, reading)
        // And the halo that says a bead can be taken is not there to
        // say it: looked for just outside the bead, towards the middle,
        // in the gap between the minutes' ring and the hours'.
        val r = dial.dialRadiusForTest()
        fun beside(d: ClockView): Int {
            val at = d.beadForTest(ClockView.Hand.MINUTE)!!
            val far = hypot(at.x - w / 2f, at.y - h / 2f)
            val x = (at.x + (w / 2f - at.x) / far * r * 0.052f * 1.2f).roundToInt()
            val y = (at.y + (h / 2f - at.y) / far * r * 0.052f * 1.2f).roundToInt()
            return apart(shoot(d).getPixel(x, y), page)
        }
        val standing = countdown(5 * 60_000L)
        println("MEASURE beside the bead on its ring: ${beside(standing)} from the page's colour standing still, ${beside(counting)} running")
        assertTrue("no halo round a bead that can be taken", beside(standing) > 50)
        assertTrue("a halo round a bead that cannot", beside(counting) < 20)
    }

    /**
     * The two beads ride rings a thumb's width apart, and a finger
     * between them could be after either: the minutes' has it, unless
     * the finger is squarely on the seconds'.
     */
    @Test
    fun `between the two beads it is the minutes' that is taken`() {
        val dial = countdown(5 * 60_000L + 5_000L)
        val minutes = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val seconds = dial.beadForTest(ClockView.Hand.SECOND)!!
        val between = hypot(minutes.x - seconds.x, minutes.y - seconds.y)
        println("MEASURE the two beads at 5:05 are %.0f pixels apart".format(between))
        assertTrue("the beads are $between apart", between > 30f && between < 60f)
        assertEquals(ClockView.Hand.MINUTE, dial.beadNearForTest(minutes.x, minutes.y))
        assertEquals(ClockView.Hand.MINUTE, dial.beadNearForTest((minutes.x + seconds.x) / 2f, (minutes.y + seconds.y) / 2f))
        assertEquals(ClockView.Hand.SECOND, dial.beadNearForTest(seconds.x, seconds.y))
        // And there is no third, for the hours, on the innermost ring.
        assertNull(dial.beadForTest(ClockView.Hand.HOUR))
        val hours = round(dial, 0.4, dial.ringForTest(ClockView.Hand.HOUR)!![0])
        assertNull(dial.beadNearForTest(hours.x - 150f, hours.y))
    }

    /**
     * A bead can stand a finger's width from a sign: the minutes' at
     * twenty-two and a half is nearer the one that starts the countdown
     * than a finger is wide. On the bead it is the bead.
     */
    @Test
    fun `a bead beside a sign is still taken by a finger on it`() {
        val dial = countdown(22 * 60_000L + 30_000L)
        val bead = dial.beadForTest(ClockView.Hand.MINUTE)!!
        val sign = dial.flatControlForTest(1)!!
        val between = hypot(bead.x - sign.x, bead.y - sign.y)
        val finger = 48f * dial.resources.displayMetrics.density
        println("MEASURE the bead at 22:30 is %.0f pixels from the sign that starts it, and a finger on that is %.0f".format(between, finger))
        assertTrue("the bead is $between from the sign, which is not beside it", between < finger)
        tap(dial, bead)
        assertEquals("a touch on the bead started the countdown", 0, started)
        drag(dial, bead, 180.0)
        assertEquals("what the bead was taken to", 30 * 60_000L.toDouble(), reading.toDouble(), 45_000.0)
        // And on the sign it is the sign.
        tap(dial, sign)
        assertEquals("a touch on the sign", 1, started)
    }

    /**
     * A reading wound back past nothing has a sign in front of it, and
     * is a ninth thing in the row: it is made smaller for that, and
     * stays inside the rings.
     */
    @Test
    fun `a reading with a minus in front of it is still inside the rings`() {
        val dial = chrono(-5_250L)
        assertEquals("-00:05:25", dial.readoutText())
        val map = shoot(dial)
        val r = dial.dialRadiusForTest()
        val hours = dial.ringForTest(ClockView.Hand.HOUR)!!
        val inner = hours[0] - hours[1] / 2f
        var farthest = 0f
        for (y in (h / 2f - r * 0.4f).toInt()..(h / 2f + r * 0.2f).toInt()) {
            for (x in 0 until w) {
                if (apart(map.getPixel(x, y), night.decimal) > 40) continue
                val far = hypot(x - w / 2f, y - h / 2f)
                // Not the minutes' ring, which is the same colour.
                if (far > inner + hours[1]) continue
                farthest = maxOf(farthest, far)
            }
        }
        println("MEASURE nine characters reach %.3f of the radius; the rings begin at %.3f".format(farthest / r, inner / r))
        assertTrue("the row reaches $farthest and the rings begin at $inner", farthest < inner - r * 0.04f)
        assertTrue("the row is drawn at all: $farthest", farthest > r * 0.5f)
    }

    // ----------------------------------------------------- lap ghosts

    @Test
    fun `a lap changes nothing on the charts but the marks over the bar`() {
        // No ghosts of hands, which a dial with hands leaves and one
        // with a screen was leaving too: see [LapGhostsTest].
        val lapped = chrono(0L) { chronoLaps = true; chronoRunning = true }
        reading = 20_000L
        lapped.recordLap()
        reading = 50_000L
        lapped.recordLap()
        reading = 83_450L
        val bare = chrono(83_450L) { chronoLaps = true; chronoRunning = true }
        val a = shoot(lapped)
        val b = shoot(bare)
        val r = lapped.dialRadiusForTest()
        val bar = lapped.logBarForTest()!!
        var marks = 0
        var elsewhere = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (hypot(x - w / 2f, y - h / 2f) > r || a.getPixel(x, y) == b.getPixel(x, y)) continue
            if (y < bar.top && y > bar.top - r * 0.08f) marks++ else elsewhere++
        }
        println("MEASURE pixels two laps have changed on the charts: $marks over the bar, $elsewhere anywhere else")
        assertTrue("the laps are marked: $marks pixels", marks > 60)
        assertEquals("pixels two laps have changed anywhere else on the charts", 0, elsewhere)
    }

    // ------------------------------------------------------- the app

    private fun onACard(app: MainActivity, name: String?): Bitmap {
        val screen = app.findViewById<View>(android.R.id.content)
        screen.measure(
            View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
        )
        screen.layout(0, 0, screen.width, screen.height)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${screen.width}x${screen.height}")
        }
        return map
    }

    @Test
    fun `the turning world's chronographs are charts, and the digits' are still a watch`() {
        for (face in listOf(Face.HEMISPHERE, Face.DIGITAL, Face.ANALOG)) {
            prefs.edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .commit()
            AlarmStore.forget()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                app.goToForTest(Card.STOPWATCH)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                val stopwatch = app.findViewById<ClockView>(R.id.stopwatch_clock_view)
                val countdown = app.countdownForTest()!!
                val charts = face == Face.HEMISPHERE
                assertEquals("the stopwatch of $face is charts", charts, stopwatch.logBarForTest() != null)
                assertEquals("the countdown of $face is charts", charts, countdown.logBarForTest() != null)
                assertEquals("signs on the stopwatch of $face", charts, stopwatch.flatGlyphForTest(1) != null)
                assertEquals("beads on the countdown of $face", face != Face.ANALOG, countdown.beadForTest(ClockView.Hand.MINUTE) != null)
                if (!charts) return@use

                // Worked by its signs: started, lapped, held, cleared,
                // and brought back.
                assertEquals(FlatGlyph.START, stopwatch.flatGlyphForTest(1))
                assertEquals("nothing to clear or bring back on a new one", null, stopwatch.flatGlyphForTest(2))
                tap(stopwatch, stopwatch.flatControlForTest(1)!!)
                assertTrue("started by its sign", stopwatch.chronoRunning)
                assertEquals(FlatGlyph.LAP, stopwatch.flatGlyphForTest(2))
                ShadowSystemClock.advanceBy(Duration.ofMillis(83_450))
                tap(stopwatch, stopwatch.flatControlForTest(2)!!)
                assertEquals("laps taken by its sign", 1, stopwatch.exportLaps().size)
                ShadowSystemClock.advanceBy(Duration.ofMillis(41_000))
                onACard(app, "hemisphere-stopwatch-flat")
                tap(stopwatch, stopwatch.flatControlForTest(1)!!)
                assertFalse("held by its sign", stopwatch.chronoRunning)
                assertEquals(FlatGlyph.RESET, stopwatch.flatGlyphForTest(2))
                tap(stopwatch, stopwatch.flatControlForTest(2)!!)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                assertEquals("cleared by its sign", "00:00:00", stopwatch.readoutText())
                assertEquals(0, stopwatch.exportLaps().size)
                assertEquals("and the last run offered back", FlatGlyph.RESTORE, stopwatch.flatGlyphForTest(2))
                tap(stopwatch, stopwatch.flatControlForTest(2)!!)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                assertTrue("brought back by its sign: ${stopwatch.readoutText()}", stopwatch.readoutText()!!.startsWith("02:0"))

                // And the countdown: set by its bead, with the length
                // marked, started and cleared by its signs.
                app.goToForTest(Card.REVERSE)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                app.windCountdownForTest(5 * 60_000L)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                val bead = countdown.beadForTest(ClockView.Hand.MINUTE)!!
                val out = hypot(bead.x - countdown.width / 2f, bead.y - countdown.height / 2f)
                assertEquals("the bead is on the minutes' ring", countdown.ringForTest(ClockView.Hand.MINUTE)!![0], out, 0.5f)
                drag(countdown, bead, 150.0)
                assertEquals("what the app's countdown stands at", 25 * 60_000L.toDouble(), app.countdownRemainingForTest().toDouble(), 30_000.0)
                onACard(app, "hemisphere-countdown-flat")
                // With the length it has been set to marked over the bar.
                val alone = Bitmap.createBitmap(countdown.width, countdown.height, Bitmap.Config.ARGB_8888)
                countdown.draw(Canvas(alone))
                val bar = countdown.logBarForTest()!!
                val over = (bar.top - countdown.dialRadiusForTest() * 0.03f).roundToInt()
                val at = countdown.logMarkForTest(app.countdownRemainingForTest())!!.roundToInt()
                assertTrue(
                    "the app's countdown has the length it was set to marked over its bar",
                    (-2..2).any { (alone.getPixel(at + it, over) ushr 24) > 150 }
                )
                assertEquals(FlatGlyph.RESET, countdown.flatGlyphForTest(2))
                tap(countdown, countdown.flatControlForTest(1)!!)
                assertTrue("started by its sign", countdown.chronoRunning)
                assertEquals(FlatGlyph.PAUSE, countdown.flatGlyphForTest(1))
                assertEquals("a countdown takes no laps", FlatGlyph.RESET, countdown.flatGlyphForTest(2))
                tap(countdown, countdown.flatControlForTest(2)!!)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                assertEquals("cleared by its sign", 0L, app.countdownRemainingForTest())
                assertEquals("and the length offered back", FlatGlyph.RESTORE, countdown.flatGlyphForTest(2))
                tap(countdown, countdown.flatControlForTest(2)!!)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                assertEquals("brought back by its sign", 25 * 60_000L.toDouble(), app.countdownRemainingForTest().toDouble(), 30_000.0)
            }
        }
        assertTrue(Face.HEMISPHERE.chartsItsChronographs)
        assertFalse(Face.DIGITAL.chartsItsChronographs)
        assertFalse(Face.ANALOG.chartsItsChronographs)
        assertFalse(Face.SUNDIAL.chartsItsChronographs)
    }

    @Test
    fun `a screen reader is told a countdown's second control clears it`() {
        fun actions(dial: ClockView): List<String> {
            val info = android.view.accessibility.AccessibilityNodeInfo.obtain()
            dial.onInitializeAccessibilityNodeInfo(info)
            return info.actionList.mapNotNull { it.label?.toString() }
        }
        val lap = context.getString(R.string.a11y_lap)
        val reset = context.getString(R.string.a11y_reset)
        val watch = chrono(12_000L) { chronoLaps = true; chronoRunning = true }
        assertTrue("a running stopwatch offers a lap: ${actions(watch)}", lap in actions(watch) && reset !in actions(watch))
        val counting = countdown(12_000L) { chronoSettable = false; chronoRunning = true }
        assertTrue("a running countdown offers to clear it: ${actions(counting)}", reset in actions(counting) && lap !in actions(counting))
    }
}
