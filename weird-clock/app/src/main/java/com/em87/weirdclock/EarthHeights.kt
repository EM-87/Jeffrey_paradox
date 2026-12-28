package com.em87.weirdclock

import android.content.res.Resources
import android.graphics.BitmapFactory

/**
 * How high the ground stands, all over the world, for the sun to be put on
 * it — see [GroundLight].
 *
 * NOAA's ETOPO1 (Amante and Eakins, 2009), which gives it at every minute of
 * arc from the soundings and the satellites there were, with the ice as the
 * ground where there is ice: brought down to a mean for every ten and a half
 * minutes, on the same lines as the maps, and the sea for level.
 */
internal object EarthHeights {

    const val WIDTH = 2048
    const val HEIGHT = 1024

    /**
     * What the picture of it says: a point's height out of 255 of the highest
     * of them, by a power, for the low ground to have more steps than the high.
     * It is a foot and a half to the first of them and a hundred and twenty
     * at Everest.
     */
    private const val HIGHEST = 6400.0
    private const val POWER = 0.6
    private val METRES = FloatArray(256) { (HIGHEST * Math.pow(it / 255.0, 1.0 / POWER)).toFloat() }

    @Volatile
    private var held: ByteArray? = null

    /** For the tests: as if it had not been. */
    internal fun forgetForTest() {
        held = null
    }

    /** The map, if it has been read already. */
    fun ready(): ByteArray? = held

    /** The map, read if it has to be, which takes a frame or two; once for all the worlds there are. */
    fun read(resources: Resources): ByteArray = held ?: synchronized(this) {
        held ?: run {
            val picture = BitmapFactory.decodeResource(
                resources, R.drawable.earth_heights, BitmapFactory.Options().apply { inScaled = false }
            )
            val map = ByteArray(WIDTH * HEIGHT)
            val row = IntArray(WIDTH)
            for (y in 0 until HEIGHT) {
                picture.getPixels(row, 0, WIDTH, 0, y, WIDTH, 1)
                for (x in 0 until WIDTH) map[y * WIDTH + x] = row[x].toByte()
            }
            picture.recycle()
            map.also { held = it }
        }
    }

    /**
     * How many metres up the ground is at a point of the [map], from the four
     * there are round it — see [Hemisphere.between], which this is of one
     * number and not of three.
     */
    fun over(map: ByteArray, u: Double, v: Double): Float {
        val x = u * WIDTH - 0.5
        val y = (v * HEIGHT - 0.5).coerceIn(0.0, HEIGHT - 1.0)
        val left = Math.floor(x).toInt()
        val top = y.toInt()
        val across = (x - left).toFloat()
        val down = (y - top).toFloat()
        val x0 = Math.floorMod(left, WIDTH)
        val x1 = if (x0 + 1 == WIDTH) 0 else x0 + 1
        val row0 = top * WIDTH
        val row1 = minOf(top + 1, HEIGHT - 1) * WIDTH
        val a = METRES[map[row0 + x0].toInt() and 0xFF]
        val b = METRES[map[row0 + x1].toInt() and 0xFF]
        val c = METRES[map[row1 + x0].toInt() and 0xFF]
        val d = METRES[map[row1 + x1].toInt() and 0xFF]
        val upper = a + (b - a) * across
        return upper + (c + (d - c) * across - upper) * down
    }
}
