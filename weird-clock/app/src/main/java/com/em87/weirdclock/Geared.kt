package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.exp

/**
 * The world geared to the sky that stands beside it, on a phone on its
 * side — see [Desk].
 *
 * "En el modo horizontal orrery|globo deberían estar interconectados, al
 * menos la luna, el sol también estaría bien." Side by side they were two
 * clocks: a planet carried round to the year 3000 stood beside a world of
 * this afternoon. They are one instant now, wound from either: the sky
 * goes with the world as it is turned, and the world goes after the sky.
 *
 * But the sky goes at any pace. A planet carried round once is a year or a
 * century, an arrow held down is centuries a second, and of a world that
 * went with it as it is each frame would be another hour, another moon and
 * another season: not a thing going round fast, but a flicker. So the three
 * that go round on it — the earth under the sun once a day, the moon round
 * the rim once a month, the edge of the night up and down once a year — are
 * each let go of on their own when the sky goes faster than they can be
 * seen to, and stand as they stood; and when it goes slower again they are
 * taken up, and come round to their place by the short way. It is what the
 * sky does with its own moon while a planet is carried — see [Orrery.moonFollows].
 *
 * Everything here is counted from now, in milliseconds.
 */
class Geared {

    /** One of the three, that goes round once in [roundMs]. */
    class Wheel(private val roundMs: Double) {

        /** How far it is from where it should be, in rounds, never more than half of one; and how fast that is closing, in rounds a second. */
        private var gap = 0.0
        private var closing = 0.0

        /** Whether it has been let go of. */
        var loose = false
            private set

        /** The instant it stands at, with the sky at [offMs]: one no more than half a round from it. */
        fun at(offMs: Long): Long = offMs + Math.round(gap * roundMs)

        /** The sky has gone on by [byMs] in [seconds], and has let go of this itself if it is [held]. True while this is not where it should be. */
        fun follow(byMs: Double, seconds: Double, held: Boolean = false): Boolean {
            val rounds = byMs / roundMs
            loose = held || abs(rounds) > MOST_ROUNDS_S * seconds
            if (loose) {
                gap -= rounds
                gap -= Math.rint(gap)
                closing = 0.0
                return true
            }
            // As a spring just stiff enough not to swing past.
            val b = closing + STIFF * gap
            val left = exp(-STIFF * seconds)
            gap = (gap + b * seconds) * left
            closing = (closing - STIFF * b * seconds) * left
            if (abs(gap) < THERE && abs(closing) < THERE) {
                gap = 0.0
                closing = 0.0
            }
            return gap != 0.0
        }
    }

    private val earth = Wheel(DAY)
    private val moon = Wheel(MONTH)
    private val sun = Wheel(YEAR)

    /** How far off now the sky is wound, and was when it was last gone after. */
    var offMs = 0L
        private set

    /** Whether the sky is on its way somewhere, or was a moment ago: what is long to make for an instant, the month's map and the day's weather, waits for it to stand. */
    var going = false
        private set

    private var lookedAt = NEVER
    private var movedAt = NEVER

    /** The instant the earth is turned for, the one the moon is shown at, and the one the edge of the night is. */
    val earthAt: Long get() = earth.at(offMs)
    val moonAt: Long get() = moon.at(offMs)
    val sunAt: Long get() = sun.at(offMs)

    /**
     * Goes after a sky wound [skyMs] from now, at [now] by the phone's own
     * time; with its moon, unless that has been [moonHeld] back in the sky
     * as well. True while there is any of it left to go.
     */
    fun follow(skyMs: Long, now: Long, moonHeld: Boolean = false): Boolean {
        val by = (skyMs - offMs).toDouble()
        // A world that has not been drawn for a while, because nothing on
        // it moved, takes the next step as one of a frame or so.
        val seconds = (if (lookedAt == NEVER) MOST_STEP_MS else (now - lookedAt).coerceIn(1L, MOST_STEP_MS)) / 1000.0
        lookedAt = now
        offMs = skyMs
        if (by != 0.0) movedAt = now
        going = movedAt != NEVER && now - movedAt < STANDS_MS
        val behind = earth.follow(by, seconds) or moon.follow(by, seconds, moonHeld) or sun.follow(by, seconds)
        return going || behind
    }

    companion object {
        private const val NEVER = Long.MIN_VALUE

        private const val DAY = 86_400_000.0
        private const val MONTH = 29.530589 * DAY
        private const val YEAR = 365.2422 * DAY

        /** How fast each of them is followed, in rounds a second; past that it is let go of. */
        const val MOST_ROUNDS_S = 1.5

        /** How stiffly each comes back to its place: there in a second and a half, and near enough for the eye in one. */
        private const val STIFF = 8.0

        /** How near is there, in rounds, or in rounds a second: nine seconds of the earth's turn, a fifteenth of what the ball is painted by. */
        private const val THERE = 1e-4

        /** The longest a step is taken for. */
        private const val MOST_STEP_MS = 100L

        /** How long the sky has to have stood for it to be standing: a finger on a planet stops for a frame now and then. */
        const val STANDS_MS = 250L
    }
}
