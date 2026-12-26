package com.em87.weirdclock

/**
 * Yesterday's clouds, photographed from orbit, as a request and a rule.
 *
 * The globe on this clock has worn the same two maps since it arrived: the
 * Blue Marble by day and the city lights by night, both taken years ago
 * and both perfectly fixed. This puts weather on it — and not a drawing of
 * weather. NASA's Global Imagery Browse Services publish a
 * corrected-reflectance mosaic of the whole earth, free, keyless and
 * public domain, one complete picture per day and satellite. It is the
 * same imagery Worldview shows.
 *
 * **It is a day old, and every part of it was taken at the same hour.**
 * The satellite is in a polar orbit and crosses each place at about half
 * past one, local time, so a global mosaic is not an instant — it is a
 * dozen and some strips, each photographed as the satellite came over,
 * sewn together. The clouds on this globe are where they were yesterday
 * after lunch, over you and over everywhere else. That is what a daily
 * satellite mosaic *is*, and this app would rather say so than pretend to
 * a live picture nobody publishes for nothing.
 *
 * Which satellite is [LAYERS]. It was one, Terra, and on the 2nd of
 * December 2026 Terra had nothing more to show: every day since is a
 * black picture, and the globe went without a cloud for three weeks and
 * said nothing about it.
 *
 * The fetching and the keeping are [CloudStore]. What is here is the URL
 * and the one rule that turns a photograph into a veil.
 */
object SatelliteClouds {

    /** Where NASA serves it. */
    const val HOST = "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi"

    /**
     * Which product, off which satellite, in the order they are asked.
     *
     * Corrected reflectance rather than one of the cloud-fraction science
     * layers, which are rendered as a false-colour ramp and look like a
     * chart of the weather rather than a photograph of it. This is what
     * the earth looked like.
     *
     * Measured on 22 December 2026, on twelve days since 20 November, by
     * the rule below: NOAA-20 and NOAA-21 photograph all but three or four
     * parts in a thousand of the belt within fifteen degrees of the
     * equator, where MODIS — Terra's and Aqua's — leaves twelve in a
     * hundred to be filled from the day before; and on the days Terra
     * still saw, their cloud agrees with Terra's better than Aqua's does
     * (0.50 against 0.40). So those two first, and the two older ones for
     * a day neither has.
     */
    val LAYERS = listOf(
        SatellitePhoto.LAYER,
        SatellitePhoto.SECOND,
        "MODIS_Aqua_CorrectedReflectance_TrueColor",
        "MODIS_Terra_CorrectedReflectance_TrueColor"
    )

    /**
     * How big a picture to ask for.
     *
     * The disc is baked at 512 across and the globe shows half a world at
     * a time, so 720 by 360 is already more than can be seen. It is about
     * eighty kilobytes as a JPEG, once a day, and only with the weather
     * switched on.
     */
    const val WIDTH = 720
    const val HEIGHT = 360

    /**
     * How far back to ask, in milliseconds.
     *
     * Thirty hours rather than twenty-four, and the difference is the
     * point: a day is not published the moment it ends. At one minute past
     * midnight UTC, "yesterday" is a day that finished a minute ago and is
     * still being assembled, and the answer would be a half-empty world.
     * Thirty hours always lands on a day that is finished and processed,
     * whatever hour it is asked at.
     */
    const val BEHIND_MS = 30L * 60L * 60L * 1000L

    /** The UTC day to ask for, given what time it is now. */
    fun dayFor(nowMs: Long): String = CivilDays.nameOf(newest(nowMs).toInt())

    /** That day, counted from 1970. */
    fun newest(nowMs: Long): Long = CivilDays.dayOf(nowMs - BEHIND_MS, 0).toLong()

    /** The days there are over a world at [atMs], counted the same way: from the one that is [DaySky.firstFor] it to the second after that, and none later than the [newest]. */
    fun daysFor(atMs: Long, nowMs: Long): LongRange {
        val last = newest(nowMs)
        val first = minOf(DaySky.firstFor(atMs), last)
        return first..minOf(first + 2, last)
    }

    /**
     * The day whose photograph is the most of the sky at an instant, now
     * being [nowMs]: the instant's own, by the time the satellite takes to go
     * round — see [DaySky] — or the last there is to be had, for an instant
     * that has none of its own yet.
     *
     * It was the one that would have been worn at that instant, had it been
     * now: the day before the one the world was wound to, whose own was on
     * the phone.
     */
    fun dayAt(atMs: Long, nowMs: Long): String = CivilDays.nameOf(minOf(DaySky.firstFor(atMs) + 1, newest(nowMs)).toInt())

    /**
     * Where to ask for a day by name, in order — which is how a year of
     * them is fetched: one equirectangular picture of the world.
     *
     * No location in it, and that is worth saying out loud. Every other
     * thing this app fetches carries a latitude and a longitude, rounded
     * but still a place — this asks for the entire planet and works out
     * where you are afterwards, on the phone. There is nothing in this
     * request that says who is asking.
     */
    fun urls(day: String): List<String> = LAYERS.map { layer ->
        "$HOST?SERVICE=WMS&REQUEST=GetMap&VERSION=1.3.0" +
            "&LAYERS=$layer&CRS=EPSG:4326&BBOX=-90,-180,90,180" +
            "&WIDTH=$WIDTH&HEIGHT=$HEIGHT&FORMAT=image/jpeg" +
            "&TIME=$day"
    }

    /**
     * Which clouds the globe wears.
     *
     * [VEIL] is the cloud of the daily photograph, which is what there
     * was before there was a choice, and is what a phone that has never
     * been asked wears. [LIVE] is the cloud of the last hour or two off
     * the weather satellites — see [LiveClouds] — with the daily
     * photograph's for any instant no hourly frame is near. [PHOTO] is
     * no veil at all: a day's photograph itself in place of the map,
     * its cloud in it — see [SatellitePhoto].
     */
    enum class Kind(val key: String) {
        VEIL("veil"),
        LIVE("live"),
        PHOTO("photo");

        companion object {
            fun of(key: String?): Kind = entries.firstOrNull { it.key == key } ?: VEIL
        }
    }

    // ------------------------------------------------------------- the veil

    /**
     * Where a pixel stops being sky and starts being cloud.
     *
     * Cloud in a true-colour photograph is bright and colourless, and
     * nothing else in the picture is both: ocean is dark, land is coloured,
     * and the unphotographed wedges are black. So the rule is two ramps
     * multiplied — how bright, and how little colour — rather than a
     * threshold, because a threshold gives cloud a hard edge and real
     * cloud has not got one.
     *
     * These numbers were not reasoned out. Three sets of them were tried
     * against a real day's mosaic laid over the real Blue Marble and looked
     * at side by side; this is the set where the cyclones read and the
     * continents still do.
     *
     * The mosaic was Terra's, and the numbers are for a picture as bright
     * as Terra's are: the satellites that have come after it take a darker
     * one, which is brought to the same light first — see [even].
     */
    const val DIM = 0.68f
    const val BRIGHT = 0.95f
    const val PURE = 0.04f
    const val COLOURED = 0.16f

    /**
     * The curve, which is not a straight line.
     *
     * Squared-and-a-bit, so thin haze stays thin. Linear made the whole
     * tropics a flat grey wash — technically the average brightness, and a
     * picture of nothing.
     */
    const val CURVE = 1.8

    /** And how solid the thickest cloud is allowed to be, out of 255. */
    const val THICKEST = 217

    /**
     * How much cloud is over this pixel of the photograph, out of 255.
     *
     * Snow and ice come out as cloud, and there is no fixing that from one
     * photograph — a white pixel over Greenland is white for both reasons
     * at once. It matters less than it sounds, because the map underneath
     * has Greenland white already.
     */
    fun veil(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val top = maxOf(r, g, b)
        if (top == 0) return 0
        val bottom = minOf(r, g, b)
        val value = top / 255f
        val saturation = (top - bottom).toFloat() / top
        val bright = ((value - DIM) / (BRIGHT - DIM)).coerceIn(0f, 1f)
        val plain = ((COLOURED - saturation) / (COLOURED - PURE)).coerceIn(0f, 1f)
        val cover = Math.pow((bright * plain).toDouble(), CURVE)
        return (cover * THICKEST).toInt().coerceIn(0, 255)
    }

    // --------------------------------------------- one light for them all

    /**
     * A day's picture as bright as Terra's would have been, in place, for
     * [veil] to be read on: the pictures NOAA-20 and NOAA-21 take are not.
     *
     * The same cloud is darker in them, the middle greys most of all: half
     * of what both of them saw between sixty north and sixty south, over
     * nine days of November 2026, is over 0.53 in NOAA-20's and over 0.62
     * in Terra's, while the brightest tenth differs by two hundredths. It is
     * the instrument and how its picture is made, and not the hour of the
     * day: Aqua, which crosses at half past one as they do, is brighter than
     * Terra. So by the same rule there was a quarter less cloud than there
     * had been the day before they were turned to.
     *
     * The greys between [DARKER_DIM] and [DARKER_BRIGHT] are drawn out to
     * lie between [DIM] and [BRIGHT], and those under them as much; the
     * colour is as it was. Fitted on those nine days to give Terra's cloud,
     * as much of it thin and as much of it thick: it is 101 parts in a
     * hundred of it by NOAA-20, from 97 to 105 a day, and 98 by NOAA-21; and
     * place by place the two agree better than they did.
     */
    fun even(pixels: IntArray, width: Int, height: Int) {
        if (pixels.size != width * height || width <= 0 || !passesMeet(pixels, width, height)) return
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val by = LIFTED[maxOf(r, g, b)]
            pixels[i] = (0xFF shl 24) or (Math.round(r * by) shl 16) or (Math.round(g * by) shl 8) or Math.round(b * by)
        }
    }

    /** Where cloud begins and where it is as thick as it gets in a picture of NOAA-20's or NOAA-21's — see [even]. */
    const val DARKER_DIM = 0.57f
    const val DARKER_BRIGHT = 0.94f

    /** How many times brighter a pixel is made, by its brightest colour: not at all where nobody photographed. */
    private val LIFTED = FloatArray(256) { top ->
        val value = top / 255f
        val drawnOut =
            if (value < DARKER_DIM) value * DIM / DARKER_DIM
            else BRIGHT - (DARKER_BRIGHT - value) * (BRIGHT - DIM) / (DARKER_BRIGHT - DARKER_DIM)
        if (top <= NO_DATA) 1f else drawnOut.coerceIn(value, 1f) / value
    }

    /**
     * Whether each pass of the satellite meets the next at the equator:
     * whose picture it is, read off the picture, for there may be a year of
     * them on the phone and nothing is written on any.
     *
     * NOAA-20 and NOAA-21 see a strip wide enough to overlap there, and
     * Terra and Aqua do not: their pictures have a wedge of nothing between
     * one pass and the next all the way round. Counted on nine days of each
     * of the four, in every row within five degrees of the equator: fourteen
     * wedges at the least in Terra's and Aqua's and nineteen as a rule, and
     * in the other two's, two — where a pass was lost — and never over
     * seven. The row in the middle of them all, against ten.
     */
    fun passesMeet(pixels: IntArray, width: Int, height: Int): Boolean {
        val wedges = ArrayList<Int>()
        for (y in 0 until height) {
            if (Math.abs(90.0 - (y + 0.5) * 180.0 / height) > 5.0) continue
            val base = y * width
            wedges += (0 until width).count { x ->
                !photographed(pixels[base + x]) && photographed(pixels[base + (x + width - 1) % width])
            }
        }
        wedges.sort()
        return wedges.isEmpty() || wedges[wedges.size / 2] < 10
    }

    // -------------------------------------------------------- the edges

    /**
     * How much of the veil survives this far out from the middle of the
     * disc, where [rho] is nought at the centre and one at the rim.
     *
     * Not a softening for the look of it. All three views are the same
     * projection now — a ball, from three places — and a ball has a limb:
     * at the rim you are looking along the surface, so a thin band of
     * screen carries an enormous amount of world and one pixel of the
     * photograph is smeared right round the picture. It is also where you
     * would be looking through the most air, so fading there is what a
     * photograph of a planet actually does.
     *
     * There used to be a second rule here, for the two flat views back
     * when they were charts that reached the far pole: their rim was one
     * point of the map stretched round a whole circle, which drew a white
     * halo the width of a finger out of one pixel's worth of answer. Those
     * views are hemispheres now and their rim is the equator seen
     * edge-on, which is the ordinary limb and wants the ordinary rule.
     *
     * The map underneath is not faded — it has the same distortion and
     * always has, and changing that would be redrawing the earth. What is
     * refused here is *adding* a claim at a place where the projection
     * cannot carry one.
     */
    fun edge(rho: Double): Float {
        if (rho >= 1.0) return 0f
        // How much of the surface is facing you.
        val facing = Math.sqrt(1.0 - rho * rho)
        return ((facing / LIMB).toFloat()).coerceIn(0f, 1f)
    }

    /** How far round the limb the veil is thinned. */
    const val LIMB = 0.35

    /** So much cloud, out of 255, at the strength that place of the disc can carry. */
    fun shade(cover: Int, rho: Double): Int {
        val alpha = (cover * edge(rho)).toInt().coerceIn(0, 255)
        return (alpha shl 24) or 0x00FFFFFF
    }

    // -------------------------------------------------------- the field

    /**
     * A sky's worth of cloud: how much of it there is over each pixel of
     * a picture of the whole world, out of 255.
     *
     * What the globe is handed. It used to be handed the photograph and
     * make this of it, and the making is the store's now: the store has
     * the day before's photograph to fill this one's gaps from — see
     * [fill] — and the globe has not. Read by [cloudAt].
     */
    class Field(val width: Int, val height: Int, val cover: ByteArray, val kept: ByteArray? = null) : Sky, Sky.Reading {
        override val moves get() = false
        override fun at(ms: Long): Sky.Reading = this
        override fun over(u: Double, v: Double): Int = cloudAt(cover, width, height, u, v)
    }

    /**
     * The hour's clouds, and the day's photograph's where the hour's stop.
     *
     * The weather satellites behind the hourly mosaic sit over the
     * equator and see no further than seventy-three degrees, and some of
     * them less far; [kept] says, pixel by pixel, how much of the hour's
     * field is theirs to say — all of it, then less over the last few
     * degrees before where they stop, then none — see [LiveClouds.kept].
     * The day's photograph is taken by a satellite that goes over the
     * poles. So each place is the hour's cloud by as much as the hour has
     * it there and the day's by the rest: the cap round each pole is
     * clouded rather than a circle of clear sky drawn with a compass, and
     * so is the notch any one of the hour's satellites leaves short of it.
     * Where the hour has all of a place, nothing of the day's is added.
     */
    fun over(live: Field, daily: Sky.Reading): Field {
        val kept = live.kept ?: return live
        val w = live.width
        val h = live.height
        if (kept.size != w * h) return live
        val out = live.cover.copyOf()
        for (y in 0 until h) {
            val v = (y + 0.5) / h
            val base = y * w
            for (x in 0 until w) {
                val rest = 1f - (kept[base + x].toInt() and 0xFF) / 255f
                if (rest <= 0f) continue
                val day = daily.over((x + 0.5) / w, v)
                val c = (out[base + x].toInt() and 0xFF) + Math.round(rest * day)
                out[base + x] = c.coerceAtMost(255).toByte()
            }
        }
        return Field(w, h, out)
    }

    /**
     * Fills the places of a day's photograph that nobody photographed
     * with the same places of the day before, where the day before has
     * them: in place, and says how many.
     *
     * The satellite does not see the whole of the tropics in a day. Its
     * passes are further apart at the equator than each is wide, and the
     * mosaic has a wedge of nothing between one and the next — measured
     * on three days of November 2026, twelve parts in a hundred of the
     * belt within fifteen degrees of the equator and five of the fifteen
     * beyond it. On the globe that was a clear slit through every cloud
     * bank it crossed, thirteen of them round the world.
     *
     * The passes do not fall in the same place two days running, so the
     * day before has what this day lacks: on those three days it closed
     * every wedge, to nought parts in a hundred. A strip of yesterday's
     * weather in today's, then, which is not true and is nearer the
     * truth than a strip of clear sky that nobody saw. The night round
     * the winter pole is dark on both days and stays as it is.
     */
    fun fill(pixels: IntArray, before: IntArray): Int {
        if (before.size != pixels.size) return 0
        var filled = 0
        for (i in pixels.indices) {
            if (photographed(pixels[i]) || !photographed(before[i])) continue
            pixels[i] = before[i]
            filled++
        }
        return filled
    }

    /**
     * Below this in all three colours, a pixel of the photograph is a
     * place nobody photographed. Not nought: the picture is a JPEG, and
     * its black has a grain.
     */
    const val NO_DATA = 12

    /**
     * How much of each row's cloud is kept, from the top row down: all
     * of it, except towards an end of the picture that is running out.
     *
     * The photograph is taken by daylight and in winter there is none
     * round the pole, so the picture stops. It does not stop at a line.
     * Each pass of the satellite runs out of light a little further
     * north or south than the one before, and the end of the picture is
     * a row of scallops ten degrees deep in one season and three in
     * another: on the globe, cloud that ends in bites. That was reported
     * as cuts where the image ends, which is what they are.
     *
     * So a row is thinned by how much of it is missing. Measured on two
     * real mosaics: the rows of the scallops are the ones with between
     * one part in a hundred and a quarter of their pixels unphotographed,
     * and past a quarter there is more hole than cloud. Asked of the
     * picture and not of the sun, because where the picture ends is the
     * service's rule and the satellite's orbit, and neither is this
     * app's to know.
     *
     * Only towards the poles. Between the tropics every row has a tenth
     * of itself missing — the gaps between one pass and the next — and
     * that is not the picture running out.
     */
    fun rowsKept(pixels: IntArray, width: Int, height: Int): FloatArray {
        val kept = FloatArray(height.coerceAtLeast(0)) { 1f }
        if (width <= 0 || height <= 0 || pixels.size != width * height) return kept
        for (y in 0 until height) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / height
            if (Math.abs(latitude) < EDGE_FROM_DEG) continue
            var there = 0
            val base = y * width
            for (x in 0 until width) if (photographed(pixels[base + x])) there++
            val t = ((there.toFloat() / width - THERE_NONE) / (THERE_ALL - THERE_NONE)).coerceIn(0f, 1f)
            kept[y] = t * t * (3f - 2f * t)
        }
        return kept
    }

    /** Whether a pixel of a photograph is a place somebody photographed — see [NO_DATA]. */
    fun photographed(argb: Int): Boolean =
        maxOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF) > NO_DATA

    /** The latitude beyond which a row with holes in it is the picture ending. */
    const val EDGE_FROM_DEG = 45.0

    /** How much of a row has to be there for any of its cloud to be kept, and for all of it. */
    const val THERE_NONE = 0.75f
    const val THERE_ALL = 0.99f

    /**
     * A day's photograph as cloud and nothing else: how much veil each
     * of its pixels is, out of 255 — see [veil] — less what [rowsKept]
     * takes off the rows at the end of it.
     *
     * Worked out once for a photograph. It used to be worked out again
     * for every point of every disc projected from one, a quarter of a
     * million times a bake, with a power in it.
     */
    fun field(pixels: IntArray, width: Int, height: Int, kept: FloatArray = rowsKept(pixels, width, height)): ByteArray {
        val out = ByteArray(pixels.size)
        if (width <= 0 || height <= 0 || pixels.size != width * height) return out
        for (y in 0 until height) {
            val share = kept[y]
            if (share <= 0f) continue
            val base = y * width
            for (x in 0 until width) out[base + x] = (veil(pixels[base + x]) * share).toInt().toByte()
        }
        return out
    }

    /**
     * How much cloud is over a point of the map, out of 255: the four
     * pixels of the [field] round it, each weighed by how near it is.
     *
     * It was the one pixel the point fell in. A pixel of the photograph
     * is half a degree, which on a globe that fills a phone is five or
     * six pixels of glass, and cloud drawn that way is a mosaic of white
     * squares — looked at, on the first picture taken of it at the size
     * a phone shows it. Cloud has no edges that sharp to lose.
     *
     * The picture is the whole world: it goes round the back at the
     * date line, and stops at the poles.
     */
    fun cloudAt(field: ByteArray, width: Int, height: Int, u: Double, v: Double): Int {
        val x = u * width - 0.5
        val y = (v * height - 0.5).coerceIn(0.0, height - 1.0)
        val left = Math.floor(x).toInt()
        val top = y.toInt()
        val across = x - left
        val down = y - top
        val x0 = Math.floorMod(left, width)
        val x1 = Math.floorMod(left + 1, width)
        val row0 = top * width
        val row1 = minOf(top + 1, height - 1) * width
        val a = field[row0 + x0].toInt() and 0xFF
        val b = field[row0 + x1].toInt() and 0xFF
        val c = field[row1 + x0].toInt() and 0xFF
        val d = field[row1 + x1].toInt() and 0xFF
        val upper = a + (b - a) * across
        val lower = c + (d - c) * across
        return (upper + (lower - upper) * down + 0.5).toInt()
    }
}
