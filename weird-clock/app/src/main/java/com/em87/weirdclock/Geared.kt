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
 * seen to, and come to a stand; and when it goes slower again they are
 * taken up, and come round to their place by the short way. It is what the
 * sky does with its own moon while a planet is carried — see [Orrery.moonFollows].
 *
 * And each has a weight. "Al ajustar la posición de la luna desde el orrery
 * el globo pendula como un loco tratando de encontrar su posición": a finger
 * on that moon goes by whole points of the glass, each of them hours of the
 * sky and a sixth of a turn of the world, and never keeps quite still. Asked
 * at every frame, by that frame alone, whether the sky was going too fast,
 * the world was let go of and taken up again a dozen times a second, each
 * time by whichever way was the short one then: a quarter of the moon's way
 * was thirty-eight turns of the world, a hundred of them back. So it is how
 * the sky has been going lately that is asked, and it is not taken up until
 * whoever moves it has been still for a moment; and it never starts, stops
 * or turns back in one frame, but as a thing with a weight on an axle does.
 *
 * Everything here is counted from now, in milliseconds.
 */
class Geared {

    /** One of the three, that goes round once in [roundMs] and is gone along with up to [most] rounds a second. */
    class Wheel(private val roundMs: Double, private val most: Double) {

        /** How far it is from where it should be, in rounds, never more than half of one; and how fast it is going round itself, in rounds a second. */
        private var gap = 0.0
        private var spin = 0.0

        /** How fast the sky has lately been taking it round: one way less the other, and one way and the other. */
        private var along = 0.0
        private var restless = 0.0

        /** Whether it has been let go of. */
        var loose = false
            private set

        /** The instant it stands at, with the sky at [offMs]: one no more than half a round from it. */
        fun at(offMs: Long): Long = offMs + Math.round(gap * roundMs)

        /** The sky has gone on by [byMs] in [seconds], and has let go of this itself if it is [held]. True while this is not where it should be. */
        fun follow(byMs: Double, seconds: Double, held: Boolean = false): Boolean {
            val rounds = byMs / roundMs
            val lately = 1 - exp(-seconds / LATELY_S)
            // Centuries a second are no more than too fast, or it would be
            // a long time before they were forgotten.
            restless = minOf(restless + (abs(rounds) / seconds - restless) * lately, most * RESTLESS)
            loose = held || restless > (if (loose) most * STILL else most)
            gap -= rounds
            if (loose) {
                // In oil: what it was going at goes.
                val left = exp(-seconds / STOPS_S)
                gap += spin * STOPS_S * (1 - left)
                spin = if (abs(spin) < THERE) 0.0 else spin * left
                gap -= Math.rint(gap)
                along = 0.0
                return true
            }
            gap -= Math.rint(gap)
            along += (rounds / seconds - along) * lately
            if (rounds == 0.0 && abs(gap) < THERE && abs(spin) < THERE) {
                gap = 0.0
                spin = 0.0
                along = 0.0
                return false
            }
            // To where the sky has it, which goes along as it lately has, on
            // a spring just stiff enough not to swing past.
            gap += along * seconds
            val drawn = spin - along
            val b = drawn + STIFF * gap
            val left = exp(-STIFF * seconds)
            gap = (gap + b * seconds) * left
            spin = along + (drawn - STIFF * b * seconds) * left
            gap -= Math.rint(gap)
            return true
        }
    }

    private val earth = Wheel(DAY, WORLD_MOST)
    private val moon = Wheel(MONTH, MOST_ROUNDS_S)
    private val sun = Wheel(YEAR, MOST_ROUNDS_S)

    /** How far off now the sky is wound, and was when it was last gone after. */
    var offMs = 0L
        private set

    /** Whether the sky is on its way somewhere, or was a moment ago: what is long to make for an instant, the month's map and the day's weather, waits for it to stand. */
    var going = false
        private set

    private var lookedAt = NEVER
    private var movedAt = NEVER
    private var still = true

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
        // it moved, takes the next step as one of a frame: it is now that
        // it is pulled, and not since it was last looked at — a tenth of a
        // second's going in one frame is a jump.
        val seconds = (if (still) FRAME_MS else (now - lookedAt).coerceIn(1L, MOST_STEP_MS)) / 1000.0
        lookedAt = now
        offMs = skyMs
        if (by != 0.0) movedAt = now
        going = movedAt != NEVER && now - movedAt < STANDS_MS
        val behind = earth.follow(by, seconds) or moon.follow(by, seconds, moonHeld) or sun.follow(by, seconds)
        still = !going && !behind
        return !still
    }

    companion object {
        private const val NEVER = Long.MIN_VALUE

        private const val DAY = 86_400_000.0
        private const val MONTH = 29.530589 * DAY
        private const val YEAR = 365.2422 * DAY

        /** How fast the moon and the edge of the night are followed, in rounds a second; past that they are let go of. */
        const val MOST_ROUNDS_S = 1.5

        /** And how fast the world is, which is all of the picture and not a mark on it. */
        const val WORLD_MOST = 0.4

        /** Over how long it is asked how the sky has been going, in seconds for a step of e; and what is as fast as too fast can be, and slow enough to be taken up at, as shares of the most. */
        private const val LATELY_S = 0.12
        private const val RESTLESS = 4.0
        private const val STILL = 0.4

        /** How long one that is let go of takes to stop, for a step of e. */
        private const val STOPS_S = 0.15

        /** How stiffly each comes back to its place: from half a round off it is near enough for the eye in a second and a half, and never goes round faster than once in one. */
        private const val STIFF = 5.0

        /** How near is there, in rounds, or in rounds a second: nine seconds of the earth's turn, a fifteenth of what the ball is painted by. */
        private const val THERE = 1e-4

        /** The longest a step is taken for, and the first from a stand. */
        private const val MOST_STEP_MS = 100L
        private const val FRAME_MS = 16L

        /** How long the sky has to have stood for it to be standing: a finger on a planet stops for a frame now and then. */
        const val STANDS_MS = 250L
    }
}
