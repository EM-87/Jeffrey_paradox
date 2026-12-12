package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The two drawn displays' bars as they are painted: smooth where the
 * drawing bends, at whatever weight the display is set to, and never
 * nearer each other than the drawing put them — nor than the glass can
 * show.
 *
 * Three things happen to a bar on its way from [Segments] to the glass.
 *
 * Its arcs come back. The Comet's file had arcs in it and they arrived
 * here as the vertices they were walked at, thirty and sixty degrees a
 * step round the tips and the floor's bulge, and joining those with
 * straight lines is what drew the facets and the wedge on the floor.
 * Through any three of them there is exactly one circle, and its tangent
 * at the middle one is `a/|a|² + b/|b|²` for the two chords `a` and `b`
 * meeting there — for points that were taken off an arc, that is the
 * arc's own tangent, uneven steps and all. Where two arcs of different
 * radius meet, the circles behind and ahead of the join are taken
 * instead; see [consensus]. Each chord then becomes the cubic that holds
 * an arc best, with its handles `c / 3cos²(α/2)` long for a chord `c`
 * leaving its tangents at `α`: exact to a ten-thousandth of the radius
 * for a quarter circle. The cuts — the straight slices that
 * divide one bar from the next — stay sharp, and so do Rome's bars, which
 * are straight metal with their corners taken off and were drawn that way.
 *
 * Its weight is an offset. Every point of the outline moves along its
 * own normal by the same distance, which is what a heavier pen does to a
 * stroke: the bar gets thicker and its shape does not change.
 *
 * And its daylight is kept. A heavier pen fills the gaps too, unless
 * something stops it, and on Rome's module — a fifth of a bar between
 * pieces — the heavy weight closed every one of them. So each point
 * stops where it would come nearer a neighbour than allowed. The rule
 * that does it is short, and it is exact rather than hopeful: if every
 * point `a` of a bar `A` keeps
 *
 *     dist(a, B₀) − s_A(a) ≥ g + μ
 *
 * from the drawing of every neighbour `B` — `s_A` being how far `a` has
 * moved out of `A`'s own drawing, negative going in — and `B` keeps the
 * same with `−μ`, then no point of either comes within `g` of the other,
 * whatever each of them did. (Add the two inequalities through the
 * triangle inequality and `μ` cancels.) `g` is the display's daylight —
 * the narrowest gap in its drawing, or the gap that pair has if it is
 * narrower still — and never less than [DAYLIGHT_PX] at the size being
 * drawn. So the drawing's daylight is never narrowed, two bars further
 * apart than that may come nearer as they thicken, which is what
 * thicker bars do, and the glass never gets less than it can show. `μ` says who gives way: where the end of
 * one bar faces the side of another, the end draws back and the side
 * keeps its whole growth, because an upright with a bite out of it where
 * a rail points at it is a worse display than a rail a little shorter.
 * Where two ends face, or two sides, they share.
 *
 * The shapes depend on the display, the weight and the size only, so they
 * are worked out once for each and kept.
 */
object SegmentGeometry {

    /**
     * The least daylight two bars keep on the glass, in pixels.
     *
     * Two antialiased edges closer than about two pixels share the pixel
     * between them, and a display whose bars share pixels is a picture of
     * a stroke. The panel's date upright is a hundred and fifteen pixels
     * tall, and Rome's fifth of a bar comes to 1.9 there.
     */
    const val DAYLIGHT_PX = 2.4f

    // How far a corner may stretch when its bar grows.
    private const val MITRE = 2.2f

    // The longest straight piece an outline is cut into, and the most a
    // piece of a curve turns, so that a cap on growth can vary along a
    // bar and the curve is a curve at any size a phone draws it.
    private const val STEP = 0.010f
    private const val TURN = 0.0524f

    // The rule is kept at the points of an outline, and between two of
    // them the straight piece can sag towards a neighbour's corner by a
    // hair. This much more room is asked for, so the pieces keep it too.
    private const val CHORD = 0.0004f

    // Pairs whose drawings are further apart than this cannot meet at
    // any weight there is.
    private const val REACH = 0.25f

    // The furthest any point is ever asked to move, in module heights:
    // the heavy weight's growth, the smoothing, and the room the
    // smallest panel needs, with some over.
    private const val FAR = 0.08f

    // How much of the way to the middle of the metal a point may be worn
    // back to make room. All of it would leave the bar a line with no
    // width there, and a display with a hole in a bar is worse than one
    // with a narrow gap.
    private const val WEAR = 0.9f

    /** One bar at the weight it was drawn, in module heights both ways. */
    class Base(
        val x: FloatArray,
        val y: FloatArray,
        // Which way each point goes as the bar grows: its outward normal,
        // or at a corner the bisector of the two.
        val vx: FloatArray,
        val vy: FloatArray,
        // How far along that a point goes for one unit of growth: one,
        // or at a corner the mitre, 1/cos of half the turn — capped, so a
        // sharp corner opening out does not run off to a spike. A point
        // so moved is further from its own drawing than the step, by the
        // mitre: see [spreads].
        val mitre: FloatArray,
        val convex: BooleanArray,
        // How far the edge moves for one unit of weight above the
        // drawing's.
        val growth: Float,
        // The bar's axis, for telling its ends from its sides.
        val ax: Float, val ay: Float, val bx: Float, val by: Float,
        val dot: Boolean
    ) {
        val n get() = x.size
        val minX = x.min()
        val maxX = x.max()
        val minY = y.min()
        val maxY = y.max()
    }

    private class Pair(val j: Int, val gap: Float, val mu: Int)

    private class Kit(val bases: List<Base?>, val pairs: List<List<Pair>>, val least: Float)

    private val kits = HashMap<Segments.Kind, Kit>()
    private val cache = object : LinkedHashMap<String, Array<FloatArray?>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Array<FloatArray?>>?) =
            size > 24
    }

    /** Every bar of [kind] at the weight it was drawn, smooth. */
    @Synchronized
    fun bases(kind: Segments.Kind): List<Base?> = kit(kind).bases

    /** The least gap between any two bars of [kind] in its drawing. */
    @Synchronized
    fun drawnDaylight(kind: Segments.Kind): Float = kit(kind).least

    /** The drawing's gap between bars [i] and [j] of [kind]. */
    @Synchronized
    fun drawnGap(kind: Segments.Kind, i: Int, j: Int): Float {
        val k = kit(kind)
        return k.pairs[i].firstOrNull { it.j == j }?.gap ?: REACH
    }

    /**
     * Every bar of [kind] as a closed outline, interleaved x and y in
     * module heights — x already multiplied out by the module's aspect —
     * at [weight] and keeping at least [daylight] module heights between
     * bars. Null for a bar with no shape.
     */
    @Synchronized
    fun shapes(kind: Segments.Kind, weight: Float, daylight: Float): Array<FloatArray?> {
        val kit = kit(kind)
        // Daylight below what the drawing already has everywhere changes
        // nothing, so it shares one entry. Above it, it goes up in steps of
        // a tenth, always rounding up — a little more room, never less —
        // so a pinch that sweeps the size passes through a handful of
        // shapes instead of making one a frame.
        val floor = if (daylight <= kit.least) 0f else {
            val steps = ceil(Math.log((daylight / kit.least).toDouble()) / Math.log(1.1)).toInt()
            kit.least * Math.pow(1.1, steps.toDouble()).toFloat()
        }
        val key = "${kind.ordinal}/${Math.round(weight * 1000f)}/${Math.round(floor * 1e5f)}"
        cache[key]?.let { return it }
        val made = make(kit, weight, floor)
        cache[key] = made
        return made
    }

    // ------------------------------------------------------- the drawing

    private fun kit(kind: Segments.Kind): Kit = kits.getOrPut(kind) {
        val ratio = Segments.aspect(kind)
        val bars = Segments.bars(kind)
        val bases = bars.map { baseOf(it, ratio, kind) }
        val pairs = List(bars.size) { ArrayList<Pair>() }
        var least = Float.MAX_VALUE
        for (i in bases.indices) for (j in i + 1 until bases.size) {
            val a = bases[i] ?: continue
            val b = bases[j] ?: continue
            if (a.minX - b.maxX > REACH || b.minX - a.maxX > REACH ||
                a.minY - b.maxY > REACH || b.minY - a.maxY > REACH
            ) continue
            val near = closest(a, b)
            if (near.d >= REACH) continue
            least = min(least, near.d)
            // Who gives way: the very tip of one bar pointing at the side
            // of another. Two bars running alongside each other near a
            // corner share, and so do two tips. A dot is all side.
            val tipA = !a.dot && along(a, near.ax, near.ay).let { it < 0.06f || it > 0.94f }
            val tipB = !b.dot && along(b, near.bx, near.by).let { it < 0.06f || it > 0.94f }
            val sideA = a.dot || along(a, near.ax, near.ay) in 0.15f..0.85f
            val sideB = b.dot || along(b, near.bx, near.by) in 0.15f..0.85f
            val mu = when {
                tipA && sideB -> 1
                tipB && sideA -> -1
                else -> 0
            }
            pairs[i] += Pair(j, near.d, mu)
            pairs[j] += Pair(i, near.d, -mu)
        }
        Kit(bases, pairs, if (least == Float.MAX_VALUE) 0f else least)
    }

    // How far along its own axis a point of bar [b] is, nought at one end
    // and one at the other.
    private fun along(b: Base, x: Float, y: Float): Float {
        val vx = b.bx - b.ax
        val vy = b.by - b.ay
        val len2 = vx * vx + vy * vy
        if (len2 < 1e-8f) return 0.5f
        return ((x - b.ax) * vx + (y - b.ay) * vy) / len2
    }

    private fun baseOf(bar: Segments.Bar, ratio: Float, kind: Segments.Kind): Base? {
        val ax = bar.x0 * ratio
        val bx = bar.x1 * ratio
        if (bar.dot && bar.radius > 0f) return circle(ax, bar.y0, bar.radius)
        val raw = bar.outline ?: return null
        var n = raw.size / 2
        // Some outlines close themselves by repeating their first vertex.
        if (n > 3 && raw[0] == raw[2 * n - 2] && raw[1] == raw[2 * n - 1]) n--
        val px = FloatArray(n) { raw[2 * it] * ratio }
        val py = FloatArray(n) { raw[2 * it + 1] }
        val dense = if (bar.curved) curve(px, py) else polygon(px, py)
        val growth = if (bar.curved) Segments.native(kind) / 2f
        else across(px, py, ax, bar.y0, bx, bar.y1) / 2f
        return finish(dense, growth, ax, bar.y0, bx, bar.y1, false)
    }

    private fun circle(cx: Float, cy: Float, r: Float): Base {
        val n = 96
        val d = Dense(n)
        for (i in 0 until n) {
            val a = 2.0 * Math.PI * i / n
            val tx = (-Math.sin(a)).toFloat()
            val ty = Math.cos(a).toFloat()
            d.add(cx + r * Math.cos(a).toFloat(), cy + r * Math.sin(a).toFloat(), tx, ty, tx, ty)
        }
        return finish(d, r, cx, cy, cx, cy, true)
    }

    // How wide a straight bar is across the middle of its axis.
    private fun across(px: FloatArray, py: FloatArray, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val mx = (ax + bx) / 2f
        val my = (ay + by) / 2f
        var nx = -(by - ay)
        var ny = bx - ax
        val l = hypot(nx, ny)
        if (l < 1e-6f) return 0f
        nx /= l
        ny /= l
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        val n = px.size
        for (i in 0 until n) {
            val x0 = px[i]; val y0 = py[i]
            val x1 = px[(i + 1) % n]; val y1 = py[(i + 1) % n]
            // Where the edge crosses the line through the middle along
            // the normal, as a distance along that normal.
            val ex = x1 - x0
            val ey = y1 - y0
            val den = ex * ny - ey * nx
            if (abs(den) < 1e-9f) continue
            val s = ((mx - x0) * ny - (my - y0) * nx) / den
            if (s < 0f || s > 1f) continue
            val t = (x0 + ex * s - mx) * nx + (y0 + ey * s - my) * ny
            lo = min(lo, t)
            hi = max(hi, t)
        }
        return if (hi > lo) hi - lo else 0f
    }

    // A dense outline being built: positions, and the tangent arriving at
    // and leaving each point — the same except at a corner.
    private class Dense(capacity: Int) {
        var x = FloatArray(capacity); var y = FloatArray(capacity)
        var ix = FloatArray(capacity); var iy = FloatArray(capacity)
        var ox = FloatArray(capacity); var oy = FloatArray(capacity)
        var size = 0
        fun add(px: Float, py: Float, inX: Float, inY: Float, outX: Float, outY: Float) {
            if (size == x.size) {
                val c = size * 2
                x = x.copyOf(c); y = y.copyOf(c); ix = ix.copyOf(c); iy = iy.copyOf(c)
                ox = ox.copyOf(c); oy = oy.copyOf(c)
            }
            x[size] = px; y[size] = py; ix[size] = inX; iy[size] = inY; ox[size] = outX; oy[size] = outY
            size++
        }
    }

    // Straight metal with its corners taken off: every vertex a corner,
    // every edge a line, cut into pieces so growth can vary along it.
    private fun polygon(px: FloatArray, py: FloatArray): Dense {
        val n = px.size
        val d = Dense(n * 8)
        for (i in 0 until n) {
            val j = (i + 1) % n
            val p = (i + n - 1) % n
            val ex = px[j] - px[i]
            val ey = py[j] - py[i]
            val l = hypot(ex, ey)
            val (inX, inY) = unit(px[i] - px[p], py[i] - py[p])
            val ux = ex / l
            val uy = ey / l
            d.add(px[i], py[i], inX, inY, ux, uy)
            val k = max(1, ceil(l / STEP).toInt())
            for (s in 1 until k) {
                val f = s.toFloat() / k
                d.add(px[i] + ex * f, py[i] + ey * f, ux, uy, ux, uy)
            }
        }
        return d
    }

    // The drawing's arcs, put back: see the class comment.
    private fun curve(px: FloatArray, py: FloatArray): Dense {
        val n = px.size
        val ex = FloatArray(n) { px[(it + 1) % n] - px[it] }
        val ey = FloatArray(n) { py[(it + 1) % n] - py[it] }
        val len = FloatArray(n) { hypot(ex[it], ey[it]) }
        fun prev(i: Int) = (i + n - 1) % n
        fun next(i: Int) = (i + 1) % n
        // A cut is a long, level edge: the slices between one bar and the
        // next on this display are all horizontal.
        val cut = BooleanArray(n) { len[it] >= 0.05f && abs(ey[it]) <= 0.1f * len[it] }
        val corner = BooleanArray(n) {
            val p = prev(it)
            val cross = ex[p] * ey[it] - ey[p] * ex[it]
            val dot = ex[p] * ex[it] + ey[p] * ey[it]
            val turn = abs(Math.atan2(cross.toDouble(), dot.toDouble()))
            turn >= Math.toRadians(50.0) && (cut[p] || cut[it])
        }
        // A straight edge: between two corners, or far longer than either
        // neighbour — the rail of a hook, the sides of a stadium — where a
        // circle through its ends and a short neighbour would bow it.
        val straight = BooleanArray(n) {
            (corner[it] && corner[next(it)]) ||
                len[it] >= 2.5f * max(len[prev(it)], len[next(it)])
        }
        val inX = FloatArray(n); val inY = FloatArray(n)
        val outX = FloatArray(n); val outY = FloatArray(n)
        for (i in 0 until n) {
            val p = prev(i)
            val q = next(i)
            if (corner[i]) {
                if (straight[p]) {
                    inX[i] = ex[p] / len[p]; inY[i] = ey[p] / len[p]
                } else {
                    // The circle through this corner and the two before
                    // it, met head on.
                    val (tx, ty) = endTangent(px, py, i, p, prev(p))
                    inX[i] = -tx; inY[i] = -ty
                }
                if (straight[i]) {
                    outX[i] = ex[i] / len[i]; outY[i] = ey[i] / len[i]
                } else {
                    val (tx, ty) = endTangent(px, py, i, q, next(q))
                    outX[i] = tx; outY[i] = ty
                }
            } else {
                val (tx, ty) = when {
                    straight[p] && straight[i] ->
                        unit(ex[p] / len[p] + ex[i] / len[i], ey[p] / len[p] + ey[i] / len[i])
                    straight[p] -> ex[p] / len[p] to ey[p] / len[p]
                    straight[i] -> ex[i] / len[i] to ey[i] / len[i]
                    else -> consensus(px, py, ex, ey, len, corner, straight, i)
                }
                inX[i] = tx; inY[i] = ty; outX[i] = tx; outY[i] = ty
            }
        }
        val d = Dense(n * 12)
        for (i in 0 until n) {
            val q = next(i)
            d.add(px[i], py[i], inX[i], inY[i], outX[i], outY[i])
            val l = len[i]
            val ux = ex[i] / l
            val uy = ey[i] / l
            if (straight[i]) {
                val k = max(1, ceil(l / STEP).toInt())
                for (s in 1 until k) {
                    val f = s.toFloat() / k
                    d.add(px[i] + ex[i] * f, py[i] + ey[i] * f, ux, uy, ux, uy)
                }
                continue
            }
            // The cubic that holds an arc: handles c / 3cos²(α/2).
            var h0 = l / (3f * halfCos2(outX[i] * ux + outY[i] * uy))
            var h1 = l / (3f * halfCos2(inX[q] * ux + inY[q] * uy))
            // And when the two ends leave the chord at different angles —
            // a curve tangent to a straight run at one end, say — the
            // handles are shared out so the curve still bends one way.
            // A cubic leaving its chord at a and arriving at b (small
            // angles, opposite sides) has curvature at its ends in
            // proportion to b·h1 − 2a·h0 and a·h0 − 2b·h1: both keep one
            // sign while a·h0 and b·h1 are within a factor of two of each
            // other, and they are made equal, which is the arc's own
            // balance.
            val s0 = ux * outY[i] - uy * outX[i]
            val s1 = ux * inY[q] - uy * inX[q]
            if (s0 * s1 < 0f) {
                val a0 = abs(s0)
                val a1 = abs(s1)
                val mean = (h0 + h1) / 2f
                h0 = (2f * mean * a1 / (a0 + a1)).coerceIn(0.05f * l, 0.66f * l)
                h1 = (2f * mean * a0 / (a0 + a1)).coerceIn(0.05f * l, 0.66f * l)
            }
            val b1x = px[i] + outX[i] * h0
            val b1y = py[i] + outY[i] * h0
            val b2x = px[q] - inX[q] * h1
            val b2y = py[q] - inY[q] * h1
            val swing = Math.acos((outX[i] * inX[q] + outY[i] * inY[q]).coerceIn(-1f, 1f).toDouble())
            val k = max(2, max(ceil(l / STEP).toInt(), ceil(swing / TURN).toInt()))
            for (s in 1 until k) {
                val t = s.toFloat() / k
                val u = 1f - t
                val x = u * u * u * px[i] + 3f * u * u * t * b1x + 3f * u * t * t * b2x + t * t * t * px[q]
                val y = u * u * u * py[i] + 3f * u * u * t * b1y + 3f * u * t * t * b2y + t * t * t * py[q]
                val dx = 3f * u * u * (b1x - px[i]) + 6f * u * t * (b2x - b1x) + 3f * t * t * (px[q] - b2x)
                val dy = 3f * u * u * (b1y - py[i]) + 6f * u * t * (b2y - b1y) + 3f * t * t * (py[q] - b2y)
                val (tx, ty) = unit(dx, dy)
                d.add(x, y, tx, ty, tx, ty)
            }
        }
        return d
    }

    // The tangent at a vertex of a walked curve.
    //
    // Three circles can be put through it: one through it and its two
    // neighbours, one through it and the two before, one through it and
    // the two after. Where the vertex is in the middle of an arc all three
    // are that arc and agree. Where it is the join between two arcs — a
    // long gentle one running into a tight cap, on edges a seventh as
    // long — the middle circle is neither of them and leans the long arc
    // into a wave; but the two arcs meet smoothly, so the circle behind
    // and the circle ahead still agree with each other. Next to a join,
    // the middle one agrees with whichever of the other two stays on its
    // own arc. So the two of the three that agree best are the tangent.
    private fun consensus(
        px: FloatArray, py: FloatArray, ex: FloatArray, ey: FloatArray, len: FloatArray,
        corner: BooleanArray, straight: BooleanArray, i: Int
    ): kotlin.Pair<Float, Float> {
        val n = px.size
        val p = (i + n - 1) % n
        val q = (i + 1) % n
        val tx = FloatArray(3)
        val ty = FloatArray(3)
        var c = 0
        val (mx, my) = unit(
            ex[p] / (len[p] * len[p]) + ex[i] / (len[i] * len[i]),
            ey[p] / (len[p] * len[p]) + ey[i] / (len[i] * len[i])
        )
        tx[c] = mx; ty[c] = my; c++
        val pp = (p + n - 1) % n
        if (!corner[p] && !straight[pp]) {
            val (bx, by) = endTangent(px, py, i, p, pp)
            tx[c] = -bx; ty[c] = -by; c++
        }
        if (!corner[q] && !straight[q]) {
            val (fx, fy) = endTangent(px, py, i, q, (q + 1) % n)
            tx[c] = fx; ty[c] = fy; c++
        }
        if (c == 1) return mx to my
        var best = -2f
        var a = 0
        var b = 1
        for (u in 0 until c) for (v in u + 1 until c) {
            val agree = tx[u] * tx[v] + ty[u] * ty[v]
            if (agree > best) { best = agree; a = u; b = v }
        }
        return unit(tx[a] + tx[b], ty[a] + ty[b])
    }

    // cos²(α/2) out of cos α, kept off zero: a handle may not be more
    // than two thirds of its chord.
    private fun halfCos2(cosA: Float): Float = max((1f + cosA) / 2f, 0.5f)

    // The tangent at vertex [a] of the circle through [a], [b] and [c],
    // pointing towards [b]: u/|u|² − v/|v|² for u = b − a and v = c − a.
    private fun endTangent(px: FloatArray, py: FloatArray, a: Int, b: Int, c: Int): kotlin.Pair<Float, Float> {
        val ux = px[b] - px[a]; val uy = py[b] - py[a]
        val vx = px[c] - px[a]; val vy = py[c] - py[a]
        val u2 = ux * ux + uy * uy
        val v2 = vx * vx + vy * vy
        if (u2 < 1e-12f) return 1f to 0f
        if (v2 < 1e-12f) return unit(ux, uy)
        return unit(ux / u2 - vx / v2, uy / u2 - vy / v2)
    }

    private fun unit(x: Float, y: Float): kotlin.Pair<Float, Float> {
        val l = hypot(x, y)
        return if (l < 1e-12f) 1f to 0f else x / l to y / l
    }

    private fun finish(
        d: Dense, growth: Float, ax: Float, ay: Float, bx: Float, by: Float, dot: Boolean
    ): Base {
        val n = d.size
        val x = d.x.copyOf(n)
        val y = d.y.copyOf(n)
        var twice = 0f
        for (i in 0 until n) {
            val j = (i + 1) % n
            twice += x[i] * y[j] - x[j] * y[i]
        }
        // Which side is out, from the winding.
        val side = if (twice > 0f) 1f else -1f
        val vx = FloatArray(n); val vy = FloatArray(n)
        val mitre = FloatArray(n)
        val convex = BooleanArray(n)
        for (i in 0 until n) {
            val nix = d.iy[i] * side; val niy = -d.ix[i] * side
            val nox = d.oy[i] * side; val noy = -d.ox[i] * side
            var bx2 = nix + nox
            var by2 = niy + noy
            val l = hypot(bx2, by2)
            if (l < 1e-6f) {
                bx2 = nox; by2 = noy
            } else {
                bx2 /= l; by2 /= l
            }
            val cos = (bx2 * nox + by2 * noy).coerceAtLeast(0.05f)
            val turn = d.ix[i] * d.oy[i] - d.iy[i] * d.ox[i]
            convex[i] = turn * side > 1e-6f
            vx[i] = bx2
            vy[i] = by2
            mitre[i] = min(1f / cos, MITRE)
        }
        return Base(x, y, vx, vy, mitre, convex, growth, ax, ay, bx, by, dot)
    }

    // Whether point [k] stepped by [t] is still exactly as far from its
    // own outline as the step says. Going in, that holds until the middle
    // of the metal; going out, until the mouth of a hollow. Past there a
    // point moved along its own normal has folded over another part of
    // its bar's offset, and the fold is ink where there should be none.
    private fun holds(a: Base, k: Int, t: Float): Boolean {
        if (abs(t) < 1e-7f) return true
        val m = a.mitre[k]
        val px = a.x[k] + a.vx[k] * m * t
        val py = a.y[k] + a.vy[k] * m * t
        val want = if (spreads(a, k, t)) m * abs(t) else abs(t)
        return edgeDistance(a.x, a.y, px, py) >= want * 0.999f - 1e-6f
    }

    // How far point [k] can step towards [t] before it stops holding,
    // by halving: for the rare bar so thin it has to be clamped.
    private fun reachable(a: Base, k: Int, t: Float): Float {
        if (holds(a, k, t)) return t
        var lo = 0f
        var hi = t
        repeat(14) {
            val m = (lo + hi) / 2f
            if (holds(a, k, m)) lo = m else hi = m
        }
        return lo
    }

    // How far a point is from an outline, inside or out.
    private fun edgeDistance(x: FloatArray, y: FloatArray, px: Float, py: Float): Float {
        var best = Float.MAX_VALUE
        val n = x.size
        for (k in 0 until n) {
            val k2 = if (k + 1 == n) 0 else k + 1
            val ex = x[k2] - x[k]
            val ey = y[k2] - y[k]
            val l2 = ex * ex + ey * ey
            var t = if (l2 < 1e-14f) 0f else ((px - x[k]) * ex + (py - y[k]) * ey) / l2
            t = t.coerceIn(0f, 1f)
            val dx = px - x[k] - ex * t
            val dy = py - y[k] - ey * t
            val d = dx * dx + dy * dy
            if (d < best) best = d
        }
        return kotlin.math.sqrt(best)
    }

    // Whether a step [t] at point [k] opens its corner out rather than
    // closing it up — and so leaves the point further from its own
    // drawing than the step, by the mitre.
    private fun spreads(b: Base, k: Int, t: Float) = if (b.convex[k]) t > 0f else t < 0f

    // ------------------------------------------------------- distances

    private class Near(val d: Float, val ax: Float, val ay: Float, val bx: Float, val by: Float)

    private fun closest(a: Base, b: Base): Near {
        var best = Float.MAX_VALUE
        var ax = 0f; var ay = 0f; var bx = 0f; var by = 0f
        for (i in 0 until a.n) {
            val (d, qx, qy) = nearestOn(b, a.x[i], a.y[i])
            if (d < best) { best = d; ax = a.x[i]; ay = a.y[i]; bx = qx; by = qy }
        }
        for (i in 0 until b.n) {
            val (d, qx, qy) = nearestOn(a, b.x[i], b.y[i])
            if (d < best) { best = d; bx = b.x[i]; by = b.y[i]; ax = qx; ay = qy }
        }
        if (inside(b, a.x[0], a.y[0]) || inside(a, b.x[0], b.y[0])) best = 0f
        return Near(best, ax, ay, bx, by)
    }

    private fun nearestOn(b: Base, px: Float, py: Float): Triple<Float, Float, Float> {
        var best = Float.MAX_VALUE
        var qx = 0f; var qy = 0f
        val n = b.n
        for (k in 0 until n) {
            val k2 = if (k + 1 == n) 0 else k + 1
            val x0 = b.x[k]; val y0 = b.y[k]
            val ex = b.x[k2] - x0
            val ey = b.y[k2] - y0
            val l2 = ex * ex + ey * ey
            var t = if (l2 < 1e-14f) 0f else ((px - x0) * ex + (py - y0) * ey) / l2
            t = t.coerceIn(0f, 1f)
            val cx = x0 + ex * t
            val cy = y0 + ey * t
            val d = (px - cx) * (px - cx) + (py - cy) * (py - cy)
            if (d < best) { best = d; qx = cx; qy = cy }
        }
        return Triple(kotlin.math.sqrt(best), qx, qy)
    }

    // How far a point is from bar [b]'s drawing: nought inside it.
    private fun distance(b: Base, px: Float, py: Float): Float {
        if (px < b.minX - 1f || px > b.maxX + 1f) return Float.MAX_VALUE
        if (inside(b, px, py)) return 0f
        var best = Float.MAX_VALUE
        val n = b.n
        for (k in 0 until n) {
            val k2 = if (k + 1 == n) 0 else k + 1
            val x0 = b.x[k]; val y0 = b.y[k]
            val ex = b.x[k2] - x0
            val ey = b.y[k2] - y0
            val l2 = ex * ex + ey * ey
            var t = if (l2 < 1e-14f) 0f else ((px - x0) * ex + (py - y0) * ey) / l2
            t = t.coerceIn(0f, 1f)
            val dx = px - x0 - ex * t
            val dy = py - y0 - ey * t
            val d = dx * dx + dy * dy
            if (d < best) best = d
        }
        return kotlin.math.sqrt(best)
    }

    private fun inside(b: Base, px: Float, py: Float): Boolean {
        if (px < b.minX || px > b.maxX || py < b.minY || py > b.maxY) return false
        var c = false
        val n = b.n
        var j = n - 1
        for (i in 0 until n) {
            val yi = b.y[i]; val yj = b.y[j]
            if ((yi > py) != (yj > py)) {
                val xc = (b.x[j] - b.x[i]) * (py - yi) / (yj - yi) + b.x[i]
                if (px < xc) c = !c
            }
            j = i
        }
        return c
    }

    // ------------------------------------------------------- the shapes

    private fun make(kit: Kit, weight: Float, floor: Float): Array<FloatArray?> {
        val grow = FloatArray(kit.bases.size) { (kit.bases[it]?.growth ?: 0f) * (weight - 1f) }
        // The drawing itself needs no margin for its chords: it is the
        // drawing. Only outlines that move do.
        val chord = if (weight > 1f || floor > 0f) CHORD else 0f
        return Array(kit.bases.size) { i ->
            val a = kit.bases[i] ?: return@Array null
            val d = grow[i]
            // At the drawing's own weight nothing is smoothed, so a bar
            // that needs no room is its drawing to the last digit.
            val soft = 0.6f * abs(d)
            val near = kit.pairs[i]
            val step = FloatArray(a.n)
            for (k in 0 until a.n) {
                fun reach(t: Float) = t * a.mitre[k]
                // Moved out of its own drawing by how much, for a step t.
                fun moved(t: Float) = if (spreads(a, k, t)) reach(t) else t
                fun room(t: Float): Float {
                    // The least slack over every neighbour, at step t.
                    var least = Float.MAX_VALUE
                    val x = a.x[k] + a.vx[k] * reach(t)
                    val y = a.y[k] + a.vy[k] * reach(t)
                    val self = moved(t)
                    for (p in near) {
                        val b = kit.bases[p.j]!!
                        val need = max(min(p.gap, kit.least), floor) + chord +
                            2f * max(max(d, grow[p.j]), 0f) * p.mu + self
                        // Further from the neighbour's box than it needs
                        // to be from the neighbour: nothing to measure.
                        val bx = max(max(b.minX - x, x - b.maxX), 0f)
                        val by = max(max(b.minY - y, y - b.maxY), 0f)
                        if (bx * bx + by * by > need * need && need > 0f) continue
                        val slack = distance(b, x, y) - need
                        if (slack < least) least = slack
                    }
                    return least
                }
                var t = d
                if (near.isNotEmpty() && room(t + soft) < 0f) {
                    // The furthest this point may go, then a smooth
                    // minimum with what it wanted, so where a cap takes
                    // over the edge bends into it rather than kinking.
                    val cap = if (room(-FAR) < 0f) {
                        -FAR
                    } else {
                        var g0 = -FAR
                        var g1 = t + soft
                        repeat(16) {
                            val m = (g0 + g1) / 2f
                            if (room(m) >= 0f) g0 = m else g1 = m
                        }
                        g0
                    }
                    t = if (soft > 0f) smoothMin(d, cap, soft) else min(d, cap)
                }
                step[k] = t
            }
            // What is left once the folds are cut away. A point that went
            // further than its own offset holds is inside a fold — past
            // the middle of the metal, or across the mouth of a hollow —
            // and is dropped, and the points either side of the fold join
            // up across it: along the offset edges themselves, which is
            // where the fold began, so the join is the offset's own corner.
            val keep = BooleanArray(a.n) { holds(a, it, step[it]) }
            val kept = keep.count { it }
            val clamp = kept < max(3, a.n / 4)
            val out = FloatArray((if (clamp) a.n else kept) * 2)
            var o = 0
            for (k in 0 until a.n) {
                // A bar so thin that most of it would fold is clamped
                // instead: worn back towards its middle and no further.
                val t = if (clamp) WEAR * reachable(a, k, step[k]) else step[k]
                if (!clamp && !keep[k]) continue
                val r = t * a.mitre[k]
                out[o++] = a.x[k] + a.vx[k] * r
                out[o++] = a.y[k] + a.vy[k] * r
            }
            out
        }
    }

    // A minimum without a corner in it, never above either argument.
    private fun smoothMin(a: Float, b: Float, k: Float): Float {
        val h = max(k - abs(a - b), 0f) / k
        return min(a, b) - h * h * k / 4f
    }
}
