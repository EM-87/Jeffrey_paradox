package com.em87.weirdclock

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.em87.weirdclock.DeepTime.over
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A [Blow] as it is seen: the world it fell on brought near, as [DeepDial]
 * has them, over the dot it is on the calendar's sky, and what falls on it.
 *
 * The comet of 1994 had broken up two years before and came as a string of
 * some twenty pieces, which fell in a week, on a planet that turns in ten
 * hours: each at the same place in the sky, and each at another on Jupiter,
 * so that they went all round it. Here it is the eleven that left the most,
 * each at its hour, with the week gone by in four seconds; but Jupiter does
 * not turn thirteen times in them, which would be only a blur.
 */
internal object BlowDial {

    /** How long there is something to be seen for. */
    const val LASTS_MS = 6_600f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val oval = RectF()
    private val globe by lazy { DeepGlobe.Ball(176) }

    /**
     * A, C, D, E, G, H, K, L, Q1, R and W: how many hours after the first
     * each of them fell — P. Chodas and D. Yeomans, 1996 — and how large
     * what it left was, beside the largest.
     */
    private val HOURS = floatArrayOf(0f, 11.00f, 15.70f, 19.02f, 35.38f, 47.36f, 62.23f, 74.10f, 96.05f, 105.40f, 131.93f)
    private val TRAIN = floatArrayOf(0.6f, 0.65f, 0.45f, 0.75f, 1f, 0.8f, 0.95f, 0.95f, 0.6f, 0.6f, 0.65f)
    private val ONE = floatArrayOf(1f)
    private val OF_2009 = floatArrayOf(0.7f)

    /** When the first of them falls, how long an hour of it is, and how far Jupiter turns in one, in degrees. */
    private const val FIRST_MS = 950f
    private const val HOUR_MS = 29f
    private const val HOUR_DEGREES = 1.14f

    /** When the [n]th of them falls. */
    private fun fallsAt(n: Int): Float = FIRST_MS + HOUR_MS * HOURS[n]

    /** How far round from the middle they fall, on the side it comes round from, and from how far under its line it is looked at. */
    private const val ASIDE = -34.0
    private const val FROM_UNDER = -27.0

    /** How near [blow]'s world is brought, in pixels, where its ring round the Sun is [ring] and the dial [r]. */
    fun radius(blow: Blow, r: Float, ring: Float): Float = DeepDial.nearRadius(blow.body, r, ring)

    /**
     * The world of [blow] at ([x], [y]), which is [longitude] round the Sun
     * and a [dot] there, [ms] after the sky came to rest, as much of it as
     * [shows] and no more than [a]; not [marked], only for the tests, it is
     * left as it was.
     */
    fun draw(
        canvas: Canvas, resources: Resources, x: Float, y: Float, dot: Float, r: Float, ring: Float, longitude: Double,
        theme: ClockTheme, face: Path, blow: Blow, ms: Float, shows: Float, a: Float, marked: Boolean = true
    ) {
        val sheet = DeepGlobe.sheet(resources)
        val ux = cos(Math.toRadians(longitude)).toFloat()
        val uy = -sin(Math.toRadians(longitude)).toFloat()
        val radius = dot + (radius(blow, r, ring) - dot) * shows
        val train = blow == Blow.SHOEMAKER_LEVY
        val sizes = if (train) TRAIN else if (blow == Blow.WESLEY) OF_2009 else ONE

        // From over where on it it is looked at: turning under the comet, or
        // with the place it fell on turned to the light.
        val still = if (train) doubleArrayOf(FROM_UNDER, 60.0) else DeepGlobe.facing(
            blow.lat, blow.lon, (-ux * 0.14f + uy * 0.3f).toDouble(), (-uy * 0.14f - ux * 0.3f).toDouble()
        )
        fun middle(at: Float): Double =
            still[1] + if (train) -turned(at).toDouble() else 16.0 * (1.0 - over(at.toDouble(), 0.0, 5_200.0))
        val over = middle(ms)

        canvas.save()
        canvas.clipPath(face)
        DeepDial.byDayOrNight(theme)
        if (blow.body == Orrery.Body.EARTH) DeepDial.glow(canvas, x, y, radius * 1.16f, DeepDial.night(0xFF7FB6FF.toInt(), theme), 0.5f * a * shows, solid = 0.8f)
        fun near(value: Double, steps: Double) = (Math.round(value * steps) / steps).toFloat()
        val look = DeepGlobe.Look(
            when (blow.body) {
                Orrery.Body.JUPITER -> DeepGlobe.World.JUPITER
                Orrery.Body.MARS -> DeepGlobe.World.MARS
                else -> DeepGlobe.World.TODAY
            },
            lat = near(still[0], 5.0), lon = near(over, 5.0),
            sunX = -ux * DeepDial.LIT_ACROSS, sunY = -uy * DeepDial.LIT_ACROSS, sunZ = DeepDial.LIT_NEAR,
            rim = 0xFF9CCBFF.toInt(), rimmed = if (blow.body == Orrery.Body.EARTH) 0.8f else 0f
        )
        DeepDial.put(canvas, globe.look(look, sheet), x, y, radius, a)

        // What each has left, under what is still to fall.
        for ((n, size) in sizes.withIndex()) {
            val since = ms - fallsAt(n)
            if (since < 0f || !marked) break
            val lon = if (train) middle(fallsAt(n)) + ASIDE else blow.lon
            mark(canvas, x, y, radius, DeepGlobe.spotOf(blow.lat, lon, still[0], over), blow, size, since, theme, a * shows)
        }
        // And where they fall now, in from outside and from under it.
        val spot = DeepGlobe.spotOf(blow.lat, if (train) over + ASIDE else blow.lon, still[0], over)
        val hx = x + spot[0] * radius
        val hy = y + spot[1] * radius
        val long = hypot(ux * 0.6f, uy * 0.6f + 0.8f)
        val dx = if (train) ux * 0.6f / long else -ux * 0.3f + uy * 0.954f
        val dy = if (train) (uy * 0.6f + 0.8f) / long else -uy * 0.3f - ux * 0.954f
        for ((n, size) in sizes.withIndex()) {
            val since = ms - fallsAt(n)
            if (since < 0f) {
                val off = r * if (train) -since / 7_600f else 0.6f * (1f - (ms / FIRST_MS) * (ms / FIRST_MS))
                falling(canvas, hx + dx * off, hy + dy * off, if (train) ux else dx, if (train) uy else dy, r, (if (train) 0.0052f else 0.007f) * (0.6f + 0.5f * size), theme, a * shows)
            } else flash(canvas, hx, hy, radius, r, blow, size, since, theme, a * shows)
        }
        canvas.restore()
    }

    /** How far Jupiter has turned by [ms], in degrees: evenly while they fall, and then to a stop. */
    private fun turned(ms: Float): Float {
        val hours = (ms - FIRST_MS) / HOUR_MS
        val last = HOURS.last()
        return HOUR_DEGREES * if (hours <= last) hours else last + 13f * (1f - exp((last - hours) / 13f))
    }

    /** One of them on its way, and what the Sun or the air has it trail behind it, away to ([dx], [dy]). */
    private fun falling(canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, r: Float, size: Float, theme: ClockTheme, a: Float) {
        val big = maxOf(r * size, 1f)
        stroke.color = DeepDial.night(0xFFCFE0FF.toInt(), theme)
        for (n in 1..5) {
            stroke.alpha = (70 * a * (1f - n / 6f)).toInt()
            stroke.strokeWidth = big * 1.5f * (1f - 0.1f * n)
            canvas.drawLine(x, y, x + dx * r * 0.014f * n, y + dy * r * 0.014f * n, stroke)
        }
        DeepDial.glow(canvas, x, y, big * 3.2f, DeepDial.night(0xFFEAF1FF.toInt(), theme), 0.45f * a)
        fill.color = DeepDial.night(0xFFFFFFFF.toInt(), theme)
        fill.alpha = (255 * a).toInt()
        canvas.drawCircle(x, y, big, fill)
    }

    /** The light of it, and round the ones that went off in the air how that went out. */
    private fun flash(canvas: Canvas, x: Float, y: Float, radius: Float, r: Float, blow: Blow, size: Float, since: Float, theme: ClockTheme, a: Float) {
        val wide = when (blow) {
            Blow.TUNGUSKA -> 0.75f
            Blow.SHOEMAKER_LEVY -> 0.5f * size
            else -> 0.45f
        }
        if (since < 900f) {
            val out = since / 900f
            val left = 1f - out
            DeepDial.glow(canvas, x, y, radius * wide * (0.5f + 0.9f * out), DeepDial.night(0xFFFFDFA6.toInt(), theme), 0.6f * a * left * left)
            DeepDial.glow(canvas, x, y, radius * wide * (0.42f - 0.2f * out), DeepDial.night(0xFFFFFFFF.toInt(), theme), a * left * left * left, solid = 0.35f)
        }
        if (blow == Blow.SHOEMAKER_LEVY || since >= 1_700f) return
        val out = since / 1_700f
        stroke.color = DeepDial.night(0xFFFFE3B0.toInt(), theme)
        stroke.alpha = (190 * a * (1f - out)).toInt()
        stroke.strokeWidth = r * 0.005f * (1f - 0.6f * out)
        canvas.drawCircle(x, y, radius * wide * (0.25f + 1.2f * sqrt(out)), stroke)
    }

    /**
     * What it left at [spot] of a globe, which is seen at a slant away from
     * the middle of it. On Jupiter soot on the clouds, as Hubble had the
     * largest of them an hour and three quarters after: a spot of 2,500
     * kilometres, a thin ring round it of 7,500, and beyond 12,000, which
     * is the width of the Earth, what fell back towards where it had come
     * from; here a fifth larger than that. On Mars ice, thrown out from
     * under the dust; and on the Earth, that both went off over, nothing
     * that is to be seen from there.
     */
    private fun mark(canvas: Canvas, x: Float, y: Float, radius: Float, spot: FloatArray, blow: Blow, size: Float, since: Float, theme: ClockTheme, a: Float) {
        if (blow.body == Orrery.Body.EARTH || spot[2] < 0.04f) return
        val grown = over(since.toDouble(), 120.0, 900.0).toFloat()
        canvas.save()
        canvas.translate(x + spot[0] * radius, y + spot[1] * radius)
        val round = Math.toDegrees(atan2(spot[1], spot[0]).toDouble()).toFloat()
        canvas.rotate(round)
        canvas.scale(spot[2].coerceAtLeast(0.15f), 1f)
        canvas.rotate(-round)
        if (blow.body == Orrery.Body.MARS) {
            DeepDial.glow(canvas, 0f, 0f, radius * 0.09f * grown, DeepDial.night(0xFFE9F3FF.toInt(), theme), 0.8f * a, solid = 0.2f)
            fill.color = DeepDial.night(0xFF4A2B1E.toInt(), theme)
            fill.alpha = (255 * a * grown).toInt()
            canvas.drawCircle(0f, 0f, radius * 0.022f, fill)
        } else {
            val earth = radius * 0.1f * size * grown
            DeepDial.glow(canvas, 0f, 0f, earth * 0.42f, SOOT, 0.95f * a, solid = 0.4f)
            stroke.color = SOOT
            stroke.alpha = (90 * a * grown).toInt()
            stroke.strokeWidth = earth * 0.1f
            canvas.drawCircle(0f, 0f, earth * 0.62f, stroke)
            // Darkest in the middle of it, and nothing at its ends.
            oval.set(-earth * 1.25f, -earth * 1.25f, earth * 1.25f, earth * 1.25f)
            for (n in 0..3) {
                stroke.alpha = (58 * a * grown).toInt()
                stroke.strokeWidth = earth * (0.62f - 0.11f * n)
                val half = 78f - 18f * n
                canvas.drawArc(oval, 90f - half, half * 2f, false, stroke)
            }
        }
        canvas.restore()
    }

    private const val SOOT = 0xFF1E120D.toInt()

    /** For the tests: when each of them falls, in milliseconds, and how far it has turned by then, in degrees. */
    internal fun fallsForTest(): List<Pair<Float, Float>> = HOURS.indices.map { fallsAt(it) to turned(fallsAt(it)) }
    internal fun turnedForTest(ms: Float): Float = turned(ms)
}
