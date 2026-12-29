package com.em87.weirdclock

import android.app.Activity
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewStub
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

/**
 * The clock's card put up to be looked at, on a phone on its side,
 * whichever clock it is — see [Exhibit].
 *
 * It was four things. The digits took the screen first, then the world put
 * up its desk, the dial its month and its stage, and the sundial its wall;
 * and each was written for the clock it was asked for on, four answers to
 * one question, hiding the gear and the doors and the bars for itself and
 * taking the swipe for itself. So what puts the buttons back after a time
 * has been set had to know of four things, and knew of none: a time set
 * with the phone on its side left the gear and the row of doors standing on
 * the clock.
 *
 * Now it is [up] or it is not, and what every clock does alike is here once:
 *
 *  - the clock on the right half of the screen, and on the left what stands
 *    beside it: the month beside the dial and beside the sundial, the sky
 *    beside the world; the digits have the screen to themselves. See
 *    [standInHalves];
 *  - the buttons and the system's bars, see [furnish];
 *  - the night, see [atNight];
 *  - the card the phone was turned over from, and given back when it is
 *    stood up, see [turn].
 *
 * What is left is what one clock has and the others do not: the stands a
 * swipe takes the dial and the digits along — see [Stage] — with the
 * alarms' card lent to them; the one size of the world and its sky — see
 * [Desk]; and the sundial cut for a wall — see [Wall].
 */
class ExhibitRoom(private val activity: Activity, private val host: Host) {

    /** What it asks of the app it is in. */
    interface Host {
        val face: Face
        val prefs: SharedPreferences

        /** The pager the cards are on, once there is one. */
        val pager: ViewPager2?

        /** The card on the screen. */
        val card: Card?

        /**
         * Whether that is one of the row the pager's swipe goes along: the
         * middle one. The bottom row is two cards wide, so there is a page
         * under it with nothing on it, and the pager will happily drag you
         * onto it; swallowing the gesture in the dial does not stop it,
         * because by the time a swipe has been recognised the pager has been
         * scrolling for a while already.
         */
        val swiped: Boolean

        /** Whether a time is being set on the clock, and what it is — see [SettingSign]. */
        val setting: Boolean
        val beingSet: BeingSet?

        /** The tick, and the cross. */
        fun confirmSetting()
        fun cancelSetting()

        /** Whether the clocks are in the night's look. */
        val night: Boolean

        /** How opaque the alarms' card is when it is shown. */
        val alarmsAlpha: Float

        val bubbles: WorldBubbles
        val alarmCards: AlarmCards

        /** Dresses every clock again: the night is another thing up than down. */
        fun dress()

        /** Lays the pages' ground again. */
        fun paintPages()

        /** Puts what is on each day on the months. */
        fun markMonths()

        /** The week turned to begin on a Monday, or a Sunday, on one of the months. */
        fun weekStarts(monday: Boolean)

        /** Has the alarms' page made, if it has not been yet: they are on the stage from the first. */
        fun makeTheAlarms()
    }

    private val face get() = host.face
    private val density get() = activity.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    /** Whether the clock's card is put up. */
    var up = false
        private set

    // ------------------------------------------------------- what is in it

    /** The clock's card, and on it the one clock this face has and what stands beside it — null for the digits. */
    private var room: StageLayout? = null
    private var clock: View? = null
    private var beside: View? = null

    /** The card's buttons: the gear, and the doors to the other cards — see [furnish]. */
    private var gear: View? = null
    private var doors: View? = null

    /** What says a time is being set, over the clock: where there is no [sign] beside it to say it. */
    private var banner: View? = null

    /** The alarms' card, and what of it is laid out again on the stage. */
    private var alarms: View? = null
    private var alarmsColumn: View? = null
    private var alarmsEmpty: TextView? = null
    private var alarmsList: RecyclerView? = null

    /** The room at the foot of the alarms' list on its own page, for the button over it. */
    private var listFoot = 0

    /** The month beside the dial, or beside the sundial. */
    val month: CalendarPageView? get() = beside as? CalendarPageView

    /** The solar system beside the world. */
    val sky: ClockView? get() = beside as? ClockView

    /** The month beside the alarms, on the digits' second stand — see [Stage]. */
    var alarmsMonth: CalendarPageView? = null
        private set

    private val dial get() = clock as? ClockView
    private val world get() = clock as? HemisphereView

    /**
     * The clock's page, just built: what stands on it noted, and what
     * stands beside the clock on the other faces taken out rather than
     * hidden, as the clocks not in use are — a sky that is not looked at
     * still runs its frames, and a month still asks for its marks.
     */
    fun hang(page: View) {
        room = page.findViewById(R.id.clock_container)
        clock = page.findViewById(
            when (face) {
                Face.ANALOG -> R.id.clock_view
                Face.DIGITAL -> R.id.digital_view
                Face.SUNDIAL -> R.id.sundial_view
                Face.HEMISPHERE -> R.id.hemisphere_view
            }
        )
        gear = page.findViewById(R.id.settings_button)
        doors = page.findViewById(R.id.home_button_row)
        banner = page.findViewById(R.id.alarm_set_banner)
        val month = page.findViewById<CalendarPageView>(R.id.exhibit_calendar_view)
        val sky = page.findViewById<ClockView>(R.id.desk_sky_view)
        beside = when (face) {
            Face.ANALOG, Face.SUNDIAL -> month
            Face.HEMISPHERE -> sky
            Face.DIGITAL -> null
        }
        if (beside === month) {
            hangMonth(month)
            // Beside the wall, nothing to swipe and nothing to pinch.
            month.still = face == Face.SUNDIAL
        } else {
            takeOut(month)
        }
        if (beside === sky) {
            // Not to be knocked apart: the sky on its own card has a
            // toolbox to be put back with, and this one has not. Which
            // leaves it nothing to make a sound about, either — it has no
            // hands — so it is given nobody to tell.
            sky.shakeDropEnabled = false
            sky.skyOnly = true
            // What is behind the world beside it, so that the two halves of
            // the screen are one piece of space.
            sky.setBackgroundColor(HemisphereView.SPACE)
        } else {
            takeOut(sky)
        }
    }

    /**
     * And the alarms' page: its card, which the dial and the digits borrow
     * — see [lendTheAlarms] — and the month that stands beside its list on
     * the digits' stage, taken out on the other faces.
     */
    fun hangAlarms(page: View) {
        alarms = page.findViewById(R.id.alarms_container)
        alarmsColumn = page.findViewById(R.id.alarms_list_column)
        alarmsEmpty = page.findViewById(R.id.alarms_empty)
        alarmsList = page.findViewById<RecyclerView>(R.id.alarms_recycler)?.also { listFoot = it.paddingBottom }
        val month = page.findViewById<CalendarPageView>(R.id.alarms_month)
        if (face == Face.DIGITAL) {
            hangMonth(month)
            alarmsMonth = month
        } else {
            takeOut(month)
        }
    }

    /**
     * A month that is only ever put up to be looked at, on a phone on its
     * side: in the middle of its card, and a day touched on it opens
     * nothing, and does not click as if it had. Its arrows still turn it.
     */
    private fun hangMonth(month: CalendarPageView) {
        month.centred = true
        month.onMonthChanged = { host.markMonths() }
        month.onWeekStartChanged = { monday -> host.weekStarts(monday) }
    }

    private fun takeOut(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
    }

    // -------------------------------------------------- put up, taken down

    private fun onItsSide(): Boolean = host.pager.let { it != null && Exhibit.onItsSide(it.width, it.height) }

    /**
     * Puts the card up, or takes it down, or leaves it as it is.
     *
     * Called from everywhere the answer can change — the page moving, the
     * phone turning over, coming back from the settings — because every
     * one of those is a way to arrive on the clock with the phone on its
     * side and none of them is the others.
     */
    fun apply() {
        val pager = host.pager ?: return
        turn(pager)
        val room = room ?: return
        val wanted = Exhibit.wanted(host.card, onItsSide())
        if (wanted != up) {
            up = wanted
            if (wanted) putUp(room) else takeDown(room)
            // At night it is dressed for the dark, and the card for its own
            // page again when it goes: the clock's colours, the pages'
            // ground, the alarms' ink.
            if (host.night) host.dress()
        }
        if (up) fit(room)
        furnish()
    }

    /**
     * Asks again as soon as the pager is the shape the phone just became.
     *
     * The rule measures the pager, and at the moment the phone is turned
     * over the pager is still the shape it has stopped being — so this
     * cannot be asked now. It used to be posted instead, and a post is the
     * next *message*, which is not the next *layout*: on a phone where the
     * message ran first the answer was taken from the old shape, the clock
     * did not go full screen, and its two switches appeared to do nothing.
     * That was reported twice, and both times everything they were blamed
     * on turned out to be wired correctly.
     *
     * So: on the next layout, whenever that is, and once more on the next
     * message in case nothing is laid out at all. Asking twice costs
     * nothing.
     */
    fun applyOnceItIsThatShape() {
        val pager = host.pager ?: return
        pager.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View, l: Int, t: Int, r: Int, b: Int,
                ol: Int, ot: Int, or_: Int, ob: Int
            ) {
                v.removeOnLayoutChangeListener(this)
                apply()
            }
        })
        pager.post { apply() }
    }

    private fun putUp(room: StageLayout) {
        // This month, whatever was left on it last time.
        month?.showThisMonth()
        beside?.visibility = View.VISIBLE
        when (face) {
            Face.ANALOG, Face.DIGITAL -> openStage(room)
            Face.HEMISPHERE -> openDesk()
            Face.SUNDIAL -> (clock as? SundialView)?.let {
                it.kind = sundialKind()
                it.held = false
            }
        }
    }

    private fun takeDown(room: StageLayout) {
        beside?.visibility = View.GONE
        clock?.let {
            it.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            it.translationX = 0f
        }
        when (face) {
            Face.ANALOG, Face.DIGITAL -> closeStage(room)
            Face.HEMISPHERE -> closeDesk()
            Face.SUNDIAL -> (clock as? SundialView)?.let {
                it.kind = sundialKind()
                it.held = true
            }
        }
    }

    /** While it is up, everything where it stands. */
    private fun fit(room: StageLayout) {
        beside?.let { standInHalves(it, clock) }
        if (face != Face.ANALOG && face != Face.DIGITAL) return
        lendTheAlarms(room)
        placeStage()
    }

    /**
     * [left] on the left half of the screen and [right] on the right, as
     * the cards lie: halves of it as wide as it is — see [HalvesLayout].
     */
    private fun standInHalves(left: View?, right: View?) {
        if (left != null && left.layoutParams !is HalvesLayout.Half) left.layoutParams = HalvesLayout.Half(Gravity.START)
        if (right != null && right.layoutParams !is HalvesLayout.Half) right.layoutParams = HalvesLayout.Half(Gravity.END)
    }

    /**
     * The card's furniture, as the clock stands now: the gear, the doors to
     * the other cards, the system's bars and the swipe.
     *
     * Up, there is none of it: "si hago tap una vez sale del modo expo, me
     * figuran las barras … el engranaje de opciones y los cronómetros, esto
     * no debería pasar". The way back to the buttons is to stand the phone
     * up — and beside the world a tap, which brings them for a moment, see
     * [chromeShown]; but never the doors to the month and the alarms, which
     * are on it already or are to be asked for with the phone upright. The
     * swipe is the stage's where there is one and nobody's where there is
     * not.
     *
     * And none while a time is set, up or down: no buttons, and no swipe
     * that would take the clock off the screen from under the finger that
     * is setting it. In one place, whoever asks: the row of cards asks when
     * it is laid out, and used to bring the buttons back for itself.
     *
     * Not the toolbox, which is not furniture: it comes with a mess and goes
     * with it, on its side as upright.
     */
    fun furnish() {
        val bare = up && !chromeShown()
        val shown = if (bare || host.setting) View.GONE else View.VISIBLE
        gear?.visibility = shown
        doors?.visibility = shown
        for ((card, id) in arrayOf(Card.CALENDAR to R.id.to_calendar_button, Card.ALARM to R.id.to_alarms_button)) {
            doors?.findViewById<View>(id)?.visibility = if (up || card !in face.cards) View.GONE else View.VISIBLE
        }
        SystemChrome.bars(activity, hidden = bare)
        host.pager?.isUserInputEnabled = host.swiped && !up && !host.setting
        val listening = if (up && !host.setting && (face == Face.ANALOG || face == Face.DIGITAL)) swiping else null
        room?.let { if (it.listener !== listening) it.listener = listening }
        sayWhatIsSet()
    }

    /**
     * What is being set, said: beside the dial on its side by the [sign],
     * in the list's place; and over the clock by its banner, upright and
     * on the digits, which are kept from under it. A face that types its
     * times says it on its keypad.
     */
    private fun sayWhatIsSet() {
        val signed = up && host.setting && face == Face.ANALOG && alarmsLent
        banner?.let { banner ->
            banner.visibility = if (host.setting && !signed && !face.typesTimes) View.VISIBLE else View.GONE
            val over = banner.layoutParams as? ViewGroup.MarginLayoutParams ?: return@let
            val margin = Math.round((if (up) BANNER_UP_DP else BANNER_DP) * density)
            if (over.topMargin != margin) {
                over.topMargin = margin
                banner.layoutParams = over
            }
            (clock as? DigitalClockView)?.headroom = if (!up || !host.setting) 0f else {
                val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                banner.measure(any, any)
                2f * margin + banner.measuredHeight
            }
        }
        if (signed != signUp) crossTheSign(signed)
    }

    // -------------------------------------------- the card it was turned from

    /**
     * The card the phone was turned on its side from, when that put the
     * clock's card up instead — see [OnItsSide] — to be given back when it
     * is stood up again.
     */
    private var turnedFrom: Card? = null

    /**
     * On its side, the month and the alarms give way to the clock's card,
     * which has them on it — see [OnItsSide]; stood up again, the card it
     * was turned from comes back. Asked first whenever the shape or the
     * card changes, so that everything after it is asked of the card that
     * will be on the screen.
     */
    private fun turn(pager: ViewPager2) {
        val card = host.card
        if (onItsSide()) {
            val to = OnItsSide.card(face, card)
            if (to == null || to == card) return
            turnedFrom = card
            pager.setCurrentItem(Cards.positionOf(to.page, face), false)
        } else {
            val back = turnedFrom ?: return
            turnedFrom = null
            if (card == OnItsSide.card(face, back)) pager.setCurrentItem(Cards.positionOf(back.page, face), false)
        }
    }

    /**
     * The card to go to for [asked]: on its side the month and the alarms
     * are on the clock's — see [OnItsSide] — so that is where they are, and
     * the stage goes on to the stand that has them, before anything moves.
     * Going to their own page first slid the alarms, lent to the stage, off
     * the screen behind it.
     */
    fun goingTo(asked: Card): Card {
        val card = if (onItsSide()) OnItsSide.card(face, asked) ?: asked else asked
        if (card != asked) {
            turnedFrom = asked
            if (up) {
                stopStage()
                stage = standTurnedTo().toFloat()
                placeStage()
            }
        }
        return card
    }

    /** Where the stage stands, turned over from the card it was — see [OnItsSide.stand]. */
    private fun standTurnedTo(): Int =
        OnItsSide.stand(face, turnedFrom, host.prefs.getInt(Prefs.EXHIBIT_STAND, Stage.DIAL)).coerceIn(0, Stage.last(face))

    // --------------------------------------------- the dial's and the digits'

    /**
     * Where the stage stands, in stands — see [Stage] — and between two
     * while a finger moves it or it settles; the stand a swipe began at and
     * where the stage was then; and the settling.
     */
    private var stage = 0f
    private var stageFrom = 0
    private var stageStart = 0f
    private var stageSettling: HandClocked? = null
    private val stageOffsets = FloatArray(3)

    /** Where the dial was last put across the stage, so the bubbles floating off it are carried as far. */
    private var dialShift = Float.NaN

    /** How much of its light the dial has left for what is beside it — see [Lume]. */
    private var besideLeft = 1f

    /**
     * Puts the stage up: at the stand the card it was turned from has on
     * it — see [OnItsSide] — and turned from its own, at the digits, or at
     * the stand the dial was left at: the dial alone, until a swipe has
     * left it anywhere.
     */
    private fun openStage(room: StageLayout) {
        stage = standTurnedTo().toFloat()
        if (host.setting) {
            // Turned over with a time being set: straight to where it is
            // set, and back here after.
            settingFrom = Math.round(stage)
            stage = standToSet().toFloat()
        }
        // The digits grow into the screen; the dial is as big as its
        // shorter side already, once the bars are out of it.
        (clock as? DigitalClockView)?.fullScreen = true
        dial?.let { dial ->
            // The world clock's bubbles beside the dial alone, and nowhere
            // else on the stage — see [WorldBubbles.Place].
            dialShift = Float.NaN
            host.bubbles.moveTo(
                if (stage == Stage.DIAL.toFloat()) WorldBubbles.Place.BESIDE else WorldBubbles.Place.GONE,
                drift = false
            )
            // At night the paint on the dial keeps its own light as the
            // screen is turned down, and the dial goes down round it — see
            // [Lume] — and what is beside it goes down as far: at a
            // hundredth of the screen's brightness, only the paint is left
            // to read the time by.
            dial.exhibit = true
            dial.onDialLeft = { left ->
                besideLeft = left
                lightBeside()
            }
        }
        // Put where the stage has them again as soon as it is another
        // width: on its side the bars go after it is put up.
        room.resized = { placeStage() }
    }

    /** And takes it down: everything back where the card has it. */
    private fun closeStage(room: StageLayout) {
        stopStage()
        room.resized = null
        (clock as? DigitalClockView)?.fullScreen = false
        dial?.let { dial ->
            host.bubbles.moveTo(WorldBubbles.Place.CARD, drift = false)
            dial.exhibit = false
            dial.onDialLeft = null
        }
        besideLeft = 1f
        lightBeside()
        returnTheAlarms()
    }

    /** What is beside the dial, as lit as the dial leaves it. */
    private fun lightBeside() {
        month?.alpha = besideLeft
        alarms?.takeIf { it.parent === room }?.alpha = besideLeft * host.alarmsAlpha
    }

    /** Moves the stage's things to where [stage] has them — see [Stage]. */
    private fun placeStage() {
        val room = room ?: return
        val width = roomWidth()
        val lent = alarms?.takeIf { it.parent === room }
        if (face == Face.ANALOG) {
            Stage.dial(stage, width, stageOffsets)
            beside?.translationX = stageOffsets[0]
            clock?.translationX = stageOffsets[1]
            lent?.translationX = stageOffsets[2]
            // The bubbles that were beside the dial alone go as soon as it
            // does, let go to float away, and carried across as it is.
            if (!dialShift.isNaN()) host.bubbles.carry(stageOffsets[1] - dialShift)
            dialShift = stageOffsets[1]
            if (Math.abs(stage - Stage.DIAL) > BUBBLES_LET_GO && host.bubbles.place == WorldBubbles.Place.BESIDE) {
                host.bubbles.moveTo(WorldBubbles.Place.GONE, drift = true)
            }
        } else if (face == Face.DIGITAL) {
            Stage.digits(stage, width, stageOffsets)
            clock?.translationX = stageOffsets[0]
            lent?.translationX = stageOffsets[1]
        }
    }

    private fun roomWidth(): Float = (room?.width?.takeIf { it > 0 } ?: host.pager?.width ?: 0).toFloat()

    /** How far the stage's things go for a stand: half the screen beside the dial, all of it for the digits. */
    private fun standWidth(): Float = roomWidth().coerceAtLeast(1f).let { if (face == Face.ANALOG) it / 2f else it }

    private val swiping = object : StageLayout.Listener {
        override fun onStageStart() {
            stopStage()
            stageFrom = Math.round(stage)
            stageStart = stage
        }

        override fun onStageMove(dx: Float) {
            stage = Stage.held(face, stageFrom, stageStart - dx / standWidth())
            placeStage()
        }

        override fun onStageRelease(dx: Float, speed: Float) {
            val free = stageStart - dx / standWidth()
            val at = Stage.held(face, stageFrom, free)
            val fling = FLING_DP * density / standWidth()
            // The finger's speed, as the stage's: stands a second, the
            // other way about, since a finger going left takes it on. But
            // only while the finger had it: held at an end, the stage was
            // still however fast the finger went on, and going on from
            // there it went out past the end, where nothing is drawn, and
            // stuck there until it came back.
            val going = if (at != free) 0f else -speed / standWidth()
            settleStage(at, Stage.settle(face, stageFrom, at, going, fling), going)
        }
    }

    /**
     * Takes the stage from [at], going [going] stands a second, to the
     * stand [to] on its spring — see [Stage.Spring] — from where it was and
     * as fast as it was going, to rest there without passing it; and
     * writes the dial's stand down, to be the one it stands at next time.
     * By the phone's clock, like everything else that moves here: as an
     * animator it was over on its first frame wherever the system's
     * animations are off — see [HandClocked] — and the card let go of was
     * at its stand at once, which is what "violenta" was.
     */
    private fun settleStage(at: Float, to: Int, going: Float = 0f) {
        stageSettling?.cancel()
        val spring = Stage.Spring((at - to).toDouble(), going.toDouble(), Stage.stiffness(standWidth() / density))
        val settling = HandClocked(
            Math.round(spring.seconds * 1000).coerceAtLeast(1L),
            ended = {
                stageSettling = null
                val rest = Stage.rest(face, to)
                stage = rest.toFloat()
                placeStage()
                // Where it is put for a time to be set is not where it was left.
                if (face == Face.ANALOG && !host.setting) {
                    host.prefs.edit().putInt(Prefs.EXHIBIT_STAND, rest).apply()
                    // Come to rest beside nothing, the bubbles rise back in —
                    // when it has been there a while: see [bubblesIn].
                    if (rest == Stage.DIAL) handler.postDelayed(bubblesIn, BUBBLES_WAIT_MS)
                }
            }
        ) {
            stage = (to + spring.offset(it * spring.seconds)).toFloat()
            placeStage()
        }
        stageSettling = settling
        settling.start()
    }

    /**
     * The bubbles, back in beside the dial alone. Not as it comes to rest
     * there but once it has stood a while: from the alarms to the month the
     * dial alone is on the way, and they came up as it was gone past, to be
     * let go again at the next swipe — "se empeñan en aparecer para
     * desaparecer". Called off by whatever moves the stage on: [stopStage].
     */
    private val bubblesIn = Runnable { host.bubbles.moveTo(WorldBubbles.Place.BESIDE, drift = true) }

    /** The stage taken in hand, or taken down: its spring stopped where it is, and nothing left waiting on it. */
    private fun stopStage() {
        stageSettling?.cancel()
        stageSettling = null
        handler.removeCallbacks(bubblesIn)
    }

    /** The stand the stage was at when a time began to be set from it, to put it back at after. */
    private var settingFrom: Int? = null

    /** The stand a time is set at: the digits by themselves, and the dial where the [sign] can stand beside it. */
    private fun standToSet(): Int = if (face == Face.ANALOG) Stage.DIAL_AND_ALARMS else Stage.DIGITS

    /**
     * A time is about to be set on the clock. On the stage it is set where
     * the clock stands: the digits are brought on if the month beside the
     * alarms was showing, and the dial goes to the left, where what is
     * being set stands beside it. [held] is the card it was asked for on,
     * if it was — see [AlarmCards.holdToSet] — which goes from its place in
     * the list to its place on the sign.
     */
    fun beginSetting(held: View? = null) {
        settingFrom = null
        heldAt = held?.takeIf { up }?.let { topOf(it) } ?: Float.NaN
        if (!up) return
        val from = Stage.rest(face, Math.round(stage))
        settingFrom = from
        if (from != standToSet()) settleStage(stage, if (face == Face.DIGITAL) Math.round(stage) + 1 else standToSet())
    }

    /**
     * And it has been, or has been given up: the stage as it was before,
     * the way the digits came on. Whether there is a stage to go back to,
     * rather than the card the time belongs to.
     */
    fun endSetting(): Boolean {
        val from = settingFrom ?: return false
        settingFrom = null
        if (!up) return false
        if (from != standToSet()) settleStage(stage, if (face == Face.DIGITAL) Math.round(stage) - 1 else from)
        return true
    }

    /** What stands beside the dial while a time is wound on it — see [SettingSign] — made the first time it is wanted; whether it is up; and it and the list changing places. */
    private var sign: SettingSign? = null
    private var signUp = false
    private var signing: HandClocked? = null

    /** Where the card held to be set was, down the window. */
    private var heldAt = Float.NaN

    private fun topOf(view: View): Float = IntArray(2).also { view.getLocationInWindow(it) }[1].toFloat()

    /**
     * The sign in the list's place, or the list in the sign's: one fades
     * into the other where they are seen to, and the alarm's card goes
     * between its place in the list and its place on the sign — going back,
     * to wherever its new hour has put it. Off the screen, or with the
     * stage on its way, at once.
     */
    private fun crossTheSign(on: Boolean) {
        signUp = on
        signing?.cancel()
        signing = null
        val column = alarmsColumn ?: return
        val dial = dial ?: return
        val what = host.beingSet
        if (on) {
            val sign = sign ?: makeTheSign() ?: return
            sign.put(what ?: return, dial)
            dial.onSettingRead = { at, read -> sign.says(at, read) }
        } else {
            dial.onSettingRead = null
        }
        val sign = sign ?: return
        val seen = up && stageSettling == null && Math.round(stage) == Stage.DIAL_AND_ALARMS
        fun stand(there: Float, gap: Float) {
            sign.view.visibility = if (there > 0f) View.VISIBLE else View.GONE
            sign.view.alpha = there
            sign.card.translationY = gap * (1f - there)
            column.visibility = if (there < 1f) View.VISIBLE else View.INVISIBLE
            column.alpha = 1f - there
            alarmsEmpty?.alpha = 1f - there
        }
        if (!seen) {
            stand(if (on) 1f else 0f, 0f)
            return
        }
        if (on) sign.view.visibility = View.VISIBLE
        sign.view.alpha = if (on) 0f else 1f
        val ease = android.view.animation.AccelerateDecelerateInterpolator()
        var gap = Float.NaN
        val crossing = HandClocked(SIGN_MS, ended = { signing = null }) { t ->
            // Measured once both are laid out where they will stand.
            if (gap.isNaN() && !sign.view.isLayoutRequested && sign.card.height > 0) {
                val from = if (on) heldAt else cardInTheList()
                gap = if (from.isNaN()) 0f else from - (topOf(sign.card) - sign.card.translationY)
            }
            val along = ease.getInterpolation(t)
            stand(if (on) along else 1f - along, if (gap.isNaN()) 0f else gap)
        }
        signing = crossing
        crossing.start()
    }

    /** Where the card on the sign is in the list now, or not a number if it is not on the screen. */
    private fun cardInTheList(): Float {
        val list = alarmsList ?: return Float.NaN
        val id = sign?.alarmId ?: return Float.NaN
        val at = host.alarmCards.placeOf(id)
        return list.findViewHolderForAdapterPosition(at)?.let { topOf(it.itemView) } ?: Float.NaN
    }

    private fun makeTheSign(): SettingSign? {
        val stub = alarms?.findViewById<ViewStub>(R.id.alarm_sign_stub) ?: return null
        val view = stub.inflate()
        view.layoutParams = HalvesLayout.Half(Gravity.END or Gravity.CENTER_VERTICAL, WRAP_CONTENT)
        return SettingSign(view, host.prefs, host.alarmCards, confirm = { host.confirmSetting() }, cancel = { host.cancelSetting() }).also {
            sign = it
            it.ink(nightInk)
        }
    }

    // ------------------------------------------------- the alarms, lent to it

    /**
     * The alarms' card's own place while it is lent to the stage: its page,
     * its place among that page's cards, and how it was laid out there.
     */
    private var alarmsHome: ViewGroup? = null
    private var alarmsHomeIndex = 0
    private var alarmsHomeParams: ViewGroup.LayoutParams? = null

    /** Whether the alarms' card is lent to the stage. */
    val alarmsLent: Boolean get() = alarmsHome != null

    /**
     * Lends the alarms' card to the stage: over the dial and the month and
     * under the buttons. It is the alarms' own card, and given back when
     * the stage goes, so that there is one list to keep.
     *
     * The list on the right half. Beside the dial, nothing on the left,
     * where the dial goes; the digits' is a card of its own, the whole
     * screen wide, and the other half of it has an obvious tenant: the
     * month, which the reminders on that same card are about. On its side
     * that card was a list half as tall as before and twice as wide, "y no
     * sé qué más poner a pantalla partida para justificarlo".
     */
    private fun lendTheAlarms(room: StageLayout) {
        if (alarmsLent) return
        if (alarms == null) host.makeTheAlarms()
        val alarms = alarms ?: return
        val home = alarms.parent as? ViewGroup ?: return
        alarmsHome = home
        alarmsHomeIndex = home.indexOfChild(alarms)
        alarmsHomeParams = alarms.layoutParams
        home.removeView(alarms)
        val under = room.indexOfChild(room.findViewById(R.id.bubble_layer)).let { if (it < 0) room.childCount else it }
        room.addView(alarms, under, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        standInHalves(alarmsMonth, alarmsColumn)
        alarmsMonth?.let {
            it.showThisMonth()
            it.visibility = View.VISIBLE
        }
        // "No alarms" in the middle of the alarms' half, not of the card.
        alarmsEmpty?.layoutParams = HalvesLayout.Half(Gravity.END or Gravity.CENTER_VERTICAL, WRAP_CONTENT)
        alarmsEmpty?.gravity = Gravity.CENTER
        clearBehindTheAlarms()
        dressTheAlarms(onStage = true)
        inkTheAlarms()
    }

    /** And gives it back to its page, laid out as the page had it. */
    private fun returnTheAlarms() {
        val alarms = alarms ?: return
        val home = alarmsHome ?: return
        alarmsHome = null
        (alarms.parent as? ViewGroup)?.removeView(alarms)
        alarms.translationX = 0f
        home.addView(alarms, alarmsHomeIndex.coerceIn(0, home.childCount), alarmsHomeParams)
        // The list across the card again.
        alarmsColumn?.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        alarmsEmpty?.layoutParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER)
        alarmsMonth?.visibility = View.GONE
        dressTheAlarms(onStage = false)
        inkTheAlarms()
        host.paintPages()
        alarms.alpha = host.alarmsAlpha
    }

    /** Beside the dial the alarms' card is the list on its right half, and nothing over the dial. */
    fun clearBehindTheAlarms() {
        if (alarmsLent && face == Face.ANALOG) alarms?.background = null
    }

    /**
     * The alarms' card dressed for the stage, or for its own page.
     *
     * "Esta pantalla es solo para activar o desactivar alarmas, no para
     * configurar." On the stage it is a list of switches: no title over
     * it, no switch for the dial and no line under them, no button to add
     * one and no word about one when there are none, no card asking for a
     * label, and no room kept at the foot of the list for that button.
     * What would open or carry a card is turned away where it is asked —
     * see [alarmsLent]. On its page, all of it is back.
     */
    private fun dressTheAlarms(onStage: Boolean) {
        for (id in intArrayOf(R.id.alarms_header, R.id.alarms_rule, R.id.add_alarm_fab)) {
            alarms?.findViewById<View>(id)?.visibility = if (onStage) View.GONE else View.VISIBLE
        }
        alarmsEmpty?.setText(if (onStage) R.string.alarms_empty_stage else R.string.alarms_empty)
        host.alarmCards.onStage = onStage
        alarmsList?.let { list ->
            val foot = if (onStage) Math.round(LIST_FOOT_DP * density) else listFoot
            list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, foot)
        }
    }

    /** Whether the clock stands at night: up, and in the night's look. */
    val atNight: Boolean get() = up && host.night

    /** Whether the alarms on the stage are in the night's ink now, and that ink. */
    var alarmsInked = false
        private set
    private var nightInk: Paint? = null

    /**
     * The alarms lent to the stage, in the night's ink while it stands at
     * night — see [NightInk]: their light turned the other way round where
     * the phone is in light mode, so the page they were drawn on is the
     * dark and the words on it the light, and all of it taken down as the
     * dial is. Their card's own ground goes, the stage's black being under
     * it; and the share the night takes off the card on its page is not
     * taken twice.
     *
     * The list, the word there is when it is empty, and what says a time is
     * being set — the [sign] beside the dial, and the banner over the
     * digits, whose words were dark on the dark; and not the month
     * that stands beside them on the digits' card, which is drawn in the
     * clock's own colours and has been taken down with them. Inked as well
     * it had a ninth of its light where the digits have a third, and in
     * light mode was turned round out of the dark into a grey page.
     */
    fun inkTheAlarms() {
        dial?.let { sign?.wear(it.theme) }
        val inked = atNight && alarmsLent
        if (inked == alarmsInked) return
        alarmsInked = inked
        val light = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES
        val ink = if (!inked) null else Paint().apply {
            colorFilter = ColorMatrixColorFilter(NightInk.matrix(turned = light, keep = ClockThemes.NIGHT_SHARE.toFloat()))
        }
        for (view in listOfNotNull(alarmsColumn, alarmsEmpty, banner)) {
            view.setLayerType(if (ink != null) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, ink)
        }
        nightInk = ink
        sign?.ink(ink)
        alarms?.alpha = besideLeft * host.alarmsAlpha
    }

    // ------------------------------------------------------ the world's desk

    /** How far the world was opened out before it stood beside the sky, to be put back after. */
    private var zoomBefore = Hemisphere.ZOOM_MIN

    /**
     * The sky on the left and the world on the right, as the two stand in
     * the list of clocks to choose from, and one size for the two: the
     * world's, which a pinch on either of them sets, between the size it
     * has with its ring of hours round it and the largest the sky beside it
     * can be drawn.
     */
    private fun openDesk() {
        val world = world ?: return
        val sky = sky ?: return
        zoomBefore = world.zoom
        // Its size is the desk's: it does not come in by itself.
        world.entersOpened = false
        // As small as the sky beside it has to be for its date, ring of
        // hours or none — see [Desk.WORLD_LEAST].
        world.bareShare = Desk.WORLD_LEAST
        // Its ring of hours goes as the two are made large and comes back
        // as they are made small — see [Desk.dated] — and the sky's date
        // with it.
        world.onZoomed = { sizeTheDesk(world.worldShare()) }
        // A pinch on the sky is the same pinch: so much larger, of the size
        // the two of them are — until they are as large as they go, when
        // opening it further pushes the solar system out to the year's
        // calendar, as on its own card; and closing it brings the solar
        // system back before it makes the two smaller.
        sky.onPinched = { by ->
            if (sky.orreryZoomed() || (by > 1f && world.zoom >= world.zoomMost)) {
                false
            } else {
                sizeTheDesk(world.worldShare() * by)
                true
            }
        }
        world.onMarginTapped = { showChrome() }
        // And one instant for the two, wound from either — see [Geared]. The
        // sky says the day it is wound to where there is room for its date,
        // and the world where there is not.
        sky.onWound = { ms, moonHeld ->
            world.goAfter(ms, moonHeld)
            handler.removeCallbacks(bringThemHome)
            if (sky.isWound()) handler.postDelayed(bringThemHome, Desk.HOME_AFTER_MS)
        }
        world.onTurned = { ms -> sky.turnedBeside = ms }
        // Nor is there a day to be said where there are no days: see [DeepSky].
        world.dayBeside = { if (sky.dateShare > 0.5f || sky.inDeepTime()) null else sky.plainDay() }
        fitTheDesk()
    }

    /**
     * The two back at now, some while after anybody last touched them. The
     * sky by itself stays where it is left, for what is there to be read;
     * but beside it stands the clock, which goes with it, and a clock left
     * at the year 3000 is a clock that is not telling the time.
     */
    private val bringThemHome = Runnable { if (up) sky?.glideOrreryHome(byItself = true) }

    /** Somebody has touched the screen: whatever comes home by itself waits from now. */
    fun touched() {
        if (!up || sky?.isWound() != true) return
        handler.removeCallbacks(bringThemHome)
        handler.postDelayed(bringThemHome, Desk.HOME_AFTER_MS)
    }

    private fun closeDesk() {
        handler.removeCallbacks(bringThemHome)
        sky?.let { sky ->
            sky.onPinched = null
            sky.onWound = null
            sky.turnedBeside = 0L
            sky.backToNow()
        }
        world?.let { world ->
            world.onTurned = null
            world.dayBeside = null
            world.goAlone()
            world.entersOpened = true
            world.onZoomed = null
            world.onMarginTapped = null
            world.bareShare = Hemisphere.WORLD_BARE
            world.zoomMost = Hemisphere.ZOOM_MAX
            world.zoom = zoomBefore
        }
    }

    /**
     * Opens the world out to [share] of the shorter side of its half, or
     * as near as it may come, and makes the sky beside it the same size,
     * its date there as far as the world's ring is; and writes it down,
     * unless it is only being put where it was written.
     */
    private fun sizeTheDesk(share: Float, keep: Boolean = true) {
        val world = world ?: return
        val sky = sky ?: return
        world.zoom = world.zoomFor(if (share.isFinite()) share else 0f)
        sky.dialScale = Desk.skyScale(world.worldShare())
        sky.dateShare = Desk.dated(world.zoom)
        if (keep) host.prefs.edit().putFloat(Prefs.DESK_SHARE, world.worldShare()).apply()
    }

    /**
     * The two as large as they were left: when they come, and when what
     * stands round the world is changed — its ring, the moon, the side it
     * is looked at from — since how large it is drawn hangs on that, and
     * the sky beside it does not know.
     */
    fun fitTheDesk() {
        if (!up) return
        world?.let { it.zoomMost = it.zoomFor(Desk.WORLD_MOST) }
        sizeTheDesk(Desk.keptShare(host.prefs), keep = false)
    }

    /** When a tap beside the world last brought the buttons back, or zero — see [showChrome]. */
    private var chromeShownAt = 0L

    private val hideChrome = Runnable { apply() }

    private fun chromeShown(): Boolean =
        chromeShownAt != 0L && SystemClock.uptimeMillis() - chromeShownAt < Exhibit.CHROME_MS

    /**
     * Brings the buttons back beside the world for a moment.
     *
     * The way out of a screen with nothing on it. A second tap puts them
     * away again rather than making somebody wait for the timer, because a
     * control that only works in one direction is half a control.
     */
    private fun showChrome() {
        handler.removeCallbacks(hideChrome)
        chromeShownAt = if (chromeShown()) 0L else SystemClock.uptimeMillis()
        apply()
        if (chromeShownAt != 0L) handler.postDelayed(hideChrome, Exhibit.CHROME_MS)
    }

    // --------------------------------------------------- the sundial's wall

    /** The sundial to draw: the one its owner chose, the one on the floor unless another is; and the wall's while it is up. */
    fun sundialKind(): Sundial.Kind = Wall.kind(
        Sundial.Kind.entries.firstOrNull { it.key == host.prefs.getString(Prefs.SUNDIAL_KIND, null) } ?: Sundial.Kind.HORIZONTAL,
        up
    )

    // ---------------------------------------------------------- for the tests

    /** For the tests: where the stage stands. */
    internal fun stageForTest(): Float = stage

    /** For the tests: the stage settling, to be run through by hand. */
    internal fun settlingForTest(): HandClocked? = stageSettling

    /** For the tests: the world made [share] of its half, as a pinch would. */
    internal fun sizeTheDeskForTest(share: Float) = sizeTheDesk(share)

    private companion object {
        /**
         * How fast a swipe on the stage must be going, in dp a second, to
         * count as flung — the pager's own feel. How it settles is the
         * stage's spring — see [Stage.Spring].
         */
        const val FLING_DP = 400f

        /**
         * How long the stage has stood at the dial alone before its bubbles
         * come up. Somebody going past it swipes again within the second.
         */
        const val BUBBLES_WAIT_MS = 1_500L

        /** How far off the dial alone, in stands, the stage goes before its bubbles are let go. */
        const val BUBBLES_LET_GO = 0.04f

        /** How long the list and the sign take to change places. */
        const val SIGN_MS = 320L

        /** How far under the edge of the screen the banner hangs, upright and on its side, where there is less of it. */
        const val BANNER_DP = 20f
        const val BANNER_UP_DP = 8f

        /** Room at the foot of the alarms' list on the stage, where there is no button over it. */
        const val LIST_FOOT_DP = 24f
    }
}
