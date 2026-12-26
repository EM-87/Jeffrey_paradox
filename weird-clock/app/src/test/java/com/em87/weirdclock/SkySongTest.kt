package com.em87.weirdclock

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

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

    /**
     * In a hand it is as loud as the hand goes, whoever it is on, even
     * those nobody wrote a part for; nothing when it stands, but for a
     * chord, which is what it may have been looking for; and duller, for
     * by a finger what is high is shrill. A sky that has been sent
     * somewhere is as loud as it goes, whatever pace that is.
     */
    @Test
    fun `in a hand it is as loud as the hand goes`() {
        for (body in listOf(Orrery.Body.MERCURY, Orrery.Body.EARTH, Orrery.Body.NEPTUNE, Orrery.Body.MOON)) {
            val turn = Orrery.periodDays(body)
            val voice = SkySong.voiceOf(body)
            var last = 0f
            for (degrees in listOf(1, 4, 20, 90, 180, 720)) {
                val song = SkySong()
                var part = song.at(today, 1_000L, voice, turnDays = turn)
                assertEquals("$body is heard before it moves", 0f, part.loud, 0f)
                for (k in 1..60) part = song.at(today + turn * degrees / 360 * k / 60, 1_000L + k * 50L / 3, voice, turnDays = turn)
                assertTrue(part.hand)
                assertTrue("$body at $degrees degrees a second: ${part.loud} after $last", if (degrees > 180) part.loud >= last else part.loud > last)
                assertTrue("${part.loud}", part.loud > 0.05f && part.loud < 0.8f)
                last = part.loud
                val sent = SkySong().let { s ->
                    var p = s.at(today, 1_000L, voice)
                    for (k in 1..60) p = s.at(today + turn * degrees / 360 * k / 60, 1_000L + k * 50L / 3, voice)
                    p
                }
                assertEquals(1f, sent.loud, 0f)
                assertFalse(sent.hand)
                assertTrue("as bright in a hand", part.bright < sent.bright - 0.3f)
                // And the hand stops.
                for (k in 1..60) part = song.at(today + turn * degrees / 360, 2_000L + k * 50L / 3, voice, turnDays = turn)
                assertEquals("$body is heard with the hand still", 0f, part.loud, 0f)
            }
        }
        // Let go of, no more; and on a chord, all of it, as if it had been sent there.
        SkySong().still(today, KeplerVoices.MARS, hand = true).let { assertEquals(0f, it.loud, 0f); assertTrue(it.hand) }
        SkySong().still(best, KeplerVoices.MARS, hand = true).let { assertEquals(1f, it.loud, 0f); assertFalse(it.hand) }
        // With the finger still on it there, it is heard as well.
        val song = SkySong()
        var part = song.at(best, 1_000L, KeplerVoices.MARS, turnDays = 687.0)
        for (k in 1..60) part = song.at(best, 1_000L + k * 50L / 3, KeplerVoices.MARS, turnDays = 687.0)
        assertTrue("a chord under the finger is not heard: ${part.loud}", part.loud > 0.6f && part.hand)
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

    /**
     * A finger is not looked at when the glass is: now and then a frame has
     * none of its going and the next has it twice. How much each sings of
     * its song does not go up and down with that.
     */
    @Test
    fun `by fits and starts they are followed all the same`() {
        for (days in listOf(20.0, 60.0, 150.0, 400.0)) {
            val song = SkySong()
            var day = today
            val much = ArrayList<Double>()
            for (k in 0..240) {
                if (k % 3 != 1) day = today + days * k / 60
                song.at(day, 1000L + k * 50L / 3, KeplerVoices.MERCURY)
                if (k > 30) much += song.followed(KeplerVoices.MERCURY, day)
            }
            val steps = much.zipWithNext { a, b -> abs(b - a) }.max()
            println("MEASURE %.0f days a second by fits and starts: Mercury sings from %.2f to %.2f of its song, %.2f from a frame to the next".format(days, much.min(), much.max(), steps))
            assertTrue("$days days a second: $steps", steps < 0.25)
        }
    }

    /**
     * Nor as a journey sets off or ends, by the road a sky takes, a month
     * away or a thousand years: whoever is too fast to be followed has gone
     * to the middle of its song, in one step and not in a shriek.
     */
    @Test
    fun `nobody howls on the way`() {
        for (days in listOf(30.0, 365.25, 3652.5, 36525.0, 365250.0)) {
            val song = SkySong()
            var last: DoubleArray? = null
            val slides = ArrayList<Double>()
            for (k in 0..84) {
                val p = song.at(today + days * (1 - cos(PI * k / 84)) / 2, 1000L + k * 50L / 3, SkySong.NOBODY)
                last?.let { l -> slides += (0 until 6).maxOf { abs(p.cents[it] - l[it]) } * 60 }
                last = p.cents
            }
            val fast = slides.count { it > 5000 }
            println("MEASURE %.0f days in a second and a half: the most is %.0f cents a second; over five thousand, %d frames of %d".format(days, slides.max(), fast, slides.size))
            assertTrue("$days days: ${slides.map { it.toInt() }}", fast <= 6)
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
        // And told that it has stopped, at once.
        turned(song, today, 110000.0, 1.0)
        assertArrayEquals(notes, song.still(at, SkySong.NOBODY).cents.copyOf(6), 0.0)
    }

    /** A chord gone by in a rush is none, for nobody is singing it: it is neither lit nor felt. */
    @Test
    fun `gone by in a rush there is no chord`() {
        fun through(days: Double): Pair<SkySong, SkySong.Part> {
            val song = SkySong()
            var part = song.still(best, SkySong.NOBODY)
            song.begin()
            // The last frame of them is on the very day.
            for (k in 0..60) part = song.at(best - (60 - k) * days / 60, 1000L + Math.round(k * 1000 / 60.0), SkySong.NOBODY)
            return song to part
        }
        through(3.0).let { (song, part) ->
            assertTrue(song.off < 3 && song.chord != null)
            assertTrue(part.bright > 0.9f)
        }
        through(100.0).let { (song, part) ->
            assertEquals(SkySong.FAR, song.off, 0.0)
            assertNull(song.chord)
            assertTrue("${part.bright}", part.bright <= 0f)
        }
    }

    @Test
    fun `an instant and the day of the orbits go there and back`() {
        for (c in KeplerVoices.CHORDS) assertEquals(c.day, SkySong.dayOf(SkySong.msOf(c.day)), 2e-7)
        // The next one, by the calendar: the night of the 11th to the 12th of September of 2075.
        val d = AstroCalendar.dateAt(SkySong.msOf(KeplerVoices.nextChord(today)!!.day))
        assertEquals(listOf(2075, 9, 12), listOf(d.year, d.month, d.day))
    }

    /**
     * The way to every chord the sky can show, from the one before it and
     * from a day's walk: always on, never a leap, there on time; and the
     * last of it slow enough for the six to be heard coming in.
     */
    @Test
    fun `the road to a chord ends in it, slowly`() {
        val seen = KeplerVoices.CHORDS.filter { SkyAge.yearOf(SkySong.msOf(it.day)) >= SkyAge.NAKED_EYE_FROM }
        assertEquals(19, seen.size)
        for ((k, chord) in seen.withIndex()) {
            val to = SkySong.msOf(chord.day)
            for (from in listOf(SkySong.msOf(seen[(k + seen.size - 1) % seen.size].day), to - 3 * CivilDays.DAY_MS, to + 400 * CivilDays.DAY_MS)) {
                val road = ChordRoad(from, to)
                assertEquals(from.toDouble(), road.at(0L), 1.0)
                assertEquals(to.toDouble(), road.at(ChordRoad.LASTS_MS), 1.0)
                assertEquals(to.toDouble(), road.at(ChordRoad.LASTS_MS + 5_000), 1.0)
                val song = SkySong()
                var near = -1L
                var tuned = -1L
                var was = from.toDouble()
                for (ms in 0..ChordRoad.LASTS_MS step 16) {
                    val at = road.at(ms)
                    if (from < to) assertTrue("back at $ms ms", at >= was - 1)
                    was = at
                    song.at(SkySong.dayOf(at.toLong()), 5_000 + ms, SkySong.NOBODY)
                    // All six in tune with one another, if not yet as a piano is.
                    if (song.company.many < 6) near = -1 else if (near < 0) near = ms
                    // It sets out from another of them, for the most part.
                    if (song.chord === chord) {
                        if (tuned < 0) tuned = ms
                    } else {
                        assertTrue("in the chord and out of it again: ${chord.day}", tuned < 0)
                    }
                }
                val held = (ChordRoad.LASTS_MS - tuned) / 1000.0
                val coming = (ChordRoad.LASTS_MS - near) / 1000.0
                println("MEASURE the chord of %.0f from %.0f days off: together %.1f s before the end, and in it %.1f s".format(chord.day, (to - from) / 86_400_000.0, coming, held))
                assertTrue("into it $held s before the end", tuned >= 0 && held > 0.2)
                assertTrue("together $coming s before the end", near >= 0 && coming in 1.0..8.0)
            }
        }
        // The next, from inside one, is the one after it; and from past the last the first.
        assertEquals(seen[1].day, SkySong.chordAfter(SkySong.msOf(seen[0].day)).day, 0.0)
        assertEquals(seen[0].day, SkySong.chordAfter(SkySong.msOf(seen.last().day)).day, 0.0)
        assertEquals(seen[0].day, SkySong.chordAfter(SkySong.msOf(KeplerVoices.CHORDS[0].day)).day, 0.0)
    }

    /** The light: up in the blink of an eye, down as an ember, and settled when there is nothing more to it. */
    @Test
    fun `a ring is lit and goes out`() {
        val light = RingLight()
        val company = KeplerVoices.Company().to(KeplerVoices.cents(best), SkySong.ALL)
        var ms = 10_000L
        fun go(s: Double, with: KeplerVoices.Company?, chord: Boolean = false) {
            repeat((s * 60).toInt()) {
                ms += 17
                light.step(ms, with, chord)
            }
        }
        go(0.2, null)
        assertTrue(!light.on && !light.settling)
        go(0.2, company)
        assertTrue(light.on && light.settling)
        assertTrue("${light.lit.toList()}", light.lit.take(6).all { it > 0.6f } && light.lit[6] == 0f)
        go(1.5, company, chord = true)
        assertEquals(List(7) { 1f }, light.lit.toList())
        assertTrue("it goes on for ever", light.on && !light.settling)
        go(0.6, null)
        assertTrue(light.lit.all { it > 0.2f && it < 0.6f })
        go(4.0, null)
        assertTrue(light.lit.all { it == 0f } && !light.on && !light.settling)
        go(1.0, company, chord = true)
        light.out()
        assertTrue(light.lit.all { it == 0f } && !light.on)
    }
}
