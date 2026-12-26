package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One free particle on a ring, by Schrödinger's equation and nothing else.
 *
 * Its wave is a sum of whole turns, `c_n e^(in·angle)`, and each of them goes
 * round at a pace that goes as n², which is its energy. After [periodMs]
 * every n² has made a whole number of turns, and the wave is what it was: the
 * particle, let go of whole at one place, is whole again there. A magnetic
 * flux through the ring adds a term in n, and that carries the wave on by
 * [step] of the ring in each period — which is what makes a hand of it.
 *
 * In between it is in several places at once. Nothing here knows how many, or
 * anything about primes: [places] looks for the tops of the wave.
 *
 * Angles are in turns, clockwise from the twelve.
 */
class QuantumRing(val periodMs: Double, val step: Double) {

    /** The wave round the ring, at the instant it was last asked for. */
    val re = DoubleArray(SIZE)
    val im = DoubleArray(SIZE)

    /** Whole at [where] at the instant [at], and that is so from [from] on. */
    private class Put(val from: Long, val at: Long, val where: Double)

    private val past = ArrayList<Put>()

    /** From [from] on, whole at [where] at the instant [at], and one [step] further at every period from it. */
    fun put(from: Long, at: Long, where: Double) {
        past.add(Put(from, at, where))
        if (past.size > KEPT) past.removeAt(1)
    }

    private fun since(ms: Double): Put {
        var i = past.size - 1
        while (i > 0 && past[i].from > ms) i--
        return past[i]
    }

    /** When it was last whole somewhere because it was put there: the beat of its lights is counted from it. */
    fun putAt(ms: Long): Long = since(ms.toDouble()).at

    /** Works out the wave at the instant [ms], all round. */
    fun wave(ms: Double) {
        val put = since(ms)
        val x = (ms - put.at) / periodMs
        val lin = put.where + step * x
        re.fill(0.0)
        im.fill(0.0)
        for (n in 0..TURNS) {
            // Whole turns are left out before they are turned into an angle: an hour on, n² of them are ten million.
            val q = turn(n * n * x)
            val l = turn(n * lin)
            val a = REVERSED[n]
            re[a] = STRENGTH[n] * cos(q + l)
            im[a] = -STRENGTH[n] * sin(q + l)
            if (n > 0) {
                val b = REVERSED[SIZE - n]
                re[b] = STRENGTH[n] * cos(q - l)
                im[b] = -STRENGTH[n] * sin(q - l)
            }
        }
        transform()
    }

    private fun turn(turns: Double): Double = (turns - floor(turns)) * TURN

    /** The sum of the turns at every place at once: a fast Fourier transform, in place, of what was written in reversed order. */
    private fun transform() {
        var len = 2
        while (len <= SIZE) {
            val half = len / 2
            val stride = SIZE / len
            var i = 0
            while (i < SIZE) {
                var k = 0
                for (j in 0 until half) {
                    val a = i + j
                    val b = a + half
                    val r = re[b] * COS[k] - im[b] * SIN[k]
                    val m = re[b] * SIN[k] + im[b] * COS[k]
                    re[b] = re[a] - r
                    im[b] = im[a] - m
                    re[a] += r
                    im[a] += m
                    k += stride
                }
                i += len
            }
            len *= 2
        }
    }

    /** How likely it is to be at each place, meant over [looks] instants of the [lastsMs] from [ms] on. */
    fun odds(ms: Double, lastsMs: Double, looks: Int, out: FloatArray) {
        out.fill(0f)
        for (k in 0 until looks) {
            wave(ms + lastsMs * (k + 0.5) / looks)
            for (i in 0 until SIZE) out[i] += ((re[i] * re[i] + im[i] * im[i]) / looks).toFloat()
        }
    }

    /** A place where it is, and the wave's phase there, in radians. */
    class Place(val at: Double, val phase: Double)

    /** The places where it is at the instant [ms]: the tops of the wave. */
    fun places(ms: Double): List<Place> {
        wave(ms)
        val odds = DoubleArray(SIZE) { re[it] * re[it] + im[it] * im[it] }
        val least = odds.max() * LEAST_TOP
        return (0 until SIZE).mapNotNull { i ->
            val a = odds[(i + SIZE - 1) % SIZE]
            val b = odds[i]
            val c = odds[(i + 1) % SIZE]
            if (b > a && b >= c && b > least) Place((i + 0.5 * (a - c) / (a - 2 * b + c)) / SIZE, atan2(im[i], re[i])) else null
        }
    }

    /**
     * Somebody looks, at the instant [ms]: it is in one place, drawn by [lot]
     * — nought to one — with the odds the wave gives, and it goes on from
     * there. What it was before is what it was.
     */
    fun look(ms: Long, lot: Double): Double {
        wave(ms.toDouble())
        var left = 0.0
        for (i in 0 until SIZE) left += re[i] * re[i] + im[i] * im[i]
        left *= lot
        var at = SIZE - 1
        for (i in 0 until SIZE) {
            left -= re[i] * re[i] + im[i] * im[i]
            if (left < 0) { at = i; break }
        }
        put(ms, ms, at.toDouble() / SIZE)
        return at.toDouble() / SIZE
    }

    companion object {
        /** Places the ring is counted in, and whole turns either way the wave is made of. */
        const val SIZE = 1024
        const val TURNS = 110

        /** How wide it is when it is whole: a hundred and ninety-odd of them would go round. */
        private const val WIDE = 1.7 * PI / 180

        private const val TURN = 2 * PI
        private const val KEPT = 40
        private const val LEAST_TOP = 0.35

        /** How much there is of each turn, so that it is somewhere for certain. */
        internal val STRENGTH = DoubleArray(TURNS + 1) { exp(-(it * WIDE).pow(2)) }.also { c ->
            val all = sqrt(c.withIndex().sumOf { (n, v) -> (if (n > 0) 2 else 1) * v * v })
            for (n in c.indices) c[n] /= all
        }

        private val REVERSED = IntArray(SIZE) { Integer.reverse(it) ushr (Integer.numberOfLeadingZeros(SIZE) + 1) }
        private val COS = DoubleArray(SIZE / 2) { cos(TURN * it / SIZE) }
        private val SIN = DoubleArray(SIZE / 2) { sin(TURN * it / SIZE) }

        private const val HBAR = 1.054571817e-34
        const val ELECTRON_KG = 9.1093837015e-31
        const val MUON_KG = 1.883531627e-28

        /** How big across, in millimetres, the ring is on which a particle of [kg] comes back whole after [periodMs]. */
        fun acrossMm(kg: Double, periodMs: Double): Double = 2 * sqrt(periodMs / 1000 * HBAR / (4 * PI * kg)) * 1000
    }
}
