package com.em87.weirdclock

/**
 * Where the aurora is, and how bright, for an activity of the earth's
 * magnetic field and an instant.
 *
 * The satellite photographs it — see [NightLights.haze] — and where there
 * is a photograph that is what the globe wears. But moonlit ice is
 * brighter than an aurora, and for a week or more in every month there was
 * none to be read: on 22 December 2026, with the moon a day and a half
 * from the full, not one row of either pole. And a photograph is of last
 * night, and of each place at half past one of its own.
 *
 * The aurora does not come and go as the weather does. It is a ring round
 * each magnetic pole, never quite out, that grows towards the equator with
 * the activity of the field, and stands still towards the sun while the
 * earth turns under it: low over midnight and high over noon. How active
 * the field is is measured every three hours, at thirteen observatories,
 * as one number from nought to nine, the Kp index — see [KpStore].
 *
 * **Where.** Starkov's boundaries of the oval, as published by Sigernes
 * and others in Óptica Pura y Aplicada 44 (2011) 599–603: the colatitude
 * of its poleward edge, of its equatorward edge, and of the edge of the
 * diffuse light beyond, each a sum of three waves round the clock whose
 * sizes follow the activity. In magnetic latitude and magnetic hours, for
 * which see [magnetic] and [hour].
 *
 * **How bright.** That is not in the paper. It is taken off the
 * photographs: sixty-two nights of 2026, where there was no moon and no
 * twilight, six and three quarter million places round both poles, each
 * with the index of the three hours it was photographed in, from 0 to 8.7.
 * Laid out by where they
 * fall between Starkov's boundaries, every activity gives one and the same
 * curve — [ACROSS] — with its top on the equatorward edge of the oval; and
 * how high it stands goes with the index, 6 greys and 16 more for each
 * unit of it. So what this gives is what the satellite would have read
 * there, in its own greys, on an ordinary night of that activity: place by
 * place it agrees with what it did read at 0.65.
 *
 * The hours of the night the satellite does not pass at are NOAA's: its own
 * forecast of the aurora — for the evening, the morning and noon, a little
 * over half of what there is at one in the morning. Held against that
 * forecast, of 01:55 on 23 December 2026, the ring is where it has it to
 * within two degrees all the way round.
 *
 * What it has not got is the aurora's own shape that night: the arcs, the
 * folds, the breaking up. Those are in the photograph, when there is one.
 */
object AuroraOval {

    // ------------------------------------------------------- the magnetic place

    /**
     * The magnetic latitude and longitude of a place, as polynomials of the
     * fourth degree in where it lies on the map round its pole.
     *
     * Corrected geomagnetic coordinates, which is what the boundaries are
     * given in: from a place a hundred and ten kilometres up, where the
     * light is, the field line is followed out to where it crosses the
     * magnetic equator, and brought back to the ground down the field line a
     * plain bar magnet would have through there. Worked out with the field
     * of 2027 — the fourteenth International Geomagnetic Reference Field,
     * to its tenth degree — for every two degrees by four within fifty of
     * either pole, and these fitted to that: within 0.1 of a degree by root
     * mean square and 0.4 at worst. The field drifts; two years off the
     * latitude is out by 0.1, and in 2004 it was by 1.
     *
     * The terms are 1, x, y, x², xy, y², x³ … y⁴ with x and y how far from
     * the pole in fifties of degrees along the longitudes 0 and 90 east,
     * and what comes out is the same for the magnetic pole, in degrees.
     */
    private val NORTH_X = doubleArrayOf(
        -5.220, 16.682, -42.560, 2.182, 1.606, -1.282, 1.198, -3.806, -0.303, -2.871, 0.345, -2.174, 0.245, -1.388, 0.136
    )
    private val NORTH_Y = doubleArrayOf(
        0.843, 52.302, 12.731, -2.389, 1.976, 1.047, 0.738, -1.928, 1.437, 0.798, 4.032, -2.216, 2.585, -2.507, -0.232
    )
    private val SOUTH_X = doubleArrayOf(
        14.708, 13.861, -46.218, -6.924, 4.229, -0.266, -1.488, 1.704, 2.690, -1.163, 0.190, -2.688, -1.768, -3.730, -1.728
    )
    private val SOUTH_Y = doubleArrayOf(
        4.811, 44.829, 15.404, -10.546, 2.394, -4.027, -2.304, 1.112, -1.523, -0.396, 3.740, -2.940, 2.706, -2.054, 0.504
    )

    /** How far from either pole this goes, in degrees: past where the brightest storm there is has any light. */
    const val SPAN_DEG = 50

    /**
     * Where a place is by the magnetic field: how far from the magnetic
     * pole on its side of the world, in degrees, and its magnetic
     * longitude, in degrees east.
     */
    fun magnetic(latitude: Double, longitude: Double): DoubleArray {
        val c = (90.0 - Math.abs(latitude)) / SPAN_DEG
        val x = c * Math.cos(Math.toRadians(longitude))
        val y = c * Math.sin(Math.toRadians(longitude))
        val gx = if (latitude >= 0) NORTH_X else SOUTH_X
        val gy = if (latitude >= 0) NORTH_Y else SOUTH_Y
        var mx = 0.0
        var my = 0.0
        var term = 0
        for (n in 0..4) for (i in n downTo 0) {
            var v = 1.0
            repeat(i) { v *= x }
            repeat(n - i) { v *= y }
            mx += gx[term] * v
            my += gy[term] * v
            term++
        }
        return doubleArrayOf(Math.hypot(mx, my), Math.toDegrees(Math.atan2(my, mx)))
    }

    /** The axes of the bar magnet the field is most like in 2027: its poles are at 80.9° north 72.8° west and opposite. */
    private val AXES = arrayOf(
        doubleArrayOf(0.29130, -0.94338, -0.15866),
        doubleArrayOf(0.95549, 0.29504, 0.0),
        doubleArrayOf(0.04681, -0.15159, 0.98733)
    )

    /** The magnetic longitude of the noon side, with the sun over this place: out where the sun's wind meets the field it is the bar magnet's. */
    fun noon(sunLatitude: Double, sunLongitude: Double): Double {
        val la = Math.toRadians(sunLatitude)
        val lo = Math.toRadians(sunLongitude)
        val sun = doubleArrayOf(Math.cos(la) * Math.cos(lo), Math.cos(la) * Math.sin(lo), Math.sin(la))
        fun along(axis: DoubleArray) = axis[0] * sun[0] + axis[1] * sun[1] + axis[2] * sun[2]
        return Math.toDegrees(Math.atan2(along(AXES[1]), along(AXES[0])))
    }

    /** The magnetic hour at a magnetic longitude, noon being at [noon]: twelve there and nought opposite. */
    fun hour(longitude: Double, noon: Double): Double {
        val h = ((longitude - noon) / 15.0 + 12.0) % 24.0
        return if (h < 0) h + 24.0 else h
    }

    // ----------------------------------------------------------- the boundaries

    /** The three edges, from the pole outward. */
    enum class Edge { POLEWARD, EQUATORWARD, DIFFUSE }

    /**
     * Starkov's coefficients, from the paper's Table 1: for each edge the
     * four of a polynomial in the logarithm of the activity, for A₀, A₁, A₂,
     * A₃ in degrees and α₁, α₂, α₃ in hours.
     */
    private val STARKOV = mapOf(
        Edge.POLEWARD to arrayOf(
            doubleArrayOf(-0.07, -10.06, -4.44, -3.77, -6.61, 6.37, -4.48),
            doubleArrayOf(24.54, 19.83, 7.47, 7.90, 10.17, -1.10, 10.16),
            doubleArrayOf(-12.53, -9.33, -3.01, -4.73, -5.80, 0.34, -5.87),
            doubleArrayOf(2.15, 1.24, 0.25, 0.91, 1.19, -0.38, 0.98)
        ),
        Edge.EQUATORWARD to arrayOf(
            doubleArrayOf(1.61, -9.59, -12.07, -6.56, -2.22, -23.98, -20.07),
            doubleArrayOf(23.21, 17.78, 17.49, 11.44, 1.50, 42.79, 36.67),
            doubleArrayOf(-10.97, -7.20, -7.96, -6.73, -0.58, -26.96, -24.20),
            doubleArrayOf(2.03, 0.96, 1.15, 1.31, 0.08, 5.56, 5.11)
        ),
        Edge.DIFFUSE to arrayOf(
            doubleArrayOf(3.44, -2.41, -0.74, -2.12, -1.68, 8.69, 8.61),
            doubleArrayOf(29.77, 7.89, 3.94, 3.24, -2.48, -20.73, -5.34),
            doubleArrayOf(-16.38, -4.32, -3.09, -1.67, 1.58, 13.03, -1.36),
            doubleArrayOf(3.35, 0.87, 0.72, 0.31, -0.28, -2.14, 0.76)
        )
    )

    /** The other measure of the activity the boundaries go by, in nanotesla, from [kp]: the paper's equation 1. */
    private fun electrojet(kp: Double): Double = 18.0 - 12.3 * kp + 27.2 * kp * kp - 2.0 * kp * kp * kp

    /** How far from the magnetic pole an [edge] is, in degrees, at an activity of [kp] and a magnetic [hour]: its equations 2 and 3. */
    fun edge(edge: Edge, kp: Double, hour: Double): Double {
        val x = Math.log10(electrojet(kp.coerceIn(0.0, 9.0)))
        val rows = STARKOV.getValue(edge)
        fun c(i: Int) = rows[0][i] + x * (rows[1][i] + x * (rows[2][i] + x * rows[3][i]))
        fun wave(size: Int, turns: Int) = c(size) * Math.cos(Math.toRadians(15.0 * (turns * hour + c(size + 3))))
        return c(0) + wave(1, 1) + wave(2, 2) + wave(3, 3)
    }

    // ---------------------------------------------------------- the brightness

    /**
     * How much of the light there is across the oval, a quarter of a step
     * apart: from a step outside the edge of the diffuse light, which is
     * nought, by the equatorward edge of the oval, which is one, to a step
     * inside the poleward edge, which is two.
     */
    private val ACROSS = floatArrayOf(
        0.016f, 0.034f, 0.066f, 0.131f, 0.255f, 0.463f, 0.680f, 0.829f, 1f, 0.925f, 0.619f, 0.464f, 0.325f, 0.194f, 0.108f, 0.050f, 0f
    )

    /** How bright the oval is where it is brightest, in the satellite's greys over the dark of that night. */
    fun top(kp: Double): Double = 6.0 + 16.0 * kp

    /** And how much of that at another magnetic [hour] than one in the morning, when it is brightest. */
    fun share(hour: Double): Double {
        val off = Math.IEEEremainder(hour - 1.0, 24.0)
        return 0.55 + 0.45 * Math.exp(-off * off / 9.0)
    }

    /** The aurora at [colatitude] degrees from the magnetic pole between those three edges, as a share of its top. The edges are never less than a degree apart, at any activity and any hour. */
    private fun across(colatitude: Float, poleward: Float, equatorward: Float, diffuse: Float): Float {
        val u = if (colatitude > equatorward) {
            1f - (colatitude - equatorward) / (diffuse - equatorward)
        } else {
            1f + (equatorward - colatitude) / (equatorward - poleward)
        }
        val at = (u + 1f) * 4f
        if (at <= 0f || at >= ACROSS.size - 1f) return 0f
        val i = at.toInt()
        return ACROSS[i] + (ACROSS[i + 1] - ACROSS[i]) * (at - i)
    }

    /** How bright it is there, in the satellite's greys over the dark. */
    fun light(kp: Double, colatitude: Double, hour: Double): Double = top(kp) * share(hour) * across(
        colatitude.toFloat(),
        edge(Edge.POLEWARD, kp, hour).toFloat(), edge(Edge.EQUATORWARD, kp, hour).toFloat(), edge(Edge.DIFFUSE, kp, hour).toFloat()
    )

    // ------------------------------------------------------- over the whole world

    private const val ROWS = SPAN_DEG
    private const val COLUMNS = 180

    /** How finely the clock round a pole is gone by: the edges are worked out for every quarter of an hour, and read off at every two minutes, which is half a degree. */
    private const val HOURS = 96
    private const val STEPS = 720

    /** The magnetic place of the middle of every degree of latitude by two of longitude within [SPAN_DEG] of a pole: the north's and then the south's, a colatitude and a longitude each. */
    private val PLACES: FloatArray by lazy {
        FloatArray(2 * 2 * ROWS * COLUMNS).also { out ->
            var i = 0
            for (south in listOf(false, true)) for (row in 0 until ROWS) for (column in 0 until COLUMNS) {
                val latitude = (89.5 - row) * if (south) -1 else 1
                val at = magnetic(latitude, -179.0 + 2.0 * column)
                out[i++] = at[0].toFloat()
                out[i++] = at[1].toFloat()
            }
        }
    }

    /** How bright the aurora is over both poles, in the satellite's greys. */
    class Field internal constructor(private val cells: FloatArray) {

        /** The brighter of the two at every place. */
        fun orMore(other: Field): Field = Field(FloatArray(cells.size) { maxOf(cells[it], other.cells[it]) })

        /** At a point of the map, [u] of the way round it from the date line and [v] down it from the north pole. */
        fun at(u: Double, v: Double): Float {
            val south = v > 0.5
            val y = (if (south) 1.0 - v else v) * 180.0 - 0.5
            if (y >= ROWS - 1) return 0f
            val x = u * COLUMNS - 0.5
            val left = Math.floor(x).toInt()
            val top = Math.floor(y).toInt()
            val across = (x - left).toFloat()
            val down = (y - top).toFloat()
            val x0 = Math.floorMod(left, COLUMNS)
            val x1 = Math.floorMod(left + 1, COLUMNS)
            val base = if (south) ROWS * COLUMNS else 0
            val row0 = base + maxOf(0, top) * COLUMNS
            val row1 = base + (top + 1) * COLUMNS
            val upper = cells[row0 + x0] + (cells[row0 + x1] - cells[row0 + x0]) * across
            val lower = cells[row1 + x0] + (cells[row1 + x1] - cells[row1 + x0]) * across
            return upper + (lower - upper) * down
        }
    }

    /** What goes round the clock with the hour, at the middle of each of its [STEPS]: worked out at every quarter of an hour, and along the line from one to the next between them. */
    private inline fun round(of: (Double) -> Double): FloatArray {
        val quarters = DoubleArray(HOURS + 1) { of(it * 24.0 / HOURS) }
        return FloatArray(STEPS) {
            val h = (it + 0.5) * HOURS / STEPS
            val from = h.toInt()
            (quarters[from] + (quarters[from + 1] - quarters[from]) * (h - from)).toFloat()
        }
    }

    /**
     * The aurora with the sun over this place and an activity of [kp], on as
     * much of the map as there is [from] this far down it [until] that far —
     * see [DiscProjection.rows] — and none on the rest.
     *
     * It is worked out again every few degrees of a turn of the world, on the
     * thread that draws: so not for the pole that is out of sight, and by
     * reading each place's edges off the clock rather than working them
     * out for it. On the emulated phone it was three fifths of every frame.
     */
    fun field(kp: Double, sunLatitude: Double, sunLongitude: Double, from: Double = 0.0, until: Double = 1.0): Field {
        val poleward = round { edge(Edge.POLEWARD, kp, it) }
        val equatorward = round { edge(Edge.EQUATORWARD, kp, it) }
        val diffuse = round { edge(Edge.DIFFUSE, kp, it) }
        val lit = round { top(kp) * share(it) }
        // From magnetic midnight, and once more round, so as never to be short of nought.
        val since = 180.0 - noon(sunLatitude, sunLongitude) + 360.0
        val places = PLACES
        val cells = FloatArray(2 * ROWS * COLUMNS)
        for (row in 0 until 2 * ROWS) {
            val down = if (row < ROWS) row + 0.5 else 180.0 - (row - ROWS + 0.5)
            if (down < from * 180.0 - 1.0 || down > until * 180.0 + 1.0) continue
            for (i in row * COLUMNS until (row + 1) * COLUMNS) {
                val at = ((places[2 * i + 1] + since) * STEPS / 360.0).toInt() % STEPS
                cells[i] = lit[at] * across(places[2 * i], poleward[at], equatorward[at], diffuse[at])
            }
        }
        return Field(cells)
    }

    /**
     * As bright as the aurora can have been on the whole when the satellite
     * came over, on the day that begins at [dayMs]: each place at the hour
     * it was flown over — see [NightLights.overpassHour] — by the index
     * [kpAt] that hour, there or [FURTHER_OUT_DEG] nearer the pole,
     * whichever is the more. Past all measure where nobody knows the index.
     */
    fun flownOver(dayMs: Long, kpAt: (Long) -> Double?): Field {
        val declination = SolarTime.declinationDeg(dayMs + DailyImageStore.DAY_MS / 2)
        return Field(FloatArray(2 * ROWS * COLUMNS) { i ->
            val latitude = (89.5 - i / COLUMNS % ROWS) * if (i >= ROWS * COLUMNS) -1 else 1
            val longitude = -179.0 + 2.0 * (i % COLUMNS)
            val solar = NightLights.overpassHour(latitude)
            val into = Math.floorMod(((solar - longitude / 15.0) * 3_600_000.0).toLong(), DailyImageStore.DAY_MS)
            val kp = kpAt(dayMs + into)
            if (kp == null) {
                ANY
            } else {
                val colatitude = PLACES[2 * i].toDouble()
                val hour = hour(PLACES[2 * i + 1].toDouble(), noon(declination, longitude - (solar - 12.0) * 15.0))
                maxOf(light(kp, colatitude, hour), light(kp, maxOf(0.0, colatitude - FURTHER_OUT_DEG), hour)).toFloat()
            }
        })
    }

    /**
     * How much further from the pole an aurora can be than the index has
     * it, in degrees. On the nights of 2026 with an index of six and more,
     * held to where it was on the whole, a tenth to a third of what there
     * was at its outer edge would have gone with the instrument's mistakes;
     * with this, nearly all of it stays.
     */
    private const val FURTHER_OUT_DEG = 2.0

    /** Brighter than any aurora there is. */
    private const val ANY = 1_000f
}
