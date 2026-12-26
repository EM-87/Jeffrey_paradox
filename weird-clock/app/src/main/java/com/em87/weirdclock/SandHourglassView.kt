package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * S0: the countdown as falling sand, one pixel at a time.
 *
 * The sand is not a crowd of little bodies with velocities and collisions —
 * it is a grid, and each cell is either sand or it is not. Every frame each
 * grain looks at the cell gravity points to, and at the two beside it, and
 * takes the first that is free. That single rule is the whole simulation:
 * heaps hold a slope, streams pour, and a pile shaken sideways slumps,
 * without anyone computing a force. It also cannot explode, tunnel through
 * the glass, or jitter forever, which the bodies-and-forces version could.
 *
 * The glass is baked into the grid as wall cells, so containment is not a
 * calculation at all — there is simply nowhere else to go. The neck is a
 * turnstile: a grain may only step from the upstream half into the
 * downstream one if the clock has already spent it. Tilt the phone so the
 * sand can't reach the neck and the countdown stops with it.
 */
class SandHourglassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var theme: ClockTheme = ClockThemes.MIDNIGHT
        set(value) {
            field = value
            rebuildPalette()
            invalidate()
        }

    /** Shared dial zoom: the glass scales with every other dial. */
    var glassScale = 1f
        set(value) {
            val next = value.coerceIn(ClockView.MIN_SCALE, ClockView.MAX_SCALE)
            if (next != field) {
                field = next
                if (rebuildGeometry()) refill()
                invalidate()
            }
        }
    var onScaleChanged: ((Float) -> Unit)? = null

    /** Reports whether gravity currently lets sand reach the neck. */
    var onFlowBlocked: ((Boolean) -> Unit)? = null

    /** Freeze: the grid stops updating and the sand hangs where it is. */
    var frozen = false
        set(value) {
            field = value
            lastStepAt = SystemClock.uptimeMillis()
            invalidate()
        }

    // ------------------------------------------------------------- time link

    private var totalMs = 300_000L
    private var remainingMs = 300_000L

    /**
     * How much work the phone is asked to do. On a grid this is resolution:
     * more means finer sand and more cells to step every frame.
     */
    var maxGrains = 600
        set(value) {
            val next = value.coerceIn(40, 900)
            if (next != field) {
                field = next
                if (rebuildGeometry()) refill()
            }
        }

    /**
     * A view drawn on a Canvas is, to a screen reader, a blank rectangle.
     * The node the framework builds is where the reading belongs — not an
     * override of getContentDescription(), which also feeds internal View
     * machinery that has no business hearing about the time.
     *
     * Filled in on demand, so it is current without a stream of
     * announcements nobody asked for.
     */
    override fun onInitializeAccessibilityNodeInfo(
        info: android.view.accessibility.AccessibilityNodeInfo
    ) {
        super.onInitializeAccessibilityNodeInfo(info)
        if (info.contentDescription.isNullOrBlank()) {
            info.contentDescription = describeRemaining()
        }
    }

    /** The glass is a picture of a number; screen readers get the number. */
    private fun describeRemaining(): CharSequence {
        val total = (remainingMs / 1000L).coerceAtLeast(0L)
        val minutes = total / 60
        val seconds = total % 60
        return if (minutes > 0) {
            context.getString(R.string.a11y_left_min_sec, minutes, seconds)
        } else {
            context.getString(R.string.a11y_left_sec, seconds)
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setTime(total: Long, remaining: Long) {
        val totalChanged = total != totalMs
        val previous = remainingMs
        totalMs = total.coerceAtLeast(1000L)
        remainingMs = remaining.coerceIn(0L, totalMs)
        // A different countdown is a different hourglass, and one that gained
        // time was reset — either way the glass is turned over rather than
        // reconciled, since sand does not climb back up on its own.
        if (totalChanged || remainingMs > previous + totalMs / 50L) refill()
        invalidate()
    }

    // ---------------------------------------------------------------- grid

    private var cols = 0
    private var rows = 0
    private var cells = ByteArray(0)
    private var moved = BooleanArray(0)

    /** A stable speckle per cell, so the sand has grain instead of flatness: which of [Sand.SHADES] it is. */
    private var speckle = ByteArray(0)
    private var pixels = IntArray(0)
    private var bitmap: Bitmap? = null
    private val palette = IntArray(4)

    private var cellSize = 4f
    private var gridLeft = 0f
    private var gridTop = 0f
    private var neckRow = 0
    private var sandTotal = 0

    private fun index(i: Int, j: Int) = j * cols + i

    // Glass geometry (view coordinates).
    private var cx = 0f
    private var cy = 0f
    private var bulbHalf = 0f
    private var halfH = 0f
    private var neckHalf = 0f
    private val glassPath = Path()
    private val sandSrc = Rect()
    private val sandDst = RectF()

    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** No smoothing anywhere: the whole point is that the grains are pixels. */
    private val sandPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }

    // ------------------------------------------------------------- gravity

    private var gravityX = 0f
    private var gravityY = 1f
    private var lowX = 0f
    private var lowY = 9.81f

    /** Not null exactly while the accelerometer is registered. */
    private var sensorManager: SensorManager? = null

    /**
     * Set each time the accelerometer is registered, and cleared by the
     * first reading after that.
     *
     * Until then the smoothing holds the phone's posture from the last
     * time the glass was on screen: flat on a table an hour ago, or upside
     * down in a pocket. Sand stepped by it pours the wrong way until the
     * smoothing catches up with where the phone is now.
     */
    private var awaitingReading = false

    /** When the accelerometer was last registered, by the uptime clock. */
    private var listeningSince = 0L

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (awaitingReading) {
                // The phone's posture now, whole, and not blended with one
                // from before the glass went away.
                awaitingReading = false
                lowX = event.values[0]
                lowY = event.values[1]
            } else {
                // Heavier smoothing than the dial's: sand should not twitch
                // with sensor noise, and a hand-held phone is never
                // perfectly still.
                lowX = lowX * 0.93f + event.values[0] * 0.07f
                lowY = lowY * 0.93f + event.values[1] * 0.07f
            }
            // The phone's axes as the screen's, whichever way the picture
            // is turned — see [ScreenAxes].
            val rotation = ScreenAxes.rotationOf(this@SandHourglassView)
            var gx = -ScreenAxes.right(rotation, lowX, lowY) / 9.81f
            var gy = ScreenAxes.up(rotation, lowX, lowY) / 9.81f
            val inPlane = hypot(gx, gy)
            if (inPlane < 0.35f) {
                // Phone lying flat: gravity points into the screen, so there
                // is no in-plane component at all and the sand would just
                // hang there. Pretend the glass is standing up — a table is
                // not an excuse to stop counting.
                val blend = 1f - inPlane / 0.35f
                gy += blend * 0.9f
                gx *= (1f - blend)
            }
            gravityX = gx
            gravityY = gy
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    // Finger stir state, in cells.
    private var stirActive = false
    private var stirX = 0f
    private var stirY = 0f
    private var stirDx = 0f
    private var stirDy = 0f

    // Flow bookkeeping.
    private var lastUpstream = -1
    private var lastFlowChangeAt = 0L
    private var reportedBlocked = false
    private var scanFlip = false
    private var passCarry = 0f
    private var lastStepAt = 0L

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastStepAt = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    /**
     * The accelerometer follows whether the glass can be seen, not whether
     * the view exists.
     *
     * The view sits in its page for as long as the activity does.
     * Pausing or leaving the app does not detach it, so a listener hung on
     * attach and detach went on reading the accelerometer at game rate
     * with the screen off and the app closed. It also kept reading while
     * the hourglass was hidden behind the clock, which is most of the time.
     *
     * This one callback hears about every way the glass stops being seen:
     * its own visibility, its container's (`hourglass_container` is gone
     * everywhere but the hourglass's card), and the window's, which goes
     * when the app is stopped, the screen turns off or another app comes
     * in front. It hears about the way back too, which is where the sensor
     * is picked up again.
     */
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        seen = isVisible
        if (seen && watched) listen() else stopListening()
    }

    private var seen = false

    /**
     * Whether the glass is the card being looked at, as the screen knows
     * and the view cannot.
     *
     * The sand stands beside the clock now, on the page to its right, and
     * that page is built and laid out off the edge of the screen so a
     * swipe can bring it in: to Android it is as visible as the clock.
     * Only the pager knows which page is the one in front.
     */
    var watched: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (seen && value) listen() else stopListening()
        }

    /** Held so: which way down is on the glass — for the help, whose phone is only drawn. */
    internal fun lean(x: Float, y: Float) {
        gravityX = x
        gravityY = y
        invalidate()
    }

    private fun listen() {
        if (sensorManager != null) return
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        if (!manager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME)) {
            return
        }
        sensorManager = manager
        awaitingReading = true
        listeningSince = SystemClock.uptimeMillis()
        // And the flow is watched afresh, so the wait before a tilted glass
        // stops the clock is counted from now and not from before it went.
        lastUpstream = -1
    }

    private fun stopListening() {
        sensorManager?.unregisterListener(sensorListener)
        sensorManager = null
    }

    override fun onDetachedFromWindow() {
        stopListening()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (rebuildGeometry()) refill()
    }

    // ------------------------------------------------------------- geometry

    /**
     * Glass half-width at height [y]. The old square-root waist was not a
     * neck at all: one row past the middle it was already nine cells across,
     * so the sand came through in two loose threads instead of one stream.
     * A smoothstep holds the throat narrow for a while before opening into
     * the bulbs, which is both the right silhouette and the right plumbing.
     */
    private fun halfWidthAt(y: Float): Float {
        val t = (abs(y - cy) / halfH).coerceIn(0f, 1f)
        return neckHalf + (bulbHalf - neckHalf) * (t * t * (3f - 2f * t))
    }

    /**
     * Returns true when the grid itself changed shape and the sand has to be
     * laid out again. Zooming does not: the grid is defined in cells, and
     * every length in it scales together, so a pinch only moves where those
     * cells are drawn — the pile survives untouched.
     */
    private fun rebuildGeometry(): Boolean {
        if (width == 0 || height == 0) return false
        cx = width / 2f
        cy = height / 2f
        halfH = min(height * 0.40f, width * 0.72f) * glassScale
        bulbHalf = halfH * 0.58f

        val wantCols = (sqrt(maxGrains.toFloat()) * 4.2f).roundToInt().coerceIn(28, 150)
        val wantRows = (wantCols / 0.58f).roundToInt().coerceAtLeast(8)
        val structural = wantCols != cols || wantRows != rows || cells.isEmpty()
        cols = wantCols
        rows = wantRows
        cellSize = (bulbHalf * 2f) / cols
        gridLeft = cx - bulbHalf
        gridTop = cy - halfH
        neckRow = rows / 2
        // Single file: a throat two cells across pours one unbroken thread
        // rather than several sparse ones.
        neckHalf = cellSize * 1.2f
        sandSrc.set(0, 0, cols, rows)
        sandDst.set(gridLeft, gridTop, gridLeft + cols * cellSize, gridTop + rows * cellSize)

        if (structural) {
            cells = ByteArray(cols * rows)
            moved = BooleanArray(cols * rows)
            speckle = ByteArray(cols * rows) { Sand.shadeFor(Random.nextInt(100)).toByte() }
            pixels = IntArray(cols * rows)
            bitmap = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)

            // The glass, baked into the grid. Everything outside is wall, so
            // no grain has anywhere to escape to.
            for (j in 0 until rows) {
                val y = gridTop + (j + 0.5f) * cellSize
                val limit = halfWidthAt(y) - cellSize * 0.5f
                for (i in 0 until cols) {
                    val x = gridLeft + (i + 0.5f) * cellSize
                    if (abs(x - cx) > limit) cells[index(i, j)] = WALL
                }
            }
        }

        glassPath.reset()
        val steps = 36
        for (i in 0..steps) {
            val y = cy - halfH + (2f * halfH) * i / steps
            val hw = halfWidthAt(y)
            if (i == 0) glassPath.moveTo(cx - hw, y) else glassPath.lineTo(cx - hw, y)
        }
        for (i in steps downTo 0) {
            val y = cy - halfH + (2f * halfH) * i / steps
            glassPath.lineTo(cx + halfWidthAt(y), y)
        }
        glassPath.close()

        rebuildPalette()
        return structural
    }

    /** The sand's four shades — see [Sand] — one picked per cell and never changing. */
    private fun rebuildPalette() {
        Sand.shades(theme).copyInto(palette)
    }

    /**
     * Turns the glass over: the sand is laid out again, piled at the bottom
     * of each half, with as much still to fall as the clock has left.
     */
    private fun refill() {
        if (cols == 0 || rows == 0) return
        for (k in cells.indices) if (cells[k] == SAND) cells[k] = EMPTY

        // One bulb's worth, a little short of the brim so a full glass still
        // has somewhere to put the last grains.
        var capacity = 0
        for (j in 0 until neckRow) {
            for (i in 0 until cols) if (cells[index(i, j)] == EMPTY) capacity++
        }
        sandTotal = (capacity * 0.82f).roundToInt().coerceAtLeast(1)
        val above = (sandTotal * remainingMs.toDouble() / totalMs).roundToInt()
            .coerceIn(0, sandTotal)

        var left = above
        for (j in neckRow - 1 downTo 0) {
            if (left <= 0) break
            left = fillRow(j, left)
        }
        left = sandTotal - above
        for (j in rows - 1 downTo neckRow + 1) {
            if (left <= 0) break
            left = fillRow(j, left)
        }
        lastUpstream = -1
    }

    /** Fills one row from the middle outwards, returning what is left over. */
    private fun fillRow(j: Int, budget: Int): Int {
        var left = budget
        val mid = cols / 2
        for (step in 0 until cols) {
            if (left <= 0) break
            val i = if (step % 2 == 0) mid + step / 2 else mid - 1 - step / 2
            if (i !in 0 until cols) continue
            val k = index(i, j)
            if (cells[k] == EMPTY) {
                cells[k] = SAND
                left--
            }
        }
        return left
    }

    // -------------------------------------------------------------- the rule

    /**
     * How fast a falling grain travels, in cells per second. Tied to how
     * fast the clock releases them: a stream looks unbroken when the grains
     * leaving the neck are no further apart than a cell or two, and that is
     * a matter of matching these two rates, not of dropping sand faster.
     * Floored so a long countdown still falls at a believable speed, and
     * capped so a short one does not blur.
     */
    private fun fallRate(): Float {
        val release = sandTotal / (totalMs / 1000f)
        return (release * 1.4f).coerceIn(24f, 90f)
    }

    private fun step() {
        if (cols == 0) return
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastStepAt).coerceIn(0L, 50L)) / 1000f
        lastStepAt = now
        if (frozen) return
        // Listening again and not yet told which way is down: the glass
        // waits for the phone rather than pouring by where the phone used
        // to be. Not for ever, though. A sensor that has gone quiet is no
        // reason to stop the sand.
        if (awaitingReading && now - listeningSince < READING_WAIT_MS) return

        val mag = hypot(gravityX, gravityY)
        if (mag < 0.05f) return

        // The turnstile at the waist. Sand only crosses into the half it is
        // falling towards, and only as fast as the clock spends it.
        gateSide = if (gravityY >= 0f) 1 else -1
        val verticalFlow = abs(gravityY) > mag * 0.45f
        var upstream = 0
        for (j in 0 until rows) {
            val side = sideOf(j)
            if (side == 0 || side == gateSide) continue
            for (i in 0 until cols) if (cells[index(i, j)] == SAND) upstream++
        }
        val target = (sandTotal * remainingMs.toDouble() / totalMs).roundToInt()
        gateBudget = if (verticalFlow) (upstream - target).coerceAtLeast(0) else 0

        // Physical time: sand that should be flowing but cannot reports it,
        // and the countdown stops until the glass is upright again.
        if (upstream != lastUpstream) {
            lastUpstream = upstream
            lastFlowChangeAt = now
        }
        val blocked = upstream > target + 1 && !verticalFlow && now - lastFlowChangeAt > 800L
        if (blocked != reportedBlocked) {
            reportedBlocked = blocked
            onFlowBlocked?.invoke(blocked)
        }

        passCarry += fallRate() * dt
        var passes = passCarry.toInt()
        passCarry -= passes
        if (passes > 4) passes = 4

        // Down, as a step on the grid. Rounding the gravity vector to the
        // nearest of the eight neighbours ignored every tilt under a quarter
        // turn; drawing it from the two neighbours either side of the real
        // angle, in proportion, means the sand answers a slight tilt with a
        // slight lean and a hard one with a landslide.
        val octant = (kotlin.math.atan2(gravityY, gravityX) / (Math.PI.toFloat() / 4f))
        val low = kotlin.math.floor(octant)
        val frac = octant - low

        repeat(passes) {
            val pick = (low.toInt() + if (Random.nextFloat() < frac) 1 else 0).mod(8)
            val dx = OCT_X[pick]
            val dy = OCT_Y[pick]
            // The two neighbours either side of straight-down. Sand that
            // can't drop tries to slide, which is what gives a heap its
            // slope instead of a tower.
            val px = -dy
            val py = dx
            val ax = (dx + px).coerceIn(-1, 1)
            val ay = (dy + py).coerceIn(-1, 1)
            val bx = (dx - px).coerceIn(-1, 1)
            val by = (dy - py).coerceIn(-1, 1)

            java.util.Arrays.fill(moved, false)
            if (stirActive) stir(dx, dy)
            scanFlip = !scanFlip
            // Scanned from the downhill end, so the grain in front moves out
            // of the way before the one behind asks to.
            val jRange = if (dy >= 0) (rows - 1) downTo 0 else 0 until rows
            for (j in jRange) {
                val iRange = if (scanFlip) 0 until cols else (cols - 1) downTo 0
                for (i in iRange) {
                    val k = index(i, j)
                    if (cells[k] != SAND || moved[k]) continue
                    if (tryMove(i, j, dx, dy)) continue
                    if (isFree(i + ax, j + ay) || isFree(i + bx, j + by)) {
                        // Which diagonal first is a coin toss, or the sand
                        // would drift steadily to one side.
                        if (Random.nextFloat() < DIAGONAL) {
                            if (Random.nextBoolean()) {
                                if (tryMove(i, j, ax, ay)) continue
                                tryMove(i, j, bx, by)
                            } else {
                                if (tryMove(i, j, bx, by)) continue
                                tryMove(i, j, ax, ay)
                            }
                        }
                        continue
                    }
                    // Creep: a buried grain shuffles sideways now and then,
                    // so a heap settles instead of standing wherever it fell.
                    if (Random.nextFloat() < CREEP) {
                        if (Random.nextBoolean()) tryMove(i, j, px, py)
                        else tryMove(i, j, -px, -py)
                    }
                }
            }
        }
    }

    private var gateBudget = 0
    private var gateSide = 1

    private fun isFree(i: Int, j: Int): Boolean =
        i >= 0 && i < cols && j >= 0 && j < rows && cells[index(i, j)] == EMPTY

    /** -1 above the waist, +1 below it, 0 in the neck row itself. */
    private fun sideOf(j: Int): Int = when {
        j < neckRow -> -1
        j > neckRow -> 1
        else -> 0
    }

    /**
     * One grain, one step — if the cell it wants is inside the glass, empty,
     * and not on the far side of a closed turnstile.
     */
    private fun tryMove(i: Int, j: Int, dx: Int, dy: Int): Boolean {
        if (dx == 0 && dy == 0) return false
        val ni = i + dx
        val nj = j + dy
        if (ni < 0 || ni >= cols || nj < 0 || nj >= rows) return false
        val to = index(ni, nj)
        if (cells[to] != EMPTY) return false
        // Entering the downstream half is the one move the clock controls,
        // and nothing goes back up the neck the other way.
        val from = sideOf(j)
        val to2 = sideOf(nj)
        if (to2 != from) {
            if (to2 == gateSide) {
                if (gateBudget <= 0) return false
                gateBudget--
            } else if (from == gateSide) {
                return false
            }
        }
        cells[index(i, j)] = EMPTY
        cells[to] = SAND
        moved[to] = true
        return true
    }

    /**
     * The finger doesn't apply a force — there are no forces here. It simply
     * picks grains up and puts them down a little further along, which from
     * the outside is indistinguishable from shoving them.
     */
    private fun stir(dx: Int, dy: Int) {
        val reach = (cols * 0.07f).coerceIn(3f, 9f)
        val ci = ((stirX - gridLeft) / cellSize).toInt()
        val cj = ((stirY - gridTop) / cellSize).toInt()
        val r = (reach + 2f).toInt()
        val sx = if (abs(stirDx) < 0.35f) 0 else if (stirDx > 0) 1 else -1
        val sy = if (abs(stirDy) < 0.35f) 0 else if (stirDy > 0) 1 else -1
        for (jj in (cj - r)..(cj + r)) {
            if (jj < 0 || jj >= rows) continue
            for (ii in (ci - r)..(ci + r)) {
                if (ii < 0 || ii >= cols) continue
                val k = index(ii, jj)
                if (cells[k] != SAND || moved[k]) continue
                if (hypot((ii - ci).toFloat(), (jj - cj).toFloat()) > reach) continue
                if (sx != 0 || sy != 0) {
                    if (tryMove(ii, jj, sx, sy)) continue
                }
                // A poke with no direction still unsettles the pile.
                tryMove(ii, jj, Random.nextInt(3) - 1, if (dy >= 0) -1 else 1)
            }
        }
    }

    // ----------------------------------------------------------------- touch

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                glassScale *= detector.scaleFactor
                onScaleChanged?.invoke(glassScale)
                return true
            }
        }
    )

    /**
     * A flick up leaves the hourglass for the clock above it, the same way
     * one does on any of the dials.
     *
     * Told apart from stirring the sand by speed and straightness: stirring
     * is slow and wanders, and a stroke fast and straight enough to be a
     * swipe would have been a useless stir anyway. The sand is stirred by
     * it on the way past, which is only fair.
     */
    var onVerticalSwipe: ((up: Boolean) -> Boolean)? = null

    private val swipeDetector = android.view.GestureDetector(
        context,
        object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                val start = e1 ?: return false
                if (onVerticalSwipe == null) return false
                if (kotlin.math.abs(velocityY) < 500f ||
                    kotlin.math.abs(velocityY) <= kotlin.math.abs(velocityX)
                ) {
                    return false
                }
                val dx = e2.x - start.x
                val dy = e2.y - start.y
                if (kotlin.math.abs(dy) < height * 0.20f ||
                    kotlin.math.abs(dy) <= kotlin.math.abs(dx) * 1.5f
                ) {
                    return false
                }
                return onVerticalSwipe?.invoke(velocityY < 0) ?: false
            }
        }
    )

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        swipeDetector.onTouchEvent(event)
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stirActive = true
                stirX = event.x
                stirY = event.y
                stirDx = 0f
                stirDy = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress) {
                    stirDx = (event.x - stirX) / cellSize
                    stirDy = (event.y - stirY) / cellSize
                    stirX = event.x
                    stirY = event.y
                    stirActive = true
                } else {
                    stirActive = false
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                stirActive = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                stirActive = false
            }
        }
        return true
    }

    // ------------------------------------------------------------------ draw

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (cols == 0 || halfH <= 0f) return
        step()

        val bmp = bitmap
        if (bmp != null) {
            for (k in cells.indices) {
                pixels[k] = if (cells[k] == SAND) palette[speckle[k].toInt()] else 0
            }
            bmp.setPixels(pixels, 0, cols, 0, 0, cols, rows)
            canvas.drawBitmap(bmp, sandSrc, sandDst, sandPaint)
        }

        // Glass on top, so the sand reads as inside it.
        glassPaint.color = theme.rim
        glassPaint.strokeWidth = (cellSize * 1.2f).coerceAtLeast(3f)
        canvas.drawPath(glassPath, glassPaint)

        framePaint.color = theme.tick
        framePaint.strokeWidth = (cellSize * 1.8f).coerceAtLeast(4f)
        canvas.drawLine(
            cx - bulbHalf * 1.18f, cy - halfH,
            cx + bulbHalf * 1.18f, cy - halfH, framePaint
        )
        canvas.drawLine(
            cx - bulbHalf * 1.18f, cy + halfH,
            cx + bulbHalf * 1.18f, cy + halfH, framePaint
        )

        postInvalidateOnAnimation()
    }

    /** For the tests: the listener, to ask the sensor manager about. */
    internal fun sensorListenerForTest(): SensorEventListener = sensorListener

    /** For the tests: which way the sand falls, in view coordinates. */
    internal fun gravityForTest(): Pair<Float, Float> = gravityX to gravityY

    /** For the tests: the grid as it stands, sand and glass and air. */
    internal fun cellsForTest(): ByteArray = cells.copyOf()

    companion object {
        private const val EMPTY: Byte = 0
        private const val SAND: Byte = 1
        private const val WALL: Byte = 2

        /**
         * How long the sand waits for a first reading after the sensor is
         * picked up again. At game rate one is due every twenty
         * milliseconds or so.
         */
        private const val READING_WAIT_MS = 500L

        /** How readily a grain slides down a slope rather than sitting on it. */
        private const val DIAGONAL = 0.85f

        /** How readily a buried grain shuffles sideways to settle. */
        private const val CREEP = 0.12f

        private val OCT_X = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
        private val OCT_Y = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
    }
}
