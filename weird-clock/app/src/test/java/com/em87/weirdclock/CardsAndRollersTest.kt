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
 * the pins of its axle. A roller is a drum: each line of a number is
 * where a cylinder puts it, shorter as it turns away and darker, and the
 * drum goes a little past its stop and settles, behind a window with
 * its edges in shadow and the light on its glass.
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

    /** How tall the ink is in the column [x] between [from] and [to], from its first lit row to its last. */
    private fun inkHeight(map: Bitmap, xs: List<Int>, from: Int, to: Int): Int {
        val lit = ClockThemes.MIDNIGHT.decimal
        var first = -1
        var last = -1
        for (y in from until to) {
            if (xs.any { x ->
                    val p = map.getPixel(x, y)
                    Color.blue(p) > 120 && Color.blue(p) > Color.red(p) + 60 && abs(Color.green(p) - Color.green(lit)) < 140
                }
            ) {
                if (first < 0) first = y
                last = y
            }
        }
        return if (first < 0) 0 else last - first + 1
    }

    @Test
    fun `a number on a drum is shorter and darker as it turns away`() {
        // Settled: a one, whose upright is a column of ink top to bottom.
        val still = face(DigitStyle.ROLLER, at(22, 11, 0))
        val map = shoot(still, "roller-still")
        val box = still.cellDrawnForTest("t4")!!
        val xs = ((box[0] + box[2] * 0.3f).toInt()..(box[0] + box[2] * 0.7f).toInt()).toList()
        val upright = inkHeight(map, xs, box[1].toInt(), (box[1] + box[3]).toInt())
        // Turning: 22:10 to 22:11, half way round, the one coming up from below.
        val view = face(DigitStyle.ROLLER, at(22, 10, 59))
        shoot(view)
        view.atMs = at(22, 11, 0)
        shoot(view)
        val half = (1..1000).first { DigitalClockView.drumTurn(it / 1000.0) >= 0.5 } / 1000.0
        ShadowSystemClock.advanceBy(Duration.ofMillis((view.changeMsForTest() * half).toLong()))
        val turning = shoot(view, "roller-half")
        val angles = view.drumForTest("t4")!!
        val coming = angles[1]
        // Where its spring has it, half way: a twentieth of a turn on.
        assertEquals("the drum is not where its spring has taken it", Math.toRadians(18.0), coming, Math.toRadians(0.6))
        val below = inkHeight(turning, xs, (box[1] + box[3] / 2f).toInt(), (box[1] + box[3]).toInt())
        val r = view.drumRadiusForTest()
        // What a cylinder does to a line of type at an angle φ off the
        // front: its height on the glass shrinks by the cosine.
        println("MEASURE the one upright is %d px tall; at %.1f degrees round the drum %d px of it shows below the middle (drum radius %.0f px)".format(
            upright, Math.toDegrees(coming), below, r
        ))
        assertTrue("the number coming up is not turned: %.1f degrees".format(Math.toDegrees(coming)), coming > Math.toRadians(8.0))
        // The lower part of the incoming one: from its top (or the middle)
        // down to the window's foot. On a cylinder its top is at
        // R sin(φ − g/2R) below the middle; seen whole it would be cos φ
        // shorter than upright.
        val g = upright.toDouble()
        val topOfIt = r * sin(coming - g / (2 * r))
        val footOfIt = r * sin(coming + g / (2 * r))
        val window = box[3] / 2.0
        val expected = minOf(footOfIt, window) - maxOf(topOfIt, 0.0)
        assertEquals("not where a cylinder puts it", expected, below.toDouble(), 6.0)

        // And darker than it stands: the paper of the drum at the window's
        // edges, against its middle.
        val xEdge = box[0] + box[2] * 0.06f
        val middle = around(map, xEdge, box[1] + box[3] / 2f)
        val top = around(map, xEdge, box[1] + box[3] * 0.1f)
        val foot = around(map, xEdge, box[1] + box[3] * 0.9f)
        println("MEASURE the drum's paper: %.0f in the middle, %.0f near the top, %.0f near the foot".format(middle, top, foot))
        assertTrue("the drum is not darker where it turns away", top < middle - 6 && foot < middle - 6)
        // The lips of the window shade its very edges, top and bottom, far
        // more than the drum's curve does a little way in: against the
        // paper where a lip's shade ends, above the light on the glass.
        // Looked at where the window's sides are straight, past the round
        // of its corners: three hundredths of the way in from an edge,
        // that is past c − √(c² − (c − 0.03h)²), for corners of radius c.
        val c = box[3] * 0.22f
        val d = box[3] * 0.03f
        val xLip = box[0] + (c - kotlin.math.sqrt(c * c - (c - d) * (c - d))) + box[3] * 0.03f
        val lipTop = around(map, xLip, box[1] + d)
        val inTop = around(map, xLip, box[1] + box[3] * 0.15f)
        val lipFoot = around(map, xLip, box[1] + box[3] - d)
        val inFoot = around(map, xLip, box[1] + box[3] * 0.85f)
        println("MEASURE the window's lips at %.0f px in: %.0f at the top, %.0f where its shade ends; %.0f at the foot, %.0f where its shade ends".format(
            xLip - box[0], lipTop, inTop, lipFoot, inFoot
        ))
        assertTrue("the window's top lip is not in shadow", lipTop < inTop - 25)
        assertTrue("the window's lower lip is not in shadow", lipFoot < inFoot - 25)
        // And the number on the drum is lit as the paper is: the arriving
        // one, low in the window, darker than the one standing.
        val lit = ClockThemes.MIDNIGHT.decimal
        fun brightestBlue(map: Bitmap, from: Float, to: Float): Int {
            var most = 0
            for (y in from.toInt() until to.toInt()) for (x in xs) {
                val p = map.getPixel(x, y)
                if (Color.blue(p) > Color.red(p) + 60) most = maxOf(most, Color.blue(p))
            }
            return most
        }
        val standing = brightestBlue(map, box[1] + box[3] * 0.45f, box[1] + box[3] * 0.55f)
        val arriving = brightestBlue(turning, box[1] + box[3] * 0.80f, box[1] + box[3] * 0.84f)
        println("MEASURE the number's blue: %d standing, %d arriving low in the window".format(standing, arriving))
        // Fifteen degrees round, the cosine is 0.966 and the light 0.976:
        // six levels of blue in two hundred and fifty-five.
        assertTrue("the number on the drum is not shaded as it turns", arriving <= standing - 4 && Color.blue(lit) > 0)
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
     * And the paper of the drum, lit round its curve: on a pale theme,
     * where a few per cent of the light is plain to see, darker a third
     * of the way out from the middle than at the middle — clear of the
     * lips and of the light on the glass.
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
    fun `the drum's window has light on its glass`() {
        val view = face(DigitStyle.ROLLER, at(22, 11, 0))
        val map = shoot(view)
        val box = view.cellDrawnForTest("t4")!!
        val x = box[0] + box[2] * 0.06f
        // The sheen sits in the upper part of the glass and is gone by the middle.
        val sheen = around(map, x, box[1] + box[3] * 0.22f)
        val below = around(map, x, box[1] + box[3] * 0.78f)
        println("MEASURE the glass: %.0f in the upper part, %.0f in the lower".format(sheen, below))
        assertTrue("no light on the glass", sheen > below + 4)
    }

    @Test
    fun `the cards and the drums take their time`() {
        assertTrue("a flip is over too soon", face(DigitStyle.CARD).changeMsForTest() >= 500L)
        assertTrue("a roll is over too soon", face(DigitStyle.ROLLER).changeMsForTest() >= 450L)
    }
}
