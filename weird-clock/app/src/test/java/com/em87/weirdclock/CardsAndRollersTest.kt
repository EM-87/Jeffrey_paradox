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
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The flip cards and the rollers, made as objects and not as pictures of
 * them.
 *
 * Asked for from a phone: the flip card was poor, and both it and the
 * roller should be brought up to the standard of the world on the other
 * face — the attention to detail a phone maker pays. So the leaf of a
 * card turns about its hinge in perspective, darkens as it turns away
 * from the light and throws its shadow on the half below; it falls the
 * way a hinged leaf falls, faster and faster, and bounces where it lands.
 * The card is lit from above, sits on its own shadow, and has a slit and
 * the pins of its axle. A roller is a band printed with the numbers,
 * running over a roller behind a window cut square through a plate: each
 * line of a number is where the roller puts it, so the number bows and
 * the ones before and after it show going over; lit from above, the
 * light's reflection across it, the plate's shadow down it; and the band
 * goes a little past its stop and settles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardsAndRollersTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun at(hour: Int, minute: Int, second: Int): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, hour, minute, second)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun face(style: DigitStyle, atMs: Long = at(22, 15, 0)): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            this.style = style
            hour24 = true
            showSeconds = false
            showDate = false
            this.atMs = atMs
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1400)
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

    private fun light(p: Int): Int = Color.red(p) + Color.green(p) + Color.blue(p)

    /** The average light along a short row, so a single pixel of ink or edge does not decide it. */
    private fun around(map: Bitmap, x: Float, y: Float, half: Int = 3): Double {
        var sum = 0
        for (dx in -half..half) sum += light(map.getPixel(x.toInt() + dx, y.toInt()))
        return sum / (2.0 * half + 1)
    }

    // ------------------------------------------------------------ the leaf

    /**
     * Faster and faster, as a leaf that has gone over the top falls, and
     * flat at the bottom before the time is up; then up off the stop and
     * down again, less each time, and still at the end.
     */
    @Test
    fun `the leaf falls faster and faster and bounces where it lands`() {
        var last = 0.0
        var lastStep = 0.0
        var landed = -1.0
        for (i in 1..200) {
            val p = i / 200.0
            val angle = DigitalClockView.leafAngle(p)
            if (landed < 0 && angle >= 180.0) landed = p
            if (landed < 0) {
                val step = angle - last
                assertTrue("the leaf slowed on its way down at $p", step >= lastStep - 1e-9)
                lastStep = step
            }
            last = angle
        }
        val lift = (1..200).map { 180.0 - DigitalClockView.leafAngle(it / 200.0) }.filterIndexed { i, _ -> (i + 1) / 200.0 > landed }.max()
        println("MEASURE the leaf lands at %.2f of the flip and bounces %.1f degrees off its stop".format(landed, lift))
        assertTrue("the leaf has not landed by %.2f".format(landed), landed in 0.5..0.85)
        assertTrue("no bounce: %.1f degrees".format(lift), lift > 4.0 && lift < 20.0)
        assertEquals("at rest at the end", 180.0, DigitalClockView.leafAngle(1.0), 1e-9)
        assertEquals("upright at the start", 0.0, DigitalClockView.leafAngle(0.0), 1e-9)
        // Faster and faster by a long way, not merely never slower: at
        // the stop it is turning several times as fast as when it went over.
        val early = DigitalClockView.leafAngle(0.02) - DigitalClockView.leafAngle(0.0)
        val late = DigitalClockView.leafAngle(landed - 0.01) - DigitalClockView.leafAngle(landed - 0.03)
        println("MEASURE the leaf turns %.2f degrees in the first fiftieth of the flip, %.2f in the last before its stop".format(early, late))
        assertTrue("the leaf falls at an even speed", late > early * 3.0)
        // And it is the fall of a plate on a pivot: by the conservation of
        // energy it turns at √(2(1 + c − cos θ)), so the time it takes to
        // reach the level, against the time to its stop, is the ratio of
        // two integrals of the reciprocal — worked out here by Simpson's
        // rule, apart from the clock's own working.
        fun simpson(to: Double): Double {
            val n = 20_000
            val step = to / n
            fun f(t: Double) = 1.0 / kotlin.math.sqrt(2.0 * (1.0 + 0.03 - kotlin.math.cos(t)))
            var sum = f(0.0) + f(to)
            for (k in 1 until n) sum += (if (k % 2 == 1) 4.0 else 2.0) * f(k * step)
            return sum * step / 3.0
        }
        val share = simpson(Math.PI / 2) / simpson(Math.PI)
        val level = (1..100_000).first { DigitalClockView.leafAngle(it / 100_000.0) >= 90.0 } / 100_000.0
        println("MEASURE the leaf is level at %.4f of its fall; a plate on a pivot at %.4f".format(level / landed, share))
        assertEquals("not the fall of a plate on a pivot", share, level / landed, 0.004)
    }

    /** A card changing: 22:15 to 22:16, the last place a five becoming a six. */
    private fun turning(style: DigitStyle): DigitalClockView {
        val view = face(style, at(22, 15, 59))
        shoot(view)
        view.atMs = at(22, 16, 0)
        shoot(view)
        return view
    }

    /** Moves the flip on to [share] of its length, from where it started. */
    private fun advance(view: DigitalClockView, share: Double, done: Double): Double {
        val ms = (view.changeMsForTest() * (share - done)).toLong()
        ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
        return share
    }

    @Test
    fun `the leaf turns in perspective about its hinge`() {
        val view = turning(DigitStyle.CARD)
        // A quarter of the way down: the old top half leaning towards you.
        val p = (1..1000).first { DigitalClockView.leafAngle(it / 1000.0) >= 45.0 } / 1000.0
        advance(view, p, 0.0)
        shoot(view, "card-leaf-45")
        val quad = view.leafForTest("t4")!!
        // Corners: free edge left, free edge right, hinge right, hinge left.
        val free = quad[2] - quad[0]
        val hinge = quad[4] - quad[6]
        val box = view.cellDrawnForTest("t4")!!
        val hingeY = box[1] + box[3] / 2f
        println("MEASURE the leaf at 45 degrees: free edge %.1f px across, hinge %.1f, free edge %.1f px above the hinge (a flat leaf: %.1f, %.1f)".format(
            free, hinge, hingeY - quad[1], box[2], box[3] / 2f * cos(Math.toRadians(45.0))
        ))
        assertEquals("the hinge moved", box[2], hinge, 1f)
        assertEquals("the hinge is not where the halves meet", hingeY, quad[5], 1f)
        assertTrue("no perspective: the free edge is no wider than the hinge", free > hinge * 1.04f)
        // And it is foreshortened: the leaf's half height times the cosine,
        // stretched by the perspective that widened it.
        val s = free / hinge
        assertEquals(
            "the free edge is not where the turn puts it",
            (box[3] / 2f * cos(Math.toRadians(45.0)) * s).toDouble(), (hingeY - quad[1]).toDouble(), 2.0
        )
    }

    @Test
    fun `the leaf darkens as it turns and throws its shadow on the half below`() {
        val view = turning(DigitStyle.CARD)
        val box = view.cellDrawnForTest("t4")!!
        val hingeY = box[1] + box[3] / 2f
        // Where to look: down the card's edge, inside it, clear of the ink.
        val x = box[0] + box[2] * 0.08f
        val settled = shoot(face(DigitStyle.CARD, at(22, 16, 0)), "card-settled")
        val upperLit = around(settled, x, box[1] + box[3] * 0.2f)
        val lowerLit = around(settled, x, box[1] + box[3] * 0.85f)
        // Lit from above: the top of each half lighter than its foot.
        val upperFoot = around(settled, x, hingeY - box[3] * 0.06f)
        val lowerFoot = around(settled, x, box[1] + box[3] * 0.97f)
        println("MEASURE the settled card: upper half %.0f at its top, %.0f at the hinge; lower %.0f, %.0f at its foot".format(
            upperLit, upperFoot, lowerLit, lowerFoot
        ))
        assertTrue("the card is not lit from above", upperLit > upperFoot + 6)
        // Sixty degrees down: the leaf leaning out, darker than it stood.
        val p60 = (1..1000).first { DigitalClockView.leafAngle(it / 1000.0) >= 60.0 } / 1000.0
        var done = advance(view, p60, 0.0)
        val sixty = shoot(view)
        val quad = view.leafForTest("t4")!!
        val leafY = (quad[1] + quad[5]) / 2f
        val leafX = quad[6] + (quad[4] - quad[6]) * 0.08f
        val leaf = around(sixty, leafX, leafY)
        val sameUpright = around(settled, leafX, box[1] + box[3] / 4f)
        println("MEASURE the leaf at 60 degrees: %.0f, the card standing %.0f".format(leaf, sameUpright))
        assertTrue("the leaf does not darken as it turns", leaf < sameUpright - 10)
        // Behind it, above its free edge, the top of the new card is in
        // its shade.
        val behindY = (box[1] + quad[1]) / 2f
        val behind = around(sixty, x, behindY)
        val behindUnshaded = around(settled, x, behindY)
        println("MEASURE behind the leaf at 60 degrees: %.0f, with no leaf in front of it %.0f".format(behind, behindUnshaded))
        assertTrue("the leaf leaves no shade behind it", behind < behindUnshaded - 8)
        // A hundred and forty: falling over the half below, whose top it shades.
        val p140 = (1..1000).first { DigitalClockView.leafAngle(it / 1000.0) >= 140.0 } / 1000.0
        done = advance(view, p140, done)
        val falling = shoot(view, "card-leaf-140")
        val q = view.leafForTest("t4")!!
        val under = (q[1] + box[1] + box[3]) / 2f
        val shaded = around(falling, x, under)
        val unshaded = around(settled, x, under)
        println("MEASURE below the leaf at 140 degrees: %.0f, the same place with no leaf over it %.0f".format(shaded, unshaded))
        assertTrue("the leaf throws no shadow", shaded < unshaded - 8)
        assertTrue("done", done > 0)
    }

    /** While the leaf is up, the half below is the old number's, untouched, as a split-flap's is. */
    @Test
    fun `under the leaf, until it lands, is the old number`() {
        val old = shoot(face(DigitStyle.CARD, at(22, 15, 0)))
        val view = turning(DigitStyle.CARD)
        val p = (1..1000).first { DigitalClockView.leafAngle(it / 1000.0) >= 45.0 } / 1000.0
        advance(view, p, 0.0)
        val now = shoot(view)
        val box = view.cellDrawnForTest("t4")!!
        var differ = 0
        for (y in (box[1] + box[3] * 0.53f).toInt() until (box[1] + box[3] * 0.97f).toInt()) {
            for (x in (box[0] + box[2] * 0.05f).toInt() until (box[0] + box[2] * 0.95f).toInt()) {
                if (now.getPixel(x, y) != old.getPixel(x, y)) differ++
            }
        }
        println("MEASURE the lower half with the leaf at 45 degrees: $differ pixels unlike the old number's")
        assertEquals("the lower half is not the old number's", 0, differ)
    }

    @Test
    fun `the card has a slit, the pins of its axle, and a shadow under it`() {
        val view = face(DigitStyle.CARD)
        val map = shoot(view, "card-whole")
        val box = view.cellDrawnForTest("t4")!!
        val hingeY = box[1] + box[3] / 2f
        val faceLight = light(ClockThemes.MIDNIGHT.face)
        // The slit: darker than the card either side of it.
        val x = box[0] + box[2] * 0.08f
        val slit = light(map.getPixel(x.toInt(), hingeY.toInt()))
        val beside = around(map, x, hingeY - box[3] * 0.08f)
        assertTrue("no slit", slit < beside - 15)
        // The pins: just outside each side of the card, at the hinge.
        for (side in listOf(box[0] - box[2] * 0.02f, box[0] + box[2] * 1.02f)) {
            val pin = map.getPixel(side.toInt(), hingeY.toInt())
            assertTrue("no pin at $side", abs(light(pin) - faceLight) > 20)
        }
        // And its shadow, just under its foot, darker than the face.
        val under = light(map.getPixel((box[0] + box[2] / 2f).toInt(), (box[1] + box[3] * 1.02f).toInt()))
        println("MEASURE the card: slit %d, beside it %.0f; under its foot %d against the face's %d".format(slit, beside, under, faceLight))
        assertTrue("no shadow under the card", under < faceLight - 6)
    }

    /**
     * Each half is lit for where it is: the top of the card is the
     * lightest of it, and the lower half is darkest just under the slit,
     * where the half above it overhangs and keeps the light off — not one
     * colour graded a little darker downwards.
     */
    @Test
    fun `the top of the card catches the light and the lower half starts in shade`() {
        val view = face(DigitStyle.CARD)
        val map = shoot(view)
        val box = view.cellDrawnForTest("t4")!!
        val hingeY = box[1] + box[3] / 2f
        // Down the card's edge, below and above its rounded corners and
        // clear of the ink.
        val x = box[0] + box[2] * 0.04f
        val top = around(map, x, box[1] + box[3] * 0.10f)
        val overHinge = around(map, x, hingeY - box[3] * 0.06f)
        val underSlit = around(map, x, hingeY + box[3] * 0.04f)
        val foot = around(map, x, box[1] + box[3] * 0.90f)
        println("MEASURE the standing card down its edge: top %.0f, over the hinge %.0f; under the slit %.0f, at its foot %.0f".format(
            top, overHinge, underSlit, foot
        ))
        assertTrue("the lower half is not in shade under the slit", foot > underSlit + 15)
        assertTrue("the top of the card does not catch the light", top > foot + 15)
        assertTrue("the top of the card is not the lightest of it", top > overHinge && top > underSlit)
    }

    // ------------------------------------------------------------ the drum

    @Test
    fun `the drum goes a little past its stop and settles`() {
        var most = 0.0
        for (i in 0..400) most = maxOf(most, DigitalClockView.drumTurn(i / 400.0))
        println("MEASURE the drum goes %.1f%% past its stop".format((most - 1.0) * 100.0))
        assertTrue("no overshoot", most > 1.02 && most < 1.12)
        assertEquals("not at its stop at the end", 1.0, DigitalClockView.drumTurn(1.0), 1e-3)
        assertEquals(0.0, DigitalClockView.drumTurn(0.0), 1e-9)
    }

    /** Whether a pixel is the number's ink, lit or in shade: blue well over red, as the theme's own colour is. */
    private fun inky(p: Int): Boolean = Color.blue(p) > 50 && Color.blue(p) > Color.red(p) + 35

    /** The run of rows with ink in them, in the columns [xs], that has row [through] in it; null if that row has none. */
    private fun inkRun(map: Bitmap, xs: List<Int>, through: Int): IntRange? {
        fun lit(y: Int) = y in 0 until map.height && xs.any { inky(map.getPixel(it, y)) }
        if (!lit(through)) return null
        var first = through
        var last = through
        while (lit(first - 1)) first--
        while (lit(last + 1)) last++
        return first..last
    }

    /** Where the ink starts and ends down a flat strip of the band, in pixels from its middle. */
    private fun inkAlong(flat: Bitmap): Pair<Double, Double> {
        var first = -1
        var last = -1
        for (y in 0 until flat.height) {
            if ((0 until flat.width).any { Color.alpha(flat.getPixel(it, y)) > 127 }) {
                if (first < 0) first = y
                last = y
            }
        }
        return (first - flat.height / 2.0) to (last + 1 - flat.height / 2.0)
    }

    /** How far below the window's middle a line [u] along the band from the front shows: R sin φ through the pinhole, φ = u/R. */
    private fun shownAt(u: Double, r: Double, eye: Double): Double {
        val phi = (u / r).coerceIn(-PI / 2, PI / 2)
        return r * sin(phi) * eye / (eye + r * (1 - cos(phi)))
    }

    /** The turn round the roller that a row [y] below the window's middle sees, by bisection on [shownAt]. */
    private fun turnSeen(y: Double, r: Double, eye: Double): Double {
        var lo = -PI / 2
        var hi = PI / 2
        repeat(80) {
            val mid = (lo + hi) / 2
            if (shownAt(mid * r, r, eye) < y) lo = mid else hi = mid
        }
        return (lo + hi) / 2
    }

    /**
     * The number standing in the window bows: each line of it where the
     * roller puts it — R sin(u/R), seen through the pinhole, for a line u
     * along the band from its middle — so the one is shorter on the glass
     * than on the band, its top and bottom turned away. Measured against
     * the flat one as printed on the band, carried over the roller here.
     */
    @Test
    fun `a number on the band bows over the roller`() {
        val still = face(DigitStyle.ROLLER, at(22, 11, 0))
        val map = shoot(still, "roller-still")
        val box = still.cellDrawnForTest("t4")!!
        val xs = ((box[0] + box[2] * 0.3f).toInt()..(box[0] + box[2] * 0.7f).toInt()).toList()
        val cy = box[1] + box[3] / 2.0
        val r = still.drumRadiusForTest().toDouble()
        val eye = still.drumEyeForTest()
        val (u0, u1) = inkAlong(still.bandGlyphForTest("1")!!)
        val run = inkRun(map, xs, cy.toInt())!!
        val top = cy + shownAt(u0, r, eye)
        val foot = cy + shownAt(u1, r, eye)
        println("MEASURE a one %.1f px tall on the band shows %d px tall, %d to %d; over the roller %.1f to %.1f".format(
            u1 - u0, run.last - run.first + 1, run.first, run.last, top, foot
        ))
        assertEquals("its top not where the roller puts it", top, run.first.toDouble(), 1.5)
        assertEquals("its foot not where the roller puts it", foot, run.last + 1.0, 1.5)
        assertTrue("it does not bow", (run.last - run.first + 1) < (u1 - u0) * 0.97)
    }

    /**
     * Between numbers the band moves on by one: half way, the number
     * arriving is half the band's spacing from the front, its top over
     * the roller where the roller puts it; the one leaving and the one
     * before it above, the one after below — and once it has landed, the
     * one before above and the one after below.
     */
    @Test
    fun `the band moves on by one, and the numbers either side with it`() {
        val view = face(DigitStyle.ROLLER, at(22, 10, 59))
        shoot(view)
        view.atMs = at(22, 11, 0)
        shoot(view)
        val half = (1..1000).first { DigitalClockView.drumTurn(it / 1000.0) >= 0.5 } / 1000.0
        ShadowSystemClock.advanceBy(Duration.ofMillis((view.changeMsForTest() * half).toLong()))
        val turning = shoot(view, "roller-half")
        val box = view.cellDrawnForTest("t4")!!
        val r = view.drumRadiusForTest().toDouble()
        val eye = view.drumEyeForTest()
        val pitch = view.bandPitchForTest("t4")!!
        val coming = view.drumForTest("t4")!![1]
        val shift = pitch - coming * r
        println("MEASURE half way the arriving number is %.2f degrees round the roller; half the band's spacing is %.2f".format(
            Math.toDegrees(coming), Math.toDegrees(pitch / 2 / r)
        ))
        assertEquals("not half way", pitch / 2 / r, coming, Math.toRadians(0.6))
        assertEquals("not the numbers either side of the change", listOf("9", "0", "1", "2"), view.bandShownForTest("t4"))
        // The arriving one: its top over the roller, down to the window's foot.
        val xs = ((box[0] + box[2] * 0.3f).toInt()..(box[0] + box[2] * 0.7f).toInt()).toList()
        val cy = box[1] + box[3] / 2.0
        val (u0, _) = inkAlong(view.bandGlyphForTest("1")!!)
        val top = cy + shownAt(pitch - shift + u0, r, eye)
        val opening = box[3] * view.plateInnerForTest() / 2.0
        val run = inkRun(turning, xs, (cy + opening - 3).toInt())!!
        println("MEASURE the arriving one shows from %d; over the roller its top is at %.1f".format(run.first, top))
        assertEquals("the arriving one not where the roller puts it", top, run.first.toDouble(), 2.0)
        ShadowSystemClock.advanceBy(Duration.ofMillis(view.changeMsForTest()))
        shoot(view)
        assertEquals("landed, not the numbers either side", listOf("0", "1", "2"), view.bandShownForTest("t4"))
    }

    /**
     * And at rest, the numbers before and after the one standing show at
     * the window's top and bottom, going over the roller: ink above the
     * standing one's top and below its foot, in the window. Round a band
     * of noughts to fives for the tens of minutes, noughts to twos for the
     * tens of hours.
     */
    @Test
    fun `the numbers either side show at the top and the bottom of the window`() {
        val view = face(DigitStyle.ROLLER, at(22, 59, 0))
        val map = shoot(view, "roller-neighbours")
        assertEquals(listOf("4", "5", "0"), view.bandShownForTest("t3"))
        assertEquals(listOf("8", "9", "0"), view.bandShownForTest("t4"))
        assertEquals(listOf("1", "2", "0"), view.bandShownForTest("t0"))
        for (key in listOf("t0", "t3", "t4")) {
            val box = view.cellDrawnForTest(key)!!
            val xs = ((box[0] + box[2] * 0.2f).toInt()..(box[0] + box[2] * 0.8f).toInt()).toList()
            val cy = (box[1] + box[3] / 2f).toInt()
            val standing = inkRun(map, xs, cy) ?: inkRun(map, xs, cy - 5) ?: inkRun(map, xs, cy + 5)!!
            val opening = box[3] * view.plateInnerForTest() / 2f
            val above = (box[1] + box[3] / 2f - opening).toInt() + 1 until standing.first - 1
            val below = standing.last + 2 until (box[1] + box[3] / 2f + opening).toInt()
            val inkAbove = above.sumOf { y -> xs.count { inky(map.getPixel(it, y)) } }
            val inkBelow = below.sumOf { y -> xs.count { inky(map.getPixel(it, y)) } }
            println("MEASURE %s: %d pixels of the number before above the one standing, %d of the one after below".format(key, inkAbove, inkBelow))
            assertTrue("$key: nothing of the number before", inkAbove > 20)
            assertTrue("$key: nothing of the number after", inkBelow > 20)
        }
    }

    /**
     * Lit from above: the band over its middle brighter than under it,
     * and darkest where it turns away at the foot; and the light's
     * reflection a line across the roller above its middle, where the
     * band faces half way between the lamp, thirty degrees up, and the
     * eye — fifteen degrees round from the front. The light on a pale
     * theme, where a few per cent of it is plain to see; the reflection on
     * a dark one, where it is not lost in white paper. Clear of the ink.
     */
    @Test
    fun `lit from above, its reflection across the roller above the middle`() {
        val view = face(DigitStyle.ROLLER, at(22, 11, 0)).apply { theme = ClockThemes.DAYLIGHT }
        val map = shoot(view, "roller-daylight")
        val box = view.cellDrawnForTest("t4")!!
        val x = box[0] + box[2] * 0.14f
        val cy = box[1] + box[3] / 2f
        val r = view.drumRadiusForTest().toDouble()
        val eye = view.drumEyeForTest()
        val over = around(map, x, cy - box[3] * 0.2f)
        val under = around(map, x, cy + box[3] * 0.2f)
        val foot = around(map, x, cy + box[3] * 0.42f)
        println("MEASURE the band: %.0f a fifth over its middle, %.0f a fifth under, %.0f near its foot".format(over, under, foot))
        assertTrue("not lit from above", over > under + 30)
        assertTrue("not darkest where it turns away below", foot < under - 30)
        // The brightest row, over the band between the plate's shadow and
        // the middle: on the dark theme, where the paper is not white
        // already and the reflection stands out of it.
        val dark = shoot(face(DigitStyle.ROLLER, at(22, 11, 0)), "roller-reflection")
        var best = -1.0
        var at = 0
        for (y in (cy - box[3] * 0.35f).toInt()..cy.toInt()) {
            val v = around(dark, x, y.toFloat())
            if (v > best) {
                best = v
                at = y
            }
        }
        val worked = cy + shownAt(-r * Math.toRadians(15.0), r, eye)
        println("MEASURE the reflection brightest at y %d, %.0f; worked out at %.1f".format(at, best, worked))
        assertEquals("the reflection not where the band faces half way between the lamp and the eye", worked, at + 0.5, 3.0)
    }

    /**
     * The plate's top edge throws its shadow down the band, as far as the
     * light over it reaches: the band just under the window's top, turned
     * well away and deep behind the plate, has only the room's light;
     * further down it has the lamp's as well.
     */
    @Test
    fun `the plate's top edge throws its shadow down the band`() {
        val view = face(DigitStyle.ROLLER, at(22, 11, 0)).apply { theme = ClockThemes.DAYLIGHT }
        val map = shoot(view)
        val box = view.cellDrawnForTest("t4")!!
        val x = box[0] + box[2] * 0.14f
        val opening = box[3] * view.plateInnerForTest() / 2f
        val cy = box[1] + box[3] / 2f
        val shaded = around(map, x, cy - opening + box[3] * 0.03f)
        val lit = around(map, x, cy - box[3] * 0.25f)
        println("MEASURE the band in the plate's shadow %.0f, below it %.0f".format(shaded, lit))
        assertTrue("no shadow from the plate", shaded < lit * 0.6)
        // What the room gives it is still there: the pale paper at a
        // little over a third of white, the room's 0.35, near enough.
        assertEquals("the shadow took the room's light as well as the lamp's", 0.35, shaded / 765.0, 0.08)
        // And its edge is soft, the lamp being a disc and not a point: no
        // row is much lighter than the one above it on the way out of the
        // shadow — a point would put the whole step in one row.
        val column = (cy - opening).toInt() + 2..(cy - box[3] * 0.2f).toInt()
        val values = column.map { around(map, x, it.toFloat()) }
        val step = (1 until values.size).maxOf { values[it] - values[it - 1] }
        println("MEASURE out of the plate's shadow, from %.0f to %.0f, the largest step between rows %.0f".format(values.first(), lit, step))
        assertTrue("the plate's shadow has a hard edge: a step of $step", step < 0.15 * (lit - shaded))
    }

    /**
     * Cut square: the window's corner is its wall, as its top edge is
     * along the middle, and not the face it is cut in — which is just
     * outside it.
     */
    @Test
    fun `the window is cut square`() {
        val view = face(DigitStyle.ROLLER, at(22, 11, 0)).apply { theme = ClockThemes.DAYLIGHT }
        val map = shoot(view, "roller-square")
        for (key in listOf("t0", "t4")) {
            val box = view.cellDrawnForTest(key)!!
            val corner = map.getPixel(box[0].toInt() + 1, box[1].toInt() + 1)
            val edge = map.getPixel((box[0] + box[2] / 2).toInt(), box[1].toInt() + 1)
            val outside = map.getPixel(box[0].toInt() - 3, box[1].toInt() - 3)
            println("MEASURE %s: the corner %08x, the top edge %08x, the face outside %08x".format(key, corner, edge, outside))
            assertTrue("$key: the corner is not the window's", abs(light(corner) - light(edge)) <= 6)
            assertTrue("$key: the corner is the face's", abs(light(corner) - light(outside)) > 60)
            // Its lower wall faces up, into the lamp's light as it slants;
            // its upper one faces down and has the room's alone.
            val lower = map.getPixel((box[0] + box[2] / 2).toInt(), (box[1] + box[3]).toInt() - 1)
            println("MEASURE %s: the lower wall %08x".format(key, lower))
            assertTrue("$key: the lower wall is not lit as it faces", light(lower) > light(edge) + 60)
        }
    }

    /**
     * The band narrows as it goes over the roller, the pinhole drawing it
     * smaller the further off it is: at the window's middle it fills the
     * window, and near its foot its edge has come in by as much as the
     * pinhole says, the dark inside of the counter showing beside it.
     */
    @Test
    fun `the band narrows as it goes over`() {
        val view = face(DigitStyle.ROLLER, at(22, 11, 0)).apply { theme = ClockThemes.DAYLIGHT }
        val map = shoot(view)
        val box = view.cellDrawnForTest("t4")!!
        val r = view.drumRadiusForTest().toDouble()
        val eye = view.drumEyeForTest()
        val inner = view.plateInnerForTest()
        val openW = box[2] * inner
        val left = box[0] + (box[2] - openW) / 2.0
        val cy = box[1] + box[3] / 2.0
        // Where the band starts from the left, to a fraction of a pixel:
        // where the light crosses half way from the dark to the paper.
        fun edgeAt(y: Int): Double {
            val from = left.toInt() - 1
            val v = DoubleArray(40) { light(map.getPixel(from + it, y)).toDouble() }
            val dark = v.take(2).average()
            val paper = v.drop(30).average()
            val half = (dark + paper) / 2
            val i = (1 until v.size).first { v[it] >= half }
            return from + i - (v[i] - half) / (v[i] - v[i - 1]) + 0.5
        }
        val y = (cy + box[3] * inner * 0.45).toInt()
        val phi = turnSeen(y + 0.5 - cy, r, eye)
        val s = eye / (eye + r * (1 - cos(phi)))
        val worked = left + openW / 2.0 * (1 - s)
        val middle = edgeAt(cy.toInt())
        val low = edgeAt(y)
        println("MEASURE the band's edge %.2f px in at the middle, %.2f near the foot, worked out %.2f (%.1f degrees round)".format(
            middle - left, low - left, worked - left, Math.toDegrees(phi)
        ))
        assertEquals("the band does not fill the window at its middle", left, middle, 1.0)
        assertEquals("the band's edge not where the pinhole draws it", worked, low, 1.0)
    }

    /**
     * Where the ink of row [y] starts and ends, to a fraction of a pixel:
     * where its blue, over the paper's, first and last crosses half of
     * the row's own most — so that a row in shade, ink and paper darkened
     * together, is measured the same as a row in the light.
     */
    private fun inkSpan(map: Bitmap, y: Int, from: Int, to: Int): Double {
        val v = DoubleArray(to - from) { i ->
            val p = map.getPixel(from + i, y)
            (Color.blue(p) - Color.red(p)).toDouble().coerceAtLeast(0.0)
        }
        val most = v.max()
        if (most < 40.0) return 0.0
        val half = most / 2.0
        val first = (1 until v.size).first { v[it] >= half }
        val last = (v.size - 2 downTo 0).first { v[it] >= half }
        val left = first - (v[first] - half) / (v[first] - v[first - 1])
        val right = last + (v[last] - half) / (v[last] - v[last + 1])
        return right - left
    }

    /**
     * And narrower: a line of the number turned away from you is further
     * from your eye, and the pinhole draws it smaller across as well as
     * shorter. The middle line of a nought half way round, φ off the
     * front, is R(1 − cos φ) further away than it stood, and drawn
     * e / (e + R(1 − cos φ)) as wide, for an eye e off the glass.
     */
    @Test
    fun `a number on a drum is narrower as it turns away`() {
        val still = face(DigitStyle.ROLLER, at(22, 20, 0))
        val stood = shoot(still)
        val box = still.cellDrawnForTest("t4")!!
        val from = box[0].toInt() + 2
        val to = (box[0] + box[2]).toInt() - 2
        val cy = box[1] + box[3] / 2f
        val upright = inkSpan(stood, cy.toInt(), from, to)
        // 22:20 to 22:21: the nought leaving, half way round.
        val view = face(DigitStyle.ROLLER, at(22, 20, 59))
        shoot(view)
        view.atMs = at(22, 21, 0)
        shoot(view)
        val half = (1..1000).first { DigitalClockView.drumTurn(it / 1000.0) >= 0.5 } / 1000.0
        ShadowSystemClock.advanceBy(Duration.ofMillis((view.changeMsForTest() * half).toLong()))
        val turning = shoot(view, "roller-half-nought")
        val phi = view.drumForTest("t4")!![0]
        val r = view.drumRadiusForTest().toDouble()
        val eye = view.drumEyeForTest()
        val s = eye / (eye + r * (1.0 - cos(phi)))
        // Its middle line is where the drum and the pinhole put it.
        val middle = cy + (r * sin(phi) * s).toFloat()
        val turned = inkSpan(turning, Math.round(middle), from, to)
        println("MEASURE a nought's middle line %.1f px wide standing, %.1f px at %.1f degrees round the drum: %.4f of it, a pinhole %.4f".format(
            upright, turned, Math.toDegrees(phi), turned / upright, s
        ))
        assertTrue("the nought is not where it was looked for", upright > box[2] * 0.3f && turned > box[2] * 0.3f)
        assertEquals("not as wide as the pinhole draws it", s, turned / upright, 0.003)
        assertTrue("a number turned away is as wide as one facing you", turned / upright < 0.993)
    }

    /**
     * And the paper of the band, lit round the roller: on a pale theme,
     * where a few per cent of the light is plain to see, darker three
     * tenths of the way down from the middle than at the middle.
     */
    @Test
    fun `the paper of a drum is lit round its curve`() {
        val view = face(DigitStyle.ROLLER, at(22, 11, 0)).apply { theme = ClockThemes.DAYLIGHT }
        val map = shoot(view, "roller-daylight")
        val box = view.cellDrawnForTest("t4")!!
        val x = box[0] + box[2] * 0.15f
        val middle = around(map, x, box[1] + box[3] * 0.5f)
        val out = around(map, x, box[1] + box[3] * 0.8f)
        println("MEASURE a pale drum's paper: %.0f in the middle, %.0f three tenths below".format(middle, out))
        assertTrue("the drum's paper is flat", out < middle - 6)
    }

    @Test
    fun `the cards and the drums take their time`() {
        assertTrue("a flip is over too soon", face(DigitStyle.CARD).changeMsForTest() >= 500L)
        assertTrue("a roll is over too soon", face(DigitStyle.ROLLER).changeMsForTest() >= 450L)
    }
}
