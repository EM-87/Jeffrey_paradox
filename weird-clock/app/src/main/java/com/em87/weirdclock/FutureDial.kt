package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The imagined future drawn on the orrery — see [Future] — and where a
 * finger finds it.
 *
 * Every piece is worked out from the instant alone, the way [OrreryDial]
 * works out what is unknown, so what is drawn and what can be touched
 * never disagree. Each is drawn as it is built across its stretch: an
 * arc closing round the Earth, motes gathering round the ice giants, a
 * belt of scattered motes settling into beads, Mercury shrinking as a
 * volume does while the swarm grows ring by ring inside where it was.
 * Symbols, at the dial's scale, which is not the sky's: a ring a few
 * hundred kilometres up is a ring round a dot.
 */
object FutureDial {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val arc = RectF()

    /** The swarm's rings: from inside to out, between these shares of the dial. */
    const val SWARM_IN = 0.09f
    const val SWARM_OUT = 0.17f
    const val SWARM_RINGS = 7

    /** The belt of habitats, halfway between Mars's ring and Jupiter's. */
    val BELT: Float = (Orrery.ringFraction(Orrery.Body.MARS) + Orrery.ringFraction(Orrery.Body.JUPITER)) / 2f

    /** Where the mirror and the engine stand, as a share of the dial: inside the swarm, where Mercury was. */
    const val APEX_RADIUS = 0.15f

    /** The three shells the swarm becomes, inside to out: the third past the Earth. */
    private val SHELLS = arrayOf(floatArrayOf(0.10f, 0.14f), floatArrayOf(0.25f, 0.30f), floatArrayOf(0.43f, 0.47f))

    /** Which shell each of the swarm's rings goes to. */
    private val SHELL_OF = intArrayOf(0, 0, 1, 1, 1, 2, 2)

    /** What is made of light and what gathers it, on a black sky and on the blue one of a pale clock. */
    private const val SWARM_GOLD = 0xFFE8C36A.toInt()
    private const val SWARM_GOLD_BY_DAY = 0xFF7A4E08.toInt()
    private const val COLLECTOR = 0xFFB8C4D6.toInt()
    private const val COLLECTOR_BY_DAY = 0xFF33435F.toInt()
    private const val ORANGE_5400K = 0xFFFFB46B.toInt()
    private const val SUN_RED = 0xFFE0603A.toInt()
    private const val COOL_VENUS = 0xFF8C9BAD.toInt()
    private const val CAP_BLUE = 0xFFB8D4F0.toInt()
    private const val WARM_MARS = 0xFFD8925A.toInt()

    private fun p(stage: Future.Stage, atMs: Long): Float = Future.progress(stage, atMs)

    /**
     * A colour of the future's on this sky: dark on the blue one, where
     * the light ones were light on light and a finished swarm could not be
     * seen, and turned down at night as the planets are. Not so far down:
     * these are lines and motes, and the planets are discs.
     */
    private fun inked(theme: ClockTheme, byNight: Int, byDay: Int): Int = when {
        theme.dimmed -> OrreryDial.darkened(byNight, 0.45f)
        OrreryDial.isPale(theme.face) -> byDay
        else -> byNight
    }

    private fun gold(theme: ClockTheme): Int = inked(theme, SWARM_GOLD, SWARM_GOLD_BY_DAY)

    private fun collector(theme: ClockTheme): Int = inked(theme, COLLECTOR, COLLECTOR_BY_DAY)

    private fun mix(from: Int, to: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return Color.argb(
            255,
            (Color.red(from) + (Color.red(to) - Color.red(from)) * u).toInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * u).toInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * u).toInt()
        )
    }

    private fun at(cx: Float, cy: Float, radius: Float, longitudeDeg: Double): Pair<Float, Float> {
        val a = Math.toRadians(longitudeDeg)
        return (cx + (radius * cos(a)).toFloat()) to (cy - (radius * sin(a)).toFloat())
    }

    /** A swarm ring's radius, as a share of the dial: spread across the swarm, then gathered into its shell. */
    internal fun swarmRing(k: Int, matrioshka: Float): Float {
        val spread = SWARM_IN + (SWARM_OUT - SWARM_IN) * k / (SWARM_RINGS - 1)
        val shell = SHELLS[SHELL_OF[k]]
        val inShell = SHELL_OF.count { it == SHELL_OF[k] }
        val nth = (0 until k).count { SHELL_OF[it] == SHELL_OF[k] }
        val gathered = shell[0] + (shell[1] - shell[0]) * (if (inShell > 1) nth / (inShell - 1f) else 0.5f)
        return spread + (gathered - spread) * matrioshka
    }

    // ---------------------------------------------------------------- the Sun

    /**
     * How much of the Sun shows: the swarm takes the light it covers, and
     * never more than 85 % of it — the Sun is the way out of the sky and
     * has to be seen — and the shells take it to that least.
     */
    fun sunShows(atMs: Long): Float {
        val cover = maxOf(p(Future.Stage.MERCURY_TO_SWARM, atMs), p(Future.Stage.MATRIOSHKA, atMs))
        return 1f - 0.85f * cover
    }

    /** How big the Sun is drawn: lightened by a tenth of its mass, its disc 8 % smaller (R ∝ M^0.8). */
    fun sunSize(atMs: Long): Float = 1f - 0.08f * p(Future.Stage.STAR_LIFTING, atMs)

    /** The Sun's colour: 30 % of the way to a 5400 K orange, lightened. */
    fun sunColour(theme: ClockTheme, atMs: Long): Int =
        mix(OrreryDial.sunColour(theme), OrreryDial.byNight(ORANGE_5400K, theme), 0.3f * p(Future.Stage.STAR_LIFTING, atMs))

    /** And its glow, reddening as the swarm takes the visible light: Dyson's infrared, in the only colours a screen has. */
    fun haloColour(theme: ClockTheme, atMs: Long): Int =
        mix(sunColour(theme, atMs), OrreryDial.byNight(SUN_RED, theme), (1f - sunShows(atMs)) / 0.85f)

    // ------------------------------------------------------ under the Sun

    /** The belt, the swarm or its shells, and the mirror or the engine: drawn before the Sun and the planets. */
    fun drawUnder(canvas: Canvas, cx: Float, cy: Float, r: Float, theme: ClockTheme, atMs: Long, a: Float, zoom: Float) {
        val belt = p(Future.Stage.BELT_HABITATS, atMs)
        if (belt > 0f) drawBelt(canvas, cx, cy, r * zoom, theme, a, belt)
        val swarm = p(Future.Stage.MERCURY_TO_SWARM, atMs)
        if (swarm > 0f) drawSwarm(canvas, cx, cy, r * zoom, theme, atMs, a, swarm, p(Future.Stage.MATRIOSHKA, atMs))
        val mirror = p(Future.Stage.SHKADOV_MIRROR, atMs)
        val engine = p(Future.Stage.CAPLAN_ENGINE, atMs)
        if (mirror > 0f) drawMirror(canvas, cx, cy, r * zoom, theme, a * (1f - engine), mirror * (1f - engine))
        if (engine > 0f) drawEngine(canvas, cx, cy, r * zoom, theme, a, engine)
    }

    /**
     * The belt of habitats: forty-eight motes scattered about the ring at
     * first, settling into evenly spaced beads as it is built.
     */
    private fun drawBelt(canvas: Canvas, cx: Float, cy: Float, rz: Float, theme: ClockTheme, a: Float, p: Float) {
        fill.color = collector(theme)
        fill.alpha = (200 * a * minOf(1f, p * 2f)).toInt()
        val n = 48
        for (i in 0 until n) {
            // A scatter of its own for each mote, the same every frame.
            val h1 = ((i * 2654435761L) ushr 7 and 0xFFFF) / 65535f - 0.5f
            val h2 = ((i * 40503L + 12345L) * 2246822519L ushr 9 and 0xFFFF) / 65535f - 0.5f
            val lon = i * 360.0 / n + h1 * 9.0 * (1f - p)
            val radius = rz * (BELT + h2 * 0.04f * (1f - p))
            val (x, y) = at(cx, cy, radius, lon)
            canvas.drawCircle(x, y, rz * 0.0045f, fill)
        }
    }

    /**
     * The swarm: seven thin rings inside where Mercury was, appearing from
     * the inside out, each broken into collectors three dashes to two gaps
     * and turning at its own Kepler pace, the inner ones quicker — so that
     * it reads as a swarm and not a target. Gathered into three shells by
     * the last stage.
     */
    private fun drawSwarm(canvas: Canvas, cx: Float, cy: Float, rz: Float, theme: ClockTheme, atMs: Long, a: Float, p: Float, matrioshka: Float) {
        stroke.color = gold(theme)
        stroke.strokeWidth = rz * 0.004f
        for (k in 0 until SWARM_RINGS) {
            val shown = ((p - k.toFloat() / SWARM_RINGS) * SWARM_RINGS).coerceIn(0f, 1f)
            if (shown <= 0f) continue
            stroke.alpha = (170 * a * shown).toInt()
            val share = swarmRing(k, matrioshka)
            val radius = rz * share
            arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
            // A turn every forty days at the inside, slower outwards as
            // the period does, three halves of the radius.
            val period = 40.0 * Math.pow((share / SWARM_IN).toDouble(), 1.5) * 86_400_000.0
            val turn = ((atMs % period.toLong()) / period * 360.0).toFloat()
            val pieces = 24 + k * 6
            val step = 360f / pieces
            for (i in 0 until pieces) canvas.drawArc(arc, turn + i * step, step * 0.6f, false, stroke)
        }
    }

    /**
     * Shkadov's mirror: a bowl of seventy degrees turned to the Sun, where
     * Mercury was, towards the solar apex — the one thing on the dial that
     * goes round nothing.
     */
    private fun drawMirror(canvas: Canvas, cx: Float, cy: Float, rz: Float, theme: ClockTheme, a: Float, p: Float) {
        if (a <= 0f || p <= 0f) return
        stroke.color = collector(theme)
        stroke.alpha = (230 * a).toInt()
        stroke.strokeWidth = rz * 0.008f
        val radius = rz * APEX_RADIUS
        arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val open = 70f * p
        // Android's arcs run clockwise from the right; the dial's
        // longitudes run the other way.
        canvas.drawArc(arc, -Future.APEX_LONGITUDE.toFloat() - open / 2f, open, false, stroke)
    }

    /**
     * Caplan's engine: a mark where the mirror was, and its two jets — the
     * long one out, which pushes it, and the short one in, which keeps it
     * from falling into the Sun it pulls.
     */
    private fun drawEngine(canvas: Canvas, cx: Float, cy: Float, rz: Float, theme: ClockTheme, a: Float, p: Float) {
        val (x, y) = at(cx, cy, rz * APEX_RADIUS, Future.APEX_LONGITUDE)
        val (ox, oy) = at(cx, cy, rz * (APEX_RADIUS + 0.30f * p), Future.APEX_LONGITUDE)
        val (ix, iy) = at(cx, cy, rz * (APEX_RADIUS - 0.04f * p), Future.APEX_LONGITUDE)
        stroke.color = gold(theme)
        stroke.strokeWidth = rz * 0.006f
        stroke.alpha = (200 * a * p).toInt()
        canvas.drawLine(x, y, ox, oy, stroke)
        canvas.drawLine(x, y, ix, iy, stroke)
        fill.color = collector(theme)
        fill.alpha = (255 * a).toInt()
        canvas.drawCircle(x, y, rz * 0.012f, fill)
    }

    // ------------------------------------------------------- on the planets

    /** Mercury's size, as it is taken apart: shrinking as a volume does. */
    fun mercuryShare(atMs: Long): Float = Future.mercuryLeft(atMs)

    /** Mercury's ring fades as Mercury goes. */
    fun mercuryRing(atMs: Long): Float = 1f - p(Future.Stage.MERCURY_TO_SWARM, atMs)

    /** Mars warmed: a little warmer in colour, and never green — see [Future]. */
    fun marsColour(theme: ClockTheme, atMs: Long): Int =
        mix(OrreryDial.colourOf(Orrery.Body.MARS, theme), OrreryDial.onSky(WARM_MARS, theme), 0.35f * p(Future.Stage.MARS_WARMING, atMs))

    /** Venus cools from yellow to a blue-grey under its sunshade. */
    fun venusColour(theme: ClockTheme, atMs: Long): Int =
        mix(OrreryDial.colourOf(Orrery.Body.VENUS, theme), OrreryDial.onSky(COOL_VENUS, theme), p(Future.Stage.VENUS_SUNSHADE, atMs))

    /** Whatever stands on [body], drawn over it at ([x], [y]), [dot] across. */
    fun drawOn(
        canvas: Canvas, body: Orrery.Body, x: Float, y: Float, dot: Float,
        cx: Float, cy: Float, r: Float, theme: ClockTheme, atMs: Long, a: Float
    ) {
        when (body) {
            Orrery.Body.EARTH -> {
                // A ring round the Earth, closing as it is built.
                val ring = p(Future.Stage.ORBITAL_RING, atMs)
                if (ring > 0f) {
                    stroke.color = theme.numeral
                    stroke.alpha = (200 * a).toInt()
                    stroke.strokeWidth = dot * 0.18f
                    arc.set(x - dot * 1.6f, y - dot * 1.6f, x + dot * 1.6f, y + dot * 1.6f)
                    canvas.drawArc(arc, -90f, 360f * ring, false, stroke)
                }
            }
            Orrery.Body.VENUS -> {
                // A pale band of cloud cities across it.
                val clouds = p(Future.Stage.VENUS_CLOUDS, atMs)
                if (clouds > 0f) {
                    stroke.color = OrreryDial.byNight(Color.WHITE, theme)
                    stroke.alpha = (190 * a * clouds).toInt()
                    stroke.strokeWidth = dot * 0.3f
                    canvas.drawLine(x - dot * 0.8f, y, x + dot * 0.8f, y, stroke)
                }
                // And its sunshade: a short arc between it and the Sun, turning with it.
                val shade = p(Future.Stage.VENUS_SUNSHADE, atMs)
                if (shade > 0f) {
                    val toSun = Math.toDegrees(kotlin.math.atan2((y - cy).toDouble(), (cx - x).toDouble()))
                    stroke.color = collector(theme)
                    stroke.alpha = (220 * a * shade).toInt()
                    stroke.strokeWidth = dot * 0.25f
                    val reach = dot * 2.5f
                    arc.set(x - reach, y - reach, x + reach, y + reach)
                    canvas.drawArc(arc, (-toSun - 12.5).toFloat(), 25f, false, stroke)
                }
            }
            Orrery.Body.MARS -> {
                // Its caps, turning blue and shrinking as it is warmed; and never green.
                val warm = p(Future.Stage.MARS_WARMING, atMs)
                if (warm > 0f) {
                    fill.color = OrreryDial.byNight(mix(Color.WHITE, CAP_BLUE, warm), theme)
                    fill.alpha = (230 * a).toInt()
                    val cap = dot * (0.55f - 0.25f * warm)
                    canvas.drawCircle(x, y - dot * 0.75f, cap, fill)
                    canvas.drawCircle(x, y + dot * 0.75f, cap, fill)
                }
            }
            Orrery.Body.URANUS, Orrery.Body.NEPTUNE -> {
                // A halo of mines round each, gathering as it is built.
                val mines = p(Future.Stage.OUTER_MINING, atMs)
                if (mines > 0f) {
                    val n = if (body == Orrery.Body.URANUS) 5 else 7
                    val shown = kotlin.math.ceil(n * mines).toInt()
                    val turn = (atMs % 864_000_000L) / 864_000_000.0 * 360.0
                    fill.color = collector(theme)
                    fill.alpha = (220 * a).toInt()
                    for (i in 0 until shown) {
                        val (mx, my) = at(x, y, dot * 2.3f, turn + i * 360.0 / n)
                        canvas.drawCircle(mx, my, r * 0.004f, fill)
                    }
                }
            }
            else -> Unit
        }
    }

    /** O'Neill's habitats at the Earth–Moon L4 and L5: sixty degrees either side of the Moon on its ring. */
    fun drawLagrange(
        canvas: Canvas, earthX: Float, earthY: Float, moonRing: Float, moonDot: Float,
        theme: ClockTheme, moonLongitude: Double, atMs: Long, a: Float
    ) {
        val habitats = p(Future.Stage.LAGRANGE_HABITATS, atMs)
        if (habitats <= 0f) return
        fill.color = collector(theme)
        fill.alpha = (240 * a).toInt()
        for (side in intArrayOf(1, -1)) {
            val (x, y) = at(earthX, earthY, moonRing, moonLongitude + 60.0 * side)
            canvas.drawCircle(x, y, moonDot * 0.45f * habitats, fill)
        }
    }

    /** Where each L point stands, for the finger and the pulse. */
    fun lagrangePoints(earthX: Float, earthY: Float, moonRing: Float, moonLongitude: Double): List<Pair<Float, Float>> =
        listOf(at(earthX, earthY, moonRing, moonLongitude + 60.0), at(earthX, earthY, moonRing, moonLongitude - 60.0))

    // -------------------------------------------------- where a finger finds it

    /** Where a work is to be found on the glass: a point and how far a finger may be from it, or for a ring round the middle, a band. */
    class Spot(val stage: Future.Stage, val x: Float, val y: Float, val reach: Float, val band: ClosedFloatingPointRange<Float>? = null)

    /** Where each work begun is to be found. [place] says where the bodies are drawn, and [reachOf] how far round one a finger may be. */
    fun spots(
        cx: Float, cy: Float, r: Float, atMs: Long, zoom: Float,
        place: (Orrery.Body) -> Pair<Float, Float>, reachOf: (Orrery.Body) -> Float,
        earth: Pair<Float, Float>, moonRing: Float, moonLongitude: Double
    ): List<Spot> {
        val out = ArrayList<Spot>()
        val rz = r * zoom
        fun on(stage: Future.Stage, body: Orrery.Body) {
            if (p(stage, atMs) <= 0f) return
            val (x, y) = place(body)
            out += Spot(stage, x, y, reachOf(body))
        }
        on(Future.Stage.ORBITAL_RING, Orrery.Body.EARTH)
        if (p(Future.Stage.LAGRANGE_HABITATS, atMs) > 0f) {
            for ((x, y) in lagrangePoints(earth.first, earth.second, moonRing, moonLongitude)) {
                out += Spot(Future.Stage.LAGRANGE_HABITATS, x, y, r * 0.05f)
            }
        }
        on(Future.Stage.VENUS_CLOUDS, Orrery.Body.VENUS)
        on(Future.Stage.MARS_WARMING, Orrery.Body.MARS)
        on(Future.Stage.OUTER_MINING, Orrery.Body.URANUS)
        on(Future.Stage.OUTER_MINING, Orrery.Body.NEPTUNE)
        if (p(Future.Stage.BELT_HABITATS, atMs) > 0f) {
            val (x, y) = at(cx, cy, rz * BELT, 90.0)
            out += Spot(Future.Stage.BELT_HABITATS, x, y, 0f, rz * (BELT - 0.03f)..rz * (BELT + 0.03f))
        }
        on(Future.Stage.VENUS_SUNSHADE, Orrery.Body.VENUS)
        // The swarm and what the Sun becomes under it: outside the Sun's
        // own reach, which is the way out of the sky and stays it.
        for (stage in listOf(Future.Stage.MERCURY_TO_SWARM, Future.Stage.STAR_LIFTING, Future.Stage.MATRIOSHKA)) {
            if (p(stage, atMs) <= 0f) continue
            val outer = if (stage == Future.Stage.MATRIOSHKA) SHELLS[2][1] + 0.02f else SWARM_OUT + 0.02f
            val (x, y) = at(cx, cy, rz * swarmRing(SWARM_RINGS - 1, p(Future.Stage.MATRIOSHKA, atMs)), 90.0)
            out += Spot(stage, x, y, 0f, maxOf(r * SUN_REACH, rz * SWARM_IN)..rz * outer)
        }
        on(Future.Stage.EARTH_MOVED, Orrery.Body.EARTH)
        for (stage in listOf(Future.Stage.SHKADOV_MIRROR, Future.Stage.CAPLAN_ENGINE)) {
            if (p(stage, atMs) <= 0f) continue
            val (x, y) = at(cx, cy, rz * APEX_RADIUS, Future.APEX_LONGITUDE)
            out += Spot(stage, x, y, r * 0.06f)
        }
        return out
    }

    /** The Sun's own reach, as a share of the dial — see [ClockView.sunAt]. */
    const val SUN_REACH = 0.12f

    /** Which works a finger at ([x], [y]) is on, in the order they are built. */
    fun stagesAt(x: Float, y: Float, cx: Float, cy: Float, spots: List<Spot>): List<Future.Stage> =
        spots.filter { spot ->
            val band = spot.band
            if (band != null) hypot(x - cx, y - cy) in band else hypot(x - spot.x, y - spot.y) <= spot.reach
        }.map { it.stage }.distinct().sortedBy { it.ordinal }

    /**
     * A ring round each work begun and not yet told of, which breathes, once
     * every 1.6 s, and [restedMs] after the sky came to rest holds its
     * breath: three times out, and the fourth it stops a third of the way,
     * and stays.
     *
     * It breathed for as long as there was a work nobody had asked about,
     * and there may be a dozen of them nobody ever does: the whole sky drawn
     * again sixty times a second for as long as it was looked at. The
     * breathing is to be noticed by, on coming to rest; what is left after
     * says the same to whoever is looking and costs nothing — see
     * [breathes].
     */
    fun drawPulses(canvas: Canvas, r: Float, theme: ClockTheme, a: Float, spots: List<Spot>, unseen: Int, restedMs: Long) {
        val phase = (restedMs.coerceIn(0L, BREATHS_MS) % PULSE_MS) / PULSE_MS.toFloat()
        stroke.color = theme.numeral
        stroke.strokeWidth = r * 0.004f
        stroke.alpha = (150 * a * (1f - phase)).toInt()
        val drawn = HashSet<Future.Stage>()
        for (spot in spots) {
            if (unseen and (1 shl spot.stage.ordinal) == 0 || !drawn.add(spot.stage)) continue
            canvas.drawCircle(spot.x, spot.y, r * (0.035f + 0.03f * phase), stroke)
        }
    }

    /** Whether the rings are still moving, so long after the sky came to rest. */
    fun breathes(restedMs: Long): Boolean = restedMs < BREATHS_MS

    private const val PULSE_MS = 1600L
    private const val BREATHS_MS = 3 * PULSE_MS + PULSE_MS * 3 / 10

    /** The words for a stage: what it is, and who imagined it. */
    fun creditOf(stage: Future.Stage): Int = when (stage) {
        Future.Stage.ORBITAL_RING -> R.string.future_orbital_ring
        Future.Stage.LAGRANGE_HABITATS -> R.string.future_lagrange
        Future.Stage.VENUS_CLOUDS -> R.string.future_venus_clouds
        Future.Stage.MARS_WARMING -> R.string.future_mars
        Future.Stage.OUTER_MINING -> R.string.future_outer_mining
        Future.Stage.BELT_HABITATS -> R.string.future_belt
        Future.Stage.VENUS_SUNSHADE -> R.string.future_venus_shade
        Future.Stage.MERCURY_TO_SWARM -> R.string.future_swarm
        Future.Stage.EARTH_MOVED -> R.string.future_earth_moved
        Future.Stage.STAR_LIFTING -> R.string.future_star_lifting
        Future.Stage.SHKADOV_MIRROR -> R.string.future_shkadov
        Future.Stage.CAPLAN_ENGINE -> R.string.future_caplan
        Future.Stage.MATRIOSHKA -> R.string.future_matrioshka
    }
}
