package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/**
 * What a chronograph's controls say, on the face whose chronographs are
 * charts — see [ClockView.flatChrono].
 *
 * A watch has a pusher, and a pusher is a lump of metal that says
 * nothing: which one starts it is something you know. A drawing of one
 * says as little, and was the whole of what those dials had. With the
 * case gone there is nothing for a lump to be attached to, so each
 * control is the sign for what it will do if touched now — and stops
 * being drawn when it would do nothing.
 *
 * Each is drawn in a square of half-side [draw]'s `size` about a point,
 * out of lines and filled shapes and nothing else: no bevel, no shadow.
 */
enum class FlatGlyph {
    /** Set it going. */
    START,

    /** Hold it where it is. */
    PAUSE,

    /** Note this moment, and carry on. */
    LAP,

    /** Back to nothing. */
    RESET,

    /** The last one, back again. */
    RESTORE;

    /**
     * Draws this sign about ([x], [y]) with [paint], which is left as
     * it was found but for its style and stroke width. [path] and
     * [oval] are scratch.
     */
    fun draw(canvas: Canvas, x: Float, y: Float, size: Float, paint: Paint, path: Path, oval: RectF) {
        val line = size * 0.17f
        when (this) {
            START -> {
                // Set a little to the right of the middle, which is where
                // a triangle's weight is.
                path.reset()
                path.moveTo(x - size * 0.34f, y - size * 0.56f)
                path.lineTo(x + size * 0.62f, y)
                path.lineTo(x - size * 0.34f, y + size * 0.56f)
                path.close()
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }
            PAUSE -> {
                paint.style = Paint.Style.FILL
                canvas.drawRect(x - size * 0.44f, y - size * 0.52f, x - size * 0.12f, y + size * 0.52f, paint)
                canvas.drawRect(x + size * 0.12f, y - size * 0.52f, x + size * 0.44f, y + size * 0.52f, paint)
            }
            LAP -> {
                // A flag on its pole: the mark at the end of a lap.
                path.reset()
                path.moveTo(x - size * 0.34f, y - size * 0.60f)
                path.lineTo(x + size * 0.56f, y - size * 0.30f)
                path.lineTo(x - size * 0.34f, y)
                path.close()
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = line
                canvas.drawLine(x - size * 0.34f, y - size * 0.60f, x - size * 0.34f, y + size * 0.62f, paint)
            }
            RESET -> {
                // Most of a circle, with an arrow on the end that goes
                // backwards: round again to where it began.
                val round = size * 0.50f
                oval.set(x - round, y - round, x + round, y + round)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = line
                canvas.drawArc(oval, RESET_FROM, RESET_SWEEP, false, paint)
                head(canvas, x, y, round, RESET_FROM, size * 0.36f, paint, path)
            }
            RESTORE -> {
                // A line that goes out, turns round and comes back with
                // an arrow on it: what was put away, returned.
                val turn = size * 0.27f
                val top = y - size * 0.22f
                val right = x + size * 0.22f
                path.reset()
                path.moveTo(x - size * 0.12f, top + 2f * turn)
                path.lineTo(right, top + 2f * turn)
                oval.set(right - turn, top, right + turn, top + 2f * turn)
                path.arcTo(oval, 90f, -180f)
                path.lineTo(x - size * 0.30f, top)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = line
                canvas.drawPath(path, paint)
                path.reset()
                path.moveTo(x - size * 0.66f, top)
                path.lineTo(x - size * 0.26f, top - size * 0.30f)
                path.lineTo(x - size * 0.26f, top + size * 0.30f)
                path.close()
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }
        }
    }

    /**
     * An arrowhead on the end of an arc of radius [round] about ([x],
     * [y]) that is at [atDeg] — as a canvas counts degrees, clockwise
     * from three o'clock — pointing back the way the arc came.
     */
    private fun head(
        canvas: Canvas, x: Float, y: Float, round: Float, atDeg: Float, long: Float, paint: Paint, path: Path
    ) {
        val at = Math.toRadians(atDeg.toDouble())
        val px = x + round * cos(at).toFloat()
        val py = y + round * sin(at).toFloat()
        // Along the circle, anticlockwise; and across it, outwards.
        val ax = sin(at).toFloat()
        val ay = -cos(at).toFloat()
        val ox = cos(at).toFloat()
        val oy = sin(at).toFloat()
        path.reset()
        path.moveTo(px + ax * long, py + ay * long)
        path.lineTo(px + ox * long * 0.72f, py + oy * long * 0.72f)
        path.lineTo(px - ox * long * 0.72f, py - oy * long * 0.72f)
        path.close()
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
    }

    private companion object {
        /** Where the circle of [RESET] starts, up and to the right, and how far round it goes. */
        const val RESET_FROM = -50f
        const val RESET_SWEEP = 285f
    }
}
