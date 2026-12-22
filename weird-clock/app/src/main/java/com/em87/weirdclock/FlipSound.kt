package com.em87.weirdclock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a flip card sounds like as it turns. Asked for from a phone: "que
 * las Flip cards del mecanismo digital hagan sonido al pasar".
 *
 * Heard where the leaf is drawn doing it. Let go by the catch at the start
 * of its turn, it falls in silence, slaps down on the half below at the
 * moment [DigitalClockView.leafAngle] brings it to its stop, and comes up
 * off the stop and down again twice, each time slower. When each of those
 * blows falls, and how hard, is read off that same function — see
 * [landings] — and not written down again here, so a leaf drawn falling
 * differently is heard falling differently.
 *
 * A blow sounds as the notes of what is struck, rung by a force that lasts
 * as long as the two are in touch:
 *
 * - the notes are the leaf's own, the bending modes of a thin plate of
 *   plastic the shape of the drawn leaf, held by the two pins of its axle
 *   (see [Plate]) — the half below, which it lands on, is pressed against
 *   its stop and the cards behind it, and has next to nothing to ring;
 * - the force is a Hertzian contact, rising and falling as the three-halves
 *   power of a sine, over a time that is shorter the harder the blow — as
 *   the speed to the minus one fifth — so a gentle landing is duller as
 *   well as quieter;
 * - and each note dies with the plastic's loss, the higher the faster,
 *   and faster with the leaf lying on the half below than falling free.
 *
 * Three sizes of card are made: the time's, the small seconds', and the
 * small rows' — the date, the cities, the next alarm. A smaller card is the
 * same card made smaller: its notes higher in proportion, and the energy of
 * its landing its mass times its speed squared, so a card half as tall,
 * an eighth of the weight and landing at half the speed, is heard at a
 * sixth of the loudness. And a few cuts of each, so that the cards of one
 * clock are a handful of different pieces of plastic and not one sound
 * played over and over.
 */
object FlipSound {

    /** A card that has begun to turn: its height against the time's, what it turns to, and which place on the face it is. */
    data class Turn(val size: Float, val text: String, val place: String)

    /** One of the sounds made ahead, to be played this much louder or quieter than it was made. */
    data class Play(val sound: Int, val gain: Float)

    /** The leaf striking: so many milliseconds after it is let go, and this fast against its landing. */
    data class Blow(val atMs: Double, val speed: Double)

    /** The sizes made, as shares of the time's card: the time's own, the small seconds', the small rows'. */
    internal val SIZES = doubleArrayOf(1.0, DigitalClockView.SECONDS_SCALE.toDouble(), 0.3)

    /** And how many different cards of each. */
    internal val CUTS = intArrayOf(5, 3, 2)

    /** How many sounds that is, in all. */
    internal val COUNT = CUTS.sum()

    /** Which of them is cut [cut] of size [size]. */
    internal fun sound(size: Int, cut: Int): Int = CUTS.take(size).sum() + cut

    /** And which size and cut sound [sound] is. */
    internal fun sizeAndCut(sound: Int): Pair<Int, Int> {
        var left = sound
        for (size in CUTS.indices) {
            if (left < CUTS[size]) return size to left
            left -= CUTS[size]
        }
        throw IllegalArgumentException("no sound $sound")
    }

    /** The size made nearest [height], a share of the time's card, nearness being a ratio. */
    internal fun sizeOf(height: Float): Int =
        SIZES.indices.minByOrNull { abs(ln(height.coerceAtLeast(0.01f) / SIZES[it])) } ?: 0

    /**
     * What to play for the cards that began to turn together. Each is heard
     * as the size made nearest its own, at the loudness its own size has
     * beside that one's, and as one of that size's cuts, chosen by its place
     * and what it shows — the card the minutes turn to seven is always the
     * same piece of plastic. Two cards that come to the same cut are one
     * sound as loud as both: their energies add.
     */
    internal fun plays(turns: List<Turn>): List<Play> {
        val energy = DoubleArray(COUNT)
        for (turn in turns) {
            val size = sizeOf(turn.size)
            val cut = Math.floorMod(31 * turn.place.hashCode() + turn.text.hashCode(), CUTS[size])
            val gain = (turn.size / SIZES[size]).pow(LOUDNESS_POWER)
            energy[sound(size, cut)] += gain * gain
        }
        return energy.indices.filter { energy[it] > 0.0 }.map { Play(it, sqrt(energy[it]).toFloat()) }
    }

    /**
     * When the drawn leaf meets its stop after it is let go, in
     * milliseconds, and how fast against the first time: read off
     * [DigitalClockView.leafAngle] at every fiftieth of a millisecond. A
     * meeting is the gap to the stop at its least and next to nothing,
     * having been open since the last; its speed is how fast that gap was
     * closing just before.
     */
    internal val landings: List<Blow> by lazy {
        val steps = 32_000
        val down = DigitalClockView.leafAngle(1.0)
        val gap = DoubleArray(steps + 1) { down - DigitalClockView.leafAngle(it.toDouble() / steps) }
        val met = ArrayList<Pair<Double, Double>>()
        var open = true
        for (i in 2..steps) {
            val least = gap[i] < gap[i - 1] && (i == steps || gap[i + 1] >= gap[i])
            if (open && least && gap[i] < TOUCH_DEGREES) {
                met += i.toDouble() / steps * DigitalClockView.FLIP_MS to (gap[i - 2] - gap[i - 1])
                open = false
            }
            if (gap[i] > OPEN_DEGREES) open = true
        }
        val first = met.first().second
        met.map { (at, closing) -> Blow(at, closing / first) }
    }

    /**
     * How hard the catch lets go, against the landing: the little it gives
     * the leaf to tip it over the top — [DigitalClockView.LEAF_NUDGE] of
     * the fall — is that share of the energy the leaf lands with, which is
     * the nudge and the whole height it falls, and a blow's speed goes as
     * the root of its energy.
     */
    internal val letGo: Double =
        sqrt(DigitalClockView.LEAF_NUDGE / (2.0 + DigitalClockView.LEAF_NUDGE))

    /**
     * The bending modes of a thin plate, worked out by Rayleigh–Ritz.
     *
     * The plate is [wide] by one, lengths in its height, stiffness in its D
     * and mass in its ρh: what comes out are frequency parameters,
     * ω·b²·√(ρh/D), which for a plate of any size and stuff are its notes
     * times √(D/ρh)/b². Its deflection is sought as a sum of products of
     * Legendre polynomials, of the degrees [across] and [up] it; the sum
     * that keeps the bending energy, ∫∫ w_xx² + w_yy² + 2ν w_xx w_yy +
     * 2(1 − ν) w_xy², stationary against the kinetic, ∫∫ w², is an
     * eigenproblem in their weights. Nothing has to be imposed at a free
     * edge, the stationary sum finds its own conditions there, and a pin is
     * a stiff spring at a point. Legendre polynomials are orthogonal, so the
     * mass is diagonal and the problem a symmetric one, solved by Jacobi's
     * rotations.
     *
     * The degrees are a choice of which modes are sought: even degrees
     * across a plate are the modes that are the same either side of its
     * middle, which are the only ones a blow on the middle rings.
     */
    internal class Plate(
        private val wide: Double,
        nu: Double,
        private val across: IntArray,
        private val up: IntArray,
        pins: List<DoubleArray> = emptyList()
    ) {
        /** Each mode's frequency parameter, lowest first. */
        val parameters: DoubleArray

        /** And its weights, each mode carrying a modal mass of one. */
        private val weights: Array<DoubleArray>

        init {
            val top = max(across.max(), up.max())
            val count = top + 2
            val (nodes, wts) = gauss(count)
            val p = Array(3) { Array(top + 1) { DoubleArray(count) } }
            val row = Array(3) { DoubleArray(top + 1) }
            for (g in 0 until count) {
                legendre(nodes[g], top, row[0], row[1], row[2])
                for (d in 0..2) for (k in 0..top) p[d][k][g] = row[d][k]
            }
            fun integral(da: Int, a: Int, db: Int, b: Int): Double {
                var sum = 0.0
                for (g in 0 until count) sum += wts[g] * p[da][a][g] * p[db][b][g]
                return sum
            }
            fun table(degrees: IntArray, da: Int, db: Int) =
                Array(degrees.size) { i -> DoubleArray(degrees.size) { k -> integral(da, degrees[i], db, degrees[k]) } }
            val x00 = table(across, 0, 0)
            val x11 = table(across, 1, 1)
            val x22 = table(across, 2, 2)
            val x20 = table(across, 2, 0)
            val y00 = table(up, 0, 0)
            val y11 = table(up, 1, 1)
            val y22 = table(up, 2, 2)
            val y20 = table(up, 2, 0)
            val nx = across.size
            val ny = up.size
            val n = nx * ny
            // Across the plate ξ = 2x/wide − 1, up it η = 2y − 1.
            val cx = 2.0 / wide
            val cy = 2.0
            val area = wide / 4.0
            val stiffness = Array(n) { DoubleArray(n) }
            val mass = DoubleArray(n)
            for (i in 0 until nx) for (j in 0 until ny) {
                val m = i * ny + j
                mass[m] = area * x00[i][i] * y00[j][j]
                for (k in 0 until nx) for (l in 0 until ny) {
                    stiffness[m][k * ny + l] = area * (
                        cx.pow(4) * x22[i][k] * y00[j][l] +
                            cy.pow(4) * x00[i][k] * y22[j][l] +
                            nu * cx * cx * cy * cy * (x20[i][k] * y20[l][j] + x20[k][i] * y20[j][l]) +
                            2.0 * (1.0 - nu) * cx * cx * cy * cy * x11[i][k] * y11[j][l]
                        )
                }
            }
            for (pin in pins) {
                val at = DoubleArray(n) { at(it, pin[0], pin[1]) }
                for (a in 0 until n) for (b in 0 until n) stiffness[a][b] += PIN * at[a] * at[b]
            }
            val scaled = Array(n) { a -> DoubleArray(n) { b -> stiffness[a][b] / sqrt(mass[a] * mass[b]) } }
            val (values, vectors) = jacobi(scaled)
            val order = values.indices.sortedBy { values[it] }
            parameters = DoubleArray(n) { sqrt(max(values[order[it]], 0.0)) }
            weights = Array(n) { k -> DoubleArray(n) { m -> vectors[m][order[k]] / sqrt(mass[m]) } }
        }

        /** Basis function [m] at (ξ, η), each running from −1 to 1. */
        private fun at(m: Int, xi: Double, eta: Double): Double {
            val ny = up.size
            return legendreAt(across[m / ny], xi) * legendreAt(up[m % ny], eta)
        }

        /** How far mode [k] moves at (ξ, η). */
        fun shape(k: Int, xi: Double, eta: Double): Double {
            var sum = 0.0
            for (m in weights[k].indices) sum += weights[k][m] * at(m, xi, eta)
            return sum
        }

        /**
         * How much air mode [k] moves: its deflection summed over the plate.
         * Only the polynomial of degree nought both ways has any sum.
         */
        fun volume(k: Int): Double {
            val zero = across.indexOf(0) * up.size + up.indexOf(0)
            return if (across.indexOf(0) < 0 || up.indexOf(0) < 0) 0.0 else wide * weights[k][zero]
        }

        /** The plate's area, in its height squared. */
        val area: Double get() = wide

        companion object {
            /** How stiff a pin is: far stiffer than any bending a note here asks of the plate. */
            private const val PIN = 1e8

            /** Gauss–Legendre points and weights on −1 to 1, found by Newton's method. */
            fun gauss(n: Int): Pair<DoubleArray, DoubleArray> {
                val x = DoubleArray(n)
                val w = DoubleArray(n)
                for (i in 0 until n) {
                    var z = cos(PI * (i + 0.75) / (n + 0.5))
                    var slope = 1.0
                    var step = 1.0
                    var rounds = 0
                    while (abs(step) > 1e-15 && rounds < 100) {
                        var before = 1.0
                        var here = z
                        for (k in 2..n) {
                            val next = ((2 * k - 1) * z * here - (k - 1) * before) / k
                            before = here
                            here = next
                        }
                        slope = n * (z * here - before) / (z * z - 1.0)
                        step = here / slope
                        z -= step
                        rounds++
                    }
                    x[i] = z
                    w[i] = 2.0 / ((1.0 - z * z) * slope * slope)
                }
                return x to w
            }

            /** P₀ to P_top at [x], and their first and second derivatives. */
            fun legendre(x: Double, top: Int, p: DoubleArray, d1: DoubleArray, d2: DoubleArray) {
                p[0] = 1.0
                d1[0] = 0.0
                d2[0] = 0.0
                if (top >= 1) {
                    p[1] = x
                    d1[1] = 1.0
                    d2[1] = 0.0
                }
                for (k in 1 until top) {
                    p[k + 1] = ((2 * k + 1) * x * p[k] - k * p[k - 1]) / (k + 1)
                    d1[k + 1] = d1[k - 1] + (2 * k + 1) * p[k]
                    d2[k + 1] = d2[k - 1] + (2 * k + 1) * d1[k]
                }
            }

            /** P_degree at [x]. */
            fun legendreAt(degree: Int, x: Double): Double {
                if (degree == 0) return 1.0
                var before = 1.0
                var here = x
                for (k in 1 until degree) {
                    val next = ((2 * k + 1) * x * here - k * before) / (k + 1)
                    before = here
                    here = next
                }
                return here
            }

            /**
             * The eigenvalues and eigenvectors of a symmetric matrix, by
             * Jacobi's cyclic rotations: each turns one pair of axes until
             * the entry between them is nought, and sweeps go round until
             * what is left off the diagonal is rounding. [a] is used up.
             */
            fun jacobi(a: Array<DoubleArray>): Pair<DoubleArray, Array<DoubleArray>> {
                val n = a.size
                val v = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
                for (sweep in 0 until 100) {
                    var off = 0.0
                    var on = 0.0
                    for (r in 0 until n) {
                        on += a[r][r] * a[r][r]
                        for (c in r + 1 until n) off += a[r][c] * a[r][c]
                    }
                    if (off <= 1e-30 * on) break
                    for (r in 0 until n - 1) for (c in r + 1 until n) {
                        val arc = a[r][c]
                        if (arc == 0.0) continue
                        val theta = (a[c][c] - a[r][r]) / (2.0 * arc)
                        val t = if (abs(theta) > 1e100) 0.5 / theta
                        else (if (theta >= 0.0) 1.0 else -1.0) / (abs(theta) + sqrt(theta * theta + 1.0))
                        val cs = 1.0 / sqrt(t * t + 1.0)
                        val sn = t * cs
                        for (k in 0 until n) {
                            val kr = a[k][r]
                            val kc = a[k][c]
                            a[k][r] = cs * kr - sn * kc
                            a[k][c] = sn * kr + cs * kc
                        }
                        for (k in 0 until n) {
                            val rk = a[r][k]
                            val ck = a[c][k]
                            a[r][k] = cs * rk - sn * ck
                            a[c][k] = sn * rk + cs * ck
                        }
                        for (k in 0 until n) {
                            val kr = v[k][r]
                            val kc = v[k][c]
                            v[k][r] = cs * kr - sn * kc
                            v[k][c] = sn * kr + cs * kc
                        }
                    }
                }
                return DoubleArray(n) { a[it][it] } to v
            }
        }
    }

    /**
     * The leaf as a plate: the drawn card's width by half its height, of
     * plastic half a millimetre thick, pinned at the two ends of its axle,
     * along its foot. Only the modes alike either side of its middle, which
     * is where it lands.
     */
    internal val leaf: Plate by lazy {
        Plate(
            wide = 2.0 * DigitalClockView.DIGIT_RATIO,
            nu = PLASTIC_NU,
            across = IntArray(ACROSS) { 2 * it },
            up = IntArray(UP) { it },
            pins = listOf(doubleArrayOf(-1.0, -1.0), doubleArrayOf(1.0, -1.0))
        )
    }

    /** One note of the leaf: its pitch on the time's card, how hard a blow on it rings it, and how much air it moves. */
    internal class Note(val hz: Double, val struck: Double, val heard: Double)

    /**
     * The leaf's notes, from its plate: in hertz on a card of the time's
     * size, every mode below [HIGHEST_HZ] that has any pitch at all — the
     * one that has none is the leaf turning on its axle, which is the flip
     * itself. Struck in the middle of the edge that lands; heard by the air
     * each moves, which for a plate this small beside the wavelength is
     * mostly its net volume, with a floor for what its edges move besides.
     */
    internal val notes: List<Note> by lazy {
        val plate = leaf
        val toHz = sqrt(plasticD() / (PLASTIC_RHO * PLASTIC_THICK)) / (LEAF_TALL * LEAF_TALL) / (2.0 * PI)
        val floor = EDGE_SHARE * sqrt(plate.area)
        plate.parameters.indices
            .filter { plate.parameters[it] > STILL_PARAMETER && plate.parameters[it] * toHz < HIGHEST_HZ }
            .map { k ->
                val volume = plate.volume(k)
                val heard = (if (volume < 0.0) -1.0 else 1.0) * sqrt(volume * volume + floor * floor)
                Note(plate.parameters[k] * toHz, plate.shape(k, 0.0, 1.0), heard)
            }
    }

    /** The plastic's bending stiffness, D = E·t³ / 12(1 − ν²). */
    private fun plasticD(): Double =
        PLASTIC_E * PLASTIC_THICK.pow(3) / (12.0 * (1.0 - PLASTIC_NU * PLASTIC_NU))

    /** Every sound, made once and kept, at the loudness each is to be played at. */
    private val made: Array<FloatArray> by lazy {
        val raw = Array(COUNT) { index ->
            val (size, cut) = sizeAndCut(index)
            render(SIZES[size], java.util.Random(7919L * size + 104_729L * cut + 17L))
        }
        // Each size as loud beside the time's card as its energy has it,
        // its cuts going with its first.
        val reference = energyOf(raw[0])
        val share = DoubleArray(SIZES.size) { size ->
            sqrt(reference * SIZES[size].pow(2.0 * LOUDNESS_POWER) / energyOf(raw[sound(size, 0)]))
        }
        // And all of them under the loudest, which is made as high as a
        // sound here is made: which cut that is is down to how its notes
        // happen to fall together.
        val top = raw.indices.maxOf { raw[it].maxOf { x -> abs(x) } * share[sizeAndCut(it).first] }
        Array(COUNT) { index ->
            val gain = share[sizeAndCut(index).first] * FLIP_HEIGHT / top
            FloatArray(raw[index].size) { (raw[index][it] * gain).coerceIn(-1.0, 1.0).toFloat() }
        }
    }

    /** Sound [sound], ready to be written out and played. */
    internal fun samples(sound: Int): FloatArray = made[sound]

    private fun energyOf(samples: DoubleArray): Double = samples.sumOf { it * it }

    /**
     * One card of [size] turning, from the catch letting go to the leaf
     * lying still, a little ahead of the drawn one in case the sound comes
     * up from silence late — see [ChimePlayer.TICK_LEAD_SECONDS] — and with
     * [cut]'s own small differences: when it lands, by a couple of
     * milliseconds, which no frame can show; how fast, by a few hundredths;
     * and each of its notes, by about a hundredth.
     */
    private fun render(size: Double, cut: java.util.Random): DoubleArray {
        val rate = ChimePlayer.SAMPLE_RATE.toDouble()
        val dt = 1.0 / rate
        val lead = ChimePlayer.TICK_LEAD_SECONDS
        val n = ((lead + DigitalClockView.FLIP_MS / 1000.0 + TAIL_SECONDS) * rate).toInt()
        val shift = (cut.nextDouble() * 2.0 - 1.0) * JITTER_SECONDS
        // Between the leaf and the half below; and the catch, on the leaf alone.
        val landing = DoubleArray(n)
        val catch = DoubleArray(n)
        val blows = listOf(Blow(0.0, letGo)) + landings
        for ((index, blow) in blows.withIndex()) {
            val speed = blow.speed * (1.0 + SPEED_SPREAD * cut.nextGaussian())
            val at = lead + shift + blow.atMs / 1000.0
            press(if (index == 0) catch else landing, at, touch(size, speed), speed, rate)
        }
        val out = DoubleArray(n)
        // The leaf, rung free by the catch and lying down by its landings,
        // where the air between it and the half below is squeezed as it
        // rings and stops it sooner — the catch's ringing is long gone by
        // then, so the two are rung apart. Its notes tuned once, whatever
        // rings them.
        for (note in notes) {
            val w = 2.0 * PI * note.hz * (1.0 + DETUNE * cut.nextGaussian()) / size
            if (w >= 0.9 * PI * rate) continue
            ring(catch, out, w, w * LEAF_LOSS_FREE / 2.0, note.struck, note.heard, dt)
            ring(landing, out, w, w * LEAF_LOSS_LYING / 2.0, note.struck, note.heard, dt)
        }
        return out
    }

    /**
     * How long a blow at [speed], against the landing, keeps a card of
     * [size] in touch with what it strikes, in seconds. Hertz's: the two
     * give at the contact as the three-halves power of how far they are
     * pressed, so the deepest they go is as the speed to the four-fifths
     * and the time it takes as that over the speed — the speed to the
     * minus one fifth. And a card made smaller: the time in touch goes as
     * the fifth root of its mass squared over the curve of its edge and its
     * speed — the mass as the cube of its size, the curve and the speed as
     * its size, the plastic the same — so as its size to the four-fifths.
     */
    internal fun touch(size: Double, speed: Double): Double =
        CONTACT_SECONDS * size.pow(0.8) * speed.pow(-0.2)

    /**
     * A Hertzian blow into [force]: sin^(3/2) over [touch] seconds from
     * [at], its impulse [speed] — the leaf's momentum, all of it given
     * back — each sample holding its own average.
     */
    private fun press(force: DoubleArray, at: Double, touch: Double, speed: Double, rate: Double) {
        val peak = speed / (touch * HERTZ_MEAN)
        val first = floor(at * rate).toInt().coerceAtLeast(0)
        val last = ceil((at + touch) * rate).toInt().coerceAtMost(force.size - 1)
        for (i in first..last) {
            var sum = 0.0
            for (j in 0 until 8) {
                val t = (i + (j + 0.5) / 8.0) / rate - at
                if (t in 0.0..touch) sum += sin(PI * t / touch).pow(1.5)
            }
            force[i] += peak * sum / 8.0
        }
    }

    /**
     * One note, of angular frequency [w] dying at [sigma], driven by
     * [force] through [struck] and heard through [heard] as the plate's
     * acceleration, into [out]. Stepped exactly: the motion of a damped
     * oscillator from one sample to the next is known in closed form, and
     * a force held over the step is integrated with it.
     */
    private fun ring(
        force: DoubleArray,
        out: DoubleArray,
        w: Double,
        sigma: Double,
        struck: Double,
        heard: Double,
        dt: Double
    ) {
        val wd = sqrt(w * w - sigma * sigma)
        val e = exp(-sigma * dt)
        val c = cos(wd * dt)
        val s = sin(wd * dt)
        val a11 = e * (c + sigma / wd * s)
        val a12 = e * s / wd
        val a21 = -e * w * w / wd * s
        val a22 = e * (c - sigma / wd * s)
        val b1 = -(2.0 * sigma * a12 + a22 - 1.0) * struck / (w * w)
        val b2 = a12 * struck
        var q = 0.0
        var v = 0.0
        for (i in force.indices) {
            val u = force[i]
            out[i] += heard * (struck * u - w * w * q - 2.0 * sigma * v)
            val q2 = a11 * q + a12 * v + b1 * u
            val v2 = a21 * q + a22 * v + b2 * u
            q = q2
            v = v2
        }
    }

    /** How loud a card is for its size: its energy goes as the fifth power, its sound as half that. */
    private const val LOUDNESS_POWER = 2.5

    /** A meeting with the stop is the gap under this, in degrees, having opened past the other since the last. */
    private const val TOUCH_DEGREES = 0.02
    private const val OPEN_DEGREES = 0.2

    /** How many polynomials across the leaf, of even degree, and up it, of every degree. */
    private const val ACROSS = 6
    private const val UP = 12

    /** The plastic: polycarbonate, half a millimetre — Young's modulus, density, Poisson's ratio, thickness. */
    private const val PLASTIC_E = 2.4e9
    private const val PLASTIC_RHO = 1200.0
    private const val PLASTIC_NU = 0.37
    private const val PLASTIC_THICK = 0.5e-3

    /** How tall a leaf of the time's card is: half a desk flip clock's card. */
    private const val LEAF_TALL = 0.025

    /** A mode with less pitch than this is the leaf turning on its axle. */
    private const val STILL_PARAMETER = 0.5

    /** The highest note kept, on the time's card. */
    private const val HIGHEST_HZ = 12_000.0

    /** What a plate's edges move besides its net volume, as a share of the plate moving whole. */
    private const val EDGE_SHARE = 0.3

    /** The loss of the leaf, falling free and lying on the half below. */
    private const val LEAF_LOSS_FREE = 0.03
    private const val LEAF_LOSS_LYING = 0.06

    /** How long the leaf's landing is in touch, on the time's card. */
    private const val CONTACT_SECONDS = 0.0003

    /** The mean of sin^(3/2) over its half turn, so a blow's impulse is its speed. */
    private const val HERTZ_MEAN = 0.5564

    /** How far the cuts differ: in when they land, how fast, and in tune. */
    private const val JITTER_SECONDS = 0.002
    private const val SPEED_SPREAD = 0.04
    private const val DETUNE = 0.012

    /** After the last blow, how long until the sound is over: by then it is far under what sixteen bits can say. */
    private const val TAIL_SECONDS = 0.09

    /** How high the loudest of them is made: as the tick is, with room to spare. */
    internal const val FLIP_HEIGHT = 0.85
}
