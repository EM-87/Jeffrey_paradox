package com.em87.weirdclock

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The ball turned a little further than it was painted.
 *
 * The world is painted into its discs a step of its turn at a time, for it
 * takes longer than a frame to, and a finger does not go in steps: turned
 * slowly the earth went round in jumps of a degree and a half, a dozen
 * points of the glass each, and turned fast it was the painting that was
 * waited for. But a ball that has turned by two degrees is very nearly the
 * same picture with everything in it somewhere else, and where is known: so
 * the picture last painted is laid over a net, each knot of the net is put
 * where the place under it has got to, and what is between the knots goes
 * along. It is what a virtual reality helmet does when its next picture is
 * late and the head has already moved.
 *
 * What it cannot do is bring up what was behind the edge of the world. By
 * [MOST_DEG] that is a strip less than a pixel wide, and it is under the air.
 */
internal object BallTurn {

    /** How many squares the net has each way, and how many numbers it takes: two for each of its knots. */
    const val CELLS = 32
    const val NUMBERS = 2 * (CELLS + 1) * (CELLS + 1)

    /** The furthest a picture is turned before another is wanted, in degrees. */
    const val MOST_DEG = 3.0

    /**
     * Where the knots go for the ball turned on by [byDeg], eastward as the
     * earth goes: across and down, for a picture whose corner is at [left]
     * and [top] and which is [across] wide, [into] an array of [NUMBERS] in
     * the order [android.graphics.Canvas.drawBitmapMesh] has them.
     *
     * Round the world's axis, which stands up and leans towards the eye by
     * [Hemisphere.TILT]: Rodrigues' formula. A knot off the world goes as
     * the flat picture through its middle does, which is on from how the
     * edge itself goes.
     */
    fun net(byDeg: Double, left: Float, top: Float, across: Float, into: FloatArray): FloatArray {
        val by = Math.toRadians(byDeg)
        val tilt = Math.toRadians(Hemisphere.TILT)
        val up = cos(tilt)
        val near = sin(tilt)
        val c = cos(by)
        val s = sin(by)
        val half = across / 2f
        var at = 0
        for (row in 0..CELLS) {
            val y = 1.0 - 2.0 * row / CELLS
            for (column in 0..CELLS) {
                val x = 2.0 * column / CELLS - 1.0
                val z = sqrt((1.0 - x * x - y * y).coerceAtLeast(0.0))
                val along = (up * y + near * z) * (1.0 - c)
                val goesX = x * c + (up * z - near * y) * s
                val goesY = y * c + near * x * s + up * along
                into[at++] = left + half * (1.0 + goesX).toFloat()
                into[at++] = top + half * (1.0 - goesY).toFloat()
            }
        }
        return into
    }
}
