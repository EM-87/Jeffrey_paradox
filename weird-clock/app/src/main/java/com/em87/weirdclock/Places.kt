package com.em87.weirdclock

/**
 * What is remembered of where the phone has slept, and nothing else.
 *
 * A fix is looked at, the place it falls in is told of it, and it is
 * dropped: none is ever written down. Nor is anywhere the phone was
 * only by day — where its owner works, whom they see, which doctor they
 * go to. A place begins with a night slept there, because that is all
 * that makes a home, and a place that cannot be home is nothing this
 * clock has any use for. And a night is slept at one place: a bar at
 * eleven is a place until the phone is on its charger at home at three,
 * and then it is not.
 *
 * Of each place this keeps its middle, to a thousandth of a degree —
 * which block, not which door — as the best fix of each night has it, and
 * how sure of it; how many nights, what they are worth together, halved
 * for every [Residence.HALF_LIFE_DAYS] gone by, and which was the last;
 * the last day it was visited; and its networks, as salted hashes, each
 * with a few counts of its own. There is no list of when.
 *
 * And a place nobody has gone back to in [KEEP_DAYS] days is struck out by
 * [expire], which is asked before anything here is read or added to, so
 * that nothing older than that is ever acted on, whatever the phone was
 * doing on the day; and [due] is that day, for a look to be booked that
 * takes it off a phone nobody opens the clock on.
 *
 * Pure: the phone, its clock and its files are [Residence]'s and
 * [Castle]'s.
 */
internal class Places(val spots: MutableList<Spot> = mutableListOf()) {

    /**
     * A network seen at a place, by its [hash]: on how many days it was
     * seen there and on how many nights slept there, on how many days
     * anywhere else, and which was the last of each; and what it has said
     * of itself — see [Residence.linkNow] — the newest [MOST_LINKS].
     */
    class Net(
        val hash: Long,
        var days: Int = 0,
        var lastDay: Long = NEVER,
        var nights: Int = 0,
        var lastNight: Long = NEVER,
        var elsewhere: Int = 0,
        var lastElsewhere: Long = NEVER,
        val links: MutableList<Long> = mutableListOf()
    )

    /** A place it has slept at — see the top of this file for what is kept of one. */
    class Spot(
        var latitude: Double,
        var longitude: Double,
        var weight: Double = 0.0,
        var spread: Double = 0.0,
        var sharpest: Double = Double.MAX_VALUE,
        var nights: Int = 0,
        var score: Double = 0.0,
        var lastNight: Long = NEVER,
        var lastOdds: Double = 0.0,
        var lastDay: Long = NEVER,
        val nets: MutableList<Net> = mutableListOf()
    ) {
        /** How sure its middle is, in metres: as its fixes lay about it, never surer than the sharpest of them, nor than it is written down. */
        val accuracyM: Double
            get() = Math.hypot(maxOf(Math.sqrt(spread / weight), sharpest), ROUNDED_M)

        /** What its nights are worth on [day]. */
        fun scoreOn(day: Long): Double = score * faded(day - lastNight)

        /**
         * A night slept there, on the word of [s], as likely as [odds]: one
         * a day, by its best guess, and its middle moved by what that is
         * worth. The same fix a second time says nothing new, and so
         * nothing has to remember which were looked at; and one of a night
         * before the last is one already counted, for all anybody can tell.
         * Whether it said anything.
         */
        fun night(s: Residence.Sighting, odds: Double): Boolean {
            if (s.day < lastNight || s.day == lastNight && odds <= lastOdds) return false
            // What the middle stands on fades as the nights do, so that one
            // put down wrong is not held to for good by the years after it.
            weight *= faded(s.day - lastNight)
            spread *= faded(s.day - lastNight)
            val w = odds / (s.accuracyM * s.accuracyM)
            val before = Residence.distanceM(latitude, longitude, s.latitude, s.longitude)
            val middle = Residence.Sighting(0L, latitude, longitude, 0.0, 0, null, null, 0L)
            val c = Residence.centre(listOf(middle, s), doubleArrayOf(weight, w))
            latitude = block(c[0])
            longitude = block(c[1])
            spread += w * before * Residence.distanceM(latitude, longitude, s.latitude, s.longitude)
            weight += w
            sharpest = minOf(sharpest, s.accuracyM)
            // And the night, or a better guess at the one there was.
            val again = s.day == lastNight
            if (!again || lastOdds == 0.0) nights++
            score = if (again) score + odds - lastOdds else scoreOn(s.day) + odds
            lastNight = s.day
            lastOdds = odds
            return true
        }

        /** The last night was not slept there after all. */
        fun notThatNight() {
            if (lastOdds == 0.0) return
            score -= lastOdds
            nights--
            lastOdds = 0.0
        }

        /** The network [hash], seen there on [day]: a day it had not been, or a night. Whether it was either. */
        fun saw(hash: Long, day: Long, slept: Boolean): Boolean {
            val net = nets.firstOrNull { it.hash == hash } ?: Net(hash).also {
                nets.add(it)
                // The newest few: the one longest unseen makes room.
                if (nets.size > MOST_NETWORKS) nets.remove(nets.minByOrNull { n -> if (n === it) Long.MAX_VALUE else n.lastDay })
            }
            var new = false
            if (day > net.lastDay) {
                net.days++
                net.lastDay = day
                new = true
            }
            if (slept && day > net.lastNight) {
                net.nights++
                net.lastNight = day
                new = true
            }
            return new
        }
    }

    /**
     * [s] looked at and dropped: what it says goes into the place it falls
     * in, the nearest it is within reach of; into a new one, if that was a
     * night and there is none; and otherwise nowhere, except that a
     * network known from a place it slept at has now been seen away from
     * it. Whether anything was changed by it.
     */
    fun add(s: Residence.Sighting): Boolean {
        val odds = Residence.atHome(s)
        val known = spots
            .map { it to Residence.distanceM(it.latitude, it.longitude, s.latitude, s.longitude) }
            .filter { (spot, d) -> d <= Residence.reach(spot.accuracyM, s) }
            .minByOrNull { it.second }?.first
        // One night, one bed: the likelier of the two.
        val other = spots.firstOrNull { it !== known && it.lastNight == s.day && it.lastOdds > 0.0 }
        val slept = odds >= Residence.NIGHT_P && (other == null || odds > other.lastOdds)
        if (slept && other != null) {
            other.notThatNight()
            if (other.nights == 0) spots.remove(other)
        }
        val at = known ?: if (slept) Spot(block(s.latitude), block(s.longitude)).also { spots.add(it) } else null
        var changed = false
        if (s.network != 0L) {
            for (spot in spots) if (spot !== at) {
                val net = spot.nets.firstOrNull { it.hash == s.network } ?: continue
                if (s.day <= net.lastElsewhere) continue
                net.elsewhere++
                net.lastElsewhere = s.day
                changed = true
            }
        }
        if (at == null) return changed
        if (slept && at.night(s, odds)) changed = true
        if (s.day > at.lastDay) {
            at.lastDay = s.day
            changed = true
        }
        return s.network != 0L && at.saw(s.network, s.day, slept) || changed
    }

    /** Every place and every network nobody has gone back to by [today] in [KEEP_DAYS] days, struck out. Whether there was any. */
    fun expire(today: Long): Boolean {
        var any = spots.removeAll { today - it.lastDay > KEEP_DAYS }
        for (spot in spots) if (spot.nets.removeAll { today - it.lastDay > KEEP_DAYS }) any = true
        return any
    }

    /** The first day on which something here is to be struck out, or null for nothing here. */
    fun due(): Long? = spots.flatMap { spot -> spot.nets.map { it.lastDay } + spot.lastDay }.minOrNull()?.let { it + KEEP_DAYS + 1 }

    /** The whole of it as it is written down: a line for what shape it is in, one for each place and one for each of its networks, and one for the end. */
    fun written(): String = buildString {
        append(SHAPE).append('\n')
        for (s in spots) {
            append(
                String.format(
                    java.util.Locale.ROOT, "spot %.3f %.3f %.6e %.6e %.1f %d %.4f %d %.4f %d\n",
                    s.latitude, s.longitude, s.weight, s.spread, s.sharpest, s.nights, s.score, s.lastNight, s.lastOdds, s.lastDay
                )
            )
            for (n in s.nets) {
                append("net ${n.hash} ${n.days} ${n.lastDay} ${n.nights} ${n.lastNight} ${n.elsewhere} ${n.lastElsewhere}")
                for (link in n.links) append(' ').append(link)
                append('\n')
            }
        }
        append(END).append('\n')
    }

    companion object {
        /** How long a place is remembered after the last visit to it, in days. */
        const val KEEP_DAYS = ThirtyDays.DAYS

        /** How finely a middle is kept, in degrees to the one: a hundred metres or so. */
        private const val PER_DEGREE = 1000.0

        /** And how far from the truth that can leave it, in metres: half a thousandth of a degree both ways, on the equator. */
        const val ROUNDED_M = 79.0

        /** How many networks of a place are remembered, and what each has said of itself: the newest. */
        const val MOST_NETWORKS = 8
        const val MOST_LINKS = 16

        /** No day at all. */
        const val NEVER = Long.MIN_VALUE / 4

        /** The first line, what this is and the shape it is in, and the last. */
        private const val SHAPE = "places 1"
        private const val END = "end"

        /** [degrees], to the block. */
        fun block(degrees: Double): Double = Math.round(degrees * PER_DEGREE) / PER_DEGREE

        /** How much of what something was worth is left after [days]. */
        fun faded(days: Long): Double = Math.pow(0.5, days.coerceAtLeast(0L) / Residence.HALF_LIFE_DAYS)

        /** What a list of fixes leaves behind, in the order they were taken: for one that was kept before there was this — see [Residence]. */
        fun of(sightings: List<Residence.Sighting>): Places = Places().also { all ->
            for (s in sightings.sortedBy { it.atMs }) {
                all.expire(s.day)
                all.add(s)
            }
        }

        /** What [written] wrote, or null for anything else: half a memory is none. */
        fun read(text: String): Places? {
            val lines = text.split('\n')
            if (lines.first() != SHAPE || lines.takeLast(2) != listOf(END, "")) return null
            val all = Places()
            return try {
                for (line in lines.drop(1).dropLast(2)) {
                    val f = line.split(' ')
                    when (f[0]) {
                        "spot" -> all.spots.add(
                            Spot(
                                f[1].toDouble(), f[2].toDouble(), f[3].toDouble(), f[4].toDouble(), f[5].toDouble(),
                                f[6].toInt(), f[7].toDouble(), f[8].toLong(), f[9].toDouble(), f[10].toLong()
                            ).also {
                                require(it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0)
                                require(it.weight > 0.0 && it.accuracyM < Double.MAX_VALUE && it.score < Double.MAX_VALUE)
                            }
                        )
                        "net" -> all.spots.last().nets.add(
                            Net(
                                f[1].toLong(), f[2].toInt(), f[3].toLong(), f[4].toInt(), f[5].toLong(), f[6].toInt(), f[7].toLong(),
                                f.drop(8).map { it.toLong() }.toMutableList()
                            )
                        )
                        else -> return null
                    }
                }
                all
            } catch (e: RuntimeException) {
                null
            }
        }
    }
}
