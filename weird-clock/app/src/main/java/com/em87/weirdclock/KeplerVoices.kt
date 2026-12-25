package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the planets sing, as Kepler had it in 1619: the note of a planet is
 * how fast it goes round as seen from the Sun, high where it is near and
 * hurries and low where it is far — *Harmonices Mundi*, book five, chapter
 * four. Six of them, because six is what there was; and the Moon apart, in a
 * footnote, singing to herself by the Earth "as by a cradle".
 *
 * Two people asked for it here at once: whoever owns this clock, having
 * heard the page made for Kepler's birthday, and whoever made the page. So
 * these are that page's orbits (`regalos/pregunta-de-kepler`), and the app
 * and the page sing the same notes: Kepler's equation on an ellipse that
 * changes slowly, a few pulls for Mars and the Earth, and for Saturn and
 * Jupiter a table of what they do to each other — see [KeplerTables]. Not
 * [Orrery]'s, which are good for where a planet is and not for its note: a
 * chord is six notes within eight hundredths of a semitone, and those were
 * out by more than that.
 *
 * Held against JPL's own orbits at four hundred days taken at random, no
 * note is out by more than a quarter of a cent — see [KeplerVoicesTest].
 *
 * Notes are in cents, hundredths of a semitone: twelve hundred times the
 * logarithm to base two of a speed in radians a day. Days are Julian Days in
 * the time the orbits keep — see [Ephemeris.centuries]. No Android in here,
 * nor anything else of this app's, for it to be of use to another.
 */
object KeplerVoices {

    /** The voices as they are numbered here, lowest first, and the Moon's after them. */
    const val SATURN = 0
    const val JUPITER = 1
    const val MARS = 2
    const val EARTH = 3
    const val VENUS = 4
    const val MERCURY = 5
    const val MOON = 6

    /** How many of them make a chord: the Moon is not one of them. */
    const val SIX = 6

    /**
     * One planet's orbit: its mean anomaly in radians, how lopsided its
     * ellipse is, and the note of its mean speed, each a polynomial in
     * thousands of years from the year 2000; then the pulls on it, three
     * numbers each — how much, in cents, from where, and how fast.
     */
    private class Orbit(
        val anomaly: DoubleArray,
        val lopsided: DoubleArray,
        val mean: DoubleArray,
        val pulls: DoubleArray = DoubleArray(0),
        table: String? = null
    ) {
        val rest: ShortArray? = table?.let { shorts(it) }
    }

    private val ORBITS = arrayOf(
        Orbit(
            doubleArrayOf(5.535163718695, 213.1939718819, -0.01033086838127, -0.003629454161808, -0.0003716514286053),
            doubleArrayOf(0.0555688178, -0.00379837167, -0.000454414284, -0.000121356641, -1.20405881e-05),
            doubleArrayOf(-12890.1287, 0.0519595876, 0.00991679363),
            table = KeplerTables.SATURN
        ),
        Orbit(
            doubleArrayOf(0.3494004848408, 529.6530253765, -0.001241269579698, 0.000238803357865, 1.872618547556e-05),
            doubleArrayOf(0.0484830985, 0.00169091349, 4.25519243e-05, 3.11560691e-05, 3.62531429e-06),
            doubleArrayOf(-11315.4272, -0.0102147466, -0.00209929948),
            table = KeplerTables.JUPITER
        ),
        Orbit(
            doubleArrayOf(
                0.3381730722043, 3340.53494187, 0.0001399762602459, -0.0001204319930643, -2.542257078257e-05, -1.96312862162e-06
            ),
            doubleArrayOf(0.0934019044, 0.000905687144, -8.09088667e-06, -4.73516713e-07, -1.23646211e-08),
            doubleArrayOf(-8127.15529, -0.000171400646, -6.4235004e-06),
            pulls = doubleArrayOf(
                0.215, 0.205, 5621.843, 0.179, -2.291, 2810.921, 0.104, -0.424, 2281.23, 0.065, -2.918, 2942.463
            )
        ),
        Orbit(
            doubleArrayOf(
                6.240047819684, 6283.019681326, -0.0002942623024093, -0.0001125417704444, -3.794141776663e-05, -3.377623900625e-06
            ),
            doubleArrayOf(0.0167073086, -0.000415701173, -9.58298894e-06, 8.60706291e-07, 5.36401062e-08),
            doubleArrayOf(-7033.524, -0.00468843885, -0.000946717622),
            pulls = doubleArrayOf(0.672, 0.433, 77713.765, 0.058, 1.271, 7860.419)
        ),
        Orbit(
            doubleArrayOf(
                0.880003782071, 10213.28463395, 0.002334557972323, 7.211253594279e-05, 3.221394971301e-07, -3.77662843019e-08
            ),
            doubleArrayOf(0.00677189178, -0.000477828123, 9.76716712e-06, 4.97752129e-07, 1.95469347e-08),
            doubleArrayOf(-6192.43816, 0.000410084494, 0.00010507282)
        ),
        Orbit(
            doubleArrayOf(
                3.050747209225, 26087.87541658, 9.969973752327e-06, -4.68447206726e-06, -1.146874493716e-06, -6.702166331218e-08
            ),
            doubleArrayOf(0.205632042, 0.000204130328, -2.84848803e-06, -1.76194393e-07, 4.55657666e-09),
            doubleArrayOf(-4568.9174, -7.14958812e-05, -1.99125881e-05)
        )
    )

    private const val J2000 = 2_451_545.0
    private const val THOUSAND_YEARS = 365_250.0

    /**
     * The first and the last day the orbits were read off: Kepler's own day
     * of Creation, less half a year, and the end of the year 3000. The sky
     * can be wound past both. Out there each ellipse keeps the shape it had
     * at the end and goes on at the pace it had, and what Saturn and Jupiter
     * do to each other dies away over [FADES] days: notes that are nobody's
     * measurement, but in their place and without a jump.
     */
    const val FROM_DAY = KeplerTables.FROM
    const val TO_DAY = 2_816_900.0
    private const val FADES = 4_000.0

    private const val TO_CENTS = 1200.0 / 0.6931471805599453

    private fun poly(a: DoubleArray, x: Double): Double {
        var s = 0.0
        for (i in a.indices.reversed()) s = s * x + a[i]
        return s
    }

    private fun slope(a: DoubleArray, x: Double): Double {
        var s = 0.0
        for (i in a.size - 1 downTo 1) s = s * x + i * a[i]
        return s
    }

    /** The thousands of years from 2000 a day is, as far as the orbits go. */
    private fun within(day: Double): Double = (day.coerceIn(FROM_DAY, TO_DAY) - J2000) / THOUSAND_YEARS

    /** How lopsided the orbit of [voice] is that day. */
    private fun lopsided(voice: Int, day: Double): Double = poly(ORBITS[voice].lopsided, within(day))

    /** The note of [voice] on [day]. */
    fun cents(voice: Int, day: Double): Double {
        if (voice == MOON) return moonCents(day)
        val o = ORBITS[voice]
        val x = within(day)
        val past = (day - J2000) / THOUSAND_YEARS - x
        val e = poly(o.lopsided, x)
        val m = poly(o.anomaly, x) + (if (past == 0.0) 0.0 else slope(o.anomaly, x) * past)
        // Kepler's equation, by Newton's method: five rounds from here
        // settle Mercury's to the last figure.
        var ecc = m + e * sin(m)
        for (k in 0 until 5) ecc -= (ecc - e * sin(ecc) - m) / (1 - e * cos(ecc))
        val near = 1 - e * cos(ecc)
        var c = TO_CENTS * ln(sqrt(1 - e * e) / (near * near)) + poly(o.mean, x)
        for (i in 0 until o.pulls.size / 3) c += o.pulls[3 * i] * sin(o.pulls[3 * i + 2] * x + o.pulls[3 * i + 1])
        if (o.rest != null) c += between(o.rest, day)
        return c
    }

    /** The notes of the six on [day]. */
    fun cents(day: Double, into: DoubleArray = DoubleArray(SIX)): DoubleArray {
        for (i in 0 until SIX) into[i] = cents(i, day)
        return into
    }

    /** What the table says for [day]: a cubic through the four nearest, and nothing long past the ends of it. */
    private fun between(t: ShortArray, day: Double): Double {
        val inside = day.coerceIn(FROM_DAY, TO_DAY)
        val u = (inside - KeplerTables.FROM) / KeplerTables.STEP
        val j = floor(u).toInt().coerceIn(1, t.size - 3)
        val f = u - j
        val c = -f * (f - 1) * (f - 2) / 6 * t[j - 1] + (f + 1) * (f - 1) * (f - 2) / 2 * t[j] -
            (f + 1) * f * (f - 2) / 2 * t[j + 1] + (f + 1) * f * (f - 1) / 6 * t[j + 2]
        val out = (abs(day - inside) / FADES).coerceAtMost(1.0)
        return c * CENTS_A_COUNT * (1 - out * out * (3 - 2 * out))
    }

    private const val CENTS_A_COUNT = 0.02

    /**
     * The note a planet comes to when it goes round too fast for its song to
     * be told from its turning: the mean of its notes over a whole turn. Not
     * the note of its mean speed, for it is longer about being slow: under
     * it by three quarters of a semitone for Mercury, and by a seventh of
     * one at most for the rest.
     */
    fun meanCents(voice: Int, day: Double): Double {
        if (voice == MOON) return MOON_MEAN
        val e = lopsided(voice, day)
        val s = sqrt(1 - e * e)
        return poly(ORBITS[voice].mean, within(day)) + TO_CENTS * (0.5 * ln(1 - e * e) - 2 * (ln((1 + s) / 2) + 1 - s))
    }

    /** How far its song goes above that and below, near enough: half of all of it. */
    fun swingCents(voice: Int, day: Double): Double {
        if (voice == MOON) return MOON_SWING
        val e = lopsided(voice, day)
        return TO_CENTS * ln((1 + e) / (1 - e))
    }

    /** How many days it takes to sing it: once round. */
    fun turnDays(voice: Int): Double =
        if (voice == MOON) 360.0 / MOON_ANOMALY_A_DAY else 2 * PI / ORBITS[voice].anomaly[1] * THOUSAND_YEARS

    // ------------------------------------------------------------- the Moon

    /** The degrees a day by which the Moon's distance from its nearest point goes round. */
    private const val MOON_ANOMALY_A_DAY = 13.064993

    /** The mean of her notes over nineteen years, and how far they go from it. */
    private const val MOON_MEAN = -6150.1
    private const val MOON_SWING = 230.0

    /**
     * The Moon's note: how fast she goes round the Earth, by the first terms
     * of her longitude, and three octaves down, which is among the others.
     * From the Earth and not from the Sun, and so in no chord with them.
     */
    private fun moonCents(day: Double): Double {
        val r = PI / 180
        val t = day - J2000
        val d = (297.85 + MOON_ELONGATION_A_DAY * t) * r
        val a = (134.963 + MOON_ANOMALY_A_DAY * t) * r
        val s = (357.529 + SUN_A_DAY * t) * r
        val rate = 13.176396 + r * (
            6.288774 * MOON_ANOMALY_A_DAY * cos(a) +
                1.274027 * (2 * MOON_ELONGATION_A_DAY - MOON_ANOMALY_A_DAY) * cos(2 * d - a) +
                0.658314 * 2 * MOON_ELONGATION_A_DAY * cos(2 * d) +
                0.213618 * 2 * MOON_ANOMALY_A_DAY * cos(2 * a) -
                0.185116 * SUN_A_DAY * cos(s)
            )
        return TO_CENTS * ln(r * rate) - 3600
    }

    private const val MOON_ELONGATION_A_DAY = 12.190749
    private const val SUN_A_DAY = 0.9856

    // ----------------------------------------------------------- the chords

    private val FIFTH = TO_CENTS * ln(1.5)
    private val MAJOR = doubleArrayOf(0.0, TO_CENTS * ln(1.25), FIFTH)
    private val MINOR = doubleArrayOf(0.0, TO_CENTS * ln(1.2), FIFTH)

    /**
     * How far a voice may be from the chord for it to be one: as far as the
     * worst voice of a piano's is, 7.82 cents. A piano's third is fourteen
     * cents wide of the true one and its fifth two short, and the best that
     * can be done with it leaves two of its voices this far out.
     */
    val PIANO: Double = (400 - MAJOR[1] + FIFTH - 700) / 2

    private fun octave(cents: Double): Double = cents - 1200 * floor(cents / 1200)

    /**
     * The true chord nearest to six notes: how far off the worst of them is
     * from it, what it stands on, and whether it is a minor one. Written
     * over at each [to], for whoever asks many times a second.
     */
    class Tuning {
        var off = 1200.0
            private set
        var root = 0.0
            private set
        var minor = false
            private set

        private val roots = DoubleArray(3 * SIX)

        fun to(notes: DoubleArray): Tuning {
            off = 1200.0
            for (tones in arrayOf(MAJOR, MINOR)) {
                // Where the chord would stand for each voice to be each of its three.
                for (i in 0 until SIX) for (t in 0 until 3) roots[3 * i + t] = octave(notes[i] - tones[t])
                // And the shortest arc of the octave that has one for every voice.
                for (from in roots) {
                    var far = 0.0
                    for (i in 0 until SIX) {
                        val nearest = minOf(octave(roots[3 * i] - from), octave(roots[3 * i + 1] - from), octave(roots[3 * i + 2] - from))
                        if (nearest > far) far = nearest
                        if (far >= 2 * off) break
                    }
                    if (far < 2 * off) {
                        off = far / 2
                        root = octave(from + off)
                        minor = tones === MINOR
                    }
                }
            }
            return this
        }

        /** Which of the twelve notes it stands on, from do. */
        val name: Int get() = (octave(root - DO) / 100 + 0.5).toInt() % 12
    }

    /** Where do is: where Venus, which hardly moves from her note, is a mi, as in Kepler's own staves. */
    const val DO = 628.0

    /** The day the six come nearest to a chord, how near — the worst voice, in cents — and whether it is a minor one. */
    class Chord(val day: Double, val off: Double, val minor: Boolean) {

        /** Which of the twelve notes it stands on, from do: see [Tuning.name]. */
        val note: Int by lazy { Tuning().to(cents(day)).name }
    }

    /**
     * Every time the six are in one chord, as well in tune as a piano's or
     * better, from Kepler's Creation to the year 3000: twenty. Found by
     * going through all of it in JPL's orbits — see `buscar.py`, beside the
     * page. Each lasts between seven hours and thirteen.
     */
    val CHORDS: List<Chord> = listOf(
        Chord(543259.604, 6.24, false), Chord(820793.9967, 6.26, false), Chord(898678.8152, 7.4, false),
        Chord(988943.8727, 6.21, true), Chord(988950.9834, 6.04, true), Chord(1054096.2323, 7.73, false),
        Chord(1283553.1853, 6.64, true), Chord(1361725.233, 3.55, true), Chord(1387531.4788, 6.61, false),
        Chord(1444192.8258, 6.8, false), Chord(1465730.4288, 4.1, false), Chord(1591325.1791, 4.06, false),
        Chord(1613167.22, 5.31, true), Chord(1634726.9483, 5.11, true), Chord(1677887.001, 2.71, false),
        Chord(1929328.823, 7.18, true), Chord(1946633.3096, 5.35, true), Chord(2479192.5428, 7.09, true),
        Chord(2631020.055, 6.21, true), Chord(2811990.7882, 5.05, true)
    )

    /** The first of them after [day], or null past the last. */
    fun nextChord(day: Double): Chord? = CHORDS.firstOrNull { it.day > day }

    /**
     * How many of six voices are in tune together, whichever they are, for
     * somebody who turns them to see how they come. Kepler has threes often
     * enough, fours "scattered over centuries, and fives over tens of
     * thousands of years", and did not know whether the six could ever do
     * it twice. This lets more pass than he did, for it to be seen coming:
     * it has a four one day in sixteen.
     *
     * Written over at each [to], as [Tuning] is.
     */
    class Company {

        /** How well each voice is in it, from nought, for not at all, to one. */
        val share = FloatArray(SIX)

        /** How many there are: fewer than three is nobody. */
        var many = 0
            private set

        private val roots = DoubleArray(3 * SIX)

        /** Among [notes], of those [heard]: a bit for each. */
        fun to(notes: DoubleArray, heard: Int): Company {
            many = 0
            var narrow = 0.0
            var root = 0.0
            var minor = false
            for (tones in arrayOf(MAJOR, MINOR)) {
                for (i in 0 until SIX) for (t in 0 until 3) roots[3 * i + t] = octave(notes[i] - tones[t])
                for (k in roots.indices) {
                    if (heard and (1 shl k / 3) == 0) continue
                    val from = roots[k]
                    // Everybody with a tone from here to as far as it may be.
                    var with = 0
                    var far = 0.0
                    for (i in 0 until SIX) {
                        if (heard and (1 shl i) == 0) continue
                        val nearest = minOf(octave(roots[3 * i] - from), octave(roots[3 * i + 1] - from), octave(roots[3 * i + 2] - from))
                        if (nearest > 2 * LOOSE) continue
                        with++
                        if (nearest > far) far = nearest
                    }
                    if (with > many || with == many && far < narrow) {
                        many = with
                        narrow = far
                        root = octave(from + far / 2)
                        minor = tones === MINOR
                    }
                }
            }
            share.fill(0f)
            if (many < 3) {
                many = 0
                return this
            }
            val tones = if (minor) MINOR else MAJOR
            for (i in 0 until SIX) {
                if (heard and (1 shl i) == 0) continue
                val off = tones.minOf { tone -> octave(notes[i] - root - tone).let { minOf(it, 1200 - it) } }
                val x = ((LOOSE - off) / (LOOSE - PIANO)).coerceIn(0.0, 1.0)
                share[i] = (x * x * (3 - 2 * x)).toFloat()
            }
            return this
        }

        private companion object {

            /** How far off a voice may be to have anything to do with it: half as much again as a piano's worst. */
            const val LOOSE = 12.0
        }
    }

    /** The one of them the six are in on [day], or null: each lasts half a day, more or less. */
    fun chordOn(day: Double): Chord? = CHORDS.firstOrNull { abs(it.day - day) < LASTS / 2 }

    private const val LASTS = 0.6

    // ----------------------------------------------------------- the tables

    /** A table written in base 64, as the numbers of two bytes it is of. The phone's own reader of these is younger than some phones. */
    internal fun shorts(text: String): ShortArray {
        val bytes = ByteArray(text.length / 4 * 3)
        var n = 0
        for (i in text.indices step 4) {
            var four = 0
            for (k in 0 until 4) four = four shl 6 or SIXTY_FOUR.indexOf(text[i + k]).coerceAtLeast(0)
            bytes[n++] = (four shr 16).toByte()
            bytes[n++] = (four shr 8).toByte()
            bytes[n++] = four.toByte()
        }
        val whole = text.trimEnd('=').length * 6 / 16
        return ShortArray(whole) { (bytes[2 * it].toInt() and 0xFF or (bytes[2 * it + 1].toInt() shl 8)).toShort() }
    }

    private const val SIXTY_FOUR = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
}
