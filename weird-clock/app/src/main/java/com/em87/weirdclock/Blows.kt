package com.em87.weirdclock

import com.em87.weirdclock.DeepTime.over

/**
 * What has fallen on a world since there has been anybody to write down the
 * day: where on it, north and east, and how many days it went on for.
 *
 * "Hay también meteoritos famosos impactando con otros planetas del sistema
 * solar." The greatest of them are from before there were any dates, and are
 * [DeepTime]'s; these have one, on the calendar the sky is wound by, and are
 * among the days it does something on — see [SkyEvents]. And at the two that
 * everybody has heard of the arrows [stop], on their way from one century to
 * the next — see [Centuries].
 */
enum class Blow(
    year: Int, month: Int, day: Int, val days: Int, val body: Orrery.Body, val lat: Double, val lon: Double, val stop: Boolean
) {
    TUNGUSKA(1908, 6, 30, 1, Orrery.Body.EARTH, 60.9, 101.9, true),
    SHOEMAKER_LEVY(1994, 7, 16, 7, Orrery.Body.JUPITER, -44.0, 0.0, true),
    WESLEY(2009, 7, 19, 1, Orrery.Body.JUPITER, -57.0, 55.0, false),
    CHELYABINSK(2013, 2, 15, 1, Orrery.Body.EARTH, 54.8, 61.1, false),
    AMAZONIS(2021, 12, 24, 1, Orrery.Body.MARS, 35.1, -170.2, false);

    /** The first day of it, counted as days are everywhere here. */
    val from: Int = CivilDays.epochDay(year, month, day)

    /** What it is called, and what there is to tell of it. */
    val nameKey: Int
        get() = when (this) {
            TUNGUSKA -> R.string.blow_tunguska
            SHOEMAKER_LEVY -> R.string.blow_shoemaker
            WESLEY -> R.string.blow_wesley
            CHELYABINSK -> R.string.blow_chelyabinsk
            AMAZONIS -> R.string.blow_amazonis
        }
    val storyKey: Int
        get() = when (this) {
            TUNGUSKA -> R.string.blow_tunguska_words
            SHOEMAKER_LEVY -> R.string.blow_shoemaker_words
            WESLEY -> R.string.blow_wesley_words
            CHELYABINSK -> R.string.blow_chelyabinsk_words
            AMAZONIS -> R.string.blow_amazonis_words
        }

    companion object {
        /** Which of them is on [day], if any. */
        fun on(day: Int): Blow? = entries.firstOrNull { day - it.from in 0 until it.days }

        /** The instants the arrows stop at, where the clocks are [zoneOffsetMs] ahead: noon of the first day of it. */
        fun stops(zoneOffsetMs: Int): List<Long> =
            entries.filter { it.stop }.map { it.from * CivilDays.DAY_MS + CivilDays.DAY_MS / 2 - zoneOffsetMs }
    }
}

/**
 * Which of them the sky has come to rest on the day of, since when, and how
 * much of it is to be seen: it comes up as the sky stops there, and is gone
 * as soon as it goes on.
 */
internal class BlowSeen(private val clock: () -> Long) {

    var blow: Blow? = null
        private set
    private var at = 0L
    private var leftAt = NEVER
    private var showed = 0f

    /** Whether it is told of over the sky, and not under it: not for as long as the sky stands there, then. */
    var over = false

    /** The sky stands, at rest, on the day of [now], or on no such day. */
    fun stand(now: Blow?) {
        val t = clock()
        if (now != null && (now != blow || leftAt != NEVER)) {
            blow = now
            at = t
            leftAt = NEVER
        } else if (now == null && blow != null && leftAt == NEVER) {
            showed = shows()
            leftAt = t
        }
        if (leftAt != NEVER && shows() <= 0f) forget()
    }

    fun shows(): Float = when {
        blow == null -> 0f
        leftAt == NEVER -> over((clock() - at).toDouble(), 0.0, 500.0).toFloat()
        else -> showed * (1.0 - over((clock() - leftAt).toDouble(), 0.0, 300.0)).toFloat()
    }

    /** How long since it began, stopped as it is left. */
    fun ms(): Float = ((if (leftAt == NEVER) clock() else leftAt) - at).toFloat()

    /** Seen once more, from the beginning. */
    fun again() {
        if (blow != null && leftAt == NEVER) at = clock()
    }

    /** Whether there is more of it to be seen without anything being asked of it. */
    fun asksForFrames(): Boolean = blow != null && (leftAt != NEVER || ms() < if (over) Telling.OVER_MS + 1_200 else BlowDial.LASTS_MS.toDouble())

    fun forget() {
        blow = null
        leftAt = NEVER
    }

    private companion object {
        const val NEVER = Long.MIN_VALUE
    }
}
