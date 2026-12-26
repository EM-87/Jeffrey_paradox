package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The equation of the clock with one electron in it, held against the
 * constants, against a sum done turn by turn, and against arithmetic it does
 * not know: what the page it comes from was checked with, on this code.
 */
class QuantumRingTest {

    private fun electron(step: Double = 1.0 / 60) = QuantumRing(60_000.0, step).apply { put(0, 0, 0.0) }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /** How far round it is from one place to another, by the short way, in turns. */
    private fun apart(a: Double, b: Double) = abs(((a - b) % 1 + 1.5) % 1 - 0.5)

    /** A ring on which an electron takes a minute, and a muon an hour; and what it takes to carry it on by a mark. */
    @Test
    fun `its size is what the constants say`() {
        val minute = QuantumRing.acrossMm(QuantumRing.ELECTRON_KG, 60_000.0)
        val hour = QuantumRing.acrossMm(QuantumRing.MUON_KG, 3_600_000.0)
        assertEquals(47.02, minute, 0.005)
        assertEquals(25.33, hour, 0.005)
        assertEquals(206.77, QuantumRing.MUON_KG / QuantumRing.ELECTRON_KG, 0.01)
        // A flux of h/e carries it all the way round, and a mark is a sixtieth of that in a period, for the half of it that goes as the current does.
        val field = 6.62607015e-34 / 1.602176634e-19 / 120 / (PI * (minute / 2000).let { it * it })
        println("MEASURE %.2f mm, %.2f mm, %.1f femtoteslas".format(minute, hour, field * 1e15))
        assertEquals(20.0, field * 1e15, 0.5)
    }

    @Test
    fun `the wave is the sum of its turns`() {
        val ring = electron()
        var worst = 0.0
        for (ms in listOf(0.0, 7_000.0, 23_000.0, 1_061_237.0)) {
            ring.wave(ms)
            for (j in 0 until QuantumRing.SIZE step 31) {
                var re = 0.0
                var im = 0.0
                for (n in -QuantumRing.TURNS..QuantumRing.TURNS) {
                    val x = ms / 60_000
                    val p = 2 * PI * (n * j.toDouble() / QuantumRing.SIZE - n * n * x - n * x / 60)
                    re += QuantumRing.STRENGTH[abs(n)] * cos(p)
                    im += QuantumRing.STRENGTH[abs(n)] * sin(p)
                }
                worst = maxOf(worst, hypot(re - ring.re[j], im - ring.im[j]))
            }
        }
        println("MEASURE the wave is off the sum of its turns by $worst at the most")
        assertTrue("$worst", worst < 1e-9)
    }

    /** At the end of each minute of an hour it is in one place, and that is the next mark. */
    @Test
    fun `it is whole on its mark every minute`() {
        val ring = electron()
        for (minute in 0 until 60) {
            val places = ring.places(minute * 60_000.0)
            assertEquals("at minute $minute", 1, places.size)
            assertTrue("minute $minute at ${places[0].at * 60}", apart(places[0].at, minute / 60.0) * 60 < 0.01)
        }
    }

    /** As many places as the second and sixty leave of one another, by arithmetic; and thirty at the primes from seven on, at one and at forty-nine. */
    @Test
    fun `it is in as many places as arithmetic says`() {
        val ring = electron()
        for (s in 0 until 60) {
            val q = 60 / gcd(60, s)
            val places = ring.places(s * 1000.0)
            assertEquals("at second $s", if (q % 2 == 1) q else q / 2, places.size)
            assertEquals("the clock's own count of second $s", places.size, ElectronClock.PLACES[s])
            assertEquals("second $s", s == 1 || s == 49 || s > 5 && ElectronClock.prime(s), places.size == 30)
            // And as far from one another as they can be.
            for (i in places.indices) assertEquals(1.0 / places.size, ((places[(i + 1) % places.size].at - places[i].at) + 1.0).let { if (places.size == 1) 1.0 else it % 1 }, 2e-4)
        }
        assertEquals(17, (0 until 60).count(ElectronClock::prime))
    }

    /** The drawing of its hands is the same again after as many of them as there are places; and comes back upside down where none of those is its own mark. */
    @Test
    fun `the hands repeat as often as there are places`() {
        val still = electron(step = 0.0)
        for (s in 0 until 60) {
            val (every, over) = ElectronClock.repeats(s)
            assertEquals("at second $s", ElectronClock.PLACES[s], every)
            assertEquals("second $s on its own mark", !over, still.places(s * 1000.0).any { apart(it.at, 0.0) < 0.004 })
        }
    }

    /** Looked at when it is whole it is where it was; and otherwise in one place, with the odds the wave gives. */
    @Test
    fun `a look finds it with the odds of the wave`() {
        val lots = java.util.Random(1927)
        repeat(300) {
            val at = electron().look(540_000, lots.nextDouble())
            assertTrue("at minute ${at * 60}", apart(at, 9 / 60.0) * 60 <= 1)
        }
        val ring = electron()
        ring.wave(23_000.0)
        val odds = DoubleArray(16)
        for (i in 0 until QuantumRing.SIZE) odds[i / 64] += (ring.re[i] * ring.re[i] + ring.im[i] * ring.im[i]) / QuantumRing.SIZE
        assertEquals("it is somewhere", 1.0, odds.sum(), 1e-9)
        val found = IntArray(16)
        val many = 6000
        repeat(many) { found[(electron().look(23_000, lots.nextDouble()) * 16).toInt()]++ }
        val chi = found.indices.sumOf { (found[it] - many * odds[it]).let { d -> d * d } / (many * odds[it]) }
        println("MEASURE looked at $many times at second 23: chi squared %.1f with fifteen to spare".format(chi))
        assertTrue("$chi", chi < 45)
    }

    /** From where it was found it starts again: whole a minute after the look, and not at the second nought. */
    @Test
    fun `after a look it goes on from there`() {
        val ring = electron()
        val before = ring.places(20_000.0).map { it.at }
        val at = ring.look(23_400, 0.3)
        assertEquals("what it did before is what it did", before, ring.places(20_000.0).map { it.at })
        assertEquals(1, ring.places(23_400.0).size)
        assertTrue(ring.places(60_000.0).size > 1)
        val again = ring.places(83_400.0).single()
        assertTrue("found at $at, and at ${again.at}", apart(again.at, at + 1 / 60.0) * 60 < 0.05)
        assertEquals(23_400L, ring.putAt(60_000))
        assertEquals(0L, ring.putAt(23_000))
        assertNotNull(again)
    }
}
