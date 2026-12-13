package com.em87.weirdclock

/**
 * Luminous paint, as on a diver's watch, for the dial at night.
 *
 * "Luminiscencia de noche: que brille y se vaya apagando poco a poco, como
 * la pintura de verdad." The paint is strontium aluminate (Super-LumiNova
 * and its kind): charged by the light of the day, it gives the light back
 * in the dark, bright at first and then less and less all night — not
 * exponentially, as a single excited state would, but nearly as a power of
 * the time, because the charge is held in traps of every depth and the
 * shallow ones empty first: L(t) = L₀·(1 + t/[TAU_MS])^(−[POWER]), with τ
 * a minute and a half and the power 1.1 — the shape such afterglows are
 * found to have, a power a little over one. By it the paint gives at ten
 * minutes a fifth of what it gave at the first, and at the hour a
 * thirtieth.
 *
 * The eye does not see luminance; it sees brightness, which in the dark
 * goes roughly as its cube root (Stevens' law for a patch seen dark
 * adapted, exponent a third). So what is drawn is that: a glow that has
 * lost half of itself to the eye in the first ten minutes, a quarter is
 * left after an hour, and still a faint tenth at dawn — as the paint is
 * still just visible to an eye that has been in the dark all night.
 */
object Lume {

    /** The colour the paint glows: the green of its emission near 520 nm. */
    const val COLOUR = 0xFF8CFF7A.toInt()

    /** The afterglow's time constant, and the power it falls by. */
    const val TAU_MS = 90_000.0
    const val POWER = 1.1

    /** Stevens' exponent for brightness, seen dark adapted. */
    const val SEEN = 1.0 / 3.0

    /** The luminance [ms] after the light went, as a share of what it was. */
    fun luminance(ms: Long): Double = Math.pow(1.0 + maxOf(0L, ms) / TAU_MS, -POWER)

    /** And how bright that looks, from one at the start towards nought. */
    fun glow(ms: Long): Float = Math.pow(luminance(ms), SEEN).toFloat()
}
