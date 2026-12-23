package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The magnetic index: read as the two who publish it write it, asked for
 * no more often than it changes, and kept for a year — see [KpStore] and
 * [KpSeries].
 *
 * Against real answers of both: NOAA's of 01:11 on 23 December 2026, and
 * Potsdam's for the 6th to the 16th of that month.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KpStoreTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val real = KpStore.fetch
    private val asked = ArrayList<String>()

    private fun text(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes().decodeToString() }

    private val noaa by lazy { text("swpc-kp-2026-12-23.json") }
    private val potsdam by lazy { text("gfz-kp-2026-12.json") }

    private var ofNoaa: String? = null
    private var ofPotsdam: String? = null

    private fun utc(day: String, hour: Double = 0.0): Long = DailyImageStore.msOf(day)!! + (hour * 3_600_000).toLong()
    private val now = utc("2026-12-23", 1.2)

    @Before
    fun anAnswerFromBoth() {
        prefs.edit().clear().putBoolean(Prefs.WEATHER, true)
            .putString(Prefs.HEMISPHERE_LIGHTS, NightLights.Mode.BOTH.key).commit()
        KpStore.forget(context)
        ofNoaa = noaa
        ofPotsdam = potsdam
        KpStore.fetch = WeatherStore.Fetch { url ->
            asked += url
            if (url == KpStore.NOAA) ofNoaa else ofPotsdam
        }
    }

    @After
    fun putTheSocketBack() {
        KpStore.fetch = real
        KpStore.forget(context)
    }

    // ---------------------------------------------------------------- the series

    private fun series(vararg thirds: Int): KpSeries {
        val from = utc("2026-01-10")
        return KpSeries.EMPTY.with(
            thirds.withIndex().filter { it.value >= 0 }.associate { (i, third) -> KpSeries.blockOf(from) + i to third },
            from + thirds.size * KpSeries.STEP_MS
        )
    }

    /** An index is of its three hours: it is that at the middle of them, and goes from one to the next and does not jump. */
    @Test
    fun `between two middles the index is between the two`() {
        val from = utc("2026-01-10")
        val kp = series(6, 15, -1, 3)
        val hour = 3_600_000L
        assertEquals(2.0, kp.at(from + 3 * hour / 2)!!, 1e-9)
        assertEquals("half way", 3.5, kp.at(from + 3 * hour)!!, 1e-9)
        assertEquals(5.0, kp.at(from + 9 * hour / 2)!!, 1e-9)
        assertEquals("a sixth of the way", 2.5, kp.at(from + 2 * hour)!!, 1e-9)
        // With nobody before it or after it, it is what it is.
        assertEquals(2.0, kp.at(from)!!, 1e-9)
        assertEquals(5.0, kp.at(from + 6 * hour - 1)!!, 1e-9)
        assertNull("three hours nobody has given", kp.at(from + 6 * hour))
        assertEquals(1.0, kp.at(from + 9 * hour)!!, 1e-9)
        assertNull("before there is any", kp.at(from - 1))
        assertNull("and after", kp.at(from + 12 * hour))
        assertEquals("it is known till", from + 12 * hour, kp.untilMs)
        var last = kp.at(from)!!
        for (minute in 1 until 360) {
            val here = kp.at(from + minute * 60_000L)!!
            assertTrue("it jumps at minute $minute", Math.abs(here - last) <= 3.0 / 180 + 1e-9)
            last = here
        }
    }

    @Test
    fun `what it has been on the whole, the most of it and what is missing`() {
        val from = utc("2026-01-10")
        val hour = 3_600_000L
        val kp = series(6, 15, -1, 3)
        assertEquals((2.0 + 5.0 + 1.0) / 3, kp.mean(from, from + 12 * hour)!!, 1e-9)
        assertEquals("of the first three hours alone", 2.0, kp.mean(from, from + 3 * hour)!!, 1e-9)
        assertNull(kp.mean(from + 6 * hour, from + 9 * hour))
        assertEquals(5.0, kp.most(from, from + 12 * hour)!!, 1e-9)
        assertEquals(1.0, kp.most(from + 6 * hour, from + 12 * hour)!!, 1e-9)
        assertEquals(from + 6 * hour, kp.missing(from, from + 12 * hour))
        assertEquals(from - 3 * hour, kp.missing(from - 3 * hour, from + 12 * hour))
        assertNull(kp.missing(from, from + 6 * hour))
    }

    /** What is said last is what is believed, for a year back and a few days on and no further. */
    @Test
    fun `a forecast becomes a measurement, and a year is kept`() {
        val from = utc("2026-01-10")
        val block = KpSeries.blockOf(from)
        val before = series(6, 15)
        val after = before.with(mapOf(block + 1 to 24, block + 2 to 9), from)
        assertEquals("what was said before", 5.0, before.at(from + 4 * 3_600_000L + 1_800_000L)!!, 1e-9)
        assertEquals("the later word", 8.0, after.at(from + 4 * 3_600_000L + 1_800_000L)!!, 1e-9)
        assertEquals(3.0, after.most(from + 6 * 3_600_000L, from + 9 * 3_600_000L)!!, 1e-9)
        assertEquals("what nobody said again", 2.0, after.at(from)!!, 1e-9)
        // Nonsense is nobody's index: a ten, and a day nobody can speak of.
        val odd = before.with(mapOf(block + 3 to 30, block + 9_000_000 to 5, block + 8 * 5 + 1 to 5), from)
        assertEquals(from + 6 * 3_600_000L, odd.untilMs)
        // A year and a day on, what is older has gone.
        val later = from + KpSeries.KEEP_MS + 3 * 3_600_000L
        val kept = before.with(mapOf(KpSeries.blockOf(later) to 3), later)
        assertNull(kept.at(from))
        assertEquals("a year ago to the hour", 5.0, kept.at(from + 5 * 3_600_000L)!!, 1e-9)
    }

    @Test
    fun `it is written down and read back`() {
        val kp = series(0, 27, -1, 14, 26)
        val back = KpSeries.of(kp.text())!!
        for (quarter in 0 until 60) {
            val at = utc("2026-01-10") + quarter * 900_000L
            assertEquals(kp.at(at), back.at(at))
        }
        assertEquals(kp.untilMs, back.untilMs)
        for (odd in listOf("", "12", "12:3", "12:3:", "x:3:123", "12:x:123", "12:3:\u0000", "12:3:~~")) assertNull("\"$odd\" was read", KpSeries.of(odd))
    }

    // --------------------------------------------------------------- the answers

    @Test
    fun `both answers are read as they are written`() {
        val said = KpStore.forecast(noaa)
        assertEquals("three hours in NOAA's answer", 81, said.size)
        // 2026-12-18T00:00:00 0.33 and the last of the forecast, 2026-12-26T00:00:00 2.33.
        assertEquals(1, said[KpSeries.blockOf(utc("2026-12-18"))])
        assertEquals(7, said[KpSeries.blockOf(utc("2026-12-26"))])
        assertNull(said[KpSeries.blockOf(utc("2026-12-26", 3.0))])
        val measured = KpStore.measured(potsdam)
        assertEquals("eleven days of Potsdam's", 88, measured.size)
        // The two of the same day, the 16th, three hours by three hours.
        val apart = (0 until 8).map { i ->
            val block = KpSeries.blockOf(utc("2026-12-16")) + i
            Math.abs(said.getValue(block) - measured.getValue(block))
        }
        println("MEASURE the two on 16 December, thirds apart: $apart")
        assertTrue("they do not stamp the same three hours the same way: $apart", apart.all { it <= 1 })
        // Anything else is nothing.
        for (odd in listOf("", "<html>", "[]", "{}", "[1,2]", "[{\"time_tag\":\"soon\",\"kp\":3}]", "[{\"time_tag\":\"2026-12-18T00:00:00\",\"kp\":null}]")) {
            assertTrue("NOAA's \"$odd\"", KpStore.forecast(odd).isEmpty())
            assertTrue("Potsdam's \"$odd\"", KpStore.measured(odd).isEmpty())
        }
        assertTrue("a gap in Potsdam's", KpStore.measured("{\"Kp\":[-1.0],\"datetime\":[\"2026-12-18T00:00:00Z\"]}").isEmpty())
    }

    // ----------------------------------------------------------------- the asking

    /** NOAA once an hour; Potsdam once, for the year, and then only for what is still missing and once a day. */
    @Test
    fun `the week is asked for by the hour and the year once`() {
        assertTrue("nothing on the phone and not worth asking", KpStore.stale(context, now))
        assertTrue(KpStore.refresh(context, now))
        assertEquals(KpStore.NOAA, asked[0])
        assertEquals("https://kp.gfz.de/app/json/?start=2025-12-22T00:00:00Z&end=2026-12-23T01:00:00Z&index=Kp", asked[1])
        assertEquals(2, asked.size)
        val kp = KpStore.series(context)!!
        assertEquals("Potsdam's of the 8th", KpStore.measured(potsdam).getValue(KpSeries.blockOf(utc("2026-12-08"))) / 3.0, kp.at(utc("2026-12-08", 1.5))!!, 1e-9)
        assertEquals("the forecast", 2.67, kp.at(utc("2026-12-25", 22.5))!!, 0.01)
        assertSame("read again with nothing new in it", kp, KpStore.series(context))

        assertFalse("asked again at once", KpStore.stale(context, now + 60_000L))
        assertFalse(KpStore.stale(context, now + KpStore.EVERY_MS - 1))
        assertTrue("an hour on", KpStore.stale(context, now + KpStore.EVERY_MS))
        assertTrue("the clock put back a day", KpStore.stale(context, now - 24 * 3_600_000L))
        asked.clear()
        assertTrue(KpStore.refresh(context, now + KpStore.EVERY_MS))
        assertEquals("Potsdam asked twice in a day", listOf(KpStore.NOAA), asked)
        assertNotSame(kp, KpStore.series(context))

        // A day later the year still has its gap — the answer was of eleven days — and is asked for from where it begins.
        asked.clear()
        assertTrue(KpStore.refresh(context, now + KpStore.YEAR_EVERY_MS))
        assertEquals(2, asked.size)
        assertTrue(asked[1], "start=2025-12-23T00:00:00Z" in asked[1])
        // With the whole of it on the phone nobody is asked for it again.
        val whole = KpSeries.EMPTY.with(
            (KpSeries.blockOf(now - 380 * 86_400_000L)..KpSeries.blockOf(now)).associateWith { 9 }, now + 2 * KpStore.YEAR_EVERY_MS
        )
        File(context.cacheDir, "kp.txt").writeText(whole.text())
        asked.clear()
        assertTrue(KpStore.refresh(context, now + 2 * KpStore.YEAR_EVERY_MS))
        assertEquals("the year asked for with nothing missing of it", listOf(KpStore.NOAA), asked)
        // Put away for nine days, there are two NOAA does not go back to,
        // and what was forecast for them is not what they were.
        val seen = now + 2 * KpStore.YEAR_EVERY_MS
        val back = seen + 9 * 86_400_000L
        ofNoaa = Regex("2026-12-(\\d\\d)").replace(noaa) { CivilDays.nameOf(CivilDays.epochDay(2026, 12, it.groupValues[1].toInt() + 11)) }
        ofPotsdam = null
        assertNotNull("the forecast for the 25th", KpStore.series(context)!!.at(utc("2026-12-25", 22.5)))
        asked.clear()
        assertTrue(KpStore.refresh(context, back))
        assertEquals(2, asked.size)
        assertTrue(asked[1], "start=2026-12-25T00:00:00Z&end=2027-01-03T01:00:00Z" in asked[1])
        assertNull("a forecast kept for what happened", KpStore.series(context)!!.at(utc("2026-12-25", 22.5)))
        assertNotNull(KpStore.series(context)!!.at(utc("2026-12-24", 22.5)))
        assertNotNull(KpStore.series(context)!!.at(back))
    }

    /** Nobody there: what is known is kept, and it is tried again in ten minutes and not in an hour, nor at every minute. */
    @Test
    fun `with nobody answering it is asked again in a while`() {
        assertTrue(KpStore.refresh(context, now))
        val kp = KpStore.series(context)
        for (answer in listOf(null, "<html>down</html>")) {
            ofNoaa = answer
            asked.clear()
            val later = now + 2 * KpStore.EVERY_MS
            assertFalse(KpStore.refresh(context, later))
            assertEquals("Potsdam asked with the network down", listOf(KpStore.NOAA), asked)
            assertSame("what was known", kp, KpStore.series(context))
            assertFalse("at once", KpStore.stale(context, later + 60_000L))
            assertTrue("ten minutes on", KpStore.stale(context, later + KpStore.AGAIN_MS))
        }
        // Potsdam alone not answering costs the year and not the week.
        KpStore.forget(context)
        ofNoaa = noaa
        ofPotsdam = null
        assertTrue(KpStore.refresh(context, now))
        assertNotNull(KpStore.series(context)!!.at(now))
        assertNull(KpStore.series(context)!!.at(utc("2026-12-08")))
    }

    /** Only for the lights that have an aurora in them. */
    @Test
    fun `it is asked for only with the raw night on`() {
        for ((weather, lights) in listOf(false to "both", true to "none", true to "clean")) {
            prefs.edit().putBoolean(Prefs.WEATHER, weather).putString(Prefs.HEMISPHERE_LIGHTS, lights).commit()
            assertFalse("wanted with the weather $weather and the lights $lights", KpStore.wanted(context))
            assertFalse(KpStore.stale(context, now))
            assertFalse(KpStore.refresh(context, now))
        }
        assertTrue("asked $asked", asked.isEmpty())
        prefs.edit().putBoolean(Prefs.WEATHER, true).putString(Prefs.HEMISPHERE_LIGHTS, "raw").commit()
        assertTrue(KpStore.wanted(context))
        assertTrue(KpStore.refresh(context, now))
        // And goes with the lights when they are turned off.
        NightLightStore.forget(context)
        assertNull(KpStore.series(context))
        assertTrue("and is asked for at once when they are turned on", KpStore.stale(context, now))
    }
}
