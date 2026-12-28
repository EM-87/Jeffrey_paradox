package com.em87.weirdclock

/**
 * The light on the globe: how brightly the sun lights a place, the air at
 * the edge of the world, and where a cloud's shadow falls.
 *
 * The globe was a photograph laid on a disc with the night put over half
 * of it. Every place the sun was up over was lit alike, noon and the
 * last minute before sunset; the world ended at a line drawn round it;
 * and the cloud was a white veil that touched nothing. Held beside a
 * globe that is drawn as a lit ball it looked like what it was, which is
 * a map. These three things are most of the difference, and none of
 * them needs the earth drawn any other way than it is: each is one more
 * picture laid over the disc, worked out once for where the sun stands.
 * The mountains came after, the same way — see [GroundLight] — and with
 * them the light the air has of its own on the night side: see [glow].
 *
 * Everything here is asked in the frame the globe is drawn in — the
 * middle of the disc at nought, its edge at one, the far side behind —
 * and of the sun by how high it stands over a place, as the cosine of
 * its angle from straight up: see [Hemisphere.cosZenith].
 */
object GlobeLight {

    // ---------------------------------------------------------- the ground

    /**
     * How much of its light the ground keeps with the sun on the horizon,
     * and how fast it comes up to all of it as the sun climbs.
     *
     * Not the law a matt ball obeys, which is the cosine itself: nought
     * at the terminator and half with the sun thirty degrees up. A ball
     * lit that way is a crescent of bright earth in a black disc, and a
     * clock's face that cannot be read over half of Europe on a winter
     * noon. The real earth is not lit that way either — the air scatters
     * light into the low-sun side, which is why a photograph from far
     * off is evenly bright nearly to the edge of the night. So a floor,
     * and a curve that rises quickly from it: with the sun fifteen
     * degrees up a place has seven tenths of its light, with it thirty
     * up more than four fifths.
     *
     * Looked at, both of them: at a third and a curve of 0.6 the ice
     * round the south pole in November was grey; at these it is white
     * again and the ball is still a ball.
     */
    const val FLOOR = 0.40
    const val CURVE = 0.5

    /**
     * How much of its full brightness a place has with the sun this high:
     * all of it under the sun, [FLOOR] of it on the terminator and on
     * into the twilight, where the night is laid over it anyway.
     */
    fun sunlight(cosZenith: Double): Double {
        if (cosZenith <= 0.0) return FLOOR
        return FLOOR + (1.0 - FLOOR) * Math.pow(cosZenith.coerceAtMost(1.0), CURVE)
    }

    // ------------------------------------------------ the colour of a low sun

    /**
     * What there is between the sea and space takes out of the sun's light
     * on its way straight down, in red, green and blue: the logarithm of
     * how much is left. The [CLEAR] air itself, by Rayleigh's law, at 610,
     * 550 and 465 nm; its ozone, three millimetres of it if it lay on the
     * ground, which takes the orange (0.037, 0.027, 0.003); and a little
     * haze (0.087, 0.100, 0.124).
     */
    internal val TAKEN = doubleArrayOf(0.188, 0.224, 0.321)
    private val CLEAR = doubleArrayOf(0.064, 0.097, 0.193)

    /** The light the rest of the sky gives, which is what was taken out of the sun's: bluer than the sun's by as much. */
    private val SKY = doubleArrayOf(0.85, 1.0, 1.25)

    /**
     * How much light a white thing sends up from a sun [degrees] up, in red,
     * green and blue, as shares of what falls on it outside the air: the
     * sun's own, through as much air as it comes through; the sky's; and
     * what the air over it sends up without its ever having got down, which
     * is blue, and is why snow under a sun fifteen degrees high is yellow to
     * whoever stands on it and white from space.
     *
     * On the ground, or on the tops of clouds five miles up — [tops] — which
     * have a third of the air over them and see the sun for nearly three
     * degrees after the ground has lost it, through more and more air. And
     * neither is flat: a cloud has a side to the sun, and so have hills and
     * woods, though less of one, and it is on those that the last of the
     * sun falls. That is the whole of why a sunset is in the clouds first,
     * then in the hills, and not on the sea.
     *
     * The air it comes through is Kasten and Young's (1989), and for the
     * clouds what adding it up along the ray comes to; the sky's light, what
     * is measured under it from full day to the last of the dusk; and the
     * air's own, one scattering of it by Rayleigh's law, seen from overhead.
     */
    private fun light(degrees: Double, tops: Boolean): DoubleArray {
        val up = Math.sin(Math.toRadians(degrees))
        val over = if (tops) 0.355 else 1.0
        val masses = masses(degrees)
        val sky = if (degrees < 0.0) 0.0055 * Math.exp(0.95 * degrees) else 0.0055 + 0.2 * up / (1.0 + up)
        val through = over * masses * Math.exp(0.45 * maxOf(0.0, -degrees))
        val facing = maxOf(up, if (tops) 0.45 else 0.25)
        val dusk = Math.exp(0.95 * minOf(0.0, degrees))
        return DoubleArray(3) {
            val both = TAKEN[it] * over * (masses + 1.0)
            val air = CLEAR[it] * over * 0.75 * (1.0 + up * up) / 4.0 * (1.0 - Math.exp(-both)) / both * dusk
            WHITE * (Math.exp(-TAKEN[it] * through) * facing + (if (tops) 0.6 else 1.0) * sky * SKY[it]) + air
        }
    }

    /** [light] on the ground, for what else is seen by it — see [SeaGlint]. */
    internal fun white(degrees: Double): DoubleArray = light(degrees, tops = false)

    /** How much of the light on it snow sends back, and thick cloud. */
    private const val WHITE = 0.85

    /** How many times as much air as there is straight up a light [degrees] up comes through; for one that has set, as if it were setting. */
    internal fun masses(degrees: Double): Double {
        val risen = maxOf(0.0, degrees)
        return 1.0 / (Math.sin(Math.toRadians(risen)) + 0.50572 * Math.pow(risen + 6.07995, -1.6364))
    }

    /**
     * How much of its red, green and blue a place keeps with the sun this
     * high: as much of all of them together as [sunlight] gives it, and more
     * of the red than of the blue where the light comes in low. Against
     * [NOON], which is about how high it was for the pictures the world is
     * made of, so that under a high sun every colour is as it was
     * photographed. In a picture's own numbers and not in light, which go as
     * its power of 1/2.2.
     */
    fun colour(cosZenith: Double, tops: Boolean): DoubleArray {
        val degrees = Math.toDegrees(Math.asin(cosZenith.coerceIn(-1.0, 1.0)))
        val now = light(degrees, tops)
        val noon = light(NOON, tops)
        val tint = DoubleArray(3) { now[it] / noon[it] }
        val all = 0.2126 * tint[0] + 0.7152 * tint[1] + 0.0722 * tint[2]
        val kept = sunlight(cosZenith)
        return DoubleArray(3) { kept * Math.pow(tint[it] / all, 1.0 / 2.2) }
    }

    /** How high the sun stood over what was photographed, in degrees: the satellites go over in the early afternoon. */
    private const val NOON = 50.0

    /**
     * [colour] as pixels, for every height of the sun there is a use for:
     * from where the night has all of it — see [HemisphereView.DUSK] — to
     * straight up. Asked for at a quarter of a million points of a disc.
     */
    private val GROUND = IntArray(STEPS) { pixel(it, tops = false) }
    private val TOPS = IntArray(STEPS) { pixel(it, tops = true) }

    private fun pixel(step: Int, tops: Boolean): Int {
        val colour = colour(LOWEST + (1.0 - LOWEST) * step / (STEPS - 1), tops)
        var out = 0xFF
        for (c in colour) out = (out shl 8) or Math.round(c * 255.0).toInt().coerceIn(0, 255)
        return out
    }

    /** What to multiply a point of the ground by with the sun this high over it, or a cloud's top: opaque, white for all of its light. */
    fun lit(cosZenith: Double, tops: Boolean): Int {
        val step = ((cosZenith - LOWEST) * ((STEPS - 1) / (1.0 - LOWEST)) + 0.5).toInt().coerceIn(0, STEPS - 1)
        return if (tops) TOPS[step] else GROUND[step]
    }

    private const val LOWEST = -0.12
    private const val STEPS = 1024

    // ------------------------------------------------------------- the air

    /** The colour of the air seen edge-on with the sun on it; and where the sun is setting there, which it shines through more of. */
    const val AIR = 0x78B6FF
    const val AIR_LOW = 0xFFA066

    /** How far outside the edge of the world the air can be seen, in radii of the world. */
    const val AIR_REACH = 0.035

    /** How much of what is behind it the air hides at the very edge, where it is thickest. */
    const val AIR_THICKEST = 0.55

    /**
     * How quickly the air thins inward from the edge. Looking straight
     * down there is next to none between the eye and the ground; at the
     * edge the line of sight runs along it. A power of how far the
     * ground is turned away, steep enough that the middle three quarters
     * of the disc are left alone.
     */
    const val AIR_INWARD = 3.0

    /**
     * The sun's height at which the air is not lit at all, and at which
     * it is lit outright: a little below the horizon, since the air is
     * above the ground and sees the sun after the ground has lost it,
     * to ten degrees up.
     */
    const val AIR_DARK = -0.08
    const val AIR_LIT = 0.17

    /** The sun's height by which the air has no more of [AIR_LOW] in it: eight degrees. All of it is, where it begins to be lit. */
    const val AIR_BLUE = 0.14

    /**
     * What to lay over a point of the picture for the air there, as a
     * colour with how much of it: [rho] is how far the point is from the
     * middle of the disc, one being the edge of the world, and
     * [cosZenith] how high the sun stands over the nearest ground — the
     * ground at that point inside the edge, the edge itself outside it.
     *
     * Thickest at the edge and the same on both sides of it, so that the
     * edge is not a seam: thinning inward as the ground turns to face
     * the eye, and outward to nothing at [AIR_REACH]. None on the night
     * side. The air there is as thick and nothing lights it — but for what
     * it has by itself: see [limb].
     */
    fun air(rho: Double, cosZenith: Double): Int {
        // Half the world, and the power below is the dear part of this.
        if (cosZenith <= AIR_DARK) return AIR
        val depth = if (rho <= 1.0) {
            val facing = Math.sqrt((1.0 - rho * rho).coerceAtLeast(0.0))
            Math.pow(1.0 - facing, AIR_INWARD)
        } else {
            val out = ((rho - 1.0) / AIR_REACH).coerceIn(0.0, 1.0)
            (1.0 - out) * (1.0 - out)
        }
        return veil(AIR_THICKEST * depth * airLit(cosZenith), airColour(cosZenith))
    }

    /** All of the air at the edge of a world that hangs in space: what the sun makes of it, and its own light where there is less of the sun's. */
    fun limb(rho: Double, cosZenith: Double): Int {
        val sunlit = air(rho, cosZenith)
        val own = GLOW_SHARE * haze(rho) * (1.0 - airLit(cosZenith))
        if (own <= 0.0) return sunlit
        val share = (sunlit ushr 24) / 255.0
        return veil(share + own, between(sunlit and 0xFFFFFF, GLOW, own / (share + own)))
    }

    /** How much of its light the air at the edge of the world has with the sun [cosZenith] high there, from nought to one. */
    private fun airLit(cosZenith: Double): Double {
        val lit = ((cosZenith - AIR_DARK) / (AIR_LIT - AIR_DARK)).coerceIn(0.0, 1.0)
        return lit * lit * (3.0 - 2.0 * lit)
    }

    /** What colour the sun makes the air there. */
    private fun airColour(cosZenith: Double): Int =
        between(AIR, AIR_LOW, ((AIR_BLUE - cosZenith) / (AIR_BLUE - AIR_DARK)).coerceIn(0.0, 1.0))

    private fun between(from: Int, to: Int, share: Double): Int {
        var out = 0
        for (shift in intArrayOf(16, 8, 0)) {
            val a = (from shr shift) and 0xFF
            out = (out shl 8) or Math.round(a + (((to shr shift) and 0xFF) - a) * share).toInt()
        }
        return out
    }

    private fun veil(share: Double, colour: Int): Int = (Math.round(share * 255.0).toInt() shl 24) or colour

    // ------------------------------------------------- the edge of the world

    /**
     * The light the air has of its own.
     *
     * Sixty miles up, where the sun has taken the oxygen apart by day, it
     * goes together again by night and gives back what that took, in green;
     * there is sodium under it, from the meteors, that shines yellow, and
     * the two of them are the thin line round the night side in every
     * photograph from the space station. The edge of the world was a grey
     * line, as wide by day as by night, that nobody had seen there. This is
     * where it is seen: an earth's edge with nothing on it, and a hundredth
     * and a half of the radius out from it the shell, edge on.
     */
    const val GLOW = 0xA8E8B0

    /** Where the shell is, from its foot to its top, in radii of the world: from fifty-six to sixty-two miles. */
    private const val GLOW_FOOT = 1.0 + 90.0 / 6371.0
    private const val GLOW_TOP = 1.0 + 100.0 / 6371.0

    /** How far out it is seen the brightest. */
    const val GLOW_AT = GLOW_FOOT

    /**
     * How much of its colour the line is laid with, and the rest of the shell:
     * about as bright as the grey line was, which was there to be seen. Beside
     * a world in the sun it is a good deal less.
     */
    const val GLOW_MOST = 0.6
    internal const val GLOW_SHARE = 0.75

    /**
     * How bright the shell is, seen [rho] from the middle of the world, out
     * of one for the brightest: as much as the way through it is long. Twice
     * over outside the world, where it is gone through on the near side and
     * on the far, and on this side of it once. Looking straight down on it
     * there is a seventieth of what there is along it.
     */
    fun glow(rho: Double): Double {
        val way = Math.sqrt(maxOf(0.0, GLOW_TOP * GLOW_TOP - rho * rho)) - Math.sqrt(maxOf(0.0, GLOW_FOOT * GLOW_FOOT - rho * rho))
        return (if (rho < 1.0) 0.5 else 1.0) * way / Math.sqrt(GLOW_TOP * GLOW_TOP - GLOW_FOOT * GLOW_FOOT)
    }

    /** That but for the line itself, which is thinner than a point of the picture of the air and is drawn by itself: from its foot outward it fades. */
    internal fun haze(rho: Double): Double =
        if (rho <= HAZE_AT) glow(rho) else HAZE_MOST * maxOf(0.0, 1.0 - (rho - HAZE_AT) / HAZE_FADES)

    private const val HAZE_AT = GLOW_FOOT - 0.004
    private const val HAZE_FADES = 0.012
    private val HAZE_MOST = glow(HAZE_AT)

    /** The colour of the shell's own line with the sun [cosZenith] high at that edge of the world: none of it by day, when there is the blue. */
    fun shell(cosZenith: Double): Int = veil(GLOW_MOST * (1.0 - airLit(cosZenith)), GLOW)

    /**
     * And of the edge itself. By day it is the air's; and by night there is
     * none to be seen, so it is as dark as what is on both sides of it: with
     * nothing there the last of the pictures' own points were, one in ten of
     * them with a bit of the day in it from under the night.
     */
    fun edge(cosZenith: Double): Int {
        val day = EDGE_DAY * airLit(cosZenith)
        val night = EDGE_NIGHT * (1.0 - airLit(cosZenith))
        return veil(day + night, between(airColour(cosZenith), DARK, night / (day + night)))
    }

    private const val EDGE_DAY = 0.6
    private const val EDGE_NIGHT = 0.95
    private const val DARK = 0x04060F

    // ---------------------------------------------------------- the shadow

    /**
     * How high a cloud is taken to stand over its shadow, in radii of the
     * world; how far the shadow is thrown at the most; and how dark it is
     * under the sun.
     *
     * Six thousandths of the radius is thirty-eight kilometres, three times
     * as high as the highest cloud there is, as the mountains on a relief
     * globe are: at life size the shadow is a fifth of a pixel from its cloud
     * with the sun half way up, and the cloud is a veil again. And it goes
     * out as shadows do, by the tangent of how far the sun is from straight
     * up, so with the sun at noon it is under the cloud and in the last of
     * the day it is as long as the cloud is wide: up to a twenty-fifth of
     * the radius, for on the edge of the night it would have no end.
     */
    const val SHADOW_HEIGHT = 0.006
    const val SHADOW_REACH = 0.04
    const val SHADOW_DEPTH = 0.45

    /**
     * How far a cloud's shadow is thrown with the sun this high over it, in
     * radii of the world, for each unit of the way to the sun as it lies
     * along the ground there — which is the way to the sun less what of it
     * is straight up, and is as long as the sine of how far the sun is from
     * that. Nought with no sun to throw it.
     *
     * [SHADOW_HEIGHT] by the tangent, then, up to [SHADOW_REACH].
     */
    fun thrown(cosZenith: Double): Double {
        if (cosZenith <= 0.0) return 0.0
        val far = SHADOW_REACH / Math.sqrt((1.0 - cosZenith * cosZenith).coerceAtLeast(1e-12))
        return minOf(far, SHADOW_HEIGHT / cosZenith)
    }

    /**
     * How dark a shadow is with the sun this high: [SHADOW_DEPTH] under it,
     * two thirds as dark with it five degrees up and not at all when it has
     * set, as the light it keeps off is less and less of the light there is
     * and the rest, which is the sky's, comes round the cloud.
     */
    fun shadow(cosZenith: Double): Double =
        if (cosZenith <= 0.0) 0.0 else SHADOW_DEPTH * 1.05 * cosZenith / (cosZenith + 0.05)
}
