package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.concurrent.Executor

/**
 * The mountains on the glass: which side of the Andes has the sun, in the
 * morning and in the evening and on every way there is of looking at the
 * world; that they keep up with a world that is turned, and come as fine as
 * it when it stops; and where there are to be none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReliefOnTheGlobeTest {

    private val size = 800
    private val march = DailyImageStore.msOf("2026-03-20")!!
    private val hour = 3_600_000L

    private fun globe(which: Hemisphere.View, ms: Long): HemisphereView = HemisphereView(ApplicationProvider.getApplicationContext()).apply {
        theme = ClockThemes.MIDNIGHT
        view = which
        latitude = -20.0
        longitude = -65.0
        atMs = ms
        hourRing = false
        showSun = false
        showMoon = false
        moonlight = false
        located = false
        measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        layout(0, 0, size, size)
    }

    private fun picture(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun pass(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(ms))

    /** Where a place is on the glass. */
    private fun HemisphereView.spot(lat: Double, lon: Double): Pair<Float, Float>? {
        val sub = underSunForTest()
        val pinned = if (view == Hemisphere.View.HERE) Hemisphere.hereSunAt(sub[1], longitude) else sunAt
        val at = Hemisphere.project(view, lat, lon, sub[1], pinned, if (view == Hemisphere.View.HERE) latitude else 0.0)
        val r = worldRadiusForTest()
        return if (at[2] < 0.15) null else (size / 2f + at[0].toFloat() * r) to (size / 2f + at[1].toFloat() * r)
    }

    /** How bright a world is about a place, of one of the same without its mountains. */
    private fun share(v: HemisphereView, with: Bitmap, flat: Bitmap, lat: Double, lon: Double): Double? {
        val (x, y) = v.spot(lat, lon) ?: return null
        var a = 0.0
        var b = 0.0
        for (dy in -2..2) for (dx in -2..2) {
            for ((which, to) in listOf(with to 0, flat to 1)) {
                val c = which.getPixel(x.toInt() + dx, y.toInt() + dy)
                val sum = ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
                if (to == 0) a += sum else b += sum
            }
        }
        return a / b
    }

    /** The world without its mountains, for as long as [what] is done. */
    private fun <T> level(what: () -> T): T {
        flattened = true
        return try { what() } finally { flattened = false }
    }

    private var flattened: Boolean
        get() = HemisphereView.level
        set(value) { HemisphereView.level = value }

    @Before
    @After
    fun mountains() {
        HemisphereView.level = false
        SpringsForTest.fresh()
    }

    // The two sides of the Andes at 27° south: the slope to the Pacific and the one to the plains.
    private val west = -27.0 to -69.6
    private val east = -27.0 to -66.6

    @Test
    fun `the Andes have the sun on the side it is on`() {
        for (which in listOf(Hemisphere.View.GLOBE, Hemisphere.View.SOUTH, Hemisphere.View.HERE)) {
            val seen = listOf(12, 21).map { at ->
                val v = globe(which, march + at * hour)
                // The world is brought round until they are on this side of it.
                if (which == Hemisphere.View.GLOBE) v.sunAt = if (at == 12) 0.0 else -180.0
                val with = picture(v)
                val flat = level { globe(which, march + at * hour).apply { sunAt = v.sunAt }.let { picture(it) } }
                share(v, with, flat, west.first, west.second) to share(v, with, flat, east.first, east.second)
            }
            println("MEASURE ${which.key}: morning $seen")
            val (morning, evening) = seen
            assertNotNull("$which: they are not to be seen", morning.first)
            assertNotNull("$which: they are not to be seen in the evening", evening.first)
            assertTrue("$which: in the morning the east has it: $morning", morning.second!! > morning.first!! + 0.15)
            assertTrue("$which: in the evening the west has: $evening", evening.first!! > evening.second!! + 0.15)
        }
    }

    @Test
    fun `they go with the sun as the world is turned, and come fine when it stops`() {
        for (which in listOf(Hemisphere.View.GLOBE, Hemisphere.View.SOUTH)) {
            val jobs = ArrayDeque<Runnable>()
            val v = globe(which, march + 13 * hour)
            v.finer = Executor { jobs += it }
            if (which == Hemisphere.View.GLOBE) v.sunAt = -30.0
            fun rest() {
                repeat(6) {
                    pass(HemisphereView.STILL_MS + 20)
                    picture(v)
                    while (jobs.isNotEmpty()) jobs.removeFirst().run()
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    pass(HemisphereView.FOCUS_MS + 20)
                    picture(v)
                }
            }
            rest()
            assertEquals("$which: fine at rest", 1f, v.focusForTest(), 0f)
            val before = v.groundLightingsForTest()
            // Turned four hours under a finger.
            for (n in 1..48) {
                v.windForTest(n * 5 * 60_000L)
                pass(16)
                picture(v)
            }
            val on = v.groundLightingsForTest() - before
            println("MEASURE $which: lit $on times in four hours")
            assertTrue("$which: it was lit $on times", on in 5..48)
            assertEquals("$which: and half as fine on the move", HemisphereView.BAKE / 2, v.reliefForTest()!!.width)
            rest()
            // As one that has stood there all along.
            val still = globe(which, march + 17 * hour).apply { finer = Executor { it.run() }; sunAt = v.sunAt }
            repeat(4) {
                pass(HemisphereView.STILL_MS + 20)
                picture(still)
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                pass(HemisphereView.FOCUS_MS + 20)
            }
            val a = picture(v)
            val b = picture(still)
            var worst = 0
            for (y in 0 until size step 2) for (x in 0 until size step 2) {
                val p = a.getPixel(x, y)
                val q = b.getPixel(x, y)
                for (s in listOf(0, 8, 16)) worst = maxOf(worst, Math.abs(((p shr s) and 0xFF) - ((q shr s) and 0xFF)))
            }
            // The night's mask is worked out to a quarter of a degree of the sun, by whichever came first.
            assertTrue("$which: when it stops it is as if it had stood there: $worst", worst <= 4)
        }
    }

    @Test
    fun `none on a photograph, nor on a world that is not lit`() {
        val v = globe(Hemisphere.View.SOUTH, march + 12 * hour)
        v.lit = false
        picture(v)
        assertNull(v.reliefForTest())
        assertEquals(0, v.groundLightingsForTest())
    }

    @Test
    fun `a world on a screen does not wait for them`() {
        EarthHeights.forgetForTest()
        val jobs = ArrayDeque<Runnable>()
        val v = globe(Hemisphere.View.SOUTH, march + 12 * hour)
        v.lookUp = Executor { jobs += it }
        fun drain() {
            while (jobs.isNotEmpty()) {
                jobs.removeFirst().run()
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
            }
        }
        // Its projection first, and the ground without them.
        picture(v)
        assertNull("the thread that draws read them", EarthHeights.ready())
        drain()
        picture(v)
        drain()
        picture(v)
        assertNotNull("they came", v.reliefForTest())
        // And a picture that is wanted finished has them in it.
        EarthHeights.forgetForTest()
        assertNotNull(globe(Hemisphere.View.SOUTH, march + 12 * hour).also { picture(it) }.reliefForTest())
    }
}
