package com.em87.weirdclock

import com.em87.weirdclock.Nightstand.Verdict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * The clock on the bedside table, decided.
 *
 * "La idea es poner el modo exposición, pero que solo ocurra
 * (opcionalmente) en los horarios del modo nocturno, y haciendo uso de la
 * detección de domicilio. De esta manera salta solo cuando te vas a la
 * cama, y como dices no en el coche ni cuando le pides al del bar que te
 * lo cargue un rato."
 *
 * What is decided here is pure: what is true now goes in, what to do and
 * when to look again come out. The phone's side of it — the charger, the
 * lock, the alarms that wake it — is [NightstandWatchTest]'s.
 */
class NightstandTest {

    private val zone = TimeZone.getDefault()

    @After
    fun zoneBack() = TimeZone.setDefault(zone)

    /** Everything agreeing, so that each test changes the one thing it is about. */
    private fun facts(
        on: Boolean = true,
        mayOpen: Boolean = true,
        nightOnly: Boolean = true,
        hour: Int = 23,
        plugged: Boolean? = true,
        armed: Boolean = true,
        inHand: Boolean = false,
        busy: Boolean = false,
        homeOnly: Boolean = true,
        atHome: () -> Boolean? = { true }
    ) = Nightstand.Facts(
        on = on, mayOpen = mayOpen, nightOnly = nightOnly, hour = hour, from = 22, to = 7,
        plugged = plugged, armed = armed, inHand = inHand, busy = busy,
        homeOnly = homeOnly, atHome = atHome
    )

    @Test
    fun `everything agreeing, up it comes, and each thing on its own holds it back`() {
        assertEquals(Verdict.SHOW, Nightstand.decide(facts()))
        val each = listOf(
            "switched off" to (facts(on = false) to Verdict.OFF),
            "Android would not let it come up by itself" to (facts(mayOpen = false) to Verdict.BARRED),
            "three in the afternoon" to (facts(hour = 15) to Verdict.DAY),
            "off its charger" to (facts(plugged = false) to Verdict.LOOSE),
            "a charger nobody can say anything about" to (facts(plugged = null) to Verdict.LOOSE),
            "this time on the charger already had its clock" to (facts(armed = false) to Verdict.SPENT),
            "the phone in somebody's hands" to (facts(inHand = true) to Verdict.BUSY),
            "a call, or an alarm ringing" to (facts(busy = true) to Verdict.BUSY),
            "somewhere else" to (facts(atHome = { false }) to Verdict.AWAY),
            "nowhere anybody knows" to (facts(atHome = { null }) to Verdict.AWAY)
        )
        for ((what, case) in each) assertEquals(what, case.second, Nightstand.decide(case.first))
    }

    @Test
    fun `the night's hours only when they are asked for`() {
        for (hour in 0..23) {
            val night = NightWindow.isNight(hour, 22, 7)
            assertEquals(
                "at $hour o'clock, asked for the night",
                if (night) Verdict.SHOW else Verdict.DAY,
                Nightstand.decide(facts(hour = hour))
            )
            assertEquals("at $hour o'clock, not asked", Verdict.SHOW, Nightstand.decide(facts(hour = hour, nightOnly = false)))
        }
        // A window whose two pins are on the same hour is no night at all —
        // see [NightWindow.isNight] — so asked for the night it never comes.
        val none = Nightstand.Facts(
            on = true, mayOpen = true, nightOnly = true, hour = 3, from = 5, to = 5,
            plugged = true, armed = true, inHand = false, busy = false, homeOnly = false, atHome = { true }
        )
        assertEquals(Verdict.DAY, Nightstand.decide(none))
    }

    /**
     * Where the phone is costs a file read and a reckoning on the
     * ellipsoid, and is the one thing that can be not known: it is asked
     * last, once, and only when the answer would change anything.
     */
    @Test
    fun `home is asked last, once, and only when it matters`() {
        var asked = 0
        val counting = { asked++; true }
        val holdingBack = listOf(
            facts(on = false, atHome = counting),
            facts(mayOpen = false, atHome = counting),
            facts(hour = 15, atHome = counting),
            facts(plugged = false, atHome = counting),
            facts(armed = false, atHome = counting),
            facts(inHand = true, atHome = counting),
            facts(busy = true, atHome = counting),
            facts(homeOnly = false, atHome = counting)
        )
        for (f in holdingBack) Nightstand.decide(f)
        assertEquals("asked where it is when something else had already decided", 0, asked)
        assertEquals(Verdict.SHOW, Nightstand.decide(facts(homeOnly = false, atHome = { null })))
        Nightstand.decide(facts(atHome = counting))
        assertEquals("asked where it is", 1, asked)
    }

    /**
     * Once each time it is put on the charger, and only for a time on the
     * charger that began while something was watching: a phone already
     * charging when the night began, or when the switch was turned on, was
     * not put down to sleep by.
     */
    @Test
    fun `a night, look by look`() {
        class Look(val at: String, val hour: Int, val plugged: Boolean, val inHand: Boolean, val expect: Verdict)
        val night = listOf(
            Look("21:00, off its charger", 21, false, true, Verdict.DAY),
            Look("22:00, on the charger since before the night", 22, true, false, Verdict.SPENT),
            Look("22:30, still on it", 22, true, false, Verdict.SPENT),
            Look("23:00, taken off it", 23, false, true, Verdict.LOOSE),
            Look("23:10, put on it and still read", 23, true, true, Verdict.BUSY),
            Look("23:11, still reading", 23, true, true, Verdict.BUSY),
            Look("23:12, locked", 23, true, false, Verdict.SHOW),
            Look("23:14, the clock up", 23, true, false, Verdict.SPENT),
            Look("01:00, put away by hand and left on the charger", 1, true, false, Verdict.SPENT),
            Look("03:00, taken off it", 3, false, true, Verdict.LOOSE),
            Look("03:01, put back on it, the screen asleep", 3, true, false, Verdict.SHOW),
            Look("07:00, morning", 7, true, false, Verdict.DAY),
            Look("07:30, taken off it", 7, false, true, Verdict.DAY),
            Look("22:00, the next night, off its charger", 22, false, false, Verdict.LOOSE),
            Look("23:30, put on it, the screen asleep", 23, true, false, Verdict.SHOW)
        )
        var armed = false
        val seen = night.map { look ->
            val f = facts(hour = look.hour, plugged = look.plugged, armed = armed, inHand = look.inHand)
            val verdict = Nightstand.decide(f)
            assertEquals(look.at, look.expect, verdict)
            armed = Nightstand.armedAfter(verdict, armed)
            verdict
        }
        assertEquals("times it came up", 3, seen.count { it == Verdict.SHOW })
    }

    @Test
    fun `what each verdict leaves armed`() {
        for (armed in listOf(false, true)) {
            assertTrue(Nightstand.armedAfter(Verdict.LOOSE, armed))
            for (v in listOf(Verdict.OFF, Verdict.BARRED, Verdict.DAY, Verdict.SHOW)) {
                assertFalse("$v, armed $armed", Nightstand.armedAfter(v, armed))
            }
            for (v in listOf(Verdict.SPENT, Verdict.BUSY, Verdict.AWAY)) {
                assertEquals("$v, armed $armed", armed, Nightstand.armedAfter(v, armed))
            }
        }
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun `when it looks again`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        val now = at(2026, 12, 17, 23, 12)
        val minute = 60_000L
        for (v in listOf(Verdict.OFF, Verdict.BARRED)) {
            val p = Nightstand.plan(v, now, 22)
            assertNull("$v glances", p.glanceAt)
            assertNull("$v wakes the phone", p.wakeAt)
        }
        // The day: one call at the start of the night, which has to come
        // on time even in the phone's deepest sleep — it is what tells a
        // time on the charger that began before the night from one that
        // began in it.
        val afternoon = at(2026, 12, 17, 15, 0)
        val day = Nightstand.plan(Verdict.DAY, afternoon, 22)
        assertNull(day.glanceAt)
        assertEquals(at(2026, 12, 17, 22, 0), day.wakeAt)
        assertTrue("the start of the night waits for the phone's sleep", day.throughDoze)
        // Waiting to be put on the charger, or for it to be taken off: a
        // glance that never wakes the phone, which the charger's own wake
        // delivers, and a round that does, which its deep sleep holds back.
        for (v in listOf(Verdict.LOOSE, Verdict.SPENT, Verdict.SHOW)) {
            val p = Nightstand.plan(v, now, 22)
            assertEquals("$v glances", now + Nightstand.GLANCE_MS, p.glanceAt)
            assertEquals("$v wakes the phone", now + Nightstand.ROUND_MS, p.wakeAt)
            assertFalse("$v wakes the phone in its deep sleep", p.throughDoze)
        }
        // On the charger and due: the phone is awake and plugged in, and
        // nothing it is waiting for wakes it, so it looks for itself.
        val busy = Nightstand.plan(Verdict.BUSY, now, 22)
        assertNull(busy.glanceAt)
        assertEquals(now + Nightstand.SOON_MS, busy.wakeAt)
        assertTrue(busy.throughDoze)
        val away = Nightstand.plan(Verdict.AWAY, now, 22)
        assertNull(away.glanceAt)
        assertEquals(now + Nightstand.AWAY_MS, away.wakeAt)
        assertTrue(away.throughDoze)
        assertEquals("a minute", minute, Nightstand.SOON_MS)
        assertTrue("the glance is the quicker", Nightstand.GLANCE_MS < Nightstand.ROUND_MS)
    }

    /** A watch that stops looking while it is on is the feature gone, silently: there is always a next look. */
    @Test
    fun `while it is on, something always looks again`() {
        val now = System.currentTimeMillis()
        for (v in Verdict.entries) {
            val p = Nightstand.plan(v, now, 22)
            if (v == Verdict.OFF || v == Verdict.BARRED) continue
            assertNotNull("$v leaves nothing to look again", p.wakeAt)
            assertTrue("$v looks again in the past", p.wakeAt!! > now)
        }
    }

    @Test
    fun `the next start of the night`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        assertEquals("the afternoon", at(2026, 12, 17, 22), NightWindow.nextStart(at(2026, 12, 17, 15), 22))
        assertEquals("on the hour is already gone", at(2026, 12, 18, 22), NightWindow.nextStart(at(2026, 12, 17, 22), 22))
        assertEquals("in the night", at(2026, 12, 18, 22), NightWindow.nextStart(at(2026, 12, 17, 23, 30), 22))
        assertEquals("midnight", at(2026, 12, 18, 0), NightWindow.nextStart(at(2026, 12, 17, 23, 59), 0))
        assertEquals("an hour out of range", at(2026, 12, 17, 22), NightWindow.nextStart(at(2026, 12, 17, 15), 46))
        // The day the clocks go forward is twenty-three hours long: from
        // eleven on the Saturday to ten on the Sunday is twenty-two, and
        // ten at night is still ten at night.
        val before = at(2026, 3, 28, 23)
        val next = NightWindow.nextStart(before, 22)
        val c = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(29, c.get(Calendar.DAY_OF_MONTH))
        assertEquals(22, c.get(Calendar.HOUR_OF_DAY))
        assertEquals(22 * 3_600_000L, next - before)
    }
}
