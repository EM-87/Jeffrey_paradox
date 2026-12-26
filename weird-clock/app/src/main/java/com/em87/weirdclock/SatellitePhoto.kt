package com.em87.weirdclock

/**
 * The day's photograph itself, laid over the month's map.
 *
 * Asked for as the monthly picture joined to the slices of the new daily
 * scans. The map the globe wears is a composite of a month, of some year:
 * no cloud in it, the snow where it usually is. The photograph is one
 * day — its cloud, its haze, its smoke, the snow where it fell — and the
 * third kind of cloud the globe can wear is not a veil made out of the
 * photograph but the photograph, wherever there is any, with the map
 * left showing where there is none.
 *
 * Not the same photograph the veil is made of. That one is MODIS on
 * Terra, whose passes leave a wedge of nothing between them all the way
 * round the tropics — see [SatelliteClouds.fill] — and are bright with
 * the sun's reflection off the sea down the middle of every one: under
 * a veil neither matters, and as a picture of the earth it is thirteen
 * stripes. VIIRS on NOAA-20 sees a wider strip at each pass. Counted on
 * the mosaics of 21, 22 and 23 November 2026: a quarter of one part in
 * a hundred of the belt within fifteen degrees of the equator
 * unphotographed, against twelve parts in a hundred of the other's, and
 * nothing to fill. It is the afternoon satellite — it crosses the
 * equator northbound at about half past one, local time, by NASA's
 * account of it — so each place is as it was early that afternoon.
 *
 * What is left unphotographed is the night round the winter pole, where
 * the photograph simply stops, and there the map carries on. The one was
 * faded into the other over a few degrees of latitude, and it was a circle
 * drawn on the world all the same: grey sea under cloud from side to side
 * outside it, and inside it a map's navy blue without a cloud. So the map
 * goes on in the light the photograph ends in, under the cloud of that
 * night — see [goOn] — and the one ends where it ends, bite by bite, and
 * not along a parallel — see [shares].
 */
object SatellitePhoto {

    /** NOAA-20's, and NOAA-21's for a day the first has nothing of: the same instrument on the next satellite. */
    const val LAYER = "VIIRS_NOAA20_CorrectedReflectance_TrueColor"
    const val SECOND = "VIIRS_NOAA21_CorrectedReflectance_TrueColor"

    /**
     * The size it is asked for at, which is the size of the maps it is
     * laid over — see [over], which lays it pixel on pixel and will not
     * lay it at all at any other. A hundred and fifty kilobytes a day.
     */
    const val WIDTH = 1024
    const val HEIGHT = 512

    /**
     * Where to ask for a day, in order: the same service the veil's
     * photograph comes from, and asked for as late — see
     * [SatelliteClouds.BEHIND_MS], which has a day asked for six hours
     * after it ends. Looked at once, at 11:18 UTC on 24 November 2026:
     * that day's mosaic had got as far as the pass of about ten to
     * seven, four and a half hours behind the satellite.
     */
    fun urls(day: String): List<String> = listOf(LAYER, SECOND).map { layer ->
        "${SatelliteClouds.HOST}?SERVICE=WMS&REQUEST=GetMap&VERSION=1.3.0" +
            "&LAYERS=$layer&CRS=EPSG:4326&BBOX=-90,-180,90,180" +
            "&WIDTH=$WIDTH&HEIGHT=$HEIGHT&FORMAT=image/jpeg" +
            "&TIME=$day"
    }

    /** Over how many degrees of ground the photograph is faded into what is beyond it. */
    const val FADE_DEG = 5.0

    /** How far short of a pole it may stop and be taken to come all the way — see [picture]. */
    private const val NICK_DEG = 2.0

    /** What a world wears of them for its ground: one, or one after another — see [PhotoDays]. */
    interface Ground {

        /** How far the one has given way to the next at [ms], counted in steps: at the same one it is the same ground. */
        fun stepAt(ms: Long): Long

        /** The ground at that [step], on a map so many points [width] across, on which [lay] lays a photograph, or none; or null where one will not be laid. */
        fun laid(step: Long, width: Int, lay: (Picture?) -> IntArray?): IntArray?
    }

    /**
     * A photograph ready to be laid over a map: its colours, and in the
     * top byte of each pixel how much of it is to be laid there, out of
     * 255 — see [picture]; and where it stops short of a pole, and what is
     * there.
     */
    class Picture(val width: Int, val height: Int, val pixels: IntArray, val ends: List<End> = emptyList()) : Ground {
        override fun stepAt(ms: Long) = 0L
        override fun laid(step: Long, width: Int, lay: (Picture?) -> IntArray?) = lay(this)
    }

    /**
     * One end of a photograph, short of [pole]: by column, how many rows
     * from the pole it begins, nought where it comes all the way; and the
     * cloud of the [night] beyond, as white as the photograph would have
     * shown it — see [PolarNight.brightness] — or null with none on the
     * phone.
     */
    class End(val pole: PolarNight.Pole, val from: IntArray, val night: ByteArray?) {
        /** The furthest from the pole it comes, in rows. */
        val furthest: Int = from.maxOrNull() ?: 0
    }

    /**
     * A day's photograph with how much of it to lay down worked out for
     * every pixel: all of it, none where nobody photographed, and less
     * and less towards the end of the picture; and with the cloud of the
     * [nights] beyond, of either pole that has one.
     *
     * None beside a place nobody photographed, either. The picture is a
     * JPEG, and the pixels along the edge of a hole are the hole's black
     * run into the photograph: laid over the map they are a dark rim
     * round a patch of map.
     */
    fun picture(sent: IntArray, width: Int, height: Int, nights: Map<PolarNight.Pole, ByteArray> = emptyMap()): Picture {
        val out = IntArray(sent.size)
        if (width <= 0 || height <= 0 || sent.size != width * height) return Picture(width, height, out)
        val pixels = sent.copyOf()
        val ends = PolarNight.Pole.entries.mapNotNull { pole ->
            val from = beginsAt(pixels, width, height, pole) ?: return@mapNotNull null
            val end = End(pole, from, nights[pole])
            if (end.furthest * 180.0 / height > NICK_DEG) return@mapNotNull end
            // A nick, and not a night: in a pole's summer the passes do not
            // quite meet at it. What is beside it, carried on over it; with
            // the map laid there it was a spot of open sea in the ice.
            for (x in 0 until width) for (i in 0..from[x]) {
                if (from[x] > 0) pixels[row(i, height, pole) * width + x] = pixels[row(from[x] + 1, height, pole) * width + x]
            }
            null
        }
        for (y in 0 until height) {
            val shares = ends.firstNotNullOfOrNull { shares(it, width, height, y) }
            val base = y * width
            val above = if (y == 0) base else base - width
            val below = if (y == height - 1) base else base + width
            for (x in 0 until width) {
                val left = if (x == 0) width - 1 else x - 1
                val right = if (x == width - 1) 0 else x + 1
                val whole = SatelliteClouds.photographed(pixels[base + x]) &&
                    SatelliteClouds.photographed(pixels[base + left]) &&
                    SatelliteClouds.photographed(pixels[base + right]) &&
                    SatelliteClouds.photographed(pixels[above + x]) &&
                    SatelliteClouds.photographed(pixels[below + x])
                val share = if (shares == null) 255 else Math.round(shares[x] * 255f)
                if (whole && share > 0) out[base + x] = (share shl 24) or (pixels[base + x] and 0xFFFFFF)
            }
        }
        return Picture(width, height, out, ends)
    }

    /**
     * By column, how many rows from [pole] the photograph begins, or null
     * for one that comes all the way to it everywhere. Looked for from the
     * pole down, and no further than forty-five degrees: it begins with the
     * first whole degree there is of it. In December that is at fifty-one
     * north by one pass and at fifty-seven by the next. From the other side
     * it was open water off the Antarctic, as black as nothing at all, that
     * ended it.
     */
    private fun beginsAt(pixels: IntArray, width: Int, height: Int, pole: PolarNight.Pole): IntArray? {
        val degree = Math.ceil(height / 180.0).toInt()
        val from = IntArray(width)
        for (x in 0 until width) {
            from[x] = height / 4
            var there = 0
            for (i in 0 until height / 4) {
                there = if (SatelliteClouds.photographed(pixels[row(i, height, pole) * width + x])) there + 1 else 0
                if (there == degree) {
                    from[x] = i + 1 - degree
                    break
                }
            }
        }
        return from.takeIf { rows -> rows.any { it > 0 } }
    }

    /** The row of the picture that is [i] rows from [pole]. */
    private fun row(i: Int, height: Int, pole: PolarNight.Pole): Int = if (pole == PolarNight.Pole.NORTH) i else height - 1 - i

    /**
     * How much of the photograph is laid along row [y], or null for all of
     * it: none beyond where it [end]s, and from there by how far on the
     * ground the nearest of its end is, either way along the parallel as
     * well as across it, up to all of it at [FADE_DEG]. So the steps
     * between one pass and the next, three and four degrees high, come out
     * as bays, and none of what was photographed further than that from
     * where it stops is left out for the sake of a straight line.
     */
    private fun shares(end: End, width: Int, height: Int, y: Int): FloatArray? {
        val i = row(y, height, end.pole)
        val tall = 180.0 / height
        if (i >= height / 2 || (i + 0.5 - end.furthest) * tall >= FADE_DEG) return null
        val out = FloatArray(width)
        val wide = 360.0 / width * Math.sin(Math.toRadians((i + 0.5) * tall))
        val reach = Math.ceil(FADE_DEG / wide).toInt().coerceAtMost((width - 1) / 2)
        for (x in 0 until width) {
            if (i < end.from[x]) continue
            var nearest = FADE_DEG * FADE_DEG
            for (d in -reach..reach) {
                val from = end.from[(x + d + width) % width]
                if (from == 0) continue
                val across = maxOf(0.0, (i + 0.5 - from) * tall)
                nearest = minOf(nearest, across * across + d * wide * d * wide)
            }
            val t = Math.sqrt(nearest) / FADE_DEG
            out[x] = (t * t * (3.0 - 2.0 * t)).toFloat()
        }
        return out
    }

    /**
     * A map with the photograph laid over it, pixel on pixel: the
     * photograph's colour by its share, the map's by the rest. A new
     * picture, the map itself left as it was.
     *
     * Null for a photograph that is not the map's size. It would have to
     * be stretched to be laid, and a stretched photograph of the earth
     * has its coasts beside the map's and not on them.
     */
    fun over(map: IntArray, width: Int, height: Int, picture: Picture): IntArray? {
        if (picture.width != width || picture.height != height) return null
        if (map.size != width * height || picture.pixels.size != map.size) return null
        val ground = if (picture.ends.isEmpty()) map else map.copyOf().also { for (end in picture.ends) goOn(it, width, height, picture, end) }
        val out = IntArray(map.size)
        for (i in map.indices) {
            val laid = picture.pixels[i]
            val share = laid ushr 24
            val rest = 255 - share
            val under = ground[i]
            // Out of 255 and not 256, so that none of it is the map to
            // the last shade and all of it the photograph to the last.
            val red = (((under shr 16) and 0xFF) * rest + ((laid shr 16) and 0xFF) * share) / 255
            val green = (((under shr 8) and 0xFF) * rest + ((laid shr 8) and 0xFF) * share) / 255
            val blue = ((under and 0xFF) * rest + (laid and 0xFF) * share) / 255
            out[i] = OPAQUE or (red shl 16) or (green shl 8) or blue
        }
        return out
    }

    /**
     * The map beyond where the photograph [end]s made to go on with it, in
     * place.
     *
     * Its sea is brought to the photograph's: the darkest seventh of what
     * was photographed of the sea over the last eight degrees before the
     * end, which is slate grey — 60, 61 and 71 on 21 December 2026 — where
     * the map's is navy, 7, 15 and 50. Nearly all the way at the end, and
     * less and less of it over the next [FAR_DEG], where there is nothing
     * left to be compared with.
     *
     * And over that the cloud of the night, in the white of the
     * photograph's own: the mean of the brightest fifth of the same eight
     * degrees.
     */
    private fun goOn(ground: IntArray, width: Int, height: Int, picture: Picture, end: End) {
        val tall = 180.0 / height
        val whole = end.furthest + Math.ceil(FADE_DEG / tall).toInt()
        val all = Tones()
        val seas = Tones()
        for (i in whole until minOf(height / 2, whole + Math.round(TONES_DEG / tall).toInt())) {
            val base = row(i, height, end.pole) * width
            for (x in 0 until width) {
                val p = picture.pixels[base + x]
                if (p ushr 24 != 255) continue
                all.add(p)
                if (sea(ground[base + x])) seas.add(p)
            }
        }
        if (all.count == 0) return
        val cloud = all.mean(from = 0.8, to = 1.0)
        // A sea to be measured by, and not a lake.
        val sea = if (seas.count * 50 > all.count) seas.mean(from = 0.0, to = 0.15) else null
        val begins = end.from.average()
        for (i in 0 until minOf(height / 2, whole)) {
            val beyond = ((begins - i - 0.5) * tall / FAR_DEG).coerceIn(0.0, 1.0)
            val toned = Math.round(255 * TONED * (1.0 - beyond * beyond * (3.0 - 2.0 * beyond))).toInt()
            val down = (i + 0.5) * tall / (90 - PolarNight.FROM_DEG)
            val base = row(i, height, end.pole) * width
            for (x in 0 until width) {
                var under = ground[base + x]
                if (sea != null && sea(under)) under = mixed(under, sea, toned)
                if (end.night != null) {
                    val white = SatelliteClouds.cloudAt(
                        end.night, PolarNight.WIDTH, PolarNight.HEIGHT, (x + 0.5) / width,
                        if (end.pole == PolarNight.Pole.NORTH) down else 1.0 - down
                    )
                    under = mixed(under, cloud, white)
                }
                ground[base + x] = under
            }
        }
    }

    /** Whether a pixel of the map is sea: dark, and bluer than it is red. */
    internal fun sea(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val b = argb and 0xFF
        return b > r + 8 && maxOf(r, (argb shr 8) and 0xFF, b) < 110
    }

    /** [under] with [share] parts in 255 of [over]. */
    internal fun mixed(under: Int, over: Int, share: Int): Int {
        fun channel(at: Int) = (((under shr at) and 0xFF) * (255 - share) + ((over shr at) and 0xFF) * share) / 255
        return OPAQUE or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Pixels sorted by how bright they are, for the mean colour of the darkest of them or the brightest. */
    private class Tones {
        var count = 0
            private set
        private val many = IntArray(256)
        private val sums = LongArray(3 * 256)

        fun add(argb: Int) {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            val top = maxOf(r, g, b)
            count++
            many[top]++
            sums[3 * top] += r
            sums[3 * top + 1] += g
            sums[3 * top + 2] += b
        }

        /** The mean colour of those between two shares of them, from the darkest up. */
        fun mean(from: Double, to: Double): Int {
            var passed = 0
            var n = 0L
            val sum = LongArray(3)
            for (top in 0..255) {
                if (passed + many[top] > from * count && passed < to * count) {
                    n += many[top]
                    for (c in 0..2) sum[c] += sums[3 * top + c]
                }
                passed += many[top]
            }
            if (n == 0L) return OPAQUE
            return OPAQUE or ((sum[0] / n).toInt() shl 16) or ((sum[1] / n).toInt() shl 8) or (sum[2] / n).toInt()
        }
    }

    /** Over how many degrees before its end the photograph's own light is read, and how far beyond it lasts. */
    private const val TONES_DEG = 8.0
    private const val FAR_DEG = 25.0

    /** How much of the photograph's sea the map's becomes where they meet: a little of its own is left it. */
    private const val TONED = 0.88

    private const val OPAQUE = 0xFF shl 24
}
