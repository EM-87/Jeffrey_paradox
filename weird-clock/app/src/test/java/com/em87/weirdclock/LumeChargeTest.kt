package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * The luminous paints, against what their makers and the books say of them
 * — see [Lume], [LumeCharge] and [LumePaint].
 *
 * One rule for how light fills the paint and how the dark empties it, and
 * two numbers in it. So it is held here to things measured by others that
 * were not all used to choose them, and to what was asked of it: that the
 * night fades as it did, and that a strong light at three in the morning
 * makes it blaze for a few seconds and leaves it brighter for a while.
 */
class LumeChargeTest {

    private val minute = 60_000L
    private val hour = 60 * minute

    /** The paint as the makers' test leaves it, at nought. */
    private fun tested() = LumeCharge().apply { nightFrom(0L) }

    private fun glow(charge: LumeCharge, ms: Long, paint: LumePaint = LumePaint.GREEN) = paint.glow(paint.light, charge, ms)

    /**
     * Six sheets by the test of DIN 67510-1 — a thousand lux of a xenon
     * lamp for five minutes — in thousandths of a candela a square metre,
     * by the minutes it has been dark: Swarco's afterglow paint, tested in
     * 2005; three Honeywell Lumilux pigments, SN-F25, SN-F50WS and SN-F2;
     * a Permalight strip; and Orafol's Oralux 9300.
     */
    private val sheets = mapOf(
        "Swarco" to mapOf(1 to 1506.0, 10 to 194.0, 30 to 63.0, 60 to 28.0, 2430 to 0.3),
        "SN-F25" to mapOf(5 to 690.0, 10 to 350.0, 60 to 50.0),
        "SN-F50WS" to mapOf(5 to 990.0, 10 to 500.0, 60 to 70.0),
        "SN-F2" to mapOf(5 to 550.0, 10 to 270.0, 60 to 40.0),
        "Permalight" to mapOf(10 to 150.0, 60 to 22.0),
        "Oralux" to mapOf(10 to 23.0, 60 to 3.0, 340 to 0.3)
    )

    @Test
    fun `it fades as six makers measured theirs to, from a minute to forty hours`() {
        val paint = tested()
        val off = ArrayList<Double>()
        for ((maker, sheet) in sheets) {
            // Each is of another strength, by the pigment in it: the fall is what is held to.
            val apart = sheet.map { (min, measured) -> ln(paint.candelas(min * minute) * 1000.0 / measured) }
            val strength = apart.average()
            println("MEASURE $maker: " + sheet.keys.zip(apart).joinToString { (min, d) -> "%d min %+.0f %%".format(min, 100 * (exp(d - strength) - 1)) })
            off += apart.map { it - strength }
        }
        val rms = sqrt(off.sumOf { it * it } / off.size)
        println("MEASURE all of them: %.1f %%, and at the worst %.0f %%".format(100 * rms, 100 * off.maxOf { abs(it) }))
        assertTrue("%.1f %% off the makers".format(100 * rms), rms < 0.06)
        assertEquals("its strength, five minutes on", 0.69, paint.candelas(5 * minute), 0.01)
    }

    /**
     * Nine coatings lit for twenty minutes at a thousand lux gave as the
     * light went, in candelas a square metre, what they gave ten minutes
     * later twenty times over (Yan and others, 2025, table 6). It is by the
     * first seconds that a paint tells how fast it fills.
     */
    @Test
    fun `as the light goes it gives twenty times what it gives ten minutes on`() {
        val atOnce = doubleArrayOf(2.78, 2.22, 2.50, 2.88, 3.33, 3.19, 3.92, 3.61, 3.93)
        val later = doubleArrayOf(0.15, 0.12, 0.15, 0.15, 0.19, 0.16, 0.17, 0.17, 0.17)
        val ratios = atOnce.zip(later) { a, b -> a / b }
        val measured = exp(ratios.map { ln(it) }.average())
        val paint = LumeCharge().apply { lit(1000.0, 0L); lit(0.0, 20 * minute) }
        val got = paint.candelas(20 * minute + 3_000L) / paint.candelas(30 * minute)
        println("MEASURE three seconds after twenty minutes of light against ten minutes after: %.1f, the coatings %.1f, from %.1f to %.1f".format(got, measured, ratios.min(), ratios.max()))
        assertEquals(measured, got, 0.05 * measured)
    }

    /**
     * And the night is the one there was, to the eye: what was drawn before
     * there was a sensor in it, (1 + t/90 s)^(−1.1) and the cube root of
     * that, which was liked. Within a hundredth part of the screen's white
     * or two after the first minute, and never dimmer.
     */
    @Test
    fun `left in the dark, the night is the one it was`() {
        val paint = tested()
        for (min in listOf(1, 5, 10, 30, 60, 180, 300, 540)) {
            val was = cbrt(Math.pow(1.0 + min * 60 / 90.0, -1.1))
            val now = glow(paint, min * minute)
            println("MEASURE %d min into the night: %.3f, and it was %.3f".format(min, now, was))
            assertTrue("dimmer than it was at $min min: $now for $was", now > was)
            assertTrue("brighter than it was at $min min: $now for $was", now < was + 0.09)
        }
    }

    /**
     * What was asked for: at two in the morning, four hours into the night,
     * a torch held to the phone for five seconds. It blazes past its full
     * colour for ten seconds and more, is three times over what it was for
     * minutes, and by the next night's hours has come back to what it was.
     */
    @Test
    fun `a torch in the night makes it blaze for seconds`() {
        val paint = tested()
        val at = 4 * hour
        val before = glow(paint, at)
        paint.lit(20_000.0, at)
        paint.lit(0.0, at + 5_000L)
        val off = at + 5_000L
        val seen = listOf(2_000L, 10_000L, minute, 10 * minute, 4 * hour).associateWith { glow(paint, off + it) }
        println("MEASURE four hours into the night at %.2f, five seconds of a torch: ".format(before) + seen.entries.joinToString { "%d s on %.2f".format(it.key / 1000, it.value) })
        assertTrue("does not blaze: ${seen[2_000L]}", seen.getValue(2_000L) > 2f)
        assertTrue("blazes for less than ten seconds", seen.getValue(10_000L) > 1.5f)
        assertTrue("still blazing at a minute", seen.getValue(minute) < 1.1f)
        assertTrue("no brighter ten minutes on: ${seen[10 * minute]} for $before", seen.getValue(10 * minute) > 2f * before)
        // Against the same night with no torch in it.
        assertEquals("still not back four hours on", glow(tested(), off + 4 * hour), seen.getValue(4 * hour), 0.03f)
    }

    /** A bedside lamp, which is a hundred times weaker, brings it back little by little and to less than its full colour. */
    @Test
    fun `a lamp brings it back little by little`() {
        val paint = tested()
        val at = 4 * hour
        val before = glow(paint, at)
        paint.lit(100.0, at)
        val under = listOf(2_000L, 30_000L, 2 * minute, 10 * minute, 60 * minute).map { glow(paint, at + it) }
        println("MEASURE under a lamp at %.2f: ".format(before) + under.joinToString { "%.2f".format(it) })
        assertTrue("not rising: $under", under.zipWithNext().all { (a, b) -> b > a })
        assertTrue("at once: ${under[0]}", under[0] < 0.8f * under.last())
        assertTrue("past its full colour for a lamp: ${under.last()}", under.last() < 1f)
        paint.lit(0.0, at + 10 * minute)
        assertTrue("nothing left of it a minute after", glow(paint, at + 11 * minute) > 2.5f * before)
    }

    /** What is told of the light a bit at a time comes to what is told of it at once; and time that runs back finds it as it was. */
    @Test
    fun `however often it is told, it is the same light`() {
        val once = tested().apply { lit(300.0, hour); lit(0.0, hour + 10 * minute) }
        val often = tested().apply { for (s in 0 until 600) lit(300.0, hour + s * 1000L); lit(0.0, hour + 10 * minute) }
        for (on in listOf(0L, 1_000L, minute, hour, 8 * hour)) {
            val want = once.candelas(hour + 10 * minute + on)
            assertEquals("$on ms on", want, often.candelas(hour + 10 * minute + on), 1e-9 * want)
        }
        assertEquals("a clock put back fills it", once.candelas(hour + 10 * minute), once.candelas(0L), 0.0)
    }

    /** The night it is in begun again — the screen built once more — leaves it what light has given it; another night does not. */
    @Test
    fun `a night begins once`() {
        val paint = tested().apply { lit(20_000.0, hour); lit(0.0, hour + 5_000L) }
        val had = paint.candelas(hour + minute)
        paint.nightFrom(0L)
        assertEquals("the torch forgotten", had, paint.candelas(hour + minute), 0.0)
        // Under a lamp that nobody has said has been put out.
        paint.lit(200.0, 23 * hour)
        paint.nightFrom(24 * hour)
        assertEquals("not as every night begins", tested().candelas(hour), paint.candelas(25 * hour), 1e-12)
    }

    /**
     * The blue starts dimmer and ends the night the brighter, to an eye
     * that sees it by its rods; and the two that shine by themselves are
     * the same all night, whatever light there is. So it is the tubes that
     * are the brightest before the first half hour is out, and by dawn even
     * the radium is brighter than either paint.
     */
    @Test
    fun `each paint has a night of its own`() {
        val night = tested()
        for (min in listOf(0, 1, 10, 20, 30, 60, 120, 540)) {
            println("MEASURE %d min: ".format(min) + LumePaint.entries.joinToString { "%s %.2f".format(it.key, glow(night, min * minute, it)) })
        }
        fun at(paint: LumePaint, min: Int) = glow(night, min * minute, paint)
        assertTrue("the blue is the brighter at first", at(LumePaint.BLUE, 0) < at(LumePaint.GREEN, 0))
        assertTrue("the blue is not the brighter at dawn", at(LumePaint.BLUE, 540) > 1.1f * at(LumePaint.GREEN, 540))
        assertTrue("the tubes outshine the paint at once", at(LumePaint.TRITIUM, 10) < at(LumePaint.GREEN, 10))
        assertTrue("the tubes do not outshine the paint", at(LumePaint.TRITIUM, 30) > at(LumePaint.GREEN, 30))
        assertTrue("the radium outshines the paint in the first hour", at(LumePaint.RADIUM, 60) < at(LumePaint.GREEN, 60))
        assertTrue("the radium does not outshine the paint at dawn", at(LumePaint.RADIUM, 540) > at(LumePaint.BLUE, 540))
        val lit = tested().apply { lit(20_000.0, 0L) }
        for (paint in listOf(LumePaint.TRITIUM, LumePaint.RADIUM)) {
            for (min in listOf(0, 540)) assertEquals("$paint changed", glow(night, 0L, paint), at(paint, min), 0f)
            assertEquals("$paint charged by a light", glow(night, 0L, paint), glow(lit, minute, paint), 0f)
        }
        val twelve = LumePaint.TRITIUM.glow(LumePaint.TRITIUM.atTwelve, night, 0L)
        assertTrue("the orange tube is as bright as the green: $twelve", twelve < at(LumePaint.TRITIUM, 0) && twelve > 0.15f)
    }

    /**
     * How the eye weighs a light between its cones and its rods, by the
     * CIE's 191 — worked out here another way, as Gao and others do it
     * (Optics Express 25, 18365, 2017): the one weight at which the two
     * things said of it agree, found by halving and not by going round.
     */
    @Test
    fun `rods and cones weigh a light as the CIE says`() {
        val c = 683.0 / 1699.0
        fun light(m: Double, cones: Double, rods: Double) = (m * cones + (1 - m) * rods * c) / (m + (1 - m) * c)
        var worst = 0.0
        for (sp in listOf(0.53, 1.0, 2.45, 3.1, 6.4)) for (step in 0..40) {
            val cones = 0.0002 * Math.pow(10.0, step / 40.0 * 4.6)
            val rods = cones * sp
            val want = when {
                cones >= 5.0 -> cones
                rods <= 0.005 -> rods
                else -> {
                    var low = 0.0
                    var high = 1.0
                    repeat(60) {
                        val m = (low + high) / 2
                        if (0.767 + 0.3334 * log10(light(m, cones, rods)) > m) low = m else high = m
                    }
                    light(low, cones, rods)
                }
            }
            val got = Lume.seen(cones, sp)
            worst = maxOf(worst, abs(got / want - 1))
            assertEquals("%.4f candelas, by the rods %.2f times".format(cones, sp), want, got, 0.002 * want)
        }
        println("MEASURE the eye's weighing: %.3f %% off at the worst".format(100 * worst))
    }
}
