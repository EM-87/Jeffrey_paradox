package com.em87.weirdclock

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The loose pieces lying on a dial, and the physics that pushes them about.
 *
 * Knock a clock hard enough and its hands come off, its numerals shake
 * loose and the whole lot piles up at the bottom of the case under real
 * gravity. That is a rigid-body simulation living inside a custom View,
 * which is a lot of arithmetic to have in the same file as the thing that
 * draws a minute hand — and every bug this file has ever had came from one
 * of those two jobs quietly reaching into the other.
 *
 * What lives here is everything a piece does once it has fallen: gravity,
 * the case walls, pieces and the hands still up bouncing and leaning on each
 * other, and going to sleep when they have stopped. What does *not* live here is anything that
 * needs to know what a clock looks like — which pieces exist, where they
 * start, where they belong when you put them back, and how to draw them.
 * The dial keeps all of that and hands this class the one thing the
 * physics genuinely needs: where its walls are.
 */
internal class DialDebris(private val dial: Case) {

    /** The case the pieces rattle around inside. */
    interface Case {
        val caseWidth: Int
        val caseHeight: Int

        /** Distance from the centre to the wall at [angleDeg]. */
        fun wallAt(angleDeg: Float): Float
    }

    enum class Kind { HAND, FAST_HAND, NUMERAL, MOON, DATE, PLANET }

    class Body(
        val kind: Kind,
        val hand: ClockView.Hand?,
        val numeralHour: Int,
        val label: String,
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var angleDeg: Float,
        var angVel: Float,
        var halfLen: Float,
        var strokeWidth: Float,
        var textSize: Float,
        /**
         * For the sky token: the hour of the day it was showing when it
         * came off, and the instant it came off.
         *
         * A piece that has fallen off the dial has stopped being told the
         * time — it is a bead of glass on the floor of the case. Without
         * these it was redrawn every frame from the live clock, which is
         * why the sun could set while it lay there.
         */
        val frozenTimeOfDayMs: Long = 0L,
        val frozenWallMs: Long = 0L,
        /**
         * For a planet: the colour it was drawn in.
         *
         * A planet on the floor of the case is no longer a function of the
         * date, so it cannot be asked what colour it is — it has to bring
         * the colour with it.
         */
        val colour: Int = 0,
        /**
         * For a planet: which one.
         *
         * Without it, putting one back took whichever planet's orbit
         * happened to be nearest the spot it was dropped on out of the
         * fallen list — so carrying Neptune to the middle put Mercury back
         * and left Neptune in the case for ever.
         */
        val planet: Orrery.Body? = null
    ) {
        /** Lying still. */
        var asleep = false
            internal set

        /** For how long it has been hardly anywhere but here, in seconds; and whether it touched anything in the last step. */
        internal var stillFor = 0f
        internal var stillX = Float.NaN
        internal var stillY = 0f
        internal var stillAngle = 0f
        internal var touched = false
    }

    val bodies = ArrayList<Body>()

    /** The piece currently under a finger, which gravity does not touch. */
    var carried: Body? = null
        set(value) {
            if (field === value) return
            field = value
            // Whatever lay on it has nothing under it now.
            wakeAll()
            carriedX = Float.NaN
        }
    private var carriedX = 0f
    private var carriedY = 0f
    private var carriedVx = 0f
    private var carriedVy = 0f

    /** Live gravity vector in view coordinates (px/s²), from the sensor. */
    var gravityX = 0f
        private set
    var gravityY = BASE_GRAVITY
        private set

    /** What it was when the pieces were last stirred by it. */
    private var stirredX = 0f
    private var stirredY = BASE_GRAVITY

    /**
     * Whether anything lying here is moving, or could be about to. A heap
     * that has come to rest has not to be gone over, nor the dial drawn for
     * it sixty times a second.
     */
    val astir: Boolean get() = carried != null || bodies.any { !it.asleep }

    /**
     * Which way is down now, in view coordinates and px/s². Whether that has
     * stirred a heap that was lying still: a hand is never still, and pieces
     * that lie there do not feel three degrees of it.
     */
    fun pull(x: Float, y: Float): Boolean {
        gravityX = x
        gravityY = y
        if (hypot(x - stirredX, y - stirredY) < BASE_GRAVITY * STIRS) return false
        stirredX = x
        stirredY = y
        val lay = bodies.any { it.asleep }
        wakeAll()
        return lay
    }

    private fun wakeAll() {
        for (b in bodies) wake(b)
    }

    private fun wake(b: Body) {
        b.asleep = false
        b.stillFor = 0f
    }

    /** Everything goes back where it came from, hands included. */
    fun clear() {
        bodies.clear()
        carried = null
    }

    // -------------------------------------------------------- what shape a piece is

    /**
     * A piece is a stick with round ends: this far from its middle to where
     * the ends are round about, and [thickOf] as thick. A bead, the Moon's or
     * a planet, is an end and no stick.
     */
    private fun stickOf(b: Body): Float = when (b.kind) {
        Kind.MOON, Kind.PLANET -> 0f
        Kind.NUMERAL, Kind.DATE -> max(0f, b.halfLen - thickOf(b))
        else -> b.halfLen
    }

    private fun thickOf(b: Body): Float = max(
        when (b.kind) {
            Kind.NUMERAL, Kind.DATE -> b.textSize * 0.35f
            Kind.MOON, Kind.PLANET -> b.halfLen
            else -> b.strokeWidth * 0.5f
        },
        2f
    )

    /** Which way a stick lies. A numeral's is along what it says, which is drawn across its angle. */
    private fun lieOf(b: Body): Double = Math.toRadians(if (b.kind == Kind.NUMERAL) b.angleDeg + 90.0 else b.angleDeg.toDouble())

    // ------------------------------------------------------------- what is still up

    /** A hand still on the axis, with how fast its two ends are going: see [bar]. */
    private class Bar {
        var x1 = 0f; var y1 = 0f; var x2 = 0f; var y2 = 0f
        var halfWidth = 0f
        var vx1 = 0f; var vy1 = 0f; var vx2 = 0f; var vy2 = 0f
        var there = false
        var was = false
    }

    private val bars = Array(BARS) { Bar() }

    /** The dial says which of its hands are still on the axis before each step: from here on, none, until it does. */
    fun noBars() {
        for (b in bars) {
            b.was = b.there
            b.there = false
        }
    }

    /**
     * The [n]th hand is up, from ([x1], [y1]) to ([x2], [y2]), [dt] after it
     * was last said to be. What lies in its way is swept along by it, and
     * what it comes to lie on, it lies on.
     */
    fun bar(n: Int, x1: Float, y1: Float, x2: Float, y2: Float, halfWidth: Float, dt: Float) {
        val b = bars.getOrNull(n) ?: return
        fun pace(now: Float, before: Float) = if (b.was && dt > 0f) ((now - before) / dt).coerceIn(-SWEPT, SWEPT) else 0f
        b.vx1 = pace(x1, b.x1); b.vy1 = pace(y1, b.y1)
        b.vx2 = pace(x2, b.x2); b.vy2 = pace(y2, b.y2)
        b.x1 = x1; b.y1 = y1; b.x2 = x2; b.y2 = y2
        b.halfWidth = halfWidth
        b.there = true
    }

    // ---------------------------------------------------------------- what touches what

    /**
     * One piece touching the case, a hand or another piece, at a point.
     *
     * What passes between them there is a push, and a push off the middle of
     * a thing turns it as well as moving it: by how much is worked out, from
     * how long it is and where it was touched. It used to be drawn by lot,
     * at every touch, and lying on the floor of the case is touching it.
     */
    private class Touch {
        lateinit var a: Body
        var b: Body? = null

        /** Which end of [a] it is, and of what: the same one from a step to the next. */
        var which = 0

        /** From the middle of each to where they touch, which way [a] is pushed, and how far they are into each other. */
        var ax = 0f; var ay = 0f; var bx = 0f; var by = 0f
        var nx = 0f; var ny = 0f
        var deep = 0f

        /** Whether what it touches is a hand still up; and how fast what it touches is going there, if that is no piece. */
        var up = false
        var vx = 0f; var vy = 0f

        /** How much it takes to part them, and to stop them sliding; and at what pace they part. */
        var heft = 0f; var grip = 0f
        var parts = 0f

        /** What has passed between them so far in this step: out, and along. */
        var push = 0f; var rub = 0f
    }

    private var touches = ArrayList<Touch>()
    private var touching = 0

    /** And those of the step before: what held a heap up then is what holds it up now, give or take. */
    private var before = ArrayList<Touch>()
    private var touched = 0
    private var stepWas = 0f

    /** How easily a piece is moved, and turned: not at all while it is held, or lies still. */
    private fun ease(b: Body?): Float =
        if (b == null || b === carried || b.asleep) 0f else 1f / (thickOf(b) * (stickOf(b) + thickOf(b)))

    private fun turns(b: Body?): Float {
        if (b == null || b === carried || b.asleep) return 0f
        val l = stickOf(b)
        val t = thickOf(b)
        return ease(b) / (l * l / 3f + t * t / 2f)
    }

    private fun velX(b: Body): Float = if (b === carried) carriedVx else b.vx
    private fun velY(b: Body): Float = if (b === carried) carriedVy else b.vy
    private fun spin(b: Body): Float = if (b === carried) 0f else b.angVel * RAD

    private fun touch(a: Body, b: Body?, which: Int, px: Float, py: Float, nx: Float, ny: Float, deep: Float): Touch {
        if (touching == touches.size) touches.add(Touch())
        return touches[touching++].also {
            it.a = a
            it.b = b
            it.which = which
            it.ax = px - a.x; it.ay = py - a.y
            it.bx = if (b != null) px - b.x else 0f
            it.by = if (b != null) py - b.y else 0f
            it.nx = nx; it.ny = ny
            it.deep = deep
            it.up = false
            it.vx = 0f; it.vy = 0f
            it.push = 0f; it.rub = 0f
        }
    }

    private fun findTouches() {
        val were = touches
        touches = before
        before = were
        touched = touching
        touching = 0
        val cx = dial.caseWidth / 2f
        val cy = dial.caseHeight / 2f
        for ((i, a) in bodies.withIndex()) {
            val l = stickOf(a)
            val lie = lieOf(a)
            val dx = sin(lie).toFloat() * l
            val dy = -cos(lie).toFloat() * l
            for (side in END_SIDES) {
                if (l == 0f && side < 0f) break
                val ex = a.x + dx * side
                val ey = a.y + dy * side
                val end = if (side < 0f) 0 else 1
                if (a !== carried) atTheWall(a, end, ex, ey, cx, cy)
                for (j in bodies.indices) {
                    if (j == i) continue
                    val b = bodies[j]
                    // Two beads are one touch, and a bead's middle is the end of it for whatever stick it is on.
                    if (l == 0f && stickOf(b) == 0f && j < i) continue
                    if (l > 0f && stickOf(b) == 0f) continue
                    if (a.asleep && b.asleep) continue
                    onAStick(a, b, end, ex, ey)
                }
                for ((n, bar) in bars.withIndex()) if (bar.there) onABar(a, bar, end + 2 * n + 2, ex, ey)
            }
        }
    }

    /**
     * An end of [a] at the wall of the case. The wall's own slope is worked
     * out from where it is a little to either side: on a flat side of a case
     * that has them, a push towards the middle of the dial is not a push
     * away from the side, and what lay there was rolled to its middle.
     */
    private fun atTheWall(a: Body, end: Int, ex: Float, ey: Float, cx: Float, cy: Float) {
        val d = hypot(ex - cx, ey - cy)
        if (d < 1f) return
        val angle = Math.toDegrees(atan2((ex - cx).toDouble(), -(ey - cy).toDouble())).toFloat()
        val wall = dial.wallAt(angle) * INSIDE
        val thick = thickOf(a)
        if (d + 2f * thick + CLOSE < wall * 0.7f) return
        val rise = (dial.wallAt(angle + 1f) - dial.wallAt(angle - 1f)) * INSIDE / (2f * RAD)
        val long = hypot(wall, rise)
        val ux = (ex - cx) / d
        val uy = (ey - cy) / d
        // Out of the case: along the way out from the middle, leaning back by how much the wall goes away.
        val ox = (wall * ux + rise * uy) / long
        val oy = (wall * uy - rise * ux) / long
        val deep = (d - wall) * wall / long + thick
        if (deep > -CLOSE) touch(a, null, end, ex + ox * thick, ey + oy * thick, -ox, -oy, deep)
    }

    /** An end of [a], at ([ex], [ey]), on the stick of [b]. */
    private fun onAStick(a: Body, b: Body, end: Int, ex: Float, ey: Float) {
        val l = stickOf(b)
        val lie = lieOf(b)
        val dx = sin(lie).toFloat()
        val dy = -cos(lie).toFloat()
        val along = ((ex - b.x) * dx + (ey - b.y) * dy).coerceIn(-l, l)
        val qx = b.x + dx * along
        val qy = b.y + dy * along
        val near = thickOf(a) + thickOf(b)
        val d = hypot(ex - qx, ey - qy)
        if (d > near + CLOSE) return
        // Right on it, there is no saying which side it came from.
        val nx = if (d > 0.01f) (ex - qx) / d else -dy
        val ny = if (d > 0.01f) (ey - qy) / d else dx
        touch(a, b, end, qx + nx * thickOf(b), qy + ny * thickOf(b), nx, ny, near - d)
    }

    /** And on a hand that is still up. */
    private fun onABar(a: Body, bar: Bar, which: Int, ex: Float, ey: Float) {
        val dx = bar.x2 - bar.x1
        val dy = bar.y2 - bar.y1
        val long = dx * dx + dy * dy
        if (long <= 0f || a === carried) return
        val t = (((ex - bar.x1) * dx + (ey - bar.y1) * dy) / long).coerceIn(0f, 1f)
        val qx = bar.x1 + t * dx
        val qy = bar.y1 + t * dy
        val near = thickOf(a) + bar.halfWidth + 1f
        val d = hypot(ex - qx, ey - qy)
        if (d > near + CLOSE) return
        val len = hypot(dx, dy)
        val nx = if (d > 0.01f) (ex - qx) / d else -dy / len
        val ny = if (d > 0.01f) (ey - qy) / d else dx / len
        touch(a, null, which, qx + nx * bar.halfWidth, qy + ny * bar.halfWidth, nx, ny, near - d).also {
            it.up = true
            it.vx = bar.vx1 + (bar.vx2 - bar.vx1) * t
            it.vy = bar.vy1 + (bar.vy2 - bar.vy1) * t
        }
    }

    // --------------------------------------------------------------------- the steps

    /** Goes on by [dt] seconds: down, and off whatever is in the way. */
    fun advance(dt: Float) {
        carried?.let {
            carriedVx = if (carriedX.isNaN()) 0f else ((it.x - carriedX) / dt).coerceIn(-SWEPT, SWEPT)
            carriedVy = if (carriedX.isNaN()) 0f else ((it.y - carriedY) / dt).coerceIn(-SWEPT, SWEPT)
            carriedX = it.x
            carriedY = it.y
        }
        val steps = ceil(dt / STEP).toInt()
        repeat(steps) { step(dt / steps) }
        settle(dt)
    }

    private fun step(h: Float) {
        for (b in bodies) {
            if (b === carried || b.asleep) continue
            // No piece goes further than its own half length in a step: it
            // would be through its neighbour and out of the other side.
            val most = max(b.halfLen, 20f) / h
            val speed = hypot(b.vx, b.vy)
            if (speed > most) {
                b.vx *= most / speed
                b.vy *= most / speed
            }
            b.vx += gravityX * h
            b.vy += gravityY * h
        }
        findTouches()
        // Who is awake first, and what it takes to part them after: a piece
        // that woke in between weighed nothing for some of them.
        for (n in 0 until touching) rouse(touches[n])
        for (n in 0 until touching) ready(touches[n], h)
        for (n in 0 until touching) carryOver(touches[n], h)
        stepWas = h
        repeat(GOES) { for (n in 0 until touching) press(touches[n]) }
        for (b in bodies) {
            if (b === carried || b.asleep) continue
            scrape(b, h)
            b.x += b.vx * h
            b.y += b.vy * h
            b.angleDeg += b.angVel * h
        }
        for (n in 0 until touching) part(touches[n])
    }

    /**
     * It scrapes along the dial, which takes as much of its pace however
     * fast it goes. So it is stopped by it, and what little is left to pull
     * a piece along when it leans on others does not start it: that is told
     * by the pace that is left to it when all that touch it have pushed.
     */
    private fun scrape(b: Body, h: Float) {
        val speed = hypot(b.vx, b.vy)
        if (speed > 0f) {
            val left = max(0f, speed - SCRAPE * h) / speed
            b.vx *= left
            b.vy *= left
        }
        val turning = kotlin.math.abs(b.angVel)
        if (turning > 0f) b.angVel *= max(0f, turning - 1.5f * SCRAPE / (stickOf(b) + thickOf(b)) / RAD * h) / turning
    }

    /** How fast the two are going where they touch, one from the other: out, and along. */
    private var out = 0f
    private var along = 0f

    private fun pace(t: Touch) {
        val a = t.a
        val b = t.b
        val wa = spin(a)
        var x = velX(a) - wa * t.ay - t.vx
        var y = velY(a) + wa * t.ax - t.vy
        if (b != null) {
            val wb = spin(b)
            x -= velX(b) - wb * t.by
            y -= velY(b) + wb * t.bx
        }
        out = x * t.nx + y * t.ny
        along = -x * t.ny + y * t.nx
    }

    /** A blow, or something moving under it, wakes what was lying still. */
    private fun rouse(t: Touch) {
        pace(t)
        val b = t.b
        if (hypot(out, along) > WAKES || (t.deep > WAKES_IN && (t.up || (b != null && b === carried) || t.a === carried))) {
            if (t.a.asleep) wake(t.a)
            if (b != null && b.asleep) wake(b)
        }
    }

    /** Begins with what passed between the same two in the step before, which is nearly right already. */
    private fun carryOver(t: Touch, h: Float) {
        if (t.heft == 0f || stepWas <= 0f) return
        for (n in 0 until touched) {
            val was = before[n]
            if (was.a !== t.a || was.b !== t.b || was.which != t.which) continue
            t.push = was.push * h / stepWas
            t.rub = was.rub * h / stepWas
            give(t, t.nx, t.ny, t.push)
            give(t, -t.ny, t.nx, t.rub)
            return
        }
    }

    private fun ready(t: Touch, h: Float) {
        pace(t)
        val b = t.b
        val ma = ease(t.a); val ia = turns(t.a)
        val mb = ease(b); val ib = turns(b)
        val an = t.ax * t.ny - t.ay * t.nx
        val bn = t.bx * t.ny - t.by * t.nx
        val at = t.ax * t.nx + t.ay * t.ny
        val bt = t.bx * t.nx + t.by * t.ny
        val whole = ma + mb + an * an * ia + bn * bn * ib
        val side = ma + mb + at * at * ia + bt * bt * ib
        t.heft = if (whole > 0f) 1f / whole else 0f
        t.grip = if (side > 0f) 1f / side else 0f
        t.parts = when {
            out < -BOUNCES && t.deep > -CLOSE / 2 -> -BOUNCE * out
            // Not there yet: it may come as far as there is room for.
            t.deep < 0f -> t.deep / h
            else -> 0f
        }
    }

    private fun press(t: Touch) {
        if (t.heft == 0f) return
        pace(t)
        val was = t.push
        t.push = max(0f, was + (t.parts - out) * t.heft)
        give(t, t.nx, t.ny, t.push - was)
        pace(t)
        val rubbed = t.rub
        val most = t.push * RUB
        t.rub = (rubbed - along * t.grip).coerceIn(-most, most)
        give(t, -t.ny, t.nx, t.rub - rubbed)
    }

    /** So much of a push along ([x], [y]) to the one, and as much the other way to the other. */
    private fun give(t: Touch, x: Float, y: Float, much: Float) {
        val a = t.a
        a.vx += x * much * ease(a)
        a.vy += y * much * ease(a)
        a.angVel += (t.ax * y - t.ay * x) * much * turns(a) / RAD
        val b = t.b ?: return
        b.vx -= x * much * ease(b)
        b.vy -= y * much * ease(b)
        b.angVel -= (t.bx * y - t.by * x) * much * turns(b) / RAD
    }

    /** What is into something is let out of it, a part of the way at a time, and no faster for it. */
    private fun part(t: Touch) {
        if (t.deep <= SLACK || t.heft == 0f) return
        val much = min((t.deep - SLACK) * 0.4f, PARTS) * t.heft
        val a = t.a
        a.x += t.nx * much * ease(a)
        a.y += t.ny * much * ease(a)
        a.angleDeg += (t.ax * t.ny - t.ay * t.nx) * much * turns(a) / RAD
        val b = t.b ?: return
        b.x -= t.nx * much * ease(b)
        b.y -= t.ny * much * ease(b)
        b.angleDeg -= (t.bx * t.ny - t.by * t.nx) * much * turns(b) / RAD
    }

    /**
     * Pieces that touch something and have been nowhere else for a while are
     * put to sleep where they are, until they are struck, or what they lie
     * on moves, or down is somewhere else.
     *
     * Where they are, and not how fast: three hands jammed into a corner
     * press on each other for ever, and get nowhere.
     */
    private fun settle(dt: Float) {
        for (b in bodies) b.touched = false
        for (n in 0 until touching) {
            touches[n].a.touched = true
            touches[n].b?.touched = true
        }
        for (b in bodies) {
            if (b === carried || b.asleep) continue
            val gone = hypot(b.x - b.stillX, b.y - b.stillY) + kotlin.math.abs(b.angleDeg - b.stillAngle) * RAD * (stickOf(b) + thickOf(b))
            if (!(gone < BUDGES) || !b.touched) {
                b.stillFor = 0f
                b.stillX = b.x
                b.stillY = b.y
                b.stillAngle = b.angleDeg
                continue
            }
            b.stillFor += dt
            if (b.stillFor < SLEEPS_IN) continue
            b.asleep = true
            b.vx = 0f
            b.vy = 0f
            b.angVel = 0f
        }
    }

    /** For the tests: all there is in the pieces to make them go, of what they go by and of what they could still fall. */
    internal fun vigourForTest(): Double = bodies.sumOf { b ->
        val l = stickOf(b)
        val t = thickOf(b)
        val w = (b.angVel * RAD).toDouble()
        (t * (l + t)) * ((b.vx * b.vx + b.vy * b.vy) / 2.0 + (l * l / 3.0 + t * t / 2.0) * w * w / 2.0 - gravityX * b.x - gravityY * b.y)
    }

    /** For the tests: how far out of the case the piece furthest out of it is, in pixels, or less than nothing when none is. */
    internal fun outsideForTest(): Float = bodies.maxOfOrNull { b ->
        val lie = lieOf(b)
        END_SIDES.maxOf { side ->
            val x = b.x + side * stickOf(b) * sin(lie).toFloat() - dial.caseWidth / 2f
            val y = b.y - side * stickOf(b) * cos(lie).toFloat() - dial.caseHeight / 2f
            hypot(x, y) + thickOf(b) - dial.wallAt(Math.toDegrees(atan2(x.toDouble(), -y.toDouble())).toFloat())
        }
    } ?: -1f

    /** The piece lying under a finger at ([x], [y]), if any. */
    fun bodyNear(x: Float, y: Float, threshold: Float): Body? {
        for (b in bodies) {
            val lie = lieOf(b)
            val dx = sin(lie).toFloat() * stickOf(b)
            val dy = -cos(lie).toFloat() * stickOf(b)
            val d = distanceToSegment(x, y, b.x - dx, b.y - dy, b.x + dx, b.y + dy)
            if (d < threshold) return b
        }
        return null
    }

    private fun distanceToSegment(
        px: Float, py: Float,
        x1: Float, y1: Float,
        x2: Float, y2: Float
    ): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val len2 = dx * dx + dy * dy
        if (len2 <= 0f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / len2).coerceIn(0f, 1f)
        return hypot(px - (x1 + t * dx), py - (y1 + t * dy))
    }

    companion object {
        /** Downward acceleration on a piece lying in the case, px/s². */
        const val BASE_GRAVITY = 2600f

        /** How much of the way out to the edge of the dial there is room for pieces in. */
        private const val INSIDE = 0.975f

        /** How many hands can be up at once. */
        private const val BARS = 4

        private const val RAD = (Math.PI / 180.0).toFloat()

        /** No step is longer than this, in seconds; and in each what touches is gone over so many times. */
        private const val STEP = 0.0085f
        private const val GOES = 10

        /** How near counts as touching, how far in is let be, and the most it is let out by in a step, in pixels. */
        private const val CLOSE = 1.5f
        private const val SLACK = 0.5f
        private const val PARTS = 5f

        /** How much of its pace a blow gives back, and how fast it has to be, in px/s; and how much of the push the rubbing can be. */
        private const val BOUNCE = 0.32f
        private const val BOUNCES = 130f
        private const val RUB = 0.3f

        /** What scraping along the dial takes from a piece's pace, in px/s²: a tenth of what it falls by. */
        private const val SCRAPE = 260f

        /** The fastest a hand or a finger sweeps a piece along, in px/s. */
        private const val SWEPT = 1500f

        /** To have gone no further than this for so long is to lie still; and this wakes it, in px/s and in pixels. */
        private const val BUDGES = 1.2f
        private const val SLEEPS_IN = 0.25f
        private const val WAKES = 40f
        private const val WAKES_IN = 2.5f

        /** How much of a change in which way is down stirs a heap: three degrees. */
        private const val STIRS = 0.052f

        private val END_SIDES = floatArrayOf(1f, -1f)
    }
}
