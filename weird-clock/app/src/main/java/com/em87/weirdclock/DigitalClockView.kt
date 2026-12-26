package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The clock with no hands.
 *
 * Everything here follows from one thing the dial is not: a person who
 * chooses digits wants the time, big, from across a room, and wants it
 * without deciding anything. So there is no case, no rim, nothing to
 * knock over and nothing to press — the screen is the readout, and the
 * only questions it asks are the five on the digits page.
 *
 * What it does keep is that it is an object. A digital clock is not a
 * label with the time on it; it is a machine with a mechanism, and which
 * mechanism is the one choice worth offering: bars behind a mask, a stack
 * of hinged cards, or a set of drums. All three are drawn here from the
 * same cells — see [DigitalReadout] — so the arithmetic is decided once
 * and each idiom only has to say how a number appears and how it leaves.
 *
 * The unlit bars are drawn. That is not decoration: a segment display you
 * can only see the lit half of is a picture of a number, and the faint
 * eight behind the seven is the thing that says there is a display here at
 * all.
 */
class DigitalClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // ------------------------------------------------------- the settings

    var theme: ClockTheme = ClockThemes.MIDNIGHT
        set(value) {
            field = value
            invalidate()
        }

    /** How the digits are made. */
    var style: DigitStyle = DigitStyle.SEGMENT
        set(value) {
            if (field == value) return
            field = value
            drawn.clear()
            invalidate()
        }

    /**
     * Which numerals they are written in, which the mechanism decides.
     *
     * Was a setting of its own and is now a fact about [style] — see
     * [DigitScript].
     */
    val script: DigitScript get() = DigitScript.forStyle(style)

    var hour24: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var leadingZero: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether the two dots go out on every other second.
     *
     * Off by default. It is the one thing on this face that moves when
     * nothing has happened, and a clock that blinks at you across a dark
     * bedroom is the reason people put a sock over the alarm clock.
     */
    var blinkColon: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether the colon breathes instead of blinking.
     *
     * A blink is a square wave: on for a second, off for a second, which
     * is what a cheap clock does because a cheap clock has one bit to
     * spend on it. This is the other thing the same second can be spent
     * on — the dots swell and fade over the whole of it, so the face is
     * alive without anything on it ever being *gone*. Which also answers
     * the reason blinking is off by default: nothing here switches off in
     * a dark bedroom, it only leans.
     */
    var breathingColon: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /**
     * How long one blink or one breath takes, in milliseconds.
     *
     * A second by default, which is a cheap clock. Two is a slow pulse
     * that reads as something breathing rather than as a loose
     * connection, and half a second is a clock in a hurry.
     */
    var colonPeriodMs: Long = DigitalReadout.SECOND_MS
        set(value) {
            field = value.coerceAtLeast(1L)
            invalidate()
        }

    var showSeconds: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether the seconds are written half as tall as the hours and the
     * minutes, standing on the same line.
     *
     * Asked for from a phone, and asked to be the way it comes: the
     * seconds are the least of the three numbers and the one that never
     * keeps still, and at full size they take the eye off the two that
     * say what time it is. Which is what a watch does with them.
     */
    var smallSeconds: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var showDate: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** Which of the two numbers in the date is the day. */
    var dateDayFirst: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Which city's time this is, or the phone's own when nobody says.
     *
     * The little world clocks are readouts on this face rather than
     * dials, and a readout that cannot be told which zone it is in is a
     * readout that can only ever say one thing.
     */
    var zone: java.util.TimeZone? = null
        set(value) {
            field = value
            invalidate()
        }

    /**
     * The other cities this clock is also showing, stacked under it.
     *
     * The face with no hands used to float them as little readouts over
     * the big one, which is the dial's idiom borrowed by a face that has
     * no business with it: somebody who chose a screenful of digits did
     * not choose six draggable toys, they want to know what time it is in
     * Tokyo. So they are a ladder under the time, in the same bars, the
     * way a chronograph stacks its laps.
     */
    var cities: List<WorldClocks.City> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether the day of the week goes beside the date.
     *
     * Its own switch rather than part of the date, because they answer
     * different questions: the date is which day of the month it is and
     * this is which day of the *week* — the one thing about today that a
     * number cannot tell you, since 27/08 says nothing until you have
     * counted. Every digital clock ever built has it.
     */
    var showWeekday: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /**
     * When the next alarm goes off, or nothing if none is armed.
     *
     * Handed in rather than looked up, because a view that reads the alarm
     * list is a view that has to be told when the alarm list changes and
     * has no way of finding out. What it answers is not "when is my alarm"
     * — the list is for that — it is "did I actually set one", which is
     * the question somebody asks at midnight with the light off.
     */
    var nextAlarmMs: Long? = null
        set(value) {
            field = value
            invalidate()
        }

    /** A city under the digits, on the readouts that carry one. */
    var caption: String? = null
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Draws a rounded panel behind the digits instead of filling the view.
     *
     * For a readout that sits on something that is not ours: a world-clock
     * bubble lying on the clock, or the home-screen widget lying on
     * somebody's wallpaper. Both have to read as an object on top of
     * something rather than as a hole cut in it, and both are the whole of
     * what they show — so this also takes the ladder of other cities off,
     * which is a list for a clock that has a screen to spare.
     */
    var chip: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether anything is painted behind the numbers.
     *
     * On everywhere in the app, where the face is a card or a screen. Off
     * on a home screen that would rather show its wallpaper through the
     * clock — see [WidgetKind]. It takes the panel's rim with it, which is
     * right: a rim round nothing is a card that has lost its middle.
     */
    var ground: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    // ------------------------------------------------------------- paints

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    private val card = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The one engine every lit display goes through. */
    private val segments = SegmentPainter()

    /**
     * How thick the bars are, as a multiple of what the display was drawn
     * at — see [SegmentPainter.weight].
     */
    var weight: Float = 1f
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether this clock has the screen to itself.
     *
     * Set when the clock is put up on a phone on its side — see [Exhibit].
     * It only changes how big the digits are allowed to get: the card's own
     * furniture is taken away by whoever owns the card, and a view that hid
     * other people's buttons would be a view reaching out of its own
     * window.
     */
    var fullScreen: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * What the clock keeps when it has the screen to itself.
     *
     * Their own switches rather than the card's, because they are a
     * different question: somebody who wants the seconds on the card is
     * not thereby asking for them across a bedroom at three in the
     * morning. Both off by default — full screen was asked for as a way
     * of getting rid of things.
     */
    var bedsideSeconds: Boolean = false
        set(value) { field = value; invalidate() }

    var bedsideDate: Boolean = false
        set(value) { field = value; invalidate() }

    /**
     * How much larger or smaller than it lays itself out the clock is
     * drawn while it has the screen to itself: one is as it comes.
     *
     * Asked for from a phone: on its side the clock chose its own size,
     * with a margin, and the numbers never reached the edge of the glass
     * however much anybody wanted them to. So two fingers size it. Up,
     * until the row runs from one edge of the glass to the other or from
     * the top to the bottom, whichever comes first — and no further, a
     * clock with its first digit off the screen being no clock. Down, to
     * [BEDSIDE_ZOOM_LEAST] of its own size and no further either: a
     * clock that has the whole screen and is using a corner of it is the
     * card it came from.
     *
     * Kept as a share of the size it would have had rather than as a
     * size, so that a clock pinched up to fill a phone on its side is
     * still the right size on a tablet, or with the seconds switched on.
     */
    var bedsideZoom: Float = 1f
        set(value) {
            val next = if (value.isFinite()) value.coerceIn(BEDSIDE_ZOOM_LEAST, BEDSIDE_ZOOM_MOST) else 1f
            if (field == next) return
            field = next
            invalidate()
        }

    /** Told when two fingers have finished sizing the clock, so it can be written down. */
    var onBedsideZoomed: ((Float) -> Unit)? = null

    /**
     * Told when flip cards begin to turn, so they can be heard — see
     * [FlipSound]: every card that began on one frame, after that frame,
     * on the main thread. Nobody is told anything on a face nobody listens
     * to, which is every face drawn for a home screen.
     */
    var onCardsTurned: ((List<FlipSound.Turn>) -> Unit)? = null

    /** The cards that have begun to turn on the frame being drawn: where, to what, and how tall. */
    private val turning = ArrayList<Triple<String, String, Float>>()

    private val mainThread by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /**
     * How far the clock was last drawn from the size it lays itself out
     * at, and the furthest the glass would have let it be. What a pinch
     * measures itself against: asked to be larger than the glass allows,
     * it is as large as the glass allows, and remembers that rather than
     * what was asked — or the first pinch back would do nothing.
     */
    private var zoomDrawn = 1f
    private var zoomRoom = 1f

    /**
     * The widest one digit's cell can be with everything lit still on
     * the glass: the widest row from one edge to the other, or the whole
     * block from the top to the bottom, whichever stops it first.
     *
     * Not simply the glass divided by the cells. A lit bar is drawn
     * about the edge of its cell, half of it outside, and a row of cells
     * exactly as wide as the screen had its first and last bars cut down
     * the middle by the edge of it — the first picture of this showed
     * that. Type is the other way about: it stands inside its cell with
     * air round it, and a row of cells as wide as the screen leaves the
     * ink short of the edge by that air. So the bars are given their
     * half and the type is let out by its air, and what reaches the edge
     * is the ink.
     */
    private fun glassFits(widest: Float, stack: Float): Float {
        val ratio = cellRatio()
        // How thick a bar is, in digit heights; nothing where there are none.
        val bar = when (style) {
            DigitStyle.SEGMENT, DigitStyle.COMET, DigitStyle.LUMITIME -> barWidth(1f)
            else -> 0f
        }
        // How much of a cell's width type leaves clear, both sides together.
        val air = if (style == DigitStyle.PLAIN) 1f - FILL else 0f
        // The neon's glow, and a card's pins, are in [widest] already —
        // see [glowRoom].
        val across = width / (widest - air + bar / ratio)
        val down = tall / (stack + bar) * ratio
        return minOf(across, down)
    }

    /** For the tests: the share of its own size the clock was last drawn at, and the most it could have been. */
    internal fun bedsideZoomDrawnForTest(): Float = zoomDrawn
    internal fun bedsideZoomRoomForTest(): Float = zoomRoom

    /** Whether the unlit bars are drawn faintly behind the lit ones. */
    var ghosts: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether a bar can be poked out with a finger.
     *
     * Off unless asked for. Somebody who chose digits chose them for
     * clarity, and a clock that quietly starts lying because a sleeve
     * brushed it is not that — but this app has always let you knock the
     * hands off a dial, and a display with a dead segment in it is the
     * same joke on the same object. The toolbox button puts them back.
     */
    var pokeable: Boolean = false
        set(value) {
            field = value
            if (!value) burnt.clear()
            invalidate()
        }

    /**
     * The bars somebody has poked out, by the place they are in.
     *
     * By place and not by value, because that is what a dead segment is: a
     * bar in the third digit stays dead whatever number the third digit is
     * showing. Which is exactly what makes it worth doing — the clock goes
     * on telling the time and the time it tells is wrong.
     */
    private val burnt = HashMap<String, IntArray>()

    private fun burntAt(key: String, modules: Int): IntArray? {
        val held = burnt[key] ?: return null
        return if (held.size == modules) held else null
    }

    /** Whether anything on this face has been poked out. */
    fun isDisarranged(): Boolean = burnt.values.any { row -> row.any { it != 0 } }

    /** Puts every poked-out bar back. */
    fun reassembleAll() {
        burnt.clear()
        invalidate()
    }

    /** The typeface a printed number is printed in, for this script. */
    private fun faceFor(): Typeface = printFace.typeface

    /**
     * The colour the display is lit in, when its owner has chosen one,
     * or null for the theme's own — see [DigitLook].
     *
     * The digits, their colon and whatever else on the face is made of
     * the same light. Not the unlit bars behind them, which are what a
     * display looks like switched off and are no colour's, and not the
     * lines of small type under the time, which are a caption.
     */
    var tint: Int? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * The face the three mechanisms made of type print their numbers in.
     * Nothing to the two made of bars.
     */
    var printFace: DigitLook.Print = DigitLook.Print.BOLD
        set(value) {
            if (field == value) return
            field = value
            // What is half-way through falling or turning was drawn in
            // the other face: start again rather than change it in flight.
            drawn.clear()
            invalidate()
        }

    private fun litColour(): Int = tint ?: if (style == DigitStyle.LUMITIME) neon() else theme.decimal

    /**
     * The colour of the neon, as the night has it: a neon lamp is the
     * colour it is, whatever the theme, and is turned down with the rest
     * of the face after dark.
     */
    private fun neon(): Int = if (theme.dimmed) ClockThemes.dimColour(NEON) else NEON

    // --------------------------------------------------------- the clock

    private val ticker = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, delayToNextFrame())
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(ticker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    /**
     * How long until the next frame is worth drawing.
     *
     * A clock showing whole minutes needs one frame a minute and asks for
     * one a second, because the blinking colon and a card still falling
     * both live inside that minute. While something is moving it asks for
     * every frame there is, and stops the moment it lands.
     *
     * A breath is the third case and it shipped without one. Everything
     * else that happens inside a second either lands somewhere ([moving])
     * or is a switch thrown on the second itself, and a colon that swells
     * is neither: asked for one frame a second it was drawn at the top of
     * every second, where the swell is at its fullest, and so sat at full
     * brightness for ever doing nothing whatever. The setting worked, the
     * arithmetic was right, and there was no way to see it.
     */
    private fun delayToNextFrame(): Long = when {
        moving() -> FRAME_MS
        starring() -> STAR_FRAME_MS
        breathing() -> BREATH_MS
        else -> Ticker.delayToNext(System.currentTimeMillis())
    }

    /**
     * The colon held lit, or held out, whatever the second is; null for
     * as the clock has it.
     *
     * For a picture of this face that something else will be moving:
     * the widget, which is handed the row with its dots out and the
     * dots by themselves, and shows them by turns — see
     * [WidgetRenderer.colonBitmap].
     */
    internal var colonHeld: Boolean? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Whether the colon is swelling rather than switching. */
    private fun breathing(): Boolean = blinkColon && breathingColon

    /**
     * Whether the numbers on this face are a display's lit bars, which
     * can light a number and cannot spell a word: the bars, and the neon
     * behind its mask. The day of the week is a number on them.
     */
    private fun litDisplay(): Boolean = style == DigitStyle.SEGMENT || style == DigitStyle.LUMITIME

    /** Whether the seconds are the Lumitime's star, which turns all the time. */
    private fun starring(): Boolean = style == DigitStyle.LUMITIME && options().seconds

    /** For the tests: what it asks for next. */
    internal fun frameDelayForTest(): Long = delayToNextFrame()

    /** Where each row was last drawn, top and bottom, by the name it is drawn under. */
    private val rowsDrawn = HashMap<String, Pair<Float, Float>>()

    /** For the tests: that, for the row named [tag] — "t" the time, "a" the next alarm. */
    internal fun rowDrawnForTest(tag: String): Pair<Float, Float>? = rowsDrawn[tag]

    /** How much of the ladder of other cities was last drawn, nought to one — see [citiesShown]. */
    private var ladderShown = 0f

    /** And the size, as a share of the size it comes at, at which all of it is in — see [citiesShown]. */
    private var ladderAllIn = 0f

    internal fun ladderShownForTest(): Float = ladderShown

    private fun moving(): Boolean =
        drawn.values.any { android.os.SystemClock.uptimeMillis() - it.changedAt < changeMs() }

    private fun changeMs(): Long = when (style) {
        DigitStyle.SEGMENT -> 0L
        // Type does not move. A number that fades or slides is a number
        // pretending to be a machine, which is the one thing this idiom
        // is for not being.
        DigitStyle.PLAIN -> 0L
        DigitStyle.CARD -> FLIP_MS
        DigitStyle.ROLLER -> ROLL_MS
        // The panel is lit bars like the first one, and bars do not
        // travel: they are on or they are off.
        DigitStyle.COMET -> 0L
        // Lamps that a turning shutter uncovers: see [drawAsNeon].
        DigitStyle.LUMITIME -> SWEEP_MS
    }

    // ----------------------------------------------------- what is shown

    private fun options() = DigitalReadout.Options(
        script = script,
        // A length has no morning and no afternoon.
        hour24 = hour24 || (settingLength && settingMs != null),
        leadingZero = leadingZero,
        // No seconds while a time is being set. Nobody sets an alarm for
        // twenty past seven and eleven seconds, and two more drums on the
        // row are two more things to catch by accident.
        //
        // And the clock with the screen to itself asks its own switch: a
        // bedside clock is a clock and nothing else, which is what makes
        // it worth standing a phone on its side for.
        seconds = (if (fullScreen) bedsideSeconds else showSeconds) && settingMs == null,
        // The Lumitime's seconds are its star.
        star = style == DigitStyle.LUMITIME
    )

    /**
     * A time being set, instead of the time it is.
     *
     * Null when the clock is a clock. Not null and the face shows this
     * value, drops the seconds, and lets a finger roll the digits — which
     * is the digital answer to winding the hands round the dial, and the
     * one gesture on this face that has anything to grab: there is nothing
     * to set on a clock showing the time, so nothing there takes a drag
     * and the swipes between cards go on working.
     */
    var settingMs: Long? = null
        set(value) {
            field = value
            rolling = null
            invalidate()
        }

    /**
     * Whether what is being set is how long a thing lasts, and not an hour
     * of the day.
     *
     * The digits say the length itself. They said the hour the thing ends
     * at, as the hands do — but the hands have the length in numbers under
     * them, and here "how long does it last?" was asked over 08:35. And a
     * length is not round, as the day is: nothing is less than nothing —
     * see [put].
     */
    var settingLength = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * Room kept clear over the digits, in pixels, for what stands over them
     * while a time is set with the screen to themselves — the banner, which
     * lay across the tops of them. They are centred, and sized, in what is
     * left.
     */
    var headroom: Float = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** The height the digits have to themselves — see [headroom]. */
    private val tall: Float get() = (height - headroom).coerceAtLeast(1f)

    /**
     * A time of day to show and leave alone, as milliseconds since
     * midnight.
     *
     * For the little faces that stand for an alarm: a still reading of one
     * fixed time, with nothing to drag and no clock behind it. [settingMs]
     * wins if both are set, because a time being edited is the one the
     * finger is on.
     */
    var frozenMs: Long? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Told when a finger moves the time being set. */
    var onSettingChanged: ((Long) -> Unit)? = null

    /** Told once per detent, so the app can make the noise. */
    var onDetent: (() -> Unit)? = null

    /** The time this face is showing, which the tests can move. */
    internal var atMs: Long? = null
        set(value) {
            field = value
            invalidate()
        }

    /**
     * How far ahead of the time the digits are, to show what there is to
     * be: the last half minute of a year, rehearsed — see
     * [ClockView.goAhead], which is this for the hands. In whole seconds,
     * or the digits would change between two of their frames.
     */
    var aheadMs = 0L
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private fun nowMs(): Long = atMs ?: (TimeKeeper.nowMs() + aheadMs)

    /** A calendar in this readout's own zone, at the time it is showing. */
    private fun calendar(): java.util.Calendar =
        (zone?.let { java.util.Calendar.getInstance(it) } ?: java.util.Calendar.getInstance())
            .apply { timeInMillis = nowMs() }

    private fun readout(): List<Cell> {
        (settingMs ?: frozenMs)?.let { ms ->
            val day = ((ms % DAY_MS) + DAY_MS) % DAY_MS
            return DigitalReadout.time(
                (day / 3_600_000L).toInt(),
                (day / 60_000L % 60L).toInt(),
                0,
                options()
            )
        }
        val calendar = calendar()
        return DigitalReadout.time(
            calendar.get(java.util.Calendar.HOUR_OF_DAY),
            calendar.get(java.util.Calendar.MINUTE),
            calendar.get(java.util.Calendar.SECOND),
            options()
        )
    }

    private fun dateLine(): List<Cell> {
        val calendar = calendar()
        return DigitalReadout.date(
            calendar.get(java.util.Calendar.DAY_OF_MONTH),
            calendar.get(java.util.Calendar.MONTH) + 1,
            dateDayFirst,
            options()
        )
    }

    /** For the tests: the cells this face is showing right now. */
    internal fun cellsForTest(): List<Cell> = readout()

    /**
     * Whether the face is on its side — see [LYING_DOWN].
     *
     * Not the bedside clock, which is a landscape clock on purpose: the
     * whole reason somebody stands a phone on its edge by the bed is to
     * be read from across the room, and that mode has its own switch for
     * whether the date comes along.
     */
    private fun lyingDown(): Boolean = !fullScreen && width > height * LYING_DOWN

    /** For the tests: whether this face is showing a date at all. */
    internal fun datedForTest(): Boolean =
        (if (fullScreen) bedsideDate else showDate) && !lyingDown()

    // ------------------------------------------------------------ layout

    /**
     * How wide a cell is, in units of one digit's width.
     *
     * The punctuation is narrow and closes ranks with the groups either
     * side of it, the way punctuation does. A Roman number is as wide as
     * the letters in it, which is the price of Roman numerals and not
     * something to hide by squeezing them.
     */
    private fun widthOf(cell: Cell): Float = when (cell) {
        is Cell.Number ->
            if (style == DigitStyle.SEGMENT || style == DigitStyle.LUMITIME) Segments.span(kind(), cell.text)
            else cell.text.length.toFloat()
        // Punctuation, which closes ranks with the groups either side of
        // it. It was a whole module on Rome's display for a while — back
        // when Rome's module wrote the *time*, and lighting the dot inside
        // a module of its own was what made VII\u00b7XII read as one
        // instrument. Rome writes the date now, on a rail of its own, and
        // nothing on this face wants a module for a colon any more.
        Cell.Colon -> 0.34f
        Cell.Slash -> 0.5f
        is Cell.Token -> 1f
        // A round window as wide as a digit is tall, the way from the
        // digits to it as it was, and its cell ending where its light
        // does — see [STAR_SPAN].
        Cell.Star -> STAR_SIZE / cellRatio() * STAR_SPAN
    }

    /**
     * Which display the *numbers* on this face go on.
     *
     * The panel has two, and this is the one the time is written in. Its
     * other alphabet is Rome's module and it never writes a number here —
     * see [drawRail].
     */
    private fun kind(): Segments.Kind =
        if (script == DigitScript.ROMAN_COMET) Segments.Kind.NINE else Segments.Kind.SEVEN

    /**
     * How thick a bar comes out at this size, in pixels.
     *
     * The punctuation is drawn with a stroke rather than through
     * [SegmentPainter], so it has to arrive at the same number the painter
     * does or the colon stops matching the digits it stands between. It
     * did not, for one build: [weight] became a multiple of what each
     * display was drawn at instead of a share of the digit's height, and
     * this line went on multiplying by the digit's height — a colon one
     * and a half digits across, which a screenshot showed as a blob with
     * the numerals somewhere underneath it.
     */
    private fun barWidth(digitH: Float): Float =
        digitH * Segments.native(kind()) * weight * 1.6f

    /**
     * How wide a cell is against its own height.
     *
     * The lit displays each have their own answer and it is a measurement,
     * not a preference — see [Segments.aspect]. A card or a drum is a
     * different object and keeps the proportions a card has.
     */
    private fun cellRatio(): Float =
        if (style == DigitStyle.SEGMENT || style == DigitStyle.LUMITIME) Segments.aspect(kind()) else DIGIT_RATIO

    /**
     * How tall everything this face is about to draw comes to, measured in
     * digit heights.
     *
     * The same sum the layout below does, done before there is a digit
     * height to do it with — which is the point: it is what turns "how
     * tall may one digit be" into "how tall may all of this be", and it
     * has to agree with the drawing exactly or the block is centred on a
     * height it does not have.
     */
    private fun stackOf(
        cells: List<Cell>,
        date: List<Cell>,
        said: String?,
        ladder: List<WorldClocks.City>,
        alarm: Boolean
    ): Float {
        var stack = if (cells.isEmpty()) 0f else 1f
        if (date.isNotEmpty()) stack += DATE_SCALE + DATE_GAP
        if (said != null) stack += CAPTION_SCALE * 1.9f
        if (ladder.isNotEmpty()) {
            stack += CITY_GAP + ladder.size * CITY_SCALE +
                (ladder.size - 1) * CITY_SCALE * CITY_STEP
        }
        if (alarm) stack += ALARM_GAP + ALARM_SCALE
        return stack.coerceAtLeast(1f)
    }

    /** The whole row's width, in the same units, gaps included. */
    private fun rowWidth(cells: List<Cell>): Float {
        var total = 0f
        for ((i, cell) in cells.withIndex()) {
            total += widthOf(cell) * scaleOf(cells, i)
            if (i < cells.lastIndex) total += gapAfter(cells, i) * scaleOf(cells, i + 1)
        }
        return total
    }

    /**
     * How tall the cell at [i] is drawn, as a share of the row: the
     * seconds and the colon in front of them at [SECONDS_SCALE] when they
     * are asked to be small, and everything else whole. The seconds are
     * what come after a row's second colon, which only the time has.
     */
    private fun scaleOf(cells: List<Cell>, i: Int): Float {
        if (!smallSeconds) return 1f
        val cell = cells.getOrNull(i) ?: return 1f
        if (cell !is Cell.Number && cell != Cell.Colon) return 1f
        var colons = 0
        for (j in 0..i) if (cells[j] == Cell.Colon) colons++
        return if (colons >= 2) SECONDS_SCALE else 1f
    }

    private fun gapAfter(cells: List<Cell>, i: Int): Float {
        val here = cells[i]
        val next = cells.getOrNull(i + 1)
        val punctuation = here !is Cell.Number || next !is Cell.Number
        return if (punctuation) TIGHT_GAP else GAP
    }

    // ------------------------------------------------------------ drawing

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        if (!ground) {
            // Nothing behind the numbers at all, which is neither the
            // card nor the flat fill: a home screen that would rather see
            // its own wallpaper through the clock — see [WidgetKind].
        } else if (chip) {
            // A panel and a rim. The fill alone is invisible: a bubble is
            // the app's own face colour lying on the app's own background,
            // and what makes it read as an object on top of the clock
            // rather than a hole cut in it is the edge.
            // Measured against the shorter side, not the width. A bubble
            // is square so the two agree; a widget stretched four cells
            // wide is not, and a corner radius that is a fifth of *that*
            // is a lozenge with a clock in it.
            val side = minOf(width, height).toFloat()
            val inset = side * 0.02f
            val corner = side * 0.18f
            card.style = Paint.Style.FILL
            card.color = theme.face
            card.alpha = 0xE8
            canvas.drawRoundRect(
                inset, inset, width - inset, height - inset, corner, corner, card
            )
            card.style = Paint.Style.STROKE
            card.strokeWidth = side * 0.018f
            card.color = theme.rim
            card.alpha = 0xB0
            canvas.drawRoundRect(
                inset, inset, width - inset, height - inset, corner, corner, card
            )
            card.style = Paint.Style.FILL
            card.alpha = 255
        } else {
            canvas.drawColor(theme.face)
        }

        laid.clear()
        grabs.clear()
        // The panel is this script's whole clock card: two lamps at the
        // ends of the time, and the date on rails above and below it when
        // there is a date to show. The lamps come with the display and the
        // rails are the date's own switch — see [CometPanel].
        val panel = style == DigitStyle.COMET &&
            settingMs == null && frozenMs == null
        val cells = readout().let {
            // The moon at the end of a twelve-hour reading is a lamp on
            // this panel's glass rather than a glyph in the row — it is
            // drawn outside the digits, where the drawing puts it. Two
            // moons saying the same thing was the first thing a picture of
            // this face showed.
            if (panel) it.filterNot { cell -> cell is Cell.Token } else it
        }
        // No date under a time being set, nor under a still one standing
        // for an alarm. It is not today's date that is being set, and a
        // row of numbers nobody can touch under a row of numbers they can
        // is an invitation to touch the wrong one.
        val dated = (if (fullScreen) bedsideDate else showDate) && !lyingDown()
        // The panel writes its date on two rails of Rome's module rather
        // than as a line of digits under the time — see [CometPanel]. Not
        // while a time is being wound or standing for an alarm: it is not
        // today's date that is being set, and the rails would be saying
        // something about a different day from the one on screen.
        val rails =
            if (style == DigitStyle.COMET && dated &&
                settingMs == null && frozenMs == null
            ) {
                CometPanel.rails(calendar(), dateDayFirst)
            } else {
                null
            }
        val date =
            if (rails == null && dated && settingMs == null && frozenMs == null) {
                dateLine()
            } else {
                emptyList()
            }
        val said = caption
        // The ladder of other cities, which is only ever on the main face:
        // a chip on a home screen and a readout being wound are not places
        // to put a list of the world.
        val ladder = if (chip || settingMs != null || frozenMs != null) emptyList() else cities
        val day =
            if (showWeekday && date.isNotEmpty()) {
                Weekday.of(calendar(), script, lit = litDisplay()).also { dayDrawn = it }
            } else {
                null
            }
        // The alarm goes on the face and not on a bubble or a wound time:
        // it is a thing about today, and neither of those is today.
        val alarm =
            if (chip || settingMs != null || frozenMs != null) null
            else nextAlarmMs?.let { alarmCells(it) }

        // One digit's width, chosen so the longest thing on the face fits
        // with a margin either side. Roman at twenty-three fifty-nine is
        // three times the width of the same time in ours, and the row that
        // decides is whichever is longer today — asked every frame, because
        // it changes when the hour does.
        val room = width * (1f - 2f * (if (fullScreen) BEDSIDE_MARGIN else MARGIN))
        // Room either side for whichever lamps are going to light, and for
        // no others. They sit outside the digits on the drawing and a lamp
        // hanging off the edge of the screen is worse than a slightly
        // smaller clock — but reserving for both of them always made the
        // time a third smaller than it needed to be on a panel showing
        // neither, which is most of the day on a twenty-four hour clock.
        // Worked out once. Both of these ask the calendar what hour it is,
        // and this runs every frame.
        val bellLit = panel && nextAlarmMs != null && !chip
        val moonLit = panel && CometPanel.moonLit(hourNow(), hour24)
        val lamps = (if (bellLit) 1 else 0) + (if (moonLit) 1 else 0)
        val widest = maxOf(
            rowWidth(cells) + lamps * lampRoom() + glowRoom(),
            // The day sits beside the date, so the pair of them is one row
            // and it is the pair that has to fit.
            (rowWidth(date) + weekdayCells(day)) * DATE_SCALE,
            alarm?.let {
                (rowWidth(it) + if (panel) 0f else ALARM_FLAG) * ALARM_SCALE
            } ?: 0f
        )
        val tallest = tall * (if (fullScreen) BEDSIDE_TALLEST else TALLEST)
        // And the whole block has to fit as well as one digit of it. Only
        // the digit was capped for a long time, which is right until the
        // width stops being what binds — the in-app face is always too
        // narrow before it is too short, and a home-screen widget pulled
        // four cells wide and one tall is the other way round. That widget
        // drew its date through the bottom of its own panel.
        // With the screen to itself the ladder is not part of the block
        // that is fitted and centred: it comes in under it only when two
        // fingers have left it the room — see [citiesShown].
        val stack = stackOf(cells, date, said, if (fullScreen) emptyList() else ladder, alarm != null) +
            if (rails != null) 2f * (CometPanel.RAIL + CometPanel.RAIL_GAP) else 0f
        // And a time being set with the screen to itself has its two arrows
        // on it — see [drawHandles] — which were off the glass, and is no
        // size two fingers made it but the one that leaves them their room.
        val handled = fullScreen && settingMs != null
        val byHeight = tall * (if (chip) CHIP_BLOCK_FILL else BLOCK_FILL) /
            (if (handled) stack + 2f * (HANDLE_AWAY + HANDLE_TALL) else stack) * cellRatio()
        val fits = if (widest > 0f) minOf(room / widest, tallest, byHeight) else 0f
        // With the screen to itself the clock is whatever size two
        // fingers have made it, between a floor and the glass itself: the
        // widest row from edge to edge, or the block from top to bottom.
        val digitW = if (fullScreen && !handled && fits > 0f) {
            val glass = glassFits(widest, stack)
            zoomRoom = maxOf(glass / fits, 1f)
            zoomDrawn = bedsideZoom.coerceIn(BEDSIDE_ZOOM_LEAST, zoomRoom)
            fits * zoomDrawn
        } else {
            zoomDrawn = 1f
            zoomRoom = 1f
            fits
        }
        val digitH = digitW / cellRatio()

        lit.strokeWidth = barWidth(digitH)
        ink.textSize = digitH * 0.92f

        // The date sits under the time, and the two together are centred on
        // the face rather than the time alone: a clock with the date on
        // reads as one block, and centring the big row leaves the small one
        // hanging off the bottom of it.
        val dateH = if (date.isEmpty()) 0f else digitH * DATE_SCALE + digitH * DATE_GAP
        val capH = if (said == null) 0f else digitH * CAPTION_SCALE * 1.9f
        val rungH = digitH * CITY_SCALE
        val ladderH =
            if (ladder.isEmpty()) 0f
            else digitH * CITY_GAP + ladder.size * rungH + (ladder.size - 1) * rungH * CITY_STEP
        val alarmH = if (alarm == null) 0f else digitH * (ALARM_GAP + ALARM_SCALE)
        // The rails fit themselves to the clock rather than the other way
        // round. Rome's module is narrow and a date is a lot of them —
        // XXVIII·VIII is sixteen — so a panel sized by its longest rail
        // puts a postage stamp of a time between two long grey bars, which
        // is a date with a clock on it. The drawing's own ratio is what a
        // rail gets when it fits; a rail that does not fit gets shorter,
        // and the time stays the size of the time.
        val railH = if (rails == null) 0f else minOf(
            digitH * CometPanel.RAIL,
            railFit(rails.first, room),
            railFit(rails.second, room)
        )
        val railGap = digitH * CometPanel.RAIL_GAP
        val railsH = if (rails == null) 0f else 2f * (railH + railGap)
        val blockH = digitH + railsH + dateH + capH + alarmH
        // Everything on the screen is as big as the time is, so the clock
        // and the whole ladder take room in proportion to the size two
        // fingers have made it: the size at which the pair just fits is
        // this one over how many times the room they take now.
        val fit = if (height > 0) (blockH + ladderH) / (tall * BLOCK_FILL) else 0f
        ladderAllIn = if (fullScreen && ladder.isNotEmpty() && fit > 0f) minOf(zoomDrawn / fit, 1f / FADE_FROM) else 0f
        ladderShown = when {
            ladder.isEmpty() -> 0f
            fullScreen -> citiesShown(ladderAllIn, zoomDrawn)
            else -> 1f
        }
        // Centred with as much of the ladder as is shown: all of it on the
        // card, and on the screen as it comes none, the time alone in the
        // middle of it.
        val top = headroom + (tall - blockH - ladderShown * ladderH) / 2f
        // The panel, top rail first, so the time lands between the two.
        val timeTop = if (rails == null) top else top + railH + railGap
        rails?.let { drawRail(canvas, it.first, top, railH) }
        drawRow(canvas, cells, timeTop, digitW, digitH, "t")
        rails?.let { drawRail(canvas, it.second, timeTop + digitH + railGap, railH) }
        if (panel) {
            drawLamps(canvas, timeTop, digitW, digitH, rowWidth(cells) * digitW, bellLit, moonLit)
        }
        if (date.isNotEmpty()) {
            drawDateLine(
                canvas, date, day, timeTop + digitH + digitH * DATE_GAP,
                digitW * DATE_SCALE, digitH * DATE_SCALE
            )
        }
        // The city rides under the digits, the way it rides inside the
        // dial on the face that has one: a caption hanging off the bubble
        // would make it two objects.
        said?.let {
            ink.typeface = PRINT
            ink.color = theme.numeral
            ink.textSize = digitH * CAPTION_SCALE
            canvas.drawText(
                it, width / 2f,
                timeTop + digitH + railsH / 2f + dateH + digitH * CAPTION_SCALE * 1.2f, ink
            )
        }
        // On the card the ladder sits between the date and the next alarm;
        // with the screen to itself, under the lot, rising into the room
        // a pinch has made.
        val ladderAt = if (fullScreen) dateH + capH + alarmH else dateH + capH
        rowsDrawn.keys.removeAll { it.startsWith("w") }
        if (ladderShown > 0f) {
            val faded = ladderShown < 1f
            if (faded) canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), Math.round(ladderShown * 255f))
            drawCities(
                canvas, ladder,
                timeTop + digitH + railsH / 2f + ladderAt + digitH * CITY_GAP,
                digitW * CITY_SCALE, rungH
            )
            if (faded) canvas.restore()
        }
        if (alarm != null) {
            drawAlarmLine(
                canvas, alarm,
                timeTop + digitH + railsH / 2f + dateH + capH + (if (fullScreen) 0f else ladderH) + digitH * ALARM_GAP,
                digitW * ALARM_SCALE, digitH * ALARM_SCALE,
                // The panel has a bell lamp of its own, at the end of the
                // time. Two bells on one card is the same fault as the two
                // moons: the lamp says something is armed, the line says
                // when, and the reader sees one alarm drawn twice.
                flagged = !panel
            )
        }
        // The cards that began to turn, each as tall as it is beside the
        // time's, said once the frame is done.
        if (turning.isNotEmpty()) {
            val turns = turning.map { (place, text, tall) -> FlipSound.Turn(tall / digitH, text, place) }
            turning.clear()
            onCardsTurned?.let { told -> mainThread.post { told(turns) } }
        }
    }

    /**
     * How much of the ladder of other cities is shown with the screen to
     * itself, nought to one, at [zoom] — the size two fingers have made
     * the clock, as a share of the size it comes at — when all of it is
     * in at [allIn]: none as it comes, nor while it is still too big for
     * the two to share the screen; all of it once it is small enough that
     * they do; and between, as two fingers make it smaller, a fade, from
     * [FADE_FROM] times that size down to it. [allIn] is never more than
     * the size the fade has room to finish in before the size it comes
     * at, so that as it comes there is never any of it — one city fits
     * under a big clock nearly whole, and came in a quarter of the way.
     * Smoothstepped, so it begins and ends without a jolt; and the ladder
     * rises with it, the pair being centred on as much of it as is shown.
     * Let go part way, it does not stay there — see [pinchEnded].
     *
     * "No debería figurar el reloj mundial, o al menos no debería
     * descentrar el reloj principal ya que lo alza, o tan solo debería
     * aparecer con un fade si se reduce el tamaño pellizcando." The
     * ladder was part of the block, and lifted the time by half its own
     * height.
     */
    private fun citiesShown(allIn: Float, zoom: Float): Float {
        if (allIn <= 0f) return 0f
        val x = ((FADE_FROM * allIn - zoom) / ((FADE_FROM - 1f) * allIn)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** The size settling after a pinch let go part way through the cities' fade. */
    private var zoomSettling: HandClocked? = null

    /**
     * The pinch over: the size written down where it is — unless it was
     * let go part way through the cities' fade, when it settles first to
     * the nearer of none of them and all of them, and is written down
     * there. Half a ladder, cut by the foot of the screen, is a way in and
     * not a place to stay. If the nearer is a size two fingers cannot
     * make — all of them in, below the smallest it goes — the other.
     */
    private fun pinchEnded() {
        val shown = ladderShown
        if (!fullScreen || shown <= 0f || shown >= 1f || ladderAllIn <= 0f) {
            onBedsideZoomed?.invoke(bedsideZoom)
            return
        }
        val all = ladderAllIn
        val none = FADE_FROM * all
        val can = BEDSIDE_ZOOM_LEAST..zoomRoom
        val to = when {
            shown >= 0.5f && all in can -> all
            none in can -> none
            else -> all.coerceIn(BEDSIDE_ZOOM_LEAST, zoomRoom)
        }
        zoomSettling?.cancel()
        val from = zoomDrawn
        zoomSettling = HandClocked(
            ZOOM_SETTLE_MS,
            ended = {
                zoomSettling = null
                onBedsideZoomed?.invoke(bedsideZoom)
            }
        ) { bedsideZoom = from + (to - from) * slowing(it, 1f) }.also { it.start() }
    }

    internal fun pinchEndedForTest() = pinchEnded()

    internal fun zoomSettlingForTest(): HandClocked? = zoomSettling

    /** Away at its fastest and slowing to a stop, the more so the greater [by]: 1 − (1 − t)^(2·by). */
    private fun slowing(t: Float, by: Float): Float = 1f - Math.pow((1f - t).toDouble(), 2.0 * by).toFloat()

    /**
     * The date, with the day of the week beside it.
     *
     * One row and not two, the way a watch has always done it: the day is
     * a short label sitting in front of the numbers, close enough to
     * belong to them. Which language it is in is [Weekday]'s question and
     * not this one's.
     *
     * Drawn on whatever the rest of the row is drawn on, which is the
     * thing this had wrong. A face made of lit bars was writing the day
     * of the week in the phone's own user-interface typeface, in bold,
     * beside a display: a photograph of it shows `SAT` in Roboto standing
     * next to numerals made of glowing metal, and it reads as a caption
     * the app forgot to finish rather than as part of the clock.
     *
     * A display cannot spell it. Seven bars have ten digits and no
     * letters, the stars have ten and no letters, the Comet's nine were
     * drawn for a calculator, and Rome's module has exactly the seven
     * numerals and a dot — none of them can write SAT, or SÁB, or 土, and
     * inventing the letters would be inventing a machine that never
     * existed. What a display *can* light is a number, so a lit face says
     * the day the way this app's alien face has always said it: Monday is
     * one. The name comes back the moment the numbers are printed rather
     * than lit, because then it is type beside type.
     */
    private fun drawDateLine(
        canvas: Canvas,
        date: List<Cell>,
        day: String?,
        top: Float,
        digitW: Float,
        digitH: Float
    ) {
        if (day == null) {
            drawRow(canvas, date, top, digitW, digitH, "d")
            return
        }
        val gap = digitH * (if (litDisplay()) WEEKDAY_LIT_GAP else WEEKDAY_GAP)
        val dateW = rowWidth(date) * digitW
        if (litDisplay()) {
            // A module of the same display, at the same size, with the
            // same unlit bars behind it as every other cell on the face.
            val label = Segments.span(kind(), day) * digitW
            val left = (width - (label + gap + dateW)) / 2f
            noteCell("w", left, top, label, digitH)
            if (style == DigitStyle.LUMITIME) {
                drawAsNeon(canvas, day, null, 1f, left, top, label, digitH)
            } else {
                drawAsSegments(canvas, day, left, top, label, digitH, "w")
            }
            drawRow(canvas, date, top, digitW, digitH, "d", leftEdge = left + label + gap)
            return
        }
        ink.typeface = PRINT
        ink.textSize = digitH * WEEKDAY_SIZE
        ink.textAlign = Paint.Align.LEFT
        val label = ink.measureText(day)
        val left = (width - (label + gap + dateW)) / 2f
        // On its own leaf, hinged like the numbers beside it. A card is
        // an object, and the one thing on the stack that was not printed
        // on one was the only word on the row.
        val pad = digitH * WEEKDAY_PAD
        if (style == DigitStyle.CARD) {
            drawLeaf(canvas, left - pad, top, label + pad * 2f, digitH)
        }
        ink.color = theme.numeral
        ink.alpha = WEEKDAY_ALPHA
        canvas.drawText(day, left, top + digitH * 0.76f, ink)
        ink.alpha = 255
        if (style == DigitStyle.CARD) {
            drawHinge(canvas, left - pad, top, label + pad * 2f, digitH)
        }
        ink.textAlign = Paint.Align.CENTER
        drawRow(canvas, date, top, digitW, digitH, "d", leftEdge = left + label + gap)
    }

    // ------------------------------------------------------- the panel

    /**
     * The tallest a rail of [text] may be and still fit across [room].
     *
     * Rome's module and the calculator's digit are two different sizes of
     * two different displays, and this is the one place that converts
     * between them: how many modules the text spells, and how wide a
     * module is against its own height.
     */
    private fun railFit(text: String, room: Float): Float {
        val span = Segments.span(Segments.Kind.SIXTEEN, text)
        if (span <= 0f) return Float.MAX_VALUE
        return room / (span * Segments.aspect(Segments.Kind.SIXTEEN))
    }

    /** And how much a lamp claims at the end of the time row. */
    private fun lampRoom(): Float =
        (CometPanel.LAMP_GAP + BELL_WIDE) / cellRatio()

    /**
     * One rail of Rome's module, centred, with the date on it.
     *
     * Drawn straight through [SegmentPainter] rather than through a row of
     * cells, because a rail is not a readout: nothing on it turns, nothing
     * on it can be wound, and a `V` on this display is two modules of one
     * letter — which is a fact about the alphabet and not about the layout
     * above it.
     */
    private fun drawRail(canvas: Canvas, text: String, top: Float, height: Float) {
        val kind = Segments.Kind.SIXTEEN
        val masks = Segments.spell(kind, text)
        if (masks.isEmpty()) return
        val wide = Segments.span(kind, text) * height * Segments.aspect(kind)
        segments.weight = weight
        segments.ghosts = ghosts
        segments.row(
            canvas, kind, masks, (width - wide) / 2f, top, wide, height,
            // Lit in the face's own ink rather than in the colour the
            // digits are. There are two displays on this panel and they
            // are two different machines: the Sharp's nine glow, because
            // that is what a Comet's tube did, and Rome's module is a
            // bank of white bars above and below them. Drawn in the same
            // cyan they read as one display in three rows, and a panel
            // whose whole idea is that it is two instruments bolted
            // together was hiding it.
            ClockThemes.contrastInk(theme), theme.minorTick
        )
    }

    /**
     * The two lamps at the ends of the panel: an alarm, and a moon.
     *
     * The bell follows the same switch the line under the clock does, and
     * the KDoc here said the opposite for one build: "a different
     * question, so not governed by it". It is governed by it — the face is
     * only ever told when the next alarm is when that switch is on — and a
     * comment claiming otherwise is worse than no comment, because the
     * next person to read it stops checking.
     *
     * Which turns out to be the better rule anyway. The switch means "does
     * this clock talk about my alarm", and on this panel it talks about it
     * the way the drawing does: a lamp at the end of the time rather than
     * a line of text. The line is still underneath saying *when*, with its
     * own bell taken off, because two bells is one alarm drawn twice.
     *
     * The moon is the panel's whole answer to which half of the day this
     * is. The drawing gives it one lamp and no sun, so it lights before
     * noon and goes out after, and on a twenty-four hour clock it never
     * lights at all — see [CometPanel.moonLit].
     *
     * Both are on the drawing's own outlines. The gears, the battery and
     * the wifi fan beside them are for a machine that is not this phone.
     */
    private fun drawLamps(
        canvas: Canvas,
        top: Float,
        digitW: Float,
        digitH: Float,
        timeWide: Float,
        bell: Boolean,
        moon: Boolean
    ) {
        val left = (width - timeWide) / 2f
        val cy = top + digitH / 2f
        if (bell) {
            drawIcon(
                canvas, CometPanel.BELL, digitH * BELL_WIDE, digitH * BELL_TALL,
                left - digitW * CometPanel.LAMP_GAP - digitH * BELL_WIDE, cy
            )
        }
        if (moon) {
            drawIcon(
                canvas, CometPanel.MOON, digitH * MOON_SIDE, digitH * MOON_SIDE,
                left + timeWide + digitW * CometPanel.LAMP_GAP, cy
            )
        }
    }

    /** One lamp, from its outline, with its left edge at [x] and centred on [cy]. */
    private fun drawIcon(
        canvas: Canvas,
        shape: Array<FloatArray>,
        wide: Float,
        tall: Float,
        x: Float,
        cy: Float
    ) {
        punctuation(true)
        val was = lit.style
        lit.style = Paint.Style.FILL
        val path = android.graphics.Path()
        for (poly in shape) {
            var i = 0
            while (i < poly.size) {
                val px = x + poly[i] * wide
                val py = cy - tall / 2f + poly[i + 1] * tall
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                i += 2
            }
            path.close()
        }
        canvas.drawPath(path, lit)
        lit.style = was
    }

    /**
     * The hour this face is showing, for the lamp that names the half-day.
     *
     * Through [calendar], which is already wound to now and already in this
     * readout's own zone — so a world clock's panel says morning when it is
     * morning there.
     */
    private fun hourNow(): Int = calendar().get(java.util.Calendar.HOUR_OF_DAY)

    /** What time the next alarm goes off, in this face's own numerals. */
    private fun alarmCells(atMs: Long): List<Cell> {
        val calendar = calendar()
        calendar.timeInMillis = atMs
        return DigitalReadout.time(
            calendar.get(java.util.Calendar.HOUR_OF_DAY),
            calendar.get(java.util.Calendar.MINUTE),
            0,
            options().copy(seconds = false)
        )
    }

    /**
     * The next alarm, with a bell in front of it.
     *
     * A bell rather than a word, because it has to survive three
     * alphabets and every language the phone speaks, and because that is
     * what a watch puts there. Drawn small and quiet: it is a flag saying
     * something is armed, not a second time to read.
     */
    private fun drawAlarmLine(
        canvas: Canvas,
        alarm: List<Cell>,
        top: Float,
        digitW: Float,
        digitH: Float,
        flagged: Boolean
    ) {
        val flag = if (flagged) digitH * ALARM_FLAG else 0f
        val row = rowWidth(alarm) * digitW
        val left = (width - (flag + row)) / 2f
        if (flagged) {
            drawBell(canvas, left + flag * 0.42f, top + digitH * 0.5f, digitH * 0.42f)
        }
        drawRow(canvas, alarm, top, digitW, digitH, "a", leftEdge = left + flag)
    }

    /**
     * A bell, in the ink the bars are lit in.
     *
     * Four strokes and no font: a glyph borrowed from a typeface is a
     * glyph that is missing on somebody's phone, and this one has to be
     * there or the row is a time with nothing saying what it is.
     */
    private fun drawBell(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        lit.style = Paint.Style.FILL
        lit.color = litColour()
        lit.alpha = 255
        bell.reset()
        // The dome, sitting on its rim, with the clapper under it.
        bell.moveTo(cx - r * 0.72f, cy + r * 0.42f)
        bell.quadTo(cx - r * 0.60f, cy + r * 0.30f, cx - r * 0.56f, cy - r * 0.10f)
        bell.quadTo(cx - r * 0.50f, cy - r * 0.86f, cx, cy - r * 0.86f)
        bell.quadTo(cx + r * 0.50f, cy - r * 0.86f, cx + r * 0.56f, cy - r * 0.10f)
        bell.quadTo(cx + r * 0.60f, cy + r * 0.30f, cx + r * 0.72f, cy + r * 0.42f)
        bell.close()
        canvas.drawPath(bell, lit)
        canvas.drawCircle(cx, cy + r * 0.62f, r * 0.20f, lit)
    }

    private val bell = android.graphics.Path()

    /** How wide a weekday label is, in date-cell widths. */
    private fun weekdayCells(day: String?): Float {
        if (day == null) return 0f
        // A lit face writes it on the display, where a cell is a cell and
        // there is nothing to estimate.
        if (litDisplay()) return Segments.span(kind(), day) + WEEKDAY_LIT_GAP
        // Printed, it is type, and type is measured in the same units the
        // row is so the pair can be capped together: a three-letter label
        // is about two thirds of a cell.
        return day.length * WEEKDAY_CELLS + WEEKDAY_GAP
    }

    /**
     * The other cities, as a ladder of readouts under the time.
     *
     * Two columns, and both of them justified rather than centred: the
     * names end where the digits begin, so five cities of five different
     * lengths read as a list and not as a heap. The times are the same
     * bars the big one is made of, at a quarter of the size, which is what
     * makes this a clock with a second display on it rather than a clock
     * with a caption.
     *
     * Hours and minutes only. A second hand on a city eight time zones
     * away is a number that changes every second and tells you nothing:
     * the question is what part of the day it is over there.
     */
    private fun drawCities(
        canvas: Canvas,
        ladder: List<WorldClocks.City>,
        top: Float,
        digitW: Float,
        digitH: Float
    ) {
        val rows = ladder.map { it to cityCells(it) }
        val timeW = rows.maxOf { rowWidth(it.second) } * digitW
        ink.typeface = PRINT
        ink.textSize = digitH * CITY_NAME
        val nameW = rows.maxOf { ink.measureText(it.first.name) }
        val gutter = digitH * CITY_GUTTER
        val block = nameW + gutter + timeW
        val left = (width - block) / 2f
        var y = top
        for ((city, cells) in rows) {
            // The name in the caption's type and ending where the digits
            // begin; then the ink is the digits' again, centred in their
            // cells. Both every time round: a time printed in the digits'
            // own face leaves that face on the ink for the next name, and
            // a name left aligned to its end wrote the next time's digits
            // with their right edges on their cards' middles.
            ink.typeface = PRINT
            ink.textAlign = Paint.Align.RIGHT
            ink.color = theme.numeral
            ink.alpha = CITY_ALPHA
            canvas.drawText(city.name, left + nameW, y + digitH * 0.78f, ink)
            ink.alpha = 255
            ink.textAlign = Paint.Align.CENTER
            // Right-aligned against the far edge, so the minutes of every
            // city line up whatever the hours are written in.
            drawRow(
                canvas, cells, y, digitW, digitH, "w${city.tzId}",
                leftEdge = left + nameW + gutter + timeW - rowWidth(cells) * digitW
            )
            y += digitH * (1f + CITY_STEP)
        }
    }

    /** What time it is in one of them, to the minute. */
    private fun cityCells(city: WorldClocks.City): List<Cell> {
        val calendar = java.util.Calendar.getInstance(city.zone)
        calendar.timeInMillis = nowMs()
        return DigitalReadout.time(
            calendar.get(java.util.Calendar.HOUR_OF_DAY),
            calendar.get(java.util.Calendar.MINUTE),
            0,
            options().copy(seconds = false)
        )
    }

    /**
     * Whether the row tagged [tag] is a time going by: the time, unless it
     * is a time being set or one standing still for an alarm, and each
     * other city's ("w" and its zone).
     */
    private fun keepsTime(tag: String): Boolean = when {
        tag == "t" -> settingMs == null && frozenMs == null
        else -> tag.length > 1 && tag[0] == 'w'
    }

    /**
     * One row of cells, centred, each drawn in the chosen idiom.
     *
     * [tag] names the row so the two of them keep their own memories of
     * what was there before: the date changes once a day and the seconds
     * sixty times a minute, and a cell that took the other row's history
     * for its own would flip at midnight because the seconds had.
     */
    private fun drawRow(
        canvas: Canvas,
        cells: List<Cell>,
        top: Float,
        digitW: Float,
        digitH: Float,
        tag: String,
        leftEdge: Float? = null
    ) {
        val total = rowWidth(cells) * digitW
        var x = leftEdge ?: ((width - total) / 2f)
        rowsDrawn[tag] = top to top + digitH
        val wasStroke = lit.strokeWidth
        val wasText = ink.textSize
        lit.strokeWidth = barWidth(digitH)
        ink.textSize = digitH * 0.92f
        // How far above its cell's foot a whole number's ink ends: nothing
        // for bars, cards and drums, which fill their cells, and the margin
        // under printed type, which sits in the middle of its own.
        var rest = 0f
        for ((i, cell) in cells.withIndex()) {
            // Small cells stand where the whole numbers' ink stands, at
            // their own height and with bars and type to match — see
            // [smallSeconds]. Printed small seconds in a cell on the row's
            // foot would end that margin's other half below the hours.
            val scale = scaleOf(cells, i)
            val cellH = digitH * scale
            val cellTop = top + digitH - cellH - (1f - scale) * rest
            if (scale != 1f) {
                lit.strokeWidth = barWidth(cellH)
                ink.textSize = cellH * 0.92f
            }
            val w = widthOf(cell) * digitW * scale
            when (cell) {
                is Cell.Number -> {
                    val foot = drawNumber(canvas, cell, "$tag$i", x, cellTop, w, cellH)
                    if (scale == 1f) rest = top + digitH - foot
                    // Only while there is something to set, and only on a
                    // number worth turning. A grab box taller than the
                    // digit, because a finger aiming at a bar half a
                    // millimetre wide is a finger that misses.
                    if (settingMs != null && cell.weight > 0) {
                        grabs += Grab(
                            x - digitW * 0.12f, top - digitH * 0.35f,
                            x + w + digitW * 0.12f, top + digitH * 1.35f,
                            cell.weight
                        )
                        drawHandles(canvas, x + w / 2f, top, digitH)
                    }
                }
                // A colon keeps time on a time that is going by — ours,
                // and another city's, which is ours one zone along — and
                // holds still, lit, on one that is not: the next alarm
                // under the time, and an alarm's time being set on the
                // big digits. A colon ticking on those says they are now.
                Cell.Colon -> drawColon(canvas, x + w / 2f, cellTop, cellH, still = !keepsTime(tag))
                Cell.Slash -> drawSlash(canvas, x, top, w, digitH)
                is Cell.Token -> drawToken(canvas, cell.sun, x + w / 2f, top, digitH)
                Cell.Star -> {
                    val half = w / (2f * STAR_SPAN)
                    drawStar(canvas, x + half, top + digitH / 2f, half * STAR_WINDOW)
                }
            }
            noteCell("$tag$i", x, cellTop, w, cellH)
            if (scale != 1f) {
                lit.strokeWidth = barWidth(digitH)
                ink.textSize = digitH * 0.92f
            }
            x += w + gapAfter(cells, i) * digitW * scaleOf(cells, i + 1)
        }
        lit.strokeWidth = wasStroke
        ink.textSize = wasText
    }

    // ------------------------------------------------- the three idioms

    /**
     * What each place last had in it, and when it changed.
     *
     * Kept by position rather than by value, because that is what moves: a
     * card falls in the units place when the units change, and the tens
     * card beside it stays put. Keyed by the row and the index within it.
     */
    private class Was(var text: String, var changedAt: Long)

    private val drawn = HashMap<String, Was>()

    /** How far through its change the cell at [key] is, 1 when settled. */
    private fun progressOf(key: String, text: String): Float {
        val now = android.os.SystemClock.uptimeMillis()
        val was = drawn[key]
        if (was == null) {
            drawn[key] = Was(text, now - changeMs())
            return 1f
        }
        if (was.text != text) {
            was.changedAt = now
            was.text = text
            return 0f
        }
        val span = changeMs()
        if (span <= 0L) return 1f
        return ((now - was.changedAt) / span.toFloat()).coerceIn(0f, 1f)
    }

    /** What the cell at [key] is coming from, or null once it has landed. */
    private val leaving = HashMap<String, String>()

    /** Draws one number in the chosen idiom, and says where its ink ends below. */
    private fun drawNumber(
        canvas: Canvas,
        cell: Cell.Number,
        key: String,
        x: Float,
        top: Float,
        w: Float,
        h: Float
    ): Float {
        val before = drawn[key]?.text
        drawingKey = key
        val progress = progressOf(key, cell.text)
        if (progress == 0f && before != null && before != cell.text) {
            leaving[key] = before
            if (style == DigitStyle.CARD) turning += Triple(key, cell.text, h)
        }
        val from = if (progress < 1f) leaving[key] else null
        var foot = top + h
        when (style) {
            DigitStyle.SEGMENT, DigitStyle.COMET ->
                drawAsSegments(canvas, cell.text, x, top, w, h, key)
            DigitStyle.PLAIN -> foot = drawAsPrint(canvas, cell.text, x, top, w, h)
            DigitStyle.CARD -> drawAsCard(canvas, cell.text, from, progress, x, top, w, h)
            DigitStyle.ROLLER -> drawAsRoller(canvas, cell.text, from, progress, x, top, w, h, cell.of)
            DigitStyle.LUMITIME -> drawAsNeon(canvas, cell.text, from, progress, x, top, w, h)
        }
        if (progress >= 1f) leaving.remove(key)
        return foot
    }

    /**
     * Bars behind a mask, on whichever display this script writes its
     * numbers on — see [Segments].
     *
     * Every one of them is lit now. Theirs were a font here until the
     * chart they come from was read arm by arm; a font is a picture of a
     * display, and the one script on this clock that could not have an
     * unlit bar behind it, could not be poked and could not be made
     * thicker was the one that most looked like it should.
     */
    private fun drawAsSegments(
        canvas: Canvas, text: String, x: Float, top: Float, w: Float, h: Float, key: String
    ) {
        val kind = kind()
        val masks = Segments.spell(kind, text)
        if (masks.isEmpty()) return
        segments.weight = weight
        segments.ghosts = ghosts
        segments.row(
            canvas, kind, masks, x, top, w, h,
            litColour(), theme.minorTick, burntAt(key, masks.size)
        )
        if (pokeable) {
            val gap = Segments.gap(kind)
            val cell = w / (masks.size + (masks.size - 1) * gap)
            laid += Laid(key, kind, x, top, cell, cell * (1f + gap), h, masks.size)
        }
    }

    /**
     * Neon behind a mask, uncovered and covered by a shutter that turns.
     *
     * On the Lumitime each digit's lamps sat behind a disc that turned
     * with the gears, and a number changed by the disc sweeping across
     * it: what the shutter's edge has passed shows the new number, what
     * it has not passed is still the old one. So the edge goes once round
     * the middle of the digit, clockwise from twelve, over [SWEEP_MS], and
     * each side of it is drawn as the number it shows — a lamp lights, or
     * goes out, as the edge crosses it, and a bar the edge is half way
     * across is half lit.
     *
     * Each lit bar glows on the smoked glass round it and is hotter along
     * its middle, which is what a neon lamp behind a cut does.
     */
    private fun drawAsNeon(
        canvas: Canvas, text: String, from: String?, progress: Float, x: Float, top: Float, w: Float, h: Float
    ) {
        val kind = kind()
        val masks = Segments.spell(kind, text)
        if (masks.isEmpty()) return
        segments.weight = weight
        segments.ghosts = ghosts
        segments.halo = NEON_HALO
        segments.core = neonCore()
        val lit = litColour()
        val old = if (from != null && progress < 1f) Segments.spell(kind, from) else null
        if (old == null || old.size != masks.size) {
            segments.row(canvas, kind, masks, x, top, w, h, lit, lit)
        } else {
            val swept = 360f * SWEEP_EASE.getInterpolation(progress)
            shutter(canvas, x, top, w, h, -90f, swept) {
                segments.row(canvas, kind, masks, x, top, w, h, lit, lit)
            }
            shutter(canvas, x, top, w, h, -90f + swept, 360f - swept) {
                segments.row(canvas, kind, old, x, top, w, h, lit, lit)
            }
        }
        segments.halo = 0f
        segments.core = 0
    }

    /**
     * Draws what [draw] draws only inside the wedge [from] degrees (as a
     * canvas counts them, from three o'clock) and [sweep] round, about the
     * middle of the cell at [x], [top] — far enough out to take in the
     * glow round the bars.
     */
    private inline fun shutter(
        canvas: Canvas, x: Float, top: Float, w: Float, h: Float, from: Float, sweep: Float, draw: () -> Unit
    ) {
        if (sweep <= 0f) return
        if (sweep >= 360f) {
            draw()
            return
        }
        val cx = x + w / 2f
        val cy = top + h / 2f
        val reach = (w + h) * 2f
        wedgeBox.set(cx - reach, cy - reach, cx + reach, cy + reach)
        wedge.reset()
        wedge.moveTo(cx, cy)
        wedge.arcTo(wedgeBox, from, sweep)
        wedge.close()
        canvas.save()
        canvas.clipPath(wedge)
        draw()
        canvas.restore()
    }

    private val wedge = android.graphics.Path()
    private val wedgeBox = android.graphics.RectF()

    /**
     * How much wider than its cells the row is drawn, in digit widths:
     * the neon's glow, which reaches out past the bars at either end as
     * far as [NEON_HALO] says, and the card's pins and shadow. Nothing on
     * the other mechanisms, which end where their cells do.
     */
    private fun glowRoom(): Float = when (style) {
        DigitStyle.LUMITIME -> Segments.native(kind()) * weight * NEON_HALO / cellRatio()
        // And a card's: the pins of its axle out of either side, and its
        // shadow spreading under it.
        DigitStyle.CARD -> 2f * CARD_PIN_OUT + 2f * 0.9f * CARD_SHADOW_DROP / cellRatio()
        else -> 0f
    }

    /**
     * The hot middle of a lit neon bar: the neon taken most of the way to
     * white — to the white of its own brightness, so that a lamp turned
     * down for the night is not given a middle brighter than itself.
     */
    private fun neonCore(): Int {
        val c = litColour()
        val peak = maxOf(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))
        fun up(v: Int) = v + ((peak - v) * NEON_CORE_LIFT).toInt()
        return android.graphics.Color.argb(
            NEON_CORE_ALPHA,
            up(android.graphics.Color.red(c)), up(android.graphics.Color.green(c)), up(android.graphics.Color.blue(c))
        )
    }

    /**
     * The Lumitime's seconds: the star two wheels of spokes make in a
     * window beside the digits — see [NeonStar]. Seconds into the minute
     * by the clock this face is showing, to the millisecond, so it turns
     * rather than ticks.
     */
    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        NeonStar.draw(canvas, cx, cy, radius, nowMs(), litColour(), starScratch)
    }

    private val starScratch = NeonStar.Scratch()

    /** The day of the week as it was last written beside the date. */
    private var dayDrawn: String? = null

    /** For the tests: that. */
    internal fun weekdayDrawnForTest(): String? = dayDrawn

    /** Where each cell was last drawn — left, top, width, height — by its key; for the tests. */
    private val cellsDrawn = HashMap<String, FloatArray>()

    /** Notes where the cell keyed [key] was drawn, in the array it already has. */
    private fun noteCell(key: String, x: Float, top: Float, w: Float, h: Float) {
        val box = cellsDrawn.getOrPut(key) { FloatArray(4) }
        box[0] = x
        box[1] = top
        box[2] = w
        box[3] = h
    }

    /** For the tests: that, for the cell keyed [key] — "t4" is the time's fifth cell. */
    internal fun cellDrawnForTest(key: String): FloatArray? = cellsDrawn[key]

    /**
     * Where a row of modules ended up, so a finger can be told which bar
     * it landed on.
     *
     * Recorded as the row is drawn rather than worked out again on touch:
     * the layout depends on what the clock says, and the number a finger
     * arrives at is the number that was on the glass, not the one the
     * arithmetic would give a frame later.
     */
    private class Laid(
        val key: String,
        val kind: Segments.Kind,
        val x: Float,
        val top: Float,
        val cell: Float,
        val stride: Float,
        val height: Float,
        val modules: Int
    )

    private val laid = ArrayList<Laid>()

    /** Told when a bar goes out, so the app can make the noise. */
    var onPoked: (() -> Unit)? = null

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (settingMs != null) return rollTouch(event)
        // Two fingers on a clock that has the screen to itself size it,
        // whatever one finger would have done there.
        if (fullScreen && pinchTouch(event)) return true
        if (pokeable && style == DigitStyle.SEGMENT) return pokeTouch(event)
        // And the first of the two is kept, though it does nothing by
        // itself: a finger nobody keeps is not followed, and the second is
        // never heard of. A swipe is taken off it all the same — see
        // [StageLayout].
        return super.onTouchEvent(event) || fullScreen
    }

    /** Whether this touch has had two fingers in it, which a tap has not. */
    private var pinched = false

    private val pincher = android.view.ScaleGestureDetector(
        context,
        object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                pinchBy(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: android.view.ScaleGestureDetector) {
                pinchEnded()
            }
        }
    )

    /**
     * Makes the clock [factor] times the size it is on the glass now.
     *
     * Of the size it is, not of the size it was asked to be: pinched out
     * past the glass it has stopped at the glass, and the next pinch in
     * starts from there.
     */
    internal fun pinchBy(factor: Float) {
        if (!fullScreen || !factor.isFinite() || factor <= 0f) return
        // From what is written down, held to the glass — and not from
        // what was last drawn: fingers report faster than frames are
        // drawn, and every report between two frames started again from
        // the same picture, so that a pinch came to its last sliver.
        val from = bedsideZoom.coerceIn(BEDSIDE_ZOOM_LEAST, zoomRoom)
        bedsideZoom = (from * factor).coerceIn(BEDSIDE_ZOOM_LEAST, zoomRoom)
    }

    /**
     * Hands the touch to the pinch, and says whether it was one.
     *
     * The first finger down is nobody's yet — it may be a tap, or the
     * pager's swipe — so nothing is claimed until a second arrives. From
     * then to the last finger lifting the touch is the pinch's: the pager
     * is told not to take it for a swipe, and the lift at the end of it
     * is not a tap.
     */
    private fun pinchTouch(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            pinched = false
            // Taken hold of again while it settles: the fingers have it,
            // and what they have is the size it is.
            zoomSettling?.let {
                it.cancel()
                zoomSettling = null
                onBedsideZoomed?.invoke(bedsideZoom)
            }
        }
        pincher.onTouchEvent(event)
        if (event.pointerCount > 1 && !pinched) {
            pinched = true
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        return pinched
    }

    /**
     * The drum a finger has hold of, while it has hold of it.
     *
     * [weight] is what one detent is worth in minutes — see
     * [Cell.Number.weight] — [from] what was on the digits when the finger
     * took hold, and [taken] how many detents it is from there, so a drag
     * that goes down and comes back up ends where it started rather than
     * somewhere further on.
     */
    private class Rolling(val weight: Int, val downY: Float, val from: Long, var taken: Int = 0)

    private var rolling: Rolling? = null
    private var lastMoveY = 0f
    private var lastMoveAt = 0L
    private var glide: HandClocked? = null

    /**
     * Rolling a drum to set a time.
     *
     * Detents, because a number is not a continuous quantity: a drum lands
     * on a number and clicks, and between two of them it is not showing
     * half past anything. Inertia, because a drum has mass — and because
     * reaching fifty-nine minutes one detent at a time is not a gesture
     * anybody makes twice.
     *
     * The carry is not written down anywhere. Each drum is worth so many
     * minutes and the total wraps into a day, so rolling the minutes past
     * fifty-nine takes the hour with it exactly as a counter does — see
     * [Cell.Number.weight], and [put] for where a length stops.
     */
    private fun rollTouch(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                glide?.cancel()
                val weight = weightUnder(event.x, event.y)
                if (weight == 0) return false
                rolling = Rolling(weight, event.y, settingMs ?: return false)
                lastMoveY = event.y
                lastMoveAt = android.os.SystemClock.uptimeMillis()
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val hold = rolling ?: return false
                // Up is forwards. A drum turns towards you as its numbers
                // increase, which is the way every mechanical counter and
                // every picker on every phone has ever gone.
                val wanted = ((hold.downY - event.y) / detent()).toInt()
                if (wanted != hold.taken) {
                    val by = wanted - hold.taken
                    hold.taken = wanted
                    put(hold.from, hold.weight, wanted, by)
                }
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastMoveAt > 24L) {
                    lastMoveY = event.y
                    lastMoveAt = now
                }
                return true
            }
            android.view.MotionEvent.ACTION_UP -> {
                val hold = rolling ?: return false
                val elapsed =
                    (android.os.SystemClock.uptimeMillis() - lastMoveAt).coerceAtLeast(1L)
                val perSecond = (lastMoveY - event.y) / elapsed * 1000f
                rolling = null
                flingOn(hold.weight, perSecond)
                return true
            }
            android.view.MotionEvent.ACTION_CANCEL -> {
                rolling = null
                return true
            }
        }
        return false
    }

    /** How far a finger travels for one click of the drum. */
    private fun detent(): Float = resources.displayMetrics.density * DETENT_DP

    /** Which drum is under the finger, as its worth in minutes. */
    private fun weightUnder(px: Float, py: Float): Int {
        for (grab in grabs) {
            if (px >= grab.left && px <= grab.right && py >= grab.top && py <= grab.bottom) {
                return grab.weight
            }
        }
        return 0
    }

    /**
     * The drum worth [weight] minutes a click turned [clicks] of them from
     * where [from] had it, the last [by] now.
     *
     * An hour of the day goes round. A length stops at each end: thrown
     * down from a quarter of an hour it went by nought and came to rest at
     * twenty-three hours and fifty-three minutes. It is the drum that
     * stops, at the last click there is room for — the hours of three
     * quarters of an hour do not go down, and take no minutes with them.
     */
    private fun put(from: Long, weight: Int, clicks: Int, by: Int) {
        val was = settingMs ?: return
        val click = weight * MINUTE_MS
        val now = if (settingLength) {
            from + clicks.toLong().coerceIn(-(from / click), (DAY_MS - MINUTE_MS - from) / click) * click
        } else {
            (((from + clicks * click) % DAY_MS) + DAY_MS) % DAY_MS
        }
        if (now == was) return
        // Set without letting the setter drop the drag that is turning it.
        val hold = rolling
        settingMs = now
        rolling = hold
        onSettingChanged?.invoke(now)
        repeat(kotlin.math.abs(by).coerceAtMost(3)) { onDetent?.invoke() }
    }

    /**
     * The drum keeps turning after the finger lets go, and slows to a stop
     * on a detent.
     *
     * Capped, and hard. An uncapped fling on a drum worth ten hours a
     * click is a flick that puts the alarm most of a day from where
     * anybody meant it — and the wrap makes that invisible: you look up
     * and it is showing a plausible wrong time.
     */
    private fun flingOn(weight: Int, perSecond: Float) {
        val steps = (perSecond / detent() * FLING_SECONDS).toInt()
            .coerceIn(-MAX_FLING, MAX_FLING)
        if (steps == 0) return
        val from = settingMs ?: return
        var paid = 0
        glide = HandClocked((kotlin.math.abs(steps) * FLING_MS_PER_STEP).coerceAtMost(900L)) {
            val wanted = (steps * slowing(it, 1.8f)).toInt()
            put(from, weight, wanted, wanted - paid)
            paid = wanted
        }.also { it.start() }
    }

    /** For the tests: a drum that has been thrown, on its way. */
    internal fun glideForTest(): HandClocked? = glide

    /** For the tests: the drum worth [weight] minutes thrown at so many pixels a second. */
    internal fun flingForTest(weight: Int, perSecond: Float) = flingOn(weight, perSecond)

    /** For the tests: turn the drum worth [weight] minutes by [steps]. */
    internal fun rollForTest(weight: Int, steps: Int) = put(settingMs ?: 0L, weight, steps, steps)

    /** For the tests: what a finger at this point would take hold of. */
    internal fun weightUnderForTest(px: Float, py: Float): Int = weightUnder(px, py)

    /** The middle of the drum worth [weight] minutes, for the help's finger — see [GestureHelp]; the middle of the clock with none laid. */
    internal fun spotOfDrum(weight: Int): Spot =
        grabs.firstOrNull { it.weight == weight }?.let { Spot((it.left + it.right) / 2f, (it.top + it.bottom) / 2f) }
            ?: Spot(width / 2f, height / 2f)

    /** The middle of one of the bars that can be put out: the upright ones of the first digit, top right and bottom right. */
    internal fun spotOfBar(which: Int): Spot {
        val row = laid.firstOrNull() ?: return Spot(width / 2f, height / 2f)
        val bar = Segments.bars(row.kind).filter { it.x0 == it.x1 && it.x0 > 0.6f }.sortedBy { it.y0 }.let { it[which % it.size] }
        return Spot(row.x + bar.x0 * row.cell, row.top + (bar.y0 + bar.y1) / 2f * row.height)
    }

    /** For the tests: the middle of the drum worth [weight] minutes. */
    internal fun grabForTest(weight: Int): Pair<Float, Float> {
        val grab = grabs.first { it.weight == weight }
        return (grab.left + grab.right) / 2f to (grab.top + grab.bottom) / 2f
    }

    /**
     * Where each drum ended up, so a finger can be told which it landed on.
     *
     * Only filled while a time is being set. A clock showing the time has
     * nothing to grab, which is what keeps this gesture out of the way of
     * the swipes between cards.
     */
    private class Grab(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val weight: Int
    )

    private val grabs = ArrayList<Grab>()

    private fun pokeTouch(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked != android.view.MotionEvent.ACTION_DOWN) {
            return event.actionMasked == android.view.MotionEvent.ACTION_UP
        }
        val row = laid.firstOrNull {
            event.y >= it.top - it.height * 0.15f &&
                event.y <= it.top + it.height * 1.15f &&
                event.x >= it.x && event.x <= it.x + it.stride * it.modules
        } ?: return false
        val index = ((event.x - row.x) / row.stride).toInt().coerceIn(0, row.modules - 1)
        val bit = segments.barUnder(
            row.kind, event.x, event.y,
            row.x + row.stride * index, row.top, row.cell, row.height
        )
        if (bit == 0) return false
        val held = burnt.getOrPut(row.key) { IntArray(row.modules) }
        if (held.size != row.modules) {
            burnt[row.key] = IntArray(row.modules).also { it[index] = bit }
        } else {
            held[index] = held[index] xor bit
        }
        onPoked?.invoke()
        invalidate()
        return true
    }

    /**
     * Type, centred in its cell, and nothing round it.
     *
     * No panel, no hinge, no drum. What makes the other three idioms
     * objects is exactly what this one has to be without, or it is a
     * flip card with the card taken away rather than a clock printed on
     * a screen. Gives back where the ink ends below.
     */
    private fun drawAsPrint(
        canvas: Canvas, text: String, x: Float, top: Float, w: Float, h: Float
    ): Float {
        ink.color = litColour()
        ink.typeface = faceFor()
        ink.textAlign = Paint.Align.CENTER
        fitInk(text, w, h)
        val gauge = gauge()
        val baseline = top + h / 2f - (gauge.top + gauge.bottom) / 2f
        canvas.drawText(text, x + w / 2f, baseline, ink)
        return baseline + gauge.bottom
    }

    /**
     * A card with the number printed on it, hinged across the middle, as
     * a split-flap has it.
     *
     * The top half of the old number is a leaf. When the number changes it
     * falls: over the hinge, in perspective, towards you and down, faster
     * and faster as anything hinged and let go falls — see [leafAngle] —
     * until it lies over the bottom half, where its back is the bottom of
     * the new number; then it comes up off its stop and down again, less
     * each time. Behind it, where it stood, the top of the new number is
     * already there; under it, until it lands, the bottom of the old one.
     *
     * The light is from above and in front. The card is lighter at the top
     * of each half and darker towards the hinge; the leaf darkens as it
     * turns away from the light and lightens as its back comes round to
     * face it; it shades the half behind it as it leans out, and the half
     * below as it comes down over it. The card sits on its own shadow, the
     * slit between its halves is dark, and the pins of its axle stand out
     * of its sides.
     */
    private fun drawAsCard(
        canvas: Canvas,
        text: String,
        from: String?,
        progress: Float,
        x: Float,
        top: Float,
        w: Float,
        h: Float
    ) {
        val turning = from != null && progress < 1f
        val angle = if (turning) leafAngle(progress.toDouble()) else LEAF_DOWN
        drawLeaf(canvas, x, top, w, h)
        ink.color = litColour()
        ink.typeface = faceFor()
        fitInk(text, w, h)
        // Behind the leaf, the top of the new number; under it, until the
        // flip is over, the bottom of the old one.
        cardText(canvas, text, x, top, w, h, upper = true)
        cardText(canvas, if (turning) from!! else text, x, top, w, h, upper = false)
        if (turning) {
            val mid = top + h / 2f
            val theta = Math.toRadians(angle)
            if (angle < 90.0) {
                // Leaning out over the half behind it.
                shadeFrom(canvas, x, mid, w, top, LEAF_SHADE_BEHIND * sin(theta).toFloat())
            } else {
                // Coming down over the half below: the nearer it gets, the
                // less light reaches under it, darkest at its edge.
                val edge = leafEdge(x, top, w, h, angle)
                shadeFrom(canvas, x, edge, w, top + h, LEAF_SHADE_UNDER * ((angle - 90.0) / 90.0).toFloat().coerceIn(0f, 1f))
            }
            drawFallingLeaf(canvas, if (angle < 90.0) from!! else text, angle, x, top, w, h)
        }
        drawHinge(canvas, x, top, w, h)
    }

    /** How far down the view the free edge of a leaf at [angle] is seen. */
    private fun leafEdge(x: Float, top: Float, w: Float, h: Float, angle: Double): Float {
        val half = h / 2f
        val theta = Math.toRadians(angle)
        val s = leafScale(h, half * sin(theta).toFloat())
        return top + half - (half * cos(theta)).toFloat() * s
    }

    /** How much nearer things look at [toward] in front of the card: a pinhole [LEAF_EYE] heights away. */
    private fun leafScale(h: Float, toward: Float): Float {
        val eye = LEAF_EYE * h
        return eye / (eye - toward)
    }

    /**
     * The leaf itself, at [angle]: its front — the top of [label] — while
     * it is above the hinge, and its back — the bottom of [label] — once
     * it is past it, mapped onto where a pinhole would see it: the hinge
     * where it is, the free edge nearer and so wider, foreshortened by
     * the cosine. Then darkened by how far it faces from the light.
     */
    private fun drawFallingLeaf(canvas: Canvas, label: String, angle: Double, x: Float, top: Float, w: Float, h: Float) {
        val half = h / 2f
        val mid = top + half
        val theta = Math.toRadians(angle)
        val s = leafScale(h, half * sin(theta).toFloat())
        val freeY = mid - (half * cos(theta)).toFloat() * s
        val cx = x + w / 2f
        val front = angle < 90.0
        leafSrc[0] = x; leafSrc[1] = if (front) top else top + h
        leafSrc[2] = x + w; leafSrc[3] = leafSrc[1]
        leafSrc[4] = x + w; leafSrc[5] = mid
        leafSrc[6] = x; leafSrc[7] = mid
        leafDst[0] = cx - w / 2f * s; leafDst[1] = freeY
        leafDst[2] = cx + w / 2f * s; leafDst[3] = freeY
        leafDst[4] = x + w; leafDst[5] = mid
        leafDst[6] = x; leafDst[7] = mid
        leafMatrix.setPolyToPoly(leafSrc, 0, leafDst, 0, 4)
        leafDst.copyInto(leafDrawn.getOrPut(drawingKey) { FloatArray(8) })
        canvas.save()
        canvas.concat(leafMatrix)
        cardHalf(canvas, x, top, w, h, upper = front)
        cardText(canvas, label, x, top, w, h, upper = front)
        // The light on it: Lambert, from above and in front, against what
        // a half facing you square on gets.
        val ny = if (front) sin(theta) else -sin(theta)
        val nz = if (front) cos(theta) else -cos(theta)
        val lit = ((ny * LIGHT_Y + nz * LIGHT_Z) / LIGHT_Z).coerceIn(0.0, 1.0)
        val shown = LEAF_AMBIENT + (1.0 - LEAF_AMBIENT) * lit
        if (shown < 1.0) {
            card.shader = null
            card.color = android.graphics.Color.BLACK
            card.alpha = ((1.0 - shown) * 255).toInt()
            canvas.drawRect(x, if (front) top else mid, x + w, if (front) mid else top + h, card)
            card.alpha = 255
        }
        canvas.restore()
    }

    /** A shadow on a half, strongest along the line at [from] and gone by [to]. */
    private fun shadeFrom(canvas: Canvas, x: Float, from: Float, w: Float, to: Float, strength: Float) {
        if (strength <= 0f || abs(to - from) < 1f) return
        card.shader = android.graphics.LinearGradient(
            0f, from, 0f, to,
            (strength.coerceIn(0f, 1f) * 255).toInt() shl 24, 0,
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawRect(x, minOf(from, to), x + w, maxOf(from, to), card)
        card.shader = null
    }

    /**
     * The blank card a number is printed on: its shadow, and its two
     * halves.
     *
     * Its own function because the numbers are not the only thing on this
     * face printed on a card — the day of the week is on one too.
     */
    private fun drawLeaf(canvas: Canvas, x: Float, top: Float, w: Float, h: Float) {
        // Its shadow on the face: three layers, each a little lower and
        // fainter, so the edge of it is soft.
        val corner = h * CARD_CORNER
        card.shader = null
        card.color = android.graphics.Color.BLACK
        for (k in 1..3) {
            card.alpha = CARD_SHADOW_ALPHA / k
            val drop = h * CARD_SHADOW_DROP * k
            canvas.drawRoundRect(x - drop * 0.3f, top + drop, x + w + drop * 0.3f, top + h + drop, corner, corner, card)
        }
        card.alpha = 255
        cardHalf(canvas, x, top, w, h, upper = true)
        cardHalf(canvas, x, top, w, h, upper = false)
    }

    /**
     * One half of a card: rounded where it is the card's edge and square at
     * the hinge, lighter at its top than at its foot, which is what light
     * from above does to anything that faces you.
     */
    private fun cardHalf(canvas: Canvas, x: Float, top: Float, w: Float, h: Float, upper: Boolean) {
        val mid = top + h / 2f
        val corner = h * CARD_CORNER
        val face = cardColour()
        cardRadii.fill(0f)
        if (upper) for (i in 0..3) cardRadii[i] = corner else for (i in 4..7) cardRadii[i] = corner
        cardPath.reset()
        cardPath.addRoundRect(x, if (upper) top else mid, x + w, if (upper) mid else top + h, cardRadii, Path.Direction.CW)
        card.color = 0xFFFFFFFF.toInt()
        card.shader = android.graphics.LinearGradient(
            0f, if (upper) top else mid, 0f, if (upper) mid else top + h,
            if (upper) toned(face, CARD_TOP_LIFT) else toned(face, -CARD_UNDER_SLIT),
            if (upper) toned(face, -CARD_HINGE_DIM) else toned(face, CARD_FOOT_LIFT),
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawPath(cardPath, card)
        card.shader = null
    }

    /** The half of [text] printed on one half of a card. */
    private fun cardText(canvas: Canvas, text: String, x: Float, top: Float, w: Float, h: Float, upper: Boolean) {
        val mid = top + h / 2f
        canvas.save()
        canvas.clipRect(x, if (upper) top else mid, x + w, if (upper) mid else top + h)
        canvas.drawText(text, x + w / 2f, mid + inkOffset(), ink)
        canvas.restore()
    }

    /**
     * The slit between the halves and the pins of the axle, which are the
     * whole reason the thing reads as two leaves on a spindle and not as
     * one number cut in half.
     */
    private fun drawHinge(canvas: Canvas, x: Float, top: Float, w: Float, h: Float) {
        val mid = top + h / 2f
        val slit = h * CARD_SLIT
        card.shader = null
        card.color = toned(theme.face, -0.55f)
        canvas.drawRect(x, mid - slit, x + w, mid + slit, card)
        // The lip of the lower leaf, catching the light just under it.
        card.color = toned(cardColour(), CARD_LIP)
        canvas.drawRect(x, mid + slit, x + w, mid + slit * 1.8f, card)
        // The pins, out of either side.
        card.color = toned(theme.rim, -0.25f)
        val pinW = w * CARD_PIN_OUT
        val pinH = h * CARD_PIN_TALL
        canvas.drawRoundRect(x - pinW, mid - pinH / 2f, x + pinW * 0.4f, mid + pinH / 2f, pinH / 3f, pinH / 3f, card)
        canvas.drawRoundRect(x + w - pinW * 0.4f, mid - pinH / 2f, x + w + pinW, mid + pinH / 2f, pinH / 3f, pinH / 3f, card)
    }

    /** What a card is made of: the case's colour a quarter of the way over the face, as the cards always were. */
    private fun cardColour(): Int = blend(theme.face, theme.rim, CARD_MIX)

    /** [colour] lightened by [by] towards white, or darkened towards black where [by] is below nought. */
    private fun toned(colour: Int, by: Float): Int {
        fun c(v: Int) = if (by >= 0f) v + ((255 - v) * by).toInt() else (v * (1f + by)).toInt()
        return android.graphics.Color.argb(
            android.graphics.Color.alpha(colour),
            c(android.graphics.Color.red(colour)), c(android.graphics.Color.green(colour)), c(android.graphics.Color.blue(colour))
        )
    }

    private fun blend(a: Int, b: Int, t: Float): Int = android.graphics.Color.argb(
        255,
        (android.graphics.Color.red(a) + (android.graphics.Color.red(b) - android.graphics.Color.red(a)) * t).toInt(),
        (android.graphics.Color.green(a) + (android.graphics.Color.green(b) - android.graphics.Color.green(a)) * t).toInt(),
        (android.graphics.Color.blue(a) + (android.graphics.Color.blue(b) - android.graphics.Color.blue(a)) * t).toInt()
    )

    private val cardPath = Path()
    private val cardRadii = FloatArray(8)
    private val leafSrc = FloatArray(8)
    private val leafDst = FloatArray(8)
    private val leafMatrix = android.graphics.Matrix()

    /** The key of the cell being drawn, so what is drawn for it can be kept for the tests. */
    private var drawingKey = ""

    /** Where each falling leaf was last drawn: its free edge's two corners, then the hinge's. */
    private val leafDrawn = HashMap<String, FloatArray>()

    /** For the tests: that, for the cell keyed [key]. */
    internal fun leafForTest(key: String): FloatArray? = leafDrawn[key]

    /** For the tests: how long a number takes to change on this mechanism. */
    internal fun changeMsForTest(): Long = changeMs()

    /**
     * A band printed with the numbers, running over a roller behind a
     * window cut square through the plate.
     *
     * "En el modo rodillo, no me convence que las esquinas estén
     * redondeadas, no me da efecto de rodillo." It was a drum with ten
     * numbers round it, behind a rounded window, and a drum cannot curve
     * inside a window the height of one of its numbers without its
     * numbers overlapping on it: they did — 0.86 of the window in ink on
     * 0.75 of one between them — and still it hardly curved, a fifth of a
     * turn on show and six per cent less light at the edge. So the numbers
     * are printed on a band, [BAND_SPACING] of their height apart, and the
     * band runs over a roller [ROLLER_RADIUS] of the window in radius, as
     * a tape counter's does. Each line of the band is where the roller
     * puts it: φ = s/R round from the front for a line s along the band,
     * R sin φ from the middle of the window and R(1 − cos φ) further off,
     * seen through a pinhole [DRUM_EYE] window heights away. So the number
     * standing in the window bows — full height across its middle, its
     * top and bottom turned away and pressed together; the band narrows
     * as it goes over, its edges curving in towards the window's top and
     * bottom corners, where the dark inside the counter shows; and the
     * numbers before and after it on the band show at the window's top and
     * bottom, going over the roller.
     *
     * Lit from above and in front, [ROLLER_LIGHT_DEG] over the line of
     * sight: the band as bright as it faces the light, cos(φ + α), on the
     * [DRUM_AMBIENT] the room gives it everywhere, and the light's
     * reflection off it, Blinn and Phong's, where it faces half way
     * between the light and the eye — a line across the roller above its
     * middle. The window is cut square through a plate [PLATE_THICK]
     * thick standing [PLATE_GAP] off the band: its top edge throws its
     * shadow down the band as far as the light over it reaches, softened
     * by the lamp's own breadth, and the window's walls show inside its
     * edge, lit as they face. Between numbers the band moves on by one,
     * as a spring-loaded counter does — a little past its stop and back,
     * see [drumTurn] — the one leaving going up over the top as the one
     * arriving comes up from below.
     */
    private fun drawAsRoller(
        canvas: Canvas,
        text: String,
        from: String?,
        progress: Float,
        x: Float,
        top: Float,
        w: Float,
        h: Float,
        of: Int
    ) {
        val r = drumRadius(h).toDouble()
        val eye = DRUM_EYE * h
        val inner = plateInner(h)
        val openW = w * inner
        val openH = h * inner
        val cx = x + w / 2f
        val cy = top + h / 2f
        // Behind the band, the dark inside of the counter.
        card.shader = null
        card.color = toned(theme.face, HOUSING_TONE)
        canvas.drawRect(x, top, x + w, top + h, card)
        canvas.save()
        canvas.clipRect(cx - openW / 2f, cy - openH / 2f, cx + openW / 2f, cy + openH / 2f)
        drawBandPaper(canvas, cx, cy, openW, r, eye)
        ink.color = litColour()
        ink.typeface = faceFor()
        fitInk(text, openW, h * BAND_INK / FILL)
        // A fifth of their own height between them, whichever bound their
        // size, the window's height or its width.
        val pitch = gauge().tall * BAND_SPACING.toDouble()
        bandPitch[drawingKey] = pitch
        val turning = from != null && progress < 1f
        val shift = if (turning) drumTurn(progress.toDouble()) * pitch else 0.0
        val leaving = from ?: text
        // On the band, from the top of the window down: the number before
        // the one leaving, the one leaving, the one arriving, the one after.
        val shown = ArrayList<Pair<String, Double>>(4)
        shown += bandNeighbour(leaving, -1, of) to -pitch - shift
        shown += leaving to -shift
        if (turning) {
            shown += text to pitch - shift
            shown += bandNeighbour(text, 1, of) to 2 * pitch - shift
        } else {
            shown += bandNeighbour(text, 1, of) to pitch
        }
        val stood = drumDrawn.getOrPut(drawingKey) { DoubleArray(2) }
        stood[0] = -shift / r
        stood[1] = if (turning) (pitch - shift) / r else 0.0
        bandShown[drawingKey] = shown.map { it.first }
        val reach = r * PI / 2.0 + pitch / 2.0
        for ((number, centre) in shown) {
            if (number.isEmpty() || abs(centre) > reach) continue
            onBand(canvas, number, centre, cx, cy, openW, r, eye, pitch)
        }
        // The plate's shadow down the band, and the light's reflection off
        // it, over the band and its numbers alike: worked out row by row.
        val rows = maxOf(1, kotlin.math.ceil(openH).toInt())
        val columns = rollerColumns(rows, openH.toDouble(), r, eye, h.toDouble())
        bandRect.set(cx - openW / 2f, cy - openH / 2f, cx + openW / 2f, cy + openH / 2f)
        canvas.drawBitmap(columns.first, null, bandRect, shadePaint)
        canvas.drawBitmap(columns.second, null, bandRect, shinePaint)
        canvas.restore()
        drawWindowWalls(canvas, x, top, w, h, inner)
    }

    /** The number [step] places on from [text] round a band of the noughts to [of]; nothing if [text] is not a number. */
    private fun bandNeighbour(text: String, step: Int, of: Int): String {
        val value = text.toIntOrNull() ?: return ""
        val count = of + 1
        if (count <= 1) return ""
        return (((value + step) % count + count) % count).toString()
    }

    /**
     * How far in from the window's edge, as a share of it, the plate's
     * back edge shows: the front edge is the window, and the back one,
     * [PLATE_THICK] further from the eye, is drawn smaller by the pinhole —
     * between them, the walls.
     */
    private fun plateInner(h: Float): Float {
        val eye = DRUM_EYE * h
        val front = (PLATE_GAP + PLATE_THICK) * h
        val back = PLATE_GAP * h
        return ((eye - front) / (eye - back)).toFloat()
    }

    /** How bright the band is a turn of [phi] round from the front, from the lamp and the room: [DRUM_AMBIENT] + (1 − it)·cos(φ + α). */
    private fun bandLight(phi: Double): Double =
        DRUM_AMBIENT + (1.0 - DRUM_AMBIENT) * cos(phi + ROLLER_LIGHT).coerceAtLeast(0.0)

    /** Where [onRoller] puts a line, drawn into here a frame at a time rather than into a new pair each time. */
    private val rollerAt = DoubleArray(2)

    /** Where a line [phi] round from the front of a roller [r] across shows, seen from [eye] away: how far below the window's middle, and how wide against at the front. */
    private fun onRoller(phi: Double, r: Double, eye: Double, into: DoubleArray) {
        val turned = phi.coerceIn(-PI / 2.0, PI / 2.0)
        val s = eye / (eye + r * (1.0 - cos(turned)))
        into[0] = r * sin(turned) * s
        into[1] = s
    }

    /**
     * The band's paper over the roller, from its top to its bottom: a mesh
     * of [BAND_ROWS] rows, each where the roller puts it and as wide as the
     * pinhole draws it — so its edges curve in towards the top and the
     * bottom — in the paper's colour as lit there.
     */
    private fun drawBandPaper(canvas: Canvas, cx: Float, cy: Float, openW: Float, r: Double, eye: Double) {
        val paper = cardColour()
        val at = rollerAt
        for (row in 0..BAND_ROWS) {
            val phi = (row.toDouble() / BAND_ROWS - 0.5) * PI
            onRoller(phi, r, eye, at)
            val y = cy + at[0].toFloat()
            val half = openW / 2f * at[1].toFloat()
            bandVerts[row * 4] = cx - half
            bandVerts[row * 4 + 1] = y
            bandVerts[row * 4 + 2] = cx + half
            bandVerts[row * 4 + 3] = y
            val colour = toned(paper, (bandLight(phi) - 1.0).toFloat())
            bandTint[row * 2] = colour
            bandTint[row * 2 + 1] = colour
        }
        canvas.drawBitmapMesh(whitePixel, 1, BAND_ROWS, bandVerts, 0, bandTint, 0, null)
    }

    /**
     * [text] printed on the band with its middle [centre] along it from
     * the front of the roller: rendered flat once, a strip [pitch] tall,
     * then laid over the roller line by line through a mesh, each row
     * where the roller and the pinhole put it and as light as it faces
     * the light.
     */
    private fun onBand(canvas: Canvas, text: String, centre: Double, cx: Float, cy: Float, openW: Float, r: Double, eye: Double, pitch: Double) {
        val flat = drumGlyph(text, openW, pitch.toFloat())
        val at = rollerAt
        for (row in 0..DRUM_ROWS) {
            val phi = (centre + (row.toDouble() / DRUM_ROWS - 0.5) * pitch) / r
            onRoller(phi, r, eye, at)
            val y = cy + at[0].toFloat()
            val half = openW / 2f * at[1].toFloat()
            drumVerts[row * 4] = cx - half
            drumVerts[row * 4 + 1] = y
            drumVerts[row * 4 + 2] = cx + half
            drumVerts[row * 4 + 3] = y
            val light = if (abs(phi) >= PI / 2.0) 0.0 else bandLight(phi)
            val grey = (light * 255.0 + 0.5).toInt().coerceIn(0, 255)
            val colour = (0xFF shl 24) or (grey shl 16) or (grey shl 8) or grey
            drumTint[row * 2] = colour
            drumTint[row * 2 + 1] = colour
        }
        canvas.drawBitmapMesh(flat, 1, DRUM_ROWS, drumVerts, 0, drumTint, 0, null)
    }

    /**
     * The turn round the roller that the row [y] below the window's middle
     * sees: Newton's method on R sin φ · e/(e + R(1 − cos φ)) = y, from
     * the arcsine of y/R.
     */
    private fun turnAt(y: Double, r: Double, eye: Double): Double {
        var phi = kotlin.math.asin((y / r).coerceIn(-1.0, 1.0))
        repeat(8) {
            val c = cos(phi)
            val sn = sin(phi)
            val s = eye / (eye + r * (1.0 - c))
            val f = r * sn * s - y
            val df = r * c * s - r * sn * s * s * (r * sn) / eye
            if (df != 0.0) phi = (phi - f / df).coerceIn(-PI / 2.0, PI / 2.0)
        }
        return phi
    }

    /**
     * How much of the lamp the plate hides from the band a turn of [phi]
     * round the roller, nought to one. The ray from the band to the lamp
     * climbs tan α for each unit it comes towards the eye; it clears the
     * plate if it is still below the window's top edge where it passes
     * the plate's front face. The lamp is a disc [ROLLER_LAMP_DEG] in
     * radius, so the edge of the shadow is a band — its penumbra — the
     * rays from the lamp's top and bottom bounding it.
     */
    private fun plateShadow(phi: Double, r: Double, eye: Double, h: Double): Double {
        val up = -r * sin(phi)
        val back = -r * (1.0 - cos(phi))
        val front = (PLATE_GAP + PLATE_THICK) * h
        // The window's top edge where the plate's front face is: drawn at
        // the window's top, so half a window up through the pinhole.
        val edge = h / 2.0 * (eye - front) / eye
        val run = front - back
        val low = up + run * kotlin.math.tan(ROLLER_LIGHT - ROLLER_LAMP)
        val high = up + run * kotlin.math.tan(ROLLER_LIGHT + ROLLER_LAMP)
        if (high <= edge) return 0.0
        if (low >= edge) return 1.0
        val t = (high - edge) / (high - low)
        return t * t * (3.0 - 2.0 * t)
    }

    /**
     * The two columns laid over the band, [rows] tall for a window [openH]
     * across: the plate's shadow, as black taking away the lamp's share of
     * the light where the lamp is hidden; and the light's reflection, as
     * grey to add — Blinn and Phong's [ROLLER_GLOSS]·(N·H)^[ROLLER_SHINE],
     * H half way between the lamp and the eye, hidden where the lamp is.
     * Worked out per row, kept while the window keeps its size.
     */
    private fun rollerColumns(rows: Int, openH: Double, r: Double, eye: Double, h: Double): Pair<android.graphics.Bitmap, android.graphics.Bitmap> {
        val key = rows * 31 + (h * 8).toInt()
        rollerColumnsMade?.let { if (rollerColumnsKey == key) return it }
        val shade = IntArray(rows)
        val shine = IntArray(rows)
        for (i in 0 until rows) {
            val y = ((i + 0.5) / rows - 0.5) * openH
            val phi = turnAt(y, r, eye)
            val hidden = plateShadow(phi, r, eye, h)
            val lit = bandLight(phi)
            val direct = (1.0 - DRUM_AMBIENT) * cos(phi + ROLLER_LIGHT).coerceAtLeast(0.0)
            val kept = if (lit <= 0.0) 1.0 else (lit - direct * hidden) / lit
            val dark = ((1.0 - kept) * 255.0 + 0.5).toInt().coerceIn(0, 255)
            shade[i] = dark shl 24
            val gloss = ROLLER_GLOSS * Math.pow(cos(phi + ROLLER_LIGHT / 2.0).coerceAtLeast(0.0), ROLLER_SHINE) * (1.0 - hidden)
            val grey = (gloss * 255.0 + 0.5).toInt().coerceIn(0, 255)
            shine[i] = (0xFF shl 24) or (grey shl 16) or (grey shl 8) or grey
        }
        val made = android.graphics.Bitmap.createBitmap(shade, 1, rows, android.graphics.Bitmap.Config.ARGB_8888) to
            android.graphics.Bitmap.createBitmap(shine, 1, rows, android.graphics.Bitmap.Config.ARGB_8888)
        rollerColumnsMade = made
        rollerColumnsKey = key
        return made
    }

    private var rollerColumnsMade: Pair<android.graphics.Bitmap, android.graphics.Bitmap>? = null
    private var rollerColumnsKey = -1

    /**
     * The window's walls, between its edge and the plate's back edge: the
     * top one facing down, lit by the room alone; the sides facing across,
     * the same; the lower one facing up, lit by the lamp as well as it
     * slants, sin α — each against the plate's face, which faces the lamp
     * at cos α.
     */
    private fun drawWindowWalls(canvas: Canvas, x: Float, top: Float, w: Float, h: Float, inner: Float) {
        val face = DRUM_AMBIENT + (1.0 - DRUM_AMBIENT) * cos(ROLLER_LIGHT)
        val shut = (DRUM_AMBIENT / face - 1.0).toFloat()
        val open = (DRUM_AMBIENT + (1.0 - DRUM_AMBIENT) * sin(ROLLER_LIGHT)) / face - 1.0
        val dy = h * (1f - inner) / 2f
        val dx = w * (1f - inner) / 2f
        card.shader = null
        card.color = toned(theme.face, shut)
        canvas.drawRect(x, top, x + w, top + dy, card)
        canvas.drawRect(x, top + dy, x + dx, top + h - dy, card)
        canvas.drawRect(x + w - dx, top + dy, x + w, top + h - dy, card)
        card.color = toned(theme.face, open.toFloat())
        canvas.drawRect(x, top + h - dy, x + w, top + h, card)
    }

    private val bandRect = android.graphics.RectF()
    private val shadePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shinePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
    }

    /** A white pixel, which the band's mesh tints row by row. */
    private val whitePixel: android.graphics.Bitmap by lazy {
        android.graphics.Bitmap.createBitmap(intArrayOf(-1, -1, -1, -1), 2, 2, android.graphics.Bitmap.Config.ARGB_8888)
    }

    /** What each band last showed, top to bottom. */
    private val bandShown = HashMap<String, List<String>>()

    /** For the tests: that, for the cell keyed [key]. */
    internal fun bandShownForTest(key: String): List<String>? = bandShown[key]

    /** How big the roller is behind a window [h] tall. */
    private fun drumRadius(h: Float): Float = h * ROLLER_RADIUS

    /** For the tests: that, for a window the height of the time's digits. */
    internal fun drumRadiusForTest(): Float = drumRadius(cellsDrawn["t0"]?.get(3) ?: 0f)

    /** For the tests: how far off the glass the band is seen from, for the same window. */
    internal fun drumEyeForTest(): Double = DRUM_EYE * (cellsDrawn["t0"]?.get(3) ?: 0f)

    /** How far apart the numbers were last printed on each band, middle to middle. */
    private val bandPitch = HashMap<String, Double>()

    /** For the tests: that, for the cell keyed [key]. */
    internal fun bandPitchForTest(key: String): Double? = bandPitch[key]

    /** For the tests: how far in from the window's edge the plate's back edge shows, as a share of it. */
    internal fun plateInnerForTest(): Float = plateInner(cellsDrawn["t0"]?.get(3) ?: 0f)

    /** Where the numbers last drawn on each band stood: the one leaving, then the one arriving, in radians round the roller from the front. */
    private val drumDrawn = HashMap<String, DoubleArray>()

    /** For the tests: that, for the cell keyed [key]. */
    internal fun drumForTest(key: String): DoubleArray? = drumDrawn[key]

    /**
     * The number as printed flat on a strip of the band [tall] high and
     * [w] across — no paper, only the ink — kept for as long as nothing
     * about it changes.
     */
    private fun drumGlyph(text: String, w: Float, tall: Float): android.graphics.Bitmap {
        val wide = maxOf(1, kotlin.math.ceil(w).toInt())
        val high = maxOf(1, kotlin.math.ceil(tall).toInt())
        val key = "$text|${ink.color}|${ink.textSize}|${ink.typeface?.hashCode()}|$wide|$high"
        drumGlyphs[key]?.let { return it }
        val bitmap = android.graphics.Bitmap.createBitmap(wide, high, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bitmap).drawText(text, wide / 2f, high / 2f + inkOffset(), ink)
        drumGlyphs[key] = bitmap
        return bitmap
    }

    /** For the tests: [text] as printed flat on the band of the time's digits. */
    internal fun bandGlyphForTest(text: String): android.graphics.Bitmap? {
        val box = cellsDrawn["t0"] ?: return null
        val h = box[3]
        val openW = box[2] * plateInner(h)
        ink.color = litColour()
        ink.typeface = faceFor()
        fitInk(text, openW, h * BAND_INK / FILL)
        return drumGlyph(text, openW, (gauge().tall * BAND_SPACING))
    }

    /** The flat numbers, the most recently used kept. */
    private val drumGlyphs = object : LinkedHashMap<String, android.graphics.Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, android.graphics.Bitmap>?): Boolean =
            size > DRUM_GLYPHS_KEPT
    }

    private val drumVerts = FloatArray((DRUM_ROWS + 1) * 4)
    private val drumTint = IntArray((DRUM_ROWS + 1) * 2)
    private val bandVerts = FloatArray((BAND_ROWS + 1) * 4)
    private val bandTint = IntArray((BAND_ROWS + 1) * 2)


    /**
     * Sizes [ink] so [text] fills a box of [w] by [h].
     *
     * Measured off the glyphs rather than off the font size, because the
     * two are not the same number and one of the three alphabets here is
     * not ours: a point size that fills the box in a grotesque leaves
     * theirs sitting in the middle of it like a footnote, which is what it
     * did. What matters is how big the ink is, so the ink is what is
     * asked.
     */
    private fun fitInk(text: String, w: Float, h: Float) {
        if (text.isEmpty()) return
        ink.textSize = h
        val gauge = gauge()
        if (gauge.wide <= 0f || gauge.tall <= 0f) return
        // One character to a cell, whatever the cell is holding.
        val cell = w / text.length
        ink.textSize = h * minOf(cell * FILL / gauge.wide, h * FILL / gauge.tall)
    }

    /** The ink of the widest and the tallest digit, at [ink]'s size now. */
    private class Gauge(val wide: Float, val tall: Float, val top: Float, val bottom: Float)

    /**
     * All ten digits measured together, rather than the one in this cell.
     *
     * The reason a `1` on this face was a fifth taller than the digits
     * either side of it, in every photograph of a card, a drum or a
     * printed clock this app has ever taken.
     *
     * A cell is sized to fill its box, and a box has two sides: the size
     * that fits across and the size that fits down, whichever is smaller.
     * A `1` is a quarter as wide as an `8` in the ink, so its width never
     * came close to binding and it was drawn at the full height of the
     * cell — while every other digit was squeezed to fit the width. The
     * cell was the same size in both cases. What differed was the glyph
     * inside it, which is exactly what must *not* decide the size of
     * type: a row of numbers is a row of one size, and a display where
     * one numeral is bigger than its neighbours reads as a broken font.
     *
     * So the ten are measured as a set and the widest and the tallest of
     * them settle the size, once, for whatever the cell happens to be
     * showing. The baseline comes from the same measurement for the same
     * reason — centring each glyph on its own ink puts a `1` and a `7` at
     * two different heights.
     *
     * Not cached: it is ten calls to the text engine per row per frame,
     * and the alternative is a cache to invalidate whenever the typeface,
     * the size or the script changes, which is three ways to draw the
     * wrong thing to save arithmetic nobody can measure.
     */
    private fun gauge(): Gauge {
        val bounds = android.graphics.Rect()
        var wide = 0
        var tall = 0
        var top = 0
        var bottom = 0
        for (i in DIGITS.indices) {
            ink.getTextBounds(DIGITS, i, i + 1, bounds)
            wide = maxOf(wide, bounds.width())
            tall = maxOf(tall, bounds.height())
            top = minOf(top, bounds.top)
            bottom = maxOf(bottom, bounds.bottom)
        }
        return Gauge(wide.toFloat(), tall.toFloat(), top.toFloat(), bottom.toFloat())
    }

    /**
     * Where the baseline goes so the ink sits in the middle of its box.
     *
     * Not the font's own middle: a digit has no descender and their
     * alphabet hangs differently again, so centring on the metrics leaves
     * the row sitting high or low depending on which alphabet it is in.
     */
    private fun inkOffset(): Float {
        val gauge = gauge()
        return -(gauge.top + gauge.bottom) / 2f
    }

    // ------------------------------------------------------ punctuation

    /**
     * The ink the punctuation is drawn in, lit or unlit.
     *
     * The same two colours the bars use, because the colon is part of the
     * readout and not a caption on it.
     */
    private fun punctuation(on: Boolean) {
        lit.color = if (on) litColour() else theme.minorTick
        lit.alpha = if (on) 255 else GHOST_ALPHA
    }

    /**
     * The two small arrows that say a drum can be turned.
     *
     * Without them this face is a number and a banner, and nothing on it
     * says the number is the control. A dial does not have this problem —
     * a hand sticking out of a clock is a handle and everybody knows it —
     * and a row of digits has to be told to look grabbable.
     *
     * Faint on purpose. They are a hint and not furniture: once a finger
     * is on the drum they have done their job, and a clock covered in
     * arrows is a form.
     */
    private fun drawHandles(canvas: Canvas, cx: Float, top: Float, h: Float) {
        punctuation(false)
        lit.alpha = HANDLE_ALPHA
        val wide = h * 0.13f
        val tall = h * HANDLE_TALL
        val away = h * HANDLE_AWAY
        for (up in listOf(true, false)) {
            val tip = if (up) top - away - tall else top + h + away + tall
            val base = if (up) top - away else top + h + away
            val path = android.graphics.Path().apply {
                moveTo(cx, tip)
                lineTo(cx + wide / 2f, base)
                lineTo(cx - wide / 2f, base)
                close()
            }
            val was = lit.style
            lit.style = Paint.Style.FILL
            canvas.drawPath(path, lit)
            lit.style = was
        }
    }

    /**
     * The two dots between the groups.
     *
     * A third and two thirds of the way down, which is where every clock
     * with a colon on it puts them and — checked afterwards, not chosen —
     * within half a percent of where the Comet's drawing puts its two
     * lamps. Their size is the display's own and not the bar's: see
     * [Segments.separator], which is there because a colon drawn at the
     * thickness of a hairline stroke disappears.
     */
    private fun drawColon(canvas: Canvas, cx: Float, top: Float, h: Float, still: Boolean = false) {
        val breathing = breathing() && colonHeld == null && !still
        val on = colonHeld ?: (still || !blinkColon || breathing || DigitalReadout.blink(nowMs(), colonPeriodMs))
        punctuation(on)
        // Breathing takes the same second the blink would have used and
        // spends it going round rather than switching: full at the top of
        // the second, out for a moment at the half, and back. Out is what
        // a blink leaves behind and not nothing — the lamp is still
        // there, unlit — so the ink goes from the one to the other and
        // at each end is exactly what a blinking colon is.
        if (breathing) {
            val unlit = (GHOST_ALPHA shl 24) or (theme.minorTick and 0xFFFFFF)
            val full = (0xFF shl 24) or (litColour() and 0xFFFFFF)
            lit.color = androidx.core.graphics.ColorUtils.blendARGB(
                unlit, full, DigitalReadout.breath(nowMs(), colonPeriodMs)
            )
        }
        val was = lit.strokeWidth
        lit.strokeWidth = h * Segments.separator(kind()) * weight
        // The panel's whole alphabet leans, and on the drawing so does its
        // colon: the upper lamp sits to the right of the lower one. Two
        // dots on a vertical line between two leaning digits are the only
        // upright thing on the panel, and they show.
        val lean = if (script == DigitScript.ROMAN_COMET) h * CometPanel.COLON_LEAN else 0f
        canvas.drawPoint(cx + lean, top + h * 0.32f, lit)
        canvas.drawPoint(cx - lean, top + h * 0.68f, lit)
        lit.strokeWidth = was
    }

    /**
     * The sun or the moon, where AM and PM go.
     *
     * Drawn here rather than borrowed from [SkyGlyph], which is the dial's
     * sky and answers a different question: that one asks where the sun
     * actually is, works out the moon's phase and slides one into the other
     * through a real sunset. This is a mark on a display saying which half
     * of the day the reading belongs to — it must be the same two shapes
     * every time or it stops telling you anything, and it is drawn in the
     * bars' own ink because it is part of the readout and not a picture on
     * top of it.
     */
    private fun drawToken(canvas: Canvas, sun: Boolean, cx: Float, top: Float, h: Float) {
        punctuation(true)
        val r = h * 0.20f
        val cy = top + h / 2f
        if (sun) {
            canvas.drawCircle(cx, cy, r * 0.62f, lit)
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val dx = kotlin.math.cos(angle).toFloat()
                val dy = kotlin.math.sin(angle).toFloat()
                canvas.drawLine(
                    cx + dx * r * 0.95f, cy + dy * r * 0.95f,
                    cx + dx * r * 1.35f, cy + dy * r * 1.35f, lit
                )
            }
            return
        }
        // A crescent, cut rather than drawn: an arc with a second disc
        // taken out of it is the shape, and two arcs meeting at their
        // horns is a leaf.
        val path = android.graphics.Path().apply {
            addCircle(cx, cy, r, android.graphics.Path.Direction.CW)
            op(
                android.graphics.Path().apply {
                    addCircle(cx + r * 0.62f, cy - r * 0.24f, r * 0.92f, android.graphics.Path.Direction.CW)
                },
                android.graphics.Path.Op.DIFFERENCE
            )
        }
        val wasStyle = lit.style
        lit.style = Paint.Style.FILL
        canvas.drawPath(path, lit)
        lit.style = wasStyle
    }

    private fun drawSlash(canvas: Canvas, x: Float, top: Float, w: Float, h: Float) {
        punctuation(true)
        val s = lit.strokeWidth * 0.8f
        canvas.drawLine(x + s, top + h - s, x + w - s, top + s, lit)
    }

    companion object {
        /** How tall small seconds are beside the hours and minutes — see [smallSeconds]. */
        const val SECONDS_SCALE = 0.5f

        /**
         * How wide a cell is against its height.
         *
         * Seven bars make a narrow digit and sixteen make a squarer one —
         * there are four diagonals in there and a diagonal across a slot
         * is a stroke, not a letter.
         *
         * There was a second one here for Rome's module printed as type,
         * back when Rome's numerals were the time on a flip card. Rome
         * writes the date now, on a rail made of its own metal, and a
         * rail is never printed — so the number went with the case that
         * used it.
         */
        internal const val DIGIT_RATIO = 0.55f

        /** The space between two digits, and the tighter one by the dots. */
        private const val GAP = 0.28f
        private const val TIGHT_GAP = 0.13f

        /** How much of the face is left clear either side. */
        private const val MARGIN = 0.06f

        /** And the tallest a digit may be, as a share of the face. */
        private const val TALLEST = 0.34f

        /**
         * The same two, for a clock that has the screen to itself.
         *
         * The card's numbers are a compromise with the gear in one corner,
         * the toolbox in the other and five buttons along the bottom. With
         * those gone the only thing left to be polite to is the edge of
         * the glass, and a bedside clock that is still a third of the
         * height of the screen is a bedside clock nobody can read from the
         * bed.
         */
        private const val BEDSIDE_MARGIN = 0.035f
        private const val BEDSIDE_TALLEST = 0.62f

        /**
         * The smallest two fingers can make that clock, as a share of
         * the size it lays itself out at; and a ceiling for what is
         * written down, the real one being the glass, which is asked
         * every frame.
         */
        internal const val BEDSIDE_ZOOM_LEAST = 0.6f
        internal const val BEDSIDE_ZOOM_MOST = 4f

        /**
         * How much of the height everything drawn may take between it.
         *
         * Generous, because on every face laid out in a phone-shaped
         * window the width runs out first and this never bites. It bites
         * on the one thing whose shape somebody else chooses: a widget
         * pulled four cells wide and one tall, where the room is all
         * horizontal — and where a panel with rounded corners is drawn
         * round the lot, so the block has to keep clear of the corners as
         * well as the edges.
         */
        private const val BLOCK_FILL = 0.95f
        private const val CHIP_BLOCK_FILL = 0.80f


        /**
         * The ladder of other cities: how big a rung is, how much air is
         * above the first one and between them, how far the names sit from
         * the digits, and how loud a name is against a lit bar.
         *
         * Quiet on purpose. This is a second display on the same
         * instrument, not a second clock: it has to be readable from the
         * same distance and it must never be the first thing the eye lands
         * on, which is what a row of digits the same size as the time
         * would be.
         */
        private const val CITY_SCALE = 0.26f
        private const val CITY_GAP = 0.30f
        private const val CITY_STEP = 0.34f
        private const val CITY_NAME = 0.62f
        private const val CITY_GUTTER = 0.55f
        private const val CITY_ALPHA = 170

        /** How much more than the room the clock and its cities take when the cities begin to come in. */
        private const val FADE_FROM = 1.25f

        /** How long the size takes to settle out of the cities' fade, let go part way. */
        private const val ZOOM_SETTLE_MS = 260L

        /**
         * The day of the week beside the date: how big the label is
         * against a date digit, how far it sits from the numbers, how
         * loud it is, and roughly how much of a cell one letter of it
         * takes — which is only used for reserving room, so an estimate
         * that errs generous is the right kind of wrong.
         */
        private const val WEEKDAY_SIZE = 0.80f
        private const val WEEKDAY_GAP = 0.55f
        private const val WEEKDAY_ALPHA = 190

        /** And the air either side of it on the card it is printed on. */
        private const val WEEKDAY_PAD = 0.16f

        /**
         * Wider on a lit face, where the day is a numeral like the ones
         * beside it.
         *
         * `4 27/08` with the ordinary gap in it is one number and a date;
         * with a whole dark cell between them it is two readings, which
         * is what it is.
         */
        private const val WEEKDAY_LIT_GAP = 1.10f

        /**
         * How much wider than tall a face has to be before it is lying
         * down.
         *
         * Anything past this and the date comes off. A clock on its side
         * has the width for the time and nothing else: the block is
         * centred as one object, so a date under a row of digits that
         * already fills the screen pushes the time up off the middle and
         * hangs a small line of numbers in the space underneath it. A
         * phone turned sideways showed exactly that, in all four
         * mechanisms.
         *
         * Well past square, because a widget two cells by two is not a
         * clock lying down, it is a small clock.
         */
        private const val LYING_DOWN = 1.30f

        /**
         * The two lamps, in digit heights, straight off the drawing.
         *
         * The bell is taller than it is wide because two arcs of ringing
         * hang under it, and those arcs are half its height — leave them
         * out and it is a bell that is not doing anything.
         */
        private const val BELL_WIDE = 0.3435f
        private const val BELL_TALL = 0.5597f
        private const val MOON_SIDE = 0.3189f
        private const val WEEKDAY_CELLS = 0.42f

        /** And the alarm flag under everything: its size and its bell. */
        private const val ALARM_SCALE = 0.24f
        private const val ALARM_GAP = 0.34f
        private const val ALARM_FLAG = 1.15f

        /** How big the city under the digits is, against a digit. */
        private const val CAPTION_SCALE = 0.30f

        /** The date's row, against the time's. */
        private const val DATE_SCALE = 0.34f
        private const val DATE_GAP = 0.22f

        /** How much of its box a printed glyph fills. */
        private const val FILL = 0.86f

        /** The ten, for measuring a row of type against — see [gauge]. */
        private const val DIGITS = "0123456789"

        /**
         * The roller the band runs over: its radius, in window heights —
         * small enough that the band turns through a third of a turn
         * either way inside the window, which is what makes it read as a
         * roller and not as a panel with a number on it — how far the eye
         * is, in window heights, and how many rows a number's mesh has.
         */
        private const val ROLLER_RADIUS = 0.66f
        private const val DRUM_EYE = 4.0
        private const val DRUM_ROWS = 96

        /**
         * The most the numbers' ink is on the band, in window heights —
         * less where the window's width binds them — and how far apart
         * they are printed, middle to middle, against their own height:
         * so that the numbers before and after show at the window's top
         * and bottom, going over the roller, however wide the window.
         */
        private const val BAND_INK = 0.74f
        private const val BAND_SPACING = 1.22f

        /** How many rows the band's paper is laid over the roller in, from the top of its turn to the bottom. */
        private const val BAND_ROWS = 128

        /** What light reaches the band from the room, against what the lamp gives where the band faces it. */
        private const val DRUM_AMBIENT = 0.35

        /** How far over the line of sight the lamp is, and how big it is, its radius as seen from the band. */
        private const val ROLLER_LIGHT_DEG = 30.0
        private val ROLLER_LIGHT = Math.toRadians(ROLLER_LIGHT_DEG)
        private const val ROLLER_LAMP_DEG = 9.0
        private val ROLLER_LAMP = Math.toRadians(ROLLER_LAMP_DEG)

        /** The band's gloss: the light's reflection off it at its brightest, as a share of white, and how narrow, as Blinn and Phong's exponent. */
        private const val ROLLER_GLOSS = 0.16
        private const val ROLLER_SHINE = 80.0

        /** The plate the windows are cut through: how far it stands off the band, and how thick it is, in window heights. */
        private const val PLATE_GAP = 0.03f
        private const val PLATE_THICK = 0.05f

        /** The dark inside the counter, behind the band: how far the face's colour is taken towards black. */
        private const val HOUSING_TONE = -0.82f

        /** How many flat numbers are kept for laying on drums. */
        private const val DRUM_GLYPHS_KEPT = 24

        /**
         * The spring that takes a drum to its next stop: how stiff, in
         * radians per change, and how damped, short of critical so it goes
         * a little past — six or seven per cent — and comes back.
         */
        private const val DRUM_SPRING = 12.0
        private const val DRUM_DAMPING = 0.65

        /**
         * How far a drum has turned, [progress] through a change, as a
         * share of its step: the step response of a damped oscillator,
         * 1 − e^(−ζωt)(cos ω_d·t + ζω/ω_d·sin ω_d·t), which is a spring
         * pulling it to its stop and letting it overshoot a little.
         */
        internal fun drumTurn(progress: Double): Double {
            val t = progress.coerceIn(0.0, 1.0)
            if (t >= 1.0) return 1.0
            val wd = DRUM_SPRING * sqrt(1.0 - DRUM_DAMPING * DRUM_DAMPING)
            val decay = exp(-DRUM_DAMPING * DRUM_SPRING * t)
            return 1.0 - decay * (cos(wd * t) + DRUM_DAMPING * DRUM_SPRING / wd * sin(wd * t))
        }

        /** A leaf lying on the half below. */
        private const val LEAF_DOWN = 180.0

        /** When in a flip the leaf reaches its stop, and how far it comes up off it and how quickly that dies. */
        private const val LEAF_LANDS = 0.64
        private const val LEAF_BOUNCE = 15.0
        private const val LEAF_DAMP = 2.5

        /** The little the mechanism gives a leaf to tip it over the top, as a share of its fall. */
        internal const val LEAF_NUDGE = 0.03

        /** How far the eye is, in card heights. */
        private const val LEAF_EYE = 3.2f

        /** How dark a leaf leaves the half behind it as it leans out, and the half below as it comes down. */
        private const val LEAF_SHADE_BEHIND = 0.45f
        private const val LEAF_SHADE_UNDER = 0.5f

        /** What light reaches a leaf facing away, against one facing you. */
        private const val LEAF_AMBIENT = 0.35

        /** The light, from above and in front: its direction, down and towards the card, normalised. */
        private const val LIGHT_Y = -0.4104
        private const val LIGHT_Z = 0.9119

        /**
         * How far over a falling leaf is, [progress] through a flip, in
         * degrees from upright: [LEAF_DOWN] when it lies on the half below.
         *
         * A leaf hinged along one edge and tipped just past the top falls
         * as a rigid plate on a pivot does: the pull on it goes with the
         * sine of its angle from upright, so by the conservation of
         * energy it turns at √(2k(1 + c − cos θ)), c the little it was
         * given to go over. The time to reach each angle is the integral
         * of the reciprocal of that — done once, numerically, and turned
         * round to give the angle at each time — and it reaches its stop
         * at [LEAF_LANDS] of the flip. Then it comes up off the stop and
         * down again, twice, each lower than the last, and is still.
         */
        internal fun leafAngle(progress: Double): Double {
            val p = progress.coerceIn(0.0, 1.0)
            if (p >= 1.0) return LEAF_DOWN
            if (p < LEAF_LANDS) {
                val u = p / LEAF_LANDS * (LEAF_FALL.size - 1)
                val i = u.toInt().coerceAtMost(LEAF_FALL.size - 2)
                return LEAF_FALL[i] + (LEAF_FALL[i + 1] - LEAF_FALL[i]) * (u - i)
            }
            val u = (p - LEAF_LANDS) / (1.0 - LEAF_LANDS)
            return LEAF_DOWN - LEAF_BOUNCE * exp(-LEAF_DAMP * u) * abs(sin(2.0 * PI * u))
        }

        /** The fall: the leaf's angle at evenly spaced times from release to the stop. */
        private val LEAF_FALL: DoubleArray by lazy {
            val n = 4096
            val times = DoubleArray(n + 1)
            fun rate(theta: Double) = sqrt(2.0 * (1.0 + LEAF_NUDGE - cos(theta)))
            for (i in 1..n) {
                val a = PI * (i - 1) / n
                val b = PI * i / n
                times[i] = times[i - 1] + (b - a) * (1.0 / rate(a) + 1.0 / rate(b)) / 2.0
            }
            val total = times[n]
            val m = 512
            var j = 0
            DoubleArray(m + 1) { k ->
                val t = total * k / m
                while (j < n - 1 && times[j + 1] < t) j++
                val f = ((t - times[j]) / (times[j + 1] - times[j])).coerceIn(0.0, 1.0)
                Math.toDegrees(PI * (j + f) / n)
            }
        }

        /**
         * A card: its corners, and its shadow on the face — how dark its
         * first layer is and how far down each layer drops, in heights.
         */
        private const val CARD_CORNER = 0.085f
        private const val CARD_SHADOW_ALPHA = 70
        private const val CARD_SHADOW_DROP = 0.012f

        /**
         * The light on it, from above: how much lighter the top of the
         * upper half is and how much darker its foot by the hinge; how
         * much darker the lower half is just under the slit, and how much
         * lighter at its foot.
         */
        private const val CARD_TOP_LIFT = 0.10f
        private const val CARD_HINGE_DIM = 0.10f
        private const val CARD_UNDER_SLIT = 0.16f
        private const val CARD_FOOT_LIFT = 0.03f

        /** The slit, half its height; the lip under it, how much lighter. */
        private const val CARD_SLIT = 0.011f
        private const val CARD_LIP = 0.18f

        /** The pins of the axle: how far out of the card, in widths, and how tall, in heights. */
        private const val CARD_PIN_OUT = 0.04f
        private const val CARD_PIN_TALL = 0.075f

        /** How much of the case's colour a card is, over the face's. */
        private const val CARD_MIX = 0.235f

        /**
         * And how much of its cell a lit one does. The rest is the daylight
         * between one module and the next, which is what stops the foot of
         * an L running into the letter beside it.
         */
        private const val LETTER_FILL = 0.80f

        /** What a card or a drum has its numbers printed in. */
        private val PRINT: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

        /**
         * How faint an unlit bar is.
         *
         * Fainter on the sixteen-bar module, which has more than twice as
         * many of them: the same grey that reads as a ghost behind a digit
         * reads as a thicket behind a letter.
         */
        private const val GHOST_ALPHA = 34

        /** How faint the two arrows over a drum are, how tall, and how far from it, as shares of its height. */
        private const val HANDLE_ALPHA = 110
        private const val HANDLE_TALL = 0.075f
        private const val HANDLE_AWAY = 0.24f
        private const val GHOST_ALPHA_SIXTEEN = 20

        private const val DAY_MS = 86_400_000L
        private const val MINUTE_MS = 60_000L

        /**
         * How far a finger travels for one click of the drum.
         *
         * A whole screen-height of dragging comes to about thirty clicks,
         * which is the right order: the tens drum reaches any hour in two
         * or three and the units drum any minute in a flick.
         */
        private const val DETENT_DP = 26f

        /** How long a fling is worth, and how far it is allowed to carry. */
        private const val FLING_SECONDS = 0.22f
        private const val MAX_FLING = 22
        private const val FLING_MS_PER_STEP = 34L

        private const val FRAME_MS = 16L

        /**
         * And the frame a breath gets, which is a slower one.
         *
         * Thirty a second rather than sixty: this is one number sliding
         * between a quarter and full over half a second, and the eye
         * cannot tell the two rates apart on it. The face it runs on is
         * the one somebody chose because they wanted to know the time, and
         * it can spend half as much of the battery on the ornament.
         */
        private const val BREATH_MS = 33L
        internal const val FLIP_MS = 640L
        private const val ROLL_MS = 520L


        /** How long the Lumitime's shutter takes to sweep once round a digit. */
        private const val SWEEP_MS = 540L

        /** A disc set going by a gear and stopped by one: easing in and out. */
        private val SWEEP_EASE = android.view.animation.AccelerateDecelerateInterpolator()

        /** The frame the star gets: thirty a second, which a turning pattern does not need more of. */
        private const val STAR_FRAME_MS = 33L

        /** How wide the star's cell is, in digit heights, and how much of it the window takes. */
        private const val STAR_SIZE = 0.92f
        private const val STAR_WINDOW = 0.78f

        /**
         * How much of that the star's cell is: from its left edge, half
         * of it to the middle of the window, as it always was — the way
         * from the digits to the star — and from there only as far as the
         * star's light goes, [NeonStar.REACH] of the window. The star had
         * a rim and a haze round it as wide as the cell; with neither, the
         * fifth of a radius past its light was a margin of nothing, which
         * stood the row off the right of the glass when it was pinched
         * out to fill it, a hundred pixels short where the first digit
         * was at the left.
         */
        private const val STAR_SPAN = (1f + STAR_WINDOW * NeonStar.REACH) / 2f

        /** A neon lamp's orange: the Lumitime's own colour, as the theme's is the others'. */
        internal const val NEON = 0xFFFF6A1E.toInt()

        /** How far a lit bar's glow reaches, in bar thicknesses; how hot its middle is and how solid. */
        private const val NEON_HALO = 1.6f
        private const val NEON_CORE_LIFT = 0.55f
        private const val NEON_CORE_ALPHA = 210
    }
}
