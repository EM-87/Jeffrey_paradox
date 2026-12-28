package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/**
 * The face's own curve, lit from wherever the light is.
 *
 * Not a shadow cast by anything: it is the dial catching the light across a
 * surface that is not flat — a belly in the middle and a bevel round the
 * edge — and it is what makes the thing read as an object sitting in the
 * sun rather than a circle printed on a screen.
 *
 * Its own file because two dials draw it now. The widget cannot have the
 * hands' shadows — the system rotates a fixed bitmap for each hand, so a
 * shadow drawn into one would swing round with the hand instead of staying
 * where the sun put it, which is the exact "lamp in the corner of the
 * drawing" this whole engine exists to avoid. The dome has no such problem:
 * it depends on where the sun is and not at all on what time it is, so it
 * is right for as long as the sun stays put, and the widget already wakes
 * itself when the sky changes.
 */
object DialDome {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * @param strength how much dome there is, 0 to 1 — see
     *   [HandShadow.domeStrength]
     * @param towardDeg the bearing of the light, clockwise from twelve
     * @param mirrored whether the dial runs backwards, in which case so
     *   does every bearing on it
     * @param tint the colour of the light itself, for the lit edge of the
     *   bevel — white for the sun, and for the moon the blue the eye
     *   insists moonlight is
     * @param sides how many sides the dial has, none for a round one, and
     *   [cornerDeg] where the first of its corners is, clockwise from
     *   twelve: a corner is [r] from the middle
     */
    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        strength: Float,
        towardDeg: Float,
        mirrored: Boolean = false,
        tint: Int = 0xFFFFFF,
        sides: Int = 0,
        cornerDeg: Float = 0f
    ) {
        if (strength <= 0.02f) return
        val lit = pointAt(cx, cy, towardDeg, r * 0.42f, mirrored)

        // The belly. Clear where the light lands, deepening away from it,
        // and nowhere near black even at its darkest — the moment this is
        // visible as a grey smudge it has stopped being a curve.
        paint.shader = RadialGradient(
            lit.first, lit.second, r * 1.45f,
            intArrayOf(0, 0, ((44 * strength).toInt()) shl 24),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        if (sides >= 3) {
            path.reset()
            for (k in 0 until sides) corner(cx, cy, cornerDeg + k * 360f / sides, r, mirrored, first = k == 0)
            path.close()
            canvas.drawPath(path, paint)
            paint.shader = null
            drawFacets(canvas, cx, cy, r, strength, towardDeg, mirrored, tint, sides, cornerDeg)
            return
        }
        canvas.drawCircle(cx, cy, r, paint)

        // The bevel: a ring at the rim, lit on the light's side and shaded
        // opposite, which is the one detail that says the edge has a
        // thickness rather than being where the drawing stops.
        val near = pointAt(cx, cy, towardDeg, r, mirrored)
        val far = pointAt(cx, cy, towardDeg + 180f, r, mirrored)
        paint.shader = LinearGradient(
            near.first, near.second, far.first, far.second,
            ((LIT * strength).toInt() shl 24) or (tint and 0xFFFFFF),
            (SHADED * strength).toInt() shl 24,
            Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * BEVEL
        canvas.drawCircle(cx, cy, r * 0.978f, paint)
        paint.shader = null
    }

    /**
     * The bevel of a dial with sides: one flat facet along each, meeting in
     * the corners. A flat one looks one way from end to end and so has one
     * light all along it — what the round bevel has where it looks that way.
     * As wide, for the size of the round dial that would go inside this one.
     */
    private fun drawFacets(
        canvas: Canvas, cx: Float, cy: Float, r: Float, strength: Float, towardDeg: Float,
        mirrored: Boolean, tint: Int, sides: Int, cornerDeg: Float
    ) {
        val step = 360f / sides
        val within = r * (1f - BEVEL)
        for (k in 0 until sides) {
            val from = cornerDeg + k * step
            val away = Math.toRadians((from + step / 2f - towardDeg).toDouble())
            val shade = ((1.0 - cos(away)) / 2.0).toFloat()
            // Between the two as a gradient goes, each with its share of ink.
            val lit = LIT * (1f - shade)
            val ink = lit + SHADED * shade
            var colour = 0
            for (shift in intArrayOf(16, 8, 0)) {
                colour = (colour shl 8) or Math.round(((tint shr shift) and 0xFF) * lit / ink)
            }
            paint.color = (Math.round(ink * strength) shl 24) or colour
            path.reset()
            corner(cx, cy, from, r, mirrored, first = true)
            corner(cx, cy, from + step, r, mirrored)
            corner(cx, cy, from + step, within, mirrored)
            corner(cx, cy, from, within, mirrored)
            path.close()
            canvas.drawPath(path, paint)
        }
        paint.color = OPAQUE
    }

    private val path = Path()

    private fun corner(cx: Float, cy: Float, deg: Float, far: Float, mirrored: Boolean, first: Boolean = false) {
        val at = pointAt(cx, cy, deg, far, mirrored)
        if (first) path.moveTo(at.first, at.second) else path.lineTo(at.first, at.second)
    }

    /** How wide the bevel is, in radii of the dial; and how much of its colour it has where it looks to the light, and where it looks away. */
    private const val BEVEL = 0.045f
    private const val LIT = 70f
    private const val SHADED = 90f

    /** What a paint is to be left at for a shader to be laid whole: a gradient is laid with as much of itself as the colour under it has. */
    private const val OPAQUE = 0xFF shl 24

    private fun pointAt(
        cx: Float, cy: Float, angleDeg: Float, distance: Float, mirrored: Boolean
    ): Pair<Float, Float> {
        val a = Math.toRadians(angleDeg.toDouble())
        val sx = sin(a).toFloat() * if (mirrored) -1f else 1f
        return (cx + sx * distance) to (cy - cos(a).toFloat() * distance)
    }
}
