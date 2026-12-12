package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The arithmetic behind the drawn displays' shapes — see [SegmentGeometry].
 *
 * The glass is where [DaylightTest] and [CometShapeTest] look; these look
 * at the numbers the glass is drawn from, which is where a mistake can be
 * named rather than only seen.
 */
class SegmentGeometryTest {

    private fun points(shape: FloatArray) = shape.size / 2

    // The least distance between two closed outlines, nought if they cross.
    private fun apart(a: FloatArray, b: FloatArray): Float {
        var best = Float.MAX_VALUE
        fun along(p: FloatArray, q: FloatArray) {
            val n = points(q)
            for (i in 0 until points(p)) {
                val x = p[2 * i]
                val y = p[2 * i + 1]
                for (k in 0 until n) {
                    val k2 = (k + 1) % n
                    val ex = q[2 * k2] - q[2 * k]
                    val ey = q[2 * k2 + 1] - q[2 * k + 1]
                    val l2 = ex * ex + ey * ey
                    val t = if (l2 == 0f) 0f else (((x - q[2 * k]) * ex + (y - q[2 * k + 1]) * ey) / l2).coerceIn(0f, 1f)
                    best = minOf(best, hypot(x - q[2 * k] - ex * t, y - q[2 * k + 1] - ey * t))
                }
            }
        }
        along(a, b)
        along(b, a)
        return best
    }

    /**
     * No two bars come nearer than the display's daylight — the narrowest
     * gap in its drawing — nor nearer than the glass can show, at any
     * weight and any size the app draws them.
     *
     * The guarantee the class comment proves, checked: every pair of bars
     * that is near enough to meet, for three weights and five sizes, the
     * least distance between what is actually painted.
     */
    @Test
    fun `the daylight is kept`() {
        val bad = ArrayList<String>()
        for (kind in listOf(Segments.Kind.SIXTEEN, Segments.Kind.NINE)) {
            val bars = Segments.bars(kind)
            for (weight in listOf(0.70f, 1f, 1.45f)) for (height in listOf(60f, 90f, 115f, 250f, 555f)) {
                val floor = SegmentGeometry.DAYLIGHT_PX / height
                val shapes = SegmentGeometry.shapes(kind, weight, floor)
                for (i in bars.indices) for (j in i + 1 until bars.size) {
                    val a = shapes[i] ?: continue
                    val b = shapes[j] ?: continue
                    val drawn = SegmentGeometry.drawnGap(kind, i, j)
                    if (drawn >= 0.2f) continue
                    // The display's daylight: the narrowest gap in its
                    // drawing, which bars further apart may close to.
                    val want = maxOf(minOf(drawn, SegmentGeometry.drawnDaylight(kind)), floor)
                    val got = apart(a, b)
                    // A tenth of a pixel for the chords between the points
                    // the rule is applied at.
                    if (got < want - 0.1f / height) {
                        bad += "$kind w$weight h$height ${bars[i].bit}/${bars[j].bit}: " +
                            "%.2f px, wanted %.2f".format(got * height, want * height)
                    }
                }
            }
        }
        assertTrue("too near: $bad", bad.isEmpty())
    }

    /**
     * The Comet's curves turn only where they are cut.
     *
     * Walking each of the nine outlines as it is painted, a turn at a
     * vertex is only visible if the edges either side of it are long
     * enough to show it: a vertex turning θ between edges of length L
     * stands about θL/8 off the curve through its neighbours. That is
     * held under four hundredths of a pixel at the largest size the panel
     * draws —
     * a digit five hundred and fifty-five pixels tall, lying down — at
     * every vertex but the ten where a cut meets the metal: the floor's
     * two horns and the feet of the bottom-left arm, the bottom stem and
     * the bottom-right arm. The drawing as handed over turned thirty and
     * sixty degrees at a vertex round every tip and down the floor's
     * bulge, on edges up to forty thousandths long, and that was the
     * facets and the wedge.
     */
    @Test
    fun `the comet's curves turn only where they are cut`() {
        val kind = Segments.Kind.NINE
        val shapes = SegmentGeometry.shapes(kind, 1f, 0f)
        val corners = HashMap<Int, Int>()
        var worst = 0.0
        val ratio = Segments.aspect(kind)
        var worstBefore = 0.0
        for ((index, bar) in Segments.bars(kind).withIndex()) {
            for (before in listOf(false, true)) {
                val s = if (before) {
                    val o = bar.outline!!
                    FloatArray(o.size) { if (it % 2 == 0) o[it] * ratio else o[it] }
                } else shapes[index]!!
                val n = points(s)
                for (i in 0 until n) {
                    val p = (i + n - 1) % n
                    val q = (i + 1) % n
                    val l1 = hypot(s[2 * i] - s[2 * p], s[2 * i + 1] - s[2 * p + 1])
                    val l2 = hypot(s[2 * q] - s[2 * i], s[2 * q + 1] - s[2 * i + 1])
                    if (l1 < 1e-7f || l2 < 1e-7f) continue
                    val a1 = atan2((s[2 * i + 1] - s[2 * p + 1]).toDouble(), (s[2 * i] - s[2 * p]).toDouble())
                    val a2 = atan2((s[2 * q + 1] - s[2 * i + 1]).toDouble(), (s[2 * q] - s[2 * i]).toDouble())
                    var turn = abs(a2 - a1)
                    if (turn > Math.PI) turn = 2 * Math.PI - turn
                    if (turn > Math.toRadians(25.0)) {
                        if (!before) corners[bar.bit] = (corners[bar.bit] ?: 0) + 1
                        continue
                    }
                    val off = turn * minOf(l1, l2) / 8.0 * 555.0
                    if (before) worstBefore = maxOf(worstBefore, off) else worst = maxOf(worst, off)
                }
            }
        }
        println("MEASURE comet corners $corners, worst facet %.3f px now, %.3f px as drawn".format(worst, worstBefore))
        assertEquals(
            mapOf(Segments.FLOOR to 4, Segments.ARM_SW to 2, Segments.STEM_DOWN to 2, Segments.ARM_SE to 2),
            corners
        )
        // Four hundredths of a pixel: the handles of each cubic are shared
        // out so the curve bends one way along it, which takes the worst
        // facet from 0.047 to 0.037 — a hundredth of a pixel, and a
        // hundredth of a pixel is a shade of the pixel the edge falls in.
        assertTrue("a facet stands %.3f px off the curve".format(worst), worst < 0.04)
    }

    /**
     * Between two vertices of the drawing a curve bends one way only.
     *
     * Where a long gentle arc of the drawing ran into a tight cap, the
     * circle through a vertex and its two neighbours was neither of them,
     * and the long arc came out as a wave — out, then in — on the
     * Comet's top-right arm and the stem of its one. Measured by what it
     * does on the glass: along a stretch where the drawing's vertices all
     * turn the same way, the curve may bulge to the outside of the chord
     * between them, as an arc does, and must not cross to the inside of
     * it by more than a twentieth of a pixel at the largest size the
     * panel draws.
     */
    @Test
    fun `a curve bends one way between the drawing's vertices`() {
        val kind = Segments.Kind.NINE
        val ratio = Segments.aspect(kind)
        val shapes = SegmentGeometry.shapes(kind, 1f, 0f)
        var worst = 0.0
        var where = ""
        for ((index, bar) in Segments.bars(kind).withIndex()) {
            val o = bar.outline!!
            var n = o.size / 2
            if (o[0] == o[2 * n - 2] && o[1] == o[2 * n - 1]) n--
            val vx = FloatArray(n) { o[2 * it] * ratio }
            val vy = FloatArray(n) { o[2 * it + 1] }
            fun turnAt(i: Int): Double {
                val p = (i + n - 1) % n
                val q = (i + 1) % n
                val ax = (vx[i] - vx[p]).toDouble(); val ay = (vy[i] - vy[p]).toDouble()
                val bx = (vx[q] - vx[i]).toDouble(); val by = (vy[q] - vy[i]).toDouble()
                return atan2(ax * by - ay * bx, ax * bx + ay * by)
            }
            val s = shapes[index]!!
            val m = points(s)
            val at = IntArray(n) { v ->
                (0 until m).minByOrNull { hypot(s[2 * it] - vx[v], s[2 * it + 1] - vy[v]) }!!
            }
            for (v in 0 until n) {
                val w = (v + 1) % n
                val t0 = turnAt(v)
                val t1 = turnAt(w)
                if (t0 * t1 <= 0.0) continue
                val cx = (vx[w] - vx[v]).toDouble()
                val cy = (vy[w] - vy[v]).toDouble()
                val c = hypot(cx, cy)
                if (c < 1e-6) continue
                var k = (at[v] + 1) % m
                while (k != at[w]) {
                    // Which side of the chord: a curve turning left bulges
                    // to the right of its chord, so the inside of the bend
                    // is the side the turn goes to.
                    val side = (cx * (s[2 * k + 1] - vy[v]) - cy * (s[2 * k] - vx[v])) / c
                    val inside = side * Math.signum(t0)
                    if (inside > worst) {
                        worst = inside
                        where = "${bar.bit} between vertices $v and $w"
                    }
                    k = (k + 1) % m
                }
            }
        }
        println("MEASURE worst wave %.4f px at 555, $where".format(worst * 555))
        assertTrue("a curve waves %.4f px: $where".format(worst * 555), worst * 555 < 0.05)
    }

    /**
     * Where the end of one bar points at the side of another, the end
     * makes the room and the side keeps its weight.
     *
     * Rome's middle rail stops just short of the left upright. At the
     * heavy weight both want to grow into that gap, and splitting it
     * would take a bite out of the upright's side exactly where the eye
     * runs along it. So the rail draws back, and the upright is as wide
     * there as anywhere else along it.
     */
    @Test
    fun `an end gives way to a side`() {
        val kind = Segments.Kind.SIXTEEN
        val bars = Segments.bars(kind)
        val left = SegmentGeometry.shapes(kind, 1.45f, 0f)[bars.indexOfFirst { it.bit == Segments.LEFT }]!!
        // How wide the upright is across a level line.
        fun across(y: Float): Float {
            var lo = Float.MAX_VALUE
            var hi = -Float.MAX_VALUE
            val n = points(left)
            for (i in 0 until n) {
                val j = (i + 1) % n
                val y0 = left[2 * i + 1]
                val y1 = left[2 * j + 1]
                if ((y0 > y) == (y1 > y)) continue
                val x = left[2 * i] + (left[2 * j] - left[2 * i]) * (y - y0) / (y1 - y0)
                lo = minOf(lo, x)
                hi = maxOf(hi, x)
            }
            return hi - lo
        }
        val facing = across(0.5f)
        val clear = across(0.3f)
        println("MEASURE heavy upright %.4f wide where the rail points at it, %.4f elsewhere".format(facing, clear))
        assertEquals(clear, facing, clear * 0.02f)
    }

    /**
     * What the drawing has straight stays straight.
     *
     * The dash at the waist is a stadium — two straight sides and two
     * round ends — and the one piece of the Comet that is the pen's width
     * all along: that is how the pen was measured. A curve through its
     * corners would bow the sides out, and the dash would be fatter in
     * the middle than the pen it was measured with.
     */
    @Test
    fun `the straight sides of the dash stay straight`() {
        val kind = Segments.Kind.NINE
        val waist = SegmentGeometry.shapes(kind, 1f, 0f)[Segments.bars(kind).indexOfFirst { it.bit == Segments.WAIST }]!!
        val mid = (0 until points(waist)).map { waist[2 * it] }.let { (it.min() + it.max()) / 2f }
        var top = Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        val n = points(waist)
        for (i in 0 until n) {
            val j = (i + 1) % n
            val x0 = waist[2 * i]; val x1 = waist[2 * j]
            if ((x0 > mid) == (x1 > mid)) continue
            val y = waist[2 * i + 1] + (waist[2 * j + 1] - waist[2 * i + 1]) * (mid - x0) / (x1 - x0)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
        }
        println("MEASURE the dash is %.5f across its middle, the pen %.5f".format(bottom - top, Segments.native(kind)))
        assertEquals(Segments.native(kind), bottom - top, Segments.native(kind) * 0.01f)
    }

    /**
     * At its own weight, and at a size where the glass needs nothing, Rome
     * is its drawing: every vertex of the file is painted, and every point
     * painted lies on an edge of the file.
     */
    @Test
    fun `rome at its own weight is its drawing`() {
        val kind = Segments.Kind.SIXTEEN
        val ratio = Segments.aspect(kind)
        val shapes = SegmentGeometry.shapes(kind, 1f, 0f)
        for ((index, bar) in Segments.bars(kind).withIndex()) {
            val o = bar.outline ?: continue
            val s = shapes[index]!!
            val n = o.size / 2
            for (v in 0 until n) {
                val x = o[2 * v] * ratio
                val y = o[2 * v + 1]
                val hit = (0 until points(s)).any { abs(s[2 * it] - x) < 1e-5f && abs(s[2 * it + 1] - y) < 1e-5f }
                assertTrue("${bar.bit} lost a vertex", hit)
            }
            for (i in 0 until points(s)) {
                var best = Float.MAX_VALUE
                for (v in 0 until n) {
                    val w = (v + 1) % n
                    val x0 = o[2 * v] * ratio; val y0 = o[2 * v + 1]
                    val ex = o[2 * w] * ratio - x0; val ey = o[2 * w + 1] - y0
                    val l2 = ex * ex + ey * ey
                    val t = (((s[2 * i] - x0) * ex + (s[2 * i + 1] - y0) * ey) / l2).coerceIn(0f, 1f)
                    best = minOf(best, hypot(s[2 * i] - x0 - ex * t, s[2 * i + 1] - y0 - ey * t))
                }
                assertTrue("${bar.bit} moved off its drawing by $best", best < 1e-5f)
            }
        }
    }

    /**
     * The weight is still a weight: heavy bars are thicker in the middle
     * by what the knob says, and hairline ones thinner, on both displays.
     */
    @Test
    fun `heavy is heavier and hairline is lighter`() {
        for (kind in listOf(Segments.Kind.SIXTEEN, Segments.Kind.NINE)) {
            val normal = SegmentGeometry.shapes(kind, 1f, 0f)
            val heavy = SegmentGeometry.shapes(kind, 1.45f, 0f)
            val hair = SegmentGeometry.shapes(kind, 0.70f, 0f)
            fun area(s: FloatArray): Float {
                var a = 0f
                val n = points(s)
                for (i in 0 until n) {
                    val j = (i + 1) % n
                    a += s[2 * i] * s[2 * j + 1] - s[2 * j] * s[2 * i + 1]
                }
                return abs(a) / 2f
            }
            val inkNormal = normal.filterNotNull().sumOf { area(it).toDouble() }
            val inkHeavy = heavy.filterNotNull().sumOf { area(it).toDouble() }
            val inkHair = hair.filterNotNull().sumOf { area(it).toDouble() }
            println("MEASURE $kind ink hairline %.4f normal %.4f heavy %.4f".format(inkHair, inkNormal, inkHeavy))
            assertTrue("$kind heavy is not heavier", inkHeavy > inkNormal * 1.2)
            assertTrue("$kind hairline is not lighter", inkHair < inkNormal * 0.85)
        }
    }
}
