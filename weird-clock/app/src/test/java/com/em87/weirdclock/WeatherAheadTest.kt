package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Yendo al futuro también saltaban nubes… no hay nubes en el futuro."
 *
 * The rule by itself — how much of the present's weather is left ahead of
 * now, and whose a world turned there wears — and the same on the glass:
 * the veil and the day's photograph going, a little at a time, as the
 * world is turned on through a quarter of a day, and not there after it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherAheadTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val hour = 3_600_000L
    private val noon = DailyImageStore.msOf("2026-06-21")!! + 12 * hour

    @Test
    fun `all of it up to now, half of it three hours on, none six hours on`() {
        assertEquals(1f, WeatherAhead.left(-400L * 24 * hour), 0f)
        assertEquals(1f, WeatherAhead.left(0L), 0f)
        assertEquals(0.5f, WeatherAhead.left(3 * hour), 1e-6f)
        assertEquals(0f, WeatherAhead.left(6 * hour), 0f)
        assertEquals(0f, WeatherAhead.left(Long.MAX_VALUE), 0f)
        var last = 1f
        for (minutes in 1..6 * 60) {
            val left = WeatherAhead.left(minutes * 60_000L)
            assertTrue("it came back at $minutes minutes", left <= last)
            assertTrue("it jumped at $minutes minutes", last - left < 0.005f)
            last = left
        }
        // And no corner at either end, where a finger would feel it start.
        assertEquals("ten minutes on", 1f, WeatherAhead.left(10 * 60_000L), 0.005f)
        assertEquals("ten minutes from none", 0f, WeatherAhead.left(6 * hour - 10 * 60_000L), 0.005f)
    }

    @Test
    fun `its own up to now, now's for a quarter of a day, and nobody's after`() {
        assertEquals(noon - 5 * hour, WeatherAhead.whose(noon - 5 * hour, noon))
        assertEquals(noon, WeatherAhead.whose(noon, noon))
        assertEquals(noon, WeatherAhead.whose(noon + 5 * hour, noon))
        assertEquals(null, WeatherAhead.whose(noon + 6 * hour, noon))
    }

    private fun globe(): HemisphereView = HemisphereView(context).apply {
        theme = ClockThemes.MIDNIGHT
        view = Hemisphere.View.NORTH
        hourRing = false
        showSun = false
        showMoon = false
        moonlight = false
        located = false
        atMs = noon
        measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, 600, 600)
    }

    /** The mean grey of the lit half of the world, which stands still on the glass while the world turns under it. */
    private fun lit(v: HemisphereView): Double {
        val b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        var sum = 0.0
        var n = 0
        for (y in 200 until 400 step 4) for (x in 330 until 480 step 4) {
            val c = b.getPixel(x, y)
            sum += (Color.red(c) + Color.green(c) + Color.blue(c)) / 3.0
            n++
        }
        return sum / n
    }

    /**
     * How much of what the weather does to the world is on it, turned
     * [ahead] hours on from now: against the same world at that hour, with
     * all of it and with none.
     */
    private fun share(ahead: Long, dress: HemisphereView.() -> Unit): Double {
        val bare = lit(globe().apply { atMs = noon + ahead * hour })
        val whole = lit(globe().apply { dress(); atMs = noon + ahead * hour })
        assertTrue("the weather does nothing to the world: $bare against $whole", whole - bare > 30)
        return (lit(globe().apply { dress(); windForTest(ahead * hour) }) - bare) / (whole - bare)
    }

    private fun goes(name: String, dress: HemisphereView.() -> Unit) {
        val seen = listOf(0L, 1L, 3L, 5L, 6L, 24L).map { it to share(it, dress) }
        println("MEASURE the $name left on the world ahead of now: " + seen.joinToString { "${it.first} h ${"%.3f".format(it.second)}" })
        // The cloud's shadow under it goes as well, which is not quite in step.
        for ((h, s) in seen) assertEquals("$h hours ahead", WeatherAhead.left(h * hour).toDouble(), s, 0.05)
        for ((h, s) in seen.takeLast(2)) assertEquals("$h hours ahead there is some left", 0.0, s, 1e-9)
    }

    /**
     * And the first of it comes on: a world opens in its map alone, and
     * the clouds it is handed a moment later are not on it all at once.
     */
    @Test
    fun `the first of the weather comes on over a moment`() {
        val queue = ArrayDeque<Runnable>()
        val white = cloudOf(Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.WHITE) })
        val world = globe().apply {
            cloudsOn = { white }
            lookUp = java.util.concurrent.Executor { queue.addLast(it) }
        }
        val bare = lit(world)
        while (queue.isNotEmpty()) queue.removeFirst().run()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("handed its clouds, and has them on", bare, lit(world), 3.0)
        var last = 0f
        for (step in 1..40) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            val shown = world.weatherShownForTest()
            assertTrue("it went back at $step", shown >= last)
            assertTrue("it jumped at $step: $last to $shown", shown - last < 0.35f)
            last = shown
        }
        assertEquals("never all of it", 1f, last, 0f)
        assertTrue("and no brighter for it", lit(world) - bare > 30)
    }

    @Test
    fun `the veil goes a little at a time as the world is turned on`() =
        goes("veil") { clouds = SatelliteClouds.Field(4, 2, ByteArray(8) { 217.toByte() }) }

    @Test
    fun `the photograph goes the same way and leaves the month's map`() =
        goes("photograph") {
            photo = SatellitePhoto.Picture(1024, 512, IntArray(1024 * 512) { 0xFFF0F0F0.toInt() })
        }
}
