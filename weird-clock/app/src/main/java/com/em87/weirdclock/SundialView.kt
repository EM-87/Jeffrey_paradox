package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A sundial, drawn from where the sun actually is.
 *
 * Nothing on this face is a decoration on a clock. The hour lines are a
 * projection that depends on the latitude you are standing at; the shadow
 * falls where the shadow falls; and after sunset there is no shadow and
 * therefore no time, which is the one thing about this instrument that
 * nobody would put in on purpose and that the whole face is here for.
 *
 * The arithmetic is [Sundial] and the sun is [SolarTime]. What is here is
 * the plate, the gnomon standing on it, the shadow and the furniture — the
 * numerals, the latitude cut into the rim and the motto, because a sundial
 * without a motto is a piece of garden equipment.
 *
 * Two ways to use it, and they are the two ways anybody uses a real one.
 * Standing still, the dial assumes it is laid out properly — noon towards
 * the pole — and just tells the time. In [compass] mode it is in your
 * hand and nothing is assumed: the shadow falls where the sun really puts
 * it, the engraved hour lines turn with the plate, and a mark on the rim
 * says which way the meridian is and goes green when you have found it.
 * The time is right at that one heading and wrong everywhere else, which
 * is what aligning a dial has always meant.
 */
class SundialView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {

    var theme: ClockTheme = ClockThemes.MIDNIGHT
        set(value) { field = value; invalidate() }

    /** Which of the three instruments this is. */
    var kind: Sundial.Kind = Sundial.Kind.HORIZONTAL
        set(value) { field = value; invalidate() }

    /** And the shape of its plate, which is only ever cosmetic. */
    var plate: Sundial.Plate = Sundial.Plate.ROUND
        set(value) { field = value; invalidate() }

    /**
     * Where you are standing.
     *
     * The one number a sundial cannot do without: it is the angle the
     * style stands at and it is inside every hour line. Defaulted rather
     * than left at nought, because nought is the equator and a horizontal
     * dial on the equator is a dial with no hours on it — a first run with
     * no fix yet would have opened on a broken instrument.
     */
    var latitude: Double = 40.0
        set(value) { field = value.coerceIn(-89.0, 89.0); invalidate() }

    var longitude: Double = 0.0
        set(value) { field = value; invalidate() }

    /** Whether the hours are cut in Roman numerals, as they always were. */
    var roman: Boolean = true
        set(value) { field = value; invalidate() }

    /** Whether the Latin motto is cut round the rim. */
    var motto: Boolean = true
        set(value) { field = value; invalidate() }

    /** Whether the half hours are marked between the hour lines. */
    var halfHours: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * Whether a second shadow lies where the first would if the sun kept
     * the clock's time — see [Prefs.SUNDIAL_CIVIL_SHADOW].
     */
    var civilShadow: Boolean = false
        set(value) { field = value; invalidate() }

    /**
     * Whether the dial is in your hand rather than on a table.
     *
     * With it off, the dial takes it on trust that somebody has laid it
     * out properly and simply tells the time. With it on, the phone's own
     * compass is asked which way it is pointing and the dial says whether
     * that is any good — which is the honest version, and the one that
     * makes this a thing you go outside with.
     */
    var compass: Boolean = false
        set(value) { field = value; invalidate() }

    /**
     * Whether the stone the dial is cut into is painted behind it.
     *
     * On everywhere in the app. Off on a home screen that would rather
     * have its wallpaper — see [WidgetKind].
     */
    var ground: Boolean = true
        set(value) { field = value; invalidate() }

    /** Which way the top of the phone is pointing, when anything knows. */
    var phoneBearing: Double? = null
        set(value) { field = value; invalidate() }

    /**
     * And how it is being held, which is the other half of that.
     *
     * The phone's own rotation matrix, nine numbers, as the sensor hands
     * it over: the plate's three axes in east-north-up terms. A bearing
     * alone says which way the dial is turned and takes it on trust that
     * it is lying flat, which is the one thing a phone in a hand is never
     * doing — see [Sundial.shadowOnPlate]. Null on a phone whose rotation
     * vector is not worth reading, and then the bearing alone is used and
     * flat is assumed, which is what this did for everybody.
     */
    var phoneOrientation: FloatArray? = null
        set(value) {
            field = value
            val at = android.os.SystemClock.elapsedRealtimeNanos()
            for (each in arrayOf(steady, window)) if (value == null) each.forget() else each.hear(value, at)
            invalidate()
        }

    /**
     * That, as the shadow takes it: steadied, and with the dial's weight —
     * see [Steady]. The arrow keeps the bearing as it comes: it is the
     * thing that tells you where north is, and is wanted quick.
     */
    private val steady = Steady()

    /** And as the nocturnal's window takes it, which is no weight to be carried — see [Sighting]. */
    private val window = Steady.window()

    /**
     * Whether the nocturnal can be held up to the sky, with the dial in the
     * hand — see [Sighting]: not on a phone on its side, where the clock is
     * put up to be looked at.
     */
    var held: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * How large the instrument is made, of the size it comes at.
     *
     * "No se puede hacer zoom en el noctulabio." By night two fingers open
     * it until its window onto the sky is all there is on the screen, and
     * the ring of hours is off it: held up, the whole phone is a window. By
     * day it stops with its rim at the edge of the screen — a dial is read
     * at its rim — and with the compass round it at the size it comes at;
     * and as the stars come out it goes from the one to the other. On its
     * side, where a calendar stands beside it, it is the size it comes at.
     */
    var zoom: Float = 1f
        set(value) {
            val next = if (value.isFinite()) value.coerceIn(ZOOM_LEAST, ZOOM_MOST) else 1f
            if (next == field) return
            field = next
            invalidate()
        }

    /** Told how large it has been made, when the fingers have done: for it to be so the next time. */
    var onZoomed: ((Float) -> Unit)? = null

    /** The most it can be opened by day, and by [night], nought to one. */
    private fun zoomRoom(night: Double): Float {
        val day = if (pointing()) 1f else DAY_ZOOM_MOST
        return day + (ZOOM_MOST - day) * night.toFloat()
    }

    /** Whether the compass goes round it, by day: held flat in the hand, to be turned to the meridian. */
    private fun pointing(): Boolean = compass && Sundial.pointable(kind)

    /** The instrument's radius on a view [side] across, with [night] of the night fallen. */
    private fun radiusOn(side: Float, night: Double): Float {
        val opened = if (held) zoom else 1f
        val day = side * minOf(opened, zoomRoom(0.0)) * (if (pointing()) POINTED_PLATE else PLATE)
        return day + (side * PLATE * opened - day) * night.toFloat()
    }

    /** The same as it is drawn, for the tests. */
    internal fun radiusForTest(): Float = radiusOn(min(width, height).toFloat(), Nocturnal.nightness(sky().altitude))

    /** Makes it [factor] times the size it is: of the size it is, and not the one it was once asked to be and has no room for now. */
    internal fun pinchBy(factor: Float) {
        if (!held || !factor.isFinite() || factor <= 0f) return
        val room = zoomRoom(Nocturnal.nightness(sky().altitude))
        zoom = (minOf(zoom, room) * factor).coerceIn(ZOOM_LEAST, room)
    }

    private var settling: android.animation.ValueAnimator? = null

    /** And back to the size it comes at, which two taps ask for. */
    private fun asItComes() {
        if (!held || zoom == 1f) return
        settling = android.animation.ValueAnimator.ofFloat(minOf(zoom, zoomRoom(Nocturnal.nightness(sky().altitude))), 1f).apply {
            duration = SETTLES_MS
            addUpdateListener { zoom = it.animatedValue as Float }
            start()
        }
        onZoomed?.invoke(1f)
    }

    /** Whether this touch has had two fingers in it, which a tap and a swipe have not. */
    private var pinched = false

    // Made when the first finger comes, for they want a thread that has
    // messages, and the widget's dial is drawn on one that has none.
    private val pincher by lazy {
        android.view.ScaleGestureDetector(
            context,
            object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                    pinchBy(detector.scaleFactor)
                    return true
                }

                override fun onScaleEnd(detector: android.view.ScaleGestureDetector) {
                    onZoomed?.invoke(zoom)
                }
            }
        ).apply { isQuickScaleEnabled = false }
    }

    private val tapper by lazy {
        android.view.GestureDetector(
            context,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                    asItComes()
                    return true
                }
            }
        ).apply { setIsLongpressEnabled(false) }
    }

    /**
     * Two fingers size it and two taps put it back. The first finger is
     * nobody's until there is a second: it may be the page being turned,
     * which is taken off it all the same.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (!held) return super.onTouchEvent(event)
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            pinched = false
            settling?.cancel()
            settling = null
        }
        pincher.onTouchEvent(event)
        if (event.pointerCount > 1 && !pinched) {
            pinched = true
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        tapper.onTouchEvent(event)
        return true
    }

    private val sighting = Sighting().apply {
        onFound = { performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY) }
        onRead = { performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    }

    /** For the tests. */
    internal fun sightingForTest(): Sighting = sighting

    /**
     * Whether the glass and the thermometer stand beside the dial.
     *
     * A garden dial was rarely on its own: the pedestal carried a weather
     * glass and a thermometer too, because between them the three answered
     * the three questions somebody stepping outside actually had. The
     * arithmetic is [WeatherGlass].
     */
    var instruments: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * What the sky is doing, handed in rather than looked up.
     *
     * The same rule every other view in this app follows — see
     * [ClockView.weather]. Nothing on this face ever touches the network;
     * [WeatherStore] is the one thing that does, and the activity is what
     * asks it.
     */
    var outside: Weather.Sky? = null
        set(value) { field = value; invalidate() }

    /** For the tests and the widget: pretend it is this instant. */
    internal var atMs: Long? = null
        set(value) { field = value; invalidate() }

    /**
     * The instant itself, and not the one the dials are shown.
     *
     * [TimeKeeper] hands every dial a time moved to the sun's when "solar
     * time" is switched on, which is how a dial with hands is made to keep
     * it. This face keeps it by being what it is: handed the moved time,
     * it worked out where the sun was at an instant that was already the
     * sun's, and the shadow stood out by the same amount again.
     */
    private fun nowMs(): Long = atMs ?: (TimeKeeper.nowMs() - TimeKeeper.solarOffsetMs)

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val rim = RectF()

    /**
     * A second path, for the shapes that are made of two shapes.
     *
     * The thermometer's glass and its liquid are each a tube joined to a
     * bulb, and each has to be one outline rather than two — a rounded
     * rectangle and a circle drawn separately leave the tube's bottom arc
     * running across the bulb. Unioning needs somewhere to put the other
     * half, and allocating a Path per frame is not that.
     */
    private val glassBulb = Path()
    private val CUT: Typeface = Typeface.create("serif", Typeface.BOLD)

    /**
     * What the dial knows this instant, worked out once.
     *
     * Every part of the drawing wants some of this and two of them want
     * the same thing, so it is asked once per frame rather than four
     * times — and, more to the point, so the shadow and the hour lines can
     * never be drawn from two different ideas of what time it is.
     */
    private class Sky(
        val hoursFromNoon: Double,
        /** The same, by the clock on the wall rather than by the sun. */
        val clockHoursFromNoon: Double,
        val altitude: Double,
        val azimuth: Double,
        val declination: Double,
        val dayOfYear: Int
    )

    private fun sky(): Sky {
        val ms = nowMs()
        val at = SolarTime.position(latitude, longitude, ms)
        val calendar = java.util.Calendar.getInstance().apply { timeInMillis = ms }
        val clock = calendar.get(java.util.Calendar.HOUR_OF_DAY) +
            calendar.get(java.util.Calendar.MINUTE) / 60.0 +
            calendar.get(java.util.Calendar.SECOND) / 3600.0
        return Sky(
            hoursFromNoon = SolarTime.hourAngleDeg(longitude, ms) / Sundial.DEGREES_PER_HOUR,
            clockHoursFromNoon = clock - 12.0,
            altitude = at.altitudeDeg,
            azimuth = at.azimuthDeg,
            declination = SolarTime.declinationDeg(ms),
            dayOfYear = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (ground) canvas.drawColor(theme.face)

        val sky = sky()
        // Smaller in the hand than on the table, and for a reason that is
        // not taste. The motto is cut round the rim at 1.06 of the plate
        // and its letters stand out to about 1.15; the compass ring was
        // drawn at 1.10, straight through the middle of the Latin, with
        // the arrow head sitting on a letter. There is no room to put the
        // ring outside the motto at full size — 1.20 of the plate plus the
        // arrow's nose is past the edge of the view — so the plate gives
        // up the difference, and enough of it for the arrow's letter to be
        // whole at either side of the screen. Nothing is dropped: outside,
        // pointing a phone at the sun, both are still there. By night there
        // is no ring, and the nocturnal has the room back — "en
        // calendario|noctulabio, el radio del mismo es mayor".
        val r = radiusOn(min(w, h), Nocturnal.nightness(sky.altitude))
        val cx = w / 2f
        // The gnomon stands on the noon line, and the whole fan opens away
        // from it — so the dial's centre is not the plate's centre. A
        // horizontal dial's foot sits low and its numerals run up and
        // round; a wall dial hangs the other way up, because the shadow
        // falls downward off a wall.
        val hangs = kind == Sundial.Kind.VERTICAL
        val cy = h / 2f + (if (hangs) -r * 0.30f else r * 0.30f)

        drawPlate(canvas, cx, h / 2f, r)
        // Before the early return below, because a dial that cannot work
        // where you are standing is still a pedestal with two working
        // instruments on it. Somebody on the equator with a flat dial has
        // more use for a thermometer than anybody.
        drawInstruments(canvas, cx, h / 2f, r, h)
        if (Sundial.collapses(kind, latitude)) {
            drawNoDial(canvas, cx, h / 2f, r)
            // The stars, though, are as good on the equator as anywhere.
            drawNight(canvas, cx, h / 2f, r, sky)
            return
        }
        drawHourLines(canvas, cx, cy, r, hangs)
        drawShadow(canvas, cx, cy, r, sky, hangs)
        drawGnomon(canvas, cx, cy, r, hangs)
        drawEngraving(canvas, cx, h / 2f, r, sky)
        drawNight(canvas, cx, h / 2f, r, sky)
        if (compass) drawCompass(canvas, cx, h / 2f, r, sky)
    }

    /**
     * After sunset the dial has no shadow and tells nothing; a nocturnal
     * does — see [Nocturnal] — and stands over the plate as the twilight
     * goes, all of it once the sun is ten degrees down.
     */
    private fun drawNight(canvas: Canvas, cx: Float, cy: Float, r: Float, sky: Sky) {
        val night = Nocturnal.nightness(sky.altitude)
        val reaches = if (night > 0.0) r else 0f
        if (night != nightDrawn || reaches != nightReaches) {
            nightDrawn = night
            nightReaches = reaches
            // Not from in here, where it is being drawn.
            onNight?.let { post(it) }
        }
        if (night <= 0.0) return
        val layer = if (night < 1.0) {
            canvas.saveLayerAlpha(cx - r * 1.02f, cy - r * 1.02f, cx + r * 1.02f, cy + r * 1.02f, (255 * night).toInt())
        } else {
            -1
        }
        rim.set(0f, 0f, width.toFloat(), height.toFloat())
        Nocturnal.draw(canvas, cx, cy, r, nowMs(), latitude, longitude, roman, theme, nocturnalPaints, inHand(), rim)
        nightsDrawn++
        if (layer >= 0) canvas.restoreToCount(layer)
    }

    /** How the nocturnal is held up to the sky at this frame, or null for one that stands. */
    private fun inHand(): Sighting.Shown? {
        if (!compass || !held || phoneOrientation == null) {
            sighting.putDown()
            return null
        }
        val at = android.os.SystemClock.elapsedRealtimeNanos()
        val stands = Nocturnal.armAngle(Nocturnal.Sky(nowMs(), latitude, longitude), nocturnalPaints.place)
        val shown = sighting.step(window.at(at), latitude, stands, at)
        // Still on its way to where the phone is held, or the arm swinging: the next frame too.
        if (shown != null && (sighting.moving || !window.settled())) postInvalidateOnAnimation()
        return shown
    }

    /**
     * How many times the night has been worked out and drawn, for the
     * tests: never by day, when it would be four hundred stars carried to
     * the date to be drawn at nothing.
     */
    internal var nightsDrawn = 0
        private set

    private val nocturnalPaints by lazy { Nocturnal.Paints() }

    /** How much of the nocturnal was over the dial when it was last drawn, and how far from the middle it went. */
    internal var nightDrawn = 0.0
        private set
    private var nightReaches = 0f

    /** Told, after it has been drawn, that there is more of the night on the screen or less: for what stands over it — see [nightAt]. */
    var onNight: Runnable? = null

    /** How much of the night is behind something at ([x], [y]) that is [across] wide: nought on the page, one on the nocturnal when all of it is out. */
    fun nightAt(x: Float, y: Float, across: Float): Float {
        val from = kotlin.math.hypot(x - width / 2f, y - height / 2f)
        return ((nightReaches - from) / across + 0.5f).coerceIn(0f, 1f) * nightDrawn.toFloat()
    }

    // ------------------------------------------------------------- plate

    /**
     * The plate itself: round, square or eight-sided.
     *
     * Cosmetic, and the only thing on this face that is. All three turn up
     * on real dials for reasons of stone-cutting rather than astronomy —
     * an octagon is what you get when a square is too plain and a circle
     * too much work.
     */
    private fun drawPlate(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        platePath(cx, cy, r)
        fill.color = plateColour()
        canvas.drawPath(path, fill)
        line.color = theme.rim
        line.strokeWidth = r * 0.035f
        canvas.drawPath(path, line)
    }

    /**
     * The stone, which is the theme's face lifted a little.
     *
     * A dial that is exactly the colour of the page it is on is not an
     * object, it is a drawing on the page — and this face more than any
     * other has to read as a thing standing in the light.
     */
    private fun plateColour(): Int {
        val face = theme.face
        val pale = ClockThemes.isPaleFace(theme)
        fun mix(shift: Int): Int {
            val c = (face shr shift) and 0xFF
            val to = if (pale) 0 else 255
            return (c + (to - c) * 0.10f).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun platePath(cx: Float, cy: Float, r: Float) {
        path.reset()
        when (plate) {
            Sundial.Plate.ROUND -> path.addCircle(cx, cy, r, Path.Direction.CW)
            Sundial.Plate.SQUARE -> {
                val s = r * 0.92f
                path.addRect(cx - s, cy - s, cx + s, cy + s, Path.Direction.CW)
            }
            Sundial.Plate.OCTAGON -> {
                for (i in 0 until 8) {
                    // Flat side at the top, which is how a cut stone sits.
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val x = cx + (r * cos(a)).toFloat()
                    val y = cy + (r * sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
        }
    }

    // -------------------------------------------------------- hour lines

    /**
     * The fan, and the numbers at the end of it.
     *
     * Every line runs from the gnomon's foot outward, and where it lands
     * is [Sundial.lineAngle] and nothing else. The noon line is drawn
     * heavier because it is the one line on a real dial that is a
     * different thing — the meridian, cut deeper, often in a different
     * stone.
     */
    private fun drawHourLines(canvas: Canvas, cx: Float, cy: Float, r: Float, hangs: Boolean) {
        val px = width / 2f
        val py = height / 2f
        for (h in Sundial.hourLines(kind, latitude)) {
            val a = Sundial.lineAngle(kind, latitude, h.toDouble())
            val noon = h == 0
            val reach = edge(cx, cy, a, hangs, px, py, r * RIM)
            line.color = theme.tick
            line.alpha = if (noon) 255 else 190
            line.strokeWidth = r * (if (noon) 0.024f else 0.013f)
            strokeAlong(canvas, cx, cy, a, r * 0.05f, reach, hangs)
            drawHourNumber(canvas, cx, cy, a, h, hangs, reach + r * 0.075f)
        }
        if (!halfHours) return
        // Short marks near the rim rather than a second fan out of the
        // middle: half hours are a subdivision of the scale and belong on
        // the scale, and a full-length line for each was a dial with
        // twice as many hours on it as it has.
        line.color = theme.minorTick
        line.alpha = 160
        line.strokeWidth = r * 0.009f
        val most = Sundial.readableHours(kind, latitude)
        var h = -most + 0.5
        while (h < most) {
            val a = Sundial.lineAngle(kind, latitude, h)
            val to = edge(cx, cy, a, hangs, px, py, r * RIM)
            strokeAlong(canvas, cx, cy, a, to - r * 0.10f, to, hangs)
            h += 1.0
        }
        line.alpha = 255
    }

    /**
     * How far along a line from the gnomon's foot the plate's edge is.
     *
     * The reason this exists rather than a fixed radius: the foot is not
     * the middle of the plate. It sits well off centre — that is what
     * makes the fan open away from it — so a numeral placed at the same
     * distance along every line lands near the rim at six o'clock and in
     * a heap in the middle at noon, which is what it did. Every numeral
     * belongs where its own line reaches the edge, which is where a mason
     * would have cut it.
     *
     * The plate is treated as its inscribed circle even when it is a
     * square: the difference is a few per cent at the corners, and the
     * numerals sit inside the rim in either case.
     */
    private fun edge(
        cx: Float, cy: Float, degrees: Double, hangs: Boolean,
        px: Float, py: Float, radius: Float
    ): Float {
        val a = Math.toRadians(degrees - 90.0 + if (hangs) 180.0 else 0.0)
        val dx = cos(a)
        val dy = sin(a)
        val ox = (cx - px).toDouble()
        val oy = (cy - py).toDouble()
        // |o + t·d| = radius, with d a unit vector, so t is the positive
        // root of t² + 2(o·d)t + (o·o − radius²).
        val b = ox * dx + oy * dy
        val c = ox * ox + oy * oy - radius.toDouble() * radius
        val disc = b * b - c
        if (disc <= 0.0) return radius
        return (-b + kotlin.math.sqrt(disc)).toFloat()
    }

    /**
     * A line out of the gnomon's foot at [degrees] from the noon line,
     * clipped to the plate.
     *
     * The clipping is what makes the fan look like it was cut into the
     * stone rather than drawn over it, and it is why the plate is a path
     * and not a rectangle.
     */
    private fun strokeAlong(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        degrees: Double,
        from: Float,
        to: Float,
        hangs: Boolean
    ) {
        // Noon points up the plate on a dial you look down at, and down
        // one you look up at: a wall dial's shadow falls off the bottom of
        // its gnomon.
        val a = Math.toRadians(degrees - 90.0 + if (hangs) 180.0 else 0.0)
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        canvas.save()
        platePath(width / 2f, height / 2f, min(width, height) * 0.42f)
        canvas.clipPath(path)
        canvas.drawLine(cx + dx * from, cy + dy * from, cx + dx * to, cy + dy * to, line)
        canvas.restore()
    }

    /** The hour, in Roman if this face is being itself. */
    private fun drawHourNumber(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        degrees: Double,
        hoursFromNoon: Int,
        hangs: Boolean,
        at: Float
    ) {
        val hour = ((12 + hoursFromNoon) + 11) % 12 + 1
        val text = if (roman) Roman.of(hour) else "$hour"
        val a = Math.toRadians(degrees - 90.0 + if (hangs) 180.0 else 0.0)
        val r = min(width, height) * 0.42f
        val x = cx + (cos(a) * at).toFloat()
        val y = cy + (sin(a) * at).toFloat()
        // Off the stone: a numeral whose line reaches the edge so close to
        // the corner that its number would sit outside gets no number,
        // which is what a mason would have done.
        if (kotlin.math.hypot(x - width / 2f, y - height / 2f) > r * 0.99f) return
        ink.typeface = CUT
        ink.textAlign = Paint.Align.CENTER
        ink.textSize = r * 0.11f
        ink.color = theme.numeral
        canvas.drawText(text, x, y + ink.textSize * 0.36f, ink)
    }

    // ------------------------------------------------------- the shadow

    /**
     * The plate's three axes in the world, from whatever the phone knows.
     *
     * A rotation matrix's columns are the device's own axes in east,
     * north and up — x to the right of the screen, y out of its top, z
     * out of its face — which is exactly what a plate lying on the glass
     * has. With no matrix the bearing is all there is and the plate is
     * taken to be flat, which is what this assumed about every phone
     * until the tilt was asked for.
     */
    private fun plateAxes(): Array<DoubleArray>? {
        val m = if (phoneOrientation == null) null else steady.at(android.os.SystemClock.elapsedRealtimeNanos())
        if (m != null && m.size >= 9) {
            return arrayOf(
                doubleArrayOf(m[0].toDouble(), m[3].toDouble(), m[6].toDouble()),
                doubleArrayOf(m[1].toDouble(), m[4].toDouble(), m[7].toDouble()),
                doubleArrayOf(m[2].toDouble(), m[5].toDouble(), m[8].toDouble())
            )
        }
        return phoneBearing?.let { Sundial.levelPlate(it) }
    }

    /** For the tests: the plate's axes as the phone is holding it. */
    internal fun plateAxesForTest(): Array<DoubleArray>? = plateAxes()

    /** For the tests: how far off the meridian the arrow was last drawn, in degrees. */
    internal var arrowOffForTest: Double? = null
        private set

    /**
     * The shadow of the style, which is the only moving part.
     *
     * A wedge rather than a line, and it spreads as it goes: a real
     * shadow's edge is soft because the sun is half a degree wide, and the
     * further from the thing casting it the softer it gets. Drawn in three
     * passes for that, the same way the hands' shadows are — see
     * [HandShadow], and for the same reason, which is that a mask filter
     * is one call and is among the things a hardware canvas declines.
     */
    private fun drawShadow(
        canvas: Canvas, cx: Float, cy: Float, r: Float, sky: Sky, hangs: Boolean
    ) {
        shadowRay = null
        clockShadowRay = null
        // Held in the hand, the shadow goes where the sun really puts it.
        //
        // It used to be drawn on the hour line for the time whatever the
        // phone was doing, and *faded* while the phone was not pointed at
        // the sun — a drawing apologising for itself. What a dial does
        // instead is stay still: the shadow keeps its place in the world
        // and the engraved lines sweep past under it as the plate turns,
        // so the time is right at the one heading where the two agree and
        // wrong everywhere else. Which is the whole of what aligning a
        // dial means, and the only thing that makes the compass worth
        // having — see [Sundial.trueShadowAngle].
        //
        // Worked out from where the style actually is rather than by
        // swinging the engraved line — see [Sundial.shadowOnPlate]. The
        // difference is the tilt: a phone is never flat, and a tilted
        // plate carries its style with it, so the shadow moves by rather
        // less than the turn and by something at all when the phone is
        // only leaned. Without that the mode was a picture being spun.
        val pointing = compass && Sundial.pointable(kind) && phoneBearing != null
        val held = if (!pointing) null else plateAxes()
        // Still on its way to where the phone is held: the next frame too.
        if (held != null && !steady.settled()) postInvalidateOnAnimation()

        // The clock's shadow first, so the sun's lies over it where they
        // cross: the sun's is the one that is really there.
        //
        // Cast by a sun that is not: the one there would be if it kept the
        // time on the phone — the same declination, and an hour angle read
        // off the clock instead of off the sky. Only while the real one is
        // up, because a dial that shows a shadow after sunset is telling
        // the one lie a dial cannot tell.
        if (civilShadow && sky.altitude > 0.0) {
            val clockSun = SolarTime.positionAt(
                latitude, sky.clockHoursFromNoon * Sundial.DEGREES_PER_HOUR, sky.declination
            )
            val onTheLine = Sundial.shadowAngle(
                kind, latitude, sky.clockHoursFromNoon, clockSun.altitudeDeg, sky.declination
            )
            // In the hand its length is the real one too: see below.
            val tip =
                if (onTheLine == null || held == null) null
                else Sundial.shadowTipOnPlate(
                    clockSun.altitudeDeg, clockSun.azimuthDeg, held[0], held[1], held[2], latitude
                )
            val angle = when {
                onTheLine == null -> null
                held == null -> onTheLine
                else -> tip?.get(0)
            }
            if (angle != null) {
                clockShadowRay = drawWedge(
                    canvas, cx, cy, r, angle,
                    if (tip == null) Sundial.shadowReach(clockSun.altitudeDeg) else Sundial.shadowReachInHand(tip[1]),
                    hangs, CLOCK_SHADOW, CLOCK_SHADOW_ALPHA
                )
            }
        }

        val ideal = Sundial.shadowAngle(
            kind, latitude, sky.hoursFromNoon, sky.altitude, sky.declination
        ) ?: return
        // And as long as the sun really makes it, held in the hand: by
        // how high the sun stands over the plate, which leaning the
        // phone changes, and not over the horizon, which it does not —
        // see [Sundial.shadowTipOnPlate]. On a table it is as long as
        // the diagram has always drawn it.
        val tip =
            if (held == null) null
            else Sundial.shadowTipOnPlate(
                sky.altitude, sky.azimuth, held[0], held[1], held[2], latitude
            ) ?: return
        shadowRay = drawWedge(
            canvas, cx, cy, r, tip?.get(0) ?: ideal,
            if (tip == null) Sundial.shadowReach(sky.altitude) else Sundial.shadowReachInHand(tip[1]),
            hangs, BLACK, 70
        )
    }

    /**
     * One shadow: a wedge from the foot of the style, in [colour].
     *
     * Comes back with where it was drawn — its foot, its direction and
     * how far it goes — for whoever wants to walk down it.
     */
    private fun drawWedge(
        canvas: Canvas, cx: Float, cy: Float, r: Float,
        angle: Double, share: Float, hangs: Boolean, colour: Int, darkest: Int
    ): FloatArray {
        val reach = share * r * Sundial.FULL_REACH
        val a = Math.toRadians(angle - 90.0 + if (hangs) 180.0 else 0.0)
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        val nx = -dy
        val ny = dx
        canvas.save()
        platePath(width / 2f, height / 2f, r)
        canvas.clipPath(path)
        // The far end goes out rather than stopping.
        //
        // It used to be cut straight across, and on a photograph of the
        // dial that is what it looked like: a black tapered plank lying
        // on the stone with a sawn end. A shadow has no such edge. The
        // sun is half a degree wide, so every edge of it is a penumbra —
        // and the tip is the furthest point from the thing casting it,
        // which makes it the softest part of the whole shape, not the
        // hardest. The sides were already soft, drawn in three spreading
        // passes; only the end was not, and being the only hard line in
        // the picture is what made it the thing the eye landed on.
        //
        // A gradient down the shadow's own length rather than a rounded
        // cap: a cap would be a shape, and what is wanted is the absence
        // of one.
        fill.shader = android.graphics.LinearGradient(
            cx, cy, cx + dx * reach, cy + dy * reach,
            intArrayOf(colour, colour, colour and 0xFFFFFF),
            floatArrayOf(0f, TIP_FADE, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        for (pass in 0 until 3) {
            val spread = r * (0.030f + pass * 0.022f)
            fill.color = colour
            fill.alpha = darkest - pass * 18 * darkest / 70
            path.reset()
            path.moveTo(cx + nx * spread * 0.55f, cy + ny * spread * 0.55f)
            path.lineTo(cx + dx * reach + nx * spread, cy + dy * reach + ny * spread)
            path.lineTo(cx + dx * reach - nx * spread, cy + dy * reach - ny * spread)
            path.lineTo(cx - nx * spread * 0.55f, cy - ny * spread * 0.55f)
            path.close()
            canvas.drawPath(path, fill)
        }
        fill.shader = null
        fill.alpha = 255
        canvas.restore()
        return floatArrayOf(cx, cy, dx, dy, reach)
    }

    /**
     * Where the shadow was last drawn: its foot, its direction and how
     * far it goes.
     *
     * Only so a test can walk down it and measure how dark it is at each
     * step. Working the same geometry out again in the test would be a
     * test of a copy of the arithmetic rather than of the picture, and
     * the fault this was written for was in the picture.
     */
    internal var shadowRay: FloatArray? = null
        private set

    /** And the clock's shadow, when there is one — see [civilShadow]. */
    internal var clockShadowRay: FloatArray? = null
        private set

    /** For the tests: how far round the day the sun is, in hours from noon. */
    internal fun hoursFromNoonForTest(): Double = sky().hoursFromNoon

    // -------------------------------------------------------- the gnomon

    /**
     * The gnomon: a triangle standing on the noon line, its upper edge —
     * the style — at the latitude.
     *
     * Drawn flat rather than in perspective on purpose. A perspective
     * gnomon is a picture of a sundial; a flat one, standing on the line
     * it belongs to at the angle it belongs at, is a diagram of one, and
     * a diagram is what you can actually read a shadow off.
     */
    private fun drawGnomon(canvas: Canvas, cx: Float, cy: Float, r: Float, hangs: Boolean) {
        // The plate is the clip and the gnomon is what gets drawn, so the
        // two cannot share the scratch path — they did once, and what
        // came out was the plate's own outline stroked in the gnomon's
        // ink, which looks enough like a design to survive a glance.
        canvas.save()
        platePath(width / 2f, height / 2f, r)
        canvas.clipPath(path)

        // Seen from above, which is how the rest of the plate is drawn: a
        // gnomon in plan is a thin wedge lying along the noon line, wide
        // at the foot and coming to a point where the style ends. Drawn
        // in elevation instead — a right triangle standing up off the
        // plate — it covered a quarter of the dial and pointed at three
        // o'clock, which is a picture of a sundial photographed from the
        // side laid over a plan of one.
        val a = Math.toRadians(-90.0 + if (hangs) 180.0 else 0.0)
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        val nx = -dy
        val ny = dx
        val long = r * 0.52f
        val wide = r * 0.055f
        gnomon.reset()
        gnomon.moveTo(cx + nx * wide, cy + ny * wide)
        gnomon.lineTo(cx + dx * long, cy + dy * long)
        gnomon.lineTo(cx - nx * wide, cy - ny * wide)
        gnomon.close()
        fill.color = theme.rim
        fill.alpha = 235
        canvas.drawPath(gnomon, fill)
        line.color = theme.tick
        line.alpha = 255
        line.strokeWidth = r * 0.010f
        canvas.drawPath(gnomon, line)
        fill.alpha = 255
        canvas.restore()
        // The foot itself, which is the point every hour line runs from
        // and the one place on the plate a reader has to be able to find.
        fill.color = theme.tick
        canvas.drawCircle(cx, cy, r * 0.020f, fill)
    }

    private val gnomon = Path()

    // ---------------------------------------------------- the engraving

    /**
     * What is cut into the stone: the motto, and nothing else.
     *
     * It was the latitude and the date as well. Asked for from a phone:
     * take them off. The latitude is in the angle of the style for anyone
     * who can read one, and a date is a thing no sundial was ever asked
     * to say. The motto stays, because it is what a real dial has that
     * does not tell the time, and that is the point of it — somebody who
     * chooses a clock that stops working when a cloud goes over is not
     * choosing it to find out what time it is.
     */
    private fun drawEngraving(canvas: Canvas, cx: Float, cy: Float, r: Float, sky: Sky) {
        ink.typeface = CUT
        if (!motto) return
        // Round the rim, the way it is cut. Upright text under a dial is a
        // caption; text following the edge is an inscription.
        rim.set(cx - r * 1.06f, cy - r * 1.06f, cx + r * 1.06f, cy + r * 1.06f)
        path.reset()
        path.addArc(rim, 130f, 280f)
        ink.textAlign = Paint.Align.CENTER
        ink.textSize = r * 0.088f
        ink.color = theme.minorTick
        canvas.drawTextOnPath(Sundial.motto(sky.dayOfYear), path, 0f, 0f, ink)
    }

    /**
     * The latitude, the way a mason cuts it: degrees, minutes and which
     * side of the equator. Never a decimal — nobody has ever put a decimal
     * point on a sundial. Only on a plate that cannot be a dial where you
     * are, to say why — see [drawNoDial].
     */
    private fun latitudeLabel(): String {
        val south = latitude < 0
        val total = abs(latitude)
        val degrees = total.toInt()
        val minutes = ((total - degrees) * 60.0).toInt()
        return "$degrees° $minutes′ ${if (south) "S" else "N"}"
    }

    // ----------------------------------------------------- the pedestal

    /**
     * The weather glass and the thermometer, standing under the plate.
     *
     * Under it and not on it. Everything already cut into the plate is
     * part of the instrument — the hour lines are a projection, the
     * latitude is what the projection was made for — and a needle sitting
     * among them would read as one more thing the sun does. On the
     * pedestal below, they read as what they are: two other instruments,
     * bolted to the same post, answering the two other questions somebody
     * stepping outside has.
     *
     * Below on a wall dial as well, where the fan hangs the other way
     * up — the same two instruments in the same place, because the
     * alternative was above the plate and above the plate is where the
     * motto is cut.
     *
     * The arithmetic — where the needle points, how full the tube is, and
     * which of the five words is engraved under the needle — is
     * [WeatherGlass], so all of it can be checked without a screen.
     */
    private fun drawInstruments(
        canvas: Canvas, cx: Float, cy: Float, r: Float, h: Float
    ) {
        if (!instruments) return
        val sky = outside ?: return
        if (!WeatherGlass.readable(sky)) return
        // What is left under the plate. A view no taller than it is wide
        // has none, and two instruments squeezed into nothing is worse
        // than two instruments nobody asked for.
        val room = h - (cy + r)
        if (room < r * 0.42f) return
        val box = min(r * 0.62f, room * 0.78f)
        val top = cy + r + (room - box) * 0.40f
        val bottom = top + box
        // Going, as the dial is opened out over the room they stand in.
        val alpha = (WeatherGlass.ink(sky) * ((room / r - 0.42f) / 0.1f).coerceIn(0f, 1f)).toInt()
        drawGlass(canvas, cx - r * 0.46f, top, bottom, box, sky, alpha)
        drawThermometer(canvas, cx + r * 0.46f, top, bottom, box, sky, alpha)
    }

    /**
     * The glass: a column of mercury standing in its cistern, and the
     * plate behind its top.
     *
     * A needle on an arc was an aneroid, which is two hundred years
     * younger than the barometer a sundial's garden had: Torricelli's
     * tube of mercury, standing in a cistern of it, with a plate engraved
     * in inches behind the top. Its thirty inches are drawn as a plate
     * over the last three and a break in the glass below it, which is how
     * a drawing says that a long thing has been shortened to fit.
     *
     * Where the top stands is [WeatherGlass.inches]: the pressure, the
     * temperature on the thermometer beside it, and the gravity where the
     * dial stands, as a real column would stand. The word above is the
     * one it stands against, and the number below is the pressure itself.
     */
    private fun drawGlass(
        canvas: Canvas, x: Float, top: Float, bottom: Float, box: Float,
        sky: Weather.Sky, alpha: Int
    ) {
        val hPa = sky.pressureHpa.value ?: return
        val celsius = sky.temperatureC.value ?: return
        val stands = WeatherGlass.inches(hPa, celsius, latitude)
        val baseY = bottom - box * 0.30f
        val tubeTop = top + box * 0.14f
        val wide = box * 0.050f
        val glass = box * 0.022f
        // The plate: 31 inches at its head, 28 at its foot.
        val plateTop = tubeTop + box * 0.03f
        val plateBottom = tubeTop + box * 0.40f
        // The cistern, wider than the tube and squarer than a bulb: a
        // cup the tube stands in, not a reservoir at the end of it.
        val cupWide = box * 0.125f
        val cupHigh = box * 0.085f
        // The break, a slanted band across the glass between the plate
        // and the cup, where the twenty-seven inches nobody reads are.
        val breakY = (plateBottom + baseY - cupHigh) / 2f
        val gap = box * 0.030f
        val slant = box * 0.045f

        ink.typeface = CUT
        ink.textAlign = Paint.Align.CENTER
        ink.color = theme.numeral
        // The word above the column, where a maker's name went.
        ink.alpha = (alpha * 0.85f).toInt()
        ink.textSize = box * 0.155f
        canvas.drawText(
            resources.getStringArray(R.array.barometer_legend)[WeatherGlass.legend(stands)],
            x, top + box * 0.10f, ink
        )

        breakBand.reset()
        breakBand.moveTo(x - wide * 3f, breakY - gap / 2f + slant)
        breakBand.lineTo(x + wide * 3f, breakY - gap / 2f - slant)
        breakBand.lineTo(x + wide * 3f, breakY + gap / 2f - slant)
        breakBand.lineTo(x - wide * 3f, breakY + gap / 2f + slant)
        breakBand.close()

        // The glass and the cup as one shape, broken, and stroked once.
        line.color = theme.numeral
        line.alpha = alpha
        line.strokeWidth = glass
        path.reset()
        rim.set(x - wide, tubeTop, x + wide, baseY)
        path.addRoundRect(rim, wide, wide, Path.Direction.CW)
        glassBulb.reset()
        rim.set(x - cupWide, baseY - cupHigh, x + cupWide, baseY + cupHigh)
        glassBulb.addRoundRect(rim, cupHigh * 0.45f, cupHigh * 0.45f, Path.Direction.CW)
        path.op(glassBulb, Path.Op.UNION)
        path.op(breakBand, Path.Op.DIFFERENCE)
        canvas.drawPath(path, line)

        // The plate's marks, at every half inch and longer at the whole.
        line.strokeWidth = box * 0.015f
        var mark = WeatherGlass.LOW_INCHES
        while (mark <= WeatherGlass.HIGH_INCHES + 1e-9) {
            val y = plateBottom - (plateBottom - plateTop) * WeatherGlass.rise(mark)
            val whole = abs(mark - Math.round(mark)) < 1e-9
            canvas.drawLine(x - wide * (if (whole) 2.6f else 1.9f), y, x - wide * 1.25f, y, line)
            mark += 0.5
        }

        // And the mercury: the cup full, the column up to where it
        // stands, broken where the glass is. Its top is round, because
        // mercury does not wet glass and stands up in a dome.
        fill.color = theme.numeral
        fill.alpha = alpha
        val inset = glass * 0.5f
        val level = plateBottom - (plateBottom - plateTop) * WeatherGlass.rise(stands)
        path.reset()
        rim.set(x - wide * 0.42f, level, x + wide * 0.42f, baseY)
        path.addRoundRect(rim, wide * 0.42f, wide * 0.42f, Path.Direction.CW)
        glassBulb.reset()
        rim.set(x - cupWide + inset, baseY - cupHigh * 0.35f, x + cupWide - inset, baseY + cupHigh - inset)
        glassBulb.addRoundRect(rim, cupHigh * 0.30f, cupHigh * 0.30f, Path.Direction.CW)
        path.op(glassBulb, Path.Op.UNION)
        path.op(breakBand, Path.Op.DIFFERENCE)
        canvas.drawPath(path, fill)
        glassForTest = floatArrayOf(x, plateTop, plateBottom, level, wide)

        ink.alpha = alpha
        ink.textSize = box * 0.20f
        canvas.drawText(
            context.getString(R.string.barometer_hpa, Math.round(hPa)), x, bottom, ink
        )
        ink.alpha = 255
        line.alpha = 255
        fill.alpha = 255
    }

    /** The band cut out of the barometer's glass where it is drawn shortened. */
    private val breakBand = Path()

    /**
     * For the tests: where the glass was last drawn — its middle, the
     * plate's head and foot, the top of the mercury and the tube's half
     * width, in pixels.
     */
    internal var glassForTest: FloatArray? = null
        private set

    /**
     * The thermometer: a tube, a bulb, and a column standing in it.
     *
     * Drawn as the object rather than as a second needle. Two round gauges
     * side by side are two things nobody can tell apart at a glance, and a
     * column of liquid is legible before it is read — you can see it is
     * cold from across the room, which is the whole use of a thermometer
     * on a wall.
     *
     * Its reading sits on the same line as the glass's, which is what
     * makes the two of them read as one pedestal rather than as two
     * drawings that happen to be next to each other.
     */
    private fun drawThermometer(
        canvas: Canvas, x: Float, top: Float, bottom: Float, box: Float,
        sky: Weather.Sky, alpha: Int
    ) {
        val celsius = sky.temperatureC.value ?: return
        val bulb = box * 0.115f
        val bulbY = bottom - box * 0.30f
        val tubeTop = top + box * 0.14f
        val wide = box * 0.050f
        line.color = theme.numeral
        line.alpha = alpha
        val glass = box * 0.022f
        line.strokeWidth = glass

        // The outline is one shape, and that is the whole of this fix.
        //
        // Drawn as a rounded rectangle and then a circle, the two outlines
        // cross: the tube's bottom arc runs across the top of the bulb, so
        // the join has a line through it that no thermometer has. And the
        // liquid was a disc smaller than the outline, which left a ring of
        // background between the two and made the bulb read as a washer.
        // Unioned first and stroked once, there is nothing to cross.
        path.reset()
        rim.set(x - wide, tubeTop, x + wide, bulbY)
        path.addRoundRect(rim, wide, wide, Path.Direction.CW)
        glassBulb.reset()
        glassBulb.addCircle(x, bulbY, bulb, Path.Direction.CW)
        path.op(glassBulb, Path.Op.UNION)
        canvas.drawPath(path, line)

        // The scale runs from the top of the bulb to the top of the tube,
        // so nought degrees is where the liquid actually starts and the
        // lowest mark sits on the bulb's shoulder instead of across it.
        val zero = bulbY - bulb
        val height = zero - tubeTop
        line.strokeWidth = box * 0.015f
        for (tick in WeatherGlass.ticks()) {
            val y = zero - height * tick
            canvas.drawLine(x - wide * 2.6f, y, x - wide * 1.25f, y, line)
        }

        // And the liquid is the bulb and the column as one shape too,
        // inset by half the outline so it sits inside the glass rather
        // than under it. The bulb is always full: a bulb with nothing in
        // it is a broken thermometer, not a cold one.
        fill.color = theme.numeral
        fill.alpha = alpha
        // Half the outline, not all of it. A whole stroke width left a
        // ring of background three pixels wide between the mercury and
        // the glass — invisible on a phone and not invisible to the test
        // that counts marks across the bulb, which is the point of having
        // one: a stroke is centred on its path, so only half of it is
        // inside the shape.
        val inset = glass * 0.5f
        val stands = zero - height * WeatherGlass.column(celsius)
        path.reset()
        rim.set(x - wide * 0.42f, stands, x + wide * 0.42f, bulbY)
        path.addRoundRect(rim, wide * 0.42f, wide * 0.42f, Path.Direction.CW)
        glassBulb.reset()
        glassBulb.addCircle(x, bulbY, bulb - inset, Path.Direction.CW)
        path.op(glassBulb, Path.Op.UNION)
        canvas.drawPath(path, fill)

        ink.typeface = CUT
        ink.textAlign = Paint.Align.CENTER
        ink.color = theme.numeral
        ink.alpha = alpha
        ink.textSize = box * 0.20f
        canvas.drawText(
            context.getString(R.string.thermometer_degrees, Math.round(celsius)), x, bottom, ink
        )
        ink.alpha = 255
        line.alpha = 255
        fill.alpha = 255
    }

    /** A dial that cannot work where you are standing, saying so. */
    private fun drawNoDial(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        ink.typeface = CUT
        ink.textAlign = Paint.Align.CENTER
        ink.color = theme.numeral
        ink.alpha = 190
        ink.textSize = r * 0.11f
        canvas.drawText(
            context.getString(R.string.sundial_flat_here), cx, cy - r * 0.05f, ink
        )
        ink.alpha = 130
        ink.textSize = r * 0.085f
        canvas.drawText(latitudeLabel(), cx, cy + r * 0.16f, ink)
        ink.alpha = 255
    }

    // --------------------------------------------------------- compass

    /**
     * The mark that says which way to turn, and goes green when you have.
     *
     * The one piece of this face that is not an instrument: a real dial
     * is aligned once, with a compass, by somebody who then leaves it
     * where it is. A phone is picked up and put down again, so the dial
     * has to be able to say "not like that".
     *
     * It points along the meridian and not at the sun — see
     * [Sundial.alignBearing]. Pointing at the sun told you where the sun
     * was, which you can see; this tells you how to hold the plate so the
     * shadow lands on the hour it is.
     *
     * And it has somewhere to go. "Un punto de referencia o figura
     * geométrica (rectángulo para dar módulo a la flecha, o trapezoide para
     * agrandarla) para dar a intuir al usuario que debe poner ambas en
     * paridad sin uso de lenguaje." The arrow ran round its ring with
     * nothing on the ring to bring it to, and was a triangle nearly as wide
     * as it was long, which at some turns read as one pointing down. Now
     * it is an arrow as long as it is wide, and at the top of the ring its
     * own shape stands larger and pale and never moves — the place it is
     * to be brought to, which is where it is with the top of the phone
     * turned along the meridian. Brought there it lies on it, an arrow made
     * larger, and both go green.
     */
    private fun drawCompass(canvas: Canvas, cx: Float, cy: Float, r: Float, sky: Sky) {
        if (sky.altitude <= 0.0) return
        if (!Sundial.pointable(kind)) return
        val bearing = phoneBearing
        val off =
            if (bearing == null) null
            else Sundial.offBy(bearing, Sundial.alignBearing(latitude))
        val good = off != null && abs(off) <= Sundial.ALIGNED_DEGREES
        arrowOffForTest = off
        val at = Math.toRadians((off ?: 0.0) - 90.0)
        // Outside the motto, which reaches about 1.15 — see the plate's
        // own radius in onDraw, which shrinks to leave room for this.
        val ring = r * 1.20f
        line.color = if (good) GREEN else theme.minorTick
        line.alpha = if (bearing == null) 90 else 255
        line.strokeWidth = r * 0.02f
        rim.set(cx - ring, cy - ring, cx + ring, cy + ring)
        canvas.drawArc(rim, 0f, 360f, false, line)
        // Its place, at the top of the ring, which the phone does not move.
        fill.color = if (good) GREEN else theme.minorTick
        fill.alpha = PLACE_ALPHA
        arrowhead(cx, cy, r, -Math.PI / 2.0, PLACE_BASE, PLACE_TIP)
        canvas.drawPath(path, fill)
        // The head, standing on the ring where the meridian is.
        fill.color = if (good) GREEN else theme.secondHand
        fill.alpha = if (bearing == null) 110 else 255
        arrowhead(cx, cy, r, at, ARROW_BASE, ARROW_TIP)
        canvas.drawPath(path, fill)
        // And which way it is pointing, in one letter, because an arrow
        // on a rim with no letter beside it is an arrow that could be
        // pointing at anything. Just past its tip and as near to it all the
        // way round, so that it is whole on the screen all the way round:
        // it stood further out, and with the arrow within twenty degrees of
        // either side was cut by the edge, and at the side was off it.
        ink.typeface = CUT
        ink.textAlign = Paint.Align.LEFT
        ink.textSize = r * 0.10f
        ink.color = if (good) GREEN else theme.numeral
        ink.alpha = if (bearing == null) 110 else 235
        val letter = context.getString(if (latitude >= 0.0) R.string.compass_north else R.string.compass_south)
        ink.getTextBounds(letter, 0, letter.length, letterBox)
        val out = LETTER_FROM * r + (abs(cos(at)) * letterBox.width() + abs(sin(at)) * letterBox.height()) / 2.0
        canvas.drawText(
            letter,
            (cx + cos(at) * out).toFloat() - letterBox.exactCenterX(),
            (cy + sin(at) * out).toFloat() - letterBox.exactCenterY(),
            ink
        )
        ink.textAlign = Paint.Align.CENTER
        ink.alpha = 255
        fill.alpha = 255
        line.alpha = 255
    }

    private val letterBox = android.graphics.Rect()

    /**
     * An arrowhead pointing out from the middle along [angle], from [base]
     * to [tip] of the plate's radius [r] out, as wide across its base as it
     * is long, into [path].
     */
    private fun arrowhead(cx: Float, cy: Float, r: Float, angle: Double, base: Float, tip: Float) {
        val ux = cos(angle).toFloat()
        val uy = sin(angle).toFloat()
        val half = (tip - base) * r / 2f
        path.reset()
        path.moveTo(cx + ux * tip * r, cy + uy * tip * r)
        path.lineTo(cx + ux * base * r - uy * half, cy + uy * base * r + ux * half)
        path.lineTo(cx + ux * base * r + uy * half, cy + uy * base * r - ux * half)
        path.close()
    }

    internal companion object {
        /**
         * The arrow's base and tip, as shares of the plate's radius: across
         * its ring, which is at 1.20, and clear of the motto, which stands
         * to about 1.12.
         */
        const val ARROW_BASE = 1.17f
        const val ARROW_TIP = 1.30f

        /** Its place's, larger by a third and more round the same point of the ring. */
        const val PLACE_BASE = 1.15f
        const val PLACE_TIP = 1.33f

        /** Where the arrow's letter begins: past its tip, and past its place's. */
        const val LETTER_FROM = 1.34f

        /**
         * The plate's radius with the compass round it, as a share of the
         * screen's width: all of that has to be on the screen with the
         * arrow at either side of it, the letter and a little over, which
         * is to 1.43 of the plate.
         */
        const val POINTED_PLATE = 0.35f

        /** And without it: with the motto round it, to the edge of the screen and a little less. */
        const val PLATE = 0.42f

        /**
         * How small it is made and how large, of that: at the most, on a
         * phone twice as high as it is wide and a little over, the window
         * of the nocturnal reaches the corners; by day, the plate's rim is
         * at the sides of the screen.
         */
        const val ZOOM_LEAST = 0.6f
        const val ZOOM_MOST = 3.4f
        const val DAY_ZOOM_MOST = 1.17f

        /** How long two taps take to put it back. */
        private const val SETTLES_MS = 250L

        /** How much of its colour the place is drawn with: enough to be seen, not enough to be taken for the arrow. */
        const val PLACE_ALPHA = 110

        /** The one colour on this face that is not the theme's: "yes". */
        const val GREEN = 0xFF43C463.toInt()

        /**
         * How far out the hour lines run, as a share of the plate.
         *
         * Short of the rim, because the rim is where the motto is cut and
         * a line running into an inscription is a line somebody has to
         * read past.
         */
        const val RIM = 0.80f

        /** The shadow, which is black on every dial in every theme. */
        const val BLACK = 0xFF000000.toInt()

        /**
         * The clock's shadow: a blue no stone and no shadow is, so that
         * it cannot be taken for the sun's on any of the plates.
         */
        const val CLOCK_SHADOW = 0xFF2D6CDF.toInt()

        /** A little more of it than the black is given: blue is paler. */
        const val CLOCK_SHADOW_ALPHA = 96

        /**
         * How far along the shadow its tip starts giving out.
         *
         * Two thirds of the way, which is a lot — and it has to be. The
         * penumbra at the end of a shadow this long is not a hairline: at
         * the low sun that makes a long shadow the tip is soft for a
         * good part of its length, which is why the far end of a real
         * gnomon's shadow cannot be pointed at to the nearest minute and
         * why every dial worth reading is read at its root.
         */
        const val TIP_FADE = 0.62f
    }
}
