package com.em87.weirdclock

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Suaviza el efecto de reflejo en el cristal de modo que apenas sea
 * notorio, y crea dos fuentes de reflejo, plafón y cielo… de modo que
 * puedas cambiar plafón o cielo en función de si se está usando la app en
 * interior o exterior; correlaciona la notoriedad del brillo con el sensor
 * LDR." The glass shows the ceiling's lamp under a roof and the sky under
 * the sky — see [Glint]; which it is, is weighed from the light, the sun
 * and the network — see [Surroundings]; and it shows as much as the light
 * round the phone is against the screen's own, both read as they change —
 * see [Ambience]. Each is worked out again here from scratch, and the
 * drawn glass held to it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomOrSkyTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 720

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    @After
    fun asItWas() {
        System.clearProperty(WINDOWS_VISIBLE)
        TimeKeeper.standingAtForTest = null
    }

    /** Eight minutes past ten and a quarter: no hand on the line from the middle to twelve. */
    private fun at(): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 13, 10, 8, 15)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Ups to hold the phone at, as its accelerometer gives them: right, up the screen, out of it. */
    private val flat = doubleArrayOf(0.0, 0.0, 1.0)
    private val readingAngle = doubleArrayOf(0.0, sqrt(0.5), sqrt(0.5))
    private val upright = doubleArrayOf(0.0, 1.0, 0.0)
    private val rolled = doubleArrayOf(-0.5, 0.0, sqrt(0.75))
    private val askew = doubleArrayOf(0.3, 0.6, 0.74)

    /** A dial on its own, held at [up]: the light round it [ambience] — lux, the screen's brightness, how likely under a roof — or, with none, as it is before a light sensor has said anything. */
    private fun clock(glint: Boolean, up: DoubleArray = readingAngle, ambience: DoubleArray? = null): ClockView = ClockView(context).apply {
        theme = ClockThemes.MIDNIGHT
        shakeDropEnabled = false
        glassGlint = glint
        ambience?.let { ambienceForTest(it[0], it[1], it[2]) }
        tiltForTest(up[0].toFloat(), up[1].toFloat(), up[2].toFloat())
        measure(
            View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, side, side)
        freezeAtForTest(at())
    }

    private fun shot(view: View): IntArray {
        val map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        return IntArray(side * side).also { map.getPixels(it, 0, side, 0, 0, side, side) }
    }

    private fun save(pixels: IntArray, name: String) {
        val map = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The clear sky's light written out again: the IES model — the sun's
     * 127.5 klx outside the air, a thirtieth more at perihelion on the
     * third of January, e^(−0.21 m) of it through m airmasses, on the
     * level by the sine of its height; the sky's own 0.8 + 15.5 √(sin h)
     * klx — with Kasten and Young's airmass in its own form, from the
     * zenith angle z: 1/(cos z + 0.50572 (96.07995° − z)^−1.6364); and
     * below the horizon the twilight, geometric between its knots.
     */
    private fun clearSky(h: Double, day: Int): Double {
        if (h <= 0.0) {
            val deg = doubleArrayOf(0.0, -6.0, -12.0, -18.0)
            val lux = doubleArrayOf(800.0, 3.4, 0.008, 0.0007)
            if (h <= -18.0) return 0.0007
            val i = (1 until 4).first { h >= deg[it] }
            val t = (h - deg[i - 1]) / (deg[i] - deg[i - 1])
            return lux[i - 1] * (lux[i] / lux[i - 1]).pow(t)
        }
        val z = 90.0 - h
        val m = 1.0 / (cos(Math.toRadians(z)) + 0.50572 * (96.07995 - z).pow(-1.6364))
        val near = 1.0 + 0.033 * cos(2.0 * PI * (day - 3) / 365.0)
        val up = sin(Math.toRadians(h))
        return 127_500.0 * near * exp(-0.21 * m) * up + 800.0 + 15_500.0 * sqrt(up)
    }

    /**
     * How likely under a roof, written out again: a reading's logarithm
     * as likely as a normal spread says — out of doors about 0.35 of the
     * clear sky's light, plus the streets' 3 lux by night, 1.1 either way
     * by day and 1.6 by night; indoors a room of 200 lux, 1.0 either way,
     * or a dark one of 1 lux, 1.5, the dark one a twentieth of rooms by
     * day and half by night — from 0.92 on a wireless network, 0.6 off it.
     */
    private fun posterior(lux: Double, h: Double, wifi: Boolean, day: Int): Double {
        val prior = if (wifi) 0.92 else 0.6
        val x = ln(max(lux, 0.05))
        fun normal(middle: Double, spread: Double): Double {
            val z = (x - ln(middle)) / spread
            return exp(-0.5 * z * z) / (spread * sqrt(2.0 * PI))
        }
        val night = h < -6.0
        val outdoors = normal(0.35 * clearSky(h, day) + if (night) 3.0 else 0.0, if (night) 1.6 else 1.1)
        val dark = if (night) 0.5 else 0.05
        val indoors = (1.0 - dark) * normal(200.0, 1.0) + dark * normal(1.0, 1.5)
        return prior * indoors / (prior * indoors + (1.0 - prior) * outdoors)
    }

    /** The owner's phone in the living room, by its own meter: by day with its back to the window and held to it, which faces north; in the evening; and in the dark. At home none of them is the street, however low the sun. */
    @Test
    fun `his living room is a room at every hour`() {
        for (h in listOf(5.0, 12.0, 26.0)) for (lux in listOf(100.0, 500.0, 1_000.0, 1_500.0)) {
            val p = Surroundings.indoors(lux, h, onWifi = true, dayOfYear = 358, home = true)
            assertTrue("$lux lux with the sun at $h is taken for the street: $p", p > 0.85)
        }
        for (lux in listOf(0.0, 7.0, 8.0)) {
            val p = Surroundings.indoors(lux, -30.0, onWifi = true, dayOfYear = 358, home = true)
            assertTrue("$lux lux at night is taken for the street: $p", p > 0.85)
        }
    }

    /**
     * The clear sky's light as the sun climbs, every quarter degree from
     * twenty-five below the horizon to overhead, five days of the year:
     * as written out again, and never darker as the sun rises; Kasten and
     * Young's 37.92 airmasses at the horizon and one overhead; the
     * twilight's knots exactly, and nothing broken at the horizon.
     */
    @Test
    fun `the clear sky's light, as the IES model and the twilight have it`() {
        var worst = 0.0
        for (day in intArrayOf(3, 80, 172, 266, 355)) {
            var h = -25.0
            var before = 0.0
            while (h <= 90.0) {
                val made = Surroundings.clearSky(h, day)
                val worked = clearSky(h, day)
                worst = max(worst, abs(made - worked) / worked)
                assertTrue("darker as the sun rose, at $h° on day $day", made >= before)
                before = made
                h += 0.25
            }
        }
        println("MEASURE the clear sky's light against the IES model written out again: %.2e at worst, relatively".format(worst))
        println("MEASURE the clear sky at midsummer: %.0f lx overhead, %.0f at 40°, %.0f at 10°, %.0f on the horizon, %.2f at six below".format(
            Surroundings.clearSky(90.0), Surroundings.clearSky(40.0), Surroundings.clearSky(10.0),
            Surroundings.clearSky(0.0), Surroundings.clearSky(-6.0)
        ))
        assertTrue("the clear sky's light is not the IES model's: $worst", worst < 1e-12)
        assertEquals(37.92, Surroundings.airmass(0.0), 0.005)
        assertEquals(1.0, Surroundings.airmass(90.0), 0.0005)
        assertEquals(800.0, Surroundings.clearSky(0.0), 1e-9)
        assertEquals("broken just above the horizon", 800.0, Surroundings.clearSky(1e-9), 0.1)
        assertEquals("broken just below the horizon", 800.0, Surroundings.clearSky(-1e-9), 1e-3)
        assertEquals(3.4, Surroundings.clearSky(-6.0), 1e-12)
        assertEquals(0.008, Surroundings.clearSky(-12.0), 1e-15)
        assertEquals(0.0007, Surroundings.clearSky(-18.0), 1e-16)
        assertEquals(0.0007, Surroundings.clearSky(-40.0), 1e-16)
        assertEquals("not geometric between the knots", sqrt(800.0 * 3.4), Surroundings.clearSky(-3.0), 1e-9)
    }

    /**
     * Under a roof or under the sky: Bayes's rule as written out again,
     * over readings from darkness to full sun, the sun from forty below
     * to seventy up, on a network and off it, winter and summer. With
     * nothing read, what the network says alone. By day, the brighter
     * the likelier out of doors, turning between a bright room by a
     * window and shade out of doors; by night a dark room on the network,
     * a lamp-lit street off it, and a lit room either way.
     */
    @Test
    fun `under a roof or under the sky, weighed by Bayes`() {
        var worst = 0.0
        for (lux in doubleArrayOf(0.0, 0.01, 0.05, 0.3, 1.0, 3.0, 10.0, 30.0, 100.0, 300.0, 1000.0, 3000.0, 10_000.0, 30_000.0, 100_000.0)) {
            for (h in doubleArrayOf(-40.0, -15.0, -9.0, -6.5, -5.5, -3.0, 0.0, 5.0, 20.0, 40.0, 70.0)) {
                for (wifi in listOf(true, false)) for (day in intArrayOf(10, 172)) {
                    worst = max(worst, abs(Surroundings.indoors(lux, h, wifi, day) - posterior(lux, h, wifi, day)))
                }
            }
        }
        println("MEASURE how likely under a roof, against Bayes's rule written out again: %.2e at worst".format(worst))
        assertTrue("not Bayes's rule: $worst", worst < 1e-12)
        assertEquals(0.92, Surroundings.indoors(Double.NaN, 40.0, true), 0.0)
        assertEquals(0.6, Surroundings.indoors(Double.NaN, 40.0, false), 0.0)
        assertEquals(0.6, Surroundings.indoors(-1.0, 40.0, false), 0.0)
        for (wifi in listOf(true, false)) {
            var before = 1.0
            for (i in 0..800) {
                val p = Surroundings.indoors(0.05 * 10.0.pow(i / 100.0), 40.0, wifi)
                assertTrue("by day, likelier indoors for more light, at step $i", p <= before + 1e-15)
                before = p
            }
            var lo = 0.0
            var hi = ln(1e6)
            repeat(80) {
                val mid = (lo + hi) / 2
                if (Surroundings.indoors(exp(mid), 40.0, wifi) > 0.5) lo = mid else hi = mid
            }
            val half = exp(lo)
            println("MEASURE by day, the sun forty degrees up, %s a wireless network: as likely indoors as out at %.0f lux".format(if (wifi) "on" else "off", half))
            assertTrue("turning at $half lux", half in 1000.0..10_000.0)
        }
        assertTrue(Surroundings.indoors(300.0, 40.0, true) > 0.99)
        assertTrue(Surroundings.indoors(20_000.0, 40.0, false) < 0.01)
        assertTrue("a dark bedroom", Surroundings.indoors(0.5, -30.0, true) > 0.85)
        assertTrue("a lamp-lit street", Surroundings.indoors(5.0, -30.0, false) < 0.5)
        assertTrue("a lit room by night", Surroundings.indoors(1000.0, -30.0, false) > 0.95)
    }

    /** The screen's white: two candelas a square metre at the bottom of the slider, five hundred at the top, in a straight line between, and no further either way. */
    @Test
    fun `the screen's white, from the bottom of the slider to the top`() {
        assertEquals(2.0, Surroundings.screenNits(0.0), 1e-12)
        assertEquals(500.0, Surroundings.screenNits(1.0), 1e-12)
        assertEquals(201.2, Surroundings.screenNits(0.4), 1e-12)
        assertEquals(2.0, Surroundings.screenNits(-0.5), 1e-12)
        assertEquals(500.0, Surroundings.screenNits(1.5), 1e-12)
    }

    /** ∫ from [a] to [b] by Simpson's rule in [n] steps, an even number. */
    private fun simpson(a: Double, b: Double, n: Int, f: (Double) -> Double): Double {
        val h = (b - a) / n
        var sum = f(a) + f(b)
        for (i in 1 until n) sum += (if (i % 2 == 1) 4 else 2) * f(a + i * h)
        return sum * h / 3
    }

    /**
     * Both lights are given per lux on a level surface facing up, so that
     * how bright they are is what the light meter reads: the room's, the
     * sky's and any share of each, added up over the upper half of all
     * directions by Simpson's rule, in pieces split where they are not
     * smooth — the lamp's blurred edge and the horizon's — each a lux.
     * And Gauss and Legendre's rule, which the room's own sum leans on,
     * exact for x³⁰ at sixteen points.
     */
    @Test
    fun `the lamp and the sky each put a lux on the level`() {
        fun onLevel(light: (Double) -> Double): Double {
            val cuts = doubleArrayOf(0.0, Math.toRadians(31.3), Math.toRadians(32.7), acos(0.05), PI / 2)
            var sum = 0.0
            for (k in 0 until cuts.size - 1) {
                sum += simpson(cuts[k], cuts[k + 1], 20_000) { t -> light(cos(t)) * cos(t) * sin(t) }
            }
            return 2 * PI * sum
        }
        val room = onLevel(Glint::roomLight)
        val sky = onLevel(Glint::skyLight)
        val both = onLevel { Glint.light(it, 0.37) }
        println("MEASURE on the level, per lux: the room %.15f, the sky %.15f, 0.37 of the room and the rest sky %.15f".format(room, sky, both))
        println("MEASURE the sky overhead %.7f a lux, where without the horizon's blur it would be 9/7π, %.7f".format(Glint.SKY_ZENITH, 9.0 / (7.0 * PI)))
        assertEquals("the room's light is not a lux on the level", 1.0, room, 1e-12)
        assertEquals("the sky's light is not a lux on the level", 1.0, sky, 1e-12)
        assertEquals("a share of each is not a lux on the level", 1.0, both, 1e-12)
        assertEquals(2.0 / 31.0, Glint.gaussLegendre(-1.0, 1.0, 16) { it.pow(30) }, 1e-15)
        assertEquals(2.0, Glint.gaussLegendre(0.0, PI, 16) { sin(it) }, 1e-14)
    }

    /**
     * The colour the glass was drawn in, read off the pixels: over the
     * dome, wherever [Glint] says the glass shows at least [least] of
     * white, each pixel is the bare dial plus a of the way to the tint;
     * the tint that fits them all best, by least squares, channel by
     * channel — and, fourth, how many pixels said so.
     */
    private fun tintDrawn(lit: IntArray, bare: IntArray, b: Double, up: DoubleArray, exposure: Double, indoors: Double, least: Double): DoubleArray {
        val top = DoubleArray(3)
        var bottom = 0.0
        var n = 0
        for (y in 0 until side) for (x in 0 until side) {
            val dx = (x + 0.5 - side / 2.0) / b
            val dy = (y + 0.5 - side / 2.0) / b
            if (hypot(dx, dy) > Glint.CAP_END - 0.02) continue
            val a = Glint.lightAt(dx, dy, up[0], up[1], up[2], exposure, indoors)
            if (a < least) continue
            val l = lit[y * side + x]
            val o = bare[y * side + x]
            top[0] += a * (Color.red(l) - (1 - a) * Color.red(o))
            top[1] += a * (Color.green(l) - (1 - a) * Color.green(o))
            top[2] += a * (Color.blue(l) - (1 - a) * Color.blue(o))
            bottom += a * a
            n++
        }
        return doubleArrayOf(top[0] / bottom, top[1] / bottom, top[2] / bottom, n.toDouble())
    }

    /**
     * Indoors the glass shows the lamp, warm; out of doors the sky, a
     * little cooler than white; and half and half, between the two, each
     * where it gives the more light. Read off the drawn pixels.
     */
    @Test
    fun `indoors the lamp's colour, out of doors the sky's`() {
        val up = readingAngle
        val bare = shot(clock(glint = false, up = up))
        fun drawn(indoors: Double): DoubleArray {
            val view = clock(glint = true, up = up, ambience = doubleArrayOf(STRONG_LUX, STRONG_LEVEL, indoors))
            val lit = shot(view)
            save(lit, "glass-indoors-%.1f".format(indoors))
            return tintDrawn(lit, bare, view.glassRadiusForTest().toDouble(), up, STRONG, indoors, 0.05)
        }
        val inside = drawn(1.0)
        val outside = drawn(0.0)
        val half = drawn(0.5)
        val lamp = Glint.LAMP_TINT
        val sky = Glint.SKY_TINT
        println("MEASURE indoors drawn (%.1f, %.1f, %.1f) over %d pixels, the lamp (%d, %d, %d)".format(
            inside[0], inside[1], inside[2], inside[3].toInt(), Color.red(lamp), Color.green(lamp), Color.blue(lamp)
        ))
        println("MEASURE out of doors drawn (%.1f, %.1f, %.1f) over %d pixels, the sky (%d, %d, %d)".format(
            outside[0], outside[1], outside[2], outside[3].toInt(), Color.red(sky), Color.green(sky), Color.blue(sky)
        ))
        println("MEASURE half and half drawn (%.1f, %.1f, %.1f) over %d pixels".format(half[0], half[1], half[2], half[3].toInt()))
        val want = listOf(inside to lamp, outside to sky)
        for ((got, tint) in want) {
            assertEquals(Color.red(tint).toDouble(), got[0], 4.0)
            assertEquals(Color.green(tint).toDouble(), got[1], 4.0)
            assertEquals(Color.blue(tint).toDouble(), got[2], 4.0)
            assertTrue("too few pixels to tell: ${got[3]}", got[3] > 20_000)
        }
        assertTrue("indoors not warm", inside[0] > inside[2] + 20)
        assertTrue("out of doors not cool", outside[2] > outside[0] + 15)
        assertTrue("half and half not between, in red", half[0] < inside[0] && half[0] > outside[0])
        assertTrue("half and half not between, in blue", half[2] > inside[2] && half[2] < outside[2])
    }

    /** The lamp's colour, which the glass is drawn in indoors. */
    private val lampTint = intArrayOf(Color.red(Glint.LAMP_TINT), Color.green(Glint.LAMP_TINT), Color.blue(Glint.LAMP_TINT))

    /**
     * The brightest the glass was drawn anywhere on it, rounded edge and
     * all, in the lamp's colour: what it added over the bare dial, over
     * what it could have added, where the dial is dark enough to tell.
     */
    private fun brightest(lit: IntArray, bare: IntArray, b: Double, reach: Double = 1.0): Double {
        var most = 0.0
        for (y in 0 until side) for (x in 0 until side) {
            val dx = (x + 0.5 - side / 2.0) / b
            val dy = (y + 0.5 - side / 2.0) / b
            if (hypot(dx, dy) > reach) continue
            val i = y * side + x
            val o = bare[i]
            val l = lit[i]
            val room = (lampTint[0] - Color.red(o)) + (lampTint[1] - Color.green(o)) + (lampTint[2] - Color.blue(o))
            if (room < 300) continue
            val added = (Color.red(l) - Color.red(o)) + (Color.green(l) - Color.green(o)) + (Color.blue(l) - Color.blue(o))
            most = max(most, added.toDouble() / room)
        }
        return most
    }

    /**
     * As bright as it would be on a watch, whose dial goes by the same
     * light as its glass, in a room; and by a strong light as bright as
     * that is against the screen's: it grows with the light the meter reads
     * and shrinks as the screen is turned up, never past [Glint.A_MOST]; and
     * drawn so, the brightest pixel following it.
     */
    @Test
    fun `as bright as the light round it, against the screen's`() {
        val up = readingAngle
        val spot = Glint.spot(up[0].toFloat(), up[1].toFloat(), up[2].toFloat())!!
        fun worked(lux: Double, level: Double) =
            Glint.lightAt(spot[0].toDouble(), spot[1].toDouble(), up[0], up[1], up[2], Glint.exposure(lux, Surroundings.screenNits(level), night = false), 1.0)
        var before = 0.0
        // Up to full sun: beyond, one less a hundred-thousandth of a
        // millionth is past what a double tells from one.
        for (i in 0..100) {
            val a = worked(10.0.pow(i / 20.0), 0.5)
            assertTrue("not brighter for more light, at step $i", a > before)
            assertTrue("past the most a reflection covers: $a", a < Glint.A_MOST)
            before = a
        }
        // A white that gives back four fifths of the light on it, in a room, and the screen's under the sky.
        for (lux in doubleArrayOf(20.0, 150.0, 700.0)) {
            assertEquals("in a room of $lux lux", Math.PI / 0.8 * lux / (lux + 1.0), Glint.exposure(lux, Surroundings.screenNits(0.5), night = false), 1e-9)
        }
        assertEquals("under the sky", 20_000.0 / Surroundings.screenNits(0.5), Glint.exposure(20_000.0, Surroundings.screenNits(0.5), night = false), 1e-9)
        assertEquals("not as much as a reflection covers in full sun on a dark screen", Glint.A_MOST, worked(1e9, 0.0), 1e-9)
        val bare = shot(clock(glint = false, up = up))
        fun drawn(lux: Double, level: Double): Double {
            val view = clock(glint = true, up = up, ambience = doubleArrayOf(lux, level, 1.0))
            return brightest(shot(view), bare, view.glassRadiusForTest().toDouble(), Glint.CAP_END - 0.02)
        }
        var last = 0.0
        for (lux in doubleArrayOf(300.0, 3000.0, 10_000.0, 30_000.0)) {
            val got = drawn(lux, 0.5)
            println("MEASURE %.0f lux, the screen half up: the brightest drawn %.4f, worked out %.4f".format(lux, got, worked(lux, 0.5)))
            assertEquals("not drawn as bright as worked out at $lux lux", worked(lux, 0.5), got, 0.006)
            assertTrue("not brighter for more light at $lux lux", got > last)
            last = got
        }
        var dimmer = 1.0
        for (level in doubleArrayOf(0.1, 0.4, 1.0)) {
            val got = drawn(3000.0, level)
            println("MEASURE 3000 lux, the screen at %.1f: the brightest drawn %.4f, worked out %.4f".format(level, got, worked(3000.0, level)))
            assertEquals(worked(3000.0, level), got, 0.006)
            assertTrue("not dimmer for a brighter screen at $level", got < dimmer)
            dimmer = got
        }
    }

    /**
     * Barely there: as the dial is first drawn, before a light sensor
     * has said anything — a lived-in room of 150 lux, the screen at two
     * fifths — the glass shows nowhere as much as a twelfth of white,
     * however the phone is held; but it shows, by ten greys at the least.
     */
    @Test
    fun `barely there, as a room is`() {
        for ((what, up) in listOf("lying flat" to flat, "leaning back" to readingAngle, "rolled" to rolled, "askew" to askew, "standing up" to upright)) {
            val bare = shot(clock(glint = false, up = up))
            val view = clock(glint = true, up = up)
            val lit = shot(view)
            save(lit, "glass-room-" + what.replace(' ', '-'))
            val most = brightest(lit, bare, view.glassRadiusForTest().toDouble())
            println("MEASURE %s, in a room of 150 lux with the screen at two fifths: the brightest the glass shows %.4f of white".format(what, most))
            assertTrue("$what: not barely there: $most", most < 0.083)
            assertTrue("$what: not there at all: $most", most > 10.0 / 255)
        }
    }

    /** One reading of the light sensor, in lux. */
    private fun reading(lux: Float) = ShadowSensorManager.createSensorEvent(1, Sensor.TYPE_LIGHT).apply { values[0] = lux }

    /** The phone on a network that is wireless, or a mobile one. */
    private fun onWifi(wifi: Boolean) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork
        assertNotNull("no network to be on", network)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(capabilities).addTransportType(if (wifi) NetworkCapabilities.TRANSPORT_WIFI else NetworkCapabilities.TRANSPORT_CELLULAR)
        Shadows.shadowOf(manager).setNetworkCapabilities(network, capabilities)
    }

    /** Midday in Madrid on the thirteenth of December 2026, last found there; and the sun's height there and then, as the dial works it out. */
    private fun middayInMadrid(): Double {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putFloat(Prefs.LAST_LATITUDE, 40.4f)
            .putFloat(Prefs.LAST_LONGITUDE, -3.7f)
            .commit()
        val noon = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(2026, java.util.Calendar.DECEMBER, 13, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        TimeKeeper.standingAtForTest = noon
        val sun = Hemisphere.subsolar(noon)
        val cosZ = Hemisphere.cosZenith(40.4f.toDouble(), Hemisphere.wrap(-3.7f.toDouble() - sun[1]), sun[0])
        return Math.toDegrees(Math.asin(cosZ.coerceIn(-1.0, 1.0)))
    }

    /**
     * The light round the phone, followed as it is seen: the first
     * reading taken as it is; then each followed in the logarithm, a step
     * of [Ambience.LUX_MS] closing all but 1/e of the way. The roof or
     * the sky decided over [Ambience.PLACE_MS], in the odds: an office of
     * 300 lux at midday is a roof; a minute in the winter sun at midday
     * is the sky; but two seconds of it, past a window, are not.
     */
    @Test
    fun `the light followed as it is seen, the roof or the sky decided slowly`() {
        val h = middayInMadrid()
        println("MEASURE midday in Madrid on the thirteenth of December: the sun %.2f degrees up".format(h))
        assertTrue("the sun not where it is at midday in Madrid in December: $h", h in 25.5..27.5)
        onWifi(false)
        val day = 347
        val ambience = Ambience(context)
        assertTrue("the light known before it was read", ambience.lux.isNaN())
        ambience.read(100.0, 1_000L)
        assertEquals("the first reading not taken as it is", 100.0, ambience.lux, 1e-9)
        ambience.read(1000.0, 1_000L + Ambience.LUX_MS.toLong())
        val followed = exp(ln(100.0) + (1 - exp(-1.0)) * (ln(1000.0) - ln(100.0)))
        println("MEASURE from 100 lux to 1000, a step later: %.3f lux, worked out %.3f".format(ambience.lux, followed))
        assertEquals("not followed in the logarithm", followed, ambience.lux, 1e-9)
        var t = 2_000L + Ambience.LUX_MS.toLong()
        fun hold(lux: Double, ms: Long) {
            val until = t + ms
            while (t < until) {
                t += 100L
                ambience.read(lux, t)
            }
        }
        hold(300.0, 120_000L)
        val office = Surroundings.indoors(300.0, h, false, day)
        println("MEASURE two minutes at 300 lux at midday, off a wireless network: %.6f likely under a roof, Bayes says %.6f".format(ambience.indoors, office))
        assertEquals(office, ambience.indoors, 1e-6)
        assertTrue(ambience.indoors > 0.9)
        hold(20_000.0, 2_000L)
        println("MEASURE then two seconds of 20000 lux: %.4f likely under a roof".format(ambience.indoors))
        assertTrue("two seconds past a sunny window took the roof away: ${ambience.indoors}", ambience.indoors > 0.5)
        hold(20_000.0, 58_000L)
        val sun = Surroundings.indoors(20_000.0, h, false, day)
        println("MEASURE a minute of it: %.6f likely under a roof, Bayes says %.6f".format(ambience.indoors, sun))
        assertTrue("a minute in the sun and still under a roof: ${ambience.indoors}", ambience.indoors < 0.05)
    }

    /**
     * The screen's brightness, read as the phone keeps it: the setting
     * with a point in it where there is one; the whole number out of 255
     * where not; two fifths with neither. And read again when it changes,
     * while listened for.
     */
    @Test
    fun `the screen's brightness, as the phone keeps it`() {
        val resolver = context.contentResolver
        Ambience(context).apply { start() }.let {
            assertEquals("with no setting, not two fifths", Ambience.DEFAULT_BRIGHTNESS, it.brightness, 1e-9)
            it.stop()
        }
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 51)
        Ambience(context).apply { start() }.let {
            assertEquals("the whole number not read", 0.2, it.brightness, 1e-9)
            it.stop()
        }
        Settings.System.putFloat(resolver, Ambience.BRIGHTNESS_FLOAT, 0.73f)
        val ambience = Ambience(context)
        var told = 0
        ambience.onChange = { told++ }
        ambience.start()
        assertEquals("the setting with a point not read", 0.73, ambience.brightness, 1e-6)
        Settings.System.putFloat(resolver, Ambience.BRIGHTNESS_FLOAT, 0.31f)
        resolver.notifyChange(Settings.System.getUriFor(Ambience.BRIGHTNESS_FLOAT), null)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("not read again when it changed", 0.31, ambience.brightness, 1e-6)
        assertTrue("the dial not told", told > 0)
        ambience.stop()
        Settings.System.putFloat(resolver, Ambience.BRIGHTNESS_FLOAT, 0.9f)
        resolver.notifyChange(Settings.System.getUriFor(Ambience.BRIGHTNESS_FLOAT), null)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("read with nothing listening", 0.31, ambience.brightness, 1e-6)
    }

    /**
     * The light sensor and the brightness setting: listened to while the
     * glass is on and the clock on show, and not otherwise; and what they
     * say is what the glass is drawn at — the reading against the
     * screen's white, and the roof or the sky as Bayes has it. Before
     * anything is read, a lived-in room under a ceiling.
     */
    @Test
    fun `the light listened for only while the glass is on and on show`() {
        System.setProperty(WINDOWS_VISIBLE, "true")
        val h = middayInMadrid()
        onWifi(false)
        val sensors = Shadows.shadowOf(context.getSystemService(SensorManager::class.java))
        val meter = ShadowSensor.newInstance(Sensor.TYPE_LIGHT)
        sensors.addSensor(meter)
        fun listening(): Boolean = sensors.getListeners().any { sensors.hasListener(it, meter) }
        Robolectric.buildActivity(Activity::class.java).use { c ->
            c.setup()
            val resolver = c.get().contentResolver
            Settings.System.putFloat(resolver, Ambience.BRIGHTNESS_FLOAT, 0.5f)
            fun watching(): Boolean = Shadows.shadowOf(resolver).getContentObservers(Settings.System.getUriFor(Ambience.BRIGHTNESS_FLOAT)).isNotEmpty()
            val view = ClockView(c.get()).apply { shakeDropEnabled = false }
            c.get().setContentView(view)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse("listening for the light with no glass", listening())
            assertNull("the light watched with no glass", view.lightWatchForTest())
            view.glassGlint = true
            assertTrue("the glass on, and the light not listened for", listening())
            assertTrue("the glass on, and the brightness not watched", watching())
            val before = view.glintLightForTest()
            assertEquals("before a reading, not a lived-in room", Math.PI / 0.8 * 150.0 / 151.0, before[0], 1e-9)
            assertEquals("before a reading, not under a roof", 1.0, before[1], 0.0)
            val shadowView = Shadows.shadowOf(view)
            shadowView.clearWasInvalidated()
            sensors.sendSensorEventToListeners(reading(20_000f), meter)
            assertTrue("a reading, and the glass not drawn again", shadowView.wasInvalidated())
            val after = view.glintLightForTest()
            assertEquals("the reading not what the glass is drawn at", 20_000.0 / Surroundings.screenNits(0.5), after[0], 1e-6)
            // Never quite certain, so that the odds stay finite.
            val bayes = Surroundings.indoors(20_000.0, h, false, 347).coerceIn(1e-4, 1 - 1e-4)
            assertEquals("the roof not as Bayes has it", bayes, after[1], 1e-9)
            assertTrue("in the midday sun, still under a roof: ${after[1]}", after[1] < 0.01)
            view.glassGlint = false
            assertFalse("the glass off, and still listening for the light", listening())
            assertFalse("the glass off, and still watching the brightness", watching())
            view.glassGlint = true
            assertTrue("on again, and not listening", listening())
            c.pause().stop()
            c.get().window.decorView.visibility = View.INVISIBLE
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse("listening for the light with the clock put away", listening())
            assertFalse("watching the brightness with the clock put away", watching())
            c.get().window.decorView.visibility = View.VISIBLE
            c.start().resume()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertTrue("on show again, and not listening for the light", listening())
            assertTrue("on show again, and not watching the brightness", watching())
            c.get().setContentView(View(c.get()))
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse("listening for the light with the clock taken off the screen", listening())
            assertFalse("watching the brightness with the clock taken off the screen", watching())
        }
    }

    /**
     * How fast the glass's light changes with the exposure's logarithm
     * and with the roof's share, as [Glint.lightAligned] works it out:
     * against central differences, at two thousand places, leans,
     * exposures and shares; and on the rounded edge, a texel's the
     * average of its own.
     */
    @Test
    fun `how fast the glass changes, worked out and measured`() {
        val random = java.util.Random(7)
        var worstLight = 0.0
        var worstRoof = 0.0
        val step = 1e-5
        var n = 0
        while (n < 2000) {
            val p = random.nextDouble() * 2 - 1
            val q = random.nextDouble() * 2 - 1
            if (hypot(p, q) > 1.0) continue
            val lean = random.nextDouble()
            val out = sqrt(1 - lean * lean)
            val e = exp(random.nextDouble() * 8 - 2)
            val s = 0.01 + 0.98 * random.nextDouble()
            val slopes = DoubleArray(2)
            Glint.lightAligned(p, q, lean, out, e, s, slopes)
            val light = (Glint.lightAligned(p, q, lean, out, e * exp(step), s) - Glint.lightAligned(p, q, lean, out, e * exp(-step), s)) / (2 * step)
            val roof = (Glint.lightAligned(p, q, lean, out, e, s + step) - Glint.lightAligned(p, q, lean, out, e, s - step)) / (2 * step)
            worstLight = max(worstLight, abs(slopes[0] - light))
            worstRoof = max(worstRoof, abs(slopes[1] - roof))
            n++
        }
        var worstShare = 0.0
        n = 0
        while (n < 2000) {
            val p = random.nextDouble() * 2 - 1
            val q = random.nextDouble() * 2 - 1
            if (hypot(p, q) > 1.0) continue
            val lean = random.nextDouble()
            val out = sqrt(1 - lean * lean)
            val s = 0.01 + 0.98 * random.nextDouble()
            val share = (Glint.roomShareAligned(p, q, lean, out, s + step) - Glint.roomShareAligned(p, q, lean, out, s - step)) / (2 * step)
            worstShare = max(worstShare, abs(Glint.roomShareSlopeAligned(p, q, lean, out, s) - share))
            n++
        }
        println("MEASURE how fast the glass changes, against central differences: %.2e at worst with the light, %.2e with the roof, %.2e the room's share of its colour".format(worstLight, worstRoof, worstShare))
        assertTrue("not how fast it changes with the light: $worstLight", worstLight < 1e-8)
        assertTrue("not how fast it changes with the roof: $worstRoof", worstRoof < 1e-8)
        assertTrue("not how fast the room's share of its colour changes: $worstShare", worstShare < 1e-7)
        val texel = 2.0 / 300
        val slopes = DoubleArray(2)
        val e = 30.0
        val s = 0.4
        val p = 0.99
        val q = 0.05
        Glint.texelLight(p, q, texel, 0.8, 0.6, e, s, slopes)
        val light = (Glint.texelLight(p, q, texel, 0.8, 0.6, e * exp(step), s) - Glint.texelLight(p, q, texel, 0.8, 0.6, e * exp(-step), s)) / (2 * step)
        val roof = (Glint.texelLight(p, q, texel, 0.8, 0.6, e, s + step) - Glint.texelLight(p, q, texel, 0.8, 0.6, e, s - step)) / (2 * step)
        println("MEASURE a texel on the rounded edge: %.6f and %.6f with the light, %.6f and %.6f with the roof".format(slopes[0], light, slopes[1], roof))
        assertEquals(light, slopes[0], 1e-8)
        assertEquals(roof, slopes[1], 1e-8)
        // What a texel is drawn — its light in its colour, the lamp's and
        // the sky's by the room's share — channel by channel, against
        // central differences: on the dome and on the rounded edge, from
        // under a roof to under the sky.
        fun drawn(p: Double, q: Double, lean: Double, out: Double, e: Double, s: Double, shift: Int): Double {
            val lamp = ((Glint.LAMP_TINT shr shift) and 0xFF) / 255.0
            val sky = ((Glint.SKY_TINT shr shift) and 0xFF) / 255.0
            return Glint.texelLight(p, q, texel, lean, out, e, s) * (sky + (lamp - sky) * Glint.roomShareAligned(p, q, lean, out, s))
        }
        var worstColour = 0.0
        for ((p, q) in listOf(0.1 to -0.5, -0.3 to 0.2, 0.6 to 0.6, 0.99 to 0.05, -0.2 to 0.975, 0.0 to -0.98)) {
            for ((lean, out) in listOf(0.0 to 1.0, 0.6 to 0.8, 1.0 to 0.0)) {
                for (s in doubleArrayOf(0.05, 0.3, 0.65, 0.95)) {
                    for (e in doubleArrayOf(0.5, 20.0, 300.0)) {
                        Glint.texelLight(p, q, texel, lean, out, e, s, slopes)
                        val a = Glint.texelLight(p, q, texel, lean, out, e, s)
                        var most = 0.0
                        for (shift in intArrayOf(16, 8, 0)) {
                            most = max(most, abs(drawn(p, q, lean, out, e, s + step, shift) - drawn(p, q, lean, out, e, s - step, shift)) / (2 * step))
                        }
                        worstColour = max(worstColour, abs(Glint.texelColourSlope(p, q, lean, out, s, a, slopes[1]) - most))
                    }
                }
            }
        }
        println("MEASURE how fast what a texel is drawn changes with the roof, against central differences: %.2e at worst".format(worstColour))
        assertTrue("not how fast what a texel is drawn changes: $worstColour", worstColour < 1e-7)
    }

    /**
     * Worked out again only when it would show: the light climbing from
     * a dim room to a bright one, and then the roof giving way to the
     * sky, a little at a time, the glass is drawn each time as near a
     * glass worked out afresh as rounding lets it be — the map is kept
     * until it would be half a level of the 255 out, so that what is
     * drawn is at most a level out while only the light changes, and two
     * while the colour changes too, one for the alpha's rounding and one
     * for the colour's, as two glasses worked out afresh a step apart
     * are themselves — and is worked out again far fewer times than it
     * is drawn.
     */
    @Test
    fun `worked out again only when it would show`() {
        val up = askew
        val kept = clock(glint = true, up = up, ambience = doubleArrayOf(300.0, 0.5, 1.0))
        shot(kept)
        var drawnTimes = 0
        fun step(lux: Double, indoors: Double): Int {
            kept.ambienceForTest(lux, 0.5, indoors)
            val a = shot(kept)
            val b = shot(clock(glint = true, up = up, ambience = doubleArrayOf(lux, 0.5, indoors)))
            var worst = 0
            for (i in a.indices) {
                if (a[i] == b[i]) continue
                worst = maxOf(
                    worst, abs(Color.red(a[i]) - Color.red(b[i])),
                    abs(Color.green(a[i]) - Color.green(b[i])), abs(Color.blue(a[i]) - Color.blue(b[i]))
                )
            }
            drawnTimes++
            return worst
        }
        var lux = 300.0
        var worstLight = 0
        while (lux < 3000.0) {
            lux *= 1.01
            worstLight = maxOf(worstLight, step(lux, 1.0))
        }
        val madeForLight = kept.glintMapsMadeForTest()
        var indoors = 1.0
        var worstRoof = 0
        while (indoors > 0.0) {
            indoors = max(0.0, indoors - 0.01)
            worstRoof = maxOf(worstRoof, step(lux, indoors))
        }
        val made = kept.glintMapsMadeForTest()
        println("MEASURE drawn %d times as the light climbed and the roof gave way: worked out again %d times for the light and %d for the roof; at worst %d and %d levels from afresh".format(
            drawnTimes, madeForLight - 1, made - madeForLight, worstLight, worstRoof
        ))
        val fresh = shot(clock(glint = true, up = up, ambience = doubleArrayOf(lux, 0.5, 0.69)))
        val next = shot(clock(glint = true, up = up, ambience = doubleArrayOf(lux, 0.5, 0.68)))
        var apart = 0
        for (i in fresh.indices) {
            apart = maxOf(apart, abs(Color.red(fresh[i]) - Color.red(next[i])), abs(Color.blue(fresh[i]) - Color.blue(next[i])))
        }
        println("MEASURE two glasses worked out afresh, the roof 0.69 and 0.68 likely: %d levels apart at worst".format(apart))
        assertTrue("more than a level from a glass worked out afresh as the light changed: $worstLight", worstLight <= 1)
        assertTrue("further from a glass worked out afresh than rounding takes it: $worstRoof", worstRoof <= 2)
        assertTrue("worked out again every time: $made of $drawnTimes", made < drawnTimes / 2)
        assertTrue("never worked out again for the light", madeForLight > 2)
        assertTrue("never worked out again for the roof", made > madeForLight + 2)
    }

    companion object {
        const val WINDOWS_VISIBLE = "robolectric.areWindowsMarkedVisible"

        /** A bright room against a screen half up: the glass's light well clear of the last bit. */
        const val STRONG_LUX = 5300.0
        const val STRONG_LEVEL = 0.5
        val STRONG = STRONG_LUX / Surroundings.screenNits(STRONG_LEVEL)
    }
}
