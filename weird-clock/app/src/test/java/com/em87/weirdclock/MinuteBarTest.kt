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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The bars of progress on the turning world's chronographs.
 *
 * Asked for from a phone: something would have to be done about the
 * chronographs of the hemisphere's clock, and the next thing on from a
 * row of digits is a bar of progress — a straight one for the stopwatch,
 * perhaps, and a round one for the countdown.
 *
 * The round one is the ring a countdown with a screen is wound by, which
 * has tests of its own. This is the straight one: a bar under the
 * stopwatch's screen that fills once a minute. Measured along the bar,
 * as how much of it is lit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MinuteBarTest {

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

    private var reading = 0L

    private fun stopwatch(at: Long, dress: ClockView.() -> Unit = {}): ClockView {
        reading = at
        return ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            chronoProvider = { reading }
            chronoButtons = true
            lcdChrono = true
            minuteBar = true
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

    private fun apart(p: Int, q: Int): Int =
        intArrayOf(0, 8, 16).sumOf { kotlin.math.abs(((p shr it) and 0xFF) - ((q shr it) and 0xFF)) }

    /** How much of the bar is lit, along its middle, as a share of its length; and where the lit part ends. */
    private fun lit(dial: ClockView, map: Bitmap): Pair<Float, Float> {
        val bar = dial.minuteBarForTest()!!
        val y = ((bar.top + bar.bottom) / 2f).toInt()
        val colour = ClockThemes.MIDNIGHT.decimal
        var n = 0
        var last = bar.left
        for (x in bar.left.toInt() until bar.right.toInt()) {
            if (apart(map.getPixel(x, y), colour) < 40) {
                n++
                last = x.toFloat()
            }
        }
        return n / bar.width() to (last - bar.left) / bar.width()
    }

    @Test
    fun `the bar is as full as the minute is gone`() {
        for ((ms, name) in listOf(
            0L to "nothing", 15_000L to "a quarter", 30_000L to "half", 45_000L to "three quarters",
            59_900L to "all but a tenth of a second",
            // And into the next minute, and the hour after.
            75_000L to "a quarter, a minute on", 3_600_000L + 30_000L to "half, an hour on"
        )) {
            val dial = stopwatch(ms)
            val map = shoot(dial, "minute-bar-${ms / 1000}".takeIf { ms == 45_000L || ms == 15_000L })
            val (share, end) = lit(dial, map)
            val expected = (ms % 60_000L) / 60_000f
            println("MEASURE the bar at ${ms / 1000.0} s ($name): lit to %.3f of its length".format(end))
            // Where the lit part ends is the minute. A little is lost to
            // the notches cut in it at every ten seconds.
            assertEquals("where the bar is lit to at $ms ms", expected, if (expected == 0f) share else end, 0.012f)
            assertTrue("how much of the bar is lit at $ms ms: $share of it", share <= expected + 0.01f && share >= expected * 0.93f - 0.01f)
        }
    }

    @Test
    fun `it has a notch at every ten seconds, and lies clear of the screen and the rim`() {
        val dial = stopwatch(59_900L)
        val map = shoot(dial)
        val bar = dial.minuteBarForTest()!!
        val y = ((bar.top + bar.bottom) / 2f).toInt()
        val face = ClockThemes.MIDNIGHT.face
        for (i in 1..5) {
            val x = (bar.left + bar.width() * i / 6f).toInt()
            assertTrue("no notch at ${i * 10} seconds", apart(map.getPixel(x, y), face) < 30)
            // And lit either side of it.
            assertTrue("the notch at ${i * 10} seconds is a gap", apart(map.getPixel(x - 12, y), ClockThemes.MIDNIGHT.decimal) < 40)
        }
        val r = dial.dialRadiusForTest()
        val cy = h / 2f
        // Below the screen, which reaches a fifth of a radius down from
        // the middle with its shadow, and inside the dial at both ends.
        assertTrue("the bar is across the screen: ${(bar.top - cy) / r} radii down", bar.top - cy > r * 0.30f)
        val corner = Math.hypot((bar.right - w / 2f).toDouble(), (bar.bottom - cy).toDouble()) / r
        println("MEASURE the bar: %.2f to %.2f radii below the middle, its ends %.2f radii out".format((bar.top - cy) / r, (bar.bottom - cy) / r, corner))
        assertTrue("the bar's ends are $corner radii out", corner < 0.90)
    }

    @Test
    fun `it runs the other way on a dial that does`() {
        val dial = stopwatch(15_000L) { mirrored = true }
        val map = shoot(dial)
        val bar = dial.minuteBarForTest()!!
        val y = ((bar.top + bar.bottom) / 2f).toInt()
        val colour = ClockThemes.MIDNIGHT.decimal
        assertTrue("the right end is dark", apart(map.getPixel((bar.right - 20).toInt(), y), colour) < 40)
        assertTrue("the left end is lit", apart(map.getPixel((bar.left + 20).toInt(), y), colour) > 150)
    }

    @Test
    fun `only a stopwatch with a screen has one`() {
        // Not a dial with hands, whose second hand is this already.
        val hands = stopwatch(15_000L) { lcdChrono = false }
        assertEquals(null, hands.minuteBarForTest())
        assertTrue("a dial with hands changed", shoot(hands).sameAs(shoot(stopwatch(15_000L) { lcdChrono = false; minuteBar = false })))
        // Not a countdown, which has its ring.
        val countdown = stopwatch(15_000L) { bezelBeads = true; chronoSettable = true }
        assertEquals(null, countdown.minuteBarForTest())
        assertTrue("a countdown has no ring", countdown.beadForTest(ClockView.Hand.MINUTE) != null)
        // And not one that was not asked.
        val plain = stopwatch(15_000L) { minuteBar = false }
        assertEquals(null, plain.minuteBarForTest())
        assertFalse("the bar is not in the picture at all", shoot(plain).sameAs(shoot(stopwatch(15_000L))))
    }

    @Test
    fun `the turning world's stopwatch has the bar and its countdown the ring, and the digits' have neither bar`() {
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
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
                val stopwatch = app.findViewById<ClockView>(R.id.stopwatch_clock_view)
                val countdown = app.countdownForTest()!!
                assertEquals("a bar on the stopwatch of $face", face == Face.HEMISPHERE, stopwatch.minuteBarForTest() != null)
                assertEquals("a bar on the countdown of $face", null, countdown.minuteBarForTest())
                assertEquals("a ring on the countdown of $face", face != Face.ANALOG, countdown.beadForTest(ClockView.Hand.MINUTE) != null)
                if (face == Face.HEMISPHERE) {
                    val screen = app.findViewById<View>(android.R.id.content)
                    screen.measure(
                        View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
                    )
                    screen.layout(0, 0, screen.width, screen.height)
                    shoot(screen, "hemisphere-stopwatch-bar")
                    app.goToForTest(Card.REVERSE)
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
                    screen.measure(
                        View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
                    )
                    screen.layout(0, 0, screen.width, screen.height)
                    shoot(screen, "hemisphere-countdown-ring")
                }
            }
        }
        assertTrue(Face.HEMISPHERE.barsItsMinute)
        assertFalse(Face.DIGITAL.barsItsMinute)
    }
}
