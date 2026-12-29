package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.em87.weirdclock.DeepTime.Station
import com.em87.weirdclock.DeepTime.over
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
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
 * be seen, and the one something happens to is brought nearer while it does;
 * the giant Sun is as wide as the ring of the Earth because that is how far
 * it gets.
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
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val oval = RectF()

    /** How much of the sky at [s] is not the calendar's, at its zoom. */
    fun zoomAt(s: Double): Float = 1f - (1f - ZOOM) * (1f - DeepTime.calendarShare(s).toFloat())

    /**
     * The sky at a [Moment], as much of it as is not the calendar's, on the
     * [face]; [longitudeOf] says where the calendar left the planets.
     */
    fun draw(
        canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, face: Path, fade: Float,
        at: Moment, longitudeOf: (Orrery.Body) -> Double
    ) {
        val a = ((1.0 - DeepTime.calendarShare(at.s)) * fade).toFloat()
        if (a <= 0.004f) return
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
            drawSun(canvas, cx, cy, r, theme, at, a)
            drawBodies(canvas, cx, cy, r, theme, at, a, longitudeOf)
            drawStarGoingBy(canvas, cx, cy, r, theme, at, a)
            drawHole(canvas, cx, cy, r, theme, at, a)
        }
        if (fog > 0f) drawFog(canvas, cx, cy, r, theme, face, DeepTime.heat(at.s).toFloat(), a * fog)
        val begun = DeepTime.begun(at.s).toFloat()
        if (begun > 0f) {
            for (n in 3 downTo 0) {
                fill.color = night(Color.WHITE, theme)
                fill.alpha = (255 * a * if (n == 0) 1f else 0.28f).toInt()
                canvas.drawCircle(cx, cy, r * 1.06f * begun * (1f + 0.07f * n), fill)
            }
        }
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

    // ----------------------------------------------- the beginning, all light

    /**
     * Nothing but light: white, and as it cools down to three thousand
     * degrees the colour of a lamp's wire. By then it is not the same all
     * over, by a part in a hundred thousand: it is what everything there is
     * grew from, and shown here as much more than it is, as it always is.
     */
    private fun drawFog(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, face: Path, heat: Float, a: Float) {
        val warm = if (heat < 0.5f) mix(LAMP, LAMP_HOT, heat * 2f) else mix(LAMP_HOT, Color.WHITE, heat * 2f - 1f)
        fill.color = night(warm, theme)
        fill.alpha = (255 * a).toInt()
        canvas.drawPath(face, fill)
        val seen = 1f - (heat * 2.4f).coerceAtMost(1f)
        if (seen <= 0f) return
        for (n in 0 until SPOTS) {
            fill.color = night(if (n % 2 == 0) 0xFFFFE2B8.toInt() else 0xFFE07A2E.toInt(), theme)
            val x = cx + r * spots[n * 3]
            val y = cy + r * spots[n * 3 + 1]
            val size = r * spots[n * 3 + 2]
            for (k in 1..3) {
                fill.alpha = (17 * a * seen).toInt()
                canvas.drawCircle(x, y, size * k / 3f, fill)
            }
        }
    }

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
        for (k in 7 downTo 1) {
            val reach = radius * 0.115f * k
            fill.color = night(mix(0xFFFFE6B8.toInt(), 0xFF6D86C8.toInt(), k / 7f), theme)
            fill.alpha = (15 * a).toInt()
            oval.set(-reach, -reach * (tilt + 0.1f), reach, reach * (tilt + 0.1f))
            canvas.drawOval(oval, fill)
        }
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
        stroke.strokeWidth = r * 0.036f
        for (n in 0 until RINGS) {
            val out = 0.07f + 0.86f * n / RINGS
            // Swept clean where a planet has come together.
            var left = 1f
            for (body in Orrery.planets) {
                val off = abs(out - Orrery.ringFraction(body) * ZOOM)
                if (off < 0.045f) left = minOf(left, 1f - DeepTime.thereIs(body, at.s).toFloat() * (1f - off / 0.045f))
            }
            stroke.color = night(mix(0xFFFFC27A.toInt(), 0xFF7A4630.toInt(), sqrt(out)), theme)
            stroke.alpha = (118 * there * left * grain[n] * (1.12f - out)).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, r * out, stroke)
        }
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

    /** What the Sun lets go of at the end: thin, and gone in no time. */
    private fun drawVeil(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val shows = DeepTime.veilShows(at.s).toFloat() * a
        if (shows <= 0f) return
        val out = r * (0.36f + 0.62f * DeepTime.veil(at.s).toFloat())
        for (n in 0 until 9) {
            val back = n / 8f
            stroke.color = night(mix(0xFFFF7B5C.toInt(), 0xFF6FE0D2.toInt(), back), theme)
            stroke.strokeWidth = r * 0.05f
            stroke.alpha = (58 * shows * (1f - 0.7f * abs(back - 0.35f))).toInt()
            canvas.drawCircle(cx, cy, out * (1f - 0.075f * n), stroke)
        }
        fill.color = night(0xFF6FE0D2.toInt(), theme)
        fill.alpha = (16 * shows).toInt()
        canvas.drawCircle(cx, cy, out * 0.5f, fill)
    }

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

    private fun drawSun(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float) {
        val light = DeepTime.sunLight(at.s).toFloat() * a
        if (light <= 0f) return
        // The last total eclipse is one the Moon does not make: brought near to be seen.
        val eclipse = if (at.told == Station.ECLIPSE) at.shows else 0f
        val size = r * SUN * DeepTime.sunSize(at.s).toFloat() * (1f + 1.35f * eclipse)
        val red = DeepTime.sunRed(at.s).toFloat()
        val white = DeepTime.sunWhite(at.s).toFloat()
        val limb = mix(mix(OrreryDial.sunColour(theme), night(0xFFDB3D17.toInt(), theme), red), night(0xFFF2F7FF.toInt(), theme), white)
        val heart = mix(mix(OrreryDial.sunColour(theme), night(0xFFFFB347.toInt(), theme), red), night(Color.WHITE, theme), white)
        val swollen = ((size / r - 0.09f) / 0.2f).coerceIn(0f, 1f)
        fill.color = limb
        fill.alpha = (60 * light).toInt()
        canvas.drawCircle(cx, cy, size * (1.75f - 0.62f * swollen), fill)
        fill.alpha = (255 * light).toInt()
        canvas.drawCircle(cx, cy, size, fill)
        // A giant is seen into: brighter to the middle, and no edge to speak of.
        if (red > 0f || swollen > 0f) for (n in 1..7) {
            fill.color = mix(limb, heart, n / 7f)
            fill.alpha = (150 * light).toInt()
            canvas.drawCircle(cx, cy, size * (1f - 0.125f * n), fill)
        }
        if (at.told == Station.GIANT && at.shows > 0f) {
            // The Earth, going: a spark in the edge of it, and then not.
            val left = (1f - over(at.toldMs.toDouble(), 300.0, 3_000.0).toFloat()) * at.shows
            val x = cx + size * 0.93f * cos(0.7f)
            val y = cy - size * 0.93f * sin(0.7f)
            fill.color = night(0xFFFFF0C8.toInt(), theme)
            fill.alpha = (70 * left * a).toInt()
            canvas.drawCircle(x, y, r * 0.05f, fill)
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

    // ----------------------------------------------------------- the planets

    private fun drawBodies(
        canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: Moment, a: Float, longitudeOf: (Orrery.Body) -> Double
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
                val radius = dot + (r * CLOSE - dot) * at.shows
                Globe(canvas, x, y, radius, angle, r, theme, at, lit).draw(body)
                if (body == Orrery.Body.EARTH) drawMoon(canvas, x, y, dot, radius, r, theme, at, lit, longitudeOf)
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
            if (body == Orrery.Body.EARTH) drawMoon(canvas, x, y, dot, dot, r, theme, at, dim, longitudeOf)
        }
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
     * The Moon round the Earth, a [dot] the Earth's and [radius] what that is
     * drawn at now: before it was made nothing, and at the station it is made
     * at, what was thrown up coming together.
     */
    private fun drawMoon(
        canvas: Canvas, x: Float, y: Float, dot: Float, radius: Float, r: Float, theme: ClockTheme, at: Moment, a: Float,
        longitudeOf: (Orrery.Body) -> Double
    ) {
        val nearer = radius / dot.coerceAtLeast(1e-3f)
        val ring = Orrery.MOON_RING * r * zoomAt(at.s) * DeepTime.moonOut(at.s).toFloat() * (1f + (nearer - 1f) * 0.62f)
        val size = OrreryDial.dotRadius(Orrery.Body.MOON, r, zoomAt(at.s)) * (1f + (nearer - 1f) * 0.38f)
        val turned = DeepTime.turns(at.s) * 360.0 * (365.25 / Orrery.periodDays(Orrery.Body.MOON))
        val angle = Math.toRadians(longitudeOf(Orrery.Body.MOON) + turned)
        var there = DeepTime.thereIs(Orrery.Body.MOON, at.s).toFloat()
        if (at.told == Station.MOON && at.shows > 0f && at.toldMs > HIT_MS) {
            val since = (at.toldMs - HIT_MS).toDouble()
            val gathered = over(since, 900.0, 3_700.0).toFloat()
            val thrown = over(since, 0.0, 900.0).toFloat()
            points.color = night(0xFFFFB070.toInt(), theme)
            points.alpha = (225 * a * at.shows * (1f - 0.9f * gathered)).toInt()
            points.strokeWidth = r * 0.0065f
            for (n in 0 until MOTES) {
                val from = motes[n * 3 + 1] * PI + since / 1_500.0
                val to = from + turnTo(from, angle) * gathered
                val out = (radius + (ring - radius) * thrown) * (1f + 0.26f * motes[n * 3] * (1f - gathered))
                canvas.drawPoint(x + (out * cos(to)).toFloat(), y - (out * sin(to)).toFloat(), points)
            }
            there = maxOf(there, gathered * at.shows)
        }
        if (there <= 0f) return
        val swept = abs(at.went * TURN_DEGREES * 13.37)
        val wide = Math.toDegrees(2.0 * size / ring)
        stroke.color = theme.minorTick
        stroke.alpha = (62 * a * there).toInt()
        stroke.strokeWidth = r * 0.0028f
        canvas.drawCircle(x, y, ring, stroke)
        if (swept > wide) {
            stroke.color = OrreryDial.colourOf(Orrery.Body.MOON, theme)
            stroke.alpha = (255 * a * there * (wide / (swept + wide)).coerceAtLeast(wide / 360.0).pow(1.0 / 2.2)).toInt()
            stroke.strokeWidth = size * 2f
            canvas.drawCircle(x, y, ring, stroke)
            return
        }
        val mx = x + (ring * cos(angle)).toFloat()
        val my = y - (ring * sin(angle)).toFloat()
        val young = 1f - over(DeepTime.wrapped(at.s), -13.0, -12.2).toFloat()
        fill.color = mix(OrreryDial.colourOf(Orrery.Body.MOON, theme), night(0xFFE8703A.toInt(), theme), young * 0.75f)
        fill.alpha = (255 * a * there).toInt()
        canvas.drawCircle(mx, my, size * sqrt(there), fill)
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

    /** A planet brought near enough to be a globe, lit from where the Sun is, and what happens to it. */
    private class Globe(
        val canvas: Canvas, val x: Float, val y: Float, val radius: Float, angle: Double, val r: Float, val theme: ClockTheme,
        val at: Moment, val a: Float
    ) {
        private val ux = cos(angle).toFloat()
        private val uy = -sin(angle).toFloat()
        private val ms = at.toldMs

        fun draw(body: Orrery.Body) {
            when (body) {
                Orrery.Body.EARTH -> earth()
                Orrery.Body.MARS -> mars()
                Orrery.Body.MERCURY -> mercury()
                Orrery.Body.SATURN -> saturn()
                Orrery.Body.URANUS -> uranus()
                else -> disc(colourAt(body, theme, at))
            }
        }

        private fun disc(colour: Int, alpha: Float = 1f) {
            fill.color = colour
            fill.alpha = (255 * a * alpha).toInt()
            canvas.drawCircle(x, y, radius, fill)
        }

        private fun patch(px: Float, py: Float, size: Float, colour: Int, alpha: Float) {
            fill.color = colour
            fill.alpha = (255 * a * alpha).toInt().coerceIn(0, 255)
            canvas.drawCircle(x + px * radius, y + py * radius, size * radius, fill)
        }

        /** White from a pole down, [share] of the way to the middle. */
        private fun cap(share: Float, top: Boolean, colour: Int, alpha: Float = 1f) {
            if (share <= 0.01f) return
            val half = Math.toDegrees(acos((1f - share).toDouble())).toFloat()
            fill.color = colour
            fill.alpha = (255 * a * alpha).toInt()
            oval.set(x - radius, y - radius, x + radius, y + radius)
            canvas.drawArc(oval, (if (top) 270f else 90f) - half, half * 2f, false, fill)
        }

        /** The night on the side away from the Sun, and the edge turning away all round. */
        private fun night() {
            shade.shader = RadialGradient(
                x - ux * radius * 0.5f, y - uy * radius * 0.5f, radius * 1.62f,
                intArrayOf(0x00000004, 0x00000004, 0xB8000004.toInt(), 0xE0000004.toInt()), floatArrayOf(0f, 0.5f, 0.86f, 1f), Shader.TileMode.CLAMP
            )
            shade.alpha = (255 * a).toInt()
            canvas.drawCircle(x, y, radius + 0.5f, shade)
            shade.shader = null
        }

        private fun earth() {
            val s = at.s
            val haze = hazeNow(at)
            val steam = steamNow(at)
            var molten = DeepTime.molten(s).toFloat()
            // The crust it had, until it was struck.
            if (at.told == Station.MOON) molten *= 1f - 0.45f * at.shows * (1f - over(ms.toDouble(), HIT_MS.toDouble(), HIT_MS + 250.0).toFloat())
            val bare = DeepTime.bare(s).toFloat()
            var sea = night(0xFF2C6DB6.toInt(), theme)
            sea = mix(sea, night(0xFFB0834F.toInt(), theme), bare)
            sea = mix(sea, night(0xFFE2571E.toInt(), theme), molten)
            disc(sea)
            val land = mix(mix(night(0xFFA5815A.toInt(), theme), night(0xFF4F9150.toInt(), theme), DeepTime.green(s).toFloat()), night(0xFF6B2415.toInt(), theme), molten)
            for (n in 0 until LAND.size / 3) patch(LAND[n * 3], LAND[n * 3 + 1], LAND[n * 3 + 2], land, 1f - 0.35f * bare)
            when (at.told) {
                Station.LIFE -> sprinkle(26, 0xFF7FE08A.toInt(), 0.05f, shore = true)
                Station.ANIMALS -> sprinkle(38, 0xFFFFD9C2.toInt(), 0.036f, shore = false)
                else -> Unit
            }
            val ice = DeepTime.ice(s).toFloat()
            val white = night(0xFFF1F7FF.toInt(), theme)
            cap(ice * 1.1f, top = true, colour = white)
            cap(ice * 0.8f, top = false, colour = white)
            disc(white, ((ice - 0.5f) / 0.4f).coerceIn(0f, 1f))
            disc(night(0xFFD0904E.toInt(), theme), 0.72f * haze * (1f - molten))
            disc(night(0xFFF4F1EA.toInt(), theme), steam)
            if (at.told?.struck == true) strike()
            // The dust of it, all round, for years.
            if (at.told == Station.CHICXULUB) {
                disc(night(0xFF4A3B30.toInt(), theme), 0.68f * at.shows * over(ms.toDouble(), HIT_MS + 500.0, HIT_MS + 3_300.0).toFloat())
            }
            night()
            if (at.told == Station.PEOPLE || at.told == Station.TEMPLE) fire()
            stroke.color = night(mix(0xFF9CCBFF.toInt(), 0xFFFFA060.toInt(), maxOf(haze, molten)), theme)
            stroke.alpha = (105 * a * (1f - bare)).toInt()
            stroke.strokeWidth = radius * 0.055f
            canvas.drawCircle(x, y, radius, stroke)
            if (at.told == Station.VEGA) axis()
        }

        /** So many of them, one after another, by the shore or out at sea. */
        private fun sprinkle(many: Int, colour: Int, size: Float, shore: Boolean) {
            val come = over(ms.toDouble(), 300.0, 4_200.0).toFloat() * many
            for (n in 0 until many) {
                val seen = (come - n).coerceIn(0f, 1f) * at.shows
                if (seen <= 0f) break
                val angle = motes[n * 3 + 1] * PI
                if (shore) {
                    val k = n % (LAND.size / 3) * 3
                    patch(LAND[k] + (LAND[k + 2] * cos(angle)).toFloat(), LAND[k + 1] + (LAND[k + 2] * sin(angle)).toFloat(), size, night(colour, theme), 0.8f * seen)
                } else {
                    val out = 0.88f * sqrt(abs(motes[n * 3]))
                    patch((out * cos(angle)).toFloat(), (out * sin(angle)).toFloat(), size, night(colour, theme), 0.9f * seen)
                }
            }
        }

        /** One light, on the side where it is night. */
        private fun fire() {
            val lit = over(ms.toDouble(), 700.0, 1_800.0).toFloat() * at.shows
            if (lit <= 0f) return
            val flicker = 0.8f + 0.2f * sin(ms / 95f) * (1f - over(ms.toDouble(), EVENT_MS - 1_500.0, EVENT_MS.toDouble()).toFloat())
            val fx = x + ux * radius * 0.52f - uy * radius * 0.12f
            val fy = y + uy * radius * 0.52f + ux * radius * 0.12f
            fill.color = night(0xFFFF9A3C.toInt(), theme)
            fill.alpha = (75 * a * lit * flicker).toInt()
            canvas.drawCircle(fx, fy, radius * 0.19f, fill)
            fill.color = night(0xFFFFE0A0.toInt(), theme)
            fill.alpha = (255 * a * lit * flicker).toInt()
            canvas.drawCircle(fx, fy, radius * 0.065f, fill)
        }

        /** Where its axis points, and the star that is there. */
        private fun axis() {
            val lean = Math.toRadians(23.4)
            val dx = -sin(lean).toFloat()
            val dy = -cos(lean).toFloat()
            val grown = over(ms.toDouble(), 300.0, 2_000.0).toFloat() * at.shows
            val far = radius + (r * 0.46f - radius) * grown
            stroke.color = theme.numeral
            stroke.alpha = (150 * a * at.shows).toInt()
            stroke.strokeWidth = r * 0.0035f
            canvas.drawLine(x - dx * radius * 1.28f, y - dy * radius * 1.28f, x - dx * radius, y - dy * radius, stroke)
            var from = radius
            while (from < far - r * 0.05f) {
                val to = minOf(from + r * 0.018f, far - r * 0.05f)
                canvas.drawLine(x + dx * from, y + dy * from, x + dx * to, y + dy * to, stroke)
                from += r * 0.034f
            }
            val shine = over(ms.toDouble(), 1_700.0, 2_600.0).toFloat() * at.shows
            sparkle(canvas, x + dx * r * 0.46f, y + dy * r * 0.46f, r * 0.042f * shine, night(0xFFD5E4FF.toInt(), theme), a * shine)
        }

        private fun mars() {
            val young = over(-DeepTime.wrapped(at.s), 8.8, 9.6).toFloat()
            disc(mix(OrreryDial.colourOf(Orrery.Body.MARS, theme), night(0xFF9A6A58.toInt(), theme), young * 0.5f))
            patch(-0.28f, -0.3f, 0.36f, night(0xFF3F6C98.toInt(), theme), 0.55f * young)
            patch(0.2f, -0.44f, 0.26f, night(0xFF3F6C98.toInt(), theme), 0.55f * young)
            patch(-0.3f, 0.28f, 0.27f, night(0xFF7C3A22.toInt(), theme), 0.55f)
            patch(0.12f, 0.12f, 0.3f, night(0xFF7C3A22.toInt(), theme), 0.45f)
            cap(0.13f, top = true, colour = night(0xFFF1F4F8.toInt(), theme))
            cap(0.07f, top = false, colour = night(0xFFF1F4F8.toInt(), theme))
            if (at.told?.struck == true) strike()
            night()
            if (at.told != Station.PHOBOS) return
            // Round and nearer, drawn out, and a ring.
            val apart = over(ms.toDouble(), 1_500.0, 4_600.0).toFloat()
            val turn = ms / 620f
            val sweep = 9f + 351f * apart
            val near = radius * (2.25f - 0.4f * apart)
            stroke.color = night(0xFFD9B49A.toInt(), theme)
            stroke.strokeCap = Paint.Cap.BUTT
            for (front in booleanArrayOf(false, true)) {
                stroke.alpha = ((if (front) 225 else 110) * a * at.shows * (1f - 0.25f * apart)).toInt()
                stroke.strokeWidth = radius * (0.15f - 0.05f * apart)
                oval.set(x - near, y - near * 0.3f, x + near, y + near * 0.3f)
                val start = Math.toDegrees(turn.toDouble()).toFloat() % 360f
                halfRing(start - sweep, sweep, front)
            }
            stroke.strokeCap = Paint.Cap.ROUND
        }

        /** Of an arc of the ellipse in [oval], the part before the planet or the part behind it. */
        private fun halfRing(start: Float, sweep: Float, front: Boolean) {
            if (sweep >= 359f) {
                canvas.drawArc(oval, if (front) 0f else 205f, if (front) 180f else 130f, false, stroke)
                return
            }
            val from = ((start % 360f) + 360f) % 360f
            for (turn in 0..1) {
                val lo = maxOf(from - 360f * turn, if (front) 0f else 180f)
                val hi = minOf(from + sweep - 360f * turn, if (front) 180f else 360f)
                if (hi > lo) canvas.drawArc(oval, lo, hi - lo, false, stroke)
            }
        }

        private fun mercury() {
            disc(OrreryDial.colourOf(Orrery.Body.MERCURY, theme))
            val dark = night(0xFF5E5650.toInt(), theme)
            patch(-0.4f, -0.35f, 0.13f, dark, 0.5f)
            patch(-0.52f, 0.2f, 0.09f, dark, 0.5f)
            patch(-0.1f, 0.55f, 0.15f, dark, 0.45f)
            patch(0.15f, -0.6f, 0.08f, dark, 0.5f)
            patch(0.4f, 0.5f, 0.07f, dark, 0.5f)
            strike()
            night()
        }

        private fun saturn() {
            val colour = OrreryDial.colourOf(Orrery.Body.SATURN, theme)
            val made = if (at.told == Station.RINGS) over(ms.toDouble(), 1_400.0, 4_400.0).toFloat() else 1f
            val rings = DeepTime.rings(at.s).toFloat() * (1f - at.shows) + at.shows * (0.18f + 0.82f * made)
            fun ring(front: Boolean) {
                stroke.strokeCap = Paint.Cap.BUTT
                for (n in 0..2) {
                    val out = radius * (1.42f + 0.3f * n)
                    stroke.color = mix(colour, night(0xFFFFF3D6.toInt(), theme), 0.3f * (2 - n) / 2f)
                    stroke.strokeWidth = radius * 0.2f
                    stroke.alpha = (225 * a * rings * (1f - 0.22f * n)).toInt()
                    oval.set(x - out, y - out * 0.3f, x + out, y + out * 0.3f)
                    canvas.drawArc(oval, if (front) 0f else 180f, 180f, false, stroke)
                }
                stroke.strokeCap = Paint.Cap.ROUND
            }
            ring(front = false)
            disc(colour)
            stroke.color = night(0xFFA88552.toInt(), theme)
            for (n in -1..1) {
                val half = radius * sqrt(1f - 0.18f * n * n) * 0.93f
                stroke.alpha = (90 * a).toInt()
                stroke.strokeWidth = radius * 0.09f
                canvas.drawLine(x - half * 0.94f, y + n * radius * 0.4f, x + half * 0.94f, y + n * radius * 0.4f, stroke)
            }
            night()
            ring(front = true)
            // The moon there may have been, too near, coming apart.
            if (at.told == Station.RINGS && made < 1f) {
                val turn = 2.4f - ms / 700f
                val out = radius * 2f
                patchAt(x + out * cos(turn), y - out * 0.3f * sin(turn), radius * 0.16f * (1f - made), night(0xFFE9E4DA.toInt(), theme), at.shows)
            }
        }

        private fun patchAt(px: Float, py: Float, size: Float, colour: Int, alpha: Float) {
            fill.color = colour
            fill.alpha = (255 * a * alpha).toInt()
            canvas.drawCircle(px, py, size, fill)
        }

        private fun uranus() {
            disc(OrreryDial.colourOf(Orrery.Body.URANUS, theme))
            if (at.told?.struck == true) strike()
            night()
            // Its axis, upright until then.
            val over = over(ms.toDouble(), HIT_MS + 100.0, HIT_MS + 2_400.0).toFloat()
            val lean = Math.toRadians(98.0 * over)
            val dx = sin(lean).toFloat()
            val dy = -cos(lean).toFloat()
            stroke.color = theme.numeral
            stroke.alpha = (190 * a * at.shows).toInt()
            stroke.strokeWidth = r * 0.0045f
            for (way in intArrayOf(-1, 1)) {
                canvas.drawLine(x + dx * radius * 1.02f * way, y + dy * radius * 1.02f * way, x + dx * radius * 1.5f * way, y + dy * radius * 1.5f * way, stroke)
            }
            // And which way it turns, round the middle of it.
            canvas.save()
            canvas.rotate(98f * over, x, y)
            stroke.alpha = (120 * a * at.shows).toInt()
            oval.set(x - radius * 1.28f, y - radius * 0.26f, x + radius * 1.28f, y + radius * 0.26f)
            canvas.drawArc(oval, 8f, 164f, false, stroke)
            canvas.restore()
        }

        /**
         * Something falls on it: in from outside, a flash, and the mark it
         * left, which is hot and then is not.
         */
        private fun strike() {
            val told = at.told ?: return
            // On the side that can be seen, and in from where there is room.
            val hx = x - ux * radius * 0.2f + uy * radius * 0.3f
            val hy = y - uy * radius * 0.2f - ux * radius * 0.3f
            val dx = ux * 0.42f + uy * 0.9075f
            val dy = uy * 0.42f - ux * 0.9075f
            val rock = radius * when (told) {
                Station.MOON -> 0.53f
                Station.URANUS -> 0.36f
                Station.HELLAS -> 0.1f
                Station.CALORIS -> 0.09f
                Station.ARIZONA -> 0.028f
                else -> 0.055f
            }
            if (ms < HIT_MS) {
                val along = (ms / HIT_MS).coerceIn(0f, 1f)
                val off = r * 0.6f * (1f - along * along)
                val px = hx + dx * off
                val py = hy + dy * off
                stroke.color = night(0xFFFFC890.toInt(), theme)
                for (n in 1..5) {
                    stroke.alpha = (70 * a * at.shows * along * (1f - n / 6f)).toInt()
                    stroke.strokeWidth = rock * 1.6f * (1f - 0.13f * n)
                    canvas.drawLine(px, py, px + dx * r * 0.035f * n, py + dy * r * 0.035f * n, stroke)
                }
                patchAt(px, py, maxOf(rock, r * 0.0055f), night(if (told == Station.MOON) 0xFFB0583A.toInt() else 0xFFD9C6B0.toInt(), theme), at.shows)
                return
            }
            val since = ms - HIT_MS
            val mark = radius * when (told) {
                Station.MOON, Station.URANUS -> 0f
                Station.HELLAS -> 0.34f
                Station.CALORIS -> 0.32f
                Station.ARIZONA -> 0.045f
                else -> 0.1f
            }
            if (mark > 0f) {
                val cooled = over(since.toDouble(), 300.0, 3_900.0).toFloat()
                val hot = if (cooled < 0.5f) mix(0xFFFFF0B8.toInt(), 0xFFFF6A20.toInt(), cooled * 2f) else mix(0xFFFF6A20.toInt(), 0xFF43302A.toInt(), cooled * 2f - 1f)
                patchAt(hx, hy, mark, night(hot, theme), at.shows * (1f - 0.3f * cooled))
                stroke.color = night(0xFFE8D6C0.toInt(), theme)
                stroke.alpha = (150 * a * at.shows * cooled).toInt()
                stroke.strokeWidth = maxOf(mark * 0.12f, r * 0.002f)
                canvas.drawCircle(hx, hy, mark, stroke)
            }
            if (since < 1_700f) {
                val out = since / 1_700f
                stroke.color = night(0xFFFFE3B0.toInt(), theme)
                stroke.alpha = (210 * a * at.shows * (1f - out)).toInt()
                stroke.strokeWidth = r * 0.006f * (1f - 0.6f * out)
                canvas.drawCircle(hx, hy, radius * (0.25f + 1.9f * sqrt(out)), stroke)
                points.color = night(0xFFFFC070.toInt(), theme)
                points.alpha = (230 * a * at.shows * (1f - out)).toInt()
                points.strokeWidth = r * 0.0065f
                for (n in 0 until 22) {
                    val angle = motes[n * 3 + 1] * PI
                    val far = radius * (0.3f + (1.1f + 1.2f * abs(motes[n * 3])) * sqrt(out))
                    canvas.drawPoint(hx + (far * cos(angle)).toFloat(), hy + (far * sin(angle)).toFloat(), points)
                }
            }
            if (since < 650f) {
                val out = since / 650f
                val big = if (told == Station.MOON || told == Station.URANUS) 1.5f else if (told == Station.ARIZONA) 0.45f else 1f
                fill.color = night(0xFFFFF8E4.toInt(), theme)
                fill.alpha = (245 * a * at.shows * (1f - out) * (1f - out)).toInt()
                canvas.drawCircle(hx, hy, radius * big * (0.5f + 0.9f * out), fill)
            }
        }
    }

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
            for (n in 4 downTo 0) {
                stroke.color = night(mix(0xFFFFE6BE.toInt(), 0xFF7E8CC0.toInt(), n / 4f), theme)
                stroke.alpha = ((if (n == 0) 215 else 34) * hole * a).toInt()
                stroke.strokeWidth = maxOf(size * 0.05f * (1f + n * 2.4f), r * 0.0022f)
                canvas.drawCircle(cx, cy, size * (1.03f + 0.09f * n), stroke)
            }
            fill.color = Color.BLACK
            fill.alpha = (255 * hole * a).toInt()
            canvas.drawCircle(cx, cy, size, fill)
        }
        val byItself = if (at.toldMs > 2_900f) over(at.toldMs.toDouble(), 2_900.0, 2_980.0) * (1.0 - over(at.toldMs.toDouble(), 2_980.0, 4_600.0)) else 0.0
        val flash = maxOf(DeepTime.flash(at.s).toFloat() * (1f - here), byItself.toFloat() * here)
        if (flash <= 0f) return
        for (n in 1..6) {
            fill.color = night(0xFFEFF4FF.toInt(), theme)
            fill.alpha = ((if (n == 1) 255 else 50) * flash * a).toInt()
            canvas.drawCircle(cx, cy, r * 0.03f * n * (0.4f + 2f * sqrt(flash)), fill)
        }
    }

    // ------------------------------------------------------------- scratch

    private fun night(colour: Int, theme: ClockTheme): Int = OrreryDial.byNight(colour, theme)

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
    private const val CLOSE = 0.1f

    /** When what falls gets there. */
    private const val HIT_MS = 950f

    /** How many degrees the Earth goes round for one station. */
    private val TURN_DEGREES = 360.0 * (DeepTime.turns(1.0))

    private const val LAMP = 0xFFFFAA5C.toInt()
    private const val LAMP_HOT = 0xFFFFE4BE.toInt()

    private const val STARS = 210
    private const val SPOTS = 90
    private const val MOTES = 170
    private const val RINGS = 32
    private const val STREAM = 70

    /** The arms, what is between them and the middle: from which grain on, and how each is. */
    private val GROUPS = intArrayOf(0, 620, 820, 1_080)
    private val GROUP_COLOURS = intArrayOf(0xFFB9CEFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFDFA8.toInt())
    private val GROUP_LIGHT = intArrayOf(165, 95, 150)
    private val GROUP_SIZE = floatArrayOf(0.0052f, 0.004f, 0.0056f)

    /** Land, in circles that run into one another: where from the middle and how wide, in radii of the globe. */
    private val LAND = floatArrayOf(
        -0.4f, -0.3f, 0.25f, -0.24f, -0.12f, 0.2f, -0.5f, -0.05f, 0.14f, -0.16f, 0.24f, 0.17f, -0.1f, 0.46f, 0.12f,
        0.34f, -0.42f, 0.2f, 0.5f, -0.2f, 0.18f, 0.36f, 0.04f, 0.16f, 0.52f, 0.12f, 0.1f, 0.3f, 0.36f, 0.11f
    )

    /** For each star where it is, how bright, how warm, and which of them it is to come out. */
    private val stars: FloatArray
    private val spots: FloatArray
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
        spots = FloatArray(SPOTS * 3)
        for (n in 0 until SPOTS) {
            val out = sqrt(dice.nextDouble())
            val angle = dice.nextDouble() * 2.0 * PI
            spots[n * 3] = (out * cos(angle)).toFloat()
            spots[n * 3 + 1] = (out * sin(angle)).toFloat()
            spots[n * 3 + 2] = 0.03f + 0.12f * dice.nextFloat() * dice.nextFloat()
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
