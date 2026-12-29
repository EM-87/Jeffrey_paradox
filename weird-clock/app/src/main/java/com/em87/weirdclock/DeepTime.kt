package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Time past either end of the sky's calendar: back from its first year to
 * the beginning of the universe, and on from its last to where there is
 * nothing left to tell the time by.
 *
 * "Es una locura, pero estaría bien incluir tiempo prehistórico en el
 * orrery, es decir, llegar hasta el nacimiento del universo; pasada la
 * prehistoria necesitaríamos una progresión logarítmica, ya que pasamos a
 * mover millones de años." The arrows go by centuries as far as there is a
 * calendar. Past it they go by what happened, and where the sky stands is a
 * number: nought is the calendar, and from there every whole one is one of
 * [Station], down to minus [PAST] going back and up to [FUTURE] going on.
 * Between two of them the years grow by the same share in every like stretch
 * of the way, so that one step goes from three hundred thousand years to
 * sixty-six million and there is no leap in it.
 *
 * And round: on from the last, which is black, is the first, which is white.
 *
 * Pure: what happened when, how that is counted, and what there was of the
 * sky to be seen then. What it looks like is [DeepDial]'s.
 */
internal object DeepTime {

    /** What the years of a moment are counted from: the beginning of everything, or now, back or on. */
    enum class Count { AFTER, AGO, AHEAD }

    /**
     * What is told of, in the order it happened: when, as far as anybody has
     * worked out, to how many [figures], and the [body] of the dial it
     * happened to, if it was to one, [struck] if something fell on it.
     *
     * The words are in the strings, and so is who says so of what is argued
     * about. The dates: Planck's for the beginning and the first light;
     * MoM-z14 for the galaxies; Helmi and others, 2018, for the one that was
     * swallowed; the oldest solids in meteorites for the Sun; the Moon's by
     * its melted crust; the stromatolites of the Dresser Formation; Kempf and
     * others against Hyodo and others for the rings; Jebel Irhoud; Schröder
     * and Smith, 2008, for how the Sun ends; Sawala and others, 2024, for
     * Andromeda; Adams and Laughlin, 1997, for all that comes after.
     */
    enum class Station(
        val years: Double,
        val counted: Count,
        val figures: Int = 2,
        val body: Orrery.Body? = null,
        val struck: Boolean = false
    ) {
        BEGINNING(AGE, Count.AGO, 3),
        FIRST_LIGHT(380_000.0, Count.AFTER),
        FIRST_GALAXIES(280e6, Count.AFTER),
        SWALLOWED(10e9, Count.AGO),
        SUN(4.57e9, Count.AGO, 3),
        MOON(4.51e9, Count.AGO, 3, Orrery.Body.EARTH, struck = true),
        URANUS(4.5e9, Count.AGO, 2, Orrery.Body.URANUS, struck = true),
        HELLAS(4.0e9, Count.AGO, 2, Orrery.Body.MARS, struck = true),
        CALORIS(3.9e9, Count.AGO, 2, Orrery.Body.MERCURY, struck = true),
        LIFE(3.48e9, Count.AGO, 3, Orrery.Body.EARTH),
        OXYGEN(2.4e9, Count.AGO, 2, Orrery.Body.EARTH),
        VREDEFORT(2.02e9, Count.AGO, 3, Orrery.Body.EARTH, struck = true),
        ANIMALS(539e6, Count.AGO, 3, Orrery.Body.EARTH),
        RINGS(400e6, Count.AGO, 2, Orrery.Body.SATURN),
        CHICXULUB(66e6, Count.AGO, 2, Orrery.Body.EARTH, struck = true),
        PEOPLE(300_000.0, Count.AGO, 2, Orrery.Body.EARTH),
        ARIZONA(50_000.0, Count.AGO, 2, Orrery.Body.EARTH, struck = true),
        TEMPLE(11_600.0, Count.AGO, 3, Orrery.Body.EARTH),

        VEGA(12_000.0, Count.AHEAD),
        GLIESE(1.29e6, Count.AHEAD, 3),
        PHOBOS(30e6, Count.AHEAD, 2, Orrery.Body.MARS),
        ECLIPSE(600e6, Count.AHEAD),
        SEAS(1e9, Count.AHEAD, 2, Orrery.Body.EARTH),
        GIANT(7.59e9, Count.AHEAD, 3),
        DWARF(7.7e9, Count.AHEAD),
        ANDROMEDA(10e9, Count.AHEAD),
        LAST_STAR(1e14, Count.AHEAD),
        MATTER(1e37, Count.AHEAD),
        LAST_HOLE(1e100, Count.AHEAD),
        DARK(Double.POSITIVE_INFINITY, Count.AHEAD);

        /** Which whole number it is. */
        val place: Int get() = if (ordinal < PAST) ordinal - PAST else ordinal - PAST + 1

        /** And as how many years ago, for the ones counted from the beginning. */
        internal val ago: Double get() = if (counted == Count.AFTER) AGE - years else years
    }

    /** How old everything is: 13.8 thousand million years. */
    const val AGE = 13.8e9

    /** How many there are to be told of on either side of the calendar. */
    const val PAST = 18
    const val FUTURE = 12

    /** And once round, the calendar one of them and one step from the last to the first. */
    const val ROUND = PAST + FUTURE + 1

    /** What is told of at [place], which is nothing at the calendar's. */
    fun at(place: Int): Station? = when {
        place == 0 || place < -PAST || place > FUTURE -> null
        place < 0 -> Station.entries[place + PAST]
        else -> Station.entries[place + PAST - 1]
    }

    /** The one nearest to [s], if it is one and not the calendar. */
    fun nearest(s: Double): Station? = at(wrapped(s.roundToPlace()).toInt())

    private fun Double.roundToPlace(): Double = floor(this + 0.5)

    /** [s] as the numbers go, however many times round it is: from the first of them to a step past the last. */
    fun wrapped(s: Double): Double {
        val r = (s + PAST) % ROUND
        return (if (r < 0) r + ROUND else r) - PAST
    }

    // ------------------------------------------------------------ the clock

    /** So many years, counted from there, known to so many figures. */
    data class Reading(val years: Double, val counted: Count, val figures: Int)

    /**
     * What the time is at [s]: a station's own at a station, and between two
     * of them as far along in the same shares. Null where the calendar says
     * it, and from the last of them on, where nothing does.
     */
    fun reading(s: Double): Reading? {
        val at = wrapped(s)
        if (at == 0.0 || at >= FUTURE) return null
        val below = floor(at).toInt()
        val along = at - below
        val from = at(below)
        if (along == 0.0 && from != null) return Reading(from.years, from.counted, from.figures)
        val to = at(below + 1)
        return when {
            // The calendar's own end on one side.
            from == null -> Reading(shares(CALENDAR_ENDS, to!!.years, along), Count.AHEAD, 2)
            to == null -> Reading(shares(from.years, CALENDAR_BEGINS, along), Count.AGO, 2)
            // From the beginning, which is no number of years after itself:
            // from the first moment there is any telling of.
            from == Station.BEGINNING -> Reading(shares(FIRST_MOMENT, to.years, along), Count.AFTER, 2)
            to == Station.DARK -> Reading(10.0.pow(100.0 + 200.0 * along), Count.AHEAD, 2)
            from.counted == Count.AFTER && to.counted == Count.AFTER ->
                Reading(shares(from.years, to.years, along), Count.AFTER, 2)
            from.counted == Count.AHEAD -> Reading(shares(from.years, to.years, along), Count.AHEAD, 2)
            else -> Reading(shares(from.ago, to.ago, along), Count.AGO, 2)
        }
    }

    /** From [a] to [b], as far [along], by equal shares: the middle of one and a hundred is ten. */
    private fun shares(a: Double, b: Double, along: Double): Double = a * (b / a).pow(along)

    /** Where the calendar begins and ends, in years from the one this was written in: it is only for what goes by on the way. */
    private const val CALENDAR_BEGINS = 6_000.0
    private const val CALENDAR_ENDS = 7_900.0

    /** Planck's time, in years: before it no theory there is has a word to say. */
    private const val FIRST_MOMENT = 1.7e-51

    /** What so many years are said in. */
    enum class Measure { YEARS, MILLION, BILLION, TRILLION, POWER, DAYS, HOURS, MINUTES, SECONDS, INSTANT }

    /** A number and what it is of: sixty-six, of millions of years. */
    data class Amount(val number: Double, val of: Measure)

    /** [years] as it is said aloud, to [figures] of them. */
    fun amount(years: Double, figures: Int): Amount {
        val y = rounded(years, figures)
        if (y >= 1.0) return when {
            y >= 1e15 -> Amount(floor(log10(y) + 0.5), Measure.POWER)
            y >= 1e12 -> Amount(rounded(y / 1e12, figures), Measure.TRILLION)
            y >= 1e9 -> Amount(rounded(y / 1e9, figures), Measure.BILLION)
            y >= 1e6 -> Amount(rounded(y / 1e6, figures), Measure.MILLION)
            else -> Amount(y, Measure.YEARS)
        }
        val seconds = years * SECONDS_A_YEAR
        return when {
            seconds >= 2 * 86_400.0 -> Amount(floor(seconds / 86_400.0), Measure.DAYS)
            seconds >= 2 * 3_600.0 -> Amount(floor(seconds / 3_600.0), Measure.HOURS)
            seconds >= 2 * 60.0 -> Amount(floor(seconds / 60.0), Measure.MINUTES)
            seconds >= 1.0 -> Amount(floor(seconds), Measure.SECONDS)
            else -> Amount(floor(log10(seconds)), Measure.INSTANT)
        }
    }

    private const val SECONDS_A_YEAR = 365.25 * 86_400.0

    /** [x] to so many [figures]. */
    internal fun rounded(x: Double, figures: Int): Double {
        if (x <= 0.0 || x.isInfinite()) return x
        val unit = 10.0.pow(floor(log10(x)) - (figures - 1))
        val whole = floor(x / unit + 0.5)
        // Multiplied by a tenth it is not the number anybody would write.
        return if (unit >= 1.0) whole * unit else whole / (1.0 / unit).let { floor(it + 0.5) }
    }

    // -------------------------------------------------------------- the rail

    /**
     * Where on the ring round the sky [s] is, in degrees on from the top:
     * the calendar at the top, the past down the left of it and the future
     * down the right, as the arrows are, and the last of one beside the first
     * of the other at the bottom.
     */
    fun angleOf(s: Double): Double {
        val at = wrapped(s)
        return when {
            at <= 0.0 -> at * A_PAST_STEP
            at <= FUTURE + 0.5 -> at * A_FUTURE_STEP
            else -> (at - ROUND) * A_PAST_STEP
        }
    }

    /** And which place is at so many degrees on from the top. */
    fun placeAt(degrees: Double): Double {
        val a = degrees - 360.0 * floor((degrees + 180.0) / 360.0)
        return if (a < 0) wrapped(a / A_PAST_STEP) else a / A_FUTURE_STEP
    }

    private const val A_PAST_STEP = 180.0 / (PAST + 0.5)
    private const val A_FUTURE_STEP = 180.0 / (FUTURE + 0.5)

    // ------------------------------------------------- what there was to see

    /** How far along the way from [a] to [b] is [s], set off and arriving gently: nought before the first, one after the second. */
    internal fun over(s: Double, a: Double, b: Double): Double {
        val x = ((s - a) / (b - a)).coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }

    /** How much of the calendar's own sky is left at [s], the rest being this one's. */
    fun calendarShare(s: Double): Double = 1.0 - over(abs(wrapped(s).let { if (it > FUTURE) ROUND - it else it }), 0.0, 0.8)

    /**
     * The fog of the beginning, and how hot it was, from the three thousand
     * degrees at which it cleared, nought, to whatever the beginning was,
     * which is one: there is nothing but it until light goes free, and then
     * it is gone.
     */
    fun fog(s: Double): Double = wrapped(s).let { if (it > FUTURE) 0.0 else 1.0 - over(it, FOG_GOES, FOG_GOES + 0.45) }

    fun heat(s: Double): Double = over(-wrapped(s).coerceAtMost(0.0), -FOG_GOES, PAST.toDouble() - 0.1)

    private const val FOG_GOES = -17.0

    /** Out of the last dark, the first white: how far over the seam between them it has got. */
    fun begun(s: Double): Double = wrapped(s).let { if (it > FUTURE) over(it, FUTURE + 0.35, FUTURE + 1.0) else 0.0 }

    /** How many of the stars are out: the first of them when the first galaxies are, and the last by the last star's. */
    fun stars(s: Double): Double {
        val at = wrapped(s)
        return over(at, -16.6, -15.4) * (1.0 - over(at, 8.25, 9.0)) * over(abs(at), 0.0, 0.8)
    }

    /** How red they have gone, the blue ones being the first to go out. */
    fun redness(s: Double): Double = over(wrapped(s), 7.8, 8.7)

    /** Our galaxy, seen from outside; and how near, from the distance to being in it. */
    fun galaxy(s: Double): Double = wrapped(s).let { over(it, -15.9, -15.2) * (1.0 - over(it, -14.75, -14.3)) }

    fun galaxyNearness(s: Double): Double = over(wrapped(s), -14.95, -14.3)

    /** The cloud that falls in on itself and is a disc and then planets. */
    fun disc(s: Double): Double = wrapped(s).let { over(it, -14.7, -14.05) * (1.0 - over(it, -13.95, -12.9)) }

    /**
     * How much there is of [body] at [s], from none to all of it: Jupiter
     * the first and the small ones by the fire the last, each swept up from
     * the disc; the Moon since the Earth was struck. At the other end the
     * giant Sun takes the nearest three, one after another, and the rest
     * come undone if what they are made of does.
     */
    fun thereIs(body: Orrery.Body, s: Double): Double {
        val at = wrapped(s)
        val made = when (body) {
            Orrery.Body.JUPITER -> over(at, -13.98, -13.75)
            Orrery.Body.SATURN -> over(at, -13.85, -13.6)
            Orrery.Body.URANUS, Orrery.Body.NEPTUNE -> over(at, -13.7, -13.4)
            Orrery.Body.MOON -> over(at, -13.0, -12.75)
            else -> over(at, -13.5, -13.15)
        }
        val swallowed = when (body) {
            Orrery.Body.MERCURY -> over(at, 5.45, 5.55)
            Orrery.Body.VENUS -> over(at, 5.65, 5.75)
            Orrery.Body.EARTH, Orrery.Body.MOON -> over(at, 5.88, 5.98)
            else -> over(at, 10.0, 10.12)
        }
        return made * (1.0 - swallowed)
    }

    /** How far out the Moon goes round, against how far today: it was thrown up near and has been moving away since. */
    fun moonOut(s: Double): Double = wrapped(s).let { 0.76 + 0.24 * over(it, -13.0, -5.0) + 0.16 * over(it, 2.0, 5.0) }

    /** How much of Saturn's rings there is, less where it is argued whether there were any. */
    fun rings(s: Double): Double = wrapped(s).let { 0.32 + 0.68 * over(it, -5.0, -4.6) }

    /** How wide the Sun is, against how wide today: a cloud's heart, a star, a giant as wide as the ring of the Earth, and what is left. */
    fun sunSize(s: Double): Double {
        val at = wrapped(s)
        val young = 1.0 + 0.7 * (1.0 - over(at, -14.2, -13.2)) - 0.1 * (1.0 - over(at, -13.0, 0.0))
        val old = young + (GIANT - 1.0) * over(at, 5.1, 6.0)
        return old + (LEFT - old) * over(at, 6.05, 6.45)
    }

    /** Whether it is lit at all, and what it still gives: nothing before it was made, and less and less once it has gone out. */
    fun sunLight(s: Double): Double {
        val at = wrapped(s)
        return over(at, -14.35, -14.0) * (1.0 - 0.45 * over(at, 7.0, 8.0) - 0.55 * over(at, 8.0, 8.9))
    }

    /** How red it is: the heart of a cloud, and a giant; and how white, what it leaves. */
    fun sunRed(s: Double): Double = wrapped(s).let { maxOf(1.0 - over(it, -14.1, -13.3), over(it, 5.1, 5.9) * (1.0 - over(it, 6.05, 6.3))) }

    fun sunWhite(s: Double): Double = wrapped(s).let { over(it, 6.05, 6.35) * (1.0 - 0.6 * over(it, 7.5, 8.5)) }

    /** What it lets go of: how far out that has got, and how much of it can still be seen. */
    fun veil(s: Double): Double = over(wrapped(s), 6.05, 7.5)

    fun veilShows(s: Double): Double = wrapped(s).let { over(it, 6.05, 6.35) * (1.0 - over(it, 6.9, 7.5)) }

    /** How much further out those that are left go round, the Sun weighing half of what it did. */
    fun spread(s: Double): Double = 1.0 + 0.13 * over(wrapped(s), 5.6, 6.8)

    /** Andromeda, over the whole sky or gone by it. */
    fun andromeda(s: Double): Double = wrapped(s).let { over(it, 7.2, 8.0) * (1.0 - over(it, 8.1, 8.8)) }

    /** How far the planets that are left have come loose: one star or another goes by near enough, if it is given long enough. */
    fun adrift(s: Double): Double = over(wrapped(s), 9.15, 9.8)

    /** How much light there still is to see them by, their own Sun having gone out. */
    fun daylight(s: Double): Double = 1.0 - 0.6 * over(wrapped(s), 8.0, 8.9)

    /** The last star of all, once the others are out. */
    fun lastStar(s: Double): Double = wrapped(s).let { over(it, 8.5, 8.85) * (1.0 - over(it, 9.0, 9.12)) }

    /** The last black hole, while there is one; and the flash it goes in. */
    fun hole(s: Double): Double = wrapped(s).let { over(it, 10.2, 10.7) * (1.0 - over(it, 11.0, 11.08)) }

    fun flash(s: Double): Double = wrapped(s).let { over(it, 11.0, 11.05) * (1.0 - over(it, 11.05, 11.4)) }

    /** How big it is, against its biggest: they give back what they weigh, and go quicker the less is left. */
    fun holeSize(s: Double): Double = 1.0 - 0.7 * over(wrapped(s), 10.5, 11.0).pow(2.0)

    /**
     * What the Earth is made of to look at: melted rock, a brown haze, blue
     * seas, how green its land is, how white it is with ice, how much steam,
     * and how bare. Each from nought to one.
     */
    fun molten(s: Double): Double = 1.0 - over(wrapped(s), -12.95, -12.0)
    fun haze(s: Double): Double = 1.0 - over(wrapped(s), -8.35, -7.75)
    fun green(s: Double): Double = over(wrapped(s), -5.75, -5.2) * (1.0 - over(wrapped(s), 4.0, 4.6))
    fun steam(s: Double): Double = wrapped(s).let { over(it, 4.55, 5.0) * (1.0 - over(it, 5.1, 5.4)) }
    fun bare(s: Double): Double = over(wrapped(s), 5.05, 5.4)

    /**
     * The ice on it: today's caps; the last ice age, further down; and, gone
     * by between the first animals and the great crater, the two times all of
     * it was frozen over, or nearly, 720 and 640 million years ago.
     */
    fun ice(s: Double): Double {
        val at = wrapped(s)
        val today = 0.16
        val ages = 0.22 * over(at, -3.6, -3.0) * (1.0 - over(at, -1.25, -0.95))
        val snowball = 0.84 * (1.0 - over(abs(at + 6.17), 0.03, 0.1))
        val none = over(at, 3.6, 4.4)
        return (today * over(at, -8.0, -7.0) * (1.0 - none) + ages + snowball).coerceIn(0.0, 1.0)
    }

    /**
     * How far round the planets are from where the calendar left them, in
     * turns of the Earth. Nobody can say where they were: a few tens of
     * millions of years and the sums tell no more than a coin. So they are
     * wherever going round has them, one turn or so a station.
     */
    fun turns(s: Double): Double = wrapped(s).let { if (it > FUTURE) it - ROUND else it } * TURNS

    private const val TURNS = 1.27

    // -------------------------------------------------------- going about it

    /** How long it takes to go so many stations: a second and a half for one, and no more than three and a half for all. */
    fun journeyMs(stations: Double): Double = (900.0 + 600.0 * stations.pow(0.5)).coerceAtMost(3_500.0)

    /** How fast an arrow held goes by them, in stations a second: slower at each, for its name to be read. */
    fun pace(s: Double, heldMs: Double): Double {
        val between = sin(PI * s)
        return MOST_A_SECOND * (AT_ONE + (1.0 - AT_ONE) * between * between) * over(heldMs, -150.0, 500.0)
    }

    private const val MOST_A_SECOND = 2.1
    private const val AT_ONE = 0.32

    /** Where it stops for whoever lets go at [s], going [way]: the next one, or the last if it is hardly past. */
    fun stopAt(s: Double, way: Int): Double {
        val last = if (way > 0) floor(s) else ceil(s)
        return if (abs(s - last) < HARDLY) last else last + way
    }

    private const val HARDLY = 0.2

    /** How near [s] is to one of them, or to the calendar: one at it, nought halfway to the next. */
    fun nearness(s: Double): Double = 1.0 - over(abs(s - s.roundToInt()), 0.12, 0.46)

    /** How wide the Sun gets, against today's, on this dial, and how wide what is left of it is. */
    internal const val GIANT = 6.9
    internal const val LEFT = 0.3
}
