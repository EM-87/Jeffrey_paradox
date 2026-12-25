package com.em87.weirdclock

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * "Si no podríamos integrar este motor en el orrery para darle sonido
 * mientras rotas los planetas." The notes of that engine, against the
 * orbits of the Jet Propulsion Laboratory and against the page it came
 * from: a chord is six notes within eight hundredths of a semitone, and
 * nobody would hear that they were a tenth of one out.
 */
class KeplerVoicesTest {

    private val names = listOf("Saturn", "Jupiter", "Mars", "Earth", "Venus", "Mercury")

    private fun lines(name: String): List<List<Double>> =
        KeplerVoicesTest::class.java.getResourceAsStream("/$name")!!.bufferedReader().readLines()
            .filter { !it.startsWith("#") && it.isNotBlank() }.map { l -> l.trim().split(' ').map { it.toDouble() } }

    /**
     * Four hundred days taken at random from 3995 BC to 3000, the notes
     * worked out from JPL's positions and speeds: what `comprobar.js` holds
     * the page to.
     */
    @Test
    fun `the notes are those of the orbits of JPL to a quarter of a cent`() {
        val far = DoubleArray(6)
        val rows = lines("kepler-notes-jpl.txt")
        assertEquals(400, rows.size)
        for (row in rows) {
            val notes = KeplerVoices.cents(row[0])
            for (i in 0 until 6) far[i] = maxOf(far[i], abs(notes[i] - row[i + 1]))
        }
        println("MEASURE furthest from JPL, in cents: " + names.indices.joinToString { "${names[it]} %.3f".format(far[it]) })
        for (i in 0 until 6) assertTrue("${names[i]} is ${far[i]} cents out", far[i] < 0.25)
    }

    /** And to the last figure those of the page: the two sing one song. */
    @Test
    fun `the notes are those of the page`() {
        val page = """
            300000.25 -12632.82998 -11446.16189 -8139.92621 -7096.65812 -6158.25983 -5177.65664 -6163.86663
            1234567.875 -12802.89242 -11263.83399 -8380.14811 -7007.18633 -6176.16949 -5138.75525 -6139.38466
            1677887.001 -12672.40035 -11471.13116 -7870.12853 -6987.58703 -6169.01427 -4267.01815 -6022.55775
            2295225.05 -13022.93505 -11146.91751 -8441.57039 -6975.86134 -6215.80533 -5253.42502 -6223.61045
            2451545 -12757.59906 -11155.55558 -7819.70261 -6975.14766 -6177.60137 -5252.13452 -6312.97761
            2461400.5 -12845.44932 -11403.67466 -8395.37311 -6976.84108 -6168.99557 -5250.96963 -5916.57195
            2700000.6 -12714.44150 -11457.34947 -8243.74170 -7020.53844 -6178.55604 -4392.45137 -6193.12993
        """.trimIndent().lines().map { l -> l.split(' ').map { it.toDouble() } }
        for (row in page) for (voice in 0..KeplerVoices.MOON) {
            assertEquals("voice $voice on ${row[0]}", row[voice + 1], KeplerVoices.cents(voice, row[0]), 0.00002)
        }
    }

    /**
     * The chords, by the names and the dates the page gives them — twenty,
     * and no more among the sixty-four times JPL's own orbits have the six
     * within ten cents of one.
     */
    @Test
    fun `the twenty chords are chords, and the rest are not`() {
        val tuning = KeplerVoices.Tuning()
        var furthest = 0.0
        val all = lines("kepler-chords-jpl.txt")
        assertEquals(64, all.size)
        for ((day, off, mode) in all) {
            tuning.to(KeplerVoices.cents(day))
            furthest = maxOf(furthest, abs(tuning.off - off))
            assertEquals("on $day", mode == 1.0, tuning.minor)
            assertEquals("on $day, ${tuning.off}", off <= KeplerVoices.PIANO, tuning.off <= KeplerVoices.PIANO)
        }
        println("MEASURE how far off the chord, against JPL: %.3f cents at most".format(furthest))
        assertTrue("$furthest", furthest < 0.1)
        val listed = all.filter { it[1] <= KeplerVoices.PIANO }
        assertEquals(20, listed.size)
        assertEquals(listed.map { it[0] }, KeplerVoices.CHORDS.map { it.day })
        assertEquals(listed.map { it[1] }, KeplerVoices.CHORDS.map { it.off })
        assertEquals(listed.map { it[2] == 1.0 }, KeplerVoices.CHORDS.map { it.minor })
    }

    /** What they stand on, from do: the page's own names for them. */
    @Test
    fun `the chords are called what the page calls them`() {
        val twelve = "do do♯ re mi♭ mi fa fa♯ sol sol♯ la si♭ si".split(' ')
        val said = KeplerVoices.CHORDS.map { c ->
            val t = KeplerVoices.Tuning().to(KeplerVoices.cents(c.day))
            twelve[t.name] + if (t.minor) " menor" else " mayor"
        }
        assertEquals(
            listOf(
                "do mayor", "do mayor", "do mayor", "mi menor", "mi menor", "mi mayor", "mi menor", "mi menor", "mi mayor",
                "mi mayor", "mi mayor", "mi mayor", "mi menor", "mi menor", "mi mayor", "mi menor", "mi menor", "mi menor",
                "mi menor", "do♯ menor"
            ),
            said
        )
    }

    /** The nearest chord is found by trying every root of each voice; here by trying every root there is. */
    @Test
    fun `no chord is nearer than the one found`() {
        val fifth = 1200 * Math.log(1.5) / Math.log(2.0)
        val chords = listOf(1.25, 1.2).map { doubleArrayOf(0.0, 1200 * Math.log(it) / Math.log(2.0), fifth) }
        fun gap(a: Double, b: Double): Double = ((a - b) % 1200 + 1200).rem(1200.0).let { minOf(it, 1200 - it) }
        val tuning = KeplerVoices.Tuning()
        val notes = DoubleArray(6)
        for (row in lines("kepler-notes-jpl.txt").take(60)) {
            KeplerVoices.cents(row[0], notes)
            var nearest = 1e9
            var root = 0.0
            while (root < 1200) {
                for (tones in chords) {
                    var worst = 0.0
                    for (n in notes) {
                        worst = maxOf(worst, tones.minOf { gap(n, root + it) })
                        if (worst >= nearest) break
                    }
                    nearest = minOf(nearest, worst)
                }
                root += 0.1
            }
            assertEquals("on ${row[0]}", nearest, tuning.to(notes).off, 0.06)
        }
        // A piano's own, major or minor, is what makes the measure.
        for (third in listOf(400.0, 300.0)) {
            assertEquals(KeplerVoices.PIANO, tuning.to(doubleArrayOf(0.0, third, 700.0, 1200.0, 1200 + third, 1900.0)).off, 1e-9)
        }
        assertEquals(7.82, KeplerVoices.PIANO, 0.005)
    }

    /** The next one is asked for from wherever the sky is, and there is one after every one but the last. */
    @Test
    fun `the next chord is the next one`() {
        assertEquals(2479192.5428, KeplerVoices.nextChord(2461400.0)!!.day, 0.0)
        var day = 0.0
        var count = 0
        while (true) {
            val next = KeplerVoices.nextChord(day) ?: break
            assertTrue(next.day > day)
            day = next.day
            count++
        }
        assertEquals(20, count)
        assertNull(KeplerVoices.nextChord(2811990.7882))
        // And the one it is in: for seven hours either way, and no more.
        for (c in KeplerVoices.CHORDS) {
            for (off in listOf(-0.29, 0.0, 0.29)) assertTrue(KeplerVoices.chordOn(c.day + off) === c)
            for (off in listOf(-0.31, 0.31)) assertNull(KeplerVoices.chordOn(c.day + off))
        }
    }

    /**
     * The sky can be wound to 4000 BC and to 9900, and the orbits were read
     * off no further than Kepler's Creation and the year 3000. Past there
     * the notes go on: no jump at either end, and each within its own song.
     */
    @Test
    fun `past the ends of the orbits the notes go on without a jump`() {
        for (end in listOf(KeplerVoices.FROM_DAY, KeplerVoices.TO_DAY)) for (voice in 0 until KeplerVoices.SIX) {
            // As fast, across the join, as either side of it.
            fun step(at: Double) = KeplerVoices.cents(voice, at + 0.01) - KeplerVoices.cents(voice, at - 0.01)
            val across = step(end)
            val beside = (step(end - 0.03) + step(end + 0.03)) / 2
            assertEquals("${names[voice]} at $end", beside, across, 0.02)
            assertEquals("${names[voice]} goes on at another pace past $end", step(end - 0.03), step(end + 0.03), 0.02)
        }
        for (year in -4712..9999 step 7) {
            val day = 2451545.0 + (year - 2000) * 365.25
            for (voice in 0 until KeplerVoices.SIX) {
                val off = abs(KeplerVoices.cents(voice, day) - KeplerVoices.meanCents(voice, day))
                assertTrue("${names[voice]} in $year: $off", off < KeplerVoices.swingCents(voice, day) * 1.25 + 20)
            }
        }
    }

    /**
     * What a planet comes to when it goes round too fast to be followed is
     * the mean of its song, and here is its song added up; and the most it
     * goes from there is within a fifth of what is said.
     */
    @Test
    fun `the note a planet hums is the mean of its song`() {
        for (day in listOf(800000.0, 2451545.0)) for (voice in 0..KeplerVoices.MOON) {
            val turn = KeplerVoices.turnDays(voice)
            // Saturn's and Jupiter's pulls on one another come round in nine
            // hundred years, and are taken over all of that.
            val turns = if (voice < KeplerVoices.MARS) 900 * 365.25 / turn else 250.0
            val count = 200_000
            var sum = 0.0
            var low = 1e9
            var high = -1e9
            for (k in 0 until count) {
                val n = KeplerVoices.cents(voice, day + turn * turns * (k + 0.5) / count - turn * turns / 2)
                sum += n
                low = minOf(low, n)
                high = maxOf(high, n)
            }
            val said = KeplerVoices.meanCents(voice, day)
            println(
                "MEASURE voice %d on %.0f: mean %.2f, said %.2f; from %.0f to %.0f of it, said %.0f; once round in %.2f days"
                    .format(voice, day, sum / count, said, low - said, high - said, KeplerVoices.swingCents(voice, day), turn)
            )
            // Those two are pulled out of their ellipses by a couple of cents more than the mean of it.
            assertEquals("voice $voice", sum / count, said, if (voice < KeplerVoices.MARS) 3.0 else 0.5)
            val swing = maxOf(high - said, said - low)
            assertEquals("voice $voice", swing, KeplerVoices.swingCents(voice, day), swing * 0.2 + 3)
        }
    }

    /** Written in letters, read back into the numbers they were: as the phone's own reader would, where it has one. */
    @Test
    fun `the tables are read as they were written`() {
        for (table in listOf(KeplerTables.SATURN, KeplerTables.JUPITER)) {
            val bytes = java.util.Base64.getDecoder().decode(table)
            val expected = ShortArray(bytes.size / 2)
            java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(expected)
            assertArrayEquals(expected, KeplerVoices.shorts(table))
            // To the end of the year 3000 there is one to either side of every day.
            assertTrue(KeplerTables.FROM + KeplerTables.STEP * (expected.size - 2) >= KeplerVoices.TO_DAY - 2 * KeplerTables.STEP)
        }
    }

    /** Six notes and the nearest chord, sixty times a second, on a phone that is six years old. */
    @Test
    fun `the notes of a frame cost next to nothing`() {
        val notes = DoubleArray(6)
        val tuning = KeplerVoices.Tuning()
        var kept = 0.0
        for (round in 0 until 3) {
            val from = System.nanoTime()
            for (k in 0 until 20_000) kept += tuning.to(KeplerVoices.cents(2400000.0 + k * 1.7, notes)).off
            if (round == 2) println("MEASURE six notes and their chord: %.2f µs".format((System.nanoTime() - from) / 20_000 / 1000.0))
        }
        assertTrue(kept > 0)
    }

    /**
     * Who is in tune with whom, against the long way of finding it: every
     * voice on every tone of a chord, and how many of the rest are within
     * twelve cents of either side of it. And how often: Kepler has three of
     * them meeting often, four scattered over the centuries, and five over
     * tens of thousands of years.
     */
    @Test
    fun `those in tune with one another`() {
        val company = KeplerVoices.Company()
        val all = (1 shl KeplerVoices.SIX) - 1
        for (c in KeplerVoices.CHORDS) {
            company.to(KeplerVoices.cents(c.day), all)
            assertEquals(6, company.many)
            assertTrue("${company.share.toList()}", company.share.all { it > 0.99f })
        }
        val notes = DoubleArray(6)
        val fifth = 1200 * Math.log(1.5) / Math.log(2.0)
        val thirds = listOf(1200 * Math.log(1.25) / Math.log(2.0), 1200 * Math.log(1.2) / Math.log(2.0))
        fun off(cents: Double) = (cents % 1200 + 1200) % 1200
        fun round(cents: Double) = off(cents).let { minOf(it, 1200 - it) }
        val times = IntArray(7)
        val random = java.util.Random(1619)
        val days = 20_000
        for (k in 0 until days) {
            val day = 1_200_000 + random.nextDouble() * 1_600_000
            KeplerVoices.cents(day, notes)
            company.to(notes, all)
            times[company.many]++
            if (k >= 1_500) continue
            var most = 0
            for (third in thirds) for (i in 0 until 6) for (tone in listOf(0.0, third, fifth)) {
                // The chord with that voice at the low edge of what is let pass.
                val root = notes[i] - tone + 12.0
                most = maxOf(most, notes.count { n -> listOf(0.0, third, fifth).any { t -> round(n - root - t) <= 12.0 + 1e-9 } })
            }
            assertEquals("day $day", if (most < 3) 0 else most, company.many)
            assertEquals(company.many >= 3, company.share.any { it > 0f })
        }
        println("MEASURE of $days days: ${times[0]} with fewer than three in tune, ${times[3]} with three, ${times[4]} with four, ${times[5]} with five, ${times[6]} with six")
        assertTrue(times[3] > times[4] && times[4] > times[5] && times[5] > times[6])
        // Whoever is not singing their own note is not asked.
        company.to(KeplerVoices.cents(KeplerVoices.CHORDS[14].day), all and 0b000111)
        assertEquals(3, company.many)
        assertEquals(listOf(0, 1, 2), company.share.indices.filter { company.share[it] > 0 })
        company.to(notes, 0)
        assertEquals(0, company.many)
        assertTrue(company.share.all { it == 0f })
    }
}
