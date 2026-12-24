package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tanh

/**
 * The clock of the Puerta del Sol, in Madrid, on the last night of the
 * year: what it strikes, when, and what its bells are made of.
 *
 * Measured, and not supposed. The pitches were worked out first from what
 * the three bells measure across — sixty, seventy and a hundred
 * centimetres, cast in Whitechapel in the eighteen sixties — and from
 * seven hundred of the same foundry's in England, and the one of the hours
 * came out a G. It is an E flat. So everything here is off the sound of
 * three broadcasts of it: the turn of 2017, that of 2020, with nobody in
 * the square, and that of 2025. The lines of each bell are the same in the
 * three to the hertz; how loud each is and how fast it dies is mostly the
 * year of the empty square's; and the times are the mean of the three,
 * that are a tenth of a second or two apart, but for the first quarters,
 * that are half of one.
 *
 * In thousandths of a second from the first stroke of the twelve, which is
 * the new year: "el último instante del año o el primero del nuevo", says
 * the man who winds it. And as he says, there are three seconds from one
 * stroke to the next, to eat a grape in. By the broadcasts, a little more.
 */
object PuertaDelSol {

    /**
     * The ball on its mast coming down, by the bell its weight works as it
     * comes: rung all the way, by two hammers by turns, one harder than
     * the other.
     */
    const val BALL_FROM_MS = -26_800L
    const val BALL_TO_MS = -17_800L
    private const val HAMMER_EVERY_MS = 117.5

    /**
     * The four quarters, each of them the high bell and then the low one:
     * what half of Spain has eaten its grapes to, one year or another.
     */
    val HIGH_MS = longArrayOf(-15_590, -11_840, -8_320, -4_890)
    val LOW_MS = longArrayOf(-14_530, -10_900, -7_420, -3_960)

    /** The twelve, one every so much: 3.04 s in one year, 3.15 and 3.18 in the others. */
    const val STROKES = 12
    const val STROKE_EVERY_MS = 3_120L
    const val LAST_STROKE_MS = (STROKES - 1) * STROKE_EVERY_MS

    /** From when there is anything to hear, and until when. */
    const val STARTS_MS = BALL_FROM_MS - 100L
    const val ENDS_MS = LAST_STROKE_MS + 7_000L

    /** When the stroke [k] falls, counted from one. */
    fun strokeMs(k: Int): Long = (k - 1) * STROKE_EVERY_MS

    /**
     * What each bell is made of: its lines, three numbers to a line — the
     * pitch in hertz, how loud it starts against the loudest, and how many
     * times over it dies in a second, as the exponent of it.
     *
     * The note a bell is said to have is not one of its lines: it is half
     * of the nominal, the one the ear goes by. So the hours are the E flat
     * under the tuning fork's A, on 622; the high quarter the one an
     * octave above, a little sharp, on 1272; and the low quarter the B
     * flat between them, on 930. The bell of the ball is not shaped like a
     * bell but like half an orange, and has no note to speak of.
     */
    enum class Bell(internal val lines: DoubleArray, internal val seconds: Double, internal val clack: Double) {
        BALL(
            doubleArrayOf(
                786.0, 0.79, 3.5, 1110.0, 0.50, 3.7, 1474.0, 0.71, 4.0, 1553.0, 0.50, 4.0,
                1603.0, 0.28, 4.1, 1660.0, 0.35, 4.1, 1723.0, 0.50, 4.1, 1845.0, 0.50, 4.2,
                1874.0, 1.00, 4.2, 1949.0, 0.71, 4.3, 2109.0, 0.45, 4.4, 2298.0, 0.40, 4.5,
                2537.0, 0.28, 4.7, 2752.0, 0.45, 4.8, 2814.0, 0.32, 4.9, 3012.0, 0.22, 5.0,
                3192.0, 0.25, 5.1, 3248.0, 0.35, 5.2, 3424.0, 0.18, 5.3, 3695.0, 0.28, 5.5,
                4000.0, 0.16, 5.7, 4117.0, 0.20, 5.7, 4340.0, 0.18, 5.9, 4455.0, 0.22, 6.0,
                4832.0, 0.11, 6.2, 5240.0, 0.13, 6.5, 5910.0, 0.11, 6.9, 6511.0, 0.11, 7.3
            ),
            seconds = 1.6, clack = 0.25
        ),
        HIGH(
            doubleArrayOf(
                360.0, 0.15, 0.3, 581.0, 0.15, 0.5, 773.0, 0.44, 0.9, 1272.0, 1.00, 1.4,
                1867.0, 0.37, 1.3, 2531.0, 0.58, 1.7, 3248.0, 0.47, 1.7, 4001.0, 0.37, 2.2,
                4775.0, 0.20, 2.3, 5560.0, 0.10, 2.3, 6356.0, 0.04, 1.8
            ),
            seconds = 5.0, clack = 0.5
        ),
        LOW(
            doubleArrayOf(
                262.0, 0.07, 0.3, 460.0, 0.10, 0.5, 565.0, 0.29, 0.4, 930.0, 0.28, 1.0,
                1212.0, 0.21, 1.05, 1236.0, 0.11, 0.8, 1373.0, 1.00, 1.0, 1879.0, 0.39, 0.9,
                2436.0, 0.34, 1.6, 3033.0, 0.44, 1.4, 3656.0, 0.15, 2.0, 4300.0, 0.15, 1.9,
                4957.0, 0.10, 2.2, 5618.0, 0.05, 2.2
            ),
            seconds = 5.0, clack = 0.5
        ),
        HOURS(
            doubleArrayOf(
                176.0, 0.06, 0.25, 311.0, 0.17, 0.30, 381.0, 0.17, 0.35, 547.0, 0.13, 1.7,
                570.0, 0.11, 1.1, 622.0, 0.71, 0.86, 836.0, 0.25, 1.75, 919.0, 1.00, 0.70,
                1056.0, 0.25, 1.1, 1260.0, 0.50, 0.86, 1363.0, 0.10, 1.7, 1636.0, 0.31, 1.05,
                1818.0, 0.11, 1.4, 1870.0, 0.10, 1.3, 2043.0, 0.20, 0.95, 2223.0, 0.08, 1.2,
                2364.0, 0.14, 1.5, 2472.0, 0.36, 1.15, 2736.0, 0.07, 1.6, 2918.0, 0.35, 1.5,
                3375.0, 0.17, 1.35, 3674.0, 0.16, 1.1, 3840.0, 0.11, 1.2, 4230.0, 0.08, 1.5,
                4792.0, 0.06, 1.3, 5489.0, 0.03, 1.7, 5740.0, 0.04, 1.9, 6073.0, 0.04, 1.9,
                6217.0, 0.06, 2.5, 6693.0, 0.04, 1.8, 7101.0, 0.03, 2.0, 7560.0, 0.03, 2.4
            ),
            seconds = 7.0, clack = 0.5
        )
    }

    /**
     * The hammer on the bronze, over in a twentieth of a second: between
     * six and nine thousand hertz the first instant of a stroke is eleven
     * decibels over what goes on after it. How hard, for each bell, is its
     * [Bell.clack].
     */
    private val CLACK = doubleArrayOf(
        2310.0, 0.9, 2790.0, 0.9, 3350.0, 0.8, 3930.0, 0.8, 4560.0, 0.7, 5170.0, 0.7,
        5830.0, 0.6, 6470.0, 0.6, 7090.0, 0.5, 7760.0, 0.45, 8390.0, 0.4
    )
    private const val CLACK_DIES = 34.0

    /** One stroke on one of them, and how hard. */
    class Strike(val atMs: Double, val bell: Bell, val level: Double)

    /** The hammers of the ball, hard and soft, against a stroke of any of the others. */
    private const val HARD = 0.17 / 0.62
    private const val SOFT = 0.62 * HARD

    /** Everything that is struck, in its order. */
    val STRIKES: List<Strike> = buildList {
        var t = BALL_FROM_MS.toDouble()
        while (t < BALL_TO_MS) {
            add(Strike(t, Bell.BALL, HARD))
            add(Strike(t + HAMMER_EVERY_MS, Bell.BALL, SOFT))
            t += 2 * HAMMER_EVERY_MS
        }
        for (i in HIGH_MS.indices) {
            add(Strike(HIGH_MS[i].toDouble(), Bell.HIGH, 1.0))
            add(Strike(LOW_MS[i].toDouble(), Bell.LOW, 1.0))
        }
        for (k in 1..STROKES) add(Strike(strokeMs(k).toDouble(), Bell.HOURS, 1.0))
    }

    /**
     * How hard all of it is driven into the sixteen bits there are, by a
     * curve that rounds off the first instant of a stroke and leaves the
     * rest of it as it is. Six decibels over what the hours are struck
     * with any other day, out of a phone: there will be people in the room.
     */
    private const val DRIVE = 0.186

    /**
     * The bells hung, and rung: each struck once and kept, and [fill] with
     * as many strokes of them as there are in any stretch of the night —
     * from the middle of it, too, for whoever opens the clock late. Kept
     * so, and not as the seventy seconds they last, they are three and a
     * half megabytes instead of twelve, and there at once.
     */
    class Carillon(private val rate: Int) {
        private val rings = Array(Bell.entries.size) { ring(Bell.entries[it]) }
        private val starts = LongArray(STRIKES.size) { (STRIKES[it].atMs * rate / 1000.0).roundToLong() }
        private var mix = DoubleArray(0)

        /** Into [out], what is heard from the sample [first] on, counted from the first stroke of the twelve. */
        fun fill(out: ShortArray, first: Long) {
            if (mix.size < out.size) mix = DoubleArray(out.size)
            mix.fill(0.0, 0, out.size)
            for ((i, strike) in STRIKES.withIndex()) {
                val ring = rings[strike.bell.ordinal]
                val into = first - starts[i]
                val from = maxOf(0L, -into)
                val to = min(out.size.toLong(), ring.size - into)
                for (n in from until to) mix[n.toInt()] += strike.level * ring[(n + into).toInt()]
            }
            for (n in out.indices) out[n] = (tanh(DRIVE * mix[n]) * Short.MAX_VALUE).toInt().toShort()
        }

        private fun ring(bell: Bell): FloatArray {
            val sum = DoubleArray((bell.seconds * rate).toInt())
            for (l in bell.lines.indices step 3) add(sum, bell.lines[l], bell.lines[l + 1], bell.lines[l + 2])
            for (l in CLACK.indices step 2) add(sum, CLACK[l], CLACK[l + 1] * bell.clack, CLACK_DIES)
            // Let go of over its last quarter of a second, and not cut.
            val tail = rate / 4
            for (n in 0 until tail) sum[sum.size - 1 - n] *= n / tail.toDouble()
            return FloatArray(sum.size) { sum[it].toFloat() }
        }

        /**
         * One line, dying: each sample of it from the two before, which is
         * two products a sample instead of a sine and an exponential, and
         * the bells are cast in a tenth of a second instead of in one.
         */
        private fun add(sum: DoubleArray, hz: Double, level: Double, dies: Double) {
            val turn = 2.0 * PI * hz / rate
            val left = exp(-dies / rate)
            val a = 2.0 * left * cos(turn)
            val b = left * left
            var before = 0.0
            var last = level * left * sin(turn)
            for (n in 1 until sum.size) {
                sum[n] += last
                val next = a * last - b * before
                before = last
                last = next
            }
        }
    }
}
