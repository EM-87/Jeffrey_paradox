package com.em87.weirdclock

import android.content.Context
import android.graphics.BitmapFactory

/**
 * How cold the ground is by night with nothing over it, everywhere and in
 * every month, as the grey it has in the weather satellites' infrared
 * picture — so that ground that is cold is not taken for cloud.
 *
 * That picture is a temperature, the colder the whiter, and a cloud is a
 * place colder than what is under it — see [LiveClouds]. What is under it
 * used to be told from the row: the warmest tenth of every parallel. Which
 * in July is the ground, near enough, and in January, along the parallel of
 * Irkutsk, is the Pacific. On the night of 22 December 2026, where the
 * satellite that can tell found no cloud, the hour's cloud was 89 of 255
 * thick over the land, and it was Siberia. With this it is 1.
 *
 * **Where it is from.** Two things NASA publishes for every month, the mean
 * of 2021 to 2025: the temperature of the land by night under a clear sky,
 * which NOAA-20's VIIRS measures at half past one, wherever it has any; and
 * everywhere else — the sea, the ice on it, the land it never sees clear —
 * the skin temperature of the MERRA-2 reanalysis less four degrees, which
 * is what the two differ by where there are both. As greys, by 309.6 K less
 * 0.402 for each, which is what the picture's come to against the
 * temperatures the same hour measured by Aqua; two degrees to a pixel, in
 * steps of four greys. It was tried at half a degree and in steps of one,
 * and told ground from cloud no better.
 *
 * **How good it is.** Weather is not the mean of the month: the clear
 * ground north of thirty is within a dozen greys of this two times in
 * three. On a night in the middle of each of January, April, July and
 * October 2026 the cloud found over clear land there was 92, 30, 6 and 10
 * of 255 thick, and with this 4, 3, 1 and 1: measured with one mark of the
 * thickest for the whole world, before [LiveClouds.high].
 */
class NormalGround internal constructor(private val months: ByteArray, private val width: Int, private val height: Int) {

    /**
     * The ground's grey under every pixel of a picture of the whole world
     * this size, at an instant: a month's own in the middle of it, and
     * between two middles what is between the two.
     */
    fun under(atMs: Long, wide: Int, high: Int): FloatArray {
        val day = CivilDays.dayOf(atMs, 0)
        val (year, month, _) = CivilDays.dateOf(day)
        val first = CivilDays.epochDay(year, month, 1)
        val next = if (month == 12) CivilDays.epochDay(year + 1, 1, 1) else CivilDays.epochDay(year, month + 1, 1)
        val fromMiddle = (day - first + 0.5f) / (next - first) - 0.5f
        val own = (month - 1) * width * height
        val other = Math.floorMod(month - 1 + (if (fromMiddle < 0) -1 else 1), 12) * width * height
        val share = Math.abs(fromMiddle)
        fun of(cell: Int): Float =
            (months[own + cell].toInt() and 0xFF) * (1f - share) + (months[other + cell].toInt() and 0xFF) * share
        val out = FloatArray(wide * high)
        for (y in 0 until high) {
            val v = ((y + 0.5f) * height / high - 0.5f).coerceIn(0f, height - 1f)
            val top = v.toInt()
            val below = minOf(top + 1, height - 1)
            val down = v - top
            for (x in 0 until wide) {
                val u = (x + 0.5f) * width / wide - 0.5f
                val left = Math.floor(u.toDouble()).toInt()
                val across = u - left
                val a = Math.floorMod(left, width)
                val b = Math.floorMod(left + 1, width)
                val upper = of(top * width + a) * (1f - across) + of(top * width + b) * across
                val lower = of(below * width + a) * (1f - across) + of(below * width + b) * across
                out[y * wide + x] = upper * (1f - down) + lower * down
            }
        }
        return out
    }

    companion object {
        private var held: NormalGround? = null

        /** The app's own, twelve maps of the world one under another in one picture, read once; null if it will not be read. */
        @Synchronized
        fun of(context: Context): NormalGround? {
            held?.let { return it }
            val picture = BitmapFactory.decodeResource(
                context.resources, R.drawable.ground_by_night, BitmapFactory.Options().apply { inScaled = false }
            ) ?: return null
            val pixels = IntArray(picture.width * picture.height)
            picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
            return NormalGround(ByteArray(pixels.size) { LiveClouds.grey(pixels[it]).toByte() }, picture.width, picture.height / 12)
                .also { held = it }
        }
    }
}
