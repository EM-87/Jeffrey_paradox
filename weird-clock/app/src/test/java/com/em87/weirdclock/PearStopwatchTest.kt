package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The stopwatch of the clock made of digits, in the shape of a stopwatch
 * with a screen in it.
 *
 * Asked for from a phone: a stopwatch with hands is round because it
 * comes from the watchmaker's bench, and one with a screen is not — it is
 * more of a pear, made to be held in a fist with the thumb on buttons
 * that are bigger and roomier than a watch's pushers. Ours had been
 * given the round case of the one with hands, crown and all.
 *
 * So the case is a pear, broad end up where the buttons are and narrow
 * end down in the fist: the universal egg of Narushin, Romanov and
 * Griffin, which is the curve that describes the eggs birds lay pear
 * shaped. The two buttons are on its shoulders, large and apart, and the
 * crown's work is a smaller one between them. Each says what it does
 * the way a stopwatch does, printed on the case beside it. The beads a
 * countdown is set by ride a track that keeps to the shape of the case.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PearStopwatchTest {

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

    // ------------------------------------------------------------- the curve

    /**
     * Against the formula. Its four measurements of an egg are its
     * length, its greatest breadth, how far that breadth is from the
     * middle, and its diameter a quarter of the way from the point; the
     * curve has to come out with each of them.
     */
    @Test
    fun `the case is the universal egg, broad end up`() {
        val pear = PearCase()
        val l = PearCase.LENGTH
        val b = PearCase.BREADTH
        val shift = PearCase.SHIFT
        assertEquals("its greatest breadth, where the formula puts it", b / 2, pear.halfBreadth(-shift), 1e-9)
        assertEquals("a quarter of the way from the point", pear.quarter / 2, pear.halfBreadth(l / 4), 1e-9)
        assertEquals("the broad end", 0.0, pear.halfBreadth(-l / 2), 1e-9)
        assertEquals("the point", 0.0, pear.halfBreadth(l / 2), 1e-9)
        assertTrue(
            "a pear and not an egg: no narrower towards the point than the plain egg",
            pear.quarter < PearCase.plainQuarter(l, b, shift) * 0.97
        )
        // Nothing anywhere is broader than its greatest breadth, and it
        // is broadest where it was asked to be: the formula drawn in
        // towards the point would have been broader, and higher up.
        var s = -l / 2
        var widest = -l / 2
        while (s <= l / 2) {
            assertTrue("broader than its breadth at $s", pear.halfBreadth(s) <= b / 2 + 1e-9)
            if (pear.halfBreadth(s) > pear.halfBreadth(widest)) widest = s
            s += 0.0001
        }
        assertEquals("where it is broadest", -shift, widest, 2e-4)

        // Convex all the way round: the edge never turns back on itself,
        // which a pear with a waist would, and which no case is.
        val xs = DoubleArray(1440)
        val ys = DoubleArray(1440)
        val p = DoubleArray(2)
        for (i in 0 until 1440) {
            pear.at(2 * Math.PI * i / 1440, p)
            xs[i] = p[0]
            ys[i] = p[1]
        }
        var turnsBack = 0
        for (i in 0 until 1440) {
            val a = (i + 1439) % 1440
            val c = (i + 1) % 1440
            val cross = (xs[i] - xs[a]) * (ys[c] - ys[i]) - (ys[i] - ys[a]) * (xs[c] - xs[i])
            if (cross < -1e-12) turnsBack++
        }
        assertEquals("places the edge turns the wrong way", 0, turnsBack)

        // Broad end up: a quarter of the way down from the top it is
        // broader than a quarter of the way up from the point.
        val up = pear.halfBreadth(-l / 4)
        val down = pear.halfBreadth(l / 4)
        println("MEASURE the case: %.3f across at the shoulders, %.3f at the chin, %.3f tall, %.3f wide".format(
            2 * up, 2 * down, pear.edge(0.0) + pear.edge(180.0), b
        ))
        assertTrue("the shoulders are no wider than the chin", up > down * 1.05)
        assertTrue("it is not taller than it is wide", pear.edge(0.0) + pear.edge(180.0) > b * 1.05)

        // And every point the edge is said to be at is on the curve, to a
        // billionth of a radius: a table of where each bearing meets it
        // gets within a millionth, and Newton's method the rest.
        var off = 0.0
        for (tenth in 0 until 3600) {
            val deg = tenth / 10.0
            val e = pear.edge(deg)
            val x = sin(Math.toRadians(deg)) * e
            val y = -cos(Math.toRadians(deg)) * e
            off = maxOf(off, abs(pear.halfBreadth(y - PearCase.DROP) - abs(x)))
        }
        println("MEASURE the edge's bearings against the curve: %.2e of a radius at worst".format(off))
        assertTrue("the edge is %.2e of a radius off the curve".format(off), off < 1e-9)
    }

    /**
     * Drawn as the curve is, and not as a polygon near it: the outline
     * is cubics with the curve's own tangents at both ends of each, so
     * that it is on the curve between its joints too, which straight
     * lines a few pixels long would miss by a fraction of one.
     */
    @Test
    fun `the outline is on the curve between its joints`() {
        val pear = PearCase()
        val path = android.graphics.Path()
        val r = 600f
        pear.outline(path, 0f, 0f, r)
        val measure = android.graphics.PathMeasure(path, true)
        val p = FloatArray(2)
        var worst = 0.0
        val steps = 4000
        for (i in 0 until steps) {
            measure.getPosTan(measure.length * i / steps, p, null)
            val deg = Math.toDegrees(Math.atan2(p[0].toDouble(), -p[1].toDouble()))
            worst = maxOf(worst, abs(hypot(p[0].toDouble(), p[1].toDouble()) - pear.edge(deg) * r))
        }
        println("MEASURE the outline against the curve at a radius of 600 px: %.4f px at worst".format(worst))
        assertTrue("the outline is %.4f px off the curve".format(worst), worst < 0.02)
    }

    // -------------------------------------------------------------- the case

    /** A stopwatch, on a view of its own, standing at [ms]. */
    private fun stopwatch(screen: Boolean = true, ms: Long = 83_456L, dress: ClockView.() -> Unit = {}): ClockView =
        ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            chronoProvider = { ms }
            chronoButtons = true
            chronoLaps = true
            lcdChrono = screen
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
            // The pushers grow in with the card; let them finish.
            ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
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

    /** How far out along the ray at [deg] the last solid pixel of the case is. */
    private fun outerEdge(map: Bitmap, deg: Double): Double {
        var last = 0.0
        var d = 0.0
        while (d < 700.0) {
            val x = (w / 2.0 + sin(Math.toRadians(deg)) * d).toInt()
            val y = (h / 2.0 - cos(Math.toRadians(deg)) * d).toInt()
            if (x !in 0 until w || y !in 0 until h) break
            if (Color.alpha(map.getPixel(x, y)) > 128) last = d
            d += 0.25
        }
        return last
    }

    /** Away from the three buttons, where the edge is the case's own. */
    private fun clearOfTheButtons(deg: Int): Boolean =
        abs(deg - 43) > 22 && abs(deg - 317) > 22 && deg > 14 && deg < 346

    @Test
    fun `the stopwatch with a screen is that pear, and the one with hands is still round`() {
        val pearView = stopwatch()
        assertTrue("the stopwatch with a screen is not a pear", pearView.pearForTest())
        val pear = shoot(pearView, "pear-stopwatch")
        val worst = (0 until 360).filter(::clearOfTheButtons).maxOf { deg ->
            val expected = pearView.caseEdgeForTest(deg.toDouble()) + pearView.rimWidthForTest() / 2.0
            abs(outerEdge(pear, deg.toDouble()) - expected)
        }
        println("MEASURE the drawn case against the curve: %.2f px at worst".format(worst))
        assertTrue("the drawn case is %.2f px off the curve".format(worst), worst < 2.0)
        // As broad as the round case was, and taller: its greatest
        // breadth, measured on the picture row by row, against the
        // round one's diameter.
        val broadest = (0 until h).maxOf { y ->
            val solid = (0 until w).filter { Color.alpha(pear.getPixel(it, y)) > 128 }
            // Only rows through the case itself, below its buttons.
            if (y < h / 2 - 100 || solid.isEmpty()) 0 else solid.last() - solid.first() + 1
        }
        val diameter = 2 * (stopwatch(screen = false).dialRadiusForTest() + pearView.rimWidthForTest() / 2)
        println("MEASURE the case is %d px across at its broadest, %.0f tall; the round one is %.0f across".format(
            broadest, pearView.caseEdgeForTest(0.0) + pearView.caseEdgeForTest(180.0), diameter
        ))
        assertEquals("as broad as the round case", diameter, broadest.toDouble(), 3.0)

        // Whatever shape the dial with hands has been given, a
        // stopwatch with a screen is the same pear: those are a watch's.
        for (shape in ClockView.DialShape.entries) {
            val shaped = shoot(stopwatch { dialShape = shape })
            assertTrue("the pear changed with the dial's shape, $shape", shaped.sameAs(pear))
        }
        // And what is sized on it is sized by the pear, not by the shape
        // it is not: the beads of a countdown, on every one of them.
        fun beaded(shape: ClockView.DialShape) = shoot(
            stopwatch {
                dialShape = shape
                bezelBeads = true
                chronoSettable = true
            }
        )
        val beads = beaded(ClockView.DialShape.CIRCLE)
        for (shape in ClockView.DialShape.entries) {
            assertTrue("the countdown's beads changed with the dial's shape, $shape", beaded(shape).sameAs(beads))
        }

        // The one with hands is what it was: a circle with a crown and two pushers.
        // Without the row of digits it writes under itself, which a ray
        // looking for the case's edge would find first.
        val roundView = stopwatch(screen = false) { showDigitalReadout = false }
        assertFalse("the stopwatch with hands has become a pear", roundView.pearForTest())
        val round = shoot(roundView)
        val rr = roundView.dialRadiusForTest().toDouble() + roundView.rimWidthForTest() / 2.0
        for (deg in (0 until 360).filter { abs(it - 45) > 20 && abs(it - 315) > 20 && it > 14 && it < 346 }) {
            assertEquals("the round case at $deg degrees", rr, outerEdge(round, deg.toDouble()), 2.0)
        }
    }

    /** The case's colour, or near it: what a pixel of the body looks like. */
    private fun apart(p: Int, q: Int): Int =
        intArrayOf(0, 8, 16).sumOf { abs(((p shr it) and 0xFF) - ((q shr it) and 0xFF)) }

    @Test
    fun `its buttons are on its shoulders, big and apart`() {
        val view = stopwatch()
        val map = shoot(view)
        val r = view.dialRadiusForTest().toDouble()
        // Big: as wide across as a thumb is, measured on the picture
        // along the edge just outside the case at each shoulder.
        for ((which, deg) in listOf(1 to 43.0, 2 to 317.0)) {
            val edge = view.caseEdgeForTest(deg)
            val out = edge + r * 0.06
            val a = Math.toRadians(deg)
            // Along the tangent of a circle through the button's middle:
            // near enough to the case's own on a button this size.
            var solid = 0
            var t = -r * 0.35
            while (t <= r * 0.35) {
                val x = (w / 2.0 + sin(a) * out + cos(a) * t).toInt()
                val y = (h / 2.0 - cos(a) * out + sin(a) * t).toInt()
                if (x in 0 until w && y in 0 until h && Color.alpha(map.getPixel(x, y)) > 128) solid++
                t += 1.0
            }
            println("MEASURE button $which is %.0f px across, %.2f of the radius (the round case's pushers: 0.12 and 0.08)".format(
                solid.toDouble(), solid / r
            ))
            assertTrue("button $which is ${solid / r} of the radius across", solid / r > 0.32)
        }
        // Apart: along the top of the case, outside it, there is room
        // between each shoulder button and the small one in the middle.
        val gaps = mutableListOf<Int>()
        var inGap = false
        var lastSolid = false
        for (deg in -60..60) {
            val e = view.caseEdgeForTest((deg + 360.0) % 360.0) + r * 0.05
            val x = (w / 2.0 + sin(Math.toRadians(deg.toDouble())) * e).toInt()
            val y = (h / 2.0 - cos(Math.toRadians(deg.toDouble())) * e).toInt()
            val solid = Color.alpha(map.getPixel(x, y)) > 128
            if (!solid && lastSolid) { inGap = true; gaps.add(0) }
            if (!solid && inGap) gaps[gaps.size - 1]++
            if (solid) inGap = false
            lastSolid = solid
        }
        println("MEASURE the gaps between the buttons along the top: $gaps degrees")
        assertTrue("the buttons along the top run together: $gaps", gaps.count { it >= 3 } >= 2)
    }

    private fun light(p: Int): Int = Color.red(p) + Color.green(p) + Color.blue(p)

    /** The pixel [out] radii beyond the case's edge along the bearing [deg], [side] radii to one side. */
    private fun beyond(view: ClockView, map: Bitmap, deg: Double, out: Double, side: Double = 0.0): Int {
        val r = view.dialRadiusForTest().toDouble()
        val d = view.caseEdgeForTest(deg) + out * r
        val a = Math.toRadians(deg)
        val x = (w / 2.0 + sin(a) * d + cos(a) * side * r).toInt()
        val y = (h / 2.0 - cos(a) * d + sin(a) * side * r).toInt()
        return map.getPixel(x, y)
    }

    /** How far the button at [deg] stands out of the case, in radii, on the picture. */
    private fun standsOut(view: ClockView, map: Bitmap, deg: Double): Double {
        var out = 0.0
        var k = 0.0
        while (k < 0.3) {
            if (Color.alpha(beyond(view, map, deg, k)) > 128) out = k
            k += 0.002
        }
        return out
    }

    /**
     * What makes a button look like one: a collar round its root, darker
     * than it, which is the gap it goes into; an end that catches the
     * light; going in when pressed; and the one that starts it in the
     * colour of a running hand while it runs.
     */
    @Test
    fun `a button has a collar and a lit end, goes in when pressed, and the running one says so`() {
        val view = stopwatch()
        val map = shoot(view)
        val body = beyond(view, map, 43.0, 0.05)
        val end = beyond(view, map, 43.0, 0.11)
        val collar = beyond(view, map, 43.0, 0.03, side = 0.215)
        println("MEASURE the button that starts it: body ${light(body)}, end ${light(end)}, collar ${light(collar)}")
        assertTrue("the end is not lit", light(end) > light(body) + 20)
        assertTrue("there is no collar", Color.alpha(collar) > 128 && light(collar) < light(body) - 20)

        val standing = standsOut(view, map, 43.0)
        val down = android.os.SystemClock.uptimeMillis()
        val at = view.pusherForTest(1)
        touch(view, MotionEvent.ACTION_DOWN, at.x, at.y, down)
        val pressed = standsOut(view, shoot(view), 43.0)
        touch(view, MotionEvent.ACTION_UP, at.x, at.y, down)
        val released = standsOut(view, shoot(view), 43.0)
        println("MEASURE the button stands %.3f out, %.3f pressed, %.3f let go".format(standing, pressed, released))
        assertTrue("pressed, it does not go in", pressed < standing - 0.04)
        assertEquals("let go, it does not come back", standing, released, 0.004)

        val running = stopwatch { chronoRunning = true }
        val runningMap = shoot(running, "pear-running")
        val hand = ClockThemes.MIDNIGHT.secondHand
        val cap = beyond(running, runningMap, 43.0, 0.05)
        val other = beyond(running, runningMap, 317.0, 0.05)
        println("MEASURE running: the starting button ${apart(cap, hand)} from the running colour, the other ${apart(other, hand)}")
        assertTrue("the running button is not the running colour", apart(cap, hand) < 30)
        assertTrue("the other button turned the running colour too", apart(other, hand) > 100)
    }

    /**
     * Square to the case: each button stands out along the case's normal
     * where it meets it, which at the shoulders is not the radius — worked
     * out here from the edge itself, a hundredth of a degree either side.
     */
    @Test
    fun `each button stands square to the case`() {
        val view = stopwatch()
        shoot(view)
        for ((which, deg) in listOf(1 to 43.0, 2 to 317.0, 3 to 0.0)) {
            val d = 0.01
            fun point(b: Double): Pair<Double, Double> {
                val e = view.caseEdgeForTest(b)
                return sin(Math.toRadians(b)) * e to -cos(Math.toRadians(b)) * e
            }
            val (x1, y1) = point(deg - d)
            val (x2, y2) = point(deg + d)
            // Clockwise along the edge, (tx, ty); outwards is (ty, −tx),
            // whose bearing from twelve is atan2(ty, tx).
            val normal = Math.toDegrees(Math.atan2(y2 - y1, x2 - x1))
            val tilt = view.buttonTiltForTest(which).toDouble()
            val off = ((tilt - normal) % 360.0 + 540.0) % 360.0 - 180.0
            println("MEASURE button $which at %.0f degrees stands at %.2f, the case's normal there %.2f".format(deg, tilt, normal))
            assertEquals("button $which is not square to the case", 0.0, off, 0.3)
        }
    }

    /** And what each says is printed beside it, on the case. */
    @Test
    fun `each sign is beside its button`() {
        val view = stopwatch()
        shoot(view)
        val r = view.dialRadiusForTest()
        for (which in 1..3) {
            val box = view.legendBoxForTest(which)
            val button = view.pusherForTest(which)
            val apart = hypot((box.centerX() - button.x).toDouble(), (box.centerY() - button.y).toDouble())
            val deg = Math.toDegrees(Math.atan2((box.centerX() - w / 2f).toDouble(), (h / 2f - box.centerY()).toDouble()))
            val out = hypot((box.centerX() - w / 2f).toDouble(), (box.centerY() - h / 2f).toDouble())
            println("MEASURE the sign of button $which is %.2f of the radius from it, %.2f in from the edge".format(
                apart / r, (view.caseEdgeForTest((deg + 360.0) % 360.0) - out) / r
            ))
            assertTrue("the sign of button $which is %.2f of the radius from it".format(apart / r), apart < r * 0.45)
            assertTrue("the sign of button $which is off the case", out < view.caseEdgeForTest((deg + 360.0) % 360.0) - r * 0.15)
        }
    }

    private fun touch(view: View, action: Int, x: Float, y: Float, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun press(view: View, at: android.graphics.PointF) {
        val down = android.os.SystemClock.uptimeMillis()
        touch(view, MotionEvent.ACTION_DOWN, at.x, at.y, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        touch(view, MotionEvent.ACTION_UP, at.x, at.y, down)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    @Test
    fun `each button does what it is, where it is drawn`() {
        var started = 0
        var reset = 0
        var crowned = 0
        val view = stopwatch {
            onChronoStartStop = { started++ }
            onChronoReset = { reset++ }
            onCrownTap = { crowned++ }
        }
        shoot(view, "pear-buttons")
        val r = view.dialRadiusForTest().toDouble()
        // The middle of each, as drawn: out along its own angle.
        for ((which, deg) in listOf(1 to 43.0, 2 to 317.0, 3 to 0.0)) {
            val at = view.pusherForTest(which)
            val dist = hypot(at.x - w / 2.0, at.y - h / 2.0)
            val edge = view.caseEdgeForTest(deg)
            assertTrue("button $which is not on the edge: $dist against $edge", dist > edge - r * 0.02 && dist < edge + r * 0.2)
        }
        press(view, view.pusherForTest(1))
        press(view, view.pusherForTest(2))
        press(view, view.pusherForTest(3))
        assertEquals("starts", 1, started)
        assertEquals("laps or clears", 1, reset)
        assertEquals("brings back", 1, crowned)
        // And the lower half of the case, just outside it, is nothing a
        // press can find.
        for (deg in listOf(135.0, 225.0)) {
            val x = (w / 2.0 + sin(Math.toRadians(deg)) * view.caseEdgeForTest(deg) * 1.05).toFloat()
            val y = (h / 2.0 - cos(Math.toRadians(deg)) * view.caseEdgeForTest(deg) * 1.05).toFloat()
            press(view, android.graphics.PointF(x, y))
        }
        assertEquals("a press on the lower half of the case started it", 1, started)
    }

    /**
     * Each says what it does, printed on the case beside it as a
     * stopwatch has it — in signs, the same ones the volume keys are
     * shown with: start and pause by the one that starts it; a lap and
     * a clear by the other on the stopwatch, only a clear on the
     * countdown; and bringing back by the small one.
     */
    @Test
    fun `each button says what it does beside it`() {
        val printed = ClockThemes.MIDNIGHT.tick
        val face = ClockThemes.MIDNIGHT.face
        fun inkNear(view: ClockView, map: Bitmap, which: Int): Int {
            val box = view.legendBoxForTest(which)
            var ink = 0
            for (y in box.top.toInt() until box.bottom.toInt()) for (x in box.left.toInt() until box.right.toInt()) {
                val p = map.getPixel(x, y)
                // Printed in the colour of the marks, a little thin: at
                // least half way from the case's colour to it.
                if (apart(p, printed) < apart(face, printed) / 2) ink++
            }
            return ink
        }
        val watch = stopwatch()
        val watchMap = shoot(watch, "pear-legends")
        val bare = stopwatch { chronoButtons = false }
        val bareMap = shoot(bare)
        for (which in 1..3) {
            val ink = inkNear(watch, watchMap, which)
            val none = inkNear(bare, bareMap, which)
            println("MEASURE the sign beside button $which: $ink px of ink, $none with no buttons on the case")
            assertTrue("nothing printed beside button $which", ink > 60)
            assertTrue("the sign beside button $which is there without its button", none < 10)
        }
        // The stopwatch laps and clears; the countdown only clears: the
        // second sign is smaller there.
        val countdown = stopwatch { chronoLaps = false }
        val countdownMap = shoot(countdown)
        val laps = inkNear(watch, watchMap, 2)
        val clears = inkNear(countdown, countdownMap, 2)
        println("MEASURE beside the second button: $laps px where it laps and clears, $clears where it only clears")
        assertTrue("the countdown's second button says it laps", clears < laps * 0.8)
    }

    /** The holes the beep comes out of, under the screen. */
    @Test
    fun `the beeper is under the screen`() {
        val view = stopwatch()
        val map = shoot(view)
        val r = view.dialRadiusForTest()
        val face = ClockThemes.MIDNIGHT.face
        val holes = view.grilleForTest()
        assertEquals("holes", 7, holes.size)
        for (hole in holes) {
            assertTrue("a hole above the screen's foot", hole.y > h / 2f + r * 0.35f)
            val p = map.getPixel(hole.x.toInt(), hole.y.toInt())
            assertTrue("the hole at $hole is the face's colour", apart(p, face) > 12)
        }
        val round = stopwatch(screen = false)
        assertEquals("holes in the round case", 0, round.grilleForTest().size)
    }

    // ------------------------------------------------------------ the beads

    /**
     * "El slider con forma de pera tampoco es la mejor idea." The beads
     * ride a ring, round as a timer's: one distance from the middle all
     * the way round, inside the case everywhere by more than a bead, and
     * clear of the screen's corners.
     */
    @Test
    fun `the beads ride a round ring inside the case`() {
        var standing = 5 * 60_000L
        val view = ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            chronoProvider = { standing }
            chronoButtons = true
            chronoSettable = true
            touchHandsEnabled = true
            lcdChrono = true
            bezelBeads = true
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }
        shoot(view, "pear-countdown")
        val r = view.dialRadiusForTest()
        val reaches = mutableListOf<Double>()
        for (minutes in 0 until 60 step 3) {
            standing = minutes * 60_000L + 1_000L
            val bead = view.beadForTest(ClockView.Hand.MINUTE)!!
            reaches.add(hypot(bead.x - w / 2.0, bead.y - h / 2.0))
        }
        val ring = reaches.average()
        println("MEASURE the beads from the middle: %.2f to %.2f px (%.3f of the radius)".format(reaches.min(), reaches.max(), ring / r))
        assertTrue("the ring is not round: ${reaches.min()} to ${reaches.max()}", reaches.max() - reaches.min() < 1.0)
        // Inside the case all the way round, by more than a bead.
        val closest = (0 until 3600).minOf { view.caseEdgeForTest(it / 10.0) - ring }
        println("MEASURE the ring %.1f px inside the case at its narrowest".format(closest))
        assertTrue("the ring runs out of the case: $closest", closest > r * 0.03)
        // And clear of the screen's corners.
        shoot(view)
        val glass = view.lcdGlassForTest()!!
        val corner = hypot(maxOf(abs(glass[0] - w / 2.0), abs(glass[2] - w / 2.0)), maxOf(abs(glass[1] - h / 2.0), abs(glass[3] - h / 2.0)))
        println("MEASURE the screen's corners %.1f px from the middle, the ring %.1f".format(corner, ring))
        assertTrue("the ring runs over the screen", corner < ring - r * 0.03)
    }

    /**
     * The ring's twelve marks are on it, the faint line of it is there
     * between them, and what is lit is lit along it — clockwise from the
     * top, or the other way round on a clock that runs backwards.
     */
    @Test
    fun `the ring's marks and its lit part go round it, either way`() {
        val night = ClockThemes.MIDNIGHT
        for (backwards in listOf(false, true)) {
            val view = ClockView(context).apply {
                theme = night
                chronoProvider = { 5 * 60_000L }
                chronoSettable = true
                lcdChrono = true
                bezelBeads = true
                mirrored = backwards
                measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                layout(0, 0, w, h)
            }
            val map = shoot(view, if (backwards) "pear-countdown-backwards" else null)
            fun on(deg: Double): Int {
                val d = view.beadTrackForTest(deg)
                val a = Math.toRadians(deg)
                return map.getPixel((w / 2.0 + sin(a) * d).toInt(), (h / 2.0 - cos(a) * d).toInt())
            }
            val way = if (backwards) "backwards" else "forwards"
            val mark = on(90.0)
            val between = on(105.0)
            println("MEASURE the track $way: a mark ${light(mark)}, between the marks ${light(between)}, the face ${light(night.face)}")
            assertTrue("$way: no mark where the track is at three o'clock", light(mark) > light(between) + 12)
            assertTrue("$way: no track between the marks", apart(between, night.face) > 6)
            // Five minutes is lit: thirty degrees from the top, one way.
            val lit = if (backwards) 340.0 else 20.0
            val unlit = if (backwards) 20.0 else 340.0
            assertTrue("$way: the five minutes are not lit", apart(on(lit), night.decimal) < 60)
            assertTrue("$way: the wrong side of the top is lit", apart(on(unlit), night.decimal) > 150)
        }
    }

    // -------------------------------------------------------------- the app

    @Test
    fun `the clock made of digits times things with a pear`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putString(Prefs.THEME, "terminal")
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            for (card in listOf(Card.STOPWATCH, Card.REVERSE)) {
                app.goToForTest(card)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                val dial = if (card == Card.STOPWATCH) {
                    app.findViewById<ClockView>(R.id.stopwatch_clock_view)
                } else {
                    app.countdownForTest()!!
                }
                assertTrue("the digits' ${card.name.lowercase()} is round", dial.pearForTest())
            }
        }
        // And the clock with hands keeps its round ones.
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            app.goToForTest(Card.REVERSE)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertFalse("the hands' countdown is a pear", app.countdownForTest()!!.pearForTest())
        }
    }
}
