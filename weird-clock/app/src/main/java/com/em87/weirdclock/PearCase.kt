package com.em87.weirdclock

import android.graphics.Path
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The case of a stopwatch with a screen in it: a pear, broad end up.
 *
 * A stopwatch with hands is round because it comes from the watchmaker's
 * bench. One with a screen is held in a fist with the thumb on its
 * buttons, and the ones that are good to hold are broad at the top, where
 * the buttons are, and narrower at the bottom, where the fingers close
 * round it.
 *
 * The curve is the universal egg of Narushin, Romanov and Griffin (Annals
 * of the New York Academy of Sciences, 2021), which describes every egg
 * a bird lays from four measurements of it — its length, its greatest
 * breadth, how far that breadth is from the middle, and its diameter a
 * quarter of the way from the point — and the pear-shaped ones among
 * them too, which is what this is: an egg a little narrower towards its
 * point than the plain egg (Hügelschäffer's) with the same three first
 * measurements. Point down.
 *
 * Everything is in units of the dial's radius, about the middle of the
 * view, x to the right and y down, and bearings are in degrees clockwise
 * from twelve, as everything else on a dial is.
 */
internal class PearCase(
    private val length: Double = LENGTH,
    breadth: Double = BREADTH,
    shift: Double = SHIFT,
    neck: Double = NECK,
    private val drop: Double = DROP
) {
    /** Its diameter a quarter of its length from the point. */
    val quarter: Double = plainQuarter(length, breadth, shift) * neck

    /**
     * The formula's own breadth and shift.
     *
     * The universal egg keeps two of its four measurements exactly
     * whatever they are — its length, and its diameter a quarter of the
     * way from the point — and the other two only for the plain egg:
     * drawn in towards the point, its greatest breadth comes out a little
     * broader than the one it was given and a little nearer the broad end
     * (for this case, by 0.44 % and by a tenth of a radius). So those two
     * are solved for, by Newton's method in two unknowns, until the
     * curve's greatest breadth is [breadth], [shift] above its middle.
     */
    private val model = solve(length, breadth, shift, quarter)

    private val l2 = length * length
    private val b = model[0]
    private val w = model[1]
    private val w2 = w * w
    private val s55 = sqrt(5.5 * l2 + 11 * length * w + 4 * w2)
    private val s2 = sqrt(l2 + 2 * w * length + 4 * w2)

    /** How much narrower than the plain egg it is drawn in towards the point. */
    private val pinch = s55 * (SQRT3 * b * length - 2 * quarter * s2) / (SQRT3 * b * length * (s55 - 2 * s2))

    /** What the plain egg's breadth is multiplied by at [s]: one at the ends and where the plain egg is broadest. */
    private fun pinched(s: Double): Double {
        val inner = length * (l2 + 8 * w * s + 4 * w2) /
            (2 * (length - 2 * w) * s * s + (l2 + 8 * length * w - 4 * w2) * s + 2 * length * w2 + l2 * w + l2 * length)
        return 1 - pinch * (1 - sqrt(inner))
    }

    /**
     * Half its breadth at [s], measured down it from its middle: minus
     * half its length is the broad end, plus half its length the point.
     */
    fun halfBreadth(s: Double): Double {
        if (s <= -length / 2 || s >= length / 2) return 0.0
        return b / 2 * sqrt((l2 - 4 * s * s) / (l2 + 8 * w * s + 4 * w2)) * pinched(s)
    }

    /**
     * The point of the edge at [t], into [out]: nought at the top, a
     * quarter turn on the right-hand side, half a turn at the point.
     *
     * Down the egg as the cosine of [t], so that where it turns, at the
     * ends, it is not divided by nothing: L² − 4s² is then L²·sin²t,
     * and the breadth comes out with its side already signed.
     */
    fun at(t: Double, out: DoubleArray) {
        val s = -length / 2 * cos(t)
        out[0] = b / 2 * length * sin(t) / sqrt(l2 + 8 * w * s + 4 * w2) * pinched(s)
        out[1] = s + drop
    }

    /** How far the edge is from the middle, along the bearing [deg]. */
    fun edge(deg: Double): Double = ring(0.0).reach(deg)

    /**
     * How far from the middle, along the bearing [deg], the curve is
     * that runs [inset] inside the edge all the way round — not the edge
     * scaled down, which would run nearer it where the pear is narrow.
     */
    fun inner(deg: Double, inset: Double): Double = ring(inset).reach(deg)

    /** The outward normal of the edge where the bearing [deg] meets it, into [out]. */
    fun normal(deg: Double, out: DoubleArray) {
        val ring = ring(0.0)
        ring.normal(ring.tFor(deg), out)
    }

    /** The edge, about ([cx], [cy]) at radius [r], into [path], as cubics with the curve's own tangents. */
    fun outline(path: Path, cx: Float, cy: Float, r: Float) {
        path.reset()
        trace(path, cx, cy, r, 0.0, 0.0, 360.0)
        path.close()
    }

    /** The curve [inset] inside the edge, from the bearing [fromDeg] clockwise to [toDeg], added to [path]. */
    fun track(path: Path, cx: Float, cy: Float, r: Float, inset: Double, fromDeg: Double, toDeg: Double) =
        trace(path, cx, cy, r, inset, fromDeg, toDeg)

    private fun trace(path: Path, cx: Float, cy: Float, r: Float, inset: Double, fromDeg: Double, toDeg: Double) {
        val sweep = toDeg - fromDeg
        if (sweep <= 0.0) return
        val ring = ring(inset)
        val t0 = ring.tFor(fromDeg)
        var span = ring.tFor(toDeg) - t0
        if (sweep >= 360.0) span = TURN else if (span <= 0.0) span += TURN
        val n = max(2, ceil(span / TURN * SEGMENTS).toInt())
        val dt = span / n
        val p = DoubleArray(2)
        val d = DoubleArray(2)
        ring.point(t0, p)
        ring.slope(t0, d)
        path.moveTo(cx + (p[0] * r).toFloat(), cy + (p[1] * r).toFloat())
        var px = p[0]
        var py = p[1]
        var dx = d[0]
        var dy = d[1]
        for (j in 1..n) {
            val t = t0 + dt * j
            ring.point(t, p)
            ring.slope(t, d)
            // Hermite to Bézier: the handles are a third of the step
            // along the tangent at either end.
            path.cubicTo(
                cx + ((px + dx * dt / 3) * r).toFloat(), cy + ((py + dy * dt / 3) * r).toFloat(),
                cx + ((p[0] - d[0] * dt / 3) * r).toFloat(), cy + ((p[1] - d[1] * dt / 3) * r).toFloat(),
                cx + (p[0] * r).toFloat(), cy + (p[1] * r).toFloat()
            )
            px = p[0]
            py = p[1]
            dx = d[0]
            dy = d[1]
        }
    }

    private val rings = HashMap<Double, Ring>()

    private fun ring(inset: Double): Ring = rings.getOrPut(inset) { Ring(inset) }

    /**
     * The edge, or a curve a fixed distance inside it, with a table of
     * where along it each bearing is.
     */
    private inner class Ring(private val inset: Double) {
        // Scratch, one for each level that needs one, so a frame
        // allocates nothing: [normal] writes [e], [point] [f], and the
        // ones that call [point] write [g].
        private val e = DoubleArray(2)
        private val f = DoubleArray(2)
        private val g = DoubleArray(2)

        /** The parameter along the curve at each bearing of the table, for Newton to start from. */
        private val start = DoubleArray(BEARINGS + 1)

        init {
            val q = DoubleArray(2)
            val ts = DoubleArray(SAMPLES + 1)
            val bs = DoubleArray(SAMPLES + 1)
            var last = 0.0
            for (i in 0..SAMPLES) {
                val t = TURN * i / SAMPLES
                point(t, q)
                var b = bearing(q)
                // Unwound, so the table runs from nought to a whole turn.
                while (b < last - 180.0) b += 360.0
                while (b > last + 180.0) b -= 360.0
                ts[i] = t
                bs[i] = b
                last = b
            }
            var i = 0
            for (k in 0..BEARINGS) {
                val deg = 360.0 * k / BEARINGS
                while (i < SAMPLES - 1 && bs[i + 1] < deg) i++
                val u = ((deg - bs[i]) / (bs[i + 1] - bs[i])).coerceIn(0.0, 1.0)
                start[k] = ts[i] + (ts[i + 1] - ts[i]) * u
            }
        }

        fun point(t: Double, out: DoubleArray) {
            at(t, out)
            if (inset == 0.0) return
            normal(t, f)
            out[0] -= f[0] * inset
            out[1] -= f[1] * inset
        }

        /** The edge's outward normal at [t]: the tangent turned a quarter turn back, clockwise as the curve runs. */
        fun normal(t: Double, out: DoubleArray) {
            at(t + H, e)
            val x1 = e[0]
            val y1 = e[1]
            at(t - H, e)
            val tx = x1 - e[0]
            val ty = y1 - e[1]
            val m = hypot(tx, ty)
            out[0] = ty / m
            out[1] = -tx / m
        }

        /** The curve's derivative at [t]. */
        fun slope(t: Double, out: DoubleArray) {
            point(t + H2, g)
            val x1 = g[0]
            val y1 = g[1]
            point(t - H2, g)
            out[0] = (x1 - g[0]) / (2 * H2)
            out[1] = (y1 - g[1]) / (2 * H2)
        }

        /** Where along the curve the bearing [deg] meets it: from the table, then Newton. */
        fun tFor(deg: Double): Double {
            val d = ((deg % 360.0) + 360.0) % 360.0
            val k = d / 360.0 * BEARINGS
            val i = k.toInt().coerceAtMost(BEARINGS - 1)
            var t = start[i] + (start[i + 1] - start[i]) * (k - i)
            repeat(NEWTON) {
                point(t, g)
                val miss = wrap(bearing(g) - d)
                point(t + H2, g)
                val ahead = bearing(g)
                point(t - H2, g)
                val rate = wrap(ahead - bearing(g)) / (2 * H2)
                if (rate > 0.0) t -= miss / rate
            }
            return t
        }

        fun reach(deg: Double): Double {
            point(tFor(deg), g)
            return hypot(g[0], g[1])
        }
    }

    companion object {
        /** From the broad end to the point, in radii. */
        const val LENGTH = 2.25

        /** Its greatest breadth, in radii. */
        const val BREADTH = 2.06

        /** How far above its middle it is broadest, in radii. */
        const val SHIFT = 0.10

        /** Its diameter a quarter of the way from the point, as a share of the plain egg's. */
        const val NECK = 0.93

        /** How far below the middle of the view the middle of the egg is, so the screen sits where it is broad. */
        const val DROP = 0.08

        /** What the dial's radius is multiplied by, so that the case is as broad as the round one was. */
        const val FIT = 2.0 / BREADTH

        private const val SQRT3 = 1.7320508075688772
        private const val TURN = 2 * Math.PI
        private const val SAMPLES = 2048
        private const val BEARINGS = 720
        private const val SEGMENTS = 96
        private const val NEWTON = 2
        private const val H = 1e-6
        private const val H2 = 1e-5
        private const val NUDGE = 1e-7

        /**
         * The diameter a quarter of the way from the point of the plain
         * egg — Hügelschäffer's — with this length, breadth and shift:
         * the one for which the universal formula draws nothing in.
         */
        fun plainQuarter(length: Double, breadth: Double, shift: Double): Double =
            SQRT3 * breadth * length / (2 * sqrt(length * length + 2 * shift * length + 4 * shift * shift))

        private fun bearing(q: DoubleArray): Double = Math.toDegrees(atan2(q[0], -q[1]))

        /** The universal egg's half-breadth at [s], drawn with the formula's own breadth [b] and shift [w]. */
        private fun egg(s: Double, length: Double, b: Double, w: Double, quarter: Double): Double {
            if (s <= -length / 2 || s >= length / 2) return 0.0
            val l2 = length * length
            val w2 = w * w
            val s55 = sqrt(5.5 * l2 + 11 * length * w + 4 * w2)
            val s2 = sqrt(l2 + 2 * w * length + 4 * w2)
            val pinch = s55 * (SQRT3 * b * length - 2 * quarter * s2) / (SQRT3 * b * length * (s55 - 2 * s2))
            val inner = length * (l2 + 8 * w * s + 4 * w2) /
                (2 * (length - 2 * w) * s * s + (l2 + 8 * length * w - 4 * w2) * s + 2 * length * w2 + l2 * w + l2 * length)
            return b / 2 * sqrt((l2 - 4 * s * s) / (l2 + 8 * w * s + 4 * w2)) * (1 - pinch * (1 - sqrt(inner)))
        }

        /** How broad that egg is at its broadest, and where: Newton on its slope, from [from]. */
        private fun greatest(length: Double, b: Double, w: Double, quarter: Double, from: Double): DoubleArray {
            var s = from
            for (i in 0 until 40) {
                val up = egg(s + H2, length, b, w, quarter)
                val mid = egg(s, length, b, w, quarter)
                val down = egg(s - H2, length, b, w, quarter)
                val bend = (up - 2 * mid + down) / (H2 * H2)
                if (bend >= 0.0) break
                val step = (up - down) / (2 * H2) / bend
                s -= step
                if (kotlin.math.abs(step) < 1e-13) break
            }
            return doubleArrayOf(egg(s, length, b, w, quarter), s)
        }

        /** The formula's breadth and shift that give a greatest breadth of [breadth], [shift] above the middle. */
        private fun solve(length: Double, breadth: Double, shift: Double, quarter: Double): DoubleArray {
            var b = breadth
            var w = shift
            for (i in 0 until 30) {
                val at = greatest(length, b, w, quarter, -w)
                val wide = at[0] - breadth / 2
                val where = at[1] + shift
                if (kotlin.math.abs(wide) < 1e-14 && kotlin.math.abs(where) < 1e-10) break
                // The Jacobian, by differences.
                val byB = greatest(length, b + NUDGE, w, quarter, at[1])
                val byW = greatest(length, b, w + NUDGE, quarter, at[1])
                val a11 = (byB[0] - at[0]) / NUDGE
                val a12 = (byW[0] - at[0]) / NUDGE
                val a21 = (byB[1] - at[1]) / NUDGE
                val a22 = (byW[1] - at[1]) / NUDGE
                val det = a11 * a22 - a12 * a21
                b -= (wide * a22 - where * a12) / det
                w -= (a11 * where - a21 * wide) / det
            }
            return doubleArrayOf(b, w)
        }

        private fun wrap(deg: Double): Double {
            var d = deg % 360.0
            if (d > 180.0) d -= 360.0
            if (d < -180.0) d += 360.0
            return d
        }
    }
}
