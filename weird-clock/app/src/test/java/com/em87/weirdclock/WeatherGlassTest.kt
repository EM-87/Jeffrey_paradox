package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the needle points and how full the tube is.
 *
 * Both are claims about the weather made in the shape of a picture, which
 * is the kind of claim that goes wrong quietly: a needle a third of a turn
 * out still looks like a needle. So the arithmetic lives away from the
 * drawing and is checked here, at the ends of both scales and outside
 * them — because the interesting readings are the ones a garden instrument
 * cannot show, and what it does with those is the whole of whether it is
 * honest.
 */
class WeatherGlassTest {

    /**
     * Each of the five words is chosen at the pressure it was engraved at.
     *
     * The list is in order and the reading is the nearest mark, so this
     * also says the scale has not been reversed — the failure where a
     * deep low reads VERY DRY, which would be a barometer that is exactly
     * as useful as no barometer.
     */
    @Test
    fun `the column finds the word it was engraved beside`() {
        for (i in WeatherGlass.MARKS.indices) {
            assertEquals(
                "the mark at ${WeatherGlass.MARKS[i]} inches did not read as its own word",
                i, WeatherGlass.legend(WeatherGlass.MARKS[i])
            )
        }
        // And a storm reads as one, at either end and past both.
        assertEquals(0, WeatherGlass.legend(26.0))
        assertEquals(WeatherGlass.MARKS.size - 1, WeatherGlass.legend(32.0))
    }

    /**
     * Halfway between two marks it takes the lower one, and a hair past
     * takes the upper.
     *
     * Not a rule anybody would notice, and the reason to pin it is that
     * "nearest" and "the band it falls in" agree everywhere except here,
     * so this is the one reading that says which of the two was written.
     */
    @Test
    fun `the halfway point does not wobble`() {
        val between = (WeatherGlass.MARKS[1] + WeatherGlass.MARKS[2]) / 2.0
        assertEquals(1, WeatherGlass.legend(between))
        assertEquals(2, WeatherGlass.legend(between + 0.01))
    }

    /**
     * The plate runs from its foot to its head, and a column off the
     * plate stands below its last mark or above its first rather than
     * off the instrument.
     */
    @Test
    fun `the column stands on the plate and never leaves it`() {
        assertEquals(0f, WeatherGlass.rise(WeatherGlass.LOW_INCHES), 0.0001f)
        assertEquals(1f, WeatherGlass.rise(WeatherGlass.HIGH_INCHES), 0.0001f)
        assertEquals(0.5f, WeatherGlass.rise(29.5), 0.0001f)
        assertEquals("a deep low ran off the foot", 0f, WeatherGlass.rise(27.2), 0.0001f)
        assertEquals(1f, WeatherGlass.rise(31.6), 0.0001f)
    }

    /**
     * Gravity at sea level by the WMO's formula: 9.7802 on the equator,
     * 9.8062 half way and 9.8321 at a pole — the figures every table of
     * it gives — and the same north and south.
     */
    @Test
    fun `gravity is the WMO's, at the equator, half way and at the poles`() {
        assertEquals(9.7802, WeatherGlass.gravity(0.0), 0.0001)
        assertEquals(9.8062, WeatherGlass.gravity(45.0), 0.0001)
        assertEquals(9.8321, WeatherGlass.gravity(90.0), 0.0001)
        assertEquals(WeatherGlass.gravity(40.4), WeatherGlass.gravity(-40.4), 1e-12)
    }

    /**
     * Where gravity is standard and the brass is true, the only thing
     * left between the pressure and the column is the mercury's own
     * warmth: 45.497 degrees from the equator, and 62 °F.
     */
    @Test
    fun `where gravity is standard and the brass is true, only the mercury's warmth is left`() {
        val lat = 45.49721983
        assertEquals("gravity at $lat", WeatherGlass.STANDARD_GRAVITY, WeatherGlass.gravity(lat), 1e-6)
        val t = WeatherGlass.SCALE_TRUE_C
        val expected = 1013.25 / WeatherGlass.HPA_PER_INCH * (1.0 + 1.818e-4 * t)
        assertEquals(expected, WeatherGlass.inches(1013.25, t, lat), 1e-6)
        // And 1013.25 hPa is 29.921 standard inches, the figure every
        // conversion gives.
        assertEquals(29.9213, 1013.25 / WeatherGlass.HPA_PER_INCH, 0.0001)
    }

    /**
     * An afternoon at 20 °C at the latitude of Madrid: 1013.25 hPa,
     * which is 29.921 inches, stands at 30.042 on the plate — worked out
     * by hand from the three corrections. Warmer stands higher, colder
     * lower, and the same air on the equator holds up more mercury than
     * at a pole.
     */
    @Test
    fun `a warm afternoon reads high, as a real one did`() {
        assertEquals(30.0423, WeatherGlass.inches(1013.25, 20.0, 40.4), 0.0001)
        assertTrue(WeatherGlass.inches(1013.25, 30.0, 40.4) > WeatherGlass.inches(1013.25, 20.0, 40.4))
        assertTrue(WeatherGlass.inches(1013.25, -10.0, 40.4) < WeatherGlass.inches(1013.25, 20.0, 40.4))
        assertTrue(WeatherGlass.inches(1013.25, 20.0, 0.0) > WeatherGlass.inches(1013.25, 20.0, 90.0))
        // About half a hundredth of an inch for every degree: the figure
        // the old correction tables give for a brass-scaled barometer.
        val perDegree = WeatherGlass.inches(1015.9, 21.0, 45.0) - WeatherGlass.inches(1015.9, 20.0, 45.0)
        assertEquals(0.0049, perDegree, 0.0001)
    }

    /** And the tube, the same way: empty at the bottom mark, full at the top. */
    @Test
    fun `the column stands where the temperature is`() {
        assertEquals(0f, WeatherGlass.column(WeatherGlass.LOW_C), 0.0001f)
        assertEquals(1f, WeatherGlass.column(WeatherGlass.HIGH_C), 0.0001f)
        assertEquals(0.5f, WeatherGlass.column(15.0), 0.0001f)
        assertEquals("a Siberian morning emptied the tube past the bulb",
            0f, WeatherGlass.column(-45.0), 0.0001f)
        assertEquals(1f, WeatherGlass.column(60.0), 0.0001f)
        // Freezing is a third of the way up this particular tube, which is
        // worth writing down: it is the one reading anybody checks by eye.
        assertEquals(0.2857f, WeatherGlass.column(0.0), 0.0005f)
    }

    /**
     * The marks up the tube are every ten degrees and none of them is
     * outside it.
     *
     * A tick above the top of the glass is a tick drawn on the plate
     * behind it, which is how a scale stops looking like it belongs to the
     * thing it is on.
     */
    @Test
    fun `the ticks are every ten degrees and all of them fit`() {
        val ticks = WeatherGlass.ticks()
        assertEquals("−20 to 50 in tens is eight marks", 8, ticks.size)
        assertEquals(0f, ticks.first(), 0.0001f)
        assertEquals(1f, ticks.last(), 0.0001f)
        for (tick in ticks) assertTrue("a tick at $tick is off the tube", tick in 0f..1f)
        // Evenly spaced, which is the other half of "it is a scale".
        for (i in 1 until ticks.size) {
            assertEquals(1f / 7f, ticks[i] - ticks[i - 1], 0.0005f)
        }
    }

    /**
     * Both instruments or neither.
     *
     * One brass instrument on a pedestal with an empty bracket beside it
     * reads as a broken pedestal. The two quantities come out of the same
     * three services in the same request, so exactly one missing is a
     * service answering half a question — not a thermometer that has
     * fallen off.
     */
    @Test
    fun `the pedestal is empty unless both instruments have a reading`() {
        val both = Weather.Sky(
            temperatureC = Weather.Agreed(18.0, Weather.Trust.AGREED),
            pressureHpa = Weather.Agreed(1013.0, Weather.Trust.AGREED),
            answered = 3
        )
        assertTrue(WeatherGlass.readable(both))
        assertFalse(WeatherGlass.readable(both.copy(pressureHpa = Weather.Agreed.NOTHING)))
        assertFalse(WeatherGlass.readable(both.copy(temperatureC = Weather.Agreed.NOTHING)))
        assertFalse("an empty sky put two needles on the dial",
            WeatherGlass.readable(Weather.Sky()))
    }

    /**
     * A reading nobody confirmed is drawn faintly, the same as the sky
     * token's weather.
     *
     * Shown, because a lone reading is what is left on the day the other
     * services are down and that is the day the whole design exists for.
     * Shown differently, because a number nobody has checked is not the
     * same object as one two services measured — and a needle is exactly
     * the kind of drawing that claims more than it knows.
     */
    @Test
    fun `an unconfirmed reading is drawn faint`() {
        fun sky(t: Weather.Trust, p: Weather.Trust) = Weather.Sky(
            temperatureC = Weather.Agreed(18.0, t),
            pressureHpa = Weather.Agreed(1013.0, p),
            answered = 1
        )
        assertEquals(
            WeatherGlass.SURE,
            WeatherGlass.ink(sky(Weather.Trust.AGREED, Weather.Trust.AGREED))
        )
        assertEquals(
            "one lone reading did not take the pair down with it",
            WeatherGlass.UNSURE,
            WeatherGlass.ink(sky(Weather.Trust.LONE, Weather.Trust.AGREED))
        )
        assertEquals(
            WeatherGlass.UNSURE,
            WeatherGlass.ink(sky(Weather.Trust.AGREED, Weather.Trust.LONE))
        )
        assertTrue("faint is not fainter than solid", WeatherGlass.UNSURE < WeatherGlass.SURE)
    }
}
