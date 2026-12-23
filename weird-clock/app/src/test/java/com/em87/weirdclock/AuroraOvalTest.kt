package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The oval worked out from the magnetic index — see [AuroraOval] — against
 * what is known of it from elsewhere: the magnetic latitudes of the
 * observatories, the formula's own values, NOAA's forecast and the
 * satellite's photographs.
 */
class AuroraOvalTest {

    private val north = AuroraOval.Edge.POLEWARD
    private val equatorward = AuroraOval.Edge.EQUATORWARD
    private val diffuse = AuroraOval.Edge.DIFFUSE

    /** Stations whose corrected geomagnetic latitude is published, to a few tenths, and moves by less than one in a decade. */
    @Test
    fun `a place's magnetic latitude and longitude are what the field gives it`() {
        for ((name, place, wanted) in listOf(
            Triple("Tromsø", 69.65 to 18.95, 67.2 to 100.1),
            Triple("Kiruna", 67.85 to 20.42, 65.3 to 100.2),
            Triple("Fairbanks", 64.84 to -147.72, 65.1 to 269.2),
            Triple("Longyearbyen", 78.22 to 15.65, 76.0 to 106.6),
            Triple("Yellowknife", 62.45 to -114.37, 68.5 to 306.3),
            Triple("Reykjavik", 64.13 to -21.9, 64.1 to 63.4),
            Triple("Hobart", -42.88 to 147.33, 53.6 to 227.6),
            Triple("Halley", -75.6 to -26.6, 62.8 to 30.1)
        )) {
            val at = AuroraOval.magnetic(place.first, place.second)
            println("MEASURE $name: magnetic latitude %.1f, longitude %.1f".format(90 - at[0], (at[1] + 360) % 360))
            assertEquals("$name's magnetic latitude", wanted.first, 90 - at[0], 0.5)
            assertEquals("$name's magnetic longitude", 0.0, Math.IEEEremainder(at[1] - wanted.second, 360.0), 1.0)
        }
    }

    /** Magnetic noon is where the sun is, and the clock goes on eastward from it. */
    @Test
    fun `the magnetic hours go round with the sun`() {
        val noon = AuroraOval.noon(0.0, 0.0)
        assertEquals(12.0, AuroraOval.hour(noon, noon), 1e-9)
        assertEquals(0.0, AuroraOval.hour(noon + 180, noon) % 24.0, 1e-9)
        assertEquals(18.0, AuroraOval.hour(noon + 90, noon), 1e-9)
        assertEquals(18.0, AuroraOval.hour(noon + 90 - 720, noon), 1e-9)
        // Kiruna's magnetic midnight is at about twenty to eleven at night, by Greenwich.
        val kiruna = AuroraOval.magnetic(67.85, 20.42)[1]
        val closest = (0 until 144).minByOrNull { i ->
            val h = AuroraOval.hour(kiruna, AuroraOval.noon(0.0, 180.0 - i * 2.5))
            minOf(h, 24 - h)
        }!! / 6.0
        println("MEASURE Kiruna's magnetic midnight: %.1f by Greenwich".format(closest))
        assertEquals(21.5, closest, 1.0)
    }

    /** The paper's formula at its own coefficients: spot values worked out apart from this, and the shape it is known for. */
    @Test
    fun `the oval widens with the activity and stands further from the pole at midnight than at noon`() {
        for ((kp, hour, wanted) in listOf(
            Triple(0.0, 0.0, Triple(71.5, 69.9, 65.9)),
            Triple(3.0, 0.0, Triple(71.9, 63.8, 61.1)),
            Triple(3.0, 12.0, Triple(75.7, 73.3, 67.0)),
            Triple(5.0, 21.0, Triple(73.4, 64.4, 59.7)),
            Triple(7.0, 6.0, Triple(71.3, 63.0, 56.1))
        )) {
            assertEquals("poleward, Kp $kp, $hour h", wanted.first, 90 - AuroraOval.edge(north, kp, hour), 0.06)
            assertEquals("equatorward, Kp $kp, $hour h", wanted.second, 90 - AuroraOval.edge(equatorward, kp, hour), 0.06)
            assertEquals("diffuse, Kp $kp, $hour h", wanted.third, 90 - AuroraOval.edge(diffuse, kp, hour), 0.06)
        }
        for (hour in 0 until 24) for (kp in 1..8) {
            assertTrue("no wider at Kp ${kp + 1}, $hour h", AuroraOval.edge(diffuse, kp + 1.0, hour.toDouble()) > AuroraOval.edge(diffuse, kp.toDouble(), hour.toDouble()))
            assertTrue("inside out at Kp $kp, $hour h", AuroraOval.edge(north, kp.toDouble(), hour.toDouble()) < AuroraOval.edge(equatorward, kp.toDouble(), hour.toDouble()))
        }
        assertEquals("past nine there is no more of it", AuroraOval.edge(diffuse, 9.0, 0.0), AuroraOval.edge(diffuse, 12.0, 0.0), 0.0)
    }

    /**
     * As bright, and where, as the satellite's nights had it: the middle of
     * the surplus over the dark for each activity, after midnight, off
     * sixty-two nights of 2026.
     */
    @Test
    fun `it is where the photographs have it, and as bright`() {
        for ((kp, place, bright) in listOf(
            Triple(1.3, 66.5, 20.0), Triple(2.4, 65.5, 33.0), Triple(3.3, 64.0, 50.0),
            Triple(4.3, 63.0, 70.0), Triple(5.3, 62.5, 72.0), Triple(6.4, 61.0, 91.0), Triple(7.5, 60.0, 100.0)
        )) {
            var most = 0.0
            var at = 0.0
            var x = 50.0
            while (x < 80.0) {
                val here = AuroraOval.light(kp, 90 - x, 3.0)
                if (here > most) {
                    most = here
                    at = x
                }
                x += 0.1
            }
            println("MEASURE Kp $kp at three in the morning: %.0f greys at %.1f, photographed $bright at $place".format(most, at))
            assertEquals("where, at Kp $kp", place, at, 2.1)
            assertEquals("how bright, at Kp $kp", bright, most, bright * 0.35)
        }
        assertEquals("nothing over the magnetic pole itself", 0.0, AuroraOval.light(5.0, 3.0, 0.0), 0.0)
        assertEquals("nor over the tropics", 0.0, AuroraOval.light(9.0, 60.0, 0.0), 0.0)
        assertTrue("no dimmer at noon", AuroraOval.share(13.0) < 0.6 && AuroraOval.share(1.0) == 1.0)
        assertEquals("a step in it at midnight", AuroraOval.share(23.999), AuroraOval.share(0.001), 0.001)
    }

    /**
     * NOAA's own forecast for 01:55 on 23 December 2026, on a quiet night:
     * the magnetic latitude its aurora is most at, every two magnetic
     * hours, read off its map of the world.
     */
    @Test
    fun `it is where NOAA's forecast has it`() {
        val wanted = listOf(67.5, 67.5, 67.5, 70.5, 74.5, 74.5, 75.5, 75.5, 74.5, 72.5, 69.5, 67.5)
        val said = ArrayList<String>()
        for ((i, theirs) in wanted.withIndex()) {
            val hour = i * 2.0
            val ours = (550..850).map { it / 10.0 }.maxByOrNull { AuroraOval.light(0.5, 90 - it, hour) }!!
            said += "%.0f h %.1f against %.1f".format(hour, ours, theirs)
            assertEquals("at $hour h", theirs, ours, 2.6)
        }
        println("MEASURE the oval against NOAA's: ${said.joinToString("; ")}")
    }

    /** Over the world: the same as place by place, on both sides of it, and nothing within forty degrees of the equator. */
    @Test
    fun `the whole of it is each place of it`() {
        val sun = -23.4 to 40.0
        val field = AuroraOval.field(4.0, sun.first, sun.second)
        val noon = AuroraOval.noon(sun.first, sun.second)
        var most = 0.0
        for (latitude in listOf(-85.5, -71.5, -66.5, -60.5, 58.5, 63.5, 68.5, 74.5, 88.5)) for (longitude in -179..177 step 20) {
            val at = AuroraOval.magnetic(latitude, longitude.toDouble())
            val alone = AuroraOval.light(4.0, at[0], AuroraOval.hour(at[1], noon))
            val worn = field.at((longitude + 180.0) / 360.0, (90.0 - latitude) / 180.0).toDouble()
            most = maxOf(most, alone)
            assertEquals("at $latitude, $longitude", alone, worn, 1.0)
        }
        assertTrue("there is none of it: $most", most > 40)
        for (latitude in -39..39 step 6) for (longitude in -180..170 step 30) {
            assertEquals("at $latitude", 0f, field.at((longitude + 180.0) / 360.0, (90.0 - latitude) / 180.0), 0f)
        }
        // Round the back of the world and over its poles without a step.
        for (latitude in listOf(65.0, -66.0, 89.9, -89.9)) {
            val v = (90.0 - latitude) / 180.0
            assertEquals("at the date line, $latitude", field.at(0.00001, v), field.at(0.99999, v), 0.05f)
        }
    }
}
