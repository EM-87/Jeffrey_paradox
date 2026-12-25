package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Who sings what while the sky is turned: "darle sonido mientras rotas los
 * planetas".
 *
 * The six sing the notes [KeplerVoices] has for the day the sky is on, and
 * whichever the finger has hold of stands in front of the others, so that
 * carrying a planet round is playing its song: Mercury's runs up and down
 * more than an octave in a turn, and Venus's is one note. Uranus and Neptune
 * have no part, for nobody had written them one, and whoever is taken hold
 * of has the six behind and nobody in front. The Moon's is the footnote's:
 * "Luna seorsim suam monodiam cantillat, Terris ut cunis assidens" — by
 * herself, and the Earth under her as a cradle is.
 *
 * And a planet not in the sky is not in the choir: before there were
 * planets, before anybody had written of them, that is, the Earth sings
 * alone; and one that has been knocked off its ring has nothing to say.
 *
 * Pure: a frame asks it, and it answers with what is to be sung until the
 * next. The sky goes faster than anybody could sing, though: an arrow held
 * is three hundred years a second, and Mercury goes round twelve hundred
 * times in that. A song gone through that fast is not a song but a siren,
 * and one looked at only sixty times a second is not even that. So as a
 * planet comes to go round too fast to be followed it sings less and less
 * of its song and keeps nearer and nearer the middle of it — see [followed]
 * — until it hums: and as the sky slows, one after another they come to
 * life, the slow ones first.
 */
class SkySong {

    /** What is to be sung: the note of each pipe, how far open it is, and how bright they all are. Never changed once made, to be handed from one thread to another. */
    class Part(val cents: DoubleArray, val open: FloatArray, val bright: Float)

    /** The chord the six are nearest, when all six are there and singing their own notes. */
    val tuning = KeplerVoices.Tuning()

    /** How far off it they are, in cents: a great way, when they are not all singing. */
    var off = FAR
        private set

    private val notes = DoubleArray(KeplerVoices.SIX)
    private var lastDay = Double.NaN
    private var lastMs = 0L

    /** How many days of sky go by in a second, and how long there is from a frame to the next, as they have lately been. */
    private var pace = 0.0
    private var frameS = FRAME_S

    /** Forgets how fast the sky was going: it was still, or it is another. */
    fun begin() {
        lastDay = Double.NaN
        pace = 0.0
        frameS = FRAME_S
        off = FAR
    }

    /**
     * What is sung with the sky on [day] — a Julian Day in the time of the
     * orbits — in the frame at [nowMs], with a finger on the voice [held],
     * or on [NOBODY], and only by those [there]: a bit for each, from Saturn's
     * up.
     */
    fun at(day: Double, nowMs: Long, held: Int, there: Int = ALL): Part {
        if (!lastDay.isNaN() && nowMs > lastMs) {
            val s = (nowMs - lastMs) / 1000.0
            val now = abs(day - lastDay) / s
            // Quick to see that it has sped up, or the first of a journey
            // would be a shriek, and slower to be sure that it has stopped.
            pace += (now - pace) * (1 - exp(-s / (if (now > pace) SPEEDS_S else SLOWS_S)))
            frameS += (s.coerceAtMost(LATE_S) - frameS) * 0.2
        }
        if (lastDay.isNaN() || nowMs > lastMs) {
            lastDay = day
            lastMs = nowMs
        }
        return part(day, held, there)
    }

    /** And with the sky come to rest there: everybody's own note, as it is. */
    fun still(day: Double, held: Int, there: Int = ALL): Part {
        begin()
        return part(day, held, there)
    }

    private fun part(day: Double, held: Int, there: Int): Part {
        val cents = DoubleArray(KeplerOrgan.PIPES)
        val open = FloatArray(KeplerOrgan.PIPES)
        var least = 1.0
        var sung = 0.0
        for (i in 0 until KeplerOrgan.PIPES) {
            val own = KeplerVoices.cents(i, day)
            val much = followed(i, day)
            cents[i] = if (much == 1.0) own else KeplerVoices.meanCents(i, day).let { it + (own - it) * much }
            if (i < KeplerVoices.SIX) {
                notes[i] = own
                least = minOf(least, much)
                sung += much
            }
            open[i] = when {
                i < KeplerVoices.SIX && there and (1 shl i) == 0 -> 0f
                held == KeplerVoices.MOON -> if (i == held) FRONT else if (i == KeplerVoices.EARTH) CRADLE else 0f
                i == KeplerVoices.MOON -> 0f
                held == NOBODY || there and (1 shl held) == 0 -> 1f
                i == held -> FRONT
                else -> BEHIND
            } * (HUMS + (1 - HUMS) * much).toFloat()
        }
        val whole = there and ALL == ALL && held != KeplerVoices.MOON
        off = if (whole && least > 0.99) tuning.to(notes).off else FAR
        // The lamp comes up as they come into tune, and goes down as they go
        // too far off to be told apart.
        val lit = eased((NEAR - off) / (NEAR - KeplerVoices.PIANO))
        return Part(cents, open, (lit - (1 - sung / KeplerVoices.SIX) * DIMS).toFloat())
    }

    /**
     * How much of its song a planet sings with the sky at this pace, from
     * all of it to none: all, while the most it slides is under [SLIDE_MOST]
     * cents a second, as much as a singer's vibrato does; then as much as
     * keeps it to that; and none by the time it goes round once in six
     * frames, for then what is seen of it is no longer where it goes.
     */
    internal fun followed(voice: Int, day: Double): Double {
        if (pace == 0.0) return 1.0
        val turns = pace / KeplerVoices.turnDays(voice)
        val slides = 2 * PI * turns * KeplerVoices.swingCents(voice, day) / SLIDE_MOST
        val kept = (1 + slides.pow(4)).pow(-0.25)
        return kept * (1 - eased((turns * frameS - SEEN_WELL) / (SEEN_AT_ALL - SEEN_WELL)))
    }

    private fun eased(x: Double): Double = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    companion object {

        /** Nobody in front, and everybody there. */
        const val NOBODY = -1
        const val ALL = (1 shl KeplerVoices.SIX) - 1

        /** How far off six are that are not all singing. */
        const val FAR = 1200.0

        /** From how far off a chord the lamp begins to come up: a quarter of a semitone. */
        const val NEAR = 25.0

        /** How far open the one in front is, those behind it, and the Earth under the Moon. */
        private const val FRONT = 1.6f
        private const val BEHIND = 0.5f
        private const val CRADLE = 0.5f

        /** And one that hums: a little back from those that sing; and how far down the lamp goes when they all do. */
        private const val HUMS = 0.55
        private const val DIMS = 0.8

        private const val SLIDE_MOST = 2600.0
        private const val SEEN_WELL = 0.08
        private const val SEEN_AT_ALL = 1 / 6.0

        private const val FRAME_S = 1 / 60.0
        private const val LATE_S = 0.1
        private const val SPEEDS_S = 0.02
        private const val SLOWS_S = 0.08

        /** Whose part a planet's is, or [NOBODY]'s. */
        fun voiceOf(body: Orrery.Body?): Int = when (body) {
            Orrery.Body.SATURN -> KeplerVoices.SATURN
            Orrery.Body.JUPITER -> KeplerVoices.JUPITER
            Orrery.Body.MARS -> KeplerVoices.MARS
            Orrery.Body.EARTH -> KeplerVoices.EARTH
            Orrery.Body.VENUS -> KeplerVoices.VENUS
            Orrery.Body.MERCURY -> KeplerVoices.MERCURY
            Orrery.Body.MOON -> KeplerVoices.MOON
            else -> NOBODY
        }

        /** The day the orbits are asked for, of an instant: a Julian Day and what the Earth has fallen behind them. */
        fun dayOf(atMs: Long): Double = AstroCalendar.julianDay(atMs) + DeltaT.secondsAt(atMs) / 86_400.0

        /** And the instant of a day of theirs. */
        fun msOf(day: Double): Long {
            val ms = Math.round((day - 2_440_587.5) * 86_400_000.0)
            fun behind(at: Long): Long = Math.round(DeltaT.secondsAt(at) * 1000.0)
            // Of the instant it comes to, which is not that of the day itself.
            return ms - behind(ms - behind(ms))
        }
    }
}
