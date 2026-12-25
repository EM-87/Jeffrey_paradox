package com.em87.weirdclock

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * "Darle sonido mientras rotas los planetas." Who sings what at each pace
 * the sky can go at, from a finger that hardly moves to three hundred years
 * a second: their own notes while they can be followed, a hum when they
 * cannot, and in between nothing that howls.
 */
class SkySongTest {

    private val today = 2461400.5
    private val best = 1677887.001

    private fun open(vararg voices: Int) = voices.toList()

    private fun heard(p: SkySong.Part) = p.open.indices.filter { p.open[it] > 0f }

    /** A sky that goes [days] a second for [seconds], drawn sixty times in each: what was asked for at each frame. */
    private fun turned(song: SkySong, from: Double, days: Double, seconds: Double, held: Int = SkySong.NOBODY): List<SkySong.Part> {
        val parts = ArrayList<SkySong.Part>()
        var ms = 1000L
        val start = ms
        var frame = 0
        while (ms - start < seconds * 1000) {
            parts += song.at(from + days * (ms - start) / 1000.0, ms, held)
            frame++
            ms = start + Math.round(frame * 1000 / 60.0)
        }
        return parts
    }

    @Test
    fun `still, each sings its own note, and whoever is held is in front`() {
        val notes = KeplerVoices.cents(today)
        val song = SkySong()
        val all = song.still(today, SkySong.NOBODY)
        assertArrayEquals(notes, all.cents.copyOf(6), 0.0)
        assertEquals(open(0, 1, 2, 3, 4, 5), heard(all))
        assertTrue(all.open.take(6).all { it == 1f })
        for (voice in 0 until KeplerVoices.SIX) {
            val p = song.still(today, voice)
            assertArrayEquals(notes, p.cents.copyOf(6), 0.0)
            for (i in 0 until KeplerVoices.SIX) assertTrue(if (i == voice) p.open[i] > 1.5f else p.open[i] == 0.5f)
            assertEquals(0f, p.open[KeplerVoices.MOON])
        }
        // The Moon, and the Earth under her: nobody else.
        val moon = song.still(today, KeplerVoices.MOON)
        assertEquals(open(KeplerVoices.EARTH, KeplerVoices.MOON), heard(moon))
        assertTrue(moon.open[KeplerVoices.MOON] > 3 * moon.open[KeplerVoices.EARTH])
        assertEquals(KeplerVoices.cents(KeplerVoices.MOON, today), moon.cents[KeplerVoices.MOON], 0.0)
        assertEquals(SkySong.FAR, song.off, 0.0)
        // And whose part is whose: nobody ever wrote one for the last two.
        assertEquals(listOf(5, 4, 3, 2, 1, 0, -1, -1, 6), Orrery.Body.entries.map { SkySong.voiceOf(it) })
        assertEquals(SkySong.NOBODY, SkySong.voiceOf(null))
    }

    @Test
    fun `whoever is not in the sky is not in the choir`() {
        val song = SkySong()
        val earth = 1 shl KeplerVoices.EARTH
        assertEquals(open(KeplerVoices.EARTH), heard(song.still(today, SkySong.NOBODY, there = earth)))
        // Five of a chord are no chord.
        song.still(best, SkySong.NOBODY)
        assertTrue("${song.off}", song.off < 3)
        song.still(best, SkySong.NOBODY, there = SkySong.ALL and (1 shl KeplerVoices.MARS).inv())
        assertEquals(SkySong.FAR, song.off, 0.0)
        // And taking hold of one that is not there puts nobody in front.
        val p = song.still(today, KeplerVoices.MARS, there = SkySong.ALL and (1 shl KeplerVoices.MARS).inv())
        assertEquals(open(0, 1, 3, 4, 5), heard(p))
        assertTrue(p.open.all { it == 0f || it == 1f })
    }

    /** The lamp: down at forty-five days from a chord, lit in it. */
    @Test
    fun `the lamp comes up with the chord`() {
        val song = SkySong()
        for (c in KeplerVoices.CHORDS) {
            assertEquals(1f, song.still(c.day, SkySong.NOBODY).bright, 0f)
            assertTrue(song.off <= KeplerVoices.PIANO)
            // Two weeks off, whatever Mercury is about, it is not.
            for (day in listOf(c.day - 14, c.day + 14)) assertTrue(song.still(day, SkySong.NOBODY).bright < 0.5f)
        }
        assertEquals(0f, song.still(2451545.0, SkySong.NOBODY).bright, 0f)
    }

    /**
     * From a day a second to three hundred years a second, nobody is asked
     * to slide faster than an opera singer trembles, a semitone's worth to
     * either side six times a second, or not much faster; and at the end of
     * it they all hum, each on the middle of its song.
     */
    @Test
    fun `nobody howls at any pace`() {
        for (days in listOf(1.0, 10.0, 40.0, 100.0, 250.0, 700.0, 2000.0, 5000.0, 20000.0, 110000.0)) {
            val song = SkySong()
            val parts = turned(song, 2400000.0, days, 4.0).drop(30)
            val fastest = DoubleArray(6)
            val furthest = DoubleArray(6)
            for (k in 1 until parts.size) for (i in 0 until 6) {
                fastest[i] = maxOf(fastest[i], abs(parts[k].cents[i] - parts[k - 1].cents[i]) * 60)
                furthest[i] = maxOf(furthest[i], abs(parts[k].cents[i] - KeplerVoices.meanCents(i, 2400000.0)))
            }
            println(
                "MEASURE %.0f days a second: slides of %s cents a second; as far from the middle as %s; open %s; lamp %.2f".format(
                    days, fastest.joinToString(" ") { "%.0f".format(it) }, furthest.joinToString(" ") { "%.0f".format(it) },
                    parts.last().open.take(6).joinToString(" ") { "%.2f".format(it) }, parts.last().bright
                )
            )
            assertTrue("${fastest.max()} at $days", fastest.max() < 3700)
            if (days >= 110000) {
                assertTrue("${furthest.toList()}", furthest.max() < 5)
                assertTrue(parts.last().open.take(6).all { it < 0.6f && it > 0.5f })
                assertTrue(parts.last().bright < -0.7f)
            }
        }
    }

    /** Carried round by a finger, a turn in three seconds, a planet's own song is sung whole. */
    @Test
    fun `whoever is carried sings all of its song`() {
        for (voice in 0 until KeplerVoices.SIX) {
            val song = SkySong()
            val turn = KeplerVoices.turnDays(voice)
            val parts = turned(song, today, turn / 3, 3.2, held = voice).drop(6)
            var worst = 0.0
            val frames = 60 * 3
            for ((k, p) in parts.withIndex()) {
                if (k >= frames) break
                val day = today + turn / 3 * (k + 6) / 60.0
                worst = maxOf(worst, abs(p.cents[voice] - KeplerVoices.cents(voice, day)))
            }
            println("MEASURE voice $voice carried round in three seconds: %.0f cents short of its song, of %.0f".format(worst, KeplerVoices.swingCents(voice, today)))
            assertTrue("voice $voice: $worst", worst < KeplerVoices.swingCents(voice, today) * 0.12 + 1)
        }
    }

    /** And a finger that stops has the notes of where it stopped before it could tell. */
    @Test
    fun `stopped, they come to life where they are`() {
        val song = SkySong()
        val parts = turned(song, today, 110000.0, 1.0)
        assertTrue(parts.last().open.take(6).all { it < 0.6f })
        val at = today + 110000.0
        val notes = KeplerVoices.cents(at)
        var ms = 2016L
        var frames = 0
        do {
            val p = song.at(at, ms, SkySong.NOBODY)
            ms += 17
            frames++
        } while (frames < 200 && (0 until 6).any { abs(p.cents[it] - notes[it]) > 5 })
        println("MEASURE on their own notes $frames frames after stopping")
        assertTrue("$frames", frames < 50)
    }

    @Test
    fun `an instant and the day of the orbits go there and back`() {
        for (c in KeplerVoices.CHORDS) assertEquals(c.day, SkySong.dayOf(SkySong.msOf(c.day)), 2e-7)
        // The next one, by the calendar: the night of the 11th to the 12th of September of 2075.
        val d = AstroCalendar.dateAt(SkySong.msOf(KeplerVoices.nextChord(today)!!.day))
        assertEquals(listOf(2075, 9, 12), listOf(d.year, d.month, d.day))
    }
}
