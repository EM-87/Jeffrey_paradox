package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * How long the shadow is on a dial held in the hand.
 *
 * Reported from a phone, with the dial set to be held: the tilt of the
 * thing was not being taken into account and the shadow came out always
 * the same; it ought to lengthen and shorten as the phone really moves.
 *
 * Which way it points was already worked out from how the phone is
 * held. How long it is was drawn from the sun's height over the
 * horizon, which leaning a phone does not change. It is drawn now from
 * where the shadow of the style's tip really lands on the plate.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShadowLengthInHandTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 1000
    private val lat = 40.4

    // ------------------------------------------------------- the geometry

    /** A plate pointed north and leaned [degrees] towards the south: its top edge lifted. */
    private fun leaned(degrees: Double): Array<DoubleArray> {
        val a = Math.toRadians(degrees)
        return arrayOf(
            doubleArrayOf(1.0, 0.0, 0.0),
            doubleArrayOf(0.0, cos(a), sin(a)),
            doubleArrayOf(0.0, -sin(a), cos(a))
        )
    }

    /**
     * With the sun due south, the style, the sun and the lean are all in
     * one plane, and the answer can be written down: a style at the
     * latitude over the plate, and a sun that stands over the plate by
     * its own height and the lean together.
     */
    @Test
    fun `leaned towards the sun the shadow draws in, and away from it runs out`() {
        val phi = Math.toRadians(lat)
        val sun = 50.0
        var last = Double.MAX_VALUE
        for (lean in listOf(-35.0, -20.0, -10.0, 0.0, 10.0, 20.0, 35.0)) {
            val plate = leaned(lean)
            val tip = Sundial.shadowTipOnPlate(sun, 180.0, plate[0], plate[1], plate[2], lat)
            assertNotNull("no shadow with the plate leaned $lean°", tip)
            val wanted = cos(phi) + sin(phi) / tan(Math.toRadians(sun + lean))
            println("MEASURE leaned %+.0f° to a sun 50° up: the shadow is %.3f of the style long".format(lean, tip!![1]))
            assertEquals("how long the shadow is with the plate leaned $lean°", wanted, tip[1], 1e-9)
            assertEquals("which way it points", 0.0, tip[0], 1e-9)
            assertTrue("leaned further towards the sun it grew", tip[1] < last)
            last = tip[1]
        }
        // And which way it points is what it always was.
        val plate = leaned(20.0)
        assertEquals(
            Sundial.shadowOnPlate(sun, 150.0, plate[0], plate[1], plate[2], lat)!!,
            Sundial.shadowTipOnPlate(sun, 150.0, plate[0], plate[1], plate[2], lat)!![0], 0.0
        )
        // With the sun behind the plate there is none.
        val away = leaned(-60.0)
        assertNull(Sundial.shadowTipOnPlate(sun, 180.0, away[0], away[1], away[2], lat))
        // And off the meridian, on a level plate, it is the distance of
        // a point that has gone sideways as well: the foot of the style's
        // tip, and from there as far from the sun as the tip is high.
        val level = leaned(0.0)
        for (azimuth in listOf(95.0, 120.0, 225.0, 260.0)) {
            val az = Math.toRadians(azimuth)
            val far = sin(phi) / tan(Math.toRadians(sun))
            val x = -far * sin(az)
            val y = cos(phi) - far * cos(az)
            val tip = Sundial.shadowTipOnPlate(sun, azimuth, level[0], level[1], level[2], lat)!!
            assertEquals("how long the shadow is with the sun at $azimuth°", kotlin.math.hypot(x, y), tip[1], 1e-9)
            assertEquals("which way it points with the sun at $azimuth°", Math.toDegrees(kotlin.math.atan2(x, y)), tip[0], 1e-9)
        }
    }

    @Test
    fun `it is drawn as long as that, as far as the longest shadow goes`() {
        assertEquals(0f, Sundial.shadowReachInHand(0.0), 0f)
        assertEquals((Sundial.STYLE_LENGTH / Sundial.FULL_REACH).toFloat(), Sundial.shadowReachInHand(1.0), 1e-6f)
        assertEquals(2f * Sundial.shadowReachInHand(0.6), Sundial.shadowReachInHand(1.2), 1e-6f)
        assertEquals(1f, Sundial.shadowReachInHand(40.0), 0f)
        // A style as long as two thirds of the plate's radius: its
        // shadow at a summer noon ends on the plate, and a winter one
        // runs off it.
        val phi = Math.toRadians(lat)
        val summer = (cos(phi) + sin(phi) / tan(Math.toRadians(73.0))) * Sundial.STYLE_LENGTH
        val winter = (cos(phi) + sin(phi) / tan(Math.toRadians(26.0))) * Sundial.STYLE_LENGTH
        println("MEASURE the shadow at noon on a level plate at 40°: %.2f of the radius at midsummer, %.2f at midwinter".format(summer, winter))
        assertTrue("midsummer's noon shadow is $summer of the radius", summer in 0.5..0.9)
        assertTrue("midwinter's noon shadow is $winter of the radius", winter > 1.0)
    }

    // --------------------------------------------------------- the picture

    private fun noon(): Long =
        java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            // Solar noon in Madrid on the twenty-first of June, near enough.
            set(2026, java.util.Calendar.JUNE, 21, 12, 17, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** The rotation matrix a phone hands over, for a plate with those axes: its columns are them. */
    private fun matrix(plate: Array<DoubleArray>): FloatArray = floatArrayOf(
        plate[0][0].toFloat(), plate[1][0].toFloat(), plate[2][0].toFloat(),
        plate[0][1].toFloat(), plate[1][1].toFloat(), plate[2][1].toFloat(),
        plate[0][2].toFloat(), plate[1][2].toFloat(), plate[2][2].toFloat()
    )

    private fun dial(lean: Double?, name: String? = null, dress: SundialView.() -> Unit = {}): SundialView {
        val view = SundialView(context).apply {
            theme = ClockThemes.IVORY
            kind = Sundial.Kind.HORIZONTAL
            plate = Sundial.Plate.ROUND
            latitude = lat
            longitude = -3.7
            motto = false
            halfHours = false
            instruments = false
            atMs = noon()
            if (lean != null) {
                compass = true
                phoneBearing = 0.0
                phoneOrientation = matrix(leaned(lean))
            }
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
        }
        val map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${side}x$side")
        }
        shots[view] = map
        return view
    }

    private val shots = HashMap<SundialView, Bitmap>()

    /**
     * How light the glass of [view] is beside its shadow's own line,
     * [along] pixels from the foot: a little to one side, because at
     * noon the shadow lies up the noon line and the gnomon is drawn
     * over the middle of it.
     */
    private fun lightAt(view: SundialView, along: Float): Int {
        val ray = view.shadowRay!!
        val map = shots[view]!!
        var darkest = 3 * 255
        for (off in listOf(-10f, 10f)) {
            val x = (ray[0] + ray[2] * along - ray[3] * off).toInt()
            val y = (ray[1] + ray[3] * along + ray[2] * off).toInt()
            val p = map.getPixel(x, y)
            darkest = minOf(darkest, (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF))
        }
        return darkest
    }

    @Test
    fun `the shadow on the glass is shorter with the phone leaned to the sun and longer leaned away`() {
        val level = dial(0.0, "sundial-in-hand-level")
        val towards = dial(25.0, "sundial-in-hand-towards")
        val away = dial(-25.0, "sundial-in-hand-away")
        val r = level.shadowRay!!
        val reach = listOf(towards, level, away).map { it.shadowRay!![4] }
        println("MEASURE the shadow at noon, leaned 25° to the sun, level and 25° away: drawn to ${reach.map { it.toInt() }} px")
        assertTrue("the shadow leaned to the sun is ${reach[0]} and level ${reach[1]}", reach[0] < reach[1] * 0.85f)
        assertTrue("the shadow leaned away is ${reach[2]} and level ${reach[1]}", reach[2] > reach[1] * 1.3f)
        // All three point the same way: up the noon line.
        for (view in listOf(towards, away)) {
            assertEquals(r[2], view.shadowRay!![2], 0.02f)
            assertEquals(r[3], view.shadowRay!![3], 0.02f)
        }
        // And on the glass it is so. Past the end of the shortest and
        // well inside the longest there is shadow on the one and none
        // on the other; and past the end of the level one, the same.
        val first = (reach[0] + 12f).coerceAtMost(reach[2] * 0.6f)
        val second = reach[1] + 12f
        val a = lightAt(towards, first)
        val b = lightAt(away, first)
        val c = lightAt(level, second)
        val d = lightAt(away, second)
        println("MEASURE beside the line %.0f px out: %d of 765 leaned to the sun, %d leaned away; %.0f px out: %d level, %d leaned away".format(first, a, b, second, c, d))
        assertTrue("past the end of the shortest shadow the longest is no darker: $a and $b", a - b > 40)
        assertTrue("past the end of the level shadow the longest is no darker: $c and $d", c - d > 8)
        // Short of all three ends, all three are in shadow alike.
        val near = reach[0] * 0.4f
        assertEquals(lightAt(towards, near).toFloat(), lightAt(away, near).toFloat(), 12f)
        // By the arithmetic: the style's own length of the radius, and
        // the sun's height over each plate.
        val sun = SolarTime.position(lat, -3.7, noon())
        val phi = Math.toRadians(lat)
        fun lengths(lean: Double) = cos(phi) + sin(phi) / tan(Math.toRadians(sun.altitudeDeg + lean))
        val plateRadius = reach[1] / (lengths(0.0) * Sundial.STYLE_LENGTH).toFloat()
        println("MEASURE the sun is %.1f° up, the plate %.0f px in radius, and the level shadow %.2f of that".format(sun.altitudeDeg, plateRadius, reach[1] / plateRadius))
        assertEquals("the shadow leaned to the sun, in pixels", (lengths(25.0) * Sundial.STYLE_LENGTH * plateRadius).toFloat(), reach[0], 6f)
        assertEquals("the shadow leaned away, in pixels", (lengths(-25.0) * Sundial.STYLE_LENGTH * plateRadius).toFloat(), reach[2], 6f)
    }

    @Test
    fun `on a table the shadow is as long as it always was, however the phone is held`() {
        val table = dial(null)
        val asked = dial(null) { phoneBearing = 0.0; phoneOrientation = matrix(leaned(25.0)) }
        assertEquals(table.shadowRay!![4], asked.shadowRay!![4], 0f)
        // The diagram's length: a share of the longest shadow drawn, by
        // the sun's height over the horizon.
        val sun = SolarTime.position(lat, -3.7, noon())
        val phi = Math.toRadians(lat)
        val level = dial(0.0).shadowRay!![4]
        val plateRadius = level / ((cos(phi) + sin(phi) / tan(Math.toRadians(sun.altitudeDeg))) * Sundial.STYLE_LENGTH).toFloat()
        // On a plate that is larger on a table than in the hand, where
        // it gives up room to the ring of the compass and its arrow: 0.42 of
        // the view against 0.35.
        assertEquals(
            Sundial.shadowReach(sun.altitudeDeg) * Sundial.FULL_REACH * plateRadius * 0.42f / SundialView.POINTED_PLATE, table.shadowRay!![4], 2f
        )
        println("MEASURE at this noon the shadow is %.0f px on a table and %.0f in a hand held level".format(table.shadowRay!![4], level))
    }

    @Test
    fun `the clock's shadow is as long as its own sun makes it too`() {
        val level = dial(0.0) { civilShadow = true }
        val towards = dial(25.0) { civilShadow = true }
        assertNotNull(level.clockShadowRay)
        assertTrue(
            "the clock's shadow leaned to the sun is ${towards.clockShadowRay!![4]} and level ${level.clockShadowRay!![4]}",
            towards.clockShadowRay!![4] < level.clockShadowRay!![4] * 0.9f
        )
    }

    @Test
    fun `a style pointed at the sun casts nothing worth drawing, and nothing breaks`() {
        // Leaned until the style lies along the sun's own ray: the
        // style stands at the latitude over the plate, on the side away
        // from a noon sun, so the plate is leaned by what is left of a
        // half turn after the two of them.
        val sun = SolarTime.position(lat, -3.7, noon())
        val lean = 180.0 - sun.altitudeDeg - lat
        val view = dial(lean)
        val ray = view.shadowRay!!
        println("MEASURE a style pointed at the sun (the plate leaned %.1f°): a shadow of %.1f px".format(lean, ray[4]))
        assertTrue("the shadow of a style pointed at the sun is ${ray[4]} px", ray[4] < side * 0.02f)
        // And nothing of it is drawn: the picture is the one a degree
        // either side makes, but for the shadows those have.
        val one = dial(lean - 6.0)
        assertTrue("six degrees off, there is a shadow again: ${one.shadowRay!![4]}", one.shadowRay!![4] > ray[4] + 10f)
    }
}
