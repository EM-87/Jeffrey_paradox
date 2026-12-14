package com.em87.weirdclock

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where the phone is being looked at, as far as its own light meter, the
 * sun and its network can say: under a roof or under the sky.
 *
 * "…de modo que puedas cambiar plafón o cielo en función de si se está
 * usando la app en interior o exterior." The glass shows a ceiling light
 * indoors and the sky outdoors — see [Glint] — and which it is is read off
 * three things the phone has without asking for anything more: how much
 * light falls on it, which its light sensor says; how much would fall on
 * it out of doors at this hour, which the sun's height at the place it was
 * last found says — see [Whereabouts]; and whether it is on a wireless
 * network, which a phone mostly is only within a wall or two of the box.
 * Nothing on the network is looked for: what else is plugged in at home is
 * not a clock's business.
 *
 * Out of doors, by day, the light is the clear sky's by the Illuminating
 * Engineering Society's model — the sun's straight down the path of its
 * light, 127.5 klx outside the air, e^(−0.21·m) of it through m airmasses
 * of clear air, Kasten and Young's airmass that does not run off to
 * infinity at the horizon; and the sky's own, 0.8 + 15.5·√(sin h) klx on
 * the ground — with the earth a thirtieth nearer the sun in January than in
 * July. Below the horizon, the twilight as it was measured: 800 lx with the
 * sun on the horizon, 3.4 at six degrees down, 0.008 at twelve and 0.0007
 * at eighteen, the starlit night, falling evenly in the logarithm between.
 *
 * Then each of the two is a spread of how bright it might be, in the
 * logarithm, as light is: out of doors, the clear sky's light thinned by
 * cloud or shade to [OUTDOOR_SHARE] of it in the middle — a tenth to all
 * of it, one spread either way — and, by night, the street's lamps
 * besides; indoors, a lit room of [ROOM_LUX] or a dark one of [DARK_LUX],
 * the dark one far likelier by night. Bayes's rule weighs the reading
 * against both, starting from [ON_WIFI] for a phone on a wireless network
 * and [OFF_WIFI] for one that is not — and from [ON_HOME_NETWORK] for one
 * on its own home's, which [Residence] has learnt.
 */
object Surroundings {

    /** The sun's light outside the air, at the earth's mean distance, in lux. */
    const val SUN_LUX = 127_500.0

    /** How much of it clear air takes, per airmass, in the exponent. */
    const val CLEAR_AIR = 0.21

    /** The clear sky's own light on the ground, in lux: so much with the sun on the horizon, and so much more times the root of the sine of its height. */
    const val SKY_LUX = 800.0
    const val SKY_RISE_LUX = 15_500.0

    /** The twilight, measured: the sun's height in degrees, and the light out of doors then, in lux. */
    private val TWILIGHT_DEG = doubleArrayOf(0.0, -6.0, -12.0, -18.0)
    private val TWILIGHT_LUX = doubleArrayOf(800.0, 3.4, 0.008, 0.0007)

    /** How much of the clear sky's light reaches a phone out of doors, in the middle: cloud and shade. */
    const val OUTDOOR_SHARE = 0.35

    /** And by night, the streets' lamps, in lux. */
    const val STREET_LUX = 3.0

    /** How far either way, in the natural logarithm, one spread of the outdoor light reaches, by day and by night. */
    const val OUTDOOR_SPREAD = 1.1
    const val OUTDOOR_NIGHT_SPREAD = 1.6

    /** A lit room and a dark one, in lux, and the spread of each. */
    const val ROOM_LUX = 200.0
    const val ROOM_SPREAD = 1.0
    const val DARK_LUX = 1.0
    const val DARK_SPREAD = 1.5

    /** How likely a room is to be dark, by day and by night. */
    const val DARK_BY_DAY = 0.05
    const val DARK_BY_NIGHT = 0.5

    /** How likely a phone is to be indoors before its light is read: on its home's network, on another wireless one, and on none. */
    const val ON_HOME_NETWORK = 0.98
    const val ON_WIFI = 0.92
    const val OFF_WIFI = 0.6

    /** Below this height of the sun, in degrees, it is night for the lamps and the rooms. */
    const val NIGHT_DEG = -6.0

    /**
     * How many airmasses of air the sun's light comes through at [h]
     * degrees up — Kasten and Young's, 1989, which is the plane-parallel
     * 1/sin h overhead and stays finite, 38, at the horizon.
     */
    fun airmass(h: Double): Double {
        val above = h.coerceAtLeast(0.0)
        return 1.0 / (sin(Math.toRadians(above)) + 0.50572 * (above + 6.07995).pow(-1.6364))
    }

    /**
     * The light on level ground out of doors under a clear sky, in lux,
     * with the sun [h] degrees up — or down — on the [dayOfYear]th day of
     * the year.
     */
    fun clearSky(h: Double, dayOfYear: Int = 172): Double {
        if (h <= 0.0) {
            for (i in 1 until TWILIGHT_DEG.size) {
                if (h >= TWILIGHT_DEG[i]) {
                    val t = (h - TWILIGHT_DEG[i - 1]) / (TWILIGHT_DEG[i] - TWILIGHT_DEG[i - 1])
                    return exp(ln(TWILIGHT_LUX[i - 1]) + t * (ln(TWILIGHT_LUX[i]) - ln(TWILIGHT_LUX[i - 1])))
                }
            }
            return TWILIGHT_LUX.last()
        }
        // A thirtieth nearer the sun at perihelion, on the third of January.
        val near = 1.0 + 0.033 * cos(2.0 * Math.PI * (dayOfYear - 3) / 365.0)
        val s = sin(Math.toRadians(h))
        val direct = SUN_LUX * near * exp(-CLEAR_AIR * airmass(h)) * s
        return direct + SKY_LUX + SKY_RISE_LUX * sqrt(s)
    }

    /** How likely [lux] is, as a reading, from light spread about [middle] lux by [spread] in the logarithm: a density in the logarithm. */
    private fun likely(lux: Double, middle: Double, spread: Double): Double {
        val z = (ln(lux) - ln(middle)) / spread
        return exp(-0.5 * z * z) / spread
    }

    /** How likely a reading of [lux] is out of doors with the sun [h] degrees up. */
    fun outdoorLikelihood(lux: Double, h: Double, dayOfYear: Int = 172): Double {
        val night = h < NIGHT_DEG
        val middle = OUTDOOR_SHARE * clearSky(h, dayOfYear) + if (night) STREET_LUX else 0.0
        return likely(lux, middle, if (night) OUTDOOR_NIGHT_SPREAD else OUTDOOR_SPREAD)
    }

    /** How likely a reading of [lux] is indoors with the sun [h] degrees up. */
    fun indoorLikelihood(lux: Double, h: Double): Double {
        val dark = if (h < NIGHT_DEG) DARK_BY_NIGHT else DARK_BY_DAY
        return (1.0 - dark) * likely(lux, ROOM_LUX, ROOM_SPREAD) + dark * likely(lux, DARK_LUX, DARK_SPREAD)
    }

    /**
     * How likely the phone is to be indoors, nought to one, reading [lux]
     * — or nothing, NaN, with no light sensor — with the sun [h] degrees
     * up, on a wireless network or not, and on its home's or not.
     */
    fun indoors(lux: Double, h: Double, onWifi: Boolean, dayOfYear: Int = 172, home: Boolean = false): Double {
        val prior = if (home) ON_HOME_NETWORK else if (onWifi) ON_WIFI else OFF_WIFI
        if (lux.isNaN() || lux < 0.0) return prior
        // A light meter reads nought in the dark, which the logarithm
        // cannot take: a twentieth of a lux is as dark as a meter tells.
        val reading = lux.coerceAtLeast(0.05)
        val inside = prior * indoorLikelihood(reading, h)
        val outside = (1.0 - prior) * outdoorLikelihood(reading, h, dayOfYear)
        val both = inside + outside
        return if (both <= 0.0 || both.isNaN()) prior else inside / both
    }

    /** The screen's white at a brightness of [level], nought to one, in candelas a square metre: a phone's panel, [SCREEN_LEAST] to [SCREEN_MOST]. */
    fun screenNits(level: Double): Double =
        SCREEN_LEAST + (SCREEN_MOST - SCREEN_LEAST) * level.coerceIn(0.0, 1.0)

    /**
     * A phone's panel at its least and its most, in candelas a square
     * metre: two at the bottom of the slider on an OLED, five hundred at
     * the top, in its everyday range — the brightness setting is linear in
     * the light, the slider that sets it is not.
     */
    const val SCREEN_LEAST = 2.0
    const val SCREEN_MOST = 500.0
}
