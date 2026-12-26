package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import java.nio.ByteBuffer
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Si nadie mira": a clock with one electron in it, as big as it is.
 *
 * On a ring of forty-seven millimetres an electron let go of whole comes
 * apart in a second and is whole again in a minute, and with twenty
 * femtoteslas through the ring, a mark further on: it is a minute hand. The
 * muon on the ring inside weighs two hundred and seven times as much and
 * takes an hour over it. The lights are where they are, at each second; the
 * wells, all that they have done. None of it is drawn from arithmetic about
 * the second: the phone solves the equation, and puts a light at every top of
 * the wave — see [QuantumRing].
 *
 * Touched, it is looked at, and spoilt: see [ElectronClock.look].
 */
class ElectronClockView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    val clock = ElectronClock()
    private val minuteWell = MinuteWell(clock.minute, 7_000.0, NIGHT)
    private val hourWell = HourWell(clock.hour, 576_000.0, EMBER)

    /** What somebody who has touched it has found. */
    var onLooked: ((ElectronClock.Look) -> Unit)? = null

    /** By how much its size is put right for a phone that does not know its own: see [R.string.electron_size_fit]. */
    var fit = 1f
        set(value) {
            field = value
            fitted()
        }

    private var middleX = 0f
    private var middleY = 0f
    private var ring = 0f
    private var ringOfHours = 0f

    /** A dp of the dial as it was drawn first, on a ring of a hundred and forty-two of them. */
    private var unit = 1f

    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.rgb(245, 237, 214) }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = IVORY }
    private val figurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = IVORY; typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL) }
    private val shadePaint = Paint()
    private val lightPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val spot = RectF()

    /** The hour the two were let go of whole at, by the phone's own time; and what that was from its zone. */
    private var oClock = Long.MIN_VALUE
    private var zoneMs = 0
    private var last = Long.MIN_VALUE

    /** The electron by the phone's own time, whatever this app's clocks have been set to go at. */
    private fun now() = TimeKeeper.phoneMs()

    /** Both of them put where they would be if nobody had looked; from [ms] on, or as if it had always been so. */
    fun setRight(ms: Long = Long.MIN_VALUE) {
        val at = Calendar.getInstance().apply { timeInMillis = now() }
        zoneMs = at.get(Calendar.ZONE_OFFSET) + at.get(Calendar.DST_OFFSET)
        val hour = at.get(Calendar.HOUR_OF_DAY)
        at.set(Calendar.MINUTE, 0)
        at.set(Calendar.SECOND, 0)
        at.set(Calendar.MILLISECOND, 0)
        oClock = at.timeInMillis
        clock.setRight(ms, oClock, hour)
        invalidate()
    }

    /** At the first look at the time, and after the phone has been put to another. */
    private fun keepTime(now: Long) {
        val moved = java.util.TimeZone.getDefault().getOffset(now)
        if (last != Long.MIN_VALUE && now >= last && now - last < JUMP_MS && moved == zoneMs) {
            last = now
            return
        }
        // Left for a while it has gone on by itself, and is where it was left: looked at, if it was.
        val wrong = last == Long.MIN_VALUE || now < last || moved != zoneMs
        last = now
        if (wrong) {
            setRight()
            minuteWell.forget()
            hourWell.forget()
            sets.clear()
        }
    }

    // ----------------------------------------------------------------- size

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val glass = resources.displayMetrics
        val side = min(MeasureSpec.getSize(widthMeasureSpec), min(glass.widthPixels, glass.heightPixels))
        val high = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) side else min(side, MeasureSpec.getSize(heightMeasureSpec))
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), high)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = fitted()

    private fun fitted() {
        if (width == 0 || height == 0) return
        middleX = width / 2f
        middleY = height / 2f
        // As big as it is, or as big as there is room for.
        val natural = MINUTE_MM / 2 * resources.displayMetrics.xdpi / MM_AN_INCH * fit
        ring = min(natural, min(width, height) / 2f * ROOM)
        ringOfHours = ring * HOUR_MM / MINUTE_MM
        unit = ring / 142f
        minuteWell.fit(middleX, middleY, ring, ringOfHours)
        hourWell.fit(middleX, middleY, ringOfHours, 0f)
        shadePaint.shader = RadialGradient(
            middleX, middleY, ring,
            intArrayOf(Color.BLACK, Color.argb(130, 0, 0, 0), 0, 0, Color.argb(48, 0, 0, 0), 0),
            floatArrayOf(0.02f, 0.2f * HOUR_MM / MINUTE_MM, 0.4f * HOUR_MM / MINUTE_MM, HOUR_MM / MINUTE_MM, HOUR_MM / MINUTE_MM, 1f),
            Shader.TileMode.CLAMP
        )
        invalidate()
    }

    /** Whether there is room on this phone for it to be as big as it is. */
    fun lifeSize(): Boolean = ring > 0f && ring >= MINUTE_MM / 2 * resources.displayMetrics.xdpi / MM_AN_INCH * fit - 0.5f

    // --------------------------------------------------------------- lights

    /** The lights of one second, or of one minute of the muon's: where they are, and of what colour. */
    private class Lights(val beat: Long, val at: DoubleArray, val ink: IntArray)

    private val sets = HashMap<QuantumRing, ArrayDeque<Lights>>()

    /** The last two lots there have been of them: the one going out is there still. */
    private fun lightsOf(ring: QuantumRing, now: Long, every: Long): List<Lights> {
        val put = ring.putAt(now)
        val beat = put + Math.floorDiv(now - put, every) * every
        val lots = sets.getOrPut(ring) { ArrayDeque() }
        if (lots.firstOrNull()?.beat != beat) {
            val places = ring.places(beat.toDouble())
            lots.addFirst(Lights(beat, DoubleArray(places.size) { places[it].at }, IntArray(places.size) { ofPhase(places[it].phase) }))
            while (lots.size > 2) lots.removeLast()
        }
        return lots
    }

    private fun drawLights(canvas: Canvas, lots: List<Lights>, now: Long, r: Float, size: Float, fadeMs: Double, rest: Double) {
        lots.forEachIndexed { i, lot ->
            val gone = exp(-(now - lot.beat) / fadeMs)
            val strong = if (i > 0) 0.8 * gone else rest + (1 - rest) * gone
            if (strong < 0.02) return@forEachIndexed
            val big = size * (if (lot.at.size == 1) 1.45f else 1f) * unit
            for (k in lot.at.indices) light(canvas, lot.at[k], r, big, lot.ink[k], strong)
        }
    }

    private fun light(canvas: Canvas, at: Double, r: Float, size: Float, ink: Int, strong: Double) {
        val a = 2 * PI * at
        val x = middleX + r * sin(a).toFloat()
        val y = middleY - r * cos(a).toFloat()
        spot.set(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
        val alpha = (255 * strong).toInt().coerceIn(0, 255)
        lightPaint.color = ink and 0xFFFFFF or (alpha shl 24)
        canvas.drawBitmap(GLOW, null, spot, lightPaint)
        lightPaint.color = Color.argb(alpha, 255, 255, 255)
        canvas.drawBitmap(CORE, null, spot, lightPaint)
    }

    // ----------------------------------------------------------------- draw

    /** Off the glass, with the page moved on to how it is read, it does not work: and takes up again from there. */
    private val seen = Rect()
    private var asleep = false

    /** Whether some of its past is still to be worked out. */
    private var working = true
    private val moved = ViewTreeObserver.OnScrollChangedListener { if (asleep && getGlobalVisibleRect(seen)) invalidate() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnScrollChangedListener(moved)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnScrollChangedListener(moved)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (ring <= 0f) return
        asleep = isAttachedToWindow && !getGlobalVisibleRect(seen)
        if (asleep) return
        val now = now()
        keepTime(now)
        // What has just been, and then as much of the past as there is time for in a frame.
        val until = System.nanoTime() + PAST_NS
        working = minuteWell.follow(now.toDouble(), until) or hourWell.follow(now.toDouble(), until)
        minuteWell.draw(canvas)
        hourWell.draw(canvas)
        canvas.drawCircle(middleX, middleY, ring, shadePaint)
        rimPaint.strokeWidth = 1.8f * unit
        rimPaint.alpha = 190
        canvas.drawCircle(middleX, middleY, ring, rimPaint)
        rimPaint.alpha = 150
        canvas.drawCircle(middleX, middleY, ringOfHours, rimPaint)
        drawMarks(canvas)
        drawLights(canvas, lightsOf(clock.hour, now, 60_000L), now, ringOfHours, 17f, 20_000.0, 0.6)
        drawLights(canvas, lightsOf(clock.minute, now, 1_000L), now, ring + LIGHTS_OUT * unit, 29f, 380.0, 0.45)
        found?.let { (at, hours, ms) ->
            if (now - ms < 1_600L) light(canvas, at, if (hours) ringOfHours else ring + LIGHTS_OUT * unit, 60f * unit, Color.WHITE, exp(-(now - ms) / 350.0))
        }
        // It goes down twenty points a second: half the frames of a phone are as many as are seen.
        if (isAttachedToWindow) if (working) postInvalidateOnAnimation() else postInvalidateDelayed(EVERY_MS)
    }

    private fun drawMarks(canvas: Canvas) {
        for (i in 0 until 60) {
            val a = 2 * PI * i / 60
            val five = i % 5 == 0
            markPaint.strokeWidth = (if (five) 1.6f else 1f) * unit
            markPaint.alpha = if (five) 217 else 107
            val from = ring + 13.5f * unit
            val to = ring + (if (five) 19.5f else 16.5f) * unit
            canvas.drawLine(
                middleX + from * sin(a).toFloat(), middleY - from * cos(a).toFloat(),
                middleX + to * sin(a).toFloat(), middleY - to * cos(a).toFloat(), markPaint
            )
        }
        figurePaint.textSize = 18.5f * unit
        val drop = (figurePaint.descent() + figurePaint.ascent()) / 2
        for (i in 1..12) {
            val a = 2 * PI * i / 12
            val r = ring + 34f * unit
            canvas.drawText(i.toString(), middleX + r * sin(a).toFloat(), middleY - r * cos(a).toFloat() - drop, figurePaint)
        }
    }

    // ---------------------------------------------------------------- touch

    private data class Found(val at: Double, val hours: Boolean, val ms: Long)

    private var found: Found? = null
    private var touchedAt = 0L
    private var touchedHours = false

    /** What it is looked at with, nought to one: nobody knows where it will turn up, and this does not either. */
    internal var lot: () -> Double = java.security.SecureRandom()::nextDouble

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val away = hypot(event.x - middleX, event.y - middleY)
                if (away > ring + 44f * unit) return false
                // The instant it is touched is when it is looked at. That it was a touch, and not the page being moved, is known when the finger is lifted.
                touchedAt = now() - (SystemClock.uptimeMillis() - event.eventTime).coerceIn(0L, 100L)
                touchedHours = away < ringOfHours
                return true
            }
            MotionEvent.ACTION_UP -> {
                lookAt(touchedAt, touchedHours)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** Somebody looks at the electron, or at the muon, as it was at [ms]. */
    fun lookAt(ms: Long = now(), hours: Boolean = false) {
        keepTime(now())
        val at = Calendar.getInstance().apply { timeInMillis = ms }
        val seconds = at.get(Calendar.SECOND) + at.get(Calendar.MILLISECOND) / 1000.0
        val look = clock.look(ms, hours, at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE), seconds, lot())
        found = Found(look.at, hours, ms)
        if (look.whole) setRight(ms)
        minuteWell.since(ms)
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        onLooked?.invoke(look)
        invalidate()
    }

    /** For the tests: how many lights the electron has at an instant. */
    internal fun lightsForTest(ms: Long): Int = lightsOf(clock.minute, ms, 1_000L).first().at.size
    internal fun workingForTest(): Boolean = working
    internal fun ringForTest(): Float = ring
    internal fun ringOfHoursForTest(): Float = ringOfHours
    internal fun unitForTest(): Float = unit

    companion object {
        /** The electron's ring and the muon's, across: so that the one takes a minute, and the other an hour. */
        val MINUTE_MM = QuantumRing.acrossMm(QuantumRing.ELECTRON_KG, ElectronClock.MINUTE_MS).toFloat()
        val HOUR_MM = QuantumRing.acrossMm(QuantumRing.MUON_KG, 60 * ElectronClock.MINUTE_MS).toFloat()

        private const val MM_AN_INCH = 25.4f
        private const val ROOM = 0.76f
        private const val LIGHTS_OUT = 6.5f
        private const val EVERY_MS = 26L
        private const val PAST_NS = 7_000_000L

        /** Further on than this since it was last drawn, the phone has been put to another time or this has not been looked at. */
        private const val JUMP_MS = 5_000L

        val IVORY = Color.rgb(245, 240, 225)

        private val NIGHT = ElectronWell.ink(
            0f to Color.rgb(6, 9, 18), 0.25f to Color.rgb(24, 46, 82), 0.55f to Color.rgb(96, 148, 184),
            0.8f to Color.rgb(240, 226, 182), 1f to Color.rgb(255, 253, 244)
        )
        private val EMBER = ElectronWell.ink(
            0f to Color.rgb(22, 6, 10), 0.25f to Color.rgb(88, 18, 30), 0.55f to Color.rgb(198, 66, 58),
            0.8f to Color.rgb(252, 190, 128), 1f to Color.rgb(255, 247, 230)
        )

        /** The colour of a phase: all of them as light and as strong as one another, and none at all is gold. OKLCH. */
        fun ofPhase(phase: Double): Int {
            val h = phase + 1.5
            val a = 0.185 * cos(h)
            val b = 0.185 * sin(h)
            val l = (0.76 + 0.3963377774 * a + 0.2158037573 * b).pow(3)
            val m = (0.76 - 0.1055613458 * a - 0.0638541728 * b).pow(3)
            val s = (0.76 - 0.0894841775 * a - 1.291485548 * b).pow(3)
            fun part(v: Double): Int {
                val c = v.coerceIn(0.0, 1.0)
                return (255 * (if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055)).toInt().coerceIn(0, 255)
            }
            return Color.rgb(
                part(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
                part(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
                part(-0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s)
            )
        }

        private fun smooth(from: Double, to: Double, x: Double): Double {
            val t = ((x - from) / (to - from)).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }

        private fun disc(of: (Double) -> Double): Bitmap {
            val side = 96
            val bytes = ByteArray(side * side) { i ->
                val d = hypot((i % side + 0.5) / side - 0.5, (i / side + 0.5) / side - 0.5) * 2
                (255 * of(d)).toInt().coerceIn(0, 255).toByte()
            }
            return Bitmap.createBitmap(side, side, Bitmap.Config.ALPHA_8).apply { copyPixelsFromBuffer(ByteBuffer.wrap(bytes)) }
        }

        /** A bulb: its body and the light about it; and the filament. */
        private val GLOW by lazy { disc { d -> smooth(0.24, 0.18, d) + exp(-d * d * 6.5) * 0.62 * (1 - smooth(0.75, 1.0, d)) } }
        private val CORE by lazy { disc { d -> 0.8 * exp(-d * d * 130) } }
    }
}
