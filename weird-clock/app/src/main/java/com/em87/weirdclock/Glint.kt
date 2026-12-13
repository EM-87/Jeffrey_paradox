package com.em87.weirdclock

import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The room's lamp, seen in the watch glass.
 *
 * "Reflejo en el cristal: que se mueva con la inclinación del teléfono."
 *
 * The glass is a dome — a cap of a sphere [DOME] dial radii in radius —
 * rounded over into the bezel across the last [EDGE] of the dial, as a
 * watch glass is: there the surface turns down like the inside of a ring,
 * from the dome's slope to [EDGE_TILT_DEG] at the very edge. On both the
 * sine of the surface's slope grows in proportion to the distance from the
 * middle — r/ρ on the dome, and on the rounded edge 1/[CURL] more for each
 * dial radius further out, [CURL] being the edge's own radius of curvature
 * — so one closed form says which way the glass faces anywhere
 * ([slopeSine]), and its inverse where it faces any given way
 * ([radiusAt]).
 *
 * The eye looks straight in. The glass throws the look back about the way
 * it faces there, R = 2(N·V)N − V: where the glass slopes at θ, the look
 * leaves at 2θ from straight out, on the same side. What it meets is the
 * room, and up in the room is wherever the phone's accelerometer says it
 * is: a round light on the ceiling straight overhead, [LAMP_DEG] in
 * radius as the phone sees it, brightest in its middle and falling off as
 * cos⁸ of the angle from it to a quarter at its rim, where it ends
 * cleanly; dim walls above the horizon and a darker floor below. All of
 * it round up — so turning the phone in its own plane turns the
 * reflection with it and changes nothing else, and the one thing the
 * accelerometer cannot say, which way the room lies, is the one thing the
 * reflection never needs.
 *
 * How much the glass throws back is Fresnel's, by Schlick's approximation:
 * R₀ + (1 − R₀)(1 − cos i)⁵, cos i = N·V, with R₀ = ((n − 1)/(n + 1))² =
 * 0.04 for glass of index 1.5 — four hundredths face on, nearly all of it
 * at a graze, which is why the rounded edge catches the light. And how it
 * shows over the dial is as film takes light, 1 − e^(−[EXPOSURE]·light):
 * in proportion while faint, never past white.
 */
object Glint {

    /** The dome's curvature: the radius of its sphere, in dial radii. */
    const val DOME = 1.6

    /** How much of the dial's radius the rounded edge takes. */
    const val EDGE = 0.035

    /** How steeply the glass meets the bezel, in degrees from flat. */
    const val EDGE_TILT_DEG = 78.0

    /** Glass's refractive index, and so how much it reflects face on. */
    const val INDEX = 1.5
    val R0 = ((INDEX - 1.0) / (INDEX + 1.0)).let { it * it }

    /** The ceiling light's radius, as the phone sees it, in degrees. */
    const val LAMP_DEG = 32.0

    /** How far its edge blurs, either way, in degrees. */
    const val LAMP_SOFT_DEG = 0.7

    /** Its light in the middle; at its rim it gives [LAMP_RIM] of that, falling as the cosine to the [LAMP_POW]. */
    const val LAMP_LIGHT = 0.47
    const val LAMP_RIM = 0.25
    const val LAMP_POW = 8.0

    /** The walls' light at the horizon, and how much more they give straight up. */
    const val WALL = 0.03
    const val WALL_RISE = 0.01

    /** The floor's light. */
    const val FLOOR = 0.003

    /** How far either side of the horizon, in cosines, walls give way to floor. */
    const val HORIZON = 0.05

    /** How quickly reflected light whitens the glass. */
    const val EXPOSURE = 15.0

    /** The light's colour: a little cooler than white, as daylight off glass is. */
    const val TINT = 0xFFE8F0FF.toInt()

    /** Where the dome stops and the rounded edge starts, in dial radii. */
    const val CAP_END = 1.0 - EDGE
    private const val CAP_SINE = CAP_END / DOME
    private val EDGE_SINE = sin(Math.toRadians(EDGE_TILT_DEG))
    private val LAMP = Math.toRadians(LAMP_DEG)
    private val LAMP_SOFT = Math.toRadians(LAMP_SOFT_DEG)

    /** The rounded edge's own radius of curvature, in dial radii. */
    val CURL = EDGE / (EDGE_SINE - CAP_SINE)

    /** The sine of the glass's slope [r] dial radii from the middle. */
    fun slopeSine(r: Double): Double =
        if (r <= CAP_END) r / DOME else minOf(EDGE_SINE, CAP_SINE + (r - CAP_END) / CURL)

    /** How far from the middle the glass slopes at a sine of [sine], in dial radii; null past its edge. */
    fun radiusAt(sine: Double): Double? = when {
        sine < 0.0 -> null
        sine <= CAP_SINE -> sine * DOME
        sine <= EDGE_SINE + 1e-12 -> minOf(1.0, CAP_END + (sine - CAP_SINE) * CURL)
        else -> null
    }

    /**
     * Where the lamp's middle shows on the dial, in dial radii from the
     * middle — x to the right, y down the screen — for the phone's up as
     * its accelerometer gives it: [ux] to the right, [uy] up the screen,
     * [uz] out of it; and, third, the cosine at which the eye meets the
     * glass there. The glass shows it where it faces half way between up
     * and the eye. Null when there is no up to go by, or no glass faces
     * that way.
     */
    fun spot(ux: Float, uy: Float, uz: Float): FloatArray? {
        val u = hypot(hypot(ux.toDouble(), uy.toDouble()), uz.toDouble())
        if (u < 1e-6) return null
        // Half way between up and the eye (0, 0, 1).
        val hx = ux / u
        val hy = uy / u
        val hz = uz / u + 1.0
        val h = sqrt(hx * hx + hy * hy + hz * hz)
        if (h < 1e-9) return null
        val across = hypot(hx, hy)
        val r = radiusAt(across / h) ?: return null
        val facing = (hz / h).toFloat()
        if (across < 1e-12) return floatArrayOf(0f, 0f, facing)
        return floatArrayOf((r * hx / across).toFloat(), (-r * hy / across).toFloat(), facing)
    }

    /** How much light the glass throws back where the eye meets it at a cosine of [facing]. */
    fun reflectance(facing: Double): Double {
        val q = 1.0 - facing.coerceIn(0.0, 1.0)
        val q2 = q * q
        return R0 + (1.0 - R0) * q2 * q2 * q
    }

    /**
     * The room's light along a look [cosUp] — the cosine of its angle from
     * up: the floor, the walls, and the lamp overhead in front of them.
     */
    fun radiance(cosUp: Double): Double {
        val k = cosUp.coerceIn(-1.0, 1.0)
        val room = FLOOR + (WALL + WALL_RISE * max(k, 0.0) - FLOOR) * smooth(-HORIZON, HORIZON, k)
        if (k <= 0.0) return room
        val inLamp = smooth(LAMP + LAMP_SOFT, LAMP - LAMP_SOFT, acos(k))
        if (inLamp <= 0.0) return room
        val lamp = LAMP_LIGHT * (LAMP_RIM + (1.0 - LAMP_RIM) * k.pow(LAMP_POW))
        return room + inLamp * (lamp - room)
    }

    /**
     * The look the glass throws back at ([x], [y]) dial radii from the
     * middle — x to the right, y down the screen — as (right, up the
     * screen, out of it); for a point past the edge, the edge's.
     */
    fun reflected(x: Double, y: Double): DoubleArray {
        val r = hypot(x, y)
        if (r < 1e-12) return doubleArrayOf(0.0, 0.0, 1.0)
        val s = slopeSine(minOf(r, 1.0))
        val c = sqrt(1.0 - s * s)
        val s2 = 2.0 * s * c
        val c2 = 1.0 - 2.0 * s * s
        return doubleArrayOf(s2 * x / r, -s2 * y / r, c2)
    }

    /**
     * What the glass at ([x], [y]) dial radii from the middle shows, as a
     * share of white: the room's light along the look it throws back, as
     * much of it as the glass reflects there, and as film takes it. Up is
     * ([ux], [uy], [uz]) in the phone's frame, of any length; [dim] is how
     * much of its light the room has. Nought past the edge, or with no up.
     */
    fun lightAt(x: Double, y: Double, ux: Double, uy: Double, uz: Double, dim: Double = 1.0): Double {
        val u = hypot(hypot(ux, uy), uz)
        if (u < 1e-9 || hypot(x, y) > 1.0) return 0.0
        val across = hypot(ux, uy)
        // Turned so that up leans along +p: the reflection is the same
        // either side of that line, and is worked out there.
        if (across < 1e-12) return lightAligned(hypot(x, y), 0.0, 0.0, uz / u, dim)
        val p = (x * ux - y * uy) / across
        val q = (x * uy + y * ux) / across
        return lightAligned(p, q, across / u, uz / u, dim)
    }

    /**
     * [lightAt], with the dial turned so that up leans along +[p]: [lean]
     * is the sine of up's angle from straight out of the screen, [out] its
     * cosine. Past the edge, the edge's light — the glass's outline is
     * drawn round it.
     */
    fun lightAligned(p: Double, q: Double, lean: Double, out: Double, dim: Double = 1.0): Double {
        val r = hypot(p, q)
        val s = slopeSine(minOf(r, 1.0))
        val c = sqrt(1.0 - s * s)
        val s2 = 2.0 * s * c
        val c2 = 1.0 - 2.0 * s * s
        val toward = if (r < 1e-12) 0.0 else p / r
        val cosUp = s2 * toward * lean + c2 * out
        val light = dim * radiance(cosUp)
        return 1.0 - exp(-EXPOSURE * reflectance(c) * light)
    }

    /** Steps across a texel on the rounded edge, along the radius, over which it is averaged. */
    const val BAND_STEPS = 12

    /**
     * The light of one texel of a map [texel] dial radii across, centred
     * at ([p], [q]) on the dial turned as for [lightAligned]. On the dome,
     * the light at its middle: the dome shows the room at well under a
     * degree a texel, and filtering between texels follows it. On the
     * rounded edge the room is squeezed — the look's angle sweeps tens of
     * degrees across a texel, a lamp's edge into a sliver of a pixel — and
     * a texel's middle would catch the sliver or miss it as the phone
     * moved, so there the texel is its average across its breadth along
     * the radius, in [BAND_STEPS] steps. Round the rim the room changes
     * as slowly as on the dome: averaging two ways round as well changed
     * no texel by as much as a ten-thousandth.
     */
    fun texelLight(p: Double, q: Double, texel: Double, lean: Double, out: Double, dim: Double = 1.0): Double {
        val r = hypot(p, q)
        if (r + texel < CAP_END) return lightAligned(p, q, lean, out, dim)
        var sum = 0.0
        for (i in 0 until BAND_STEPS) {
            val along = 1.0 + texel * ((i + 0.5) / BAND_STEPS - 0.5) / r
            sum += lightAligned(p * along, q * along, lean, out, dim)
        }
        return sum / BAND_STEPS
    }

    /**
     * The up a phone is held at when nothing says otherwise: leaning back
     * forty-five degrees, as one is held to be read.
     */
    val HELD = floatArrayOf(0f, 0.7071f, 0.7071f)

    private fun smooth(from: Double, to: Double, x: Double): Double {
        val t = ((x - from) / (to - from)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }
}
