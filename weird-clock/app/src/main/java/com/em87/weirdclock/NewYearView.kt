package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The last night of a year over the clocks that have no hands: the digits,
 * the sundial and the world.
 *
 * It snows over the whole of the screen, and what comes down lies along
 * the foot of it. And there being no hours to turn into grapes, the twelve
 * of them hang under the clock in a bunch, one more every minute, and one
 * less at every stroke, from the bottom of it up. On a phone on its side
 * there is no room under the clock, and they stand in the snow in a row,
 * and go from the first to the last. What is said on the dial is said over
 * them.
 *
 * It is laid over the clock and lets every touch through. On a dial there
 * is none of this: the dial does it itself, see [ClockView.newYear].
 */
class NewYearView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Whether the night is kept; and what time it is, as the clock tells it. */
    var kept = false
        set(value) {
            if (field == value) return
            field = value
            look()
        }
    var shownMs: () -> Long = { TimeKeeper.nowMs() }

    /** What it is laid over: a pale thing or a dark one, and whether it is turned down for the night. */
    var pale = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var dimmed = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private var snow: Snowfall? = null
    private val art by lazy { NewYearArt() }

    /** For the tests: the snow there is over this clock, if there is any; how many times it has been looked at; what was last said; and where a grape is. */
    internal fun snowForTest(): Snowfall? = snow
    internal var saidForTest: String? = null
        private set
    internal var looksForTest = 0
        private set

    internal fun placeForTest(n: Int): Pair<Float, Float> = placeOf(n).let { grapeX to grapeY }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    // ------------------------------------------------------ when it is drawn

    private var seen = false

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        seen = isVisible
        look()
    }

    override fun onDetachedFromWindow() {
        seen = false
        look()
        super.onDetachedFromWindow()
    }

    /**
     * Looked at again on the next second, whatever is found: what has come
     * to rest is to begin again by itself on the minute. And at the next
     * frame, that is asked for in drawing this one, if there is something
     * on the move. Not at all if there is nobody to see it.
     */
    private val again = object : Runnable {
        override fun run() {
            looksForTest++
            invalidate()
            if (seen && (kept || snow != null)) postDelayed(this, 1_000L - Math.floorMod(shownMs(), 1_000L))
        }
    }

    private fun look() {
        removeCallbacks(again)
        if (seen && (kept || snow != null)) post(again)
        if (seen && snow != null) listen() else stopListening()
    }

    private fun moving(): Boolean {
        val shown = shown()
        return snow?.moving(shown, SystemClock.uptimeMillis()) == true || (shown != null && NewYear.moving(shown))
    }

    private val midnights = NewYear.Nearest()
    private var midnightMs = 0L

    /** How long ago the year nearest to what the clock shows began, or null if it is not kept. */
    private fun shown(): Long? {
        if (!kept) return null
        val now = shownMs()
        midnightMs = midnights.to(now, java.util.TimeZone.getDefault())
        return now - midnightMs
    }

    /** The touch that goes to the clock under it: it snows for whoever is there. */
    fun touched() {
        snow?.wake(SystemClock.uptimeMillis())
        look()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val shown = shown()
        val room = max(width, height) >= ROOM_DP * density()
        // They stand in the snow, and it falls in front of them.
        if (shown != null && room) drawGrapes(canvas, shown)
        drawSnow(canvas, shown)
        if (shown != null && room) drawWords(canvas, shown)
        if (seen && moving()) {
            removeCallbacks(again)
            postOnAnimation(again)
        }
    }

    private fun density(): Float = resources.displayMetrics.density

    private fun drawSnow(canvas: Canvas, shown: Long?) {
        val unit = min(width, height) / 2f
        if (unit < 1f) return
        val fall = snow ?: if (!Snowfall.there(shown)) return else Snowfall((DEEP_DP * density() / unit).toDouble()).also {
            snow = it
            listen()
        }
        val there = fall.draw(
            canvas, width / 2f, height / 2f, unit, shown, SystemClock.uptimeMillis(),
            width to height, ::walls, tiltX, tiltY, pale, dimmed
        )
        if (there) return
        snow = null
        stopListening()
    }

    /** The four sides of the screen, as they are from the middle of it. */
    private fun walls() = DoubleArray(SnowGlobe.BINS) {
        val a = Math.toRadians((it + 0.5) * 360.0 / SnowGlobe.BINS)
        min(width / 2.0 / max(1e-9, abs(Math.cos(a))), height / 2.0 / max(1e-9, abs(Math.sin(a))))
    }

    private fun upright(): Boolean = height > width

    private var grapeX = 0f
    private var grapeY = 0f

    /** Where the [n]th to be eaten is, counted from nought. */
    private fun placeOf(n: Int) {
        val r = GRAPE_DP * density()
        if (upright()) {
            grapeX = width / 2f + PLACES[n].first * r
            grapeY = height * BUNCH_AT + PLACES[n].second * r
        } else {
            grapeX = width / 2f + (n - (PuertaDelSol.STROKES - 1) / 2f) * 2.05f * r
            grapeY = height - DEEP_DP * density() - 0.55f * r
        }
    }

    private fun drawGrapes(canvas: Canvas, shown: Long) {
        val r = GRAPE_DP * density()
        // From behind: those of a bunch that are over others hang behind them.
        for (n in PuertaDelSol.STROKES - 1 downTo 0) {
            // A row is filled as it is read, and eaten so. The last to come to a bunch is at the end of it, and is the first to go.
            val came = if (upright()) PuertaDelSol.STROKES - n else n + 1
            val left = NewYear.grape(if (shown < 0) came else n + 1, shown)
            placeOf(n)
            art.grape(canvas, grapeX, grapeY, r, if (upright()) -PLACES[n].first * 14f else 0f, left, dimmed)
        }
    }

    /** What is said: over the bunch, and where it was when there is none left of it; or in a row's case over everything. */
    private fun drawWords(canvas: Canvas, shown: Long) {
        val words = NewYear.words(shown) ?: return
        val text = NewYearArt.said(context, words, NewYear.yearOf(midnightMs))
        saidForTest = text
        val happy = words == NewYear.Words.HAPPY
        val y = when {
            !upright() -> OVER_DP * density()
            happy -> height * BUNCH_AT + 2.4f * GRAPE_DP * density()
            else -> height * WORDS_AT
        }
        art.say(
            canvas, text, width / 2f, y,
            (if (happy) 30f else 17f) * density(), width * 0.9f, NewYear.wordsSeen(shown), pale, dimmed
        )
    }

    // -------------------------------------------------------- which is down

    private var sensors: SensorManager? = null
    private var heard = 0
    private var lowX = 0f
    private var lowY = 0f
    private var lowZ = 0f
    private var tiltX = 0f
    private var tiltY = 1f

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val (x, y, z) = event.values
            if (heard == 0) {
                lowX = x
                lowY = y
                lowZ = z
            }
            heard++
            lowX = lowX * 0.92f + x * 0.08f
            lowY = lowY * 0.92f + y * 0.08f
            lowZ = lowZ * 0.92f + z * 0.08f
            val turned = ScreenAxes.rotationOf(this@NewYearView)
            tiltX = -ScreenAxes.right(turned, lowX, lowY) / SensorManager.GRAVITY_EARTH
            tiltY = ScreenAxes.up(turned, lowX, lowY) / SensorManager.GRAVITY_EARTH
            // Not until the smoothing has caught up with how the phone is held.
            if (heard < SETTLES) return
            val jolt = sqrt((x - lowX) * (x - lowX) + (y - lowY) * (y - lowY) + (z - lowZ) * (z - lowZ))
            if (snow?.jolted(jolt, SystemClock.uptimeMillis()) == true) look()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun listen() {
        if (sensors != null) return
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        heard = 0
        if (manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)) sensors = manager
    }

    private fun stopListening() {
        sensors?.unregisterListener(listener)
        sensors = null
    }

    companion object {
        /** How deep it lies along the foot of the screen at midnight: up to under the doors to the other cards. */
        private const val DEEP_DP = 24f

        /** How long a screen is to be for there to be room for them under the clock, or at the foot of it. */
        private const val ROOM_DP = 560f
        private const val GRAPE_DP = 13.5f

        /** Where the words are, and the top of the bunch under them, as parts of the screen's height. */
        private const val WORDS_AT = 0.722f
        private const val BUNCH_AT = 0.775f

        /** And how far down they are on a phone on its side, where there is nothing over the clock. */
        private const val OVER_DP = 28f

        private const val SETTLES = 8

        /** The twelve of them, from the end of the bunch up: two, three, four, and three at the shoulders. In grapes, from the middle of the uppermost. */
        private val PLACES: List<Pair<Float, Float>> = buildList {
            for ((row, many) in listOf(3 to 2, 2 to 3, 1 to 4, 0 to 3)) {
                for (i in 0 until many) add((i - (many - 1) / 2f) * 1.86f to row * 1.62f)
            }
        }
    }
}
