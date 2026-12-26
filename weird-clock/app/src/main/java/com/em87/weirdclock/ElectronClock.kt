package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A clock with one electron in it, and a muon for the hours: what the two of
 * them are doing, and what somebody who looks finds.
 *
 * The electron is let go of whole on the twelve at the last o'clock there
 * was, and comes back whole every minute, a mark further on each time; the
 * muon, on the number of the hour, and comes back every hour on the next. All
 * they have done since is the equation's — see [QuantumRing].
 *
 * A look finds it in one of the places it is in, and it goes on from there:
 * the clock is wrong from then on, until somebody sets it right.
 */
class ElectronClock {

    val minute = QuantumRing(MINUTE_MS, 1.0 / 60)
    val hour = QuantumRing(60 * MINUTE_MS, 1.0 / 12)

    /** Whether somebody has looked, and spoilt it. */
    var looked = false
        private set

    /** Both of them where they would be if nobody had looked, from [ms] on: whole at [oClock], which was the hour [hourOfDay]. */
    fun setRight(ms: Long, oClock: Long, hourOfDay: Int) {
        minute.put(ms, oClock, 0.0)
        hour.put(ms, oClock, hourOfDay % 12 / 12.0)
        looked = false
    }

    /** What a look found. */
    class Look(
        /** Which of the two was looked at, and where on its ring it was, in turns. */
        val hours: Boolean, val at: Double,
        /** How far that is from where it is by the time: minutes or hours, and more than nought is fast. */
        val off: Double,
        /** Whether it was whole there and has not been spoilt; and whether it was whole, but across the ring, as it is at half past the minute. */
        val whole: Boolean, val acrossTheRing: Boolean,
        /** The minute's mark it was at: the nearest, or its own if it was whole. */
        val mark: Int
    ) {
        /** How far off it is in whole ones. */
        val by: Int get() = abs(off).roundToInt()
    }

    /** Somebody looks at the one or the other at [ms], which by the time is [minuteOfHour] past [hourOfDay], and so many [seconds]. */
    fun look(ms: Long, hours: Boolean, hourOfDay: Int, minuteOfHour: Int, seconds: Double, lot: Double): Look {
        val ring = if (hours) hour else minute
        val at = ring.look(ms, lot)
        val round = if (hours) 12 else 60
        val right = if (hours) hourOfDay % 12 + minuteOfHour / 60.0 else minuteOfHour + seconds / 60
        val off = Math.floorMod(((at * round - right + round / 2.0) * MILLI).roundToInt(), (round * MILLI).toInt()) / MILLI - round / 2.0
        val whole = !hours && abs(off) <= 0.75 && (seconds > 60 - ON_THE_DOT_S || seconds < ON_THE_DOT_S)
        looked = true
        val across = !hours && abs(seconds - 30) < ON_THE_DOT_S && abs(off) >= 29
        return Look(hours, at, off, whole, across, (if (whole) right else at * 60).roundToInt() % 60)
    }

    companion object {
        const val MINUTE_MS = 60_000.0

        /** How far from the dot, in seconds, somebody's finger may be for it to be taken for the dot. It is whole for less than that, and whether it is found so is the wave's to say. */
        const val ON_THE_DOT_S = 0.06
        private const val MILLI = 1000.0

        /** In how many places it is at each second of the minute, as the wave says and not as arithmetic does. */
        val PLACES: IntArray by lazy {
            val still = QuantumRing(MINUTE_MS, 0.0).apply { put(0, 0, 0.0) }
            IntArray(60) { still.places(it * 1000.0).size }
        }

        fun prime(n: Int): Boolean = n > 1 && (2 until n).none { n % it == 0 }

        /** A hand of the wave that goes round n times [n], [second] into the minute: in sixtieths of a turn. */
        fun handAt(n: Int, second: Int): Int = n * n * second % 60

        /** After how many hands their drawing is the same again; and whether it is the same upside down. */
        fun repeats(second: Int): Pair<Int, Boolean> {
            for (every in 1..60) for (over in listOf(0, 30)) {
                if ((1..60).all { Math.floorMod(handAt(it + every, second) - handAt(it, second), 60) == over }) return every to (over > 0)
            }
            error("sixty of them is every second's")
        }
    }
}
