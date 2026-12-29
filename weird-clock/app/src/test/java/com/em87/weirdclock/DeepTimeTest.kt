package com.em87.weirdclock

import com.em87.weirdclock.DeepTime.Count
import com.em87.weirdclock.DeepTime.Measure
import com.em87.weirdclock.DeepTime.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** Time past the ends of the calendar: what happened when, how the years go by, and what there was to be seen. */
class DeepTimeTest {

    /** How long after the beginning a reading is: the one count they can all be compared in. */
    private fun since(reading: DeepTime.Reading): Double = when (reading.counted) {
        Count.AFTER -> reading.years
        Count.AGO -> DeepTime.AGE - reading.years
        Count.AHEAD -> DeepTime.AGE + reading.years
    }

    private val whole = -DeepTime.PAST..DeepTime.FUTURE

    @Test
    fun `there is one of them at every place but the calendar's, and it knows which`() {
        assertEquals(Station.entries.size, DeepTime.PAST + DeepTime.FUTURE)
        for (place in whole) {
            val at = DeepTime.at(place)
            if (place == 0) assertNull(at) else assertEquals(place, at!!.place)
        }
        assertNull(DeepTime.at(-DeepTime.PAST - 1))
        assertNull(DeepTime.at(DeepTime.FUTURE + 1))
        assertEquals(Station.BEGINNING, DeepTime.at(-DeepTime.PAST))
        assertEquals(Station.TEMPLE, DeepTime.at(-1))
        assertEquals(Station.VEGA, DeepTime.at(1))
        assertEquals(Station.DARK, DeepTime.at(DeepTime.FUTURE))
    }

    @Test
    fun `they are in the order they happened in`() {
        val when_ = Station.entries.dropLast(1).map { station ->
            if (station == Station.BEGINNING) 0.0 else since(DeepTime.Reading(station.years, station.counted, 2))
        }
        for ((before, after) in when_.zipWithNext()) assertTrue("$before, $after", before < after)
    }

    @Test
    fun `time goes one way all the way round, without a leap back`() {
        var last = -1.0
        var s = -DeepTime.PAST + 0.001
        while (s < DeepTime.FUTURE) {
            DeepTime.reading(s)?.let {
                assertTrue("at $s it is $it, after $last", since(it) >= last)
                last = since(it)
            }
            s += 0.001
        }
    }

    @Test
    fun `at one of them it is its own time, and halfway to the next the middle by shares`() {
        for (station in Station.entries.dropLast(1)) {
            val at = DeepTime.reading(station.place.toDouble())!!
            assertEquals(station.years, at.years, 0.0)
            assertEquals(station.counted, at.counted)
            assertEquals(station.figures, at.figures)
        }
        val people = Station.PEOPLE.place
        assertEquals(sqrt(300_000.0 * 66e6), DeepTime.reading(people - 0.5)!!.years, 1.0)
        assertEquals(sqrt(1e14 * 1e37) / 1e25, DeepTime.reading(Station.LAST_STAR.place + 0.5)!!.years / 1e25, 1e-6)
        // And from the calendar's ends, which is where the arrows leave it.
        assertEquals(6_000.0, DeepTime.reading(-1e-9)!!.years, 0.1)
        assertEquals(7_900.0, DeepTime.reading(1e-9)!!.years, 0.1)
    }

    @Test
    fun `the calendar says its own date, and past the last of them there is none`() {
        assertNull(DeepTime.reading(0.0))
        assertNull(DeepTime.reading(DeepTime.FUTURE.toDouble()))
        assertNull(DeepTime.reading(DeepTime.FUTURE + 0.5))
        assertEquals(DeepTime.AGE, DeepTime.reading(DeepTime.FUTURE + 1.0)!!.years, 0.0)
    }

    @Test
    fun `round and round`() {
        assertEquals(-DeepTime.PAST.toDouble(), DeepTime.wrapped(DeepTime.FUTURE + 1.0), 0.0)
        assertEquals(DeepTime.FUTURE.toDouble(), DeepTime.wrapped(-DeepTime.PAST - 1.0), 0.0)
        for (place in whole) for (rounds in -2..2) {
            assertEquals(place + 0.25, DeepTime.wrapped(place + 0.25 + rounds * DeepTime.ROUND), 1e-9)
        }
    }

    @Test
    fun `it begins in white and ends in black`() {
        val first = -DeepTime.PAST.toDouble()
        assertEquals(1.0, DeepTime.fog(first), 0.0)
        assertEquals(1.0, DeepTime.heat(first), 0.0)
        val last = DeepTime.FUTURE.toDouble()
        assertEquals(0.0, DeepTime.fog(last) + DeepTime.begun(last) + DeepTime.stars(last) + DeepTime.sunLight(last) + DeepTime.hole(last), 0.0)
        assertEquals(0.0, DeepTime.galaxy(last) + DeepTime.andromeda(last) + DeepTime.disc(last) + DeepTime.veilShows(last), 0.0)
        for (body in Orrery.Body.entries) {
            assertEquals("$body", 0.0, DeepTime.thereIs(body, last), 0.0)
            assertEquals("$body", 0.0, DeepTime.thereIs(body, first), 0.0)
        }
        // And from the one to the other it is only a step, white coming out of black.
        assertEquals(0.0, DeepTime.begun(last + 0.3), 0.0)
        assertEquals(1.0, DeepTime.begun(last + 0.999), 0.01)
    }

    @Test
    fun `nothing it draws leaps from one frame to the next`() {
        val drawn = listOf<Pair<String, (Double) -> Double>>(
            "calendar" to DeepTime::calendarShare, "fog" to DeepTime::fog, "heat" to DeepTime::heat, "stars" to DeepTime::stars,
            "redness" to DeepTime::redness, "galaxy" to DeepTime::galaxy, "disc" to DeepTime::disc, "moon" to DeepTime::moonOut,
            "rings" to DeepTime::rings, "light" to DeepTime::sunLight, "red" to DeepTime::sunRed, "white" to DeepTime::sunWhite,
            "veil" to DeepTime::veilShows, "spread" to DeepTime::spread, "andromeda" to DeepTime::andromeda, "hole" to DeepTime::hole,
            "molten" to DeepTime::molten, "haze" to DeepTime::haze, "green" to DeepTime::green, "steam" to DeepTime::steam,
            "bare" to DeepTime::bare, "ice" to DeepTime::ice, "size" to { s: Double -> DeepTime.sunSize(s) / DeepTime.GIANT }
        ) + Orrery.Body.entries.map { body -> body.name to { s: Double -> DeepTime.thereIs(body, s) } }
        // A sixtieth of a second at the fastest it is held to.
        val step = 2.1 / 60.0
        for ((name, of) in drawn) {
            var s = -DeepTime.PAST.toDouble()
            while (s + step < DeepTime.FUTURE) {
                assertTrue("$name at $s: ${of(s)} to ${of(s + step)}", abs(of(s + step) - of(s)) <= 0.62)
                assertTrue("$name at $s: ${of(s)}", of(s) in -1e-9..1.6)
                s += step
            }
        }
    }

    @Test
    fun `nobody is there before being made, Jupiter first and the Moon of the Earth`() {
        val sun = Station.SUN.place.toDouble()
        for (body in Orrery.Body.entries) assertEquals("$body", 0.0, DeepTime.thereIs(body, sun), 0.0)
        // Of all eight, the first and the last to be half made.
        fun half(body: Orrery.Body): Double {
            var s = sun
            while (DeepTime.thereIs(body, s) < 0.5) s += 0.001
            return s
        }
        assertEquals(Orrery.Body.JUPITER, Orrery.planets.minByOrNull { half(it) })
        assertTrue(half(Orrery.Body.EARTH) > half(Orrery.Body.NEPTUNE))
        assertTrue(half(Orrery.Body.MOON) > Station.MOON.place)
        assertEquals(0.0, DeepTime.thereIs(Orrery.Body.MOON, Station.MOON.place.toDouble()), 0.0)
        assertEquals(1.0, DeepTime.thereIs(Orrery.Body.EARTH, Station.MOON.place.toDouble()), 0.0)
        // And from then to the giant there are all of them.
        for (body in Orrery.Body.entries) for (place in Station.URANUS.place..Station.SEAS.place) {
            assertEquals("$body at $place", 1.0, DeepTime.thereIs(body, place.toDouble()), 0.0)
        }
    }

    @Test
    fun `the giant Sun takes each as its edge gets to it, and not Mars`() {
        fun edge(s: Double) = DeepTime.sunSize(s) * SUN
        fun ring(body: Orrery.Body, s: Double) = Orrery.ringFraction(body) * DeepDial.ZOOM * DeepTime.spread(s)
        for (body in listOf(Orrery.Body.MERCURY, Orrery.Body.VENUS, Orrery.Body.EARTH)) {
            var s = Station.SEAS.place.toDouble()
            while (DeepTime.thereIs(body, s) > 0.5) s += 0.001
            assertEquals("$body, gone at $s", ring(body, s), edge(s), 0.03)
        }
        for (s in generateSequence(4.0) { it + 0.01 }.takeWhile { it < 9.0 }) {
            assertTrue(edge(s) < ring(Orrery.Body.MARS, s) - 0.05)
            assertEquals(1.0, DeepTime.thereIs(Orrery.Body.MARS, s), 0.0)
        }
        assertTrue(DeepTime.sunSize(Station.DWARF.place.toDouble()) < 0.35)
        assertEquals(1.0, DeepTime.sunSize(0.0), 0.0)
    }

    @Test
    fun `today it is the sky it always was`() {
        for (s in listOf(0.0, -1e-6, 1e-6)) {
            assertEquals(1.0, DeepTime.calendarShare(s), 1e-6)
            assertEquals(1.0, DeepTime.sunLight(s), 0.0)
            assertEquals(1.0, DeepTime.spread(s), 0.0)
            assertEquals(1.0, DeepTime.green(s), 0.0)
            assertEquals(0.0, DeepTime.haze(s) + DeepTime.molten(s) + DeepTime.steam(s) + DeepTime.bare(s) + DeepTime.fog(s), 0.0)
            assertEquals(0.0, DeepTime.turns(s), 1e-5)
        }
        assertEquals(0.0, DeepTime.calendarShare(-1.0), 0.0)
        assertEquals(0.0, DeepTime.calendarShare(1.0), 0.0)
        assertEquals(0.0, DeepTime.calendarShare(DeepTime.FUTURE + 0.99), 0.0)
    }

    @Test
    fun `it was frozen over between the great crater and the first animals`() {
        val years = generateSequence(Station.VREDEFORT.place.toDouble()) { it + 0.001 }.takeWhile { it < Station.ANIMALS.place }
            .filter { DeepTime.ice(it) > 0.6 }.map { DeepTime.reading(it)!!.years / 1e6 }.toList()
        assertTrue(years.isNotEmpty())
        assertTrue("${years.first()} to ${years.last()}", years.first() in 700.0..760.0 && years.last() in 600.0..660.0)
        for (place in whole) assertTrue(DeepTime.ice(place.toDouble()) < 0.45)
    }

    @Test
    fun `on the ring the calendar is at the top, the past on the left and the two ends meet at the bottom`() {
        assertEquals(0.0, DeepTime.angleOf(0.0), 0.0)
        for (place in 1..DeepTime.PAST) assertTrue(DeepTime.angleOf(-place.toDouble()) in -180.0..-0.1)
        for (place in 1..DeepTime.FUTURE) assertTrue(DeepTime.angleOf(place.toDouble()) in 0.1..180.0)
        val seam = DeepTime.FUTURE + 0.5
        assertEquals(180.0, abs(DeepTime.angleOf(seam)), 1e-9)
        assertEquals(180.0, abs(DeepTime.angleOf(seam + 1e-9)), 1e-6)
        for (n in 0 until DeepTime.ROUND * 20) {
            val s = -DeepTime.PAST + n / 20.0
            assertEquals("$s", s, DeepTime.placeAt(DeepTime.angleOf(s)), 1e-9)
            assertEquals("$s", s, DeepTime.placeAt(DeepTime.angleOf(s) + 720.0), 1e-9)
        }
    }

    @Test
    fun `let go of, it goes on to the next, or back to the last if it is hardly past it`() {
        assertEquals(-4.0, DeepTime.stopAt(-4.0, -1), 0.0)
        assertEquals(-4.0, DeepTime.stopAt(-4.0, 1), 0.0)
        assertEquals(-4.0, DeepTime.stopAt(-4.1, -1), 1e-9)
        assertEquals(-5.0, DeepTime.stopAt(-4.3, -1), 1e-9)
        assertEquals(-3.0, DeepTime.stopAt(-3.7, 1), 1e-9)
        assertEquals(-4.0, DeepTime.stopAt(-3.9, 1), 1e-9)
    }

    @Test
    fun `held, it goes by every one of them slowly enough for a name to be read`() {
        var s = 0.0
        var ms = 0.0
        val near = HashMap<Int, Double>()
        while (s > -DeepTime.PAST) {
            s -= DeepTime.pace(s, ms) / 1000.0 * 16.0
            ms += 16.0
            if (DeepTime.nearness(s) > 0.5) near.merge(Math.round(s).toInt(), 16.0, Double::plus)
        }
        assertTrue("the whole past in $ms", ms in 11_000.0..19_000.0)
        for (place in 1 until DeepTime.PAST) assertTrue("$place: ${near[-place]}", near.getValue(-place) > 480.0)
    }

    @Test
    fun `a number of years is said as somebody would say it`() {
        fun said(years: Double, figures: Int = 2) = DeepTime.amount(years, figures).let { it.number to it.of }
        assertEquals(11_600.0 to Measure.YEARS, said(11_600.0, 3))
        assertEquals(300_000.0 to Measure.YEARS, said(300_000.0))
        assertEquals(66.0 to Measure.MILLION, said(66e6))
        assertEquals(1.29 to Measure.MILLION, said(1.29e6, 3))
        assertEquals(539.0 to Measure.MILLION, said(539e6, 3))
        assertEquals(1.0 to Measure.BILLION, said(999.7e6, 3))
        assertEquals(4.51 to Measure.BILLION, said(4.51e9, 3))
        assertEquals(13.8 to Measure.BILLION, said(13.8e9, 3))
        assertEquals(100.0 to Measure.TRILLION, said(1e14))
        assertEquals(37.0 to Measure.POWER, said(1e37))
        assertEquals(100.0 to Measure.POWER, said(1e100))
        assertEquals(1.0 to Measure.MILLION, said(999_999.0))
        val second = 1.0 / (365.25 * 86_400.0)
        assertEquals(3.0 to Measure.MINUTES, said(190 * second))
        assertEquals(20.0 to Measure.SECONDS, said(20.4 * second))
        assertEquals(5.0 to Measure.HOURS, said(5.5 * 3600 * second))
        assertEquals(300.0 to Measure.DAYS, said(300.5 * 86_400 * second))
        assertEquals(-6.0 to Measure.INSTANT, said(2e-6 * second))
    }

    private companion object {
        /** How wide the Sun is drawn, in radii of the dial. */
        const val SUN = 0.055
    }
}
