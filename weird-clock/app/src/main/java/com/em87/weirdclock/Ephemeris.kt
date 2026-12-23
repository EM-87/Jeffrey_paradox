package com.em87.weirdclock

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The one Sun and the one Moon, as seen from the Earth on a given day.
 *
 * Everything on the face that depends on where the Sun or the Moon is —
 * the terminator on the globe, the shadows of the hands, the hour of
 * sunrise, the phase in the crown, the moonlight on the night side, the
 * elongation the orrery draws — comes through here, from the same two
 * longitudes. It used to come from three places that agreed with each
 * other only around the present day: a sine of the day of the year for
 * the Sun, a count of months from one new moon for the phase, and the
 * orrery's own orbits, in a frame fixed at J2000, for the dial. Wound a
 * thousand years back they were a month apart.
 *
 * The Sun is the Earth's orbit from [Orrery], turned from the frame of
 * J2000 into the equinox of the date by the precession, so that nought
 * degrees is the equinox of that year and not of ours. The Moon is its
 * mean longitude with the thirteen largest of its wanderings, and the
 * eight largest of those that take it north and south of the Sun's road.
 * Held against JPL Horizons at the eclipses of −584, 1715 and 1999, at
 * the new moons of 2026, day by day through three whole years twenty-six
 * centuries apart, and where on the Earth it is overhead through nineteen
 * years, in [EphemerisTest].
 *
 * Longitudes "of date" are measured from the equinox of that date, the
 * way a season is; longitudes "J2000" are what the orrery draws, with
 * every body measured from one fixed line.
 */
object Ephemeris {

    private const val J2000_JD = 2_451_545.0

    /** Julian centuries since J2000, in the time the orbits keep. */
    fun centuries(atMs: Long): Double =
        (AstroCalendar.julianDay(atMs) + timeOfOrbits(atMs) / 86_400.0 - J2000_JD) / 36_525.0

    /**
     * How far ahead of civil time the orbits run, in seconds: ΔT, see
     * [DeltaT]. A minute now and five hours at the eclipse of −584, where
     * without it the Moon stood three degrees from the Sun it was in
     * front of.
     */
    private fun timeOfOrbits(atMs: Long): Double = DeltaT.secondsAt(atMs)

    // ------------------------------------------------- the frame of date

    /**
     * The precession in longitude accumulated since J2000, in degrees:
     * how far the equinox has slid back along the ecliptic. About 1.4° a
     * century, which is a day of season every seventy-two years.
     */
    fun precessionDeg(t: Double): Double =
        (5029.0966 * t + 1.11113 * t * t - 0.000006 * t * t * t) / 3600.0

    /** The mean obliquity of the ecliptic, in degrees, at [t] centuries from J2000. */
    fun obliquityDeg(t: Double): Double =
        23.0 + (26.0 + 21.448 / 60.0) / 60.0 -
            (46.8150 * t + 0.00059 * t * t - 0.001813 * t * t * t) / 3600.0

    /** Light takes a third of a second to arrive: the Sun is seen this far back along its path. */
    private const val ABERRATION_DEG = 0.00569

    // -------------------------------------------------------------- the Sun

    /** The Sun's apparent longitude, from the equinox of the date. */
    fun sunLongitudeOfDate(atMs: Long): Double =
        Orrery.wrap(Orrery.sunLongitude(atMs) + precessionDeg(centuries(atMs)) - ABERRATION_DEG)

    /** The Sun's mean longitude from the equinox of the date: what a clock would say. */
    fun sunMeanLongitudeOfDate(atMs: Long): Double =
        Orrery.wrap(Orrery.meanLongitude(Orrery.Body.EARTH, atMs) + 180.0 + precessionDeg(centuries(atMs)))

    /** The Sun's declination, in degrees. */
    fun sunDeclinationDeg(atMs: Long): Double =
        declinationOf(sunLongitudeOfDate(atMs), obliquityDeg(centuries(atMs)))

    /** The Sun's right ascension, in degrees. */
    fun sunRightAscensionDeg(atMs: Long): Double =
        rightAscensionOf(sunLongitudeOfDate(atMs), obliquityDeg(centuries(atMs)))

    /**
     * The equation of time, in minutes: how far the sundial is ahead of
     * the clock. Positive when the real Sun crosses the meridian before
     * mean noon — early November, by a quarter of an hour — and negative
     * in February.
     */
    fun equationOfTimeMinutes(atMs: Long): Double =
        4.0 * Orrery.wrapSigned(sunMeanLongitudeOfDate(atMs) - sunRightAscensionDeg(atMs))

    /**
     * The last day, up to [day], on which the Sun came to a longitude of
     * the date: nought is the spring equinox, and 270 the December
     * solstice. The day it did, in Greenwich, and not the first to begin
     * after it. Days since 1970.
     *
     * By the sky and not by the calendar, which has slid under it: the
     * solstice that is in December now was in January before 1300 BC.
     */
    fun sunReached(longitudeDeg: Double, day: Int): Int {
        /** How far past it the Sun is as a day begins, all the way round. */
        fun past(d: Int) = Orrery.wrap(sunLongitudeOfDate(d * CivilDays.DAY_MS) - longitudeDeg)
        // As far back as it has come since, going at its average; and from
        // there to the day, for it runs a little fast in winter.
        var at = day - (past(day + 1) / DEGREES_A_DAY).toInt()
        while (past(at) < 180.0) at--
        while (past(at + 1) > 180.0) at++
        return at
    }

    private const val DEGREES_A_DAY = 360.0 / 365.2422

    // ------------------------------------------------------------- the Moon

    /**
     * One of the Moon's wanderings: the sine of so many times the Moon's
     * mean elongation from the Sun, the Sun's mean anomaly, the Moon's, and
     * the Moon's distance from its node, and what it is worth in degrees.
     */
    private class Wandering(val d: Int, val m: Int, val mPrime: Int, val f: Int, val degrees: Double)

    /**
     * Along the ecliptic: every one of more than a fiftieth of a degree,
     * which is the first thirteen rows of Meeus's table 47.A.
     *
     * The first three have names as old as the telescope — the equation of
     * the centre, which is the ellipse; the evection, which is the Sun
     * stretching that ellipse; the variation, which is the Sun speeding the
     * Moon up at new and full. Then the ellipse's second term; the annual
     * equation, for the Moon runs slow while the Earth is near the Sun; and
     * the reduction to the ecliptic, which is the orbit's five degrees of
     * tilt seen flat. With those six the Moon was a third of a degree out
     * on its worst days, and new a quarter of an hour early or late; the
     * seven after them are a seventeenth of a degree each and less, and with
     * them it is a tenth out at the worst, over nineteen years from 2026,
     * from 1800 and from 1000, and a seventh in the years of Thales.
     *
     * Meeus scales the ones with the Sun's anomaly in them by the Earth's
     * eccentricity, which is shrinking. Left out: nineteen years against
     * Horizons read the same to a thousandth of a degree with it and
     * without.
     */
    private val ALONG = arrayOf(
        Wandering(0, 0, 1, 0, 6.288774),
        Wandering(2, 0, -1, 0, 1.274027),
        Wandering(2, 0, 0, 0, 0.658314),
        Wandering(0, 0, 2, 0, 0.213618),
        Wandering(0, 1, 0, 0, -0.185116),
        Wandering(0, 0, 0, 2, -0.114332),
        Wandering(2, 0, -2, 0, 0.058793),
        Wandering(2, -1, -1, 0, 0.057066),
        Wandering(2, 0, 1, 0, 0.053322),
        Wandering(2, -1, 0, 0, 0.045758),
        Wandering(0, 1, -1, 0, -0.040923),
        Wandering(1, 0, 0, 0, -0.034720),
        Wandering(0, 1, 1, 0, -0.030383)
    )

    /**
     * And across it, north of the ecliptic or south: the first eight rows of
     * table 47.B. The first is the tilt of the orbit, five degrees, and the
     * rest are that tilt pulled about by the Sun and seen from an ellipse.
     * With the tilt alone the latitude is eight tenths of a degree out on
     * its worst days; with the eight, a twentieth.
     */
    private val ACROSS = arrayOf(
        Wandering(0, 0, 0, 1, 5.128122),
        Wandering(0, 0, 1, 1, 0.280602),
        Wandering(0, 0, 1, -1, 0.277693),
        Wandering(2, 0, 0, -1, 0.173237),
        Wandering(2, 0, -1, 1, 0.055413),
        Wandering(2, 0, -1, -1, 0.046271),
        Wandering(2, 0, 0, 1, 0.032573),
        Wandering(0, 0, 2, 1, 0.017198)
    )

    /** What [wanderings] come to, in degrees, at [t] centuries from J2000. */
    private fun sumOf(wanderings: Array<Wandering>, t: Double): Double {
        val d = Math.toRadians(
            297.8501921 + 445267.1114034 * t - 0.0018819 * t * t +
                t * t * t / 545868.0 - t * t * t * t / 113065000.0
        )
        val m = Math.toRadians(
            357.5291092 + 35999.0502909 * t - 0.0001536 * t * t + t * t * t / 24490000.0
        )
        val mPrime = Math.toRadians(
            134.9633964 + 477198.8675055 * t + 0.0087414 * t * t +
                t * t * t / 69699.0 - t * t * t * t / 14712000.0
        )
        val f = Math.toRadians(
            93.2720950 + 483202.0175233 * t - 0.0036539 * t * t -
                t * t * t / 3526000.0 + t * t * t * t / 863310000.0
        )
        var sum = 0.0
        for (w in wanderings) sum += w.degrees * sin(w.d * d + w.m * m + w.mPrime * mPrime + w.f * f)
        return sum
    }

    /** The Moon's longitude from the equinox of the date: its mean longitude and its wanderings along the ecliptic. */
    fun moonLongitudeOfDate(atMs: Long): Double =
        Orrery.wrap(moonMeanLongitudeOfDate(atMs) + sumOf(ALONG, centuries(atMs)))

    /** How far north of the ecliptic it stands, in degrees, or south where that is less than nought: five and a third at the most. */
    fun moonLatitudeOfDate(atMs: Long): Double = sumOf(ACROSS, centuries(atMs))

    /** The Moon's mean longitude from the equinox of the date, with none of its wanderings. */
    fun moonMeanLongitudeOfDate(atMs: Long): Double {
        val t = centuries(atMs)
        return Orrery.wrap(
            218.3164477 + 481267.88123421 * t - 0.0015786 * t * t +
                t * t * t / 538841.0 - t * t * t * t / 65194000.0
        )
    }

    /** The Moon's longitude in the orrery's frame, measured from the equinox of J2000. */
    fun moonLongitudeJ2000(atMs: Long): Double =
        Orrery.wrap(moonLongitudeOfDate(atMs) - precessionDeg(centuries(atMs)))

    /** And its mean longitude there, which runs evenly with time. */
    fun moonMeanLongitudeJ2000(atMs: Long): Double =
        Orrery.wrap(moonMeanLongitudeOfDate(atMs) - precessionDeg(centuries(atMs)))

    /**
     * How far through its phases the Moon is: 0 new, 0.25 first quarter,
     * 0.5 full, 0.75 last quarter. The elongation of the Moon from the
     * Sun, and nothing else.
     */
    fun moonPhase(atMs: Long): Double =
        Orrery.wrap(moonLongitudeOfDate(atMs) - sunLongitudeOfDate(atMs)) / 360.0

    /**
     * The Moon's declination, in degrees: how far north it stands, or the
     * latitude of the places it passes over. From twenty-eight degrees and
     * a half one way to as much the other in the years its tilt adds to the
     * Earth's, as in 2025, and from eighteen to eighteen nine years on. It
     * was taken to lie on the ecliptic, and the place under it was up to
     * five degrees out.
     */
    fun moonDeclinationDeg(atMs: Long): Double =
        declinationOf(moonLongitudeOfDate(atMs), obliquityDeg(centuries(atMs)), moonLatitudeOfDate(atMs))

    /** The Moon's right ascension, in degrees. */
    fun moonRightAscensionDeg(atMs: Long): Double =
        rightAscensionOf(moonLongitudeOfDate(atMs), obliquityDeg(centuries(atMs)), moonLatitudeOfDate(atMs))

    // ------------------------------------------------------------- helpers

    /** From the ecliptic to the equator: how far north a body is at this longitude, and at this latitude off the ecliptic if it is not on it. */
    private fun declinationOf(longitudeDeg: Double, obliquityDeg: Double, latitudeDeg: Double = 0.0): Double {
        val lambda = Math.toRadians(longitudeDeg)
        val beta = Math.toRadians(latitudeDeg)
        val eps = Math.toRadians(obliquityDeg)
        return Math.toDegrees(asin((sin(eps) * cos(beta) * sin(lambda) + cos(eps) * sin(beta)).coerceIn(-1.0, 1.0)))
    }

    /** And how far east. */
    private fun rightAscensionOf(longitudeDeg: Double, obliquityDeg: Double, latitudeDeg: Double = 0.0): Double {
        val lambda = Math.toRadians(longitudeDeg)
        val beta = Math.toRadians(latitudeDeg)
        val eps = Math.toRadians(obliquityDeg)
        return Orrery.wrap(Math.toDegrees(atan2(cos(eps) * cos(beta) * sin(lambda) - sin(eps) * sin(beta), cos(beta) * cos(lambda))))
    }
}
