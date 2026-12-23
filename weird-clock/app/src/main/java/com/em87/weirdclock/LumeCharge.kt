package com.em87.weirdclock

/**
 * What light has put into the dial's paint and has not come out of it yet:
 * how full its traps are, the shallow and the deep — see [Lume].
 *
 * It goes into the night charged as the makers charge the paint to measure
 * it, and in the dark. From there on whatever light the phone's sensor says
 * there is fills it again, for as long as the dial is on the screen and the
 * sensor is listened to: a lamp left on brings it slowly back, and a torch
 * held to it for a few seconds makes it blaze for a few more.
 *
 * There is one of these, for there is one dial however many times the
 * screen it is on is built again in a night — see [tonight].
 */
class LumeCharge {

    private val full = DoubleArray(Lume.TRAPS)

    /** When [full] was reckoned, by the dial's clock; and the light on the paint since, in lux. */
    private var atMs = 0L
    private var lux = 0.0

    /** When the night it is in began. */
    private var nightMs = Long.MIN_VALUE

    /** The night began at [ms], and it was left in the dark then, charged. Nothing if that is the night it is in: what light has given it since is its own. */
    fun nightFrom(ms: Long) {
        if (ms == nightMs) return
        nightMs = ms
        atMs = ms
        lux = 0.0
        for (i in full.indices) full[i] = Lume.after(i, 0.0, Lume.TEST_LUX, Lume.TEST_S)
    }

    /** From [ms] on there are [reading] lux on it. */
    fun lit(reading: Double, ms: Long) {
        at(ms).copyInto(full)
        atMs = ms
        lux = reading
    }

    /** What the green gives at [ms], in candelas a square metre. */
    fun candelas(ms: Long): Double = Lume.candelas(at(ms))

    /** How full the traps are at [ms]; at a time before the last reckoning, as they were then. */
    private fun at(ms: Long): DoubleArray {
        val seconds = maxOf(0L, ms - atMs) / 1000.0
        return DoubleArray(full.size) { Lume.after(it, full[it], lux, seconds) }
    }

    companion object {
        /** The dial's. */
        val tonight = LumeCharge()
    }
}
