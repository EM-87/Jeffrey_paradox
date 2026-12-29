package com.em87.weirdclock

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock

/**
 * "¿Te encuentras a gusto con el reloj de arena? Especialmente teniendo en
 * cuenta el nivel matemático y de exigencia de lo demás." As a clock, yes;
 * as sand, no. The heap stood at forty one degrees in a count of three
 * minutes and at eleven in one of an hour, the sand above was let down flat,
 * and what fell did not fall as things fall. This asks of the new sand what
 * can be asked of sand: that none is lost, that what is above is what is
 * left, that it stands at the angle dry sand stands at, and that it takes as
 * long to fall as the glass is tall.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w412dp-h732dp-420dpi")
class SandInTheGlassTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun glass(theme: ClockTheme = ClockThemes.byKey("daylight")): SandHourglassView = SandHourglassView(context).apply {
        this.theme = theme
        measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY))
        layout(0, 0, 1080, 1920)
    }

    private val map = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)

    private fun frame(view: SandHourglassView, ms: Long = 16L) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
        map.eraseColor(view.theme.face)
        view.draw(Canvas(map))
    }

    private fun shot(name: String) {
        File("build/screenshots").apply { mkdirs() }
        File("build/screenshots", "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name")
    }

    /** A count, told to the glass once a second as the app does, and gone on with a frame at a time. */
    private inner class Count(val view: SandHourglassView, val total: Long, share: Double, gx: Float = 0f, gy: Float = 1f) {
        private var endsAt = SystemClock.uptimeMillis() + (total * share).toLong()
        private var toldAt = Long.MIN_VALUE / 2
        val left: Long get() = max(0L, endsAt - SystemClock.uptimeMillis())
        val bed: SandBed get() = view.bedForTest()!!
        val all: Double get() = bed.above() + bed.below() + view.airborneForTest()

        init {
            // Another count, and nothing left of the one before, so that it is laid afresh.
            view.lean(gx, gy)
            view.setTime(1000L, 0L, running = false)
            frame(view)
            tell()
            frame(view)
        }

        private fun tell() {
            toldAt = SystemClock.uptimeMillis()
            view.setTime(total, left, true)
        }

        fun go(ms: Long, each: () -> Unit = {}) {
            val until = SystemClock.uptimeMillis() + ms
            while (SystemClock.uptimeMillis() < until) {
                if (SystemClock.uptimeMillis() - toldAt >= 1000L) tell()
                frame(view)
                each()
            }
        }
    }

    /** How high the sand is in each column of the bulb it falls from, in cells over the neck, and in the one it falls into, over the floor. */
    private fun top(bed: SandBed): DoubleArray = DoubleArray(bed.cols) { i ->
        (0 until bed.tall).filter { bed.fill[(bed.neckRow - bed.falls * (it + 1)) * bed.cols + i] > 0f }
            .maxOfOrNull { it + bed.fill[(bed.neckRow - bed.falls * (it + 1)) * bed.cols + i].toDouble() } ?: Double.NaN
    }

    private fun heap(bed: SandBed): DoubleArray = DoubleArray(bed.cols) { i ->
        (0 until bed.tall).sumOf { bed.fill[(bed.neckRow + bed.falls * (it + 1)) * bed.cols + i].toDouble() }
    }

    /** How steep [heights] is from [from] to [to] columns off the middle, both sides, in degrees: a line put through them. */
    private fun slope(heights: DoubleArray, from: Int, to: Int): Double {
        val axis = heights.size / 2
        val at = (from..to).flatMap { d -> listOf(d to heights[axis - d], d to heights[axis + d]) }.filter { !it.second.isNaN() }
        val mx = at.map { it.first }.average()
        val my = at.map { it.second }.average()
        return Math.toDegrees(atan(at.sumOf { (it.first - mx) * (it.second - my) } / at.sumOf { (it.first - mx) * (it.first - mx) }))
    }

    // ------------------------------------------------------------------- the count

    /**
     * What is above the neck is what is left of the count, at every frame and
     * to a ten thousandth; what is not above is below or falling; and at the
     * end there is nothing above. A whole count, frame by frame.
     */
    @Test
    fun `what is above is what is left, and nothing is lost`() {
        val view = glass()
        val count = Count(view, 20_000L, 1.0)
        val total = count.bed.total
        var worst = 0.0
        var lost = 0.0
        var tallest = 0.0
        count.go(21_000L) {
            worst = max(worst, abs(count.bed.above() / total - count.left.toDouble() / count.total))
            lost = max(lost, abs(count.all / total - 1))
            tallest = max(tallest, view.airborneForTest() / total)
        }
        println("MEASURE a count of 20 s: above and left differ by %.6f of it at most, lost %.7f at most, and up to %.4f of it falling at once".format(worst, lost, tallest))
        assertEquals("what is above is not what is left", 0.0, worst, 1e-4)
        assertEquals("sand is lost, or made", 0.0, lost, 1e-4)
        assertEquals("some is left above at the end", 0.0, count.bed.above() / total, 1e-6)
        assertTrue("it falls and is never seen to: $tallest", tallest > 0.001)
    }

    /**
     * It comes through evenly, as much in one frame as in the next. Told the
     * time once a second it came in a gulp to every second.
     */
    @Test
    fun `it comes through evenly`() {
        val count = Count(glass(), 180_000L, 0.8)
        count.go(400L)
        val each = ArrayList<Double>()
        var was = count.bed.above()
        count.go(3_000L) {
            each.add(was - count.bed.above())
            was = count.bed.above()
        }
        val due = count.bed.total * 16 / count.total
        println("MEASURE a frame of a count of 3 min lets by from %.3f to %.3f, and %.3f are due".format(each.min(), each.max(), due))
        assertEquals("less in one frame than in another", due, each.min(), due * 0.02)
        assertEquals("more in one frame than in another", due, each.max(), due * 0.02)
    }

    /**
     * Sand run through frame by frame lies as it is laid by the sum: the
     * hollow and the heap are where they are worked out to be, and so are the
     * marks on the glass, which are put there by the same sum.
     */
    @Test
    fun `run through, it lies as it is reckoned to, and by its marks`() {
        val view = glass()
        val count = Count(view, 12_000L, 1.0)
        for (share in listOf(0.9, 0.6, 0.3, 0.1)) {
            count.go(count.left - (count.total * share).toLong())
            val bed = count.bed
            val laid = SandBed(bed.cols, bed.rows) { z -> widthAt(bed, z) }.also {
                it.lean(0.0, 1.0)
                it.lay(share)
            }
            val dip = top(bed)[bed.axis]
            val peak = heap(bed)[bed.axis]
            val apart = heap(bed).zip(heap(laid)).map { (a, b) -> abs(a - b) }
            println("MEASURE with %.0f %% left: the hollow's bottom %.1f and reckoned %.1f, the heap's top %.1f and %.1f, the heap apart by %.2f on average".format(
                share * 100, dip, bed.dipOf(share), peak, bed.heapOf(1 - share), apart.average()
            ))
            assertEquals("the hollow's bottom at $share", bed.dipOf(share), dip, 2.0)
            assertEquals("the heap's top at $share", bed.heapOf(1 - share), peak, 3.0)
            assertTrue("the heap is another shape at $share: ${apart.average()}", apart.average() < 1.0)
        }
    }

    /** The half width of [bed]'s own glass so many cells from its neck. */
    private fun widthAt(bed: SandBed, z: Double): Double {
        val j = bed.neckRow - z.toInt()
        if (z < 1.0) return 1.2
        return (0..bed.axis).count { !bed.glass[j * bed.cols + bed.axis + it] } - 0.5 + 0.01
    }

    // ------------------------------------------------------------------- how it stands

    /**
     * It stands at the angle dry sand does, above and below, and as steep in
     * an hour's count as in a minute's: it was forty one degrees in one of
     * three minutes and eleven in one of an hour.
     */
    @Test
    fun `it stands as steep in an hour as in a minute`() {
        val view = glass()
        for (total in listOf(60_000L, 180_000L, 3_600_000L)) {
            val count = Count(view, total, 0.6)
            count.go(1_500L)
            val below = -slope(heap(count.bed), 5, 35)
            val above = slope(top(count.bed), 5, 35)
            println("MEASURE a count of %d min: the heap stands at %.1f degrees and the hollow at %.1f".format(total / 60_000, below, above))
            assertEquals("the heap in a count of $total", 33.7, below, 1.5)
            assertEquals("the hollow in a count of $total", 33.7, above, 1.5)
        }
    }

    /**
     * Tilted, it slides until it stands again by the way down there is then:
     * at rest there is no grain with anywhere lower to go. None is lost over
     * it, and none is in the glass's wall or outside.
     */
    @Test
    fun `tilted, it slides till it stands again`() {
        val view = glass()
        for (degrees in listOf(8, 20, 33, 45, 60, 90, 120, 160, 180, -15, -45, -90, -150)) {
            val count = Count(view, 3_600_000L, 0.6)
            val a = Math.toRadians(degrees.toDouble())
            view.lean(sin(a).toFloat(), cos(a).toFloat())
            var took = 0
            while (took < 200) {
                frame(view)
                took++
                if (!view.upsetForTest()) break
            }
            val bed = count.bed
            println("MEASURE tilted %d degrees: at rest in %d ms, %.5f of it there, above %.3f".format(degrees, took * 16, count.all / bed.total, bed.above() / bed.total))
            assertTrue("still sliding after ${took * 16} ms at $degrees", took < 200)
            assertFalse("not at rest at $degrees", bed.settle())
            assertEquals("lost at $degrees", 1.0, count.all / bed.total, 1e-4)
            if (degrees in listOf(33, 60, 120, -15)) shot("sand-at-$degrees")
            assertTrue("in the wall at $degrees", bed.fill.indices.none { bed.glass[it] && bed.fill[it] > 0f })
        }
    }

    /**
     * Nor does it stop at the middle. A glass is round and sand goes round
     * the middle of it as well as over; as a flat sheet with next to nothing
     * in the middle of it, there was a cliff left standing there.
     */
    @Test
    fun `tilted, it does not stop at the middle`() {
        val view = glass()
        for (degrees in listOf(45, -45)) {
            val count = Count(view, 3_600_000L, 0.6)
            val a = Math.toRadians(degrees.toDouble())
            view.lean(sin(a).toFloat(), cos(a).toFloat())
            count.go(1_600L)
            shot("sand-tilted-$degrees")
            val high = heap(count.bed)
            val axis = count.bed.axis
            // One line from wall to wall, eleven degrees up to the side it leans to.
            val steep = (-30..30).map { it to high[axis + it] }.let { at ->
                val my = at.map { it.second }.average()
                Math.toDegrees(atan(at.sumOf { it.first * (it.second - my) } / at.sumOf { (it.first * it.first).toDouble() }))
            }
            val cliff = (axis - 30 until axis + 30).maxOf { abs(high[it + 1] - high[it]) }
            println("MEASURE leaning $degrees: the heap goes up %.1f degrees to the right, and its steepest step is %.2f cells".format(steep, cliff))
            assertEquals("the heap leaning $degrees", if (degrees > 0) 11.3 else -11.3, steep, 2.0)
            assertTrue("a cliff in the heap leaning $degrees: $cliff", cliff < 1.6)
        }
    }

    // ------------------------------------------------------------------- how it falls

    /** From the neck to the floor it takes what a thing takes that falls as far as that is on the screen, in metres. */
    @Test
    fun `it takes as long to fall as the glass is tall`() {
        val view = glass()
        val count = Count(view, 60_000L, 1.0)
        val there = count.bed.below()
        var let = 0L
        var landed = 0L
        count.go(500L) {
            if (let == 0L && view.airborneForTest() > 0.0) let = SystemClock.uptimeMillis()
            if (landed == 0L && count.bed.below() > there) landed = SystemClock.uptimeMillis()
        }
        val metrics = context.resources.displayMetrics
        val fall = 1080 * 0.72 / metrics.ydpi * 0.0254
        val due = (sqrt(0.1 * 0.1 + 2 * 9.81 * fall) - 0.1) / 9.81
        println("MEASURE it falls %.1f mm in %d ms, and %.0f are due".format(fall * 1000, landed - let, due * 1000))
        assertEquals("the fall", due * 1000, (landed - let).toDouble(), 17.0)
    }

    // ------------------------------------------------------------------- turned, laid down, stopped

    /**
     * Turned over in the hand, the sand is where it was in the glass and it
     * is the clock that changes: what had fallen is what is left. The sand
     * waits for the clock to say so, and nothing is laid again.
     */
    @Test
    fun `turned over, what had fallen is what is left`() {
        val view = glass()
        val total = 180_000L
        val count = Count(view, total, 0.7)
        count.go(300L)
        val fallen = (count.bed.below() + view.airborneForTest()) / count.bed.total
        view.lean(0f, -1f)
        // The clock is half a second in believing it — see [Hourglass].
        repeat(34) { frame(view) }
        assertEquals("not what had fallen", fallen, count.bed.above() / count.bed.total, 0.01)
        var left = Hourglass.turned(total, count.left)
        view.setTime(total, left, true)
        frame(view)
        assertEquals("laid again", left.toDouble() / total, count.bed.above() / count.bed.total, 0.01)
        repeat(60) { frame(view); left -= 16 }
        println("MEASURE turned over with %.3f fallen: above %.4f, and left %.4f".format(fallen, count.bed.above() / count.bed.total, left.toDouble() / total))
        assertEquals("above is not what is left", left.toDouble() / total, count.bed.above() / count.bed.total, 2e-3)
        assertEquals("lost in turning", 1.0, count.all / count.bed.total, 1e-4)
        shot("sand-turned")
    }

    /** On its side nothing comes through, and the clock is told; stood up again, it is told that too. */
    @Test
    fun `on its side it stops, and says so`() {
        val view = glass()
        val said = ArrayList<Boolean>()
        view.onFlowBlocked = { said.add(it) }
        val count = Count(view, 60_000L, 0.7)
        count.go(200L)
        view.lean(1f, 0f)
        val above = count.bed.above()
        count.go(700L)
        assertEquals("told too soon", emptyList<Boolean>(), said)
        count.go(400L)
        assertEquals("not told", listOf(true), said)
        assertEquals("it came through on its side", above, count.bed.above(), 1e-6 * count.bed.total)
        view.lean(0f, 1f)
        count.go(100L)
        assertEquals("not told that it is up again", listOf(true, false), said)
    }

    /**
     * A count that is stopped lets nothing by; what was falling comes down;
     * and then nobody asks for another frame. It asked for sixty a second,
     * with nothing moving, for as long as the page was there.
     */
    @Test
    fun `stopped, it comes to rest and asks for nothing`() {
        val view = glass()
        val count = Count(view, 60_000L, 0.7)
        count.go(300L)
        val left = count.left
        view.setTime(60_000L, left, running = false)
        var frames = 0
        while (!view.atRest && frames < 200) {
            frame(view)
            frames++
        }
        println("MEASURE stopped: at rest after $frames frames, with %.4f above and %.4f left".format(count.bed.above() / count.bed.total, left / 60_000.0))
        assertTrue("never at rest", frames < 60)
        assertEquals("something is still falling", 0.0, view.airborneForTest(), 0.0)
        assertEquals("above is not what is left", left / 60_000.0, count.bed.above() / count.bed.total, 1e-3)
        val before = view.cellsForTest()
        shadowOf(view as View).clearWasInvalidated()
        frame(view)
        assertFalse("at rest it asks for a frame", shadowOf(view as View).wasInvalidated())
        assertArrayEquals("at rest it moves", before, view.cellsForTest(), 0f)
        // Frozen, it does not move either.
        view.setTime(60_000L, left, running = true)
        view.frozen = true
        repeat(5) { frame(view) }
        assertArrayEquals("frozen, it moves", before, view.cellsForTest(), 0f)
    }

    /** On a screen, where a glass that wants the next frame says so to Android: with the sand running, and not at rest. */
    @Test
    fun `at rest nobody draws it, and running it is drawn`() {
        Robolectric.buildActivity(Activity::class.java).use { c ->
            c.setup()
            val view = SandHourglassView(c.get())
            c.get().setContentView(view)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            fun asks(): Boolean {
                shadowOf(view as View).clearWasInvalidated()
                frame(view)
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
                return shadowOf(view as View).wasInvalidated()
            }
            view.setTime(60_000L, 40_000L, running = true)
            assertTrue("running, it does not ask for the next frame", asks())
            view.setTime(60_000L, 40_000L, running = false)
            var frames = 0
            while (!view.atRest && frames++ < 200) frame(view)
            assertTrue("never at rest", view.atRest)
            assertFalse("at rest, it asks for the next frame", asks())
        }
    }

    /** One that is a picture from the start, as a sample of its looks is, has in it what it says. */
    @Test
    fun `frozen before it is ever seen, it has its sand where it says`() {
        val view = glass().apply { frozen = true }
        view.setTime(60_000L, 36_000L)
        frame(view)
        val bed = view.bedForTest()!!
        assertEquals("above is not what is left", 0.6, bed.above() / bed.total, 1e-3)
        assertEquals("lost", 1.0, (bed.above() + bed.below()) / bed.total, 1e-3)
    }

    /** Not looked at for a while, it is found as it would be by now, and not pouring to catch up. */
    @Test
    fun `come back to, it is where it would be`() {
        val view = glass()
        val count = Count(view, 60_000L, 0.9)
        count.go(200L)
        ShadowSystemClock.advanceBy(Duration.ofMillis(30_000L))
        frame(view)
        assertEquals(count.left / 60_000.0, count.bed.above() / count.bed.total, 1e-3)
        assertEquals("lost while nobody looked", 1.0, count.all / count.bed.total, 1e-4)
    }

    // ------------------------------------------------------------------- handled

    /** Held anyhow, turned over and over and stirred with a finger: none of it is lost and none gets out. */
    @Test
    fun `whatever is done to it, none is lost`() {
        val view = glass()
        val count = Count(view, 40_000L, 1.0)
        val dice = Random(7)
        var angle = 0.0
        repeat(24) { round ->
            angle += (dice.nextDouble() - 0.5) * 3.0
            view.lean((9 * sin(angle)).toFloat() / 9f, (9 * cos(angle)).toFloat() / 9f)
            var x = 200f + dice.nextInt(700)
            var y = 500f + dice.nextInt(900)
            val stirs = round % 2 == 0
            if (stirs) view.touch(MotionEvent.ACTION_DOWN, x, y)
            repeat(12) {
                x += dice.nextInt(-40, 40)
                y += dice.nextInt(-40, 40)
                if (stirs) view.touch(MotionEvent.ACTION_MOVE, x, y)
                count.go(16L)
            }
            if (stirs) view.touch(MotionEvent.ACTION_UP, x, y)
            assertEquals("lost in round $round", 1.0, count.all / count.bed.total, 1e-4)
            assertTrue("in the wall in round $round", count.bed.fill.indices.none { count.bed.glass[it] && count.bed.fill[it] > 0f })
            assertTrue("more than full in round $round", count.bed.fill.none { it < 0f || it > 1f })
        }
        shot("sand-handled")
    }

    private fun SandHourglassView.touch(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, y, 0)
        onTouchEvent(event)
        event.recycle()
    }

    // ------------------------------------------------------------------- the plain one

    /**
     * The small glass, of the widget and of the one that floats over other
     * apps, goes by volume as well. How deep the hollow is and how high the
     * heap are read off the picture, and what a round glass of that shape has
     * in it with those is added up again here, ring by ring.
     */
    @Test
    fun `the plain glass goes by volume too`() {
        val w = 504
        val h = 768
        val middle = h * 0.41f
        val tall = h * 0.31
        fun wide(z: Double) = w * 0.035 + (w * 0.32 - w * 0.035) * z / tall
        // The rows of the glass from the neck out, and what is in each of what is between two heights at each ring.
        fun volume(inside: (Double, Double) -> Boolean): Double {
            var sum = 0.0
            var z = 0.5
            while (z < tall) {
                var r = 0.5
                while (r < wide(z)) {
                    if (inside(r, z)) sum += r
                    r += 1.0
                }
                z += 1.0
            }
            return sum
        }
        var full = 0.0
        for (theme in listOf("midnight", "daylight")) for (left in listOf(1000L, 750L, 500L, 250L, 60L)) {
            val view = HourglassView(context).apply {
                this.theme = ClockThemes.byKey(theme)
                totalMs = 1000L
                remainingMs = left
                layout(0, 0, w, h)
            }
            val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(picture))
            File("build/screenshots").apply { mkdirs() }
            File("build/screenshots", "sand-small-$theme-%04d.png".format(left)).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val sand = Sand.colour(ClockThemes.byKey(theme))
            // Beside the thread, and what it is lower or higher there than in the middle.
            val aside = 12
            fun first(rows: IntProgression) = rows.firstOrNull { picture.getPixel(w / 2 + aside, it) == sand }
            val dip = middle - first((h * 0.11f).toInt()..middle.toInt())!! - aside * 2.0 / 3
            val rim = middle - ((h * 0.11f).toInt()..middle.toInt()).first { y -> (0 until w).any { picture.getPixel(it, y) == sand } }
            val heap = first(middle.toInt() + 4..(h * 0.71f).toInt())?.let { h * 0.72 - it + aside * 2.0 / 3 } ?: 0.0
            val above = volume { r, z -> z < minOf(rim.toDouble(), dip + r * 2 / 3) }
            val below = volume { r, z -> tall - z < heap - r * 2 / 3 }
            if (left == 1000L) full = above
            println("MEASURE the plain glass with %.2f left: %.3f of it above and %.3f below".format(left / 1000.0, above / full, below / full))
            assertEquals("above in the plain glass with $left left", left / 1000.0, above / full, 0.02)
            assertEquals("below in the plain glass with $left left", 1 - left / 1000.0, below / full, 0.02)
        }
    }

    /** What a frame costs, and the pictures. */
    @Test
    fun `the glass in pictures, and what a frame costs`() {
        val view = glass()
        for (left in listOf(0.99, 0.5, 0.1)) {
            val count = Count(view, 300_000L, left)
            count.go(480L)
            shot("sand-%03d".format((left * 1000).toInt()))
        }
        val count = Count(glass(ClockThemes.byKey("midnight")), 900_000L, 0.4)
        count.go(480L)
        shot("sand-night")
        val began = System.nanoTime()
        count.go(3_200L)
        println("MEASURE a frame takes %.2f ms".format((System.nanoTime() - began) / 200e6))
    }
}
