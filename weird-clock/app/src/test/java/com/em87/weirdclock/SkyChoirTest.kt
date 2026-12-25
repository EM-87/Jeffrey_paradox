package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * What a hand does to the planets' song: it is there as soon as the hand
 * is, stays a moment when it lets go, and dies away as a chord does in a
 * church; and when it has to be gone it is gone, echo and all.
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
    fun `let go of, it stays a moment and dies away`() {
        val choir = SkyChoir(rate)
        assertTrue(choir.heard(0.2).all { it < -200 })
        choir.sing(SkySong().still(today, KeplerVoices.MARS))
        val on = choir.heard(2.0)
        val whole = on.over(1.0, 2.0)
        println("MEASURE sung at %.1f dB; %.1f dB of it a tenth of a second in, %.1f after a quarter".format(whole, on.over(0.09, 0.11) - whole, on.over(0.24, 0.26) - whole))
        assertTrue("it is slow to come", on.over(0.09, 0.11) > whole - 7)
        assertTrue("it is slow to come", on.over(0.24, 0.26) > whole - 3)
        choir.rest(SkyChoir.LET_GO_MS)
        val off = choir.heard(8.0)
        println("MEASURE let go of: %.1f dB of it after 0.5 s, %.1f after 1.5, %.1f after 3, %.1f after 5".format(off.over(0.4, 0.6) - whole, off.over(1.4, 1.6) - whole, off.over(2.9, 3.1) - whole, off.over(4.9, 5.1) - whole))
        assertEquals("it does not stay", whole, off.over(0.4, 0.6), 1.5)
        assertTrue("it is cut off", off.over(1.4, 1.6) > whole - 18)
        assertTrue("it is cut off", off.over(1.4, 1.6) < whole - 6)
        assertTrue("it goes on and on", off.over(4.9, 5.1) < whole - 50)
    }

    /** From one planet to another the organ is still there; and when nobody comes back the thread can go. */
    @Test
    fun `it waits for the next hand, and not for ever`() {
        val choir = SkyChoir(rate)
        val song = SkySong()
        choir.sing(song.still(today, KeplerVoices.VENUS))
        assertTrue(choir.heard(1.0).last() > -40)
        choir.rest(SkyChoir.LET_GO_MS)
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
     * A finger that carries Mercury round and stops, and goes on, as it is
     * drawn: asked for something new at every frame, there is never a hole.
     */
    @Test
    fun `a planet carried round is heard without a gap`() {
        val choir = SkyChoir(rate)
        val song = SkySong()
        var day = today
        val loud = ArrayList<Double>()
        for (frame in 0 until 60 * 6) {
            val going = if (frame / 60 % 3 == 2) 0.0 else 30.0
            day += going / 60
            choir.sing(song.at(day, 1000L + frame * 50 / 3, KeplerVoices.MERCURY))
            loud += choir.heard(1 / 60.0)
        }
        val steady = loud.drop(60)
        println("MEASURE carried round: between %.1f and %.1f dB".format(steady.min(), steady.max()))
        assertTrue("${steady.min()}", steady.min() > -26)
    }
}
