package com.em87.weirdclock

import android.os.SystemClock
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The bells of the last minute of a year, handed to the loudspeaker as the
 * minute goes by — see [ChimePlayer.ringInTheYear].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class YearBellsTest {

    private val rate = ChimePlayer.SAMPLE_RATE
    private val heard = ArrayList<Short>()
    private val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _, bytes, _ ->
        val samples = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer()
        synchronized(heard) { while (samples.hasRemaining()) heard.add(samples.get()) }
    }
    private val player = ChimePlayer()

    @Before
    fun listen() = ShadowAudioTrack.addAudioDataListener(listener)

    @After
    fun stop() {
        ChimePlayer.silencePeal()
        ShadowAudioTrack.removeAudioDataListener(listener)
    }

    private fun untilQuiet() {
        val by = System.currentTimeMillis() + 20_000
        while (ChimePlayer.ringingTheYear()) {
            assertTrue("it never ends", System.currentTimeMillis() < by)
            Thread.sleep(5)
        }
    }

    /** What the bells are from [ms], of the clock, for as long as [samples] of them. */
    private fun bells(ms: Long, samples: Int) =
        ShortArray(samples).also { PuertaDelSol.Carillon(rate).fill(it, ms * rate / 1000) }

    @Test
    fun `from before the ball until the last of them has died away`() {
        assertTrue(player.ringInTheYear { -28_000L })
        assertTrue(ChimePlayer.ringingTheYear())
        // What an alarm set to wait for the bells is told.
        val until = Bells.soundingUntil - SystemClock.elapsedRealtime()
        assertEquals(28_000.0 + PuertaDelSol.ENDS_MS, until.toDouble(), 200.0)
        untilQuiet()
        // From where the clock will be by the time it is heard, and all of it.
        val whole = ((28_000 + PuertaDelSol.ENDS_MS) * rate / 1000).toInt()
        assertTrue("${heard.size} of $whole samples", heard.size in whole..whole + rate)
        val a = heard.toShortArray()
        assertArrayEquals(bells(-27_900L, a.size), a)
        assertTrue("it is cut and not let die", a.takeLast(rate / 2).all { it == 0.toShort() })
    }

    @Test
    fun `whoever opens the clock in the middle of it hears the middle of it`() {
        player.ringInTheYear { 7_000L }
        untilQuiet()
        assertArrayEquals(bells(7_100L, rate), heard.take(rate).toShortArray())
        heard.clear()
        assertFalse("rung when it is over", player.ringInTheYear { PuertaDelSol.ENDS_MS })
        assertFalse(ChimePlayer.ringingTheYear())
    }

    /** A phone that freezes what is not in front of it, or a clock put right in the middle of the minute. */
    @Test
    fun `a phone that dozes off goes on from where the clock is`() {
        var asked = 0
        player.ringInTheYear { if (++asked <= 4) -20_000L else 3_000L }
        untilQuiet()
        val piece = rate / 4
        // Asked once to begin and once a piece: three from where it was.
        assertArrayEquals(bells(-19_900L, piece * 3), heard.take(piece * 3).toShortArray())
        assertArrayEquals(bells(3_100L, rate), heard.drop(piece * 3).take(rate).toShortArray())
    }

    @Test
    fun `not into somebody's call, and not over an alarm`() {
        var call = true
        player.hushed = { call }
        assertFalse(player.ringInTheYear { -10_000L })
        assertFalse(ChimePlayer.ringingTheYear())
        // One picked up in the middle of it.
        call = false
        var asked = 0
        assertTrue(player.ringInTheYear { if (++asked == 5) call = true; -10_000L })
        untilQuiet()
        assertEquals("what is handed over once the phone is picked up", rate, heard.size)
        // And an alarm, from another thread and with one piece on its way.
        call = false
        heard.clear()
        val third = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        asked = 0
        player.ringInTheYear {
            if (++asked == 4) {
                third.countDown()
                stopped.await(10, TimeUnit.SECONDS)
            }
            -10_000L
        }
        assertTrue(third.await(10, TimeUnit.SECONDS))
        ChimePlayer.silencePeal()
        assertFalse(ChimePlayer.ringingTheYear())
        assertEquals(0L, Bells.soundingUntil)
        stopped.countDown()
        Thread.sleep(150)
        assertTrue("goes on ringing under the alarm: ${heard.size}", heard.size <= 3 * rate / 4)
    }

    @Test
    fun `the clock's own twelve are not struck over it`() {
        val twelve = Bells.peal(Prefs.BELL_STYLE_COUNT, 0, 0, Bells.MARKS_HOUR)!!
        val hold = CountDownLatch(1)
        player.ringInTheYear { hold.await(10, TimeUnit.SECONDS); -1_000L }
        // Begun, and held at its first step: the first question is asked of whoever begins it.
        val other = ChimePlayer()
        val until = Bells.soundingUntil
        other.play(twelve)
        assertEquals("the twelve of the clock over the twelve of the square", until, Bells.soundingUntil)
        assertTrue(ChimePlayer.ringingTheYear())
        hold.countDown()
        untilQuiet()
        other.play(twelve)
        assertTrue(Bells.soundingUntil > until || Bells.soundingUntil != until)
        other.release()
    }

    @Test
    fun `whatever goes wrong with it, the clock does not close`() {
        var thrown: Throwable? = null
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> thrown = e }
        try {
            var asked = 0
            player.ringInTheYear { if (++asked > 3) throw UnsupportedOperationException("no track") else -5_000L }
            untilQuiet()
            assertNull(thrown)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
        // And one let go of with its screen is not ringing.
        player.ringInTheYear { -5_000L }
        player.release()
        assertFalse(ChimePlayer.ringingTheYear())
    }
}
