package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sign

/**
 * What a planet keeps of the hand that let go of it: "intenta darle algo de
 * inercia a los planetas si el desplazamiento le da momento al planeta, es
 * decir, si el movimiento es rapido y suelta el planeta, si es lento y
 * preciso dejando el planeta en algun punto en concreto no gana momento y se
 * ancla apropiadamente".
 *
 * So it is how fast the finger was going over the glass as it was lifted
 * that says whether there is any. Under [PLACED] it was putting the planet
 * somewhere, and there it stays, to the day. Over [THROWN] it was throwing
 * it. And in between it is let go of a little, and goes a little: there is
 * no speed at which a hair more sends it round.
 *
 * It leaves at the pace the finger had it going, no faster and no slower,
 * and from there [Coast] slows the whole mechanism down.
 */
class Momentum(private val density: Float) {

    private val at = LongArray(KEPT)
    private val arcs = FloatArray(KEPT)
    private val skies = DoubleArray(KEPT)
    private var kept = 0

    /** Taken hold of, at [ms]: it is not going anywhere. */
    fun taken(ms: Long) {
        kept = 0
        keep(ms, 0f, 0.0)
    }

    /** Carried on, by [ms]: the finger [arcPx] round whatever the planet goes round, and the sky [skyMs] with it. */
    fun carried(ms: Long, arcPx: Float, skyMs: Long) {
        if (kept == 0) return
        keep(ms, arcs[kept - 1] + arcPx, skies[kept - 1] + skyMs)
    }

    /** Whatever becomes of this touch, it is not a throw: another finger has come down, or the page has taken it. */
    fun forget() {
        kept = 0
    }

    private fun keep(ms: Long, arc: Float, sky: Double) {
        if (kept == KEPT) {
            at.copyInto(at, 0, 1)
            arcs.copyInto(arcs, 0, 1)
            skies.copyInto(skies, 0, 1)
            kept--
        }
        at[kept] = ms
        arcs[kept] = arc
        skies[kept] = sky
        kept++
    }

    /**
     * Let go of at [ms], of something that goes round once in [turnMs] of
     * the sky: how it goes on, or null for not at all.
     */
    fun letGo(ms: Long, turnMs: Double): Coast? {
        val last = kept - 1
        if (last < 1) return null
        // A finger is lifted a few milliseconds after the last of its moves,
        // which it was not standing still for; and longer than that, it was.
        val end = if (ms - at[last] <= LIFTS_MS) at[last] else ms
        val sky = pace(end) { gone(skies, it) } ?: return null
        val arc = pace(end) { gone(arcs, it) } ?: return null
        val much = eased((abs(arc.least) * 1000 / density - PLACED) / (THROWN - PLACED))
        if (much <= 0.0) return null
        val most = MOST_TURNS_S * turnMs / 1000
        return Coast(sky.last.coerceIn(-most, most), much).takeIf { it.lastsMs > 0 }
    }

    /** How fast something was going when it was let go of, and the least it can be said to have been going at. */
    private class Pace(val last: Double, val least: Double)

    /**
     * How fast a track was going at [end]: null if that was no way at all,
     * or first one and then the other.
     *
     * Of how it went at the very last and how it had been going. One that
     * was slowing down is taken to have gone on doing so to the end, which
     * is how a finger puts something somewhere. One that was quickening is
     * a flick, and leaves as fast as it had got to be; but it is as much of
     * a throw as it had been going for, because a finger that is lifted
     * rolls, and for a frame that is going fast as well.
     */
    private fun pace(end: Long, gone: (Long) -> Double): Pace? {
        val whole = end - at[0]
        if (whole <= 0) return null
        val short = minOf(LAST_MS, whole)
        val long = minOf(LATELY_MS, whole)
        val last = (gone(end) - gone(end - short)) / short
        val lately = (gone(end) - gone(end - long)) / long
        if (last == 0.0 || sign(last) != sign(lately)) return null
        if (abs(last) >= abs(lately)) return Pace(last, lately)
        // Each is what it was going at half way through its own while.
        val at = if (long - short < LAST_MS / 2) last else last + (last - lately) * short / (long - short)
        return if (sign(at) == sign(last)) Pace(at, at) else null
    }

    /** How far [track] had gone by [ms], between one move and the next. */
    private fun gone(track: DoubleArray, ms: Long): Double {
        var i = kept - 1
        while (i > 0 && at[i - 1] >= ms) i--
        if (i == 0 || at[i] <= ms || at[i] == at[i - 1]) return track[i]
        return track[i - 1] + (track[i] - track[i - 1]) * (ms - at[i - 1]) / (at[i] - at[i - 1])
    }

    private fun gone(track: FloatArray, ms: Long): Double {
        var i = kept - 1
        while (i > 0 && at[i - 1] >= ms) i--
        if (i == 0 || at[i] <= ms || at[i] == at[i - 1]) return track[i].toDouble()
        return track[i - 1] + (track[i] - track[i - 1]).toDouble() * (ms - at[i - 1]) / (at[i] - at[i - 1])
    }

    private fun eased(x: Double): Double = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    companion object {

        /** How fast a finger goes over the glass, in dp a second, that is putting a planet somewhere; and one that throws it. */
        const val PLACED = 120.0
        const val THROWN = 600.0

        /** The fastest anything leaves the hand, in turns of its own a second: a finger across the Sun is half a turn in a frame. */
        const val MOST_TURNS_S = 4.0

        /** What is looked at of how it was going, in milliseconds: the very last, and lately. */
        private const val LAST_MS = 35L
        private const val LATELY_MS = 90L

        /** The most there is between the last move of a finger that did not stop and its being lifted: a frame and a half. */
        private const val LIFTS_MS = 25L

        /** How many moves are kept: over a tenth of a second of the quickest glass there is. */
        private const val KEPT = 32
    }
}

/**
 * A sky going on by itself from [pace], in milliseconds of its own to one of
 * the wall's, less and less until it stands.
 *
 * It loses the same share of its speed in every moment, as whatever turns in
 * oil does, so that it goes down through the centuries a second, the years,
 * the months, at an even step — and it is what each of the planets can be
 * heard at that it goes through: see [SkySong]. The slow ones come out of the
 * hum first and Mercury last, singing, as the whole of it comes to rest. And
 * a drag that does not lessen brings it to a stop, instead of nearly to one.
 *
 * [much] is how much of a throw it was, from none to all: a little one stops
 * sooner, and none lasts longer than [MOST_MS].
 */
class Coast(private val pace: Double, much: Double) {

    private val left = ln(1 + abs(pace) / DRAG)
    private val slowsMs = minOf(SLOWS_MS * much, MOST_MS / left)

    /** How long it goes on for. */
    val lastsMs: Long = (slowsMs * left).toLong()

    /** How far it has gone in [ranMs], in the sky's milliseconds. */
    fun at(ranMs: Long): Double {
        val ran = ranMs.coerceIn(0L, lastsMs).toDouble()
        return sign(pace) * ((abs(pace) + DRAG) * slowsMs * (1 - exp(-ran / slowsMs)) - DRAG * ran)
    }

    companion object {

        /** How long the speed of a real throw takes to be a third of what it was; and how long the longest goes on for. */
        const val SLOWS_MS = 900.0
        const val MOST_MS = 4_500.0

        /** What it stops at: ten days a second, a ninth of a turn of Mercury's. */
        const val DRAG = 10 * 86_400.0
    }
}
