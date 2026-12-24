package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How the phone is being held, as the dial's shadow is to take it.
 *
 * "Lo dejo encima de la mesa completamente quieto, y las variaciones de
 * lectura del sensor me hacen bailar la sombra… habría que implementar un
 * sistema de estabilización de la lectura, e independizar el movimiento de
 * la aguja del de la sombra para que la sombra tenga una respuesta más
 * física, como las agujas reposicionándose, mientras que la flecha pueda
 * tener una lectura rápida que indique al usuario el norte."
 *
 * The arrow keeps the reading as it comes. The shadow takes it through two
 * stages, one for each half of that:
 *
 * - steadied by a One-Euro filter (Casiez, Roussel and Vogel, 2012) carried
 *   over to rotations: each reading slerped into the last by a share that
 *   is small while the phone lies still, so the compass's trembling is
 *   smoothed away, and grows with how fast it is being turned, so it is not
 *   left behind. How fast is the angular velocity from one reading to the
 *   next, itself smoothed, and as a vector: trembling one way and back
 *   cancels there, where its size alone would add up to a turn;
 * - and carried to that by a spring as stiff as the one the hands spring
 *   back on — see [ClockView] — critically damped: the shadow has the
 *   dial's weight, and arrives without passing where the sun puts it,
 *   which no shadow does.
 *
 * Both on the rotation itself, as a unit quaternion, rather than on three
 * angles, which have a seam at north and a pole where the dial stands up.
 */
internal class Steady(
    private val spring: Double = SPRING,
    private val slowestHz: Double = SLOWEST_HZ,
    private val quickening: Double = QUICKENING
) {

    /** The last reading, the steadied one, how fast the phone is turning, and when it was heard. */
    private var raw: DoubleArray? = null
    private var steadied: DoubleArray? = null
    private val turning = DoubleArray(3)
    private var heardAt = 0L

    /** And the shadow's own: where it is, how fast it is turning, and the time it was last carried to. */
    private var shown: DoubleArray? = null
    private val spin = DoubleArray(3)
    private var shownAt = 0L

    /** A reading: the phone's rotation matrix, nine numbers as the sensor gives them, at [nanos]. */
    fun hear(matrix: FloatArray, nanos: Long) {
        val q = fromMatrix(matrix)
        val last = raw
        val steady = steadied
        if (last == null || steady == null) {
            raw = q
            steadied = q.copyOf()
            shown = q.copyOf()
            turning.fill(0.0)
            spin.fill(0.0)
            heardAt = nanos
            shownAt = nanos
            return
        }
        val te = ((nanos - heardAt) / 1e9).coerceIn(MIN_STEP, MAX_STEP)
        // How fast it is turning: from the last reading to this one, over
        // the time between them — smoothed, as a vector. Every turn between
        // two quaternions here is taken the short way round — see [turnOf]
        // — so which of its two signs a reading comes with does not matter.
        val step = turnOf(times(q, conjugate(last)))
        val d = share(SPEED_HZ, te)
        for (i in 0..2) turning[i] += d * (step[i] / te - turning[i])
        val speed = sqrt(turning[0] * turning[0] + turning[1] * turning[1] + turning[2] * turning[2])
        steadied = slerp(steady, q, share(slowestHz + quickening * speed, te))
        raw = q
        heardAt = nanos
    }

    /** Forgets the phone: with nothing heard, there is nothing to show. */
    fun forget() {
        raw = null
        steadied = null
        shown = null
    }

    /**
     * The shadow's turn at [nanos], as a rotation matrix: the spring
     * carried on to then, in steps short enough to be stable.
     */
    fun at(nanos: Long): FloatArray? {
        val target = steadied ?: return null
        var now = shown ?: return null
        var left = ((nanos - shownAt) / 1e9).coerceIn(0.0, MAX_STEP)
        val k = spring
        val c = 2.0 * sqrt(k)
        while (left > 0.0) {
            val h = minOf(left, SPRING_STEP)
            val off = turnOf(times(target, conjugate(now)))
            for (i in 0..2) spin[i] += (k * off[i] - c * spin[i]) * h
            now = normalised(times(rotation(spin[0] * h, spin[1] * h, spin[2] * h), now))
            left -= h
        }
        shown = now
        shownAt = maxOf(shownAt, nanos)
        return toMatrix(now)
    }

    /** Whether the shadow has come to rest where the steadied reading is. */
    fun settled(): Boolean {
        val target = steadied ?: return true
        val now = shown ?: return true
        val off = turnOf(times(target, conjugate(now)))
        val apart = sqrt(off[0] * off[0] + off[1] * off[1] + off[2] * off[2])
        val moving = sqrt(spin[0] * spin[0] + spin[1] * spin[1] + spin[2] * spin[2])
        return apart < REST_RADIANS && moving < REST_SPIN
    }

    companion object {
        /** The steadying's cut-off with the phone still, and how much it rises for each radian a second it turns. */
        private const val SLOWEST_HZ = 0.08
        private const val QUICKENING = 0.8

        /** The cut-off the speed itself is smoothed by. */
        private const val SPEED_HZ = 1.0

        /** The hands' spring: see [ClockView], where they spring back on this stiffness. */
        private const val SPRING = 38.0

        /**
         * A window onto the sky, for [Sighting]: it goes with the hand. The
         * shadow is steadied till it does not tremble on a table, and takes
         * two seconds to be where a phone that has just been stopped is;
         * a star that crept on for two seconds after the hand had stopped
         * would never be got into a hole.
         */
        fun window() = Steady(spring = 400.0, slowestHz = 1.0, quickening = 4.0)

        /** The spring's step, and the longest gap between readings taken at its word. */
        private const val SPRING_STEP = 0.004
        private const val MIN_STEP = 0.001
        private const val MAX_STEP = 0.5

        /**
         * At rest: nearer than this, under a tenth of a degree, and turning
         * slower than this a second, a hundredth of a degree a frame —
         * the last of a steadied reading's slow creep, which the next
         * reading draws anyway.
         */
        private const val REST_RADIANS = 1e-3
        private const val REST_SPIN = 1e-2

        /** How much of a reading a first-order smoothing with cut-off [hz] takes after [te] seconds. */
        private fun share(hz: Double, te: Double): Double = 1.0 / (1.0 + 1.0 / (2.0 * PI * hz * te))

        /** A rotation matrix's quaternion (w, x, y, z), by Shepperd's method. */
        fun fromMatrix(m: FloatArray): DoubleArray {
            fun r(i: Int, j: Int) = m[3 * i + j].toDouble()
            val trace = r(0, 0) + r(1, 1) + r(2, 2)
            val q = when {
                trace > 0.0 -> {
                    val s = sqrt(trace + 1.0) * 2.0
                    doubleArrayOf(s / 4.0, (r(2, 1) - r(1, 2)) / s, (r(0, 2) - r(2, 0)) / s, (r(1, 0) - r(0, 1)) / s)
                }
                r(0, 0) > r(1, 1) && r(0, 0) > r(2, 2) -> {
                    val s = sqrt(1.0 + r(0, 0) - r(1, 1) - r(2, 2)) * 2.0
                    doubleArrayOf((r(2, 1) - r(1, 2)) / s, s / 4.0, (r(0, 1) + r(1, 0)) / s, (r(0, 2) + r(2, 0)) / s)
                }
                r(1, 1) > r(2, 2) -> {
                    val s = sqrt(1.0 + r(1, 1) - r(0, 0) - r(2, 2)) * 2.0
                    doubleArrayOf((r(0, 2) - r(2, 0)) / s, (r(0, 1) + r(1, 0)) / s, s / 4.0, (r(1, 2) + r(2, 1)) / s)
                }
                else -> {
                    val s = sqrt(1.0 + r(2, 2) - r(0, 0) - r(1, 1)) * 2.0
                    doubleArrayOf((r(1, 0) - r(0, 1)) / s, (r(0, 2) + r(2, 0)) / s, (r(1, 2) + r(2, 1)) / s, s / 4.0)
                }
            }
            return normalised(q)
        }

        /** And back. */
        fun toMatrix(q: DoubleArray): FloatArray {
            val (w, x, y, z) = q
            return floatArrayOf(
                (1 - 2 * (y * y + z * z)).toFloat(), (2 * (x * y - z * w)).toFloat(), (2 * (x * z + y * w)).toFloat(),
                (2 * (x * y + z * w)).toFloat(), (1 - 2 * (x * x + z * z)).toFloat(), (2 * (y * z - x * w)).toFloat(),
                (2 * (x * z - y * w)).toFloat(), (2 * (y * z + x * w)).toFloat(), (1 - 2 * (x * x + y * y)).toFloat()
            )
        }

        /** One turn after another: [b], and then [a]. */
        fun times(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
            a[0] * b[0] - a[1] * b[1] - a[2] * b[2] - a[3] * b[3],
            a[0] * b[1] + a[1] * b[0] + a[2] * b[3] - a[3] * b[2],
            a[0] * b[2] - a[1] * b[3] + a[2] * b[0] + a[3] * b[1],
            a[0] * b[3] + a[1] * b[2] - a[2] * b[1] + a[3] * b[0]
        )

        private fun conjugate(q: DoubleArray) = doubleArrayOf(q[0], -q[1], -q[2], -q[3])

        private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]

        private fun normalised(q: DoubleArray): DoubleArray {
            val n = sqrt(dot(q, q))
            return DoubleArray(4) { q[it] / n }
        }

        /** The turn a unit quaternion makes, as a rotation vector: its axis, as long as its angle, the short way round. */
        private fun turnOf(q: DoubleArray): DoubleArray {
            val sign = if (q[0] < 0.0) -1.0 else 1.0
            val v = sqrt(q[1] * q[1] + q[2] * q[2] + q[3] * q[3])
            if (v < 1e-12) return doubleArrayOf(2.0 * sign * q[1], 2.0 * sign * q[2], 2.0 * sign * q[3])
            val angle = 2.0 * atan2(v, sign * q[0])
            return doubleArrayOf(sign * q[1] / v * angle, sign * q[2] / v * angle, sign * q[3] / v * angle)
        }

        /** The quaternion of a turn by the rotation vector (x, y, z). */
        private fun rotation(x: Double, y: Double, z: Double): DoubleArray {
            val angle = sqrt(x * x + y * y + z * z)
            if (angle < 1e-12) return normalised(doubleArrayOf(1.0, x / 2.0, y / 2.0, z / 2.0))
            val s = sin(angle / 2.0) / angle
            return doubleArrayOf(cos(angle / 2.0), x * s, y * s, z * s)
        }

        /** The turn that takes the unit direction [a] to [b] by the short way. */
        fun between(a: DoubleArray, b: DoubleArray): DoubleArray {
            val x = a[1] * b[2] - a[2] * b[1]
            val y = a[2] * b[0] - a[0] * b[2]
            val z = a[0] * b[1] - a[1] * b[0]
            val s = sqrt(x * x + y * y + z * z)
            if (s < 1e-12) return doubleArrayOf(1.0, 0.0, 0.0, 0.0)
            val angle = atan2(s, a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / s
            return rotation(x * angle, y * angle, z * angle)
        }

        /** Part of the way from [a] to [b]: [t] of the turn between them, along it. */
        fun slerp(a: DoubleArray, b: DoubleArray, t: Double): DoubleArray {
            val (x, y, z) = turnOf(times(b, conjugate(a)))
            return normalised(times(rotation(x * t, y * t, z * t), a))
        }
    }
}
