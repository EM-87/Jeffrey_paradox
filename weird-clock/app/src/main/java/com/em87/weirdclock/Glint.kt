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
 * at a graze, which is why the rounded edge catches the light.
 *
 * "Suaviza el efecto de reflejo en el cristal de modo que apenas sea
 * notorio, y crea dos fuentes de reflejo, plafón y cielo." Indoors the
 * glass shows the ceiling light; out of doors, the sky — the CIE's
 * standard overcast sky, three times as bright overhead as at the
 * horizon and round up as the room is, so the compass the phone may not
 * have is still not needed — over ground that gives back a fifth of the
 * light on it. Which it is, and every share between, is how likely the
 * phone is to be indoors — see [Surroundings] — and both are given per
 * lux on a level surface facing up, so that how bright they are is the
 * light the phone's own meter reads. The light the glass throws back,
 * against the light of what is under it, is how much it shows — see
 * [exposure]: a lamp's reflection is a few hundredths of it in any lit
 * room, and the open sky's a large share of the screen's own. Shown at
 * [GLARE] of that — a watch glass is coated, and so is this — and as film
 * takes light, under [A_MOST]: in proportion while faint, and never so
 * much that the dial goes.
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

    /** How much of the light a bare glass would throw back this one shows: it is coated. */
    const val GLARE = 0.4

    /** The most of the dial a reflection ever covers, as a share of white. */
    const val A_MOST = 0.35

    /** The lamp's colour, warm as a room's light is; and the sky's, a little cooler than white, as daylight off glass is. */
    const val LAMP_TINT = 0xFFFFF2E0.toInt()
    const val SKY_TINT = 0xFFE8F0FF.toInt()

    /** How much of the light on it the ground under the open sky gives back. */
    const val GROUND_ALBEDO = 0.2

    /**
     * The overcast sky overhead, per lux on the level. Its light is
     * L_z(1 + 2k)/3 a look k = cos θ from straight up, which alone would
     * put 7πL_z/9 on a level surface, 9/7π a lux; but within [HORIZON] of
     * the horizon, in the cosine, it gives way to the ground by the
     * smoothstep s, and the ground, ρ/π a lux, to it. Over the upper half
     * of all directions, dω = 2π dk:
     *
     *   1 = 2π [ (ρ/π) ∫₀ʰ (1 − s) k dk + L_z ∫₀¹ (1 + 2k)/3 · s · k dk ]
     *
     * and the smoothstep is its own mirror, 1 − s(t) = s(1 − t), which
     * gives ∫₀ʰ (1 − s) k dk = h²/20 and ∫₀ʰ (1 − s) k² dk = h³/48; so,
     * exactly,
     *
     *   L_z = (1/2π − (ρ/π) h²/20) / (7/18 − (h²/20 + h³/24)/3)
     *
     * — 0.409281, where the sky alone would be 0.409256.
     */
    val SKY_ZENITH: Double = run {
        val h = HORIZON
        val ground = GROUND_ALBEDO / Math.PI
        (1.0 / (2.0 * Math.PI) - ground * h * h / 20.0) / (7.0 / 18.0 - (h * h / 20.0 + h * h * h / 24.0) / 3.0)
    }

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
     * up: the floor, the walls, and the lamp overhead in front of them — in
     * the room's own measure; see [roomLight] for it per lux.
     */
    fun room(cosUp: Double): Double {
        val k = cosUp.coerceIn(-1.0, 1.0)
        val room = FLOOR + (WALL + WALL_RISE * max(k, 0.0) - FLOOR) * smooth(-HORIZON, HORIZON, k)
        if (k <= 0.0) return room
        val inLamp = smooth(LAMP + LAMP_SOFT, LAMP - LAMP_SOFT, acos(k))
        if (inLamp <= 0.0) return room
        val lamp = LAMP_LIGHT * (LAMP_RIM + (1.0 - LAMP_RIM) * k.pow(LAMP_POW))
        return room + inLamp * (lamp - room)
    }

    /**
     * The light [room] puts on a level surface facing up, in its own
     * measure: 2π ∫ room(k) k dk, k = cos θ, from the horizon up — in four
     * pieces, split where it is not smooth. From the horizon to [HORIZON],
     * the floor giving way to the walls by the smoothstep, with
     * ∫₀ʰ s k dk = 9h²/20 and ∫₀ʰ s k² dk = 15h³/48 (see [SKY_ZENITH]);
     * then the walls, and inside the lamp's blurred edge the lamp:
     * polynomials in k, all three, and so exactly. Across the blurred
     * edge itself, where the smoothstep is in the angle and not its
     * cosine, Gauss and Legendre's rule at [EDGE_NODES] points, exact for
     * a polynomial of twice that degree less one: over an edge a degree
     * and a half wide, it leaves nothing a double can hold.
     */
    val ROOM_ON_LEVEL: Double by lazy {
        val h = HORIZON
        val horizon = FLOOR * h * h / 2.0 + (WALL - FLOOR) * 9.0 * h * h / 20.0 + WALL_RISE * 15.0 * h * h * h / 48.0
        val outer = Math.cos(LAMP + LAMP_SOFT)
        val inner = Math.cos(LAMP - LAMP_SOFT)
        val walls = WALL * (outer * outer - h * h) / 2.0 + WALL_RISE * (outer * outer * outer - h * h * h) / 3.0
        val lamp = LAMP_LIGHT * (LAMP_RIM * (1.0 - inner * inner) / 2.0 + (1.0 - LAMP_RIM) * (1.0 - inner.pow(LAMP_POW + 2.0)) / (LAMP_POW + 2.0))
        val edge = gaussLegendre(LAMP - LAMP_SOFT, LAMP + LAMP_SOFT, EDGE_NODES) { theta ->
            val k = Math.cos(theta)
            room(k) * k * Math.sin(theta)
        }
        2.0 * Math.PI * (horizon + walls + lamp + edge)
    }

    /** Points across the lamp's blurred edge, for [ROOM_ON_LEVEL]. */
    const val EDGE_NODES = 16

    /**
     * ∫ f from [a] to [b] by Gauss and Legendre's rule at [n] points, an
     * even number: the roots of the nth Legendre polynomial, found by
     * Newton's method from Tricomi's first guess, each weighed by
     * 2/((1 − z²)P′ₙ(z)²).
     */
    fun gaussLegendre(a: Double, b: Double, n: Int, f: (Double) -> Double): Double {
        require(n >= 2 && n % 2 == 0)
        val middle = (a + b) / 2.0
        val half = (b - a) / 2.0
        var sum = 0.0
        for (i in 1..n / 2) {
            var z = Math.cos(Math.PI * (i - 0.25) / (n + 0.5))
            var slope = 0.0
            for (step in 0 until 100) {
                var p = 1.0
                var before = 0.0
                for (j in 1..n) {
                    val older = before
                    before = p
                    p = ((2.0 * j - 1.0) * z * before - (j - 1.0) * older) / j
                }
                slope = n * (z * p - before) / (z * z - 1.0)
                val was = z
                z = was - p / slope
                if (Math.abs(z - was) <= 1e-16) break
            }
            val weight = 2.0 / ((1.0 - z * z) * slope * slope)
            sum += weight * (f(middle - half * z) + f(middle + half * z))
        }
        return sum * half
    }

    /** The room's light along [cosUp] per lux on the level, in candelas a square metre. */
    fun roomLight(cosUp: Double): Double = room(cosUp) / ROOM_ON_LEVEL

    /** The open air's along [cosUp] per lux on the level: the overcast sky above the horizon, the ground below. */
    fun skyLight(cosUp: Double): Double {
        val k = cosUp.coerceIn(-1.0, 1.0)
        val sky = SKY_ZENITH * (1.0 + 2.0 * max(k, 0.0)) / 3.0
        val ground = GROUND_ALBEDO / Math.PI
        return ground + (sky - ground) * smooth(-HORIZON, HORIZON, k)
    }

    /** What is seen along [cosUp], per lux on the level, [indoors] likely under a roof. */
    fun light(cosUp: Double, indoors: Double): Double {
        val share = indoors.coerceIn(0.0, 1.0)
        return share * roomLight(cosUp) + (1.0 - share) * skyLight(cosUp)
    }

    /** How much of what is seen along [cosUp] is the room's, [indoors] likely under one: for its colour. */
    fun roomShare(cosUp: Double, indoors: Double): Double {
        val share = indoors.coerceIn(0.0, 1.0)
        val inside = share * roomLight(cosUp)
        val all = inside + (1.0 - share) * skyLight(cosUp)
        return if (all <= 0.0) share else inside / all
    }

    /** How much of the light on it a watch's white dial gives back; and how many lux there have to be in a room for its lamp to be half as much to be seen in the glass as in a lit one. */
    private const val DIAL_WHITE = 0.8
    private const val ROOM_HALF = 1.0

    /**
     * How many lux on the level a candela a square metre of the dial's
     * white is worth, by [lux] of them, on a screen whose white is [nits],
     * by day or at [night].
     *
     * "No veo la reflexión en el cristal por algún motivo", from a living
     * room that the phone's own meter gives seven or eight lux in the
     * evening. It was the room's light against the screen's, and a screen
     * shines whatever the room does: in that one the lamp was a thousandth
     * of the white. A watch's dial is lit by the light its glass throws
     * back, less in a dim room and more in a bright one, and the lamp is as
     * much to be seen on it in either: a candela of its white is π over
     * [DIAL_WHITE] of the lux there are, whatever they are. So that is what
     * this is, going out as the room does — in the dark there is no lamp to
     * be seen — and at night as much less as the dial is; and the room's
     * light over [nits]: more than the watch's once it is strong, by a
     * window or under the sky.
     */
    fun exposure(lux: Double, nits: Double, night: Boolean): Double {
        val watch = Math.PI / DIAL_WHITE * lux / (lux + ROOM_HALF) * if (night) ClockThemes.NIGHT_SHARE else 1.0
        return max(watch, lux / nits)
    }

    /**
     * That, as the dial is first drawn: a room of 150 lux and a screen of
     * two fifths — see [Surroundings.screenNits].
     */
    val DEFAULT_EXPOSURE = exposure(150.0, Surroundings.screenNits(0.4), night = false)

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
     * share of white: the light along the look it throws back, as much of
     * it as the glass reflects there, against the screen's white — see
     * [shown]. Up is ([ux], [uy], [uz]) in the phone's frame, of any
     * length; [exposure] is how many lux on the level a candela a square
     * metre of the screen's white is worth, and [indoors] how likely the
     * phone is to be under a roof. Nought past the edge, or with no up.
     */
    fun lightAt(
        x: Double, y: Double, ux: Double, uy: Double, uz: Double,
        exposure: Double = DEFAULT_EXPOSURE, indoors: Double = 1.0
    ): Double {
        val u = hypot(hypot(ux, uy), uz)
        if (u < 1e-9 || hypot(x, y) > 1.0) return 0.0
        val across = hypot(ux, uy)
        // Turned so that up leans along +p: the reflection is the same
        // either side of that line, and is worked out there.
        if (across < 1e-12) return lightAligned(hypot(x, y), 0.0, 0.0, uz / u, exposure, indoors)
        val p = (x * ux - y * uy) / across
        val q = (x * uy + y * ux) / across
        return lightAligned(p, q, across / u, uz / u, exposure, indoors)
    }

    /**
     * [lightAt], with the dial turned so that up leans along +[p]: [lean]
     * is the sine of up's angle from straight out of the screen, [out] its
     * cosine. Past the edge, the edge's light — the glass's outline is
     * drawn round it. Given [slopes], adds to them how fast the light
     * changes there: per unit of the exposure's natural logarithm, and per
     * unit of [indoors].
     */
    fun lightAligned(
        p: Double, q: Double, lean: Double, out: Double,
        exposure: Double = DEFAULT_EXPOSURE, indoors: Double = 1.0,
        slopes: DoubleArray? = null
    ): Double {
        val r = hypot(p, q)
        val s = slopeSine(minOf(r, 1.0))
        val c = sqrt(1.0 - s * s)
        val toward = if (r < 1e-12) 0.0 else p / r
        val cosUp = 2.0 * s * c * toward * lean + (1.0 - 2.0 * s * s) * out
        val share = indoors.coerceIn(0.0, 1.0)
        val inside = roomLight(cosUp)
        val outside = skyLight(cosUp)
        val thrown = GLARE * reflectance(c) * exposure
        val x = thrown * (share * inside + (1.0 - share) * outside)
        val kept = exp(-x / A_MOST)
        // a = A(1 − e^(−x/A)), x in proportion to the exposure and in
        // a straight line with the roof's share: ∂a/∂ln e = x e^(−x/A),
        // ∂a/∂s = e^(−x/A) ∂x/∂s.
        if (slopes != null) {
            slopes[0] += x * kept
            slopes[1] += thrown * (inside - outside) * kept
        }
        return A_MOST * (1.0 - kept)
    }

    /** How much of what the glass shows at ([p], [q]), turned as for [lightAligned], is the room's: for its colour. */
    fun roomShareAligned(p: Double, q: Double, lean: Double, out: Double, indoors: Double): Double {
        val r = hypot(p, q)
        val s = slopeSine(minOf(r, 1.0))
        val c = sqrt(1.0 - s * s)
        val toward = if (r < 1e-12) 0.0 else p / r
        return roomShare(2.0 * s * c * toward * lean + (1.0 - 2.0 * s * s) * out, indoors)
    }

    /**
     * How fast [roomShareAligned] changes with [indoors], s: of light R
     * from the room and K from the sky, the room's share is
     * σ = sR/(sR + (1 − s)K), and ∂σ/∂s = RK/(sR + (1 − s)K)².
     */
    fun roomShareSlopeAligned(p: Double, q: Double, lean: Double, out: Double, indoors: Double): Double {
        val r = hypot(p, q)
        val s = slopeSine(minOf(r, 1.0))
        val c = sqrt(1.0 - s * s)
        val toward = if (r < 1e-12) 0.0 else p / r
        val cosUp = 2.0 * s * c * toward * lean + (1.0 - 2.0 * s * s) * out
        val share = indoors.coerceIn(0.0, 1.0)
        val inside = roomLight(cosUp)
        val outside = skyLight(cosUp)
        val all = share * inside + (1.0 - share) * outside
        return if (all <= 0.0) 0.0 else inside * outside / (all * all)
    }

    /**
     * How fast what a texel is drawn — its [light] in its colour, as a
     * share of white, channel by channel — changes with the roof's share,
     * at the most over the three: the light's own change, [lightSlope] —
     * see [texelLight] — in the colour; and the colour's, between the
     * lamp's and the sky's by the room's share of the light — see
     * [roomShareSlopeAligned] — in the light.
     */
    fun texelColourSlope(p: Double, q: Double, lean: Double, out: Double, indoors: Double, light: Double, lightSlope: Double): Double {
        val share = roomShareAligned(p, q, lean, out, indoors)
        val shareSlope = roomShareSlopeAligned(p, q, lean, out, indoors)
        var most = 0.0
        for (shift in intArrayOf(16, 8, 0)) {
            val lamp = ((LAMP_TINT shr shift) and 0xFF) / 255.0
            val sky = ((SKY_TINT shr shift) and 0xFF) / 255.0
            val colour = sky + (lamp - sky) * share
            most = max(most, Math.abs(lightSlope * colour + light * (lamp - sky) * shareSlope))
        }
        return most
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
     * no texel by as much as a ten-thousandth. Given [slopes], they are
     * set to the texel's own, averaged the same way — see [lightAligned].
     */
    fun texelLight(
        p: Double, q: Double, texel: Double, lean: Double, out: Double,
        exposure: Double = DEFAULT_EXPOSURE, indoors: Double = 1.0,
        slopes: DoubleArray? = null
    ): Double {
        slopes?.fill(0.0)
        val r = hypot(p, q)
        if (r + texel < CAP_END) return lightAligned(p, q, lean, out, exposure, indoors, slopes)
        var sum = 0.0
        for (i in 0 until BAND_STEPS) {
            val along = 1.0 + texel * ((i + 0.5) / BAND_STEPS - 0.5) / r
            sum += lightAligned(p * along, q * along, lean, out, exposure, indoors, slopes)
        }
        if (slopes != null) {
            slopes[0] /= BAND_STEPS
            slopes[1] /= BAND_STEPS
        }
        return sum / BAND_STEPS
    }

    /** The colour a texel's light is, [indoors] likely under a roof: the lamp's and the sky's, by their shares of it at its middle. */
    fun texelTint(p: Double, q: Double, lean: Double, out: Double, indoors: Double): Int {
        if (indoors >= 1.0) return LAMP_TINT
        if (indoors <= 0.0) return SKY_TINT
        val t = roomShareAligned(p, q, lean, out, indoors)
        fun mix(shift: Int): Int {
            val a = (LAMP_TINT shr shift) and 0xFF
            val b = (SKY_TINT shr shift) and 0xFF
            return (b + (a - b) * t + 0.5).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /**
     * A flat glass — the digital screen's: "el reflejo del cristal en el
     * cronómetro digital solo puede darse sobre el LCD y con un efecto de
     * cristal plano". Seen from an eye [eye] metres off, straight out from
     * where its line meets the screen, a point [x] metres to the right of
     * that and [y] down throws the look back about the glass's one facing,
     * straight out: R = V − 2(V·N)N leaves along (x, −y, eye), as (right,
     * up the screen, out of it). So a flat glass shows a piece of the room
     * no bigger than the screen's own angle at the eye — the lamp whole
     * across it lying flat, and its edge crossing it all at once as the
     * phone is turned — where the dome squeezes the whole room into
     * itself. As much of it as Fresnel has glass throw back at the angle
     * the eye meets it there, and shown as [lightAligned] shows the dome's.
     */
    fun flatLightAt(
        x: Double, y: Double, eye: Double, ux: Double, uy: Double, uz: Double,
        exposure: Double = DEFAULT_EXPOSURE, indoors: Double = 1.0
    ): Double {
        val u = hypot(hypot(ux, uy), uz)
        if (u < 1e-9 || eye <= 0.0) return 0.0
        val look = sqrt(x * x + y * y + eye * eye)
        val cosUp = (x * ux - y * uy + eye * uz) / (look * u)
        val thrown = GLARE * reflectance(eye / look) * light(cosUp, indoors) * exposure
        return A_MOST * (1.0 - exp(-thrown / A_MOST))
    }

    /** The colour of the flat glass's light at the same point: the lamp's and the sky's, by their shares of it — see [flatLightAt]. */
    fun flatTint(x: Double, y: Double, eye: Double, ux: Double, uy: Double, uz: Double, indoors: Double): Int {
        if (indoors >= 1.0) return LAMP_TINT
        if (indoors <= 0.0) return SKY_TINT
        val u = hypot(hypot(ux, uy), uz)
        val look = sqrt(x * x + y * y + eye * eye)
        val t = if (u < 1e-9) indoors else roomShare((x * ux - y * uy + eye * uz) / (look * u), indoors)
        fun mix(shift: Int): Int {
            val a = (LAMP_TINT shr shift) and 0xFF
            val b = (SKY_TINT shr shift) and 0xFF
            return (b + (a - b) * t + 0.5).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** How far the eye is from the screen, in metres, for the flat glass: a phone held to be read. */
    const val EYE_M = 0.30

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
