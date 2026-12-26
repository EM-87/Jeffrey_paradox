package com.em87.weirdclock

import java.util.Locale
import java.util.TimeZone

/**
 * The clouds as they stood within the last hour or two, read off the
 * weather satellites.
 *
 * The daily photograph — see [SatelliteClouds] — is a day and a half old
 * by the time the globe wears it, and every place in it was taken at half
 * past one of its own afternoon. The weather satellites that sit over the
 * equator look at the same side of the world all day and all night, and
 * NOAA lay five of them side by side every hour into one picture of the
 * earth: the GMGSI mosaic, served without a key by nowCOAST.
 *
 * Two pictures of it are used, because neither will do alone.
 *
 * The visible one is a photograph: cloud is bright in it, whatever
 * height it is at, by as much as the sun was up — see [overhead] — and it
 * is black wherever the sun was down, half the world at any hour.
 *
 * The infrared one sees by the cloud's own cold, the same by night as by
 * day. What it shows is temperature, the colder the whiter: the top of a
 * cloud is cold because it is high, so high cloud is white and the sea
 * under a clear sky is dark. That is all there is to go on in it, and
 * two things follow that no rule can mend from one picture. Low cloud is
 * nearly as warm as the sea it lies on, and is missed — the decks that
 * cover most of the southern ocean are barely in it. And cold ground is
 * white too: a plateau four kilometres up, or the middle of a continent
 * in winter. That one is mended by knowing how cold it is — see
 * [NormalGround]: until version 40.29 all of Siberia was under a cloud
 * that was not there, every night of the winter.
 *
 * So the visible picture is believed where the sun was well up when it
 * was taken, the infrared where it was not, and each a share between —
 * see [field]. And the globe draws cloud by night as well as by day,
 * putting out the cities under it and lit by the moon — see
 * [Moonlight.CLOUD_ALBEDO] — so by night it is the infrared that is seen,
 * which sees as well then.
 *
 * Neither has any poles in it. The service answers for the mosaic as
 * far as sixty degrees; the pictures go on to seventy-three, each degree
 * seen more nearly along the ground, and stop. They are taken as far as
 * they go.
 *
 * Both rules are held against the photograph too, on the one morning
 * all three could be had of the same places within the hour: see [LOW]
 * and [SEEN_LOW], which have the numbers.
 */
object LiveClouds {

    /** NOAA's nowCOAST, which serves the mosaic as a map of the whole world. */
    const val HOST = "https://nowcoast.noaa.gov/geoserver/satellite/wms"

    /** The longwave infrared mosaic: the one that sees at night. */
    const val LAYER = "global_longwave_imagery_mosaic"

    /** And the visible one: the one that sees low cloud, by day. */
    const val VISIBLE = "global_visible_imagery_mosaic"

    /**
     * Half a degree a pixel, which is the daily photograph's size and
     * about what the mosaic has to give: twenty-seven kilobytes for an
     * hour's infrared and eighteen for its visible, half of which is
     * night.
     */
    const val WIDTH = 720
    const val HEIGHT = 360

    /** A stamp: enough of a picture to be sent the hour with. */
    const val ASK_WIDTH = 16
    const val ASK_HEIGHT = 8

    /** The frames are an hour apart. */
    const val HOUR_MS = 3_600_000L

    /**
     * The request for the frame of an hour, or with no hour for the
     * newest frame the service has.
     *
     * The newest is not the hour just gone. A frame is put together
     * from five satellites and published when it is ready, most of an
     * hour after the hour it is of, and which hour that is cannot be
     * worked out from the clock: the service says — see [frameTime].
     */
    fun url(hourMs: Long? = null, width: Int = WIDTH, height: Int = HEIGHT, layer: String = LAYER): String =
        "$HOST?service=WMS&version=1.3.0&request=GetMap&styles=&crs=EPSG:4326" +
            "&bbox=-90,-180,90,180&width=$width&height=$height&layers=$layer&format=image/jpeg" +
            (hourMs?.let { "&time=" + stamp(it) } ?: "")

    /** The request for the visible picture of an hour. */
    fun visible(hourMs: Long): String = url(hourMs, layer = VISIBLE)

    /**
     * The question asked before a frame is: which hour is the newest.
     *
     * The same request for a picture sixteen pixels wide, three hundred
     * bytes of it, because the answer wanted is not in the picture — it
     * is in what the service says beside it. A clock asking after a
     * frame that has not been published yet is then told so for three
     * hundred bytes and not for twenty-seven thousand.
     */
    fun ask(): String = url(null, ASK_WIDTH, ASK_HEIGHT)

    /** An instant the way the service writes one: 2026-11-24T05:00:00.000Z. */
    fun stamp(ms: Long): String {
        val utc = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.timeInMillis = ms
        return String.format(
            Locale.US, "%04d-%02d-%02dT%02d:%02d:%02d.000Z",
            utc.get(java.util.Calendar.YEAR),
            utc.get(java.util.Calendar.MONTH) + 1,
            utc.get(java.util.Calendar.DAY_OF_MONTH),
            utc.get(java.util.Calendar.HOUR_OF_DAY),
            utc.get(java.util.Calendar.MINUTE),
            utc.get(java.util.Calendar.SECOND)
        )
    }

    private val SAID = Regex("""time=(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.\d+)?Z""")

    /**
     * Which instant a frame is of, from what the service said in the
     * `Warning` header beside it and the hour that was asked for, if one
     * was.
     *
     * The service answers every request with a picture, and says in
     * that header when the picture is not of the hour asked for. Read
     * off the service on 24 November 2026, all three:
     *
     *  - no hour asked: `99 Default value used: time=2026-11-24T05:00:00.000Z
     *    ISO8601 (satellite:global_longwave_imagery_mosaic)` — the newest
     *    frame, and that is its hour;
     *  - an hour it has: nothing said, and the picture is that hour's;
     *  - an hour it has not, near one it has: `99 Nearest value used:
     *    time=2026-11-24T01:00:00.000Z ISO8601 (…)`, with the picture of
     *    the hour it names, which is not the one asked for;
     *  - an hour nowhere near: `99 No nearest value found on
     *    satellite:global_longwave_imagery_mosaic: time`, with a blank
     *    picture.
     *
     * So: the hour it names when it names one; the hour asked for when
     * it says nothing; and no hour at all — null, a frame to be refused
     * — when it says something with no hour in it, or says nothing to a
     * request that named none. A picture of an hour nobody can name is
     * not live cloud, it is cloud.
     */
    fun frameTime(warning: String?, askedMs: Long?): Long? {
        if (warning.isNullOrBlank()) return askedMs
        val said = SAID.find(warning) ?: return null
        val (year, month, day, hour, minute, second) = said.destructured
        val utc = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.clear()
        utc.set(year.toInt(), month.toInt() - 1, day.toInt(), hour.toInt(), minute.toInt(), second.toInt())
        return utc.timeInMillis
    }

    // -------------------------------------------------------------- the rule

    /**
     * At this grey and above a pixel is a place the mosaic has nothing
     * for. The service paints those white, and the picture is a JPEG, so
     * its white has a grain: measured against the same frame asked for
     * as a PNG with its nothing left transparent, every transparent
     * pixel read 243 or more here, and one pixel in six hundred that was
     * not transparent read 250 or more.
     */
    const val NO_DATA = 240

    /**
     * How much of a row is its clear sky: the darkest tenth of it.
     *
     * A grey means nothing by itself. The sea under a clear sky is 60
     * at the equator and 125 at sixty-five north, because it is colder
     * there, and a cloud is a place colder than the clear sky *of its
     * own latitude*. So each row is asked what its clear sky looks like,
     * and the answer is its warmest places: somewhere along every
     * parallel the sky is clear over the sea. Over land that is colder
     * than the sea along its parallel it is the land's own that counts —
     * see [infraredCloud].
     */
    const val CLEAR_SHARE = 0.10

    /** A row has to have this much of itself to be asked. */
    const val ROW_LEAST = 0.25

    /** And the answer is taken with its neighbours', this far either way. */
    const val REACH_DEG = 8.0

    /**
     * How much whiter than its clear sky a place is before it is any cloud
     * at all, and before it is the thickest there is: that is [HIGH] at the
     * equator, and [HIGH_FALLS] less for every degree from it — see [high].
     *
     * What is white here is cold, and how cold the top of a cloud can be is
     * how high the air there goes: sixteen kilometres at the equator, and
     * half of that towards the poles. So the same white is a thin veil over
     * the Congo and a day of rain on the North Sea. With one number for all
     * of them, 120, which is right at forty degrees, there was by night
     * nearly twice the cloud there is in the tropics, and half of it in the
     * southern ocean: a step along the edge of the morning, where the
     * visible picture takes over.
     *
     * Held to the visible picture on four days of 2026, one in each season,
     * every three hours of them, wherever it was night and three hours later
     * there was sun: 240 000 places. By belts of eight degrees, how much of
     * it is thin and how much thick comes to within 10 of 255 of what is
     * seen then, and by the one number it was within 17; place by place it
     * agrees at 0.62, for 0.56. On each of the four with the numbers that
     * the other three would have, 9, 12, 9 and 9, for 18, 16, 16 and 17.
     * By day, in the same hour and over the sea, it agrees at 0.68, for 0.60.
     * And to the daily photograph of a fifth, 24 November, over the strips it
     * was taken of within the hour of a frame: at 0.58, for 0.56, up to
     * forty-five degrees, with 22 of cloud to its 31, for it is half past ten
     * in the morning there and there is low cloud; and from there to
     * sixty-five south 48 to its 90, for 30.
     *
     * As much, and not the same: what this finds and the visible does not
     * is high thin cloud; what the visible finds and this does not is low
     * cloud, and that is the visible picture's to find.
     *
     * Two other things were tried on it, on the same days, and are no help.
     * The service's third picture, of the shortwave infrared, in which low
     * cloud can be told from the sea at night, says no more than the
     * latitude does: it agrees at 0.66 with both, and with the latitude
     * alone. And what was seen at a place by the last of the sun there is
     * thirteen hours old at dawn, and like what there is by then at 0.36.
     */
    const val LOW = 10
    const val HIGH = 200
    const val HIGH_FALLS = 2.0

    /** How much whiter than its clear sky the thickest cloud is at a latitude, in degrees. */
    fun high(latitude: Double): Double = HIGH - HIGH_FALLS * Math.abs(latitude)

    /**
     * Over how many degrees of arc the hour's cloud is handed over to the
     * day's photograph towards where the mosaic stops — after the first
     * [EDGE_DEG], which is not believed at all.
     */
    const val FADE_DEG = 4.0

    /**
     * How far from where the mosaic has nothing its picture is not
     * believed at all. The picture is a JPEG, and the white it paints its
     * nothing with bleeds into its last few pixels as greys just short of
     * [NO_DATA] — read as the coldest cloud there is. On the frame of
     * 11:00 on 13 December 2026 that was a line of the thickest cloud
     * along every edge of the mosaic, round a notch of nothing twenty
     * degrees to ninety east between 66 and 72 north: on the globe, a
     * white rule drawn across Siberia. A degree is two pixels here, and
     * past them the bleed was gone.
     */
    const val EDGE_DEG = 1.0

    /** A pixel's grey. The picture is a grey one, so any of the three will do. */
    fun grey(argb: Int): Int = (argb shr 8) and 0xFF

    /**
     * The clear sky of each row of a frame, as a grey, from the top row
     * down — see [CLEAR_SHARE] — or not a number for a row the mosaic
     * has too little of to say.
     */
    fun clearSky(pixels: IntArray, width: Int, height: Int): FloatArray {
        val own = FloatArray(height.coerceAtLeast(0)) { Float.NaN }
        if (width <= 0 || height <= 0 || pixels.size != width * height) return own
        val counts = IntArray(NO_DATA)
        for (y in 0 until height) {
            counts.fill(0)
            var there = 0
            val base = y * width
            for (x in 0 until width) {
                val g = grey(pixels[base + x])
                if (g < NO_DATA) {
                    counts[g]++
                    there++
                }
            }
            if (there <= width * ROW_LEAST) continue
            // The grey a tenth of the way up the row's own, darkest first.
            val past = (there * CLEAR_SHARE).toInt()
            var seen = 0
            var g = 0
            while (g < NO_DATA - 1 && seen + counts[g] <= past) {
                seen += counts[g]
                g++
            }
            own[y] = g.toFloat()
        }
        val reach = Math.round(REACH_DEG * height / 180.0).toInt()
        val clear = FloatArray(height) { Float.NaN }
        for (y in 0 until height) {
            if (own[y].isNaN()) continue
            var sum = 0f
            var n = 0
            for (k in maxOf(0, y - reach)..minOf(height - 1, y + reach)) {
                if (!own[k].isNaN()) {
                    sum += own[k]
                    n++
                }
            }
            clear[y] = sum / n
        }
        return clear
    }

    /**
     * How much cloud is over a pixel of this [grey] at a [latitude] and a
     * place whose clear sky is [clear], out of 255: none up to [LOW] above
     * it, the thickest the daily veil ever is from [high] above it, and a
     * curve with no corner in it between.
     */
    fun cover(grey: Int, clear: Float, latitude: Double): Int {
        if (grey >= NO_DATA) return 0
        // A row with no clear sky to measure from is not a number, and
        // not a number goes through all of this to no cloud.
        val t = ((grey - clear - LOW) / (high(latitude) - LOW)).coerceIn(0.0, 1.0)
        return (t * t * (3.0 - 2.0 * t) * SatelliteClouds.THICKEST).toInt()
    }

    /**
     * How far each pixel of a frame is from the nearest place it has
     * nothing for — [none], see [nothing] — in degrees of arc: nought on
     * those places, and [Float.POSITIVE_INFINITY] everywhere if there is
     * none.
     *
     * Measured as nearly on the sphere as a map lets it be: a pixel's
     * width is cos φ of its height at latitude φ, and east and west the
     * picture goes round. And worked out exactly for that measure, not
     * searched for: Felzenszwalb and Huttenlocher's transform, in which
     * the squared distance to the nearest of many places is the lower
     * envelope of one parabola for each, found along every row — the row
     * laid out three times over, so that the envelope goes round the
     * world — and then down every column of what the rows found, in time
     * in proportion to the pixels.
     */
    fun reach(none: BooleanArray, width: Int, height: Int): FloatArray {
        val n = width * height
        val out = FloatArray(maxOf(n, 0)) { Float.POSITIVE_INFINITY }
        if (width <= 0 || height <= 0 || none.size != n) return out
        val rows = DoubleArray(n)
        val wide = DoubleArray(3 * width)
        val found = DoubleArray(3 * width)
        val v = IntArray(3 * maxOf(width, height))
        val z = DoubleArray(3 * maxOf(width, height) + 1)
        val across = 360.0 / width
        for (y in 0 until height) {
            val latitude = Math.toRadians(90.0 - (y + 0.5) * 180.0 / height)
            val step = across * Math.cos(latitude)
            for (i in 0 until 3 * width) {
                wide[i] = if (none[y * width + i % width]) 0.0 else FAR
            }
            envelope(wide, 3 * width, step * step, found, v, z)
            System.arraycopy(found, width, rows, y * width, width)
        }
        val down = 180.0 / height
        val column = DoubleArray(height)
        val reached = DoubleArray(height)
        for (x in 0 until width) {
            for (y in 0 until height) column[y] = rows[y * width + x]
            envelope(column, height, down * down, reached, v, z)
            for (y in 0 until height) {
                out[y * width + x] = if (reached[y] >= FAR / 2) Float.POSITIVE_INFINITY else Math.sqrt(reached[y]).toFloat()
            }
        }
        return out
    }

    /**
     * Which pixels of a frame are places the mosaic has nothing for: the
     * white that reaches the top or the bottom of the picture — the caps
     * round the poles and every notch in them — and not white anywhere
     * else. The service paints its nothing at the top of the same scale
     * the coldest cloud is at the top of, and the two all but meet: in the
     * four frames beside the tests the coldest cloud reads one grey short
     * of [NO_DATA]. A storm's top that reached it, taken for nothing,
     * would be a hole five degrees across in the cloud round it; it is
     * cloud, and the thickest. Found by flooding the white from the
     * picture's top and bottom rows, round the world east and west.
     */
    fun nothing(pixels: IntArray, width: Int, height: Int): BooleanArray {
        val n = width * height
        val none = BooleanArray(maxOf(n, 0))
        if (width <= 0 || height <= 0 || pixels.size != n) return none
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        fun flood(i: Int) {
            if (none[i] || grey(pixels[i]) < NO_DATA) return
            none[i] = true
            queue[tail++] = i
        }
        for (x in 0 until width) {
            flood(x)
            flood((height - 1) * width + x)
        }
        while (head < tail) {
            val i = queue[head++]
            val y = i / width
            val x = i % width
            flood(y * width + (x + 1) % width)
            flood(y * width + (x + width - 1) % width)
            if (y > 0) flood(i - width)
            if (y < height - 1) flood(i + width)
        }
        return none
    }

    /** Further than anything on a map: a place with no nothing near it at all. */
    private const val FAR = 1e20

    /**
     * The lower envelope of parabolas [scale]·(p − q)² + f(q), one for
     * each q of the first [count] of [f], at every p: into [out].
     */
    private fun envelope(f: DoubleArray, count: Int, scale: Double, out: DoubleArray, v: IntArray, z: DoubleArray) {
        var k = 0
        v[0] = 0
        z[0] = Double.NEGATIVE_INFINITY
        z[1] = Double.POSITIVE_INFINITY
        for (q in 1 until count) {
            var meets: Double
            while (true) {
                val r = v[k]
                meets = ((f[q] + scale * q * q) - (f[r] + scale * r * r)) / (2.0 * scale * (q - r))
                if (meets > z[k]) break
                k--
            }
            k++
            v[k] = q
            z[k] = meets
            z[k + 1] = Double.POSITIVE_INFINITY
        }
        k = 0
        for (p in 0 until count) {
            while (z[k + 1] < p) k++
            val r = v[k]
            out[p] = scale * (p - r).toDouble() * (p - r) + f[r]
        }
    }

    /**
     * How much of each pixel's cloud the hour has to say, out of 255:
     * none within [EDGE_DEG] of where the mosaic has nothing, all of it
     * from [FADE_DEG] further in, and a curve with no corner between —
     * the rest being the day's photograph's, see [SatelliteClouds.over].
     *
     * Pixel by pixel, from [reach]. It was row by row, and the mosaic
     * does not end at a row: on 13 December 2026 the satellite over the
     * Indian Ocean saw to 66 to 70 north where the rest saw to 72.6, and
     * every row of that notch had enough of itself to be believed whole —
     * a bite of clear sky out of Siberia, with straight sides.
     */
    fun kept(pixels: IntArray, width: Int, height: Int): ByteArray {
        val reach = reach(nothing(pixels, width, height), width, height)
        return ByteArray(reach.size) { i ->
            val t = ((reach[i] - EDGE_DEG) / FADE_DEG).coerceIn(0.0, 1.0)
            (t * t * (3.0 - 2.0 * t) * 255.0 + 0.5).toInt().toByte()
        }
    }

    // ------------------------------------------------------ the visible one

    /**
     * The grey a place would have in the visible picture that threw back
     * every bit of the light the sun put on it, with the sun overhead.
     *
     * The picture is not evened out for the height of the sun. It was
     * taken to be, for as long as there has been live cloud, off the
     * clear sea, whose grey hardly changes with it; and in December that
     * was no cloud at all over Europe in the middle of the day. Over
     * cloud the infrared is sure of — eighty greys colder than its row's
     * clear sky — in the seven hours of 22 December 2026 the picture's
     * grey is, at the middle, 199 with the sun nearly overhead and then
     * 173, 151, 136, 125, 116, 107, 96 and 82 with the cosine of how far
     * it is from overhead at 0.7, 0.55, 0.45, 0.375, 0.325, 0.275, 0.225
     * and 0.175: 204 times the root of that cosine to within three, all
     * the way down. The grey is the root of the light that came back.
     */
    const val WHITE = 230

    /**
     * The grey at which a place starts to be cloud, with the sun
     * overhead: the thickest there is is [WHITE].
     *
     * These two are the pair that finds as much cloud as the photograph
     * does with the sun at any height. Held against it wherever the
     * satellite that takes it passed within half an hour of a frame, by
     * its orbit's own hour at each latitude — 106 thousand pixels of nine
     * hours of 24 November and 22 December 2026, NOAA-20's and Terra's —
     * a mean of 48 out of 255 against its 45, within six of it by root
     * mean square over nine bands of the sun's height from nine degrees
     * up, and in agreement with it at 0.79. As it was, one pair of greys
     * whatever the sun: 0.69, thirty out by band, and with the sun between
     * twelve and twenty-four degrees up three tenths of the photograph's
     * cloud. The Europe of 13 December at 11:00, which was not used to set
     * them, forty to sixty-two north: it found 11 where the photograph's
     * rule finds 62, and finds 121, with the agreement up from 0.55 to
     * 0.73. More than the photograph there,
     * which is a hard judge of white; and what is on both is a bank of
     * cloud from France to the Urals.
     *
     * Tried with the brightness of the map underneath taken off, so that
     * a desert would not pass for thin cloud: it agreed no better, and is
     * not done.
     */
    const val SEEN_LOW = 120

    /**
     * How high the sun has to have been for the visible picture to be
     * believed at all, and to be believed outright, as the cosine of how
     * far it stood from overhead: six degrees up, and fourteen and a half.
     *
     * Against the photograph the visible picture agrees better than the
     * infrared does as far down as there is a photograph: at 0.53 against
     * 0.16 with the sun nine to twelve degrees up. Lower than that the
     * light runs along the ground and there is nothing to hold it against.
     */
    const val SUN_LEAST = 0.10
    const val SUN_ENOUGH = 0.25

    /**
     * The grey a place of the visible picture would have with the sun
     * overhead, from its [grey] with the sun as far from overhead as this
     * [cosine] says, and seen from where a cloud throws this much of its
     * light — see [thrown].
     *
     * Not the light divided by the cosine, which is right for a wall and
     * wrong for a veil. A thick cloud throws back a share of what falls on
     * it, and less falls on it the lower the sun; a thin one throws back
     * by how much of it there is along the light's way, and the lower the
     * sun the longer the way — the two cancel, and thin cloud is as bright
     * in the picture whatever the sun's height. In between, the two-stream
     * answer for cloud that swallows none of the light: one of thickness x
     * throws back R = x/(μ + x) of it, μ being the cosine. Turned round,
     * x = μR/(1 − R); with the sun overhead the same cloud throws back
     * x/(1 + x) = μR/(1 − R(1 − μ)); and since the picture's grey is
     * [WHITE] times the root of μR, that is the grey over the root of
     * 1 − R(1 − μ).
     *
     * And it is what the photograph says: asked, for each height of the
     * sun, which two greys find its cloud best, the one where cloud begins
     * hardly moves and the one where it is thickest goes with the root of
     * the cosine.
     */
    fun overhead(grey: Int, cosine: Double, thrown: Double = 1.0): Double {
        val light = grey.toDouble() * grey / thrown
        val back = light / (WHITE.toDouble() * WHITE * cosine)
        // More light than fell there, which a cloud's lit side can send, is all of it.
        return if (back >= 1.0) WHITE.toDouble() else Math.sqrt(light / (1.0 - back * (1.0 - cosine)))
    }

    /** And the other way about: the grey in the picture, with the sun there and seen from there, of a place that would be [SEEN_LOW] with it overhead. */
    fun least(cosine: Double, thrown: Double = 1.0): Double {
        val low = SEEN_LOW.toDouble() / WHITE
        return SEEN_LOW * Math.sqrt(thrown / (1.0 + low * low * (1.0 - cosine) / cosine))
    }

    /** How much cloud the visible picture shows at a pixel of this [grey], out of 255, with the sun and the satellite there — see [overhead]. */
    fun seen(grey: Int, cosine: Double, thrown: Double = 1.0): Int {
        if (grey >= NO_DATA) return 0
        val t = ((overhead(grey, cosine, thrown) - SEEN_LOW) / (WHITE - SEEN_LOW)).coerceIn(0.0, 1.0)
        return (t * t * (3.0 - 2.0 * t) * SatelliteClouds.THICKEST).toInt()
    }

    /**
     * How far round a cloud's light comes out from the way it went in, in
     * degrees — nought is straight on, 180 straight back at the sun — for
     * [thrown] to be all of what it says, and from where on it is nothing.
     */
    const val AHEAD = 55.0
    const val BACK = 85.0

    /** The lowest the sun and the satellite are let be for it, as the cosine of how far they are from overhead: the lowest its errors are given for. */
    const val LEVEL = 0.2

    /**
     * How much of its light a thick cloud throws towards a satellite whose
     * way from overhead has this [view] for a cosine, with the sun's
     * having this [cosine], out of what it would if it threw it the same
     * every way, when the light is [turned] this many degrees between the
     * one and the other.
     *
     * More than half as much again with the sun low in front of a satellite
     * that looks low along the sea: at 55 to 62 south and 98 to 110 east at
     * 11:00 on 13 December, 1.6 to 1.9. Not allowed for, everything there
     * was as thick as cloud can be — one white sheet from the seam at 93
     * east, where the picture has the front and the clear water behind it
     * that the photograph of the day has too.
     *
     * The form is Kokhanovsky's for a cloud with no bottom that swallows
     * nothing — J. Quant. Spectrosc. Radiat. Transfer 96 (2005) 1–10:
     * (A + B(μ + μ₀) + Cμμ₀ + p(θ))/4(μ + μ₀), and p(θ) = 11.1e^(−0.087θ) +
     * 1.1e^(−0.014θ), which is his. His A, B and C there are snow's, 1.247,
     * 1.186 and 5.157. These are for cloud of drops, and are here because
     * they are what these pictures do and not on anybody's word.
     *
     * Asked of the same cloud seen by two satellites at once, which is what
     * a seam is: thirteen hours of three days, the five seams, 2193 rows
     * with cloud on both sides. The light one of the two has of it, over
     * the light of the other from the side or from behind, is 2.47 times
     * where it comes to the first thirty to forty-five degrees round, 1.63
     * from there to sixty and 1.15 to seventy-five; by this it is 2.15,
     * 1.59 and 1.13. What is left between the two is half of what it was:
     * 0.22 by root mean square of its logarithm, from 0.45. Past
     * eighty-five degrees it is left out, because there it says what is
     * not so: seen from the side, and with the sun behind it, a cloud is
     * hills and not a level sheet, as bright one way as another to a tenth.
     */
    fun thrown(cosine: Double, view: Double, turned: Double): Double {
        if (turned >= BACK) return 1.0
        val sun = cosine.coerceAtLeast(LEVEL)
        val eye = view.coerceAtLeast(LEVEL)
        val once = 11.1 * Math.exp(-0.087 * turned) + 1.1 * Math.exp(-0.014 * turned)
        val sheet = (3.944 - 2.5 * (sun + eye) + 10.664 * sun * eye + once) / (4.0 * (sun + eye))
        if (turned <= AHEAD) return sheet
        val t = (turned - AHEAD) / (BACK - AHEAD)
        return Math.pow(sheet, 1.0 - t * t * (3.0 - 2.0 * t))
    }

    /**
     * How far the visible picture is believed where the sun stood this
     * far from overhead, as that angle's cosine: not at all, wholly, or
     * a share.
     */
    fun daylight(cosine: Double): Float {
        val t = ((cosine - SUN_LEAST) / (SUN_ENOUGH - SUN_LEAST)).coerceIn(0.0, 1.0)
        return (t * t * (3.0 - 2.0 * t)).toFloat()
    }

    // ------------------------------------------------------- the sun's glint

    /**
     * Where the five weather satellites behind the mosaic sit over the
     * equator, in degrees east — GOES-West, GOES-East, Meteosat,
     * Meteosat over the Indian Ocean, Himawari.
     */
    val SATELLITES = doubleArrayOf(-137.2, -75.2, 0.0, 45.5, 140.7)

    /**
     * Where one's part of the mosaic gives way to the next's: half way
     * between each two. Found in the frames as well, by day: in six of
     * them, of 24 November and 13 December 2026, the visible picture's
     * greys either side of these differ by 16 in the middle of 148 bands
     * of latitude, and by 40 at the ninetieth percentile, where either
     * side of ten places in the middle of one satellite's sight they
     * differ by 11 and 36.
     */
    val SEAMS = DoubleArray(SATELLITES.size) { i ->
        val a = SATELLITES[i]
        val b = SATELLITES[(i + 1) % SATELLITES.size].let { if (it < a) it + 360.0 else it }
        val half = (a + b) / 2.0
        if (half > 180.0) half - 360.0 else half
    }

    /** How far a geostationary satellite is from the middle of the earth, in the earth's radii. */
    const val ORBIT = 6.6107

    /**
     * How rough the sea is, as Cox and Munk measured it from the sun's
     * glitter off it: the mean square slope of its facets, 0.003 +
     * 0.00512 a metre a second of wind — here seven, about what blows
     * over the open sea on an average day.
     */
    const val GLINT_SLOPES = 0.003 + 0.00512 * 7.0

    /**
     * How much the glitter adds to the clear sea's grey in the visible
     * picture where it is brightest, and the clear sea's own grey.
     * Measured at 93 east on 13 December at 11:00, where Himawari saw
     * the sea at 0.63 of the most glitter there is: 145 there, against
     * the 60 the sea was a column away in the other satellite's picture
     * — 85 for 0.63, so 135 for all of it.
     */
    const val GLINT_PEAK = 135.0
    const val CLEAR_SEA = 60

    /** The satellite whose part of the mosaic a place at [longitude] degrees east is in, as where it sits. */
    fun satelliteOver(longitude: Double): Double {
        var best = SATELLITES[0]
        var nearest = Double.MAX_VALUE
        for (at in SATELLITES) {
            val apart = Math.abs(((longitude - at) % 360.0 + 540.0) % 360.0 - 180.0)
            if (apart < nearest) {
                nearest = apart
                best = at
            }
        }
        return best
    }

    /**
     * How much of the sun's own glitter the satellite looking at a place
     * sees there, out of the most it can: one where the sea's level face
     * would throw the sun straight at it, and less the more a facet of the
     * sea has to be tilted to — e^(−tan²β/s²), Cox and Munk's law for how
     * many facets are tilted by β, s² being [GLINT_SLOPES]. Over land it
     * is not so, and nothing here knows land from sea.
     *
     * Found where it mattered: at 93 east on 13 December at 11:00 the
     * visible picture stepped from 60 to 145 from one column to the next,
     * the bright side fading over five degrees — the sea under Himawari,
     * which saw it within 12 to 17 degrees of the sun's mirror image,
     * beside the sea under the satellite over the Indian Ocean, which saw
     * it from 120 degrees away. Glitter, read as cloud; and cut off at the
     * seam, a straight cut through the cloud.
     *
     * The facet that throws the sun at the satellite faces half way
     * between the two, h = (s + v)/|s + v|, s towards the sun and v
     * towards the satellite from the place — the satellite 6.61 earth
     * radii out, not at the far end of the sky — and β is h's angle from
     * the place's own up. Not half the angle between the sun's mirror
     * image and the satellite, which it is only looking straight down:
     * with the sun low and the satellite far over, a mirror image 26
     * degrees off wants a facet tilted 32.
     */
    fun glint(latitude: Double, longitude: Double, sunLatitude: Double, sunLongitude: Double): Double =
        Sight(sunLatitude, sunLongitude).look(latitude, longitude).glint

    /**
     * A place as the satellite over it sees it with the sun over
     * [sunLatitude] and [sunLongitude]: how much of the sun's glitter —
     * see the function of that name — and what [thrown] asks for. One for
     * a whole picture, looked at place by place.
     */
    internal class Sight(sunLatitude: Double, sunLongitude: Double) {
        /** The cosine of how far the satellite is from overhead. */
        var view = 0.0
            private set

        /** How far round the light comes, from the sun by the place to the satellite, in degrees: 180 is straight back. */
        var turned = 0.0
            private set
        var glint = 0.0
            private set

        private val sunX = Math.cos(Math.toRadians(sunLatitude)) * Math.cos(Math.toRadians(sunLongitude))
        private val sunY = Math.cos(Math.toRadians(sunLatitude)) * Math.sin(Math.toRadians(sunLongitude))
        private val sunZ = Math.sin(Math.toRadians(sunLatitude))

        fun look(latitude: Double, longitude: Double): Sight {
            val la = Math.toRadians(latitude)
            val lo = Math.toRadians(longitude)
            val px = Math.cos(la) * Math.cos(lo)
            val py = Math.cos(la) * Math.sin(lo)
            val pz = Math.sin(la)
            val at = Math.toRadians(satelliteOver(longitude))
            var vx = ORBIT * Math.cos(at) - px
            var vy = ORBIT * Math.sin(at) - py
            var vz = -pz
            val vl = Math.sqrt(vx * vx + vy * vy + vz * vz)
            vx /= vl
            vy /= vl
            vz /= vl
            view = vx * px + vy * py + vz * pz
            val towards = (vx * sunX + vy * sunY + vz * sunZ).coerceIn(-1.0, 1.0)
            turned = 180.0 - Math.toDegrees(Math.acos(towards))
            // The facet half way between the two.
            val hx = sunX + vx
            val hy = sunY + vy
            val hz = sunZ + vz
            val hl = Math.sqrt(hx * hx + hy * hy + hz * hz)
            val cos = if (hl < 1e-9) 0.0 else (hx * px + hy * py + hz * pz) / hl
            glint = if (cos <= 0.0) 0.0 else Math.exp(-(1.0 - cos * cos) / (cos * cos) / GLINT_SLOPES)
            return this
        }
    }

    /**
     * How far the visible picture is believed where the glitter is
     * [glint] of the most there is: wholly with none, and not at all once
     * the glitter alone would lift the clear sea to the grey at which the
     * picture starts to read cloud with the sun and the satellite there —
     * [least], from the sea's [CLEAR_SEA], a [GLINT_PEAK] for all of it —
     * with Hermite's curve between. The infrared, which sees by cold and
     * not by light, has no glitter in it, and says the rest.
     */
    fun unglinted(glint: Double, cosine: Double, thrown: Double = 1.0): Double {
        // There is some, wherever the sun is high enough for the picture to
        // be believed at all: one grey at the least, over every place of the
        // sun and of the satellite, and it is with the sun at [SUN_LEAST].
        val room = least(cosine, thrown) - CLEAR_SEA
        val t = (GLINT_PEAK * glint / room).coerceIn(0.0, 1.0)
        return 1.0 - t * t * (3.0 - 2.0 * t)
    }

    // ------------------------------------------------------------ the seams

    /** How far from a seam the cloudier side is brought down, less and less. */
    const val SEAM_REACH_DEG = 8.0

    /** How many rows either side a seam's step is taken the middle of, to be told from a cloud's edge. */
    const val SEAM_ROWS = 10

    /** How many rows either side are asked whether a seam steps there at all. */
    const val SEAM_SURE_ROWS = 40

    /** How many of its standard errors a seam's step must be, over [SEAM_SURE_ROWS], to be believed at all. */
    const val SEAM_SURE = 2.5

    /**
     * Where two satellites' visible pictures step at their seam, the
     * lesser cloud, believed: the cloudier side brought down to the
     * other, all the way at the seam and less and less to
     * [SEAM_REACH_DEG] off, and only by as much as the visible picture
     * is [believed] at each place — measured only where it is.
     *
     * What two satellites make of one place at the edge of their sight
     * differs by day: cloud seen from far off against the sun shines
     * brighter forward than back, and the two are evened out for the sun
     * each its own way. On 13 December at 11:00, with the glitter seen
     * to, the visible picture was still 20 to 72 greys brighter on
     * Himawari's side of 93 east, all the way from twenty-five to
     * sixty-five south. The infrared sees by warmth, not by light, and
     * has no seam to speak of: over six frames its greys either side of
     * the five seams differ as much as they do either side of ten places
     * in the middle of one satellite's sight — 8 at the median, 33 and 35
     * at the ninetieth percentile — and it is left as it is.
     *
     * The step is measured row by row a pixel clear of the seam itself,
     * which the service's resampling spreads over two, less what the
     * cloud was doing either side anyway — the middle of its steps a few
     * pixels off — and the middle of [SEAM_ROWS] rows' either way is
     * taken, so that a cloud's edge crossing the seam, which is a row or
     * two of it, is not taken for one. And it is believed only as far as
     * it stands out from what a cloud's own edges make of a row: over
     * as many of [SEAM_SURE_ROWS] rows either way as the visible picture
     * is believed on, the middle of the steps has a
     * standard error of √(π/2) times their spread — the middle of their
     * differences from the middle, times 1.4826, for a spread — over
     * the root of how many; a step within [SEAM_SURE] of those is none,
     * and a bigger one is shrunk by the square of that over it, which is
     * Breiman's garrote: next to nothing off a big step, all of a small
     * one. Measured on the six frames at ten places with no seam, where
     * whatever it does is wrong: the cuts it made were 10.4 out of 255
     * by root mean square and 82 at worst taking every row's middle as
     * it came, and are now 0.53 and 15; and at 93 east the cloud steps
     * by a quarter of what it did.
     */
    internal fun believeTheLesser(raw: FloatArray, width: Int, height: Int, seam: Double, believed: FloatArray) {
        val boundary = Math.round((seam + 180.0) * width / 360.0).toInt()
        fun at(x: Int, y: Int): Float {
            val i = y * width + Math.floorMod(x, width)
            return if (believed[i] <= 0f) -1f else raw[i]
        }
        val jump = FloatArray(height) { Float.NaN }
        val steps = ArrayList<Float>()
        for (y in 0 until height) {
            val l0 = at(boundary - 3, y)
            val l1 = at(boundary - 2, y)
            val r0 = at(boundary + 1, y)
            val r1 = at(boundary + 2, y)
            if (l0 < 0f || l1 < 0f || r0 < 0f || r1 < 0f) continue
            steps.clear()
            for (x in (boundary - 10..boundary - 5) + (boundary + 3..boundary + 8)) {
                val a = at(x, y)
                val b = at(x + 1, y)
                if (a >= 0f && b >= 0f) steps += b - a
            }
            if (steps.size < 6) continue
            steps.sort()
            // From the middle of the left pair to the middle of the right
            // is four pixels: four of the cloud's own steps.
            jump[y] = (r0 + r1 - l0 - l1) / 2f - 4f * steps[steps.size / 2]
        }
        val near = ArrayList<Float>()
        val far = ArrayList<Float>()
        val reach = SEAM_REACH_DEG * width / 360.0
        for (y in 0 until height) {
            near.clear()
            for (k in maxOf(0, y - SEAM_ROWS)..minOf(height - 1, y + SEAM_ROWS)) if (!jump[k].isNaN()) near += jump[k]
            if (near.size <= SEAM_ROWS) continue
            far.clear()
            for (k in maxOf(0, y - SEAM_SURE_ROWS)..minOf(height - 1, y + SEAM_SURE_ROWS)) if (!jump[k].isNaN()) far += jump[k]
            val there = middle(far)
            for (k in far.indices) far[k] = Math.abs(far[k] - there.toFloat())
            val error = Math.sqrt(Math.PI / 2.0) * 1.4826 * middle(far) / Math.sqrt(far.size.toDouble())
            val sure = SEAM_SURE * error
            if (Math.abs(there) <= sure) continue
            val step = (middle(near) * (1.0 - (sure / there) * (sure / there))).toFloat()
            if (step == 0f) continue
            // The cloudier side, out to the reach, with the pixel beside
            // the seam on the other side, which the resampling made half
            // of each, brought down by half.
            val right = step > 0f
            val from = if (right) boundary - 1 else boundary - Math.ceil(reach).toInt() - 1
            val to = if (right) boundary + Math.ceil(reach).toInt() + 1 else boundary
            for (x in from..to) {
                val i = y * width + Math.floorMod(x, width)
                if (raw[i] < 0f) continue
                val off = Math.abs(x + 0.5 - boundary)
                val t = (off / reach).coerceIn(0.0, 1.0)
                var share = (1.0 - t * t * (3.0 - 2.0 * t)).toFloat()
                if ((x >= boundary) != right) share *= 0.5f
                share *= believed[i]
                raw[i] = maxOf(0f, raw[i] - share * Math.abs(step))
            }
        }
    }

    /** The middle of [values], half way between the two middle ones if there is an even number; sorts them. */
    private fun middle(values: ArrayList<Float>): Double {
        values.sort()
        val n = values.size
        return if (n % 2 == 1) values[n / 2].toDouble() else (values[n / 2 - 1] + values[n / 2]) / 2.0
    }

    // ------------------------------------------------------------ the field

    /**
     * The cloud the [infrared] picture alone shows over each pixel, out of
     * 255; −1 where it has nothing.
     *
     * What a cloud is colder than is the clear sky of its row or the
     * [ground] under it on a night like this, whichever is the colder: the
     * sea's own clear sky is in its row, that day's and with that day's air
     * over it, and the land's is not.
     */
    internal fun infraredCloud(infrared: IntArray, width: Int, height: Int, ground: FloatArray? = null): FloatArray {
        val none = nothing(infrared, width, height)
        val clear = clearSky(infrared, width, height)
        val raw = FloatArray(width * height) { -1f }
        for (i in raw.indices) {
            if (none[i]) continue
            val row = clear[i / width]
            val latitude = 90.0 - (i / width + 0.5) * 180.0 / height
            // White that is not nothing is the coldest cloud there is.
            raw[i] = cover(minOf(grey(infrared[i]), NO_DATA - 1), if (ground == null) row else maxOf(row, ground[i]), latitude).toFloat()
        }
        return raw
    }

    /**
     * The [visible] picture's answer put into [raw], each pixel's by as
     * much as it is believed there — by the sun's height and by the
     * glitter — and how much that is, for each.
     */
    internal fun daylit(raw: FloatArray, visible: IntArray, width: Int, height: Int, sunLatitude: Double, sunLongitude: Double): FloatArray {
        val believed = FloatArray(width * height)
        // The sun's height at a place is two numbers of its latitude and
        // one of its longitude: worked out a row and a column at a time,
        // not a quarter of a million times.
        val across = DoubleArray(width) { x ->
            Math.cos(Math.toRadians(-180.0 + (x + 0.5) * 360.0 / width - sunLongitude))
        }
        val sunSin = Math.sin(Math.toRadians(sunLatitude))
        val sunCos = Math.cos(Math.toRadians(sunLatitude))
        val sight = Sight(sunLatitude, sunLongitude)
        for (y in 0 until height) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / height
            val up = Math.sin(Math.toRadians(latitude)) * sunSin
            val round = Math.cos(Math.toRadians(latitude)) * sunCos
            for (x in 0 until width) {
                val i = y * width + x
                if (raw[i] < 0f) continue
                val g = grey(visible[i])
                if (g >= NO_DATA) continue
                val cosine = up + round * across[x]
                val sun = daylight(cosine)
                if (sun <= 0f) continue
                sight.look(latitude, -180.0 + (x + 0.5) * 360.0 / width)
                val thrown = thrown(cosine, sight.view, sight.turned)
                val share = sun * unglinted(sight.glint, cosine, thrown).toFloat()
                believed[i] = share
                raw[i] += (seen(g, cosine, thrown) - raw[i]) * share
            }
        }
        return believed
    }

    /**
     * An hour as cloud and nothing else: how much there is over each
     * pixel, out of 255, read by [SatelliteClouds.cloudAt] exactly as
     * the daily photograph's is.
     *
     * From the [infrared] picture, as it is, and the [visible] one of the
     * same hour if there is one and it is the same size, with the place
     * the sun stood over when they were taken. Each pixel is the visible
     * picture's answer by as much as the sun was up there — see
     * [daylight] — and as the satellite looking at it saw no glitter of
     * the sun off the sea there — see [glint] — and the infrared's by the
     * rest; where the visible picture has nothing, the infrared's alone;
     * and where the visible picture steps at a seam, evened out by as much
     * as it was believed — see [believeTheLesser] — so that by night,
     * when it says nothing, nothing is changed. And as much of it as is
     * [kept]: none near where the mosaic has nothing, the day's
     * photograph saying the rest there. With how cold the [ground] is at
     * that time of the year, if anybody knows — see [NormalGround].
     */
    fun field(
        infrared: IntArray,
        visible: IntArray?,
        width: Int,
        height: Int,
        sunLatitude: Double,
        sunLongitude: Double,
        kept: ByteArray = kept(infrared, width, height),
        ground: FloatArray? = null
    ): ByteArray = both(infrared, visible, width, height, sunLatitude, sunLongitude, kept, ground).first

    /**
     * That, and beside it what the [infrared] picture makes of the hour by
     * itself, which is what the wind is looked for in — see [CloudWind]. It
     * sees by night as by day, and the visible one does not: in the two of
     * them together the dawn goes over the world from one hour to the next,
     * and that is no wind. Looked for in them together an hour left out and
     * made again was 18.3 out of 255 from what it had been, in this one 17.3,
     * and in each by itself 17.1, for twice the work.
     */
    fun both(
        infrared: IntArray,
        visible: IntArray?,
        width: Int,
        height: Int,
        sunLatitude: Double,
        sunLongitude: Double,
        kept: ByteArray = kept(infrared, width, height),
        ground: FloatArray? = null
    ): Pair<ByteArray, ByteArray> {
        val n = width * height
        if (width <= 0 || height <= 0 || infrared.size != n || kept.size != n) return ByteArray(infrared.size) to ByteArray(infrared.size)
        val raw = infraredCloud(infrared, width, height, ground)
        val alone = theirs(raw, kept)
        val day = visible?.takeIf { it.size == n } ?: return alone to alone
        val believed = daylit(raw, day, width, height, sunLatitude, sunLongitude)
        for (seam in SEAMS) believeTheLesser(raw, width, height, seam, believed)
        return theirs(raw, kept) to alone
    }

    /** As much of the cloud as is [kept] of it. */
    private fun theirs(raw: FloatArray, kept: ByteArray): ByteArray = ByteArray(raw.size) { i ->
        if (raw[i] <= 0f) 0 else (raw[i] * ((kept[i].toInt() and 0xFF) / 255f) + 0.5f).toInt().coerceIn(0, 255).toByte()
    }
}
