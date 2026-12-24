package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The cuts in the hour's cloud.
 *
 * "En las fotos que has proporcionado he detectado cortes en la imagen de
 * las nubes, siguen presentes?" They were, and of two kinds, both read
 * off the frames themselves — those of 24 November and of 11:00 on 13
 * December 2026, beside these tests as the service sent them.
 *
 * Where a satellite's part of the mosaic stops short of the rest — the one
 * over the Indian Ocean saw to 66 to 70 north on 13 December, the others
 * to 72.6 — every row of the notch had enough of itself to be believed
 * whole, and the hour's cloud ended in a bite with straight sides; and
 * the JPEG's white bled into the last pixels before it as the coldest,
 * thickest cloud there is, a white rule along the edge. Now the hour
 * hands over to the day's photograph pixel by pixel, by how far each is
 * from where the mosaic has nothing — measured on the sphere, worked out
 * exactly — and believes nothing within a degree of it.
 *
 * And where two satellites' parts meet, the cloud stepped: at 93 east on
 * 13 December by up to 126 out of 255, a straight cut from the top of the
 * daylight to the bottom. Most of it was the sun's glitter off the sea,
 * which Himawari saw there and the other satellite did not — so the
 * visible picture is believed only as far as the glitter, worked out as
 * Cox and Munk have it, lets it be — and what was left, the two
 * satellites' different ways with cloud seen from far off, is evened out
 * by believing the lesser cloud at the seam: in the visible picture only,
 * and only where the step stands out from what a cloud's own edges do.
 * The infrared has no seams to speak of, and evening it out as well was
 * cutting clouds wherever their own edges stood near a seam.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudSeamsTest {

    private fun pixels(name: String): Triple<Int, Int, IntArray> {
        val raw = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        val picture = BitmapFactory.decodeByteArray(raw, 0, raw.size)!!
        val out = IntArray(picture.width * picture.height)
        picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
        return Triple(picture.width, picture.height, out)
    }

    private fun grey(g: Int) = (0xFF shl 24) or (g shl 16) or (g shl 8) or g

    private fun latitudeOf(y: Int, h: Int) = 90.0 - (y + 0.5) * 180.0 / h

    // ------------------------------------------------------ where it ends

    /**
     * The distance to the nearest place the mosaic has nothing for, against
     * every such place tried in turn: the width of a pixel cos φ of its
     * height, the picture going round east and west — on small pictures
     * with places of nothing scattered over them, including one that is
     * nearest the other way round the world.
     */
    @Test
    fun `the distance to where the mosaic has nothing is worked out exactly`() {
        val random = java.util.Random(11)
        var worst = 0.0
        for (trial in 0 until 6) {
            val w = 72
            val h = 36
            val nothing = BooleanArray(w * h) { random.nextDouble() < if (trial == 0) 0.002 else 0.03 }
            if (trial == 0) {
                nothing.fill(false)
                nothing[18 * w + 1] = true
            }
            val reach = LiveClouds.reach(nothing, w, h)
            for (y in 0 until h) for (x in 0 until w) {
                var best = Double.POSITIVE_INFINITY
                for (y2 in 0 until h) for (x2 in 0 until w) {
                    if (!nothing[y2 * w + x2]) continue
                    var dx = abs(x - x2).toDouble()
                    dx = minOf(dx, w - dx)
                    val across = dx * 360.0 / w * cos(Math.toRadians(latitudeOf(y2, h)))
                    val down = (y - y2) * 180.0 / h
                    best = minOf(best, sqrt(across * across + down * down))
                }
                worst = maxOf(worst, abs(reach[y * w + x] - best))
            }
            if (trial == 0) {
                // One place of nothing, at the second column: the last
                // column is two pixels from it, round the back.
                val width = 5.0 * cos(Math.toRadians(latitudeOf(18, h)))
                assertEquals(2 * width, reach[18 * w + (w - 1)].toDouble(), 1e-4)
            }
        }
        println("MEASURE the distance to nothing against every place tried in turn: %.2e degrees at worst".format(worst))
        assertTrue("not the distance to the nearest nothing: $worst", worst < 1e-4)
        assertTrue(LiveClouds.reach(BooleanArray(20), 5, 4).all { it == Float.POSITIVE_INFINITY })
    }

    /**
     * A notch of nothing short of the end of the mosaic — twenty to ninety
     * east, from 66 north, as on 13 December — and the hour's share of
     * each place round it: none within a degree of it, all of it five
     * degrees off, Hermite's curve between; and east and west the degrees
     * are degrees of arc, cos φ of a degree of longitude.
     */
    @Test
    fun `the hour hands over to the day pixel by pixel round a notch`() {
        val w = LiveClouds.WIDTH
        val h = LiveClouds.HEIGHT
        fun column(longitude: Double) = floor((longitude + 180.0) * w / 360.0).toInt()
        fun row(latitude: Double) = floor((90.0 - latitude) * h / 180.0).toInt()
        val picture = IntArray(w * h) { i ->
            val y = i / w
            val x = i % w
            val latitude = latitudeOf(y, h)
            val longitude = -180.0 + (x + 0.5) * 360.0 / w
            val none = abs(latitude) > 72.6 || (latitude > 66.0 && longitude > 20.0 && longitude < 90.0)
            grey(if (none) 255 else 110)
        }
        val kept = LiveClouds.kept(picture, w, h)
        fun share(x: Int, y: Int) = (kept[y * w + x].toInt() and 0xFF) / 255.0
        fun want(degrees: Double): Double {
            val t = ((degrees - LiveClouds.EDGE_DEG) / LiveClouds.FADE_DEG).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }
        // Inside the notch, nothing; just below it, nothing.
        assertEquals(0.0, share(column(55.0), row(68.0)), 0.0)
        assertEquals(0.0, share(column(55.0), row(65.6)), 0.0)
        // Three and a half degrees of arc below its lowest row, whose
        // middle is at 66.25, and seven.
        val y3 = row(66.0 - 3.0)
        val y7 = row(66.0 - 7.0)
        val below3 = 66.25 - latitudeOf(y3, h)
        println("MEASURE below the notch: %.3f at %.2f degrees, %.3f seven degrees down".format(share(column(55.0), y3), below3, share(column(55.0), y7)))
        assertEquals(3.5, below3, 1e-9)
        assertEquals(want(below3), share(column(55.0), y3), 0.005)
        assertEquals(1.0, share(column(55.0), y7), 0.0)
        // East of it at 69 north, where a degree of longitude is 0.358 of
        // arc: three degrees of arc are 8.4 of longitude.
        val y69 = row(69.0)
        val arc = 0.5 * cos(Math.toRadians(latitudeOf(y69, h)))
        // The notch's last column has its middle at 89.75 east; k pixels
        // on is k half-degrees of longitude, cos φ of that in arc — or a
        // little less to the row above, nearer the pole, where a
        // half-degree is less still: what the transform measures is
        // checked against every place in turn above, so here, that the
        // share is its curve of the distance, and the distance about k
        // half-degrees of arc.
        val reach = LiveClouds.reach(LiveClouds.nothing(picture, w, h), w, h)
        val east = (1..60).map { k -> k to share(column(90.0) + k - 1, y69) }
        val third = east.first { (k, _) -> k * arc >= 3.0 }
        val far = reach[y69 * w + column(90.0) + third.first - 1].toDouble()
        println("MEASURE east of the notch at 69 north: %.3f at %.3f degrees of arc, %d pixels out (%.3f along the row)".format(third.second, far, third.first, third.first * arc))
        assertTrue("east and west in degrees of longitude, not of arc", third.first > 15)
        assertEquals(third.first * arc, far, 0.1)
        assertEquals(want(far), third.second, 0.005)
        // Away from it all, all of it.
        assertEquals(1.0, share(column(-60.0), row(10.0)), 0.0)
        // And the day's photograph fills what the hour has not: none of
        // the hour's cloud anywhere, the day's 200 everywhere.
        val live = SatelliteClouds.Field(w, h, ByteArray(w * h), kept)
        val daily = SatelliteClouds.Field(w, h, ByteArray(w * h) { 200.toByte() })
        val both = SatelliteClouds.over(live, daily).cover
        fun cloud(x: Int, y: Int) = both[y * w + x].toInt() and 0xFF
        assertEquals("the notch is not the day's", 200, cloud(column(55.0), row(68.0)))
        assertEquals("the hour's clear sky is not the hour's", 0, cloud(column(-60.0), row(10.0)))
        val between = cloud(column(55.0), y3)
        assertEquals(Math.round((1 - share(column(55.0), y3)) * 200).toDouble(), between.toDouble(), 1.0)
    }

    /**
     * The frame of 11:00 on 13 December: within a degree of where the
     * mosaic has nothing its infrared reads as thick cloud in hundreds of
     * places — the JPEG's white, bled — and the hour
     * says nothing of any of them now; nor of the notch, which is the
     * day's photograph's.
     */
    @Test
    fun `no white rule along the end of a real frame`() {
        val (w, h, infrared) = pixels("nowcoast-ir-2026-12-13T11.jpg")
        val clear = LiveClouds.clearSky(infrared, w, h)
        val reach = LiveClouds.reach(LiveClouds.nothing(infrared, w, h), w, h)
        var bled = 0
        for (i in infrared.indices) {
            if (reach[i] == 0f || reach[i] > LiveClouds.EDGE_DEG) continue
            if (LiveClouds.cover(LiveClouds.grey(infrared[i]), clear[i / w], latitudeOf(i / w, h)) >= 120) bled++
        }
        val field = LiveClouds.field(infrared, null, w, h, 0.0, 0.0)
        var said = 0
        for (i in infrared.indices) if (reach[i] <= LiveClouds.EDGE_DEG && field[i] != 0.toByte()) said++
        // The notch: 55 east, 71 north — the mosaic stopped at 69.6 there
        // — nothing of the hour's.
        val notch = ((90.0 - 71.0) * h / 180.0).toInt() * w + ((55.0 + 180.0) * w / 360.0).toInt()
        println("MEASURE the frame of 11:00, 13 Dec: $bled pixels within a degree of nothing read as thick cloud; the hour now says $said of them")
        assertTrue("the white was not bled into the edge: $bled", bled > 50)
        assertEquals("cloud said within a degree of where the mosaic has nothing", 0, said)
        assertEquals("the notch is the hour's", 0, LiveClouds.kept(infrared, w, h)[notch].toInt())
    }

    /**
     * What is nothing is the white that reaches an end of the picture —
     * the caps and their notches — and only that. In the four frames
     * beside the tests the one white pixel that does not reach an end is
     * a hair from one — at 71.75 south, where the mosaic stops at 72.6 —
     * and is believed nowhere, being within a degree of the end; and the
     * coldest cloud in them reads one grey short of the white. A white
     * storm away from any end, made up, is cloud and not a hole.
     */
    @Test
    fun `white is nothing only where it reaches an end`() {
        val (w, h, infrared) = pixels("nowcoast-ir-2026-11-24T05.jpg")
        val none = LiveClouds.nothing(infrared, w, h)
        val kept = LiveClouds.kept(infrared, w, h)
        val alone = infrared.indices.filter { LiveClouds.grey(infrared[it]) >= LiveClouds.NO_DATA && !none[it] }
        val white = infrared.count { LiveClouds.grey(it) >= LiveClouds.NO_DATA }
        println("MEASURE the frame of 05:00, 24 Nov: $white white pixels, ${alone.size} not reaching an end, at " +
            alone.joinToString { "(%.2f, %.2f)".format(latitudeOf(it / w, h), -180.0 + (it % w + 0.5) * 360.0 / w) })
        assertTrue(alone.size <= 1)
        for (i in alone) assertEquals("white a hair from the end believed", 0, kept[i].toInt() and 0xFF)
        // The caps are nothing, all the way across.
        assertTrue((0 until w).all { none[it] && none[(h - 1) * w + it] })
        // A made-up storm whose top is as white as nothing, in the middle of the mosaic.
        val storm = infrared.copyOf()
        val middle = (h / 2) * w + w / 3
        for (dy in -2..2) for (dx in -2..2) storm[middle + dy * w + dx] = grey(250)
        assertTrue("a storm taken for nothing", !LiveClouds.nothing(storm, w, h)[middle])
        assertEquals("a hole round a storm", 255, LiveClouds.kept(storm, w, h)[middle].toInt() and 0xFF)
        val read = LiveClouds.field(storm, null, w, h, 0.0, 0.0)[middle].toInt() and 0xFF
        assertTrue("a white storm read as $read of cloud", read > 0.9 * SatelliteClouds.THICKEST)
    }

    /**
     * The visible picture is believed wholly with no glitter, not at all
     * once the glitter alone would lift the clear sea of 60 to the grey at
     * which it starts to read cloud — 120 with the sun overhead, at 60/135
     * of the most there is — and by Hermite's curve between: half at half
     * of that. With the sun lower cloud starts at a lesser grey, and it
     * takes less glitter.
     */
    @Test
    fun `the visible picture is believed as far as the glitter lets it`() {
        assertEquals(1.0, LiveClouds.unglinted(0.0, 1.0), 0.0)
        val none = 60.0 / 135.0
        assertEquals(0.0, LiveClouds.unglinted(none, 1.0), 1e-12)
        assertEquals(0.0, LiveClouds.unglinted(1.0, 1.0), 0.0)
        assertEquals(0.5, LiveClouds.unglinted(none / 2, 1.0), 1e-12)
        for (cosine in listOf(1.0, 0.5, 0.2)) {
            var last = 1.0
            for (k in 0..100) {
                val now = LiveClouds.unglinted(k / 100.0, cosine)
                assertTrue(now <= last)
                last = now
            }
        }
        val low = (LiveClouds.least(0.3) - 60.0) / 135.0
        assertTrue("no less glitter with the sun low: $low", low < none * 0.7)
        assertEquals(0.0, LiveClouds.unglinted(low, 0.3), 1e-12)
        assertEquals(0.5, LiveClouds.unglinted(low / 2, 0.3), 1e-12)
    }

    // ------------------------------------------------------- the sun's glint

    /**
     * How sharply a picture steps at a seam, band by band of latitude:
     * of the boundaries within two degrees of it, the largest median over
     * the band's rows of the step there less the median step a few pixels
     * either way. Night and nothing are left out.
     */
    private fun steps(picture: IntArray, w: Int, h: Int, seam: Double, least: Int = 20, seek: Int = 4): Map<Int, Double> {
        fun g(x: Int, y: Int) = LiveClouds.grey(picture[y * w + Math.floorMod(x, w)])
        fun lit(v: Int) = v in least until LiveClouds.NO_DATA
        fun step(b: Int, y: Int): Double? {
            val v = intArrayOf(g(b - 2, y), g(b - 1, y), g(b, y), g(b + 1, y))
            if (v.any { !lit(it) }) return null
            return (v[2] + v[3] - v[0] - v[1]) / 2.0
        }
        val nominal = Math.round((seam + 180.0) * w / 360.0).toInt()
        val out = HashMap<Int, Double>()
        for (band in 0 until 18) {
            val rows = (0 until h).filter { ((90.0 - latitudeOf(it, h)) / 10.0).toInt() == band }
            var best = 0.0
            var any = false
            for (b in nominal - seek..nominal + seek) {
                val sharp = ArrayList<Double>()
                for (y in rows) {
                    val here = step(b, y) ?: continue
                    val near = (3..8).flatMap { listOf(step(b - it, y), step(b + it, y)) }.filterNotNull().sorted()
                    if (near.size < 6) continue
                    sharp += here - near[near.size / 2]
                }
                if (sharp.size < 8) continue
                sharp.sort()
                any = true
                best = maxOf(best, abs(sharp[sharp.size / 2]))
            }
            if (any) out[85 - 10 * band] = best
        }
        return out
    }

    /**
     * A cloud's edge that crosses a seam slantwise is a cloud's edge and
     * not a seam: a band of thick cloud forty pixels wide running down
     * both pictures at forty-five degrees through the seam at 22.75 east,
     * on clear sea, with the sun overhead there — every row of it as much
     * cloud after as before, and none taken off at the seam. Taken
     * row by row, the rows where the band's edge crossed the seam would
     * have been brought down; the middle of the rows' steps is the band's
     * nothing.
     */
    @Test
    fun `a cloud's edge across a seam is not a seam`() {
        val w = LiveClouds.WIDTH
        val h = LiveClouds.HEIGHT
        val seam = Math.round((22.75 + 180.0) * w / 360.0).toInt()
        val picture = IntArray(w * h) { i ->
            val y = i / w
            val x = i % w
            val across = x - seam - (y - h / 2)
            if (y in 60 until 300 && across in -20 until 20) grey(LiveClouds.WHITE) else grey(60 + (x % 3))
        }
        val field = LiveClouds.field(picture, picture, w, h, 0.0, 22.75)
        val before = LiveClouds.infraredCloud(picture, w, h).also { LiveClouds.daylit(it, picture, w, h, 0.0, 22.75) }
        var short = 0
        for (y in 80 until 280) {
            for (k in -16 until 16) {
                val i = y * w + Math.floorMod(seam + (y - h / 2) + k, w)
                assertTrue("no band of cloud at row $y: ${before[i]}", before[i] > 130f)
                if ((field[i].toInt() and 0xFF) < before[i].toInt()) short++
            }
        }
        println("MEASURE a band of cloud slanting through a seam: $short of its pixels short of what they were")
        assertEquals("a cloud's edge taken for a seam", 0, short)
    }

    /**
     * The geometry of the glitter, worked out again: the facet that
     * throws the sun at the satellite faces half way between the two, and
     * Cox and Munk's law is e^(−tan²β/s²). With the sun over a
     * satellite's own place on the equator the level sea there throws it
     * straight back: all of it. At 11:00 on 13 December, 25 south and
     * 93.7 east is Himawari's to see, 13.3 degrees from the sun's mirror
     * image; a degree west, the satellite over the Indian Ocean's, from
     * 118 degrees away: none.
     */
    @Test
    fun `the sun's glitter off the sea, where Cox and Munk put it`() {
        assertEquals(45.5, LiveClouds.satelliteOver(93.0), 0.0)
        assertEquals(140.7, LiveClouds.satelliteOver(93.2), 0.0)
        assertEquals(-137.2, LiveClouds.satelliteOver(-178.0), 0.0)
        assertEquals(140.7, LiveClouds.satelliteOver(-178.5), 0.0)
        assertEquals(1.0, LiveClouds.glint(0.0, 140.7, 0.0, 140.7), 1e-12)
        fun worked(latitude: Double, longitude: Double, satellite: Double, sunLat: Double, sunLon: Double): Double {
            fun unit(la: Double, lo: Double) = doubleArrayOf(
                cos(Math.toRadians(la)) * cos(Math.toRadians(lo)),
                cos(Math.toRadians(la)) * kotlin.math.sin(Math.toRadians(lo)),
                kotlin.math.sin(Math.toRadians(la))
            )
            val p = unit(latitude, longitude)
            val sat = unit(0.0, satellite).map { it * 42164.0 / 6378.137 }
            val v = DoubleArray(3) { sat[it] - p[it] }
            val vl = sqrt(v.sumOf { it * it })
            val s = unit(sunLat, sunLon)
            val h = DoubleArray(3) { s[it] + v[it] / vl }
            val hl = sqrt(h.sumOf { it * it })
            val beta = Math.acos((h[0] * p[0] + h[1] * p[1] + h[2] * p[2]) / hl)
            return Math.exp(-Math.tan(beta) * Math.tan(beta) / (0.003 + 0.00512 * 7))
        }
        val at = DailyImageStore.msOf("2026-12-13")!! + 11 * LiveClouds.HOUR_MS
        val sun = Hemisphere.subsolar(at)
        val himawari = LiveClouds.glint(-25.0, 93.7, sun[0], sun[1])
        val indian = LiveClouds.glint(-25.0, 92.5, sun[0], sun[1])
        println("MEASURE the sun at (%.2f, %.2f) at 11:00 13 Dec; glitter at 25 S 93.7 E %.3f (worked %.3f), at 92.5 E %.2e".format(
            sun[0], sun[1], himawari, worked(-25.0, 93.7, 140.7, sun[0], sun[1]), indian
        ))
        assertEquals(worked(-25.0, 93.7, 140.7, sun[0], sun[1]), himawari, 1e-3)
        assertEquals(worked(-25.0, 92.5, 45.5, sun[0], sun[1]), indian, 1e-6)
        assertTrue("Himawari sees no glitter where it saw it: $himawari", himawari > 0.6)
        assertTrue(indian < 1e-6)
    }

    /**
     * Glitter is not cloud: the hour of 11:00 on 13 December, as cloud
     * the way it was made before and the way it is now. Before, the cloud
     * stepped at 93 east by up to 126 out of 255 from fifteen to sixty-five
     * south, and the glitter was cloud over a stretch of the southern
     * Indian Ocean; now the step is at most half of what it was in every
     * band and nothing in most, and half the glitter's cloud is gone —
     * and the Indian Ocean as a map, before and after, for the eye.
     */
    @Test
    fun `glitter is not cloud, and the cut at ninety-three east is gone`() {
        val (w, h, infrared) = pixels("nowcoast-ir-2026-12-13T11.jpg")
        val visible = pixels("nowcoast-vis-2026-12-13T11.jpg").third
        val at = DailyImageStore.msOf("2026-12-13")!! + 11 * LiveClouds.HOUR_MS
        val sun = Hemisphere.subsolar(at)
        val now = LiveClouds.field(infrared, visible, w, h, sun[0], sun[1])
        // As it was made: the visible picture believed by daylight alone.
        val clear = LiveClouds.clearSky(infrared, w, h)
        val kept = LiveClouds.kept(infrared, w, h)
        val sunSin = kotlin.math.sin(Math.toRadians(sun[0]))
        val sunCos = cos(Math.toRadians(sun[0]))
        val was = ByteArray(w * h) { i ->
            val y = i / w
            val x = i % w
            val share = (kept[i].toInt() and 0xFF) / 255f
            var cloud = LiveClouds.cover(LiveClouds.grey(infrared[i]), clear[y], latitudeOf(y, h)).toFloat()
            val g = LiveClouds.grey(visible[i])
            if (g < LiveClouds.NO_DATA) {
                val la = Math.toRadians(latitudeOf(y, h))
                val lo = Math.toRadians(-180.0 + (x + 0.5) * 360.0 / w - sun[1])
                val cosine = kotlin.math.sin(la) * sunSin + cos(la) * sunCos * cos(lo)
                if (cosine > 0.0) cloud += (LiveClouds.seen(g, cosine) - cloud) * LiveClouds.daylight(cosine)
            }
            (cloud * share).toInt().toByte()
        }
        fun asPicture(field: ByteArray) = IntArray(w * h) { grey(minOf(239, field[it].toInt() and 0xFF)) }
        val before = steps(asPicture(was), w, h, 93.1, least = 0, seek = 1)
        val after = steps(asPicture(now), w, h, 93.1, least = 0, seek = 1)
        println("MEASURE the cloud at 93 E, 11:00 13 Dec, step by band before -> after: " +
            before.keys.sortedDescending().filter { it in -65..-15 }.joinToString(" | ") { "%+d: %.0f -> %.0f".format(it, before[it], after[it]) })
        // The glitter's cloud: where it is strong enough that the visible
        // picture is not believed at all, the cloud is the infrared's.
        val cold = LiveClouds.field(infrared, null, w, h, sun[0], sun[1])
        val sight = LiveClouds.Sight(sun[0], sun[1])
        var glitterWas = 0.0
        var glitterNow = 0.0
        var apart = 0.0
        var worstApart = 0
        var places = 0
        for (y in 0 until h) for (x in 0 until w) {
            val longitude = -180.0 + (x + 0.5) * 360.0 / w
            val la = Math.toRadians(latitudeOf(y, h))
            val cosine = kotlin.math.sin(la) * sunSin + cos(la) * sunCos * cos(Math.toRadians(longitude - sun[1]))
            if (cosine <= 0.0) continue
            sight.look(latitudeOf(y, h), longitude)
            if (LiveClouds.unglinted(sight.glint, cosine, LiveClouds.thrown(cosine, sight.view, sight.turned)) > 0.0) continue
            places++
            glitterWas += was[y * w + x].toInt() and 0xFF
            glitterNow += now[y * w + x].toInt() and 0xFF
            val d = abs((now[y * w + x].toInt() and 0xFF) - (cold[y * w + x].toInt() and 0xFF))
            apart += d
            worstApart = maxOf(worstApart, d)
        }
        println("MEASURE where the sun's glitter blinds the visible picture, $places pixels: cloud %.0f on average before, %.0f now, %.1f from the infrared's".format(
            glitterWas / places, glitterNow / places, apart / places
        ))
        // And on the globe, from over the Indian Ocean.
        val field = SatelliteClouds.Field(w, h, now)
        val view = HemisphereView(ApplicationProvider.getApplicationContext()).apply {
            theme = ClockThemes.MIDNIGHT
            this.view = Hemisphere.View.GLOBE
            atMs = at
            hourRing = false
            showSun = false
            showMoon = false
            moonlight = false
            located = false
            zoom = Hemisphere.ZOOM_MAX
            clouds = field
            measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY))
            layout(0, 0, 900, 900)
        }
        val shot = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(shot))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "clouds-no-glitter.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        view.clouds = SatelliteClouds.Field(w, h, was)
        val before2 = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(before2))
        File(dir, "clouds-glitter-was.png").outputStream().use { before2.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // And the two fields as maps, for the eye: 30 to 160 east, the
        // equator to 65 south.
        fun map(field: ByteArray, name: String) {
            val x0 = ((30.0 + 180.0) * w / 360.0).toInt()
            val x1 = ((160.0 + 180.0) * w / 360.0).toInt()
            val y0 = h / 2
            val y1 = ((90.0 + 65.0) * h / 180.0).toInt()
            val picture = Bitmap.createBitmap(x1 - x0, y1 - y0, Bitmap.Config.ARGB_8888)
            for (y in y0 until y1) for (x in x0 until x1) picture.setPixel(x - x0, y - y0, grey(field[y * w + x].toInt() and 0xFF))
            File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        map(was, "clouds-indian-ocean-was")
        map(now, "clouds-indian-ocean-now")
        assertTrue("there was no cut to mend", (before[-25] ?: 0.0) > 30.0)
        for (band in listOf(-15, -25, -35, -45, -55, -65)) {
            val was = before[band] ?: 0.0
            val now = after[band] ?: 0.0
            // South of sixty the hour is giving way to the day's photograph,
            // and Himawari looks along the sea from nine degrees up: there
            // what a cloud throws its way is told less well, and the two
            // sides, both as thick as cloud can be before, are a little apart.
            if (band == -65) assertTrue("apart by %.1f south of sixty".format(now), now < 60.0)
            else assertTrue("the cloud still steps by %.1f at %d, from %.1f".format(now, band, was), now <= 0.5 * was + 2.0)
        }
        assertTrue("where the glitter blinds it the visible picture is still believed: ${apart / places}", apart / places < 1.0)
        // Not by a grey, anywhere: a seam evened out by the visible
        // picture leaves alone what the visible picture is not believed on.
        assertEquals("the most the cloud the glitter blinds is changed by", 0, worstApart)
        assertTrue("the glitter is still cloud", glitterNow < glitterWas * 0.6)

    }

    // ------------------------------------------------- what is a seam at all

    private val frames = listOf("2026-11-24T01", "2026-11-24T02", "2026-11-24T03", "2026-11-24T04", "2026-11-24T05", "2026-12-13T11")

    /** Ten places in the middle of one satellite's sight, twelve degrees either side of where each sits: no seam. */
    private val nowhere = LiveClouds.SATELLITES.flatMap { listOf(it - 12.0, it + 12.0) }.map { if (it < -180.0) it + 360.0 else it }

    private fun hourOf(frame: String) = DailyImageStore.msOf(frame.substring(0, 10))!! + frame.substring(11).toInt() * LiveClouds.HOUR_MS

    /**
     * How much a picture's greys either side of [seam] differ, band of ten
     * degrees by band: eleven columns a side, from two pixels off it, and
     * of the differences between the two sides' tenth, twentieth … ninetieth
     * percentiles, the middle one. Only bands [lit] on both sides by the
     * tenth percentile, if asked for.
     */
    private fun shifts(picture: IntArray, w: Int, h: Int, seam: Double, lit: Int = 0): List<Int> {
        val b = Math.round((seam + 180.0) * w / 360.0).toInt()
        val out = ArrayList<Int>()
        for (south in -65 until 65 step 10) {
            val left = ArrayList<Int>()
            val right = ArrayList<Int>()
            for (y in 0 until h) {
                val latitude = latitudeOf(y, h)
                if (latitude < south || latitude >= south + 10) continue
                for (k in 2..12) {
                    val l = LiveClouds.grey(picture[y * w + Math.floorMod(b - 1 - k, w)])
                    val r = LiveClouds.grey(picture[y * w + Math.floorMod(b + k - 1, w)])
                    if (l < LiveClouds.NO_DATA) left += l
                    if (r < LiveClouds.NO_DATA) right += r
                }
            }
            if (left.size < 100 || right.size < 100) continue
            left.sort()
            right.sort()
            if (left[left.size / 10] < lit || right[right.size / 10] < lit) continue
            val d = (1..9).map { right[it * right.size / 10] - left[it * left.size / 10] }.sorted()
            out += d[4]
        }
        return out
    }

    /**
     * The infrared has no seams to speak of, and is taken as it is. Over
     * the six frames, its greys either side of the five seams differ no
     * more than either side of ten places in the middle of one
     * satellite's sight — warmth is warmth whoever looks at it — while the
     * visible picture's, by day, differ more: light thrown off cloud
     * depends on where it is seen from. So the hour's cloud is the
     * infrared's exactly where there is no visible picture to go by.
     * Evened out as the visible picture is, it was being cut wherever a
     * cloud's own edge stood near a seam.
     */
    @Test
    fun `the infrared is taken as it is, having no seams`() {
        val irAt = ArrayList<Int>()
        val irNowhere = ArrayList<Int>()
        val seenAt = ArrayList<Int>()
        val seenNowhere = ArrayList<Int>()
        for (frame in frames) {
            val (w, h, infrared) = pixels("nowcoast-ir-$frame.jpg")
            val visible = pixels("nowcoast-vis-$frame.jpg").third
            for (seam in LiveClouds.SEAMS) {
                irAt += shifts(infrared, w, h, seam).map { abs(it) }
                seenAt += shifts(visible, w, h, seam, lit = 45).map { abs(it) }
            }
            for (place in nowhere) {
                irNowhere += shifts(infrared, w, h, place).map { abs(it) }
                seenNowhere += shifts(visible, w, h, place, lit = 45).map { abs(it) }
            }
        }
        fun summed(v: List<Int>): Pair<Int, Int> = v.sorted().let { it[it.size / 2] to it[it.size * 9 / 10] }
        val (irMiddle, irHigh) = summed(irAt)
        val (irNoMiddle, irNoHigh) = summed(irNowhere)
        val (seenMiddle, seenHigh) = summed(seenAt)
        val (seenNoMiddle, seenNoHigh) = summed(seenNowhere)
        println("MEASURE the infrared either side of the seams, ${irAt.size} bands: $irMiddle at the middle, $irHigh at the ninetieth percentile; " +
            "of ten places with none, ${irNowhere.size} bands: $irNoMiddle and $irNoHigh")
        println("MEASURE the visible picture by day either side of the seams, ${seenAt.size} bands: $seenMiddle and $seenHigh; " +
            "of the ten places, ${seenNowhere.size} bands: $seenNoMiddle and $seenNoHigh")
        assertTrue("the infrared steps at its seams", irMiddle <= irNoMiddle + 3 && irHigh <= irNoHigh + 5)
        assertTrue("the visible picture does not step at its seams", seenMiddle >= seenNoMiddle + 3 && seenHigh > seenNoHigh)
        // Taken as it is: by night, and with no visible picture, the
        // hour's cloud is the infrared's to the last pixel.
        val (w, h, infrared) = pixels("nowcoast-ir-2026-11-24T05.jpg")
        val raw = LiveClouds.infraredCloud(infrared, w, h)
        val kept = LiveClouds.kept(infrared, w, h)
        val field = LiveClouds.field(infrared, null, w, h, 0.0, 0.0)
        var apart = 0
        for (i in raw.indices) {
            val expected = if (raw[i] <= 0f) 0 else (raw[i] * ((kept[i].toInt() and 0xFF) / 255f) + 0.5f).toInt().coerceIn(0, 255)
            if ((field[i].toInt() and 0xFF) != expected) apart++
        }
        assertEquals("pixels of the infrared's cloud changed", 0, apart)
    }

    /**
     * The visible picture's seams are evened out only where they stand
     * out from what a cloud's own edges do: at the ten places in the
     * middle of one satellite's sight, in all six frames, by day — where
     * whatever the evening out does is wrong — the cut it makes beside
     * the place, row by row, is under one out of 255 by root mean square
     * and under twenty at worst. Taking every row's middle step as it
     * came, it was 10.4 and 82.
     */
    @Test
    fun `a seam's step is believed only where it stands out`() {
        var squares = 0.0
        var worst = 0.0
        var rows = 0
        var touched = 0
        for (frame in frames) {
            val (w, h, infrared) = pixels("nowcoast-ir-$frame.jpg")
            val visible = pixels("nowcoast-vis-$frame.jpg").third
            val sun = Hemisphere.subsolar(hourOf(frame))
            val day = LiveClouds.infraredCloud(infrared, w, h)
            val believed = LiveClouds.daylit(day, visible, w, h, sun[0], sun[1])
            val evened = day.copyOf()
            for (place in nowhere) LiveClouds.believeTheLesser(evened, w, h, place, believed)
            for (place in nowhere) {
                val b = Math.round((place + 180.0) * w / 360.0).toInt()
                for (y in 0 until h) {
                    val xs = intArrayOf(b - 3, b - 2, b + 1, b + 2).map { y * w + Math.floorMod(it, w) }
                    if (xs.any { day[it] < 0f || believed[it] <= 0f }) continue
                    val change = xs.map { (evened[it] - day[it]).toDouble() }
                    val cut = (change[2] + change[3] - change[0] - change[1]) / 2.0
                    squares += cut * cut
                    worst = maxOf(worst, abs(cut))
                    rows++
                    if (cut != 0.0) touched++
                }
            }
        }
        val rms = sqrt(squares / rows)
        println("MEASURE the cut made at ten places with no seam, six frames, $rows rows by day: %.2f by root mean square, %.1f at worst; %d rows touched".format(rms, worst, touched))
        assertTrue("rows by day to look at: $rows", rows > 4000)
        assertTrue("cuts made where there is no seam: %.2f by root mean square".format(rms), rms < 1.0)
        assertTrue("a cut made where there is no seam: %.1f".format(worst), worst < 20.0)
    }

    /**
     * A seam's step is measured only on rows where the visible picture is
     * believed on both sides of it. Here the right of the seam is blinded
     * on half the rows — believed nowhere — and steps there by 150, as an
     * infrared would that saw cloud where the visible picture saw none;
     * on the rest it is believed everywhere and does not step at all.
     * Nothing believed is evened out: there is no step where it is.
     */
    @Test
    fun `a step is measured only where the visible picture is believed`() {
        val w = LiveClouds.WIDTH
        val h = LiveClouds.HEIGHT
        val seam = 0.0
        val b = Math.round((seam + 180.0) * w / 360.0).toInt()
        val raw = FloatArray(w * h) { 50f }
        val believed = FloatArray(w * h) { 1f }
        for (y in 100 until 200) for (x in b until b + 40) {
            raw[y * w + x] = 200f
            believed[y * w + x] = 0f
        }
        val before = raw.copyOf()
        LiveClouds.believeTheLesser(raw, w, h, seam, believed)
        var changed = 0
        for (i in raw.indices) if (believed[i] > 0f && raw[i] != before[i]) changed++
        println("MEASURE a step of 150 where the visible picture is blinded, none where it is believed: $changed believed pixels changed")
        assertEquals("believed pixels evened out for a step only the blinded side has", 0, changed)
    }

    /**
     * And where a step is evened out, each pixel gives up as much of it
     * as the visible picture is believed there: a visible step of 70 at
     * a seam, believed everywhere but a strip half believed and a strip
     * not at all, out on the cloudier side. The half-believed pixels give
     * up exactly half of what they would wholly believed, the others
     * nothing.
     */
    @Test
    fun `a step is taken off as much as the visible picture is believed`() {
        val w = LiveClouds.WIDTH
        val h = LiveClouds.HEIGHT
        val seam = 0.0
        val b = Math.round((seam + 180.0) * w / 360.0).toInt()
        fun picture() = FloatArray(w * h).also { raw ->
            for (y in 0 until h) for (x in 0 until w) raw[y * w + x] = if (y in 120 until 240 && x in b until b + 60) 120f else 50f
        }
        val half = (b + 5)..(b + 7)
        val none = (b + 10)..(b + 12)
        val believed = FloatArray(w * h) { i ->
            val x = i % w
            when (x) {
                in half -> 0.5f
                in none -> 0f
                else -> 1f
            }
        }
        val whole = picture().also { LiveClouds.believeTheLesser(it, w, h, seam, FloatArray(w * h) { 1f }) }
        val partly = picture().also { LiveClouds.believeTheLesser(it, w, h, seam, believed) }
        val start = picture()
        var halved = 0
        var wrong = 0
        var kept = 0
        for (y in 120 until 240) {
            for (x in half) {
                val i = y * w + x
                val full = start[i] - whole[i]
                if (full > 1f) halved++
                if (Math.abs((start[i] - partly[i]) - 0.5f * full) > 1e-3f) wrong++
            }
            for (x in none) {
                val i = y * w + x
                if (partly[i] != start[i]) wrong++ else kept++
            }
        }
        println("MEASURE a visible step of 70 evened out: $halved half-believed pixels gave up half of it, $kept not believed kept it all, $wrong otherwise")
        assertTrue("the step was not evened out where it was believed: $halved", halved > 100)
        assertEquals("pixels that gave up other than their share", 0, wrong)
    }
}
