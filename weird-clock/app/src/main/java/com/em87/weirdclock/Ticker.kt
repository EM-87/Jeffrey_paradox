package com.em87.weirdclock

/**
 * When the next tick is due, and how well the last ones landed.
 *
 * The tick has been wrong twice now, in two different ways, and both were
 * failures of scheduling rather than of sound. First it rode the thread
 * that draws the dial, so a long frame carried it along. Then it ran on a
 * thread of its own but asked "how long until the next second?" every time
 * round — which re-derives the phase from a clock that can be corrected
 * underneath it, and lets each late callback push the next one later
 * still.
 *
 * So the beat is laid out in advance instead: one anchor, and every tick
 * after it at an exact multiple of a second from that anchor, posted at an
 * absolute time. A callback that arrives thirty milliseconds late does not
 * move the one after it by thirty milliseconds; it does not move it at all.
 *
 * The arithmetic is here, away from the thread that has to run on it, so it
 * can be held to the millisecond without a device.
 */
object Ticker {

    /** How long until the next whole second after [nowMs]. */
    fun delayToNext(nowMs: Long, periodMs: Long = 1000L): Long {
        val into = Math.floorMod(nowMs, periodMs)
        // Exactly on the boundary means the next one is a whole period
        // away, not now — otherwise a tick that lands dead on the second
        // reschedules itself for zero milliseconds and spins.
        return periodMs - into
    }

    /**
     * When beat number [beat] falls, counting from an anchor.
     *
     * The whole of the fix: every tick's time is a multiple of a second
     * from one fixed point, so lateness never accumulates. Beat zero is the
     * anchor itself.
     */
    fun beatAt(anchorUptimeMs: Long, beat: Long, periodMs: Long = 1000L): Long =
        anchorUptimeMs + beat * periodMs

    /**
     * How far off the wall clock the beat has wandered.
     *
     * The anchor is in uptime and the seconds it is meant to land on are in
     * wall-clock time, and the two are not the same clock: uptime stops in
     * deep sleep and the wall clock is corrected from the network. Over
     * hours they part company, and the tick would end up sounding halfway
     * between two seconds while the hand steps on them.
     *
     * Returns the signed distance to the nearest whole second, so a tick
     * that is early gives a negative number and one that is late a positive
     * one.
     */
    fun driftMs(wallMs: Long, periodMs: Long = 1000L): Long {
        val into = Math.floorMod(wallMs, periodMs)
        return if (into > periodMs / 2) into - periodMs else into
    }

    /**
     * Whether the beat has drifted far enough from the wall clock to be
     * worth laying out again.
     *
     * Re-anchoring is a jump, and a jump is exactly what a clock's tick
     * must not do, so it happens only when the alternative is worse: a
     * fifth of a second off the second is audible against a hand that steps
     * on it.
     */
    fun needsResync(wallMs: Long, periodMs: Long = 1000L, toleranceMs: Long = 200L): Boolean =
        kotlin.math.abs(driftMs(wallMs, periodMs)) > toleranceMs

    /**
     * How many whole seconds went by between two instants.
     *
     * Used to notice when a tick was missed rather than to make it up.
     * Playing the missed ones would fire two or three ticks in a burst,
     * which sounds far worse than one that was late — a clock that stutters
     * once is a clock, a clock that machine-guns is broken.
     */
    fun missed(lastMs: Long, nowMs: Long, periodMs: Long = 1000L): Int {
        if (lastMs <= 0L || nowMs <= lastMs) return 0
        return ((nowMs - lastMs) / periodMs - 1).coerceAtLeast(0L).toInt()
    }

    /**
     * Whether a tick is still worth playing, or has lost its second.
     *
     * This once refused anything more than a quarter second late, which
     * turned every late tick into a missing one — and a clock that misses a
     * tick is a worse clock than one that ticks a little late. What is
     * still refused is a tick so late that the next one is about to land,
     * because playing it would put two of them almost together.
     */
    fun onTime(nowMs: Long, periodMs: Long = 1000L, slackMs: Long = 150L): Boolean =
        periodMs - Math.floorMod(nowMs, periodMs) > slackMs

    /**
     * How loud the seconds tick is, out of one, where its own slider
     * has never been moved — see [volume].
     */
    fun tickVolume(night: Boolean): Float = volume(TICK_DEFAULT, night)

    /**
     * How loud a sound is played, out of one, for its slider at
     * [position] — nought to a hundred.
     *
     * A slider for loudness is a slider in decibels: the ear hears
     * ratios, not differences, so the step from 10 to 20 on a straight
     * slider is a doubling and the step from 90 to 100 is nothing anybody
     * can hear. Here every quarter of the slider is ten decibels: the top
     * is the whole of the sound, a quarter down is a third of it, half
     * way is a tenth, and the bottom is off — forty decibels below the
     * top, which is the range between a quiet room and a loud one.
     *
     * Quieter at night, and not silent. A clock that ticks in a bedroom
     * is the point of a ticking clock — it is company, and the whole
     * reason anybody switches it on — but the level that reads as
     * "present" across a room in the afternoon reads as "loud" in the dark
     * with your ear a foot from the phone. So at night it is ten decibels
     * down from wherever its slider is, as it always was.
     */
    fun volume(position: Int, night: Boolean): Float {
        val at = position.coerceIn(0, 100)
        if (at == 0) return 0f
        val day = Math.pow(10.0, -(100 - at) * RANGE_DB / 100.0 / 20.0).toFloat()
        return if (night) day * NIGHT_SHARE else day
    }

    /**
     * Whether the digits beep at [nowMs], beeping once every [every]
     * seconds: asked for from a phone, a slider from one to ten. Counted
     * from the epoch, so that every interval is the same length — and
     * every one that divides a minute lands on the minute as well.
     */
    fun beepsAt(nowMs: Long, every: Int): Boolean =
        Math.floorMod(Math.floorDiv(nowMs, 1000L), every.coerceIn(1, 10).toLong()) == 0L

    /**
     * The second beep of a double one: how long after the first it
     * starts, and how loud it is beside it. A beat and its echo, close
     * enough to be one event and far enough apart to be two notes — the
     * first is 110 ms long, so 70 ms of quiet lie between them.
     */
    const val TWICE_AFTER_MS = 180L
    const val TWICE_LEVEL = 0.75f

    /** The decibels between the top of a slider and its last step above off. */
    const val RANGE_DB = 40.0

    /** How much of the day's level the night keeps: what 0.25 was of 0.8. */
    const val NIGHT_SHARE = 0.3125f

    /**
     * Where the two sliders start: the loudness each sound had before
     * there were sliders — the tick at 0.8 of a sample 0.3 high, the
     * beep at 0.8 of one 0.08 high — on samples made louder so that the
     * sliders have room above them. See [ChimePlayer.TICK_HEIGHT] and
     * [ChimePlayer.BEEP_HEIGHT].
     */
    const val TICK_DEFAULT = 71
    const val BEEP_DEFAULT = 51

    /**
     * And the flip cards': four decibels under the tick, its landing being
     * as high a sample and a broader, harder sound — see [FlipSound].
     */
    const val FLIP_DEFAULT = 61

    /**
     * And the planets' organ: fourteen decibels under what it can do. It
     * was six, five under the clock's bells where they are loudest, and
     * that was too much: "sirve para dar cuerpo pero no es buena idea que
     * tenga demasiada presencia, por si es molesto".
     */
    const val SONG_DEFAULT = 65

    /**
     * What the beat has been doing, kept so somebody can be told.
     *
     * A tick that is heard to skip and cannot be measured is an argument,
     * not a bug. These three numbers settle which half is at fault: lateness
     * is the scheduler's, a refusal from the sound pool is the audio
     * system's, and a beat that never ran at all is neither.
     */
    class Record {
        /** The worst a tick has been late by, in milliseconds. */
        @Volatile
        var worstLagMs = 0L
            private set

        /** How many ticks have sounded. */
        @Volatile
        var played = 0L
            private set

        /** How many were dropped for arriving with their second already gone. */
        @Volatile
        var lost = 0L
            private set

        /** How many the sound system refused to play when asked. */
        @Volatile
        var refused = 0L
            private set

        fun sounded(lagMs: Long) {
            played++
            if (lagMs > worstLagMs) worstLagMs = lagMs
        }

        fun missedIt() {
            lost++
        }

        fun refusedIt() {
            refused++
        }

        fun forget() {
            worstLagMs = 0L
            played = 0L
            lost = 0L
            refused = 0L
        }
    }
}
