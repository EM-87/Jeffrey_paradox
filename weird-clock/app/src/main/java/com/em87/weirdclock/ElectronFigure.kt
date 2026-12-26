package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The pictures that go with the explanation of [ElectronClockView]: where the
 * electron is at a few seconds of a minute, the hands of its waves, and the
 * sixty seconds by how many places it is in.
 *
 * None of them moves. What is on them is what the equation gives for that
 * second, as it is on the clock.
 */
class ElectronFigure @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    enum class Shows {
        /** Four dials, at four seconds of twenty past ten. */
        SECONDS,

        /** One dial, and the first thirty of the electron's waves, each with its hand: at [second]. */
        HANDS,

        /** The sixty seconds, fuller the more places it is in. */
        PRIMES
    }

    var shows = Shows.SECONDS
        set(value) { field = value; requestLayout(); invalidate() }

    /** The second of the minute the hands are shown at, nought to sixty. */
    var second = 20
        set(value) { field = value.coerceIn(0, 60); invalidate() }

    private val dp = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val box = RectF()

    /** The electron of a clock that was set right at ten, and the one that has no field through its ring, whose lights stand still. */
    private val minute = QuantumRing(ElectronClock.MINUTE_MS, 1.0 / 60).apply { put(0, 0, 0.0) }
    private val still = QuantumRing(ElectronClock.MINUTE_MS, 0.0).apply { put(0, 0, 0.0) }
    private val seconds by lazy { MOMENTS.map { minute.places((TWENTY_PAST * 60 + it) * 1000.0) } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wide = MeasureSpec.getSize(widthMeasureSpec)
        val high = when (shows) {
            Shows.SECONDS -> wide / 4f + 26 * dp
            Shows.HANDS -> wide / 10f * HAND_TALL * 3
            Shows.PRIMES -> wide / 12f * 5 + 4 * dp
        }
        setMeasuredDimension(wide, high.toInt())
    }

    override fun onDraw(canvas: Canvas) = when (shows) {
        Shows.SECONDS -> drawSeconds(canvas)
        Shows.HANDS -> drawHands(canvas)
        Shows.PRIMES -> drawPrimes(canvas)
    }

    private fun drawSeconds(canvas: Canvas) {
        val each = width / 4f
        val r = each * 0.34f
        words.textSize = 14 * dp
        words.color = QUIET
        for ((i, places) in seconds.withIndex()) {
            val x = each * (i + 0.5f)
            val y = each * 0.5f
            line.color = LINE
            line.strokeWidth = 1.2f * dp
            canvas.drawCircle(x, y, r, line)
            line.color = ElectronClockView.IVORY
            for (h in 0 until 12) {
                val a = 2 * PI * h / 12
                canvas.drawLine(
                    x + r * 1.17f * sin(a).toFloat(), y - r * 1.17f * cos(a).toFloat(),
                    x + r * 1.27f * sin(a).toFloat(), y - r * 1.27f * cos(a).toFloat(), line
                )
            }
            lights(canvas, places, x, y, r, if (places.size == 1) 6f * dp else 3.4f * dp)
            canvas.drawText(":%02d".format(MOMENTS[i]), x, height - 6 * dp, words)
        }
    }

    private fun lights(canvas: Canvas, places: List<QuantumRing.Place>, x: Float, y: Float, r: Float, size: Float) {
        for (place in places) {
            val a = 2 * PI * place.at
            fill.color = ElectronClockView.ofPhase(place.phase)
            canvas.drawCircle(x + r * sin(a).toFloat(), y - r * cos(a).toFloat(), size, fill)
        }
    }

    private fun drawHands(canvas: Canvas) {
        val each = width / 10f
        val tall = each * HAND_TALL
        val every = ElectronClock.repeats(second % 60).first
        words.textSize = min(each * 0.33f, 12 * dp)
        words.color = QUIET
        for (n in 1..30) {
            val x = each * ((n - 1) % 10 + 0.5f)
            val top = tall * ((n - 1) / 10)
            val y = top + each * 0.5f
            // Every so many of them, all over again: one lot of them on a lighter ground, and the next not.
            if (every < 30 && second % 60 != 0 && (n - 1) / every % 2 == 1) {
                fill.color = GROUND
                canvas.drawRect(x - each / 2, top, x + each / 2, top + tall, fill)
            }
            line.color = LINE
            line.strokeWidth = 1f * dp
            canvas.drawCircle(x, y, each * 0.4f, line)
            val a = 2 * PI * ElectronClock.handAt(n, second) / 60
            line.color = ElectronClockView.ofPhase(-a)
            line.strokeWidth = 2.6f * dp
            canvas.drawLine(x, y, x + each * 0.34f * sin(a).toFloat(), y - each * 0.34f * cos(a).toFloat(), line)
            canvas.drawText((n * n).toString(), x, top + each * 1.28f, words)
        }
    }

    private fun drawPrimes(canvas: Canvas) {
        val each = width / 12f
        words.textSize = min(each * 0.42f, 13 * dp)
        val drop = (words.descent() + words.ascent()) / 2
        for (s in 0 until 60) {
            val x = each * (s % 12)
            val y = each * (s / 12)
            val prime = ElectronClock.prime(s)
            val thirty = ElectronClock.PLACES[s] == 30
            box.set(x + 1.5f * dp, y + 1.5f * dp, x + each - 1.5f * dp, y + each - 1.5f * dp)
            fill.color = GROUND
            canvas.drawRoundRect(box, 4 * dp, 4 * dp, fill)
            fill.color = if (thirty) if (prime) GOLD else EMBER else FULL
            canvas.save()
            canvas.clipRect(box.left, box.bottom - box.height() * ElectronClock.PLACES[s] / 30f, box.right, box.bottom)
            canvas.drawRoundRect(box, 4 * dp, 4 * dp, fill)
            canvas.restore()
            words.color = if (thirty && prime) DARK else if (prime) GOLD else ElectronClockView.IVORY
            canvas.drawText(s.toString(), box.centerX(), box.centerY() - drop, words)
        }
    }

    companion object {
        /** The seconds of the four dials, and the minute they are of. */
        val MOMENTS = intArrayOf(0, 12, 20, 30)
        const val TWENTY_PAST = 20

        private const val HAND_TALL = 1.5f
        private const val QUIET = 0xFFAEB6C8.toInt()
        private const val LINE = 0xFF5C6780.toInt()
        private const val GROUND = 0xFF1D2331.toInt()
        private const val FULL = 0xFF35507A.toInt()
        private const val GOLD = 0xFFE9BE5C.toInt()
        private const val EMBER = 0xFFB9443F.toInt()
        private const val DARK = 0xFF14161E.toInt()
    }
}
