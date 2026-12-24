package com.em87.weirdclock

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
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
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import java.io.File
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The room's lamp, seen in the watch glass — see [Glint].
 *
 * "Reflejo en el cristal: que se mueva con la inclinación del teléfono…
 * no quiero bugs, si te lanzas ya sabes, no mistakes." And then: "si has
 * tenido valor de meterte cuida el resultado estético también." So the
 * glass is worked out, not painted — a dome rounded over into the bezel,
 * a mirror as Fresnel has it, a room with a round light overhead — and
 * here each of those is worked out again from scratch, the rounded edge
 * from the ring tangent to the dome that it is; [Glint] is checked
 * against that, and the drawn dial against [Glint], pixel by pixel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassGlintTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 720

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    @After
    fun windowsAsTheyWere() {
        System.clearProperty(WINDOWS_VISIBLE)
    }

    /** Eight minutes past ten and a quarter: no hand on the line from the middle to twelve. */
    private fun at(): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 13, 10, 8, 15)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun clock(
        glint: Boolean, up: DoubleArray, night: Boolean = false,
        ambience: DoubleArray? = doubleArrayOf(STRONG_LUX, STRONG_LEVEL, 1.0)
    ): ClockView = ClockView(context).apply {
        theme = if (night) ClockThemes.dim(ClockThemes.MIDNIGHT) else ClockThemes.MIDNIGHT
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

    /** Ups to hold the phone at, as its accelerometer gives them: right, up the screen, out of it. */
    private val flat = doubleArrayOf(0.0, 0.0, 1.0)
    private val readingAngle = doubleArrayOf(0.0, sqrt(0.5), sqrt(0.5))
    private val upright = doubleArrayOf(0.0, 1.0, 0.0)
    private val rolled = doubleArrayOf(-0.5, 0.0, sqrt(0.75))
    private val askew = doubleArrayOf(0.3, 0.6, 0.74)

    /**
     * The glass worked out again from scratch. The dome: a sphere 1.6 dial
     * radii in radius. The rounded edge: the inside of a ring, its tube a
     * circle tangent to the dome where the dome stops, 0.035 in from the
     * rim — so the tube's middle is on the dome's facing there, q back
     * from it — and sloping at 78° at the rim, which says how big q is.
     * The room: the floor, the walls, and a round light overhead 32° in
     * radius whose edge blurs 0.7° either way, falling as cos⁸ to a
     * quarter at its rim — taken per lux it puts on a level surface,
     * that light added up here by Simpson's rule. The open air: the CIE's
     * overcast sky, (1 + 2 cos θ)/3 of its zenith, over ground giving back
     * a fifth, as bright overhead as puts a lux on the level — by Simpson's
     * rule again. The glass reflects as Schlick has Fresnel for
     * glass of index 1.5, and shows two fifths of what it throws back
     * against the screen's white, as film does under 0.35.
     */
    private object Worked {
        const val DOME = 1.6
        const val START = 1.0 - 0.035
        private val atStart = START / DOME
        val tube = (1.0 - START) / (sin(Math.toRadians(78.0)) - atStart)
        private val tubeMiddle = START - tube * atStart

        /** The glass's facing at (x, y) dial radii — x right, y down the screen — as (right, up, out). */
        fun facing(x: Double, y: Double): DoubleArray {
            val r = hypot(x, y)
            if (r == 0.0) return doubleArrayOf(0.0, 0.0, 1.0)
            val across: Double
            val out: Double
            if (r <= START) {
                across = r / DOME
                out = sqrt(DOME * DOME - r * r) / DOME
            } else {
                val d = r - tubeMiddle
                across = d / tube
                out = sqrt(max(0.0, tube * tube - d * d)) / tube
            }
            return doubleArrayOf(across * x / r, -across * y / r, out)
        }

        fun smooth(from: Double, to: Double, x: Double): Double {
            val t = ((x - from) / (to - from)).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }

        /** The room's light along a look [c] from up, as its cosine, in its own measure. */
        fun room(c: Double): Double {
            val walls = 0.003 + (0.03 + 0.01 * max(c, 0.0) - 0.003) * smooth(-0.05, 0.05, c)
            if (c <= 0.0) return walls
            val inLamp = smooth(32.7, 31.3, Math.toDegrees(acos(min(1.0, c))))
            val lamp = 0.47 * (0.25 + 0.75 * c.pow(8))
            return walls * (1 - inLamp) + lamp * inLamp
        }

        /** The light the room puts on a level surface, by Simpson's rule over the angle from up, finely across the lamp's edge. */
        val onLevel: Double by lazy {
            val n = 180_000
            val h = (Math.PI / 2) / n
            fun f(t: Double) = room(cos(t)) * cos(t) * sin(t)
            var sum = f(0.0) + f(Math.PI / 2)
            for (i in 1 until n) sum += (if (i % 2 == 1) 4 else 2) * f(i * h)
            2 * Math.PI * sum * h / 3
        }

        /** The open air along [c] with the sky [zenith] bright overhead: the overcast sky above the horizon, the ground below. */
        private fun air(c: Double, zenith: Double): Double {
            val up = zenith * (1 + 2 * max(c, 0.0)) / 3
            val ground = 0.2 / Math.PI
            return ground + (up - ground) * smooth(-0.05, 0.05, c)
        }

        /** What the open air puts on a level surface, its sky [zenith] bright overhead, by Simpson's rule over the angle from up. */
        private fun airOnLevel(zenith: Double): Double {
            val n = 180_000
            val h = (Math.PI / 2) / n
            fun f(t: Double) = air(cos(t), zenith) * cos(t) * sin(t)
            var sum = f(0.0) + f(Math.PI / 2)
            for (i in 1 until n) sum += (if (i % 2 == 1) 4 else 2) * f(i * h)
            return 2 * Math.PI * sum * h / 3
        }

        /** The sky overhead for a lux on the level, ground and all: what it puts there is a straight line in it. */
        val zenith: Double by lazy {
            val none = airOnLevel(0.0)
            (1.0 - none) / (airOnLevel(1.0) - none)
        }

        /** The open air along [c], per lux on the level. */
        fun sky(c: Double): Double = air(c, zenith)

        /** What the glass at (x, y) shows, with up along [up], at [exposure] lux a candela of the screen, [indoors] likely under a roof. */
        fun light(x: Double, y: Double, up: DoubleArray, exposure: Double = STRONG, indoors: Double = 1.0): Double {
            if (hypot(x, y) > 1.0) return 0.0
            val n = facing(x, y)
            val nv = n[2]
            val look = doubleArrayOf(2 * nv * n[0], 2 * nv * n[1], 2 * nv * n[2] - 1.0)
            val u = hypot(hypot(up[0], up[1]), up[2])
            val c = ((look[0] * up[0] + look[1] * up[1] + look[2] * up[2]) / u).coerceIn(-1.0, 1.0)
            val reflects = 0.04 + 0.96 * (1 - nv).pow(5)
            val seen = indoors * room(c) / onLevel + (1 - indoors) * sky(c)
            return 0.35 * (1 - exp(-0.4 * reflects * seen * exposure / 0.35))
        }
    }

    /**
     * The worked answers. Up and the eye, half way between, and the glass
     * that faces that way: lying flat, the middle; leaning back 45°,
     * h = (0, 0.383, 0.924) and 1.6 × 0.383 = 0.612 towards twelve; rolled
     * 30°, 0.414 towards nine. Standing up, h slopes at 45° — more than
     * the dome ever does, 37.1° where it stops — so the lamp shows on the
     * rounded edge, where the slope's sine grows by 1/q a radius: 0.965 +
     * q (sin 45° − 0.603) = 0.975 of the way out. Leaning 30° further, at
     * 60°, still on it, at 0.990; at 81.6° the glass slopes nowhere so
     * steeply — 78° at the very rim — and the lamp is gone. Face down,
     * nowhere.
     */
    @Test
    fun `the lamp shows where the glass faces half way between up and the eye`() {
        fun spot(up: DoubleArray) = Glint.spot(up[0].toFloat(), up[1].toFloat(), up[2].toFloat())
        val lying = spot(flat)!!
        assertEquals(0f, lying[0], 1e-6f)
        assertEquals(0f, lying[1], 1e-6f)
        assertEquals("facing", 1f, lying[2], 1e-6f)
        val leaning = spot(readingAngle)!!
        assertEquals(0f, leaning[0], 1e-4f)
        assertEquals(-0.6123f, leaning[1], 1e-4f)
        assertEquals(0.9239f, leaning[2], 1e-4f)
        val rolling = spot(rolled)!!
        assertEquals(-0.4141f, rolling[0], 1e-4f)
        assertEquals(0f, rolling[1], 1e-4f)
        val standing = spot(upright)!!
        assertEquals(0f, standing[0], 1e-6f)
        assertEquals("standing up, on the rounded edge", -0.9747f, standing[1], 1e-4f)
        assertEquals(0.7071f, standing[2], 1e-4f)
        val forward = spot(doubleArrayOf(0.0, cos(Math.toRadians(30.0)), -sin(Math.toRadians(30.0))))!!
        assertEquals("leaning forward 30°", -0.9895f, forward[1], 1e-4f)
        assertNull("leaning forward 73°, and still on the glass", spot(doubleArrayOf(0.0, 0.29, -0.957)))
        assertNull("face down", spot(doubleArrayOf(0.0, 0.0, -1.0)))
        assertNull("no up at all", spot(doubleArrayOf(0.0, 0.0, 0.0)))
    }

    /**
     * The glass's shape, against the ring worked out from scratch: the
     * slope's sine along the radius matches at every radius, dome and
     * rounded edge alike, with no step where they meet; the inverse finds
     * the radius again; the rim slopes at 78°.
     */
    @Test
    fun `a dome, rounded over into the bezel`() {
        var worst = 0.0
        for (k in 0..2000) {
            val r = k / 2000.0
            val f = Worked.facing(r, 0.0)
            val sine = hypot(f[0], f[1])
            worst = max(worst, abs(Glint.slopeSine(r) - sine))
            val back = Glint.radiusAt(sine)!!
            worst = max(worst, abs(back - r))
        }
        println("MEASURE the glass's slope against the ring worked out from scratch: %.2e at worst".format(worst))
        assertTrue("the glass is not the dome and ring it should be: $worst", worst < 1e-9)
        assertEquals("the ring's tube", Worked.tube, Glint.CURL, 1e-12)
        assertEquals(sin(Math.toRadians(78.0)), Glint.slopeSine(1.0), 1e-12)
        val step = Glint.slopeSine(Glint.CAP_END + 1e-9) - Glint.slopeSine(Glint.CAP_END - 1e-9)
        assertTrue("a step where the dome meets the edge: $step", abs(step) < 1e-6)
        assertNull("sloping more steeply than the rim", Glint.radiusAt(0.99))
    }

    /**
     * A mirror: the look thrown back is a unit, leaves at the angle it came
     * in by, in the plane of the eye and the glass's facing — at the
     * middle, on the dome and on the rounded edge.
     */
    @Test
    fun `the glass throws the look back as a mirror does`() {
        var worst = 0.0
        for (k in 0 until 400) {
            val r = if (k == 0) 0.0 else (k % 40 + 0.5) / 40.0
            val a = k * 0.7
            val x = r * cos(a)
            val y = r * sin(a)
            val look = Glint.reflected(x, y)
            val n = Worked.facing(x, y)
            val v = doubleArrayOf(0.0, 0.0, 1.0)
            fun dot(p: DoubleArray, q: DoubleArray) = p[0] * q[0] + p[1] * q[1] + p[2] * q[2]
            val across = doubleArrayOf(n[1] * v[2] - n[2] * v[1], n[2] * v[0] - n[0] * v[2], n[0] * v[1] - n[1] * v[0])
            worst = maxOf(worst, abs(dot(look, look) - 1.0), abs(dot(n, look) - dot(n, v)), abs(dot(across, look)))
        }
        println("MEASURE the mirror's law, at worst off by %.2e".format(worst))
        assertTrue("not a mirror: $worst", worst < 1e-9)
    }

    /** Glass of index 1.5: four hundredths face on, all of it at a graze, Schlick's fifth power between. */
    @Test
    fun `as much as glass throws back`() {
        assertEquals(0.04, Glint.R0, 1e-12)
        assertEquals(0.04, Glint.reflectance(1.0), 1e-12)
        assertEquals(1.0, Glint.reflectance(0.0), 1e-12)
        assertEquals(0.04 + 0.96 / 32.0, Glint.reflectance(0.5), 1e-9)
    }

    /**
     * The room: straight up, the lamp's middle; 31° off, well inside it,
     * cos⁸ 31° of the way down to a quarter; at 32°, half lamp and half
     * wall; 33° off, past it, the wall; at the horizon half wall and half
     * floor; straight down the floor. And what the glass shows anywhere,
     * for any up, is that, worked out again from scratch.
     */
    @Test
    fun `a round light overhead, walls and a floor, as the glass shows them`() {
        val c31 = cos(Math.toRadians(31.0))
        val c33 = cos(Math.toRadians(33.0))
        val c32 = cos(Math.toRadians(32.0))
        assertEquals(0.47, Glint.room(1.0), 1e-12)
        assertEquals(0.47 * (0.25 + 0.75 * c31.pow(8)), Glint.room(c31), 1e-12)
        assertEquals(0.03 + 0.01 * c33, Glint.room(c33), 1e-12)
        assertEquals(0.5 * (0.03 + 0.01 * c32) + 0.5 * 0.47 * (0.25 + 0.75 * c32.pow(8)), Glint.room(c32), 1e-9)
        assertEquals(0.003 + 0.027 * 0.5, Glint.room(0.0), 1e-12)
        assertEquals(0.003, Glint.room(-1.0), 1e-12)
        println("MEASURE the room's light on the level: %.8f, by Simpson %.8f".format(Glint.ROOM_ON_LEVEL, Worked.onLevel))
        assertEquals("the room's light on the level", Worked.onLevel, Glint.ROOM_ON_LEVEL, Worked.onLevel * 1e-6)
        var worst = 0.0
        val random = java.util.Random(7)
        val ups = listOf(flat, readingAngle, upright, rolled, askew, doubleArrayOf(0.2, -0.5, -0.84), doubleArrayOf(-3.0, 4.0, 5.0))
        val exposures = doubleArrayOf(Glint.DEFAULT_EXPOSURE, STRONG, 0.12 * Glint.DEFAULT_EXPOSURE, 200.0)
        val roofs = doubleArrayOf(1.0, 0.0, 0.5, 0.83)
        for (up in ups) for (k in 0 until 3000) {
            val x = random.nextDouble() * 2.1 - 1.05
            val y = random.nextDouble() * 2.1 - 1.05
            val exposure = exposures[k % exposures.size]
            val indoors = roofs[(k / exposures.size) % roofs.size]
            worst = max(worst, abs(Glint.lightAt(x, y, up[0], up[1], up[2], exposure, indoors) - Worked.light(x, y, up, exposure, indoors)))
        }
        println("MEASURE what the glass shows against it worked out from scratch: %.2e at worst".format(worst))
        assertTrue("the glass shows something else: $worst", worst < 1e-8)
    }

    /**
     * The brightest of the glass is where the lamp's middle shows, give or
     * take how Fresnel's law leans it outwards: within a thousandth on the
     * dome, a few thousandths on the rounded edge.
     */
    @Test
    fun `brightest where the lamp's middle shows`() {
        for ((what, up) in listOf("lying flat" to flat, "leaning back" to readingAngle, "rolled" to rolled, "askew" to askew, "standing up" to upright)) {
            val spot = Glint.spot(up[0].toFloat(), up[1].toFloat(), up[2].toFloat())!!
            var best = -1.0
            var bx = 0.0
            var by = 0.0
            for (i in -60..60) for (j in -60..60) {
                val x = spot[0] + i * 0.0005
                val y = spot[1] + j * 0.0005
                val light = Worked.light(x, y, up)
                if (light > best) {
                    best = light
                    bx = x
                    by = y
                }
            }
            val off = hypot(bx - spot[0], by - spot[1])
            println("MEASURE $what: brightest %.3f at (%.4f, %.4f), the lamp's middle at (%.4f, %.4f): %.4f off".format(best, bx, by, spot[0], spot[1], off))
            assertTrue("$what: the brightest is not where the lamp is: $off", off < if (what == "standing up") 0.004 else 0.001)
        }
    }

    /** The lamp's colour, which the glass is drawn in indoors. */
    private val tint = intArrayOf(0xFF, 0xF2, 0xE0)

    /**
     * How much of the glass's light was laid over the bare dial at pixel
     * [i]: what it added, over what it could have added going all the way
     * to the glass's tint. Null where the dial is too light to tell.
     */
    private fun laid(lit: IntArray, bare: IntArray, i: Int): Double? {
        val b = bare[i]
        val l = lit[i]
        val room = (tint[0] - Color.red(b)) + (tint[1] - Color.green(b)) + (tint[2] - Color.blue(b))
        if (room < 300) return null
        val added = (Color.red(l) - Color.red(b)) + (Color.green(l) - Color.green(b)) + (Color.blue(l) - Color.blue(b))
        return added.toDouble() / room
    }

    private class Against(val mean: Double, val p99: Double, val most: Double, val count: Int, val brightest: Double, val bx: Int, val by: Int)

    /**
     * The drawn dome against [Glint.lightAt], over every pixel of it where
     * the dial is dark enough to tell — short of the rounded edge by a
     * couple of texels, where the map shows averages instead (see
     * `the rounded edge drawn as the eye would average it`).
     */
    private fun against(lit: IntArray, bare: IntArray, b: Double, up: DoubleArray, exposure: Double = STRONG, indoors: Double = 1.0): Against {
        val errors = ArrayList<Double>()
        var brightest = -1.0
        var bx = 0
        var by = 0
        for (y in 0 until side) for (x in 0 until side) {
            val dx = (x + 0.5 - side / 2.0) / b
            val dy = (y + 0.5 - side / 2.0) / b
            if (hypot(dx, dy) > Glint.CAP_END - 0.02) continue
            val drawn = laid(lit, bare, y * side + x) ?: continue
            errors += abs(drawn - Glint.lightAt(dx, dy, up[0], up[1], up[2], exposure, indoors))
            if (drawn > brightest) {
                brightest = drawn
                bx = x
                by = y
            }
        }
        errors.sort()
        return Against(errors.average(), errors[(errors.size * 0.99).toInt()], errors.last(), errors.size, brightest, bx, by)
    }

    /**
     * Drawn as worked out: every pixel of the dome, wherever the dial
     * under it is dark enough to tell, against [Glint.lightAt] at its
     * middle — lying flat, leaning back, rolled, askew and standing up.
     * The map is a little coarser than the screen and filtered up, so
     * across the lamp's clean edge a pixel can be a few hundredths out;
     * everywhere else within the last bit.
     */
    @Test
    fun `drawn as worked out, pixel by pixel`() {
        for ((what, up) in listOf("lying flat" to flat, "leaning back" to readingAngle, "rolled" to rolled, "askew" to askew, "standing up" to upright)) {
            val bare = shot(clock(glint = false, up = up))
            val view = clock(glint = true, up = up)
            val lit = shot(view)
            save(lit, "glass-" + what.replace(' ', '-'))
            val b = view.glassRadiusForTest().toDouble()
            val seen = against(lit, bare, b, up)
            println("MEASURE $what: %d pixels, off by %.4f on average, %.4f for all but the worst hundredth, %.4f at worst; brightest %.3f".format(
                seen.count, seen.mean, seen.p99, seen.most, seen.brightest
            ))
            assertTrue("$what: too little of the glass to tell", seen.count > 180_000)
            assertTrue("$what: not drawn as worked out, %.4f on average".format(seen.mean), seen.mean < 0.003)
            assertTrue("$what: not drawn as worked out, %.4f".format(seen.p99), seen.p99 < 0.012)
            assertTrue("$what: a pixel far out, %.4f".format(seen.most), seen.most < 0.08)
        }
        // With the reflection off, nothing.
        val off = shot(clock(glint = false, up = flat))
        val bare = shot(clock(glint = false, up = readingAngle))
        assertTrue("the reflection off, and a lamp in the glass", off.indices.all { off[it] == bare[it] })
    }

    /**
     * A texel of the map: on the dome the light at its middle; on the
     * rounded edge the average over it, against the same average taken
     * 64 × 64 times over — round the rim, across the edge, leaning back.
     */
    @Test
    fun `a texel on the rounded edge is the average over it`() {
        val texel = 2.0 / 256
        val lean = sin(Math.toRadians(45.0))
        val out = cos(Math.toRadians(45.0))
        assertEquals(Glint.lightAligned(0.3, 0.2, lean, out), Glint.texelLight(0.3, 0.2, texel, lean, out), 0.0)
        var worst = 0.0
        var widest = 0.0
        for (k in 0 until 72) for (r in listOf(0.962, 0.968, 0.975, 0.985, 0.995)) {
            val a = Math.toRadians(k * 5.0 + 1.3)
            val p = r * cos(a)
            val q = r * sin(a)
            var sum = 0.0
            for (i in 0 until 64) for (j in 0 until 64) {
                val along = texel * ((i + 0.5) / 64 - 0.5)
                val around = texel * ((j + 0.5) / 64 - 0.5)
                sum += Glint.lightAligned(p + along * cos(a) - around * sin(a), q + along * sin(a) + around * cos(a), lean, out)
            }
            val average = sum / 4096
            val middle = Glint.lightAligned(p, q, lean, out)
            worst = max(worst, abs(Glint.texelLight(p, q, texel, lean, out) - average))
            widest = max(widest, abs(middle - average))
        }
        println("MEASURE a texel on the rounded edge: %.4f from its average at worst; its middle alone %.4f from it".format(worst, widest))
        assertTrue("a texel on the rounded edge is not its average: $worst", worst < 0.006)
        assertTrue("the rounded edge is as smooth as the dome, and wants no averaging: $widest", widest > 5 * worst)
    }

    /**
     * The rounded edge as the eye would see it: there the room is squeezed
     * so that the lamp's edge is a sliver of a pixel, and a pixel shows the
     * average of the glass under it. Round the rim in five-degree sectors,
     * the drawn edge is that average — taken here 8 × 8 times over each
     * pixel — to within a hundredth; and it stays so as the phone leans
     * back from 45° to 75° three degrees at a time. At twelve the look
     * leaves the lamp where 2θ is the lean and 32° more, so from a lean of
     * 42.2° — θ = 37.1°, where the dome stops — the lamp's far edge is on
     * the rounded edge, moving out across it as the phone leans, a sliver
     * that a texel's middle would catch or miss: no sparkle as it moves.
     */
    @Test
    fun `the rounded edge drawn as the eye would average it`() {
        val bare = shot(clock(glint = false, up = flat))
        var worst = 0.0
        var lit12 = 0.0
        for (step in 0..10) {
            val a = Math.toRadians(45.0 + 3.0 * step)
            val up = doubleArrayOf(0.0, sin(a), cos(a))
            val view = clock(glint = true, up = up)
            val lit = shot(view)
            if (step == 5) save(lit, "glass-leaning-back-60")
            val b = view.glassRadiusForTest().toDouble()
            val drawnSum = DoubleArray(72)
            val wantSum = DoubleArray(72)
            val count = IntArray(72)
            for (y in 0 until side) for (x in 0 until side) {
                val dx = (x + 0.5 - side / 2.0) / b
                val dy = (y + 0.5 - side / 2.0) / b
                val r = hypot(dx, dy)
                if (r < Glint.CAP_END || r > 1.0 - 1.5 / b) continue
                val drawn = laid(lit, bare, y * side + x) ?: continue
                var want = 0.0
                for (i in 0 until 8) for (j in 0 until 8) {
                    want += Worked.light(dx + ((i + 0.5) / 8 - 0.5) / b, dy + ((j + 0.5) / 8 - 0.5) / b, up)
                }
                want /= 64
                val sector = ((Math.toDegrees(kotlin.math.atan2(dy, dx)) + 360.0) % 360.0 / 5.0).toInt().coerceIn(0, 71)
                drawnSum[sector] += drawn
                wantSum[sector] += want
                count[sector]++
            }
            for (s in 0 until 72) if (count[s] > 50) worst = max(worst, abs(drawnSum[s] - wantSum[s]) / count[s])
            // Twelve: 265° to 275° on a screen whose y runs down.
            lit12 = max(lit12, (drawnSum[53] + drawnSum[54]) / (count[53] + count[54]))
        }
        println("MEASURE the rounded edge, sector by sector over eleven leans: %.4f from the eye's average at worst; at twelve up to %.3f".format(worst, lit12))
        assertTrue("the rounded edge is not drawn as the eye would average it: $worst", worst < 0.01)
        assertTrue("the rounded edge at twelve does not catch the lamp: $lit12", lit12 > 0.05)
    }

    /**
     * Leaning back 45°, along the line from the middle to twelve the look
     * leaves at 2θ from straight out, tilted towards twelve, and so meets
     * up at 2θ − 45°: it is in the lamp once that is within 32°, from
     * θ = 6.5° — 1.6 sin 6.5° = 0.181 of the way out. The lamp's edge is
     * there, within a pixel, worked out and drawn, and clean: dark a
     * hundredth of the radius inside it, lit a hundredth out.
     */
    @Test
    fun `the lamp ends cleanly, where the look leaves it`() {
        val up = readingAngle
        val edge = 1.6 * sin(Math.toRadians(6.5))
        // Clean, as the room is: at the light a room gives, where the
        // glass shows it in proportion.
        fun light(y: Double, exposure: Double = Glint.DEFAULT_EXPOSURE) = Glint.lightAt(0.0, -y, up[0], up[1], up[2], exposure)
        val dark = light(edge - 0.01)
        val lit = light(edge + 0.01)
        println("MEASURE the lamp's edge at %.4f: %.4f a hundredth inside, %.4f a hundredth out".format(edge, dark, lit))
        assertTrue("the lamp's edge is not clean: $dark, $lit", lit > 5 * dark)
        fun across(exposure: Double): Pair<Double, Double> {
            val half = (light(edge - 0.01, exposure) + light(edge + 0.01, exposure)) / 2
            var lo = edge - 0.01
            var hi = edge + 0.01
            repeat(60) {
                val mid = (lo + hi) / 2
                if (light(mid, exposure) < half) lo = mid else hi = mid
            }
            return lo to half
        }
        val (at, _) = across(Glint.DEFAULT_EXPOSURE)
        println("MEASURE half way across the lamp's edge at %.5f of the way out, worked out at %.5f".format(at, edge))
        assertEquals("the lamp's edge is not where the look leaves it", edge, at, 0.001)
        // And drawn, in a bright room, where it is read off the pixels.
        val (strongAt, half) = across(STRONG)
        // Drawn: down the pixels straight above the middle, where the
        // light crosses half way.
        val view = clock(glint = true, up = up)
        val drawn = shot(view)
        val bare = shot(clock(glint = false, up = up))
        val b = view.glassRadiusForTest().toDouble()
        val column = side / 2
        var crossed = Double.NaN
        var below = laid(drawn, bare, (side / 2 - 10) * side + column) ?: 0.0
        for (y in side / 2 - 11 downTo side / 2 - (0.4 * b).toInt()) {
            val here = laid(drawn, bare, y * side + column) ?: continue
            if (below < half && here >= half) {
                crossed = y + 0.5 + (half - here) / (below - here)
                break
            }
            below = here
        }
        val want = side / 2.0 - strongAt * b
        println("MEASURE drawn, the lamp's edge crosses half way at y %.2f; worked out at %.2f".format(crossed, want))
        assertEquals("the drawn lamp's edge is not where it was worked out", want, crossed, 1.0)
    }

    /**
     * Standing up, the lamp's middle is squeezed onto the rounded edge at
     * twelve, where the glass meets the eye at a slant and so throws back
     * more; the lamp's lower rim reaches down the dome to 1.6 sin 29° =
     * 0.776 of the way out, and below the middle there is only the room's
     * dim walls.
     */
    @Test
    fun `standing up, the rounded edge catches the lamp`() {
        val view = clock(glint = true, up = upright)
        val lit = shot(view)
        val bare = shot(clock(glint = false, up = upright))
        val b = view.glassRadiusForTest().toDouble()
        var edgeMost = 0.0
        var lowerMost = 0.0
        for (y in 0 until side) for (x in 0 until side) {
            val dx = (x + 0.5 - side / 2.0) / b
            val dy = (y + 0.5 - side / 2.0) / b
            val r = hypot(dx, dy)
            if (r > 1.0 - 1.5 / b) continue
            val drawn = laid(lit, bare, y * side + x) ?: continue
            if (r >= Glint.CAP_END && dy < -0.9) edgeMost = max(edgeMost, drawn)
            if (dy > 0.05) lowerMost = max(lowerMost, drawn)
        }
        val dome = Glint.lightAt(0.0, -0.8, 0.0, 1.0, 0.0, STRONG)
        val above = Glint.lightAt(0.0, -0.75, 0.0, 1.0, 0.0, STRONG)
        println("MEASURE standing up: the rounded edge at twelve %.3f, the dome at 0.8 %.3f and 0.75 %.3f, the lower half at most %.3f".format(
            edgeMost, dome, above, lowerMost
        ))
        assertTrue("the rounded edge does not catch the lamp: $edgeMost", edgeMost > 0.2)
        assertTrue("the lamp does not reach down the dome to 0.776: $dome, $above", dome > 4 * above)
        assertTrue("the lower half is lit: $lowerMost", lowerMost < 0.03)
    }

    /**
     * Turned in its own plane the reflection turns with the phone — the
     * room is the same all round up — and is drawn turned, not worked out
     * again; leaning a degree further it is worked out again, a tenth of a
     * degree it is not.
     */
    @Test
    fun `turned in its own plane it turns, and is not worked out again`() {
        val view = clock(glint = true, up = readingAngle)
        shot(view)
        assertEquals(1, view.glintMapsMadeForTest())
        val quarter = doubleArrayOf(sqrt(0.5), 0.0, sqrt(0.5))
        view.tiltForTest(quarter[0].toFloat(), quarter[1].toFloat(), quarter[2].toFloat())
        val lit = shot(view)
        assertEquals("worked out again for a turn alone", 1, view.glintMapsMadeForTest())
        val seen = against(lit, shot(clock(glint = false, up = quarter)), view.glassRadiusForTest().toDouble(), quarter)
        println("MEASURE turned a quarter: off by %.4f on average, %.4f for all but the worst hundredth".format(seen.mean, seen.p99))
        assertTrue("not drawn turned", seen.mean < 0.003 && seen.p99 < 0.012)
        fun lean(degrees: Double) {
            val a = Math.toRadians(degrees)
            view.tiltForTest(sin(a).toFloat(), 0f, cos(a).toFloat())
            shot(view)
        }
        lean(46.0)
        assertEquals("a degree further and not worked out again", 2, view.glintMapsMadeForTest())
        lean(46.1)
        assertEquals("worked out again for a tenth of a degree", 2, view.glintMapsMadeForTest())
        // What it costs, on this computer: drawn with the reflection
        // worked out again, and drawn with it only turned.
        val worked = (0 until 8).map { k ->
            val t = System.nanoTime()
            lean(47.0 + k)
            System.nanoTime() - t
        }.sorted()[4]
        val turned = (0 until 8).map { k ->
            val a = Math.toRadians(54.0)
            val t = System.nanoTime()
            view.tiltForTest((sin(a) * cos(k * 0.4)).toFloat(), (sin(a) * sin(k * 0.4)).toFloat(), cos(a).toFloat())
            shot(view)
            System.nanoTime() - t
        }.sorted()[4]
        println("MEASURE drawn with the reflection worked out again %.1f ms, only turned %.1f ms".format(worked / 1e6, turned / 1e6))
        assertEquals("worked out again for turns", 10, view.glintMapsMadeForTest())
        // Switched off, its map is let go; on again, made anew.
        view.glassGlint = false
        shot(view)
        view.glassGlint = true
        shot(view)
        assertEquals("the map kept while the reflection was off", 11, view.glintMapsMadeForTest())
    }

    /**
     * The screen's flat glass, as the round one: worked out again only
     * when it would look different. A tenth of a degree — a hand's
     * tremor, which is every frame a phone is held — or a thousandth more
     * light, and the map is the one made; a degree, or twice the light, a
     * new one. It was worked out again, all thirty thousand texels of it,
     * every time the smoothed gravity moved at all.
     */
    @Test
    fun `the flat glass is not worked out again for a hand's tremor`() {
        val view = clock(glint = true, up = readingAngle).apply {
            chronoProvider = { 83_000L }
            lcdChrono = true
        }
        shot(view)
        val made = view.glintMapsMadeForTest()
        fun lean(degrees: Double) {
            val a = Math.toRadians(degrees)
            view.tiltForTest(0f, sin(a).toFloat(), cos(a).toFloat())
            shot(view)
        }
        lean(45.1)
        assertEquals("worked out again for a tenth of a degree", made, view.glintMapsMadeForTest())
        lean(45.0)
        assertEquals("worked out again for coming back", made, view.glintMapsMadeForTest())
        lean(46.0)
        assertEquals("not worked out again for a degree", made + 1, view.glintMapsMadeForTest())
        view.ambienceForTest(STRONG_LUX * 1.001, STRONG_LEVEL, 1.0)
        shot(view)
        assertEquals("worked out again for a thousandth more light", made + 1, view.glintMapsMadeForTest())
        view.ambienceForTest(STRONG_LUX * 2.0, STRONG_LEVEL, 1.0)
        shot(view)
        assertEquals("not worked out again for twice the light", made + 2, view.glintMapsMadeForTest())
        view.ambienceForTest(STRONG_LUX * 2.0, STRONG_LEVEL, 0.999)
        shot(view)
        assertEquals("worked out again for a thousandth of the roof", made + 2, view.glintMapsMadeForTest())
        view.ambienceForTest(STRONG_LUX * 2.0, STRONG_LEVEL, 0.0)
        shot(view)
        assertEquals("not worked out again out of doors", made + 3, view.glintMapsMadeForTest())
    }

    /** Near the rim it stays on the glass: nothing is added beyond it. */
    @Test
    fun `nothing past the glass`() {
        // Rolled 68.5°, the lamp's middle is nine tenths of the way out —
        // 1.6 sin 34.25° — and the lamp reaches past the edge.
        val a = Math.toRadians(68.5)
        val up = doubleArrayOf(-sin(a), 0.0, cos(a))
        val view = clock(glint = true, up = up)
        val lit = shot(view)
        val bare = shot(clock(glint = false, up = up))
        val b = view.glassRadiusForTest()
        var past = 0
        for (y in 0 until side) for (x in 0 until side) {
            if (hypot(x + 0.5 - side / 2.0, y + 0.5 - side / 2.0) < b + 1.5) continue
            if (lit[y * side + x] != bare[y * side + x]) past++
        }
        println("MEASURE the lamp at %.2f of the way out: %d pixels changed past the glass".format(-view.glintSpotForTest()!![0], past))
        assertEquals("the lamp spills off the glass", 0, past)
    }

    /**
     * Before the light sensor has said — or on a phone with none — the
     * glass shows a lived-in room of 150 lux against a screen at two
     * fifths, and at night an eighth of that light on a dial that has gone
     * down to three tenths, and is drawn so: on a clock that was already
     * showing the day, too, the moment night falls on it.
     */
    @Test
    fun `at night the room is dark`() {
        val view = clock(glint = true, up = readingAngle, ambience = null)
        shot(view)
        view.theme = ClockThemes.dim(ClockThemes.MIDNIGHT)
        val lit = shot(view)
        val bare = shot(clock(glint = false, up = readingAngle, night = true, ambience = null))
        val room = Glint.exposure(0.12 * 150.0, Surroundings.screenNits(0.4), night = true)
        val seen = against(lit, bare, view.glassRadiusForTest().toDouble(), readingAngle, room)
        val day = Glint.lightAt(0.0, -0.6123, 0.0, sqrt(0.5), sqrt(0.5), Glint.DEFAULT_EXPOSURE)
        println("MEASURE at night: off by %.4f on average, %.4f at worst; brightest %.3f against %.3f by day".format(seen.mean, seen.most, seen.brightest, day))
        assertTrue("at night not drawn as worked out", seen.mean < 0.003 && seen.most < 0.03)
        assertTrue("at night as bright as by day: ${seen.brightest}", seen.brightest < day * 0.4)
    }

    /**
     * "No veo la reflexión en el cristal por algún motivo." His living room
     * in the evening is seven or eight lux by the phone's own meter; and
     * the lamp's light in the glass was held against a screen that shines
     * whatever the room does, which left a thousandth of it to be seen.
     */
    @Test
    fun `in the evening's few lux the lamp is still seen in the glass`() {
        fun brightest(lux: Double): Double {
            val lit = shot(clock(glint = true, up = readingAngle, ambience = doubleArrayOf(lux, 0.4, 1.0)))
            val bare = shot(clock(glint = false, up = readingAngle, ambience = doubleArrayOf(lux, 0.4, 1.0)))
            val radius = clock(glint = true, up = readingAngle).also { shot(it) }.glassRadiusForTest().toDouble()
            return against(lit, bare, radius, readingAngle, Glint.exposure(lux, Surroundings.screenNits(0.4), night = false)).brightest
        }
        val seen = listOf(0.0, 7.5, 300.0, 5_000.0).associateWith { brightest(it) }
        println("MEASURE the lamp in the glass, as a share of white, by the lux of the room: " + seen.entries.joinToString(" ") { "%.1f:%.3f".format(it.key, it.value) })
        assertEquals("a lamp in the dark", 0.0, seen[0.0]!!, 1e-9)
        assertTrue("in the living room there is ${seen[7.5]} of it", seen[7.5]!! > 0.04)
        assertTrue("it is no more by a stronger lamp", seen[300.0]!! > seen[7.5]!!)
        assertTrue("a room is a glare", seen[300.0]!! < 0.09)
        assertTrue("by a window it is no more than in a room", seen[5_000.0]!! > 2 * seen[300.0]!!)
        // The more light the more of it, and never by a jump.
        var last = 0.0
        for (step in 0..200) {
            val now = Glint.exposure(Math.pow(10.0, step / 40.0 - 1.0), Surroundings.screenNits(0.4), night = false)
            assertTrue("less of it with more light", now >= last)
            assertTrue("a jump at step $step", last == 0.0 || now < last * 1.1 + 0.05)
            last = now
        }
    }

    /**
     * Pinched smaller, the dial's glass is smaller, and so is its map:
     * drawn as worked out at the new size, not the old map stretched.
     */
    @Test
    fun `a smaller dial, a glass worked out for it`() {
        val view = clock(glint = true, up = askew)
        shot(view)
        val before = view.glassRadiusForTest()
        view.dialScale = 0.6f
        val lit = shot(view)
        val after = view.glassRadiusForTest()
        val bare = shot(clock(glint = false, up = askew).apply { dialScale = 0.6f })
        val seen = against(lit, bare, after.toDouble(), askew)
        println("MEASURE the glass %.1f px across, pinched to %.1f: off by %.4f on average, %.4f for all but the worst hundredth; %d pixels".format(
            before, after, seen.mean, seen.p99, seen.count
        ))
        assertTrue("the glass did not shrink: $before, $after", after < before * 0.7f)
        assertEquals("not worked out again for the smaller glass", 2, view.glintMapsMadeForTest())
        assertTrue("the smaller glass not drawn as worked out", seen.count > 50_000 && seen.mean < 0.004 && seen.p99 < 0.02)
    }

    /**
     * The flat glass worked out again: the look from an eye 0.3 m off to a
     * point on the screen, thrown back about the screen's facing, straight
     * out — R = V − 2(V·N)N — the room or the sky seen along it, as much
     * as Schlick has Fresnel for the angle the eye meets the glass at, and
     * shown as the dome is.
     */
    private fun flatWorked(x: Double, y: Double, up: DoubleArray, exposure: Double, indoors: Double): Double {
        val eye = 0.30
        val v = doubleArrayOf(x, -y, -eye)
        val vn = v[2]
        val r = doubleArrayOf(v[0], v[1], v[2] - 2 * vn)
        val len = sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2])
        val u = sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2])
        val c = ((r[0] * up[0] + r[1] * up[1] + r[2] * up[2]) / (len * u)).coerceIn(-1.0, 1.0)
        val facing = -vn / len
        val reflects = 0.04 + 0.96 * (1 - facing).pow(5)
        val seen = indoors * Worked.room(c) / Worked.onLevel + (1 - indoors) * Worked.sky(c)
        return 0.35 * (1 - exp(-0.4 * reflects * seen * exposure / 0.35))
    }

    @Test
    fun `the flat glass as worked out`() {
        val random = java.util.Random(11)
        var worst = 0.0
        repeat(3000) {
            // Out to half a metre either way, where the angle the eye meets
            // the glass at is far from square and Fresnel says so.
            val x = (random.nextDouble() - 0.5) * 1.0
            val y = (random.nextDouble() - 0.5) * 1.0
            val up = doubleArrayOf(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble())
            val e = exp(random.nextDouble() * 6 - 2)
            val s = random.nextDouble()
            worst = max(worst, abs(Glint.flatLightAt(x, y, 0.30, up[0], up[1], up[2], e, s) - flatWorked(x, y, up, e, s)))
        }
        println("MEASURE the flat glass against it worked out from scratch: %.2e at worst".format(worst))
        assertTrue("the flat glass is not as worked out: $worst", worst < 1e-10)
    }

    /**
     * "El reflejo del cristal en el cronómetro digital solo puede darse
     * sobre el LCD y con un efecto de cristal plano." The chronograph with a
     * screen in it: the glass is the screen's, and nowhere else changes;
     * and it is flat — drawn, pixel by pixel over the screen wherever it is
     * dark enough to tell, as [Glint.flatLightAt] has it from an eye 0.3 m
     * off, lying flat, leaning back and leaning back as far as the lamp's
     * edge, where it crosses the screen.
     */
    @Test
    fun `the digital screen has a flat glass, and nothing else has one`() {
        val xdpi = context.resources.displayMetrics.xdpi.toDouble().takeIf { it > 1.0 } ?: context.resources.displayMetrics.densityDpi.toDouble()
        val metre = 0.0254 / xdpi
        val edge = doubleArrayOf(0.0, sin(Math.toRadians(32.0)), cos(Math.toRadians(32.0)))
        // One dial turned through the three, so that what it draws is
        // worked out again as it turns, and a bare one to lay it against.
        val view = clock(glint = true, up = flat).apply {
            chronoProvider = { 83_000L }
            lcdChrono = true
        }
        for ((what, up) in listOf("lying flat" to flat, "at the lamp's edge" to edge, "leaning back" to readingAngle)) {
            fun screen(glint: Boolean): ClockView = clock(glint = glint, up = up).apply {
                chronoProvider = { 83_000L }
                lcdChrono = true
            }
            view.tiltForTest(up[0].toFloat(), up[1].toFloat(), up[2].toFloat())
            val with = shot(view)
            save(with, "glass-digital-screen-" + what.replace(' ', '-').replace("'", ""))
            val without = shot(screen(false))
            val glass = view.lcdGlassForTest()!!
            val corner = glass[4]
            fun onGlass(x: Int, y: Int, inset: Float): Boolean {
                val px = x + 0.5f
                val py = y + 0.5f
                if (px < glass[0] + inset || px > glass[2] - inset || py < glass[1] + inset || py > glass[3] - inset) return false
                val cx = px.coerceIn(glass[0] + corner, glass[2] - corner)
                val cy = py.coerceIn(glass[1] + corner, glass[3] - corner)
                return Math.hypot((px - cx).toDouble(), (py - cy).toDouble()) <= corner - inset
            }
            var outside = 0
            var inside = 0
            val errors = ArrayList<Double>()
            for (y in 0 until side) for (x in 0 until side) {
                val i = y * side + x
                if (!onGlass(x, y, -1f)) {
                    if (with[i] != without[i]) outside++
                    continue
                }
                if (with[i] != without[i]) inside++
                if (!onGlass(x, y, 3f)) continue
                val drawn = laid(with, without, i) ?: continue
                val worked = Glint.flatLightAt((x + 0.5 - side / 2.0) * metre, (y + 0.5 - side / 2.0) * metre, 0.30, up[0], up[1], up[2], STRONG, 1.0)
                errors += abs(drawn - worked)
            }
            errors.sort()
            println("MEASURE %s: the screen's glass changes %d pixels on it, %d off it; drawn against worked out over %d pixels, %.4f on average, %.4f for all but the worst hundredth".format(
                what, inside, outside, errors.size, errors.average(), errors[(errors.size * 0.99).toInt()]
            ))
            assertEquals("$what: the glass changed the dial off the screen", 0, outside)
            assertTrue("$what: no glass on the screen", inside > 5_000)
            assertTrue("$what: the flat glass not drawn as worked out", errors.size > 5_000 && errors.average() < 0.004 && errors[(errors.size * 0.99).toInt()] < 0.02)
        }
        // In the lamp's colour under a roof and the sky's out of doors, read
        // off the screen's pixels: each the bare one plus a of the way to
        // the tint, a as the flat glass has it; the tint that fits them
        // all, by least squares, channel by channel.
        for ((indoors, tint) in listOf(1.0 to Glint.LAMP_TINT, 0.0 to Glint.SKY_TINT)) {
            val ambience = doubleArrayOf(STRONG_LUX, STRONG_LEVEL, indoors)
            val shown = clock(glint = true, up = flat, ambience = ambience).apply {
                chronoProvider = { 83_000L }
                lcdChrono = true
            }
            val lit = shot(shown)
            val bare = shot(clock(glint = false, up = flat, ambience = ambience).apply {
                chronoProvider = { 83_000L }
                lcdChrono = true
            })
            val glass = shown.lcdGlassForTest()!!
            val top = DoubleArray(3)
            var bottom = 0.0
            for (y in (glass[1] + 4).toInt() until (glass[3] - 4).toInt()) for (x in (glass[0] + glass[4]).toInt() until (glass[2] - glass[4]).toInt()) {
                val a = Glint.flatLightAt((x + 0.5 - side / 2.0) * metre, (y + 0.5 - side / 2.0) * metre, 0.30, flat[0], flat[1], flat[2], STRONG, indoors)
                val l = lit[y * side + x]
                val o = bare[y * side + x]
                top[0] += a * (Color.red(l) - (1 - a) * Color.red(o))
                top[1] += a * (Color.green(l) - (1 - a) * Color.green(o))
                top[2] += a * (Color.blue(l) - (1 - a) * Color.blue(o))
                bottom += a * a
            }
            val got = top.map { it / bottom }
            // Each pixel is a whole number twice over — the glass's colour
            // premultiplied by its alpha, then laid on the screen — a level
            // and a half at most, which the tint read back divides by a.
            val a = Glint.flatLightAt(0.0, 0.0, 0.30, flat[0], flat[1], flat[2], STRONG, indoors)
            val rounding = 1.5 / a
            println("MEASURE the flat glass %s drawn in (%.1f, %.1f, %.1f), its tint (%d, %d, %d), to within %.1f".format(
                if (indoors > 0.5) "under a roof" else "out of doors", got[0], got[1], got[2], Color.red(tint), Color.green(tint), Color.blue(tint), rounding
            ))
            assertEquals(Color.red(tint).toDouble(), got[0], rounding)
            assertEquals(Color.green(tint).toDouble(), got[1], rounding)
            assertEquals(Color.blue(tint).toDouble(), got[2], rounding)
        }
        // And the chronograph drawn as charts, which has no glass for its
        // digits to be behind, has no glass — even after a screen had one.
        view.flatChrono = true
        val charts = shot(view)
        val bare = shot(clock(glint = false, up = readingAngle).apply {
            chronoProvider = { 83_000L }
            lcdChrono = true
            flatChrono = true
        })
        val changed = charts.indices.count { charts[it] != bare[it] }
        println("MEASURE the chronograph as charts, after a screen with glass: %d pixels changed by the glass".format(changed))
        assertEquals("glass over charts", 0, changed)
    }

    /**
     * The accelerometer: listened to while the reflection is on and the
     * clock is on show, and not otherwise — a phone in a drawer should not
     * be measuring which way up it is — and what it says moves the lamp,
     * smoothed: up as it settles over a few dozen readings. The dial is
     * drawn again only when up has turned enough to see.
     */
    @Test
    fun `it follows the accelerometer only while it is on and on show`() {
        System.setProperty(WINDOWS_VISIBLE, "true")
        val sensors = Shadows.shadowOf(context.getSystemService(SensorManager::class.java))
        val accelerometer = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        sensors.addSensor(accelerometer)
        fun listening(): Boolean = sensors.getListeners().any { sensors.hasListener(it, accelerometer) }
        Robolectric.buildActivity(Activity::class.java).use { c ->
            c.setup()
            val view = ClockView(c.get()).apply { shakeDropEnabled = false }
            c.get().setContentView(view)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertFalse("listening with nothing to listen for", listening())
            view.glassGlint = true
            assertTrue("the reflection on, and not listening", listening())
            // Lying flat, said forty times: up settles to the middle.
            repeat(40) { sensors.sendSensorEventToListeners(event(sensors, 0f, 0f, 9.81f), accelerometer) }
            val lying = view.glintSpotForTest()!!
            println("MEASURE after forty readings lying flat the lamp is at (%.3f, %.3f)".format(lying[0], lying[1]))
            assertEquals(0f, lying[0], 0.01f)
            assertEquals(0f, lying[1], 0.01f)
            val shadowView = org.robolectric.Shadows.shadowOf(view)
            // Drawn once, as a phone would on the next frame: what is drawn
            // is what a reading is measured against.
            view.draw(Canvas(Bitmap.createBitmap(maxOf(1, view.width), maxOf(1, view.height), Bitmap.Config.ARGB_8888)))
            shadowView.clearWasInvalidated()
            repeat(5) { sensors.sendSensorEventToListeners(event(sensors, 0f, 0f, 9.81f), accelerometer) }
            assertFalse("drawn again for an up that has not turned", shadowView.wasInvalidated())
            repeat(5) { sensors.sendSensorEventToListeners(event(sensors, 0f, 1.0f, 9.76f), accelerometer) }
            assertTrue("not drawn again for an up that has turned", shadowView.wasInvalidated())
            // The knock switched on and off again does not take the
            // accelerometer from the glass.
            view.shakeDropEnabled = true
            view.shakeDropEnabled = false
            assertTrue("the knock put down the glass's accelerometer", listening())
            view.glassGlint = false
            assertFalse("the reflection off, and still listening", listening())
            view.glassGlint = true
            assertTrue("on again, and not listening", listening())
            // Put away: stopped, and the window no longer on show.
            c.pause().stop()
            c.get().window.decorView.visibility = View.INVISIBLE
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertFalse("listening with the clock put away", listening())
        }
    }

    /** Not over the planets alone, where the dial is a window on the sky and not a watch. */
    @Test
    fun `no lamp over the sky alone`() {
        fun sky(glint: Boolean): IntArray = shot(clock(glint = glint, up = readingAngle).apply { skyOnly = true })
        val with = sky(true)
        val without = sky(false)
        val changed = with.indices.count { with[it] != without[it] }
        println("MEASURE over the sky alone the glass changes $changed pixels")
        assertEquals("a lamp over the sky", 0, changed)
    }

    /** One reading of the accelerometer: up along the phone's own axes. */
    private fun event(sensors: ShadowSensorManager, x: Float, y: Float, z: Float): SensorEvent {
        val event = sensors.createSensorEvent()
        val field = SensorEvent::class.java.getField("values")
        field.isAccessible = true
        field.set(event, floatArrayOf(x, y, z))
        return event
    }

    /** Offered for the dial, in both languages, and given to the clock. */
    @Test
    fun `offered for the dial and given to the clock`() {
        assertTrue(FaceOptions.shows(Face.ANALOG, Prefs.GLASS_GLINT))
        assertFalse(FaceOptions.shows(Face.DIGITAL, Prefs.GLASS_GLINT))
        val spanish = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("es")) }
        ).getString(R.string.pref_glass_glint_title)
        assertTrue("not in Spanish: $spanish", spanish != context.getString(R.string.pref_glass_glint_title))
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.GLASS_GLINT, true)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertNotNull(c.get())
            assertTrue("the clock was not given its glass", c.get().clockForTest().glassGlint)
        }
    }

    companion object {
        const val WINDOWS_VISIBLE = "robolectric.areWindowsMarkedVisible"

        /**
         * A bright room against a screen half up, for the tests that read
         * the drawn glass pixel by pixel and want its light well clear of
         * the last bit: the lamp's middle a quarter of white, as the
         * glass was first drawn.
         */
        const val STRONG_LUX = 5300.0
        const val STRONG_LEVEL = 0.5
        val STRONG = STRONG_LUX / Surroundings.screenNits(STRONG_LEVEL)
    }
}
