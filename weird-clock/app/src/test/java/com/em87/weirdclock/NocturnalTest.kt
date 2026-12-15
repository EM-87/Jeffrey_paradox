package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import java.util.Calendar
import java.util.TimeZone

/**
 * The sundial at night — see [Nocturnal] — checked against the books it
 * was worked from, and then looked at.
 *
 * The sidereal time against the IAU's own SOFA library and against Meeus,
 * the precession against Meeus's θ Persei, the colours against the CIE's
 * Illuminant A and the sRGB standard's matrix the other way round; then
 * the turning of the sky, which way round each pole, and the ring of
 * hours against the sun's right ascension from [Ephemeris], which knows
 * nothing of sidereal time. And then the drawing: the ground over exactly
 * the stars below the horizon, the arm's line through the pointer and
 * round it, the night coming over the dial with the twilight, and going
 * down with the rest of it in night mode.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NocturnalTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, mo - 1, d, h, mi, s)
        }.timeInMillis

    private fun deg(rad: Double): Double = Math.toDegrees(rad)

    private fun wrap180(d: Double): Double {
        val x = d - 360.0 * Math.floor((d + 180.0) / 360.0)
        return if (x == -180.0) 180.0 else x
    }

    /** Just after the midnight between the 15th and 16th of December, in Madrid and in UT. */
    private val midnight = utc(2026, 12, 16, 0, 10)

    /** The same night's midnight in Sydney, 151° east. */
    private val sydneyMidnight = utc(2026, 12, 15, 13, 50)

    @Test
    fun `the sidereal time is SOFA's to a picoradian, and Meeus's to a tenth of a second of arc`() {
        // The IAU SOFA library's own tests (t_sofa_c.c): iauEra00 at MJD
        // 54388, and iauGmst06 at MJD 53736, UT1 and TT both.
        assertEquals(0.4022837240028158102, Nocturnal.era(2_400_000.5 + 54_388.0), 1e-12)
        val jd = 2_400_000.5 + 53_736.0
        assertEquals(1.754174971870091203, Nocturnal.gmst(jd, (jd - 2_451_545.0) / 36_525.0), 1e-12)
        // Meeus, Astronomical Algorithms, examples 12.a and 12.b: 1987
        // April 10 at 0h and at 19h21m UT. His is the IAU 1982 expression;
        // the IERS 2010 one adds a constant of 0.0145″ and the rate of
        // precession corrected in 2000 by 0.3″ a century, and in 1987 the
        // two are 0.05″ apart.
        val a = deg(Nocturnal.gmst(utc(1987, 4, 10, 0, 0)))
        val b = deg(Nocturnal.gmst(utc(1987, 4, 10, 19, 21)))
        println("MEASURE gmst − Meeus 12.a ${(a - 197.693195) * 3600}″, 12.b ${(b - 128.7378734) * 3600}″")
        assertEquals(197.693195, a, 0.1 / 3600)
        assertEquals(128.7378734, b, 0.1 / 3600)
    }

    @Test
    fun `a star is carried to the date as Meeus carries θ Persei, by the IAU 2006 angles`() {
        // Meeus, example 21.b: θ Persei from J2000.0 to 2028 November 13.19
        // TD, with its proper motion.
        val t = (2_462_088.69 - 2_451_545.0) / 36_525.0
        val years = t * 100.0
        val arcsec = Math.PI / 648_000.0
        val ra0 = Math.toRadians((2.0 + 44.0 / 60.0 + 11.986 / 3600.0) * 15.0) + 0.03425 * 15.0 * years * arcsec
        val dec0 = Math.toRadians(49.0 + 13.0 / 60.0 + 42.48 / 3600.0) - 0.0895 * years * arcsec
        val out = DoubleArray(2)
        Nocturnal.precess(ra0, dec0, t, out)
        val ra = (2.0 + 46.0 / 60.0 + 11.331 / 3600.0) * 15.0
        val dec = 49.0 + 20.0 / 60.0 + 54.54 / 3600.0
        val dRa = (deg(out[0]) - ra) * 3600.0 * Math.cos(out[1])
        val dDec = (deg(out[1]) - dec) * 3600.0
        println("MEASURE θ Per, IAU 2006 − Meeus: α·cos δ $dRa″, δ $dDec″")
        // His angles are Lieske's, of 1976; the IAU 2006 ones differ by
        // that same 0.3″ a century of precession: 0.07″ and 0.04″ here.
        assertEquals(0.0, dRa, 0.1)
        assertEquals(0.0, dDec, 0.1)
        // And from the catalogue, whose place is rounded to a tenth of a
        // second of time and a second of arc — half a second of arc either
        // way — and whose proper motion in right ascension is already
        // times cos δ.
        Nocturnal.meanPlace(Nocturnal.indexOf(799), t, out)
        val cRa = (deg(out[0]) - ra) * 3600.0 * Math.cos(out[1])
        val cDec = (deg(out[1]) - dec) * 3600.0
        println("MEASURE θ Per from the catalogue − Meeus: α·cos δ $cRa″, δ $cDec″")
        assertEquals(0.0, cRa, 1.0)
        assertEquals(0.0, cDec, 1.0)
    }

    @Test
    fun `facing the north pole the sky turns anticlockwise, and facing the south clockwise`() {
        val north = Nocturnal.Sky(midnight, MADRID_LAT, MADRID_LON)
        val south = Nocturnal.Sky(midnight, SYDNEY_LAT, SYDNEY_LON)
        val out = DoubleArray(3)
        // On the meridian, at its upper culmination: straight up from the
        // pole, towards the zenith, and as high as that declination gets.
        north.placeOf(north.lst, Math.toRadians(60.0), out)
        assertEquals(0.0, wrap180(deg(out[1])), 1e-9)
        assertEquals(90.0 - Math.abs(MADRID_LAT - 60.0), deg(out[2]), 1e-9)
        south.placeOf(south.lst, Math.toRadians(-60.0), out)
        assertEquals(0.0, wrap180(deg(out[1])), 1e-9)
        assertEquals(90.0 - Math.abs(SYDNEY_LAT + 60.0), deg(out[2]), 1e-9)
        // Six hours before it, in the east: to the right of the pole facing
        // north, to the left facing south.
        north.placeOf(north.lst + Math.PI / 2.0, Math.toRadians(60.0), out)
        assertEquals(90.0, wrap180(deg(out[1])), 1e-9)
        south.placeOf(south.lst + Math.PI / 2.0, Math.toRadians(-60.0), out)
        assertEquals(-90.0, wrap180(deg(out[1])), 1e-9)
        // And an hour later the sky has turned by a sidereal hour, 15.041°:
        // Dubhe anticlockwise, Acrux clockwise.
        fun angle(hr: Int, ms: Long, lat: Double, lon: Double): Double {
            Nocturnal.Sky(ms, lat, lon).place(Nocturnal.indexOf(hr), out)
            return deg(out[1])
        }
        val hour = 15.0 * 1.00273781191135448
        val later = midnight + 3_600_000L
        val dubhe = wrap180(angle(Nocturnal.NORTH_POINTER, later, MADRID_LAT, MADRID_LON) - angle(Nocturnal.NORTH_POINTER, midnight, MADRID_LAT, MADRID_LON))
        val acrux = wrap180(angle(Nocturnal.SOUTH_POINTER, later, SYDNEY_LAT, SYDNEY_LON) - angle(Nocturnal.SOUTH_POINTER, midnight, SYDNEY_LAT, SYDNEY_LON))
        println("MEASURE an hour turns Dubhe by $dubhe°, Acrux by $acrux°")
        assertEquals(-hour, dubhe, 1e-5)
        assertEquals(hour, acrux, 1e-5)
        // Tonight, at midnight in Madrid, the Plough stands to the east of
        // the pole, rising: Dubhe's right ascension is 11h, the sun's 17h½,
        // and midnight puts 5h½ on the meridian.
        val now = angle(Nocturnal.NORTH_POINTER, midnight, MADRID_LAT, MADRID_LON)
        println("MEASURE Dubhe at Madrid's midnight: ${wrap180(now)}° from up")
        assertTrue("Dubhe at ${wrap180(now)}°", wrap180(now) in 70.0..95.0)
    }

    @Test
    fun `the ring is turned by the sun, so the arm reads the sun's own time`() {
        // The ring turned to the date puts midnight where the pointer stands
        // when the sun is on the meridian below the pole: 180° + α★ − α☉
        // from up facing north, the other way round facing south — at any
        // hour of the night, anywhere along the parallel. The sun's right
        // ascension from [Ephemeris], which knows nothing of sidereal time.
        val out = DoubleArray(3)
        val radec = DoubleArray(2)
        val cases = listOf(
            Triple(midnight, MADRID_LAT, MADRID_LON),
            Triple(utc(2026, 12, 15, 21, 0), MADRID_LAT, MADRID_LON),
            Triple(utc(2026, 6, 21, 23, 0), MADRID_LAT, MADRID_LON),
            Triple(utc(2027, 3, 1, 4, 0), 59.33, 18.07),
            Triple(sydneyMidnight, SYDNEY_LAT, SYDNEY_LON),
            Triple(utc(2027, 7, 1, 12, 0), -34.6, -58.4)
        )
        for ((ms, lat, lon) in cases) {
            val sky = Nocturnal.Sky(ms, lat, lon)
            val arm = Nocturnal.armAngle(sky, out)
            val now = Nocturnal.solarHours(ms, lon)
            val zero = deg(Nocturnal.ringAngle(0.0, arm, now, sky.north))
            Nocturnal.meanPlace(Nocturnal.indexOf(if (sky.north) Nocturnal.NORTH_POINTER else Nocturnal.SOUTH_POINTER), sky.t, radec)
            val expected = (180.0 + deg(radec[0]) - Ephemeris.sunRightAscensionDeg(ms)).let { if (sky.north) it else -it }
            val off = wrap180(zero - expected)
            println("MEASURE ring's midnight − (180° + α★ − α☉) at $lat, $lon: $off° (${off * 240.0} s)")
            assertEquals(0.0, off, 0.02)
        }
        // And through a night: the ring set at nine in the evening still
        // reads the sun's time at three in the morning, to within the
        // sun's own motion along the sky meanwhile — about a minute.
        val evening = utc(2026, 12, 15, 21, 0)
        val first = Nocturnal.Sky(evening, MADRID_LAT, MADRID_LON)
        val arm0 = Nocturnal.armAngle(first, out)
        val now0 = Nocturnal.solarHours(evening, MADRID_LON)
        var last = 0.0
        for (h in 1..6) {
            val ms = evening + h * 3_600_000L
            val arm = Nocturnal.armAngle(Nocturnal.Sky(ms, MADRID_LAT, MADRID_LON), out)
            val read = Nocturnal.hoursAt(arm, arm0, now0, true)
            val sun = Nocturnal.solarHours(ms, MADRID_LON)
            val minutes = wrap180((read - sun) * 15.0) / 15.0 * 60.0
            println("MEASURE ring set at 21h, read ${h}h later: $minutes min from the sun's time")
            assertEquals(0.0, minutes, 1.5)
            last = minutes
        }
        // Not nought: the setting for the date is what it is for.
        assertTrue("ring drift over six hours: $last min", Math.abs(last) > 0.5)
    }

    @Test
    fun `the night comes over the dial with the twilight`() {
        assertEquals(0.0, Nocturnal.nightness(5.0), 0.0)
        assertEquals(0.0, Nocturnal.nightness(-2.0), 0.0)
        assertEquals(0.5, Nocturnal.nightness(-6.0), 1e-12)
        assertEquals(1.0, Nocturnal.nightness(-10.0), 0.0)
        assertEquals(1.0, Nocturnal.nightness(-40.0), 0.0)
        // Smoothly, without a step at either end of it.
        assertTrue(Nocturnal.nightness(-2.1) < 0.002)
        assertTrue(Nocturnal.nightness(-9.9) > 0.998)
    }

    @Test
    fun `each star is the colour of a black body at its temperature`() {
        // The Sun, B−V 0.653 ± 0.003 (Ramírez et al. 2012), is 5772 K (IAU
        // 2015 B3); the ±0.003 is ±11 K.
        val sun = Nocturnal.temperature(0.653)
        println("MEASURE T(B−V 0.653) = $sun K")
        assertEquals(5772.0, sun, 15.0)
        // CIE Illuminant A is a Planckian radiator: 2848 K with the c₂ of
        // its definition, 1.435 cm·K, which is 2855.5 K with today's; its
        // chromaticity x 0.44757, y 0.40745.
        val xy = DoubleArray(3)
        Nocturnal.planckXy(1.438777e-2 / (1.435e-2 / 2848.0), xy)
        println("MEASURE Illuminant A by the splines: ${xy[0] - 0.44757}, ${xy[1] - 0.40745}")
        assertEquals(0.44757, xy[0], 1e-3)
        assertEquals(0.40745, xy[1], 1e-3)
        // And the colour on the screen is that chromaticity: taken back
        // through the standard's curve and its matrix the other way, from
        // sRGB to XYZ, it comes home.
        val c = DoubleArray(3)
        for (kelvin in listOf(2000.0, 3000.0, 4600.0, 6500.0, 10000.0, 25000.0)) {
            Nocturnal.blackBody(kelvin, c)
            fun linear(v: Double) = if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            val r = linear(c[0])
            val g = linear(c[1])
            val b = linear(c[2])
            val x = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
            val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
            val z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b
            Nocturnal.planckXy(kelvin, xy)
            assertEquals("x at $kelvin K", xy[0], x / (x + y + z), 1e-4)
            assertEquals("y at $kelvin K", xy[1], y / (x + y + z), 1e-4)
            assertEquals(1.0, maxOf(c[0], c[1], c[2]), 1e-12)
        }
        // Red the cool ones and blue the hot.
        Nocturnal.blackBody(3000.0, c)
        assertTrue(c[0] > c[1] && c[1] > c[2])
        Nocturnal.blackBody(15000.0, c)
        assertTrue(c[2] > c[1] && c[1] > c[0])
    }

    private val side = 1000
    private val r = 450f

    private fun drawn(ms: Long, lat: Double, lon: Double, theme: ClockTheme = ClockThemes.MIDNIGHT): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        Nocturnal.draw(canvas, side / 2f, side / 2f, r, ms, lat, lon, true, theme, Nocturnal.Paints())
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The brightest channel of the brightest pixel within [reach] of ([x], [y]). */
    private fun brightest(bitmap: Bitmap, x: Float, y: Float, reach: Int = 1): Int {
        var most = 0
        for (dy in -reach..reach) for (dx in -reach..reach) {
            val c = bitmap.getPixel(Math.round(x) + dx, Math.round(y) + dy)
            most = maxOf(most, Color.red(c), Color.green(c), Color.blue(c))
        }
        return most
    }

    @Test
    fun `the ground lies over exactly the stars below the horizon`() {
        val rw = r * Nocturnal.WINDOW
        val out = DoubleArray(3)
        var below = 0
        var above = 0
        for (ms in listOf(midnight, midnight + 6 * 3_600_000L, midnight - 6 * 3_600_000L)) {
            val bitmap = drawn(ms, MADRID_LAT, MADRID_LON)
            val sky = Nocturnal.Sky(ms, MADRID_LAT, MADRID_LON)
            val arm = Nocturnal.armAngle(sky, out)
            for (i in 0 until Nocturnal.count) {
                if (Nocturnal.magnitude(i) > 4.0) continue
                sky.place(i, out)
                if (out[0] > Math.toRadians(Nocturnal.REACH_DEG - 1.0)) continue
                val rho = Nocturnal.projected(out[0]) * rw
                val dx = rho * Math.sin(out[1])
                val dy = -rho * Math.cos(out[1])
                // Not under the arm, the sighting hole or the word at the foot.
                val along = dx * Math.sin(arm) - dy * Math.cos(arm)
                val across = dx * Math.cos(arm) + dy * Math.sin(arm)
                if (along > 0 && Math.abs(across) < r * 0.05) continue
                if (rho < r * 0.05) continue
                if (Math.abs(dx) < r * 0.16 && dy > rw * 0.9 - r * 0.05 && dy < rw * 0.9 + r * 0.02) continue
                val alt = deg(out[2])
                val seen = brightest(bitmap, (side / 2 + dx).toFloat(), (side / 2 + dy).toFloat())
                if (alt < -1.5) {
                    below++
                    assertTrue("HR ${Nocturnal.hr(i)} at $alt° shows $seen through the ground", seen < 90)
                } else if (alt > 1.5) {
                    above++
                    assertTrue("HR ${Nocturnal.hr(i)} at $alt° is only $seen bright", seen > 120)
                }
            }
        }
        println("MEASURE stars checked: $below below the horizon, $above above")
        assertTrue("below $below", below >= 5)
        assertTrue("above $above", above >= 30)
    }

    @Test
    fun `the arm's line runs from the pole through the pointer, broken round it`() {
        for ((ms, lat, lon) in listOf(
            Triple(midnight, MADRID_LAT, MADRID_LON),
            Triple(sydneyMidnight, SYDNEY_LAT, SYDNEY_LON)
        )) {
            val bitmap = drawn(ms, lat, lon)
            val sky = Nocturnal.Sky(ms, lat, lon)
            val out = DoubleArray(3)
            val arm = Nocturnal.armAngle(sky, out)
            val star = Nocturnal.projected(out[0]).toFloat() * r * Nocturnal.WINDOW
            val sa = Math.sin(arm).toFloat()
            val ca = Math.cos(arm).toFloat()
            fun at(d: Float) = Pair(side / 2f + sa * d, side / 2f - ca * d)
            fun brass(c: Int) = Color.red(c) > 140 && Color.red(c) - Color.blue(c) > 50
            fun brassNear(d: Float): Boolean {
                val (x, y) = at(d)
                for (j in -1..1) for (i in -1..1) if (brass(bitmap.getPixel(Math.round(x) + i, Math.round(y) + j))) return true
                return false
            }
            // Where every star stands, to keep away from them.
            val rw = r * Nocturnal.WINDOW
            val stars = ArrayList<Pair<Float, Float>>()
            val place = DoubleArray(3)
            for (i in 0 until Nocturnal.count) {
                sky.place(i, place)
                if (place[0] > Math.toRadians(Nocturnal.REACH_DEG + 1.0)) continue
                val rho = Nocturnal.projected(place[0]) * rw
                stars.add(Pair((side / 2 + rho * Math.sin(place[1])).toFloat(), (side / 2 - rho * Math.cos(place[1])).toFloat()))
            }
            // The star, in sight.
            val (sx, sy) = at(star)
            val seen = brightest(bitmap, sx, sy)
            println("MEASURE pointer at ${star / r} r, brightness $seen")
            assertTrue("the pointer is hidden: $seen", seen > 200)
            // The line all the way from the rivet to the arm's point among
            // the ticks, wherever no star is near it.
            var checked = 0
            var d = 0.07f * r
            while (d < 0.88f * r) {
                val (x, y) = at(d)
                if (stars.none { Math.hypot((it.first - x).toDouble(), (it.second - y).toDouble()) < 0.03 * r }) {
                    assertTrue("no brass on the line at ${d / r} r", brassNear(d))
                    checked++
                }
                d += 0.02f * r
            }
            println("MEASURE line checked at $checked places")
            assertTrue(checked > 15)
            // And not over the pointer.
            for (gap in listOf(star - 0.012f * r, star + 0.012f * r)) {
                assertTrue("brass over the star at ${gap / r} r", !brassNear(gap))
            }
        }
    }

    /** The mean of each channel over the 8×8 block of pixels about ([x], [y]): the dithering's average, the value it stands for. */
    private fun block(pixels: IntArray, size: Int, x: Int, y: Int): DoubleArray {
        val sum = DoubleArray(3)
        for (j in y - 4 until y + 4) for (i in x - 4 until x + 4) {
            val c = pixels[j * size + i]
            sum[0] += Color.red(c); sum[1] += Color.green(c); sum[2] += Color.blue(c)
        }
        return DoubleArray(3) { sum[it] / 64.0 }
    }

    @Test
    fun `the sky is darkest overhead and brightest towards the horizon, by its own light`() {
        // Krisciunas and Schaefer (1991): X = (1 − 0.96 sin²Z)^−½, and
        // B = X·10^(−0.4·0.172·(X − 1)) of the zenith's.
        assertEquals(1.0, Nocturnal.skyGlow(0.0), 1e-12)
        assertEquals(1.64135, Nocturnal.skyGlow(Math.toRadians(60.0)), 1e-5)
        assertEquals(2.65320, Nocturnal.skyGlow(Math.toRadians(90.0)), 1e-5)
        // And in the window, from Madrid: thirty degrees above the pole, at
        // an altitude of 70.4°; thirty below it, 10.4° — the light of each
        // in linear light, as the dithering averages it out.
        val size = 800
        val pixels = Nocturnal.skyPixels(size, MADRID_LAT)
        val share = Nocturnal.projected(Math.toRadians(30.0))
        val up = block(pixels, size, size / 2, (size / 2 * (1.0 - share)).toInt())
        val down = block(pixels, size, size / 2, (size / 2 * (1.0 + share)).toInt())
        fun linear(v: Double) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        val ratio = linear(down[2]) / linear(up[2])
        val expected = Nocturnal.skyGlow(Math.toRadians(90.0 - (MADRID_LAT - 30.0))) / Nocturnal.skyGlow(Math.toRadians(90.0 - (MADRID_LAT + 30.0)))
        println("MEASURE sky at 70.4° ${up.toList()}, at 10.4° ${down.toList()}; light ratio $ratio, the model's $expected")
        assertEquals(expected, ratio, expected * 0.03)
        assertTrue(down[0] > up[0] && down[1] > up[1] && down[2] > up[2])
    }

    @Test
    fun `the sky's light is dithered, not stepped in rings`() {
        // Down the middle of the window, where the light changes slowly: in
        // a row of eight pixels the two values either side of the true one,
        // not one value for a band of rows and then the next. A row holds
        // eight of the matrix's sixty-four thresholds, so two rows in three
        // show both: none would, undithered.
        val size = 800
        val pixels = Nocturnal.skyPixels(size, MADRID_LAT)
        var mixed = 0
        var rows = 0
        for (j in 100 until 700) {
            val seen = HashSet<Int>()
            for (i in 396 until 404) seen.add(pixels[j * size + i] and 0xFF)
            rows++
            if (seen.size > 1) mixed++
        }
        println("MEASURE rows of the blue mixed: $mixed of $rows")
        assertTrue(mixed > rows / 2)
    }

    @Test
    fun `on the equator, where the flat dial has no shadow to cast, the stars come out all the same`() {
        val equator = dial(midnight, 0.5, -78.5)
        assertTrue(Sundial.collapses(equator.kind, 0.5))
        val sky = patch(shot(equator), 560, 600 - (1000 * 0.42f * 0.3f).toInt())
        assertEquals(1.0, equator.nightDrawn, 0.0)
        assertTrue("no sky: ${sky.toList()}", sky[2] > sky[0] + 15)
    }

    @Test
    fun `the hour under the arm can be read, and the hours of tonight's night are the bright ones`() {
        val out = DoubleArray(3)
        fun angleOf(ms: Long, hour: Double, lat: Double, lon: Double): Double {
            val sky = Nocturnal.Sky(ms, lat, lon)
            val arm = Nocturnal.armAngle(sky, out)
            return Nocturnal.ringAngle(hour, arm, Nocturnal.solarHours(ms, lon), sky.north)
        }
        fun brass(c: Int) = Color.red(c) > 140 && Color.red(c) - Color.blue(c) > 50
        // The brass in the part of the ring a numeral stands in, from the
        // ticks' ends out, three degrees either side of it.
        fun brassAt(bitmap: Bitmap, angle: Double): Int {
            var n = 0
            var rr = (Nocturnal.WINDOW + Nocturnal.TICK + 0.004f) * r
            while (rr < 0.99f * r) {
                var d = -3.0
                while (d <= 3.0) {
                    val a = angle + Math.toRadians(d)
                    if (brass(bitmap.getPixel(Math.round(side / 2f + rr * Math.sin(a).toFloat()), Math.round(side / 2f - rr * Math.cos(a).toFloat())))) n++
                    d += 0.05
                }
                rr += 0.5f
            }
            return n
        }
        // Midnight's numeral with the arm on it, and an hour later with the
        // arm gone on: as much brass in both, the numeral's and no more.
        val later = midnight + 3_600_000L
        val now = Nocturnal.solarHours(midnight, MADRID_LON)
        val on = brassAt(drawn(midnight, MADRID_LAT, MADRID_LON), angleOf(midnight, now, MADRID_LAT, MADRID_LON))
        val off = brassAt(drawn(later, MADRID_LAT, MADRID_LON), angleOf(later, now, MADRID_LAT, MADRID_LON))
        println("MEASURE brass round the hour under the arm: $on, the same hour an hour later: $off")
        assertTrue("nothing there to read: $off", off > 100)
        assertTrue("the arm covers the hour it points at: $on against $off", Math.abs(on - off) <= off / 10 + 5)
        // Eight in the evening is night in December and twilight in June;
        // ten is night in both, one in the afternoon in neither.
        assertEquals(1.0, Nocturnal.nightAt(20.0, -23.3, MADRID_LAT), 1e-9)
        assertEquals(1.0, Nocturnal.nightAt(22.0, 23.4, MADRID_LAT), 1e-9)
        assertEquals(0.0, Nocturnal.nightAt(13.0, -23.3, MADRID_LAT), 1e-9)
        val june = Nocturnal.nightAt(20.0, 23.4, MADRID_LAT)
        println("MEASURE how night it is at 8 pm in June in Madrid: $june")
        assertTrue(june > 0.1 && june < 0.6)
        // And so on the ring: in June the VIII of the evening is fainter
        // than the X.
        val summer = utc(2026, 6, 21, 23, 0)
        val ring = drawn(summer, MADRID_LAT, MADRID_LON)
        fun lightOf(hour: Double): Int {
            val a = angleOf(summer, hour, MADRID_LAT, MADRID_LON)
            val at = Nocturnal.NUMERALS * r
            return brightest(ring, side / 2f + at * Math.sin(a).toFloat(), side / 2f - at * Math.cos(a).toFloat(), (0.02f * r).toInt())
        }
        val faint = lightOf(20.0)
        val bright = lightOf(22.0)
        println("MEASURE June's VIII at $faint, X at $bright")
        assertTrue(bright - faint > 30)
    }

    private fun dial(at: Long, lat: Double, lon: Double, theme: ClockTheme = ClockThemes.MIDNIGHT): SundialView =
        SundialView(context).apply {
            this.theme = theme
            latitude = lat
            longitude = lon
            atMs = at
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1000, 1200)
        }

    private fun shot(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** The median of each channel over a patch, which no one star can move. */
    private fun patch(bitmap: Bitmap, x: Int, y: Int, half: Int = 6): IntArray {
        val rs = ArrayList<Int>()
        val gs = ArrayList<Int>()
        val bs = ArrayList<Int>()
        for (j in y - half..y + half) for (i in x - half..x + half) {
            val c = bitmap.getPixel(i, j)
            rs.add(Color.red(c)); gs.add(Color.green(c)); bs.add(Color.blue(c))
        }
        rs.sort(); gs.sort(); bs.sort()
        return intArrayOf(rs[rs.size / 2], gs[gs.size / 2], bs[bs.size / 2])
    }

    /** When the sun is [altitude] degrees up in Madrid, on the evening of the 15th of December. */
    private fun sunAt(altitude: Double): Long {
        var lo = utc(2026, 12, 15, 16, 0)
        var hi = utc(2026, 12, 15, 19, 0)
        while (hi - lo > 1000L) {
            val mid = (lo + hi) / 2
            if (SolarTime.position(MADRID_LAT, MADRID_LON, mid).altitudeDeg > altitude) lo = mid else hi = mid
        }
        return lo
    }

    @Test
    fun `the nocturnal stands over the dial as the twilight goes`() {
        // Above the pole, inside the window, where the ground never comes in Madrid.
        val x = 560
        val y = 600 - (1000 * 0.42f * 0.3f).toInt()
        val day = dial(utc(2026, 12, 15, 12, 0), MADRID_LAT, MADRID_LON)
        val dayPatch = patch(shot(day), x, y)
        assertEquals(0.0, day.nightDrawn, 0.0)
        assertEquals("by day the night was worked out to be drawn at nothing", 0, day.nightsDrawn)
        val dusk = dial(sunAt(-1.0), MADRID_LAT, MADRID_LON)
        val duskPatch = patch(shot(dusk), x, y)
        assertEquals(0.0, dusk.nightDrawn, 0.0)
        val half = dial(sunAt(-6.0), MADRID_LAT, MADRID_LON)
        val halfPatch = patch(shot(half), x, y)
        val night = dial(midnight, MADRID_LAT, MADRID_LON)
        val nightPatch = patch(shot(night), x, y)
        assertEquals(1.0, night.nightDrawn, 0.0)
        assertEquals(1, night.nightsDrawn)
        println("MEASURE nightDrawn at −6°: ${half.nightDrawn}; patches day ${dayPatch.toList()} dusk ${duskPatch.toList()} half ${halfPatch.toList()} night ${nightPatch.toList()}")
        assertEquals(0.5, half.nightDrawn, 0.005)
        // At night the window: the deep blue of the sky.
        assertTrue(nightPatch[2] > nightPatch[0] + 15 && nightPatch[2] < 90)
        // Half way through the twilight, half of each.
        for (k in 0..2) assertEquals((duskPatch[k] + nightPatch[k]) / 2.0, halfPatch[k].toDouble(), 3.0)
    }

    @Test
    fun `in night mode the nocturnal goes down to thirty per cent with the rest of the dial`() {
        val lit = drawn(midnight, MADRID_LAT, MADRID_LON, ClockThemes.MIDNIGHT)
        val dimmed = drawn(midnight, MADRID_LAT, MADRID_LON, ClockThemes.dim(ClockThemes.MIDNIGHT))
        var compared = 0
        for (y in 100 until 900 step 7) for (x in 100 until 900 step 7) {
            val a = lit.getPixel(x, y)
            val b = dimmed.getPixel(x, y)
            for (shift in intArrayOf(16, 8, 0)) {
                val full = (a shr shift) and 0xFF
                val down = (b shr shift) and 0xFF
                assertEquals("at $x,$y", full * 0.30, down.toDouble(), 1.5)
            }
            compared++
        }
        assertTrue(compared > 10_000)
    }

    @Test
    fun `pictures of it, north and south, at night and in the twilight`() {
        save(drawn(midnight, MADRID_LAT, MADRID_LON), "nocturnal-madrid-midnight")
        save(drawn(midnight + 3_600_000L, MADRID_LAT, MADRID_LON), "nocturnal-madrid-1am")
        save(drawn(midnight + 4 * 3_600_000L, MADRID_LAT, MADRID_LON), "nocturnal-madrid-4am")
        save(drawn(sydneyMidnight, SYDNEY_LAT, SYDNEY_LON), "nocturnal-sydney-midnight")
        save(drawn(midnight, 0.5, -78.5), "nocturnal-quito-midnight")
        save(shot(dial(midnight, MADRID_LAT, MADRID_LON)), "nocturnal-sundial-night")
        save(shot(dial(midnight, MADRID_LAT, MADRID_LON, ClockThemes.IVORY)), "nocturnal-sundial-night-ivory")
        save(shot(dial(sunAt(-6.0), MADRID_LAT, MADRID_LON)), "nocturnal-sundial-twilight")
        save(shot(dial(sydneyMidnight, SYDNEY_LAT, SYDNEY_LON)), "nocturnal-sundial-sydney")
    }

    private companion object {
        const val MADRID_LAT = 40.4168
        const val MADRID_LON = -3.7038
        const val SYDNEY_LAT = -33.8688
        const val SYDNEY_LON = 151.2093
    }
}
