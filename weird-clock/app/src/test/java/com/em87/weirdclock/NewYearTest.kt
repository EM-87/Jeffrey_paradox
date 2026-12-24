package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * The last night of the year — see [NewYear].
 *
 * "Si te apetece meterle nieve el día 31, o cualquier tontería que se te
 * ocurra, tienes vía libre."
 */
class NewYearTest {

    /** To a little before there is anything of the next one, whatever day it is asked for; and by whole seconds. */
    @Test
    fun `it is rehearsed from a little before the ball until there is nothing to hear`() {
        val zone = TimeZone.getTimeZone("Europe/Madrid")
        fun at(year: Int, month: Int, day: Int, ms: Long) =
            GregorianCalendar(zone).run { clear(); set(year, month, day); timeInMillis } + ms
        for ((now, year) in listOf(
            at(2026, 11, 24, 63_612_345L) to 2027, at(2026, 11, 31, 86_000_001L) to 2027,
            at(2027, 0, 1, 5_000L) to 2028, at(2027, 5, 30, 0L) to 2028, at(2027, 6, 2, 999L) to 2028
        )) {
            val ahead = NewYear.ahead(now, zone)
            assertEquals("not by whole seconds", 0L, ahead % 1_000L)
            val midnight = NewYear.midnightNear(now + ahead, zone)
            assertEquals(year, NewYear.yearOf(midnight, zone))
            val since = now + ahead - midnight
            assertTrue("to $since", since in -35_000L..-34_000L)
            assertFalse("over before it begins", NewYear.rehearsed(since))
            assertFalse(NewYear.rings(since))
        }
        assertFalse(NewYear.rehearsed(PuertaDelSol.ENDS_MS))
        assertTrue("for ever", NewYear.rehearsed(PuertaDelSol.ENDS_MS + 2_000L))
        // Hands wound back, or the clock of the phone put right in the middle of it.
        assertTrue(NewYear.rehearsed(-60_000L))
        assertTrue("not cast in time", NewYear.rings(PuertaDelSol.STARTS_MS - 1_000L))
        assertFalse("from much before", NewYear.rings(PuertaDelSol.STARTS_MS - 2_000L))
        assertFalse("nothing but the last of them dying away", NewYear.rings(PuertaDelSol.LAST_STROKE_MS + 100L))
    }

    /** Kept for a clock that asks at every frame, and asked again when it is another year's, or another place's. */
    @Test
    fun `the midnight kept is the nearest one, wherever the clock is`() {
        val madrid = TimeZone.getTimeZone("Europe/Madrid")
        val canaries = TimeZone.getTimeZone("Atlantic/Canary")
        val kept = NewYear.Nearest()
        fun at(year: Int, month: Int, day: Int) = GregorianCalendar(madrid).run { clear(); set(year, month, day); timeInMillis }
        for ((year, month, day) in listOf(Triple(2026, 11, 31), Triple(2027, 0, 1), Triple(2027, 4, 2), Triple(2027, 9, 4), Triple(2026, 11, 31))) {
            val now = at(year, month, day)
            assertEquals("$year $month $day", NewYear.midnightNear(now, madrid), kept.to(now, madrid))
        }
        val eve = at(2026, 11, 31)
        assertEquals("the midnight of where it was", kept.to(eve, madrid) + 3_600_000L, kept.to(eve, canaries))
    }

    private val madrid = TimeZone.getTimeZone("Europe/Madrid")

    private fun ms(zone: TimeZone, y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0, s: Int = 0): Long =
        GregorianCalendar(zone).run { clear(); set(y, mo - 1, d, h, mi, s); timeInMillis }

    private fun clock(h: Int, m: Int, s: Int = 0, thousandths: Int = 0): Long =
        ((h * 60L + m) * 60 + s) * 1000 + thousandths - if (h >= 12) 86_400_000L else 0L

    @Test
    fun `the nearest beginning of a year`() {
        for (zone in listOf(madrid, TimeZone.getTimeZone("Pacific/Kiritimati"), TimeZone.getTimeZone("America/Los_Angeles"))) {
            val newYear = ms(zone, 2027, 1, 1)
            assertEquals(newYear, NewYear.midnightNear(ms(zone, 2026, 12, 31, 23, 59, 59), zone))
            assertEquals(newYear, NewYear.midnightNear(ms(zone, 2027, 1, 1, 0, 0, 1), zone))
            assertEquals(newYear, NewYear.midnightNear(newYear, zone))
            assertEquals(newYear, NewYear.midnightNear(ms(zone, 2026, 7, 1), zone))
            assertEquals(newYear, NewYear.midnightNear(ms(zone, 2027, 6, 30, 23), zone))
            assertEquals(2027, NewYear.yearOf(newYear, zone))
        }
        // And it is asked for again when there is another nearer.
        assertTrue(NewYear.near(ms(madrid, 2027, 3, 1) - ms(madrid, 2027, 1, 1)))
        assertFalse(NewYear.near(ms(madrid, 2027, 12, 31) - ms(madrid, 2027, 1, 1)))
        assertFalse(NewYear.near(ms(madrid, 2026, 1, 31) - ms(madrid, 2027, 1, 1)))
    }

    @Test
    fun `a grape a minute, and one less at each stroke`() {
        fun there(since: Long) = (1..12).filter { NewYear.grape(it, since) == 1f }
        fun gone(since: Long) = (1..12).filter { NewYear.grape(it, since) == 0f }
        assertEquals((1..12).toList(), gone(clock(23, 47, 59)))
        assertEquals(listOf(1), there(clock(23, 48, 1)))
        assertEquals(listOf(1, 2, 3, 4, 5), there(clock(23, 52, 30)))
        assertEquals((1..11).toList(), there(clock(23, 58, 59)))
        assertEquals((1..12).toList(), there(clock(23, 59, 1)))
        // The quarters are not to be eaten to.
        assertEquals((1..12).toList(), there(-1L))
        assertEquals((1..12).toList(), there(0L))
        for (k in 1..12) {
            val stroke = PuertaDelSol.strokeMs(k)
            assertEquals("just before the stroke $k", (k..12).toList(), there(stroke))
            assertEquals("just after the stroke $k", (1..k).toList(), gone(stroke + NewYear.EATEN_MS))
            assertEquals((k + 1..12).toList(), there(stroke + NewYear.EATEN_MS))
        }
        assertEquals((1..12).toList(), gone(clock(0, 1)))
    }

    @Test
    fun `the ball comes down while its bell is rung`() {
        assertEquals("up before its minute", 0f, NewYear.ballSeen(clock(23, 58, 59)), 0f)
        for (t in listOf(clock(23, 59, 1), clock(23, 59, 33))) assertEquals(1f, NewYear.ballSeen(t), 0f)
        assertEquals("on its way before it is let go", 0f, NewYear.ballDown(PuertaDelSol.BALL_FROM_MS), 0f)
        assertEquals(0.5f, NewYear.ballDown((PuertaDelSol.BALL_FROM_MS + PuertaDelSol.BALL_TO_MS) / 2), 1e-4f)
        assertEquals(1f, NewYear.ballDown(PuertaDelSol.BALL_TO_MS), 0f)
        assertEquals("goes before the last stroke", 1f, NewYear.ballSeen(PuertaDelSol.LAST_STROKE_MS), 0f)
        assertEquals(1f, NewYear.ballDown(PuertaDelSol.LAST_STROKE_MS), 0f)
        // Four seconds more than the bells, for whoever is still eating.
        assertEquals("gone with the last stroke", 1f, NewYear.ballSeen(PuertaDelSol.LAST_STROKE_MS + 3_900L), 0f)
        assertEquals("still there a minute into the year", 0f, NewYear.ballSeen(clock(0, 1)), 0f)
    }

    @Test
    fun `what is said`() {
        assertNull(NewYear.words(clock(23, 59, 40)))
        // From just before the first quarter until just before the first stroke.
        for (q in PuertaDelSol.HIGH_MS + PuertaDelSol.LOW_MS) assertEquals(NewYear.Words.QUARTERS, NewYear.words(q))
        assertNull("not yet, said at midnight", NewYear.words(0L))
        for (k in 1..12) assertNull("said over the stroke $k", NewYear.words(PuertaDelSol.strokeMs(k)))
        assertEquals(NewYear.Words.HAPPY, NewYear.words(clock(0, 1)))
        assertEquals(1f, NewYear.wordsSeen(clock(0, 1)), 0f)
        // It comes and goes in half a second.
        val comes = PuertaDelSol.LAST_STROKE_MS + 1_200L
        assertEquals("there at once", 0.5f, NewYear.wordsSeen(comes + 250L), 0.01f)
        assertEquals("gone at once", 0.5f, NewYear.wordsSeen(clock(0, 10) - 250L), 0.01f)
        assertNull(NewYear.words(clock(0, 10)))
        assertEquals(0f, NewYear.wordsSeen(clock(0, 10)), 0f)
        assertEquals(0f, NewYear.wordsSeen(0L), 0f)
    }

    @Test
    fun `it snows all the last day, and then what is thrown comes down`() {
        val midnight = ms(madrid, 2027, 1, 1)
        fun air(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) = NewYear.air(ms(madrid, y, mo, d, h, mi, s) - midnight)
        assertEquals(NewYear.Air.CLEAR, air(2026, 12, 30, 23, 59, 59))
        assertEquals(NewYear.Air.SNOW, air(2026, 12, 31, 0, 0))
        assertEquals(NewYear.Air.SNOW, air(2026, 12, 31, 17, 30))
        assertEquals("the snow stops before the last grape", NewYear.Air.SNOW, NewYear.air(PuertaDelSol.LAST_STROKE_MS))
        assertEquals(NewYear.Air.CONFETTI, air(2027, 1, 1, 0, 0, 40))
        assertEquals(NewYear.Air.CONFETTI, air(2027, 1, 1, 0, 9, 59))
        assertEquals(NewYear.Air.CLEAR, air(2027, 1, 1, 0, 10))
        assertEquals(NewYear.Air.CLEAR, air(2027, 5, 31, 12, 0))
        // As deep as the day is long gone; and nobody having touched anything, a little of it at the beginning of a minute.
        for ((h, much) in listOf(0 to 0.0, 6 to 0.25, 12 to 0.5, 18 to 0.75)) {
            assertEquals("at $h", much, NewYear.lying(ms(madrid, 2026, 12, 31, h, 0) - midnight), 1e-9)
        }
        assertEquals("deeper after it is over", 1.0, NewYear.lying(clock(0, 5)), 0.0)
        fun snows(h: Int, mi: Int, s: Int) = NewYear.snows(ms(madrid, 2026, 12, 31, h, mi, s) - midnight)
        assertTrue(snows(17, 30, 1) && snows(17, 31, 6))
        assertFalse("all the time", snows(17, 30, 8) || snows(23, 46, 59))
        // All of the time from a minute before the first grape, to whoever is waiting for it.
        assertTrue((0..59).all { snows(23, 47, it.coerceAtLeast(1)) && snows(23, 59, it) })
        assertFalse("into the new year", NewYear.snows(clock(0, 1)))
    }

    /**
     * A dial that draws itself once a second, on the second, has to know
     * by then that something is about to move: it looks, and goes on
     * looking at every frame for as long as it is told that there is
     * something to see.
     */
    @Test
    fun `nothing moves on a dial that is not looking`() {
        fun look(t: Long): List<Float> = (1..12).map { NewYear.grape(it, t) } +
            listOf(NewYear.ballSeen(t), if (NewYear.ballSeen(t) > 0f) NewYear.ballDown(t) else 0f, NewYear.wordsSeen(t))
        var awake = 0L
        var looking = false
        var t = clock(23, 40)
        var was = look(t)
        while (t < clock(0, 12)) {
            val next = t + 20
            val now = look(next)
            if (looking || Math.floorMod(t, 1_000L) == 0L) looking = NewYear.moving(t)
            if (now != was) assertTrue("something moves at $next and nobody is looking", looking)
            if (looking) awake += 20
            was = now
            t = next
        }
        // A minute and ten of the last one, and not much of the rest.
        assertTrue("awake for ${awake / 1000} s", awake in 60_000L..85_000L)
        assertFalse(NewYear.moving(-86_400_000L))
        assertFalse(NewYear.moving(clock(0, 11)))
    }
}
