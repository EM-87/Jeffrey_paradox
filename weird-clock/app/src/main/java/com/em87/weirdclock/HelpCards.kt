package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.content.res.AppCompatResources
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * Where everything is: the cards of the clock being worn, laid out as they
 * are, and a phone over the one that is on the screen.
 *
 * The wall slides under the phone as a finger drags it, which is what the
 * clock does under a finger; the way from each to the next is asked of
 * [Cards] and not drawn from memory. Turned on its side the phone has two of
 * them in it — see [pairs].
 */
@SuppressLint("ViewConstructor")
internal class HelpCards(context: Context, internal val face: Face) : View(context) {

    /** The card in the phone, and which pair with it on its side. */
    internal var card = Card.CLOCK
        private set
    internal var pair = 0
        private set

    /** How far it has been turned, nought to one, and whether it is to be. */
    private var turned = 0f
    internal var onItsSide = false
        private set

    /** Where on the wall the phone is, in cards from the clock's: going to [card]'s place, or with the finger. */
    private var atX = 0f
    private var atY = 0f
    private var going: HandClocked? = null

    /**
     * What there is side by side on a phone on its side: of the dial and of
     * the digits, at each stand of their [Stage]; of the other two, always
     * the same — see [OnItsSide].
     */
    internal val pairs: List<List<Card>> = when (face) {
        Face.ANALOG -> List(Stage.last(face) + 1) {
            when (it) {
                Stage.MONTH_AND_DIAL -> listOf(Card.CALENDAR, Card.CLOCK)
                Stage.DIAL_AND_ALARMS -> listOf(Card.CLOCK, Card.ALARM)
                else -> listOf(Card.CLOCK)
            }
        }
        Face.DIGITAL -> List(Stage.last(face) + 1) {
            if (it == Stage.MONTH_AND_ALARMS) listOf(Card.CALENDAR, Card.ALARM) else listOf(Card.CLOCK)
        }
        Face.SUNDIAL, Face.HEMISPHERE -> listOf(listOf(Card.CALENDAR, Card.CLOCK))
    }

    /** The one the clock turned on its side is first found at. */
    private fun firstPair(): Int = if (pairs.size > 1) OnItsSide.stand(face, null, Stage.DIAL) else 0

    /** Where among them the phone is: on its way to [pair] from the one before. */
    internal var atPair = 0f
        private set

    private val density = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val type = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val box = RectF()
    private val signs = Card.entries.associateWith { sign(it) }
    private val names = Card.entries.associateWith { context.getString(nameOf(it)) }

    private fun sign(card: Card): Drawable = AppCompatResources.getDrawable(
        context, when (card) {
            Card.CLOCK -> when (face) {
                Face.ANALOG -> R.drawable.ic_clock_face
                Face.DIGITAL -> R.drawable.ic_face_digital
                Face.SUNDIAL -> R.drawable.ic_face_sundial
                Face.HEMISPHERE -> R.drawable.ic_face_globe
            }
            Card.CALENDAR -> if (face.showsOrrery) R.drawable.ic_help_sky else R.drawable.ic_calendar_card
            Card.ALARM -> R.drawable.ic_alarm_clock
            Card.STOPWATCH -> R.drawable.ic_stopwatch
            Card.REVERSE -> R.drawable.ic_timer
            Card.HOURGLASS -> R.drawable.ic_hourglass
            Card.WEATHER -> R.drawable.ic_sun
        }
    )!!.mutate().also { it.setTint(INK) }

    private fun nameOf(card: Card): Int = when (card) {
        Card.CLOCK -> R.string.a11y_clock
        Card.CALENDAR -> if (face.showsOrrery) R.string.help_part_sky else R.string.a11y_calendar
        Card.ALARM -> R.string.a11y_alarms
        Card.STOPWATCH -> R.string.a11y_stopwatch
        Card.REVERSE -> R.string.a11y_countdown
        Card.HOURGLASS -> R.string.a11y_hourglass
        Card.WEATHER -> R.string.help_card_weather
    }

    init {
        setBackgroundColor(0xFF10141A.toInt())
    }

    // ---------------------------------------------------------------- places

    private fun phoneH(): Float = height * 0.62f
    private fun phoneW(): Float = min(phoneH() * 0.52f, width * 0.40f)

    /** From the middle of one card to the next. */
    private fun stepX(): Float = phoneW() + 14f * density
    private fun stepY(): Float = phoneH() + 14f * density

    private fun placeOf(card: Card): Pair<Float, Float> =
        (card.page - Card.CLOCK.page).toFloat() to (card.row.ordinal - Card.CLOCK.row.ordinal).toFloat()

    /** Which cards there are buttons for at the foot of the one that is on, as the clock has them. */
    private fun foot(of: Card): List<Card> = when (of) {
        Card.CLOCK -> listOf(Card.CALENDAR, Card.STOPWATCH, Card.HOURGLASS, Card.REVERSE, Card.ALARM).filter { it in face.cards }
        else -> listOf(Card.CLOCK)
    }

    private fun footSpot(index: Int, of: Int): Spot {
        val apart = phoneW() / (of + 1)
        return Spot(width / 2f - phoneW() / 2f + apart * (index + 1), height / 2f + phoneH() / 2f - 20f * density)
    }

    /** Where the button to [there] is on the card that is on, or its middle with none. */
    internal fun spotOfButton(there: Card): Spot {
        val all = foot(card)
        val at = all.indexOf(there)
        return if (at < 0) middle() else footSpot(at, all.size)
    }

    internal fun middle() = Spot(width / 2f, height / 2f)

    /** The sun or the moon on the dial, behind which the weather is. */
    private fun door() = Spot(width / 2f, height / 2f + phoneH() * 0.17f)

    // --------------------------------------------------------------- a finger

    private var downX = 0f
    private var downY = 0f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - downX
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                going?.cancel()
            }
            MotionEvent.ACTION_MOVE -> if (!onItsSide && next(dx) != null) {
                atX = placeOf(card).first - dx / stepX()
                invalidate()
            }
            MotionEvent.ACTION_UP -> when {
                abs(dx) > SWIPE_DP * density -> if (onItsSide) turnPage(dx) else goTo(next(dx) ?: card)
                abs(dx) + abs(event.y - downY) < TAP_DP * density -> tapped(event.x, event.y)
                else -> goTo(card)
            }
            MotionEvent.ACTION_CANCEL -> goTo(card)
        }
        return true
    }

    /** What a finger going [dx] brings: to the left, the card on the right. */
    private fun next(dx: Float): Card? = Cards.neighbour(card, if (dx > 0) Direction.LEFT else Direction.RIGHT, face)

    /** On its side a swipe goes to the next stand, as the stage's own does: round the digits' two, and to the end of the dial's three and no further. */
    private fun turnPage(dx: Float) {
        if (pairs.size < 2) return
        val to = (pair + if (dx < 0) 1 else -1).let { if (Stage.loops(face)) it else it.coerceIn(0, Stage.last(face)) }
        val from = atPair
        pair = Stage.rest(face, to)
        going?.cancel()
        going = HandClocked(GOES_MS, ended = { atPair = pair.toFloat() }) { t ->
            atPair = from + (to - from) * GestureScript.eased(t)
            invalidate()
        }.also { it.start() }
    }

    private fun tapped(x: Float, y: Float) {
        if (onItsSide) return
        val all = foot(card)
        for ((i, there) in all.withIndex()) {
            val at = footSpot(i, all.size)
            if (abs(x - at.x) < phoneW() / (all.size + 1) / 2f + 4f * density && abs(y - at.y) < 20f * density) return goTo(there)
        }
        val door = door()
        val behind = card == Card.CLOCK && Card.WEATHER in face.cards
        if (behind && abs(x - door.x) < 24f * density && abs(y - door.y) < 24f * density) goTo(Card.WEATHER)
    }

    internal fun goTo(there: Card) {
        card = there
        val (x, y) = placeOf(there)
        val fromX = atX
        val fromY = atY
        going?.cancel()
        going = HandClocked(GOES_MS) { t ->
            val at = GestureScript.eased(t)
            atX = fromX + (x - fromX) * at
            atY = fromY + (y - fromY) * at
            invalidate()
        }.also { it.start() }
    }

    /** The phone turned on its side, or stood up again. */
    internal fun turn(over: Boolean) {
        onItsSide = over
        pair = firstPair()
        atPair = pair.toFloat()
        val from = turned
        going?.cancel()
        going = HandClocked(TURNS_MS) { t ->
            turned = from + ((if (over) 1f else 0f) - from) * GestureScript.eased(t)
            invalidate()
        }.also { it.start() }
    }

    private fun fresh() {
        going?.cancel()
        card = Card.CLOCK
        pair = firstPair()
        atPair = pair.toFloat()
        atX = 0f
        atY = 0f
        turned = 0f
        onItsSide = false
        invalidate()
    }

    // --------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val w = phoneW()
        val h = phoneH()
        if (turned < 1f) {
            for (each in face.cards) {
                val (px, py) = placeOf(each)
                val x = cx + (px - atX) * stepX()
                val y = cy + (py - atY) * stepY()
                // As it is reached, it is lit.
                val near = (1f - maxOf(abs(px - atX), abs(py - atY))).coerceIn(0f, 1f)
                drawCard(canvas, each, x, y, w, h, (FAINT + (1f - FAINT) * near) * (1f - turned))
            }
            if (turned == 0f) drawFoot(canvas)
        } else {
            // The stand it is at, and the one it is coming from or going to beside it.
            canvas.save()
            canvas.clipRect(cx - h / 2f, cy - w / 2f, cx + h / 2f, cy + w / 2f)
            val first = floor(atPair).toInt()
            for (stand in first..first + 1) {
                val shown = pairs.getOrNull(if (pairs.size > 1) Stage.rest(face, stand) else stand) ?: continue
                val left = cx - h / 2f + (stand - atPair) * h
                val each = h / shown.size
                shown.forEachIndexed { i, card -> drawCard(canvas, card, left + each * (i + 0.5f), cy, each - 6f * density, w - 6f * density, 1f) }
            }
            canvas.restore()
        }
        // And the phone, which is what is being held.
        canvas.save()
        canvas.rotate(-90f * turned, cx, cy)
        box.set(cx - w / 2f - 5f * density, cy - h / 2f - 5f * density, cx + w / 2f + 5f * density, cy + h / 2f + 5f * density)
        line.color = INK
        line.alpha = 255
        line.strokeWidth = 3f * density
        canvas.drawRoundRect(box, 18f * density, 18f * density, line)
        canvas.restore()
    }

    private fun drawCard(canvas: Canvas, card: Card, x: Float, y: Float, w: Float, h: Float, lit: Float) {
        box.set(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)
        fill.color = 0xFF1F2630.toInt()
        fill.alpha = (255 * lit).toInt()
        canvas.drawRoundRect(box, 14f * density, 14f * density, fill)
        // Under its name, which on a phone on its side takes a third of the card.
        val low = h < 120f * density
        val half = min(w, h) * if (low) 0.22f else 0.24f
        val at = y + h * if (low) 0.13f else -0.06f
        val sign = signs.getValue(card)
        sign.setBounds((x - half).toInt(), (at - half).toInt(), (x + half).toInt(), (at + half).toInt())
        sign.alpha = (255 * lit).toInt()
        sign.draw(canvas)
        type.color = INK
        type.alpha = (225 * lit).toInt()
        type.textSize = 13f * resources.displayMetrics.scaledDensity
        val name = TextUtils.ellipsize(names.getValue(card), type, w - 10f * density, TextUtils.TruncateAt.END)
        canvas.drawText(name.toString(), x, y - h / 2f + (if (low) 19f else 24f) * density, type)
        // The door to the weather, on the clock that has one.
        if (card == Card.CLOCK && Card.WEATHER in face.cards && turned == 0f) {
            val door = signs.getValue(Card.WEATHER)
            val r = 11f * density
            val low = y + h * 0.17f
            door.setBounds((x - r).toInt(), (low - r).toInt(), (x + r).toInt(), (low + r).toInt())
            door.alpha = (220 * lit).toInt()
            door.draw(canvas)
        }
    }

    /** The buttons at the foot of the card that is on, which are the other way of getting about. */
    private fun drawFoot(canvas: Canvas) {
        val near = 1f - min(1f, 2f * maxOf(abs(placeOf(card).first - atX), abs(placeOf(card).second - atY)))
        if (near <= 0f) return
        val all = foot(card)
        for ((i, there) in all.withIndex()) {
            val at = footSpot(i, all.size)
            val r = 9.5f * density
            val sign = signs.getValue(there)
            sign.setBounds((at.x - r).toInt(), (at.y - r).toInt(), (at.x + r).toInt(), (at.y + r).toInt())
            sign.alpha = (200 * near).toInt()
            sign.draw(canvas)
        }
    }

    // -------------------------------------------------------------- what is shown

    fun stand(): GestureHelp.Stand {
        fun across(left: Boolean): GestureScript.() -> Unit = {
            drag(420) {
                val from = Spot(width / 2f + phoneW() * if (left) 0.38f else -0.38f, height * 0.52f)
                GestureScript.along(from, Spot(width / 2f - phoneW() * if (left) 0.42f else -0.42f, height * 0.52f))
            }
        }
        val gestures = ArrayList<GestureHelp.Gesture>()
        gestures += GestureHelp.Gesture("cards", R.string.help_cards, R.string.help_cards_words) {
            across(left = false)()
            rest(1000)
            across(left = true)()
            rest(700)
            if (Cards.neighbour(Card.CLOCK, Direction.RIGHT, face) != null) {
                across(left = true)()
                rest(1000)
                across(left = false)()
                rest(900)
            }
        }
        if (Card.STOPWATCH in face.cards) {
            gestures += GestureHelp.Gesture("foot", R.string.help_foot, R.string.help_foot_words) {
                tap { spotOfButton(Card.STOPWATCH) }
                rest(1200)
                across(left = true)()
                rest(1100)
                tap { spotOfButton(Card.CLOCK) }
                rest(1200)
            }
        }
        if (Card.WEATHER in face.cards) {
            gestures += GestureHelp.Gesture("door", R.string.help_door, R.string.help_door_words) {
                tap(::door)
                rest(1500)
                tap { spotOfButton(Card.CLOCK) }
                rest(1200)
            }
        }
        gestures += GestureHelp.Gesture("side", R.string.help_side, if (pairs.size > 1) R.string.help_side_words else R.string.help_side_words_one) {
            once(TURNS_MS + 700L) { turn(true) }
            // To its alarms, back, and to the month; or once round the digits' two.
            val ways = if (pairs.size < 2) emptyList() else if (Stage.loops(face)) listOf(-1, -1) else listOf(-1, 1, 1)
            for (way in ways) {
                drag(420) { GestureScript.along(Spot(width * (0.5f - 0.15f * way), height * 0.5f), Spot(width * (0.5f + 0.15f * way), height * 0.5f)) }
                rest(1100)
            }
            once(TURNS_MS + 500L) { turn(false) }
        }
        return GestureHelp.Stand(this, gestures) { fresh() }
    }

    private companion object {
        const val INK = 0xFFE9EDF2.toInt()

        /** How much of a card that is not on is seen. */
        const val FAINT = 0.34f
        const val GOES_MS = 320L
        const val TURNS_MS = 520L
        const val SWIPE_DP = 40
        const val TAP_DP = 12
    }
}
