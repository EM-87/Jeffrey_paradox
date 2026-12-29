package com.em87.weirdclock

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.em87.weirdclock.DeepGlobe.World
import com.em87.weirdclock.DeepTime.Station
import com.em87.weirdclock.DeepTime.over
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What [DeepTime] looks like on the planetarium's dial: the white of the
 * beginning, the galaxy seen from outside, the cloud the planets came out
 * of, each of them as it was, and the dark at the end.
 *
 * Worked out from where in time it is, like the rest of the sky, so that it
 * can be gone through either way and stopped anywhere. What happens at a
 * station by itself, a rock falling or a ring coming together, goes by how
 * long the sky has rested on it, and is over in [EVENT_MS]: a dial that
 * stands still is not drawn again.
 *
 * Symbols, as the orbits are. The planets are as big as a dot has to be to
 * be seen, and the one something happens to is brought nearer while it does,
 * and is a globe with its map on it, see [DeepGlobe]; the giant Sun is as
 * wide as the ring of the Earth because that is how far it gets.
 */
internal object DeepDial {

    /** How far the sky is drawn in, for the ring of all there is to be told of to go round it. */
    const val ZOOM = 0.93f

    /** Where that ring is, in radii of the dial. */
    const val RAIL = 0.955f

    /** In how long whatever happens at a station has happened. */
    const val EVENT_MS = 5_200f

    /**
     * One frame of it: where the sky stands and how far it has gone since the
     * frame before; the station it rests on, or has just left, for how long it
     * rested there, and how much of what happens there shows.
     */
    class Moment(
        val s: Double,
        val went: Double = 0.0,
        val told: Station? = null,
        val toldMs: Float = 0f,
        val shows: Float = 0f
    )

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val points = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; isDither = true }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val oval = RectF()

    /** How much of the sky at [s] is not the calendar's, at its zoom. */
    fun zoomAt(s: Double): Float = 1f - (1f - ZOOM) * (1f - DeepTime.calendarShare(s).toFloat())

    /**
     * The sky at a [Moment], as much of it as is not the calendar's, on the
     * [face]; [longitudeOf] says where the calendar left the planets.
     */
    fun draw(
        canvas: Canvas, resources: Resources, cx: Float, cy: Float, r: Float, theme: ClockTheme, face: Path, fade: Float,
        at: Moment, longitudeOf: (Orrery.Body) -> Double
    ) {
        val a = ((1.0 - DeepTime.calendarShare(at.s)) * fade).toFloat()
        if (a <= 0.004f) return
        val sheet = DeepGlobe.sheet(resources)
        byDayOrNight(theme)
        canvas.save()
        canvas.clipPath(face)
        fill.color = mix(theme.face, Color.BLACK, over(DeepTime.wrapped(at.s), 8.5, 10.0).toFloat())
        fill.alpha = (255 * a).toInt()
        canvas.drawPath(face, fill)
        val fog = DeepTime.fog(at.s).toFloat()
        if (fog < 1f) {
            drawStars(canvas, cx, cy, r, theme, at, a)
            drawGalaxies(canvas, cx, cy, r, theme, at, a)
            drawDisc(canvas, cx, cy, r, theme, at, a)
            drawVeil(canvas, cx, cy, r, theme, at, a)
            drawOrbits(canvas, cx, cy, r, theme, at, a)
            drawSun(canvas, sheet, cx, cy, r, theme, at, a)
            drawBodies(canvas, sheet, cx, cy, r, theme, at, a, longitudeOf)
            drawStarGoingBy(canvas, cx, cy, r, theme, at, a)
            drawHole(canvas, cx, cy, r, theme, at, a)
        }
        if (fog > 0f) drawFog(canvas, sheet, cx, cy, r, theme, face, DeepTime.heat(at.s).toFloat(), a, fog)
        val begun = DeepTime.begun(at.s).toFloat()
        if (begun > 0f) glow(canvas, cx, cy, r * 1.32f * begun, night(Color.WHITE, theme), a, solid = 0.8f)
        drawRail(canvas, cx, cy, r, theme, at.s, a, maxOf(fog, begun))
        canvas.restore()
    }

    // ----------------------------------------------------------- the ring

    /** Whether what is told of happens on the lower half of the sky, for what is written over it to be on the other. */
    fun isBelow(at: Moment, longitudeOf: (Orrery.Body) -> Double): Boolean {
        val body = subject(at.told) ?: return false
        return sin(Math.toRadians(longitudeAt(body, at.s, longitudeOf))) < 0.0
    }

    /** All there is to be told of, a dot each, the calendar's an open one at the top; and where the sky stands. */
    private fun drawRail(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, s: Double, a: Float, white: Float) {
        val ink = mix(theme.numeral, night(0xFF39414F.toInt(), theme), white)
        for (place in -DeepTime.PAST..DeepTime.FUTURE) {
            val angle = Math.toRadians(DeepTime.angleOf(place.toDouble()))
            val x = cx + (r * RAIL * sin(angle)).toFloat()
            val y = cy - (r * RAIL * cos(angle)).toFloat()
            if (place == 0) {
                stroke.color = ink
                stroke.alpha = (200 * a).toInt()
                stroke.strokeWidth = r * 0.005f
                canvas.drawCircle(x, y, r * 0.0125f, stroke)
                continue
            }
            fill.color = ink
            fill.alpha = (130 * a).toInt()
            canvas.drawCircle(x, y, r * 0.0075f, fill)
        }
        val angle = Math.toRadians(DeepTime.angleOf(s))
        val x = cx + (r * RAIL * sin(angle)).toFloat()
        val y = cy - (r * RAIL * cos(angle)).toFloat()
        fill.color = ink
        fill.alpha = (60 * a).toInt()
        canvas.drawCircle(x, y, r * 0.03f, fill)
        fill.alpha = (255 * a).toInt()
        canvas.drawCircle(x, y, r * 0.0175f, fill)
    }

    // ------------------------------------------------------------- light

    /** The globes taken down with the dial at night, as whatever else is drawn here is by its colour. */
    fun byDayOrNight(theme: ClockTheme) {
        picture.colorFilter = if (theme.dimmed) LightingColorFilter(night(Color.WHITE, theme) and 0xFFFFFF, 0) else null
    }

    /** Light round a point, or a ball of it: whole out to [solid] of the way, and from there down to nothing without an edge to be seen. */
    fun glow(canvas: Canvas, x: Float, y: Float, radius: Float, colour: Int, a: Float, solid: Float = 0f) {
        if (radius < 0.5f || a <= 0.002f) return
        val c = colour and 0xFFFFFF
        for (n in 0..4) {
            glowColours[n] = ((255 * a.coerceAtMost(1f) * GLOW_LIGHT[n]).toInt() shl 24) or c
            glowStops[n] = solid + (1f - solid) * n / 4f
        }
        shade.shader = RadialGradient(x, y, radius, glowColours, glowStops, Shader.TileMode.CLAMP)
        shade.alpha = 255
        canvas.drawCircle(x, y, radius, shade)
        shade.shader = null
    }

    private val glowColours = IntArray(5)
    private val glowStops = FloatArray(5)
    private val GLOW_LIGHT = floatArrayOf(1f, 0.84f, 0.5f, 0.17f, 0f)

    /** A globe of [DeepGlobe]'s, as wide as [radius] each way. */
    fun put(canvas: Canvas, map: Bitmap, x: Float, y: Float, radius: Float, a: Float) {
        if (a <= 0.002f) return
        picture.alpha = (255 * a.coerceAtMost(1f)).toInt()
        oval.set(x - radius, y - radius, x + radius, y + radius)
        canvas.drawBitmap(map, null, oval, picture)
    }

    /** The one something happens to, what falls on it, its moon, and what is as wide as the sky. */
    private val globe by lazy { DeepGlobe.Ball(176) }
    private val falling by lazy { DeepGlobe.Ball(72) }
    private val moon by lazy { DeepGlobe.Ball(56) }
    private val wide by lazy { DeepGlobe.Ball(224) }

    // ----------------------------------------------- the beginning, all light

    /**
     * Nothing but light: white, and as it cools down to three thousand
     * degrees the colour of a lamp's wire. By then it is not the same all
     * over, by a part in a hundred thousand: it is what everything there is
     * grew from. What is drawn is what there is, as WMAP found it all over
     * the sky, with the cold spot of Eridanus not far from the middle; shown, as it
     * always is, as much more than it is. And as it goes it goes red.
     */
    private fun drawFog(
        canvas: Canvas, sheet: IntArray, cx: Float, cy: Float, r: Float, theme: ClockTheme, face: Path, heat: Float, a: Float, fog: Float
    ) {
        val warm = if (heat < 0.5f) mix(LAMP, LAMP_HOT, heat * 2f) else mix(LAMP_HOT, Color.WHITE, heat * 2f - 1f)
        fill.color = night(warm, theme)
        fill.alpha = (255 * a * fog).toInt()
        canvas.drawPath(face, fill)
        val seen = 1f - (heat * 2.4f).coerceAtMost(1f)
        // A little more than the dial, for the edge of the ball not to be in it.
        if (seen > 0f) put(canvas, wide.look(FIRST_LIGHT, sheet), cx, cy, r * 1.09f, a * fog * seen)
        if (fog >= 1f) return
        fill.color = night(0xFF5E1206.toInt(), theme)
        fill.alpha = (255 * a * fog * (1f - fog)).toInt()
        canvas.drawPath(face, fill)
    }

    private val FIRST_LIGHT = DeepGlobe.Look(World.FIRST_LIGHT, flat = true)

    // ----------------------------------------------------- stars, galaxies

    private fun drawStars(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val out = DeepTime.stars(at.s).toFloat()
        val red = DeepTime.redness(at.s).toFloat()
        if (out > 0f) for (n in 0 until STARS) {
            val warmth = stars[n * 5 + 3]
            val there = ((out - stars[n * 5 + 4] * 0.88f) / 0.12f).coerceIn(0f, 1f) * ((warmth - red + 0.08f) / 0.08f).coerceIn(0f, 1f)
            if (there <= 0f) continue
            val size = stars[n * 5 + 2]
            points.color = night(starColour(warmth), theme)
            points.alpha = ((95 + 160 * size) * a * there).toInt()
            points.strokeWidth = r * (0.0036f + 0.0085f * size * size)
            canvas.drawPoint(cx + r * stars[n * 5], cy + r * stars[n * 5 + 1], points)
        }
        // The farthest galaxy there is a picture of: a red smudge, found and ringed.
        if (at.told == Station.FIRST_GALAXIES && at.shows > 0f) {
            val x = cx + r * 0.3f
            val y = cy - r * 0.22f
            val come = over(at.toldMs.toDouble(), 200.0, 1_400.0).toFloat() * at.shows * a
            for (k in 3 downTo 1) {
                fill.color = night(0xFFFF8A5A.toInt(), theme)
                fill.alpha = (75 * come).toInt()
                oval.set(x - r * 0.011f * k, y - r * 0.007f * k, x + r * 0.011f * k, y + r * 0.007f * k)
                canvas.drawOval(oval, fill)
            }
            val ring = over(at.toldMs.toDouble(), 1_400.0, 2_600.0).toFloat()
            stroke.color = theme.numeral
            stroke.alpha = (190 * ring * at.shows * a).toInt()
            stroke.strokeWidth = r * 0.004f
            canvas.drawCircle(x, y, r * (0.16f - 0.09f * ring), stroke)
        }
        val last = DeepTime.lastStar(at.s).toFloat() *
            if (at.told == Station.LAST_STAR) 1f - at.shows * over(at.toldMs.toDouble(), 2_600.0, 4_400.0).toFloat() else 1f
        if (last > 0f) {
            val x = cx + r * 0.24f
            val y = cy - r * 0.3f
            // Its last light comes and goes.
            val beat = if (at.told == Station.LAST_STAR) 1f - 0.35f * at.shows * (0.5f - 0.5f * cos(at.toldMs / 210f)) else 1f
            fill.color = night(0xFFFF5A32.toInt(), theme)
            fill.alpha = (55 * last * beat * a).toInt()
            canvas.drawCircle(x, y, r * 0.034f, fill)
            fill.alpha = (255 * last * beat * a).toInt()
            canvas.drawCircle(x, y, r * 0.0125f, fill)
        }
    }

    private fun starColour(warmth: Float): Int = when {
        warmth < 0.35f -> mix(0xFFA9C4FF.toInt(), Color.WHITE, warmth / 0.35f)
        warmth < 0.7f -> mix(Color.WHITE, 0xFFFFE2B0.toInt(), (warmth - 0.35f) / 0.35f)
        else -> mix(0xFFFFE2B0.toInt(), 0xFFFF9A6A.toInt(), (warmth - 0.7f) / 0.3f)
    }

    private fun drawGalaxies(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val ours = DeepTime.galaxy(at.s).toFloat() * a
        if (ours > 0f) {
            val near = DeepTime.galaxyNearness(at.s).toFloat()
            // In towards where the Sun is to be, two thirds of the way out along an arm.
            val size = r * 0.66f * exp(1.9f * near)
            drawSpiral(canvas, cx - size * 0.42f * near, cy + size * 0.2f * near, size, 0.52f, -24f, at.s * 0.7, ours, theme, r)
            if (at.told == Station.SWALLOWED && at.shows > 0f) {
                drawSwallowed(canvas, cx, cy, r, theme, at.toldMs, ours * at.shows)
            }
        }
        val other = DeepTime.andromeda(at.s).toFloat()
        if (other > 0f) {
            val by = if (at.told == Station.ANDROMEDA) at.shows * over(at.toldMs.toDouble(), 0.0, EVENT_MS.toDouble()).toFloat() else 0f
            val away = 1f - other
            drawSpiral(
                canvas, cx + r * (0.34f + 0.7f * away - 0.2f * by), cy - r * (0.3f + 0.7f * away - 0.12f * by),
                r * 0.78f, 0.36f, 38f, at.s * 0.5 + by * 0.25, other * a, theme, r
            )
        }
    }

    /** A spiral of stars: [radius] of it on the glass, leaning to show [tilt] of its width, and turned round by [turn] degrees. */
    private fun drawSpiral(
        canvas: Canvas, x: Float, y: Float, radius: Float, tilt: Float, turn: Float, spin: Double, a: Float, theme: ClockTheme, r: Float
    ) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(turn)
        canvas.save()
        canvas.scale(1f, tilt + 0.08f)
        glow(canvas, 0f, 0f, radius * 1.02f, night(0xFF6D86C8.toInt(), theme), 0.17f * a)
        glow(canvas, 0f, 0f, radius * 0.42f, night(0xFFFFE2B4.toInt(), theme), 0.42f * a)
        canvas.restore()
        for (group in 0..2) {
            val from = GROUPS[group]
            val until = GROUPS[group + 1]
            var used = 0
            for (n in from until until) {
                val angle = grains[n * 2 + 1] + spin
                val out = grains[n * 2] * radius
                scratch[used++] = (out * cos(angle)).toFloat()
                scratch[used++] = (out * sin(angle)).toFloat() * tilt
            }
            points.color = night(GROUP_COLOURS[group], theme)
            points.alpha = (GROUP_LIGHT[group] * a).toInt()
            points.strokeWidth = r * GROUP_SIZE[group]
            canvas.drawPoints(scratch, 0, used, points)
        }
        canvas.restore()
    }

    /** A smaller one that comes round into ours and is drawn out into a stream of it. */
    private fun drawSwallowed(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, ms: Float, a: Float) {
        val come = over(ms.toDouble(), 0.0, 4_600.0)
        fun at(p: Double): Pair<Float, Float> {
            val out = 0.74 - 0.52 * p
            val angle = 2.5 + 4.6 * p
            val x = out * cos(angle)
            val y = out * sin(angle) * 0.52
            return (cx + r * (x * 0.91 + y * 0.41)).toFloat() to (cy + r * (y * 0.91 - x * 0.41)).toFloat()
        }
        points.color = night(0xFFBFE0FF.toInt(), theme)
        points.strokeWidth = r * 0.0046f
        for (n in 0 until STREAM) {
            val behind = come - 0.62 * (n + 0.5) / STREAM * come
            val (x, y) = at(behind)
            val stray = 0.011f + 0.03f * n / STREAM
            points.alpha = (185 * a * (1f - 0.55f * n / STREAM)).toInt()
            canvas.drawPoint(x + r * stray * motes[n * 3], y + r * stray * motes[n * 3 + 1], points)
        }
        val (x, y) = at(come)
        val left = (1.0 - 0.85 * come).toFloat()
        for (k in 4 downTo 1) {
            fill.color = night(0xFFD8E8FF.toInt(), theme)
            fill.alpha = (62 * a * left).toInt()
            canvas.drawCircle(x, y, r * 0.016f * k * (0.5f + 0.5f * left), fill)
        }
    }

    // ------------------------------------------- the cloud, and what it leaves

    private fun drawDisc(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val there = DeepTime.disc(at.s).toFloat() * a
        if (there <= 0f) return
        for (n in 0 until RINGS) {
            val out = (n + 0.5f) / RINGS
            // Swept clean where a planet has come together.
            var left = 1f
            for (body in Orrery.planets) {
                val off = abs(out - Orrery.ringFraction(body) * ZOOM)
                if (off < 0.05f) left = minOf(left, 1f - DeepTime.thereIs(body, at.s).toFloat() * (1f - off / 0.05f))
            }
            val edge = ((0.95f - out) / 0.2f).coerceIn(0f, 1f) * (out / 0.07f).coerceIn(0f, 1f)
            val light = 0.62f * there * left * grain[n] * (1.1f - 0.72f * out) * edge
            discColours[n] = ((255 * light).toInt().coerceIn(0, 255) shl 24) or
                (night(mix(0xFFFFC27A.toInt(), 0xFF7A4630.toInt(), sqrt(out)), theme) and 0xFFFFFF)
            discStops[n] = out
        }
        shade.shader = RadialGradient(cx, cy, r, discColours, discStops, Shader.TileMode.CLAMP)
        shade.alpha = 255
        canvas.drawCircle(cx, cy, r, shade)
        shade.shader = null
        var used = 0
        for (n in 0 until MOTES) {
            val out = 0.09 + 0.8 * abs(motes[n * 3])
            val angle = motes[n * 3 + 1] * PI + DeepTime.turns(at.s) * 2.0 * PI * (0.366 / out).pow(1.5)
            scratch[used++] = cx + (r * out * cos(angle)).toFloat()
            scratch[used++] = cy - (r * out * sin(angle)).toFloat()
        }
        points.color = night(0xFFFFDDA6.toInt(), theme)
        points.alpha = (120 * there).toInt()
        points.strokeWidth = r * 0.0055f
        canvas.drawPoints(scratch, 0, used, points)
    }

    private val discColours = IntArray(RINGS)
    private val discStops = FloatArray(RINGS)

    /** What the Sun lets go of at the end: thin, and gone in no time. */
    private fun drawVeil(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val shows = DeepTime.veilShows(at.s).toFloat() * a
        if (shows <= 0f) return
        val out = r * (0.36f + 0.62f * DeepTime.veil(at.s).toFloat())
        for (n in VEIL_STOPS.indices) {
            veilColours[n] = ((255 * shows * VEIL_LIGHT[n]).toInt() shl 24) or (night(VEIL_COLOURS[n], theme) and 0xFFFFFF)
        }
        shade.shader = RadialGradient(cx, cy, out * 1.04f, veilColours, VEIL_STOPS, Shader.TileMode.CLAMP)
        shade.alpha = 255
        canvas.drawCircle(cx, cy, out * 1.04f, shade)
        shade.shader = null
        // In threads, as they are.
        points.color = night(0xFFFFB79A.toInt(), theme)
        points.strokeWidth = r * 0.004f
        for (n in 0 until MOTES) {
            val far = out * (0.6f + 0.36f * abs(motes[n * 3]))
            val angle = motes[n * 3 + 1] * PI
            points.alpha = (120 * shows * abs(motes[n * 3 + 2])).toInt()
            canvas.drawPoint(cx + (far * cos(angle)).toFloat(), cy + (far * sin(angle)).toFloat(), points)
        }
    }

    /** From the middle of it out: green where it is lit hardest, and red at the edge. */
    private val VEIL_STOPS = floatArrayOf(0f, 0.38f, 0.56f, 0.7f, 0.82f, 0.9f, 1f)
    private val VEIL_LIGHT = floatArrayOf(0.1f, 0.13f, 0.34f, 0.3f, 0.42f, 0.2f, 0f)
    private val VEIL_COLOURS = intArrayOf(
        0xFF6FE0D2.toInt(), 0xFF6FE0D2.toInt(), 0xFF6FE0D2.toInt(), 0xFFB0B49C.toInt(), 0xFFFF8A66.toInt(), 0xFFE0523C.toInt(), 0xFFB03A30.toInt()
    )
    private val veilColours = IntArray(VEIL_STOPS.size)

    private fun drawOrbits(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val held = 1f - DeepTime.adrift(at.s).toFloat()
        if (held <= 0f) return
        stroke.color = theme.minorTick
        stroke.strokeWidth = r * 0.0032f
        for (body in Orrery.planets) {
            val there = DeepTime.thereIs(body, at.s).toFloat()
            stroke.alpha = (78 * a * there * held * DeepTime.daylight(at.s).toFloat()).toInt()
            if (stroke.alpha > 0) canvas.drawCircle(cx, cy, ringOf(body, r, at.s), stroke)
        }
    }

    private fun ringOf(body: Orrery.Body, r: Float, s: Double): Float =
        Orrery.ringFraction(body) * r * zoomAt(s) * (1f + (DeepTime.spread(s).toFloat() - 1f) * 0.75f)

    // --------------------------------------------------------------- the Sun

    private fun drawSun(canvas: Canvas, sheet: IntArray, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val light = DeepTime.sunLight(at.s).toFloat() * a
        if (light <= 0f) return
        // The last total eclipse is one the Moon does not make: brought near to be seen.
        val eclipse = if (at.told == Station.ECLIPSE) at.shows else 0f
        val size = r * SUN * DeepTime.sunSize(at.s).toFloat() * (1f + 1.6f * eclipse)
        val red = DeepTime.sunRed(at.s).toFloat()
        val white = DeepTime.sunWhite(at.s).toFloat()
        val colour = mix(mix(OrreryDial.sunColour(theme), night(0xFFE8531E.toInt(), theme), red), night(0xFFF2F7FF.toInt(), theme), white)
        val swollen = maxOf(((size / r - 0.09f) / 0.2f).coerceIn(0f, 1f), eclipse)
        fill.color = colour
        fill.alpha = (60 * light * (1f - swollen)).toInt()
        canvas.drawCircle(cx, cy, size * 1.75f, fill)
        glow(canvas, cx, cy, size * (2.6f - 1.2f * swollen), colour, 0.62f * light * maxOf(swollen, white), solid = 0.34f + 0.3f * swollen)
        fill.alpha = (255 * light).toInt()
        canvas.drawCircle(cx, cy, size, fill)
        // A giant is seen into: a few cells of it, each wider than the Sun it
        // was, and no edge to speak of.
        if (red > 0f && size > r * 0.07f) {
            canvas.save()
            canvas.rotate((-at.s * 70.0 % 360.0).toFloat(), cx, cy)
            put(canvas, wide.look(GIANT, sheet), cx, cy, size * 1.01f, light * red)
            canvas.restore()
        }
        if (at.told == Station.GIANT && at.shows > 0f) {
            // The Earth, going: a spark in the edge of it, and then not.
            val left = (1f - over(at.toldMs.toDouble(), 300.0, 3_000.0).toFloat()) * at.shows
            val x = cx + size * 0.93f * cos(0.7f)
            val y = cy - size * 0.93f * sin(0.7f)
            glow(canvas, x, y, r * 0.09f, night(0xFFFFF0C8.toInt(), theme), 0.75f * left * a)
            fill.color = night(0xFFFFF6DC.toInt(), theme)
            fill.alpha = (255 * left * a).toInt()
            canvas.drawCircle(x, y, r * 0.02f * left, fill)
        }
        if (eclipse > 0f) {
            // Across it, and it does not cover it: a ring of light is left.
            val come = over(at.toldMs.toDouble(), 300.0, 3_600.0).toFloat()
            fill.color = Color.BLACK
            fill.alpha = (255 * a * eclipse).toInt()
            val off = size * 2.4f * (1f - come)
            canvas.drawCircle(cx - off, cy + off * 0.35f, size * 0.87f, fill)
        }
    }

    private val GIANT = DeepGlobe.Look(World.GIANT, lat = 12f, lon = 20f)

    // ----------------------------------------------------------- the planets

    private fun drawBodies(
        canvas: Canvas, sheet: IntArray, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float, longitudeOf: (Orrery.Body) -> Double
    ) {
        val near = subject(at.told)
        val lit = a * DeepTime.daylight(at.s).toFloat()
        // The one it is about over all the others, whichever is further out.
        for (pass in 0..1) for ((index, body) in Orrery.planets.withIndex()) {
            val mine = body == near && at.shows > 0f
            if (mine != (pass == 1)) continue
            var there = DeepTime.thereIs(body, at.s).toFloat()
            if (there <= 0f) continue
            val matter = if (at.told == Station.MATTER) at.shows * over(at.toldMs.toDouble(), 300.0, 2_400.0).toFloat() else 0f
            val ring = ringOf(body, r, at.s)
            val rate = 365.25 / Orrery.periodDays(body)
            val longitude = longitudeAt(body, at.s, longitudeOf)
            val loose = r * 0.075f * DeepTime.adrift(at.s).toFloat()
            val angle = Math.toRadians(longitude)
            val x = cx + (ring * cos(angle)).toFloat() + loose * motes[index * 7]
            val y = cy - (ring * sin(angle)).toFloat() + loose * motes[index * 7 + 1]
            val dot = OrreryDial.dotRadius(body, r, zoomAt(at.s)) * sqrt(there)
            if (matter > 0f) {
                drawGrains(canvas, x, y, dot, r, theme, index, matter, at.toldMs, lit)
                there *= 1f - matter
            }
            if (mine) {
                val radius = dot + (nearRadius(body, r, ring) - dot) * at.shows
                Globe(canvas, sheet, x, y, radius, angle, r, theme, at, lit).draw(body)
                if (body == Orrery.Body.EARTH) drawMoon(canvas, sheet, x, y, radius, at.shows, angle, r, theme, at, lit, longitudeOf)
                continue
            }
            val dim = lit * there * (if (near != null) 1f - 0.5f * at.shows else 1f)
            val colour = colourAt(body, theme, at)
            val swept = at.went * TURN_DEGREES * rate
            val wide = Math.toDegrees(2.0 * dot / ring)
            if (abs(swept) > wide) {
                drawStreak(canvas, cx, cy, ring, longitude, dot, swept, wide, colour, dim)
                continue
            }
            if (body == Orrery.Body.SATURN) {
                stroke.color = colour
                stroke.alpha = (210 * dim * DeepTime.rings(at.s).toFloat()).toInt()
                stroke.strokeWidth = dot * 0.34f
                oval.set(x - dot * 2.1f, y - dot * 0.55f, x + dot * 2.1f, y + dot * 0.55f)
                canvas.drawOval(oval, stroke)
            }
            fill.color = colour
            fill.alpha = (255 * dim).toInt()
            canvas.drawCircle(x, y, dot, fill)
            if (body == Orrery.Body.MARS) {
                stroke.color = colour
                stroke.alpha = (200 * dim * ringOfMars(at.s)).toInt()
                stroke.strokeWidth = dot * 0.2f
                oval.set(x - dot * 2f, y - dot * 0.6f, x + dot * 2f, y + dot * 0.6f)
                if (stroke.alpha > 0) canvas.drawOval(oval, stroke)
            }
            if (body == Orrery.Body.EARTH) drawMoon(canvas, sheet, x, y, dot, 0f, angle, r, theme, at, dim, longitudeOf)
        }
    }

    /** How big it is brought near: clear of the Sun on one side and of the ring of all there is on the other, and Saturn with its own. */
    fun nearRadius(body: Orrery.Body, r: Float, ring: Float): Float {
        val room = r * (RAIL - 0.035f) - ring
        return minOf(r * CLOSE, ring - r * 0.08f, if (body == Orrery.Body.SATURN) room / RINGS_OUT else room)
    }

    /** Where round the Sun [body] is there, from where the calendar left it. */
    private fun longitudeAt(body: Orrery.Body, s: Double, longitudeOf: (Orrery.Body) -> Double): Double =
        longitudeOf(body) + DeepTime.turns(s) * 360.0 * (365.25 / Orrery.periodDays(body))

    /** Whom a station is about: the body it happens to, and the Earth for where its own axis points. */
    private fun subject(told: Station?): Orrery.Body? = if (told == Station.VEGA) Orrery.Body.EARTH else told?.body

    /** Mars with a ring, for some tens of millions of years. */
    private fun ringOfMars(s: Double): Float = DeepTime.wrapped(s).let { over(it, 3.0, 3.1) * (1.0 - over(it, 4.0, 4.6)) }.toFloat()

    /** What goes too fast to be a dot, as the streak an eye makes of it: see [OrreryDial]. */
    private fun drawStreak(
        canvas: Canvas, cx: Float, cy: Float, ring: Float, longitude: Double, dot: Float, swept: Double, wide: Double, colour: Int, a: Float
    ) {
        val past = (abs(swept) - wide).coerceAtMost(360.0)
        stroke.color = colour
        stroke.alpha = (255 * a * (wide / (wide + past)).pow(1.0 / 2.2)).toInt()
        stroke.strokeWidth = dot * 2f
        if (past >= 360.0) {
            canvas.drawCircle(cx, cy, ring, stroke)
            return
        }
        oval.set(cx - ring, cy - ring, cx + ring, cy + ring)
        canvas.drawArc(oval, -longitude.toFloat(), (if (swept < 0) -past else past).toFloat(), false, stroke)
    }

    /** The colour it has as a dot: its own, and for the Earth and a young one what it was made of then. */
    private fun colourAt(body: Orrery.Body, theme: ClockTheme, at: Moment): Int {
        val own = OrreryDial.colourOf(body, theme)
        val hot = DeepTime.molten(at.s).toFloat()
        return when (body) {
            Orrery.Body.EARTH -> earthColour(theme, at, own)
            Orrery.Body.MERCURY, Orrery.Body.VENUS, Orrery.Body.MARS -> mix(own, night(0xFFE0592A.toInt(), theme), hot * 0.6f)
            else -> own
        }
    }

    private fun earthColour(theme: ClockTheme, at: Moment, own: Int): Int {
        var c = mix(own, night(0xFFC58B52.toInt(), theme), hazeNow(at) * 0.8f)
        c = mix(c, night(0xFFDC4A1C.toInt(), theme), DeepTime.molten(at.s).toFloat())
        c = mix(c, night(0xFFE9F2FF.toInt(), theme), ((DeepTime.ice(at.s).toFloat() - 0.4f) / 0.5f).coerceIn(0f, 1f))
        c = mix(c, night(0xFFB98A5C.toInt(), theme), DeepTime.bare(at.s).toFloat())
        return mix(c, night(0xFFEDEAE2.toInt(), theme), steamNow(at))
    }

    /** The haze as it clears, for whoever stands there to see it; and the seas as they go. */
    private fun hazeNow(at: Moment): Float {
        val then = DeepTime.haze(at.s).toFloat()
        if (at.told != Station.OXYGEN) return then
        return then + (1f - over(at.toldMs.toDouble(), 500.0, 3_800.0).toFloat() * 0.96f - then) * at.shows
    }

    private fun steamNow(at: Moment): Float {
        val then = DeepTime.steam(at.s).toFloat()
        if (at.told != Station.SEAS) return then
        return then + (over(at.toldMs.toDouble(), 500.0, 4_200.0).toFloat() - then) * at.shows
    }

    /** Where the last of it goes, if the stuff it is made of does not last. */
    private fun drawGrains(
        canvas: Canvas, x: Float, y: Float, dot: Float, r: Float, theme: ClockTheme, index: Int, gone: Float, ms: Float, a: Float
    ) {
        val left = 1f - over(ms.toDouble(), 1_800.0, 4_800.0).toFloat()
        if (left <= 0f) return
        points.color = OrreryDial.colourOf(Orrery.planets[index], theme)
        points.alpha = (220 * a * left).toInt()
        points.strokeWidth = r * 0.005f
        for (n in 0 until 22) {
            val k = (index * 22 + n) % MOTES
            val out = dot * (0.9f + 2.6f * gone)
            canvas.drawPoint(x + out * motes[k * 3], y + out * motes[k * 3 + 1], points)
        }
    }

    /**
     * The Moon round the Earth, that is a [radius] wide and brought so
     * [near]: before it was made nothing, and at the station it is made at,
     * what was thrown up coming together. Near, it is as big as it is against
     * the Earth, if not as far off as it is by a long way.
     */
    private fun drawMoon(
        canvas: Canvas, sheet: IntArray, x: Float, y: Float, radius: Float, near: Float, sunAngle: Double, r: Float, theme: ClockTheme,
        at: Moment, a: Float, longitudeOf: (Orrery.Body) -> Double
    ) {
        val out = DeepTime.moonOut(at.s).toFloat()
        val far = Orrery.MOON_RING * r * zoomAt(at.s) * out
        val ring = far + (radius * MOON_NEAR * out - far) * near
        val dot = OrreryDial.dotRadius(Orrery.Body.MOON, r, zoomAt(at.s))
        val size = dot + (radius * MOON_SIZE - dot) * near
        val turned = DeepTime.turns(at.s) * 360.0 * (365.25 / Orrery.periodDays(Orrery.Body.MOON))
        val angle = Math.toRadians(longitudeOf(Orrery.Body.MOON) + turned)
        var there = DeepTime.thereIs(Orrery.Body.MOON, at.s).toFloat()
        if (at.told == Station.MOON && at.shows > 0f && at.toldMs > HIT_MS) {
            val since = (at.toldMs - HIT_MS).toDouble()
            val gathered = over(since, 900.0, 3_700.0).toFloat()
            val thrown = over(since, 0.0, 900.0).toFloat()
            points.color = night(0xFFFFB070.toInt(), theme)
            points.alpha = (235 * a * at.shows * (1f - 0.9f * gathered)).toInt()
            points.strokeWidth = r * 0.0075f
            for (n in 0 until MOTES) {
                val from = motes[n * 3 + 1] * PI + since / 1_500.0
                val to = from + turnTo(from, angle) * gathered
                val off = (radius + (ring - radius) * thrown) * (1f + 0.2f * motes[n * 3] * (1f - gathered))
                canvas.drawPoint(x + (off * cos(to)).toFloat(), y - (off * sin(to)).toFloat(), points)
            }
            there = maxOf(there, gathered * at.shows)
        }
        if (there <= 0f) return
        val swept = abs(at.went * TURN_DEGREES * 13.37)
        val across = Math.toDegrees(2.0 * size / ring)
        stroke.color = theme.minorTick
        stroke.alpha = (62 * a * there).toInt()
        stroke.strokeWidth = r * 0.0028f
        canvas.drawCircle(x, y, ring, stroke)
        if (swept > across) {
            stroke.color = OrreryDial.colourOf(Orrery.Body.MOON, theme)
            stroke.alpha = (255 * a * there * (across / (swept + across)).coerceAtLeast(across / 360.0).pow(1.0 / 2.2)).toInt()
            stroke.strokeWidth = size * 2f
            canvas.drawCircle(x, y, ring, stroke)
            return
        }
        val mx = x + (ring * cos(angle)).toFloat()
        val my = y - (ring * sin(angle)).toFloat()
        val young = 1f - over(DeepTime.wrapped(at.s), -13.0, -12.2).toFloat()
        fill.color = mix(OrreryDial.colourOf(Orrery.Body.MOON, theme), night(0xFFE8703A.toInt(), theme), young * 0.75f)
        fill.alpha = (255 * a * there * (1f - near)).toInt()
        canvas.drawCircle(mx, my, size * sqrt(there), fill)
        if (near <= 0f) return
        val look = DeepGlobe.Look(
            World.MOLTEN, World.MOON, 1f - young, lat = 4f, lon = 8f,
            sunX = (-cos(sunAngle) * LIT_ACROSS).toFloat(), sunY = (sin(sunAngle) * LIT_ACROSS).toFloat(), sunZ = LIT_NEAR
        )
        put(canvas, moon.look(look, sheet), mx, my, size * sqrt(there), a * there * near)
    }

    /** The short way round from one angle to another. */
    private fun turnTo(from: Double, to: Double): Double {
        val turn = (to - from) % (2.0 * PI)
        return when {
            turn > PI -> turn - 2.0 * PI
            turn < -PI -> turn + 2.0 * PI
            else -> turn
        }
    }

    // ---------------------------------------------------- one of them, near

    /** Where on a world what is told of happens, north and east; and whether it is to be seen by night. */
    private class Place(val lat: Double, val lon: Double, val byNight: Boolean = false)

    /** Where it is, if it is anywhere. The crater of the dinosaurs is where its rock was then: sixty-six million years have carried it west. */
    private fun placeOf(told: Station?): Place? = when (told) {
        Station.MOON -> Place(6.0, -14.0)
        Station.URANUS -> Place(8.0, 0.0)
        Station.HELLAS -> Place(-42.4, 70.5)
        Station.CALORIS -> Place(31.5, 162.7)
        Station.VREDEFORT -> Place(8.0, 34.0)
        Station.CHICXULUB -> Place(24.9, -62.1)
        Station.PEOPLE -> Place(31.9, -8.9, byNight = true)
        Station.ARIZONA -> Place(35.0, -111.0)
        Station.TEMPLE -> Place(37.2, 38.9, byNight = true)
        else -> null
    }

    /** And from over where it is looked at, if it is about the whole of it: turned to the light, but for the ones that are seen from the side of what goes round them. */
    private fun middleOf(told: Station?): Place = when (told) {
        Station.LIFE -> Place(2.0, 28.0)
        Station.OXYGEN -> Place(4.0, -118.0)
        Station.ANIMALS -> Place(-30.0, 100.0)
        Station.VEGA -> Place(0.0, 18.0)
        Station.PHOBOS -> Place(4.0, -62.0)
        Station.SEAS -> Place(4.0, -95.0)
        else -> Place(17.5, 0.0)
    }

    /** A planet brought near enough to be a globe, lit from where the Sun is, and what happens to it. */
    private class Globe(
        val canvas: Canvas, val sheet: IntArray, val x: Float, val y: Float, val radius: Float, angle: Double, val r: Float,
        val theme: ClockTheme, val at: Moment, val a: Float
    ) {
        /** Which way the Sun is not. */
        private val ux = cos(angle).toFloat()
        private val uy = -sin(angle).toFloat()
        private val ms = at.toldMs

        /** How far off square its axis is drawn, and from over where on it it is seen, turning as it does and slower and slower. */
        private val lean = if (at.told == Station.VEGA) -23.4 else 0.0
        private val place = placeOf(at.told)
        private val over: DoubleArray

        init {
            val seen = place ?: middleOf(at.told)
            val level = place == null && at.told?.let { it.body != Orrery.Body.EARTH } ?: true
            val still = if (level) doubleArrayOf(seen.lat, seen.lon) else {
                val side = if (place == null) -0.3f else if (place.byNight) 0.6f else -0.14f
                val along = if (place == null) 0f else if (place.byNight) -0.1f else 0.3f
                DeepGlobe.facing(seen.lat, seen.lon, (ux * side + uy * along).toDouble(), (uy * side - ux * along).toDouble())
            }
            over = doubleArrayOf(still[0], still[1] + TURNS_BY * (1.0 - over(ms.toDouble(), 0.0, EVENT_MS.toDouble())))
        }

        /** Where the place is on the glass by now, across and down. */
        private val spot = place?.let { DeepGlobe.spotOf(it.lat, it.lon, over[0], over[1]) } ?: floatArrayOf(0f, 0f, 1f)
        private val hx = x + spot[0] * radius
        private val hy = y + spot[1] * radius

        /** The map of it, as it is then: into another by so much, seen through this or that. */
        private fun ball(world: World, into: World = world, share: Float = 0f, tint: Int = 0, tinted: Float = 0f, rim: Int = 0, rimmed: Float = 0f) {
            val turn = Math.toRadians(lean)
            val sx = -ux * LIT_ACROSS
            val sy = -uy * LIT_ACROSS
            // In steps too small to be seen, for it not to be painted at every frame.
            fun near(value: Float, steps: Float) = Math.round(value * steps) / steps
            val look = DeepGlobe.Look(
                world, into, near(share, 48f), near(over[0].toFloat(), 5f), near(over[1].toFloat(), 5f),
                (sx * cos(turn) + sy * sin(turn)).toFloat(), (sy * cos(turn) - sx * sin(turn)).toFloat(), LIT_NEAR,
                tint, near(tinted, 48f), rim, near(rimmed, 48f)
            )
            canvas.save()
            canvas.rotate(lean.toFloat(), x, y)
            put(canvas, globe.look(look, sheet), x, y, radius, a)
            canvas.restore()
        }

        fun draw(body: Orrery.Body) {
            when (body) {
                Orrery.Body.EARTH -> earth()
                Orrery.Body.MARS -> mars()
                Orrery.Body.MERCURY -> {
                    ball(World.MERCURY)
                    strike()
                }
                Orrery.Body.SATURN -> saturn()
                Orrery.Body.URANUS -> uranus()
                else -> {
                    fill.color = colourAt(body, theme, at)
                    fill.alpha = (255 * a).toInt()
                    canvas.drawCircle(x, y, radius, fill)
                }
            }
        }

        private fun during(from: Float, to: Float): Float = over(ms.toDouble(), from.toDouble(), to.toDouble()).toFloat()

        private fun earth() {
            // Air, over whatever there was under it.
            glow(canvas, x, y, radius * 1.16f, night(0xFF7FB6FF.toInt(), theme), if (at.told == Station.MOON || at.told == Station.SEAS) 0f else 0.5f * a, solid = 0.8f)
            when (at.told) {
                // The crust it had, until it was struck.
                Station.MOON -> ball(World.MOLTEN, tint = 0xFF1A0C0A.toInt(), tinted = 0.62f * (1f - during(HIT_MS, HIT_MS + 300f)), rim = 0xFFFF7A30.toInt(), rimmed = 0.7f)
                Station.LIFE -> ball(World.OLD, World.ALIVE, during(400f, 4_400f), HAZE, 0.34f, 0xFFFFB070.toInt(), 0.8f)
                Station.OXYGEN -> {
                    val clears = during(500f, 4_200f)
                    ball(World.ALIVE, World.ALIVE, 0f, HAZE, 0.6f * (1f - clears), mix(0xFFFFB070.toInt(), 0xFF9CCBFF.toInt(), clears), 0.8f)
                }
                Station.VREDEFORT -> ball(World.ALIVE, tint = DUST, tinted = 0.4f * dust(), rim = AIR, rimmed = 0.8f)
                Station.ANIMALS -> {
                    ball(World.ANIMALS, rim = AIR, rimmed = 0.8f)
                    swimmers()
                }
                // The dust of it, all round, for years; and then they were gone.
                Station.CHICXULUB -> ball(World.DINOSAURS, tint = DUST, tinted = 0.78f * dust(), rim = AIR, rimmed = 0.8f * (1f - dust()))
                Station.ARIZONA -> ball(World.ICE_AGE, rim = AIR, rimmed = 0.8f)
                Station.SEAS -> {
                    val steam = during(500f, 2_400f) * (1f - 0.72f * during(2_600f, 4_800f))
                    ball(World.FUTURE, World.DRY, during(1_300f, 3_600f), 0xFFF4F1EA.toInt(), 0.86f * steam, 0xFFFFE9C8.toInt(), 0.7f)
                }
                else -> ball(World.TODAY, rim = AIR, rimmed = 0.8f)
            }
            if (at.told?.struck == true) strike()
            if (place?.byNight == true) fire()
            if (at.told == Station.VEGA) axis()
        }

        /** What a blow has thrown up over all of it, and how much of that is still there when there is no more to be seen. */
        private fun dust(): Float = at.shows * during(HIT_MS + 350f, HIT_MS + 2_000f) * (1f - 0.6f * during(HIT_MS + 2_600f, EVENT_MS))

        /** So many of them, one after another, in the shallow water by the shores. */
        private fun swimmers() {
            val where = shallows ?: DeepGlobe.shallows(World.ANIMALS, sheet, 90).also { shallows = it }
            val many = where.size / 2
            val come = during(300f, 4_300f) * many
            val stir = 0.012f * (1f - during(EVENT_MS - 1_200f, EVENT_MS))
            for (n in 0 until many) {
                val seen = (come - n).coerceIn(0f, 1f) * at.shows
                if (seen <= 0f) break
                val (px, py, pz) = DeepGlobe.spotOf(where[n * 2].toDouble(), where[n * 2 + 1].toDouble(), over[0], over[1])
                if (pz < 0.12f) continue
                val lit = (-(px * ux + py * uy) * LIT_ACROSS + pz * LIT_NEAR + 0.14f).coerceIn(0.1f, 0.6f) / 0.6f
                fill.color = night(SWIMMERS[n % SWIMMERS.size], theme)
                fill.alpha = (235 * a * seen * lit).toInt()
                canvas.drawCircle(
                    x + (px + stir * sin(ms / 170f + n)) * radius, y + (py + stir * cos(ms / 210f + n * 2)) * radius,
                    radius * (0.017f + 0.012f * (n % 3)), fill
                )
            }
        }

        /** One light, on the side where it is night. */
        private fun fire() {
            val lit = during(700f, 1_800f) * at.shows
            if (lit <= 0f) return
            val flicker = 0.84f + 0.16f * sin(ms / 95f) * (1f - during(EVENT_MS - 1_500f, EVENT_MS))
            glow(canvas, hx, hy, radius * 0.34f, night(0xFFFF8A2C.toInt(), theme), 0.62f * a * lit * flicker)
            fill.color = night(0xFFFFE6AE.toInt(), theme)
            fill.alpha = (255 * a * lit * flicker).toInt()
            canvas.drawCircle(hx, hy, radius * 0.04f, fill)
        }

        /** Where its axis points, and the star that is there. */
        private fun axis() {
            val dx = sin(Math.toRadians(lean)).toFloat()
            val dy = -cos(Math.toRadians(lean)).toFloat()
            val star = radius + r * 0.3f
            val far = radius + (star - radius) * during(300f, 2_000f) * at.shows
            stroke.color = theme.numeral
            stroke.alpha = (170 * a * at.shows).toInt()
            stroke.strokeWidth = r * 0.0035f
            canvas.drawLine(x - dx * radius * 1.22f, y - dy * radius * 1.22f, x - dx * radius, y - dy * radius, stroke)
            var from = radius
            while (from < far - r * 0.05f) {
                val to = minOf(from + r * 0.018f, far - r * 0.05f)
                canvas.drawLine(x + dx * from, y + dy * from, x + dx * to, y + dy * to, stroke)
                from += r * 0.034f
            }
            val shine = during(1_700f, 2_600f) * at.shows
            sparkle(canvas, x + dx * star, y + dy * star, r * 0.05f * shine, night(0xFFD5E4FF.toInt(), theme), a * shine)
        }

        private fun mars() {
            if (at.told != Station.PHOBOS) {
                ball(World.MARS, tint = DUST, tinted = 0.3f * dust(), rim = 0xFFFFD0A8.toInt(), rimmed = 0.5f)
                strike()
                return
            }
            // Round and nearer, drawn out, and a ring.
            val apart = during(1_500f, 4_600f)
            val turn = ms / 620f
            val sweep = 9f + 351f * apart
            val near = radius * (2.05f - 0.35f * apart)
            stroke.strokeCap = Paint.Cap.BUTT
            for (front in booleanArrayOf(false, true)) {
                if (front) ball(World.MARS, rim = 0xFFFFD0A8.toInt(), rimmed = 0.5f)
                stroke.color = night(0xFFD9B49A.toInt(), theme)
                stroke.alpha = ((if (front) 235 else 150) * a * at.shows * (1f - 0.2f * apart)).toInt()
                stroke.strokeWidth = radius * (0.11f + 0.05f * apart)
                oval.set(x - near, y - near * 0.3f, x + near, y + near * 0.3f)
                halfRing(Math.toDegrees(turn.toDouble()).toFloat() % 360f - sweep, sweep, front)
            }
            stroke.strokeCap = Paint.Cap.ROUND
        }

        /** Of an arc of the ellipse in [oval], the part before the planet or the part behind it. */
        private fun halfRing(start: Float, sweep: Float, front: Boolean) {
            if (sweep >= 359f) {
                canvas.drawArc(oval, if (front) 0f else 180f, 180f, false, stroke)
                return
            }
            val from = ((start % 360f) + 360f) % 360f
            for (turn in 0..1) {
                val lo = maxOf(from - 360f * turn, if (front) 0f else 180f)
                val hi = minOf(from + sweep - 360f * turn, if (front) 180f else 360f)
                if (hi > lo) canvas.drawArc(oval, lo, hi - lo, false, stroke)
            }
        }

        private fun saturn() {
            val made = if (at.told == Station.RINGS) during(1_400f, 4_400f) else 1f
            val rings = DeepTime.rings(at.s).toFloat() * (1f - at.shows) + at.shows * (0.14f + 0.86f * made)
            fun ring(front: Boolean) {
                stroke.strokeCap = Paint.Cap.BUTT
                for (n in SATURNS.indices step 4) {
                    val out = radius * SATURNS[n]
                    stroke.color = night(mix(0xFF8F7A58.toInt(), 0xFFFFF0D0.toInt(), SATURNS[n + 2]), theme)
                    stroke.strokeWidth = radius * SATURNS[n + 1]
                    stroke.alpha = (255 * a * rings * SATURNS[n + 3]).toInt()
                    oval.set(x - out, y - out * TIPPED, x + out, y + out * TIPPED)
                    canvas.drawArc(oval, if (front) 0f else 180f, 180f, false, stroke)
                }
                stroke.strokeCap = Paint.Cap.ROUND
            }
            ring(front = false)
            ball(World.SATURN)
            ring(front = true)
            // The moon there may have been, too near, coming apart.
            if (at.told == Station.RINGS && made < 1f) {
                val turn = 2.4f - ms / 700f
                val out = radius * 1.86f
                fill.color = night(0xFFE9E4DA.toInt(), theme)
                fill.alpha = (255 * a * at.shows).toInt()
                canvas.drawCircle(x + out * cos(turn), y - out * TIPPED * sin(turn), radius * 0.13f * (1f - made), fill)
            }
        }

        private fun uranus() {
            ball(World.URANUS, rim = 0xFFE8FFFF.toInt(), rimmed = 0.4f)
            if (at.told?.struck == true) strike()
            // Its axis, upright until then.
            val tipped = 98f * during(HIT_MS + 100f, HIT_MS + 2_400f)
            val dx = sin(Math.toRadians(tipped.toDouble())).toFloat()
            val dy = -cos(Math.toRadians(tipped.toDouble())).toFloat()
            stroke.color = theme.numeral
            stroke.alpha = (200 * a * at.shows).toInt()
            stroke.strokeWidth = r * 0.0045f
            for (way in intArrayOf(-1, 1)) {
                canvas.drawLine(x + dx * radius * 1.02f * way, y + dy * radius * 1.02f * way, x + dx * radius * 1.26f * way, y + dy * radius * 1.26f * way, stroke)
            }
            // And which way it turns, round the middle of it.
            canvas.save()
            canvas.rotate(tipped, x, y)
            stroke.alpha = (130 * a * at.shows).toInt()
            oval.set(x - radius * 1.14f, y - radius * 0.24f, x + radius * 1.14f, y + radius * 0.24f)
            canvas.drawArc(oval, 8f, 164f, false, stroke)
            canvas.restore()
        }

        /**
         * Something falls on it: in from outside, a flash, and the mark it
         * left, which is hot and then is not.
         */
        private fun strike() {
            val told = at.told ?: return
            val dx = -ux * 0.3f + uy * 0.954f
            val dy = -uy * 0.3f - ux * 0.954f
            // Two that were worlds themselves; and a rock, not as small as it was or there would be nothing to see.
            val rock = radius * when (told) {
                Station.MOON -> 0.53f
                Station.URANUS -> 0.36f
                Station.HELLAS -> 0.075f
                Station.CALORIS -> 0.075f
                Station.ARIZONA -> 0.02f
                else -> 0.045f
            }
            if (ms < HIT_MS) {
                val along = (ms / HIT_MS).coerceIn(0f, 1f)
                val off = r * 0.6f * (1f - along * along)
                val px = hx + dx * off
                val py = hy + dy * off
                if (told == Station.MOON || told == Station.URANUS) {
                    val look = DeepGlobe.Look(
                        if (told == Station.MOON) World.MARS else World.MERCURY, tint = 0xFF6A3A2A.toInt(), tinted = 0.4f, lon = 40f * along,
                        sunX = -ux * LIT_ACROSS, sunY = -uy * LIT_ACROSS, sunZ = LIT_NEAR
                    )
                    put(canvas, falling.look(look, sheet), px, py, rock, a * at.shows)
                    return
                }
                val big = maxOf(rock, r * 0.006f)
                stroke.color = night(0xFFFFC890.toInt(), theme)
                for (n in 1..9) {
                    stroke.alpha = (62 * a * at.shows * along * (1f - n / 10f)).toInt()
                    stroke.strokeWidth = big * 1.7f * (1f - 0.08f * n)
                    canvas.drawLine(px, py, px + dx * r * 0.022f * n, py + dy * r * 0.022f * n, stroke)
                }
                glow(canvas, px, py, big * 3f, night(0xFFFFB870.toInt(), theme), 0.5f * a * at.shows * along)
                fill.color = night(0xFFFFE9CE.toInt(), theme)
                fill.alpha = (255 * a * at.shows).toInt()
                canvas.drawCircle(px, py, big, fill)
                return
            }
            val since = ms - HIT_MS
            val mark = radius * when (told) {
                Station.MOON, Station.URANUS -> 0f
                Station.HELLAS -> 0.29f
                Station.CALORIS -> 0.26f
                Station.ARIZONA -> 0.035f
                else -> 0.07f
            }
            if (mark > 0f) {
                val cooled = over(since.toDouble(), 300.0, 3_900.0).toFloat()
                val hot = if (cooled < 0.5f) mix(0xFFFFF0B8.toInt(), 0xFFFF6A20.toInt(), cooled * 2f) else mix(0xFFFF6A20.toInt(), 0xFF6E3524.toInt(), cooled * 2f - 1f)
                glow(canvas, hx, hy, mark * 1.5f, night(hot, theme), at.shows * a * (1f - 0.62f * cooled), solid = 0.45f)
                stroke.color = night(0xFFF0DEC8.toInt(), theme)
                stroke.alpha = (150 * a * at.shows * cooled).toInt()
                stroke.strokeWidth = maxOf(mark * 0.09f, r * 0.002f)
                canvas.drawCircle(hx, hy, mark, stroke)
            }
            if (since < 1_700f) {
                val out = since / 1_700f
                stroke.color = night(0xFFFFE3B0.toInt(), theme)
                stroke.alpha = (210 * a * at.shows * (1f - out)).toInt()
                stroke.strokeWidth = r * 0.006f * (1f - 0.6f * out)
                canvas.drawCircle(hx, hy, radius * (0.2f + 1.3f * sqrt(out)), stroke)
                points.color = night(0xFFFFC070.toInt(), theme)
                points.alpha = (230 * a * at.shows * (1f - out)).toInt()
                points.strokeWidth = r * 0.0065f
                for (n in 0 until 26) {
                    val angle = motes[n * 3 + 1] * PI
                    val far = radius * (0.2f + (0.8f + 0.9f * abs(motes[n * 3])) * sqrt(out))
                    canvas.drawPoint(hx + (far * cos(angle)).toFloat(), hy + (far * sin(angle)).toFloat(), points)
                }
            }
            if (since < 750f) {
                val out = since / 750f
                val big = when (told) {
                    Station.MOON, Station.URANUS -> 1.5f
                    Station.ARIZONA -> 0.4f
                    else -> 0.9f
                }
                glow(canvas, hx, hy, radius * big * (0.7f + 0.9f * out), night(0xFFFFF8E4.toInt(), theme), a * at.shows * (1f - out) * (1f - out), solid = 0.3f)
            }
        }
    }

    private var shallows: FloatArray? = null
    private val SWIMMERS = intArrayOf(0xFFFFB3A0.toInt(), 0xFFFFE0A8.toInt(), 0xFFF58FB0.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFA85A.toInt())

    /** Saturn's rings, from the inside: how far out, how wide, how light and how much of it there is, in radii of the planet; and how far they lean. */
    private val SATURNS = floatArrayOf(
        1.32f, 0.12f, 0.1f, 0.4f, 1.47f, 0.18f, 0.6f, 0.85f, 1.65f, 0.18f, 0.95f, 1f, 1.8f, 0.12f, 0.7f, 0.95f, 1.98f, 0.17f, 0.45f, 0.75f
    )
    private const val TIPPED = 0.3f
    private const val RINGS_OUT = 2.07f

    /** An orange smoke before there was any air to breathe, the colour of the air since, and what a blow throws up. */
    private const val HAZE = 0xFFD98F4A.toInt()
    private const val AIR = 0xFF9CCBFF.toInt()
    private const val DUST = 0xFF3E3027.toInt()

    /** How far a globe turns while something happens to it, in degrees; and how its light comes, from the Sun and from over the shoulder of whoever looks. */
    private const val TURNS_BY = 16.0
    const val LIT_ACROSS = 0.86f
    const val LIT_NEAR = 0.51f

    /** How far the Moon is of the Earth, brought near, and how big, in radii of it. */
    private const val MOON_NEAR = 1.72f
    private const val MOON_SIZE = 0.273f

    /** A star with rays, for one that is told of. */
    private fun sparkle(canvas: Canvas, x: Float, y: Float, size: Float, colour: Int, a: Float) {
        if (size <= 0f) return
        fill.color = colour
        fill.alpha = (60 * a).toInt()
        canvas.drawCircle(x, y, size * 0.62f, fill)
        fill.alpha = (255 * a).toInt()
        ray.rewind()
        for (n in 0..7) {
            val angle = n * PI / 4.0
            val out = if (n % 2 == 0) size else size * 0.2f
            val px = x + (out * sin(angle)).toFloat()
            val py = y - (out * cos(angle)).toFloat()
            if (n == 0) ray.moveTo(px, py) else ray.lineTo(px, py)
        }
        ray.close()
        canvas.drawPath(ray, fill)
    }

    private val ray = Path()

    /** Gliese 710, through the cloud the comets come from, and some of them set off. */
    private fun drawStarGoingBy(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        if (at.told != Station.GLIESE || at.shows <= 0f) return
        val come = over(at.toldMs.toDouble(), 0.0, 3_200.0).toFloat()
        val x = cx + r * (-0.62f + 0.98f * come)
        val y = cy - r * (0.6f + 0.13f * sin(come * PI).toFloat())
        val shown = at.shows * a
        points.color = night(0xFFBFD2E6.toInt(), theme)
        for (n in 0 until 9) {
            val start = 1_500.0 + 170.0 * n
            val fall = over(at.toldMs.toDouble(), start, start + 2_100.0).toFloat()
            if (fall <= 0f) continue
            val angle = 0.55 + 0.21 * n + 0.1 * motes[n * 3]
            val out = r * (0.88f - (0.2f + 0.09f * abs(motes[n * 3 + 2])) * fall)
            val px = cx + (out * cos(angle)).toFloat()
            val py = cy - (out * sin(angle)).toFloat()
            // The tail away from the Sun, as they are.
            stroke.color = night(0xFFBFD2E6.toInt(), theme)
            for (k in 1..4) {
                stroke.alpha = (62 * shown * fall).toInt()
                stroke.strokeWidth = r * 0.0045f
                val tail = r * 0.03f * k * fall
                canvas.drawLine(px, py, px + (tail * cos(angle)).toFloat(), py - (tail * sin(angle)).toFloat(), stroke)
            }
            points.alpha = (240 * shown * fall).toInt()
            points.strokeWidth = r * 0.011f
            canvas.drawPoint(px, py, points)
        }
        sparkle(canvas, x, y, r * 0.055f, night(0xFFFFB877.toInt(), theme), shown)
    }

    // ------------------------------------------------------------- the end

    private fun drawHole(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val here = if (at.told == Station.LAST_HOLE) at.shows else 0f
        val going = over(at.toldMs.toDouble(), 500.0, 2_900.0).toFloat()
        val hole = DeepTime.hole(at.s).toFloat() * (1f - here * (if (at.toldMs > 2_900f) 1f else 0f))
        if (hole > 0f) {
            val size = r * 0.2f * DeepTime.holeSize(at.s).toFloat() * (1f - here * going * going * 0.97f)
            glow(canvas, cx, cy, size * 2.1f, night(0xFF7E8CC0.toInt(), theme), 0.5f * hole * a, solid = 0.44f)
            stroke.color = night(0xFFFFE6BE.toInt(), theme)
            stroke.alpha = (225 * hole * a).toInt()
            stroke.strokeWidth = maxOf(size * 0.05f, r * 0.0022f)
            canvas.drawCircle(cx, cy, size * 1.03f, stroke)
            fill.color = Color.BLACK
            fill.alpha = (255 * hole * a).toInt()
            canvas.drawCircle(cx, cy, size, fill)
        }
        val byItself = if (at.toldMs > 2_900f) over(at.toldMs.toDouble(), 2_900.0, 2_980.0) * (1.0 - over(at.toldMs.toDouble(), 2_980.0, 4_600.0)) else 0.0
        val flash = maxOf(DeepTime.flash(at.s).toFloat() * (1f - here), byItself.toFloat() * here)
        if (flash <= 0f) return
        glow(canvas, cx, cy, r * 0.42f * (0.3f + 1.4f * sqrt(flash)), night(0xFFEFF4FF.toInt(), theme), flash * a, solid = 0.1f)
    }

    // ------------------------------------------------------------- scratch

    fun night(colour: Int, theme: ClockTheme): Int = OrreryDial.byNight(colour, theme)

    private fun mix(a: Int, b: Int, by: Float): Int {
        val t = by.coerceIn(0f, 1f)
        fun part(shift: Int): Int {
            val from = (a shr shift) and 0xFF
            return (from + (((b shr shift) and 0xFF) - from) * t).toInt() shl shift
        }
        return (0xFF shl 24) or part(16) or part(8) or part(0)
    }

    /** As wide as the Sun is on the calendar's sky, and one brought near. */
    private const val SUN = 0.055f
    private const val CLOSE = 0.17f

    /** When what falls gets there. */
    private const val HIT_MS = 950f

    /** How many degrees the Earth goes round for one station. */
    private val TURN_DEGREES = 360.0 * (DeepTime.turns(1.0))

    private const val LAMP = 0xFFFFAA5C.toInt()
    private const val LAMP_HOT = 0xFFFFE4BE.toInt()

    private const val STARS = 210
    private const val MOTES = 170
    private const val RINGS = 72
    private const val STREAM = 70

    /** The arms, what is between them and the middle: from which grain on, and how each is. */
    private val GROUPS = intArrayOf(0, 620, 820, 1_080)
    private val GROUP_COLOURS = intArrayOf(0xFFB9CEFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFDFA8.toInt())
    private val GROUP_LIGHT = intArrayOf(165, 95, 150)
    private val GROUP_SIZE = floatArrayOf(0.0052f, 0.004f, 0.0056f)

    /** For each star where it is, how bright, how warm, and which of them it is to come out. */
    private val stars: FloatArray
    private val motes: FloatArray
    private val grains: FloatArray
    private val grain: FloatArray
    private val scratch: FloatArray

    init {
        val dice = Random(4_510L)
        stars = FloatArray(STARS * 5)
        for (n in 0 until STARS) {
            val out = 0.92 * sqrt(dice.nextDouble())
            val angle = dice.nextDouble() * 2.0 * PI
            stars[n * 5] = (out * cos(angle)).toFloat()
            stars[n * 5 + 1] = (out * sin(angle)).toFloat()
            stars[n * 5 + 2] = dice.nextDouble().pow(3.2).toFloat()
            stars[n * 5 + 3] = dice.nextFloat()
            stars[n * 5 + 4] = (n + 0.5f) / STARS
        }
        motes = FloatArray(MOTES * 3) { dice.nextFloat() * 2f - 1f }
        grain = FloatArray(RINGS) { 0.55f + 0.45f * dice.nextFloat() }
        // Two arms wound out from the middle, a haze of stars between them
        // and a heart that is older and yellower.
        grains = FloatArray(GROUPS[3] * 2)
        for (n in 0 until GROUPS[3]) {
            when {
                n < GROUPS[1] -> {
                    val out = 0.13 + 0.87 * dice.nextDouble().pow(0.75)
                    grains[n * 2] = (out + 0.028 * dice.nextGaussian()).toFloat()
                    grains[n * 2 + 1] = (n % 2 * PI + 3.1 * ln(out / 0.13) + 0.2 * dice.nextGaussian() * (1.3 - out)).toFloat()
                }
                n < GROUPS[2] -> {
                    grains[n * 2] = (0.95 * sqrt(dice.nextDouble())).toFloat()
                    grains[n * 2 + 1] = (dice.nextDouble() * 2.0 * PI).toFloat()
                }
                else -> {
                    grains[n * 2] = abs(0.11 * dice.nextGaussian()).toFloat()
                    grains[n * 2 + 1] = (dice.nextDouble() * 2.0 * PI).toFloat()
                }
            }
        }
        scratch = FloatArray(maxOf(MOTES, GROUPS[1]) * 2)
    }
}
