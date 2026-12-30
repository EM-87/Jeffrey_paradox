package com.em87.weirdclock

/**
 * Going about the sky by centuries: the arrows at either end of its date.
 *
 * A planet carried round is a year at a time, or Neptune's hundred and
 * sixty-five, and the sky on the turning world's own card comes in to the
 * year's calendar with Neptune off the edge of it: from there the year
 * three thousand was a thousand turns of the Earth away, and nobody ever
 * saw it — "esto debería funcionar avanzando miles o cientos de años". So
 * the date has an arrow at each end: touched, the sky goes to the turn of
 * the next century that way, or to the day something fell on the way there
 * that everybody has heard of — see [Blow]; held, it runs that way through
 * the centuries, faster and faster, for as long as it is held.
 *
 * Pure: where a touch goes to, and how fast a hold runs.
 */
object Centuries {

    /** The first and the last turn of a century the arrows go to, by the astronomers' count of years. */
    const val FIRST_YEAR = -4000
    const val LAST_YEAR = 9900

    private const val DAY_MS = CivilDays.DAY_MS

    /**
     * The instant the century of [year] turns at, where the clocks are
     * [zoneOffsetMs] ahead of Greenwich: noon on its first of January, so
     * that the day is that day whatever the zone does to it — or, past the
     * year three thousand, when the work of the century before is all
     * built, if that is later the same day: a work is a century of 365.2425
     * days a year and the calendar's centuries are a day longer or shorter
     * than that.
     */
    fun turnMs(year: Int, zoneOffsetMs: Int): Long {
        val noon = AstroCalendar.msOf(year, 1, 1) + DAY_MS / 2 - zoneOffsetMs
        val works = (year - Future.STARS_FROM) / Future.STRETCH_YEARS
        return if (works in 1..Future.COUNT) maxOf(noon, Future.endOfStretchMs(works)) else noon
    }

    /**
     * The turn of the century next after [atMs], or going [back] the one
     * before it, where the clocks are [zoneOffsetMs] ahead: of the ones
     * from [FIRST_YEAR] to [LAST_YEAR], and null past the last that way. Or
     * one of the [Blow]s it stops at, if that is nearer. A turn within a
     * day of [atMs] is the one it is at.
     */
    fun from(atMs: Long, back: Boolean, zoneOffsetMs: Int): Long? {
        val year = AstroCalendar.dateAt(atMs, zoneOffsetMs).year.coerceIn(FIRST_YEAR, LAST_YEAR)
        val century = Math.floorDiv(year, 100) * 100
        val turns = (-1..1).map { century + it * 100 }.filter { it in FIRST_YEAR..LAST_YEAR }.map { turnMs(it, zoneOffsetMs) }
        val stands = (turns + Blow.stops(zoneOffsetMs)).sorted()
        return if (back) stands.lastOrNull { it < atMs - DAY_MS } else stands.firstOrNull { it > atMs + DAY_MS }
    }

    /**
     * How fast the sky runs, in years a second, [heldMs] into being held,
     * at [atMs]: away slowly and growing by the same share in every like
     * stretch of time, so that a short hold is a few years and a long one
     * a millennium, up to [BRISK], and for whoever goes on holding up to
     * [MOST], since past the last of the centuries there is all of time to
     * be got to — see [DeepTime]. And no more than [BUILDING] where the
     * [future] is being built, so that each work is seen going up.
     */
    fun pace(heldMs: Long, atMs: Long, future: Boolean): Double {
        val grown = AWAY * Math.exp(heldMs / GROWS_MS)
        val top = BRISK + (MOST - BRISK) * DeepTime.over(heldMs.toDouble(), LONG_HELD_MS, LONG_HELD_MS + 3_000.0)
        return minOf(grown, if (future) most(atMs, top) else top)
    }

    /**
     * The most it goes at [atMs], with the future shown, of a [top] it
     * goes at anywhere else: slowing to [BUILDING] over the [APPROACH]
     * years before three thousand, and over as many more as it is faster
     * than [BRISK]; the same way out past the last work, and in between at
     * that.
     */
    private fun most(atMs: Long, top: Double): Double {
        val stretches = Future.stretchesAt(atMs)
        val outside = maxOf(-stretches, stretches - Future.COUNT, 0.0) * Future.STRETCH_YEARS / (APPROACH * top / BRISK)
        val x = outside.coerceAtMost(1.0)
        return BUILDING + (top - BUILDING) * x * x * (3.0 - 2.0 * x)
    }

    /** How fast it sets off, and in how long that is e times as fast. */
    const val AWAY = 5.0
    const val GROWS_MS = 650.0

    /** As fast as it goes for whoever is after a year: from today to the year three thousand in some five seconds. */
    const val BRISK = 300.0

    /** And for whoever is after the end of them, held this long: from there to the last in some ten. */
    const val MOST = 900.0
    private const val LONG_HELD_MS = 6_000.0

    /** And while the future is being built: a work in two seconds and a half. */
    const val BUILDING = 40.0

    /** Over how many years it slows to that. */
    const val APPROACH = 80.0

    /** A year of the running sky, in milliseconds. */
    const val YEAR_MS = Future.STRETCH_MS / Future.STRETCH_YEARS

    /** How long a finger rests on an arrow before the sky runs. */
    const val HOLD_MS = 350L
}
