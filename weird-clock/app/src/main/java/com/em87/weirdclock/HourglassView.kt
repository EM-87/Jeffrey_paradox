package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import androidx.core.graphics.ColorUtils
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A small hourglass for the floating countdown bubble: sand proportional to
 * the remaining time in the top bulb, elapsed in the bottom, a falling
 * stream between them and the remaining time printed underneath.
 */
class HourglassView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {

    var totalMs: Long = 1L
        set(value) { field = value.coerceAtLeast(1L); invalidate() }
    var remainingMs: Long = 0L
        set(value) { field = value.coerceAtLeast(0L); invalidate() }
    var theme: ClockTheme = ClockThemes.MIDNIGHT
        set(value) { field = value; invalidate() }

    /** When true the sand stream flickers on its own (the S3 card). */
    var live = false

    /**
     * A screen in a case instead of sand in a glass.
     *
     * The floating countdown was the last hourglass left on a face that
     * has not got one: the card was gone, the button to it was gone, and
     * the thing that floats over other apps went on pouring sand. Same
     * panel, same colours, same drag — a display where the glass was.
     */
    var lcd = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * Whether the time is set in the phone's own type rather than in bars.
     *
     * The bars are an object and the type is a number, and on a widget
     * the size of a stamp the number wins: a seven-bar `8` at forty
     * pixels is a smudge with a hole in it, and the strip underneath is
     * already saying what kind of instrument this is.
     */
    var plain = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val segments = SegmentPainter().apply { weight = 1.64f }

    /**
     * The panel the glass stands on.
     *
     * The theme's own face, not a hardcoded near-black. It was
     * `0xCC10121A` — a dark slab whatever the dial was made of — so the
     * countdown widget stayed night-coloured on a home screen where every
     * other thing this app draws had gone light. The rim and the sand were
     * themed all along, which made it worse rather than better: dark
     * panel, light everything else.
     *
     * Kept a little transparent, as it was, so the wallpaper shows through
     * the corners the way it does on the round widgets.
     */
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bulbPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        backgroundPaint.color = theme.face
        backgroundPaint.alpha = 0xCC
        canvas.drawRoundRect(RectF(0f, 0f, w, h), w * 0.16f, w * 0.16f, backgroundPaint)

        if (lcd) {
            drawScreen(canvas, w, h)
            return
        }

        val glassTop = h * 0.10f
        val glassBottom = h * 0.72f
        val midY = (glassTop + glassBottom) / 2f
        val left = w * 0.18f
        val right = w * 0.82f
        val neckHalf = w * 0.035f
        val cx = w / 2f

        glassPaint.color = theme.rim
        glassPaint.strokeWidth = w * 0.035f
        sandPaint.color = Sand.colour(theme)

        val fraction = (remainingMs.toDouble() / totalMs).coerceIn(0.0, 1.0)
        val bulbHeight = midY - glassTop
        // By volume, and round, as the large one is: a hollow above, that
        // goes down over the neck, and a heap below — see [SandBed]. It was
        // the square root of what was left, which is the level in a glass
        // as thick as a pane, and flat on top both above and below.
        val sand = sandFor(cx - left, neckHalf, bulbHeight)
        val cell = (cx - left) / ACROSS
        val level = (sand.levelOf(sand.total) * cell).toFloat()
        val dip = (sand.dipOf(fraction) * cell).toFloat()
        val heap = (sand.heapOf(1.0 - fraction) * cell).toFloat()
        val slope = SandBed.SLOPE.toFloat()
        // How high the sand still reaches up the glass: as high as it was
        // filled to, until the hollow is as wide as the glass is there.
        val rim = min(level, max(0f, dip + neckHalf * slope) / (1f - slope * (cx - left - neckHalf) / bulbHeight))

        // Top sand: clip to the upper bulb, fill up from the neck.
        bulbPath.reset()
        bulbPath.moveTo(left, glassTop)
        bulbPath.lineTo(right, glassTop)
        bulbPath.lineTo(cx + neckHalf, midY)
        bulbPath.lineTo(cx - neckHalf, midY)
        bulbPath.close()
        canvas.save()
        canvas.clipPath(bulbPath)
        if (fraction > 0.0) {
            canvas.drawRect(left, midY - rim, right, midY, sandPaint)
            // The hollow, and in it its far side.
            val wide = (rim - dip) / slope
            sandPath.reset()
            sandPath.moveTo(cx - wide, midY - rim)
            sandPath.lineTo(cx + wide, midY - rim)
            sandPath.lineTo(cx, midY - dip)
            sandPath.close()
            val bright = sandPaint.color
            sandPaint.color = ColorUtils.blendARGB(bright, Color.BLACK, HOLLOW)
            canvas.drawPath(sandPath, sandPaint)
            sandPaint.color = bright
        }
        canvas.restore()
        canvas.drawPath(bulbPath, glassPaint)

        // Bottom sand: clip to the lower bulb, pile up from the base.
        bulbPath.reset()
        bulbPath.moveTo(cx - neckHalf, midY)
        bulbPath.lineTo(cx + neckHalf, midY)
        bulbPath.lineTo(right, glassBottom)
        bulbPath.lineTo(left, glassBottom)
        bulbPath.close()
        canvas.save()
        canvas.clipPath(bulbPath)
        sandPath.reset()
        sandPath.moveTo(cx - heap / slope, glassBottom)
        sandPath.lineTo(cx, glassBottom - heap)
        sandPath.lineTo(cx + heap / slope, glassBottom)
        sandPath.close()
        canvas.drawPath(sandPath, sandPaint)
        canvas.restore()
        canvas.drawPath(bulbPath, glassPaint)

        // Falling stream, flickering slightly.
        if (remainingMs > 0L) {
            sandPaint.alpha = if (SystemClock.uptimeMillis() / 250L % 2L == 0L) 255 else 170
            canvas.drawRect(
                cx - w * 0.012f, midY,
                cx + w * 0.012f, glassBottom - heap,
                sandPaint
            )
            sandPaint.alpha = 255
        }

        // Frame caps.
        framePaint.color = theme.tick
        canvas.drawRoundRect(
            RectF(left - w * 0.06f, glassTop - h * 0.045f, right + w * 0.06f, glassTop),
            w * 0.03f, w * 0.03f, framePaint
        )
        canvas.drawRoundRect(
            RectF(left - w * 0.06f, glassBottom, right + w * 0.06f, glassBottom + h * 0.045f),
            w * 0.03f, w * 0.03f, framePaint
        )

        // Remaining time.
        textPaint.color = theme.tick
        textPaint.textSize = h * 0.14f
        canvas.drawText(label(), cx, h * 0.93f, textPaint)

        if (live && remainingMs > 0L) postInvalidateDelayed(250L)
    }

    /** The sand of a glass this shape, to ask how high so much of it stands. */
    private fun sandFor(bulbHalf: Float, neckHalf: Float, bulbHeight: Float): SandBed {
        val shape = floatArrayOf(bulbHalf, neckHalf, bulbHeight)
        sand?.let { if (shape.contentEquals(sandShape)) return it }
        val cell = bulbHalf / ACROSS
        val tall = (bulbHeight / cell).roundToInt()
        return SandBed(2 * ACROSS + 1, 2 * tall + 1) { z ->
            ((neckHalf + (bulbHalf - neckHalf) * z / tall) / cell)
        }.also {
            sand = it
            sandShape = shape
        }
    }

    private var sand: SandBed? = null
    private var sandShape = FloatArray(0)
    private val sandPath = Path()

    /** What is left, written the way a stopwatch writes it. */
    private fun label(): String {
        val total = remainingMs / 1000L
        return if (total >= 3600L) {
            String.format(Locale.US, "%d:%02d:%02d", total / 3600, total / 60 % 60, total % 60)
        } else {
            String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
        }
    }

    /**
     * The countdown, for a clock with no glass in it.
     *
     * The time left in bars, and a progress bar under it. The bar is the
     * hourglass: sand in a glass is a picture of a fraction, and the
     * digital drawing of that fraction is a strip that empties — which is
     * also the one thing the digits cannot say, because a number tells you
     * how long is left and not how much of it has gone.
     *
     * The unlit bars are drawn behind the digits. Over a wallpaper, at
     * this size, that faint eight is most of what says the thing is a
     * readout rather than a label.
     */
    private fun drawScreen(canvas: Canvas, w: Float, h: Float) {
        val text = label()
        val masks = Segments.spell(Segments.Kind.SEVEN, text.filter { it.isDigit() })
        if (masks.isEmpty()) return
        val room = w * 0.84f
        val cellW = room / (masks.size * (1f + DIGIT_GAP) + COLON_CELLS)
        val digitH = minOf(cellW / Segments.aspect(Segments.Kind.SEVEN), h * 0.46f)
        val cell = digitH * Segments.aspect(Segments.Kind.SEVEN)
        // The colon takes a third of a cell, so the row is the digits plus
        // however many separators the label has in it.
        val colons = text.count { !it.isDigit() }
        val wide = cell * masks.size * (1f + DIGIT_GAP) + cell * COLON_W * colons
        var x = (w - wide) / 2f
        val barH = digitH * BAR_HEIGHT
        val block = digitH + digitH * BAR_GAP + barH
        val top = (h - block) / 2f
        if (plain) {
            textPaint.color = theme.decimal
            textPaint.typeface = android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.BOLD
            )
            textPaint.textSize = digitH * 1.05f
            val metrics = textPaint.fontMetrics
            canvas.drawText(
                text, w / 2f,
                top + digitH / 2f - (metrics.ascent + metrics.descent) / 2f, textPaint
            )
            drawBar(canvas, w, top + digitH + digitH * BAR_GAP, barH)
            return
        }
        var digit = 0
        for (c in text) {
            if (c.isDigit()) {
                segments.row(
                    canvas, Segments.Kind.SEVEN, intArrayOf(masks[digit]),
                    x, top, cell, digitH, theme.decimal, theme.minorTick
                )
                digit++
                x += cell * (1f + DIGIT_GAP)
            } else {
                sandPaint.color = theme.decimal
                val dot = digitH * 0.075f
                canvas.drawCircle(x + cell * COLON_W / 2f, top + digitH * 0.34f, dot, sandPaint)
                canvas.drawCircle(x + cell * COLON_W / 2f, top + digitH * 0.70f, dot, sandPaint)
                x += cell * COLON_W
            }
        }
        drawBar(canvas, w, top + digitH + digitH * BAR_GAP, barH)
    }

    /**
     * The sand, as a strip.
     *
     * It empties from the right the way the top bulb does: what is left is
     * lit, what has gone is the track behind it. Drawn even at rest and
     * even when it is full, because a bar that is only there while
     * something is running is a bar nobody learns to read — and an idle
     * countdown with a full strip under it is telling you exactly what an
     * hourglass standing untipped tells you.
     */
    private fun drawBar(canvas: Canvas, w: Float, top: Float, barH: Float) {
        val left = (w - w * BAR_WIDTH) / 2f
        val right = left + w * BAR_WIDTH
        val round = barH / 2f
        barRect.set(left, top, right, top + barH)
        sandPaint.color = theme.minorTick
        sandPaint.alpha = 0x66
        canvas.drawRoundRect(barRect, round, round, sandPaint)
        sandPaint.alpha = 255
        val left0 = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        if (left0 <= 0f) return
        // Never thinner than it is tall: a strip a pixel wide with rounded
        // ends is a smudge, and the last seconds are when somebody is
        // actually looking at it.
        barRect.set(left, top, maxOf(left + barH, left + (right - left) * left0), top + barH)
        sandPaint.color = theme.decimal
        canvas.drawRoundRect(barRect, round, round, sandPaint)
    }

    private val barRect = RectF()

    private companion object {
        /** How many cells there are from the middle of the glass to its edge, to reckon the sand in. */
        const val ACROSS = 40

        /** How far into the shade the far side of the hollow is. */
        const val HOLLOW = 0.3f

        /** How wide a separator is against a digit, and its share of the row. */
        const val COLON_W = 0.40f
        const val COLON_CELLS = 0.8f

        /** Daylight between two digits, against a digit's own width. */
        const val DIGIT_GAP = 0.18f

        /**
         * The progress bar: how tall and how wide it is, and how far under
         * the digits it sits. All against the digit's height, so it stays
         * the same object on a widget the size of a stamp and one that
         * takes half the home screen.
         */
        const val BAR_HEIGHT = 0.19f
        const val BAR_GAP = 0.34f
        const val BAR_WIDTH = 0.76f
    }
}
