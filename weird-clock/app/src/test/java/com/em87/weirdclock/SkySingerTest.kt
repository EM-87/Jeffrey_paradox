package com.em87.weirdclock

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioTrack
import org.robolectric.shadows.ShadowSystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration

/**
 * The thread the planets sing on: there while there is something to hear
 * and gone when there is not, and never in the way of anything else that
 * wants to be heard. What it plays is what the choir gives, to the last
 * sample.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SkySingerTest {

    private val heard = ArrayList<Short>()

    /** Whether what is written is waited for, as a loudspeaker has it: otherwise a minute of sound goes by in the blink of an eye. */
    @Volatile
    private var inItsOwnTime = false
    private val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _, bytes, _ ->
        if (inItsOwnTime) Thread.sleep(bytes.size / 4 * 1000L / 48_000)
        val samples = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer()
        synchronized(heard) { while (samples.hasRemaining()) heard.add(samples.get()) }
    }
    private val part = SkySong().still(2461400.5, KeplerVoices.MARS)

    @Before
    fun listen() = ShadowAudioTrack.addAudioDataListener(listener)

    @After
    fun stop() = ShadowAudioTrack.removeAudioDataListener(listener)

    private fun until(what: String, sure: () -> Boolean) {
        val by = System.currentTimeMillis() + 20_000
        while (!sure()) {
            assertTrue(what, System.currentTimeMillis() < by)
            Thread.sleep(2)
        }
    }

    private fun sounds(): Boolean = synchronized(heard) { heard.any { it.toInt() > 1000 } }

    @Test
    fun `it sings, dies away and goes home`() {
        val singer = SkySinger()
        assertFalse(singer.performingForTest())
        singer.rest(0L)
        singer.hush()
        assertFalse("there is a thread with nothing to sing", singer.performingForTest())
        singer.sing(part)
        assertTrue(singer.performingForTest())
        until("nothing is heard") { sounds() }
        singer.rest(SkyChoir.LET_GO_MS)
        until("it never goes home") { !singer.performingForTest() }
        // In a phone that takes it as fast as it is given, all of it: it dies away, and eight seconds of waiting.
        val all = synchronized(heard) { heard.toShortArray() }
        assertTrue("${all.size}", all.takeLast(2 * 48000 * 7).all { it == 0.toShort() })
        // And comes back when it is asked.
        synchronized(heard) { heard.clear() }
        singer.sing(part)
        until("nothing is heard the second time") { sounds() }
        singer.hush()
        until("it stays when it is told to go") { !singer.performingForTest() }
        assertTrue("it is cut off", synchronized(heard) { heard.takeLast(2 * 4000).all { it in -2..2 } })
    }

    @Test
    fun `it is as loud as it is told`() {
        val singer = SkySinger()
        singer.volume = 0.1f
        singer.sing(part)
        until("nothing is heard") { synchronized(heard) { heard.size > 2 * 48000 } }
        singer.hush()
        until("it stays") { !singer.performingForTest() }
        val top = synchronized(heard) { heard.maxOf { kotlin.math.abs(it.toInt()) } }
        println("MEASURE the loudest sample at a tenth: $top")
        assertTrue("$top", top in 1000..3277)
    }

    /** Not into a call, and not over a bell or somebody's music: and stopped by the first two if they come. */
    @Test
    fun `it keeps out of the way`() {
        var busy = true
        var music = false
        val singer = SkySinger({ busy }, { music })
        singer.sing(part)
        assertFalse("it sings into a call", singer.performingForTest())
        busy = false
        // Asked again ten times a second and not sixty.
        singer.sing(part)
        assertFalse(singer.performingForTest())
        ShadowSystemClock.advanceBy(Duration.ofMillis(120))
        music = true
        singer.sing(part)
        assertFalse("it sings over somebody's music", singer.performingForTest())
        music = false
        ShadowSystemClock.advanceBy(Duration.ofMillis(120))
        singer.sing(part)
        assertTrue("the call is over and it does not sing", singer.performingForTest())
        until("nothing is heard") { sounds() }
        // Its own sound is something playing, and does not stop it.
        music = true
        Thread.sleep(50)
        assertTrue(singer.performingForTest())
        busy = true
        until("a call comes and it goes on singing") { !singer.performingForTest() }
    }

    /** Nor does a hand that goes on turning start it again every time it has been stopped: a planet carried through a call is carried in silence. */
    @Test
    fun `a call comes with a hand on a planet`() {
        inItsOwnTime = true
        val busy = java.util.concurrent.atomic.AtomicBoolean(false)
        val singer = SkySinger({ busy.get() })
        fun turning(ms: Int) = repeat(ms / 16) {
            singer.sing(part)
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            Thread.sleep(16)
        }
        turning(320)
        until("nothing is heard") { sounds() }
        busy.set(true)
        turning(640)
        synchronized(heard) { heard.clear() }
        turning(1_600)
        assertFalse("it stutters through the call", sounds())
        assertFalse("and there is a thread at it", singer.performingForTest())
        // And the call over, with the hand still there, it is heard again.
        busy.set(false)
        turning(320)
        until("the call is over and it does not sing") { sounds() }
        singer.release()
    }

    /** A phone with no track to give is asked for one now and then, and not at every frame of a planet being turned. */
    @Test
    fun `with nothing to sing on it does not go on trying`() {
        val asked = java.util.concurrent.atomic.AtomicInteger()
        val singer = SkySinger(trackOf = {
            asked.incrementAndGet()
            throw UnsupportedOperationException("Cannot create AudioTrack")
        })
        repeat(150) {
            singer.sing(part)
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            Thread.sleep(4)
        }
        until("it stays") { !singer.performingForTest() }
        println("MEASURE tracks asked for in 2.4 s by a phone with none: ${asked.get()}")
        assertTrue("asked for ${asked.get()} times", asked.get() in 2..4)
    }

    @Test
    fun `let go of for good, it stops`() {
        val singer = SkySinger()
        singer.sing(part)
        until("nothing is heard") { sounds() }
        singer.release()
        assertFalse(singer.performingForTest())
        Thread.sleep(100)
        val size = synchronized(heard) { heard.size }
        Thread.sleep(200)
        assertEquals("it goes on filling", size, synchronized(heard) { heard.size })
    }
}
