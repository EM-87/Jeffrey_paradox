package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Snow in a closed case: what is in the air of it, and what lies at the
 * bottom, wherever the bottom happens to be.
 *
 * The case is anything that is seen whole from its middle — a round dial,
 * a square one, the screen — and is told by how far its wall is each way.
 * What lies on the wall is kept the same way, as how much of it there is
 * at each degree and a half: snow that is steeper than snow stands goes
 * down to the next one, and that is all there is to a heap, a drift and
 * an avalanche. What is in the air goes down at the pace of its size and
 * from side to side as it goes, in whatever wind there is; the wind is
 * made by shaking the case, and is gone in a few seconds.
 *
 * Lengths are counted in the distance from the middle to the nearest of
 * the wall, x to the right and y down, as on a screen; and time in
 * seconds, that go by sixtieths whatever the frames do.
 */
class SnowGlobe(seed: Int = 31) {

    enum class Kind { DOT, FLAKE, CRYSTAL, PAPER }

    /** Whatever is in the air: a flake of one of three sizes, or a bit of coloured paper. */
    class Bit {
        var kind = Kind.DOT; internal set
        var x = 0.0; internal set
        var y = 0.0; internal set
        internal var vx = 0.0
        internal var vy = 0.0
        var size = 0.0; internal set
        internal var falls = 0.0
        internal var sways = 0.0
        /** Where it is in its swaying, in radians: a thing that sways is seen more or less from the side. */
        var phase = 0.0; internal set
        internal var rate = 0.0
        /** How far it is turned in its own plane, in degrees. */
        var turn = 0.0; internal set
        internal var spin = 0.0
        var colour = 0; internal set
        /** Taken up from the bottom, and part of what lies there: what comes from above is not. */
        internal var lifted = false
        /** Down, and drawn where it lies; only paper is. */
        var lying = false; internal set
        /** Seconds since it was in the air: it is not to be seen at once. */
        var age = 0.0; internal set

        /** For the tests: how fast it goes down the screen. */
        internal fun vyForTest(): Double = vy
    }

    private val random = Random(seed)
    private val spare = ArrayList<Bit>()

    /** What is in the air, and the paper that is not any more. */
    val bits = ArrayList<Bit>()

    /** How many of them are in the air. */
    var flying = 0
        private set

    // ----------------------------------------------------------- the case

    /** Which way each of the wall's bins is from the middle. */
    val ux = DoubleArray(BINS) { cos((it + 0.5) * STEP) }
    val uy = DoubleArray(BINS) { sin((it + 0.5) * STEP) }

    /** And the edge from each to the next. */
    private val edgeX = DoubleArray(BINS) { cos((it + 1) * STEP) }
    private val edgeY = DoubleArray(BINS) { sin((it + 1) * STEP) }

    /** How far the wall is that way, and how far what lies on it is. */
    val wall = DoubleArray(BINS) { 1.0 }
    val top = DoubleArray(BINS) { 1.0 }

    /** The way in from the wall, square to it. */
    private val inX = DoubleArray(BINS)
    private val inY = DoubleArray(BINS)

    /** How much lies on each: as an area, that is what does not change when it slides. */
    private val lies = DoubleArray(BINS)

    /** How deep it is when there is all there is to be, if it lay level; and how much that is, in this case. */
    var deepest = 0.17
        set(value) {
            if (field == value) return
            field = value
            full = under(value)
        }
    private var full = 0.0
    private var nearest = 1.0

    init {
        measure()
    }

    /**
     * The case is this one: how far its wall is at each of [BINS] ways, from
     * the right and going round by the bottom, in whatever unit — the
     * nearest is one from here on. What lay in the old one lies in this.
     */
    fun shape(walls: DoubleArray) {
        val least = walls.min()
        if (least <= 0.0) return
        val before = full
        for (i in 0 until BINS) wall[i] = walls[i] / least
        measure()
        if (before > 0.0) for (i in 0 until BINS) lies[i] *= full / before
        heaped()
        restless = true
    }

    private fun measure() {
        for (i in 0 until BINS) {
            val a = (i + BINS - 1) % BINS
            val b = (i + 1) % BINS
            val tx = ux[b] * wall[b] - ux[a] * wall[a]
            val ty = uy[b] * wall[b] - uy[a] * wall[a]
            val long = hypot(tx, ty)
            inX[i] = -ty / long
            inY[i] = tx / long
        }
        full = under(deepest)
        halfWide = (lowest(1.0, 0.0) + lowest(-1.0, 0.0)) / 2
        halfTall = (lowest(0.0, 1.0) + lowest(0.0, -1.0)) / 2
        // The longer the way down, the more of them there are on it at once.
        perSecond = PER_SECOND * halfTall.pow(-0.6)
    }

    private var halfWide = 1.0
    private var halfTall = 1.0

    private var perSecond = PER_SECOND

    /** How much there is under a level [deep] over the lowest of the case as it stands upright. */
    private fun under(deep: Double): Double {
        val low = lowest(0.0, 1.0)
        return (0 until BINS).sumOf { below(it, low - deep, uy[it]) }
    }

    private fun lowest(x: Double, y: Double): Double =
        (0 until BINS).maxOf { wall[it] * (ux[it] * x + uy[it] * y) }

    /** How much of the bin [i], that is [down] as far as it is out, is under what is [at] so far down. */
    private fun below(i: Int, at: Double, down: Double): Double {
        if (down <= 0.0) return 0.0
        val r = at / down
        return if (r < wall[i]) (wall[i] * wall[i] - r * r) / 2.0 * STEP else 0.0
    }

    // -------------------------------------------------------- which is down

    /** Which way is down, on the screen. */
    var downX = 0.0
        private set
    var downY = 1.0
        private set

    /**
     * The phone leans this way: the weight of things along the screen, as a
     * part of all of it, to the right and down. One that lies flat on a
     * table has no down of its own, and is given the screen's.
     */
    fun lean(x: Double, y: Double) {
        val much = hypot(x, y)
        val held = ((much - FLAT) / (HELD - FLAT)).coerceIn(0.0, 1.0)
        val wantX = if (much > 0.0) held * x / much else 0.0
        val wantY = (if (much > 0.0) held * y / much else 0.0) + 1.0 - held
        val long = hypot(wantX, wantY)
        // Upside down, and nearly flat: neither one way nor the other.
        if (long < 0.2) return
        val nx = wantX / long
        val ny = wantY / long
        val turned = atan2(downX * ny - downY * nx, downX * nx + downY * ny)
        if (abs(turned) < 1e-4) return
        downX = nx
        downY = ny
        // It is the case that has turned: what is in the air of it has not.
        val c = cos(turned * LEFT_BEHIND)
        val s = sin(turned * LEFT_BEHIND)
        for (bit in bits) {
            if (bit.lying) continue
            val x0 = bit.x
            bit.x = x0 * c - bit.y * s
            bit.y = x0 * s + bit.y * c
        }
        leant += abs(turned)
        restless = true
        // Paper lies where it lies until what it lies on is no floor.
        if (leant > PAPER_SLIPS) {
            leant = 0.0
            for (bit in bits) if (bit.lying) fly(bit)
        }
    }

    private var leant = 0.0

    /** How much of a floor the wall is there: one if it is level, nought if it is a wall, and less if it hangs. */
    private fun floorAt(i: Int): Double = -(inX[i] * downX + inY[i] * downY)

    // ------------------------------------------------------- what is wanted

    /** How hard it is snowing, nought to one. */
    var falling = 0.0

    /** How much is to lie there, of all there is to be. */
    var level = 0.0

    /** Everything as it would be by now if it had been so for a long time: said once, when the case is looked into. */
    fun settle() {
        // Level, or nearly: a drift is not a pond.
        val low = lowest(downX, downY)
        var least = 0.0
        var most = 1.0
        repeat(30) {
            val deep = (least + most) / 2
            var sum = 0.0
            for (i in 0 until BINS) {
                lies[i] = below(i, low - deep * (1.0 + drift(i)), ux[i] * downX + uy[i] * downY)
                sum += lies[i]
            }
            if (sum < level * full) least = deep else most = deep
        }
        heaped()
        var turns = 0
        do {
            slide()
            turns++
        } while (restless && turns < 4_000)
    }

    /** How much deeper or less than level it lies there, as a part of it: two waves, that go round. */
    private fun drift(i: Int): Double = 0.10 * sin(17 * i * STEP + 0.7) + 0.06 * sin(41 * i * STEP + 2.1)

    /** How steep it stands, there: not the same everywhere, or a slope would be a line. */
    private val stands = DoubleArray(BINS) { STANDS * (1.0 + 2.2 * drift(it) + 0.25 * sin(67 * it * STEP)) }

    /** [much] more of it: the more the lower the floor is, as what comes down ends up lying. */
    private fun spread(much: Double) {
        val from = lowest(downX, downY) - deepest
        fun low(i: Int) = max(0.0, wall[i] * (ux[i] * downX + uy[i] * downY) - from) * max(0.0, floorAt(i))
        val sum = (0 until BINS).sumOf { low(it) }
        if (sum <= 0.0) return
        for (i in 0 until BINS) lies[i] += much * low(i) / sum
    }

    // ------------------------------------------------------------ the wind

    /** How hard it blows inside, and how it goes round. */
    private var gale = 0.0
    private var swirl = 0.0
    private val waveX = DoubleArray(WAVES)
    private val waveY = DoubleArray(WAVES)
    private val waveAt = DoubleArray(WAVES)
    private val waveRate = DoubleArray(WAVES)

    /** The case has been shaken, [hard] from nought to one: the wind of it, and a good part of what lay there, up. */
    fun stir(hard: Double) {
        val h = hard.coerceIn(0.0, 1.0)
        if (h <= 0.0) return
        gale = max(gale, GALE * h)
        swirl += (random.nextDouble() - 0.5) * 3.2 * h
        for (k in 0 until WAVES) {
            val a = random.nextDouble() * 2 * PI
            val n = 3.0 + 3.5 * random.nextDouble()
            waveX[k] = n * cos(a)
            waveY[k] = n * sin(a)
            waveAt[k] = random.nextDouble() * 2 * PI
            waveRate[k] = (random.nextDouble() - 0.5) * 5.0
        }
        for (bit in bits) {
            if (bit.lying) fly(bit)
            fling(bit, 0.5 * h)
        }
        var up = min((h * 0.75 * heap() / FLAKE_IS).toInt(), MOST - bits.size)
        while (up-- > 0) lift(h)
        heaped()
        restless = true
    }

    /** One of those that lie, up in the air again. */
    private fun lift(hard: Double) {
        var at = random.nextDouble() * heap()
        var i = 0
        while (i < BINS - 1 && at > lies[i]) at -= lies[i++]
        if (lies[i] <= 0.0) return
        lies[i] = max(0.0, lies[i] - FLAKE_IS)
        fling(up(i), hard)
    }

    /** Off to anywhere in the case, or as much of the way there as it was shaken: as fast as it takes to be stopped there, and not before. */
    private fun fling(bit: Bit, hard: Double) {
        val a = random.nextDouble() * 2 * PI
        val out = 0.95 * sqrt(random.nextDouble())
        val slows = if (bit.kind == Kind.PAPER) PAPER_SLOWS else SLOWS
        bit.vx += hard * (out * halfWide * cos(a) - bit.x) / slows
        bit.vy += hard * (out * halfTall * sin(a) - bit.y) / slows
    }

    private fun fly(bit: Bit) {
        bit.lying = false
        flying++
        bit.vx = (random.nextDouble() - 0.5) * 0.4
        bit.vy = (random.nextDouble() - 0.5) * 0.4
    }

    // --------------------------------------------------------- what flies

    private fun another(kind: Kind): Bit = (spare.removeLastOrNull() ?: Bit()).also {
        it.kind = kind
        it.lifted = false
        it.lying = false
        it.age = 0.0
        it.vx = 0.0
        it.vy = 0.0
        it.phase = random.nextDouble() * 2 * PI
        it.turn = random.nextDouble() * 360.0
        bits.add(it)
        flying++
    }

    /** A flake: most are small, and go down slowly; one in ten is a star. */
    private fun snow(): Bit {
        val which = random.nextDouble()
        val much = random.nextDouble()
        return when {
            which < 0.60 -> another(Kind.DOT).also { it.size = 0.006 + 0.004 * much; it.falls = SLOWEST + 0.12 * much; it.sways = 0.05 }
            which < 0.90 -> another(Kind.FLAKE).also { it.size = 0.010 + 0.006 * much; it.falls = 0.28 + 0.14 * much; it.sways = 0.08 }
            else -> another(Kind.CRYSTAL).also { it.size = 0.022 + 0.014 * much; it.falls = 0.34 + 0.12 * much; it.sways = 0.12 }
        }.also {
            it.rate = 1.1 + 1.7 * random.nextDouble()
            it.spin = (random.nextDouble() - 0.5) * 90.0
        }
    }

    /** One from above: from anywhere of the wall that is over the case, seen from under it. */
    private fun fall() {
        if (bits.size >= MOST) return
        var wide = 0.0
        for (i in 0 until BINS) wide = max(wide, abs(wall[i] * (ux[i] * -downY + uy[i] * downX)))
        val s = (2.0 * random.nextDouble() - 1.0) * wide
        // Up from there until the wall, by halves.
        var low = 0.0
        var high = 4.0 * wide + 4.0
        repeat(24) {
            val t = (low + high) / 2
            if (inside(-downY * s - downX * t, downX * s - downY * t)) low = t else high = t
        }
        if (low <= 0.0) return
        val bit = snow()
        bit.x = -downY * s - downX * low * 0.985
        bit.y = downX * s - downY * low * 0.985
        bit.vx = downX * bit.falls
        bit.vy = downY * bit.falls
    }

    /**
     * As if it had been coming down for a long time: all there would have
     * been in as long as the slowest take, each as far down as it would be
     * by now, and without those that would be lying.
     */
    fun snowing() {
        val long = 2.0 * halfTall / SLOWEST
        repeat((perSecond * long).toInt()) {
            val n = bits.size
            fall()
            if (bits.size == n) return
            val bit = bits[n]
            val t = random.nextDouble() * long
            bit.x += downX * bit.falls * t
            bit.y += downY * bit.falls * t
            bit.age += t
            if (hypot(bit.x, bit.y) < 0.98 * top[binOf(bit.x, bit.y)]) return@repeat
            bits.removeAt(n)
            spare.add(bit)
            flying--
        }
    }

    /** A handful of paper thrown up from the middle. */
    fun burst(many: Int) {
        repeat(min(many, MOST - bits.size)) {
            val bit = another(Kind.PAPER)
            val a = random.nextDouble() * 2 * PI
            val v = 0.8 + 4.4 * random.nextDouble()
            bit.x = 0.02 * cos(a)
            bit.y = 0.02 * sin(a)
            bit.vx = v * cos(a)
            bit.vy = v * sin(a)
            bit.size = 0.020 + 0.012 * random.nextDouble()
            bit.falls = 0.22 + 0.20 * random.nextDouble()
            bit.sways = 0.20
            bit.rate = 3.0 + 4.0 * random.nextDouble()
            bit.spin = (random.nextDouble() - 0.5) * 500.0
            bit.colour = random.nextInt(COLOURS)
            bit.age = 1.0
        }
    }

    /** How many bits of paper there are, up or down. */
    fun papers(): Int = bits.count { it.kind == Kind.PAPER }

    fun clear() {
        spare.addAll(bits)
        bits.clear()
        flying = 0
        lies.fill(0.0)
        gale = 0.0
        swirl = 0.0
        heaped()
        restless = false
    }

    // ------------------------------------------------------------- as it goes

    private var owed = 0.0
    private var due = 0.0

    /** Whether there is anything here to be drawn again, with nothing more coming down. */
    val moving: Boolean get() = flying > 0 || restless || gale > 0.0

    /** Whether what lies has not found its place yet. */
    private var restless = false

    /** [seconds] go by: no more than a few frames of them at once, however long it was not looked at. */
    fun go(seconds: Double) {
        owed = min(owed + seconds, AT_ONCE * TICK)
        while (owed >= TICK - 1e-9) {
            owed -= TICK
            step()
        }
    }

    private fun step() {
        due += falling * perSecond * TICK
        while (due >= 1.0) {
            due -= 1.0
            fall()
        }
        gale *= GALE_LEFT
        swirl *= SWIRL_LEFT
        if (gale < 0.01) gale = 0.0
        if (abs(swirl) < 0.01) swirl = 0.0
        for (k in 0 until WAVES) waveAt[k] += waveRate[k] * TICK
        var k = 0
        while (k < bits.size) {
            val bit = bits[k]
            if (bit.lying || !move(bit)) {
                k++
                continue
            }
            bits[k] = bits[bits.size - 1]
            bits.removeAt(bits.size - 1)
            spare.add(bit)
            flying--
        }
        keepLevel()
        if (restless) {
            shed()
            repeat(SLIDES) { slide() }
        }
    }

    /** One of them, a tick on. Whether it is down, and part of what lies. */
    private fun move(bit: Bit): Boolean {
        bit.age += TICK
        bit.phase += bit.rate * TICK
        bit.turn += bit.spin * TICK
        val sway = bit.sways * cos(bit.phase)
        var wantX = downX * bit.falls - downY * sway - swirl * bit.y
        var wantY = downY * bit.falls + downX * sway + swirl * bit.x
        if (gale > 0.0) {
            // It goes round and round and not through the wall: what it is
            // the slope of is nothing there, whatever it is in the middle.
            val x = bit.x / halfWide
            val y = bit.y / halfTall
            val room = max(0.0, 1.0 - x * x - y * y)
            var hill = 0.0
            var overX = 0.0
            var overY = 0.0
            for (k in 0 until WAVES) {
                val at = waveX[k] * x + waveY[k] * y + waveAt[k]
                hill += cos(at)
                overX -= waveX[k] * sin(at)
                overY -= waveY[k] * sin(at)
            }
            wantX += gale * (room * overY - 2.0 * y * hill)
            wantY -= gale * (room * overX - 2.0 * x * hill)
        }
        val gives = if (bit.kind == Kind.PAPER) PAPER_GIVES else GIVES
        bit.vx += (wantX - bit.vx) * gives
        bit.vy += (wantY - bit.vy) * gives
        bit.x += bit.vx * TICK
        bit.y += bit.vy * TICK
        val r = hypot(bit.x, bit.y)
        if (r < nearest) return false
        val i = binOf(bit.x, bit.y)
        if (r < top[i]) return false
        // At the wall, or at what lies on it.
        if (gale < CALM && floorAt(i) > if (bit.kind == Kind.PAPER) PAPER_FLOOR else FLOOR) {
            if (bit.kind == Kind.PAPER) {
                bit.x = ux[i] * (top[i] - bit.size * 0.4)
                bit.y = uy[i] * (top[i] - bit.size * 0.4)
                bit.lying = true
                flying--
                return false
            }
            lies[i] += if (bit.lifted) FLAKE_IS else FLAKE_IS * NEW_IS
            topOf(i)
            restless = true
            return true
        }
        // Off it, along it.
        val back = top[i] * 0.998 / r
        bit.x *= back
        bit.y *= back
        val into = bit.vx * inX[i] + bit.vy * inY[i]
        if (into < 0.0) {
            bit.vx -= 1.3 * into * inX[i]
            bit.vy -= 1.3 * into * inY[i]
        }
        return false
    }

    /**
     * What lies is as much as it is to be, whatever comes down on it: more
     * of it or less in a few seconds, when the hands are wound to another
     * hour of the day.
     */
    private fun keepLevel() {
        var up = 0
        for (bit in bits) if (bit.lifted) up++
        val lying = heap()
        val off = level * full - lying - up * FLAKE_IS
        if (abs(off) < full * 0.002) return
        val by = off.coerceIn(-full * TICK / FILLS_IN, full * TICK / FILLS_IN)
        if (by > 0.0) {
            spread(by)
        } else {
            if (lying <= 0.0) return
            val left = max(0.0, 1.0 + by / lying)
            for (i in 0 until BINS) lies[i] *= left
        }
        heaped()
        restless = true
    }

    private var there = true

    /**
     * What is steeper than it stands goes down to the next, both ways round
     * in turn, so that it is not always one side of a heap that goes first.
     */
    private fun slide() {
        there = !there
        var moved = 0.0
        for (n in 0 until BINS) {
            val i = if (there) n else BINS - 1 - n
            moved += between(i, (i + 1) % BINS)
        }
        nearest = top.min()
        restless = moved > full * STILL
    }

    /**
     * What goes from one bin to the next, or back from it.
     *
     * Where down is out from the middle, or nearly, what lies stands up
     * from its wall, and goes from the higher to the lower of the two if
     * it is steeper than it stands. Where the wall hangs over, or is as
     * good as upright, what is on it stands out sideways, and which of the
     * two is the higher says nothing: from there everything goes down,
     * the way the wall goes down.
     */
    private fun between(i: Int, j: Int): Double {
        if (lies[i] <= 0.0 && lies[j] <= 0.0) return 0.0
        val from: Int
        val to: Int
        var goes: Double
        if (edgeX[i] * downX + edgeY[i] * downY < UPRIGHT) {
            val on = edgeX[i] * downY - edgeY[i] * downX > 0.0
            from = if (on) i else j
            to = if (on) j else i
            // What is enough to fall falls: see [shed]. What is not goes with the rest.
            goes = lies[from] * if (floorAt(from) < HANGS && lies[from] >= FLAKE_IS) SLIPS else AT_MOST
        } else {
            val dx = ux[j] * top[j] - ux[i] * top[i]
            val dy = uy[j] * top[j] - uy[i] * top[i]
            // How much lower the second is; and how far from one to the other, less than nothing if it is under it.
            val lower = dx * downX + dy * downY
            val along = dy * downX - dx * downY
            val steep = abs(lower) - stands[i] * along
            if (steep <= 0.0) return 0.0
            from = if (lower > 0.0) i else j
            to = if (lower > 0.0) j else i
            // How much lower the one is, and higher the other, for what goes from it to it.
            val both = max(0.0, ux[from] * downX + uy[from] * downY) / (top[from] * STEP) +
                max(0.0, ux[to] * downX + uy[to] * downY) / (top[to] * STEP)
            goes = lies[from] * AT_MOST
            if (both > 1e-6) goes = min(goes, steep / both)
        }
        if (goes <= 0.0) return 0.0
        lies[from] -= goes
        lies[to] += goes
        topOf(from)
        topOf(to)
        return goes
    }

    /** What hangs from over the case does not go round by the wall if there is room for it in the air. */
    private fun shed() {
        for (i in 0 until BINS) {
            if (lies[i] < FLAKE_IS || floorAt(i) > HANGS || random.nextDouble() > SHEDS) continue
            if (bits.size >= MOST) return
            lies[i] -= FLAKE_IS
            topOf(i)
            up(i)
        }
    }

    /** One of those that lay on [i], in the air at the top of it. */
    private fun up(i: Int): Bit = snow().also {
        it.x = ux[i] * top[i] * 0.985
        it.y = uy[i] * top[i] * 0.985
        it.age = 1.0
        it.lifted = true
    }

    private fun heaped() {
        for (i in 0 until BINS) topOf(i)
        nearest = top.min()
    }

    private fun topOf(i: Int) {
        top[i] = sqrt(max(LEAST_TOP, wall[i] * wall[i] - 2.0 * lies[i] / STEP))
        if (top[i] < nearest) nearest = top[i]
    }

    private fun binOf(x: Double, y: Double): Int =
        Math.floorMod(floor(atan2(y, x) / STEP).toInt(), BINS)

    private fun inside(x: Double, y: Double): Boolean = hypot(x, y) < wall[binOf(x, y)]

    /** How much lies, as an area. */
    fun heap(): Double = lies.sum()

    /** As a part of all there is to be. */
    fun lying(): Double = if (full > 0.0) heap() / full else 0.0

    companion object {
        /** How many ways the wall is told in: every degree and a half. */
        const val BINS = 240
        private const val STEP = 2.0 * PI / BINS

        /** The most there are, up and down. */
        const val MOST = 340

        /** How many colours the paper is of. */
        const val COLOURS = 6

        private const val TICK = 1.0 / 60.0
        private const val AT_ONCE = 4

        /** How many come down in a second when it snows as hard as it does, in a round case. */
        private const val PER_SECOND = 27.0

        /** How far the slowest come down in a second. */
        private const val SLOWEST = 0.20

        /** What a flake is of what lies; and one that has just come from above, that adds little: how much lies is told by the hour. */
        private const val FLAKE_IS = 0.00034
        private const val NEW_IS = 0.35

        /** The steepest that snow stands, as a rise by a run. */
        private const val STANDS = 0.30

        /** How many times what lies is gone over in a tick, and how much of what is on a bin may go at once. */
        private const val SLIDES = 8
        private const val AT_MOST = 0.5
        private const val LEAST_TOP = 0.0001

        /** Less than this of all there is, gone from one place to another in one go, is nothing going. */
        private const val STILL = 2e-4

        /** How near to upright the way out from the middle is for a wall to keep nothing; and how much it hangs for what is on it to fall. */
        private const val UPRIGHT = 0.10
        private const val HANGS = -0.3
        private const val SHEDS = 0.12
        private const val SLIPS = 0.004

        /** How long it takes to have all of it, or none, in seconds. */
        private const val FILLS_IN = 4.0

        /** Leaning less than the first, a phone is flat on a table; and more than the second, it is being held. */
        private const val FLAT = 0.12
        private const val HELD = 0.35

        /** How much of the case's turning what is in the air does not follow. */
        private const val LEFT_BEHIND = 0.85
        private const val PAPER_SLIPS = 0.5

        private const val WAVES = 4
        private const val GALE = 0.16
        private const val CALM = 0.05

        /** What is left of a wind a tick later: it is gone in some three seconds. */
        private val GALE_LEFT = exp(-TICK / 0.9)
        private val SWIRL_LEFT = exp(-TICK / 1.4)

        /** How long each thing takes to go with the wind, in seconds, and how much of it it takes in a tick. */
        private const val SLOWS = 0.16
        private const val PAPER_SLOWS = 0.30
        private val GIVES = 1.0 - exp(-TICK / SLOWS)
        private val PAPER_GIVES = 1.0 - exp(-TICK / PAPER_SLOWS)

        /** How level a wall is to be for anything to stay on it; snow goes on down from there by itself. */
        private const val FLOOR = 0.3
        private const val PAPER_FLOOR = 0.75
    }
}
