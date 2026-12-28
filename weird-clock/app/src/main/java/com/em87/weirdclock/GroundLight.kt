package com.em87.weirdclock

import kotlin.math.sqrt

/**
 * The ground as the sun lights it: with mountains on it, that have a side to
 * the sun and a side away from it.
 *
 * The maps are photographs taken from overhead with the sun high, and lit
 * again by where the sun is now they were lit as a ball is that has been
 * polished: the Andes were a brown stain, at noon and at sunset alike. But
 * it is known how high the ground stands everywhere — see [EarthHeights] —
 * and a slope has the light of a surface that leans as it does, by Lambert's
 * law, against a level one's: the same as is done with the clouds, see
 * [CloudLight]. So the ranges stand out along the edge of the night, one
 * side of each in the last of the sun and the other dark already, and at
 * noon there is next to nothing to be seen of them, as there is not.
 *
 * What comes out is one more picture to be laid over the ground: black, of
 * as much of its light as a slope has lost, and where it has won some the
 * ground itself as bright as it can be, of as much of it as that is. Over a
 * ground twice as fine as it is it does as well.
 */
object GroundLight {

    /**
     * How many times as steep as they are the slopes are lit, on the finest
     * world there is, where a slope is taken over sixteen miles. Over as much
     * as that the steepest range there is rises one in twenty, and it is
     * the ridges and valleys inside it that throw what shadow is seen from
     * space: at life size there is nothing to see. Looked at, from five times
     * to twenty: at five the Alps are not there, and at twenty the Sahara is
     * gravel.
     */
    const val RELIEF = 8.0

    /**
     * And as much more on a coarser one, by this power of how much coarser:
     * the longer the way a slope is taken over, the gentler it comes out. By
     * nearly the same share for every doubling, which is what is found of all
     * the ground there is — 1.23 times from the one of our two to the other.
     */
    private const val ROUGH = 0.3

    /** The least of its light a slope away from the sun keeps, which the sky gives it; and the most one towards it can have. */
    const val LEAST = 0.35f
    const val MOST = 1.9f

    /** The lowest the sun is taken to stand over a slope: see [CloudLight]. */
    private const val LOW = 0.10

    private const val EARTH_M = 6_371_000.0

    /**
     * The pixels of the picture, for the ground on [disc]: [metres] up at each
     * point of it, and [ground] coloured, with the sun [sun] away — across,
     * down and towards the eye in the disc's own frame, as
     * [Hemisphere.project] gives it. [rows] of it from [top] on, which is
     * what [ground] and [into] are of; and one point for every [step] each
     * way, for ground that goes by too fast to be looked at.
     *
     * The sea is level, and nothing is laid over it.
     */
    fun paint(
        disc: DiscProjection, metres: ShortArray, ground: IntArray, sun: DoubleArray, into: IntArray,
        step: Int = 1, top: Int = 0, rows: Int = disc.size
    ) {
        val size = disc.size
        val half = size / 2f
        val pixel = 1f / half
        // The slope between the two points either side, for each metre.
        val steep = (RELIEF * Math.pow(FineWorld.SIZE / size.toDouble(), ROUGH) / EARTH_M * half / 2.0).toFloat()
        val sunX = sun[0].toFloat()
        val sunY = sun[1].toFloat()
        val sunZ = sun[2].toFloat()
        val across = size / step
        Strips.over(rows / step) { from, until ->
            for (line in from until until) {
                val py = top + line * step
                val y = (py + 0.5f - half) * pixel
                for (n in 0 until across) {
                    val px = n * step
                    val at = py * size + px
                    val to = line * across + n
                    into[to] = 0
                    if (metres[at] <= 0) continue
                    val x = (px + 0.5f - half) * pixel
                    val within = 1f - x * x - y * y
                    if (within <= 0f) continue
                    val facing = sqrt(within)
                    val cosZ = x * sunX + y * sunY + facing * sunZ
                    // The night has all of it.
                    if (cosZ < NIGHT) continue
                    val here = metres[at].toInt()
                    val inside = disc.rho[at] < INSIDE
                    val left = if (inside || on(disc, px - 1, py)) metres[at - 1].toInt() else here
                    val right = if (inside || on(disc, px + 1, py)) metres[at + 1].toInt() else here
                    val above = if (inside || on(disc, px, py - 1)) metres[at - size].toInt() else here
                    val below = if (inside || on(disc, px, py + 1)) metres[at + size].toInt() else here
                    // Up the slope, going along the ground towards the sun.
                    val rising = ((right - left) * (sunX - cosZ * x) + (below - above) * (sunY - cosZ * y)) * steep *
                        (if (facing < ASLANT) facing / ASLANT else 1f)
                    val leaning = 1f - rising * OVER[if (cosZ <= 0f) 0 else (cosZ * STEPS + 0.5f).toInt()]
                    if (leaning <= 1f) {
                        into[to] = ((1f - maxOf(leaning, LEAST)) * 255f + 0.5f).toInt() shl 24
                    } else {
                        val colour = ground[at - top * size]
                        val share = minOf((leaning - 1f) / (MOST - 1f), 1f)
                        into[to] = ((share * 255f + 0.5f).toInt() shl 24) or
                            (brightest((colour shr 16) and 0xFF) shl 16) or
                            (brightest((colour shr 8) and 0xFF) shl 8) or brightest(colour and 0xFF)
                    }
                }
            }
        }
    }

    private fun brightest(level: Int): Int = minOf((level * MOST + 0.5f).toInt(), 255)

    private fun on(disc: DiscProjection, px: Int, py: Int): Boolean =
        px >= 0 && py >= 0 && px < disc.size && py < disc.size && disc.onWorld(py * disc.size + px)

    /**
     * How far the ground is turned away where the mountains begin to go: by
     * more than that a point of the disc is several of the map, of which one
     * or another is read, and what comes of it is not a slope but a weave.
     * There is the thickest of the air over it as well.
     */
    private const val ASLANT = 0.6f

    /** How far out all of a point's neighbours are on the world too, on the coarsest disc there is. */
    private const val INSIDE = 0.95f

    /** How far down the sun is when the night's map is all there is to see: see [HemisphereView.DUSK]. */
    private const val NIGHT = -0.10f

    /** One over the sun's height, down to [LOW], by how high it is. */
    private const val STEPS = 1024
    private val OVER = FloatArray(STEPS + 1) { (1.0 / maxOf(it / STEPS.toDouble(), LOW)).toFloat() }
}
