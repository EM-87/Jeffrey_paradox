package com.em87.weirdclock

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.em87.weirdclock.DeepTime.Station
import com.em87.weirdclock.DeepTime.over
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * The planetarium past either end of its calendar: where in all of time it
 * stands and how it gets about there ([road]), what it is resting on and
 * for how long, and what is written under it.
 *
 * What there was is [DeepTime]'s, what that looks like [DeepDial]'s and what
 * is said of it [DeepWords]'. The dial tells this one what a finger does and
 * asks it, at each frame, for the moment to be drawn.
 */
internal class DeepSky(private val clock: () -> Long) {

    val road = DeepRoad(clock)

    /** What it rests on, or has just left, and since when; and how much of it showed as it was left. */
    private var told: Station? = null
    private var arrivedAt = 0L
    private var leftAt = NEVER
    private var showedAtLeaving = 0f

    /** Since when the words of it are up; whether it is told a second time; and whether they are over the sky, and not under it. */
    private var saidFrom = 0L
    private var again = false
    private var over = false

    /** Where it stood the frame before; and where it stood when it was last asked what had gone by. */
    private var stoodAt = 0.0
    private var felt = 0.0

    /** Whether the sky is anywhere but at its calendar. */
    fun away(): Boolean = road.away() || told != null

    /** Whether there is more to be seen without anything being asked of it: a way to go, or something that is happening. */
    fun asksForFrames(): Boolean =
        road.moving() || told != null && (
            leftAt != NEVER || clock() - arrivedAt < DeepDial.EVENT_MS + 200f || over && clock() - saidFrom < PANEL_MS + 1_200
        )

    /** One frame of it. */
    fun moment(): DeepDial.Moment {
        val now = clock()
        val s = road.at()
        val here = if (road.moving()) null else DeepTime.nearest(s)
        if (here != null && (here != told || leftAt != NEVER)) {
            told = here
            arrivedAt = now
            saidFrom = now
            again = false
            leftAt = NEVER
        } else if (here == null && told != null && leftAt == NEVER) {
            showedAtLeaving = shows(now)
            leftAt = now
        }
        val shows = shows(now)
        if (leftAt != NEVER && shows <= 0f) {
            told = null
            leftAt = NEVER
        }
        val went = between(stoodAt, s)
        stoodAt = s
        return DeepDial.Moment(s, went, told, ((if (leftAt == NEVER) now else leftAt) - arrivedAt).toFloat(), shows)
    }

    private fun shows(now: Long): Float = when {
        told == null -> 0f
        leftAt == NEVER -> if (again) 1f else over((now - arrivedAt).toDouble(), 0.0, COMES_MS).toFloat()
        else -> showedAtLeaving * (1.0 - over((now - leftAt).toDouble(), 0.0, GOES_MS)).toFloat()
    }

    /** From [a] to [b], round whichever side of it is shorter. */
    private fun between(a: Double, b: Double): Double {
        val by = b - a
        return if (abs(by) > DeepTime.ROUND / 2.0) by - (if (by > 0) DeepTime.ROUND else -DeepTime.ROUND) else by
    }

    /** What happens there happens again, and is said again if it no longer is. */
    fun tellAgain() {
        if (told == null || leftAt != NEVER) return
        again = true
        arrivedAt = clock()
        saidFrom = arrivedAt - 1_000L
    }

    /** Whether it has gone by one of them since this was last asked, for whoever turns it to feel. */
    fun goneBy(): Boolean {
        val by = between(felt, road.at())
        val on = felt + by
        val last = if (by > 0) floor(on + 1e-6) else ceil(on - 1e-6)
        val gone = if (by > 0) last > felt + 1e-6 else by < 0 && last < felt - 1e-6
        felt = road.at()
        return gone
    }

    /** Whether it has come to rest on one of them just now, for it to be said: once each time. */
    fun justArrived(): Station? {
        val here = told?.takeIf { leftAt == NEVER } ?: run { said = null; return null }
        if (said == here) return null
        said = here
        return here
    }

    private var said: Station? = null

    /** At the calendar, at once, with nothing left of anywhere else. */
    fun reset() {
        road.reset()
        told = null
        leftAt = NEVER
        said = null
        over = false
        stoodAt = 0.0
        felt = 0.0
    }

    /** For the tests: wherever it was going, there, and what happens there over. */
    internal fun settleForTest() {
        road.settleForTest()
        moment()
        arrivedAt -= 60_000L
        saidFrom -= 5_000L
    }

    // ------------------------------------------------ the ring, under a finger

    /** Which place of the ring round the sky is at ([x], [y]), if that is on it. */
    fun placeAt(x: Float, y: Float, cx: Float, cy: Float, r: Float): Double? {
        val out = hypot(x - cx, y - cy) / r
        if (out < DeepDial.RAIL - RAIL_REACH || out > DeepDial.RAIL + RAIL_REACH) return null
        return DeepTime.placeAt(angle(x, y, cx, cy))
    }

    /** And where on it one of them is, by its number. */
    fun spotOf(place: Int, cx: Float, cy: Float, r: Float): Spot {
        val angle = Math.toRadians(DeepTime.angleOf(place.toDouble()))
        return Spot(cx + (r * DeepDial.RAIL * kotlin.math.sin(angle)).toFloat(), cy - (r * DeepDial.RAIL * kotlin.math.cos(angle)).toFloat())
    }

    /** And as a finger goes round, however far in or out of the ring it strays. */
    fun placeTowards(x: Float, y: Float, cx: Float, cy: Float): Double = DeepTime.placeAt(angle(x, y, cx, cy))

    private fun angle(x: Float, y: Float, cx: Float, cy: Float): Double =
        Math.toDegrees(kotlin.math.atan2((x - cx).toDouble(), (cy - y).toDouble()))

    // --------------------------------------------------------- what is written

    private val headline = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    /**
     * When it is, between the arrows, on a line [y] down the screen; and
     * under it what it is called and what is told of it, if there is room
     * for that above [floor]. Whether there was: where there is not, it is
     * written over the sky — see [drawOver]. On the sky's own foot, [onSky],
     * it has something of its face behind it, which may be white.
     */
    fun drawUnder(
        canvas: Canvas, resources: Resources, cx: Float, y: Float, floor: Float, r: Float, across: Float, wide: Float,
        theme: ClockTheme, at: DeepDial.Moment, a: Float, onSky: Boolean = false
    ): Boolean {
        val time = DeepWords.time(resources, at.s)
        if (time != null) {
            headline.color = theme.numeral
            headline.textSize = r * TIME_SIZE
            headline.textSize *= (across / headline.measureText(time).coerceAtLeast(1f)).coerceAtMost(1f)
            headline.alpha = (225 * a).toInt()
            if (onSky) {
                val half = headline.measureText(time) / 2f + r * 0.04f
                box.set(cx - half, y + headline.ascent() * 0.98f, cx + half, y + headline.descent() * 1.05f)
                panel.color = theme.face
                panel.alpha = (222 * a).toInt()
                canvas.drawRoundRect(box, r * 0.04f, r * 0.04f, panel)
            }
            canvas.drawText(time, cx, y, headline)
        }
        val station = DeepTime.nearest(at.s)
        val nameY = y + r * 0.125f
        val near = DeepTime.nearness(at.s).toFloat()
        if (station != null && near > 0f && !onSky && nameY + name.descent() <= floor) {
            name.color = theme.numeral
            name.alpha = (255 * a * near).toInt()
            fit(name, resources.getString(DeepWords.name(station)), r * NAME_SIZE, wide)
            canvas.drawText(resources.getString(DeepWords.name(station)), cx, nameY, name)
        }
        over = false
        val told = at.told ?: return true
        body.textSize = r * STORY_SIZE
        val lines = wrapped(resources.getString(DeepWords.story(told)), wide)
        val lineH = body.fontSpacing
        val first = nameY + lineH * 1.12f
        if (onSky || first + lineH * (lines.size - 1) + body.descent() > floor) return false
        body.color = theme.numeral
        body.alpha = (215 * a * comes(at)).toInt()
        for ((n, line) in lines.withIndex()) canvas.drawText(line, cx, first + lineH * n, body)
        return true
    }

    /**
     * The same over the sky itself, for a screen with none to spare under
     * it: on the half of the dial where what it tells of is not, and [dated]
     * where nothing else says when it is.
     */
    fun drawOver(
        canvas: Canvas, resources: Resources, cx: Float, cy: Float, r: Float, theme: ClockTheme, at: DeepDial.Moment, a: Float,
        above: Boolean, dated: Boolean = false
    ) {
        val told = at.told ?: return
        over = true
        val wide = r * 1.44f
        val title = resources.getString(DeepWords.name(told))
        fit(name, title, r * NAME_SIZE, wide)
        body.textSize = r * STORY_SIZE
        val lines = wrapped(resources.getString(DeepWords.story(told)), wide)
        val lineH = body.fontSpacing
        val time = if (dated) DeepWords.time(resources, told.place.toDouble()) else null
        val tall = name.fontSpacing + lineH * (lines.size + if (time == null) 0 else 1) + r * 0.1f
        val middle = cy + (if (above) -1f else 1f) * (r * 0.86f - tall / 2f).coerceAtMost(r * 0.5f)
        // Not for as long as the sky stands there: it is in front of it.
        val shown = a * comes(at) * (1.0 - over((clock() - saidFrom).toDouble(), PANEL_MS, PANEL_MS + 1_000.0)).toFloat()
        if (shown <= 0f) return
        box.set(cx - wide / 2f - r * 0.06f, middle - tall / 2f, cx + wide / 2f + r * 0.06f, middle + tall / 2f)
        panel.color = theme.face
        panel.alpha = (222 * shown).toInt()
        canvas.drawRoundRect(box, r * 0.05f, r * 0.05f, panel)
        name.color = theme.numeral
        name.alpha = (255 * shown).toInt()
        var y = box.top + r * 0.05f - name.ascent()
        canvas.drawText(title, cx, y, name)
        body.color = theme.numeral
        body.alpha = (230 * shown).toInt()
        y += name.descent() - body.ascent()
        if (time != null) {
            canvas.drawText(time, cx, y, body)
            y += lineH
        }
        for (line in lines) {
            canvas.drawText(line, cx, y, body)
            y += lineH
        }
    }

    /** How much of the words there is: after what is to be seen has begun, and gone as soon as it is. */
    private fun comes(at: DeepDial.Moment): Float = at.shows * over((clock() - saidFrom).toDouble(), 250.0, 1_000.0).toFloat()

    private fun fit(paint: Paint, text: String, size: Float, wide: Float) {
        paint.textSize = size
        paint.textSize *= (wide / paint.measureText(text).coerceAtLeast(1f)).coerceAtMost(1f)
    }

    /** In lines no wider than [wide], kept until it is another text or another width: it is asked for at every frame. */
    private fun wrapped(text: String, wide: Float): List<String> {
        if (text == wrappedText && wide == wrappedTo && body.textSize == wrappedAt) return wrappedLines
        val out = ArrayList<String>()
        var line = ""
        for (word in text.split(' ')) {
            val longer = if (line.isEmpty()) word else "$line $word"
            if (line.isEmpty() || body.measureText(longer) <= wide) line = longer else {
                out += line
                line = word
            }
        }
        out += line
        wrappedText = text
        wrappedTo = wide
        wrappedAt = body.textSize
        wrappedLines = out
        return out
    }

    private var wrappedText = ""
    private var wrappedTo = 0f
    private var wrappedAt = 0f
    private var wrappedLines: List<String> = emptyList()

    private companion object {
        const val NEVER = Long.MIN_VALUE

        /** In how long what is told of comes up, and goes. */
        const val COMES_MS = 500.0
        const val GOES_MS = 300.0

        /** How long the words of it stay over the sky, where there is no room for them under it. */
        const val PANEL_MS = 13_000.0

        /** How far in or out of the ring a finger is still on it, in radii of the dial. */
        const val RAIL_REACH = 0.075f

        /** How tall each is written, in radii of the dial. */
        const val TIME_SIZE = 0.115f
        const val NAME_SIZE = 0.085f
        const val STORY_SIZE = 0.074f
    }
}
