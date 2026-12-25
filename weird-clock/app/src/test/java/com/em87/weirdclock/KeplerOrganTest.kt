package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the planets' organ sounds like, measured, since nobody here can
 * listen to it: its notes against the orbits', its overtones and its echo
 * against those of the page it is taken from, and nothing in it that was
 * not asked for — no click where it starts, stops or is sent elsewhere, no
 * buzz off the sixty steps a second the sky is drawn in.
 */
class KeplerOrganTest {

    private val rate = 44100

    /** The purest chord there is, of the 21st of October of 120 BC: E, major. */
    private val best = 1677887.001

    private fun db(x: Double) = 20 * log10(maxOf(x, 1e-12))

    private fun notes(day: Double) = DoubleArray(KeplerOrgan.PIPES) { KeplerVoices.cents(it, day) }

    private fun six() = FloatArray(KeplerOrgan.PIPES) { if (it < KeplerVoices.SIX) 1f else 0f }

    private fun only(pipe: Int) = FloatArray(KeplerOrgan.PIPES) { if (it == pipe) 1f else 0f }

    /** What an organ gives for so many seconds, asked again by [ask] every [every] samples: left and right. */
    private fun heard(
        seconds: Double,
        organ: KeplerOrgan,
        rate: Int = this.rate,
        every: Int = 256,
        ask: (Double) -> Unit = {}
    ): Array<DoubleArray> {
        val blocks = (seconds * rate / every).toInt()
        val piece = ShortArray(2 * every)
        val out = Array(2) { DoubleArray(blocks * every) }
        for (b in 0 until blocks) {
            ask(b * every / rate.toDouble())
            organ.fill(piece, every, 1f)
            for (k in 0 until every) {
                out[0][b * every + k] = piece[2 * k] / 32768.0
                out[1][b * every + k] = piece[2 * k + 1] / 32768.0
            }
        }
        return out
    }

    private fun rms(s: DoubleArray, from: Double, to: Double, rate: Int = this.rate): Double {
        var sum = 0.0
        val a = (from * rate).toInt()
        val b = (to * rate).toInt()
        for (i in a until b) sum += s[i] * s[i]
        return sqrt(sum / (b - a))
    }

    private fun both(s: Array<DoubleArray>, from: Double, to: Double, rate: Int = this.rate): Double =
        hypot(rms(s[0], from, to, rate), rms(s[1], from, to, rate)) / sqrt(2.0)

    /** How high the line at [hz] stands in a stretch of sound: heard through a window that lets nothing else in from [2 / its length] away. */
    private fun line(s: DoubleArray, hz: Double, from: Double, to: Double, rate: Int = this.rate): Double {
        val a = (from * rate).toInt()
        val n = ((to - from) * rate).toInt()
        var re = 0.0
        var im = 0.0
        var all = 0.0
        val turn = 2 * PI * hz / rate
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(2 * PI * i / n)
            re += s[a + i] * w * cos(turn * i)
            im += s[a + i] * w * sin(turn * i)
            all += w
        }
        return 2 * hypot(re, im) / all
    }

    /** Written out for somebody who can listen, where one is asked for. */
    private fun keep(name: String, s: Array<DoubleArray>, rate: Int = this.rate) {
        val to = System.getenv("ORGAN_TO") ?: return
        val pcm = java.nio.ByteBuffer.allocate(4 * s[0].size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in s[0].indices) {
            pcm.putShort((s[0][i] * 32767).toInt().toShort())
            pcm.putShort((s[1][i] * 32767).toInt().toShort())
        }
        File(to, "$name-$rate.raw").writeBytes(pcm.array())
    }

    /**
     * Each pipe alone and out of the church: the note is the planet's to a
     * tenth of a cent, in the octave a choir would sing it in, and the
     * overtones are the ones it was given, through the lamp.
     */
    @Test
    fun `each pipe is on its note and has its overtones`() {
        val notes = notes(best)
        val fall = doubleArrayOf(.72, .8, 1.0, 1.25, 1.5, 1.7, 1.5)
        val many = intArrayOf(18, 16, 12, 9, 7, 5, 7)
        for (pipe in 0 until KeplerOrgan.PIPES) {
            val organ = KeplerOrgan(rate, echo = 0f)
            organ.sing(notes, only(pipe), 1f)
            organ.swell(0.5f, 0.01)
            val s = heard(3.0, organ)[0]
            val hz = KeplerOrgan.hertz(pipe, notes[pipe])
            // Off by how much: by how far on the line turns from one second to the next.
            val sharp = (-60..60).maxByOrNull { line(s, hz * 2.0.pow(it / 30.0 / 1200), 0.5, 2.5) }!! / 30.0
            assertTrue("pipe $pipe is $sharp cents out", abs(sharp) < 0.1)
            val first = line(s, hz, 0.5, 2.5)
            // The filter as it is drawn in the books, at 7500 Hz.
            fun lamp(f: Double): Double {
                val x = f / 7500
                return 1 / sqrt((1 - x * x) * (1 - x * x) + x * x / (1.047 * 1.047))
            }
            var worst = 0.0
            for (k in 2..many[pipe]) {
                val said = k.toDouble().pow(-fall[pipe]) * lamp(k * hz) / lamp(hz)
                worst = maxOf(worst, abs(db(line(s, k * hz, 0.5, 2.5) / first / said)))
            }
            val beyond = db(line(s, (many[pipe] + 1) * hz, 0.5, 2.5) / first)
            println("MEASURE pipe %d on %.1f Hz: overtones within %.2f dB of theirs, and past the last %.0f dB".format(pipe, hz, worst, beyond))
            assertTrue("pipe $pipe: $worst dB", worst < 0.5)
            assertTrue("pipe $pipe: $beyond dB past the last", beyond < -60)
        }
        // The six between the lowest and the highest a choir reaches.
        for (day in listOf(800000.0, 2451545.0)) for (pipe in 0 until KeplerVoices.SIX) {
            val turn = KeplerVoices.turnDays(pipe)
            for (k in 0 until 50) {
                val hz = KeplerOrgan.hertz(pipe, KeplerVoices.cents(pipe, day + turn * k / 50))
                assertTrue("pipe $pipe at $hz Hz", hz > 90 && hz < 1400)
            }
        }
    }

    /**
     * The six together: as loud as the page's, which came to −12.9 dB with
     * its peaks at −2; and stopped dead, the church goes on as the page's
     * did — some six decibels under what there was, and sixty down in three
     * seconds. Over a few days, for the church answers some notes better than
     * others, as churches do.
     */
    @Test
    fun `the six and the church are as loud as the page's`() {
        for (rate in listOf(44100, 48000)) {
            var sums = DoubleArray(4)
            var top = 0.0
            val days = listOf(best, 2461400.5, 2451545.0, 1234567.875, 2295225.05, 2700000.6)
            for (day in days) {
                val organ = KeplerOrgan(rate)
                organ.sing(notes(day), six(), if (day == best) 1f else 0f)
                organ.swell(1f, 0.01)
                var cut = false
                val s = heard(8.0, organ, rate) {
                    if (it >= 5.0 && !cut) {
                        organ.swell(0f, 0.001)
                        cut = true
                    }
                }
                if (day == best) keep("chord", s, rate)
                val loud = both(s, 2.0, 5.0, rate)
                val peak = maxOf(s[0].maxOf { abs(it) }, s[1].maxOf { abs(it) })
                fun left(t: Double) = both(s, 5.02 + t, 5.08 + t, rate)
                val now = doubleArrayOf(db(loud), db(left(0.0) / loud), 60 / ((db(left(0.1)) - db(left(2.1))) / 2.0), db(rms(s[0], 2.0, 5.0, rate) / rms(s[1], 2.0, 5.0, rate)))
                println(
                    "MEASURE at %d on %.0f: rms %.1f dB, left over right %.1f, peak %.1f; the church %.1f under it, and sixty in %.1f s".format(
                        rate, day, now[0], now[3], db(peak), now[1], now[2]
                    )
                )
                for (i in now.indices) sums[i] += now[i] / days.size
                top = maxOf(top, peak)
            }
            println("MEASURE at %d: rms %.1f dB, peak %.1f; the church %.1f under it, and sixty in %.1f s".format(rate, sums[0], db(top), sums[1], sums[2]))
            assertEquals("at $rate", -14.0, sums[0], 1.0)
            assertTrue("the peak is at ${db(top)}", db(top) < -0.5)
            assertEquals("the church", -6.5, sums[1], 1.5)
            assertEquals("and how long it goes on", 3.2, sums[2], 0.6)
        }
    }

    /** The loudest there is of a sound above nine thousand hertz, where no pipe has anything: what a click is made of. */
    private fun sharpest(s: DoubleArray, from: Double, to: Double): Double {
        val half = 60
        val cut = 9000.0 / rate
        val taps = DoubleArray(2 * half + 1) { i ->
            val k = i - half
            val low = if (k == 0) 2 * cut else sin(2 * PI * cut * k) / (PI * k)
            val w = 0.42 + 0.5 * cos(PI * k / half) + 0.08 * cos(2 * PI * k / half)
            (if (k == 0) 1.0 else 0.0) - low * w
        }
        var top = 0.0
        for (i in maxOf(half, (from * rate).toInt()) until minOf(s.size - half, (to * rate).toInt())) {
            var v = 0.0
            for (k in -half..half) v += taps[k + half] * s[i + k]
            top = maxOf(top, abs(v))
        }
        return top
    }

    /**
     * Started, sent to other notes, one voice brought in front of the rest,
     * the lamp lit, told to stop and started again before it had: none of it
     * is heard as a knock.
     */
    @Test
    fun `nothing asked of it is heard as a click`() {
        val organ = KeplerOrgan(rate)
        val front = FloatArray(KeplerOrgan.PIPES) { if (it == KeplerVoices.MERCURY) 1.6f else if (it < KeplerVoices.SIX) 0.5f else 0f }
        val asks = listOf<Pair<Double, () -> Unit>>(
            0.0 to { organ.sing(notes(2451545.0), front, 0f); organ.swell(1f, 0.05) },
            1.0 to { organ.sing(notes(2451590.0), front, 0f) },
            1.5 to { organ.sing(notes(best), six(), 0f) },
            2.0 to { organ.sing(notes(best), six(), 1f) },
            2.5 to { organ.sing(notes(best), only(KeplerVoices.MOON), 1f) },
            3.0 to { organ.swell(0f, 0.4) },
            3.5 to { organ.sing(notes(1234567.0), six(), -1f); organ.swell(1f, 0.05) },
            4.0 to { organ.swell(0f, 0.05) }
        )
        var done = 0
        val s = heard(5.0, organ, every = 64) { t -> while (done < asks.size && asks[done].first <= t) asks[done++].second() }
        keep("asked", s)
        for ((i, ask) in asks.withIndex()) {
            val to = asks.getOrNull(i + 1)?.first ?: 5.0
            val click = db(maxOf(sharpest(s[0], ask.first, to), sharpest(s[1], ask.first, to)))
            println("MEASURE above 9 kHz from %.1f s: %.0f dB".format(ask.first, click))
            assertTrue("$click dB at ${ask.first}", click < -58)
        }
    }

    /**
     * The sky is drawn sixty times a second, now and then a frame late, and
     * the notes are asked for as often: a voice on its way through an octave
     * goes there in a line and not in steps, which would be a buzz at the
     * pitch of the frames.
     */
    @Test
    fun `sixty steps a second are heard as a slide`() {
        val organ = KeplerOrgan(rate, echo = 0f)
        val open = only(KeplerVoices.MERCURY)
        val cents = notes(2451545.0)
        val low = cents[KeplerVoices.MERCURY] - 400
        val chance = java.util.Random(27)
        var next = 0.0
        organ.sing(cents.also { it[KeplerVoices.MERCURY] = low }, open, 1f)
        organ.swell(1f, 0.01)
        // An octave up and down again in a second: 2700 cents a second where it goes the fastest.
        val s = heard(3.0, organ, every = 32) { t ->
            if (t >= next) {
                cents[KeplerVoices.MERCURY] = low + 430 * (1 - cos(2 * PI * t))
                organ.sing(cents, open, 1f)
                next += if (chance.nextInt(12) == 0) 2 / 60.0 else 1 / 60.0
            }
        }[0]
        // The note it is on, at each time it comes up through nought.
        val at = ArrayList<Double>()
        for (i in (0.5 * rate).toInt() until (2.5 * rate).toInt()) if (s[i - 1] < 0 && s[i] >= 0) at.add(i - s[i] / (s[i] - s[i - 1]))
        val note = DoubleArray(at.size - 1) { 1200 * log2(rate / (at[it + 1] - at[it])) }
        var worst = 0.0
        var sum = 0.0
        var count = 0
        for (i in 30 until note.size - 30) {
            // Off a curve through a twentieth of a second either way, which follows the slide and not the steps.
            var a = 0.0
            var b = 0.0
            var d = 0.0
            for (k in -25..25) {
                a += note[i + k]
                b += note[i + k] * (k * k)
                d += (k * k).toDouble()
            }
            val n = 51.0
            val four = (-25..25).sumOf { (it * it * it * it).toDouble() }
            val curve = (b - a * d / n) / (four - d * d / n)
            val off = note[i] - (a - curve * d) / n
            worst = maxOf(worst, abs(off))
            sum += off * off
            count++
        }
        println("MEASURE off the slide: %.2f cents, and %.2f at the most".format(sqrt(sum / count), worst))
        assertTrue("$worst", worst < 6)
        assertTrue("${sqrt(sum / count)}", sqrt(sum / count) < 2)
    }

    /** Told to stop it dies away, says so, and has nothing left over for the next time. */
    @Test
    fun `it goes quiet and stays so until it is asked`() {
        val organ = KeplerOrgan(rate)
        assertTrue(organ.silent)
        val piece = ShortArray(2 * 512) { 7 }
        organ.fill(piece, 512, 1f)
        assertTrue(piece.all { it == 0.toShort() })
        organ.sing(notes(best), six(), 1f)
        // Asked for notes and not to be heard.
        assertTrue(organ.silent)
        organ.swell(1f, 0.05)
        assertFalse(organ.silent)
        heard(2.0, organ)
        organ.swell(0f, 0.7)
        var seconds = 0.0
        while (!organ.silent && seconds < 30) {
            organ.fill(piece, 512, 1f)
            seconds += 512.0 / rate
        }
        println("MEASURE silent %.1f s after it is told to stop".format(seconds))
        assertTrue("$seconds", seconds in 3.0..10.0)
        organ.fill(piece, 512, 1f)
        assertTrue(piece.all { it == 0.toShort() })
        // And for the slider, the very same sound and a tenth of it.
        val pair = List(2) { KeplerOrgan(rate).apply { sing(notes(best), six(), 1f); swell(1f, 0.01) } }
        val low = ShortArray(piece.size)
        for (k in 0 until 100) {
            pair[0].fill(piece, 512, 1f)
            pair[1].fill(low, 512, 0.1f)
            for (i in piece.indices) assertEquals(piece[i] / 10.0, low[i].toDouble(), 1.0)
        }
    }

    /** What it costs: a second of all seven pipes and the church, on whatever this runs on. */
    @Test
    fun `it costs a small part of the time it lasts`() {
        val organ = KeplerOrgan(48000)
        organ.sing(notes(best), FloatArray(KeplerOrgan.PIPES) { 1f }, 1f)
        organ.swell(1f, 0.01)
        val piece = ShortArray(2 * 256)
        var took = 0L
        for (round in 0 until 4) {
            val from = System.nanoTime()
            for (k in 0 until 48000 * 4 / 256) organ.fill(piece, 256, 1f)
            took = System.nanoTime() - from
        }
        println("MEASURE a second of sound in %.2f ms".format(took / 4 / 1e6))
        assertTrue("$took", took < 4e9 / 5)
    }
}
