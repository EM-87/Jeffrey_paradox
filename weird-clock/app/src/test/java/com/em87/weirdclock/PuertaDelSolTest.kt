package com.em87.weirdclock

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The bells of the Puerta del Sol — see [PuertaDelSol].
 *
 * What they are held against is what was measured in three broadcasts of
 * the last minute of a year, and not what the code says of itself: the
 * pitches, the times and the way they die are written here again.
 */
class PuertaDelSolTest {

    private val rate = 44100

    /** All of it, from [from] to [to] thousandths of a second from the first of the twelve. */
    private fun heard(from: Long, to: Long, piece: Int = 11_025): ShortArray {
        val bells = PuertaDelSol.Carillon(rate)
        val out = ShortArray(((to - from) * rate / 1000).toInt())
        val part = ShortArray(piece)
        var at = 0
        while (at < out.size) {
            bells.fill(part, from * rate / 1000 + at)
            part.copyInto(out, at, 0, minOf(piece, out.size - at))
            at += piece
        }
        return out
    }

    /** How loud the pitch [hz] is in [samples], against nothing. */
    private fun at(samples: ShortArray, hz: Double, fromMs: Int, ms: Int): Double {
        val a = samplesIn(fromMs)
        val n = samplesIn(ms)
        var c = 0.0
        var s = 0.0
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(2 * PI * i / n)
            val v = samples[a + i] / 32768.0 * w
            c += v * cos(2 * PI * hz * i / rate)
            s += v * sin(2 * PI * hz * i / rate)
        }
        return sqrt(c * c + s * s) / n * 4
    }

    /** As a small loudspeaker gives it, that has little under six hundred hertz: twelve decibels an octave less. */
    private fun rms(samples: ShortArray, fromMs: Int, ms: Int): Double {
        val a = samplesIn(fromMs)
        val n = samplesIn(ms)
        val k = 1.0 / (1.0 + 2 * PI * 600.0 / rate)
        var sum = 0.0
        var x1 = 0.0
        var y1 = 0.0
        var z1 = 0.0
        for (i in a until a + n) {
            val x = samples[i] / 32768.0
            val y = k * (y1 + x - x1)
            val z = k * (z1 + y - y1)
            x1 = x
            y1 = y
            z1 = z
            sum += z * z
        }
        return sqrt(sum / n)
    }

    private fun samplesIn(ms: Int): Int = (ms.toLong() * rate / 1000).toInt()

    private fun db(ratio: Double) = 20 * log10(ratio)

    @Test
    fun `the order of the night`() {
        // The ball, nine seconds of it; four times the high bell and the
        // low one after it; a silence; and the twelve.
        assertEquals(9_000L, PuertaDelSol.BALL_TO_MS - PuertaDelSol.BALL_FROM_MS)
        val all = PuertaDelSol.STRIKES.sortedBy { it.atMs }
        assertEquals("not kept in its order", all, PuertaDelSol.STRIKES)
        val bells = all.map { it.bell }
        val ball = bells.takeWhile { it == PuertaDelSol.Bell.BALL }.size
        assertTrue("the ball's is struck $ball times", ball in 74..78)
        assertEquals(
            List(4) { listOf(PuertaDelSol.Bell.HIGH, PuertaDelSol.Bell.LOW) }.flatten() + List(12) { PuertaDelSol.Bell.HOURS },
            bells.drop(ball)
        )
        val hours = all.filter { it.bell == PuertaDelSol.Bell.HOURS }.map { it.atMs }
        assertEquals("the year does not begin with the first", 0.0, hours[0], 0.0)
        for (k in 1..12) assertEquals(hours[k - 1], PuertaDelSol.strokeMs(k).toDouble(), 0.0)
        // Three seconds, by the man who winds it; 3.04 to 3.18 by the broadcasts.
        for (i in 1 until 12) assertTrue(hours[i] - hours[i - 1] in 3_030.0..3_180.0)
        // From one quarter to the next, less each time: the train gathers way.
        val high = PuertaDelSol.HIGH_MS
        val low = PuertaDelSol.LOW_MS
        assertTrue(high[1] - high[0] > high[2] - high[1] && high[2] - high[1] > high[3] - high[2])
        for (i in 0..3) assertTrue("the low one of the quarter $i", low[i] - high[i] in 850L..1_100L)
        assertTrue("no silence before the first stroke", low[3] in -4_100L..-3_800L)
        assertTrue("the quarters begin on top of the ball", high[0] - PuertaDelSol.BALL_TO_MS > 2_000L)
    }

    @Test
    fun `the bells are those of the square`() {
        val night = heard(-28_000, 42_000)
        // After the last stroke of each, its own lines, and nothing where
        // the others have theirs. The note is half the nominal: 311 is an
        // E flat, 636 the one above it and 465 the B flat between.
        val hours = 28_000 + PuertaDelSol.LAST_STROKE_MS.toInt() + 60
        val high = 28_000 + PuertaDelSol.HIGH_MS[0].toInt() + 60
        val low = 28_000 + PuertaDelSol.LOW_MS[3].toInt() + 1_500
        fun loudest(from: Int, ms: Int, around: Double): Double =
            (-30..30).map { around + it }.maxByOrNull { at(night, it, from, ms) }!!
        for (hz in listOf(622.0, 919.0, 1260.0, 2472.0)) assertEquals("the hours at $hz", hz, loudest(hours, 800, hz + 9), 1.5)
        for (hz in listOf(773.0, 1272.0, 2531.0)) assertEquals("the high quarter at $hz", hz, loudest(high, 800, hz - 9), 1.5)
        for (hz in listOf(930.0, 1373.0, 3033.0)) assertEquals("the low quarter at $hz", hz, loudest(low, 800, hz + 9), 1.5)
        assertTrue("the hours have the high quarter's nominal in them", db(at(night, 1310.0, hours, 800) / at(night, 1260.0, hours, 800)) < -25)
        // The ball's is not a bell with a note: a dozen lines within ten
        // decibels of its loudest.
        val ball = 28_000 - 24_000
        val top = at(night, 1874.0, ball, 1_000)
        val near = PuertaDelSol.Bell.BALL.lines.toList().chunked(3).count { db(at(night, it[0], ball, 1_000) / top) > -10 }
        assertTrue("$near lines near the loudest of the ball's", near >= 9)
    }

    @Test
    fun `they die as they do`() {
        val night = heard(-28_000, 42_000)
        val last = 28_000 + PuertaDelSol.LAST_STROKE_MS.toInt()
        // The loudest line of the hours loses seven tenths of an exponent
        // in a second, and the ones up at the top twice as much.
        fun dies(hz: Double) = ln(at(night, hz, last + 300, 500) / at(night, hz, last + 2_300, 500)) / 2.0
        assertEquals(0.70, dies(919.0), 0.05)
        assertEquals(1.50, dies(2918.0), 0.08)
        assertTrue("what is left is not the low of it", dies(381.0) < 0.5)
        // The hammer: over in a twentieth of a second. Six to nine
        // thousand, by the empty square's: eleven decibels.
        fun hiss(ms: Int): Double = (6_200..8_800 step 40).sumOf { hz -> at(night, hz.toDouble(), last + ms, 14).let { it * it } }.let { sqrt(it) }
        val clack = db(hiss(10) / hiss(50))
        println("MEASURE the hammer, 6 to 9 kHz, over what comes 40 ms after it: %.1f dB; and %.1f from there to 120 ms".format(clack, db(hiss(50) / hiss(120))))
        assertTrue("the hammer is $clack dB", clack in 8.0..13.0)
        assertTrue("there is nothing up there but the hammer", db(hiss(50) / hiss(120)) < 4.0)
        // And the end of it is silence, and not a cut: it is let go of over the last of it.
        assertTrue(rms(night, 69_900 - 200, 200) < 0.0005)
        val end = samplesIn(last + 7_000)
        fun most(fromMs: Int, ms: Int) = (end - samplesIn(fromMs) until end - samplesIn(fromMs - ms)).maxOf { abs(night[it].toInt()) }
        assertTrue("from ${most(400, 100)} to ${most(3, 3)}, and nothing", most(400, 100) > 100 && most(3, 3) < most(400, 100) / 20)
    }

    @Test
    fun `whoever opens the clock late hears the same`() {
        val whole = heard(-28_000, 42_000)
        // In pieces of any size, and begun in the middle: a stroke cut in
        // two by the edge of a piece is one stroke.
        for ((from, piece) in listOf(-28_000L to 4_410, -11_000L to 11_025, 7_000L to 777)) {
            val late = heard(from, from + 9_000, piece)
            val a = ((from + 28_000) * rate / 1000).toInt()
            assertArrayEquals("from $from by $piece", whole.copyOfRange(a, a + late.size), late)
        }
    }

    @Test
    fun `loud enough for a room, and never against the stops`() {
        val night = heard(-28_000, 42_000)
        assertTrue("something before the ball", rms(night, 0, 1_100) == 0.0)
        val peak = night.maxOf { abs(it.toInt()) } / 32768.0
        assertTrue("its peak is $peak", peak in 0.60..0.92)
        val hours = rms(night, 28_000, 34_000)
        val quarters = rms(night, 28_000 - 15_600, 13_000)
        val ball = rms(night, 28_000 - 26_800, 9_000)
        val player = ChimePlayer()
        val other = player.toPcm(player.buffer(Bells.peal(Prefs.BELL_STYLE_COUNT, 0, 0, Bells.MARKS_HOUR)!!))
        val any = rms(other, 0, 15_600)
        println("MEASURE hours %.1f dB over any midnight's; quarters %.1f, ball %.1f over the hours; peak %.2f".format(db(hours / any), db(quarters / hours), db(ball / hours), peak))
        assertTrue(db(hours / any) in 4.0..9.0)
        assertTrue(db(quarters / hours) in -2.0..4.0)
        assertTrue(db(ball / hours) in -5.0..2.0)
        val out = File("build/sounds").apply { mkdirs() }
        player.writeWav(File(out, "puerta-del-sol.wav"), night)
    }
}
