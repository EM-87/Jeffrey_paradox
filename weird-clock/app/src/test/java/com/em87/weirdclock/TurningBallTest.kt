package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The ball under a finger: that the ground goes as the finger does and not
 * a step at a time — see [BallTurn] — that a turn costs a few paintings and
 * not one for every step of it, and that it is sharp until it is really on
 * the move and again as soon as it has stopped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TurningBallTest {

    private val noon = DailyImageStore.msOf("2026-06-21")!! + 12 * 3_600_000L
    private val minute = 60_000L
    private val size = 1000

    /** A white island of cloud, round and with a soft edge, four degrees across at 20° north and by longitude [LON]. */
    private val island = SatelliteClouds.Field(1440, 720, ByteArray(1440 * 720) { at ->
        val lat = 90.0 - (at / 1440 + 0.5) / 4.0
        val lon = (at % 1440 + 0.5) / 4.0 - 180.0
        val off = hypot((lon - LON) * Math.cos(Math.toRadians(20.0)), lat - 20.0)
        ((3.0 - off) * 250).coerceIn(0.0, 250.0).toInt().toByte()
    })

    private fun globe(cloud: Sky? = island): HemisphereView = HemisphereView(ApplicationProvider.getApplicationContext()).apply {
        theme = ClockThemes.MIDNIGHT
        view = Hemisphere.View.GLOBE
        atMs = noon
        sunAt = -90.0
        hourRing = false
        showSun = false
        showMoon = false
        moonlight = false
        located = false
        clouds = cloud
        measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        layout(0, 0, size, size)
    }

    private fun picture(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun pass(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(ms))

    /** Where the island is in [seen], as the middle of what is whiter in it than in [bare]: in its blue, for what is under it is sand. */
    private fun found(seen: Bitmap, bare: Bitmap): Pair<Double, Double> {
        var x = 0.0
        var y = 0.0
        var all = 0.0
        for (py in 0 until size) for (px in 0 until size) {
            val more = (seen.getPixel(px, py) and 0xFF) - (bare.getPixel(px, py) and 0xFF)
            if (more < 40) continue
            x += px * more.toDouble()
            y += py * more.toDouble()
            all += more
        }
        assertTrue("the island is not in the picture", all > 0)
        return x / all + 0.5 to y / all + 0.5
    }

    /** And where it is on the ball at [ms]: [r] is how big that is on the glass. */
    private fun really(ms: Long, r: Double): Pair<Double, Double> {
        val sub = Hemisphere.subsolar(ms)
        val at = Hemisphere.project(Hemisphere.View.GLOBE, 20.0, LON, sub[1], -90.0)
        return size / 2 + r * at[0] to size / 2 + r * at[1]
    }

    /** How far the ball reaches from its middle, off how far apart two places of it are. */
    private fun radius(v: HemisphereView): Double = v.worldRadiusForTest().toDouble()

    private val queue = ArrayDeque<Runnable>()
    private fun answer() {
        while (queue.isNotEmpty()) {
            queue.removeFirst().run()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    @Before
    fun aPhoneThatHasBeenOnForAWhile() = pass(60_000L)

    @After
    fun tidy() {
        TimeKeeper.standingAtForTest = null
    }

    /** A quarter of a degree a minute, and not a degree and a half every six. */
    @Test
    fun `the ground goes with the sun and not by steps`() {
        val world = globe()
        val bare = globe(null)
        var worst = 0.0
        for (n in 0..12) {
            val ms = noon + n * minute
            val (x, y) = found(picture(world.apply { atMs = ms }), picture(bare.apply { atMs = ms }))
            val (rx, ry) = really(ms, radius(world))
            worst = maxOf(worst, hypot(x - rx, y - ry))
        }
        println("MEASURE by the minute, at most ${"%.2f".format(worst)} points from where it is")
        assertTrue("the island is $worst points from where it is", worst < 0.9)
    }

    /**
     * Turned a quarter of the way round at fifteen degrees a second, it is
     * painted a few times and is where it is at every frame of it.
     */
    @Test
    fun `under a finger it is painted seldom and is always where it is`() {
        val worlds = listOf(island, null).map { cloud -> globe(cloud).apply { finer = java.util.concurrent.Executor { } } }
        for (one in worlds) picture(one)
        val before = worlds[0].bakesForTest()
        var worst = 0.0
        val frames = 160
        for (n in 1..frames) {
            pass(16)
            val wound = n * minute
            val (seen, bare) = worlds.map { picture(it.apply { windForTest(wound) }) }
            if (n % 8 != 0) continue
            val (x, y) = found(seen, bare)
            val (rx, ry) = really(noon + wound, radius(worlds[0]))
            worst = maxOf(worst, hypot(x - rx, y - ry))
        }
        val painted = worlds[0].bakesForTest() - before
        println("MEASURE forty degrees under a finger: painted $painted times, at most ${"%.2f".format(worst)} points from where it is")
        assertTrue("painted $painted times for ${frames / 4} degrees", painted in 5..12)
        assertTrue("the island is $worst points from where it is", worst < 1.6)
    }

    /** Let go of, it is painted once more where it stands, and is then the picture of one that never moved. */
    @Test
    fun `it stops as the picture of a world that never moved`() {
        for (way in listOf(1, -1)) {
            val world = globe().apply { finer = java.util.concurrent.Executor { } }
            picture(world)
            for (n in 1..23) {
                pass(16)
                picture(world.apply { windForTest(way * n * minute) })
            }
            val moving = world.bakesForTest()
            pass(HemisphereView.STILL_MS)
            val rest = picture(world)
            assertEquals("not painted again when it had stopped", moving + 1, world.bakesForTest())
            val stood = picture(globe().apply { windForTest(way * 23 * minute) })
            // To a level: the light is worked out for the sun's height to a quarter of a degree, by whoever comes first.
            assertEquals("not the world as it is there", 0.0, apart(rest, stood).toDouble(), 1.0)
            pass(1_000L)
            picture(world)
            assertEquals("and painted once more for nothing", moving + 1, world.bakesForTest())
        }
    }

    /** The furthest any point of the two is apart, of 255. */
    private fun apart(a: Bitmap, b: Bitmap, where: (x: Int, y: Int) -> Boolean = { _, _ -> true }): Int {
        var most = 0
        for (y in 0 until size) for (x in 0 until size) if (where(x, y)) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            for (shift in intArrayOf(0, 8, 16)) most = maxOf(most, abs((p shr shift and 0xFF) - (q shr shift and 0xFF)))
        }
        return most
    }

    /** In focus it stays so for a nudge, and is painted fine again behind it without going out. */
    @Test
    fun `a nudge does not put it out of focus`() {
        val world = globe().apply { finer = java.util.concurrent.Executor { queue.addLast(it) } }
        picture(world)
        pass(HemisphereView.STILL_MS)
        picture(world)
        answer()
        picture(world)
        pass(HemisphereView.FOCUS_MS)
        picture(world)
        assertEquals("not in focus to begin with", 1f, world.focusForTest(), 0f)
        for (n in 1..10) {
            pass(16)
            picture(world.apply { windForTest(n * minute) })
            assertEquals("out of focus at $n", 1f, world.focusForTest(), 0f)
            assertTrue("a fine one sent for on the move", queue.isEmpty())
        }
        pass(HemisphereView.STILL_MS)
        picture(world)
        assertEquals("out of focus on stopping", 1f, world.focusForTest(), 0f)
        assertEquals("no fine one sent for where it stopped", 1, queue.size)
        answer()
        picture(world)
        assertEquals("out of focus as it came", 1f, world.focusForTest(), 0f)
        // And turned far enough it is the one that keeps up.
        for (n in 11..40) {
            pass(16)
            picture(world.apply { windForTest(n * minute) })
        }
        assertEquals("fine on the move", 0f, world.focusForTest(), 0f)
    }

    /** By night the edge the ball turns away from is as dark as the edge of one that is painted there. */
    @Test
    fun `no day shows round the edge of the night`() {
        val moved = globe(null).apply { sunAt = 90.0; finer = java.util.concurrent.Executor { } }
        picture(moved)
        // The way there, and to the far end of what a picture is turned.
        for (n in 1..11) {
            pass(16)
            picture(moved.apply { windForTest(n * minute) })
        }
        val seen = picture(moved)
        val there = picture(globe(null).apply { sunAt = 90.0; atMs = noon + 11 * minute })
        val r = radius(moved)
        // Where it is night on it in June, which is not at the top. A town
        // near the edge may be a point off: it is the whole of the edge that
        // is not to be brighter.
        fun edge(b: Bitmap): Double {
            var sum = 0L
            var n = 0
            for (y in 6 * size / 10 until size) for (x in 0 until size) {
                if (hypot(x + 0.5 - size / 2, y + 0.5 - size / 2) / r !in 0.985..0.997) continue
                sum += b.getPixel(x, y) shr 8 and 0xFF
                n++
            }
            return sum.toDouble() / n
        }
        println("MEASURE the edge of the night: ${"%.2f".format(edge(seen))} on the move and ${"%.2f".format(edge(there))} at rest")
        assertEquals("the day shows at the edge of the night", edge(there), edge(seen), 0.3)
    }

    private companion object {
        /** Where the island is: in the middle of the day at noon in Greenwich. */
        const val LON = 5.0
    }
}
