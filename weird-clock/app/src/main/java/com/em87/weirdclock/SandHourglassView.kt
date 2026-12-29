package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The countdown as falling sand, one pixel at a time.
 *
 * The sand is in [SandBed]: how it stands, how it slides, and how much of it
 * a glass that is round has at each height. What is here is the glass on the
 * screen: which way the phone says is down, the finger in the sand, and what
 * the clock lets through the neck, which is all there is to the timing. What
 * is above is at every frame what is left of the count, by volume, and so
 * the sand cannot come to disagree with the clock.
 *
 * Tilt the phone so the sand can't reach the neck and the countdown stops
 * with it.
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
                rebuildGeometry()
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
                rebuildGeometry()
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

    /** Whether the count is running, when [remainingMs] was told, and what is left of it now. */
    private var running = true
    private var toldAt = 0L

    private fun leftNow(): Long =
        if (running) (remainingMs - (SystemClock.uptimeMillis() - toldAt)).coerceIn(0L, totalMs) else remainingMs

    /**
     * How long the count is, and what is left of it now. Told once a second,
     * and gone on with from there while it is [running]: told and no more,
     * the sand came through in a gulp to every second.
     */
    fun setTime(total: Long, remaining: Long, running: Boolean = true) {
        val totalChanged = total != totalMs
        val previous = leftNow()
        totalMs = total.coerceAtLeast(1000L)
        remainingMs = remaining.coerceIn(0L, totalMs)
        toldAt = SystemClock.uptimeMillis()
        this.running = running
        // A different countdown is a different hourglass, and one that gained
        // time was reset — either way the glass is turned over rather than
        // reconciled, since sand does not climb back up on its own. Unless
        // it was turned over in the hand, and what is left is up there
        // already: that is seen when the sand is next gone over.
        if (totalChanged || remainingMs > previous + totalMs / 50L) laidAfresh = true
        invalidate()
    }

    // ---------------------------------------------------------------- grid

    private var bed: SandBed? = null

    /** A stable speckle per cell, so the sand has grain instead of flatness: which of [Sand.SHADES] it is. */
    private var speckle = ByteArray(0)

    /** How full a cell has to be to be seen: each its own, so that a slope has a grain to it and not a stair. */
    private var seenAt = FloatArray(0)
    private var pixels = IntArray(0)
    private var bitmap: Bitmap? = null
    private val palette = IntArray(4)

    /** The same on the far side of the hollow the sand goes down in, from its left to its right in [ROUNDS] steps: see [paintSand]. */
    private val shade = IntArray(4 * ROUNDS)

    private var cellSize = 4f
    private var gridLeft = 0f
    private var gridTop = 0f

    /** The sand is to be laid again, for a count that is not the one it was laid for. */
    private var laidAfresh = true

    /** Something has upset it, and it has not come to rest. */
    private var upset = false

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
            // At rest nobody asks for the next frame, and this is what would upset it.
            if (bed?.feels(gx.toDouble(), gy.toDouble()) != false) postInvalidateOnAnimation()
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

    /** Since when the sand that should be falling could not, or nought. */
    private var stuckSince = 0L
    private var reportedBlocked = false
    private var lastStepAt = 0L

    /** Which way the sand was falling, and when that last changed: when the glass was stood on its head. */
    private var fell = 1
    private var overAt = 0L

    /** Which way it was falling when what was above was last what was left. */
    private var fellRight = 1

    /** The sand's own seconds, which stand still while it is frozen. */
    private var sandTime = 0.0

    /** What has gone through the neck and is still on its way down: when, how much and in how long, the last [AIRBORNE] of them. */
    private val outAt = DoubleArray(AIRBORNE)
    private val outOf = DoubleArray(AIRBORNE)
    private val outFor = DoubleArray(AIRBORNE)
    private var firstOut = 0
    private var lastOut = 0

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
            invalidate()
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
        stuckSince = 0L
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
        rebuildGeometry()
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
     * Makes the grid again where it has changed shape, and then the sand is
     * laid out again too. Zooming does not change it: the grid is defined in
     * cells, and every length in it scales together, so a pinch only moves
     * where those cells are drawn — the pile survives untouched.
     */
    private fun rebuildGeometry() {
        if (width == 0 || height == 0) return
        cx = width / 2f
        cy = height / 2f
        halfH = min(height * 0.40f, width * 0.72f) * glassScale
        bulbHalf = halfH * 0.58f

        // Odd both ways, so that the neck is one cell wide and has as much
        // glass over it as under it.
        val cols = (sqrt(maxGrains.toFloat()) * 4.2f).roundToInt().coerceIn(28, 150) or 1
        val rows = (cols / 0.58f).roundToInt().coerceAtLeast(8) or 1
        cellSize = (bulbHalf * 2f) / cols
        gridLeft = cx - bulbHalf
        gridTop = cy - rows * cellSize / 2f
        neckHalf = cellSize * 1.2f
        sandDst.set(gridLeft, gridTop, gridLeft + cols * cellSize, gridTop + rows * cellSize)

        val was = bed
        if (was == null || was.cols != cols || was.rows != rows) {
            bed = SandBed(cols, rows) { cells -> (halfWidthAt(cy + (cells * cellSize).toFloat()) / cellSize).toDouble() }
            speckle = ByteArray(cols * rows) { Sand.shadeFor(Random.nextInt(100)).toByte() }
            seenAt = FloatArray(cols * rows) { 0.15f + 0.7f * Random.nextFloat() }
            pixels = IntArray(cols * rows)
            bitmap = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
            sandSrc.set(0, 0, cols, rows)
            laidAfresh = true
            markedFor = 0L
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
    }

    /** The sand's four shades — see [Sand] — one picked per cell and never changing. */
    private fun rebuildPalette() {
        Sand.shades(theme).copyInto(palette)
        for (k in shade.indices) {
            val u = (2 * (k / 4) + 1f) / ROUNDS - 1f
            // A hollow with sides as steep as sand stands, in a light from
            // over the left shoulder: its left side has its back to it.
            val lit = 0.277f * u + 0.222f * sqrt(1f - u * u)
            shade[k] = ColorUtils.blendARGB(palette[k % 4], Color.BLACK, HOLLOW - HOLLOW_ROUND * lit)
        }
    }

    // -------------------------------------------------------- what the clock lets by

    /** Goes on with the sand to now. Whether there is more of it to come, or it is at rest. */
    private fun step(bed: SandBed): Boolean {
        val now = SystemClock.uptimeMillis()
        val gone = (now - lastStepAt).coerceAtLeast(0L)
        val dt = gone.coerceAtMost(50L) / 1000.0
        lastStepAt = now
        if (frozen) {
            // It hangs where it is; but a glass there is yet to be sand in is given it.
            if (laidAfresh) {
                bed.lean(gravityX.toDouble(), gravityY.toDouble())
                bed.lay(leftNow().toDouble() / totalMs)
                firstOut = lastOut
                laidAfresh = false
            }
            return false
        }
        // Listening again and not yet told which way is down: the glass
        // waits for the phone rather than pouring by where the phone used
        // to be. Not for ever, though. A sensor that has gone quiet is no
        // reason to stop the sand.
        if (awaitingReading && now - listeningSince < READING_WAIT_MS) return true

        val mag = hypot(gravityX, gravityY)
        if (mag < 0.05f) return running
        if (bed.lean(gravityX.toDouble(), gravityY.toDouble())) upset = true
        if (bed.falls != fell) {
            fell = bed.falls
            overAt = now
        }
        sandTime += dt

        // What is above is what is left of the count, and the rest of it is
        // let through.
        val left = leftNow().toDouble() / totalMs
        var owed = bed.above() - bed.total * left
        // Nobody has looked for a while, or it is another count: it is found
        // as it would be by now. But not where what is left is up there
        // already, which is a glass that has been turned over in the hand.
        val out = abs(owed) > bed.total * TURNED
        if ((laidAfresh && (out || bed.above() + bed.below() < bed.total / 2)) || (gone > AWAY_MS && running && owed > 0 && out)) {
            bed.lay(left)
            firstOut = lastOut
            upset = !bed.stands
            owed = 0.0
            fellRight = bed.falls
        } else if (running && !out) fellRight = bed.falls
        laidAfresh = false

        // At its own pace while it is being turned over, which the clock is
        // half a second in believing; and otherwise as fast as it takes.
        val pace = bed.total * dt * 1000.0 / totalMs
        val upright = abs(gravityY) > mag * 0.45f
        // A count that is stopped lets nothing by if it is on its head: what
        // is above is not what is left of it, and is none of its business.
        if (owed > 0.0 && upright && (running || bed.falls == fellRight)) {
            val came = bed.drain(min(owed, if (now - overAt < TURNING_MS) pace else max(bed.total * FLOOD, 2 * pace)))
            if (came > 0.0) goesOut(bed, came, max(dt, 0.001))
        }

        // Physical time: sand that should be flowing but cannot reports it,
        // and the countdown stops until the glass is upright again.
        if (upright || !running || owed < bed.total * STUCK) stuckSince = 0L else if (stuckSince == 0L) stuckSince = now
        val blocked = stuckSince != 0L && now - stuckSince > 800L
        if (blocked != reportedBlocked) {
            reportedBlocked = blocked
            onFlowBlocked?.invoke(blocked)
        }

        bed.aim()
        val fall = fallsIn(bed.courseLength * cellMetres())
        while (firstOut < lastOut && sandTime - outAt[firstOut % AIRBORNE] >= fall) {
            val over = bed.land(outOf[firstOut % AIRBORNE])
            if (over > 0.0) {
                outOf[firstOut % AIRBORNE] = over
                break
            }
            firstOut++
        }

        if (stirActive) {
            stir(bed)
            upset = true
        }
        var goes = if (upset) GOES else 0
        while (goes-- > 0) {
            upset = bed.settle()
            if (!upset) break
        }
        return running || upset || stirActive || firstOut < lastOut || (upright && owed > bed.total * STUCK && bed.falls == fellRight)
    }

    private fun goesOut(bed: SandBed, amount: Double, during: Double) {
        var with = 0.0
        if (lastOut - firstOut == AIRBORNE) {
            with = bed.land(outOf[firstOut % AIRBORNE])
            firstOut++
        }
        outAt[lastOut % AIRBORNE] = sandTime
        outOf[lastOut % AIRBORNE] = amount + with
        outFor[lastOut % AIRBORNE] = during
        lastOut++
    }

    /** How large a cell is on this glass, in metres: the sand falls as far as it is seen to, and takes as long as that takes. */
    private fun cellMetres(): Double {
        val metrics = resources.displayMetrics
        val dots = if (metrics.ydpi in 80f..1000f) metrics.ydpi else metrics.densityDpi.toFloat()
        return cellSize / dots * 0.0254
    }

    /** How long sand takes to fall so many metres from the neck, in seconds, and how far it has got in so long. */
    private fun fallsIn(metres: Double): Double = (sqrt(LEAVES_AT * LEAVES_AT + 2 * GRAVITY * metres) - LEAVES_AT) / GRAVITY
    private fun fallenIn(seconds: Double): Double = (LEAVES_AT + GRAVITY * seconds / 2) * seconds

    /**
     * The finger doesn't apply a force — there are no forces here. It simply
     * picks grains up and puts them down a little further along, which from
     * the outside is indistinguishable from shoving them.
     */
    private fun stir(bed: SandBed) {
        val reach = (bed.cols * 0.07).coerceIn(3.0, 9.0)
        val ci = ((stirX - gridLeft) / cellSize).toInt()
        val cj = ((stirY - gridTop) / cellSize).toInt()
        val sx = if (abs(stirDx) < 0.35f) 0 else if (stirDx > 0) 1 else -1
        val sy = if (abs(stirDy) < 0.35f) 0 else if (stirDy > 0) 1 else -1
        repeat(STIRS) { bed.stir(ci, cj, reach, sx, sy) }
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
        invalidate()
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
        val bed = bed
        if (bed == null || halfH <= 0f) return
        val more = step(bed)

        bitmap?.let {
            paintSand(bed)
            if (bed.stands) paintRunners(bed)
            paintStream(bed)
            it.setPixels(pixels, 0, bed.cols, 0, 0, bed.cols, bed.rows)
            canvas.drawBitmap(it, sandSrc, sandDst, sandPaint)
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
        drawMarks(canvas, bed)

        atRest = !more
        // The page it is on is built off the edge of the screen, and to
        // Android a view there is on show: it is gone on with there once a
        // second, when it is told the time, and not at every frame.
        if (more && (watched || getGlobalVisibleRect(onScreen))) postInvalidateOnAnimation()
    }

    private val onScreen = Rect()

    /** Whether nothing in the glass is moving or about to: nobody asks for the next frame then. */
    internal var atRest = false
        private set

    // ------------------------------------------------------------------- the marks

    /** A line on the glass: so many cells from the neck, down being more, and what it says. */
    private class Mark(val at: Double, val says: String)

    private var marks: List<Mark> = emptyList()
    private var markedFor = 0L

    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }

    /**
     * The minutes on the glass, as there are on a ship's: over the neck where
     * the bottom of the hollow is with so many left, and under it where the
     * top of the heap is with so many gone. They are not evenly apart, for
     * the glass is round and so is the heap.
     */
    private fun drawMarks(canvas: Canvas, bed: SandBed) {
        if (markedFor != totalMs) {
            markedFor = totalMs
            val each = MARKED_EACH.firstOrNull { totalMs <= it * 5L + 50L } ?: (24 * 3_600_000L)
            marks = (1..(totalMs - 1) / each).filter { it * each < totalMs * 0.97 }.flatMap { n ->
                val says = when {
                    each >= 3_600_000L -> "${n * each / 3_600_000L} h"
                    each >= 60_000L -> "${n * each / 60_000L}\u2032"
                    else -> "${n * each / 1000L}\u2033"
                }
                val share = (n * each).toDouble() / totalMs
                listOf(Mark(-bed.dipOf(share), says), Mark(bed.tall - bed.heapOf(share), says))
            }
        }
        val size = 11f * resources.displayMetrics.density
        if (halfH < size * 20f) return
        markPaint.color = ColorUtils.setAlphaComponent(theme.tick, MARK_ALPHA)
        markPaint.strokeWidth = (cellSize * 0.45f).coerceAtLeast(2f)
        markPaint.textSize = size
        val drop = -(markPaint.ascent() + markPaint.descent()) / 2f
        // Read by whoever has it in their hand, whichever way up that is.
        canvas.save()
        if (bed.falls < 0) canvas.rotate(180f, cx, cy)
        for (mark in marks) {
            val y = cy + (mark.at * cellSize).toFloat()
            val x = cx + halfWidthAt(y)
            canvas.drawLine(x, y, x + cellSize * 2.6f, y, markPaint)
            canvas.drawText(mark.says, x + cellSize * 3.6f, y + drop, markPaint)
        }
        canvas.restore()
    }

    /**
     * The sand where it lies.
     *
     * A row that has sand to the left and to the right of a gap has it all
     * round, for the glass is round: the gap is the hollow in the top of it,
     * seen over its near edge, and what is seen there is its far side.
     */
    private fun paintSand(bed: SandBed) {
        val fill = bed.fill
        val cols = bed.cols
        for (j in 0 until bed.rows) {
            val row = j * cols
            var first = -1
            var last = -1
            for (k in row until row + cols) {
                val here = fill[k] >= seenAt[k]
                pixels[k] = if (here) palette[speckle[k].toInt()] else 0
                if (here) {
                    if (first < 0) first = k
                    last = k
                }
            }
            if (first < 0 || !bed.hollows) continue
            // The gap, which is the hollow, and not one grain missing here and there.
            var from = first
            while (from < last && pixels[from + 1] != 0) from++
            var to = last
            while (to > first && pixels[to - 1] != 0) to--
            for (k in first + 1 until last) if (pixels[k] == 0 && !bed.glass[k]) {
                val along = if (to > from) ((k - from) * ROUNDS / (to - from)).coerceIn(0, ROUNDS - 1) else ROUNDS / 2
                pixels[k] = shade[along * 4 + speckle[k]]
            }
        }
        // The neck is as full as what is over it.
        val neck = bed.neckRow * cols + bed.axis
        if (fill[neck - bed.falls * cols] > 0f) pixels[neck] = palette[speckle[neck].toInt()]
    }

    /**
     * The sand on its way down.
     *
     * It leaves the neck in a thread and falls as things do, so that the
     * further down it is the further apart its grains are, and for a long
     * count, where there is little of it, they can be told apart. Each is
     * where it would be by now, from when it was let through; how many there
     * are is how much was, for grains of [GRAIN].
     */
    private fun paintStream(bed: SandBed) {
        if (firstOut == lastOut) return
        val cell = cellMetres()
        val length = bed.courseLength
        val fall = fallsIn(length * cell)
        val speed = LEAVES_AT + GRAVITY * fall
        val each = cell / speed
        var out = firstOut
        var slot = Math.ceil((sandTime - fall) / each).toLong()
        val now = Math.floor(sandTime / each).toLong()
        while (slot <= now) {
            val left = slot * each
            while (out < lastOut && outAt[out % AIRBORNE] < left) out++
            if (out == lastOut) break
            val o = out % AIRBORNE
            val roll = scattered(slot)
            if (left > outAt[o] - outFor[o] && (roll and 0xFFFF) < 0x10000 * outOf[o] / outFor[o] * seenOf(cell) * each) {
                val at = (fallenIn(sandTime - left) / cell).toInt()
                if (at < length) {
                    var k = bed.course[at]
                    // Some of it strays, the more the further down.
                    if ((roll ushr 16 and 0xFF) < STRAY * at / length) {
                        val aside = if (roll and 0x1000000 != 0) 1 else -1
                        if (k % bed.cols + aside in 0 until bed.cols) k += aside
                    }
                    if (!bed.glass[k]) pixels[k] = palette[Sand.shadeFor((roll ushr 25) % 100)]
                }
            }
            slot++
        }
    }

    /**
     * The grains that run: down the heap, from where the thread comes down on
     * it to wherever they stay, and down the hollow to the middle.
     *
     * Both are round and are seen from the front, so they fan out over the
     * face of the one and draw in over the far side of the other. One in a
     * good many, and no faster than sand does run on sand, or there would be
     * nothing to follow.
     */
    private fun paintRunners(bed: SandBed) {
        val cell = cellMetres()
        val fall = fallsIn(bed.courseLength * cell)
        val oldest = max(0, lastOut - AIRBORNE)
        var out = lastOut - 1
        var slot = Math.floor(sandTime * RUNNERS).toLong()
        while (out >= oldest) {
            val set = slot / RUNNERS
            while (out >= oldest && outAt[out % AIRBORNE] - outFor[out % AIRBORNE] > set) out--
            if (out < oldest) break
            val o = out % AIRBORNE
            val roll = scattered(slot xor 0x5A5A5A)
            if (set <= outAt[o] && (roll and 0xFFFF) < 0x10000 * outOf[o] / outFor[o] * RUNS / RUNNERS) {
                val across = Math.cos(Math.PI * (roll ushr 16 and 0x7F) / 127.0)
                val share = sqrt((roll ushr 23 and 0xFF) / 255.0)
                run(bed, bed.falls, across, share, (sandTime - set - fall) * RUNS_AT / cell)
                run(bed, -bed.falls, across, share, (sandTime - set) * RUNS_AT / cell)
            }
            slot--
        }
    }

    /**
     * One of them, [gone] cells along its way in the bulb [below] the neck,
     * or over it for minus one: [across] of its distance from the middle to
     * the right, and [share] of the way to the edge from the middle, which is
     * where it stays in the one and where it came from in the other.
     */
    private fun run(bed: SandBed, below: Int, across: Double, share: Double, gone: Double) {
        if (gone < 0.0) return
        val heap = below == bed.falls
        val side = if (across < 0) -1 else 1
        // Out to where there is no more sand to run on.
        var edge = 0
        while (edge < bed.axis && topOf(bed, below, bed.axis + side * (edge + 1)) >= 0) edge++
        val from = (if (heap) gone else edge * share - gone).toInt()
        if (from < 1 || from > edge * share) return
        val row = topOf(bed, below, bed.axis + side * from)
        val k = row * bed.cols + bed.axis + Math.round(from * across).toInt()
        if (row < 0 || bed.glass[k]) return
        val other = (speckle[k] + 2) % 4
        pixels[k] = if (heap) palette[other] else shade[((1 + across) / 2 * ROUNDS).toInt().coerceIn(0, ROUNDS - 1) * 4 + other]
    }

    /** The row the sand in column [i] begins in, from over it, in the bulb [below] the neck; or minus one, of none. */
    private fun topOf(bed: SandBed, below: Int, i: Int): Int {
        var j = if (below == bed.falls) bed.neckRow + bed.falls else if (bed.falls > 0) 0 else bed.rows - 1
        repeat(bed.tall) {
            if (bed.fill[j * bed.cols + i] >= 0.5f) return j
            j += bed.falls
        }
        return -1
    }

    /** How many cells the grains of one unit of sand cover, side by side. */
    private fun seenOf(cell: Double): Double = Math.PI * cell * 1.5 / GRAIN

    /** A number that has nothing to do with the one before it. */
    private fun scattered(n: Long): Int {
        var h = (n xor (n ushr 32)).toInt() * -0x61c88647
        h = h xor (h ushr 15)
        h *= -0x7a143589
        return (h xor (h ushr 13)) and 0x7FFFFFFF
    }

    /** For the tests: the listener, to ask the sensor manager about. */
    internal fun sensorListenerForTest(): SensorEventListener = sensorListener

    /** For the tests: which way the sand falls, in view coordinates. */
    internal fun gravityForTest(): Pair<Float, Float> = gravityX to gravityY

    /** For the tests: the grid as it stands, how full each cell is. */
    internal fun cellsForTest(): FloatArray = bed?.fill?.copyOf() ?: FloatArray(0)

    /** For the tests: the sand itself, and what of it is in the air. */
    internal fun bedForTest(): SandBed? = bed
    internal fun airborneForTest(): Double = (firstOut until lastOut).sumOf { outOf[it % AIRBORNE] }
    internal fun upsetForTest(): Boolean = upset

    companion object {
        /**
         * How long the sand waits for a first reading after the sensor is
         * picked up again. At game rate one is due every twenty
         * milliseconds or so.
         */
        private const val READING_WAIT_MS = 500L

        /** What falls, falls by this, in metres and seconds; and comes out of the neck already going at this. */
        private const val GRAVITY = 9.81
        private const val LEAVES_AT = 0.1

        /** A grain of the sand there is in hourglasses, three tenths of a millimetre, in metres. */
        private const val GRAIN = 0.0003

        /** Of two hundred and fifty six grains, how many stray from the thread by the time they are down. */
        private const val STRAY = 40

        /** How many frames' sand can be in the air. */
        private const val AIRBORNE = 64

        /** How long unlooked at, and how far from where it should be, before the sand is put there and not poured. */
        private const val AWAY_MS = 400L
        private const val TURNED = 0.02

        /** The most that goes through the neck in one frame, of all there is, where it has some catching up to do. */
        private const val FLOOD = 0.004

        /** How much there has to be waiting before a glass on its side stops the clock, of all there is. */
        private const val STUCK = 0.0004

        /** How many cells sand that has been upset goes in a frame, and a finger takes it. */
        private const val GOES = 8
        private const val STIRS = 2

        /** How far into the shade the far side of the hollow is, how much of that the light makes up for, and in how many steps. */
        private const val HOLLOW = 0.42f
        private const val HOLLOW_ROUND = 0.62f
        private const val ROUNDS = 9

        /** How long the clock can be in seeing that the glass has been turned over: see [Hourglass.HOLD_MS]. */
        private const val TURNING_MS = 1500L

        /** The grains that are seen to run: one for so much sand, no more than so many to the second, and how fast, in metres. */
        private const val RUNS = 0.3
        private const val RUNNERS = 90.0
        private const val RUNS_AT = 0.12

        /** What the marks on the glass can be apart, in milliseconds: the first that makes no more than five of the count. */
        private val MARKED_EACH = longArrayOf(
            5_000L, 10_000L, 15_000L, 30_000L, 60_000L, 120_000L, 180_000L, 300_000L, 600_000L, 900_000L,
            1_800_000L, 3_600_000L, 2 * 3_600_000L, 3 * 3_600_000L, 6 * 3_600_000L
        )
        private const val MARK_ALPHA = 0x8C
    }
}
