package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * What becomes of the planets' song: where the sky has been sent it is there
 * at once, stays a moment when it gets there, and dies away as a chord does
 * in a church; in a hand it is there while the hand goes, and gone with it;
 * and when it has to be gone it is gone, echo and all.
 */
class SkyChoirTest {

    private val rate = 48000
    private val frames = 256
    private val today = 2461400.5

    private fun db(x: Double) = 20 * log10(maxOf(x, 1e-12))

    private val piece = ShortArray(2 * frames)

    /** So many seconds of it: how loud each piece was. */
    private fun SkyChoir.heard(seconds: Double): List<Double> = List((seconds * rate / frames).toInt()) {
        fill(piece, frames, 1f)
        db(sqrt(piece.sumOf { (it / 32768.0) * (it / 32768.0) } / piece.size))
    }

    /** How loud from [from] to [to] seconds into it. */
    private fun List<Double>.over(from: Double, to: Double): Double =
        subList((from * rate / frames).toInt(), (to * rate / frames).toInt()).average()

    @Test
    fun `come to where it was sent, it stays a moment and dies away`() {
        val choir = SkyChoir(rate)
        assertTrue(choir.heard(0.2).all { it < -200 })
        choir.sing(SkySong().still(today, SkySong.NOBODY))
        val on = choir.heard(2.0)
        val whole = on.over(1.0, 2.0)
        println("MEASURE sung at %.1f dB; %.1f dB of it a tenth of a second in, %.1f after a quarter".format(whole, on.over(0.09, 0.11) - whole, on.over(0.24, 0.26) - whole))
        assertTrue("it is slow to come", on.over(0.09, 0.11) > whole - 7)
        assertTrue("it is slow to come", on.over(0.24, 0.26) > whole - 3)
        choir.rest(SkyChoir.ARRIVED_MS)
        val off = choir.heard(9.0)
        println("MEASURE come to rest: %.1f dB of it after 1.4 s, %.1f after 2.4, %.1f after 3.9, %.1f after 5.9".format(off.over(1.3, 1.5) - whole, off.over(2.3, 2.5) - whole, off.over(3.8, 4.0) - whole, off.over(5.8, 6.0) - whole))
        assertEquals("it does not stay", whole, off.over(1.3, 1.5), 1.5)
        assertTrue("it is cut off", off.over(2.3, 2.5) > whole - 18)
        assertTrue("it is cut off", off.over(2.3, 2.5) < whole - 6)
        assertTrue("it goes on and on", off.over(5.8, 6.0) < whole - 50)
    }

    private val round = Orrery.periodDays(Orrery.Body.MERCURY)

    /** A finger takes Mercury [turns] round for [seconds], frame by frame from [from]: how loud each was, and the day it leaves it on. */
    private fun SkyChoir.carried(song: SkySong, from: Double, turns: Double, seconds: Double, atMs: Long): Pair<List<Double>, Double> {
        val loud = ArrayList<Double>()
        val frames = (seconds * 60).toInt()
        var day = from
        for (frame in 0 until frames) {
            day += turns * round / frames
            sing(song.at(day, atMs + frame * 50 / 3, KeplerVoices.MERCURY, turnDays = round))
            loud += heard(1 / 60.0)
        }
        return loud to day
    }

    /**
     * "Actualmente los mueves solo poquito y el eco dura demasiado, varios
     * movimientos de seguido solapan el sonido." Four little ones, twelve
     * degrees in a third of a second each and as long again and more between
     * them: each is heard by itself, and well under a sky that is sent
     * somewhere.
     */
    @Test
    fun `little moves one after another are heard one by one`() {
        val far = SkyChoir(rate).run {
            sing(SkySong().still(today, SkySong.NOBODY))
            heard(2.0).over(1.0, 2.0)
        }
        val choir = SkyChoir(rate)
        val song = SkySong()
        var day = today
        for (move in 0 until 4) {
            song.begin()
            val (loud, there) = choir.carried(song, day, 12 / 360.0, 1 / 3.0, 1_000L + move * 1_000)
            day = there
            choir.sing(song.still(day, KeplerVoices.MERCURY, hand = true))
            choir.rest(SkyChoir.LET_GO_MS)
            val after = choir.heard(2 / 3.0)
            println("MEASURE a little move: %.1f dB at its loudest, %.1f of a journey's; %.1f of it a fifth of a second after, %.1f before the next".format(
                loud.max(), loud.max() - far, after.over(0.18, 0.22) - loud.max(), after.over(0.6, 0.65) - loud.max()
            ))
            assertTrue("it is not heard", loud.max() > far - 14)
            assertTrue("it is as loud as a journey", loud.max() < far - 3)
            assertTrue("it is cut off", after.over(0.04, 0.06) > loud.max() - 14)
            assertTrue("it is still there a fifth of a second after", after.over(0.18, 0.22) < loud.max() - 12)
            assertTrue("it is there when the next begins", after.over(0.6, 0.65) < loud.max() - 40)
        }
    }

    /** As loud as the hand goes: a slow one is hardly there and a quick one is all of it; and a hand that stops with a planet in it is quiet, without having let go. */
    @Test
    fun `it is as loud as the hand is quick`() {
        val song = SkySong()
        val choir = SkyChoir(rate)
        var day = today
        var at = 1_000L
        val loud = listOf(0.01, 0.05, 0.3, 1.0).map { pace ->
            val (heard, there) = choir.carried(song, day, pace * 2, 2.0, at)
            day = there
            at += 2_000
            heard.takeLast(60).average()
        }
        println("MEASURE by a hand at 4, 18, 108 and 360 degrees a second: " + loud.joinToString { "%.1f dB".format(it) })
        for ((slow, quick) in loud.zipWithNext().take(2)) assertTrue("$slow and $quick", quick - slow in 3.0..9.0)
        assertEquals("it goes on growing", loud[2], loud[3], 2.5)
        val (held, _) = choir.carried(song, day, 0.0, 1.0, at)
        assertTrue("a hand that stands still sings: ${held.last()}", held.last() < loud[2] - 40)
        assertFalse(choir.over)
        // From a journey to a hand and back: the church is left behind, and is there again.
        choir.sing(SkySong().still(today, SkySong.NOBODY))
        val whole = choir.heard(2.5).over(2.0, 2.5)
        choir.sing(SkySong().still(today, KeplerVoices.MARS, hand = true))
        assertTrue("the church is heard behind a hand", choir.heard(1.2).over(1.0, 1.2) < whole - 40)
        choir.sing(SkySong().still(today, SkySong.NOBODY))
        assertEquals(whole, choir.heard(2.5).over(2.0, 2.5), 0.5)
    }

    /** From one planet to another the organ is still there; and when nobody comes back the thread can go. */
    @Test
    fun `it waits for the next hand, and not for ever`() {
        val choir = SkyChoir(rate)
        val song = SkySong()
        choir.sing(song.still(today, KeplerVoices.VENUS))
        assertTrue(choir.heard(1.0).last() > -40)
        choir.rest(SkyChoir.ARRIVED_MS)
        choir.heard(1.0)
        choir.sing(song.still(today, KeplerVoices.MARS))
        val again = choir.heard(3.0)
        assertTrue("it stopped under a hand", again.over(2.0, 3.0) > -30)
        assertFalse(choir.over)
        choir.rest(0L)
        choir.heard(8.0)
        assertFalse("it left as soon as it was quiet", choir.over)
        choir.heard(12.0)
        assertTrue("it never leaves", choir.over)
        // Asked for at that very moment, it has something to do.
        choir.sing(song.still(today, KeplerVoices.MARS))
        assertFalse(choir.over)
        assertTrue(choir.heard(1.0).last() > -40)
        // A rest with nothing sung is nothing to be sung.
        val other = SkyChoir(rate)
        other.rest(5_000L)
        assertTrue(other.heard(1.0).all { it < -200 })
    }

    @Test
    fun `told to be gone it is gone, and the echo with it`() {
        val choir = SkyChoir(rate)
        val song = SkySong()
        for (dying in listOf(false, true)) {
            choir.sing(song.still(today, SkySong.NOBODY))
            choir.heard(2.0)
            if (dying) {
                choir.rest(0L)
                choir.heard(1.0)
            }
            choir.hush()
            val after = choir.heard(1.0)
            assertTrue("still there after a third of a second", after.over(0.33, 0.4) < -75)
            assertTrue(choir.over)
        }
        // And back again at once, whoever changes their mind.
        choir.sing(song.still(today, SkySong.NOBODY))
        choir.heard(1.0)
        choir.hush()
        choir.heard(0.03)
        choir.sing(song.still(today, KeplerVoices.MARS))
        assertTrue(choir.heard(1.0).last() > -30)
    }

    /** A hand nobody has said has gone: a minute and a half, and no more. */
    @Test
    fun `it does not sing for ever`() {
        val choir = SkyChoir(rate)
        choir.sing(SkySong().still(today, KeplerVoices.MARS))
        val all = choir.heard(100.0)
        assertTrue(all.over(80.0, 89.0) > -30)
        assertTrue(all.over(98.0, 99.0) < -75)
    }

    /**
     * The sky on its way, and stopping, and going on, as it is drawn: asked
     * for something new at every frame, there is never a hole. Nor under a
     * finger, while it goes: which goes by fits and starts, a point of the
     * glass now and two then.
     */
    @Test
    fun `it is heard without a gap`() {
        for (hand in listOf(false, true)) {
            val choir = SkyChoir(rate)
            val song = SkySong()
            var day = today
            val loud = ArrayList<Double>()
            for (frame in 0 until 60 * 6) {
                val going = if (hand) (if (frame % 3 == 0) 48.0 else 21.0) else if (frame / 60 % 3 == 2) 0.0 else 30.0
                day += going / 60
                choir.sing(song.at(day, 1000L + frame * 50 / 3, KeplerVoices.MERCURY, turnDays = if (hand) round else null))
                loud += choir.heard(1 / 60.0)
            }
            val steady = loud.drop(60)
            println("MEASURE carried round, by a hand $hand: between %.1f and %.1f dB".format(steady.min(), steady.max()))
            assertTrue("by a hand $hand: ${steady.min()} of ${steady.max()}", steady.min() > steady.max() - 12)
        }
    }
}
