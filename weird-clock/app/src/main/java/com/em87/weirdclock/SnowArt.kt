package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * What a [SnowGlobe] looks like.
 *
 * White on a dark face; and on a pale one, where white is not seen, the
 * blue there is in the shade of snow. The big flakes are the ones on
 * Christmas cards, with their six arms, because water has them: a flake
 * that is seen from the side is a line, so they are narrower and wider as
 * they come down swaying.
 */
class SnowArt {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dots = FloatArray(2 * SnowGlobe.MOST)
    private val heap = Path()
    private val over = Path()
    private val turn = Matrix()

    private class Shades(val pale: Boolean, val dimmed: Boolean) {
        private fun c(colour: Int) = if (dimmed) ClockThemes.dimColour(colour) else colour

        /** From the top of what lies to the bottom of it: a length of one, that is laid the way down is. */
        val lying = LinearGradient(
            0f, 0f, 1f, 0f,
            if (pale) intArrayOf(c(0xFFE3EBF4.toInt()), c(0xFFC3D1E1.toInt()), c(0xFFA6B8CD.toInt()))
            else intArrayOf(c(0xFFFFFFFF.toInt()), c(0xFFE4ECF7.toInt()), c(0xFFAFC0D8.toInt())),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        val edge = c(if (pale) 0xFF93A7BF.toInt() else 0xFFFFFFFF.toInt())
        val small = c(if (pale) 0xFF9FB3CB.toInt() else 0xFFDCE6F4.toInt())
        val flake = c(if (pale) 0xFF90A7C3.toInt() else 0xFFF1F6FD.toInt())
        val star = c(if (pale) 0xFF7C96B6.toInt() else 0xFFFFFFFF.toInt())
        val paper = IntArray(SnowGlobe.COLOURS) { c(PAPER[it]) }
        val back = IntArray(SnowGlobe.COLOURS) { c(darker(PAPER[it])) }

        private fun darker(colour: Int) = Color.rgb(
            Color.red(colour) * 7 / 10, Color.green(colour) * 7 / 10, Color.blue(colour) * 7 / 10
        )
    }

    private var shades: Shades? = null

    /** What the exhibit leaves of the dial at night, on this as on the hands; or null, that is all. */
    var through: android.graphics.ColorFilter? = null
        set(value) {
            if (field === value) return
            field = value
            fill.colorFilter = value
            line.colorFilter = value
        }

    private fun shades(pale: Boolean, dimmed: Boolean): Shades =
        shades?.takeIf { it.pale == pale && it.dimmed == dimmed } ?: Shades(pale, dimmed).also { shades = it }

    /**
     * [globe] about ([cx], [cy]), where one of its lengths is [unit]: as much
     * of it as [seen] says, on a [pale] face or a dark one, and at night if
     * [dimmed].
     */
    fun draw(canvas: Canvas, globe: SnowGlobe, cx: Float, cy: Float, unit: Float, seen: Float, pale: Boolean, dimmed: Boolean) {
        if (seen <= 0f || unit <= 0f) return
        val on = shades(pale, dimmed)
        val alpha = (255 * seen.coerceAtMost(1f)).toInt()
        canvas.save()
        canvas.translate(cx, cy)
        drawLying(canvas, globe, unit, on, alpha)
        // The small ones are dots and go in two lots, by their size.
        lot(canvas, globe, SnowGlobe.Kind.DOT, unit, 0.0165f, on.small, alpha * 215 / 255)
        lot(canvas, globe, SnowGlobe.Kind.FLAKE, unit, 0.0265f, on.flake, alpha * 235 / 255)
        for (bit in globe.bits) when (bit.kind) {
            SnowGlobe.Kind.CRYSTAL -> star(canvas, bit, unit, on, alpha)
            SnowGlobe.Kind.PAPER -> paper(canvas, bit, unit, on, alpha)
            else -> Unit
        }
        canvas.restore()
    }

    private fun lot(canvas: Canvas, globe: SnowGlobe, kind: SnowGlobe.Kind, unit: Float, across: Float, colour: Int, alpha: Int) {
        var n = 0
        for (bit in globe.bits) {
            if (bit.kind != kind) continue
            // One that has just come through the wall is not there yet.
            if (bit.age < APPEARS) {
                line.color = colour
                line.alpha = (alpha * bit.age / APPEARS).toInt()
                line.strokeWidth = unit * across
                canvas.drawPoint((bit.x * unit).toFloat(), (bit.y * unit).toFloat(), line)
                continue
            }
            dots[n++] = (bit.x * unit).toFloat()
            dots[n++] = (bit.y * unit).toFloat()
        }
        if (n == 0) return
        line.color = colour
        line.alpha = alpha
        line.strokeWidth = unit * across
        canvas.drawPoints(dots, 0, n, line)
    }

    private fun star(canvas: Canvas, bit: SnowGlobe.Bit, unit: Float, on: Shades, alpha: Int) {
        val size = (bit.size * unit).toFloat()
        canvas.save()
        canvas.translate((bit.x * unit).toFloat(), (bit.y * unit).toFloat())
        canvas.rotate(bit.turn.toFloat())
        canvas.scale(size * (0.45f + 0.55f * abs(cos(bit.phase)).toFloat()), size)
        line.color = on.star
        line.alpha = (alpha * (bit.age / APPEARS).coerceAtMost(1.0)).toInt()
        line.strokeWidth = 0.15f
        canvas.drawLines(STAR, line)
        canvas.restore()
    }

    private fun paper(canvas: Canvas, bit: SnowGlobe.Bit, unit: Float, on: Shades, alpha: Int) {
        val size = (bit.size * unit).toFloat()
        val leans = cos(bit.phase).toFloat()
        canvas.save()
        canvas.translate((bit.x * unit).toFloat(), (bit.y * unit).toFloat())
        canvas.rotate(bit.turn.toFloat())
        fill.shader = null
        // Its two sides are not in the same light; and one that lies is seen whole.
        fill.color = if (leans > 0f || bit.lying) on.paper[bit.colour] else on.back[bit.colour]
        fill.alpha = alpha
        val tall = if (bit.lying) 0.5f else 0.08f + 0.52f * abs(leans)
        canvas.drawRect(-size, -size * tall, size, size * tall, fill)
        canvas.restore()
    }

    /** What lies: from the wall in, as one shape or as many as there are heaps, and the light along the top. */
    private fun drawLying(canvas: Canvas, globe: SnowGlobe, unit: Float, on: Shades, alpha: Int) {
        val n = SnowGlobe.BINS
        // Begun where nothing lies: over what is over the middle.
        val start = Math.floorMod(Math.round(Math.toDegrees(Math.atan2(-globe.downY, -globe.downX)) / 360.0 * n).toInt(), n)
        heap.rewind()
        over.rewind()
        var from = -1
        var any = false
        for (k in 0..n) {
            val i = (start + k) % n
            val has = k < n && globe.wall[i] - globe.top[i] > THIN
            if (has && from < 0) from = k
            if (!has && from >= 0) {
                shape(globe, unit, start + from, start + k - 1)
                from = -1
                any = true
            }
        }
        if (!any) return
        var low = 0.0
        for (i in 0 until n) low = maxOf(low, globe.wall[i] * (globe.ux[i] * globe.downX + globe.uy[i] * globe.downY))
        val deep = (globe.deepest * 1.25).toFloat() * unit
        turn.setScale(deep, deep)
        turn.postTranslate((low * unit).toFloat() - deep, 0f)
        turn.postRotate(Math.toDegrees(Math.atan2(globe.downY, globe.downX)).toFloat())
        on.lying.setLocalMatrix(turn)
        fill.shader = on.lying
        fill.alpha = alpha
        canvas.drawPath(heap, fill)
        fill.shader = null
        line.color = on.edge
        line.alpha = alpha * (if (on.pale) 150 else 255) / 255
        line.strokeWidth = unit * 0.006f
        canvas.drawPath(over, line)
    }

    /** One heap, from the bin [a] to the bin [b], counted on past the last. */
    private fun shape(globe: SnowGlobe, unit: Float, a: Int, b: Int) {
        val n = SnowGlobe.BINS
        fun px(i: Int) = (globe.ux[i % n] * globe.top[i % n] * unit).toFloat()
        fun py(i: Int) = (globe.uy[i % n] * globe.top[i % n] * unit).toFloat()
        fun wx(i: Int) = (globe.ux[i % n] * globe.wall[i % n] * unit).toFloat()
        fun wy(i: Int) = (globe.uy[i % n] * globe.wall[i % n] * unit).toFloat()
        val before = a + n - 1
        val after = b + 1
        heap.moveTo(wx(before), wy(before))
        over.moveTo(wx(before), wy(before))
        // Through the middles of what goes from each to the next, and round by each.
        for (i in a..b) {
            val x = if (i == b) wx(after) else (px(i) + px(i + 1)) / 2f
            val y = if (i == b) wy(after) else (py(i) + py(i + 1)) / 2f
            heap.quadTo(px(i), py(i), x, y)
            over.quadTo(px(i), py(i), x, y)
        }
        for (i in b downTo a) heap.lineTo(wx(i), wy(i))
        heap.close()
    }

    companion object {
        /** Less deep than this, what lies is not drawn: it is less than a dot across. */
        private const val THIN = 0.0025

        /** How long it takes for one that has just come in to be seen, in seconds. */
        private const val APPEARS = 0.4

        private val PAPER = intArrayOf(
            0xFFE8505B.toInt(), 0xFFF5B82E.toInt(), 0xFF2EB67D.toInt(),
            0xFF3C8DDE.toInt(), 0xFFB565D9.toInt(), 0xFFF4F1E8.toInt()
        )

        /** Six arms, and on each two pairs of branches at the sixty degrees that water has: a star a unit from its middle to its points. */
        private val STAR: FloatArray = buildList {
            for (arm in 0 until 6) {
                val a = Math.toRadians(arm * 60.0)
                add(0f); add(0f)
                add(cos(a).toFloat()); add(sin(a).toFloat())
                for ((out, long) in listOf(0.42 to 0.34, 0.70 to 0.22)) for (side in listOf(-1, 1)) {
                    val b = a + side * Math.toRadians(60.0)
                    add((out * cos(a)).toFloat()); add((out * sin(a)).toFloat())
                    add((out * cos(a) + long * cos(b)).toFloat()); add((out * sin(a) + long * sin(b)).toFloat())
                }
            }
        }.toFloatArray()
    }
}
