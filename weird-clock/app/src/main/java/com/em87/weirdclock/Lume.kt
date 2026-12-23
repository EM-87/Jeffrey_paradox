package com.em87.weirdclock

import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow

/**
 * The luminous paint on the dial at night: how much light it gives, how
 * bright that looks, and how a screen gives it — see [LumePaint] for the
 * paints there are and [LumeCharge] for what light does to the two of them
 * that are charged by it.
 *
 * "Luminiscencia de noche: que brille y se vaya apagando poco a poco, como
 * la pintura de verdad", and then: "que una lectura intensa del sensor de
 * luz del dispositivo vuelva a recargar dicho glow in the dark… que alcance
 * mayor brillo durante apenas unos segundos". The paint is strontium
 * aluminate (Super-LumiNova and its kind). Light lifts its electrons into
 * traps, and the warmth of the room lets them out again one at a time, each
 * giving its light as it falls. The traps are of every depth, and that is
 * the whole of it: the shallow ones give back in seconds what the deep ones
 * keep for days, so it fades by no one time but nearly as a power of it;
 * and under a strong light the shallow ones, which a lamp never fills, are
 * filled too, and it blazes for the seconds they last. One rule for the
 * long fading and for the short blaze, and no second mode.
 *
 * A trap that keeps what it has for τ seconds loses it at the rate 1/τ, and
 * under E lux fills at the rate E over a thousand and over [FULL_S]. There
 * are [TRAPS] of them here, four to a decade of τ from a second to six days,
 * the deeper the fewer, as τ to the minus [SPREAD]. Those two numbers were
 * fitted to what the paint is sold by: six makers' sheets after the test of
 * DIN 67510-1, a thousand lux for five minutes, from a minute in the dark
 * to forty hours — 1506, 194, 63, 28 and 0.3 thousandths of a candela at 1,
 * 10, 30, 60 and 2430 minutes is one of them — which it gives to 5.4 parts
 * in a hundred; and nine coatings lit for twenty minutes, which gave as the
 * light went twenty times what they gave ten minutes later, as this does
 * (Yan and others, 2025). The two agree on how fast it fills.
 *
 * The eye does not see luminance; it sees brightness — see [glow].
 */
object Lume {

    /** How long each trap keeps what light puts in it, in seconds. */
    private val KEEPS_S = DoubleArray(24) { 10.0.pow(it / 4.0) }

    /** How many depths of trap there are. */
    val TRAPS = KEEPS_S.size

    /** How the traps thin out as they get deeper: as how long they keep, to this power. */
    private const val SPREAD = 0.22

    /** How long a thousand lux take to fill a trap by two thirds, in seconds, were nothing lost. */
    private const val FULL_S = 475.0

    private const val CANDELAS = 1456.0

    /** What each trap gives when it is full, in candelas a square metre: such that all of them give 0.69 five minutes after the makers' test, as one of the better paints does. */
    private val GIVES = DoubleArray(KEEPS_S.size) { CANDELAS * KEEPS_S[it].pow(-SPREAD - 1.0) }

    /** The makers' test: this many lux for so many seconds. */
    const val TEST_LUX = 1000.0
    const val TEST_S = 300.0

    /** How full the trap [i] is after [seconds] under [lux], having been [was]. */
    fun after(i: Int, was: Double, lux: Double, seconds: Double): Double {
        val fills = lux / 1000.0 / FULL_S
        val rate = fills + 1.0 / KEEPS_S[i]
        val to = fills / rate
        return to + (was - to) * exp(-rate * seconds)
    }

    /** What the green gives, in candelas a square metre, with its traps as [full] as they are. */
    fun candelas(full: DoubleArray): Double {
        var out = 0.0
        for (i in full.indices) out += full[i] * GIVES[i]
        return out
    }

    /**
     * How bright [candelas] a square metre look, from nought, one being as
     * bright as the paint is drawn at its full colour: what the green gives
     * half a minute after the makers' test. Over one there is more light
     * than the colour, and the rest is seen round it — see [ClockView].
     *
     * A glow in the dark is seen by rods and cones both, and the rods see a
     * blue light [rods] times as strong as the cones do: by the rule the CIE
     * goes by between five candelas and five thousandths (its report 191,
     * of 2010), the light is weighed between the two by how much of it
     * there is. That is why a blue dial that starts dimmer than a green one
     * is the brighter by midnight. And brightness goes as the cube root of
     * it (Stevens' law, for a patch seen dark adapted): a glow that has lost
     * half of itself to the eye in ten minutes still has a seventh at dawn.
     *
     * A screen cannot be as dark as the room, and the paint's own candelas
     * are less than one level of its green an hour into the night, so the
     * paint is drawn as the eye takes it and not as a meter would: this much
     * of the screen's white in the paint's colour, added to the light of
     * what it is painted on as light adds — see [over].
     */
    fun glow(candelas: Double, rods: Double): Float = cbrt(seen(candelas, rods) / FULL_COLOUR).toFloat()

    /** What [glow] is one at. */
    private const val FULL_COLOUR = 3.6

    /** [candelas] of a light the rods see [rods] times as strong, as the eye that is looking at it weighs them. */
    fun seen(candelas: Double, rods: Double): Double {
        val byRods = candelas * rods
        // How much the cones have a say in it: all of it over five candelas
        // and none under five thousandths. Settled to a thousandth within
        // ten goes, for the lights here.
        var cones = 0.5
        var light = 0.0
        repeat(12) {
            light = (cones * candelas + (1.0 - cones) * byRods * RODS_AT_PEAK) / (cones + (1.0 - cones) * RODS_AT_PEAK)
            cones = (0.767 + 0.3334 * log10(light)).coerceIn(0.0, 1.0)
        }
        return light
    }

    /** How the rods see the light the cones see best, against the light they see best themselves. */
    private const val RODS_AT_PEAK = 683.0 / 1699.0

    /** sRGB's curve undone: the light a channel's number [code], 0 to 255, stands for, nought to one. */
    fun light(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    /** And put back: the number, 0 to 255, for a light nought to one. */
    fun code(light: Double): Int {
        val l = light.coerceIn(0.0, 1.0)
        val v = if (l <= 0.0031308) 12.92 * l else 1.055 * l.pow(1.0 / 2.4) - 0.055
        return (v * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }

    /**
     * A pixel of [under] with the paint's light added: [share] of the
     * light [colour] gives at full, in each channel, added to the light
     * that channel had — undone from sRGB, summed and put back, as light
     * adds — and the colour that makes. Where the screen cannot give that
     * much, as much as it can in the paint's colour: the share taken down
     * until the channel nearest its top reaches it, so the paint never
     * turns another colour for want of light.
     */
    fun over(under: Int, share: Double, colour: Int): Int {
        val k = given(under, share, colour)
        var out = 0xFF shl 24
        for (shift in CHANNELS) {
            out = out or (code(light((under shr shift) and 0xFF) + k * light((colour shr shift) and 0xFF)) shl shift)
        }
        return out
    }

    /** How much of [share] the screen can give over a pixel of [under] in [colour]: all of it, or as far as the channel nearest its top goes. */
    fun given(under: Int, share: Double, colour: Int): Double {
        var k = share.coerceAtLeast(0.0)
        for (shift in CHANNELS) {
            k = minOf(k, (1.0 - light((under shr shift) and 0xFF)) / light((colour shr shift) and 0xFF))
        }
        return k
    }

    /**
     * What to add, channel by channel, to a pixel of [under] with [had] of
     * the paint's light on it already for it to have [share]: for the light
     * the paint throws round it, added to whatever it falls on — exact
     * where that is [under]. Never less than nothing: light added never
     * lowers a channel, and sRGB's curve there and back gives every number
     * back.
     */
    fun added(under: Int, share: Double, colour: Int, had: Double = 0.0): Int {
        val from = over(under, had, colour)
        val to = over(under, share, colour)
        var out = 0xFF shl 24
        for (shift in CHANNELS) {
            out = out or ((((to shr shift) and 0xFF) - ((from shr shift) and 0xFF)) shl shift)
        }
        return out
    }

    /**
     * The paint's share of the screen's white in the exhibit, its [glow]
     * now and the screen's white [nits] candelas a square metre: the light
     * it gives upright with the screen at the top of its slider, kept as
     * the screen is turned down — its share growing as the white shrinks —
     * "para conservar esas X candelas mientras pueda"; [over] gives what
     * the screen can of it.
     */
    fun kept(glow: Float, nits: Double): Double = glow * Surroundings.SCREEN_MOST / nits

    /** Where red, green and blue sit in a colour. */
    private val CHANNELS = intArrayOf(16, 8, 0)

    /**
     * How much of its light the dial keeps, the paint aside, with the
     * screen at [level], nought to one: all of it from [DIM_FROM] up,
     * nothing from [DIM_OUT] down, and between them evenly in the
     * logarithm of the level, as the eye takes light. "A brillos bajos
     * (un 10 %, digamos) dimmar la esfera entera (a excepción del glow in
     * the dark)… y debería llegar un punto (digamos 1 %) donde
     * prácticamente solo se vean los puntos."
     */
    fun dialLeft(level: Double): Float {
        if (level >= DIM_FROM) return 1f
        if (level <= DIM_OUT) return 0f
        return (Math.log(level / DIM_OUT) / Math.log(DIM_FROM / DIM_OUT)).toFloat()
    }

    /** The screen's levels the dial starts going down at, and is gone by, leaving the paint. */
    const val DIM_FROM = 0.10
    const val DIM_OUT = 0.01
}
