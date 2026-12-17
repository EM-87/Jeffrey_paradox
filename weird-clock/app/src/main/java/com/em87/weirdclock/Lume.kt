package com.em87.weirdclock

/**
 * Luminous paint, as on a diver's watch, for the dial at night.
 *
 * "Luminiscencia de noche: que brille y se vaya apagando poco a poco, como
 * la pintura de verdad." The paint is strontium aluminate (Super-LumiNova
 * and its kind): charged by the light of the day, it gives the light back
 * in the dark, bright at first and then less and less all night — not
 * exponentially, as a single excited state would, but nearly as a power of
 * the time, because the charge is held in traps of every depth and the
 * shallow ones empty first: L(t) = L₀·(1 + t/[TAU_MS])^(−[POWER]), with τ
 * a minute and a half and the power 1.1 — the shape such afterglows are
 * found to have, a power a little over one, and the shape of one measured
 * by DIN 67510-1 (Honeywell's Lumilux SN-F25: 0.690, 0.350 and 0.050
 * cd/m² at five, ten and sixty minutes) to within a tenth. By it the paint
 * gives at ten minutes a fifth of what it gave at the first, and at the
 * hour a thirtieth.
 *
 * The eye does not see luminance; it sees brightness, which in the dark
 * goes roughly as its cube root (Stevens' law for a patch seen dark
 * adapted, exponent a third): a glow that has lost half of itself to the
 * eye in the first ten minutes, a quarter is left after an hour, and still
 * a tenth at dawn. A screen cannot be as dark as the room — the paint's
 * own candelas, a twentieth of one an hour into the night, are less than
 * one level of a screen's green and less than an LCD gives for its black —
 * so the paint is drawn as the eye takes it and not as a photometer would:
 * its light that share of the screen's white, [glow], in its colour, added
 * to the light of what it is painted on as light adds — see [over].
 */
object Lume {

    /** The colour the paint glows: the green of its emission near 520 nm. */
    const val COLOUR = 0xFF8CFF7A.toInt()

    /** The afterglow's time constant, and the power it falls by. */
    const val TAU_MS = 90_000.0
    const val POWER = 1.1

    /** Stevens' exponent for brightness, seen dark adapted. */
    const val SEEN = 1.0 / 3.0

    /** The luminance [ms] after the light went, as a share of what it was. */
    fun luminance(ms: Long): Double = Math.pow(1.0 + maxOf(0L, ms) / TAU_MS, -POWER)

    /** And how bright that looks, from one at the start towards nought. */
    fun glow(ms: Long): Float = Math.pow(luminance(ms), SEEN).toFloat()

    /** sRGB's curve undone: the light a channel's number [code], 0 to 255, stands for, nought to one. */
    fun light(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    /** And put back: the number, 0 to 255, for a light nought to one. */
    fun code(light: Double): Int {
        val l = light.coerceIn(0.0, 1.0)
        val v = if (l <= 0.0031308) 12.92 * l else 1.055 * Math.pow(l, 1.0 / 2.4) - 0.055
        return (v * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }

    /**
     * A pixel of [under] with the paint's light added: [share] of the
     * light the paint's own colour gives at full, in each channel, added
     * to the light that channel had — undone from sRGB, summed and put
     * back, as light adds — and the colour that makes. Where the screen
     * cannot give that much, as much as it can in the paint's colour: the
     * share taken down until the channel nearest its top reaches it, so
     * the paint never turns another colour for want of light.
     */
    fun over(under: Int, share: Double): Int {
        val k = given(under, share)
        var out = 0xFF shl 24
        for (shift in CHANNELS) {
            out = out or (code(light((under shr shift) and 0xFF) + k * light((COLOUR shr shift) and 0xFF)) shl shift)
        }
        return out
    }

    /** How much of [share] the screen can give over a pixel of [under] in the paint's colour: all of it, or as far as the channel nearest its top goes. */
    fun given(under: Int, share: Double): Double {
        var k = share.coerceAtLeast(0.0)
        for (shift in CHANNELS) {
            k = minOf(k, (1.0 - light((under shr shift) and 0xFF)) / light((COLOUR shr shift) and 0xFF))
        }
        return k
    }

    /**
     * What to add, channel by channel, to a pixel of [under] for it to
     * become [over] it with [share] of the paint: for the light the paint
     * throws round it, added to whatever it falls on — exact where that is
     * [under]. Never less than nothing: light added never lowers a
     * channel, and sRGB's curve there and back gives every number back.
     */
    fun added(under: Int, share: Double): Int {
        val to = over(under, share)
        var out = 0xFF shl 24
        for (shift in CHANNELS) {
            out = out or ((((to shr shift) and 0xFF) - ((under shr shift) and 0xFF)) shl shift)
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
