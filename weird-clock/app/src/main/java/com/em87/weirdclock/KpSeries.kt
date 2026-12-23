package com.em87.weirdclock

/**
 * How active the earth's magnetic field has been, and is expected to be:
 * the planetary index Kp, one number for every three hours of the day by
 * Greenwich, from nought to nine and in thirds.
 *
 * It is what the aurora goes by — see [AuroraOval], which says where it is
 * for a given index, and [Aurora], which says which one the globe wears.
 * Where the numbers come from is [KpStore]'s.
 *
 * The thirds are kept as they are, a byte for each three hours from the
 * [first] on, with less than nought for one nobody has given; and with
 * them which three hours were going on when they were last [added] to: from
 * those on they are a forecast.
 */
class KpSeries internal constructor(private val first: Int, private val added: Int, private val thirds: ByteArray) {

    private fun known(block: Int): Double? =
        thirds.getOrNull(block - first)?.takeIf { it >= 0 }?.let { it / 3.0 }

    /** When the last three hours there is a number for are over. */
    val untilMs: Long = (first.toLong() + thirds.indexOfLast { it >= 0 } + 1) * STEP_MS

    /**
     * The index at an instant, or null for one nobody has given: the
     * number of its three hours at the middle of them, and between two
     * middles what is between the two numbers, so that a world turned
     * through the hours has an aurora that grows and does not jump.
     */
    fun at(atMs: Long): Double? {
        val block = blockOf(atMs)
        val here = known(block) ?: return null
        val pastMiddle = (atMs - block * STEP_MS).toDouble() / STEP_MS - 0.5
        val next = known(if (pastMiddle < 0) block - 1 else block + 1) ?: return here
        return here + (next - here) * Math.abs(pastMiddle)
    }

    private fun between(fromMs: Long, untilMs: Long): List<Double> =
        (blockOf(fromMs)..blockOf(untilMs - 1)).mapNotNull { known(it) }

    /** What it has been on the whole between two instants, or null if nobody has said for any of it. */
    fun mean(fromMs: Long, untilMs: Long): Double? = between(fromMs, untilMs).takeIf { it.isNotEmpty() }?.average()

    /** And the most it has been. */
    fun most(fromMs: Long, untilMs: Long): Double? = between(fromMs, untilMs).maxOrNull()

    /** The start of the first three hours between two instants there is no number for, or null if there is one for all of them. */
    fun missing(fromMs: Long, untilMs: Long): Long? =
        (blockOf(fromMs)..blockOf(untilMs - 1)).firstOrNull { known(it) == null }?.let { it * STEP_MS }

    /**
     * This with [said] over it, thirds by the three hours they are of,
     * from a year before [nowMs] on. What is said now goes over what was
     * said before, and what was a forecast goes whether or not anybody has
     * said better: a phone put away for a week would have kept it for what
     * had happened. Nothing further ahead than [AHEAD_MS] is anybody's to
     * say.
     */
    fun with(said: Map<Int, Int>, nowMs: Long): KpSeries {
        val oldest = blockOf(nowMs - KEEP_MS)
        val newest = blockOf(nowMs + AHEAD_MS)
        val all = java.util.TreeMap<Int, Int>()
        for (i in thirds.indices) if (thirds[i] >= 0 && first + i < added) all[first + i] = thirds[i].toInt()
        all.putAll(said)
        val kept = all.filter { (block, third) -> block in oldest..newest && third in 0..MOST_THIRDS }
        if (kept.isEmpty()) return EMPTY
        val from = kept.keys.first()
        return KpSeries(from, blockOf(nowMs), ByteArray(kept.keys.last() - from + 1) { (kept[from + it] ?: -1).toByte() })
    }

    /** As it is written down: which three hours it begins at and which it was added to in, and a character for each. */
    fun text(): String = "$first:$added:" + String(CharArray(thirds.size) { if (thirds[it] < 0) NONE else NOUGHT + thirds[it].toInt() })

    companion object {
        const val STEP_MS = 3L * 60L * 60L * 1000L

        /** How long a number is kept: a year and a day, as the globe's pictures are — see [DailyImageStore.YEAR_DAYS]. */
        const val KEEP_MS = DailyImageStore.YEAR_DAYS * DailyImageStore.DAY_MS

        /** And how far ahead of now one is believed. The forecast is of three days. */
        const val AHEAD_MS = 5L * DailyImageStore.DAY_MS

        /** Nine, in thirds. */
        private const val MOST_THIRDS = 27
        private const val NOUGHT = '0'
        private const val NONE = '.'

        val EMPTY = KpSeries(0, 0, ByteArray(0))

        /** Which three hours an instant is in, counted from the first of 1970. */
        fun blockOf(atMs: Long): Int = Math.floorDiv(atMs, STEP_MS).toInt()

        /** What [text] wrote, or null for something else. */
        fun of(text: String): KpSeries? {
            val parts = text.split(':', limit = 3)
            val first = parts[0].toIntOrNull() ?: return null
            val added = parts.getOrNull(1)?.toIntOrNull() ?: return null
            val said = parts.getOrNull(2).orEmpty()
            if (said.isEmpty() || said.any { it != NONE && it - NOUGHT !in 0..MOST_THIRDS }) return null
            return KpSeries(first, added, ByteArray(said.length) { if (said[it] == NONE) -1 else (said[it] - NOUGHT).toByte() })
        }
    }
}
