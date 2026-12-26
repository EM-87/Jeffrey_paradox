package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * What one of the two particles of [ElectronClock] has been doing, as a well:
 * its rim is now, and its past goes down inside it, as far down as it is old.
 *
 * It is worked out as a strip — round the ring one way, down the well the
 * other — and the strip is laid round by the phone's graphics, which is what
 * makes it as fine as the glass at a couple of milliseconds a frame.
 *
 * [deepMs] is how long ago what is half way down was.
 */
abstract class ElectronWell(protected val ring: QuantumRing, private val deepMs: Double, private val ink: IntArray) {

    private var strip: Bitmap? = null
    private var pixels = IntArray(0)
    private var mesh = FloatArray(0)
    private val laid = Paint(Paint.FILTER_BITMAP_FLAG)
    private var rim = 0f
    private var foot = 0f

    /** Lines of the strip: one to a point of the glass, from the rim down. */
    protected var rows = 0
        private set

    /** Between the circles [rim] and [foot], in pixels, round the middle at ([x], [y]). */
    fun fit(x: Float, y: Float, rim: Float, foot: Float) {
        this.rim = rim
        this.foot = foot
        rows = ceil(rim - foot).toInt().coerceAtLeast(2)
        strip = Bitmap.createBitmap(WIDE, rows, Bitmap.Config.ARGB_8888)
        pixels = IntArray(WIDE * rows) { ink[0] }
        mesh = FloatArray((ACROSS + 1) * (DOWN + 1) * 2)
        var at = 0
        for (j in 0..DOWN) {
            val r = rim + (foot - rim) * j / DOWN
            for (i in 0..ACROSS) {
                // The strip has the twelve at both ends, and half a point to spare.
                val a = 2 * PI * (i.toDouble() / ACROSS * WIDE - 0.5) / QuantumRing.SIZE
                mesh[at++] = x + r * sin(a).toFloat()
                mesh[at++] = y - r * cos(a).toFloat()
            }
        }
        fitted()
    }

    /** How long ago the top of line [row] of the strip was. A well with no foot has none: what is nearest its middle is for ever ago. */
    protected fun ageAt(row: Int): Double = deepMs * (rim / max(rim + (foot - rim) * row / rows, rim * LEAST) - 1)

    protected abstract fun fitted()

    /** Nothing of its past is known any more: the clock has jumped, or been set right. */
    abstract fun forget()

    /**
     * Works out what is to be known at [now], for no longer than [untilNs] of
     * the processor's clock but for what has just been. True while there is
     * some of its past still to be worked out.
     */
    abstract fun follow(now: Double, untilNs: Long): Boolean

    /** A line of the strip, of so many times the likelihood it would have if it were anywhere. */
    protected inline fun line(row: Int, likely: (Int) -> Float) {
        val to = row * WIDE
        for (u in 0 until QuantumRing.SIZE) put(to + u, likely(u))
        put(to + QuantumRing.SIZE, likely(0))
    }

    @PublishedApi
    internal fun put(at: Int, likely: Float) {
        val tone = (likely * TONES_A_ONE).toInt()
        pixels[at] = ink[TONES[if (tone < 0) 0 else if (tone >= TONES.size) TONES.size - 1 else tone]]
    }

    fun draw(canvas: Canvas) {
        val strip = strip ?: return
        strip.setPixels(pixels, 0, WIDE, 0, 0, WIDE, rows)
        canvas.drawBitmapMesh(strip, ACROSS, DOWN, mesh, 0, null, 0, laid)
    }

    companion object {
        const val WIDE = QuantumRing.SIZE + 1
        private const val ACROSS = 128
        private const val DOWN = 12
        private const val LEAST = 0.06f

        /** How light a likelihood is, of two hundred and fifty-five, and how finely one is told from the next. */
        private const val TONES_A_ONE = 128f
        private val TONES = IntArray(2048) { (255 * (1 - exp(-(it / TONES_A_ONE / 3.2).pow(1.1)))).toInt().coerceIn(0, 255) }

        /** The colours of a well: how light it is, and the colour that is. */
        fun ink(vararg stops: Pair<Float, Int>): IntArray = IntArray(256) { i ->
            val v = i / 255f
            val j = stops.indexOfLast { it.first <= v }.coerceIn(0, stops.size - 2)
            val (from, a) = stops[j]
            val (to, b) = stops[j + 1]
            val f = ((v - from) / (to - from)).coerceIn(0f, 1f)
            fun part(shift: Int) = ((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * f).toInt() shl shift
            0xFF000000.toInt() or part(16) or part(8) or part(0)
        }
    }
}

/**
 * The electron's: it goes down as it is looked at, twenty points a second, and
 * so all of it is painted afresh in every frame. What it is painted from is
 * kept, a line for each sixtieth of a second, and each as the sum of all
 * before it: any stretch of time is then two lines and a subtraction. In whole
 * numbers, which go round past the last one there is and are none the worse.
 */
class MinuteWell(ring: QuantumRing, deepMs: Double, ink: IntArray) : ElectronWell(ring, deepMs, ink) {

    private var kept = 0
    private var sums = IntArray(0)
    private var newest = 0L
    private var oldest = 1L
    private val worked = FloatArray(QuantumRing.SIZE)

    override fun fitted() {
        kept = ceil(ageAt(rows) / LINE_MS).toInt() + 4
        sums = IntArray(kept * QuantumRing.SIZE)
        forget()
    }

    override fun forget() {
        newest = 0
        oldest = 1
    }

    /** What it has been doing since [ms] is not what was thought: somebody looked. */
    fun since(ms: Long) {
        newest = max(minOf(newest, floor(ms / LINE_MS).toLong() - 1), oldest)
    }

    private fun at(line: Long) = Math.floorMod(line, kept.toLong()).toInt() * QuantumRing.SIZE

    private fun work(line: Long) = ring.odds(line * LINE_MS, LINE_MS, LOOKS, worked)

    override fun follow(now: Double, untilNs: Long): Boolean {
        val head = floor(now / LINE_MS).toLong() + 1
        if (newest < oldest || head < newest || head - newest > kept / 4) {
            newest = head
            oldest = head
            // The sum of all up to here is nought, which is as good as any.
            java.util.Arrays.fill(sums, at(head), at(head) + QuantumRing.SIZE, 0)
        }
        while (newest < head) {
            work(newest + 1)
            val from = at(newest)
            val to = at(newest + 1)
            for (u in 0 until QuantumRing.SIZE) sums[to + u] = sums[from + u] + (worked[u] * ONE).toInt()
            newest++
        }
        val last = newest - kept + 1
        oldest = max(oldest, last)
        while (oldest > last && System.nanoTime() < untilNs) {
            // Backwards: all up to the line before is all up to this one, less this one.
            work(oldest)
            val from = at(oldest)
            val to = at(oldest - 1)
            for (u in 0 until QuantumRing.SIZE) sums[to + u] = sums[from + u] - (worked[u] * ONE).toInt()
            oldest--
        }
        paint(now / LINE_MS)
        return oldest > last
    }

    private fun paint(head: Double) {
        for (row in 0 until rows) {
            // From the end of one line to the end of another, whichever they fall between: the end of line n is at n + 1.
            val a = head - ageAt(row) / LINE_MS - 1
            val b = minOf(head - ageAt(row + 1) / LINE_MS - 1, a - 0.01)
            val a0 = floor(a).toLong()
            val b0 = floor(b).toLong()
            if (b0 < oldest) {
                line(row) { 0f }
                continue
            }
            val fa = (a - a0).toFloat()
            val fb = (b - b0).toFloat()
            val scale = 1 / ONE / (a - b).toFloat()
            val ia = at(a0)
            val ja = at(a0 + 1)
            val ib = at(b0)
            val jb = at(b0 + 1)
            line(row) { u ->
                val base = sums[ib + u]
                val low = sums[ia + u]
                ((low - base) + fa * (sums[ja + u] - low) - fb * (sums[jb + u] - base)) * scale
            }
        }
    }

    private companion object {
        const val LINE_MS = 1000.0 / 60
        const val LOOKS = 3

        /** One, in the whole numbers the sums are kept in. */
        const val ONE = 256f
    }
}

/**
 * The muon's, sixty times slower: each line of it is worked out by itself, and
 * by turns, the one that has the most to go first.
 */
class HourWell(ring: QuantumRing, deepMs: Double, ink: IntArray) : ElectronWell(ring, deepMs, ink) {

    private var workedAt = DoubleArray(0)
    private val worked = FloatArray(QuantumRing.SIZE)

    override fun fitted() {
        workedAt = DoubleArray(rows)
        forget()
    }

    override fun forget() = workedAt.fill(NEVER)

    override fun follow(now: Double, untilNs: Long): Boolean {
        var most: Double
        do {
            most = 0.0
            var next = 0
            for (row in 0 until rows) {
                // By how many points of the glass it has gone down since it was worked out.
                val gone = kotlin.math.abs(now - workedAt[row]) / max(ageAt(row + 1) - ageAt(row), 1.0)
                if (gone > most) { most = gone; next = row }
            }
            if (most < SEEN) return false
            val from = ageAt(next + 1)
            val lasts = from - ageAt(next)
            if (lasts > 0) {
                ring.odds(now - from, lasts, LOOKS, worked)
                line(next) { worked[it] }
            }
            workedAt[next] = now
        } while (System.nanoTime() < untilNs)
        // Left behind by more than a point: it has just been opened, or the page has been away.
        return most > 1
    }

    private companion object {
        const val NEVER = -1e18
        const val LOOKS = 5

        /** Less than this of a point is not to be seen. */
        const val SEEN = 0.2
    }
}
