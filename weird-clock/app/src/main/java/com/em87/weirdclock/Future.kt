package com.em87.weirdclock

/**
 * What the sky fills with past the year three thousand: the things people
 * have proposed building in the solar system, one at a time.
 *
 * Wound back, the sky empties at the pace of what was known — see
 * [SkyAge]. Wound forward past [STARS_FROM], where the planets' tables
 * end and the date is written in glyphs nobody reads — see
 * [OrreryYear.scriptFor] — it fills with what has been imagined: a ring
 * round the Earth, cylinders at the Moon's Lagrange points, cities in
 * Venus's clouds, a warmer Mars, mines round the ice giants, a belt of
 * habitats, a sunshade for Venus, Mercury taken apart into a swarm round
 * the Sun, the Earth moved out, the Sun lightened, a mirror that pushes
 * it, an engine that pulls it, and the swarm become shells.
 *
 * "Sigue al dial": it is reached by winding, not by a mode, and it goes
 * by nothing but the winding — "esto debería funcionar avanzando miles o
 * cientos de años". A work a century, in order, each built across its own
 * [STRETCH_YEARS] of the dial: wound forward it is seen being built, wound
 * back it comes apart again. The first one of these was built and the
 * next kept back for a day by the clock on the wall, which made of a
 * future a fortnight's waiting. The centuries are gone about by the
 * arrows at either end of the sky's date — see [Centuries] — and the
 * reward is knowing what each work is and who imagined it. "Se acredita
 * sin fechas de futuro": nothing here says when anything will happen.
 *
 * Pure, like [SkyAge]: what is drawn and what can be touched are worked
 * out from the same one number, the instant.
 */
object Future {

    /** The year the future begins: the end of the planets' tables, and of a date anybody can read. */
    const val STARS_FROM = 3000

    /** How many years of the dial one stage is built across. */
    const val STRETCH_YEARS = 100

    /** The first instant of the year three thousand, by the Gregorian calendar, in UTC. */
    const val STARTS_MS = 32_503_680_000_000L

    /** A stretch, in milliseconds: a hundred Gregorian years of 365.2425 days. */
    const val STRETCH_MS = 3_155_695_200_000L

    /**
     * The stages, in the order they are built, each depending on the ones
     * before it, and who imagined each — see [FutureDial.creditOf].
     */
    enum class Stage {
        ORBITAL_RING,
        LAGRANGE_HABITATS,
        VENUS_CLOUDS,
        MARS_WARMING,
        OUTER_MINING,
        BELT_HABITATS,
        VENUS_SUNSHADE,
        MERCURY_TO_SWARM,
        EARTH_MOVED,
        STAR_LIFTING,
        SHKADOV_MIRROR,
        CAPLAN_ENGINE,
        MATRIOSHKA
    }

    /** How many there are to build. */
    val COUNT = Stage.entries.size

    /** How far past the year three thousand [atMs] is, in stretches: nought or less before it. */
    fun stretchesAt(atMs: Long): Double = (atMs - STARTS_MS).toDouble() / STRETCH_MS

    /** How far [stage] is built at [atMs]: nought to one across its own stretch. */
    fun progress(stage: Stage, atMs: Long): Float =
        (stretchesAt(atMs) - stage.ordinal).coerceIn(0.0, 1.0).toFloat()

    /** The first instant at which [stretch] stages are all built: the end of that many stretches. */
    fun endOfStretchMs(stretch: Int): Long = STARTS_MS + stretch * STRETCH_MS

    /**
     * The work the sky has got to at [atMs]: the last with enough of it
     * built to be seen — [ENOUGH] — or null before there is one.
     */
    fun latestAt(atMs: Long): Stage? = Stage.entries.lastOrNull { progress(it, atMs) >= ENOUGH }

    /** How much of a work has to be built for it to be the one spoken of: a quarter. */
    const val ENOUGH = 0.25f

    /**
     * The bodies no longer there at [atMs]: Mercury, once it is all swarm.
     * Not drawn, not to be taken hold of, not in line with anything, not
     * to be knocked off its ring — asked by each of those for itself, as
     * [SkyAge.unknownAt] is.
     */
    fun goneAt(atMs: Long): Set<Orrery.Body> =
        if (progress(Stage.MERCURY_TO_SWARM, atMs) >= 1f) setOf(Orrery.Body.MERCURY) else emptySet()

    /** How much of Mercury is left at [atMs], as a share of its size: it shrinks as a volume does. */
    fun mercuryLeft(atMs: Long): Float =
        Math.cbrt(1.0 - progress(Stage.MERCURY_TO_SWARM, atMs)).toFloat()

    /**
     * How far the Earth's ring has moved out at [atMs], as a share of the
     * dial: from where it is to where 1.05 au would be, read between the
     * Earth's ring and Mars's on the logarithm of the distance, since the
     * rings are evenly spaced and the orbits are not — 0.4054 of the dial
     * against 0.3943.
     */
    fun earthOut(atMs: Long): Float = progress(Stage.EARTH_MOVED, atMs) * EARTH_STEP

    /** All of that: the ring 1.05 au moves to, less the Earth's own. */
    val EARTH_STEP: Float =
        (Math.log(1.05) / Math.log(1.524)).toFloat() *
            (Orrery.ringFraction(Orrery.Body.MARS) - Orrery.ringFraction(Orrery.Body.EARTH))

    /** Where the mirror and the engine stand: towards the solar apex, at an ecliptic longitude of 280°. */
    const val APEX_LONGITUDE = 280.0
}
