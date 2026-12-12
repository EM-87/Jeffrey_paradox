package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * The Lumitime's seconds: two wheels of spokes turning against each
 * other in front of a neon lamp, and the star their moiré makes.
 *
 * The clock was Tamura's, in the 1970s, and it had no electronics in it:
 * a mains motor, gears, metal plates under sliding contacts, neon lamps
 * behind the digits, and out to one side a spinning star that shows the
 * seconds going by. The star is not drawn anywhere. It is what two
 * gratings do to the light that has to get through both of them: where
 * the slits of one fall on the slits of the other the lamp shows, where
 * they fall on spokes it does not, and with a different number of spokes
 * on each wheel the places where they agree come round the circle in
 * rays.
 *
 * With [OUTER] spokes on one wheel and [INNER] on the other the slits
 * agree along [POINTS] rays, at the bearings where
 * OUTER·(θ − a) = INNER·(θ − b) round the circle — θ = (OUTER·a −
 * INNER·b + 360°·m) / POINTS for wheels standing at a and b. So the rays
 * go round far faster than either wheel turns, which is the whole spell:
 * the wheels crawl, a quarter of a degree a second one way and a little
 * more the other, and the star between them goes round once a minute,
 * six degrees a second — some twenty-three times as fast as its wheels —
 * a point of it at twelve on the minute and at three on the quarter,
 * like a second hand with six arms.
 *
 * The two speeds are chosen so that a minute brings each wheel back to a
 * slit for a slit — [OUTER_TURN] is three of the outer wheel's periods
 * and [INNER_TURN] three of the inner's — so the minute starts again
 * exactly where the last one did and nothing on the wheels jumps.
 */
internal object NeonStar {

    /**
     * Spokes on the wheel that turns clockwise.
     *
     * Fine ones, so the star is what the eye sees and not the spokes:
     * with thirty-six and thirty the rays were bundles of fat slits, a
     * wheel with its spokes in clumps; at twice as many they run together
     * into the six arms of the star.
     */
    const val OUTER = 72

    /** On the one that turns the other way. */
    const val INNER = 66

    /** The rays the two make between them. */
    const val POINTS = OUTER - INNER

    /** How far each wheel turns in a minute, in degrees: three of its own periods. */
    const val OUTER_TURN = 3 * 360.0 / OUTER
    const val INNER_TURN = 3 * 360.0 / INNER

    /** Where the clockwise wheel stands [seconds] into a minute, degrees clockwise from twelve. */
    fun outerAt(seconds: Double): Double = OUTER_TURN * seconds / 60.0

    /** And the other, which goes anticlockwise. */
    fun innerAt(seconds: Double): Double = -INNER_TURN * seconds / 60.0

    /** Where the star's rays are, [seconds] into a minute: [POINTS] bearings, clockwise from twelve. */
    fun rays(seconds: Double): DoubleArray {
        val first = (OUTER * outerAt(seconds) - INNER * innerAt(seconds)) / POINTS
        return DoubleArray(POINTS) { m -> ((first + 360.0 * m / POINTS) % 360.0 + 360.0) % 360.0 }
    }

    /** Whether the lamp shows through both wheels along the bearing [deg], [seconds] into a minute. */
    fun through(deg: Double, seconds: Double): Boolean =
        open(deg - outerAt(seconds), OUTER) && open(deg - innerAt(seconds), INNER)

    /** Whether a wheel of [spokes] standing at nought is open along [deg]: the first half of each period is the slit. */
    private fun open(deg: Double, spokes: Int): Boolean {
        val period = 360.0 / spokes
        val into = ((deg % period) + period) % period
        return into < period / 2
    }

    /**
     * The star in its window, about ([cx], [cy]) and [radius] across the
     * window's glass, [seconds] into the minute, in [lit].
     *
     * The glow first, a lamp behind frosted glass; then the light that
     * gets through both wheels, which is the first wheel's slits with the
     * second wheel's spokes taken out of them — taken out, and not kept
     * where the second's slits are, because a canvas only applies a way
     * of combining where something is drawn: kept-where-both drawn with
     * the second wheel's slits left the first wheel's light alone in
     * every gap between them, and the star never formed. Then the hub the
     * wheels turn on, which hides the middle, where any two sets of
     * spokes are a smear.
     */
    fun draw(canvas: Canvas, cx: Float, cy: Float, radius: Float, seconds: Double, lit: Int, dark: Int, scratch: Scratch) {
        val paint = scratch.paint
        paint.style = Paint.Style.FILL
        paint.xfermode = null
        // The lamp, through frosted glass: brightest in the middle.
        paint.shader = RadialGradient(
            cx, cy, radius * GLOW_REACH,
            intArrayOf(withAlpha(lit, GLOW_ALPHA), withAlpha(lit, GLOW_ALPHA / 3), withAlpha(lit, 0)),
            floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius * GLOW_REACH, paint)
        paint.shader = null

        scratch.box.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val layer = canvas.saveLayer(scratch.box, null)
        // The light itself: hottest, nearly white, at the middle, the
        // neon's orange through most of it, and deeper towards the rim.
        paint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(hotter(lit, 0.65f), lit, deeper(lit)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        wheel(scratch.path, scratch.box, OUTER, outerAt(seconds))
        canvas.drawPath(scratch.path, paint)
        paint.shader = null
        paint.xfermode = TAKE_OUT
        // The second wheel's spokes: its slits, half a period on.
        wheel(scratch.path, scratch.box, INNER, innerAt(seconds) + 180.0 / INNER)
        canvas.drawPath(scratch.path, paint)
        // And fading towards the rim of the window, as a lamp's light does.
        paint.xfermode = KEEP_WHERE_BOTH
        paint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x66FFFFFF),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null
        paint.xfermode = null
        canvas.restoreToCount(layer)

        // The hub, and the rim of the window.
        paint.color = dark
        canvas.drawCircle(cx, cy, radius * HUB, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * RIM
        paint.color = withAlpha(lit, RIM_ALPHA)
        canvas.drawCircle(cx, cy, radius + paint.strokeWidth / 2f, paint)
        paint.style = Paint.Style.FILL
    }

    /** One wheel's slits as wedges from the middle, the wheel standing at [at] degrees clockwise from twelve. */
    private fun wheel(path: Path, box: RectF, spokes: Int, at: Double) {
        path.reset()
        val period = 360f / spokes
        val cx = box.centerX()
        val cy = box.centerY()
        for (j in 0 until spokes) {
            // A canvas counts its angles from three o'clock.
            val from = (at + j * period - 90.0).toFloat()
            path.moveTo(cx, cy)
            path.arcTo(box, from, period / 2f)
            path.close()
        }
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
        val path = Path()
        val box = RectF()
    }

    private val KEEP_WHERE_BOTH = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    private val TAKE_OUT = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

    /** How far the glow reaches, in window radii, and how strong it is at the middle. */
    private const val GLOW_REACH = 1.35f
    private const val GLOW_ALPHA = 110

    /** The hub's size, in window radii. */
    const val HUB = 0.13f

    /** The window's rim: how thick, in window radii, and how faint. */
    private const val RIM = 0.045f
    private const val RIM_ALPHA = 90
}
