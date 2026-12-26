package com.em87.weirdclock

/**
 * Moonlight on the dark side of the world, as a rule.
 *
 * The night half of the globe is not all one dark. Where the moon is up
 * the sea and the land are lit by it, enough that a satellite's picture
 * of the night reads two hundred greys brighter on a full moon than on a
 * new one — see [NightLights.residueFloor], which measures exactly that.
 * So the globe wears a veil: a cold blue-grey over the half of the world
 * the moon is above, only where it is also solar night, as strong as the
 * moon is full.
 *
 * No new data: the moon's place comes from the ephemeris the hand shadows
 * and the orrery already use — see [Hemisphere.sublunarPoint] — and its
 * fullness from [SolarTime.moonIllumination]. Pure, so the numbers can be
 * held against the night-light pictures, which is what [MoonlightTest]
 * does.
 */
object Moonlight {

    /**
     * The veil's colour, and how far it goes under a full moon overhead.
     *
     * An eighth, and less than that all round it: moonlight is bright enough
     * to read by and dim enough that the city lights still stand out on top
     * of it, which is the order they are drawn in. It was a fifth, and on the
     * phone a fifth read as haze rather than as light; then fifteen
     * hundredths, and "el velo lunar está un poco fuerte"; then a tenth, the
     * same wherever she was up. Going down with her height as it does now it
     * is less than that tenth taken all over, and more under her.
     */
    const val TINT = 0xFF9FB4D8.toInt()
    const val MAX_ALPHA = 0.12

    /**
     * How much light she gives of a full moon's, for a moon this [lit].
     *
     * Not in proportion to how much of her is. She is far brighter near the
     * full than that says — the dust of her throws the light straight back,
     * and there are no shadows in it then — and a half moon is a tenth of a
     * full one. It was the lit fraction cubed, which is right at the half and
     * at the full and a third too much between: "¿aún queda algún problema con
     * el velo lunar?" That one. Three days from the full the veil still gave
     * six tenths of the full moon's light, and she gives between four and
     * five.
     *
     * Krisciunas and Schaefer's law of her phase, of 1991, which is what
     * astronomers reckon the brightness of a moonlit night by. Held against
     * the satellite's own of thirty-two nights running, from the 23rd of
     * November to the 24th of December of 2026 — see [MoonlightTest], which
     * has what each of them saw.
     */
    fun phase(lit: Double): Double {
        val angle = Math.toDegrees(Math.acos(2.0 * lit.coerceIn(0.0, 1.0) - 1.0))
        return Math.pow(10.0, -0.4 * (0.026 * angle + 4e-9 * angle * angle * angle * angle))
    }

    /**
     * How much of that there is where she stands so high: as the sun's light
     * lies thinner the lower he is, hers does. The sine of her height to the
     * three quarters — the same nights say between seven and nine tenths.
     *
     * It was one wherever she was up, down to six degrees under the horizon,
     * so that half the world was veiled and the other half not, with an edge
     * between; and a light with no more of it under the moon than at the edge
     * of her night is a mist.
     */
    fun up(cosZenith: Double): Double = if (cosZenith <= 0.0) 0.0 else Math.sqrt(cosZenith * Math.sqrt(cosZenith))

    /**
     * How much of the veil there is, out of one, for so much [light] of a full
     * moon's overhead.
     *
     * Not the same share of it as of the light: the veil is laid over the
     * greys of a picture, and a screen gives more light for the second half of
     * a grey than for the first. Over the globe's own night six tenths of the
     * light go with the veil and four with its square, and this is that asked
     * the other way.
     */
    fun alpha(light: Double): Double =
        MAX_ALPHA * (Math.sqrt(EVEN * EVEN + 4.0 * (1.0 - EVEN) * light.coerceIn(0.0, 1.0)) - EVEN) / (2.0 * (1.0 - EVEN))

    private const val EVEN = 0.6

    /**
     * Cloud by night: how many times more of the moon's light its top
     * throws back than the ground the veil is for, and how much of a
     * city's light under it it hides.
     *
     * "De noche siguen sin dibujarse nubes. Para velo lunar debiera no?"
     * Measured off the satellite's picture of the night of the full moon
     * of 26 October — see [NightLightStore] — between sixty north and
     * south: the clear sea's grey at 61, the thickest cloud's at 228,
     * and the same places by the new moon at 7. A hundred and sixty-
     * seven over fifty-four: four times. The ground under the veil is
     * mostly that sea, so cloud wears the veil four times as strong. And
     * nine parts in ten of a city's light gone under the thickest cloud
     * there is.
     *
     * Nothing else of the ground goes: by the new moon a cloud is as dark
     * as the dark under it, and is seen only by the cities it puts out.
     * Drawn first as the night sea's own colour, it laid dark patches on
     * the land, which the globe draws lighter than the sea by night, and
     * a dark band along the dusk, where cloud stands in the sun longer
     * than the ground and is lighter, not darker.
     */
    const val CLOUD_ALBEDO = 4.0
    const val CLOUD_HIDES = 0.9

    /** One pixel of the veil at this [lit] moon, where the moon stands this high. */
    fun pixel(lit: Double, cosZenith: Double): Int = veil(phase(lit), cosZenith)

    /** The same for a moon that gives so much [light], which is [phase]: worked out once for the whole of a picture. */
    fun veil(light: Double, cosZenith: Double): Int {
        val a = Math.round(alpha(light * up(cosZenith)) * 255).toInt().coerceIn(0, 255)
        return (a shl 24) or (TINT and 0x00FFFFFF)
    }

    /**
     * One pixel of the moonlight on the thickest cloud's top, over and
     * above the veil already on the ground under it: laid over a veil of
     * a, a layer of b of the same colour makes a + b(1 − a) of it, so for
     * the cloud to wear [CLOUD_ALBEDO] times the veil in all b is
     * (CLOUD_ALBEDO − 1)·a/(1 − a) — and a thinner cloud, cut to as much
     * of it as there is, wears as much more as it is thick.
     */
    fun topPixel(lit: Double, cosZenith: Double): Int = tops(phase(lit), cosZenith)

    /** The same for a moon that gives so much [light], as [veil] is to [pixel]. */
    fun tops(light: Double, cosZenith: Double): Int {
        val a = alpha(light * up(cosZenith))
        val b = if (a >= 1.0) 1.0 else ((CLOUD_ALBEDO - 1.0) * a / (1.0 - a)).coerceIn(0.0, 1.0)
        return (Math.round(b * 255).toInt().coerceIn(0, 255) shl 24) or (TINT and 0x00FFFFFF)
    }
}
