package com.em87.weirdclock

/**
 * The cloud over the whole world, which is one thing at one instant and
 * another at the next.
 *
 * It was a picture, of the hour nearest the instant or of a day near it, and
 * a world turned from one to the next had the whole of its cloud changed for
 * another at once: "intenta hacer transiciones en las nubes cuando cambie de
 * mapa". A picture is still one of these, that is the same at any instant —
 * see [SatelliteClouds.Field] — and the others are made of pictures and of
 * the wind there was between them.
 */
interface Sky {

    /** Whether it is ever anything but what it is. */
    val moves: Boolean

    /** As it is at [ms], to be read place by place. */
    fun at(ms: Long): Reading

    /** How much cloud there is over a place of the map, out of 255. Nothing but what it is made of is touched, so on any thread. */
    fun interface Reading {
        fun over(u: Double, v: Double): Int
    }

    companion object {

        /**
         * How much of the second of two skies there is, [t] of the way from
         * the one to the other: none of it at first and all of it at last,
         * with no corner at either end. Half way between two pictures that
         * do not quite agree the finest of both is lost, and so there is less
         * of half way: between two hours three hours apart it is no further
         * from the truth than as much of each as there is of the way, 15.3 out
         * of 255 against 15.2, and keeps more of what is sharp.
         */
        internal fun turned(t: Double): Double = t * t * (3.0 - 2.0 * t)
    }
}

/**
 * From one picture of the sky, taken all at once, to the next: each piece of
 * the cloud on its way from where it was in the one to where it is in the
 * other, and the one turning into the other as it goes.
 *
 * And for a while before the first and after the second, which is where now
 * is: the newest hour there is is an hour old or two. Each goes on, or comes,
 * with the wind there was between them. Measured on the same hours as the
 * wind, an hour on it is 23.5 out of 255 from what the sky came to be, against
 * 27.7 left where it was; three hours on, 38.7 against 44.2; and it is still
 * worth it at [CARRY_MS], after which it stays where it has got to.
 */
class HourSky(
    val from: SatelliteClouds.Field,
    val to: SatelliteClouds.Field,
    val wind: CloudWind?,
    val fromMs: Long,
    val toMs: Long
) : Sky {

    override val moves get() = true

    override fun at(ms: Long): Sky.Reading {
        val span = (toMs - fromMs).toDouble()
        val t = ((ms - fromMs) / span).coerceIn(-CARRY_MS / span, 1.0 + CARRY_MS / span)
        return when {
            t == 0.0 || (wind == null && t < 0) -> from
            t == 1.0 || (wind == null && t > 1) -> to
            wind == null -> Sky.Reading { u, v -> (from.over(u, v) + Sky.turned(t) * (to.over(u, v) - from.over(u, v)) + 0.5).toInt() }
            t < 0 -> Sky.Reading { u, v -> wind.at(u, v) { east, south -> from.over(u - t * east, v - t * south) } }
            t > 1 -> Sky.Reading { u, v -> wind.at(u, v) { east, south -> to.over(u - (t - 1) * east, v - (t - 1) * south) } }
            else -> {
                val share = Sky.turned(t)
                Sky.Reading { u, v ->
                    wind.at(u, v) { east, south ->
                        val was = from.over(u - t * east, v - t * south)
                        val next = to.over(u + (1 - t) * east, v + (1 - t) * south)
                        (was + share * (next - was) + 0.5).toInt()
                    }
                }
            }
        }
    }

    companion object {

        /** How long before the first picture and after the last the cloud is carried by the wind there was between them. */
        const val CARRY_MS = 6L * LiveClouds.HOUR_MS
    }
}

/**
 * From one day's photograph to the next's, each of them taken not at once but
 * all round the world in a day: every place of it early in its own afternoon
 * — see [SatelliteClouds].
 *
 * So what there is over a place at an instant is between the photograph
 * taken there last and the one taken there next, which are not of the same
 * days in one half of the world as in the other. On the side the sun is on it
 * is nearly one of the two, and it is in the night that the one turns into the
 * other. There is no line where one day ends, not even the one down the
 * Pacific: a day's photograph has its first hour beside its last there, and
 * here each is beside what was taken an hour before.
 *
 * It was one day's photograph for the whole world, and of the day before the
 * one the world was wound to. Measured against the real hours of 22 December
 * and 20 June 2026, how much there was in common between that and the sky was
 * 0.18, and so it is 0.55 — 1 being the same sky and 0 any other.
 *
 * [first] is the day of the first of the [days], counted from 1970; one that
 * is null is a day nothing is known of, and is clear. The [winds] are from
 * each to the next, null where there is none to be known. Before the first
 * and after the last, it is that one.
 */
class DaySky(val first: Long, val days: List<SatelliteClouds.Field?>, val winds: List<CloudWind?>) : Sky {

    override val moves get() = days.size > 1

    override fun at(ms: Long): Sky.Reading {
        val since = ms.toDouble() / DailyImageStore.DAY_MS - first - TAKEN
        val last = days.size - 1
        return Sky.Reading { u, v ->
            val s = (since + u).coerceIn(0.0, last.toDouble())
            val day = s.toInt()
            val t = s - day
            val wind = if (t == 0.0) null else winds[day]
            when {
                t == 0.0 -> over(day, u, v)
                wind == null -> between(over(day, u, v), over(day + 1, u, v), t)
                else -> wind.at(u, v) { east, south ->
                    between(over(day, u - t * east, v - t * south), over(day + 1, u + (1 - t) * east, v + (1 - t) * south), t)
                }
            }
        }
    }

    private fun between(was: Int, next: Int, t: Double): Int = (was + Sky.turned(t) * (next - was) + 0.5).toInt()

    /**
     * What a day's photograph has over a place that the wind may have carried
     * across the line down the Pacific: to the west of it is what the
     * satellite took next, which is the day after's, and to the east of it
     * what it had taken before. And its last column is not run into its
     * first, which is a day later: that was a thread down the ocean.
     */
    private fun over(day: Int, u: Double, v: Double): Int {
        val on = when {
            u < 0 -> day + 1
            u >= 1 -> day - 1
            else -> day
        }
        val shot = days[on.coerceIn(0, days.size - 1)] ?: return 0
        val edge = 0.5 / shot.width
        return shot.over((u - Math.floor(u)).coerceIn(edge, 1.0 - edge), v)
    }

    companion object {

        /**
         * When the photograph of a day was taken at the west end of the map,
         * in days from the first instant of that day at Greenwich: half past
         * one in the afternoon, there. A place that is u of the way along the
         * map from there was taken u of a day before.
         */
        const val TAKEN = 1.0625

        /** The first day there has to be a photograph of for the sky at [ms], and it takes the two after it as well. */
        fun firstFor(ms: Long): Long = Math.floor(ms.toDouble() / DailyImageStore.DAY_MS - TAKEN).toLong()
    }
}

/**
 * The hours' sky as far as it goes and the days' beyond it, the one going as
 * the other comes.
 *
 * An hour's cloud is worth more than the days' photographs for longer than it
 * was given: measured on the same days, it is as near the truth as they are
 * eight hours off, and it was given up at three. All of it up to [ALONE_MS]
 * then, and none from [GONE_MS] on, which is as far as the hours are kept.
 */
class FarSky(val hours: Sky, val fromMs: Long, val toMs: Long, val days: Sky?) : Sky {

    override val moves get() = true

    override fun at(ms: Long): Sky.Reading {
        val share = share(maxOf(fromMs - ms, ms - toMs))
        val near = if (share > 0.0) hours.at(ms) else CLEAR
        val far = if (share < 1.0) days?.at(ms) ?: CLEAR else CLEAR
        return when {
            share >= 1.0 -> near
            share <= 0.0 -> far
            else -> Sky.Reading { u, v -> (share * near.over(u, v) + (1 - share) * far.over(u, v) + 0.5).toInt() }
        }
    }

    companion object {

        const val ALONE_MS = 4L * LiveClouds.HOUR_MS
        const val GONE_MS = 12L * LiveClouds.HOUR_MS

        private val CLEAR = Sky.Reading { _, _ -> 0 }

        /** How much of the hours' sky there is [offMs] beyond the last of them. */
        fun share(offMs: Long): Double =
            1.0 - Sky.turned(((offMs - ALONE_MS).toDouble() / (GONE_MS - ALONE_MS)).coerceIn(0.0, 1.0))
    }
}
