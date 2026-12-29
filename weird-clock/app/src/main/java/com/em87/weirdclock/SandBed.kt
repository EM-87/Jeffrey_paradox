package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Sand in a turned glass, as it is seen from the front.
 *
 * It is still a grid, and a grain still looks at the places below it and
 * takes the first with room; nobody works out a force. Three things are not
 * as they were.
 *
 * How much a cell holds. A glass is round, and what is seen at some distance
 * from its middle is a ring that far out, so a cell by the glass has fifty
 * times the sand of one on the axis. As a flat sheet it emptied evenly; round,
 * it looks full for half of its time and is gone in the last tenth, which is
 * what an hourglass does.
 *
 * A cell can be part full. What leaves one ring is then exactly what comes
 * into the next, and what is above the neck can be kept to what is left of
 * the count to the last grain and not to the nearest.
 *
 * And sand stands no steeper than [REST], whichever way the glass is held
 * and however long it has been standing. The places a grain can go to are
 * not only the one below and the two beside it, which holds a heap at forty
 * five degrees, but one further along the slope as well: two down for three
 * across, on a glass that is upright.
 */
internal class SandBed(
    val cols: Int,
    val rows: Int,
    /** Half the width of the glass, so many cells from its neck, in cells. */
    halfWidth: (Double) -> Double
) {
    /** The row of the neck. No sand rests in it: it is let through — see [draw]. */
    val neckRow = rows / 2

    /** The column down the middle. */
    val axis = cols / 2

    /** How full each cell is, from nought to one. */
    val fill = FloatArray(cols * rows)

    /** Where the glass is, and what is outside it, and the neck. */
    val glass = BooleanArray(cols * rows)

    /** What a full cell holds, by its column: the ring it is a cut of. */
    val holds = DoubleArray(cols) { i ->
        val x = abs(i - axis).toDouble()
        if (x < 0.5) 0.25 else x
    }

    /** For each column of a bulb, how many cells over the neck its glass begins; and there is as much of the other bulb. */
    private val low = IntArray(cols)

    /** How many rows there are to a bulb. */
    val tall = neckRow

    /** What one bulb would hold filled to the brim, and what is put in it. */
    val room: Double
    val total: Double

    init {
        require(cols % 2 == 1 && rows % 2 == 1) { "the glass is $cols by $rows, and has no middle" }
        for (j in 0 until rows) {
            val limit = halfWidth(abs(j - neckRow).toDouble()) - 0.5
            for (i in 0 until cols) glass[j * cols + i] = j == neckRow || abs(i - axis) > limit
        }
        for (i in 0 until cols) {
            var over = 0
            while (over < tall && glass[(neckRow - 1 - over) * cols + i]) over++
            low[i] = over
        }
        room = levelled(tall.toDouble())
        // To a whole row, so that the top of a glass just turned is a line.
        total = levelled(Math.rint(levelOf(room * SHARE)))
    }

    // --------------------------------------------------------- which way is down

    /** One if sand falls down the screen, and minus one if the phone is on its head. */
    var falls = 1
        private set

    private var downX = 0.0
    private var downY = 1.0
    private var leant = Double.NaN

    /** Whether the glass stands as it would on a table, near enough for the sand in it to lie evenly about the middle. */
    val stands: Boolean get() = abs(downX) < 0.15

    /** Whether there can be a hollow in the sand with sides to it all round: leaning by more than sand stands at, one side is gone. */
    val hollows: Boolean get() = abs(downX) < Math.sin(REST)

    /** The places a grain can go to, the steepest first; where one is as steep as the next, [even] says so of the first. */
    private var wayX = IntArray(0)
    private var wayY = IntArray(0)
    private var even = BooleanArray(0)

    /** Which of them are too shallow for sand on sand, and only for a grain that has the glass under it. */
    private var slick = BooleanArray(0)

    /** The cells a grain goes over to get there, from the one it is in. */
    private var over = arrayOf<IntArray>()

    /**
     * How many rows along a grain comes out that goes round the middle, from
     * so many columns to one side of it to as many on the other: to the right,
     * from [ROUND] on, and to the left. There are two places at most, the ones
     * as steep as sand stands either side of straight down.
     *
     * The two halves of a ring are one ring, and sand goes round by the front
     * of the glass and by the back. Across the middle and no more, where a
     * cell has next to nothing in it, a tilted glass kept a cliff down its
     * middle for as long as anybody looked.
     */
    private var round = arrayOf<IntArray>()

    /** The cell under a grain, from the one it is in. */
    private var under = 0
    private var underX = 0
    private var underY = 1

    /** Whether down has gone far enough for the sand to feel it: a hand is never still, and sand does not stir for less than [STIRS_AT]. */
    fun feels(gx: Double, gy: Double): Boolean {
        if (leant.isNaN()) return true
        val turned = abs(atan2(gx, gy) - leant)
        return min(turned, 2 * Math.PI - turned) >= STIRS_AT
    }

    /** Which way is down, across the screen and down it. Whether that is news to the sand. */
    fun lean(gx: Double, gy: Double): Boolean {
        if (!feels(gx, gy)) return false
        val angle = atan2(gx, gy)
        leant = if (abs(angle) < STIRS_AT) 0.0 else angle
        downX = Math.sin(leant)
        downY = Math.cos(leant)
        falls = if (downY >= 0.0) 1 else -1
        waysDown()
        return true
    }

    /** How far below the level a step goes, in radians. */
    private fun steep(x: Int, y: Int): Double = Math.asin(((x * downX + y * downY) / hypot(x.toDouble(), y.toDouble())).coerceIn(-1.0, 1.0))

    private fun waysDown() {
        val ways = ArrayList<IntArray>()
        for (y in -1..1) for (x in -1..1) if ((x != 0 || y != 0) && steep(x, y) >= SLIDES) ways.add(intArrayOf(x, y))
        ways.maxByOrNull { steep(it[0], it[1]) }!!.let {
            underX = it[0]
            underY = it[1]
            under = it[1] * cols + it[0]
        }
        // And to either side the one step on the grid that is nearest to
        // how sand stands, of those that are steeper; and for the glass.
        for (rest in doubleArrayOf(REST, SLIDES)) for (side in intArrayOf(-1, 1)) {
            var best: IntArray? = null
            for (y in -FAR..FAR) for (x in -FAR..FAR) {
                // Which side of straight down it is on.
                if ((x * downY - y * downX) * side <= 1e-9) continue
                val here = steep(x, y)
                if (here < rest - 1e-3) continue
                val was = best
                val better = was == null || here < steep(was[0], was[1]) - 1e-6 ||
                    (here < steep(was[0], was[1]) + 1e-6 && max(abs(x), abs(y)) < max(abs(was[0]), abs(was[1])))
                if (better) best = intArrayOf(x, y)
            }
            best?.let { b -> if (ways.none { it[0] == b[0] && it[1] == b[1] }) ways.add(b) }
        }
        ways.sortByDescending { steep(it[0], it[1]) }
        wayX = IntArray(ways.size) { ways[it][0] }
        wayY = IntArray(ways.size) { ways[it][1] }
        slick = BooleanArray(ways.size) { steep(wayX[it], wayY[it]) < REST - 1e-3 }
        even = BooleanArray(ways.size) { it + 1 < ways.size && abs(steep(wayX[it], wayY[it]) - steep(wayX[it + 1], wayY[it + 1])) < 1e-3 }
        over = Array(ways.size) { between(wayX[it], wayY[it]) }
        round = Array(2 * ROUND + 1) { n ->
            val across = 2 * (n - ROUND)
            val down = if (across == 0) IntRange.EMPTY else -tall..tall
            val firm = down.filter { steep(across, it) >= REST - 1e-3 }
            if (firm.isEmpty()) IntArray(0) else intArrayOf(firm.first(), firm.last()).filter { abs(it) < tall }.sortedBy { steep(across, it) }.toIntArray()
        }
    }

    /** What lies between a grain and the place it is going to, along the top of the slope. */
    private fun between(x: Int, y: Int): IntArray {
        val steps = max(abs(x), abs(y))
        val cells = IntArray(steps - 1)
        for (s in 1 until steps) {
            val px = x.toDouble() * s / steps
            val py = y.toDouble() * s / steps
            val cx = if (abs(x) == steps) x / steps * s else if (downX > 0) ceilOff(px) else floorOff(px)
            val cy = if (abs(y) == steps) y / steps * s else if (downY > 0) ceilOff(py) else floorOff(py)
            cells[s - 1] = cy * cols + cx
        }
        return cells
    }

    // The side of a line that is up: less, where down is more.
    private fun ceilOff(v: Double): Int = floor(v + 1e-9).toInt()
    private fun floorOff(v: Double): Int = ceil(v - 1e-9).toInt()

    // ------------------------------------------------------------ how much is where

    /** What there is in the bulb sand falls from. */
    fun above(): Double = inBulb(-falls)

    /** And in the one it falls into. */
    fun below(): Double = inBulb(falls)

    private fun inBulb(side: Int): Double {
        val from = if (side < 0) 0 else neckRow + 1
        var sum = 0.0
        for (j in from until from + tall) {
            val row = j * cols
            for (i in 0 until cols) {
                val f = fill[row + i]
                if (f > 0f) sum += f * holds[i]
            }
        }
        return sum
    }

    // ------------------------------------------------------------- as it would be

    /**
     * Lays the sand as it would be with [left] of it, from nought to one, still
     * to fall in a glass that has stood since it was turned: the top as level
     * as it was then, but for the funnel it has gone down in over the neck; and
     * the heap under it.
     */
    fun lay(left: Double) {
        java.util.Arrays.fill(fill, 0f)
        val share = left.coerceIn(0.0, 1.0)
        val level = levelOf(total)
        val dip = if (share >= 1.0) level + rows else dipOf(share)
        val top = heapOf(1.0 - share)
        for (i in 0 until cols) {
            val x = abs(i - axis).toDouble()
            val upTo = min(level, dip + x * SLOPE)
            val heap = top - x * SLOPE
            for (z in low[i] until tall) {
                val here = (upTo - z).coerceIn(0.0, 1.0).toFloat()
                if (here > 0f) fill[(neckRow - falls * (z + 1)) * cols + i] = here
            }
            for (z in 0 until tall - low[i]) {
                val here = (heap - z).coerceIn(0.0, 1.0).toFloat()
                if (here > 0f) fill[(neckRow + falls * (tall - z)) * cols + i] = here
            }
        }
    }

    /** What a bulb holds filled level to so many cells over the neck. */
    private fun levelled(to: Double): Double = (0 until cols).sumOf { holds[it] * (to - low[it]).coerceIn(0.0, (tall - low[it]).toDouble()) }

    /** How many cells over the neck sand is level with [volume] of it in a bulb. */
    fun levelOf(volume: Double): Double = solve(volume, 0.0, tall.toDouble()) { levelled(it) }

    /** How many cells over the neck the bottom of the funnel is with [share] of the sand left. */
    fun dipOf(share: Double): Double {
        val level = levelOf(total)
        return solve(total * share, -cols * SLOPE, level) { z ->
            (0 until cols).sumOf { i ->
                holds[i] * (min(level, z + abs(i - axis) * SLOPE) - low[i]).coerceIn(0.0, (tall - low[i]).toDouble())
            }
        }
    }

    /** How many cells over the floor the top of the heap is with [share] of the sand fallen. */
    fun heapOf(share: Double): Double = solve(total * share, 0.0, 2.0 * tall) { z ->
        (0 until cols).sumOf { i -> holds[i] * (z - abs(i - axis) * SLOPE).coerceIn(0.0, (tall - low[i]).toDouble()) }
    }

    private inline fun solve(volume: Double, from: Double, to: Double, of: (Double) -> Double): Double {
        var a = from
        var b = to
        repeat(48) {
            val m = (a + b) / 2
            if (of(m) < volume) a = m else b = m
        }
        return (a + b) / 2
    }

    // ------------------------------------------------------------ a grain's way down

    private var seed = 0x2545F491

    private fun coin(): Boolean {
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 17)
        seed = seed xor (seed shl 5)
        return seed and 0x400 != 0
    }

    private fun inside(i: Int, j: Int): Boolean = i in 0 until cols && j in 0 until rows

    /** Whether what is in ([i], [j]) has the glass under it, and not sand. */
    private fun onGlass(i: Int, j: Int): Boolean = !inside(i + underX, j + underY) || glass[j * cols + i + under]

    /** Whether the [n]th way from ([i], [j]) can be gone. */
    private fun open(i: Int, j: Int, n: Int): Boolean {
        val x = i + wayX[n]
        val y = j + wayY[n]
        if (!inside(x, y) || (y < neckRow) != (j < neckRow)) return false
        val to = y * cols + x
        if (glass[to] || fill[to] > FULL) return false
        val from = j * cols + i
        for (c in over[n]) if (glass[from + c] || fill[from + c] > FULL) return false
        return !slick[n] || onGlass(i, j)
    }

    /** Where what is in ([i], [j]) comes out on the other side of the middle, or minus one: see [round]. */
    private fun roundFrom(i: Int, j: Int): Int {
        val a = axis - i
        if (a == 0 || abs(a) > ROUND) return -1
        for (dy in round[ROUND + a]) {
            val y = j + dy
            if (y !in 0 until rows || (y < neckRow) != (j < neckRow)) continue
            val to = y * cols + axis + a
            if (!glass[to] && fill[to] <= FULL) return to
        }
        return -1
    }

    /** And the other way about: what there is that would come out in ([i], [j]). */
    private fun roundTo(i: Int, j: Int): Int {
        val a = i - axis
        if (a == 0 || abs(a) > ROUND) return -1
        for (dy in round[ROUND + a]) {
            val y = j - dy
            if (y !in 0 until rows || (y < neckRow) != (j < neckRow)) continue
            val from = y * cols + axis - a
            if (fill[from] > 0f) return from
        }
        return -1
    }

    /** Where what is in [from] goes to next, or minus one if it stays. */
    private fun wayFrom(from: Int): Int {
        val i = from % cols
        val j = from / cols
        var n = 0
        while (n < wayX.size) {
            if (even[n]) {
                val a = if (coin()) n else n + 1
                if (open(i, j, a)) return from + wayY[a] * cols + wayX[a]
                val b = 2 * n + 1 - a
                if (open(i, j, b)) return from + wayY[b] * cols + wayX[b]
                n += 2
            } else {
                if (open(i, j, n)) return from + wayY[n] * cols + wayX[n]
                n++
            }
        }
        return roundFrom(i, j)
    }

    /** The other way about: what could come down into [to], which has room, or minus one. */
    private fun sourceOf(to: Int): Int {
        val i = to % cols
        val j = to / cols
        fun comes(n: Int): Int {
            val x = i - wayX[n]
            val y = j - wayY[n]
            if (!inside(x, y)) return -1
            val from = y * cols + x
            return if (fill[from] > 0f && open(x, y, n)) from else -1
        }
        var n = 0
        while (n < wayX.size) {
            if (even[n]) {
                val a = if (coin()) n else n + 1
                comes(a).let { if (it >= 0) return it }
                comes(2 * n + 1 - a).let { if (it >= 0) return it }
                n += 2
            } else {
                comes(n).let { if (it >= 0) return it }
                n++
            }
        }
        return roundTo(i, j)
    }

    /** As much of what is in [from] as there is room for in [to]. */
    private fun pour(from: Int, to: Int) {
        val a = holds[from % cols]
        val b = holds[to % cols]
        val there = fill[from] * a
        val room = (1f - fill[to]) * b
        if (there <= room) {
            fill[to] = min(1f, fill[to] + (there / b).toFloat())
            fill[from] = 0f
        } else {
            fill[from] = max(0f, fill[from] - (room / a).toFloat())
            fill[to] = 1f
        }
    }

    // ------------------------------------------------------------- through the neck

    private val holes = IntArray(4 * (cols + rows))

    /**
     * Lets [amount] out through the neck, and says how much of it there was
     * to let.
     *
     * Taken from where the sand over the neck ends, and not from the neck:
     * what is between the two goes down as one, and nothing of it is seen
     * from outside. What is up the slope from there comes down after it, and
     * so on to the top, so that it goes down in a funnel by itself.
     */
    fun drain(amount: Double): Double {
        var owed = amount
        val up = -falls * cols
        var at = axis + (neckRow - falls) * cols
        if (fill[at] <= 0f) return 0.0
        while (owed > 0.0) {
            while (at + up in fill.indices && fill[at + up] > 0f) at += up
            if (fill[at] <= DUST) {
                owed -= fill[at] * holds[axis]
                fill[at] = 0f
                at -= up
                if (at / cols == neckRow || fill[at] <= 0f) break
                continue
            }
            val bite = min(owed, fill[at] * holds[axis])
            fill[at] = max(0f, fill[at] - (bite / holds[axis]).toFloat())
            owed -= bite
            fillFrom(at)
        }
        return amount - max(0.0, owed)
    }

    /** What is up the slope from [hole] comes down into it, and into what that leaves, until nothing would. */
    private fun fillFrom(hole: Int) {
        var n = 0
        holes[n++] = hole
        var most = MOST_FALLS
        while (n > 0 && most-- > 0) {
            val to = holes[n - 1]
            val from = if (fill[to] > FULL) -1 else sourceOf(to)
            if (from < 0) {
                n--
                continue
            }
            pour(from, to)
            if (n < holes.size) holes[n++] = from
        }
    }

    /** The way sand falls from the neck, cell by cell; [courseLength] of them. The last is the first it comes to rest on, or by. */
    val course = IntArray(2 * (cols + rows))
    var courseLength = 0
        private set

    /** Works out [course]: straight down until there is glass in the way, and down along that. */
    fun aim() {
        var n = 0
        var free = true
        var at = -1
        var s = 0.0
        val stride = 1.0 / max(abs(downX), abs(downY))
        while (n < course.size) {
            var next = -1
            if (free) {
                s += stride
                val i = Math.round(axis + downX * s).toInt()
                val j = Math.round(neckRow + downY * s).toInt()
                if (inside(i, j) && j != neckRow && !glass[j * cols + i]) {
                    next = j * cols + i
                    if (fill[next] > FULL) break
                } else {
                    // The glass: from here it slides.
                    free = false
                    if (at < 0) at = axis + (neckRow + falls) * cols
                }
            }
            if (!free) {
                if (n > 0 && !onGlass(at % cols, at / cols) && fill[at + under] > FULL) break
                next = wayFrom(at)
                if (next < 0) break
            }
            course[n++] = next
            at = next
        }
        courseLength = n
    }

    /**
     * Lets [amount] come down where [course] ends, and roll from there to
     * where it stays. What of it there was no room for: a glass just turned
     * over has the neck stopped up from the other side for a moment.
     */
    fun land(amount: Double): Double {
        var left = amount
        var tries = MOST_FALLS
        while (left > 0.0 && tries-- > 0) {
            aim()
            if (courseLength == 0) return left
            var at = course[courseLength - 1]
            var next = wayFrom(at)
            while (next >= 0) {
                at = next
                next = wayFrom(at)
            }
            val ring = holds[at % cols]
            val put = min(left, (1f - fill[at]) * ring)
            fill[at] = if (put < left) 1f else min(1f, fill[at] + (put / ring).toFloat())
            left -= put
        }
        return left
    }

    // -------------------------------------------------------------- when it is upset

    private var turnAbout = false

    /**
     * One go for every grain at getting lower, for a glass that has been
     * tilted or stirred. Whether any of them did.
     *
     * Those furthest down go first, so that they are out of the way of the
     * ones behind, and nothing goes twice.
     */
    fun settle(): Boolean {
        var any = false
        turnAbout = !turnAbout
        val fromRight = if (abs(downX) < 0.05) turnAbout else downX > 0
        for (r in 0 until rows) {
            val j = if (falls > 0) rows - 1 - r else r
            for (c in 0 until cols) {
                val k = j * cols + (if (fromRight) cols - 1 - c else c)
                if (fill[k] <= 0f) continue
                val to = wayFrom(k)
                if (to < 0) continue
                pour(k, to)
                any = true
                // What there was no room for goes round the middle, if it can.
                if (fill[k] > 0f) roundFrom(k % cols, j).let { if (it >= 0) pour(k, it) }
            }
        }
        return any
    }

    /** What is within [reach] cells of ([ci], [cj]) goes a cell along, by ([sx], [sy]), or what of it can: a finger in the sand. */
    fun stir(ci: Int, cj: Int, reach: Double, sx: Int, sy: Int) {
        val r = ceil(reach).toInt()
        // The ones ahead go first here too.
        for (b in -r..r) for (a in -r..r) {
            val i = ci + if (sx > 0) -a else a
            val j = cj + if (sy > 0) -b else b
            if (!inside(i, j) || hypot((i - ci).toDouble(), (j - cj).toDouble()) > reach) continue
            val k = j * cols + i
            if (fill[k] <= 0f) continue
            val dx = if (sx != 0 || sy != 0) sx else (if (coin()) 1 else -1)
            val dy = if (sx != 0 || sy != 0) sy else -falls
            if (!inside(i + dx, j + dy) || (j + dy < neckRow) != (j < neckRow)) continue
            val to = k + dy * cols + dx
            if (!glass[to] && fill[to] <= FULL) pour(k, to)
        }
    }

    companion object {
        /** How steep dry sand stands, in radians: 33.7 degrees, two down for three across. */
        val REST = atan2(2.0, 3.0)
        const val SLOPE = 2.0 / 3.0

        /** And how steep glass has to be for a grain to slide down it. */
        val SLIDES = Math.toRadians(20.0)

        /** How much further the glass has to lean for the sand to feel it. */
        val STIRS_AT = Math.toRadians(2.5)

        /** How far along a slope a grain is let look. */
        const val FAR = 7

        /** And how far from the middle it can be to go round it. */
        const val ROUND = 20

        /** What of a bulb is sand, by volume: to nine tenths of its height, and a heap under it that leaves half of the fall. */
        const val SHARE = 0.72

        /** From here a cell is full; and below here there is nothing in it to speak of. */
        const val FULL = 1f - 1f / 512
        const val DUST = 1f / 1024

        const val MOST_FALLS = 20_000
    }
}
