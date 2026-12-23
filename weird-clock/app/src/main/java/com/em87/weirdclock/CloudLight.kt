package com.em87.weirdclock

import kotlin.math.sqrt

/**
 * A cloud as the sun lights it: with a side to the sun and a side away from
 * it, red where the sun is low, and with its shadow on the ground beyond.
 *
 * "Tienen sombra pero no volumen." The cloud was a white veil, as white on
 * one side of a storm as on the other. But the picture says how thick it is
 * everywhere, and thick cloud stands higher than thin: so it is a country
 * of hills, seven miles high at the most, and is lit as one. Each slope has
 * the light of a surface that leans as it does, by Lambert's law, against a
 * level one's — more the lower the sun, which is why the towers of a storm
 * stand out in the evening and at noon it is a white sheet.
 *
 * The slopes are the picture's own, which has a point every fifteen miles,
 * and are not steep: there is nothing in it to exaggerate but what is
 * written down as [RELIEF].
 */
object CloudLight {

    /** How high the thickest cloud stands, in radii of the world: twelve kilometres. */
    private const val HEIGHT = 12.0 / 6371.0

    /** How many times as steep as they are the slopes are lit. */
    const val RELIEF = 1.6

    /** The least of its light a slope away from the sun keeps: the sky's, and what the cloud beside it throws. */
    const val LEAST = 0.5f

    /**
     * How far either side of a point its slope is taken from, in pixels of
     * the disc: thirty miles each way. From the points beside it, it was the
     * grain of the photograph that was lit, and thin cloud came out as sand.
     */
    private const val ACROSS = 2

    /** The lowest the sun is taken to stand over a slope, as [Hemisphere.cosZenith]: under that every slope would be black or white. */
    private const val LOW = 0.10

    /**
     * The pixels of a cloud's disc: [cover] of it at each point of [disc],
     * out of 255, with the sun [sun] away — across, down and towards the
     * eye, in the disc's own frame, as [Hemisphere.project] gives it. The
     * cloud as opaque as there is of it, less at the edge of the world — see
     * [SatelliteClouds.edge] — in the colour the sun gives its top there —
     * see [GlobeLight.lit].
     *
     * And under it, in black, the shadow of the cloud that stands between
     * the place and the sun — see [GlobeLight.thrown] and
     * [GlobeLight.shadow].
     *
     * One point for every [step] each way, for a cloud that is going by too
     * fast to be looked at.
     */
    fun paint(disc: DiscProjection, cover: ByteArray, sun: DoubleArray, into: IntArray, step: Int = 1) {
        val size = disc.size
        val half = size / 2f
        val pixel = 1f / half
        // The slope between two points [ACROSS] pixels either side, for each unit of cover.
        val steep = (HEIGHT * RELIEF / SatelliteClouds.THICKEST * half / (2 * ACROSS)).toFloat()
        val sunX = sun[0].toFloat()
        val sunY = sun[1].toFloat()
        val sunZ = sun[2].toFloat()
        val lines = size / step
        Strips.over(lines) { from, until ->
            for (line in from until until) {
                val py = line * step
                val y = (py + 0.5f - half) * pixel
                val row = py * size
                for (n in 0 until lines) {
                    val px = n * step
                    val at = row + px
                    val to = line * lines + n
                    into[to] = 0
                    val x = (px + 0.5f - half) * pixel
                    val within = 1f - x * x - y * y
                    if (within <= 0f) continue
                    val here = cover[at].toInt() and 0xFF
                    val facing = sqrt(within)
                    val cosZ = x * sunX + y * sunY + facing * sunZ
                    if (here == 0 && cosZ <= 0f) continue
                    // Along the ground there towards the sun, as it is seen:
                    // the way to the sun less what of it is straight up.
                    val alongX = sunX - cosZ * x
                    val alongY = sunY - cosZ * y
                    val step = if (cosZ <= 0f) 0 else (cosZ * STEPS + 0.5f).toInt()
                    val limb = if (facing * THINS < 1f) facing * THINS else 1f
                    // What stands between the place and the sun, and how dark that makes it there.
                    val thrown = THROWN[step] * half
                    val across = (px + alongX * thrown + 0.5f).toInt()
                    val down = (py + alongY * thrown + 0.5f).toInt()
                    val between = if (across in 0 until size && down in 0 until size) cover[down * size + across].toInt() and 0xFF else 0
                    val shadow = SHADOW[step] * limb * between
                    if (here == 0) {
                        into[to] = (shadow + 0.5f).toInt() shl 24
                        continue
                    }
                    // Up the slope towards the sun. A point off the world is
                    // as high as this one.
                    val inside = disc.rho[at] < INSIDE
                    val left = if (inside || onWorld(disc, px - ACROSS, py)) cover[at - ACROSS].toInt() and 0xFF else here
                    val right = if (inside || onWorld(disc, px + ACROSS, py)) cover[at + ACROSS].toInt() and 0xFF else here
                    val above = if (inside || onWorld(disc, px, py - ACROSS)) cover[at - ACROSS * size].toInt() and 0xFF else here
                    val below = if (inside || onWorld(disc, px, py + ACROSS)) cover[at + ACROSS * size].toInt() and 0xFF else here
                    val rising = ((right - left) * alongX + (below - above) * alongY) * steep
                    val leaning = (1f - rising * OVER[step]).coerceIn(LEAST, 1f)
                    val cloud = here * limb
                    val all = cloud + shadow * (1f - cloud * (1f / 255f))
                    // The shadow gives no light, so there is as much less of the cloud's in what the two of them hide.
                    val given = leaning * cloud / all
                    val lit = GlobeLight.lit(cosZ.toDouble(), tops = true)
                    into[to] = ((all + 0.5f).toInt() shl 24) or
                        ((((lit shr 16) and 0xFF) * given + 0.5f).toInt() shl 16) or
                        ((((lit shr 8) and 0xFF) * given + 0.5f).toInt() shl 8) or
                        ((lit and 0xFF) * given + 0.5f).toInt()
                }
            }
        }
    }

    private fun onWorld(disc: DiscProjection, px: Int, py: Int): Boolean =
        px >= 0 && py >= 0 && px < disc.size && py < disc.size && disc.onWorld(py * disc.size + px)

    /** How far out all of a point's neighbours are on the world too, on the coarsest disc there is. */
    private const val INSIDE = 0.95f

    /** How fast cloud is as thick as it is, in from the edge of the world — see [SatelliteClouds.LIMB]. */
    private const val THINS = (1.0 / SatelliteClouds.LIMB).toFloat()

    /** [GlobeLight.thrown], [GlobeLight.shadow] and one over the sun's height, down to [LOW], by how high it is, from down to straight up: asked at a hundred thousand points each time the clouds are lit. */
    private const val STEPS = 1024
    private val THROWN = FloatArray(STEPS + 1) { GlobeLight.thrown(it / STEPS.toDouble()).toFloat() }
    private val SHADOW = FloatArray(STEPS + 1) { GlobeLight.shadow(it / STEPS.toDouble()).toFloat() }
    private val OVER = FloatArray(STEPS + 1) { (1.0 / maxOf(it / STEPS.toDouble(), LOW)).toFloat() }
}
