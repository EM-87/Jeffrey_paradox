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
 * has sixteen slots shaped like tears, long and short by turns; the
 * plate behind it has the same kind of slots, narrower, long and short
 * by turns too — fourteen of them, which is what puts two bright sides
 * on the star, opposite each other, as the photograph of it lit shows.
 * And as the owner of one put it right: "las lágrimas son rectas, solo
 * las lágrimas largas tocan el centro, que está iluminado, y antes de
 * tocar el centro giran como 30 grados, como 1/10 o menos de su
 * longitud… en el disco superior ocurre lo mismo pero se dan multitud de
 * agujeros periféricos." So each tear is straight, its edges straight,
 * from a thin strip to a round end; the short ones stop well short of
 * the middle; the long ones come in to the lit hub, and over the last
 * tenth of their length turn [HOOK_DEG] — on a short arc, an angle and
 * not a curl — one way on the disc and the other on the plate, so that
 * where they reach the hub they cross. A
 * slot of the disc that lies over one of the plate's is lit along the
 * whole of the stretch they share, a whole ray. Round the tears, the
 * plate has a hole at each hour, and the disc a ring of [DISC_HOLES]
 * as big over them: an hour is lit whole where a hole of the disc is over
 * it and bitten into where one is part of the way, and as the disc turns
 * the bites go round. A little light gets through the
 * frosted glass between the two wherever the disc has an opening wide
 * enough, so every one of its tears and holes shows, faintly.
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
     * How far round a long tear turns as it comes in to the hub, in
     * degrees, and over how much of its length, the last of it: on an arc
     * of a circle — clockwise on the disc, anticlockwise on the plate.
     */
    const val HOOK_DEG = 30.0
    const val HOOK_SHARE = 0.1

    /** The disc on its own, or the plate, for the tests. */
    enum class Part { DISC, PLATE }

    /**
     * A tear's shape, in window radii: how near the middle its inner end
     * comes, how wide it is there, where its round end is centred and how
     * big that is; and whether it turns into the hub — see [HOOK_DEG].
     * Between the two ends it widens evenly along its line: its edges are
     * straight.
     */
    class Slot(val inner: Float, val strip: Float, val end: Float, val round: Float, val hooked: Boolean)

    /** The tears: the long ones to the hub, the short ones from well out; the plate's a little narrower. */
    val DISC_LONG = Slot(0.035f, 0.014f, 0.62f, 0.034f, true)
    val DISC_SHORT = Slot(0.24f, 0.012f, 0.45f, 0.027f, false)
    val PLATE_LONG = Slot(0.035f, 0.012f, 0.62f, 0.030f, true)
    val PLATE_SHORT = Slot(0.24f, 0.010f, 0.45f, 0.024f, false)

    /**
     * The ring of holes round the tears, as far out from the middle as the
     * long tears reach 1.44 times over: the plate's twelve at the hours,
     * the disc's as many as the ring has room for, the same size, a
     * bridge of metal between each two — forty, nine degrees apart, so
     * that a third of the hours are under a hole of the disc at once and
     * the rest are cut into by one, three degrees off, the way the
     * photograph of it lit shows one bitten into — in window radii.
     */
    const val RING = 0.893f
    const val PLATE_HOLES = 12
    const val PLATE_HOLE = 0.065f
    const val DISC_HOLES = 40
    const val DISC_HOLE = 0.065f

    /**
     * Where the disc stands at [ms], in degrees clockwise from twelve: a
     * turn every [TURN_MS], from a long slot at twelve on the hour, so
     * that the bright side is at twelve on the minute.
     */
    fun discAt(ms: Long): Double = 360.0 * Math.floorMod(ms, TURN_MS) / TURN_MS

    /**
     * A tear's line, worked out: how long its hook is, how tight, where it
     * begins and how long the straight part is.
     *
     * The hook is [HOOK_SHARE] of the tear's length — from the inner end,
     * round the hook and up the straight part to the far side of the
     * round end. An arc of radius b turning θ over a length h = b·θ comes
     * in b·sin θ towards the middle and carries the inner end b·(1 − cos θ)
     * over; for that end to be [Slot.inner] from the middle, the hook must
     * begin f = b·sin θ + √(inner² − b²(1 − cos θ)²) out. The tear is then
     * h + (end − f) + round long. With α = sin θ/θ, β = (1 − cos θ)/θ,
     * a share s, K = s·(end + round) and A = 1 − s + s·α, asking h to be
     * s of that and squaring s·√(inner² − β²h²) = K − A·h gives
     * (A² + s²β²)h² − 2AK·h + K² − s²·inner² = 0, whose smaller root is
     * the hook — the larger makes K − A·h negative.
     */
    private class Line(s: Slot) {
        val turn = Math.toRadians(HOOK_DEG)
        val hook: Double
        val bend: Double
        val from: Double

        init {
            if (s.hooked) {
                val share = HOOK_SHARE
                val alpha = Math.sin(turn) / turn
                val beta = (1.0 - Math.cos(turn)) / turn
                val k = share * (s.end + s.round)
                val a = 1.0 - share + share * alpha
                val q = a * a + share * share * beta * beta
                val inner = s.inner.toDouble()
                hook = (a * k - Math.sqrt(a * a * k * k - q * (k * k - share * share * inner * inner))) / q
                bend = hook / turn
                val over = bend * (1.0 - Math.cos(turn))
                from = bend * Math.sin(turn) + Math.sqrt(inner * inner - over * over)
            } else {
                hook = 0.0
                bend = 0.0
                from = s.inner.toDouble()
            }
        }

        val straight = s.end - from
        val total = straight + hook
    }

    /**
     * The line of [s], pointing to twelve, turning [way] as it comes into
     * the hub, [along] window radii in from its round end's middle towards
     * its inner end, into [out]: where it is (x right, y down), and the
     * way it is heading, inwards, as (dx, dy); and, fifth, how wide the
     * tear is there — from the round end's width at the round end to the
     * strip's at the inner end, evenly along the line.
     */
    private fun line(s: Slot, l: Line, way: Int, along: Double, out: DoubleArray) {
        if (along <= l.straight) {
            out[0] = 0.0
            out[1] = -(s.end - along)
            out[2] = 0.0
            out[3] = 1.0
        } else {
            val a = (along - l.straight) / l.bend
            out[0] = way * l.bend * (1.0 - Math.cos(a))
            out[1] = -l.from + l.bend * Math.sin(a)
            out[2] = way * Math.sin(a)
            out[3] = Math.cos(a)
        }
        out[4] = 2.0 * s.round + (s.strip - 2.0 * s.round) * along / l.total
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
            floatArrayOf(0f, 0.22f, 0.5f, 0.96f), Shader.TileMode.CLAMP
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

    /** The two discs' tears and holes, made once, [UNIT] to a radius, the disc standing at nought. */
    private class Shapes {
        val disc = wheel(SLOTS, DISC_LONG, DISC_SHORT, 1).apply { op(holes(DISC_HOLES, DISC_HOLE), Path.Op.UNION) }
        val plate = wheel(PLATE, PLATE_LONG, PLATE_SHORT, -1).apply { op(holes(PLATE_HOLES, PLATE_HOLE), Path.Op.UNION) }

        /** Everything the plate shuts: its slots turned inside out. */
        val shut = Path(plate).apply { fillType = Path.FillType.INVERSE_WINDING }
    }

    private val shapes by lazy { Shapes() }

    /** [count] round holes [size] in radius on the [RING], the first at twelve. */
    private fun holes(count: Int, size: Float): Path {
        val all = Path()
        for (k in 0 until count) {
            val a = 2.0 * Math.PI * k / count
            all.addCircle((RING * Math.sin(a) * UNIT).toFloat(), (-RING * Math.cos(a) * UNIT).toFloat(), size * UNIT, Path.Direction.CW)
        }
        return all
    }

    /** [count] tears, long and short by turns from twelve, the long ones turning clockwise in to the hub for a [way] of 1 and the other way for −1. */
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
     * One tear pointing to twelve: its two edges either side of its line —
     * see [line] — standing off it along its own normal, so the strip
     * keeps its width where the line turns; from the round end in to the
     * inner end and back, and the round end itself. Along the straight
     * part the edges are straight, one segment each; round the hook, a
     * segment for every [HOOK_STEPS]th of it.
     */
    private fun slot(s: Slot, way: Int, path: Path) {
        path.reset()
        val l = Line(s)
        val steps = if (s.hooked) 1 + HOOK_STEPS else 1
        fun along(i: Int): Double = if (i == 0) 0.0 else l.straight + l.hook * (i - 1) / HOOK_STEPS
        val at = DoubleArray(5)
        val left = FloatArray(2 * (steps + 1))
        for (i in 0..steps) {
            line(s, l, way, if (s.hooked) along(i) else l.total * i, at)
            // The normal: the heading turned a quarter.
            val nx = -at[3]
            val ny = at[2]
            val half = at[4] / 2.0
            val rx = ((at[0] + nx * half) * UNIT).toFloat()
            val ry = ((at[1] + ny * half) * UNIT).toFloat()
            if (i == 0) path.moveTo(rx, ry) else path.lineTo(rx, ry)
            left[2 * i] = ((at[0] - nx * half) * UNIT).toFloat()
            left[2 * i + 1] = ((at[1] - ny * half) * UNIT).toFloat()
        }
        for (i in steps downTo 0) path.lineTo(left[2 * i], left[2 * i + 1])
        path.close()
        val end = Path()
        end.addCircle(0f, -s.end * UNIT, s.round * UNIT, Path.Direction.CW)
        path.op(end, Path.Op.UNION)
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

    /** Segments round a hook: a degree and a half of its turn each. */
    private const val HOOK_STEPS = 20

    /**
     * How much of the lamp gets through the frosted glass to every slot of
     * the disc, out of 255 — where its slots are wide enough to show it:
     * from nothing at [FAINT_FROM] window radii out to all of it at
     * [FAINT_FULL]. The thin strips further in show none in the photograph.
     */
    private const val FAINT_ALPHA = 50
    private const val FAINT_FROM = 0.22f
    private const val FAINT_FULL = 0.34f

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
     * radii: the ring of holes, out to 0.958, and the glow round them, as
     * the disc's come round over the plate's. Measured over a minute,
     * twenty-four moments of it, in which the disc turns past one long
     * tear to the next: the furthest pixel lit at all, 1.0447. With no rim
     * and no haze round the window the star is no wider than that, and
     * the row it ends is laid out to there — see [DigitalClockView].
     */
    const val REACH = 1.045f
}
