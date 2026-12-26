package com.em87.weirdclock

import kotlin.math.cos
import kotlin.math.sin

/** A place on the glass, in the pixels of whatever is being touched. */
internal data class Spot(val x: Float, val y: Float)

/**
 * What the fingers do in one gesture, and when: the help's finger is moved by
 * this — see [GestureStage] — and nothing else in the help knows how a gesture
 * is made.
 *
 * Told as it would be to somebody standing by, one thing after another: come
 * down here, go round to there, wait, now with two of them. Where a thing is
 * is asked as the finger reaches it, and not when this is written: a hand goes
 * round by itself, a planet is wherever the stroke before left it, and a hand
 * on the floor is wherever it rolled.
 *
 * Pure but for what it is told to ask, so a test can read the whole of a
 * gesture off it with no glass.
 */
internal class GestureScript(write: GestureScript.() -> Unit) {

    /**
     * One touch, from the first finger down to the last one up: [fingers] of
     * them, [aim] asked as they come down for where each is at every share of
     * it, nought to one.
     */
    class Stroke(val fromMs: Long, val lastsMs: Long, val fingers: Int, val aim: () -> (Float) -> List<Spot>) {
        val untilMs: Long get() = fromMs + lastsMs
    }

    /** Something done to the phone and not to its glass, going on for [lastsMs]: a knock, a turn in the hand, a key pressed — see [Sign]. */
    class Act(val fromMs: Long, val lastsMs: Long, val sign: Sign, val step: (Float) -> Unit) {
        val untilMs: Long get() = fromMs + lastsMs
    }

    /** What is drawn beside the clock while something is done to the phone and not to its glass. */
    enum class Sign { NONE, KNOCK, TURNED, KEY_UP, KEY_DOWN }

    val strokes = ArrayList<Stroke>()
    val acts = ArrayList<Act>()

    /** How long the whole of it takes, the looking at the end of it included. */
    var lastsMs = LEAD_MS
        private set

    init {
        write()
    }

    /** Nothing, for [ms]: what was done is being looked at. */
    fun rest(ms: Long) {
        lastsMs += ms
    }

    private fun stroke(ms: Long, fingers: Int, aim: () -> (Float) -> List<Spot>) {
        strokes.add(Stroke(lastsMs, ms, fingers, aim))
        lastsMs += ms + APART_MS
    }

    /** A finger down on [spot] and up. */
    fun tap(spot: () -> Spot) = hold(TAP_MS, spot)

    /** [times] of them, as quickly as a finger does. */
    fun taps(times: Int, everyMs: Long = QUICK_MS, spot: () -> Spot) {
        repeat(times) {
            strokes.add(Stroke(lastsMs, TAP_MS, 1) { still(spot()) })
            lastsMs += everyMs
        }
        lastsMs += APART_MS
    }

    /** And one that stays down for [ms]. */
    fun hold(ms: Long, spot: () -> Spot) = stroke(ms, 1) { still(spot()) }

    private fun still(at: Spot): (Float) -> List<Spot> = { listOf(at) }

    /** A finger along the way [aim] gives, for [ms]. */
    fun drag(ms: Long, aim: () -> (Float) -> Spot) = stroke(ms, 1) {
        val way = aim();
        { t: Float -> listOf(way(t)) }
    }

    /** Two of them either side of [middle], going from [from] apart to [to]. */
    fun pinch(ms: Long, from: Float, to: Float, middle: () -> Spot) = stroke(ms, 2) {
        val m = middle();
        { t: Float ->
            val half = (from + (to - from) * eased(t)) / 2f
            listOf(Spot(m.x - half * SLANT_X, m.y + half * SLANT_Y), Spot(m.x + half * SLANT_X, m.y - half * SLANT_Y))
        }
    }

    /** Something done to the phone, for [ms], told how far on it is. */
    fun act(ms: Long, sign: Sign = Sign.NONE, step: (Float) -> Unit) {
        acts.add(Act(lastsMs, ms, sign, step))
        lastsMs += ms
    }

    /** Something done to it all at once, and seen for [ms]: whichever frame is the first to come to it. */
    fun once(ms: Long, sign: Sign = Sign.NONE, done: () -> Unit) {
        var yet = true
        act(ms, sign) {
            if (yet) done()
            yet = false
        }
    }

    companion object {
        /** Before the first finger comes: the clock as it is, and which one is being told about. */
        const val LEAD_MS = 700L

        /** A finger is on the glass this long when it only taps. */
        const val TAP_MS = 90L

        /** And between two quick ones, from one to the next. */
        const val QUICK_MS = 190L

        /** From one touch to the next, or two of them would be a double tap. */
        const val APART_MS = 420L

        /** Two fingers are on the slant a hand has them at: this much of what is between them across, and this much down. */
        const val SLANT_X = 0.64f
        const val SLANT_Y = 0.77f

        /** Away slowly and arriving slowly, as a hand goes that is showing somebody. */
        fun eased(t: Float): Float = t * t * (3f - 2f * t)

        /** From one place to another in a straight line. */
        fun along(from: Spot, to: Spot): (Float) -> Spot = { t ->
            val at = eased(t)
            Spot(from.x + (to.x - from.x) * at, from.y + (to.y - from.y) * at)
        }

        /** The same and let go of at full speed, which is what throws a thing. */
        fun thrown(from: Spot, to: Spot): (Float) -> Spot = { t ->
            val at = t * t
            Spot(from.x + (to.x - from.x) * at, from.y + (to.y - from.y) * at)
        }

        /** Round [about] from [from], by [degrees] clockwise as the glass is looked at. */
        fun round(about: Spot, from: Spot, degrees: Float, pace: (Float) -> Float = ::eased): (Float) -> Spot = { t ->
            val a = Math.toRadians((degrees * pace(t)).toDouble())
            val dx = from.x - about.x
            val dy = from.y - about.y
            Spot(
                about.x + (dx * cos(a) - dy * sin(a)).toFloat(),
                about.y + (dx * sin(a) + dy * cos(a)).toFloat()
            )
        }
    }
}
