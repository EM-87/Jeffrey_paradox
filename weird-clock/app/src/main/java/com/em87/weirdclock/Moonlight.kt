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
     * The veil's colour and how far it goes at the full.
     *
     * A tenth at most: moonlight is bright enough to read by and dim
     * enough that the city lights still stand out on top of it, which is
     * the order they are drawn in. It was a fifth, and on the phone a
     * fifth read as haze rather than as light; then fifteen hundredths,
     * and "el velo lunar está un poco fuerte". The cube below is the
     * moon's and is kept: only how far the full moon goes comes down.
     */
    const val TINT = 0xFF9FB4D8.toInt()
    const val MAX_ALPHA = 0.10

    /**
     * How the veil grows with the moon: the lit fraction cubed.
     *
     * Not in proportion to the fraction. The moon is far brighter near
     * the full than its lit fraction says — the opposition effect, the
     * dust of its surface throwing light straight back — and the
     * photometry puts a quarter moon at about a tenth of a full one. The
     * satellite's pictures agree: over unlit sea and land the waning
     * half-moon of the 2nd of November read fifteen per cent of the way
     * from the new moon's grey to the full moon's. The cube gives
     * twelve and a half; the square would give twenty-five and the
     * straight line fifty, and [MoonlightTest] holds the curve to the
     * pictures.
     */
    const val EXPONENT = 3.0

    /** How much of the veil there is, out of one, for a moon this [lit]. */
    fun alpha(lit: Double): Double =
        (MAX_ALPHA * Math.pow(lit.coerceIn(0.0, 1.0), EXPONENT)).coerceIn(0.0, MAX_ALPHA)

    /**
     * Where the moon is up, softly: nought with the moon well down, one
     * with it well up, and the same few degrees of twilight between as
     * the sun's terminator has — see [HemisphereView.DAWN].
     */
    const val RISE = 0.03
    const val SET = -0.10

    fun up(cosZenith: Double): Double = ((cosZenith - SET) / (RISE - SET)).coerceIn(0.0, 1.0)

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
    fun pixel(lit: Double, cosZenith: Double): Int = veil(alpha(lit), cosZenith)

    /** The same for a moon this [strength], which is [alpha]: one number, and a power, for the whole of a picture. */
    fun veil(strength: Double, cosZenith: Double): Int {
        val a = Math.round(strength * up(cosZenith) * 255).toInt().coerceIn(0, 255)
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
    fun topPixel(lit: Double, cosZenith: Double): Int = tops(alpha(lit), cosZenith)

    /** The same for a moon this [strength], as [veil] is to [pixel]. */
    fun tops(strength: Double, cosZenith: Double): Int {
        val a = strength * up(cosZenith)
        val b = if (a >= 1.0) 1.0 else ((CLOUD_ALBEDO - 1.0) * a / (1.0 - a)).coerceIn(0.0, 1.0)
        return (Math.round(b * 255).toInt().coerceIn(0, 255) shl 24) or (TINT and 0x00FFFFFF)
    }
}
