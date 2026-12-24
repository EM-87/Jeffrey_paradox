package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * What there is to paint of the last night of a year — see [NewYear]: a
 * grape, the ball of the Puerta del Sol, and what is said.
 *
 * The grape is the one there is on every plate in Spain that night: white,
 * which is to say between green and yellow, from the valley of the
 * Vinalopó, where they are grown inside a paper bag so that they keep
 * until December; and a little longer than it is wide. The light goes into
 * it by the upper left, as on everything else on this dial, and comes out
 * by the other side: a grape is brightest where the light leaves it.
 *
 * Each is painted once, a unit across, and laid where it is wanted.
 */
class NewYearArt {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val oval = RectF()
    private val stalk = Path()

    /** What the exhibit leaves of the dial at night, on what is painted over it; or null, that is all. */
    var through: android.graphics.ColorFilter? = null
        set(value) {
            if (field === value) return
            field = value
            fill.colorFilter = value
            line.colorFilter = value
        }

    /** What the night leaves of a colour, on everything painted here. */
    private var night = false
    private var shades: Shades? = null

    private class Shades(private val dimmed: Boolean) {
        private fun c(colour: Int) = if (dimmed) ClockThemes.dimColour(colour) else colour

        val shadow = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(Color.argb(105, 0, 0, 0), Color.argb(58, 0, 0, 0), 0),
            floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        val flesh = RadialGradient(
            0.36f, 0.46f, 1.66f,
            intArrayOf(c(0xFFFBFCD2.toInt()), c(0xFFE9EFA0.toInt()), c(0xFFC9D769.toInt()), c(0xFF97AE45.toInt()), c(0xFF6F8A2E.toInt())),
            floatArrayOf(0f, 0.28f, 0.60f, 0.88f, 1f), Shader.TileMode.CLAMP
        )
        val sheen = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(c(0xF2FFFFFF.toInt()), c(0x66FFFFFF), c(0x00FFFFFF)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        val gold = RadialGradient(
            -0.34f, -0.40f, 1.55f,
            intArrayOf(c(0xFFFFFBE0.toInt()), c(0xFFF8DC7C.toInt()), c(0xFFD9A63A.toInt()), c(0xFF8E5F16.toInt()), c(0xFF5A3A0C.toInt())),
            floatArrayOf(0f, 0.24f, 0.55f, 0.86f, 1f), Shader.TileMode.CLAMP
        )
        val edge = c(0xFF50651F.toInt())
        val seed = c(0x22707A20)
        val wood = c(0xFF7A6A35.toInt())
        val band = c(0x8C5A3A0C.toInt())
    }

    private fun shades(dimmed: Boolean): Shades =
        shades?.takeIf { night == dimmed } ?: Shades(dimmed).also {
            night = dimmed
            shades = it
        }

    /**
     * A grape at ([x], [y]), [radius] across its waist, with its stalk
     * towards [stalkDeg], clockwise from up; as much of it as [seen] says:
     * it comes up like a bubble and goes down in one bite.
     */
    fun grape(canvas: Canvas, x: Float, y: Float, radius: Float, stalkDeg: Float, seen: Float, dimmed: Boolean) {
        if (seen <= 0f || radius <= 0f) return
        val on = shades(dimmed)
        val size = radius * swell(seen)
        val alpha = (255 * (seen * 2.5f).coerceAtMost(1f)).toInt()
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(size, size)
        // What it keeps the light from.
        fill.shader = on.shadow
        fill.alpha = alpha
        canvas.save()
        canvas.translate(0.16f, 0.22f)
        canvas.scale(1.22f, 1.26f)
        canvas.drawCircle(0f, 0f, 1f, fill)
        canvas.restore()
        // Longer the way it hangs.
        canvas.save()
        canvas.rotate(stalkDeg)
        line.color = on.wood
        line.alpha = alpha
        line.strokeWidth = 0.13f
        stalk.rewind()
        stalk.moveTo(0f, -LONG + 0.06f)
        stalk.quadTo(0.03f, -LONG - 0.14f, 0.16f, -LONG - 0.26f)
        canvas.drawPath(stalk, line)
        oval.set(-1f, -LONG, 1f, LONG)
        // The light is turned back to where it comes from: it is the grape that is turned.
        fill.shader = on.flesh.also { it.setLocalMatrix(turned(-stalkDeg)) }
        fill.alpha = alpha
        canvas.drawOval(oval, fill)
        fill.shader = null
        // The two pips, through it.
        fill.color = on.seed
        fill.alpha = Color.alpha(on.seed) * alpha / 255
        oval.set(-0.30f, -0.34f, -0.06f, 0.24f)
        canvas.drawOval(oval, fill)
        oval.set(0.08f, -0.26f, 0.32f, 0.32f)
        canvas.drawOval(oval, fill)
        line.color = on.edge
        line.alpha = 120 * alpha / 255
        line.strokeWidth = 0.045f
        oval.set(-0.978f, -LONG + 0.022f, 0.978f, LONG - 0.022f)
        canvas.drawOval(oval, line)
        canvas.restore()
        // The window it is standing at, in its skin; and the bloom round it.
        shine(canvas, on, -0.40f, -0.46f, 0.52f, 0.36f, alpha * 5 / 10)
        shine(canvas, on, -0.42f, -0.50f, 0.24f, 0.15f, alpha)
        canvas.restore()
    }

    /** The ball, [radius] across, at ([x], [y]). */
    fun ball(canvas: Canvas, x: Float, y: Float, radius: Float, seen: Float, dimmed: Boolean) {
        if (seen <= 0f || radius <= 0f) return
        val on = shades(dimmed)
        val alpha = (255 * seen).toInt()
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        fill.shader = on.shadow
        fill.alpha = alpha
        canvas.drawCircle(0.14f, 0.20f, 1.24f, fill)
        fill.shader = on.gold
        fill.alpha = alpha
        canvas.drawCircle(0f, 0f, 1f, fill)
        fill.shader = null
        // Its band, as it is seen from the square: from under it.
        line.color = on.band
        line.alpha = Color.alpha(on.band) * alpha / 255
        line.strokeWidth = 0.11f
        oval.set(-0.96f, -0.30f, 0.96f, 0.14f)
        canvas.drawArc(oval, 180f, 180f, false, line)
        shine(canvas, on, -0.38f, -0.48f, 0.34f, 0.24f, alpha)
        canvas.restore()
    }

    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    /**
     * What is said, in gold, about ([x], [y]) and no wider than [most]:
     * lighter on a dark face than on a pale one, where gold is not read.
     */
    fun say(
        canvas: Canvas, text: String, x: Float, y: Float, size: Float, most: Float, seen: Float,
        pale: Boolean, dimmed: Boolean
    ) {
        if (seen <= 0f || size <= 0f) return
        words.textSize = size
        val wide = words.measureText(text)
        if (wide > most) words.textSize = size * most / wide
        val gold = if (pale) 0xFF8A5E0C.toInt() else 0xFFF0CB62.toInt()
        words.color = if (dimmed) ClockThemes.dimColour(gold) else gold
        words.alpha = (255 * seen).toInt()
        canvas.drawText(text, x, y - (words.ascent() + words.descent()) / 2f, words)
    }

    private fun shine(canvas: Canvas, on: Shades, x: Float, y: Float, wide: Float, high: Float, alpha: Int) {
        fill.shader = on.sheen
        fill.alpha = alpha
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(-42f)
        canvas.scale(wide, high)
        canvas.drawCircle(0f, 0f, 1f, fill)
        canvas.restore()
        fill.shader = null
    }

    private val turn = android.graphics.Matrix()

    private fun turned(degrees: Float) = turn.apply { setRotate(degrees) }

    companion object {
        /** [words] as they are said, of the year that begins. */
        fun said(context: Context, words: NewYear.Words, year: Int): String = when (words) {
            NewYear.Words.QUARTERS -> context.getString(R.string.new_year_quarters)
            NewYear.Words.HAPPY -> context.getString(R.string.new_year_happy, year.toString())
        }

        /** How much longer than it is wide a grape is. */
        const val LONG = 1.10f

        /** From nought to one with a little over it on the way, as a bubble comes up. */
        internal fun swell(t: Float): Float {
            val u = t.coerceIn(0f, 1f) - 1f
            return 1f + 2.4f * u * u * u + 1.4f * u * u
        }
    }
}
