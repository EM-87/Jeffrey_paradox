package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The organ the planets sing on: six pipes, one more for the Moon, and the
 * church they stand in, worked out a few thousandths of a second at a time.
 *
 * It is the page's organ (`regalos/pregunta-de-kepler`), which had been
 * listened to and liked before there was one here, so what it has to sound
 * like is known: the same waves, as loud against one another, in the same
 * places from left to right, and nearly the same echo — see
 * [KeplerOrganTest], where the two are measured side by side. The browser
 * made that one out of parts it has and a phone has not, the church above
 * all: there it is three seconds of noise that every sample is multiplied
 * into, and here sixteen echoes that feed one another.
 *
 * No tremolo and no two pipes to a voice, against all custom, and for the
 * reason the page had: six notes in tune stand still, and six nearly so beat,
 * and the whole of it is hearing the one turn into the other.
 *
 * Nothing of Android in it, nor of this app's but the notes, for it to be of
 * use to another. For one thread at a time: whoever fills with it asks of it.
 */
class KeplerOrgan(private val rate: Int, private val echo: Float = WET) {

    /**
     * A pipe: how its overtones fall off — the one k times as high is one
     * over k to the [fall] — how many there are, how [loud] its first is,
     * where it stands, from −1 on the left to 1, and how many octaves [up] it
     * plays from where the notes themselves are.
     */
    private class Pipe(val fall: Double, val many: Int, val loud: Float, pan: Double, val up: Int) {
        val left = cos((pan + 1) * PI / 4).toFloat()
        val right = sin((pan + 1) * PI / 4).toFloat()
        val wave: FloatArray by lazy { waveOf(this) }
    }

    companion object {

        /** One to a planet, as [KeplerVoices] counts them, and the Moon's. */
        const val PIPES = KeplerVoices.MOON + 1

        private val RANK = arrayOf(
            Pipe(0.72, 18, 0.0514f, -0.5, 3),
            Pipe(0.8, 16, 0.0572f, 0.45, 2),
            Pipe(1.0, 12, 0.0867f, -0.25, 0),
            Pipe(1.25, 9, 0.1220f, 0.2, 0),
            Pipe(1.5, 7, 0.1065f, -0.1, 0),
            Pipe(1.7, 5, 0.0780f, 0.1, -1),
            // The Moon's is Venus's over again, in the middle.
            Pipe(1.5, 7, 0.1065f, 0.0, 0)
        )

        private const val MIDDLE_DO_HZ = 261.6256

        /**
         * What pitch a note is heard at on a pipe: thirty-one octaves over
         * the note of a planet's own turning, more or less, for the Earth's
         * — the notes are of radians a day and these are turns a second —
         * with Saturn and Jupiter brought up and Mercury down for the six to
         * be in the range of a choir, 98 hertz to 1290.
         */
        fun hertz(pipe: Int, cents: Double): Double =
            MIDDLE_DO_HZ * 2.0.pow((cents - KeplerVoices.DO + 8400) / 1200 + RANK[pipe].up)

        /** How many samples one turn of a wave is kept in, and the shifts that go with it. */
        private const val WAVE_BITS = 11
        private const val WAVE = 1 shl WAVE_BITS
        private const val TO_PLACE = 32 - WAVE_BITS
        private const val WITHIN = (1 shl TO_PLACE) - 1
        private const val OF_ONE = 1f / (1 shl TO_PLACE)

        /**
         * One turn of a pipe's wave. Each overtone starts further round than
         * the one before, by the square of its number, so that they never all
         * come to the top together: the page's do, and the wave of the lowest
         * stands nearly three times as high as it is loud. Here, not twice.
         * What is heard is how high each is and not where it starts, and the
         * room there is goes on being loud and not on being tall.
         */
        private fun waveOf(p: Pipe): FloatArray {
            val w = DoubleArray(WAVE)
            for (k in 1..p.many) {
                val high = k.toDouble().pow(-p.fall)
                val from = PI * ROUND * k * k
                for (i in 0 until WAVE) w[i] += high * sin(2 * PI * k * i / WAVE + from)
            }
            return FloatArray(WAVE + 1) { w[it % WAVE].toFloat() }
        }

        /** Of how much further round: tried by thousandths, and this is the least tall for all of them. */
        private const val ROUND = 0.386

        /** How many samples it does at a time: what it is asked for is looked at once in each. */
        const val BLOCK = 32

        /** How loud it is, all of it: for the six together to come to a fifth of what there is room for, and their peaks to fit. */
        private const val LOUD = 1.6f

        /** How long a pipe takes to go to a note it is asked for, in seconds, twice over: the sky is drawn sixty times in one, and this is what makes a line of that. */
        private const val GLIDE_S = 0.014

        /** And to open or to close. */
        private const val OPEN_S = 0.08

        /** How long the lamp takes to come up. */
        private const val LAMP_S = 0.35

        /** The cut of the filter over all the pipes, in hertz, with the lamp out, and with it lit. */
        private const val DARK_HZ = 2600.0
        private const val LIT_HZ = 7500.0

        /** What goes straight out, and what comes back from the church; and close by, how much of that, and how long it takes to be the one or the other. */
        private const val DRY = 0.8f
        private const val WET = 1.08f
        private const val CLOSE = 0.33f
        private const val COMES_CLOSE_S = 0.12

        /** Where it starts to hold back, and how long it takes to let go again. */
        private const val CEILING = 0.8f
        private const val LETS_GO_S = 0.25

        /** And for all there is of it, the church as well, to be gone when it has to be. */
        private const val GONE_S = 0.04

        /** What nobody hears: a sixteen-bit sound's own last step but one. */
        private const val NOTHING = 6e-5f
    }

    private val at = IntArray(PIPES)
    private val asked = DoubleArray(PIPES)
    private val chasing = DoubleArray(PIPES)
    private val note = DoubleArray(PIPES)
    private val wide = FloatArray(PIPES)
    private val open = FloatArray(PIPES)

    private var lampAsked = 0.0
    private var lamp = 0.0
    private var level = 0f
    private var levelAsked = 0f
    private var levelShare = 0f

    private val left = FloatArray(BLOCK)
    private val right = FloatArray(BLOCK)
    private val filter = DoubleArray(5)
    private var l1 = 0.0
    private var l2 = 0.0
    private var r1 = 0.0
    private var r2 = 0.0
    private val church = Church(rate)
    private var nearAsked = 0f
    private var near = 0f
    private var held = 0f
    private var there = 1f
    private var staying = 1f

    /** Whether there is anything to be heard: nobody has asked for anything, or it has died away. */
    var silent = true
        private set

    private var quiet = 0

    private fun share(seconds: Double): Double = 1 - exp(-BLOCK / (rate * seconds))

    private val glide = share(GLIDE_S)
    private val opening = share(OPEN_S).toFloat()
    private val lighting = share(LAMP_S)
    private val comingClose = share(COMES_CLOSE_S).toFloat()
    private val lettingGo = (1 - exp(-1 / (rate * LETS_GO_S))).toFloat()
    private val leaving = (1 - exp(-1 / (rate * GONE_S))).toFloat()

    /**
     * Asks a note of each pipe, in cents, and how far open each is to be,
     * from nought to one and what there is over it; and how bright they are
     * all to sound, from nought to one, or under nought for far off. From
     * silence they start on those notes; from others they slide.
     */
    fun sing(cents: DoubleArray, wideOpen: FloatArray, bright: Float) {
        for (i in 0 until PIPES) {
            asked[i] = cents[i]
            wide[i] = wideOpen[i]
            // One that was shut has nothing to slide from.
            if (silent || open[i] < 0.001f) {
                chasing[i] = cents[i]
                note[i] = cents[i]
            }
            if (silent) open[i] = wideOpen[i]
        }
        lampAsked = bright.toDouble()
        if (silent) lamp = lampAsked
    }

    /** Whether it is to sound [by] whoever listens, in a room, or at the far end of a church, which is where it begins. */
    fun closeBy(by: Boolean) {
        nearAsked = if (by) 1f else 0f
        if (silent) near = nearAsked
    }

    /** Asks for the whole of it to come to [to], one for all it has, with [seconds] for a step of e. */
    fun swell(to: Float, seconds: Double) {
        levelAsked = to * LOUD
        levelShare = share(seconds).toFloat()
        if (to > 0f) {
            silent = false
            quiet = 0
            staying = 1f
        }
    }

    /** All of it to be gone, and what the church is still saying with it, as fast as it can be without a knock. */
    fun stop() {
        if (!silent) staying = 0f
    }

    /**
     * The next [frames] of it into [out], left and right by turns, [volume]
     * times as loud: a whole number of [BLOCK]s of them.
     */
    fun fill(out: ShortArray, frames: Int, volume: Float) {
        var o = 0
        var n = 0
        while (n < frames) {
            if (silent) {
                out.fill(0, o, 2 * frames)
                return
            }
            block(out, o, volume)
            o += 2 * BLOCK
            n += BLOCK
        }
    }

    private fun block(out: ShortArray, from: Int, volume: Float) {
        left.fill(0f)
        right.fill(0f)
        for (i in 0 until PIPES) {
            val opened = open[i]
            open[i] += (wide[i] - opened) * opening
            chasing[i] += (asked[i] - chasing[i]) * glide
            note[i] += (chasing[i] - note[i]) * glide
            if (opened < 1e-4f && wide[i] <= 0f) {
                open[i] = 0f
                continue
            }
            pipe(RANK[i], i, opened, open[i])
        }
        lamp += (lampAsked - lamp) * lighting
        light(DARK_HZ * (LIT_HZ / DARK_HZ).pow(lamp))
        level += (levelAsked - level) * levelShare
        if (near != nearAsked) near = if (abs(nearAsked - near) < 1e-3f) nearAsked else near + (nearAsked - near) * comingClose
        church.size(near)
        out(out, from, volume)
        // What is left of it, once it has been told to stop.
        if (levelAsked == 0f && level < 1e-4f) level = 0f
    }

    /**
     * One pipe's share of a block: from one loudness to the next, evenly,
     * and all of it on one pitch. There are fourteen hundred blocks to a
     * second, and the next is a fiftieth of a semitone off in the fastest
     * slide there is.
     */
    private fun pipe(p: Pipe, i: Int, opened: Float, opens: Float) {
        val wave = p.wave
        val pace = (hertz(i, note[i]) / rate * 4294967296.0).toLong().toInt()
        val louder = (opens - opened) * p.loud / BLOCK
        var place = at[i]
        var high = opened * p.loud
        for (k in 0 until BLOCK) {
            val j = place ushr TO_PLACE
            val a = wave[j]
            val v = (a + (wave[j + 1] - a) * ((place and WITHIN) * OF_ONE)) * high
            left[k] += v * p.left
            right[k] += v * p.right
            place += pace
            high += louder
        }
        at[i] = place
    }

    /** The filter over all of them: the usual one of two poles, open to [hz]. */
    private fun light(hz: Double) {
        val w = 2 * PI * hz.coerceAtMost(rate * 0.45) / rate
        val c = cos(w)
        val a = sin(w) / (2 * 1.047)
        val whole = 1 + a
        filter[0] = (1 - c) / 2 / whole
        filter[1] = (1 - c) / whole
        filter[2] = filter[0]
        filter[3] = -2 * c / whole
        filter[4] = (1 - a) / whole
    }

    private fun out(out: ShortArray, from: Int, volume: Float) {
        val b0 = filter[0]
        val b1 = filter[1]
        val a1 = filter[3]
        val a2 = filter[4]
        val echo = echo * (1 + (CLOSE - 1) * near)
        var top = 0f
        for (k in 0 until BLOCK) {
            val x = (left[k] * level).toDouble()
            val y = (right[k] * level).toDouble()
            val l = b0 * x + l1
            l1 = b1 * x - a1 * l + l2
            l2 = b0 * x - a2 * l
            val r = b0 * y + r1
            r1 = b1 * y - a1 * r + r2
            r2 = b0 * y - a2 * r
            church.hear(((l + r) * 0.5).toFloat())
            var u = l.toFloat() * DRY + church.left * echo
            var v = r.toFloat() * DRY + church.right * echo
            // Held back from the ceiling: down at once and up again slowly.
            val high = maxOf(abs(u), abs(v))
            held = if (high > held) high else held + (high - held) * lettingGo
            if (held > CEILING) {
                val less = CEILING / held
                u *= less
                v *= less
            }
            there += (staying - there) * leaving
            u *= there
            v *= there
            if (high * there > top) top = high * there
            out[from + 2 * k] = (u * volume * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            out[from + 2 * k + 1] = (v * volume * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        // A tenth of a second of next to nothing, with nothing asked for, is the end of it.
        quiet = if (top < NOTHING && (levelAsked == 0f || staying == 0f)) quiet + BLOCK else 0
        if (quiet > rate / 10) rest()
    }

    /** Silence at once, and nothing left over for the next time. */
    fun rest() {
        silent = true
        quiet = 0
        level = 0f
        levelAsked = 0f
        held = 0f
        there = 1f
        staying = 1f
        l1 = 0.0
        l2 = 0.0
        r1 = 0.0
        r2 = 0.0
        open.fill(0f)
        church.empty()
    }

    /**
     * The church: sixteen echoes, between a twenty-ninth and an eighth of a
     * second long and no two a multiple of a third, each of which hears what
     * the sixteen say, mixed. What goes in comes back for three seconds, the
     * high of it for half as long, as it does off stone and people; or, made
     * a room of, for less than one.
     */
    private class Church(rate: Int) {

        private companion object {
            const val ECHOES = 16

            /** Prime numbers, each a little under a tenth longer than the one before; samples, at 44 100 to the second. */
            val LONG = intArrayOf(1499, 1627, 1777, 1931, 2089, 2273, 2473, 2687, 2917, 3169, 3449, 3739, 4073, 4423, 4813, 5231)

            /** How long it takes to go down sixty decibels: the low of it, and what is over a few thousand hertz. */
            const val LOW_S = 3.2
            const val HIGH_S = 1.5

            /** And in the room. */
            const val ROOM_LOW_S = 0.8
            const val ROOM_HIGH_S = 0.45
        }

        private val long = IntArray(ECHOES) { (LONG[it].toLong() * rate / 44100).toInt() }
        private val said = Array(ECHOES) { FloatArray(long[it]) }
        private val at = IntArray(ECHOES)
        private val keeps = FloatArray(ECHOES)
        private val dulls = FloatArray(ECHOES)
        private val far = List(ECHOES) { losses(it, rate, LOW_S, HIGH_S) }
        private val close = List(ECHOES) { losses(it, rate, ROOM_LOW_S, ROOM_HIGH_S) }
        private var sized = Float.NaN
        private val dull = FloatArray(ECHOES)
        private val now = FloatArray(ECHOES)

        var left = 0f
            private set
        var right = 0f
            private set

        init {
            size(0f)
        }

        /**
         * What is left of the [i]th echo after one time round, for sixty
         * decibels to take [lowS] seconds low down and [highS] high up: the
         * first is the whole of it, and the second what the filter leaves
         * of the top of what there is.
         */
        private fun losses(i: Int, rate: Int, lowS: Double, highS: Double): Pair<Float, Float> {
            val low = 10.0.pow(-3.0 * long[i] / (rate * lowS))
            val high = 10.0.pow(-3.0 * long[i] / (rate * highS))
            return low.toFloat() to dulling(high / low, 2 * PI * 4000.0 / rate).toFloat()
        }

        /** From the church, at nought, to the room, at one. */
        fun size(near: Float) {
            if (near == sized) return
            sized = near
            for (i in 0 until ECHOES) {
                keeps[i] = far[i].first + (close[i].first - far[i].first) * near
                dulls[i] = far[i].second + (close[i].second - far[i].second) * near
            }
        }

        /** The share of a filter of one pole that leaves [less] of what turns at [w]. */
        private fun dulling(less: Double, w: Double): Double {
            // |a / (1 − (1 − a) e^{−iw})|² = less², for a.
            val g = less * less
            val c = 2 * (1 - cos(w))
            // a² (1 − g) + a g c − g c = 0
            val p = 1 - g
            val q = g * c
            return (-q + sqrt(q * q + 4 * p * q)) / (2 * p)
        }

        fun hear(x: Float) {
            var l = 0f
            var r = 0f
            for (i in 0 until ECHOES) {
                val back = said[i][at[i]]
                dull[i] += (back - dull[i]) * dulls[i]
                val v = dull[i] * keeps[i]
                now[i] = v
                l += if (i and 1 == 0) v else -v
                r += if (i and 2 == 0) v else -v
            }
            left = l * 0.25f
            right = r * 0.25f
            mix()
            for (i in 0 until ECHOES) {
                said[i][at[i]] = now[i] + (if (i and 4 == 0) x else -x) * 0.25f
                if (++at[i] == long[i]) at[i] = 0
            }
        }

        /** Each of them a sum of the sixteen, one way or the other, that neither adds to them nor takes away: Hadamard's. */
        private fun mix() {
            var half = 1
            while (half < ECHOES) {
                var i = 0
                while (i < ECHOES) {
                    for (j in i until i + half) {
                        val a = now[j]
                        val b = now[j + half]
                        now[j] = a + b
                        now[j + half] = a - b
                    }
                    i += 2 * half
                }
                half *= 2
            }
            for (i in 0 until ECHOES) now[i] *= 0.25f
        }

        fun empty() {
            for (i in 0 until ECHOES) {
                said[i].fill(0f)
                dull[i] = 0f
            }
            left = 0f
            right = 0f
        }
    }
}
