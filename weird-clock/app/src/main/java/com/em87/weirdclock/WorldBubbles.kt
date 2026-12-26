package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.hypot

/**
 * World clocks as bubbles: mini dials floating over the main clock.
 *
 * Newly added ones dock in an orderly column and stay put — until you drag
 * one and give it momentum, or a moving bubble crashes into it. Then they
 * bounce off the screen edges, off each other and off the main dial (shrink
 * the dial and the bubbles get more room).
 *
 * Lifted out of MainActivity, which had grown past the point where anyone
 * could see the whole of it — a duplicated countdown handover had already
 * hidden in there for three versions. This is a move and nothing else: the
 * physics, the constants and the order of every operation are as they were.
 *
 * What it needs from its host it is handed: the layer to live in, a way to
 * ask where the main dial is and whether it is currently an obstacle, and
 * which way is down. And [wake], which it calls whenever something has
 * happened that the physics will have to look at — see [needsFrames].
 */
class WorldBubbles(
    private val host: Context,
    private val prefs: SharedPreferences,
    /** What they are heard by; nobody in the help, where a finger that is only drawn throws them. */
    private val chimePlayer: ChimePlayer?,
    private val mainDial: () -> ClockView?,
    private val dialIsObstacle: () -> Boolean,
    private val gravityX: () -> Float,
    private val gravityY: () -> Float,
    private val wake: () -> Unit = {},
    /** Two bubbles knocking together, as hard as they met, nought to one — see [Knock]. */
    private val buzz: (Float) -> Unit = {},
    /** Which there are: those chosen, on the face that has hands — see [rebuild]. */
    private val cities: () -> List<String> = {
        if (Face.of(prefs).hands) WorldClocks.chosen(prefs).map { it.tzId } else emptyList()
    }
) {

    /** Set once the home page has been bound; null before that. */
    var layer: FrameLayout? = null
        set(value) {
            field?.removeOnLayoutChangeListener(resized)
            field = value
            // Two fingers on two bubbles is two children of this layer each
            // getting their own pointer, which a ViewGroup only does while
            // it is splitting motion events. On by default and turnable off
            // by a theme, which is too quiet a way to lose a two-player
            // game.
            value?.isMotionEventSplittingEnabled = true
            value?.addOnLayoutChangeListener(resized)
        }

    /**
     * The table another size — the phone turned, the bars come or gone.
     * A parked bubble is parked on the new one: it is put where it goes
     * only when the cities are chosen or the scene is tidied, and never
     * stepped, so the row under the dial, put there upright, was off the
     * bottom of a screen turned on its side for good. Kept by its share of
     * the table it was on it, and no longer in a row: tidied on its side
     * and stood up, each lay half over the next. One that somebody has
     * moved, or that is on its way, is kept where it was by its share, and
     * on the table — see [refit]: past the new edge it was struck by a
     * cushion it had never touched.
     */
    private val resized = View.OnLayoutChangeListener { _, left, top, right, bottom, wasLeft, wasTop, wasRight, wasBottom ->
        val w = (right - left).toFloat()
        val h = (bottom - top).toFloat()
        val wasW = (wasRight - wasLeft).toFloat()
        val wasH = (wasBottom - wasTop).toFloat()
        // Beside the dial and still, they stand where the new table puts
        // them: their places are worked out from it — see [beside].
        if (place == Place.BESIDE && bubbles.none { it.moving || it.dragged }) {
            if (w != wasW || h != wasH) dock()
            return@OnLayoutChangeListener
        }
        val were = parked(wasW, wasH)
        val are = parked(w, h)
        for ((i, b) in bubbles.withIndex()) {
            val still = !b.moving && !b.dragged && place == Place.CARD
            if (still && Math.abs(b.x - were[i][0]) < 1f && Math.abs(b.y - were[i][1]) < 1f) {
                b.x = are[i][0]
                b.y = are[i][1]
            } else {
                b.x = refit(b.x, b.sizePx, wasW, w)
                b.y = refit(b.y, b.sizePx, wasH, h)
            }
            b.place()
        }
    }

    /**
     * One floating city.
     *
     * [clock] and [view] are the same object. They were not, for one
     * version: the face with no hands floated little readouts here
     * instead, and floating anything is the wrong answer on that face —
     * see [DigitalClockView.cities]. The pair is kept because the physics
     * and the docking work on a view and have never had an opinion about
     * what is inside it, and the next face along may want that again.
     */
    private inner class Bubble(val tzId: String, val view: View, val clock: ClockView?) {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var moving = false

        /** Its velocity at the end of the last step, so this one has a delta. */
        var prevVx = 0f
        var prevVy = 0f

        /** What being thrown about has done to it so far. */
        val damage = BubbleDamage()

        /** True while a finger has hold of it — see [DialMembrane]. */
        var dragged = false
        var sizePx = 0f

        /** Let go to float up off the top of the screen — see [Place.GONE]. */
        var leaving = false

        /** And leaving by the foot of it, having come no further — see [floatAway]. */
        var sinking = false

        /** Rising into its place beside the dial, at ([tx], [ty]) — see [Place.BESIDE]. */
        var arriving = false
        var tx = 0f
        var ty = 0f

        /** How long it has been floating away, and where in its sway it set off. */
        var aloft = 0f
        var sway = 0f

        fun centerX() = x + sizePx / 2f
        fun centerY() = y + sizePx / 2f
        fun place() {
            view.translationX = x
            view.translationY = y
        }
    }

    private val bubbles = ArrayList<Bubble>()
    private var tzsApplied: List<String> = emptyList()

    /** True while anything is still in flight, so the scene counts as untidy. */
    fun anyMoving(): Boolean = bubbles.any { it.moving && !it.leaving && !it.arriving }

    /**
     * Where the bubbles are: on the card, docked over and under the dial;
     * beside the dial alone on its stage — see [Stage] — docked down either
     * side of it; or gone from the stage, beside the month or the alarms,
     * where they would be in the way.
     *
     * "Debería presentarse solo a los laterales de la card en la que la
     * esfera está sola, y expulsarse de la pantalla al swipear … podrías
     * 'soltar' las burbujas para que floten, y eliminar el techo … al
     * volver a swipear … no hay manera elegante de hacerlos aparecer."
     */
    enum class Place { CARD, BESIDE, GONE }

    var place = Place.CARD
        private set

    /**
     * Puts the bubbles [to] a place. With [drift], the way a bubble goes:
     * from beside the dial, let go to float up and off the top of the
     * screen, with no ceiling over it, the way a bubble does; and back
     * beside it, rising from below the screen into its place, all of them
     * together as they stand, and settling there with a bob. Without, at
     * once.
     */
    fun moveTo(to: Place, drift: Boolean) {
        if (to == place) return
        val from = place
        place = to
        when {
            drift && to == Place.GONE && from == Place.BESIDE -> floatAway()
            drift && to == Place.BESIDE && from == Place.GONE -> riseInto()
            else -> dock()
        }
        wake()
    }

    /** Moves the bubbles floating away across by [dx], as the dial they were beside is moved. */
    fun carry(dx: Float) {
        if (dx == 0f) return
        for (b in bubbles) {
            if (!b.leaving) continue
            b.x += dx
            b.place()
        }
    }

    /**
     * Let go, every one that is to be seen, to float away: up, or for one
     * still on its way in and not yet half way up the screen, back down the
     * way it came, as soon as it has lost the way it had on it. Going on up
     * from there it crossed the whole of what was coming in beside the
     * dial, only to leave.
     */
    private fun floatAway() {
        val half = (layer?.height ?: 0) / 2f
        for ((i, b) in bubbles.withIndex()) {
            if (b.view.visibility != View.VISIBLE) continue
            b.sinking = b.arriving && b.centerY() > half
            b.arriving = false
            b.dragged = false
            b.leaving = true
            b.moving = true
            // Going up already it keeps that; going down it is caught.
            b.vy = minOf(b.vy, 0f)
            b.aloft = 0f
            b.sway = i * 2.1f
        }
    }

    /**
     * Every one put below the foot of the screen, under its place, the
     * whole of them as they stand together moved down just out of sight,
     * and on its way up to its place.
     */
    private fun riseInto() {
        val layer = this.layer ?: return
        val w = layer.width.toFloat()
        val h = layer.height.toFloat()
        val spots = besideSpots(w, h)
        if (spots == null) {
            dock()
            return
        }
        val gap = 8 * host.resources.displayMetrics.density
        val highest = spots.minOf { it[1] }
        val down = h - highest + gap
        for ((i, b) in bubbles.withIndex()) {
            b.tx = spots[i][0]
            b.ty = spots[i][1]
            b.x = b.tx
            b.y = b.ty + down
            b.vx = 0f
            b.vy = 0f
            b.leaving = false
            b.dragged = false
            b.arriving = true
            b.moving = true
            b.view.visibility = View.VISIBLE
            b.place()
        }
    }

    /** Where each bubble stands beside the dial on a table [w] by [h], or null with no table or no bubbles. */
    private fun besideSpots(w: Float, h: Float): List<FloatArray>? {
        val size = bubbles.firstOrNull()?.sizePx ?: return null
        if (w <= 0f || h <= 0f) return null
        val density = host.resources.displayMetrics.density
        return beside(bubbles.size, w, h, mainDial()?.currentDialRadius() ?: 0f, size, 8 * density)
    }

    /**
     * Whether there is any point in stepping this at sixty a second.
     *
     * There usually is not. The world clocks are off out of the box, and
     * with none of them on there is nothing on the layer at all — yet the
     * loop that drives this ran every sixteen milliseconds for as long as
     * the app was open, on every card and in every menu, waking the main
     * looper sixty times a second to ask an empty list to do nothing. The
     * work was nil and the wake-ups were not, and they are the part a
     * battery notices.
     *
     * Three things are worth a frame: a bubble in flight, a finger on one,
     * and a bubble parked inside the dial's reach — that last because a
     * hand sweeping round can strike something standing perfectly still,
     * which is the whole of the golf. Anything else that could disturb the
     * scene is an event, and every one of them rings [wake].
     */
    fun needsFrames(): Boolean {
        if (bubbles.isEmpty()) return false
        if (bubbles.any { it.moving || it.dragged }) return true
        val layer = this.layer ?: return false
        val reach = mainDial()?.currentDialRadius() ?: 0f
        return bubbles.any { b ->
            hypot(b.centerX() - layer.width / 2f, b.centerY() - layer.height / 2f) <
                reach + b.sizePx / 2f
        }
    }

    /** For the tests: the little dials themselves. */
    internal fun clocksForTest(): List<ClockView> = bubbles.mapNotNull { it.clock }

    /** For the tests: how fast each one is going, across and down. */
    internal fun velocitiesForTest(): List<FloatArray> = bubbles.map { floatArrayOf(it.vx, it.vy) }

    /** For the tests: the [i]th bubble put at ([x], [y]) and thrown at ([vx], [vy]). */
    internal fun throwForTest(i: Int, x: Float, y: Float, vx: Float, vy: Float) {
        val b = bubbles[i]
        b.x = x
        b.y = y
        b.vx = vx
        b.vy = vy
        b.moving = true
        b.place()
    }

    /**
     * Bubbles are for the dial, and only for the dial.
     *
     * They were built on both faces for a while — little readouts
     * floating over the big one — and that was the wrong shape for the
     * face with no hands. Somebody who chose a screenful of digits did
     * not choose six draggable toys to bounce off each other; they want
     * to know what time it is in Tokyo. That face stacks the cities under
     * the time instead, and this builds nothing there — see
     * [DigitalClockView.cities].
     */
    fun rebuild() {
        val layer = this.layer ?: return
        val tzs = cities()
        if (tzs == tzsApplied) return
        tzsApplied = tzs
        layer.removeAllViews()
        bubbles.clear()
        val density = host.resources.displayMetrics.density
        val size = (108 * density).toInt()
        for (tz in tzs) {
            val city = tz.substringAfterLast('/').replace('_', ' ')
            val clock = ClockView(host).apply {
                touchHandsEnabled = false
                pinchZoomEnabled = false
                shakeDropEnabled = false
                showDate = false
                // A clock whose hands are on the floor spells the time out
                // in digits underneath, which is the right answer on the
                // big dial and absurd on a bubble: a hundred-pixel disc
                // with a broken watch inside does not also need a readout.
                showDigitalReadout = false
                // The city rides inside the dial, where the date sits on the
                // main clock — no caption hanging off the bubble.
                dialLabel = city
            }
            clock.timeZone = TimeZone.getTimeZone(tz)
            layer.addView(clock, FrameLayout.LayoutParams(size, size))
            val bubble = Bubble(tz, clock, clock)
            bubble.sizePx = size.toFloat()
            attachTouch(bubble)
            bubbles.add(bubble)
        }
        dock()
    }

    /**
     * Whether the little clocks carry second hands of their own.
     *
     * Six sweeping hands on six bubbles is six things moving on a screen
     * that already has three, and on a clock two centimetres across a
     * second hand is a hair going round: it says nothing you could read
     * and costs a frame every sixteen milliseconds to say it. Its own
     * switch rather than the dial's, because the big face and the little
     * ones are asking different questions — the big one can be read to the
     * second and these cannot.
     */
    var secondHands = true
        set(value) {
            field = value
            for (b in bubbles) b.clock?.showSecondHand = value
        }

    /** The bubbles wear whatever the main dial is wearing. */
    fun applyStyle(cv: ClockView) {
        for (b in bubbles) {
            b.clock?.theme = cv.theme
            b.clock?.hoursOnDial = cv.hoursOnDial
            b.clock?.dialShape = cv.dialShape
            b.clock?.numeralStyle = cv.numeralStyle
            b.clock?.showSecondHand = secondHands
        }
    }

    /**
     * Where each is parked on a table [w] by [h], clear of the dial: up to
     * three centered in a row above the clock, the rest in a second row
     * below it. One bubble sits dead center of its row, two straddle it
     * symmetrically, and so on.
     */
    private fun parked(w: Float, h: Float): List<FloatArray> {
        val density = host.resources.displayMetrics.density
        val gap = 8 * density
        val size = bubbles.firstOrNull()?.sizePx ?: 0f
        fun row(count: Int, y: Float): List<FloatArray> {
            val startX = ((w - (count * size + (count - 1) * gap)) / 2f).coerceAtLeast(4 * density)
            return List(count) { floatArrayOf(startX + it * (size + gap), y) }
        }
        val above = minOf(bubbles.size, 3)
        return row(above, 8 * density) + row(bubbles.size - above, h - size - 64 * density)
    }

    /** Parks the bubbles where they go: see [parked], [beside] and [Place.GONE]. */
    fun dock() {
        val layer = this.layer ?: return
        layer.post {
            for (b in bubbles) {
                b.leaving = false
                b.arriving = false
                b.view.visibility = if (place == Place.GONE) View.INVISIBLE else View.VISIBLE
            }
            when (place) {
                Place.BESIDE -> {
                    val spots = besideSpots(layer.width.toFloat(), layer.height.toFloat())
                    if (spots != null) {
                        for ((i, b) in bubbles.withIndex()) {
                            b.moving = false
                            b.vx = 0f
                            b.vy = 0f
                            b.x = spots[i][0]
                            b.y = spots[i][1]
                            b.place()
                        }
                        wake()
                        return@post
                    }
                }
                Place.GONE -> {
                    // Out of sight over the top, where nothing reaches them.
                    for (b in bubbles) {
                        b.moving = false
                        b.vx = 0f
                        b.vy = 0f
                        b.y = -b.sizePx - 1f
                        b.place()
                    }
                    wake()
                    return@post
                }
                Place.CARD -> Unit
            }
            val spots = parked(layer.width.toFloat(), layer.height.toFloat())
            for ((i, b) in bubbles.withIndex()) {
                b.moving = false
                b.vx = 0f
                b.vy = 0f
                b.x = spots[i][0]
                b.y = spots[i][1]
                b.place()
            }
            wake()
        }
    }

    /** A knock on the main dial shakes every bubble loose too. */
    fun free() {
        for (b in bubbles) {
            if (b.view.visibility != View.VISIBLE || b.leaving || b.arriving) continue
            b.moving = true
            b.vx = (Math.random().toFloat() - 0.5f) * 400f
            b.vy = -Math.random().toFloat() * 250f
        }
        wake()
    }

    /** Freezes (or reverses) a fraction of the world clocks, at random. */
    fun seize(fraction: Float) {
        val count = (bubbles.size * fraction).toInt().coerceAtLeast(1)
        for (b in bubbles.shuffled().take(count)) {
            if (b.clock?.timeScale == 1f) {
                b.clock?.timeScale = if (Math.random() < 0.5) 0f else -1f
            }
        }
    }

    /** A third of them lose their hands, as the main dial does. */
    fun knockSomeHandsOff() {
        for (b in bubbles.shuffled().take((bubbles.size + 2) / 3)) {
            b.clock?.knockHandsOff()
        }
    }

    fun heal() {
        for (b in bubbles) {
            b.clock?.timeScale = 1f
            b.damage.heal()
        }
    }

    /** The panic button reaches the bubbles' own fallen hands as well. */
    fun reassembleAll() {
        for (b in bubbles) b.clock?.reassembleAll()
    }

    /**
     * A shove in the direction the phone was struck. Only bubbles already in
     * flight take it; the parked ones need a real knock to come loose.
     */
    fun jolt(devX: Float, devY: Float) {
        for (b in bubbles) {
            if (!b.moving) continue
            b.vx += -devX * 26f
            b.vy += devY * 26f
        }
        wake()
    }

    /**
     * Growing the main dial can swallow a bubble sitting too close: shove it
     * out with an impulse proportional to how fast the dial is growing.
     */
    fun kickFromDial() {
        val layer = this.layer ?: return
        val r = mainDial()?.currentDialRadius() ?: return
        val dialCx = layer.width / 2f
        val dialCy = layer.height / 2f
        for (b in bubbles) {
            val dx = b.centerX() - dialCx
            val dy = b.centerY() - dialCy
            val d = hypot(dx, dy)
            val minD = r + b.sizePx / 2f
            if (d < minD && d > 0.001f) {
                b.moving = true
                val nx = dx / d
                val ny = dy / d
                val overlap = minD - d
                b.x += nx * overlap
                b.y += ny * overlap
                b.vx += nx * overlap * 8f
                b.vy += ny * overlap * 8f
                b.place()
            }
        }
        wake()
    }

    @SuppressLint("ClickableViewAccessibility")
    /**
     * A finger's position in the layer's own coordinates, for any pointer.
     *
     * getRawX(index) only arrives in API 29 and this app goes back to 24,
     * so the offset between the view's coordinates and the screen's is
     * taken from pointer zero — where the two are known to correspond —
     * and applied to whichever pointer is being asked about.
     */
    private fun rawXOf(e: MotionEvent, index: Int): Float = e.getX(index) + (e.rawX - e.getX(0))

    private fun rawYOf(e: MotionEvent, index: Int): Float = e.getY(index) + (e.rawY - e.getY(0))

    private fun attachTouch(b: Bubble) {
        val drag = BubbleDrag()
        b.view.setOnTouchListener { _, e ->
            val index = e.actionIndex
            val id = e.getPointerId(index)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (drag.down(id, rawXOf(e, index), rawYOf(e, index), SystemClock.uptimeMillis())) {
                        b.dragged = true
                        b.moving = false
                        b.vx = 0f
                        b.vy = 0f
                        layer?.parent?.requestDisallowInterceptTouchEvent(true)
                        wake()
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Every pointer in the gesture arrives in one event, so
                    // the bubble has to go looking for its own rather than
                    // taking the first: two bubbles held at once would
                    // otherwise both chase whichever finger went down first.
                    val mine = e.findPointerIndex(drag.pointer)
                    if (mine >= 0) {
                        drag.move(
                            drag.pointer,
                            rawXOf(e, mine), rawYOf(e, mine),
                            SystemClock.uptimeMillis()
                        )?.let { step ->
                            b.x += step.dx
                            b.y += step.dy
                            b.vx = b.vx * 0.6f + step.vx * 0.4f
                            b.vy = b.vy * 0.6f + step.vy * 0.4f
                            b.place()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    if (drag.up(id)) { b.dragged = false; release(b); wake() }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    drag.cancel()
                    b.dragged = false
                    release(b)
                    wake()
                    true
                }
                else -> false
            }
        }
    }

    /**
     * A real fling turns a bubble loose; a gentle drop leaves it parked
     * where you put it.
     */
    private fun release(b: Bubble) {
        if (hypot(b.vx, b.vy) > 260f) {
            b.moving = true
        } else {
            b.vx = 0f
            b.vy = 0f
        }
    }

    /** Where each hand's tip was last frame, for working out its speed. */
    private var lastHands: List<FloatArray> = emptyList()

    /**
     * A bubble meeting one hand.
     *
     * The bubble is pushed clear along the perpendicular and given the part
     * of the hand's own speed that points that way — a hand sweeping past
     * carries things with it, and a hand coming back on its spring sends
     * them off. Standing still it is a wall, which is also right: a parked
     * hand should not suck anything anywhere.
     */
    private fun strikeWithHand(b: Bubble, bar: ClockView.HandBar, tip: FloatArray?) {
        val hit = HandStrike.contact(bar, b.centerX(), b.centerY(), b.sizePx / 2f) ?: return
        val nx = hit.nx
        val ny = hit.ny
        b.x += nx * hit.push
        b.y += ny * hit.push
        // How fast the hand is closing on the bubble at the point of
        // contact, scaled down the arm: the tip moves fastest and the boss
        // hardly at all.
        val armed = (tip?.let { (it[0] * nx + it[1] * ny) * hit.alongArm } ?: 0f)
            .coerceAtLeast(0f)
        val vn = b.vx * nx + b.vy * ny
        if (vn < 0f) {
            b.vx -= 1.85f * vn * nx
            b.vy -= 1.85f * vn * ny
        }
        if (armed > 0f) {
            b.vx += armed * nx * STROKE
            b.vy += armed * ny * STROKE
            if (armed > 200f) {
                if (!b.moving) b.moving = true
                bruise(b, armed)
                if (allowCollisionSound()) {
                    chimePlayer?.playClack((armed / 1400f).coerceIn(0.08f, 1f))
                }
            }
        }
    }

    /** Rate-limits collision audio so a pile-up doesn't machine-gun. */
    private var lastCollisionSoundAt = 0L

    private fun allowCollisionSound(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastCollisionSoundAt < 60L) return false
        lastCollisionSoundAt = now
        return true
    }

    /**
     * A knock, wherever it came from: a cushion, the main dial, another
     * bubble. The ladder is the same one shaking the phone climbs, so a
     * clock battered around the table ends up in the same state as one
     * shaken there — which is the point, and was not true of either before.
     */
    private fun bruise(b: Bubble, force: Float) {
        when (b.damage.hit(abs(force), seizes = Math.random() < 0.5)) {
            BubbleDamage.Effect.SEIZE -> b.clock?.timeScale = 0f
            BubbleDamage.Effect.REVERSE -> b.clock?.timeScale = -1f
            BubbleDamage.Effect.BREAK ->
                if (b.clock?.isDisarranged() == false) b.clock.knockHandsOff()
            null -> Unit
        }
    }

    /** When two bubbles last knocked in the hand — see [knock]. */
    private var lastKnockAt = 0L

    /**
     * Two bubbles meeting at [relVn] towards each other, felt: once for a
     * knock however many frames they are touching for — the collision is
     * only answered while they are still closing — and not as a hum when a
     * pile of them meets at once.
     */
    private fun knock(relVn: Float) {
        val now = SystemClock.uptimeMillis()
        if (lastKnockAt != 0L && now - lastKnockAt < KNOCK_GAP_MS) return
        lastKnockAt = now
        buzz((relVn / 1400f).coerceIn(0.08f, 1f))
    }

    private fun cushion(v: Float) {
        if (abs(v) > 150f && allowCollisionSound()) {
            chimePlayer?.playCushion((abs(v) / 1400f).coerceIn(0.08f, 1f))
        }
    }

    /**
     * One step of a bubble let go: buoyant, its lift against a drag that
     * holds it to 1,100 dp a second, swaying a little as it goes, as a
     * bubble does — and with nothing over it. Out over the top, it is
     * gone, and still. One going back down — see [floatAway] — is the same
     * upside down, and gone under the foot of a screen [h] tall.
     */
    private fun floatUp(b: Bubble, dt: Float, density: Float, h: Float) {
        b.aloft += dt
        val lift = if (b.sinking) RISE_LIFT else -RISE_LIFT
        b.vy += (lift * density - RISE_DRAG * b.vy) * dt
        // The sway eases in, so that letting go is not a jerk sideways.
        b.vx = RISE_SWAY * density * Math.sin((RISE_SWAY_RATE * b.aloft + b.sway).toDouble()).toFloat() *
            minOf(1f, b.aloft / RISE_SWAY_EASE)
        b.x += b.vx * dt
        b.y += b.vy * dt
        b.place()
        if (b.y + b.sizePx < 0f || b.sinking && b.y > h) {
            b.leaving = false
            b.moving = false
            b.vx = 0f
            b.vy = 0f
            b.view.visibility = View.INVISIBLE
        }
    }

    /**
     * One step of a bubble rising into its place: a spring to it, a little
     * under critically damped so that it bobs once as it arrives, the way
     * a float does. Integrated semi-implicitly, which a spring this stiff
     * at sixty steps a second keeps steady.
     */
    private fun settleIn(b: Bubble, dt: Float, density: Float) {
        val w2 = ARRIVE_OMEGA * ARRIVE_OMEGA
        val c = 2f * ARRIVE_DAMPING * ARRIVE_OMEGA
        b.vx += (-w2 * (b.x - b.tx) - c * b.vx) * dt
        b.vy += (-w2 * (b.y - b.ty) - c * b.vy) * dt
        b.x += b.vx * dt
        b.y += b.vy * dt
        if (abs(b.x - b.tx) < 0.5f && abs(b.y - b.ty) < 0.5f && hypot(b.vx, b.vy) < 4f * density) {
            b.x = b.tx
            b.y = b.ty
            b.vx = 0f
            b.vy = 0f
            b.arriving = false
            b.moving = false
        }
        b.place()
    }

    fun step() {
        if (!needsFrames()) return
        val layer = this.layer ?: return
        val w = layer.width.toFloat()
        val h = layer.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val dt = 0.016f
        val dialR = mainDial()?.currentDialRadius() ?: 0f
        val dialCx = w / 2f
        val dialCy = h / 2f
        // The hands, and how fast each tip is travelling — worked out from
        // where it was last frame rather than asked of the dial, because a
        // hand under a finger and a hand on its spring get their speed from
        // completely different places and the answer here is the same.
        // The hands are always solid now, ticking or wound or lying on the
        // floor: a bar of metal does not stop being one because nobody is
        // holding it.
        val hands = mainDial()?.mountedHands().orEmpty()
        val handSpeed = ArrayList<FloatArray>(hands.size)
        for ((i, bar) in hands.withIndex()) {
            val was = lastHands.getOrNull(i)
            handSpeed.add(
                if (was == null) floatArrayOf(0f, 0f)
                else floatArrayOf((bar.x2 - was[0]) / dt, (bar.y2 - was[1]) / dt)
            )
        }
        lastHands = hands.map { floatArrayOf(it.x2, it.y2) }

        val density = host.resources.displayMetrics.density
        for (b in bubbles) {
            if (b.leaving) {
                floatUp(b, dt, density, h)
                continue
            }
            if (b.arriving) {
                settleIn(b, dt, density)
                continue
            }
            if (b.view.visibility != View.VISIBLE) continue
            if (!b.moving) {
                // Parked, but still hittable: a club does not care whether
                // the ball was going anywhere.
                for ((i, bar) in hands.withIndex()) {
                    strikeWithHand(b, bar, handSpeed.getOrNull(i))
                }
                b.place()
                continue
            }
            // Bubbles are buoyant: free ones drift against gravity, so they
            // bob toward whatever edge is currently "up" as you tilt.
            b.vx += -gravityX() * BUOYANCY * dt
            b.vy += -gravityY() * BUOYANCY * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.vx *= 0.985f
            b.vy *= 0.985f
            val r = b.sizePx / 2f
            // Screen edges: the cushions of the table.
            if (b.x < 0f) { b.x = 0f; cushion(b.vx); bruise(b, b.vx); b.vx = -b.vx * 0.9f }
            if (b.y < 0f) { b.y = 0f; cushion(b.vy); bruise(b, b.vy); b.vy = -b.vy * 0.9f }
            if (b.x + b.sizePx > w) { b.x = w - b.sizePx; cushion(b.vx); bruise(b, b.vx); b.vx = -b.vx * 0.9f }
            if (b.y + b.sizePx > h) { b.y = h - b.sizePx; cushion(b.vy); bruise(b, b.vy); b.vy = -b.vy * 0.9f }
            // The rim is a membrane rather than a wall — see
            // [DialMembrane]. Thrown at the clock a bubble bounces and the
            // clock rings; carried in by a finger it goes in; and once
            // inside it may leave whenever it likes.
            val letThrough = DialMembrane.verdict(
                hypot(b.centerX() - dialCx, b.centerY() - dialCy), dialR, b.dragged
            ) == DialMembrane.Verdict.PASS
            if (dialR > 0f && dialIsObstacle() && !letThrough) {
                val dx = b.centerX() - dialCx
                val dy = b.centerY() - dialCy
                val d = hypot(dx, dy)
                val minD = dialR + r
                if (d < minD && d > 0.001f) {
                    val nx = dx / d
                    val ny = dy / d
                    b.x += nx * (minD - d)
                    b.y += ny * (minD - d)
                    val vn = b.vx * nx + b.vy * ny
                    if (vn < 0f) {
                        if (-vn > 220f && allowCollisionSound()) {
                            chimePlayer?.playBellSequence(
                                1, false, ChimePlayer.DAY_CHIME_HZ, 0.5, 0.1
                            )
                        }
                        b.vx -= 1.85f * vn * nx
                        b.vy -= 1.85f * vn * ny
                        // Hitting the big dial counts, and it is the
                        // hardest thing on the table to hit.
                        bruise(b, vn)
                    }
                }
            }
            // And the hands themselves, which is the whole of the golf: a
            // wound hand let go of comes back fast, and whatever is lying
            // in its arc goes with it. A ticking one barely nudges; a
            // fallen one is a bar of metal in the way.
            for ((i, bar) in hands.withIndex()) {
                strikeWithHand(b, bar, handSpeed.getOrNull(i))
            }
            // Free bubbles never park themselves: buoyancy keeps them
            // bobbing until "put everything back" pins them again.
        }

        // Bubble-bubble collisions; a resting bubble that gets hit wakes up.
        for (i in 0 until bubbles.size - 1) {
            for (j in i + 1 until bubbles.size) {
                val a = bubbles[i]
                val c = bubbles[j]
                if (!a.moving && !c.moving) continue
                // Not while going or coming: they keep their formation.
                if (a.leaving || a.arriving || c.leaving || c.arriving) continue
                if (a.view.visibility != View.VISIBLE || c.view.visibility != View.VISIBLE) continue
                val dx = c.centerX() - a.centerX()
                val dy = c.centerY() - a.centerY()
                val d = hypot(dx, dy)
                val minD = (a.sizePx + c.sizePx) / 2f
                if (d < minD && d > 0.001f) {
                    val nx = dx / d
                    val ny = dy / d
                    val push = (minD - d) / 2f
                    a.x -= nx * push
                    a.y -= ny * push
                    c.x += nx * push
                    c.y += ny * push
                    val relVn = (a.vx - c.vx) * nx + (a.vy - c.vy) * ny
                    if (relVn > 0f) {
                        // Billiard clack, loud and bright in proportion to
                        // how hard the two balls met.
                        if (relVn > 90f && allowCollisionSound()) {
                            chimePlayer?.playClack((relVn / 1400f).coerceIn(0.08f, 1f))
                        }
                        // And felt, as hard as it is heard.
                        if (relVn > 90f) knock(relVn)
                        val impulse = relVn * 0.92f
                        a.vx -= impulse * nx
                        a.vy -= impulse * ny
                        c.vx += impulse * nx
                        c.vy += impulse * ny
                        if (!a.moving && hypot(a.vx, a.vy) > 30f) a.moving = true
                        if (!c.moving && hypot(c.vx, c.vy) > 30f) c.moving = true
                        // Both of them felt that.
                        bruise(a, relVn)
                        bruise(c, relVn)
                    }
                }
            }
        }

        for (b in bubbles) {
            if (b.leaving || b.arriving) continue
            if (!b.moving) {
                // Parked: nothing is carrying it anywhere, so the contents
                // feel only the phone. Cleared rather than left at whatever
                // the last bounce was, or a settled bubble would go on
                // pushing its own hands sideways for ever.
                b.clock?.setCarrierAcceleration(0f, 0f)
                continue
            }
            b.place()
            // Whatever is loose inside feels the bubble's own manoeuvres:
            // brake against a cushion and the fallen hands pitch into it.
            // The force on the contents is minus the carrier's
            // acceleration, and a cushion reverses a velocity inside one
            // step — which as a raw acceleration is tens of g and would
            // fire the hands through the case. Scaled and capped: this is
            // for the look of the thing, not for the ledger.
            val ax = (-(b.vx - b.prevVx) / dt * CARRIER_SHARE)
                .coerceIn(-CARRIER_MAX, CARRIER_MAX)
            val ay = (-(b.vy - b.prevVy) / dt * CARRIER_SHARE)
                .coerceIn(-CARRIER_MAX, CARRIER_MAX)
            b.clock?.setCarrierAcceleration(ax, ay)
            b.prevVx = b.vx
            b.prevVy = b.vy
        }
    }

    companion object {
        /**
         * Where a bubble [size] across at [at] goes along a table that was
         * [was] long and is [now]: its middle kept at the same share of the
         * way along, and the whole of it on the table. A table that was no
         * length at all — its first size — has no share to keep: it stays
         * where it is, on the table.
         */
        fun refit(at: Float, size: Float, was: Float, now: Float): Float {
            val middle = if (was > 0f) (at + size / 2f) / was * now else at + size / 2f
            return (middle - size / 2f).coerceIn(0f, maxOf(0f, now - size))
        }

        /**
         * Where [count] bubbles [size] across stand beside a dial of
         * [dialR] in the middle of a table [w] by [h], [gap] apart: by
         * turns on its left and its right, each side a column in the
         * middle of the margin between the dial and the edge, and down the
         * middle of the height — the first on each side at the top. Each
         * as its left and its top. A margin narrower than a bubble keeps it
         * on the table, against its edge.
         */
        fun beside(count: Int, w: Float, h: Float, dialR: Float, size: Float, gap: Float): List<FloatArray> {
            val margin = maxOf(0f, w / 2f - dialR)
            val leftX = (margin / 2f - size / 2f).coerceIn(0f, maxOf(0f, w - size))
            val rightX = (w - margin / 2f - size / 2f).coerceIn(0f, maxOf(0f, w - size))
            val onLeft = (count + 1) / 2
            val onRight = count / 2
            fun column(n: Int): Float = (h - (n * size + (n - 1) * gap)) / 2f
            return (0 until count).map { i ->
                val left = i % 2 == 0
                val row = i / 2
                val top = column(if (left) onLeft else onRight)
                floatArrayOf(if (left) leftX else rightX, maxOf(0f, top + row * (size + gap)))
            }
        }

        private const val BUOYANCY = 300f

        /** The least time between two knocks felt in the hand. */
        private const val KNOCK_GAP_MS = 80L

        /**
         * A bubble let go: its lift, dp a second a second, and the drag
         * that holds it to their quotient; how far it sways either way, dp a
         * second, how fast, a second, and how long the sway takes to come
         * in. Up from the middle of a phone on its side it is gone in
         * about two thirds of a second.
         */
        private const val RISE_LIFT = 2200f
        private const val RISE_DRAG = 2f
        private const val RISE_SWAY = 46f
        private const val RISE_SWAY_RATE = 7f
        private const val RISE_SWAY_EASE = 0.3f

        /** And one rising into its place: its spring, a second, and how far under critically damped. */
        private const val ARRIVE_OMEGA = 6.5f
        private const val ARRIVE_DAMPING = 0.72f

        /** How much of the bubble's own acceleration its contents feel. */
        private const val CARRIER_SHARE = 0.3f

        /** How much of a hand's speed a struck bubble takes away with it. */
        private const val STROKE = 1.4f

        /** And never more than this, however hard it hits a cushion. */
        private const val CARRIER_MAX = 3f * DialDebris.BASE_GRAVITY
    }
}
