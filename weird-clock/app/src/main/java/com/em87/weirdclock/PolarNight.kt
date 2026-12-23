package com.em87.weirdclock

/**
 * The clouds over the pole the sun does not reach.
 *
 * The day's photograph — see [SatelliteClouds] — is taken by daylight,
 * and in December there is none north of fifty-six degrees: a clear disc
 * in the middle of the globe seen from over the north pole, more than half
 * way out to its edge, and the weather satellites of the hourly clouds
 * see no further than sixty-eight.
 *
 * The clouds are there and are seen all the same. NASA's Aqua goes over
 * the same places by night, and what its infrared makes out is published
 * every day beside the photographs: how high the top of the cloud is, and
 * nothing where the sky is clear. It says which is which with thirty-six
 * channels, and that takes them, for by one alone the ice of the polar
 * night is as cold as a cloud: read off the picture of 21 December 2026
 * north of sixty, 242 kelvin at the middle where Aqua has clear sky and
 * 247 where it has cloud. The newer satellites publish a height as well,
 * and give one to all but three or four parts in a hundred of the ice.
 *
 * So the photograph as far as it goes, and this beyond: as a veil, see
 * [over], or as the photograph would have shown it, see [brightness].
 *
 * Aqua is old. It was to stop in 2026, and is now expected to be let go of
 * in the autumn of 2027; the day it does the pole is clear again in
 * winter, as it was before there was this.
 */
object PolarNight {

    /** The height of the cloud's top by night, off Aqua's MODIS. */
    const val LAYER = "MODIS_Aqua_Cloud_Top_Height_Night"

    /** How far from the pole is asked for, as a latitude: past the furthest the photograph falls short, and room to go over to it. */
    const val FROM_DEG = 40

    /** Half a degree a pixel, as the photograph is: sixty kilobytes of it. */
    const val WIDTH = SatelliteClouds.WIDTH
    const val HEIGHT = (90 - FROM_DEG) * SatelliteClouds.HEIGHT / 180

    /** Either end of the world. */
    enum class Pole { NORTH, SOUTH }

    /** Where to ask for a day of one of them. Like the photograph's, it says nothing of who is asking or where from. */
    fun url(day: String, pole: Pole): String {
        val (south, north) = if (pole == Pole.NORTH) FROM_DEG to 90 else -90 to -FROM_DEG
        return "${SatelliteClouds.HOST}?SERVICE=WMS&REQUEST=GetMap&VERSION=1.3.0" +
            "&LAYERS=$LAYER&CRS=EPSG:4326&BBOX=$south,-180,$north,180" +
            "&WIDTH=$WIDTH&HEIGHT=$HEIGHT&FORMAT=image/png" +
            "&TIME=$day"
    }

    /**
     * Whether the photograph of [day] stops short of [pole], by where the
     * sun stood that day.
     *
     * On twenty-seven days through 2026 it had nothing at the north pole
     * with the sun over 4.1 degrees north or less and something over it at
     * 6.2; and at the south, nothing with it over 13.2 south or north of
     * that, and something at 14.3. Two or three degrees more than either,
     * a week or so: a day that turns out whole is worn whole, whether
     * this was fetched or not.
     */
    fun dark(day: String, pole: Pole): Boolean {
        val start = DailyImageStore.msOf(day) ?: return false
        val sun = SolarTime.declinationDeg(start + DailyImageStore.DAY_MS / 2)
        return if (pole == Pole.NORTH) sun < 8.0 else sun > -16.0
    }

    // ------------------------------------------------------ what it says

    /**
     * The colours it is painted in, a height every [STEP_M] from the
     * ground up. Each stands for sixteen the service tells apart by a unit
     * or two of one channel, fifty metres each; a cloud is not drawn so
     * finely, and the nearest of these is the one it is.
     */
    private val PALETTE = intArrayOf(
        0xFF0000, 0xAA0000, 0x6E0000, 0x700102, 0x7C5B05, 0xF0BE40, 0xFFFF00, 0x00DC00,
        0x008800, 0x005000, 0x0088EE, 0x0000FF, 0x0000AA, 0x000064, 0xB70F8D, 0x660077
    )

    /** How much of the height each of the colours is, in metres. */
    const val STEP_M = 800.0

    /**
     * How high a cloud's top is before it is any cloud on the globe, and
     * how high when it is the thickest there is, in metres.
     *
     * Not how thick it is, which nobody can see in the dark: how much of
     * the sky is under at least as much of it. Taken with the photograph's
     * cloud of the same three days — 12, 20 and 21 December 2026, 35 to 53
     * north and 35 to 60 south, where there are both — the thickest of the
     * one laid beside the highest of the other and so on down, these two
     * and the curve between them have it to within 4 out of 255 all the
     * way, and as much cloud in all: a mean of 57 against its 56. Which is
     * as it should be: by day, in the photograph itself, cloud whose top is
     * under a kilometre is 5 to 12 of it, at two and a half kilometres 35,
     * and at nine 85.
     */
    const val LOW_M = 1_250.0
    const val HIGH_M = 12_250.0

    /** What each of the colours is as cloud, out of 255. */
    private val COVERS = IntArray(PALETTE.size) { i ->
        val t = (((i + 0.5) * STEP_M - LOW_M) / (HIGH_M - LOW_M)).coerceIn(0.0, 1.0)
        Math.round(t * t * (3.0 - 2.0 * t) * SatelliteClouds.THICKEST).toInt()
    }

    /**
     * And how white each of them is in a photograph, out of 255 on the way
     * from the sea to the whitest cloud: for the photograph itself to go on
     * with, which shows all the cloud there is and not what a veil keeps of
     * it.
     *
     * Measured as the veil's was: nine days of June and December 2026, on
     * the sea between forty and where the photograph stops, where there are
     * both; the darkest of the one laid beside the clear sky of the other,
     * the next beside its lowest cloud, and so on up. A bank of cloud eight
     * hundred metres high is half as white as the whitest there is, and by
     * the veil's measure is nothing at all: gone on with by that, the
     * photograph ended in a ring of dark sea.
     */
    private val WHITENESS = intArrayOf(66, 130, 168, 184, 194, 204, 207, 209, 214, 222, 227, 235, 242, 250, 255, 255)

    /** How much cloud a pixel of the picture is, out of 255: none where there is no colour, which is clear sky. */
    fun cover(argb: Int): Int = heightOf(argb).let { if (it < 0) 0 else COVERS[it] }

    /** Which of the [PALETTE]'s heights a pixel is, or less than nought for none. */
    private fun heightOf(argb: Int): Int {
        if (argb ushr 24 < 128) return -1
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        var best = 0
        var nearest = Int.MAX_VALUE
        for ((i, c) in PALETTE.withIndex()) {
            val dr = r - ((c shr 16) and 0xFF)
            val dg = g - ((c shr 8) and 0xFF)
            val db = b - (c and 0xFF)
            val d = dr * dr + dg * dg + db * db
            if (d < nearest) {
                nearest = d
                best = i
            }
        }
        return best
    }

    /**
     * A picture as cloud: [cover] of each pixel, and each place of it the
     * middle of what is within half a degree of it on the ground.
     *
     * The service picks one of its five-kilometre squares for each pixel,
     * and cloud drawn from that is a scatter of dots, squeezed into spokes
     * round the pole, where seven hundred and twenty pixels go round a
     * circle a few kilometres long. Half a degree of ground is a pixel at
     * the picture's foot, six of them at eighty and the whole way round at
     * the pole.
     */
    fun field(pixels: IntArray, width: Int, height: Int, pole: Pole): ByteArray = spread(pixels, width, height, pole, COVERS)

    /** The same of how white it is in a photograph — see [WHITENESS]. */
    fun brightness(pixels: IntArray, width: Int, height: Int, pole: Pole): ByteArray = spread(pixels, width, height, pole, WHITENESS)

    private fun spread(pixels: IntArray, width: Int, height: Int, pole: Pole, each: IntArray): ByteArray {
        val n = width * height
        val out = ByteArray(maxOf(n, 0))
        if (width <= 0 || height <= 0 || pixels.size != n) return out
        val across = FloatArray(n)
        val row = IntArray(width)
        for (y in 0 until height) {
            for (x in 0 until width) row[x] = heightOf(pixels[y * width + x]).let { if (it < 0) 0 else each[it] }
            val reach = across(SOFT_DEG, y, width, height, pole)
            var sum = 0
            for (d in -reach..reach) sum += row[Math.floorMod(d, width)]
            for (x in 0 until width) {
                across[y * width + x] = sum.toFloat() / (2 * reach + 1)
                sum += row[(x + reach + 1) % width] - row[Math.floorMod(x - reach, width)]
            }
        }
        for (y in 0 until height) {
            val above = maxOf(0, y - 1) * width
            val below = minOf(height - 1, y + 1) * width
            for (x in 0 until width) {
                out[y * width + x] = Math.round((across[above + x] + 2f * across[y * width + x] + across[below + x]) / 4f).toByte()
            }
        }
        return out
    }

    /** How many pixels either side of one on row [y] are within [deg] of it on the ground. */
    private fun across(deg: Double, y: Int, width: Int, height: Int, pole: Pole): Int {
        val step = (90.0 - FROM_DEG) / height
        val latitude = if (pole == Pole.NORTH) 90.0 - (y + 0.5) * step else FROM_DEG + (y + 0.5) * step
        return Math.round(deg * width / 360.0 / Math.cos(Math.toRadians(latitude))).toInt().coerceAtMost((width - 1) / 2)
    }

    /** How far on the ground a place is taken together with what is round it. */
    const val SOFT_DEG = 0.5

    /**
     * Fills what a lost pass of the satellite has left empty with the night
     * [before]'s, in place, and says how many pixels.
     *
     * Clear sky and a sky nobody looked at are the same to the picture:
     * nothing. But the one has a speck of cloud somewhere in it, and the
     * other is a strip two thousand kilometres wide with none at all, cut
     * with a rule: on 8 December 2026 there was one from Greenland to
     * Ireland, and a wedge of open sea in a sky that was cloud from side to
     * side. So a place with nothing within [LOST_DEG] of it is taken for
     * one nobody looked at. Where it was the clear air of the ice, the night
     * before's is as clear.
     */
    fun fill(pixels: IntArray, before: IntArray, width: Int, height: Int, pole: Pole): Int {
        val n = width * height
        if (n <= 0 || pixels.size != n || before.size != n) return 0
        // How many have any colour, above and to the left of each corner.
        val sums = IntArray((width + 1) * (height + 1))
        for (y in 0 until height) for (x in 0 until width) {
            val own = if (pixels[y * width + x] ushr 24 >= 128) 1 else 0
            sums[(y + 1) * (width + 1) + x + 1] = own + sums[y * (width + 1) + x + 1] + sums[(y + 1) * (width + 1) + x] - sums[y * (width + 1) + x]
        }
        fun within(x0: Int, x1: Int, y0: Int, y1: Int): Int =
            sums[y1 * (width + 1) + x1] - sums[y0 * (width + 1) + x1] - sums[y1 * (width + 1) + x0] + sums[y0 * (width + 1) + x0]
        val tall = Math.round(LOST_DEG * height / (90 - FROM_DEG)).toInt()
        var filled = 0
        for (y in 0 until height) {
            val wide = across(LOST_DEG, y, width, height, pole)
            val y0 = maxOf(0, y - tall)
            val y1 = minOf(height, y + tall + 1)
            for (x in 0 until width) {
                if (pixels[y * width + x] ushr 24 >= 128 || before[y * width + x] ushr 24 < 128) continue
                val x0 = x - wide
                val x1 = x + wide + 1
                // Round the back at the date line.
                val near = within(maxOf(0, x0), minOf(width, x1), y0, y1) +
                    (if (x0 < 0) within(width + x0, width, y0, y1) else 0) + (if (x1 > width) within(0, x1 - width, y0, y1) else 0)
                if (near > 0) continue
                pixels[y * width + x] = before[y * width + x]
                filled++
            }
        }
        return filled
    }

    /** How far on the ground there has to be nothing for a place to be one nobody looked at. */
    const val LOST_DEG = 4.0

    // ------------------------------------------------- the going over to it

    /**
     * Over how many degrees before where the photograph ends its cloud goes
     * over to the night's. The one is of early afternoon and the other of
     * the small hours, and laid edge to edge the clouds stopped along a
     * parallel; over this much of it each has faded before the other is all
     * there is.
     */
    const val OVER_DEG = 8.0

    /**
     * How much of each row of the world is the photograph's to say, given
     * how much of it there is — [kept], see [SatelliteClouds.rowsKept] —
     * towards [pole]: all of it from [OVER_DEG] short of where it ends, and
     * less and less from there. All of what is kept, where it does not end.
     */
    fun share(kept: FloatArray, pole: Pole): FloatArray {
        val height = kept.size
        val out = kept.copyOf()
        fun at(i: Int) = if (pole == Pole.NORTH) i else height - 1 - i
        // From the pole down, the first row there is any of.
        var end = 0
        while (end < height / 2 && kept[at(end)] <= 0f) end++
        if (end == 0) return out
        val over = OVER_DEG * height / 180.0
        for (i in end until height / 2) {
            val t = ((i + 0.5 - end) / over).coerceIn(0.0, 1.0)
            if (t >= 1.0) break
            out[at(i)] = (kept[at(i)] * t * t * (3.0 - 2.0 * t)).toFloat()
        }
        return out
    }

    /**
     * The [night]'s cloud over [pole] put into a day's — [cover], all the
     * world of it, thinned already by how much of each row was [kept] — in
     * place: each row the photograph's by its [share] and the night's by
     * the rest. Nothing is done to two that do not lie one over the other.
     */
    fun over(cover: ByteArray, kept: FloatArray, width: Int, night: ByteArray, pole: Pole) {
        val height = kept.size
        val rows = height * (90 - FROM_DEG) / 180
        if (width <= 0 || cover.size != width * height || night.size != width * rows) return
        val share = share(kept, pole)
        val top = if (pole == Pole.NORTH) 0 else height - rows
        for (y in 0 until rows) {
            val mine = share[top + y]
            if (mine >= 1f) continue
            // What the photograph's was thinned by already, not taken twice.
            val left = if (kept[top + y] > 0f) mine / kept[top + y] else 0f
            for (x in 0 until width) {
                val i = (top + y) * width + x
                val day = (cover[i].toInt() and 0xFF) * left
                val dark = (night[y * width + x].toInt() and 0xFF) * (1f - mine)
                cover[i] = Math.round(day + dark).coerceIn(0, 255).toByte()
            }
        }
    }
}
