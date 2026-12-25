package com.em87.weirdclock

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * The planets' choir on a phone: a thread that fills a track for as long as
 * there is anything to hear, and a little longer.
 *
 * Out of the way of everything else that wants to be heard. It does not begin
 * while [hushed] — somebody is on the phone, or a bell is striking — and
 * stops if that happens; nor over whatever else the phone is playing, which
 * whoever is looking at the planets chose before they touched one. And it
 * has a thread of its own because the one that draws is late now and then,
 * and a sound that is late is a hole in it.
 *
 * What is asked of it is asked from the drawing thread, and nothing there
 * ever waits for a sound.
 */
class SkySinger(
    private val hushed: () -> Boolean = { false },
    private val playingElsewhere: () -> Boolean = { false },
    private val trackOf: (rate: Int) -> AudioTrack = ::trackFor
) : SkySong.Singers {

    /** How loud, out of one: what the slider comes to, and the night — see [Ticker.volume]. */
    @Volatile
    var volume = 1f

    private val lock = Any()

    @Volatile
    private var performer: Thread? = null
    private var choir: SkyChoir? = null

    private var askedAt = Long.MIN_VALUE
    private var elsewhere = false

    /** When the phone last had nothing for it to be heard on. */
    private var failedAt = Long.MIN_VALUE

    override fun ready() = practise()

    /** What is to be sung from now on. */
    override fun sing(part: SkySong.Part) {
        synchronized(lock) {
            choir?.let {
                it.sing(part)
                return
            }
            if (somethingElseIsHeard() || nothingToBeHeardOn()) return
            val made = SkyChoir(rateOfThePhone())
            made.sing(part)
            choir = made
            // Written down before it starts: one that looks before it is known
            // to be the one takes itself for somebody who has been let go of.
            val one = thread(start = false, name = "planets") { perform(made) }
            performer = one
            one.start()
        }
    }

    /**
     * Asked of the phone ten times a second at the most, since the frames
     * come sixty; and asked again, since a tick of this clock's own is
     * something playing too, and is gone by the next time.
     */
    private fun somethingElseIsHeard(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (askedAt == Long.MIN_VALUE || now - askedAt !in 0 until ASKS_EVERY_MS) {
            askedAt = now
            elsewhere = hushed() || playingElsewhere()
        }
        return elsewhere
    }

    /** A phone that had no track to give a moment ago is not asked for another at every frame. */
    private fun nothingToBeHeardOn(): Boolean =
        failedAt != Long.MIN_VALUE && SystemClock.elapsedRealtime() - failedAt in 0 until TRIES_AGAIN_MS

    /** The sky has come to rest: what is being sung stays for [holdMs], and dies away. */
    override fun rest(holdMs: Long) {
        synchronized(lock) { choir?.rest(holdMs) }
    }

    /** The best in tune of the twenty chords, for a moment, for whoever is choosing how loud. */
    fun sample() {
        sing(SkySong().still(KeplerVoices.CHORDS.minBy { it.off }.day, SkySong.NOBODY))
        rest(SAMPLE_MS)
    }

    /** Nobody is there to hear it any more. */
    override fun hush() {
        synchronized(lock) { choir?.hush() }
    }

    /** And nor will there be. */
    fun release() {
        synchronized(lock) {
            performer = null
            choir = null
        }
    }

    /** For the tests: whether there is a thread singing. */
    internal fun performingForTest(): Boolean = synchronized(lock) { choir != null }

    private fun rateOfThePhone(): Int =
        AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).takeIf { it in 22_050..96_000 } ?: ORDINARY_RATE

    private fun perform(choir: SkyChoir) {
        val me = Thread.currentThread()
        var track: AudioTrack? = null
        var failed = false
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val rate = rateOfThePhone()
            track = trackOf(rate)
            track.play()
            val piece = ShortArray(2 * PIECE_FRAMES)
            val handed = ByteBuffer.allocateDirect(PIECE_FRAMES * BYTES_A_FRAME).order(ByteOrder.nativeOrder())
            val inHand = handed.asShortBuffer()
            val listensEvery = rate / 5 / PIECE_FRAMES
            var pieces = 0
            var late = 0
            while (performer === me) {
                if (++pieces % listensEvery == 0 && hushed()) giveWay(choir)
                choir.fill(piece, PIECE_FRAMES, volume)
                inHand.clear()
                inHand.put(piece)
                handed.clear()
                if (track.write(handed, handed.capacity(), AudioTrack.WRITE_BLOCKING) <= 0) {
                    failed = true
                    break
                }
                // Caught with nothing to play: keep a little more in hand.
                val times = track.underrunCount
                if (times > late) {
                    late = times
                    track.setBufferSizeInFrames((track.bufferSizeInFrames + rate / 100).coerceAtMost(track.bufferCapacityInFrames))
                }
                if (choir.over && goesHome(choir)) break
            }
        } catch (e: RuntimeException) {
            // A phone with no track to give, or one let go of from outside:
            // a sky that turns in silence, and not a clock that has closed.
            failed = true
        } finally {
            track?.release()
            synchronized(lock) {
                if (failed) failedAt = SystemClock.elapsedRealtime()
                if (performer === me) performer = null
                if (this.choir === choir) this.choir = null
            }
        }
    }

    /**
     * Stops, and is not to be asked for more: a hand that goes on turning a
     * planet through a call asks sixty times a second, and each time would
     * have it begin again until it next heard there was one. Whoever comes
     * after it asks first, as everybody does — see [sing].
     */
    private fun giveWay(choir: SkyChoir) {
        synchronized(lock) { if (this.choir === choir) this.choir = null }
        choir.hush()
    }

    /** Leaves, unless it has been asked for something this very moment. */
    private fun goesHome(choir: SkyChoir): Boolean = synchronized(lock) {
        if (!choir.over) return false
        if (this.choir === choir) this.choir = null
        true
    }

    companion object {

        /** How much is worked out at a time: a two-hundredth of a second, more or less. */
        private const val PIECE_FRAMES = 256
        private const val BYTES_A_FRAME = 4
        private const val ORDINARY_RATE = 48_000

        /** How often it is asked whether something else is to be heard, before it begins. */
        private const val ASKS_EVERY_MS = 100L

        /** And how long a phone that could not give a track is left alone. */
        private const val TRIES_AGAIN_MS = 1_000L

        private const val SAMPLE_MS = 900L

        /**
         * A track with a twentieth of a second in hand, or as little as the phone
         * will do with, and room for more: what is in hand is how long after the
         * finger the note comes.
         */
        private fun trackFor(rate: Int): AudioTrack {
            val least = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(least, rate / 5 * BYTES_A_FRAME))
                .apply { if (Build.VERSION.SDK_INT >= 26) setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY) }
                .build()
            track.setBufferSizeInFrames(rate / 20)
            return track
        }

        @Volatile
        private var practised = false

        /**
         * Sings to itself, unheard, out of the way of everything, once: a
         * phone reads what it has just been given a word at a time until it
         * has seen it often enough to have learnt it, and the first notes
         * anybody touched came out of that in pieces — a second of sound
         * takes more than one to read. By the time a finger gets to a planet
         * it knows the part.
         */
        fun practise() {
            if (practised) return
            practised = true
            thread(name = "planets-practise", priority = Thread.MIN_PRIORITY) {
                val choir = SkyChoir(ORDINARY_RATE)
                val song = SkySong()
                val piece = ShortArray(2 * PIECE_FRAMES)
                var day = 2_451_545.0
                for (k in 0 until PRACTICE_PIECES) {
                    choir.sing(song.at(day, k * 16L, k / 60 % KeplerOrgan.PIPES))
                    choir.fill(piece, PIECE_FRAMES, 1f)
                    day += 0.7
                }
            }
        }

        /** How much of it: a second and a half of sound. */
        private const val PRACTICE_PIECES = 280
    }
}
