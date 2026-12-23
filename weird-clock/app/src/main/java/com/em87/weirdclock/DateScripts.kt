package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * The four other ways this dial writes a date, and the one printed one.
 *
 * Wound far enough, the row of digits under the sky stops being lit. A
 * bar that lights is nineteen-seventies electronics and a date from 1750
 * shown on one is the same anachronism as Neptune over Babylon, so before
 * 1970 the date is set in serif type: our own figures back to 1600 and
 * Roman numerals before that. Further back still there are hieroglyphs,
 * and behind those, clay. The sixteen-bar module is the far future's,
 * which writes its day and its month on one.
 *
 * All of it lifted out of [ClockView] whole. It is a thousand lines about
 * the shapes of letters and it borrows almost nothing from a clock: two
 * colours, which way round the day and the month go, and what instant is
 * being written. Everything else — the paints, the scratch paths, the
 * counters the tests read — belongs to the writing rather than to the
 * dial, and it lived in the view only because that is where it was first
 * typed.
 */
class DateScripts {

    /**
     * What a row of writing needs to know about the frame it is on.
     *
     * The few things this thousand lines actually borrows from a clock,
     * gathered into one parameter rather than reached for through a view.
     * [ink] is read for its colour and its alpha and never kept — every
     * display here mixes its own paint and takes those two from the dial,
     * so that a date fading in fades in whatever alphabet it is written
     * in.
     */
    class Frame(
        val ink: Paint,
        val atMs: Long,
        val boxWidth: Int,
        val yautja: android.graphics.Typeface? = null
    )

    /**
     * The far-future face — see [Yautja].
     *
     * Set up once and handed the typeface per frame, because the frame is
     * where anything belonging to the outside world comes in.
     */
    private val yautjaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.10f
    }

    /** For the tests: characters written in the far-future face. */
    fun yautjaCharsForTest(): Int = yautjaChars

    private var yautjaChars = 0

    /**
     * A date in the alphabet nobody here can read.
     *
     * It used to go through a reconstruction of that alphabet, worked out
     * arm by arm from a photograph — which got the digits about right and
     * the letters wrong, and could only ever write digits anyway. With the
     * real font in hand it is simply text, so the row can say a word.
     *
     * Fitted to the box the way the printed date is, and for the same
     * reason: a far-future date is not a fixed number of characters wide.
     */
    fun drawYautjaDate(
        canvas: Canvas, frame: Frame, text: String, cx: Float, top: Float, digitH: Float
    ) {
        nothingWritten()
        val face = frame.yautja ?: return
        if (text.isEmpty()) return
        yautjaPaint.typeface = face
        yautjaPaint.color = frame.ink.color
        yautjaPaint.alpha = frame.ink.alpha
        yautjaPaint.textSize = digitH * 1.25f
        val room = frame.boxWidth * 0.86f
        val wide = yautjaPaint.measureText(text)
        if (wide > room && wide > 0f) yautjaPaint.textSize *= room / wide
        val metrics = yautjaPaint.fontMetrics
        canvas.drawText(text, cx, top - metrics.ascent, yautjaPaint)
        yautjaChars = text.length
    }

    /** A lit bar on one of the other two displays — see [Segments]. */
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    // ------------------------------------------------- the other alphabets

    /** Scratch, because a glyph is rebuilt on every frame. */
    private val glyphPath = Path()

    /**
     * The one engine every lit display in this app goes through.
     *
     * The unlit bars are off here. On the dial the date is a caption under
     * the hands, not the instrument itself, and a row of faint ghosts
     * under it reads as smudge rather than as mechanism — which is the one
     * place in this app where that is true.
     */
    private val segments = SegmentPainter().apply {
        ghosts = false
    }

    /** And scratch for the round parts of a hieroglyph. */
    private val signOval = RectF()

    /**
     * The line a hieroglyph is drawn with.
     *
     * Stroked, not filled: a carved sign is a line round a thing, and the
     * other two alphabets on this dial are lit bars, which is the whole
     * difference between a display and an inscription.
     */
    private val carvedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * How many of each kind of module the last row put down.
     *
     * The only thing a picture of a date proves is that ink went down
     * somewhere. These say which display was actually used and how much of
     * it, which is what tells a test that a Roman year went through the
     * sixteen-bar row rather than through the seven-bar one — where every
     * letter in it would simply have been dropped on the floor.
     */
    private var barsPainted = 0

    /**
     * A row that used none of these displays, and says so.
     *
     * Cleared rather than left at whatever the last legible century put
     * there, or a test asking "which display wrote this" gets yesterday's
     * answer about a row that is not on screen any more.
     */
    fun nothingWritten() {
        barsPainted = 0
        yautjaChars = 0
        egyptiansPainted = 0
        pressedMarks = 0
        signsPressed = 0
        printedChars = 0
        screenChars = 0
    }

    /** For the tests: sixteen-bar modules in the last row the sky wrote. */
    internal fun barsPaintedForTest(): Int = barsPainted

    /**
     * One bar of a segment display: a long hexagon, pointed at both ends.
     *
     * The points are what make a row of these read as a display rather
     * than as a diagram of one. Two bars meeting at a corner leave a thin
     * V of background between them, so the corner of an `0` is a corner
     * and not a blob, and the four diagonals of an `X` cross at a waist
     * instead of a lump.
     */
    private fun barPath(
        x0: Float, y0: Float, x1: Float, y1: Float, t: Float,
        // How far each end stops short of the point it was given, in
        // thicknesses. The default leaves a hairline where two bars meet
        // at a corner, which is what makes an `0` have corners. An arm of
        // the star wants the opposite at its inner end: every arm of one
        // star starts at that star's middle and they have to join there,
        // or the glyph is a scatter of petals rather than a stroke.
        startInset: Float = 0.8f,
        endInset: Float = 0.8f
    ) {
        glyphPath.reset()
        val len = hypot(x1 - x0, y1 - y0)
        if (len < 0.01f) return
        val ux = (x1 - x0) / len
        val uy = (y1 - y0) / len
        val nx = -uy * t
        val ny = ux * t
        // The tip stops short of the true corner, which is where the gap
        // between two bars comes from.
        val head = t * startInset
        val foot = t * endInset
        val sh = min(t * 1.3f, (len - head - foot) * 0.35f).coerceAtLeast(0f)
        val ax = x0 + ux * head
        val ay = y0 + uy * head
        val bx = x1 - ux * foot
        val by = y1 - uy * foot
        // The ends are flat, not pointed. A real segment is a stamped
        // shape with a short square end and the corners cut off it, and a
        // row of needle-sharp bars reads as a drawing of a display rather
        // than as one.
        val fx = -uy * t * 0.34f
        val fy = ux * t * 0.34f
        glyphPath.moveTo(ax + fx, ay + fy)
        glyphPath.lineTo(ax + ux * sh + nx, ay + uy * sh + ny)
        glyphPath.lineTo(bx - ux * sh + nx, by - uy * sh + ny)
        glyphPath.lineTo(bx + fx, by + fy)
        glyphPath.lineTo(bx - fx, by - fy)
        glyphPath.lineTo(bx - ux * sh - nx, by - uy * sh - ny)
        glyphPath.lineTo(ax + ux * sh - nx, ay + uy * sh - ny)
        glyphPath.lineTo(ax - fx, ay - fy)
        glyphPath.close()
    }

    /**
     * The word signs a date is built from — see [Egyptian.Word].
     *
     * Drawn with the same stroked line the numerals use, because they are
     * the same kind of thing: a carved outline round a picture of
     * something, and at this size the picture has to be reduced to the two
     * or three lines that make it recognisable. A palm rib is a stem with
     * notches down one side. A moon is a crescent. The sun is a disc with
     * a dot in it, which is exactly how the Egyptians drew it and is why
     * every astronomer since has used the same mark.
     */
    private fun drawEgyptianWord(
        canvas: Canvas, word: Egyptian.Word, x: Float, y: Float, w: Float, h: Float
    ) {
        val cx = x + w / 2f
        glyphPath.reset()
        when (word) {
            // The year: a palm rib stripped of its leaves, notched down one
            // side. The Egyptians counted years on one, and the word for
            // "year" is the word for the stick.
            Egyptian.Word.YEAR -> {
                glyphPath.moveTo(cx, y + h * 0.94f)
                glyphPath.lineTo(cx, y + h * 0.16f)
                glyphPath.moveTo(cx, y + h * 0.16f)
                glyphPath.lineTo(x + w * 0.22f, y + h * 0.06f)
                for (i in 0 until 4) {
                    val ny = y + h * (0.26f + i * 0.17f)
                    glyphPath.moveTo(cx, ny)
                    glyphPath.lineTo(cx + w * 0.26f, ny - h * 0.07f)
                }
            }
            // The month: the moon, lying on its back the way it does in
            // Egypt, where it never stands up on its end as it does in the
            // north.
            Egyptian.Word.MONTH -> {
                glyphPath.moveTo(x + w * 0.14f, y + h * 0.66f)
                glyphPath.cubicTo(
                    x + w * 0.18f, y + h * 0.26f,
                    x + w * 0.82f, y + h * 0.26f,
                    x + w * 0.86f, y + h * 0.66f
                )
                glyphPath.moveTo(x + w * 0.14f, y + h * 0.66f)
                glyphPath.cubicTo(
                    x + w * 0.30f, y + h * 0.50f,
                    x + w * 0.70f, y + h * 0.50f,
                    x + w * 0.86f, y + h * 0.66f
                )
            }
            // The day: the sun, a disc with its own centre marked.
            Egyptian.Word.DAY -> {
                signOval.set(x + w * 0.16f, y + h * 0.26f, x + w * 0.84f, y + h * 0.74f)
                glyphPath.addOval(signOval, Path.Direction.CW)
                signOval.set(x + w * 0.45f, y + h * 0.46f, x + w * 0.55f, y + h * 0.54f)
                glyphPath.addOval(signOval, Path.Direction.CW)
            }
            // Akhet, the inundation: water. Three ripples, which is how
            // water was written for three thousand years.
            Egyptian.Word.AKHET -> {
                for (i in 0 until 3) {
                    val wy = y + h * (0.34f + i * 0.16f)
                    glyphPath.moveTo(x + w * 0.10f, wy)
                    glyphPath.cubicTo(
                        x + w * 0.32f, wy - h * 0.09f,
                        x + w * 0.52f, wy + h * 0.09f,
                        x + w * 0.90f, wy
                    )
                }
            }
            // Peret, the coming-forth: a shoot rising out of the ground as
            // the flood goes down.
            Egyptian.Word.PERET -> {
                glyphPath.moveTo(x + w * 0.08f, y + h * 0.82f)
                glyphPath.lineTo(x + w * 0.92f, y + h * 0.82f)
                glyphPath.moveTo(cx, y + h * 0.82f)
                glyphPath.lineTo(cx, y + h * 0.28f)
                glyphPath.moveTo(cx, y + h * 0.46f)
                glyphPath.cubicTo(
                    x + w * 0.30f, y + h * 0.38f,
                    x + w * 0.24f, y + h * 0.18f,
                    x + w * 0.40f, y + h * 0.20f
                )
                glyphPath.moveTo(cx, y + h * 0.40f)
                glyphPath.cubicTo(
                    x + w * 0.72f, y + h * 0.32f,
                    x + w * 0.78f, y + h * 0.12f,
                    x + w * 0.60f, y + h * 0.14f
                )
            }
            // Shemu, the harvest: an ear of grain on its stalk.
            Egyptian.Word.SHEMU -> {
                glyphPath.moveTo(cx, y + h * 0.94f)
                glyphPath.lineTo(cx, y + h * 0.36f)
                for (i in 0 until 3) {
                    val gy = y + h * (0.20f + i * 0.16f)
                    glyphPath.moveTo(cx, gy + h * 0.10f)
                    glyphPath.cubicTo(
                        x + w * 0.24f, gy + h * 0.06f,
                        x + w * 0.26f, gy - h * 0.04f,
                        x + w * 0.40f, gy - h * 0.02f
                    )
                    glyphPath.moveTo(cx, gy + h * 0.10f)
                    glyphPath.cubicTo(
                        x + w * 0.76f, gy + h * 0.06f,
                        x + w * 0.74f, gy - h * 0.04f,
                        x + w * 0.60f, gy - h * 0.02f
                    )
                }
            }
            // The five days upon the year: a star, for the gods born on
            // them. They belong to no month and no season, and this is the
            // sign that says so.
            Egyptian.Word.UPON_THE_YEAR -> {
                for (i in 0 until 5) {
                    val a = Math.toRadians(-90.0 + i * 72.0)
                    glyphPath.moveTo(cx, y + h * 0.50f)
                    glyphPath.lineTo(
                        cx + (kotlin.math.cos(a) * w * 0.40f).toFloat(),
                        y + h * 0.50f + (kotlin.math.sin(a) * h * 0.36f).toFloat()
                    )
                }
            }
        }
        canvas.drawPath(glyphPath, carvedPaint)
    }

    /**
     * One Egyptian sign, drawn in the box from (x, y) to (x + w, y + h).
     *
     * Outlines rather than filled shapes, because that is what a carved
     * hieroglyph is: a line round a thing. They are simplified hard — a
     * coil of rope at eight pixels is a curl, and a god with his arms up
     * is a stick with two arms up — but each keeps the one feature that
     * tells it from its neighbours, which is the whole job at this size.
     */
    private fun drawEgyptianSign(
        canvas: Canvas, sign: Egyptian.Sign, x: Float, y: Float, w: Float, h: Float
    ) {
        val cx = x + w / 2f
        glyphPath.reset()
        when (sign) {
            // One: a plain upright stroke, which is what a tally is.
            Egyptian.Sign.STROKE -> {
                glyphPath.moveTo(cx, y + h * 0.10f)
                glyphPath.lineTo(cx, y + h * 0.90f)
            }
            // Ten: a heel bone, drawn as the arch everyone draws it as.
            Egyptian.Sign.HEEL -> {
                glyphPath.moveTo(x + w * 0.12f, y + h * 0.85f)
                glyphPath.cubicTo(
                    x + w * 0.12f, y + h * 0.10f,
                    x + w * 0.88f, y + h * 0.10f,
                    x + w * 0.88f, y + h * 0.85f
                )
            }
            // A hundred: a coil of rope. A curl with its end turned in,
            // which is the part that stops it reading as another arch.
            Egyptian.Sign.COIL -> {
                glyphPath.moveTo(x + w * 0.10f, y + h * 0.80f)
                glyphPath.cubicTo(
                    x + w * 0.05f, y + h * 0.20f,
                    x + w * 0.95f, y + h * 0.20f,
                    x + w * 0.80f, y + h * 0.62f
                )
                glyphPath.cubicTo(
                    x + w * 0.70f, y + h * 0.88f,
                    x + w * 0.35f, y + h * 0.72f,
                    x + w * 0.48f, y + h * 0.50f
                )
            }
            // A thousand: a lotus. A stem, two leaves off it, and the
            // flower opening at the top.
            Egyptian.Sign.LOTUS -> {
                glyphPath.moveTo(cx, y + h * 0.95f)
                glyphPath.lineTo(cx, y + h * 0.42f)
                glyphPath.moveTo(cx, y + h * 0.62f)
                glyphPath.cubicTo(
                    x + w * 0.10f, y + h * 0.58f,
                    x + w * 0.08f, y + h * 0.34f,
                    x + w * 0.26f, y + h * 0.34f
                )
                glyphPath.moveTo(cx, y + h * 0.62f)
                glyphPath.cubicTo(
                    x + w * 0.90f, y + h * 0.58f,
                    x + w * 0.92f, y + h * 0.34f,
                    x + w * 0.74f, y + h * 0.34f
                )
                glyphPath.moveTo(x + w * 0.24f, y + h * 0.12f)
                glyphPath.lineTo(cx, y + h * 0.42f)
                glyphPath.lineTo(x + w * 0.76f, y + h * 0.12f)
            }
            // Ten thousand: a finger, bent, with the nail on it.
            Egyptian.Sign.FINGER -> {
                glyphPath.moveTo(x + w * 0.34f, y + h * 0.92f)
                glyphPath.lineTo(x + w * 0.34f, y + h * 0.30f)
                glyphPath.cubicTo(
                    x + w * 0.34f, y + h * 0.08f,
                    x + w * 0.72f, y + h * 0.08f,
                    x + w * 0.70f, y + h * 0.26f
                )
                glyphPath.moveTo(x + w * 0.40f, y + h * 0.22f)
                glyphPath.lineTo(x + w * 0.64f, y + h * 0.20f)
            }
            // A hundred thousand: a tadpole, all head and tail.
            Egyptian.Sign.TADPOLE -> {
                signOval.set(x + w * 0.08f, y + h * 0.24f, x + w * 0.56f, y + h * 0.66f)
                glyphPath.addOval(signOval, Path.Direction.CW)
                glyphPath.moveTo(x + w * 0.54f, y + h * 0.50f)
                glyphPath.cubicTo(
                    x + w * 0.78f, y + h * 0.36f,
                    x + w * 0.78f, y + h * 0.82f,
                    x + w * 0.96f, y + h * 0.72f
                )
            }
            // A million: the god with his arms up, who is holding the
            // years apart. A stick figure, because at this size that is
            // all a figure can be.
            Egyptian.Sign.GOD -> {
                signOval.set(x + w * 0.38f, y + h * 0.06f, x + w * 0.62f, y + h * 0.28f)
                glyphPath.addOval(signOval, Path.Direction.CW)
                glyphPath.moveTo(cx, y + h * 0.28f)
                glyphPath.lineTo(cx, y + h * 0.66f)
                glyphPath.moveTo(x + w * 0.06f, y + h * 0.12f)
                glyphPath.lineTo(x + w * 0.30f, y + h * 0.40f)
                glyphPath.moveTo(x + w * 0.94f, y + h * 0.12f)
                glyphPath.lineTo(x + w * 0.70f, y + h * 0.40f)
                glyphPath.moveTo(cx, y + h * 0.66f)
                glyphPath.lineTo(x + w * 0.24f, y + h * 0.94f)
                glyphPath.moveTo(cx, y + h * 0.66f)
                glyphPath.lineTo(x + w * 0.76f, y + h * 0.94f)
            }
        }
        canvas.drawPath(glyphPath, carvedPaint)
    }

    /**
     * A whole number in hieroglyphs: the signs it tallies to, biggest
     * first, each one's repeats stacked in short rows.
     *
     * Nine strokes side by side is a fence rather than a nine, which is
     * why the Egyptians stacked them and why this does. The returned width
     * is how much of the row the number took, since unlike every other
     * script here a number's width depends on the number.
     */
    private fun drawEgyptianNumber(
        canvas: Canvas, value: Int, x: Float, y: Float, h: Float, unit: Float
    ): Float {
        var at = x
        for ((sign, count) in Egyptian.tally(value)) {
            val rows = Egyptian.rowsFor(count)
            val across = Egyptian.perRow(count)
            val cellH = h / rows
            for (i in 0 until count) {
                val row = i / across
                val col = i % across
                // The last row is centred under the ones above it, the way
                // a short row of tally marks sits.
                val inRow = minOf(across, count - row * across)
                val indent = (across - inRow) / 2f
                drawEgyptianSign(
                    canvas, sign,
                    at + (col + indent) * unit, y + row * cellH,
                    unit, cellH
                )
            }
            at += across * unit + unit * 0.35f
        }
        return at - x
    }

    /**
     * A whole date on one of the two other displays.
     *
     * Both scripts go through here because both have the same problem the
     * seven-bar row does not: the year is not four characters wide.
     * `MDCCCLXXXVIII` is thirteen, and a row of thirteen modules at the
     * size four digits want would run off both edges of the card, so the
     * row is measured first and shrunk to fit.
     *
     * [starFrom] is where the language changes. Everything before it is
     * drawn on the sixteen-bar module — which can write the day and the
     * month as ordinary digits — and everything from it on is drawn on the
     * star. That is the whole grammar of the far-future date: the part
     * that has to stay readable is in a display we can read, and the year
     * is in one we cannot.
     */
    fun drawOtherScript(
        canvas: Canvas, frame: Frame, text: String, cx: Float, top: Float, digitH: Float,
        starFrom: Int = Int.MAX_VALUE
    ) {
        if (text.isEmpty()) return
        // The separator is a module with only its middle dot lit, rather
        // than a hole in the row: an empty space in a row of displays
        // looks like the row stopped.
        val masks = Segments.spell(Segments.Kind.SIXTEEN, text.replace(' ', '·'))
        if (masks.isEmpty()) return
        // Fourteen per cent of the width kept clear, not six. A Roman date
        // can run to two dozen modules — XXVIII·XII·MDCCCLXXXVIII is
        // twenty-four, and a V is two of them — and shrunk to fill every
        // last pixel it ends up touching both edges of the phone, which
        // reads as a row that has overflowed even though it has not.
        val room = frame.boxWidth * 0.86f
        val gap = Segments.gap(Segments.Kind.SIXTEEN)
        val span = masks.size + (masks.size - 1) * gap
        var h = digitH
        var moduleW = h * Segments.aspect(Segments.Kind.SIXTEEN)
        if (moduleW * span > room) {
            moduleW = room / span
            h = moduleW / Segments.aspect(Segments.Kind.SIXTEEN)
        }
        val wide = moduleW * span
        val keepStyle = glyphPaint.style
        glyphPaint.style = Paint.Style.FILL
        nothingWritten()
        barsPainted = masks.size
        // Vertically centred on the line the seven-bar row would have
        // used, so switching script does not make the date jump.
        segments.row(
            canvas, Segments.Kind.SIXTEEN, masks,
            cx - wide / 2f, top + (digitH - h) / 2f, wide, h,
            frame.ink.color, frame.ink.color
        )
        glyphPaint.style = keepStyle
    }

    /**
     * The date in hieroglyphs: three numbers, biggest sign first.
     *
     * Measured before it is drawn, because unlike every other script here
     * a number's width depends on the number — nine strokes is wider than
     * one — so where the row starts cannot be known until it is known how
     * long the row is.
     */
    fun drawEgyptianDate(canvas: Canvas, frame: Frame, cx: Float, top: Float, digitH: Float) {
        val date = egyptianDate(frame.atMs)
        // Regnal year, then month-of-season with its season, then day —
        // the order a scribe wrote them in, and the order they are read
        // in. Each number is preceded by the word it counts, which is the
        // part a transliteration of our own date can never have: a bare
        // "15" means nothing, and 𓆳 15 means "regnal year 15".
        val words = ArrayList<Egyptian.Word>(4)
        val counts = ArrayList<Int>(4)
        if (date.regnalYear > 0) {
            words.add(Egyptian.Word.YEAR)
            counts.add(date.regnalYear)
        }
        if (date.epagomenal) {
            // The five days upon the year belong to no month and no
            // season, and a date on one says so instead of naming either.
            words.add(Egyptian.Word.UPON_THE_YEAR)
            counts.add(date.day)
        } else {
            words.add(Egyptian.Word.MONTH)
            counts.add(date.monthOfSeason)
            words.add(
                when (date.season) {
                    EgyptianCalendar.Season.AKHET -> Egyptian.Word.AKHET
                    EgyptianCalendar.Season.PERET -> Egyptian.Word.PERET
                    else -> Egyptian.Word.SHEMU
                }
            )
            counts.add(0)
            words.add(Egyptian.Word.DAY)
            counts.add(date.day)
        }

        val h = digitH * 1.15f
        var unit = h * 0.34f
        var gap = unit * 1.1f
        fun widthOfGroup(word: Egyptian.Word, value: Int): Float {
            val sign = unit * 1.05f + unit * 0.25f
            if (value <= 0) return sign
            return sign + Egyptian.tally(value).sumOf { Egyptian.perRow(it.second) } * unit +
                Egyptian.tally(value).size * unit * 0.35f
        }
        var wide = words.indices.sumOf { widthOfGroup(words[it], counts[it]).toDouble() }
            .toFloat() + gap * (words.size - 1)
        val room = frame.boxWidth * 0.86f
        if (wide > room && wide > 0f) {
            val k = room / wide
            unit *= k
            gap *= k
            wide = room
        }
        carvedPaint.color = frame.ink.color
        carvedPaint.alpha = frame.ink.alpha
        carvedPaint.strokeWidth = (unit * 0.13f).coerceAtLeast(1.2f)
        var x = cx - wide / 2f
        var carved = 0
        for (i in words.indices) {
            drawEgyptianWord(canvas, words[i], x, top, unit * 1.05f, h)
            x += unit * 1.05f + unit * 0.25f
            carved++
            if (counts[i] > 0) {
                x += drawEgyptianNumber(canvas, counts[i], x, top, h, unit)
                carved += Egyptian.signCount(counts[i])
            }
            if (i < words.size - 1) x += gap
        }
        nothingWritten()
        egyptiansPainted = carved
    }

    /**
     * The date the sky is standing on, as a scribe would have set it down.
     *
     * Asked for by the drawing, by the caption that names the king, and by
     * the tests — which is why it is one function rather than three copies
     * of the same conversion.
     */
    fun egyptianDate(atMs: Long): EgyptianCalendar.Date =
        EgyptianCalendar.dateOf(atMs, TimeZone.getDefault().getOffset(atMs))

    /** For the tests: hieroglyphs in the last row the sky wrote. */
    internal fun egyptiansPaintedForTest(): Int = egyptiansPainted

    private var egyptiansPainted = 0

    /** For the camera: one number in hieroglyphs, drawn anywhere. */
    internal fun drawEgyptianForTest(
        canvas: Canvas, value: Int, x: Float, y: Float, h: Float
    ): Float {
        carvedPaint.color = android.graphics.Color.WHITE
        carvedPaint.alpha = 255
        carvedPaint.strokeWidth = (h * 0.34f * 0.13f).coerceAtLeast(1.2f)
        return drawEgyptianNumber(canvas, value, x, y, h, h * 0.34f)
    }

    // ---------------------------------------------------------------- clay

    /** What is pressed deep into the clay, what is only drawn round it, and the lines between one case of a tablet and the next. */
    private val pressed = Path()
    private val drawn = Path()
    private val ruled = Path()

    /**
     * One mark of a reed — see [ProtoCuneiform.Mark] — with its corner at
     * ([x], [y]), [k] times as big as it usually is in a row a hundred high:
     * the deep end filled and the shallow one a line round it. [upright] for
     * the ones that count days, which hang from their deep end. Comes back
     * with how wide it is.
     */
    private fun press(mark: ProtoCuneiform.Mark, x: Float, y: Float, k: Float = 1f, upright: Boolean = false): Float {
        val thick = mark == ProtoCuneiform.Mark.SIXTY || mark == ProtoCuneiform.Mark.SIX_HUNDRED
        val across = (if (thick) THICK else THIN) * k
        val long = across * 1.14f
        if (mark == ProtoCuneiform.Mark.TEN) {
            pressed.addCircle(x + HOLE * k, y + across / 2f, HOLE * k, Path.Direction.CW)
            return 2f * HOLE * k
        }
        val straight = long * 0.36f
        val deep = across * 0.36f
        if (upright) {
            drawn.moveTo(x, y)
            drawn.lineTo(x, y + straight)
            drawn.cubicTo(x, y + long * 1.21f, x + across, y + long * 1.21f, x + across, y + straight)
            drawn.lineTo(x + across, y)
            drawn.close()
            pressed.moveTo(x, y)
            pressed.cubicTo(x + across * 0.1f, y + deep, x + across * 0.9f, y + deep, x + across, y)
            pressed.close()
            return across
        }
        drawn.moveTo(x, y)
        drawn.lineTo(x + straight, y)
        drawn.cubicTo(x + long * 1.21f, y, x + long * 1.21f, y + across, x + straight, y + across)
        drawn.lineTo(x, y + across)
        drawn.close()
        pressed.moveTo(x, y)
        pressed.cubicTo(x + deep, y + across * 0.1f, x + deep, y + across * 0.9f, x, y + across)
        pressed.close()
        if (mark == ProtoCuneiform.Mark.SIX_HUNDRED) pressed.addCircle(x + long * 0.6f, y + across / 2f, across * 0.17f, Path.Direction.CW)
        return long
    }

    /**
     * A number in them from [x], half way up at [middle]: the same marks
     * together, in one row to three and in as many as [rows] past that.
     * Comes back with where it ends.
     */
    private fun pressNumber(value: Int, x: Float, middle: Float, k: Float = 1f, upright: Boolean = false, rows: Int = 2): Float {
        var at = x
        for ((mark, count) in ProtoCuneiform.tally(value)) {
            val deep = if (count <= 3) 1 else minOf(rows, (count + 2) / 3)
            val across = (count + deep - 1) / deep
            val tall = (if (mark == ProtoCuneiform.Mark.SIXTY || mark == ProtoCuneiform.Mark.SIX_HUNDRED) THICK else THIN) * k
            val apart = APART * (0.4f + 0.6f * k)
            val step = tall + apart
            var wide = 0f
            for (i in 0 until count) {
                val y = middle + (i / across - (deep - 1) / 2f) * step - tall / 2f
                wide = press(mark, at + (i % across) * (wide + apart), y, k, upright)
                pressedMarks++
            }
            at += across * (wide + apart) + apart / 2f
        }
        return at - APART * (0.4f + 0.6f * k) * 1.5f
    }

    /**
     * The sun between the mountains, with its corner at [x]: a long bow,
     * and a shorter one from it and back to it that shuts the sun in. As
     * wide as [wide], and shut in for as much of a hundred as [tall].
     */
    private fun drawSun(x: Float, wide: Float, tall: Float): Float {
        drawn.moveTo(x + wide * 0.18f, 0f)
        drawn.cubicTo(x + wide * 0.62f, 5f, x + wide, 26f, x + wide, 48f)
        drawn.cubicTo(x + wide, 75f, x + wide * 0.66f, 94f, x + wide * 0.12f, 100f)
        val top = 50f - tall / 2f
        val foot = 50f + tall / 2f
        drawn.moveTo(x + wide * along(top, 0f, 5f, 26f, 48f, 0.18f, 0.62f, 1f, 1f), top)
        drawn.cubicTo(x + wide * 0.12f, top, x, 50f - tall * 0.30f, x, 50f)
        drawn.cubicTo(x, 50f + tall * 0.30f, x + wide * 0.10f, foot, x + wide * along(foot, 48f, 75f, 94f, 100f, 1f, 1f, 0.66f, 0.12f), foot)
        signsPressed++
        return x + wide
    }

    /** How far across a curve is where it is as far down as [y]: one that only goes down, by its four points down and its four across. */
    private fun along(y: Float, y0: Float, y1: Float, y2: Float, y3: Float, x0: Float, x1: Float, x2: Float, x3: Float): Float {
        fun at(t: Float, a: Float, b: Float, c: Float, d: Float): Float {
            val u = 1f - t
            return u * u * u * a + 3f * u * u * t * b + 3f * u * t * t * c + t * t * t * d
        }
        var from = 0f
        var to = 1f
        repeat(14) {
            val half = (from + to) / 2f
            if (at(half, y0, y1, y2, y3) < y) from = half else to = half
        }
        return at(from, x0, x1, x2, x3)
    }

    /**
     * The date in clay: the month, with its number inside the sun, and the
     * day, with its number after one — by the Moon, as they would have had
     * it, see [UrukCalendar]. The most first, as every number on a tablet
     * goes, and as the one that has a year and a month together does; no
     * year, for none of theirs had a number; and nothing between the two,
     * which are one count of time in one case. Before there were signs —
     * see [ProtoCuneiform.SIGNS_FROM] — the numbers and nothing else, and
     * then a line between them, or they would be one number.
     *
     * Laid out in a row a hundred high, however long that comes to, and
     * then as big as there is room for.
     */
    fun drawProtoCuneiformDate(canvas: Canvas, frame: Frame, cx: Float, top: Float, digitH: Float) {
        nothingWritten()
        val day = CivilDays.dayOf(frame.atMs, TimeZone.getDefault().getOffset(frame.atMs))
        val date = UrukCalendar.dateOf(day)
        val signs = AstroCalendar.dateOfEpochDay(day).first >= ProtoCuneiform.SIGNS_FROM
        freshClay()
        var x = pressMonth(date.month, 0f, signs)
        if (!signs) {
            ruled.moveTo(x + CASE, 0f)
            ruled.lineTo(x + CASE, 100f)
        }
        x = pressDay(date.day, x + 2f * CASE, signs)
        val high = digitH * 1.15f
        val k = min(high / 100f, frame.boxWidth * 0.94f / x)
        bake(canvas, cx - x * k / 2f, top + (digitH - 100f * k) / 2f, k, frame.ink.color, frame.ink.alpha)
    }

    /** What has been pressed and drawn is wiped off, and there is clay to write on. */
    private fun freshClay() {
        pressed.reset()
        drawn.reset()
        ruled.reset()
    }

    /** What has been pressed and drawn, put on the canvas with its corner at ([left], [top]) and [k] times as big as in a row a hundred high. */
    private fun bake(canvas: Canvas, left: Float, top: Float, k: Float, colour: Int, alpha: Int) {
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(k, k)
        glyphPaint.color = colour
        glyphPaint.alpha = alpha
        canvas.drawPath(pressed, glyphPaint)
        carvedPaint.color = colour
        carvedPaint.alpha = alpha
        carvedPaint.strokeWidth = 4.4f
        canvas.drawPath(drawn, carvedPaint)
        carvedPaint.alpha = alpha / 2
        carvedPaint.strokeWidth = 2.5f
        canvas.drawPath(ruled, carvedPaint)
        canvas.restore()
    }

    // ------------------------------------------------ the months by themselves

    /**
     * One month as it stands in a date in clay, for the ring round the
     * planetarium's year: with its middle at ([cx], [cy]) and [tall] from
     * the top of the sun to the foot of it. Before there were signs it is
     * its number and nothing round it, and so a little bigger. Not at all
     * if it is wider than there is [room] for: of a month the ring is cut in
     * there may be a week.
     */
    fun drawClayMonth(
        canvas: Canvas, month: Int, signs: Boolean, cx: Float, cy: Float, tall: Float, colour: Int, alpha: Int, room: Float = Float.MAX_VALUE
    ) {
        freshClay()
        val wide = pressMonth(month, 0f, signs)
        val k = tall / (if (signs) 100f else 80f)
        if (wide * k <= room) bake(canvas, cx - wide * k / 2f, cy - 50f * k, k, colour, alpha)
    }

    /**
     * And one of Egypt's, as it stands in a date there: the moon, which of
     * the four of its season it is, and the season. Or for [month] nought
     * the star of the five days that are in none.
     */
    fun drawEgyptianMonth(canvas: Canvas, month: Int, cx: Float, cy: Float, tall: Float, colour: Int, alpha: Int) {
        val unit = tall * 0.34f
        val sign = unit * 1.05f
        carvedPaint.color = colour
        carvedPaint.alpha = alpha
        carvedPaint.strokeWidth = (unit * 0.13f).coerceAtLeast(1.2f)
        val top = cy - tall / 2f
        if (month == 0) {
            drawEgyptianWord(canvas, Egyptian.Word.UPON_THE_YEAR, cx - sign / 2f, top, sign, tall)
            return
        }
        val of = (month - 1) % 4 + 1
        val season = listOf(Egyptian.Word.AKHET, Egyptian.Word.PERET, Egyptian.Word.SHEMU)[(month - 1) / 4]
        val before = sign + unit * 0.25f
        val wide = before + Egyptian.perRow(of) * unit + unit * 0.7f + sign
        val left = cx - wide / 2f
        drawEgyptianWord(canvas, Egyptian.Word.MONTH, left, top, sign, tall)
        drawEgyptianNumber(canvas, of, left + before, top, tall, unit)
        drawEgyptianWord(canvas, season, left + wide - sign, top, sign, tall)
    }

    /** So many days: the number after the sun, its ones hanging. */
    private fun pressDay(day: Int, x: Float, signs: Boolean): Float =
        if (signs) pressNumber(day, drawSun(x, 42f, 52f) + 14f, 50f, upright = true) else pressNumber(day, x, 50f)

    /** So many months: the number inside it, and the sun as wide as that takes. */
    private fun pressMonth(month: Int, x: Float, signs: Boolean): Float {
        if (!signs) return pressNumber(month, x, 50f)
        // An eye is as wide as it is only in the middle: with three rows in
        // it, the first and the last need room at the corners, and most of
        // all at the lower right, where the bow has begun to turn in.
        val rows = month in 7..9
        val inside = pressNumber(month, x + (if (rows) 19f else 12f), 50f, k = 0.52f, rows = 3)
        return drawSun(x, inside - x + (if (rows) 35f else 15f), 86f)
    }

    /** For the tests: marks of a reed in the last row the sky wrote, and signs. */
    internal fun pressedForTest(): Pair<Int, Int> = pressedMarks to signsPressed

    private var pressedMarks = 0
    private var signsPressed = 0

    // ------------------------------------------------------------- printed

    /**
     * The type a date is set in when it is older than any display.
     *
     * A serif face, letter-spaced the way an inscription is: Roman
     * numerals were cut into stone and set on title pages for two thousand
     * years before anybody could light one up, and both of those put air
     * between the letters. Nothing else on this dial uses a serif, which
     * is what makes the change of century visible at a glance rather than
     * only on reading the year.
     */
    private val printedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.SERIF, android.graphics.Typeface.NORMAL
        )
        letterSpacing = 0.16f
    }

    /**
     * A date set in type rather than lit up.
     *
     * Sat on the same line as every other display, so winding across 1970
     * changes the face without moving the row.
     *
     * A Roman one is two lines, the day and whose year it was — see
     * [Latin]. Each as big as the longest there usually is can be, and not
     * as big as it can be itself, or the two of them would swell and shrink
     * by the day.
     */
    fun drawPrintedDate(
        canvas: Canvas, frame: Frame, text: String, cx: Float, top: Float, digitH: Float
    ) {
        nothingWritten()
        printedPaint.color = frame.ink.color
        printedPaint.alpha = frame.ink.alpha
        val lines = text.split('\n')
        if (lines.size == 1) {
            printedPaint.textSize = digitH * 1.10f
            // Centred on the line the lit displays use, so the row does not
            // jump as the sky is wound across 1970.
            val metrics = printedPaint.fontMetrics
            canvas.drawText(text, cx, top + (digitH - (metrics.descent - metrics.ascent)) / 2f - metrics.ascent, printedPaint)
        } else {
            drawInscribed(canvas, lines[0], cx, top + digitH * 0.66f, digitH * 0.84f, frame.boxWidth * 0.88f)
            drawInscribed(canvas, lines[1], cx, top + digitH * 1.32f, digitH * 0.52f, frame.boxWidth * 0.88f)
        }
        printedChars = text.length
    }

    /**
     * One line of a Roman date, with its foot at [y]: as big as [size], or
     * as there is [room] for, which for the names of two emperors is less.
     * Its words are a middle dot apart, which is what an inscription put
     * between them.
     */
    private fun drawInscribed(canvas: Canvas, text: String, cx: Float, y: Float, size: Float, room: Float) {
        val cut = text.replace(' ', '·')
        printedPaint.textSize = size
        val wide = printedPaint.measureText(cut)
        if (wide > room) printedPaint.textSize *= room / wide
        canvas.drawText(cut, cx, y, printedPaint)
    }

    /** For the tests: characters set in type in the last row the sky wrote. */
    internal fun printedCharsForTest(): Int = printedChars

    private var printedChars = 0

    /**
     * The type a date is set in from 2013 — see [OrreryYear.SCREEN_FROM]:
     * the phone's own sans-serif, which on most of them is Roboto, with
     * every figure the same width, so that a date being wound through the
     * days changes its figures without the row shuffling from side to
     * side. Without the serif's letter-spacing: a phone does not set its
     * clock as an inscription.
     */
    private val screenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.SANS_SERIF
        fontFeatureSettings = "tnum"
    }

    /**
     * A date set in the phone's own type: fitted to the row and sat on its
     * line as the printed one is — see [drawPrintedDate] — so that winding
     * across 2013 changes the face and not where the row is.
     */
    fun drawScreenDate(
        canvas: Canvas, frame: Frame, text: String, cx: Float, top: Float, digitH: Float
    ) {
        nothingWritten()
        if (text.isEmpty()) return
        screenPaint.color = frame.ink.color
        screenPaint.alpha = frame.ink.alpha
        screenPaint.textSize = digitH * 1.10f
        val room = frame.boxWidth * 0.86f
        val wide = screenPaint.measureText(text)
        if (wide > room && wide > 0f) screenPaint.textSize *= room / wide
        val metrics = screenPaint.fontMetrics
        val y = top + (digitH - (metrics.descent - metrics.ascent)) / 2f - metrics.ascent
        canvas.drawText(text, cx, y, screenPaint)
        screenChars = text.length
    }

    /** For the tests: characters set in the phone's own type in the last row the sky wrote. */
    internal fun screenCharsForTest(): Int = screenChars

    /** For the tests: what the phone's own type is set with. */
    internal fun screenPaintForTest(): Paint = screenPaint

    private var screenChars = 0

    /**
     * A frame for the camera: white ink on a box of a given width.
     *
     * The glyph charts are pictures of shapes, not of a clock — there is
     * no measurement of a hieroglyph that says whether it looks like a
     * coil of rope — so what they need from a frame is ink they can see
     * and room to fit.
     */
    private fun whiteFrame(boxWidth: Int): Frame = Frame(
        Paint().apply { color = android.graphics.Color.WHITE; alpha = 255 },
        TimeKeeper.nowMs(),
        boxWidth = boxWidth
    )

    /**
     * For the camera: a row of one of the other displays, drawn anywhere.
     *
     * These alphabets are shapes and nothing else — there is no
     * measurement of them that says whether an `M` looks like an `M` — so
     * the way they get checked is by drawing a chart of every glyph and
     * looking at it.
     */
    internal fun drawScriptForTest(
        canvas: Canvas, text: String, cx: Float, top: Float, digitH: Float,
        starFrom: Int = Int.MAX_VALUE, boxWidth: Int = 4000
    ) {
        drawOtherScript(canvas, whiteFrame(boxWidth), text, cx, top, digitH, starFrom)
    }

    companion object {

        /** How big what a reed leaves is, in a row a hundred high: a thick one across, a thin one across, half the hole of a thin one upright; and how far the line between two cases is from either. */
        private const val THICK = 44f
        private const val THIN = 27f
        private const val HOLE = 11.5f
        private const val CASE = 15f

        /** And how far one mark is from the next: twice as far as the line round it is thick, so that there is as much clay as line. */
        private const val APART = 10f

        /**
         * How much further down than under a line of figures whatever is
         * said under [date] goes, in heights of the row: under signs, which
         * stand taller than figures do and right down to the foot of the
         * row, and under a second line.
         */
        fun deeper(script: OrreryYear.Script, date: String): Float = when {
            script == OrreryYear.Script.EGYPTIAN || script == OrreryYear.Script.PROTO_CUNEIFORM -> 0.25f
            '\n' in date -> 0.6f
            else -> 0f
        }
    }
}
