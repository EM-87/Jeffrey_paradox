package com.em87.weirdclock

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The dial gone soft, as the watches are in Dalí's "La persistencia de la
 * memoria", 1931.
 *
 * "El reloj analógico se derrite como los de Dalí. En su aniversario, todo
 * el día. Y también cuando la temperatura pase de 30 °C, más derretido
 * cuanto más calor. Que se siga pudiendo leer la hora, y con un
 * interruptor." The anniversary is the day he died, the twenty-third of
 * January 1989; the temperature, the street's, which the weather's card
 * shows.
 *
 * The picture it is after is the watch on the left, that lies half on the
 * ledge and has run over its edge: what is on the ledge is seen aslant,
 * shorter and narrower the further back, and what is past the edge hangs,
 * drawn out by its own weight, in a long lobe and a short one. The edge is
 * on a slant, so that the watch is sliding off it sideways.
 *
 * It is one map of the plane, [at], from where a thing is on the firm dial
 * to where it is on the soft one, and everything on the dial goes through
 * it — the numerals, the marks, the hands, the light in the glass — so a
 * hand bends with the dial and is on the number it was on. That is what
 * keeps the hour to be read. It never folds over itself and so it has a
 * way back, [back], which is what a finger on the soft dial goes through
 * to be a finger on the firm one.
 *
 * In dial radii from the middle, x to the right and y down: the way things
 * run, which is the way the phone is held.
 */
object SoftWatch {

    /** The day he died: every hour of it, hot or cold. */
    const val MONTH = Calendar.JANUARY
    const val DAY = 23

    /** How hot the street has to be for it to go soft, in °C, and how hot for it to be as soft as it gets. */
    const val SOFTENS_AT = 30.0
    const val SOFTEST_AT = 45.0

    /** How soft it is as soon as it is at all: enough to be seen. */
    const val AT_FIRST = 0.18

    /** How far the street has to cool again for it to set, in °C: a thermometer on the line is not to have it setting and running all afternoon. */
    const val SETS_BELOW = 0.7

    /** How soft it is on the day, with no heat to say. */
    const val ON_THE_DAY = 1.0

    /** Whether [ms] is on the day, by the phone's own calendar. */
    fun isTheDay(ms: Long): Boolean = Calendar.getInstance().run {
        timeInMillis = ms
        get(Calendar.MONTH) == MONTH && get(Calendar.DAY_OF_MONTH) == DAY
    }

    /**
     * How soft the dial is at [ms], nought to one, with [outsideC] degrees
     * in the street — null where nobody has said — and the dial [soft]
     * already or not.
     */
    fun softness(ms: Long, outsideC: Double?, soft: Boolean): Float {
        if (isTheDay(ms)) return ON_THE_DAY.toFloat()
        val c = outsideC ?: return 0f
        if (c <= SOFTENS_AT - (if (soft) SETS_BELOW else 0.0)) return 0f
        val share = ((c - SOFTENS_AT) / (SOFTEST_AT - SOFTENS_AT)).coerceIn(0.0, 1.0)
        return (AT_FIRST + (1.0 - AT_FIRST) * share).toFloat()
    }

    // ---------------------------------------------------------- the shape

    /** Where the ledge's edge crosses the middle of the dial, and how much it falls to the right. */
    private const val EDGE = -0.06
    private const val SLANT = 0.20

    /** How sharply it bends over the edge: over this many radii either way. */
    private const val BEND = 0.10

    /** What the ledge takes off the height of what lies on it, and off its width for every radius further back. */
    private const val ASLANT = 0.40
    private const val FURTHER = 0.16

    /** How much what hangs is drawn out, evenly, and the lobes' share of it besides. */
    private const val DRAWN = 0.42
    private const val LOBES = 0.42
    private const val LOBES_FROM = 2.2

    /** Each lobe: how long, where across, and how wide. */
    private val LOBE = arrayOf(doubleArrayOf(0.95, 0.28, 0.42), doubleArrayOf(0.45, -0.52, 0.30))

    /** How much what hangs narrows as it goes down, and how far it sways. */
    private const val NARROWS = 0.10
    private const val SWAYS = 0.07
    private const val SWAY_TURNS = 2.4

    /** A ramp, nought before nought and t after it, rounded over [BEND]. */
    private fun ramp(t: Double): Double {
        val k = t / BEND
        return if (k > 40.0) t else BEND * ln(1.0 + exp(k.coerceAtLeast(-40.0)))
    }

    /**
     * How much lower the top of the dial comes to lie, as soft as can be:
     * all of it is carried back up by as much, so that it runs down from
     * where the dial was and not from under it.
     */
    private val TOP: Double = heightOf(0.0, -1.0, 1.0) + 1.0

    private fun heightOf(x: Double, y: Double, soft: Double): Double {
        val edge = EDGE + SLANT * x
        val hangs = ramp(y - edge)
        val lies = y - edge - hangs
        var lobes = 0.0
        for (l in LOBE) lobes += l[0] * exp(-((x - l[1]) / l[2]).pow(2))
        return edge + lies * (1.0 - ASLANT * soft) + hangs * (1.0 + DRAWN * soft) + LOBES * soft * hangs.pow(LOBES_FROM) * lobes
    }

    /** Where the point ([x], [y]) of the firm dial is on one this [soft], nought to one: into [out], across and down. */
    fun at(x: Double, y: Double, soft: Double, out: DoubleArray) {
        val t = y - (EDGE + SLANT * x)
        val hangs = ramp(t)
        val lies = t - hangs
        out[0] = x * (1.0 + FURTHER * soft * lies - NARROWS * soft * hangs * hangs) + SWAYS * soft * sin(SWAY_TURNS * hangs)
        out[1] = heightOf(x, y, soft) - TOP * soft
    }

    /**
     * And back: the point of the firm dial that is at ([x], [y]) on the
     * soft one, by Newton's method from there, into [out]. False if it did
     * not come out, which is for points a long way off the dial.
     */
    fun back(x: Double, y: Double, soft: Double, out: DoubleArray): Boolean {
        val here = DoubleArray(2)
        val right = DoubleArray(2)
        val below = DoubleArray(2)
        var u = x
        var v = y
        for (i in 0 until STEPS) {
            at(u, v, soft, here)
            val ex = x - here[0]
            val ey = y - here[1]
            if (abs(ex) + abs(ey) < CLOSE) {
                out[0] = u
                out[1] = v
                return true
            }
            at(u + PROBE, v, soft, right)
            at(u, v + PROBE, soft, below)
            val a = (right[0] - here[0]) / PROBE
            val b = (below[0] - here[0]) / PROBE
            val c = (right[1] - here[1]) / PROBE
            val d = (below[1] - here[1]) / PROBE
            val det = a * d - b * c
            if (abs(det) < 1e-9) break
            val du = (ex * d - ey * b) / det
            val dv = (ey * a - ex * c) / det
            // No further than a third of a dial at a time: a step taken
            // whole from far off can overshoot what it is after.
            val whole = min(1.0, STRIDE / hypot(du, dv).coerceAtLeast(1e-12))
            u += du * whole
            v += dv * whole
        }
        out[0] = u
        out[1] = v
        return false
    }

    private const val STEPS = 40
    private const val CLOSE = 1e-7
    private const val PROBE = 1e-5
    private const val STRIDE = 0.33

    /**
     * How much of its light the soft dial has at the firm one's ([x],
     * [y]): all of it along the bend, where the ledge's edge holds it up to
     * the light, less where it lies flat, and less again as it hangs.
     */
    fun light(x: Double, y: Double, soft: Double): Double {
        val t = y - (EDGE + SLANT * x)
        val bend = exp(-((t - LIT_AT) / LIT_WIDE).pow(2))
        val hangs = 1.0 / (1.0 + exp(-((t - SHADE_AT) / SHADE_SOFT).coerceIn(-40.0, 40.0)))
        return 1.0 - soft * (FLAT_LOSES * (1.0 - bend) + HANGING_LOSES * hangs)
    }

    private const val LIT_AT = 0.02
    private const val LIT_WIDE = 0.13
    private const val FLAT_LOSES = 0.10
    private const val SHADE_AT = 0.35
    private const val SHADE_SOFT = 0.18
    private const val HANGING_LOSES = 0.16

    // ------------------------------------------------- where it is running

    /**
     * Which way down is on the screen, and how far the dial has gone: what
     * runs does not turn at once, nor go soft at once.
     */
    class Flow {

        /** How soft it is now, nought to one. */
        var soft = 0.0
            private set

        /** Down, across the screen and down it, a unit long. */
        var downX = 0.0
            private set
        var downY = 1.0
            private set

        /** Firm again, at once, hanging straight down the screen. */
        fun set() {
            soft = 0.0
            downX = 0.0
            downY = 1.0
        }

        /** Whether the phone, held at ([gx], [gy]) of its weight, has been turned far enough from the way the dial runs for it to run another. */
        fun stirs(gx: Double, gy: Double): Boolean {
            val g = hypot(gx, gy)
            return g > LEANS && hypot(gx / g - downX, gy / g - downY) > STIRS
        }

        /**
         * Carried on by [seconds], to be [wanted] soft and to run the way
         * the phone is held: ([gx], [gy]) of its weight across the screen
         * and down it, in g. Lying flat, or nearly, there is no way down on
         * the screen, and it runs the way it was running. True while it is
         * still on its way.
         */
        fun carry(seconds: Double, wanted: Double, gx: Double, gy: Double): Boolean {
            val dt = seconds.coerceIn(0.0, MOST_STEP_S)
            val gap = wanted - soft
            if (abs(gap) < THERE) {
                soft = wanted
            } else {
                soft += gap * (1.0 - exp(-dt / (if (gap > 0.0) MELTS_S else SETS_S)))
            }
            var turning = false
            val g = hypot(gx, gy)
            if (g > LEANS && (soft > 0.0 || wanted > 0.0)) {
                val tx = gx / g
                val ty = gy / g
                val off = hypot(tx - downX, ty - downY)
                if (off > (if (turned) STILL else STIRS)) {
                    turned = true
                    turning = true
                    val k = 1.0 - exp(-dt / RUNS_S)
                    // Straight up from the way it was running there is no
                    // short way round: it goes by the right.
                    val nx = downX + (tx - downX) * k + (if (off > 1.999) 1e-3 else 0.0)
                    val ny = downY + (ty - downY) * k
                    val n = hypot(nx, ny).coerceAtLeast(1e-9)
                    downX = nx / n
                    downY = ny / n
                } else {
                    turned = false
                }
            }
            return soft != wanted || turning
        }

        private var turned = false
    }

    /** How long going soft and setting take to be two thirds done, in seconds, and turning to another way down. */
    const val MELTS_S = 2.6
    const val SETS_S = 0.35
    const val RUNS_S = 0.9

    /** How near is there. */
    private const val THERE = 0.002

    /** How far the way down has to turn for it to be worth running after, as a share of its length: three degrees; and how near is near enough once it does. */
    private const val STIRS = 0.052
    private const val STILL = 0.006

    /** How much of its weight has to be along the screen for there to be a way down on it, in g. */
    private const val LEANS = 0.25

    /** The longest a step is taken for, in seconds: after a while unseen it goes on from where it was. */
    private const val MOST_STEP_S = 0.1
}
