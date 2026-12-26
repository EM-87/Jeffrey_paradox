package com.em87.weirdclock

/**
 * When the planets' organ plays and when it stops, between the hand that
 * asks and the thread that fills.
 *
 * The sky is drawn on one thread and heard on another. The one says what is
 * to be sung, a frame at a time — [sing] — and when the sky has come to
 * rest, for how much longer — [rest]; the other takes what there is each time
 * it wants another few thousandths of a second — [fill]. Neither waits for
 * the other: what is asked for is one thing handed over whole, and a frame
 * nobody got to hear is a frame gone by.
 *
 * A chord the sky has been sent to is not cut off: it stays a moment, and
 * dies away as in a church. What a hand does is another thing: "actualmente
 * los mueves solo poquito y el eco dura demasiado, varios movimientos de
 * seguido solapan el sonido". It is there while the hand goes, as loud as
 * the hand has it, and gone with it — see [SkySong.stirred].
 *
 * Every time here is counted in what has been filled and not on a clock, so
 * it is the same time as the sound's, and what a hand does to it can be
 * written down and measured.
 */
class SkyChoir(private val rate: Int) {

    /** What there is to sing, for how much longer, and whether it is all to be gone at once. */
    private class Asked(val part: SkySong.Part?, val frames: Long, val quick: Boolean = false)

    @Volatile
    private var asked = Asked(null, 0L)

    private val organ = KeplerOrgan(rate)
    private var hearing = asked
    private var left = 0L
    private var on = 0f
    private var quiet = 0L

    /** This, from now on, until something else is said: or for a minute and a half, for hands that never come off are hands nobody has told us have. */
    fun sing(part: SkySong.Part) {
        asked = Asked(part, rate * LONGEST_S)
    }

    /** What is being sung, for [holdMs] more; and then no more. */
    fun rest(holdMs: Long) {
        asked.part?.let { asked = Asked(it, holdMs * rate / 1000) }
    }

    /** No more, now. */
    fun hush() {
        asked = Asked(null, 0L, quick = true)
    }

    /**
     * Whether whoever fills can go home: there is nothing to be heard and
     * nothing asked for, and there has not been for a while — a hand that
     * lets go of one planet takes hold of another — or it has been told not
     * to wait.
     */
    val over: Boolean get() = asked === hearing && left <= 0L && organ.silent && (hearing.quick || quiet > rate * WAITS_S)

    /** The next [frames] of it: left and right by turns, [volume] times as loud. */
    fun fill(out: ShortArray, frames: Int, volume: Float) {
        val now = asked
        if (now !== hearing) {
            left = now.frames
            if (now.part != null && now.part !== hearing.part && left > 0L) {
                organ.sing(now.part.cents, now.part.open, now.part.bright)
                organ.closeBy(now.part.hand)
            }
            if (now.quick) organ.stop()
            hearing = now
        }
        val wanted = if (left > 0L && now.part != null) now.part.loud else 0f
        if (wanted != on) {
            organ.swell(wanted, if (wanted > on) COMES_S else if (now.part?.hand == true) STOPS_S else GOES_S)
            on = wanted
        }
        organ.fill(out, frames, volume)
        left -= frames
        quiet = if (organ.silent) quiet + frames else 0L
    }

    companion object {

        /** How long what a hand has let go of stays, which is not at all; how long what a journey comes to does, and how long one of the twenty chords. */
        const val LET_GO_MS = 0L
        const val ARRIVED_MS = 1_600L
        const val CHORD_MS = 9_000L

        /** How it comes and how it goes, in seconds for a step of e: as fast as a hand, and as slowly as in a church. */
        private const val COMES_S = 0.06
        private const val GOES_S = 0.55

        /** And with a hand that stops. */
        private const val STOPS_S = 0.09

        private const val LONGEST_S = 90L
        private const val WAITS_S = 8L
    }
}
