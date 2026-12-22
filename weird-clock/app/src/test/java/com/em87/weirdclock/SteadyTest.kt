package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Lo dejo encima de la mesa completamente quieto, y las variaciones de
 * lectura del sensor me hacen bailar la sombra… habría que implementar un
 * sistema de estabilización de la lectura, e independizar el movimiento de
 * la aguja del de la sombra para que la sombra tenga una respuesta más
 * física." The phone's turn as the shadow takes it, measured on readings
 * made up to be what a phone gives: still, with the compass trembling;
 * turned on purpose; and turned across north.
 */
class SteadyTest {

    /** A rotation matrix for a phone with its top at [heading], tipped by [pitch] and rolled by [roll], in degrees. */
    private fun held(heading: Double, pitch: Double = 0.0, roll: Double = 0.0): FloatArray {
        fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>) =
            Array(3) { i -> DoubleArray(3) { j -> (0..2).sumOf { a[i][it] * b[it][j] } } }
        val h = Math.toRadians(-heading)
        val p = Math.toRadians(pitch)
        val r = Math.toRadians(roll)
        val turn = arrayOf(doubleArrayOf(cos(h), -sin(h), 0.0), doubleArrayOf(sin(h), cos(h), 0.0), doubleArrayOf(0.0, 0.0, 1.0))
        val tip = arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, cos(p), -sin(p)), doubleArrayOf(0.0, sin(p), cos(p)))
        val lean = arrayOf(doubleArrayOf(cos(r), 0.0, sin(r)), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(-sin(r), 0.0, cos(r)))
        val m = mul(mul(turn, tip), lean)
        return FloatArray(9) { m[it / 3][it % 3].toFloat() }
    }

    /** Which way the top of a phone held as [m] points, in degrees: as SensorManager.getOrientation reads it. */
    private fun heading(m: FloatArray): Double = Math.toDegrees(atan2(m[1].toDouble(), m[4].toDouble()))

    private val second = 1_000_000_000L
    private val reading = 66_000_000L
    private val frame = 16_000_000L

    /** Readings every [reading] from [from] to [to], each [shape] at its time; the steadied turn sampled every frame. */
    private fun run(steady: Steady, from: Long, to: Long, shape: (Long) -> FloatArray, seen: (Long, FloatArray) -> Unit) {
        var t = from
        while (t < to) {
            steady.hear(shape(t), t)
            var f = t
            while (f < t + reading) {
                seen(f, steady.at(f)!!)
                f += frame
            }
            t += reading
        }
    }

    @Test
    fun `lying still, the compass's trembling is smoothed away`() {
        val noise = java.util.Random(5)
        val steady = Steady()
        val raw = ArrayList<Double>()
        val shown = ArrayList<Double>()
        run(steady, 0L, 30 * second, { t ->
            held(30.0 + noise.nextGaussian(), 0.3 * noise.nextGaussian(), 0.3 * noise.nextGaussian()).also {
                if (t > 15 * second) raw += heading(it)
            }
        }) { t, m -> if (t > 15 * second) shown += heading(m) }
        fun spread(x: List<Double>): Double {
            val mean = x.average()
            return sqrt(x.sumOf { (it - mean) * (it - mean) } / x.size)
        }
        println("MEASURE still: the compass trembles by %.3f°, the shadow's turn by %.3f°, about %.3f°".format(spread(raw), spread(shown), shown.average()))
        assertTrue("the shadow trembles by ${spread(shown)}° of the compass's ${spread(raw)}°", spread(shown) < spread(raw) / 5.0)
        assertEquals("and where it rests", 30.0, shown.average(), 0.3)
    }

    @Test
    fun `turned on purpose, it follows with the dial's weight and does not overshoot`() {
        val steady = Steady()
        val turnFrom = 3 * second
        val turnFor = second / 2
        val shown = ArrayList<Pair<Long, Double>>()
        run(steady, 0L, 8 * second, { t ->
            val done = ((t - turnFrom).toDouble() / turnFor).coerceIn(0.0, 1.0)
            held(90.0 * done)
        }) { t, m -> shown += t to heading(m) }
        val after = shown.filter { it.first >= turnFrom }
        val most = after.maxOf { it.second }
        val ninety = after.first { it.second >= 81.0 }.first - turnFrom
        fun within(degrees: Double) = after.first { t -> after.filter { it.first >= t.first }.all { abs(it.second - 90.0) < degrees } }.first - turnFrom
        val near = within(2.0)
        val settled = within(0.5)
        val early = shown.first { it.first >= turnFrom + second / 10 }.second
        println(
            "MEASURE a quarter turn in half a second: a tenth in, the shadow had turned %.1f° (the phone 18°); nine tenths at %d ms, within two degrees for good at %d ms, within half a degree at %d ms; furthest %.2f°"
                .format(early, ninety / 1_000_000, near / 1_000_000, settled / 1_000_000, most)
        )
        assertTrue("it overshot to $most°", most <= 90.5)
        assertTrue("it jumped with the phone: $early° a tenth of a second in", early < 18.0)
        assertTrue("nine tenths of the way only after ${ninety / 1_000_000} ms", ninety < 1_200_000_000L)
        assertTrue("within two degrees only after ${near / 1_000_000} ms", near < 2_000_000_000L)
        assertTrue("within half a degree only after ${settled / 1_000_000} ms", settled < 4_000_000_000L)
        assertTrue("still moving at the end", steady.settled())
    }

    @Test
    fun `the first reading is taken as it is, and north is no seam`() {
        val steady = Steady()
        val first = held(200.0, 10.0, -5.0)
        steady.hear(first, 0L)
        val now = steady.at(0L)!!
        for (i in 0 until 9) assertEquals(first[i], now[i], 1e-6f)
        assertTrue(steady.settled())
        // Still at a degree west of north, then turned two degrees east:
        // across north the short way, and never round the long one.
        val across = Steady()
        val shown = ArrayList<Double>()
        run(across, 0L, 14 * second, { t -> held(if (t < 2 * second) -1.0 else 1.0) }) { _, m -> shown += heading(m) }
        println("MEASURE across north: from %.2f° to %.2f°, nowhere further than %.2f° from it".format(shown.first(), shown.last(), shown.maxOf { abs(it) }))
        assertTrue("round the long way: ${shown.maxOf { abs(it) }}°", shown.all { abs(it) <= 1.01 })
        assertEquals(1.0, shown.last(), 0.05)
        // And across south, where the turn's quaternion changes its sign
        // from one reading to the next however it is worked out.
        val south = Steady()
        val there = ArrayList<Double>()
        run(south, 0L, 14 * second, { t -> held(if (t < 2 * second) 179.0 else 181.0) }) { _, m -> there += (heading(m) + 360.0) % 360.0 }
        println("MEASURE across south: from %.2f° to %.2f°, between %.2f° and %.2f°".format(there.first(), there.last(), there.min(), there.max()))
        assertTrue("round the long way: ${there.min()}° to ${there.max()}°", there.all { it in 178.99..181.01 })
        assertFalse("forgotten, and still something to show", Steady().apply { hear(first, 0L); forget() }.at(0L) != null)
    }
}
