package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * The Lumitime's seconds: a disc of slots turning over a plate of
 * slots in front of a neon lamp, and the star the light makes coming
 * through both.
 *
 * The clock was Tamura's, in the 1970s, and it had no electronics in it:
 * a mains motor, gears, metal plates under sliding contacts, neon lamps
 * behind the digits, and out to one side a spinning star that shows the
 * seconds going by. The star is not drawn anywhere. It is what two
 * pierced discs do to the light that has to get through both of them.
 *
 * As photographed taken apart ("son dos discos"): the disc that turns
 * has sixteen slots shaped like tears — a thin strip from near the hub,
 * widening to a round end — long and short by turns; the plate behind
 * it has the same kind of slots, narrower, long and short by turns
 * too: fourteen of them, which is what puts two bright sides on the
 * star, opposite each other, as the photograph of it lit shows. The
 * slots run straight out over the outer part of each disc and curl
 * round as they come in to the hub, one way on the disc and the other
 * on the plate — and that is where the burst of petals round the hub
 * comes from: near the middle the disc's slots cross the plate's at an
 * angle, and each crossing is a small lozenge of light, a ring of them
 * that shifts as the disc turns. Where the curl begins the slots are
 * too thin, and already too far apart, to meet: the dark ring. Further
 * out, where they run straight, a slot of the disc that lies over one
 * of the plate's is lit from its round end in to there, a whole ray.
 * A little light gets through the frosted glass between the two
 * wherever the disc has a slot at all, so every one of its slots
 * shows, faintly.
 *
 * Why it tells the seconds: the disc's eight long slots and the plate's
 * seven agree in one place round the circle — at eight times the
 * disc's turn — so with the disc crawling three quarters of a degree a
 * second, that place, the star's bright side, goes round eight times as
 * fast as the disc: once a minute, at twelve on the minute. Its sixteen slots and the plate's
 * fourteen agree in two places, opposite; the other is where the
 * disc's long slots meet the plate's short ones, the dimmer side. A
 * minute turns the disc two slots on, the same place in its pattern,
 * so every minute is the same as the last.
 */
internal object NeonStar {

    /** Slots in the disc that turns, and in the plate behind it. */
    const val SLOTS = 16
    const val PLATE = 14

    /** How long the disc takes to go round once: eight minutes. */
    const val TURN_MS = 480_000L

    /**
     * How a slot curls as it comes in to the hub: from [CURL_FROM] window
     * radii in, its line comes round by [CURL] radians times the square of
     * how far in from there it has come, as a share of the way — clockwise
     * on the disc, anticlockwise on the plate.
     */
    const val CURL = 0.7
    const val CURL_FROM = 0.6

    /** The disc on its own, or the plate, for the tests. */
    enum class Part { DISC, PLATE }

    /**
     * A slot's shape, in window radii along its line: where the strip
     * starts near the hub, how wide it is and how far out it stays that
     * wide, then where the round end is centred and how big it is. In
     * between it widens as the distance gone to the power [WIDENING].
     */
    private class Slot(val hub: Float, val strip: Float, val straight: Float, val end: Float, val round: Float)

    private val DISC_LONG = Slot(0.03f, 0.034f, 0.45f, 0.93f, 0.072f)
    private val DISC_SHORT = Slot(0.03f, 0.034f, 0.45f, 0.70f, 0.052f)
    private val PLATE_LONG = Slot(0.03f, 0.028f, 0.45f, 0.93f, 0.064f)
    private val PLATE_SHORT = Slot(0.03f, 0.028f, 0.45f, 0.70f, 0.047f)
    private const val WIDENING = 1.3

    /**
     * Where the disc stands at [ms], in degrees clockwise from twelve: a
     * turn every [TURN_MS], from a long slot at twelve on the hour, so
     * that the bright side is at twelve on the minute.
     */
    fun discAt(ms: Long): Double = 360.0 * Math.floorMod(ms, TURN_MS) / TURN_MS

    /** How far round the line of a slot has curled at [r] window radii from the middle, in radians. */
    fun curl(r: Double): Double {
        if (r >= CURL_FROM) return 0.0
        val inward = 1.0 - r / CURL_FROM
        return CURL * inward * inward
    }

    /**
     * The star in its window, about ([cx], [cy]) and [radius] across the
     * window's glass, at [ms], in [lit].
     *
     * Every slot of the disc first, faint, where it is wide; then the
     * light that gets through both, the disc's slots with everything the
     * plate shuts taken out of them — taken out, the plate's shape turned
     * inside out, because a canvas only applies a way of combining where
     * something is drawn; then the same light again, drawn small and blown
     * up, for its glow in the glass; and the bead the disc turns on,
     * catching the lamp. No rim round the window, and no haze of the lamp
     * round the star: the photograph of it lit has neither.
     */
    fun draw(canvas: Canvas, cx: Float, cy: Float, radius: Float, ms: Long, lit: Int, scratch: Scratch) {
        val paint = scratch.paint
        paint.style = Paint.Style.FILL
        paint.xfermode = null
        paint.shader = null
        val disc = discAt(ms).toFloat()
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(radius / UNIT, radius / UNIT)
        canvas.save()
        canvas.rotate(disc)
        paint.shader = RadialGradient(
            0f, 0f, UNIT,
            intArrayOf(withAlpha(lit, 0), withAlpha(lit, 0), withAlpha(lit, FAINT_ALPHA), withAlpha(lit, FAINT_ALPHA)),
            floatArrayOf(0f, FAINT_FROM, FAINT_FULL, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawPath(shapes.disc, paint)
        paint.shader = null
        canvas.restore()
        light(canvas, disc, lit, scratch, 255 - GLOW_SHARE)
        canvas.restore()

        glow(canvas, cx, cy, radius, disc, lit, scratch)

        paint.shader = null
        paint.xfermode = null
        paint.style = Paint.Style.FILL
        paint.color = hotter(lit, 0.5f)
        canvas.drawCircle(cx, cy, radius * BEAD, paint)
    }

    /**
     * The light through both, on a canvas already about the middle and
     * scaled to [UNIT] a radius, [alpha] of it: hottest, nearly white, at
     * the middle, where the petals are, the neon's orange through the
     * rays, and a little deeper at their ends.
     */
    private fun light(canvas: Canvas, disc: Float, lit: Int, scratch: Scratch, alpha: Int) {
        val paint = scratch.paint
        val layer = canvas.saveLayerAlpha(-LAYER, -LAYER, LAYER, LAYER, alpha)
        paint.shader = RadialGradient(
            0f, 0f, UNIT,
            intArrayOf(hotter(lit, 0.7f), hotter(lit, 0.3f), lit, deeper(lit)),
            floatArrayOf(0f, 0.35f, 0.75f, 1f), Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.rotate(disc)
        canvas.drawPath(shapes.disc, paint)
        canvas.restore()
        paint.shader = null
        paint.color = 0xFF000000.toInt()
        paint.xfermode = TAKE_OUT
        canvas.drawPath(shapes.shut, paint)
        paint.xfermode = null
        canvas.restoreToCount(layer)
    }

    /**
     * The glow: the light drawn into a bitmap [GLOW_SHRINK] times smaller
     * than it is seen, spread by a Gaussian of [GLOW_SIGMA] window radii —
     * two passes of a one-dimensional kernel, across and down, on the
     * colours premultiplied by their alpha — and added back over the star
     * at full size, smoothed, as light spreads in glass: [GLOW_SHARE] of
     * the light spread, the rest left sharp, so that the two together are
     * never brighter than the lamp — and a lamp turned down for the night
     * stays down.
     */
    private fun glow(canvas: Canvas, cx: Float, cy: Float, radius: Float, disc: Float, lit: Int, scratch: Scratch) {
        val side = (2f * radius * GLOW_REACH / GLOW_SHRINK).toInt().coerceIn(8, GLOW_MOST)
        var map = scratch.glowMap
        if (map == null || map.width != side) {
            map?.recycle()
            map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            scratch.glowMap = map
            scratch.glowCanvas = Canvas(map)
            scratch.glowPixels = IntArray(side * side)
            scratch.glowPlanes = Array(4) { FloatArray(side * side) }
            scratch.glowSpare = FloatArray(side * side)
            scratch.glowKernel = gaussian(GLOW_SIGMA * side / (2.0 * GLOW_REACH))
        }
        val small = scratch.glowCanvas!!
        map!!.eraseColor(0)
        small.save()
        small.translate(side / 2f, side / 2f)
        val scale = side / (2f * GLOW_REACH * UNIT)
        small.scale(scale, scale)
        light(small, disc, lit, scratch, 255)
        small.restore()
        spread(map, side, scratch)
        val reach = radius * GLOW_REACH
        scratch.box.set(cx - reach, cy - reach, cx + reach, cy + reach)
        scratch.glowPaint.alpha = GLOW_SHARE
        canvas.drawBitmap(map, null, scratch.box, scratch.glowPaint)
    }

    /** A normalised Gaussian kernel of [sigma] pixels, out to three sigmas each side. */
    private fun gaussian(sigma: Double): FloatArray {
        val reach = maxOf(1, Math.ceil(3.0 * sigma).toInt())
        val kernel = FloatArray(2 * reach + 1) { i ->
            val d = (i - reach).toDouble()
            Math.exp(-d * d / (2.0 * sigma * sigma)).toFloat()
        }
        val sum = kernel.sum()
        for (i in kernel.indices) kernel[i] /= sum
        return kernel
    }

    /** [map], [side] pixels square, blurred in place by the scratch's kernel. */
    private fun spread(map: Bitmap, side: Int, scratch: Scratch) {
        val pixels = scratch.glowPixels!!
        val planes = scratch.glowPlanes!!
        val spare = scratch.glowSpare!!
        val kernel = scratch.glowKernel!!
        val reach = kernel.size / 2
        map.getPixels(pixels, 0, side, 0, 0, side, side)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) / 255f
            planes[0][i] = a
            planes[1][i] = ((c shr 16) and 0xFF) * a
            planes[2][i] = ((c shr 8) and 0xFF) * a
            planes[3][i] = (c and 0xFF) * a
        }
        for (plane in planes) {
            for (y in 0 until side) {
                val row = y * side
                for (x in 0 until side) {
                    var sum = 0f
                    for (k in kernel.indices) {
                        val xx = x + k - reach
                        if (xx in 0 until side) sum += kernel[k] * plane[row + xx]
                    }
                    spare[row + x] = sum
                }
            }
            for (y in 0 until side) {
                for (x in 0 until side) {
                    var sum = 0f
                    for (k in kernel.indices) {
                        val yy = y + k - reach
                        if (yy in 0 until side) sum += kernel[k] * spare[yy * side + x]
                    }
                    plane[y * side + x] = sum
                }
            }
        }
        for (i in pixels.indices) {
            val a = planes[0][i]
            if (a <= 1f / 512f) {
                pixels[i] = 0
                continue
            }
            fun channel(v: Float): Int = (v / a).toInt().coerceIn(0, 255)
            pixels[i] = ((a * 255f).toInt().coerceIn(0, 255) shl 24) or
                (channel(planes[1][i]) shl 16) or (channel(planes[2][i]) shl 8) or channel(planes[3][i])
        }
        map.setPixels(pixels, 0, side, 0, 0, side, side)
    }

    /** One disc alone, every slot lit, for the tests: the disc where it stands at [ms], or the plate. */
    internal fun drawPartForTest(canvas: Canvas, cx: Float, cy: Float, radius: Float, ms: Long, part: Part) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(radius / UNIT, radius / UNIT)
        if (part == Part.DISC) canvas.rotate(discAt(ms).toFloat())
        canvas.drawPath(if (part == Part.DISC) shapes.disc else shapes.plate, paint)
        canvas.restore()
    }

    /** The two discs' slots, made once, [UNIT] to a radius, the disc standing at nought. */
    private class Shapes {
        val disc = wheel(SLOTS, DISC_LONG, DISC_SHORT, 1)
        val plate = wheel(PLATE, PLATE_LONG, PLATE_SHORT, -1)

        /** Everything the plate shuts: its slots turned inside out. */
        val shut = Path(plate).apply { fillType = Path.FillType.INVERSE_WINDING }
    }

    private val shapes by lazy { Shapes() }

    /** [count] slots, long and short by turns from twelve, curling clockwise in to the hub for a [way] of 1 and the other way for −1. */
    private fun wheel(count: Int, long: Slot, short: Slot, way: Int): Path {
        val all = Path()
        val one = Path()
        val turned = Path()
        val turn = Matrix()
        for (k in 0 until count) {
            slot(if (k % 2 == 0) long else short, way, one)
            turn.setRotate(360f * k / count)
            one.transform(turn, turned)
            all.op(turned, Path.Op.UNION)
        }
        return all
    }

    /**
     * One slot pointing to twelve: its line straight out from [CURL_FROM]
     * and curling [way] round as it comes in, the strip's two edges either
     * side of that line, out to the round end and back, and the round end
     * itself. The edges stand off the line along its own normal, so the
     * strip keeps its width where the line leans.
     */
    private fun slot(s: Slot, way: Int, path: Path) {
        path.reset()
        fun at(i: Int): Double = s.hub + (s.end - s.hub).toDouble() * i / SLOT_STEPS
        fun width(r: Double): Double {
            if (r <= s.straight) return s.strip.toDouble()
            val u = (r - s.straight) / (s.end - s.straight)
            return s.strip + (2.0 * s.round - s.strip) * Math.pow(u, WIDENING)
        }
        val left = FloatArray(2 * (SLOT_STEPS + 1))
        for (i in 0..SLOT_STEPS) {
            val r = at(i)
            val a = way * curl(r)
            // The line, clockwise from twelve with y down, and its slope.
            val x = r * Math.sin(a)
            val y = -r * Math.cos(a)
            val da = way * curlSlope(r)
            val tx = Math.sin(a) + r * Math.cos(a) * da
            val ty = -Math.cos(a) + r * Math.sin(a) * da
            val length = Math.hypot(tx, ty)
            val nx = -ty / length
            val ny = tx / length
            val half = width(r) / 2.0
            val rx = ((x + nx * half) * UNIT).toFloat()
            val ry = ((y + ny * half) * UNIT).toFloat()
            if (i == 0) path.moveTo(rx, ry) else path.lineTo(rx, ry)
            left[2 * i] = ((x - nx * half) * UNIT).toFloat()
            left[2 * i + 1] = ((y - ny * half) * UNIT).toFloat()
        }
        for (i in SLOT_STEPS downTo 0) path.lineTo(left[2 * i], left[2 * i + 1])
        path.close()
        val end = Path()
        end.addCircle(0f, -s.end * UNIT, s.round * UNIT, Path.Direction.CW)
        path.op(end, Path.Op.UNION)
    }

    /** How fast the curl changes going out, in radians a window radius: the derivative of [curl]. */
    private fun curlSlope(r: Double): Double {
        if (r >= CURL_FROM) return 0.0
        return -2.0 * CURL * (1.0 - r / CURL_FROM) / CURL_FROM
    }

    private fun withAlpha(colour: Int, alpha: Int): Int = (colour and 0xFFFFFF) or (alpha shl 24)

    /**
     * [colour] taken [by] of the way to white — the white of its own
     * brightness, so a lamp turned down for the night stays down.
     */
    private fun hotter(colour: Int, by: Float): Int {
        val peak = maxOf(
            android.graphics.Color.red(colour), android.graphics.Color.green(colour), android.graphics.Color.blue(colour)
        )
        fun up(c: Int) = c + ((peak - c) * by).toInt()
        return android.graphics.Color.argb(
            255, up(android.graphics.Color.red(colour)), up(android.graphics.Color.green(colour)),
            up(android.graphics.Color.blue(colour))
        )
    }

    /** And [colour] with its green and blue turned down: towards red. */
    private fun deeper(colour: Int): Int = android.graphics.Color.argb(
        255, android.graphics.Color.red(colour), android.graphics.Color.green(colour) * 2 / 3,
        android.graphics.Color.blue(colour) / 2
    )

    /** What the star needs to be drawn without allocating every frame. */
    class Scratch {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val glowPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
        val box = RectF()
        var glowMap: Bitmap? = null
        var glowCanvas: Canvas? = null
        var glowPixels: IntArray? = null
        var glowPlanes: Array<FloatArray>? = null
        var glowSpare: FloatArray? = null
        var glowKernel: FloatArray? = null
    }

    private val TAKE_OUT = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

    /** The paths are made this many units to a window's radius, so that cutting them is done in whole numbers' worth. */
    private const val UNIT = 1000f

    /** How far round the middle the layer for the light reaches, in units: past the round ends. */
    private const val LAYER = 1.1f * UNIT

    /** Points along each edge of a slot's strip. */
    private const val SLOT_STEPS = 40

    /**
     * How much of the lamp gets through the frosted glass to every slot of
     * the disc, out of 255 — where its slots are wide enough to show it:
     * from nothing at [FAINT_FROM] window radii out to all of it at
     * [FAINT_FULL]. The thin strips further in show none in the photograph.
     */
    private const val FAINT_ALPHA = 50
    private const val FAINT_FROM = 0.40f
    private const val FAINT_FULL = 0.56f

    /**
     * The glow: how far it reaches in window radii, how much smaller it is
     * drawn, how far it spreads (a Gaussian's sigma, in window radii) and
     * how much of the light, out of 255, is spread rather than left sharp.
     */
    private const val GLOW_REACH = 1.15f
    private const val GLOW_SHRINK = 6f
    private const val GLOW_SIGMA = 0.045
    private const val GLOW_SHARE = 102

    /** The most pixels across the glow is worked out at: a star pinched up to fill the screen glows no better for more. */
    private const val GLOW_MOST = 96

    /** The bead the disc turns on, in window radii. */
    const val BEAD = 0.035f

    /**
     * How far from the middle any of the star's light goes, in window
     * radii: the long slots' round ends and the glow round them, as they
     * come round. Measured over a minute, twenty-four moments of it, in
     * which the disc turns past one long slot to the next: the furthest
     * pixel lit at all, 1.088. With no rim and no haze round the window
     * the star is no wider than that, and the row it ends is laid out to
     * there — see [DigitalClockView].
     */
    const val REACH = 1.09f
}
