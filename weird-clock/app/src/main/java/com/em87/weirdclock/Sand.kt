package com.em87.weirdclock

/**
 * The colour of sand.
 *
 * "Sé que es una tontería, pero haz que la arena del reloj de arena sea
 * color arena." It was the dial's accent colour — teal on one theme, green
 * on another — which made the glass a progress bar in the shape of an
 * hourglass. The sand in a glass is sieved quartz: pale gold to warm beige
 * from grain to grain, and now and then a darker one, a grain of feldspar
 * or of iron among the rest.
 *
 * Four shades, deep to pale, between the tan and the burlywood of the
 * colour lists and either side of them; each grain takes one for good,
 * the deep one rarely — [SHARES] in a hundred. Turned down at night with
 * everything else on the dial: see [ClockThemes.dimColour].
 */
object Sand {

    /** The grains' shades, deep to pale. */
    val SHADES = intArrayOf(
        0xFFB08E5C.toInt(),
        0xFFC9AA76.toInt(),
        0xFFDBC08E.toInt(),
        0xFFEAD6AC.toInt()
    )

    /** How many grains in a hundred are of each shade. */
    val SHARES = intArrayOf(8, 27, 40, 25)

    /**
     * The sand drawn as one colour, where it is — the plain glass: the
     * colour the grains make together from far enough off, the average of
     * their shades by their shares, taken in light and not in the numbers
     * that encode it — sRGB's curve undone, the light averaged, the curve
     * put back.
     */
    val MIDDLE: Int = run {
        fun linear(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        fun encoded(light: Double): Int {
            val v = if (light <= 0.0031308) 12.92 * light else 1.055 * Math.pow(light, 1.0 / 2.4) - 0.055
            return (v * 255.0 + 0.5).toInt().coerceIn(0, 255)
        }
        val sum = DoubleArray(3)
        for (k in SHADES.indices) {
            for (channel in 0..2) sum[channel] += SHARES[k] * linear((SHADES[k] shr (16 - 8 * channel)) and 0xFF)
        }
        val all = SHARES.sum().toDouble()
        (0xFF shl 24) or (encoded(sum[0] / all) shl 16) or (encoded(sum[1] / all) shl 8) or encoded(sum[2] / all)
    }

    /** The shades for a dial in [theme]: as they are, or turned down for the night. */
    fun shades(theme: ClockTheme): IntArray =
        if (theme.dimmed) IntArray(SHADES.size) { ClockThemes.dimColour(SHADES[it]) } else SHADES.copyOf()

    /** The sand as one colour for a dial in [theme]. */
    fun colour(theme: ClockTheme): Int = if (theme.dimmed) ClockThemes.dimColour(MIDDLE) else MIDDLE

    /** Which shade a grain is, for a roll of [hundredth], nought to ninety-nine: by [SHARES]. */
    fun shadeFor(hundredth: Int): Int {
        var left = hundredth.coerceIn(0, 99)
        for (k in SHARES.indices) {
            if (left < SHARES[k]) return k
            left -= SHARES[k]
        }
        return SHARES.size - 1
    }
}
