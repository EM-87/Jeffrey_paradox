package com.em87.weirdclock

/**
 * The days' photographs, one after another: each place in the one that was
 * taken of it nearest to the instant.
 *
 * A photograph of the world is of a date and not of an instant: every place
 * in it is as it was at half past one of that afternoon, by the sun. One was
 * worn all over the world until the next day's was, and at midnight at
 * Greenwich, with the sun on half of it, the whole of what was on the glass
 * was another picture. And it was the day before's: the morning of the fourth
 * under the sky of the third.
 *
 * Where the nearest is no longer the one but the next, it is half past one at
 * night: twelve hours from either. So the new day goes over the world with
 * the dark, a meridian an hour behind midnight and a half, and there is
 * nothing to be seen of it but round a pole in its summer, where the one is
 * faded into the other over [SOFT_DEG].
 *
 * [first] is the day of the first of the [days], counted from 1970; one that
 * is null is a day there is no photograph of, and is the map.
 */
class PhotoDays(val first: Long, val days: List<SatellitePhoto.Picture?>) : SatellitePhoto.Ground {

    override fun stepAt(ms: Long): Long = Math.floorDiv(ms, STEP_MS)

    override fun laid(step: Long, width: Int, lay: (SatellitePhoto.Picture?) -> IntArray?): IntArray? {
        val since = (step + 0.5) * STEP_MS / DailyImageStore.DAY_MS - first - DaySky.TAKEN
        val parts = arrayOfNulls<IntArray>(days.size)
        fun part(day: Int): IntArray? = parts[day] ?: lay(days[day]).also { parts[day] = it }
        var out: IntArray? = null
        var x = 0
        while (x < width) {
            val (day, share) = over(since, x, width)
            var end = x + 1
            while (end < width && over(since, end, width) == day to share) end++
            val one = part(if (share == 255) day + 1 else day) ?: return null
            val next = if (share == 0 || share == 255) null else part(day + 1) ?: return null
            // All of it in one: that one, and no copy of it.
            if (x == 0 && end == width && next == null) return one
            val all = out ?: IntArray(one.size).also { out = it }
            for (line in x until all.size step width) {
                if (next == null) System.arraycopy(one, line, all, line, end - x)
                else for (at in line until line + end - x) all[at] = SatellitePhoto.mixed(one[at], next[at], share)
            }
            x = end
        }
        return out
    }

    /** Which day a column of the map is in, and how much it has of the one after it, out of 255. */
    private fun over(since: Double, x: Int, width: Int): Pair<Int, Int> {
        val s = (since + (x + 0.5) / width).coerceIn(0.0, days.size - 1.0)
        val day = s.toInt().coerceAtMost(maxOf(0, days.size - 2))
        val share = ((s - day - 0.5) * 360.0 / SOFT_DEG + 0.5).coerceIn(0.0, 1.0)
        return day to if (days.size == 1) 0 else Math.round(share * 255.0).toInt()
    }

    private companion object {

        /** How often the new day is taken further: by fifteen degrees, which is as much as it is faded over. */
        const val STEP_MS = 3_600_000L
        const val SOFT_DEG = 15.0
    }
}
