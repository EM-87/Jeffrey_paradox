package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.cos

/**
 * The two instruments that stood beside a sundial, as arithmetic.
 *
 * A garden dial was rarely alone. The pedestal it stood on carried a
 * weather glass and a thermometer, because the three of them answered the
 * three questions somebody walking outside actually had: what time is it,
 * is it going to rain, and how cold is it. This app has had the first for
 * thirty-four versions and the third quantity has been sitting unread in
 * [Weather.Sky] since the weather arrived.
 *
 * Everything here is a number turned into a position on a scale, kept
 * apart from the drawing for the usual reason: where a needle points is a
 * claim about the weather and can be wrong, and a claim that can be wrong
 * should be measurable without a screen.
 *
 * **The barometer is not a rain forecast** and the words beside its
 * column are not one either. They are what was engraved on English
 * barometers' register plates from about 1700 — a rule of thumb about
 * pressure over the British Isles, wrong at altitude, wrong in the
 * tropics and only ever half right anywhere. They are on this one
 * because they were on that one. What is honest is the column and the
 * number under it.
 */
object WeatherGlass {

    // ------------------------------------------------------- the mercury

    // The glass is a column of mercury, as a sundial's would have been.
    //
    // It was a needle on an arc: an aneroid, which is a sealed metal
    // box and dates from 1844. A garden that had a sundial and a weather
    // glass had Torricelli's, from 1643 — a glass tube standing in a
    // cistern, with the air holding the mercury up and a plate engraved
    // in inches behind its top. Asked for from a phone, as the honest
    // object beside a shadow on a plate.
    //
    // And being mercury, it is not only the pressure that decides where
    // it stands. Warm mercury is lighter, so the air holds up more of
    // it; warm brass is longer, so the scale behind it reads less; and
    // where gravity is weaker the same air holds up more of it again. A
    // real barometer read high on a summer afternoon, and the reason the
    // good ones had a thermometer fixed beside them was to take that
    // off. This one has the thermometer beside it, and stands where a
    // real one would: see [inches].

    /** Hectopascals in an inch of mercury at nought degrees and standard gravity. */
    const val HPA_PER_INCH = 33.8638866667

    /** Standard gravity, which a barometer's inch is defined at. */
    const val STANDARD_GRAVITY = 9.80665

    /** How much mercury grows for every degree, as a share of itself (WMO-No. 8). */
    const val MERCURY_EXPANSION = 1.818e-4

    /** How much a brass scale grows for every degree, as a share of itself (WMO-No. 8). */
    const val BRASS_EXPANSION = 0.184e-4

    /** The temperature an English inch scale was divided true at: 62 °F. */
    const val SCALE_TRUE_C = (62.0 - 32.0) * 5.0 / 9.0

    /**
     * Gravity at sea level at [latitudeDeg], in metres per second per
     * second: the formula the WMO gives for correcting a barometer.
     * 9.7803 on the equator, 9.8322 at a pole.
     */
    fun gravity(latitudeDeg: Double): Double {
        val c = cos(2.0 * Math.toRadians(latitudeDeg))
        return 9.80620 * (1.0 - 0.0026442 * c - 0.0000058 * c * c)
    }

    /**
     * Where the top of the mercury stands against the plate, in the
     * plate's inches, for air at [hPa] — at sea level, which is what the
     * services give and what the plate's words were engraved for — with
     * the instrument at [celsius] and standing at [latitudeDeg].
     *
     * The column the air holds up is [hPa] in standard inches; it is
     * longer by the ratio of standard gravity to the gravity here, and
     * longer again by the mercury's own expansion; and the brass it is
     * read against has grown since 62 °F, so each of its inches is
     * longer and fewer of them are read. At 1013.25 hPa, 20 °C and the
     * latitude of Madrid that is 30.04 inches where the pressure alone
     * says 29.92 — about four hectopascals' worth, which is what a real
     * one read that afternoon too.
     */
    fun inches(hPa: Double, celsius: Double, latitudeDeg: Double): Double {
        val standard = hPa / HPA_PER_INCH
        val column = standard * (STANDARD_GRAVITY / gravity(latitudeDeg)) * (1.0 + MERCURY_EXPANSION * celsius)
        return column / (1.0 + BRASS_EXPANSION * (celsius - SCALE_TRUE_C))
    }

    /**
     * The ends of the plate, in inches: 28 to 31, which is 948 to 1050
     * hPa — near enough every pressure ever measured at sea level outside
     * a hurricane, and what the plates were engraved over.
     */
    const val LOW_INCHES = 28.0
    const val HIGH_INCHES = 31.0

    /**
     * The five words, each at the inch it was engraved at: STORMY at
     * 28½, RAIN at 29, CHANGE at 29½, FAIR at 30 and VERY DRY at 30½.
     */
    val MARKS = listOf(28.5, 29.0, 29.5, 30.0, 30.5)

    /**
     * Which of the five the top of a column at [inches] stands against.
     *
     * The nearest mark, which is how anybody reads a level against
     * words rather than against numbers — not a band, because bands have
     * edges and a column standing exactly at RAIN would otherwise have
     * to be ruled into one side of it.
     *
     * Returns the index into [MARKS], so the caller can look up whichever
     * of the two languages it is drawing in.
     */
    fun legend(inches: Double): Int {
        var best = 0
        for (i in MARKS.indices) {
            if (abs(MARKS[i] - inches) < abs(MARKS[best] - inches)) best = i
        }
        return best
    }

    /**
     * How far up the plate the top of the mercury is: nought at its
     * foot, one at its head.
     *
     * Clamped, and that matters more than it looks. A pressure off the
     * plate is not a reading to be thrown away — 940 hPa is a real thing
     * in a deep Atlantic low — and the honest drawing of it is a column
     * below the plate's last mark, which is what a real one shows too.
     */
    fun rise(inches: Double): Float =
        (((inches - LOW_INCHES) / (HIGH_INCHES - LOW_INCHES)).toFloat()).coerceIn(0f, 1f)

    // --------------------------------------------------- the thermometer

    /**
     * The ends of the thermometer's tube, in degrees Celsius.
     *
     * A garden thermometer's range rather than a laboratory's: cold enough
     * for a hard frost anywhere this app is likely to be standing, hot
     * enough for a bad August in Seville, and no wider — a tube marked to
     * a hundred spends its whole life with the column in the bottom third.
     */
    const val LOW_C = -20.0
    const val HIGH_C = 50.0

    /** How full the tube is: nought at the bulb, one at the top mark. */
    fun column(celsius: Double): Float =
        (((celsius - LOW_C) / (HIGH_C - LOW_C)).toFloat()).coerceIn(0f, 1f)

    /**
     * Where the ticks go up the tube, as fractions of it.
     *
     * Every ten degrees, which on this range is eight marks. Worked out
     * rather than listed so the range and the marks cannot drift apart.
     */
    fun ticks(everyC: Double = 10.0): List<Float> {
        val out = ArrayList<Float>()
        var c = Math.ceil(LOW_C / everyC) * everyC
        while (c <= HIGH_C + 1e-9) {
            out += column(c)
            c += everyC
        }
        return out
    }

    /**
     * Whether either instrument has anything to show.
     *
     * Both are drawn or neither is. One brass instrument on a pedestal
     * with an empty bracket beside it reads as a broken pedestal, and the
     * two quantities come from the same three services in the same
     * request — so the case where exactly one is missing is a service
     * answering half a question, not a thermometer that has fallen off.
     */
    fun readable(sky: Weather.Sky): Boolean =
        sky.pressureHpa.value != null && sky.temperatureC.value != null

    /**
     * How faint to draw them, out of 255.
     *
     * The same rule the sky token follows: a reading no second service
     * confirmed is shown, because a lone reading is what is left on the
     * day the others are down, and shown faintly, because a number nobody
     * has checked is not the same object as one two services measured.
     */
    fun ink(sky: Weather.Sky): Int =
        if (sky.pressureHpa.trust == Weather.Trust.AGREED &&
            sky.temperatureC.trust == Weather.Trust.AGREED
        ) SURE else UNSURE

    const val SURE = 200
    const val UNSURE = 105
}
