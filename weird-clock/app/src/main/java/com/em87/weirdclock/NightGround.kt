package com.em87.weirdclock

/**
 * The night map taken apart: the dark ground, and the cities' lights on
 * it — so that cloud by night can put out the one and leave the other.
 *
 * The map has its lights in it, the way the photograph of the earth at
 * night they come from has. Drawn whole and covered by cloud, the cities
 * went and the land under them with them: cloud by night was laid as the
 * night sea's own colour, which left dark patches on the land, drawn
 * lighter than the sea by night, and a dark band along the dusk.
 *
 * Colour alone does not tell them apart. Measured on the map: the sea is
 * blue with no white in it, (0, 1, 37); the land is blue with some —
 * the Sahara (38, 39, 89), the Amazon (22, 25, 62), Greenland's ice
 * (39, 39, 96) — and a city's light is more white again, the Nile's
 * (114, 114, 146) and Paris's (246, 251, 247). All of them lie where
 * red equals green, a mix of the sea's blue and white, so the land is
 * the sea with a little white and a city with a lot. Of the dim pixels,
 * whose sum is under two hundred, half have red at most 0.12 of blue,
 * nine in ten at most 0.41: the land's white goes up to [WHITE] of its
 * blue, and a pixel with more white than that, by more than [SLACK],
 * has light in it.
 *
 * Under a light the ground is not seen, and is filled in from the
 * ground around it: the bare pixels' colours, each weighed by a
 * Gaussian of their distance [SIGMA] wide, over the same weights of
 * which pixels are bare — Knutsson's normalised convolution, which is
 * a blur that knows which pixels to believe. Never brighter than the
 * pixel it is under, channel by channel; and the light is what is left,
 * so that the two add up to the map exactly.
 */
object NightGround {

    /** The most white the bare land has, as a share of its blue. */
    const val WHITE = 0.46

    /** How many greys of white over that a pixel may have and still be bare ground. */
    const val SLACK = 4

    /** How wide the Gaussian the ground under a light is filled in with, as a share of the map's width: three pixels of a 1024-wide map. */
    const val SIGMA = 3.0 / 1024.0

    /** Whether a pixel of the map is bare ground, with no light in it. */
    fun bare(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return maxOf(r, g) <= WHITE * b + SLACK
    }

    /**
     * The ground and the lights of the night map's [pixels], [width] by
     * [height], which go round the world east and west: each opaque, and
     * the two adding up to the map channel by channel.
     */
    fun split(pixels: IntArray, width: Int, height: Int): Pair<IntArray, IntArray> {
        val n = width * height
        val ground = IntArray(n)
        val lights = IntArray(n)
        if (width <= 0 || height <= 0 || pixels.size != n) return ground to lights
        val sigma = SIGMA * width
        val radius = Math.ceil(3.0 * sigma).toInt()
        val kernel = FloatArray(2 * radius + 1) { k -> Math.exp(-0.5 * ((k - radius) / sigma).let { it * it }).toFloat() }
        val weight = FloatArray(n) { if (bare(pixels[it])) 1f else 0f }
        val tmp = FloatArray(n)
        fun blur(values: FloatArray, out: FloatArray) {
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    var s = 0f
                    for (k in -radius..radius) s += kernel[k + radius] * values[row + Math.floorMod(x + k, width)]
                    tmp[row + x] = s
                }
            }
            for (y in 0 until height) for (x in 0 until width) {
                var s = 0f
                for (k in -radius..radius) s += kernel[k + radius] * tmp[(y + k).coerceIn(0, height - 1) * width + x]
                out[y * width + x] = s
            }
        }
        val weights = FloatArray(n)
        blur(weight, weights)
        val channel = FloatArray(n)
        val filled = FloatArray(n)
        val shift = intArrayOf(16, 8, 0)
        for (i in 0 until n) ground[i] = pixels[i] or (0xFF shl 24)
        for (c in 0 until 3) {
            for (i in 0 until n) channel[i] = weight[i] * ((pixels[i] shr shift[c]) and 0xFF)
            blur(channel, filled)
            for (i in 0 until n) {
                if (weight[i] > 0f) continue
                val own = (pixels[i] shr shift[c]) and 0xFF
                // Nothing bare within reach: a city with nothing round
                // it but city. The ground the white leaves over, as the
                // land's own white would leave it.
                val under = if (weights[i] > 1e-3f) {
                    Math.round(filled[i] / weights[i])
                } else {
                    val r = (pixels[i] shr 16) and 0xFF
                    val b = pixels[i] and 0xFF
                    val blue = maxOf(0.0, (b - r) / (1.0 - WHITE))
                    Math.round(if (c == 2) blue else WHITE * blue).toInt()
                }
                val g = under.coerceIn(0, own)
                ground[i] = (ground[i] and (0xFF shl shift[c]).inv()) or (g shl shift[c])
            }
        }
        for (i in 0 until n) {
            val r = ((pixels[i] shr 16) and 0xFF) - ((ground[i] shr 16) and 0xFF)
            val g = ((pixels[i] shr 8) and 0xFF) - ((ground[i] shr 8) and 0xFF)
            val b = (pixels[i] and 0xFF) - (ground[i] and 0xFF)
            lights[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return ground to lights
    }
}
