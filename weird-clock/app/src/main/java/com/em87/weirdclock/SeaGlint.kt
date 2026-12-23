package com.em87.weirdclock

/**
 * The sun in the sea.
 *
 * "Es mate, sin el brillo del sol." The sea was a flat navy blue, which is
 * what is left of it when the picture is made out of a month of days with
 * the sun's reflection thrown away. A still sea would have the sun in it as
 * a mirror does, one bright point the size of the sun; a real one is a great
 * many small mirrors each leaning its own way, and the point is a soft patch
 * a thousand miles across, where enough of them happen to lean so.
 *
 * How many lean how far is Cox and Munk's (1954), from photographs of this
 * very patch: as a normal curve, whose spread goes with the wind. How much
 * each of them sends on is Fresnel's: a fiftieth of the light of a sun that
 * is behind the eye, and more and more of it the lower they both are, which
 * is why the patch is a dull silver in the middle of the world and blinding
 * near its edge. And it comes and goes through the air, which is why near
 * the evening it is gold.
 *
 * Laid over the map and not over the day's photograph, which has its own:
 * the satellite saw it in the sea, down the middle of every pass.
 */
object SeaGlint {

    /** How the brightness of a picture's numbers goes with light. */
    private const val CODE = 1.0 / 2.2

    private const val STEPS = 512

    /** The furthest the sea is taken to lean, as the cosine: forty-five degrees, by when there is nothing left to see. */
    private const val FURTHEST = 0.7071

    /**
     * How much of the light of a perfect mirror comes this way off a sea
     * that would have to lean this far, from none of it to [FURTHEST]: under
     * all the winds that blow over the oceans, as often as they blow — seven
     * metres a second is the mean, and they come as Rayleigh's curve has
     * them — for a calm here and a gale there give a brighter heart to the
     * patch, and a wider skirt, than the mean wind everywhere would.
     *
     * By the square root of what the cosine of the lean is short of one,
     * which goes as the lean does.
     */
    private val LEANING = DoubleArray(STEPS) { step ->
        val short = step / (STEPS - 1.0)
        val cos = 1.0 - (1.0 - FURTHEST) * short * short
        val squared = cos * cos
        var sum = 0.0
        var often = 0.0
        for (metre in 0 until 30) {
            val wind = metre + 0.5
            val blows = wind * Math.exp(-Math.PI / 4.0 * (wind / MEAN_WIND) * (wind / MEAN_WIND))
            val spread = 0.003 + 0.00512 * wind
            sum += blows * Math.exp(-(1.0 - squared) / squared / spread) / spread
            often += blows
        }
        Math.pow(sum / often / (4.0 * squared * squared), CODE)
    }

    private const val MEAN_WIND = 7.0

    /** What the air leaves of the light on its way down, against what white ground there sends up of the day's; and what it leaves of it on its way up; by how high the sun is over the sea, or the eye. */
    private val DOWN = byHeight { step, colour -> left(step, colour) / GlobeLight.white(height(step))[colour] }
    private val UP = byHeight { step, colour -> left(step, colour) / maxOf(0.02, step / (STEPS - 1.0)) }

    /** A share of light for each of three colours at each height, as a picture's numbers have it, three to a height. */
    private fun byHeight(light: (step: Int, colour: Int) -> Double) = DoubleArray(3 * STEPS) { Math.pow(light(it / 3, it % 3), CODE) }

    private fun height(step: Int): Double = Math.toDegrees(Math.asin(step / (STEPS - 1.0)))

    private fun left(step: Int, colour: Int): Double = Math.exp(-GlobeLight.TAKEN[colour] * GlobeLight.masses(height(step)))

    /**
     * How much of the light water turns that comes at it [cosine] from
     * straight on, and leaves as far the other way: by Fresnel.
     */
    internal fun mirrored(cosine: Double): Double {
        val into = Math.sqrt(1.0 - (1.0 - cosine * cosine) / (WATER * WATER))
        val across = (cosine - WATER * into) / (cosine + WATER * into)
        val along = (WATER * cosine - into) / (WATER * cosine + into)
        return (across * across + along * along) / 2.0
    }

    /** Water's index of refraction. */
    private const val WATER = 1.34

    /**
     * Whether a pixel of the map is water: the sea, and what is as dark as
     * no forest is, which is the shallows, the great lakes and the pixel or
     * two of black that every coast in the map begins with. By
     * [SatellitePhoto.sea] alone the sun in the sea stopped short of the
     * land, and the land had a black line round it.
     */
    fun water(argb: Int): Boolean =
        SatellitePhoto.sea(argb) || maxOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF) < 32

    /**
     * The sun in a world that is all sea, as a picture [size] points across
     * of the disc, from edge to edge, with the sun [sun] away: across, down
     * and towards the eye, as [Hemisphere.project] gives it. What is not sea
     * is cut out of it where it is drawn, for it stands still on the glass
     * as the sun does, and it is the land that goes by under it.
     *
     * As a share of white ground in the same light, and at the most all of
     * it: it is drawn on the ground before that light is put on it, and
     * under the shadows of the clouds — see [GlobeLight.colour].
     */
    fun paint(size: Int, sun: DoubleArray): IntArray {
        val out = IntArray(size * size)
        // Half way between the sun and the eye, which is how a mirror has to
        // lean: the same all over the disc, for the sun is far off and so is
        // the eye. With the sun right behind the world there is none, but
        // then nowhere that is seen is lit by it.
        val long = Math.sqrt(2.0 + 2.0 * sun[2])
        val lean = doubleArrayOf(sun[0] / long, sun[1] / long, (sun[2] + 1.0) / long)
        val turned = Math.pow(mirrored(long / 2.0), CODE)
        val half = size / 2.0
        Strips.over(size) { from, until ->
            for (py in from until until) for (px in 0 until size) {
                val x = (px + 0.5 - half) / half
                val y = (py + 0.5 - half) / half
                val within = 1.0 - x * x - y * y
                if (within <= 0.0) continue
                val facing = Math.sqrt(within)
                val cosLean = x * lean[0] + y * lean[1] + facing * lean[2]
                val cosSun = x * sun[0] + y * sun[1] + facing * sun[2]
                if (cosLean < FURTHEST || cosSun <= 0.0) continue
                val short = Math.sqrt(((1.0 - cosLean) / (1.0 - FURTHEST)).coerceAtLeast(0.0))
                val share = turned * LEANING[(short * (STEPS - 1) + 0.5).toInt()]
                val down = 3 * (cosSun * (STEPS - 1) + 0.5).toInt().coerceAtMost(STEPS - 1)
                val up = 3 * (facing * (STEPS - 1) + 0.5).toInt().coerceAtMost(STEPS - 1)
                val red = share * DOWN[down] * UP[up]
                val green = share * DOWN[down + 1] * UP[up + 1]
                val blue = share * DOWN[down + 2] * UP[up + 2]
                // As much of it as its strongest colour, in the colour that leaves.
                val top = maxOf(red, green, blue)
                val strength = (minOf(1.0, top) * 255.0 + 0.5).toInt()
                out[py * size + px] = (strength shl 24) or
                    ((red / top * 255.0 + 0.5).toInt() shl 16) or
                    ((green / top * 255.0 + 0.5).toInt() shl 8) or
                    (blue / top * 255.0 + 0.5).toInt()
            }
        }
        return out
    }
}
