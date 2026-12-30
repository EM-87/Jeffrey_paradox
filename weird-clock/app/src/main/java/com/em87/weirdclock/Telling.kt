package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.em87.weirdclock.DeepTime.over

/**
 * What there is to tell of a thing the sky has stopped at, in the reader's
 * own words: under it where there is room, and where there is not over it, on
 * the half of it where the thing itself is not — see [DeepSky] and [Blow].
 */
internal class Telling {

    val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    /**
     * The [story], from a line's height under [y] down, with whose work is
     * in it under it, if there is room for all of it above [floor]. Whether
     * there was.
     */
    fun under(canvas: Canvas, cx: Float, y: Float, floor: Float, r: Float, wide: Float, theme: ClockTheme, story: String, credit: String?, a: Float): Boolean {
        body.textSize = r * STORY_SIZE
        val lines = wrapped(story, wide)
        val lineH = body.fontSpacing
        val first = y + lineH * 1.12f
        val last = first + lineH * (lines.size - 1) + if (credit == null) 0f else lineH * CREDIT
        if (last + body.descent() > floor) return false
        body.color = theme.numeral
        body.alpha = (215 * a).toInt()
        for ((n, line) in lines.withIndex()) canvas.drawText(line, cx, first + lineH * n, body)
        credit?.let { small(canvas, it, cx, last, r, wide, theme, a) }
        return true
    }

    /** All of it over the sky, on a plate of its own colour: a [title] and the [time] if nothing else says them. */
    fun over(
        canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, title: String?, time: String?, story: String, credit: String?,
        a: Float, above: Boolean
    ) {
        if (a <= 0f) return
        val wide = r * 1.44f
        title?.let { fit(name, it, r * NAME_SIZE, wide) }
        body.textSize = r * STORY_SIZE
        val lines = wrapped(story, wide)
        val lineH = body.fontSpacing
        val named = if (title == null) 0f else name.fontSpacing
        val tall = named + lineH * (lines.size + (if (time == null) 0f else 1f) + (if (credit == null) 0f else CREDIT)) + r * 0.1f
        val middle = cy + (if (above) -1f else 1f) * (r * 0.86f - tall / 2f).coerceAtMost(r * 0.5f)
        box.set(cx - wide / 2f - r * 0.06f, middle - tall / 2f, cx + wide / 2f + r * 0.06f, middle + tall / 2f)
        plate(canvas, box, r * 0.05f, theme, a)
        var y = box.top + r * 0.05f
        title?.let {
            name.color = theme.numeral
            name.alpha = (255 * a).toInt()
            canvas.drawText(it, cx, y - name.ascent(), name)
            y += named
        }
        body.color = theme.numeral
        body.alpha = (230 * a).toInt()
        y -= body.ascent()
        for (line in listOfNotNull(time) + lines) {
            canvas.drawText(line, cx, y, body)
            y += lineH
        }
        credit?.let { small(canvas, it, cx, y - lineH * (1f - CREDIT), r, wide, theme, a) }
    }

    /** Something of the face behind words that lie on the sky, which may be white. */
    fun plate(canvas: Canvas, box: RectF, round: Float, theme: ClockTheme, a: Float) {
        panel.color = theme.face
        panel.alpha = (222 * a).toInt()
        canvas.drawRoundRect(box, round, round, panel)
    }

    private fun small(canvas: Canvas, text: String, cx: Float, y: Float, r: Float, wide: Float, theme: ClockTheme, a: Float) {
        fit(body, text, r * STORY_SIZE * 0.72f, wide)
        body.color = theme.numeral
        body.alpha = (140 * a).toInt()
        canvas.drawText(text, cx, y, body)
    }

    fun fit(paint: Paint, text: String, size: Float, wide: Float) {
        paint.textSize = size
        paint.textSize *= (wide / paint.measureText(text).coerceAtLeast(1f)).coerceAtMost(1f)
    }

    /** In lines no wider than [wide], kept until it is another text or another width: it is asked for at every frame. */
    private fun wrapped(text: String, wide: Float): List<String> {
        if (text == wrappedText && wide == wrappedTo && body.textSize == wrappedAt) return wrappedLines
        val out = ArrayList<String>()
        var line = ""
        for (word in text.split(' ')) {
            val longer = if (line.isEmpty()) word else "$line $word"
            if (line.isEmpty() || body.measureText(longer) <= wide) line = longer else {
                out += line
                line = word
            }
        }
        out += line
        wrappedText = text
        wrappedTo = wide
        wrappedAt = body.textSize
        wrappedLines = out
        return out
    }

    private var wrappedText = ""
    private var wrappedTo = 0f
    private var wrappedAt = 0f
    private var wrappedLines: List<String> = emptyList()

    companion object {
        /** How long words stay over the sky, where there is no room for them under it: they are in front of it. */
        const val OVER_MS = 13_000.0

        /** How much of them there is over it, [ms] after they came up. */
        fun lingers(ms: Double): Float = (1.0 - over(ms, OVER_MS, OVER_MS + 1_000.0)).toFloat()

        /** How tall each is written, in radii of the dial; and the last line, in lines. */
        const val NAME_SIZE = 0.085f
        const val STORY_SIZE = 0.074f
        private const val CREDIT = 1.05f
    }
}
