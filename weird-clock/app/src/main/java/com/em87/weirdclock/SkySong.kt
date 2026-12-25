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

    /** Whoever sings it: the phone — see [SkySinger] — or a test. */
    interface Singers {

        /** There is a sky in front of somebody, who may turn it. */
        fun ready()

        /** This, from now on. */
        fun sing(part: Part)

        /** What is being sung, for [holdMs] more, and no more after that. */
        fun rest(holdMs: Long)

        /** No more, now. */
        fun hush()
    }

    /** The chord the six are nearest, when all six are there and singing their own notes. */
    val tuning = KeplerVoices.Tuning()

    /** How far off it they are, in cents: a great way, when they are not all singing. */
    var off = FAR
        private set

    /** The one of the twenty they are in, while they are — see [KeplerVoices.CHORDS]. */
    var chord: KeplerVoices.Chord? = null
        private set

    /** Which of those singing their own notes are in tune with one another. */
    val company = KeplerVoices.Company()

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
        chord = null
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
        var themselves = 0
        for (i in 0 until KeplerOrgan.PIPES) {
            val own = KeplerVoices.cents(i, day)
            val much = followed(i, day)
            cents[i] = if (much == 1.0) own else KeplerVoices.meanCents(i, day).let { it + (own - it) * much }
            if (i < KeplerVoices.SIX) {
                notes[i] = own
                least = minOf(least, much)
                sung += much
                if (much > ITS_OWN) themselves = themselves or (1 shl i)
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
        off = if (whole && least > ITS_OWN) tuning.to(notes).off else FAR
        chord = if (off < IN_TUNE) KeplerVoices.chordOn(day) else null
        company.to(notes, if (held == KeplerVoices.MOON) 0 else themselves and there)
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

        /** From how much of its song a planet is heard to sing its own note. */
        private const val ITS_OWN = 0.99

        /** How far off the chords of the list may come out here: those were found in JPL's orbits, and these are a tenth of a cent from them. */
        private val IN_TUNE = KeplerVoices.PIANO + 0.2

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

        /** A bit for each of the six that is in the sky, whoever is [away] left out. */
        fun there(away: (Orrery.Body) -> Boolean): Int {
            var bits = 0
            for (body in Orrery.planets) {
                val voice = voiceOf(body)
                if (voice != NOBODY && !away(body)) bits = bits or (1 shl voice)
            }
            return bits
        }

        /**
         * The next chord of the six after the instant [atMs] that a sky can
         * show, and past the last of them the first: there were no planets
         * in anybody's sky before [SkyAge.NAKED_EYE_FROM], and so no chord.
         */
        fun chordAfter(atMs: Long): KeplerVoices.Chord {
            val seen = KeplerVoices.CHORDS.filter { SkyAge.yearOf(msOf(it.day)) >= SkyAge.NAKED_EYE_FROM }
            // One that the sky stands in is not the next.
            val from = dayOf(atMs) + 1
            return seen.firstOrNull { it.day > from } ?: seen.first()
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

/**
 * The way to a chord: most of it as the sky goes anywhere, in a couple of
 * seconds and a blur, and then the last month and a half slower and slower,
 * for the six to be heard coming into tune — the beats between them longer
 * and longer, until there are none.
 *
 * Always from before, as time goes: from [fromMs] to [toMs], both of them
 * instants, and back past it first if it is behind.
 */
class ChordRoad(private val fromMs: Long, private val toMs: Long) {

    /** How much of it is gone slowly: no more than there is. */
    private val slowly: Double = if (fromMs < toMs) minOf(SLOWLY_MS, (toMs - fromMs).toDouble()) else SLOWLY_MS

    /** Where it has got to, [ranMs] after setting off. */
    fun at(ranMs: Long): Double {
        val left = (1.0 - ranMs / LASTS_MS.toDouble()).coerceIn(0.0, 1.0)
        val quick = (ranMs / QUICK_MS).coerceIn(0.0, 1.0)
        val gone = quick * quick * quick * (quick * (6 * quick - 15) + 10)
        return toMs - slowly * left.pow(SLOWER) + (fromMs - (toMs - slowly)) * (1 - gone)
    }

    companion object {

        /** How long all of it takes, and the quick part. */
        const val LASTS_MS = 14_000L
        private const val QUICK_MS = 2_800.0

        private const val SLOWLY_MS = 45 * 86_400_000.0
        private const val SLOWER = 2.3
    }
}

/**
 * How brightly each planet's ring is lit, and the Sun, from one frame to the
 * next: up while a planet is in tune with others, and down again as an ember
 * goes. The rings of three, of four, now and then of five; and when it is
 * all six, the Sun's, which is where Kepler had the music heard.
 */
class RingLight {

    /** One to a voice, as [KeplerVoices] counts them, and the Sun's after them. */
    val lit = FloatArray(KeplerVoices.SIX + 1)

    /** Whether there is any of it to be seen, and whether it is still on its way up or down. */
    var on = false
        private set
    var settling = false
        private set

    private var lastMs = 0L

    /** The frame at [nowMs], with that [company], or with nobody singing; and [chord] whether it is all of them. */
    fun step(nowMs: Long, company: KeplerVoices.Company?, chord: Boolean) {
        val s = ((nowMs - lastMs) / 1000.0).coerceIn(0.0, 0.1)
        lastMs = nowMs
        on = false
        settling = false
        for (i in lit.indices) {
            val to = when {
                company == null -> 0f
                i < KeplerVoices.SIX -> company.share[i]
                else -> if (chord) 1f else 0f
            }
            lit[i] += (to - lit[i]) * (1 - exp(-s / (if (to > lit[i]) COMES_S else GOES_S))).toFloat()
            if (abs(to - lit[i]) < 0.004f) lit[i] = to else settling = true
            if (lit[i] > 0f) on = true
        }
    }

    /** Out, at once. */
    fun out() {
        lit.fill(0f)
        on = false
        settling = false
    }

    private companion object {
        const val COMES_S = 0.16
        const val GOES_S = 0.6
    }
}
