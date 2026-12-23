package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A cloud lit by the sun — see [CloudLight] — asked of the pixels it paints:
 * what a flat sheet of it has, which side of a hill of it is the brighter
 * and by how much, and where its shadow falls.
 *
 * By itself, with clouds made for the purpose. What of it reaches the glass
 * is in [GlobeLightTest].
 */
class CloudLightTest {

    private val size = 512
    private val half = size / 2.0
    private val disc = DiscProjection.of(Hemisphere.View.NORTH, size)

    /** The way to a sun standing [degrees] up over the middle of the picture, on the side [bearing] degrees round from the right. */
    private fun sun(degrees: Double, bearing: Double = 0.0): DoubleArray {
        val up = Math.toRadians(degrees)
        val round = Math.toRadians(bearing)
        return doubleArrayOf(Math.cos(up) * Math.cos(round), Math.cos(up) * Math.sin(round), Math.sin(up))
    }

    private fun cloud(at: (x: Double, y: Double) -> Double): ByteArray = ByteArray(size * size) { i ->
        val x = (i % size + 0.5 - half) / half
        val y = (i / size + 0.5 - half) / half
        if (disc.onWorld(i)) Math.round(at(x, y).coerceIn(0.0, 1.0) * SatelliteClouds.THICKEST).toInt().toByte() else 0
    }

    private fun painted(cover: ByteArray, sun: DoubleArray): IntArray =
        IntArray(size * size) { 0x12345678 }.also { CloudLight.paint(disc, cover, sun, it) }

    private fun at(px: Int, py: Int) = py * size + px

    private fun cosZ(px: Int, py: Int, sun: DoubleArray): Double {
        val x = (px + 0.5 - half) / half
        val y = (py + 0.5 - half) / half
        return x * sun[0] + y * sun[1] + Math.sqrt(1.0 - x * x - y * y) * sun[2]
    }

    /** What is seen of ground of one [grey] with a pixel of the cloud's drawn over it, in red, green and blue. */
    private fun over(grey: Double, pixel: Int): DoubleArray {
        val share = (pixel ushr 24) / 255.0
        return DoubleArray(3) { grey * (1.0 - share) + ((pixel shr (16 - 8 * it)) and 0xFF) * share }
    }

    /** A sheet as thick everywhere leans no way: it has its top's light, over ground in its own shadow, all over the day and into the night. */
    @Test
    fun `a flat sheet of cloud is lit as level as it lies`() {
        val thick = SatelliteClouds.THICKEST / 255.0
        var asked = 0
        for (sun in listOf(sun(90.0), sun(40.0, 70.0), sun(5.0, 200.0), sun(-20.0, 310.0))) {
            val pixels = painted(cloud { _, _ -> 1.0 }, sun)
            for (py in 60..450 step 6) for (px in 60..450 step 6) {
                val i = at(px, py)
                // Short of the edge, where it thins, and where the shadow of what is off the world would fall.
                if (!disc.onWorld(i) || disc.rho[i] > 0.85) continue
                val cos = cosZ(px, py, sun)
                val lit = GlobeLight.lit(cos, tops = true)
                val seen = over(120.0, pixels[i])
                for (c in 0..2) {
                    val wanted = 120.0 * (1.0 - GlobeLight.shadow(cos) * thick) * (1.0 - thick) + ((lit shr (16 - 8 * c)) and 0xFF) * thick
                    assertEquals("colour $c at $px, $py under ${sun.toList()}", wanted, seen[c], 1.6)
                }
                asked++
            }
        }
        assertTrue("only $asked places asked", asked > 8_000)
    }

    /**
     * A round hill of cloud, with the sun lower and lower on one side of it:
     * the side to the sun has all of its light, the one away from it less,
     * and less the lower the sun, down to the least a slope keeps. Whichever
     * side the sun is on. Against Lambert's law with the hill's slope there
     * worked out from what it was made by, and not from its pixels.
     */
    @Test
    fun `a hill of cloud has a side to the sun and a side away from it`() {
        for ((wide, out) in listOf(0.0072 to 0.06, 0.0012 to 0.03)) {
            val hill = cloud { x, y -> Math.exp(-(x * x + y * y) / wide) }
            // How steep it is that far from its top, height for distance.
            val slope = 12.0 / 6371.0 * CloudLight.RELIEF * 2.0 * out / wide * Math.exp(-out * out / wide)
            for (bearing in listOf(0.0, 90.0, 215.0)) {
                val a = Math.toRadians(bearing)
                val kept = listOf(80.0, 45.0, 20.0, 8.0).map { degrees ->
                    val sun = sun(degrees, bearing)
                    val pixels = painted(hill, sun)
                    fun side(way: Int): Pair<Double, Double> {
                        val px = (half + way * out * half * Math.cos(a)).toInt()
                        val py = (half + way * out * half * Math.sin(a)).toInt()
                        val cos = cosZ(px, py, sun)
                        // Of the light a level sheet would have there, by its green, and of what the shadow hides with it the cloud's own share.
                        val share = ((pixels[at(px, py)] shr 8) and 0xFF) / ((GlobeLight.lit(cos, tops = true) shr 8) and 0xFF).toDouble() *
                            (pixels[at(px, py)] ushr 24) / (hill[at(px, py)].toInt() and 0xFF)
                        return share to cos
                    }
                    assertEquals("the side to the sun at $degrees round $bearing", 1.0, side(1).first, 0.02)
                    val (share, cos) = side(-1)
                    val wanted = (1.0 - slope * Math.sqrt(1.0 - cos * cos) / maxOf(cos, 0.10)).coerceAtLeast(CloudLight.LEAST.toDouble())
                    assertEquals("the side away from it at $degrees round $bearing", wanted, share, 0.035)
                    share
                }
                println("MEASURE the side of a hill of cloud away from a sun 80, 45, 20 and 8 degrees up keeps, with the sun $bearing round: " + kept.joinToString { "%.2f".format(it) })
                assertTrue("no lower side at $bearing: $kept", kept.zipWithNext().all { (high, low) -> low < high - 0.01 })
            }
            if (wide < 0.002) assertEquals("the steepest is not as dark as a slope gets", CloudLight.LEAST.toDouble(), painted(hill, sun(8.0)).let { p ->
                val i = at((half - out * half).toInt(), 256)
                ((p[i] shr 8) and 0xFF) / ((GlobeLight.lit(cosZ((half - out * half).toInt(), 256, sun(8.0)), tops = true) shr 8) and 0xFF).toDouble() * (p[i] ushr 24) / (hill[i].toInt() and 0xFF)
            }, 0.02)
        }
    }

    /**
     * The slope at a point is what the cloud rises by over thirty miles each
     * way, and not over fifteen: the photograph has a grain, and from one
     * point to the next it is the grain that is lit. Of a sheet that is all
     * grain, each point against its own neighbours two away.
     */
    @Test
    fun `the grain of the photograph is not lit`() {
        val chance = java.util.Random(33)
        val grain = cloud { _, _ -> 0.6 + 0.05 * chance.nextGaussian() }
        val sun = sun(20.0)
        val pixels = painted(grain, sun)
        val steep = 12.0 / 6371.0 * CloudLight.RELIEF / SatelliteClouds.THICKEST * half / 4.0
        fun thick(px: Int, py: Int) = grain[at(px, py)].toInt() and 0xFF
        for (py in 200..312 step 7) for (px in 200..312 step 7) {
            val cos = cosZ(px, py, sun)
            val x = (px + 0.5 - half) / half
            val y = (py + 0.5 - half) / half
            val rising = ((thick(px + 2, py) - thick(px - 2, py)) * (sun[0] - cos * x) + (thick(px, py + 2) - thick(px, py - 2)) * (sun[1] - cos * y)) * steep
            val wanted = (1.0 - rising / cos).coerceIn(CloudLight.LEAST.toDouble(), 1.0)
            val got = ((pixels[at(px, py)] shr 8) and 0xFF) / ((GlobeLight.lit(cos, tops = true) shr 8) and 0xFF).toDouble() * (pixels[at(px, py)] ushr 24) / thick(px, py)
            assertEquals("at $px, $py", wanted, got, 0.03)
        }
    }

    /**
     * At the edge of the world the cloud does not end: what is off it is as
     * high as what is beside it, or the world would have a dark ring round
     * it. On the disc a world is painted on, and on the coarse one it opens
     * with.
     */
    @Test
    fun `a sheet of cloud is level up to the edge of the world`() {
        for (size in listOf(HemisphereView.BAKE, HemisphereView.FIRST_BAKE)) {
            val disc = DiscProjection.of(Hemisphere.View.NORTH, size)
            val sheet = ByteArray(size * size) { if (disc.onWorld(it)) SatelliteClouds.THICKEST.toByte() else 0 }
            var asked = 0
            for (bearing in listOf(0.0, 120.0)) {
                val sun = sun(35.0, bearing)
                val pixels = IntArray(size * size).also { CloudLight.paint(disc, sheet, sun, it) }
                for (i in pixels.indices) {
                    if (!disc.onWorld(i) || disc.rho[i] < 0.94 || disc.rho[i] > 0.995) continue
                    val x = (i % size + 0.5 - size / 2.0) / (size / 2.0)
                    val y = (i / size + 0.5 - size / 2.0) / (size / 2.0)
                    val facing = Math.sqrt(1.0 - x * x - y * y)
                    val cos = x * sun[0] + y * sun[1] + facing * sun[2]
                    if (cos < 0.05) continue
                    val got = ((pixels[i] shr 8) and 0xFF) / ((GlobeLight.lit(cos, tops = true) shr 8) and 0xFF).toDouble() *
                        (pixels[i] ushr 24) / (SatelliteClouds.THICKEST * facing / SatelliteClouds.LIMB)
                    assertEquals("%.3f out on a disc of $size".format(disc.rho[i]), 1.0, got, 0.05)
                    asked++
                }
            }
            assertTrue("only $asked places asked", asked > size)
        }
    }

    /** Lambert's law, on a slope that is the same all along it: how much less light it has than a level one, by the sine it leans by over the sun's height. */
    @Test
    fun `a slope has as much less light as it leans from the sun`() {
        // Rising to the left from nothing to the thickest across four tenths of the world, and the sun on the right.
        val slope = cloud { x, _ -> 0.5 - x / 0.4 }
        val lean = 12.0 / 6371.0 / 0.4 * CloudLight.RELIEF
        for (degrees in listOf(60.0, 30.0, 12.0)) {
            val up = painted(slope, sun(degrees, 180.0))[at(256, 256)]
            val away = painted(slope, sun(degrees))[at(256, 256)]
            val sun = Math.toRadians(degrees)
            val wanted = 1.0 - lean * Math.cos(sun) / Math.sin(sun)
            val level = (GlobeLight.lit(Math.sin(sun), tops = true) shr 8) and 0xFF
            fun share(pixel: Int) = ((pixel shr 8) and 0xFF) * (pixel ushr 24) / (slope[at(256, 256)].toInt() and 0xFF).toDouble() / level
            // It leans to the right, and so to a sun on the right: there it has all of a level one's.
            assertEquals("to the sun at $degrees", 1.0, share(away), 0.015)
            assertEquals("away from it at $degrees", wanted, share(up), 0.015)
        }
    }

    /**
     * A small thick cloud, and the ground round it: dark beyond it from the
     * sun by as far as the rule throws a shadow and no further, as dark as
     * the rule has it, and nowhere else.
     */
    @Test
    fun `the shadow is beyond the cloud, as long and as dark as the rule has it`() {
        val wide = 0.08
        val one = cloud { x, y -> if (Math.hypot(x, y) < wide) 1.0 else 0.0 }
        for (degrees in listOf(60.0, 30.0, 12.0, 9.0)) for (bearing in listOf(0.0, 135.0)) {
            val sun = sun(degrees, bearing)
            val pixels = painted(one, sun)
            val a = Math.toRadians(bearing)
            var furthest = 0.0
            var darkest = 0
            for (py in 0 until size) for (px in 0 until size) {
                val i = at(px, py)
                if (one[i].toInt() != 0 || pixels[i] == 0) continue
                assertEquals("light where there is no cloud", 0, pixels[i] and 0xFFFFFF)
                val x = (px + 0.5 - half) / half
                val y = (py + 0.5 - half) / half
                val away = -(x * Math.cos(a) + y * Math.sin(a))
                if (pixels[i] ushr 24 > 12) {
                    // Clear of the cloud's own last pixel, it is all on the far side.
                    if (Math.hypot(x, y) > wide + 0.006) assertTrue("a shadow at $x, $y with the sun at $bearing", away > 0.0)
                    furthest = maxOf(furthest, Math.hypot(x, y))
                }
                darkest = maxOf(darkest, pixels[i] ushr 24)
            }
            // The rule at the end of it, where the sun is lower than over
            // the cloud, for the ground there has turned from it.
            var thrown = 0.0
            var up = 0.0
            repeat(30) {
                val x = -(wide + thrown)
                up = x * Math.cos(Math.toRadians(degrees)) + Math.sqrt(1.0 - x * x) * Math.sin(Math.toRadians(degrees))
                thrown = GlobeLight.thrown(up) * (Math.cos(Math.toRadians(degrees)) - up * x)
            }
            println("MEASURE the shadow of one cloud, the sun $degrees up and $bearing round: %.4f beyond it where the rule throws it %.4f, as dark as %d of 255".format(furthest - wide, thrown, darkest))
            // Within a pixel of the disc: they are four thousandths apart.
            assertEquals("the shadow at $degrees round $bearing", thrown, furthest - wide, 0.005)
            // And as dark as the rule has it between the far end of it and the cloud's own sides.
            if (thrown > 0.01) assertTrue(
                "as dark as $darkest at $degrees",
                darkest > GlobeLight.shadow(up) * SatelliteClouds.THICKEST - 1 && darkest < GlobeLight.shadow(Math.sin(Math.toRadians(degrees))) * SatelliteClouds.THICKEST + 1
            )
        }
    }

    /** Where the sun has set nothing throws a shadow, and there is nothing off the edge of the world. */
    @Test
    fun `there is no shadow by night and nothing off the world`() {
        val one = cloud { x, y -> if (Math.hypot(x, y) < 0.08) 1.0 else 0.0 }
        val night = painted(one, sun(-30.0))
        for (i in night.indices) if (one[i].toInt() == 0) assertEquals("something at $i by night", 0, night[i])
        assertTrue("no cloud by night", (night[at(256, 256)] ushr 24) == SatelliteClouds.THICKEST)
        val everywhere = painted(cloud { _, _ -> 1.0 }, sun(40.0))
        for (i in everywhere.indices) if (!disc.onWorld(i)) assertEquals("something off the world at $i", 0, everywhere[i])
        // Thinner at the edge of the world, as the veil is.
        assertTrue("as thick at the edge as in the middle", (everywhere[at(256, 1)] ushr 24) < 120)
    }
}
