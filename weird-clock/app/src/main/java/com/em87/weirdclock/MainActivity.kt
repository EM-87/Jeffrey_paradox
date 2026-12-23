package com.em87.weirdclock

import android.graphics.Rect
import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.floatingactionbutton.FloatingActionButton
import android.annotation.SuppressLint
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.hypot

class MainActivity : AppCompatActivity(), ClockView.SoundListener {

    /**
     * Two modes mirroring the two pager pages: on the clock, swiping reaches
     * the alarms; on the chronograph, the same swipe reaches the countdown
     * dial. The centered bottom button toggles between them.
     */

    private lateinit var pager: ViewPager2
    private lateinit var prefs: SharedPreferences
    private val chimePlayer = ChimePlayer()
    private val handler = Handler(Looper.getMainLooper())

    /** The app is up: it has been on the screen, and answering, for [UP_MS]. See [LastFall.opening]. */
    private val up = Runnable { LastFall.opened(this) }

    /** Throws away every picture of the world the phone has kept: they are fetched again. */
    private fun forgetThePictures() {
        CloudStore.forget(this)
        PhotoStore.forget(this)
        LiveCloudStore.forget(this)
        NightLightStore.forget(this)
    }

    // Center page (C0 clock / S0 hourglass).
    private var clockView: ClockView? = null
    private var clockContainer: View? = null
    private var bubbleLayer: FrameLayout? = null
    private lateinit var worldBubbles: WorldBubbles
    private var modeButton: ImageButton? = null
    private var homeButtonRow: View? = null
    private var settingsButton: ImageButton? = null

    /** How faint the settings button is by day, as the layout has it — see [NIGHT_BUTTONS]. */
    private var settingsRest = 1f

    /**
     * The way to put the hands back, opposite the way to the settings.
     *
     * It used to be a row three screens into the menu, which is the one
     * place you cannot look while looking at the mess it fixes — and it had
     * to be hunted for at the exact moment the app was least willing to be
     * navigated, because a dial with its hands on the floor is a dial you
     * cannot wind. On the glass, and only when there is something to put
     * back, it is a button that answers the question it raises.
     */
    private var reassembleButton: ImageButton? = null

    /**
     * The same toolbox, on the page the solar system has to itself.
     *
     * One per page rather than one shared: the button is found by id
     * inside the page it lives on, and the card that is nothing but sky
     * is on a different page from the clock. Planets knocked out of their
     * orbits there had nothing anywhere to pick them up with.
     */
    private var orreryToolbox: ImageButton? = null
    private var alarmSetBanner: View? = null
    private var alarmSetLabel: TextView? = null
    private var sandStartStop: Button? = null
    private var sandFreeze: Button? = null

    // Left page (C-1 calendar / S-1 stopwatch).
    private var stopwatchContainer: View? = null
    private var stopwatchClockView: ClockView? = null

    // Right page (C1 alarms / S1 countdown).
    private var alarmsContainer: View? = null
    private var countdownContainer: View? = null
    private var alarmsRecycler: RecyclerView? = null

    /** The "by time" button, shown only on a list arranged by hand. */
    private var alarmsByTime: View? = null
    private var alarmMarkersSwitch: SwitchCompat? = null
    private var alarmsEmpty: TextView? = null
    private var countdownClockView: ClockView? = null

    private var calendarContainer: View? = null
    private var weatherContainer: View? = null
    private var weatherCardView: WeatherCardView? = null
    private var hourglassContainer: View? = null

    /** The clock with no hands, on the faces that have one. */
    private var digitalView: DigitalClockView? = null
    private var sundialView: SundialView? = null
    private var hemisphereView: HemisphereView? = null

    /** The solar system that stands beside the world on a phone lying on its side — see [Desk]. */
    private var deskSkyView: ClockView? = null

    /** The month that stands beside the dial on a phone lying on its side — see [Exhibit]. */
    private var exhibitCalendarView: CalendarPageView? = null

    /** The month beside the alarms on a phone on its side — see [AlarmSplit]. */
    private var alarmsMonthView: CalendarPageView? = null
    private var orreryCardView: ClockView? = null
    private var calendarView: CalendarPageView? = null
    private var s3Sand: SandHourglassView? = null
    private var s3DurationGroup: com.google.android.material.button.MaterialButtonToggleGroup? = null
    private var updatingDurationChecks = false
    private var sandBlocked = false

    // Calendar reminders (one-shot dated alarms).
    /**
     * The one shared list, not a copy of it. See ReminderStore.
     *
     * Fetched on every read rather than held in a field, so that no order of
     * initialisation can be the wrong one. Held in a lateinit field it was:
     * the sheets are built near the top of onCreate and the field was filled
     * a hundred lines below, which crashed the app on launch and got past a
     * clean compile, 52 green tests and lint — none of which look at when a
     * field is written. The store hands back the same instance every time.
     */
    private val reminders: MutableList<Reminder> get() = ReminderStore.all(this)

    /**
     * What C0's dial is being used to set right now, if anything.
     *
     * This was eleven fields: two "being set" drafts, two parked ones, two
     * flags, a provisional id, an index and an active bit — and the last two
     * bugs both lived in the gaps between them. One of them cleared a flag
     * before the code that read it ran; the other simply had no field saying
     * "come back to the alarm sheet", so nothing did.
     *
     * They were describing one thing badly. There is only ever one job, and
     * "parked" was never a different state from "in flight" — it is the same
     * job, still waiting to be finished. Written as a closed set of four, the
     * compiler will not let a fifth kind be added without answering, at every
     * place that asks, what it should do.
     */
    private sealed interface DialJob {
        /**
         * Whether what is being wound is a length rather than a time of day.
         * Lengths take the countdown's magnets, times take the alarm's.
         */
        val isLength: Boolean

        /** One of an alarm's times of day. */
        data class AlarmTime(
            val target: Alarm,
            val draft: Alarm,
            /** Born only so the dial had a target; cancelling takes it back. */
            val isNew: Boolean,
            /** Which of the alarm's up-to-four times is being wound. */
            val timeIndex: Int
        ) : DialJob {
            override val isLength = false
        }

        /** How long the alarm's thing lasts. */
        data class AlarmLength(
            val target: Alarm,
            val draft: Alarm,
            val isNew: Boolean
        ) : DialJob {
            override val isLength = true
        }

        /** A reminder's time of day. */
        data class ReminderTime(val draft: ReminderDraft) : DialJob {
            override val isLength = false
        }

        /** How long a reminder's thing lasts. */
        data class ReminderLength(val draft: ReminderDraft) : DialJob {
            override val isLength = true
        }
    }

    private var dialJob: DialJob? = null

    /** The value the hands are showing while a job is in progress. */
    private var alarmWorkingMs = 0L

    /**
     * The hour a length is wound from, so the magnets count from there.
     * Zero for a time of day, which counts from midnight like the dial does.
     */
    private var dialMagnetOrigin = 0L

    // Stable provider instances: recreating these lambdas on every
    // applyMode() made the ClockView setter think the mode changed,
    // restarting transitions and wiping any winding in progress.
    private val stopwatchProvider: () -> Long = { stopwatchElapsed() }
    private val alarmTimeProvider: () -> Long = { alarmWorkingMs }
    /** The one shared list, not a copy of it. See [reminders] and AlarmStore. */
    private val alarms: MutableList<Alarm> get() = AlarmStore.all(this)
    private lateinit var alarmCards: AlarmCards
    private lateinit var reminderSheet: ReminderSheet
    private lateinit var alarmSheet: AlarmSheet

    private var bellsEnabled = false
    private var bellStyle = Prefs.BELL_STYLE_COUNT
    private var bellMarks = Bells.MARKS_HOUR
    private var tickingEnabled = false

    /** Whether the digits beep on the second — see [Prefs.DIGITAL_BEEP]. */
    private var beepEnabled = false

    /** Whether the flip cards are heard as they turn, and how loud — see [Prefs.FLIP_SOUND]. */
    private var flipEnabled = true
    private var flipPosition = Ticker.FLIP_DEFAULT
    private var countdownPersistent = true

    private var lastHandledMinute = -1L

    // Chronograph state (elapsedRealtime-based, immune to time-speed games).
    /**
     * Which row of cards is showing. Was a two-valued Mode — clock or
     * chronograph — which is a fair description of two rows of three and
     * no description at all of a centre with cards above and below it.
     */
    private var row = Cards.HOME.row

    /**
     * Which kind of clock this is, read once when the screen is built.
     *
     * Held rather than looked up because it decides how the screen is put
     * together — which cards exist, what the middle one draws — and a
     * question asked while the answer is changing underneath gets two
     * different replies in one frame. Changing it in the settings rebuilds
     * the screen; see [onResume].
     */
    private var face = Face.ANALOG

    /**
     * The face a widget asked for, for this visit only.
     *
     * Null the rest of the time, which is every other way into this app.
     * It is not written to the settings and it does not survive being
     * left: see [EXTRA_SHOW_FACE].
     */
    private var borrowedFace: Face? = null

    /**
     * Whether the visit a widget asked for is over.
     *
     * A borrowed face used to be kept for as long as this screen lived,
     * which on a phone that never closes its clock is for ever: the app
     * went on wearing the globe a widget had asked for on Monday, and the
     * settings — which are about the face that is stored, and say so —
     * could not change it, because a lent face is not compared with the
     * stored one. Two things end a visit now. Picking a face in the
     * settings, even the one already stored, because an answer given
     * there is an answer; and leaving the app, after which coming back in
     * by anything but that widget is not that visit any more.
     *
     * Written down — see [Prefs.VISIT_OVER] — because the request that
     * began the visit outlives it: a rebuilt screen is handed the same
     * request again, and so is one the system brings back after throwing
     * the whole app away, which it does to a clock in the background most
     * days.
     */
    private var visitOver: Boolean
        get() = prefs.getBoolean(Prefs.VISIT_OVER, false)
        set(value) = prefs.edit().putBoolean(Prefs.VISIT_OVER, value).apply()

    /** Whether the app has been left since the face was borrowed. */
    private var leftWhileBorrowed = false

    /** Whether this screen is between its onStart and its onStop. */
    private var started = false

    /** True from stepping into our own settings until coming back out of them. */
    private var inOwnSettings = false

    /**
     * When this instance asked to be thrown away and built again, by the
     * uptime clock; nought if it has not.
     */
    private var rebuildAskedAt = 0L

    private val rebuilding: Boolean
        get() = rebuildAskedAt != 0L

    /**
     * Whether this instance was built behind another screen.
     *
     * A screen rebuilt while it is not the one in front is still walked
     * through onResume and onPause on its way back to being stopped — that
     * is how the system puts a new instance where a stopped one was — and
     * neither of those is somebody looking at it. So it does none of what
     * arriving in front does (the ticking, the sensors, the countdown's
     * notice, the questions it asks) until it is really restarted.
     */
    private var behind = false

    /** The card on screen: the row says which of the page's cards it is. */
    private fun current(): Card? = Cards.on(Cards.pageAt(pager.currentItem, face), row, face)
    /**
     * The two chronographs, as arithmetic rather than as seven loose
     * fields and a line of it repeated wherever a number was wanted.
     *
     * The properties below are the same names the rest of this screen has
     * always used, pointing at the objects instead of at fields of their
     * own — so the seventy-odd places that read them did not have to be
     * rewritten to move the logic out. What moved is the part worth
     * testing: what a running total is, what stopping banks, and what a
     * countdown with nothing left does when you press start.
     */
    private val stopwatch = Chronograph { SystemClock.elapsedRealtime() }
    private val countdown = Countdown({ SystemClock.elapsedRealtime() }, DEFAULT_COUNTDOWN_MS)

    /**
     * The length the countdown last had on it, for the crown to give back.
     *
     * The exact counterpart of [lastRunMs] on the stopwatch, and for the
     * same reason: a dial reading zero has been either never used or
     * cleared, and only one of those is worth offering to undo.
     *
     * It was a small class holding *two* lengths, which the reset pusher
     * swapped between — three minutes for the tea, five for the eggs. That
     * only made sense while reset meant "again"; with reset meaning
     * "clear", there is one length worth remembering and it is the one that
     * was just cleared.
     */
    private var lastCountdownMs = 0L

    /**
     * Whether the crown has been asked for the time elapsed.
     *
     * Off to begin with: the countdown's own question is how long is left,
     * and a second number under it is a second question that has to be
     * asked for.
     */
    private var countdownElapsedShown = false

    private var stopwatchAccumMs by stopwatch::accumMs
    private var stopwatchStartedAt by stopwatch::startedAt
    private val stopwatchRunning get() = stopwatch.running
    private var countdownRemainingMs by countdown::remainingMs
    private var countdownEndsAt by countdown::endsAt
    private val countdownRunning get() = countdown.running
    private var countdownTotalMs by countdown::totalMs

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private var locationAskedThisRun = false

    /** True while a one-shot location request is still out. */
    private var locationFixPending = false
    /**
     * Location, coarse or precise as the owner chooses: precise is asked
     * for beside coarse and never needed — see [Residence] for what it
     * adds.
     */
    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted.values.any { it }) applyPreferences()
        }

    private val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
    )

    /** Whether the calendar has been asked about since the app opened. */
    private var agendaAskedThisRun = false

    /**
     * The one permission this app asks for that is about somebody's life
     * rather than about the clock — see [AgendaStore].
     *
     * Refusing it leaves the switch on and the diary empty, which is the
     * honest state: the owner said yes to the feature and no to the
     * permission, and quietly turning the switch back off would be the app
     * arguing with them.
     */
    private val calendarPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) applyPreferences()
        }

    /** Alarm whose custom sound file is being picked, while SAF is open. */
    private var soundPickTarget: Alarm? = null

    /** Refreshes the open edit sheet once the picker returns. */
    private var soundPickCallback: (() -> Unit)? = null
    /**
     * The phone's own sounds, chosen from the system's own list.
     *
     * Not through the document picker: these are not files on a disk
     * anybody can browse to, they are whatever this phone shipped with,
     * and the system is the only thing that can enumerate them. It also
     * previews each one as you move down the list, which is the whole
     * reason to use it rather than build a list of our own.
     */
    private val ringtonePickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val alarm = soundPickTarget
            val done = soundPickCallback
            soundPickTarget = null
            soundPickCallback = null
            if (alarm != null) {
                val uri = result.data?.getParcelableExtra<android.net.Uri>(
                    android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI
                )
                if (uri != null) {
                    alarm.sound = Prefs.ALARM_SOUND_SYSTEM
                    alarm.soundUri = uri.toString()
                } else if (alarm.soundUri.isBlank()) {
                    // Backed out with nothing chosen and nothing to fall
                    // back on: the bells, rather than an alarm that has a
                    // voice named and no sound behind it.
                    alarm.sound = Prefs.ALARM_SOUND_BELLS
                }
                if (done != null) done() else persistAlarms()
            }
        }

    private val soundPickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val alarm = soundPickTarget
            val done = soundPickCallback
            soundPickTarget = null
            soundPickCallback = null
            if (alarm != null) {
                if (uri != null) {
                    try {
                        contentResolver.takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (e: SecurityException) {
                        // Not persistable; the URI may still work until reboot.
                    }
                    alarm.sound = Prefs.ALARM_SOUND_CUSTOM
                    alarm.soundUri = uri.toString()
                } else if (alarm.soundUri.isBlank()) {
                    // Picker dismissed with nothing chosen: back to bells.
                    alarm.sound = Prefs.ALARM_SOUND_BELLS
                }
                if (done != null) done() else persistAlarms()
            }
        }

    /**
     * Whether the night mode is keeping the house quiet now: the ticking
     * turned down and the bells held — see [Prefs.NIGHT_DIM].
     */
    private var appliedNightDim = false

    /**
     * Whether the screen is wearing the night now, dimmed: the night
     * mode's night, or the one the dial's luminous paint brings with it —
     * see [paintWanted]. The paint brings the dark and not the quiet.
     */
    private var appliedNightLook = false

    /** Whether the dial wears its luminous paint: switched on, on the face that has it — see [Lume]. */
    private fun paintWanted(): Boolean = FaceOptions.shows(face, Prefs.LUME) && prefs.getBoolean(Prefs.LUME, false)

    /** Whether the paint was on when the preferences were last applied; null before the first time. */
    private var paintWas: Boolean? = null

    /** When the dial began showing its night to someone who had just put the paint on by day, by the phone's clock; and until when, by uptime. */
    private var paintShownFrom = 0L
    private var paintShownUntil = 0L

    private fun paintShowing(): Boolean = SystemClock.uptimeMillis() < paintShownUntil

    /**
     * "Acabo de probar ambas activadas, tampoco aparecen las marcas
     * luminiscentes" — at a quarter to nine in the evening, before the
     * night's hours, when the paint had nothing to glow in, and an option
     * that does nothing when it is switched on looks like one that does
     * not work. So the paint put on outside the night is shown: the next
     * time the dial is looked at, it has its night for [PAINT_SHOWN_MS],
     * the paint just charged, and goes back to its day.
     */
    private fun showPaintIfPutOnByDay(paint: Boolean, night: Boolean) {
        if (paintWas == false && paint && !night) {
            paintShownFrom = TimeKeeper.nowMs()
            paintShownUntil = SystemClock.uptimeMillis() + PAINT_SHOWN_MS
        }
        if (!paint) paintShownUntil = 0L
        paintWas = paint
    }

    /** The night the screen should be wearing now, and the quiet the house should have: what [appliedNightLook] and [appliedNightDim] are kept to. */
    private fun nightWanted(): Pair<Boolean, Boolean> {
        val night = isNightNow()
        val quiet = prefs.getBoolean(Prefs.NIGHT_DIM, false) && night
        return (quiet || (paintWanted() && (night || paintShowing()))) to quiet
    }

    /** Last seen uiMode, to recreate on system light/dark changes. */
    private var lastUiMode = 0

    /** True while stepping into our own settings screen. */
    private var openingSettings = false

    // ------------------------------------------------- hourglass flip (S3)

    /**
     * Turning the phone upside down turns the hourglass over: the sand that
     * already fell becomes the sand still to fall — remaining and elapsed
     * swap, exactly like flipping a real hourglass mid-run.
     */
    private var sensorManager: SensorManager? = null
    private var deviceInverted = false

    /** When the phone last came to be upside down, or zero if it is not. */
    private var invertedSince = 0L

    /** Whether this stretch of being upside down has already turned it. */
    private var glassTurned = false
    private var flipLowPassX = 0f
    private var flipLowPassY = 9.81f

    /** Where the smoothed gravity was when the phone last settled — see [Residence.moved]. */
    private var stillX = 0f
    private var stillY = 9.81f
    private var lastBubbleJoltAt = 0L
    private val flipListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val devX = event.values[0] - flipLowPassX
            val devY = event.values[1] - flipLowPassY
            flipLowPassX = flipLowPassX * 0.8f + event.values[0] * 0.2f
            flipLowPassY = flipLowPassY * 0.8f + event.values[1] * 0.2f
            // Lying still, for [Residence]: the gravity it feels, smoothed,
            // has not leant more than a degree or two since it settled.
            if (hypot(flipLowPassX - stillX, flipLowPassY - stillY) > STILL_DRIFT) {
                stillX = flipLowPassX
                stillY = flipLowPassY
                Residence.moved(SystemClock.elapsedRealtime())
            }
            // Free bubbles take any knock, not just the hand-shedding ones:
            // they get shoved in the direction the phone was struck — on the
            // screen, whichever way its picture is turned.
            val jolt = hypot(devX, devY)
            val now = SystemClock.uptimeMillis()
            if (jolt > 3.5f && now - lastBubbleJoltAt > 120L) {
                lastBubbleJoltAt = now
                val rotation = screenRotation()
                worldBubbles.jolt(ScreenAxes.right(rotation, devX, devY), ScreenAxes.up(rotation, devX, devY))
            }
            val nowInverted = when {
                flipLowPassY < -6f -> true
                flipLowPassY > 6f -> false
                else -> deviceInverted
            }
            if (nowInverted != deviceInverted) {
                deviceInverted = nowInverted
                invertedSince = if (nowInverted) now else 0L
                if (!nowInverted) glassTurned = false
            }
            // Turned only once it has been held there — see [Hourglass].
            // Acting the instant the phone passed upside down is what let a
            // pocket finish a three-minute countdown.
            if (deviceInverted && !glassTurned &&
                Hourglass.turns(current(), countdownRunning, now - invertedSince)
            ) {
                glassTurned = true
                onDeviceFlipped()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Gravity in view coordinates (unit-ish), for the bubbles' buoyancy:
     * the phone's smoothed reading, as the screen's right and down — see
     * [ScreenAxes]. Whether it is upside down, for the hourglass, stays
     * the phone's own.
     */
    private fun viewGravityX(): Float = -ScreenAxes.right(screenRotation(), flipLowPassX, flipLowPassY) / 9.81f
    private fun viewGravityY(): Float = ScreenAxes.up(screenRotation(), flipLowPassX, flipLowPassY) / 9.81f

    /** Which way the picture is turned on the screen. */
    private fun screenRotation(): Int = ScreenAxes.rotationOf(window.decorView)

    /** For the tests: the gravity the bubbles feel, along the screen's right and down. */
    internal fun bubbleGravityForTest(): FloatArray = floatArrayOf(viewGravityX(), viewGravityY())

    private fun onDeviceFlipped() {
        // The sand view needs no rotation: its grains obey real gravity, so
        // the pile is already physically where a flipped hourglass has it.
        // Only the clock swaps: fallen sand becomes sand still to fall.
        if (countdownTotalMs <= 0L) return
        val newRemaining = Hourglass.turned(countdownTotalMs, countdownRemaining())
        countdownEndsAt = SystemClock.elapsedRealtime() + newRemaining
        chimePlayer.playTick()
        updateCountdownUi()
    }

    // ------------------------------------------------------------ ticking

    /**
     * The second hand's tick, on a thread of its own.
     *
     * It used to ride the same handler as everything else that happens
     * once a second, which is the same thread that draws the dial — and the
     * dial is not cheap: eight planets, a physics step for whatever is
     * lying in the case, a layer of transparency or two. A frame that ran
     * long pushed the tick along with it, so ticks came late and sometimes
     * two seconds apart. On a clock that is the one fault nobody can be
     * talked out of hearing.
     *
     * So the timing lives here, where nothing draws. The thread reads one
     * volatile flag and plays one sound; every decision about *whether* to
     * tick is still made on the main thread, once a second, and left in
     * [ticksWanted] for it to find.
     */
    private var tickThread: android.os.HandlerThread? = null
    private var tickHandler: android.os.Handler? = null

    @Volatile
    private var ticksWanted = false

    /**
     * And whether the digits' beep is, which rides the same beat.
     *
     * Never both: one is the sound of a second hand and the other of a
     * face that has none, and which face this is was settled when the
     * screen was built.
     */
    @Volatile
    private var beepsWanted = false

    /** The beat's fixed point, and how many have gone since. */
    private var tickAnchorUptime = 0L
    private var tickBeats = 0L

    /** What the beat has been doing — see [Ticker.Record]. */
    internal val tickRecord = Ticker.Record()

    /**
     * How loud this dial's tick should be at this moment.
     *
     * Only the seconds tick asks: the pushers and the crown are sounds you
     * caused, and a click you asked for and cannot hear is a broken button.
     * The tick is the one the room hears whether or not anybody touched
     * anything, and the room at two in the morning is a different room.
     */
    private fun tickLevel(): Float = Ticker.volume(tickPosition, appliedNightDim)

    /** And the digits' beep, by its own slider. */
    private fun beepLevel(): Float = Ticker.volume(beepPosition, appliedNightDim)

    /** Where the two sliders stand — see [Prefs.TICK_VOLUME] and [Prefs.BEEP_VOLUME]. */
    @Volatile
    private var tickPosition = Ticker.TICK_DEFAULT

    @Volatile
    private var beepPosition = Ticker.BEEP_DEFAULT

    /** Once every how many seconds the digits beep, and whether twice — see [Ticker.beepsAt]. */
    @Volatile
    private var beepEvery = 1

    @Volatile
    private var beepTwice = false

    /** The second note of a double beep, a moment after the first. */
    private val secondBeep = Runnable { chimePlayer.playBeep(beepLevel() * Ticker.TWICE_LEVEL) }

    private val tickBeat = object : Runnable {
        override fun run() {
            val due = Ticker.beatAt(tickAnchorUptime, tickBeats)
            val lag = SystemClock.uptimeMillis() - due
            // On the clock the second hand keeps, not the wall clock. They
            // are the same number until solar time is switched on, and then
            // they are minutes apart — so the tick would sound at one
            // instant and the hand step at another.
            val now = TimeKeeper.nowMs()
            val tick = ticksWanted
            if (tick || beepsWanted) {
                if (!Ticker.onTime(now)) {
                    tickRecord.missedIt()
                    // Turned down for the night with everything else on
                    // this dial. Only the seconds tick: the pushers and the
                    // crown are things you did, and a click you asked for
                    // that you cannot hear is a broken button.
                } else if (!tick && !Ticker.beepsAt(now, beepEvery)) {
                    // A second the beep was told to leave quiet.
                } else {
                    // The second note of two is asked for with the first,
                    // whatever became of the first: it is part of the same
                    // beat, and has its own say with the sound pool.
                    if (!tick && beepTwice) {
                        tickHandler?.postDelayed(secondBeep, Ticker.TWICE_AFTER_MS)
                    }
                    if (if (tick) chimePlayer.playTick(tickLevel()) else chimePlayer.playBeep(beepLevel())) {
                        tickRecord.sounded(lag)
                    } else {
                        tickRecord.refusedIt()
                    }
                }
            }
            tickBeats++
            // Laid out in advance and posted at an absolute time, so a
            // callback that arrives late does not push the next one late as
            // well. Only a real parting of the ways between uptime and the
            // wall clock re-lays the beat.
            if (Ticker.needsResync(now)) {
                layTheBeat()
            } else {
                tickHandler?.postAtTime(this, Ticker.beatAt(tickAnchorUptime, tickBeats))
            }
        }
    }

    /** Puts the anchor on the next whole second and counts from there. */
    private fun layTheBeat() {
        lastTickRecord = tickRecord
        val handler = tickHandler ?: return
        handler.removeCallbacks(tickBeat)
        tickAnchorUptime = SystemClock.uptimeMillis() + Ticker.delayToNext(TimeKeeper.nowMs())
        tickBeats = 0
        handler.postAtTime(tickBeat, Ticker.beatAt(tickAnchorUptime, 0))
    }

    private fun startTicking() {
        if (tickThread != null) return
        val thread = android.os.HandlerThread("ticks", android.os.Process.THREAD_PRIORITY_AUDIO)
        thread.start()
        tickThread = thread
        tickHandler = android.os.Handler(thread.looper)
        layTheBeat()
    }

    private fun stopTicking() {
        tickHandler?.removeCallbacks(tickBeat)
        tickHandler = null
        tickThread?.quitSafely()
        tickThread = null
    }

    /**
     * The flip cards that have begun to turn, heard: on the face made of
     * digits while it is the card on the glass, as the beep is — the cards
     * of an alarm being set turning under the alarms' list are not the
     * clock's — and as much quieter at night as everything else the clock
     * makes by itself.
     */
    private fun cardsTurned(turns: List<FlipSound.Turn>) {
        if (!flipEnabled || face != Face.DIGITAL || current() != Card.CLOCK) return
        chimePlayer.playFlips(turns, Ticker.volume(flipPosition, appliedNightDim))
    }

    /** For the tests: how many times the cards have been played, and how loud the last time. */
    internal fun flipsAskedForTest(): Int = chimePlayer.flipsAsked

    internal fun flipLevelAskedForTest(): Float = chimePlayer.flipLevelAsked

    /** For the tests: whether the tick would sound on this second. */
    internal fun ticksWantedForTest(): Boolean = ticksWanted

    /** And whether the digits' beep would. */
    internal fun beepsWantedForTest(): Boolean = beepsWanted

    /** For the tests: how many ticks and how many beeps this screen has asked for. */
    internal fun soundsAskedForTest(): Pair<Int, Int> = chimePlayer.ticksAsked to chimePlayer.beepsAsked



    /** Runs on (approximately) every second boundary, so ticks stay in step. */
    private val soundLoop = object : Runnable {
        override fun run() {
            val cv = clockView
            // A tick is the sound of a second going past, and one face
            // has nothing that counts them. The dial it borrows for the
            // chronographs' styling is still alive and detached, so this
            // went on ticking behind a shadow on a plate.
            // Only a mechanism ticks. It used to be anything that
            // counted seconds, which had a screenful of digits and a
            // turning planet ticking like an escapement.
            ticksWanted = tickingEnabled && face.hands &&
                row == Row.MIDDLE && cv != null &&
                !cv.isSecondHandGrabbed() && !cv.isSecondHandFallen() &&
                // A dial showing the planets is not showing a second hand,
                // so there is nothing for a tick to be the sound of.
                !cv.orreryShowing()
            // The digits' beep, where the dial has its tick: only on the
            // face made of digits and only while that face is the card on
            // the glass. Setting an alarm to a beep a second is a metronome
            // nobody asked for.
            beepsWanted = beepEnabled && face == Face.DIGITAL && current() == Card.CLOCK
            if (countdownRunning && countdownRemaining() == 0L) {
                countdown.reset()
                CountdownService.clearPublished(this@MainActivity)
                updateCountdownUi()
                if (countdownPersistent) {
                    // Ring until validated. Handed over exactly as
                    // CountdownService does it when the app is closed — this
                    // used to be a second, slightly different copy of that
                    // code, and the difference was the whole bug: it never
                    // said the ring came from a timer, so the ring screen
                    // wore a bell, and it opened that screen itself on top of
                    // the one the service's own notification was already
                    // asking for. One handover, one screen.
                    ContextCompat.startForegroundService(
                        this@MainActivity,
                        Intent(this@MainActivity, AlarmService::class.java)
                            .putExtra(
                                AlarmScheduler.EXTRA_LABEL,
                                getString(R.string.countdown_finished)
                            )
                            .putExtra(AlarmScheduler.EXTRA_FROM_TIMER, true)
                    )
                } else {
                    // Quick, bright quarter-chimes: clearly a timer, not an hour.
                    chimePlayer.playQuarters()
                }
            }

            val minute = TimeKeeper.nowMs() / 60000L
            if (minute != lastHandledMinute) {
                lastHandledMinute = minute
                onMinuteBoundary()
                askAgainForWhatIsOld()
            }

            // Physical time: while the sand can't reach the neck (phone flat
            // or on its side) the countdown refuses to advance.
            if (sandBlocked && countdownRunning && current() == Card.REVERSE) {
                countdownEndsAt += 1000L
            }

            if (countdownRunning) {
                HourglassWidgetProvider.push(this@MainActivity, countdownRemaining(), countdownTotalMs)
            }
            s3Sand?.setTime(countdownTotalMs, countdownRemaining())

            // Night falls (or lifts) while the app is open, or the paint's
            // night shown by day is over: re-dress the dial.
            if (nightWanted() != (appliedNightLook to appliedNightDim)) applyPreferences()

            showReassembleIfNeeded()

            // "in 7 h 20 min" is only true for a minute at a time.
            val minuteNow = System.currentTimeMillis() / 60_000L
            if (minuteNow != lastCountdownMinute) {
                lastCountdownMinute = minuteNow
                updateAlarmCountdowns()
            }

            handler.postDelayed(this, 1000L - (System.currentTimeMillis() % 1000L))
        }
    }

    private var lastCountdownMinute = 0L

    /** The page's own colour, before the night has anything to say about it. */
    private var surroundColour = 0

    /**
     * Turns the page the dial sits on down with the dial.
     *
     * Night mode dropped the clock to thirty per cent and left everything
     * around it alone. In dark mode nobody noticed, because the page was
     * already dark; in light mode it was a dimmed clock in the middle of a
     * lit sheet of paper, and the sheet is most of the screen.
     */
    private fun paintSurround() {
        if (surroundColour == 0) return
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                if (appliedNightLook) ClockThemes.dimColour(surroundColour) else surroundColour
            )
        )
    }

    /** For the tests: the ground the pages lie on. */
    internal fun pageGroundForTest(): Int = (pages.firstOrNull()?.background as? android.graphics.drawable.ColorDrawable)?.color ?: 0

    /** For the tests: the colour behind everything. */
    internal fun surroundColourForTest(): Int =
        (window.decorView.background as? android.graphics.drawable.ColorDrawable)?.color ?: 0

    /**
     * Retimes the cards in place. Rebinding the whole list every minute would
     * be a lot of work to change eight characters, and would set every face
     * winding again.
     */
    private fun updateAlarmCountdowns() {
        alarmCards.retimeVisible(alarmsRecycler ?: return)
    }

    /**
     * Holds the screen on where it earns it, and lets it sleep everywhere
     * else.
     *
     * The clock is a bedside clock: a face that goes black after thirty
     * seconds is not one. A running stopwatch or countdown has the same
     * claim — you are watching it. The calendar, the alarm list and an idle
     * chronograph have none, and the flag was set once in onCreate and
     * never cleared, so the whole app kept the screen burning whatever was
     * on it.
     */
    private fun keepScreenAwake() {
        if (!this::pager.isInitialized) return
        val card = current()
        // Walking away from the clock puts the sky away with it — but not
        // until the clock has finished walking away. The cards dissolve into
        // one another and this one is in the picture the whole time, so
        // closing the sky at the top of the move put the hands back on a
        // dial still being looked at: a solar system, a flash of clock, and
        // then the chronograph. The sky leaves with the card now.
        if (card != Card.CLOCK) clockView?.leaveOrrery(CARD_FADE_MS.toLong())
        // And a knock only reaches the card being looked at.
        //
        // Two things were wrong at once. The dial listened to the
        // accelerometer for as long as it was attached, which is for as
        // long as the app exists — so a phone knocked in a pocket, or set
        // down hard with the screen off, was opened later to find the
        // hands on the floor and nothing to explain it. And every dial in
        // the app listened at once, including the ones on cards nobody
        // was looking at.
        //
        // A knock now has to land somewhere it means something: the clock
        // itself, or the card that is nothing but sky, both of them in
        // front of you. See [ClockView.onWindowVisibilityChanged] for the
        // other half, which is the window rather than the card.
        val knockable = prefs.getBoolean(Prefs.SHAKE_DROP, true)
        clockView?.shakeDropEnabled = knockable && card == Card.CLOCK
        orreryCardView?.shakeDropEnabled = knockable && card == Card.CALENDAR
        val awake = card == Card.CLOCK ||
            (card == Card.STOPWATCH && stopwatchRunning) ||
            ((card == Card.REVERSE || card == Card.HOURGLASS) && countdownRunning)
        if (awake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // ------------------------------------------------- the bedside table

    /**
     * Whether this screen is the bedside clock — see [Nightstand]: brought
     * up by the watch when the phone went on its charger, shown over the
     * lock, on its side, and lit until the charger comes out or somebody
     * leaves it.
     */
    internal var nightstand = false
        private set

    /** What hears the charger come out while it is one — see [leaveNightstand]. */
    private var unplugged: android.content.BroadcastReceiver? = null

    /**
     * Becomes the bedside clock: shown over the lock and turning the
     * screen on, on its side whichever way the phone lies — see
     * [orientationWanted], which the cards ask as they are laid out — and
     * listening for the charger to come out. [arrived] when the watch
     * asked for it, rather than a screen being built again as one: that
     * is noted, so that the settings can say it came.
     */
    private fun enterNightstand(arrived: Boolean) {
        nightstand = true
        overTheLock(true)
        if (unplugged == null) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: android.content.Context, intent: Intent) {
                    leaveNightstand()
                    // The look the next glance would have had: armed for
                    // the next time on the charger — or not, by day.
                    Nightstand.look(this@MainActivity)
                }
            }
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                receiver,
                android.content.IntentFilter(Intent.ACTION_POWER_DISCONNECTED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
            unplugged = receiver
        }
        if (arrived) Nightstand.cameUp(this)
        keepScreenAwake()
    }

    /**
     * Stops being the bedside clock: behind the lock again, standing as
     * the phone stands, and sleeping when the phone says. The request is
     * forgotten with it, so that a screen built again later — for the
     * morning's colours — is not the bedside clock all over again.
     */
    private fun leaveNightstand() {
        if (!nightstand) return
        nightstand = false
        intent?.removeExtra(EXTRA_NIGHTSTAND)
        overTheLock(false)
        unplugged?.let {
            try {
                unregisterReceiver(it)
            } catch (e: IllegalArgumentException) {
                // Already let go of.
            }
        }
        unplugged = null
        requestedOrientation = orientationWanted()
        keepScreenAwake()
    }

    private fun overTheLock(on: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(on)
            setTurnScreenOn(on)
        } else {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (on) window.addFlags(flags) else window.clearFlags(flags)
        }
    }

    /**
     * Which way the screen stands: on its side, for the bedside clock —
     * either side, by the phone's own sense of which way is down, and
     * whether or not its owner locked the rotation, so that a phone flat
     * on a table is on its side too; upright, for the watches — see
     * [applyRow] — and for the cards that have nothing to be on their
     * side, see [OnItsSide.upright]; otherwise as the phone is held.
     */
    private fun orientationWanted(): Int = when {
        nightstand -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        row == Row.BOTTOM -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        this::pager.isInitialized && OnItsSide.upright(face, showingCard()) ->
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    /**
     * Whether the phone is locked with a lock that keeps other people out:
     * then the bedside clock over it is there to be looked at, and
     * anything more — an alarm switched off, the month, the diary — asks
     * for the phone to be unlocked first.
     */
    private fun lockedAway(): Boolean {
        val keyguard = getSystemService(android.app.KeyguardManager::class.java) ?: return false
        return keyguard.isKeyguardLocked && keyguard.isKeyguardSecure
    }

    /**
     * A touch on the bedside clock over a locked phone asks for the phone
     * to be unlocked, and goes no further. Its first finger is enough to
     * stop: the rest of a touch whose start nothing took — the moves, the
     * lift, a second finger — is kept by the window's own frame and
     * reaches nothing inside it. Unlocked, it is the clock's as ever.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (nightstand && ev.actionMasked == MotionEvent.ACTION_DOWN && lockedAway()) {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                getSystemService(android.app.KeyguardManager::class.java)
                    ?.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {})
            }
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_NIGHTSTAND, nightstand)
    }

    // ------------------------------------------------- the bedside clock

    /**
     * Whether the card's furniture is out of the way right now.
     *
     * Kept rather than read off the views, because the buttons come and go
     * for other reasons too — the toolbox only exists when there is a mess
     * to tidy, the hourglass button only on a face that has one — and
     * "put them back" has to mean "put back whatever was there", not "show
     * all five".
     */
    private var bedside = false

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
    private fun turnTo() {
        val card = showingCard()
        if (Bedside.landscape(pager.width, pager.height)) {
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

    /** Where the stage stands, turned over from the card it was — see [OnItsSide.stand]. */
    private fun standTurnedTo(): Int =
        OnItsSide.stand(face, turnedFrom, prefs.getInt(Prefs.EXHIBIT_STAND, Stage.DIAL)).coerceIn(0, Stage.last(face))

    /** Set while a tap beside the world's desk has brought its buttons back for a few seconds — see [Desk]. */
    private var chromeShownAt = 0L

    private val hideChromeAgain = Runnable { applyBedside() }

    /**
     * Puts the card away, or brings it back.
     *
     * Called from everywhere the answer can change — the page moving, the
     * phone turning over, coming back from the settings — because every
     * one of those is a way to arrive in landscape on the clock and none
     * of them is the others.
     */
    private fun applyBedside() {
        if (!this::pager.isInitialized) return
        turnTo()
        applyDesk()
        applyExhibit()
        applyWall()
        applyAlarmSplit()
        if (!face.bedside) return
        // On its side it is put up to be looked at, and nothing on it
        // brings the card's furniture back: "si hago tap una vez sale del
        // modo expo, me figuran las barras … el engranaje de opciones y
        // los cronómetros, esto no debería pasar". A tap that did was a
        // tap that left the stage; the way back to the buttons is to
        // stand the phone up.
        val want = Bedside.wanted(
            face, showingCard(), Bedside.landscape(pager.width, pager.height)
        )
        bedside = want
        // The digits grow into the screen; the dial is as big as its
        // shorter side already, once the bars are out of it.
        digitalView?.fullScreen = want
        val furniture = if (want) View.GONE else View.VISIBLE
        settingsButton?.visibility = furniture
        homeButtonRow?.visibility = furniture
        // The toolbox is not simply the opposite: it is only ever there
        // when something has been knocked apart, so hiding it is safe and
        // showing it is not.
        if (want) reassembleButton?.visibility = View.GONE else showReassembleIfNeeded()
        SystemChrome.bars(this, hidden = want)
    }

    /** Whether the world and the solar system are standing side by side — see [Desk]. */
    private var desk = false

    /** How far the world was opened out before they were, to be put back after. */
    private var zoomBeforeDesk = Hemisphere.ZOOM_MIN

    /**
     * Stands the solar system beside the world, or takes it away again.
     *
     * The world to the left half of the screen and the sky to the
     * right, and one size for the two: the world's, which a pinch on
     * either of them sets, between the size it has with its ring of
     * hours round it and the largest the sky beside it can be drawn.
     * The card's buttons go, as they do from the clock that takes the
     * screen, and a tap beside the world brings them back for a moment.
     */
    private fun applyDesk() {
        val world = hemisphereView ?: return
        val sky = deskSkyView ?: return
        val standing = Desk.wanted(face, showingCard(), Bedside.landscape(pager.width, pager.height))
        if (standing && (!desk || world.layoutParams !is HalvesLayout.Half)) {
            if (!desk) zoomBeforeDesk = world.zoom
            // The sky on the left and the world on the right, as the two
            // stand in the list of clocks to choose from: asked for from
            // a phone, so that the desk is not the menu the wrong way round.
            // Halves of the screen as wide as it is — see [HalvesLayout].
            world.layoutParams = HalvesLayout.Half(android.view.Gravity.END)
            sky.layoutParams = HalvesLayout.Half(android.view.Gravity.START)
            sky.visibility = View.VISIBLE
            // Its size is the desk's: it does not come in by itself.
            world.entersOpened = false
            // As small as the sky beside it has to be for its date, ring of
            // hours or none — see [Desk.WORLD_LEAST].
            world.bareShare = Desk.WORLD_LEAST
            // Its ring of hours goes as the two are made large and comes
            // back as they are made small — see [Desk.dated] — and the
            // sky's date with it.
            world.onZoomed = { sizeTheDesk(world.worldShare()) }
            // A pinch on the sky is the same pinch: so much larger, of
            // the size the two of them are — until they are as large as
            // they go, when opening it further pushes the solar system
            // out to the year's calendar, as on its own card; and closing
            // it brings the solar system back before it makes the two
            // smaller.
            sky.onPinched = { by ->
                if (sky.orreryZoomed() || (by > 1f && world.zoom >= world.zoomMost)) {
                    false
                } else {
                    sizeTheDesk(world.worldShare() * by)
                    true
                }
            }
            world.onMarginTapped = { revealChrome() }
            desk = true
            fitTheDesk()
        } else if (!standing && desk) {
            desk = false
            world.layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            sky.visibility = View.GONE
            world.entersOpened = true
            world.onZoomed = null
            world.onMarginTapped = null
            sky.onPinched = null
            world.bareShare = Hemisphere.WORLD_BARE
            world.zoomMost = Hemisphere.ZOOM_MAX
            world.zoom = zoomBeforeDesk
            settingsButton?.visibility = View.VISIBLE
            homeButtonRow?.visibility = View.VISIBLE
            SystemChrome.bars(this, hidden = false)
        }
        // No way from the desk to the month or the alarms: asked for from
        // a phone. Neither button among the ones a tap brings back, and no
        // swiping across to them — the two are a desk, not a card in a
        // row, and the solar system the month was is already beside the
        // world. Upright, both come back.
        homeButtonRow?.let { buttons ->
            for ((card, button) in doorsFrom(buttons)) {
                if (card == Card.CALENDAR || card == Card.ALARM) {
                    button?.visibility = if (standing || card !in face.cards) View.GONE else View.VISIBLE
                }
            }
        }
        pager.isUserInputEnabled = swipes()
        if (!standing) return
        val bare = !chromeIsBeingShown()
        settingsButton?.visibility = if (bare) View.GONE else View.VISIBLE
        homeButtonRow?.visibility = if (bare) View.GONE else View.VISIBLE
        SystemChrome.bars(this, hidden = bare)
    }

    /**
     * Opens the world out to [share] of the shorter side of its half, or
     * as near as it may come, and makes the sky beside it the same size,
     * its date there as far as the world's ring is; and writes it down,
     * unless it is only being put where it was written.
     */
    private fun sizeTheDesk(share: Float, keep: Boolean = true) {
        val world = hemisphereView ?: return
        val sky = deskSkyView ?: return
        world.zoom = world.zoomFor(if (share.isFinite()) share else 0f)
        sky.dialScale = Desk.skyScale(world.worldShare())
        sky.dateShare = Desk.dated(world.zoom)
        if (keep) prefs.edit().putFloat(Prefs.DESK_SHARE, world.worldShare()).apply()
    }

    /**
     * The two as large as they were left: when they come, and when what
     * stands round the world is changed — its ring, the moon, the side it
     * is looked at from — since how large it is drawn hangs on that, and
     * the sky beside it does not know.
     */
    private fun fitTheDesk() {
        hemisphereView?.let { it.zoomMost = it.zoomFor(Desk.WORLD_MOST) }
        sizeTheDesk(Desk.keptShare(prefs), keep = false)
    }

    /** For the tests: the desk made [share] of its half, as a pinch would. */
    internal fun sizeTheDeskForTest(share: Float) = sizeTheDesk(share)

    /** Whether the month and the sundial on its wall stand side by side — see [Wall]. */
    private var wall = false

    /**
     * Hangs the sundial on the wall with the month beside it, or takes the
     * two down again.
     *
     * The month on the left half of the screen and the dial on the right,
     * as the cards lie, and the dial the one cut for a wall. Nothing to
     * swipe and nothing to pinch: the pager's swipe goes, and the month's
     * own — see [CalendarPageView.still]. The card's buttons and the
     * system's bars go as they do from the dial's stage, and as there, a
     * tap brings nothing back: the way back to them is to stand the phone
     * up. At night it is dressed for the dark, as the stage is.
     */
    private fun applyWall() {
        val dial = sundialView ?: return
        val month = exhibitCalendarView ?: return
        val standing = Wall.wanted(face, showingCard(), Bedside.landscape(pager.width, pager.height))
        if (standing != wall) {
            wall = standing
            if (standing) {
                // Halves of the screen as wide as it is — see [HalvesLayout].
                dial.layoutParams = HalvesLayout.Half(android.view.Gravity.END)
                month.layoutParams = HalvesLayout.Half(android.view.Gravity.START)
                month.visibility = View.VISIBLE
                // This month, whatever was left on it last time.
                month.showThisMonth()
            } else {
                dial.layoutParams = android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                month.visibility = View.GONE
            }
            dial.kind = Wall.kind(chosenSundialKind(), standing)
            if (appliedNightLook) applyPreferences()
        }
        // Every time it is asked, for going to a card brings them back —
        // see [goTo].
        val furniture = if (standing) View.GONE else View.VISIBLE
        settingsButton?.visibility = furniture
        homeButtonRow?.visibility = furniture
        SystemChrome.bars(this, hidden = standing)
        pager.isUserInputEnabled = swipes()
    }

    /** The sundial the owner chose: the one on the floor, unless another is. */
    private fun chosenSundialKind(): Sundial.Kind =
        Sundial.Kind.entries.firstOrNull { it.key == prefs.getString(Prefs.SUNDIAL_KIND, null) } ?: Sundial.Kind.HORIZONTAL

    /** For the tests: whether the sundial is on its wall. */
    internal fun wallForTest(): Boolean = wall

    /**
     * Whether the pager's swipe moves between the cards: on the middle row
     * only — the bottom row has a page under it with nothing on it — and
     * not while the world's desk, the dial's stage or the sundial's wall
     * stands, which are the screen and not a card in a row.
     */
    private fun swipes(): Boolean = row == Row.MIDDLE && !desk && !exhibit && !wall

    /** Whether the clock's card is a stage — see [Exhibit] and [Stage]. */
    private var exhibit = false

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

    /**
     * The alarms' card's own place while it is lent to the stage: its page,
     * its place among that page's cards, and how it was laid out there.
     */
    private var alarmsHome: ViewGroup? = null
    private var alarmsHomeIndex = 0
    private var alarmsHomeParams: ViewGroup.LayoutParams? = null

    /** How much of its light the dial has left for what is beside it — see [Lume]. */
    private var besideLeft = 1f

    /**
     * Makes the clock's card a stage on a phone on its side, or the card it
     * was — see [Exhibit] and [Stage].
     *
     * The dial: the month on the left half of the screen and the dial on
     * the right, as the cards lie; a swipe to the left sends the month off
     * and brings the dial to the middle, another takes the dial on to the
     * left half and brings the alarms in on the right, and to the right
     * back again. The digits: the whole screen, and a swipe either way
     * brings the month beside the alarms in across it, and a swipe either
     * way takes it off again. The clock is the one that takes the screen
     * still — see [Bedside] — with its buttons gone, and nothing on the
     * stage brings them back: a tap on it is nothing. The alarms are the alarms' own
     * card, lent to the stage while it stands and given back when it goes,
     * so that there is one list to keep. No doors to the month's card or the
     * alarms': they are on the stage, and the swipe is the stage's. Upright
     * or on another card, the doors and the pager's swipe come back.
     */
    private fun applyExhibit() {
        val room = clockContainer as? StageLayout ?: return
        val standing = Exhibit.wanted(face, showingCard(), Bedside.landscape(pager.width, pager.height))
        val was = exhibit
        if (standing && !exhibit) openStage(room) else if (!standing && exhibit) closeStage(room)
        // At night the stage is dressed for the dark, and the card for its
        // own page again when it goes: the dial's colours, the pages'
        // ground, the alarms' ink.
        if (exhibit != was && appliedNightLook) applyPreferences()
        if (standing) {
            dressStage()
            placeStage()
        }
        // At night the paint on the dial keeps its own light as the screen
        // is turned down, and the dial goes down round it — see [Lume] —
        // and what is beside it goes down as far: at a hundredth of the
        // screen's brightness, only the paint is left to read the time by.
        clockView?.let { dial ->
            val beside = standing && face == Face.ANALOG
            dial.exhibit = beside
            dial.onDialLeft = if (beside) ({ left -> besideLeft = left; lightBeside() }) else null
            if (!beside) besideLeft = 1f
            lightBeside()
        }
        // The doors and the swipe only while it stands and as it goes:
        // otherwise they are other things' to say.
        if (!standing && !was) return
        homeButtonRow?.let { buttons ->
            for ((card, button) in doorsFrom(buttons)) {
                if (card == Card.CALENDAR || card == Card.ALARM) {
                    button?.visibility = if (standing || card !in face.cards) View.GONE else View.VISIBLE
                }
            }
        }
        pager.isUserInputEnabled = swipes()
    }

    /**
     * Puts the stage up: at the stand the card it was turned from has on
     * it — see [OnItsSide] — and turned from its own, at the digits, or at
     * the stand the dial was left at: the dial alone, until a swipe has
     * left it anywhere.
     */
    private fun openStage(room: StageLayout) {
        exhibit = true
        stage = standTurnedTo().toFloat()
        // The world clock's bubbles beside the dial alone, and nowhere
        // else on the stage — see [WorldBubbles.Place].
        if (face == Face.ANALOG) {
            dialShift = Float.NaN
            worldBubbles.moveTo(
                if (stage == Stage.DIAL.toFloat()) WorldBubbles.Place.BESIDE else WorldBubbles.Place.GONE,
                drift = false
            )
        }
        exhibitCalendarView?.let { month ->
            month.visibility = View.VISIBLE
            // This month, whatever was left on it last time.
            month.showThisMonth()
        }
        lendTheAlarms(room)
        room.listener = stageListener
        // Put where the stage has them again as soon as it is another
        // width: on its side the bars go after it is put up.
        room.resized = { placeStage() }
    }

    /** And takes it down: everything back where the card has it. */
    private fun closeStage(room: StageLayout) {
        exhibit = false
        stopStage()
        worldBubbles.moveTo(WorldBubbles.Place.CARD, drift = false)
        room.listener = null
        room.resized = null
        returnTheAlarms()
        clockView?.let { dial ->
            dial.layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            dial.translationX = 0f
        }
        digitalView?.translationX = 0f
        exhibitCalendarView?.let { month ->
            month.visibility = View.GONE
            month.translationX = 0f
        }
    }

    /**
     * The stage's things laid out for the screen as it is now: beside the
     * dial the halves are half of it, and the alarms there are the list
     * alone on the right half — the month beside them is the dial's. The
     * digits' month beside the alarms is the alarms' card's own, as on its
     * side it always is — see [applyAlarmSplit].
     */
    private fun dressStage() {
        if (face != Face.ANALOG) return
        // Halves of the stage as wide as it is — see [HalvesLayout].
        clockView?.let { dial ->
            if (dial.layoutParams !is HalvesLayout.Half) dial.layoutParams = HalvesLayout.Half(android.view.Gravity.END)
        }
        exhibitCalendarView?.let { month ->
            if (month.layoutParams !is HalvesLayout.Half) month.layoutParams = HalvesLayout.Half(android.view.Gravity.START)
        }
        val alarms = alarmsContainer?.takeIf { it.parent === clockContainer } ?: return
        val column = alarms.findViewById<View>(R.id.alarms_list_column) ?: return
        if (column.layoutParams !is HalvesLayout.Half) {
            column.layoutParams = HalvesLayout.Half(android.view.Gravity.END)
            alarmsEmpty?.layoutParams = HalvesLayout.Half(
                android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            (alarmsEmpty as? android.widget.TextView)?.gravity = android.view.Gravity.CENTER
        }
    }

    /**
     * Lends the alarms' card to the stage: over the dial and the month and
     * under the buttons. Beside the dial it is the list on the right half
     * and nothing on the left, where the dial goes; the digits' is a card
     * of its own, the whole screen wide.
     */
    private fun lendTheAlarms(room: StageLayout) {
        val alarms = alarmsContainer ?: return
        if (alarms.parent === room) return
        val home = alarms.parent as? ViewGroup ?: return
        alarmsHome = home
        alarmsHomeIndex = home.indexOfChild(alarms)
        alarmsHomeParams = alarms.layoutParams
        home.removeView(alarms)
        val under = room.indexOfChild(room.findViewById(R.id.bubble_layer)).let { if (it < 0) room.childCount else it }
        room.addView(
            alarms, under,
            android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        if (face == Face.ANALOG) alarms.background = null
        dressTheAlarms(onStage = true)
    }

    /** Whether the alarms' card is lent to the stage. */
    private fun alarmsLent(): Boolean = alarmsHome != null

    /** The room at the foot of the alarms' list on its own page, for the button over it. */
    private var listFoot = 0

    /**
     * The alarms' card dressed for the stage, or for its own page.
     *
     * "Esta pantalla es solo para activar o desactivar alarmas, no para
     * configurar." On the stage it is a list of switches: no title over
     * it, no switch for the dial and no line under them, no button to add
     * one and no word about one when there are none, no card asking for a
     * label, and no room kept at the foot of the list for that button.
     * What would open or carry a
     * card is turned away where it is asked — see [alarmsLent]. On its
     * page, all of it is back.
     */
    private fun dressTheAlarms(onStage: Boolean) {
        val alarms = alarmsContainer ?: return
        val furniture = if (onStage) View.GONE else View.VISIBLE
        for (id in intArrayOf(R.id.alarms_header, R.id.alarms_rule, R.id.add_alarm_fab)) {
            alarms.findViewById<View>(id)?.visibility = furniture
        }
        (alarmsEmpty as? android.widget.TextView)?.setText(if (onStage) R.string.alarms_empty_stage else R.string.alarms_empty)
        alarmCards.onStage = onStage
        alarmsRecycler?.let { list ->
            val foot = if (onStage) Math.round(STAGE_LIST_FOOT_DP * resources.displayMetrics.density) else listFoot
            list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, foot)
        }
    }

    /** And gives it back to its page, laid out as the page had it. */
    private fun returnTheAlarms() {
        val alarms = alarmsContainer ?: return
        val home = alarmsHome ?: return
        alarmsHome = null
        (alarms.parent as? ViewGroup)?.removeView(alarms)
        alarms.translationX = 0f
        home.addView(alarms, alarmsHomeIndex.coerceIn(0, home.childCount), alarmsHomeParams)
        dressTheAlarms(onStage = false)
        paintPages()
        // The list across the card again: on its side, the split puts it
        // back on the right half beside the month — see [applyAlarmSplit].
        alarms.findViewById<View>(R.id.alarms_list_column)?.layoutParams = android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        alarmsEmpty?.layoutParams = android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER
        )
        alarmsMonthView?.visibility = View.GONE
        alarms.alpha = shownAlpha(alarms)
    }

    /** What is beside the dial, as lit as the dial leaves it. */
    private fun lightBeside() {
        exhibitCalendarView?.alpha = besideLeft
        alarmsContainer?.takeIf { exhibit && face == Face.ANALOG && it.parent === clockContainer }?.let {
            it.alpha = besideLeft * shownAlpha(it)
        }
        inkTheStage()
    }

    /**
     * Whether the stage stands at night — or the sundial's wall, which is
     * put up the same way, see [Wall]: on its side, in the night's look —
     * see [appliedNightLook].
     */
    private fun stageAtNight(): Boolean = (exhibit || wall) && appliedNightLook

    /**
     * The alarms lent to the stage, in the night's ink while it stands at
     * night — see [NightInk]: their light turned the other way round where
     * the phone is in light mode, so the page they were drawn on is the
     * dark and the words on it the light, and all of it taken down as the
     * dial is. Their card's own ground goes, the stage's black being under
     * it; and the share the night takes off the card on its page is not
     * taken twice.
     *
     * The list, and the word there is when it is empty; and not the month
     * that stands beside them on the digits' card, which is drawn in the
     * clock's own colours and has been taken down with them. Inked as well
     * it had a ninth of its light where the digits have a third, and in
     * light mode was turned round out of the dark into a grey page.
     */
    private fun inkTheStage() {
        val list = alarmsContainer ?: return
        val inked = stageAtNight() && list.parent === clockContainer
        if (inked == alarmsInked) return
        alarmsInked = inked
        val light = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) !=
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val ink = if (!inked) null else android.graphics.Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(NightInk.matrix(turned = light, keep = ClockThemes.NIGHT_SHARE.toFloat()))
        }
        for (id in intArrayOf(R.id.alarms_list_column, R.id.alarms_empty)) {
            list.findViewById<View>(id)?.setLayerType(if (ink != null) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, ink)
        }
        list.alpha = besideLeft * shownAlpha(list)
    }

    /** Whether the alarms beside the stage are in the night's ink now. */
    private var alarmsInked = false

    /** For the tests: that. */
    internal fun alarmsInkedForTest(): Boolean = alarmsInked

    /** Moves the stage's things to where [stage] has them — see [Stage]. */
    private fun placeStage() {
        val room = clockContainer ?: return
        val width = (if (room.width > 0) room.width else pager.width).toFloat()
        val alarms = alarmsContainer?.takeIf { it.parent === room }
        if (face == Face.ANALOG) {
            Stage.dial(stage, width, stageOffsets)
            exhibitCalendarView?.translationX = stageOffsets[0]
            clockView?.translationX = stageOffsets[1]
            alarms?.translationX = stageOffsets[2]
            // The bubbles that were beside the dial alone go as soon as it
            // does, let go to float away, and carried across as it is.
            if (!dialShift.isNaN()) worldBubbles.carry(stageOffsets[1] - dialShift)
            dialShift = stageOffsets[1]
            if (Math.abs(stage - Stage.DIAL) > BUBBLES_LET_GO && worldBubbles.place == WorldBubbles.Place.BESIDE) {
                worldBubbles.moveTo(WorldBubbles.Place.GONE, drift = true)
            }
        } else {
            Stage.digits(stage, width, stageOffsets)
            digitalView?.translationX = stageOffsets[0]
            alarms?.translationX = stageOffsets[1]
        }
    }

    /** How far the stage's things go for a stand: half the screen beside the dial, all of it for the digits. */
    private fun standWidth(): Float {
        val width = (clockContainer?.width?.takeIf { it > 0 } ?: pager.width).toFloat().coerceAtLeast(1f)
        return if (face == Face.ANALOG) width / 2f else width
    }

    private val stageListener = object : StageLayout.Listener {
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
            val fling = STAGE_FLING_DP * resources.displayMetrics.density / standWidth()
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
        val spring = Stage.Spring((at - to).toDouble(), going.toDouble(), Stage.stiffness(standWidth() / resources.displayMetrics.density))
        val settling = HandClocked(
            Math.round(spring.seconds * 1000).coerceAtLeast(1L),
            ended = {
                stageSettling = null
                val rest = Stage.rest(face, to)
                stage = rest.toFloat()
                placeStage()
                if (face == Face.ANALOG) {
                    prefs.edit().putInt(Prefs.EXHIBIT_STAND, rest).apply()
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
    private val bubblesIn = Runnable { worldBubbles.moveTo(WorldBubbles.Place.BESIDE, drift = true) }

    /** The stage taken in hand, or taken down: its spring stopped where it is, and nothing left waiting on it. */
    private fun stopStage() {
        stageSettling?.cancel()
        stageSettling = null
        handler.removeCallbacks(bubblesIn)
    }

    /** For the tests: where the stage stands. */
    internal fun stageForTest(): Float = stage

    /** For the tests: the stage settling, to be run through by hand. */
    internal fun settlingForTest(): HandClocked? = stageSettling

    /**
     * Stands the month beside the alarms on a phone on its side, or puts
     * the list back across the card — see [AlarmSplit].
     */
    private fun applyAlarmSplit() {
        val month = alarmsMonthView ?: return
        val column = alarmsContainer?.findViewById<View>(R.id.alarms_list_column) ?: return
        val empty = alarmsEmpty
        val side = AlarmSplit.wanted(face, Bedside.landscape(pager.width, pager.height))
        if (side && (month.visibility != View.VISIBLE || month.layoutParams !is HalvesLayout.Half)) {
            // Halves of the card as wide as it is — see [HalvesLayout].
            month.layoutParams = HalvesLayout.Half(android.view.Gravity.START)
            column.layoutParams = HalvesLayout.Half(android.view.Gravity.END)
            // "No alarms" in the middle of the alarms' half, not of the card.
            empty?.layoutParams = HalvesLayout.Half(
                android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            (empty as? android.widget.TextView)?.gravity = android.view.Gravity.CENTER
            if (month.visibility != View.VISIBLE) month.showThisMonth()
            month.visibility = View.VISIBLE
            markMonth(month)
        } else if (!side && month.visibility == View.VISIBLE) {
            month.visibility = View.GONE
            column.layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            empty?.layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER
            )
        }
    }

    /** For the tests: the month beside the alarms. */
    internal fun alarmsMonthForTest(): CalendarPageView? = alarmsMonthView

    /**
     * The week turned to start on a Monday, or a Sunday, on any of the
     * three months — the calendar's card, the one beside the dial and the
     * one beside the alarms: written down, and the other two turned too.
     * Each of them used to tell some of the others and not all.
     */
    private fun weekStartChanged(monday: Boolean) {
        prefs.edit().putBoolean(Prefs.WEEK_START_MONDAY, monday).apply()
        for (month in listOfNotNull(calendarView, exhibitCalendarView, alarmsMonthView)) month.weekStartsMonday = monday
    }

    /** For the tests: whether the clock's card is a stage, and the month on it. */
    internal fun exhibitForTest(): Boolean = exhibit

    internal fun exhibitCalendarForTest(): CalendarPageView? = exhibitCalendarView

    /** For the tests: whether they are, and the sky that is beside the world when they are. */
    internal fun deskForTest(): Boolean = desk

    internal fun deskSkyForTest(): ClockView? = deskSkyView

    private fun chromeIsBeingShown(): Boolean =
        chromeShownAt != 0L &&
            android.os.SystemClock.uptimeMillis() - chromeShownAt < Bedside.CHROME_MS

    /**
     * Brings the world's desk's buttons back for a moment.
     *
     * The way out of a screen with nothing on it. A second tap puts them
     * away again rather than making somebody wait for the timer, because a
     * control that only works in one direction is half a control.
     */
    private fun revealChrome() {
        handler.removeCallbacks(hideChromeAgain)
        chromeShownAt = if (chromeIsBeingShown()) 0L else android.os.SystemClock.uptimeMillis()
        applyBedside()
        if (chromeShownAt != 0L) {
            handler.postDelayed(hideChromeAgain, Bedside.CHROME_MS)
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applyBedsideOnceItIsThatShape()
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
     * nothing — the answer is a pure function of three things and setting
     * it again to what it already is changes nothing.
     */
    private fun applyBedsideOnceItIsThatShape() {
        if (!this::pager.isInitialized) return
        pager.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View, l: Int, t: Int, r: Int, b: Int,
                ol: Int, ot: Int, or_: Int, ob: Int
            ) {
                v.removeOnLayoutChangeListener(this)
                applyBedside()
            }
        })
        pager.post { applyBedside() }
    }

    /** For the tests, which cannot turn a phone over. */
    internal fun bedsideForTest(): Boolean = bedside

    internal fun applyBedsideForTest() = applyBedside()

    /**
     * Night for the whole screen, on a face that is always seen at night
     * — see [Face.alwaysNight].
     *
     * Decided here, before the screen has a context, because that is the
     * only moment it can be decided for nothing: a screen told to be
     * dark once it exists is a screen whose mode has changed, and the
     * answer to that is to throw it away and build it again — every time
     * the app is opened, on any phone in its light mode.
     *
     * So the library that keeps day and night is told, before it has
     * given the screen its context, and makes that context a night one
     * itself. A face with a day is given what it always was.
     *
     * There was a second thing here: a night context of this screen's
     * own making, wrapped round the one it was handed, so that the
     * library would be given night whatever it thought. It did nothing.
     * Turned to day by a test it changed no picture, and taken out
     * altogether it changed none either — the library wraps whatever it
     * is handed in a context of its own and has the last word, and told
     * nothing it put the phone's light mode back over the wrapper. One
     * thing saying night, then, and it is the one that is listened to.
     *
     * The stored face is all that can be known here. A face lent by a
     * widget for one visit is in the request that opened the app, which
     * the screen is not handed until after this — see [onCreate], which
     * finds out and has this done again.
     */
    override fun attachBaseContext(newBase: android.content.Context) {
        val stored = Face.of(PreferenceManager.getDefaultSharedPreferences(newBase)).alwaysNight
        // Said for this screen and for no other: a face lent on the way
        // to the next one says so again when that one is made.
        val lent = nightForALentFace
        nightForALentFace = null
        attachedAtNight = lent ?: stored
        // Said out loud either way, and not left unsaid for a face with
        // a day: the library hands a screen that is built again the mode
        // of the screen it replaces, and a dial built in place of the
        // world would be handed the world's night.
        delegate.localNightMode =
            if (attachedAtNight) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_UNSPECIFIED
        super.attachBaseContext(newBase)
    }

    /** Whether this screen was built for the night — see [attachBaseContext]. */
    private var attachedAtNight = false

    /** For the tests: whether this screen was given a night context when it was made. */
    internal fun attachedAtNightForTest(): Boolean = attachedAtNight

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // An opening that never got as far as being open: whatever it was,
        // it is not going to be the pictures twice. They are all that is
        // read off the phone and made into something here that can be had
        // again, and a clock that does not open is no clock — "ya no
        // abre", until the cache was cleared by hand. See [LastFall].
        if (LastFall.opening(this)) forgetThePictures()
        handler.postDelayed(up, UP_MS)
        // Asked for by the bedside clock's watch, or built again while it
        // was one: before anything is shown, so that what is shown first
        // is over the lock and on its side. A screen built again goes by
        // what it was — the request it was opened with may be long over.
        if (savedInstanceState?.getBoolean(STATE_NIGHTSTAND)
                ?: intent.getBooleanExtra(EXTRA_NIGHTSTAND, false)
        ) {
            enterNightstand(arrived = savedInstanceState == null)
        }
        // A keypad left open by the screen this one replaces types into
        // nothing: what it was typing for went with that screen.
        (supportFragmentManager.findFragmentByTag(TYPED_TIME) as? androidx.fragment.app.DialogFragment)
            ?.dismissAllowingStateLoss()
        setContentView(R.layout.activity_main)
        // Over everything and in the way of nothing: the keys that work
        // the watches, shown without a word — see [hintTheKeys].
        volumeHint = VolumeKeysHint(this).also {
            findViewById<ViewGroup>(android.R.id.content).addView(
                it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        surroundColour = android.util.TypedValue().let { value ->
            theme.resolveAttribute(android.R.attr.colorBackground, value, true)
            value.data
        }
        // The app's background runs behind the status and navigation bars,
        // so the clock looks like it goes on past the edges of the screen.
        SystemChrome.paint(this)

        prefs = PreferenceManager.getDefaultSharedPreferences(this)
        // A webhook key brought back by restoring an older Android backup
        // onto a new phone is in the shared file, which the next backup
        // takes whole. The first opening takes it out — see
        // [IftttStore.moveKeyOut].
        IftttStore.moveKeyOut(this)
        restoreCountdown()
        // Somebody who has been using this app for weeks is not asked
        // which clock they want. They did not choose the dial — it was the
        // only one there was — but they have been living with it, and a
        // modal question on the morning after an update, from the app that
        // is now their alarm clock, is not a welcome. The row is the first
        // one in the settings; that is discoverable enough.
        if (!prefs.getBoolean(Prefs.FACE_ASKED, false) && prefs.contains(Prefs.OVERLAY_ASKED)) {
            prefs.edit().putBoolean(Prefs.FACE_ASKED, true).apply()
        }
        // And somebody who has been asked nothing yet, by the same two
        // answers, is opening the app for the first time.
        val newcomer = !prefs.getBoolean(Prefs.FACE_ASKED, false) && !prefs.contains(Prefs.OVERLAY_ASKED)
        face = Face.of(prefs)
        // The clock's own voices keep quiet while somebody is on the
        // phone — see [OnTheLine]. Alarms ring on players of their own.
        chimePlayer.hushed = { OnTheLine.now(this) }
        // Unless a widget has asked for one for this visit — see
        // [EXTRA_SHOW_FACE]. Nothing is written down: the next time the
        // app is opened from anywhere else it is whatever it was.
        behind = builtBehind
        builtBehind = false
        inOwnSettings = behind
        // A screen opened by the request is a visit beginning. One built
        // again around a request it has already been handed is the same
        // visit, if that is still on.
        val asked = intent?.getStringExtra(EXTRA_SHOW_FACE)
            ?.let { key -> Face.entries.firstOrNull { it.key == key } }
        if (asked != null && savedInstanceState == null) visitOver = false
        borrowedFace = if (visitOver) null else asked
        borrowedFace?.let { face = it }
        FaceRowPreference.picked = facePicked
        if (behind) window.decorView.post { layOutUnseen() }
        // The floating hourglass used to be a yes/no switch; it is now a
        // choice of two. Carry the old answer over once.
        if (!prefs.contains(Prefs.COUNTDOWN_FLOAT)) {
            prefs.edit().putString(
                Prefs.COUNTDOWN_FLOAT,
                if (prefs.getBoolean(Prefs.COUNTDOWN_BUBBLE, true)) Prefs.FLOAT_OVERLAY
                else Prefs.FLOAT_NONE
            ).apply()
        } else if (prefs.getString(Prefs.COUNTDOWN_FLOAT, null) == "bubble") {
            // System bubbles were offered for three versions and never worked:
            // see CountdownService. Anyone left holding that answer gets the
            // floating hourglass instead of a setting that points nowhere.
            prefs.edit().putString(Prefs.COUNTDOWN_FLOAT, Prefs.FLOAT_OVERLAY).apply()
        }
        // The month page's numerals were one answer for every face and
        // are one each now: the digits' starts as what the one was.
        Prefs.calendarNumeralsCarriedOver(prefs)
        // And the pedestal's two instruments, which the settings wrote
        // down as wanted by themselves while they started on.
        Prefs.pedestalAskedAgain(prefs)
        // The sweep was a switch and is one of three ways for the second
        // hand to go now: whoever had it on keeps it.
        Prefs.secondMotionCarriedOver(prefs)
        // An alarm with no days set now means "once", and retires itself
        // after ringing. Before this it meant "every day" — so any alarm
        // already stored that way is written out explicitly, once, rather
        // than quietly becoming single-use under someone who set it to wake
        // them every morning.
        if (!prefs.getBoolean(Prefs.ONCE_MIGRATED, false)) {
            val stored = AlarmStore.all(this)
            val stale = stored.filter { it.daysMask == 0 }
            if (stale.isNotEmpty()) {
                for (a in stale) a.daysMask = Alarm.ALL_DAYS
                AlarmStore.save(this)
            }
            prefs.edit().putBoolean(Prefs.ONCE_MIGRATED, true).apply()
        }
        // A new clock's list has six alarms in it, all off. After the
        // rewrite above and not before: one of the six has no days, on
        // purpose, and would have been made daily with the rest.
        AlarmExamples.offer(this, prefs, newcomer)
        alarmCards = AlarmCards(
            host = this,
            prefs = prefs,
            alarms = alarms,
            dialTheme = { clockView?.theme ?: ClockThemes.MIDNIGHT },
            hoursOnDial = ::readHoursOnDial,
            dialShape = ::readDialShape,
            onToggled = { alarm, checked -> toggleAlarm(alarm, checked) },
            // On the stage a card is not opened: only its switch is the
            // stage's to turn — see [dressTheAlarms].
            onOpen = { alarm -> if (!alarmsLent()) showAlarmSheet(alarm) }
        )
        alarmSheet = AlarmSheet(this, alarmCards, alarms, object : AlarmSheet.Callbacks {
            override fun animateSheet(
                sheet: com.google.android.material.bottomsheet.BottomSheetDialog,
                content: View
            ) = this@MainActivity.animateSheet(sheet, content)

            override fun commitDraft(target: Alarm, draft: Alarm, isNew: Boolean) =
                this@MainActivity.commitDraft(target, draft, isNew)

            override fun deleteAlarm(alarm: Alarm) {
                alarms.remove(alarm)
                persistAlarms()
            }

            override fun persistAlarms() = this@MainActivity.persistAlarms()

            override fun notificationPermissionIfNeeded() =
                maybeRequestNotificationPermission()

            override fun windTime(target: Alarm, draft: Alarm, isNew: Boolean, timeIndex: Int) {
                val (h, m) = draft.timeAt(timeIndex)
                startDial(
                    DialJob.AlarmTime(target, draft, isNew, timeIndex),
                    (h * 3600L + m * 60L) * 1000L
                )
            }

            override fun windDuration(parked: AlarmDurationDraft) {
                // Wound from the alarm's own hour to where the thing ends,
                // rather than from midnight. A length starting at zero told
                // you nothing about when it lands, and left the sun and moon
                // with nothing to say; now the token shows whether you get
                // out in daylight.
                val (h, m) = parked.draft.timeAt(0)
                val startsAt = (h * 3_600_000L) + (m * 60_000L)
                startDial(
                    DialJob.AlarmLength(parked.target, parked.draft, parked.isNew),
                    startsAt + parked.draft.durationMinutes.coerceAtLeast(15) * 60_000L,
                    magnetOrigin = startsAt
                )
            }

            override fun pickAudioFile(target: Alarm, onPicked: () -> Unit) {
                soundPickTarget = target
                soundPickCallback = onPicked
                soundPickerLauncher.launch(arrayOf("audio/*"))
            }

            override fun pickSystemSound(target: Alarm, onPicked: () -> Unit) {
                soundPickTarget = target
                soundPickCallback = onPicked
                ringtonePickerLauncher.launch(
                    Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                        // Alarms first, but not alarms only: a great many
                        // phones ship two alarm tones and forty ringtones,
                        // and the one somebody wants to wake up to is often
                        // among the forty.
                        .putExtra(
                            android.media.RingtoneManager.EXTRA_RINGTONE_TYPE,
                            android.media.RingtoneManager.TYPE_ALARM or
                                android.media.RingtoneManager.TYPE_RINGTONE or
                                android.media.RingtoneManager.TYPE_NOTIFICATION
                        )
                        .putExtra(
                            android.media.RingtoneManager.EXTRA_RINGTONE_TITLE,
                            getString(R.string.alarm_sound_system)
                        )
                        // No "None": a silent alarm has its own entry in
                        // the list this picker was opened from, and one
                        // reached by accident here would be an alarm that
                        // looks set and says nothing.
                        .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(
                            android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                            target.soundUri.takeIf { it.isNotBlank() }
                                ?.let { android.net.Uri.parse(it) }
                        )
                )
            }
        })
        reminderSheet = ReminderSheet(this, alarmCards, object : ReminderSheet.Callbacks {
            override fun animateSheet(
                sheet: com.google.android.material.bottomsheet.BottomSheetDialog,
                content: View
            ) = this@MainActivity.animateSheet(sheet, content)

            override fun commitReminder(existing: Reminder?, draft: ReminderDraft) =
                this@MainActivity.commitReminder(existing, draft)

            override fun deleteReminder(reminder: Reminder) {
                reminders.remove(reminder)
                persistReminders()
            }

            override fun windTime(draft: ReminderDraft) {
                startDial(
                    DialJob.ReminderTime(draft),
                    (draft.hour * 3_600_000L) + (draft.minute * 60_000L)
                )
            }

            override fun windDuration(draft: ReminderDraft) {
                // Same as the alarm's: from its own hour to where it ends.
                val startsAt = (draft.hour * 3_600_000L) + (draft.minute * 60_000L)
                startDial(
                    DialJob.ReminderLength(draft),
                    startsAt + draft.duration.coerceAtLeast(15) * 60_000L,
                    magnetOrigin = startsAt
                )
            }

            override fun isPastDay(year: Int, month: Int, day: Int): Boolean =
                this@MainActivity.isPastDay(year, month, day)

            override fun setsTimes(): Boolean = face.setsTimes
        })
        worldBubbles = WorldBubbles(
            host = this,
            prefs = prefs,
            chimePlayer = chimePlayer,
            mainDial = { clockView },
            dialIsObstacle = { row == Row.MIDDLE },
            gravityX = ::viewGravityX,
            gravityY = ::viewGravityY,
            wake = ::kickBubbles,
            buzz = { hard -> Knock.buzz(this, hard) }
        )
        chimePlayer.prepareTick(this)
        sortAlarms()

        pager = findViewById(R.id.pager)
        // The pages keep clear of the bars; the pager's own background does
        // not, which is what makes the whole thing read as one surface.
        SystemChrome.padForBars(pager)
        pager.offscreenPageLimit = 2
        pager.adapter = PagerAdapter()
        // The app opens on the clock, with calendar and alarms one swipe
        // away on either side.
        pager.setCurrentItem(Cards.positionOf(PAGE_HOME, face), false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                // A sideways swipe changes which card is showing without
                // touching the row, so the screen-on flag is reconsidered
                // here as well as wherever the row moves.
                keepScreenAwake()
                applyBedside()
                // A card that stands upright, come to or left by a swipe —
                // see [orientationWanted].
                requestedOrientation = orientationWanted()
                carryFallenHands()
                closeSheetLeftBehind()
                // Landing on the alarms: whatever happened while away — a
                // time wound on the dial, an alarm that rang — shows now.
                if (Cards.pageAt(position, face) == PAGE_RIGHT) refreshAlarmsUi()
                watchTheSand()
            }
        })
        if (intent.getBooleanExtra(EXTRA_OPEN_ALARMS, false)) {
            pager.post { goTo(Card.ALARM, scroll = false) }
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_TIMER, false)) {
            // From the countdown notification or the hourglass widget:
            // straight to whichever timer face is in use.
            pager.post { goTo(timerCard(), scroll = false) }
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_CALENDAR, false)) {
            // The card, not the page: asking for the calendar used to
            // land on whatever else happened to share its page.
            pager.post { goTo(Card.CALENDAR, scroll = false) }
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_SKY, false)) {
            pager.post { openSky(scroll = false) }
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_WEATHER, false)) {
            // From the weather widget, to the card the weather has on a
            // face that has one; the clock, on a face that has not.
            pager.post { goTo(Card.WEATHER, scroll = false) }
        }
        // From a picture of a clock: the clock. Posted, as the others
        // are, because a screen built again is given back where its
        // pages were after this — and a face lent by a widget is a
        // screen built again, from wherever the app had been left.
        if (intent.getBooleanExtra(EXTRA_OPEN_CLOCK, false)) pager.post { openTheClockAsked() }

        // Back goes back. It never did: the app has one activity, so the
        // button between the other two fell straight through to the system
        // and closed it — from the alarms, from a running stopwatch, from
        // anywhere. Registered first of the two, so that winding a time
        // still gets first refusal on the gesture.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val target = Cards.back(current() ?: Cards.HOME)
                if (target != null) {
                    goTo(target)
                    return
                }
                // Standing on the clock there is nowhere further back, and
                // leaving is the right answer: step aside for one press and
                // let whatever the system does — finish, predictive back —
                // happen, then take the job back.
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        })

        // Winding a time on the dial locks the pager, and the only way out
        // was the little cross. Back left the app instead — and with it any
        // half-made alarm that was only there for the dial to write into.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = exitAlarmSetMode()
        }.also { backOutOfSetMode = it })

        sensorManager = getSystemService(SENSOR_SERVICE) as? SensorManager
        // The one question the app asks before anything else, and only ever
        // once. Everything below it is an introduction to a feature of a
        // clock we have not decided on yet, so they wait their turn.
        if (!askWhichFaceOnce()) settleInAfterTheFaceIsChosen()

        // And the night, for a face that was not the stored one when this
        // screen was given its context: a world lent by a widget to a
        // phone that keeps a dial, or the dial lent to one that keeps the
        // world. Built again, once, with the answer written where
        // [attachBaseContext] will find it. Never twice running: a screen
        // that came out wrong a second time stays as it is, rather than
        // being thrown away for ever.
        if (face.alwaysNight != attachedAtNight && !rebuiltForNight) {
            rebuiltForNight = true
            nightForALentFace = if (borrowedFace != null) face.alwaysNight else null
            recreateFor("night ${attachedAtNight}->${face.alwaysNight}")
        } else {
            rebuiltForNight = false
        }
    }

    /**
     * First run only: which kind of clock this is going to be.
     *
     * Asked rather than defaulted, and asked first, because it is not a
     * preference — it decides what the app is. Somebody who wants digits
     * and is handed a dial has to find the settings, get past four screens
     * of hands and marks, and know that the thing they want is in there at
     * all; asking costs one tap and answers it.
     *
     * Not cancellable, and not written down until it is answered: a choice
     * the app quietly made on your behalf because the screen was tapped
     * through is exactly the outcome this exists to avoid. Killed before
     * answering, it asks again.
     *
     * Returns true when the question is on screen, so the introductions
     * that follow can wait for it.
     */
    private fun askWhichFaceOnce(): Boolean {
        if (prefs.getBoolean(Prefs.FACE_ASKED, false)) return false
        // A list rather than two buttons. A dialog has room for three of
        // those and there are three faces already, with more wanted — and
        // the third would have had to be the "neutral" one, which is
        // where a dialog puts the answer it expects nobody to pick.
        //
        // Each line says what it is rather than the dialog carrying one
        // paragraph about all of them: the choice decides what the app
        // *is*, and "you can change it later" underneath three bare nouns
        // is a paragraph about the dialog rather than about the clocks.
        val names = Face.entries.map { getString(describeOf(it)) }
        val rows = android.widget.ArrayAdapter(this, R.layout.row_question, names)
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.face_ask_title)
            .setCancelable(false)
            .setAdapter(rows) { _, which -> chooseFace(Face.entries[which]) }
            .show()
            .also { faceDialog = it }
        return true
    }

    /** What each face is called, in one place rather than three. */
    private fun nameOf(face: Face): Int = when (face) {
        Face.ANALOG -> R.string.face_analog
        Face.DIGITAL -> R.string.face_digital
        Face.SUNDIAL -> R.string.face_sundial
        Face.HEMISPHERE -> R.string.face_hemisphere
    }

    /** And what each one *is*, for the one screen where it is being chosen. */
    private fun describeOf(face: Face): Int = when (face) {
        Face.ANALOG -> R.string.face_long_analog
        Face.DIGITAL -> R.string.face_long_digital
        Face.SUNDIAL -> R.string.face_long_sundial
        Face.HEMISPHERE -> R.string.face_long_hemisphere
    }

    /** The first-run question, while it is on screen. */
    internal var faceDialog: androidx.appcompat.app.AlertDialog? = null
        private set

    /**
     * Writes down the answer to [askWhichFaceOnce] and acts on it.
     *
     * Rebuilding for the digital answer rather than switching the screen
     * over in place: the cards are already built by then, and one of them
     * is an hourglass that this face does not have.
     */
    internal fun chooseFace(chosen: Face) {
        prefs.edit()
            .putString(Prefs.FACE, chosen.key)
            .putBoolean(Prefs.FACE_ASKED, true)
            .apply()
        if (chosen != face) {
            recreateFor("chosen $face->$chosen")
            return
        }
        settleInAfterTheFaceIsChosen()
    }

    /** The introductions that only make sense once we know what we are. */
    private fun settleInAfterTheFaceIsChosen() {
        // Not over the lock at night, where nobody asked anything: the
        // next time the app is opened by hand.
        if (!nightstand) {
            maybeIntroduceFloatingHourglass()
            maybeWarnAboutExactAlarms()
        }
        // Started with the phone already on its side, which is how a
        // bedside clock is usually started.
        applyBedsideOnceItIsThatShape()
    }

    /**
     * The way out of an alarm that keeps coming back.
     *
     * A mission nobody passed books itself another go, and this is the
     * escape the whole thing was designed around: it takes finding the
     * app, reading a question and answering it — awake work, which is the
     * point, and not one tap from under the covers, which is what a button
     * on the ringing screen or in the notification shade would be.
     *
     * Asked every time the app comes back while one is booked, because the
     * one thing worse than an alarm that keeps returning is an alarm that
     * keeps returning and never says so.
     */
    private fun offerToCallOffTheNag() {
        if (!Nag.pending(prefs)) return
        // Not from the bedside clock, which may be over the lock: the way
        // out of an alarm is not anybody's who picks the phone up.
        if (nightstand) return
        if (nagDialog?.isShowing == true) return
        val at = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
            .format(java.util.Date(Nag.bookedAt(prefs)))
        nagDialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.nag_title)
            .setMessage(getString(R.string.nag_message, at, Nag.rounds(prefs)))
            .setPositiveButton(R.string.nag_call_off) { _, _ -> Nag.callOff(this) }
            .setNegativeButton(R.string.nag_leave_it, null)
            .show()
    }

    /** The dialog offering the way out, while it is on screen. */
    internal var nagDialog: androidx.appcompat.app.AlertDialog? = null
        private set

    /**
     * First run only: introduce the floating hourglass and offer the
     * draw-over-apps permission right away — buried in a settings toggle,
     * nobody would ever discover it exists.
     */
    private fun maybeIntroduceFloatingHourglass() {
        // Nothing to introduce on a face that has no hourglass, and asking
        // for a permission on behalf of something that is not there is how
        // an app teaches people to say no to it.
        if (Card.HOURGLASS !in face.cards) return
        if (prefs.getBoolean(Prefs.OVERLAY_ASKED, false)) return
        prefs.edit().putBoolean(Prefs.OVERLAY_ASKED, true).apply()
        if (android.provider.Settings.canDrawOverlays(this)) return
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.overlay_intro_title)
            .setMessage(R.string.overlay_intro_message)
            .setPositiveButton(R.string.overlay_intro_grant) { _, _ ->
                startActivity(
                    Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:$packageName")
                    )
                )
            }
            .setNegativeButton(R.string.overlay_intro_later, null)
            .show()
    }

    /**
     * Says so when the phone will not let the app set an exact alarm.
     *
     * The failure is invisible by design of the platform: the alarm still
     * rings, roughly, and the only outward sign is that the little clock
     * that should appear in the status bar does not. An alarm that is
     * quietly approximate is not something to find out about on a Monday.
     */
    private fun maybeWarnAboutExactAlarms() {
        if (!prefs.getBoolean(Prefs.EXACT_DENIED, false)) return
        if (prefs.getBoolean(Prefs.EXACT_WARNED, false)) return
        prefs.edit().putBoolean(Prefs.EXACT_WARNED, true).apply()
        val builder = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.exact_alarms_title)
            .setMessage(R.string.exact_alarms_message)
            .setNegativeButton(R.string.overlay_intro_later, null)
        // The screen that grants it only exists from Android 12 on; before
        // that the permission was not something a phone could withhold.
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            builder.setPositiveButton(R.string.exact_alarms_grant) { _, _ ->
                runCatching {
                    startActivity(
                        Intent(
                            android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        }
        builder.show()
    }

    /**
     * Goes to the clock a widget asked for, once.
     *
     * The request is crossed off when it has been answered, so that a
     * screen built again later — for the night, for the phone's dark
     * mode — stays on whatever card it has been taken to since. A screen
     * on its way to being built again for a lent face may answer it
     * itself: where its pages are is what the screen built in its place
     * is given back.
     */
    private fun openTheClockAsked() {
        if (intent?.getBooleanExtra(EXTRA_OPEN_CLOCK, false) != true) return
        intent?.removeExtra(EXTRA_OPEN_CLOCK)
        goTo(Card.CLOCK, scroll = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Kept, because a rebuild reads it again: without this the face a
        // widget lent us would be given back by the very rebuild that was
        // meant to show it.
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_ALARMS, false)) goTo(Card.ALARM)
        if (intent.getBooleanExtra(EXTRA_OPEN_TIMER, false)) goTo(timerCard())
        if (intent.getBooleanExtra(EXTRA_OPEN_CALENDAR, false)) goTo(Card.CALENDAR)
        if (intent.getBooleanExtra(EXTRA_OPEN_SKY, false)) openSky()
        if (intent.getBooleanExtra(EXTRA_OPEN_WEATHER, false)) goTo(Card.WEATHER)
        // A widget pinned to a clock, tapped while the app was already
        // open behind it: the same borrowing, and the same going back.
        intent.getStringExtra(EXTRA_SHOW_FACE)
            ?.let { key -> Face.entries.firstOrNull { it.key == key } }
            ?.let { wanted ->
                // A visit, and a new one if the last had ended.
                visitOver = false
                leftWhileBorrowed = false
                borrowedFace = wanted
                if (wanted != face) {
                    recreateFor("borrowed $face->$wanted")
                } else if (!intent.getBooleanExtra(EXTRA_OPEN_SKY, false)) {
                    // Unless it asked for a card of that face as well:
                    // the picture of the solar system asks for the face
                    // that has the solar system and for the card it is on.
                    goTo(Card.CLOCK)
                }
            }
        // And a clock's picture that lends no face — the one that draws
        // whichever clock the app is set to — is a door to the clock as
        // much as the others. On a face being built again, the screen
        // built in this one's place answers it.
        if (intent.getBooleanExtra(EXTRA_OPEN_CLOCK, false)) openTheClockAsked()
        // The bedside clock is the clock, whatever card the app was left
        // on. A screen of its own, as the watch asks for it, opens on the
        // clock anyway.
        if (intent.getBooleanExtra(EXTRA_NIGHTSTAND, false)) {
            enterNightstand(arrived = true)
            goTo(Card.CLOCK, scroll = false)
        }
    }

    /** The visit a widget asked for is over: the clock is its own again. */
    private fun endVisit() {
        borrowedFace = null
        visitOver = true
        leftWhileBorrowed = false
    }

    /**
     * Gives a lent face back if the app has been left since it was lent.
     *
     * Asked a moment after arriving in front rather than on arriving:
     * when it is the widget that has brought the app back, its request is
     * delivered after the screen has been resumed once, and the visit it
     * is asking for is the one that would just have been ended.
     */
    private val endVisitIfLeft = Runnable {
        if (borrowedFace == null || !leftWhileBorrowed || isFinishing || isDestroyed) {
            return@Runnable
        }
        endVisit()
        val own = Face.of(prefs)
        if (own != face) recreateFor("visit over $face->$own")
    }

    /**
     * A face was tapped in the settings — any face, the stored one too.
     *
     * An answer given there is an answer, so whatever a widget had lent
     * is given back; and the screen is built for it now, behind the
     * settings, instead of on the way back from them. Changing the face
     * is throwing this screen away and building another, which on the
     * way back was the wait between pressing back and seeing the clock
     * that had been chosen.
     */
    private val facePicked = Runnable {
        if (borrowedFace != null) endVisit()
        handler.removeCallbacks(rebuildBehindSoon)
        handler.postDelayed(rebuildBehindSoon, REBUILD_BEHIND_AFTER_MS)
    }

    /**
     * After the frame the settings are drawing, not in front of it: the
     * row that was tapped redraws itself first, and what is built behind
     * it waits for that to be on the glass.
     */
    private val rebuildBehindSoon = Runnable {
        android.view.Choreographer.getInstance().postFrameCallback {
            handler.post(rebuildBehindNow)
        }
    }

    private val rebuildBehindNow = Runnable { rebuildBehind() }

    /**
     * Throws this screen away and builds the one the settings now ask
     * for, while it is still behind them.
     *
     * Only where the system can put a rebuilt screen back where a stopped
     * one was, which is Android 9 and later; before that a screen rebuilt
     * out of sight came back resumed, in front of nothing. There, and
     * whenever somebody is back before this has run, [onResume] does it
     * as it always did.
     */
    private fun rebuildBehind() {
        if (started || rebuilding || isFinishing || isDestroyed) return
        val wanted = borrowedFace ?: Face.of(prefs)
        if (wanted == face) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        builtBehind = true
        recreateFor("behind $face->$wanted")
    }

    /**
     * Lays the screen out while nobody can see it.
     *
     * A window that is stopped is not measured: the system puts a rebuilt
     * instance back behind whatever is in front and leaves the laying out
     * for the day it is shown — which is the pages being inflated and
     * every card on them built, most of what building this screen costs,
     * on the frame somebody is waiting for. So a screen built behind the
     * settings lays itself out there, at the size its window has, and
     * coming back to it is a matter of drawing it.
     */
    internal fun layOutUnseen() {
        val root = window.decorView
        if (root.isLaidOut) return
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds
        } else {
            val size = android.graphics.Point()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealSize(size)
            Rect(0, 0, size.x, size.y)
        }
        if (bounds.width() <= 0 || bounds.height() <= 0) return
        root.measure(
            View.MeasureSpec.makeMeasureSpec(bounds.width(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(bounds.height(), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, bounds.width(), bounds.height())
    }

    override fun onStart() {
        super.onStart()
        started = true
    }

    override fun onRestart() {
        super.onRestart()
        // Somebody is coming back to this screen, so it is behind nothing.
        behind = false
        inOwnSettings = false
        handler.removeCallbacks(rebuildBehindSoon)
        handler.removeCallbacks(rebuildBehindNow)
    }

    override fun onStop() {
        started = false
        // Left, and so it was open.
        up.run()
        // Stopped by anything but our own settings is the app being left.
        if (borrowedFace != null && !inOwnSettings) leftWhileBorrowed = true
        // The bedside clock put to sleep with the power button is still
        // the bedside clock when the button is pressed again, and so is a
        // screen being built again for the hour's colours; left for
        // another app, or for the home screen past the lock, it is over.
        if (nightstand && !isChangingConfigurations &&
            getSystemService(android.os.PowerManager::class.java)?.isInteractive != false
        ) {
            leaveNightstand()
        }
        super.onStop()
    }

    /**
     * Goes to the solar system, on the face that has it.
     *
     * It has a card of its own on the face that is a picture of the
     * earth, and nowhere else: it used to open behind the sky token on
     * the dial as well, and that token is the weather's door now. So the
     * picture of the solar system on the home screen asks for that face
     * along with the sky — see [OrreryWidgetProvider] — and arrives here
     * wearing it. On any other face there is nothing to go to.
     */
    private fun openSky(scroll: Boolean = true) {
        if (face.showsOrrery) goTo(Card.CALENDAR, scroll)
    }

    override fun onResume() {
        super.onResume()
        // Built behind another screen and on its way back to being
        // stopped: nobody is looking — see [behind].
        if (behind) return
        resumed = true
        watchTheSand()
        if (rebuilding) {
            // Asked a moment ago and still on its way. This is the tail of
            // the same turn of the lifecycle — a widget's request arrives
            // between a pause and a resume — and the screen being resumed
            // is the one about to go.
            if (SystemClock.uptimeMillis() - rebuildAskedAt < REBUILD_GRACE_MS) return
            // Asked for and never done. Not a thing that has been seen,
            // but a clock left hidden is not a thing to leave to chance.
            rebuildAskedAt = 0L
            pager.visibility = View.VISIBLE
        }
        inFront = true
        arrivals++
        // System light/dark toggled while we were away: rebuild everything
        // so backgrounds, text colors and theme cards pick up the change.
        val uiMode = resources.configuration.uiMode
        if (lastUiMode != 0 && uiMode != lastUiMode) {
            lastUiMode = uiMode
            recreateFor("uiMode $lastUiMode->$uiMode")
            return
        }
        lastUiMode = uiMode
        // The face was changed in the settings while we were away. Rebuild
        // for the same reason as above and a stronger one: this is not a
        // repaint, it is a different instrument, with different cards and a
        // different thing in the middle of the screen.
        // Unless the face being shown is one a widget lent us for this
        // visit, in which case the settings disagreeing with it is the
        // whole point rather than a change to rebuild for.
        if (borrowedFace == null && Face.of(prefs) != face) {
            recreateFor("face $face->${Face.of(prefs)}")
            return
        }
        // A face a widget lent, and the app has been left since — see
        // [endVisitIfLeft] for why this is asked a moment later.
        if (borrowedFace != null && leftWhileBorrowed) {
            handler.removeCallbacks(endVisitIfLeft)
            handler.post(endVisitIfLeft)
        }
        // The app is visible again: the notification takes a break, and we
        // pick up anything that happened to the countdown while away.
        CountdownService.stop(this)
        when (prefs.getString(Prefs.COUNTDOWN_RESULT, null)) {
            CountdownService.RESULT_FINISHED, CountdownService.RESULT_CANCELLED -> {
                countdown.reset()
                prefs.edit().remove(Prefs.COUNTDOWN_RESULT).apply()
                updateCountdownUi()
            }
            null -> {
                // A countdown the app never started — the assistant asked for
                // one while it was closed, or a shortcut did — is adopted
                // rather than ignored, so opening the app shows the real one.
                val endsAt = CountdownService.endsAt(this)
                if (!countdownRunning && endsAt > 0L) {
                    countdown.adopt(endsAt, prefs.getLong(Prefs.COUNTDOWN_TOTAL, 60_000L))
                    // The reset pusher goes back to the length it can see,
                    // which now is this one and not whatever was on the dial
                    // before the app went away.
                    lastCountdownMs = countdownTotalMs
                    updateCountdownUi()
                }
            }
            CountdownService.RESULT_EXTENDED -> {
                // A minute was bought from the shade while we were away.
                val endsAt = CountdownService.endsAt(this)
                if (endsAt > 0L) {
                    countdown.adopt(endsAt, prefs.getLong(Prefs.COUNTDOWN_TOTAL, countdownTotalMs))
                    lastCountdownMs = countdownTotalMs
                }
                prefs.edit().remove(Prefs.COUNTDOWN_RESULT).apply()
                updateCountdownUi()
            }
        }
        // The bedside clock whose charger came out while nothing was
        // listening — the app gone and back — is over. And every coming
        // to the front is a look for its watch: what the settings changed
        // while away, or a permission given, starts it watching.
        if (nightstand && Residence.charging(this) == false) leaveNightstand()
        Nightstand.look(this)
        keepScreenAwake()
        for (after in WINDOW_SETTLES_AFTER_MS) handler.postDelayed(settleTheWindow, after)
        offerToCallOffTheNag()
        // The store is not ours alone. The assistant adds alarms through
        // ClockIntentActivity, and a one-shot switches itself off from the
        // receiver when it rings — both while this activity sits in the
        // background holding a list from whenever it was created. Coming
        // back with that stale list meant a spoken alarm was invisible, and
        // the next save here wrote it back out of existence.
        refreshFromStores()
        // And whatever the list says, arm it. The four ways an armed alarm
        // gets thrown away have a receiver of their own — see
        // [RearmReceiver] — and this is the fifth, which cannot have one:
        // an app that has been force-stopped is told nothing about
        // anything, and its alarms are gone until somebody opens it. This
        // is that opening. It writes one AlarmManager entry and costs
        // nothing, and the alternative is a clock that is quietly not
        // armed for reasons its owner has no way of knowing about.
        AlarmScheduler.update(this)
        // Before the preferences, which pick the bearing up again if the
        // face still asks for it. [onPause] let go of it.
        sensorsAllowed = true
        applyPreferences()
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager?.registerListener(flipListener, it, SensorManager.SENSOR_DELAY_UI)
            // Still from now until it is seen to move.
            Residence.moved(SystemClock.elapsedRealtime())
        }
        // And every fix another app asks for while the clock is in front,
        // for the residence — see [Whereabouts.listen].
        Whereabouts.listen(this, mainLooper)
        // In front is where the phone says which access point it is on:
        // the home's network is noted by what it says of itself as well,
        // which is all the bedside clock hears from behind — see
        // [Residence.noteLink].
        Residence.noteLink(this)
        handler.removeCallbacks(bubblePhysics)
        bubblesRunning = false
        bubblesAllowed = true
        kickBubbles()
        // Prime the minute boundary so opening the app never chimes, and
        // start the loop on the next second boundary so ticks land in step.
        lastHandledMinute = TimeKeeper.nowMs() / 60000L
        handler.postDelayed(soundLoop, Ticker.delayToNext(System.currentTimeMillis()))
        startTicking()
    }

    /**
     * Picks the stopwatch up where it was left, laps and all.
     *
     * Called when the card is built rather than in onCreate: the dial it
     * hands the laps to does not exist until then.
     */
    private fun restoreStopwatch() {
        val run = StopwatchStore.load(this) ?: return
        stopwatch.restore(run.accumMs, run.startedAt, run.running)
        stopwatchClockView?.importLaps(run.laps)
        stopwatchClockView?.chronoRunning = run.running
    }

    /** At every push, and on the way out: an app that falls over is not asked first. */
    private fun saveStopwatch() {
        StopwatchStore.save(
            this,
            stopwatchAccumMs,
            stopwatchStartedAt,
            stopwatchRunning,
            stopwatchClockView?.exportLaps().orEmpty()
        )
    }

    /** And the countdown, stopped as it was: see [CountdownStore]. */
    private fun restoreCountdown() {
        val kept = CountdownStore.load(prefs) ?: return
        countdownRemainingMs = kept.leftMs
        countdownTotalMs = kept.totalMs
        lastCountdownMs = kept.chosenMs
    }

    /** At the same moments as [saveStopwatch], and for the same reason. */
    private fun saveCountdown() {
        CountdownStore.save(prefs, countdown, lastCountdownMs)
    }

    /**
     * The volume keys as the chronograph's pushers.
     *
     * Only while a chronograph is the card on screen — and that turned out
     * to be the whole of the answer, so the setting that guarded it is
     * gone. It was there in case taking the volume keys away was a poor
     * trade, but there is nothing to trade: neither of these two cards
     * makes a sound, and nobody sits on one of them with something else
     * playing they want turned down. A preference nobody can have a reason
     * to change is a row of the menu spent on nothing.
     *
     * Up is start and stop, down is lap and reset, which is the order the
     * two pushers sit in on the case.
     *
     * Foreground only, and that is not a limitation to be fixed: hearing
     * these keys from the pocket needs an accessibility service, which is
     * a wildly disproportionate thing for a clock to ask for.
     */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (takesVolumeKeys() &&
            (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            keysKnown()
        }
        if (takesVolumeKeys()) {
            val card = current()
            if (card == Card.STOPWATCH) {
                when (keyCode) {
                    android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                        toggleStartPause(); return true
                    }
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        lapOrReset(); return true
                    }
                }
            } else if (card == Card.REVERSE) {
                when (keyCode) {
                    android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                        toggleCountdown(); return true
                    }
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        resetCountdown(); return true
                    }
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    /**
     * And the release of the same press.
     *
     * Consuming only the press is not enough: the window handles the
     * volume keys on the way up as well, and the half we left through was
     * the half that puts the volume slider on the screen. So the pusher
     * worked and a volume panel slid over the dial at the same time.
     */
    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (takesVolumeKeys() &&
            (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
                keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    /** Whether the card on screen is one whose pushers the keys work. */
    private fun takesVolumeKeys(): Boolean =
        dialJob == null && current().let { it == Card.STOPWATCH || it == Card.REVERSE }

    /**
     * The window handed to the system again, unchanged, a moment after the
     * screen has come back — once the system's own move between screens
     * should be over.
     *
     * "Al entrar en el reloj hemisférico por primera vez, se aclara la
     * pantalla como con una neblina uniforme… tienes que hacer swap al
     * calendario y volver para que se quite." A picture of it from the
     * phone said what it was: every pixel of the globe exactly as it is
     * drawn, under white at sixteen per cent. The sun's yellow, 255 201
     * 60, came out 255 210 91, which is that and nothing else, and space
     * came out 45 47 52 for 5 7 13. Nothing this app draws is white over
     * the whole glass, and laid out and drawn here every way the face can
     * be reached it comes out clean. What cleared it on the phone was
     * turning a card, and the one thing a card turned does to the window
     * itself is hand it back to the system to be laid out — the screen is
     * kept awake on the clock and not on the calendar. Touching the globe
     * draws it again and did not clear it. So the likeliest culprit is a
     * layer the system's move from the settings left behind, over a
     * screen built again behind them; and the screen now hands its window
     * back itself, twice, the second time for a slow phone.
     */
    private val settleTheWindow = Runnable { window.attributes = window.attributes }

    /** How many times the window has been handed to the system to be laid out. */
    private var windowHandedOver = 0

    override fun onWindowAttributesChanged(params: WindowManager.LayoutParams) {
        super.onWindowAttributesChanged(params)
        windowHandedOver++
    }

    /** For the tests: that count. */
    internal fun windowHandedOverForTest(): Int = windowHandedOver

    override fun onPause() {
        handler.removeCallbacks(settleTheWindow)
        resumed = false
        watchTheSand()
        // The sensors go first, whatever else this pause turns out to be.
        // A paused activity is not the one in front, and a stopped one
        // still hears the phone move: on Android 7 and 8 always, and later
        // while the countdown's or the alarm's service keeps the app in the
        // foreground. Nobody is looking at what the readings would turn.
        // [onResume] asks for them again: the flip directly, the bearing
        // through [applyPreferences] if the face still wants it.
        sensorsAllowed = false
        sensorManager?.unregisterListener(flipListener)
        Residence.unwatched()
        Whereabouts.stopListening(this)
        letGoOfBearing()
        // The other half of [behind]: nothing was started, so there is
        // nothing to stop.
        if (behind) {
            super.onPause()
            return
        }
        inFront = false
        // A dialog outlives the window it was shown in unless it is told
        // otherwise, and the system says so out loud in the log.
        nagDialog?.dismiss()
        nagDialog = null
        // Written down every time the app goes to the background, because
        // that is the last moment it is certain to be alive: the system may
        // reclaim it at any point afterwards without another word.
        saveStopwatch()
        saveCountdown()
        handler.removeCallbacks(soundLoop)
        bubblesAllowed = false
        bubblesRunning = false
        handler.removeCallbacks(bubblePhysics)
        stopTicking()
        // The sky is a thing you open, look at and leave. Coming back to
        // one still standing on a date wound to last Tuesday reads as a
        // clock that has stopped — and the view is never detached when the
        // app goes to the background, so onDetachedFromWindow never ran.
        clockView?.leaveOrrery()
        // The widgets are repainted when the app is left, and two pauses
        // are not that. A screen being thrown away to be built again is
        // not leaving, and the one built in its place does all this when
        // it is left. And stepping into our own settings leaves, if it
        // leaves at all, by way of the settings — which repaint the
        // widgets themselves, after whatever was changed there rather
        // than before it: see [SettingsActivity.onStop]. Painting every
        // widget on the home screen is drawing every one of those clocks,
        // on the thread the next screen is waiting for.
        val leaving = !isChangingConfigurations && !openingSettings
        if (leaving) {
            ClockWidgetProvider.refreshAll(this)
            // And book the next wake-up, in case the settings just changed
            // where the sun is or whether it is drawn at all.
            ClockWidgetProvider.scheduleSkyTick(this)
        }
        // Leaving the app is as good a moment as any to make sure the bells
        // are still armed: their chain lives on alarms, and anything that
        // breaks it (a force stop, an update) leaves them silent otherwise.
        BellScheduler.update(this)
        // The sand widget wears the theme too, and nothing was repainting
        // it: it kept the old colours until a countdown happened to run. A
        // running one is already being pushed live, so leave it alone.
        if (!countdownRunning && leaving) HourglassWidgetProvider.pushIdle(this)
        // A running countdown stays visible from outside the app as an
        // ongoing notification with live remaining time and a progress bar.
        if (countdownRunning && !openingSettings) {
            CountdownService.start(this, countdownEndsAt, countdownTotalMs)
        }
        openingSettings = false
        super.onPause()
    }

    override fun onDestroy() {
        if (FaceRowPreference.picked === facePicked) FaceRowPreference.picked = null
        handler.removeCallbacks(rebuildBehindSoon)
        handler.removeCallbacks(rebuildBehindNow)
        handler.removeCallbacks(endVisitIfLeft)
        handler.removeCallbacks(up)
        chimePlayer.release()
        unplugged?.let {
            try {
                unregisterReceiver(it)
            } catch (e: IllegalArgumentException) {
                // Already let go of.
            }
        }
        unplugged = null
        super.onDestroy()
    }

    // -------------------------------------------------------------- pages

    private class PageHolder(view: View) : RecyclerView.ViewHolder(view)

    private inner class PagerAdapter : RecyclerView.Adapter<PageHolder>() {

        // Only the pages this face has cards on — see [Cards.pagesOf].
        // A sundial has no alarm and no chronograph, so its right-hand
        // page holds nothing, and a swipe onto a blank page is worse than
        // a swipe that does nothing.
        override fun getItemCount(): Int = Cards.pagesOf(face).size

        override fun getItemViewType(position: Int): Int = Cards.pageAt(position, face)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val inflater = LayoutInflater.from(parent.context)
            val view = when (viewType) {
                PAGE_LEFT -> inflater.inflate(R.layout.page_left, parent, false)
                    .also { bindLeftPage(it) }
                PAGE_HOME -> inflater.inflate(R.layout.page_center, parent, false)
                    .also { bindCenterPage(it) }
                else -> inflater.inflate(R.layout.page_right, parent, false)
                    .also { bindRightPage(it) }
            }
            pages += view
            paintPages()
            return PageHolder(view)
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) = Unit
    }

    /** The pages, as they are made, so their ground can follow the face's — see [paintPages]. */
    private val pages = ArrayList<View>()

    /** Whether the pages are black under a face that is — see [ClockThemes.PITCH]. */
    private var pagesOnBlack = false

    /**
     * The ground of every page: black under digits on black, the globe's
     * own space under the world, and the app's own blue-grey otherwise.
     * The cards on them wear the face's theme already, and a black card on
     * that blue-grey left a frame of it round each one: 11 % of the screen
     * round the calendar, 68 % round the stopwatch and nearly all of the
     * alarms' list. And on the world, "orrery, alarmas y globo deberían
     * tener mismo color de fondo, por armonización": the globe stood in
     * its space and the solar system and the alarms beside it on the
     * night blue-grey, a shade lighter, with a seam at every swipe.
     */
    private fun paintPages() {
        val ground = when {
            face == Face.HEMISPHERE -> HemisphereView.SPACE
            // On its side at night the stage is the dark, every pixel of it
            // off that is not saying something.
            pagesOnBlack || stageAtNight() -> ClockThemes.PITCH
            // And upright the night takes the page down with the dial, as
            // it takes the window behind it — see [paintSurround]. It took
            // only the window, and the pages lie over the window: in light
            // mode the dimmed dial stood on the page's own pale grey.
            appliedNightLook -> ClockThemes.dimColour(ContextCompat.getColor(this, R.color.app_background))
            else -> ContextCompat.getColor(this, R.color.app_background)
        }
        for (page in pages) {
            page.setBackgroundColor(ground)
            page.findViewById<View>(R.id.alarms_container)?.setBackgroundColor(ground)
        }
        // Lent to the dial's stage, the alarms' card is the list on its
        // right half and nothing over the dial.
        if (exhibit && face == Face.ANALOG) alarmsContainer?.takeIf { it.parent === clockContainer }?.background = null
    }

    /** C-1 calendar / S-1 stopwatch. */
    private fun bindLeftPage(root: View) {
        calendarContainer = root.findViewById(R.id.calendar_container)
        weatherContainer = root.findViewById(R.id.weather_container)
        hideCardsThisFaceHasNot()
        weatherCardView = root.findViewById<WeatherCardView>(R.id.weather_card_view).also { card ->
            // The token at the top of the card is the one on the dial,
            // grown: pressing it goes back to where it lives.
            card.onLeave = { goHomeToClock() }
            card.onSwitchOn = { switchWeatherOn() }
        }
        root.findViewById<View>(R.id.weather_back_button).setOnClickListener { goHomeToClock() }
        calendarView = root.findViewById<CalendarPageView>(R.id.calendar_view).also {
            it.onDayTap = { day -> onCalendarDayTap(day) }
            it.onMonthChanged = { refreshCalendarMarks() }
            it.onWeekStartChanged = { monday -> weekStartChanged(monday) }
        }
        // On the face that is already a picture of where the earth is, a
        // grid of days is the wrong neighbour: one step further out is
        // the rest of the family, which is the same idea and the thing
        // somebody looking at a lit hemisphere wants next.
        //
        // Both are taken out of the layout rather than hidden, which is
        // what the three clocks on the middle page do and for the same
        // reason: an invisible calendar still asks for its marks and its
        // reminders every time a month changes, and an invisible sky
        // still runs a frame loop for planets nobody is looking at. The
        // calendar is bound first and then dropped, because everything
        // that talks to it asks politely and a null is an answer.
        val sky = root.findViewById<ClockView>(R.id.orrery_card_view)
        if (face.showsOrrery) {
            sky.visibility = View.VISIBLE
            sky.soundListener = this
            sky.skyOnly = true
            orreryCardView = sky
            orreryToolbox = root.findViewById<ImageButton>(R.id.reassemble_button).also { button ->
                button.setOnClickListener {
                    reassembleEverything()
                    showReassembleIfNeeded()
                }
            }
            calendarView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            calendarView = null
        } else {
            (sky.parent as? ViewGroup)?.removeView(sky)
            orreryCardView = null
            orreryToolbox = null
        }
        applyPreferences()
        applyRow(row)
    }

    /** C1 alarms / S1 countdown. */
    private fun bindRightPage(root: View) {
        alarmsContainer = root.findViewById(R.id.alarms_container)
        countdownContainer = root.findViewById(R.id.countdown_container)
        hourglassContainer = root.findViewById(R.id.hourglass_container)
        hideCardsThisFaceHasNot()
        s3Sand = root.findViewById<SandHourglassView>(R.id.s3_sand).also {
            it.onFlowBlocked = { blocked -> sandBlocked = blocked }
            it.onScaleChanged = { scale -> shareDialScale(scale, null) }
        }
        sandStartStop = root.findViewById<Button>(R.id.sand_start_stop).also {
            it.setOnClickListener { toggleCountdown() }
        }
        root.findViewById<ImageButton>(R.id.sand_back_button)
            .setOnClickListener { goHomeToClock() }
        sandFreeze = root.findViewById<Button>(R.id.sand_freeze).also { button ->
            button.setOnClickListener {
                val sand = s3Sand ?: return@setOnClickListener
                sand.frozen = !sand.frozen
                button.setText(if (sand.frozen) R.string.sand_thaw else R.string.sand_freeze)
                chimePlayer.playTick()
            }
        }
        s3DurationGroup = root.findViewById<com.google.android.material.button.MaterialButtonToggleGroup>(
            R.id.s3_duration_group
        ).also { group ->
            group.addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (updatingDurationChecks || !isChecked) return@addOnButtonCheckedListener
                if (countdownRunning) {
                    // Locked while running; snap the checks back to reality.
                    syncS3DurationChecks()
                    return@addOnButtonCheckedListener
                }
                val minutes = when (checkedId) {
                    R.id.s3_d3 -> 3
                    R.id.s3_d5 -> 5
                    R.id.s3_d10 -> 10
                    else -> 15
                }
                countdown.setTo(minutes * 60_000L)
                chimePlayer.playTick()
                updateCountdownUi()
            }
        }

        // The month that stands beside them on the digits' stage — see
        // [AlarmSplit] — and only there: taken out on the other faces, as
        // the exhibit's month is.
        alarmsMonthView = root.findViewById<CalendarPageView>(R.id.alarms_month).let { month ->
            if (AlarmSplit.possible(face)) {
                // Only ever on a phone on its side: in the middle of its card.
                month.centred = true
                // And only ever on the stage, put up to be looked at: a day
                // touched opens nothing, and does not click as if it had —
                // see [Exhibit]. Its arrows still turn it.
                month.onMonthChanged = { refreshCalendarMarks() }
                month.onWeekStartChanged = { monday -> weekStartChanged(monday) }
                month
            } else {
                (month.parent as? ViewGroup)?.removeView(month)
                null
            }
        }
        alarmsRecycler = root.findViewById<RecyclerView>(R.id.alarms_recycler).also {
            listFoot = it.paddingBottom
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = alarmCards.adapter
            attachAlarmDrag(it)
        }
        alarmsEmpty = root.findViewById(R.id.alarms_empty)
        alarmsByTime = root.findViewById<View>(R.id.alarms_by_time).also { back ->
            back.setOnClickListener {
                AlarmOrder.clear(alarms)
                sortAlarms()
                persistAlarms()
            }
        }
        root.findViewById<FloatingActionButton>(R.id.add_alarm_fab).setOnClickListener {
            // A new alarm opens straight in the editor, at a civilised hour.
            showAlarmSheet(
                Alarm(AlarmStore.nextId(alarms), 7, 30, true, Prefs.ALARM_SOUND_BELLS)
            )
        }
        // The dial markers toggle belongs with the alarms, not buried in
        // settings three layers down.
        alarmMarkersSwitch = root.findViewById<SwitchCompat>(R.id.alarm_markers_switch).also { markers ->
            // "Show alarms on the dial", on a clock with no dial. The row
            // it mirrors is already off this face's settings — see
            // [FaceOptions] — and this is the copy of it that lives on the
            // card, which the settings could not reach.
            val shown = if (face.hands) View.VISIBLE else View.GONE
            markers.visibility = shown
            root.findViewById<View>(R.id.alarm_markers_label).visibility = shown
            markers.isChecked = prefs.getBoolean(Prefs.ALARM_MARKERS, true)
            markers.setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(Prefs.ALARM_MARKERS, checked).apply()
                updateAlarmMarkers()
                ClockWidgetProvider.refreshAll(this)
            }
        }
        refreshAlarmsUi()

        countdownClockView = root.findViewById<ClockView>(R.id.countdown_clock_view).also {
            it.soundListener = this
            it.shakeDropEnabled = false
            it.showDate = false
            it.chronoProvider = { countdownRemaining() }
            it.chronoButtons = true
            // On a face with no hands this is what it is wound by, and
            // what shows how much of it is left — see
            // [ClockView.bezelBeads]. Nothing, on a dial that has hands.
            it.bezelBeads = true
            it.onChronoStartStop = { toggleCountdown() }
            it.onChronoReset = { resetCountdown() }
            // What a dial that is charts needs to be told, having no
            // crown to try: whether there is a length to bring back, and
            // what length this was set to.
            it.secondThoughts = { lastCountdownMs > 0L }
            it.chronoTotal = { countdownTotalMs.takeIf { total -> total > 0L } }
            it.onChronoAdjusted = { ms ->
                if (!countdownRunning) {
                    countdown.setTo(ms)
                    // Only what was chosen by hand goes into the memory, and
                    // this is the one place a hand chooses: the hands are
                    // committed on release, not while they are being
                    // dragged, so the length before this one is a length
                    // somebody meant rather than wherever a finger passed.
                    if (countdown.remainingMs > 0L) lastCountdownMs = countdown.remainingMs
                    updateCountdownUi()
                }
            }
            it.onDialScaleChanged = { scale -> shareDialScale(scale, it) }
            it.onHorizontalSwipe = { fingerRight -> swipeSideways(Card.REVERSE, fingerRight) }
            it.secondReadout = {
                // Only while it is running, and only when asked for. A
                // stopped countdown has not been running for any length of
                // time, and a row of digits saying so would be a row of
                // zeroes.
                if (countdownRunning && countdownElapsedShown) {
                    (countdownTotalMs - countdownRemaining()).coerceAtLeast(0L)
                } else {
                    null
                }
            }
            it.onCrownTap = { tidied ->
                // The winding crown tidies the whole scene, bubbles included.
                crownSound(tidied)
                healBubbleClocks()
                worldBubbles.dock()
                // And on a countdown sitting at zero it puts the last
                // length back, exactly as the stopwatch's crown puts the
                // last race back — the crown is where this watch keeps its
                // second thoughts, on both cards.
                //
                // While it is running there is nothing to restore, so the
                // crown says something instead: how long the thing has been
                // going, in a smaller row under the digits. The hands can
                // only show what is left. Press again and it goes; again
                // and it is back.
                if (!tidied) {
                    if (countdownRunning) {
                        countdownElapsedShown = !countdownElapsedShown
                        countdownClockView?.invalidate()
                    } else {
                        restoreLastCountdown()
                    }
                }
            }
        }
        // The countdown goes straight home to the clock, skipping S0.
        root.findViewById<ImageButton>(R.id.countdown_back_button).setOnClickListener {
            goHomeToClock()
        }
        applyPreferences()
        applyRow(row)
    }

    /** C0 clock / S0 sand hourglass — the card the app opens on. */
    private fun bindCenterPage(root: View) {
        clockContainer = root.findViewById(R.id.clock_container)
        stopwatchContainer = root.findViewById(R.id.stopwatch_container)
        stopwatchClockView = root.findViewById<ClockView>(R.id.stopwatch_clock_view).also {
            it.soundListener = this
            it.shakeDropEnabled = false
            it.showDate = false
            it.chronoProvider = stopwatchProvider
            it.chronoButtons = true
            it.chronoLaps = true
            it.secondThoughts = { lastRunMs > 0L }
            it.onChronoStartStop = { toggleStartPause() }
            it.onChronoReset = { lapOrReset() }
            it.onDialScaleChanged = { scale -> shareDialScale(scale, it) }
            it.onHorizontalSwipe = { fingerRight -> swipeSideways(Card.STOPWATCH, fingerRight) }
            it.onCrownTap = { tidied ->
                // The winding crown tidies the whole scene, bubbles included.
                crownSound(tidied)
                healBubbleClocks()
                worldBubbles.dock()
                // And on a stopwatch sitting at zero it puts the last run
                // back, so a race stopped and cleared by accident is not
                // gone: the crown is where a mechanical watch keeps its
                // second thoughts.
                if (!tidied) restoreLastRun()
            }
        }
        root.findViewById<ImageButton>(R.id.stopwatch_back_button).setOnClickListener {
            goHomeToClock()
        }
        restoreStopwatch()
        clockView = root.findViewById<ClockView>(R.id.clock_view).also {
            it.soundListener = this
            it.onDialScaleChanged = { scale -> shareDialScale(scale, it) }
            it.onChronoAdjusted = { ms -> if (dialJob != null) alarmWorkingMs = ms }
            // Carry the hands round to tomorrow and the dial shows what
            // tomorrow holds, which is the one thing a twelve-hour face can
            // do that a list cannot.
            it.onShownDayChanged = { updateAlarmMarkers() }
            it.onCrownTap = { tidied ->
                // The winding crown tidies the whole scene, bubbles included.
                crownSound(tidied)
                healBubbleClocks()
                worldBubbles.dock()
            }
            // A knock hard enough to shed hands rattles the whole scene.
            it.onKnocked = { onDialKnocked() }
        }
        digitalView = root.findViewById(R.id.digital_view)
        sundialView = root.findViewById(R.id.sundial_view)
        hemisphereView = root.findViewById(R.id.hemisphere_view)
        // The world comes in over its dial each time it comes on — see
        // [HemisphereView.enter] — except on the desk, which says so.
        hemisphereView?.entersOpened = true
        // Only on the face it stands beside. On the others it is taken
        // out rather than hidden, as the three clocks not in use are: a
        // sky that is not looked at still runs its frames.
        deskSkyView = root.findViewById<ClockView>(R.id.desk_sky_view).let { sky ->
            if (face == Face.HEMISPHERE) {
                // Not to be knocked apart: the sky on its own card has
                // a toolbox to be put back with, and this one has not.
                // Which leaves it nothing to make a sound about, either
                // — it has no hands — so it is given nobody to tell.
                sky.shakeDropEnabled = false
                sky.skyOnly = true
                // What is behind the world beside it, so that the two
                // halves of the screen are one piece of space.
                sky.setBackgroundColor(HemisphereView.SPACE)
                sky
            } else {
                (sky.parent as? ViewGroup)?.removeView(sky)
                null
            }
        }
        // And the month beside the dial, only on the faces it stands
        // beside — the dial's, and the sundial's on its wall, see [Wall] —
        // taken out on the others for the same reason: a month nobody
        // looks at still asks for its marks.
        exhibitCalendarView = root.findViewById<CalendarPageView>(R.id.exhibit_calendar_view).let { month ->
            if (face == Face.ANALOG || face == Face.SUNDIAL) {
                // Only ever on a phone on its side: in the middle of its card.
                month.centred = true
                // Beside the wall, nothing to swipe and nothing to pinch.
                month.still = face == Face.SUNDIAL
                // Put up to be looked at: a day touched opens nothing —
                // see [Exhibit]. Its arrows still turn it.
                month.onMonthChanged = { refreshCalendarMarks() }
                month.onWeekStartChanged = { monday -> weekStartChanged(monday) }
                month
            } else {
                (month.parent as? ViewGroup)?.removeView(month)
                null
            }
        }
        bubbleLayer = root.findViewById(R.id.bubble_layer)
        worldBubbles.layer = bubbleLayer
        modeButton = root.findViewById<ImageButton>(R.id.mode_button).also {
            it.setOnClickListener { cycleMode() }
        }
        homeButtonRow = root.findViewById(R.id.home_button_row)
        // The four ways out of the clock, in the order the cards are laid
        // out: calendar left, alarms right, stopwatch below and the
        // countdown below and across. Every card the app has bar the
        // hourglass — which is what the middle button does — named on the
        // first screen, because the swipes were there all along and nothing
        // on screen said so.
        root.findViewById<ImageButton>(R.id.to_calendar_button)
            .setOnClickListener { goTo(Card.CALENDAR) }
        root.findViewById<ImageButton>(R.id.to_alarms_button)
            .setOnClickListener { goTo(Card.ALARM) }
        root.findViewById<ImageButton>(R.id.to_stopwatch_button)
            .setOnClickListener { goTo(Card.STOPWATCH) }
        root.findViewById<ImageButton>(R.id.to_countdown_button)
            .setOnClickListener { goTo(Card.REVERSE) }
        settingsButton = root.findViewById<ImageButton>(R.id.settings_button).also { button ->
            settingsRest = button.alpha
            button.setOnClickListener {
                // Opening our own settings is not "leaving the app": don't
                // fire up the countdown notification and floating bubble.
                openingSettings = true
                inOwnSettings = true
                // Told which clock is on the screen, which is not the
                // one stored when a widget has lent its face for a visit:
                // the settings are about the clock somebody is looking at.
                startActivity(
                    Intent(this, SettingsActivity::class.java)
                        .putExtra(SettingsActivity.EXTRA_FACE, face.key)
                )
            }
        }
        reassembleButton = root.findViewById<ImageButton>(R.id.reassemble_button).also { button ->
            button.setOnClickListener {
                reassembleEverything()
                showReassembleIfNeeded()
            }
        }
        alarmSetBanner = root.findViewById(R.id.alarm_set_banner)
        alarmSetLabel = root.findViewById(R.id.alarm_set_label)
        root.findViewById<Button>(R.id.alarm_set_confirm).setOnClickListener { confirmAlarmSet() }
        root.findViewById<Button>(R.id.alarm_set_cancel).setOnClickListener { exitAlarmSetMode() }

        takeAwayWhatThisFaceHasNot(root)
        applyPreferences()
        applyRow(row)
    }

    /**
     * Removes the cards this face does not have, and the ways to them.
     *
     * The page is inflated whole and then pruned, rather than laid out in
     * two versions: one layout that always holds every card is one place to
     * look when something is where it should not be, and the alternative is
     * two files that drift apart. What has to be right is that a card the
     * face has not got is gone *and* unreachable — a hidden card with a
     * live button to it is worse than either.
     */
    private fun takeAwayWhatThisFaceHasNot(root: View) {
        hideCardsThisFaceHasNot()
        // One of the two clocks comes out of the card altogether — taken
        // out rather than hidden, because a dial that is merely invisible
        // still asks for a frame a second and still holds the
        // accelerometer open waiting to be shaken. The object stays: the
        // stopwatch, the calendar and the sand all take their styling off
        // it, and a detached view answers those questions perfectly well.
        // Three clocks in the card and one of them stays. The other two
        // come out altogether rather than being hidden, because a dial
        // that is merely invisible still asks for a frame a second and
        // still holds the accelerometer open waiting to be shaken.
        val keep = when (face) {
            Face.ANALOG -> R.id.clock_view
            Face.DIGITAL -> R.id.digital_view
            Face.SUNDIAL -> R.id.sundial_view
            Face.HEMISPHERE -> R.id.hemisphere_view
        }
        if (keep != R.id.digital_view) {
            digitalView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            digitalView = null
        } else {
            digitalView?.visibility = View.VISIBLE
        }
        if (keep != R.id.sundial_view) {
            sundialView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            sundialView = null
        } else {
            sundialView?.visibility = View.VISIBLE
        }
        if (keep != R.id.hemisphere_view) {
            hemisphereView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            hemisphereView = null
        } else {
            hemisphereView?.visibility = View.VISIBLE
        }
        // The dial is the exception: the stopwatch, the calendar and the
        // sand all take their styling off it, and a detached view answers
        // those questions perfectly well — so it is detached rather than
        // dropped.
        if (keep != R.id.clock_view) {
            clockView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        }
        // And the ways in. A hidden card with a live button pointing at it
        // is the worse of the two failures: the finger lands, nothing
        // happens, and the app looks broken rather than deliberate.
        //
        // One line per door rather than a rule about the hourglass, which
        // is what this was: the hourglass was the only card that could go
        // missing until a face turned up with no alarm and no chronograph
        // at all, and then three buttons on the clock pointed at nothing.
        for ((card, button) in doorsFrom(root)) {
            if (card !in face.cards) button?.visibility = View.GONE
        }
    }

    /**
     * The sheet or dialog on screen, and the card it belongs to.
     *
     * A sheet is part of a card: the reminder editor belongs to the
     * calendar and the alarm editor to the alarm list, and neither has any
     * business standing over the clock. It could, because a tap opens one
     * at once and a swipe a moment later carries the card out from under
     * it — press a date, flick sideways, and the reminder editor rises over
     * the clock face like a window with no house.
     */
    private var openSheet: android.app.Dialog? = null
    private var openSheetCard: Card? = null

    /**
     * Shuts a sheet whose card has gone.
     *
     * Only when the card has actually changed: a sheet that opens a second
     * sheet — picking a sound, picking a repeat — is still on its own card
     * and must survive.
     */
    private fun closeSheetLeftBehind() {
        val sheet = openSheet ?: return
        if (openSheetCard == showingCard()) return
        openSheet = null
        openSheetCard = null
        if (sheet.isShowing) sheet.dismiss()
    }

    /** Which card is on the glass right now, if the pager is on one. */
    private fun showingCard(): Card? = Cards.on(Cards.pageAt(pager.currentItem, face), row, face)

    /**
     * Remembers a dialog and the card it was opened from, so it can be
     * taken away with the card.
     */
    internal fun ownSheet(dialog: android.app.Dialog) {
        openSheet = dialog
        openSheetCard = showingCard()
    }

    /**
     * Real movement, both ways. The sheet's own behavior does the sliding —
     * driving the content view by hand fought the dialog's internal
     * container and lost — and dismissWithAnimation makes tapping outside
     * or pressing back slide it back down instead of blinking it away.
     */
    private fun animateSheet(
        sheet: com.google.android.material.bottomsheet.BottomSheetDialog,
        content: View
    ) {
        ownSheet(sheet)
        sheet.dismissWithAnimation = true
        sheet.behavior.apply {
            skipCollapsed = true
            isFitToContents = true
        }
        // The dialog's own window animation slides the sheet in over about a
        // fifth of a second, and it was winning the race against ours — hence
        // the sheet still looking like it just appeared. Silencing it leaves
        // the climb below as the only entrance. Dismissal is untouched: it
        // rides the behaviour, not the window.
        sheet.window?.setWindowAnimations(0)
        // A sheet rises from the very bottom of the screen, gesture bar
        // included, so its last row needs the height of that bar under it.
        SystemChrome.padForBars(content, top = false)
        // Pushed down on the frame before the first one is drawn, not on the
        // show callback: that callback can land after a frame has already
        // gone out with the sheet sitting at its final place, and that stray
        // frame is the flicker — the sheet appearing, vanishing downwards and
        // climbing back.
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    val container = sheet.findViewById<View>(
                        com.google.android.material.R.id.design_bottom_sheet
                    ) ?: content
                    // Laid out by now, but a zero-length climb is exactly the
                    // abruptness we are chasing away, so fall back to the
                    // screen if it somehow is not.
                    // The sheet's own rounded background is the one that
                    // shows; the dialog's would square off the corners
                    // behind it.
                    container.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    val travel = (
                        if (container.height > 0) container.height
                        else resources.displayMetrics.heightPixels
                        ).toFloat()
                    container.translationY = travel
                    climb(container, travel)
                    return true
                }
            }
        )
    }

    /**
     * Walks a view up from [travel] pixels below its place, frame by frame.
     *
     * Deliberately not ViewPropertyAnimator: everything built on ValueAnimator
     * is multiplied by the system's animator duration scale, and on a phone
     * where that scale is off every duration collapses to zero — which is
     * exactly how this sheet behaved, appearing at once no matter how long the
     * animation was asked to last, while the calendar's slides and the sheet's
     * own descent (both hand-clocked or scroller-driven) kept animating fine.
     * Clocking it ourselves off uptime makes the climb immune to the setting.
     */
    private fun climb(view: View, travel: Float) {
        val start = SystemClock.uptimeMillis()
        // Matched to the descent, which the behaviour settles in about this
        // long: a sheet that takes longer to arrive than to leave feels slow.
        val duration = 400f
        val ease = android.view.animation.DecelerateInterpolator()
        val choreographer = android.view.Choreographer.getInstance()
        choreographer.postFrameCallback(object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val t = ((SystemClock.uptimeMillis() - start) / duration).coerceIn(0f, 1f)
                view.translationY = travel * (1f - ease.getInterpolation(t))
                if (t < 1f && view.isAttachedToWindow) {
                    choreographer.postFrameCallback(this)
                }
            }
        })
    }

    /**
     * Slides a card in or out vertically, hand-clocked.
     *
     * [direction] is where the card comes from and goes to: +1 below, -1
     * above, and 0 for no movement at all, which is what a diagonal gets —
     * the page underneath has already changed, so there is nothing to slide
     * away from and the hands carry the eye instead.
     *
     * Not a ValueAnimator, like everything else that moves here: the system
     * animator scale is off on the author's phone and anything on one
     * teleports.
     */
    private fun slideCard(view: View?, show: Boolean, direction: Float) {
        val target = view ?: return
        val token = (fadeTokens[target] ?: 0) + 1
        fadeTokens[target] = token
        if (!show && target.visibility == View.GONE) return
        val travel = (target.height.takeIf { it > 0 } ?: pager.height).toFloat()
        if (direction == 0f || travel <= 0f) {
            target.translationY = 0f
            target.alpha = shownAlpha(target)
            target.visibility = if (show) View.VISIBLE else View.GONE
            if (show) target.bringToFront()
            return
        }
        val from = if (show) travel * direction else 0f
        val to = if (show) 0f else -travel * direction
        target.translationY = from
        target.alpha = shownAlpha(target)
        if (show) {
            target.visibility = View.VISIBLE
            target.bringToFront()
        }
        val start = SystemClock.uptimeMillis()
        val ease = android.view.animation.AccelerateDecelerateInterpolator()
        val choreographer = android.view.Choreographer.getInstance()
        choreographer.postFrameCallback(object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (fadeTokens[target] != token) return
                val t = ((SystemClock.uptimeMillis() - start) / CARD_SLIDE_MS).coerceIn(0f, 1f)
                target.translationY = from + (to - from) * ease.getInterpolation(t)
                if (t < 1f && target.isAttachedToWindow) {
                    choreographer.postFrameCallback(this)
                } else {
                    target.translationY = 0f
                    if (!show) target.visibility = View.GONE
                }
            }
        })
    }

    /**
     * The dial that was on screen when a move began.
     *
     * Noted before anything changes, not looked up afterwards. Changing the
     * page fires onPageSelected, which calls carryFallenHands, which moves
     * lastVisibleDial on to the *arriving* dial — so by the time the cards
     * were swapped the outgoing face was already forgotten and every dial
     * was handed its own angles, with nowhere to travel. Which is exactly
     * what "the stopwatch appears out of nowhere" looks like.
     */
    private var handOverSource: ClockView? = null

    /** Hands the outgoing dial's angles to the incoming one. */
    private fun handOverHands() {
        val from = handOverSource ?: lastVisibleDial ?: return
        handOverSource = null
        val to = visibleDial()
        if (to != null && to !== from) to.handOverFrom(from)
    }

    private fun fadeCard(
        view: View?,
        show: Boolean,
        durationMs: Float = CARD_FADE_MS,
        raise: Boolean = true
    ) {
        val target = view ?: return
        val full = shownAlpha(target)
        if (show && target.visibility == View.VISIBLE && target.alpha == full) return
        if (!show && target.visibility == View.GONE) return
        if (show && target.visibility != View.VISIBLE) {
            target.alpha = 0f
            target.visibility = View.VISIBLE
            // Both cards are on screen while they dissolve, stacked in the
            // same frame. The arriving one goes on top so that a tap during
            // those few hundred milliseconds reaches the card being asked
            // for, not the ghost of the one leaving. Not for the bubble layer,
            // which lives inside a card and must stay under its buttons.
            if (raise) target.bringToFront()
        }
        val from = target.alpha
        val to = if (show) full else 0f
        val start = SystemClock.uptimeMillis()
        val ease = android.view.animation.AccelerateDecelerateInterpolator()
        val choreographer = android.view.Choreographer.getInstance()
        // One token per card, not one for all of them: six cards cross-fade at
        // the same time on every mode change, and a single shared counter meant
        // each new call killed the five before it — only the last card moved.
        val token = (fadeTokens[target] ?: 0) + 1
        fadeTokens[target] = token
        choreographer.postFrameCallback(object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                // A newer fade on this card cancels the older one, so a fast
                // flick between modes cannot leave a card half-faded.
                if (fadeTokens[target] != token) return
                val t = ((SystemClock.uptimeMillis() - start) / durationMs).coerceIn(0f, 1f)
                target.alpha = from + (to - from) * ease.getInterpolation(t)
                if (t < 1f && target.isAttachedToWindow) {
                    choreographer.postFrameCallback(this)
                    return
                }
                if (!show) target.visibility = View.GONE
                // Done: drop the bookkeeping so the map does not hold on to
                // page views the pager has since thrown away.
                fadeTokens.remove(target)
            }
        })
    }

    /**
     * How opaque a card is when fully shown. Normally solid — but the alarms
     * card is dimmed at night, where the clock is — see
     * [Face.goesDownAtNight] — and the fade has to land on that value instead
     * of undoing it.
     */
    private fun shownAlpha(view: View): Float =
        if (view === alarmsContainer && appliedNightLook && face.goesDownAtNight && !alarmsInked) NIGHT_DIM_ALPHA else 1f

    private val fadeTokens = HashMap<View, Int>()

    /** Reflects the current countdown duration on the S3 preset buttons. */
    private fun syncS3DurationChecks() {
        val group = s3DurationGroup ?: return
        updatingDurationChecks = true
        when (if (countdownRunning) countdownTotalMs else countdownRemainingMs) {
            3 * 60_000L -> group.check(R.id.s3_d3)
            5 * 60_000L -> group.check(R.id.s3_d5)
            10 * 60_000L -> group.check(R.id.s3_d10)
            15 * 60_000L -> group.check(R.id.s3_d15)
            else -> group.clearChecked()
        }
        updatingDurationChecks = false
    }

    // -------------------------------------------------------------- alarms

    /**
     * The cards themselves live in AlarmCards. What stays here is the data
     * and the editor; these delegates keep the rest of the file reading as
     * it did, and are the whole of the seam.
     */
    private fun miniDial(hour: Int, minute: Int): ClockView = alarmCards.miniDial(hour, minute)

    private fun weekdayOrder(): List<Int> = alarmCards.weekdayOrder()

    private fun weekdayLetters(): List<String> = alarmCards.weekdayLetters()

    private fun soundLabel(sound: String): String = alarmCards.soundLabel(sound)

    private fun leadLabel(minutes: Int): String = alarmCards.leadLabel(minutes)

    private val leadChoicesList: List<Int> get() = alarmCards.leadChoicesList

    private fun pickFromList(
        titleRes: Int,
        labels: List<String>,
        checked: Int,
        onPicked: (Int) -> Unit
    ) = alarmCards.pickFromList(titleRes, labels, checked, onPicked)

    private fun pickSound(current: String, allowCustom: Boolean, onPicked: (String) -> Unit) =
        alarmCards.pickSound(current, allowCustom, onPicked)

    /** C-1's editor, which lives in its own file; this is the way in. */
    private fun showReminderSheet(
        existing: Reminder?,
        year: Int,
        month: Int,
        day: Int,
        seed: ReminderDraft? = null
    ) = reminderSheet.show(existing, year, month, day, seed)

    /** C1's editor, which lives in its own file; this is the way in. */
    private fun showAlarmSheet(alarm: Alarm, seed: Alarm? = null) =
        alarmSheet.show(alarm, seed)

    /** For the tests: the card builder, which decides the marks on a row. */
    internal fun alarmCardsForTest(): AlarmCards = alarmCards

    /**
     * For the tests: wind [alarm]'s time to [hour]:[minute] the way the dial
     * does, and hand back the draft the sheet would reopen with.
     *
     * The whole point being what it does *not* touch. Winding used to write
     * straight onto the stored alarm, which is why pulling the sheet down
     * afterwards asked nothing and kept nothing.
     */
    internal fun windAndConfirmForTest(alarm: Alarm, hour: Int, minute: Int): Alarm {
        val draft = alarm.copy(extraTimes = alarm.extraTimes.toMutableList())
        dialJob = DialJob.AlarmTime(alarm, draft, isNew = false, timeIndex = 0)
        alarmWorkingMs = (hour * 60L + minute) * 60_000L
        confirmAlarmSet()
        return draft
    }

    /**
     * For the tests: start setting a time the way the alarm sheet does,
     * and hand back the draft the confirm will write into.
     */
    internal fun windAlarmForTest(hour: Int, minute: Int): Alarm {
        val alarm = Alarm(id = 1, hour = hour, minute = minute, enabled = true, sound = "")
        val draft = alarm.copy(extraTimes = alarm.extraTimes.toMutableList())
        startDial(
            DialJob.AlarmTime(alarm, draft, isNew = false, timeIndex = 0),
            (hour * 3600L + minute * 60L) * 1000L
        )
        return draft
    }

    /** For the tests: open the alarm editor on an alarm. */
    internal fun showAlarmSheetForTest(alarm: Alarm) = showAlarmSheet(alarm)

    /** For the tests: the tick under the banner. */
    internal fun confirmAlarmSetForTest() = confirmAlarmSet()

    /** For the tests: the reset pusher on the countdown. */
    internal fun resetCountdownForTest() = resetCountdown()

    /** For the tests: how long the countdown has left. */
    internal fun countdownRemainingForTest(): Long = countdownRemaining()

    /**
     * For the tests: start a countdown of [ms] on whichever card is showing.
     *
     * The pusher would do it too, but through three views and a page
     * change — and what is on trial is the accelerometer, not the buttons.
     */
    internal fun startCountdownForTest(ms: Long) {
        // Through setTo, the way winding the hands does it. Writing the
        // total and the end time by hand left the remaining time at
        // whatever it had been, and startOrStop then started *that*.
        countdown.setTo(ms)
        if (countdown.remainingMs > 0L) lastCountdownMs = countdown.remainingMs
        countdown.startOrStop()
    }

    /**
     * For the tests: wind the countdown to [ms] and let go of the hand.
     *
     * Through the very callback the dial invokes on release, so that what
     * is on trial is the wiring and not a copy of it kept alongside.
     */
    internal fun windCountdownForTest(ms: Long) {
        countdownClockView?.onChronoAdjusted?.invoke(ms)
    }

    /** For the tests: the length the crown would give back. */
    internal fun lastCountdownForTest(): Long = lastCountdownMs

    /** For the tests: the dial on the countdown card. */
    internal fun countdownForTest(): ClockView? = countdownClockView

    /**
     * For the tests: taps a day of the month shown on the calendar,
     * returning the day it stands for.
     */
    internal fun markCycleForTest(day: Int): Int {
        val cal = calendarView ?: return 0
        markCycleOn(cal.shownYear, cal.shownMonth1, day)
        return Cycle.epochDay(cal.shownYear, cal.shownMonth1, day)
    }

    /**
     * For the tests: picks an alarm card up, the way a long press does.
     *
     * Through the drag helper rather than by calling the callback, so what
     * is measured is the card as the helper leaves it.
     */
    internal fun dragAlarmCardForTest(
        list: RecyclerView,
        card: android.view.View
    ) {
        alarmDragHelper?.startDrag(list.getChildViewHolder(card))
    }

    /** For the tests: the alarms this activity is holding. */
    internal fun alarmsForTest(): List<Alarm> = alarms

    /** For the tests: how many alarms there are. */
    internal fun alarmCountForTest(): Int = alarms.size

    /**
     * For the tests: an alarm made only to be given a time, and a time
     * asked for it, the way the + on the list does it.
     */
    internal fun windNewAlarmForTest(hour: Int, minute: Int): Alarm {
        val alarm = Alarm(id = 9_001, hour = hour, minute = minute, enabled = true, sound = "")
        alarms.add(alarm)
        val draft = alarm.copy(extraTimes = alarm.extraTimes.toMutableList())
        startDial(DialJob.AlarmTime(alarm, draft, isNew = true, timeIndex = 0), (hour * 3600L + minute * 60L) * 1000L)
        return draft
    }

    /** For the tests: a new reminder's editor, on a day. */
    internal fun showReminderSheetForTest(year: Int, month: Int, day: Int) = showReminderSheet(null, year, month, day)

    /** For the tests: an existing reminder's editor, the reminder put on the calendar first. */
    internal fun showReminderSheetForTest(existing: Reminder) {
        reminders.add(existing)
        showReminderSheet(existing, existing.year, existing.month, existing.day)
    }

    /** For the tests: the reminders. */
    internal fun remindersForTest(): List<Reminder> = reminders

    /** For the tests: whether a time is being set. */
    internal fun settingForTest(): Boolean = dialJob != null

    /** For the tests: the sheet on screen, if any. */
    internal fun openSheetForTest(): android.app.Dialog? = openSheet?.takeIf { it.isShowing }

    /** For the tests: how loud the seconds tick would be right now. */
    internal fun tickLevelForTest(): Float = tickLevel()

    /** For the tests: and the beep's. */
    internal fun beepLevelForTest(): Float = beepLevel()

    /** For the tests: repaint the alarms card from the list as it stands. */
    internal fun refreshAlarmsForTest() = refreshAlarmsUi()

    /** For the tests: the switch on an alarm card, pressed. */
    internal fun toggleAlarmForTest(alarm: Alarm, checked: Boolean) = toggleAlarm(alarm, checked)

    /** For the tests: put the app on a given card. */
    internal fun showCardForTest(card: Card) {
        row = card.row
        pager.setCurrentItem(Cards.positionOf(card.page, face), false)
        // The pager only swaps pages once it has been laid out again, and a
        // picture taken before that is a picture of the page it was on.
        pager.measure(
            View.MeasureSpec.makeMeasureSpec(pager.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pager.height, View.MeasureSpec.EXACTLY)
        )
        pager.layout(pager.left, pager.top, pager.right, pager.bottom)
        keepScreenAwake()
    }

    /**
     * For the tests: the main dial, so a picture can be taken of it.
     *
     * Not a bare `!!`. The dial was once found missing straight after the
     * activity was set up, once in a few hundred runs, and a null pointer
     * says nothing about why. This says everything the moment knows: the
     * face, whether the page that holds the dial was ever built, whether
     * this instance was rebuilt on the way in and for what reason, and
     * whether it is already on its way out.
     */
    internal fun clockForTest(): ClockView = clockView ?: throw IllegalStateException(
        "no dial: face=$face borrowed=$borrowedFace pages=${pager.adapter?.itemCount}" +
            " children=${pager.childCount} current=${pager.currentItem}" +
            " attached=${pager.isAttachedToWindow} laidOut=${pager.isLaidOut}" +
            " finishing=$isFinishing destroyed=$isDestroyed" +
            " lastRecreate=$lastRecreateReason inFront=$inFront" +
            " uiMode=${resources.configuration.uiMode} lastUiMode=$lastUiMode"
    )

    /**
     * Why an instance of this screen was last thrown away and built again,
     * for [clockForTest]. Static, because the instance that was thrown
     * away is not the one that gets asked.
     */
    private fun recreateFor(reason: String) {
        lastRecreateReason = "$reason@${System.currentTimeMillis()}"
        rebuildAskedAt = SystemClock.uptimeMillis().coerceAtLeast(1L)
        // The clock that is going is not painted again on its way out.
        // Coming back from the settings it was drawn once more — a whole
        // frame of the face that had just been changed — before the one
        // that had been asked for was so much as started.
        pager.visibility = View.INVISIBLE
        recreate()
    }

    /** For the tests: whether this instance was built behind another screen. */
    internal fun builtBehindForTest(): Boolean = behind

    /** How many times this instance has arrived in front of somebody. */
    private var arrivals = 0

    /** For the tests: that count. */
    internal fun arrivalsForTest(): Int = arrivals

    /** For the tests: the face a widget has lent, if one has. */
    internal fun borrowedFaceForTest(): Face? = borrowedFace

    /** For the tests: how many of the clock's sounds a call has kept quiet. */
    internal fun hushedForTest(): Int = chimePlayer.hushedCount

    /** For the tests: asks for a rebuild the way everything here does. */
    internal fun askToBeRebuiltForTest(reason: String) = recreateFor(reason)

    /** For the tests: the settings button, pressed. */
    internal fun openSettingsForTest() {
        settingsButton?.performClick()
    }

    /** For the tests: whether the pages are on the glass. */
    internal fun pagesShownForTest(): Boolean = pager.visibility == View.VISIBLE

    /** For the tests: how many pages have been built. */
    internal fun pagesBuiltForTest(): Int =
        (pager.getChildAt(0) as? ViewGroup)?.childCount ?: 0

    /** For the tests: which face this screen was built for. */
    internal fun faceForTest(): Face = face

    /** For the tests: whether a card the face has not got is on the glass. */
    internal fun cardShowingForTest(card: Card): Boolean =
        containerOf(card)?.visibility == View.VISIBLE

    /** For the tests: the button that goes up to the hourglass. */
    internal fun modeButtonForTest(): View? = modeButton

    /** For the tests: ask to go somewhere, and see whether the app agrees. */
    internal fun goToForTest(card: Card) = goTo(card)

    /** For the tests: the pictures of a card being left, fading over the screen, by name. */
    internal fun picturesForTest(): List<android.widget.ImageView> = pictures.toList()

    /** For the tests: which card the pager and the row between them name. */
    internal fun showingCardForTest(): Card? = showingCard()

    /** For the tests: the clock with no hands, when this face has one. */
    internal fun digitalForTest(): DigitalClockView? = digitalView

    /** For the tests: whether the dial is still in the layout at all. */
    internal fun dialIsInTheCardForTest(): Boolean = clockView?.parent != null

    /** For the tests: the shadow, on the face that is one. */
    internal fun sundialForTest(): SundialView? = sundialView

    /** For the tests: the world, on the face that is one. */
    internal fun hemisphereForTest(): HemisphereView? = hemisphereView

    /** For the tests: the sky where the calendar would be. */
    internal fun orreryCardForTest(): ClockView? = orreryCardView

    /** For the tests: the weather's card, on the face that has one. */
    internal fun weatherCardForTest(): WeatherCardView? = weatherCardView

    /** And the month page, which is gone on the face that swaps it. */
    internal fun calendarViewForTest(): CalendarPageView? = calendarView

    // ------------------------------------------------------ which way north

    /**
     * The phone's own bearing, for the dial you hold up at the sun.
     *
     * The rotation vector rather than the raw magnetometer: the platform
     * already fuses the compass with the gyroscope and the accelerometer,
     * and doing that by hand is how an app ends up with a needle that
     * swings when you walk. Registered only while the face wants it and
     * the app is in front, and at the slowest rate the system offers — the
     * arrow is telling you which way to turn, not steering a boat.
     */
    private var bearingListener: android.hardware.SensorEventListener? = null

    /**
     * Whether this screen is between its onResume and its onPause, the
     * only stretch in which it keeps a sensor registered.
     *
     * Its own, and not [inFront], which is shared by every instance and
     * read by the bells. While a screen is rebuilt, the old one and the
     * new one overlap.
     */
    private var sensorsAllowed = false

    /**
     * Unregisters the bearing and forgets the listener.
     *
     * Forgetting it matters as much as unregistering it: [listenForBearing]
     * takes a listener it still holds for one that is still registered,
     * and would never register again.
     *
     * The faces keep the last bearing they were given. A paused screen can
     * still be on show, beside another app, and an arrow that snapped to
     * nothing there would be wrong in a new way. The next reading after
     * the resume replaces it whole: nothing smooths a bearing.
     */
    private fun letGoOfBearing() {
        bearingListener?.let { sensorManager?.unregisterListener(it) }
        bearingListener = null
    }

    /** Whether the turning world is being pointed rather than nailed. */
    private fun worldIsPointing(): Boolean =
        hemisphereView != null &&
            prefs.getBoolean(Prefs.HEMISPHERE_COMPASS, false) &&
            DayNight.hasFix()

    private fun listenForBearing(wanted: Boolean) {
        val sensors = sensorManager ?: return
        if (!wanted) {
            letGoOfBearing()
            sundialView?.phoneBearing = null
            sundialView?.phoneOrientation = null
            // And the world goes back to wherever the setting nails the
            // sun, rather than keeping the last bearing it happened to
            // hear before the switch went off.
            //
            // Set here rather than by asking the preferences to be applied
            // again, which is where the two of them called each other
            // round and round until the stack ran out.
            hemisphereView?.sunAt = prefs.getInt(Prefs.HEMISPHERE_SUN_AT, 0).toDouble()
            return
        }
        // Not outside onResume and onPause. The preferences are applied at
        // other moments too: when a page is bound on a screen rebuilt behind
        // another, or when a permission's answer arrives before the resume.
        // The resume asks again.
        if (!sensorsAllowed) return
        if (bearingListener != null) return
        val sensor = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
            ?: return
        val phoneMatrix = FloatArray(9)
        val matrix = FloatArray(9)
        val angles = FloatArray(3)
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                // The phone's frame, then the picture's: the bearing is where
                // the top of what is on the screen points, and the plate is
                // held as the screen is — see [ScreenAxes].
                android.hardware.SensorManager.getRotationMatrixFromVector(phoneMatrix, event.values)
                ScreenAxes.remap(screenRotation(), phoneMatrix, matrix)
                android.hardware.SensorManager.getOrientation(matrix, angles)
                val degrees = (Math.toDegrees(angles[0].toDouble()) + 360.0) % 360.0
                sundialView?.phoneBearing = degrees
                // And the whole matrix, which says how it is being held
                // rather than only which way it is turned — see
                // [Sundial.shadowOnPlate]. Copied, because this one is
                // written over on every reading.
                sundialView?.phoneOrientation = matrix.copyOf()
                // The same reading, doing a different job: on the sundial
                // it is an arrow saying which way to turn, and on the
                // world it turns the picture so the sun on screen is the
                // sun in the sky — see [Hemisphere.sunAtFrom].
                hemisphereView?.let { world ->
                    if (!DayNight.hasFix()) return@let
                    val sun = SolarTime.position(
                        DayNight.latitudeNow(), DayNight.longitudeNow(), TimeKeeper.nowMs()
                    )
                    world.sunAt = Hemisphere.sunAtFrom(degrees, sun.azimuthDeg)
                }
            }

            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(
            listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI
        )
        bearingListener = listener
    }

    /** For the tests: the bearing's listener, while there is one. */
    internal fun bearingListenerForTest(): android.hardware.SensorEventListener? = bearingListener

    /** For the tests: the preferences applied again, at a moment of their choosing. */
    internal fun applyPreferencesForTest() = applyPreferences()

    /** For the tests: the sand on the hourglass's card. */
    internal fun sandForTest(): SandHourglassView? = s3Sand

    /** For the tests: the little world clocks floating over it. */
    internal fun worldClocksForTest(): List<ClockView> = worldBubbles.clocksForTest()

    /** For the tests: the same cities, on the face that stacks them. */
    internal fun worldLadderForTest(): List<WorldClocks.City> =
        digitalView?.cities.orEmpty()

    /** For the tests: the bubbles themselves, to be told something directly. */
    internal fun worldBubblesForTest(): WorldBubbles = worldBubbles

    /** For the tests: the numerals the month page is actually writing in. */
    internal fun calendarNumeralsForTest(): ClockView.NumeralStyle? = calendarView?.numeralStyle

    /** For the tests: the theme the calendar is actually drawing with. */
    internal fun calendarThemeForTest(): ClockTheme? = calendarView?.theme

    /** For the tests: what the calendar has been told about the sky. */
    internal fun calendarSkyForTest(): Map<Int, SkyEvents.Kind> =
        calendarView?.skyDays ?: emptyMap()

    /** For the tests: which month the calendar is showing. */
    internal fun calendarYearForTest(): Int = calendarView?.shownYear ?: 0
    internal fun calendarMonthForTest(): Int = calendarView?.shownMonth1 ?: 0

    /** For the tests: what the calendar has been told about the cycle. */
    internal fun calendarCyclePhasesForTest(): Map<Int, Cycle.Phase> =
        calendarView?.cyclePhases ?: emptyMap()

    /** For the tests: whether the toolbox is being offered. */
    internal fun reassembleShowing(): Boolean =
        reassembleButton?.visibility == View.VISIBLE

    /** And the same one, on the page the solar system has to itself. */
    internal fun orreryToolboxShowing(): Boolean =
        orreryToolbox?.visibility == View.VISIBLE

    /** For the tests: work out whether either toolbox is wanted, now. */
    internal fun showReassembleForTest() = showReassembleIfNeeded()

    /** The same, for the tests: saving is the step that lost two settings. */
    internal fun commitDraftForTest(target: Alarm, draft: Alarm, isNew: Boolean) =
        commitDraft(target, draft, isNew)

    /**
     * Copies a sheet draft back onto the real alarm (adding it if new).
     *
     * Every field at once, rather than a list of assignments. The list was
     * a field per line and it was wrong the moment an alarm grew a new
     * one: the mission and the gradual sunrise were added, nobody added
     * them here, and the result was two settings that could be chosen and
     * not saved — you picked "straight on", pressed save, and the row came
     * back saying thirty seconds, because the draft had been thrown away.
     *
     * The same mistake, in the same week, as the two counts dropped on the
     * way through the alarm chain. So this one stops being a list.
     */
    private fun commitDraft(target: Alarm, draft: Alarm, isNew: Boolean) {
        // The id belongs to the alarm and never to the draft; the switch is
        // the alarm's too, since renaming a sleeping alarm must not wake it,
        // and a new one arrives switched on.
        val merged = draft.copy(
            id = target.id,
            enabled = if (isNew) true else target.enabled,
            // A one-off whose hours have been changed starts again, each of
            // them still to ring, which is what the sheet was saying when
            // it was closed. One that was only given another name goes on
            // from where it had got to — see [Alarm.armedAt].
            armedAt = if (draft.allTimes() == target.allTimes()) target.armedAt else 0L,
            // copy() is shallow, and this one is a list the draft still holds.
            extraTimes = draft.extraTimes.toMutableList()
        )
        val at = alarms.indexOfFirst { it.id == target.id }
        if (at >= 0) alarms[at] = merged else alarms.add(merged)
        persistAlarms()
    }

    /** Every dial tidy again, and the bubbles docked with them. */
    private fun reassembleEverything() {
        prefs.edit().putFloat(Prefs.DIAL_SCALE, 1f).apply()
        digitalView?.reassembleAll()
        clockView?.reassembleAll()
        orreryCardView?.reassembleAll()
        countdownClockView?.reassembleAll()
        stopwatchClockView?.reassembleAll()
        worldBubbles.reassembleAll()
        healBubbleClocks()
        worldBubbles.dock()
    }

    /**
     * Off to C0 to wind the hands, whatever it is we are winding.
     *
     * One departure for all four jobs. It used to be four copies of the same
     * four lines with a different set of fields poked before each — which is
     * how one of them came to clear a flag the exit still needed.
     */
    private fun startDial(job: DialJob, startMs: Long, magnetOrigin: Long = 0L) {
        if (!face.setsTimes) return
        if (face.typesTimes) {
            dialJob = job
            dialMagnetOrigin = magnetOrigin
            alarmWorkingMs = startMs
            typeTheTime(job, startMs)
            return
        }
        // You cannot wind a time onto hands that are lying at the bottom of
        // the dial, and from this screen there is no way to pick them up:
        // the crown and the panic button are both gone while setting. The
        // only route was out, tidy up, and come back — so the dial tidies
        // itself on the way in. Knocking the hands off is a game; being
        // unable to set an alarm is not.
        if (sceneIsDisarranged()) reassembleEverything()
        dialJob = job
        dialMagnetOrigin = magnetOrigin
        alarmWorkingMs = startMs
        row = Row.MIDDLE
        keepScreenAwake()
        // On the stage a time is set where the clock stands, and the stage
        // is put back as it was after, rather than the alarms' own card:
        // the digits brought on if the month beside the alarms was
        // showing — see [Stage]. Beside the dial, the dial is on the screen.
        settingFrom = if (exhibit) Stage.rest(face, Math.round(stage)) else null
        if (exhibit && face == Face.DIGITAL && settingFrom != Stage.DIGITS) settleStage(stage, Math.round(stage) + 1)
        pager.currentItem = Cards.positionOf(PAGE_HOME, face)
        applyAlarmSetUi()
    }

    /** The stand the stage was at when a time began to be set from it, to put it back at after. */
    private var settingFrom: Int? = null

    /**
     * The hands are where you want them. Each job knows what to do with the
     * value, and the `when` is exhaustive: a fifth kind of job cannot be
     * added without answering here.
     */
    private fun confirmAlarmSet() {
        val job = dialJob ?: return
        // Wrap into a day so over/under-winding still lands on a valid time.
        val dayMs = 86_400_000L
        val ms = ((alarmWorkingMs % dayMs) + dayMs) % dayMs
        val hour = (ms / 3_600_000L).toInt()
        val minute = (ms / 60_000L % 60L).toInt()
        dialJob = when (job) {
            is DialJob.AlarmTime -> {
                // Into the draft and *only* into the draft. The sheet edits a
                // copy and nothing is committed until Save — and the time
                // used to be the one field that broke that rule, writing
                // itself straight onto the real alarm on the way back.
                //
                // Which is why winding a time and then pulling the sheet
                // down asked nothing and kept nothing: the draft and the
                // stored alarm already agreed, so there was no unsaved
                // change to warn about, and the one place the new time
                // lived was a draft nobody was going to commit.
                job.draft.setTime(job.timeIndex, hour, minute)
                job
            }
            is DialJob.AlarmLength -> {
                val (h, m) = job.draft.timeAt(0)
                job.draft.durationMinutes = spanFrom(h * 60 + m)
                job
            }
            is DialJob.ReminderTime -> job.copy(draft = job.draft.copy(hour = hour, minute = minute))
            is DialJob.ReminderLength ->
                job.copy(
                    draft = job.draft.copy(
                        duration = spanFrom(job.draft.hour * 60 + job.draft.minute)
                    )
                )
        }
        exitAlarmSetMode()
    }

    /**
     * How long the hands have been carried past [startMinutes], in minutes.
     *
     * The length dial starts at the thing's own hour, so what is wound is
     * the moment it ends and the length is the distance between them. Wound
     * backwards past its start it wraps forward a whole day rather than
     * going negative, because an event cannot last minus twenty minutes.
     */
    private fun spanFrom(startMinutes: Int): Int {
        val wound = (alarmWorkingMs / 60_000L).toInt()
        return (((wound - startMinutes) % 1440) + 1440) % 1440
    }

    /**
     * Done with the dial, confirmed or not. Every job goes back to the sheet
     * it left, on the card that sheet belongs to — which is the whole of what
     * the last two bug reports were about.
     */
    private fun exitAlarmSetMode() {
        val job = dialJob
        dialJob = null
        // An alarm that only existed so the dial had a target, and never got
        // a time confirmed, was never really created. Confirming clears the
        // flag above, so only a cancelled one is still marked new here.
        if (job is DialJob.AlarmTime && job.isNew) {
            if (alarms.removeAll { it.id == job.draft.id }) persistAlarms()
        }
        applyAlarmSetUi()
        val from = settingFrom
        settingFrom = null
        if (from != null && exhibit) {
            // Back the way the digits came on.
            if (face == Face.DIGITAL && from != Stage.DIGITS) settleStage(stage, Math.round(stage) - 1)
        } else {
            pager.currentItem = Cards.positionOf(
                when (job) {
                    is DialJob.ReminderTime, is DialJob.ReminderLength -> PAGE_LEFT
                    else -> PAGE_RIGHT
                },
                face
            )
        }
        when (job) {
            is DialJob.AlarmTime -> showAlarmSheet(job.target, job.draft)
            is DialJob.AlarmLength -> showAlarmSheet(job.target, job.draft)
            is DialJob.ReminderTime, is DialJob.ReminderLength -> {
                val d = if (job is DialJob.ReminderTime) job.draft
                else (job as DialJob.ReminderLength).draft
                showReminderSheet(d.existing, d.year, d.month, d.day, d)
            }
            null -> Unit
        }
    }

    private var backOutOfSetMode: androidx.activity.OnBackPressedCallback? = null

    /**
     * A time typed rather than wound, on the face with no hands to wind —
     * see [Face.typesTimes].
     *
     * "En el Hemisférico (globo) debería usarse el teclado." The keypad,
     * in the clock's own twelve or twenty-four hours, starting at the time
     * being changed — for a length, at the time it ends. Its OK is the
     * tick under the banner and its cancel the cross, so the sheet it came
     * from comes back either way, and an alarm made only to be given a
     * time goes if it is not given one. The world used to borrow the
     * analogue dial for this and wind it.
     */
    private fun typeTheTime(job: DialJob, startMs: Long) {
        val dayMs = 86_400_000L
        val day = ((startMs % dayMs) + dayMs) % dayMs
        val picker = com.google.android.material.timepicker.MaterialTimePicker.Builder()
            .setInputMode(com.google.android.material.timepicker.MaterialTimePicker.INPUT_MODE_KEYBOARD)
            .setTimeFormat(
                if (prefs.getBoolean(Prefs.HOUR_24, true)) com.google.android.material.timepicker.TimeFormat.CLOCK_24H
                else com.google.android.material.timepicker.TimeFormat.CLOCK_12H
            )
            .setHour((day / 3_600_000L).toInt())
            .setMinute((day / 60_000L % 60L).toInt())
            .setTitleText(
                when {
                    job.isLength -> R.string.set_duration_until
                    job is DialJob.ReminderTime -> R.string.set_reminder_time
                    else -> R.string.set_alarm_time
                }
            )
            .build()
        picker.addOnPositiveButtonClickListener { typed(picker.hour, picker.minute) }
        picker.addOnNegativeButtonClickListener { if (dialJob != null) exitAlarmSetMode() }
        picker.addOnCancelListener { if (dialJob != null) exitAlarmSetMode() }
        picker.show(supportFragmentManager, TYPED_TIME)
    }

    /** The time on the keypad, taken as the hands would have been. */
    private fun typed(hour: Int, minute: Int) {
        if (dialJob == null) return
        alarmWorkingMs = (hour * 60L + minute) * 60_000L
        confirmAlarmSet()
    }

    /** For the tests: a time typed and its OK pressed. */
    internal fun typedTimeForTest(hour: Int, minute: Int) {
        (supportFragmentManager.findFragmentByTag(TYPED_TIME) as? androidx.fragment.app.DialogFragment)?.dismiss()
        typed(hour, minute)
    }

    private fun applyAlarmSetUi() {
        val active = dialJob != null
        // While a time is set, the swipe is nobody's: not the pager's, and
        // not the stage's, which would take the clock off the screen.
        (clockContainer as? StageLayout)?.listener = if (exhibit && !active) stageListener else null
        backOutOfSetMode?.isEnabled = active
        alarmSetBanner?.visibility = if (active) View.VISIBLE else View.GONE
        alarmSetLabel?.setText(
            when {
                dialJob?.isLength == true -> R.string.set_duration
                dialJob is DialJob.ReminderTime -> R.string.set_reminder_time
                else -> R.string.set_alarm_time
            }
        )
        pager.isUserInputEnabled = !active
        applyRow(row)
    }

    /**
     * Puts the cards in order — by the clock, or by hand.
     *
     * Which of the two, and what each means, lives in [AlarmOrder]. It used
     * to be chronological and nothing else, which is right until somebody
     * drags a card: a list that re-sorts itself after every drag makes
     * dragging a thing you do and then watch being undone.
     */
    private fun sortAlarms() = AlarmOrder.sort(alarms)

    /**
     * Catches the screen up with whatever changed the lists while this
     * activity was away — the assistant adding an alarm, a one-shot retiring
     * itself when it rang.
     *
     * There is nothing to re-read any more: it is the same list they changed.
     * What is left is to put it back in order and repaint, which is all this
     * ever really needed to do. It used to reload from disk into a private
     * copy, which was the patch for the bug that a single owner removes.
     */
    private fun refreshFromStores() {
        sortAlarms()
        refreshAlarmsUi()
        refreshCalendarMarks()
    }

    @Suppress("NotifyDataSetChanged")
    /**
     * Takes hold of an alarm card and carries it up or down the list.
     *
     * Long press to pick one up, which is the gesture everything else on a
     * phone uses for it, and which leaves an ordinary press and an ordinary
     * scroll alone. The card lifts while it is held, because a card being
     * carried and a card sitting still have to look different or the
     * gesture reads as the list having gone wrong.
     *
     * The list stops sorting itself the moment anything is dropped
     * somewhere new — see [AlarmOrder].
     */
    private fun attachAlarmDrag(list: RecyclerView) {
        alarmDragHelper = androidx.recyclerview.widget.ItemTouchHelper(
            object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
                androidx.recyclerview.widget.ItemTouchHelper.UP or
                    androidx.recyclerview.widget.ItemTouchHelper.DOWN,
                // Nothing sideways. A card swiped off the list would be an
                // alarm deleted by a gesture that is one slip from a page
                // change, and this app is somebody's morning.
                0
            ) {
                override fun onMove(
                    recycler: RecyclerView,
                    holder: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder
                ): Boolean {
                    val from = holder.bindingAdapterPosition
                    val to = target.bindingAdapterPosition
                    if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) {
                        return false
                    }
                    AlarmOrder.moved(alarms, from, to)
                    alarmCards.adapter.notifyItemMoved(from, to)
                    return true
                }

                override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) = Unit

                // Not on the stage, where the list is only switches — see
                // [dressTheAlarms].
                override fun isLongPressDragEnabled(): Boolean = !alarmsLent()

                override fun onSelectedChanged(
                    holder: RecyclerView.ViewHolder?,
                    actionState: Int
                ) {
                    super.onSelectedChanged(holder, actionState)
                    // Lifted, not enlarged. Scaling a card up made it wider
                    // than the row it lives in, and a list clips its
                    // children — so the card being carried had its own
                    // edges sliced off, which is the one card you are
                    // looking at. The lift is the helper's own shadow,
                    // which cannot be clipped because it is not size.
                    if (actionState ==
                        androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG
                    ) {
                        performHapticFeedbackOnList(list)
                    }
                }

                override fun clearView(recycler: RecyclerView, holder: RecyclerView.ViewHolder) {
                    super.clearView(recycler, holder)
                    // Written down when it is put down, not on every step of
                    // the way: a drag across six cards is one decision.
                    persistAlarms()
                    refreshAlarmsUi()
                }
            }
        )
        alarmDragHelper?.attachToRecyclerView(list)
    }

    /** The thing that carries an alarm card up and down the list. */
    private var alarmDragHelper: androidx.recyclerview.widget.ItemTouchHelper? = null

    private fun performHapticFeedbackOnList(list: RecyclerView) {
        list.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    /**
     * The switch on an alarm card.
     *
     * Turning a repeating alarm off is nearly always about one morning —
     * a day off, a late night — and it is also the commonest way to miss
     * the morning after, because nobody remembers to put it back. So a
     * repeating alarm asks which you meant, the way Samsung's does, and
     * "just tomorrow" leaves it armed with one occurrence let off.
     *
     * A one-shot is not asked: skipping its only occurrence and turning it
     * off are the same thing.
     */
    private fun toggleAlarm(alarm: Alarm, checked: Boolean) {
        if (checked) {
            alarm.enabled = true
            // Switching one back on is a decision about now, so it cancels
            // any morning it was standing down for.
            alarm.skippedOccurrence = 0L
            maybeRequestNotificationPermission()
            persistAlarms()
            return
        }
        val next = AlarmScheduler.nextOccurrence(alarm)
        // Where the card is, *before* the list is told anything. Switching
        // an alarm off sorts the list and rebinds it, and after that the
        // view holder for this alarm may be a different view or none at
        // all — which is why the offer was arriving in the bottom corner
        // of the screen instead of over the card it is about: the lookup
        // found nothing and fell back to hanging the bubble off the list.
        val over = if (alarm.once) null else cardBounds(alarm)
        alarm.enabled = false
        alarm.skippedOccurrence = 0L
        persistAlarms()
        // A one-shot has nothing to offer: skipping its only occurrence and
        // turning it off are the same thing.
        if (over != null) offerToKeepTheDaysAfter(alarm, next, over)
    }

    /** Where an alarm's card is on screen, or null if it is not. */
    private fun cardBounds(alarm: Alarm): Rect? {
        val list = alarmsRecycler ?: return null
        val at = alarms.indexOfFirst { it.id == alarm.id }
        if (at < 0) return null
        val row = list.findViewHolderForAdapterPosition(at)?.itemView ?: return null
        val where = IntArray(2)
        row.getLocationInWindow(where)
        return Rect(where[0], where[1], where[0] + row.width, where[1] + row.height)
    }

    /**
     * The bubble over a card whose alarm has just been switched off.
     *
     * This was a dialog, asked *before* the alarm went off: "just that one,
     * or off for good?" It is the right question and it was in the wrong
     * place. Switching an alarm off is one flick of a switch, and the
     * dialog made it a flick and a tap — a toll paid every single time by
     * everybody, including the people who meant exactly what the switch
     * said.
     *
     * So the switch does what a switch does, at once, and the other reading
     * is offered afterwards and costs nothing to decline. Tapped, the alarm
     * comes back on with the one occurrence let off, which is what "just
     * tomorrow" always meant. Ignored, it fades and the alarm stays off —
     * so the cheap path is the common one, and the expensive path is the
     * one fewer people want.
     */
    private fun offerToKeepTheDaysAfter(alarm: Alarm, next: Long, over: Rect) {
        // A window needs a live one to hang off. Switching an alarm off is
        // one of the last things that can happen on the way out of this
        // activity — the switch is on screen, the finger is on it — and a
        // popup shown against a token that has already gone throws rather
        // than doing nothing.
        if (isFinishing || isDestroyed) return
        val list = alarmsRecycler ?: return
        val bubble = layoutInflater.inflate(R.layout.bubble_alarm_skip, null)
        bubble.findViewById<android.widget.TextView>(R.id.bubble_text).text =
            getString(R.string.alarm_skip_bubble, alarmCards.whenIs(next))
        val popup = android.widget.PopupWindow(
            bubble,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        )
        popup.elevation = 8 * resources.displayMetrics.density
        bubble.setOnClickListener {
            alarm.enabled = true
            alarm.skippedOccurrence = next
            persistAlarms()
            popup.dismiss()
        }
        skipBubble?.dismiss()
        skipBubble = popup
        popup.setOnDismissListener { if (skipBubble === popup) skipBubble = null }
        // Centred over the card, in window coordinates taken before the
        // list moved. Over it rather than under: it is about that alarm and
        // nothing else, and a bubble that sits on the thing it is about
        // needs no words saying which one it means.
        bubble.measure(
            android.view.View.MeasureSpec.UNSPECIFIED,
            android.view.View.MeasureSpec.UNSPECIFIED
        )
        popup.showAtLocation(
            list,
            android.view.Gravity.NO_GRAVITY,
            over.centerX() - bubble.measuredWidth / 2,
            over.centerY() - bubble.measuredHeight / 2
        )
        // Long enough to read and notice, short enough that it is not a
        // thing to be dismissed. Ignoring it is a way of answering.
        list.postDelayed({ if (popup.isShowing) popup.dismiss() }, SKIP_BUBBLE_MS)
    }

    /** The bubble on screen, if any, so a second flick replaces the first. */
    private var skipBubble: android.widget.PopupWindow? = null

    /** For the tests: whether the offer is on screen. */
    internal fun skipBubbleShowingForTest(): Boolean = skipBubble?.isShowing == true

    /** For the tests: taking the offer, as a tap on the bubble would. */
    internal fun takeSkipOfferForTest() {
        skipBubble?.contentView?.performClick()
    }

    private fun persistAlarms() {
        sortAlarms()
        AlarmStore.save(this)
        AlarmScheduler.update(this)
        refreshAlarmsUi()
        keepARestorePoint()
    }

    /**
     * Today's restore point, if there is a folder for it and today has not
     * had one yet.
     *
     * Hung off the moments something worth keeping changes rather than off
     * a schedule: a clock nobody has touched since yesterday has nothing
     * new to save, and a phone switched off at midnight would miss a timed
     * one anyway. [Backup.autoSave] decides whether there is anything to
     * do — this is only the list of moments worth asking at.
     *
     * Off the main thread, because it writes a file to a folder that may
     * be on a memory card or behind a cloud provider, and nothing about a
     * backup is worth a dropped frame.
     */
    private fun keepARestorePoint() {
        val app = applicationContext
        kotlin.concurrent.thread(name = "restore-point") { Backup.autoSave(app) }
    }

    private fun refreshAlarmsUi() {
        val recycler = alarmsRecycler
        if (recycler != null && recycler.isComputingLayout) {
            recycler.post { refreshAlarmsUi() }
            return
        }
        // One notify does it. The second pass that used to live here was
        // chasing a layout request I thought the nested lists were losing;
        // the cards were really stale because the sheet shared the alarm's
        // own list of times, so there was nothing new to show. Fixed at the
        // source, this is just work.
        alarmCards.adapter.notifyDataSetChanged()
        alarmsEmpty?.visibility = if (alarms.isEmpty()) View.VISIBLE else View.GONE
        // The way back out of a hand-arranged list, and only while there is
        // one to get out of.
        alarmsByTime?.visibility =
            if (AlarmOrder.isManual(alarms)) View.VISIBLE else View.GONE
        // The same switch is in the settings: this one says what that says.
        alarmMarkersSwitch?.isChecked = prefs.getBoolean(Prefs.ALARM_MARKERS, true)
        updateAlarmMarkers()
    }

    /** The day the marks currently on the dial were built for. */
    private var markedDayMs = 0L

    /**
     * Sectograph-style: enabled alarms as accent wedges on the clock dial.
     *
     * Built for the day the dial is *showing*, not for today — carry the
     * hour hand round past midnight and this runs again for tomorrow, so
     * Saturday's weekday alarms go away and Saturday's appointments arrive.
     * Naming them is the dial's own job: run the hour hand over a mark and
     * it says what it is.
     */
    private fun updateAlarmMarkers() {
        // The world marks them too, on a ring of its own, and asks for
        // them itself: all it needs to be told is that they have changed.
        hemisphereView?.alarmsChanged()
        val show = prefs.getBoolean(Prefs.ALARM_MARKERS, true)
        markedDayMs = clockView?.shownWallMs() ?: TimeKeeper.nowMs()
        clockView?.alarmMarkers = if (!show) {
            emptyList()
        } else {
            val n = readHoursOnDial()
            // Each dot carries the half of the day it belongs to, which is
            // the one thing its position on a twelve-hour face cannot say.
            val alarmDots = alarms
                .filter { it.durationMinutes <= 0 }
                .flatMap { alarm -> AlarmScheduler.hoursOn(alarm, markedDayMs).map { alarm to it } }
                .map { (alarm, time) ->
                    val (h, m) = time
                    DialMark(
                        (h + m / 60f) % n / n * 360f,
                        DayNight.isDarkAt(h, m),
                        fromCalendar = false,
                        label = alarm.label.ifBlank { getString(R.string.alarm_untitled) },
                        notes = alarm.notes
                    )
                }
            // Instant reminders join the alarm dots; ones with a duration
            // become wedges instead. They carry the ring that says "today
            // only", which is the whole difference between them.
            val reminderDots = remindersOn(markedDayMs)
                .filter { it.durationMinutes <= 0 }
                .map {
                    DialMark(
                        (it.hour + it.minute / 60f) % n / n * 360f,
                        DayNight.isDarkAt(it.hour, it.minute),
                        fromCalendar = true,
                        label = it.label.ifBlank { getString(R.string.reminder_untitled) },
                        notes = it.notes
                    )
                }
            alarmDots + reminderDots
        }
        clockView?.eventArcs = if (!show) {
            emptyList()
        } else {
            val n = readHoursOnDial()
            // An alarm with a duration is an event too, and reads as a wedge.
            val alarmArcs = alarms
                .filter { it.durationMinutes > 0 }
                .flatMap { alarm ->
                    AlarmScheduler.hoursOn(alarm, markedDayMs).map { (h, m) ->
                        DialArc(
                            (h + m / 60f) % n / n * 360f,
                            alarm.durationMinutes / 60f / n * 360f,
                            DayNight.isDarkAt(h, m),
                            fromCalendar = false,
                            label = alarm.label.ifBlank { getString(R.string.alarm_untitled) },
                            notes = alarm.notes,
                            startMinute = h * 60 + m,
                            endMinute = h * 60 + m + alarm.durationMinutes
                        )
                    }
                }
            val reminderArcs = remindersOn(markedDayMs)
                .filter { it.durationMinutes > 0 }
                .map { reminder ->
                    DialArc(
                        (reminder.hour + reminder.minute / 60f) % n / n * 360f,
                        reminder.durationMinutes / 60f / n * 360f,
                        DayNight.isDarkAt(reminder.hour, reminder.minute),
                        fromCalendar = true,
                        label = reminder.label.ifBlank { getString(R.string.reminder_untitled) },
                        notes = reminder.notes,
                        startMinute = reminder.hour * 60 + reminder.minute,
                        endMinute = reminder.hour * 60 + reminder.minute + reminder.durationMinutes
                    )
                }
            // And the other diary, which is the one with the dentist in
            // it. Wedges rather than dots because an appointment has a
            // length, and never thinner than a hair — see
            // [Agenda.wedgeMinutes], since a fifteen-minute stand-up on a
            // twelve-hour dial is three quarters of a degree.
            val untitled = getString(R.string.agenda_untitled)
            val dayStart = Calendar.getInstance().apply {
                timeInMillis = markedDayMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val agendaArcs = agendaOn(markedDayMs).mapNotNull { event ->
                val at = Agenda.minutesOn(event, dayStart) ?: return@mapNotNull null
                val minutes = Agenda.wedgeMinutes(at[1])
                val hour = at[0] / 60
                val minute = at[0] % 60
                DialArc(
                    (hour + minute / 60f) % n / n * 360f,
                    minutes / 60f / n * 360f,
                    DayNight.isDarkAt(hour, minute),
                    fromCalendar = true,
                    label = Agenda.titleOf(event, untitled),
                    notes = "",
                    startMinute = at[0],
                    endMinute = at[0] + minutes
                )
            }
            alarmArcs + reminderArcs + agendaArcs
        }
    }

    private fun isPastDay(year: Int, month: Int, day: Int): Boolean {
        val now = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs() }
        return when {
            year != now.get(Calendar.YEAR) -> year < now.get(Calendar.YEAR)
            month != now.get(Calendar.MONTH) + 1 -> month < now.get(Calendar.MONTH) + 1
            else -> day < now.get(Calendar.DAY_OF_MONTH)
        }
    }

    /**
     * The phone's own diary for a day, or nothing.
     *
     * Asked of the provider each time rather than kept: a cache of
     * somebody's diary is a copy of somebody's diary and would have to
     * live somewhere — see [AgendaStore], which is also where the switch
     * and the permission are checked, so every caller here can simply ask
     * and get an empty list when it is not wanted.
     */
    private fun agendaOn(whenMs: Long): List<Agenda.Event> {
        val start = Calendar.getInstance().apply {
            timeInMillis = whenMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return AgendaStore.between(this, start, start + Agenda.DAY_MS)
    }

    /** Which days of a window have something in the diary on them. */
    private fun agendaDays(fromMs: Long, toMs: Long): Set<Int> {
        val events = AgendaStore.between(this, fromMs, toMs)
        if (events.isEmpty()) return emptySet()
        val days = HashSet<Int>()
        val probe = Calendar.getInstance()
        val zone = java.util.TimeZone.getDefault()
        for (event in events) {
            // An all-day event is stored against UTC midnight and is not a
            // span of hours at all, so its days are counted in UTC — read
            // in local time a birthday lands on the day before all
            // afternoon west of Greenwich.
            val offset = if (event.allDay) 0 else zone.getOffset(event.startMs)
            var day = CivilDays.dayOf(event.startMs, offset)
            // The instant an event *ends* belongs to the previous day, so
            // a nine-to-five does not mark tomorrow as well.
            val last = CivilDays.dayOf(
                maxOf(event.startMs, event.endMs - 1),
                if (event.allDay) 0 else zone.getOffset(maxOf(event.startMs, event.endMs - 1))
            )
            while (day <= last && days.size < AgendaStore.MOST) {
                days += day
                day++
            }
        }
        return days
    }

    /**
     * What is on today, repeats included.
     *
     * This compared the three numbers directly, which is the same as asking
     * "was it first set for today" — so a weekly, monthly or yearly reminder
     * marked the dial on its original date and never again, while the
     * calendar beside it marked every occurrence. occursOn is the one place
     * that knows the rule, and now this asks it.
     */
    private fun remindersOn(whenMs: Long): List<Reminder> {
        val today = Calendar.getInstance().apply { timeInMillis = whenMs }
        val y = today.get(Calendar.YEAR)
        val m = today.get(Calendar.MONTH) + 1
        val d = today.get(Calendar.DAY_OF_MONTH)
        return reminders.filter { it.occursOn(y, m, d) }
    }

    // ---------------------------------------------------------- reminders

    /**
     * Every day of this year with something on it, and what.
     *
     * For the solar system zoomed out to the Earth's orbit, where the dial
     * becomes a calendar of the year: a dot on each busy day, grey behind
     * and bright ahead, so how full the year has been and how full it is
     * about to get can be read round the rim at a glance.
     *
     * Only when the marks are wanted on the dial at all — it is the same
     * question in a different shape, and somebody who has turned the marks
     * off has said they do not want their diary on the clock face.
     */
    private fun busyDaysOfTheYear(): Map<Int, String> {
        if (!prefs.getBoolean(Prefs.ALARM_MARKERS, true)) return emptyMap()
        val year = Calendar.getInstance().apply {
            timeInMillis = TimeKeeper.nowMs()
        }.get(Calendar.YEAR)
        // The phone's diary as well as the app's own reminders, named the
        // same way: on a ring of three hundred and sixty-five days a
        // dentist's appointment and a note to feed the cat are the same
        // kind of mark.
        val yearStart = Calendar.getInstance().apply {
            clear()
            set(year, 0, 1)
        }.timeInMillis
        val booked = HashMap<Int, MutableList<String>>()
        val untitled = getString(R.string.agenda_untitled)
        val zone = java.util.TimeZone.getDefault()
        for (event in AgendaStore.between(
            this, yearStart, yearStart + Agenda.YEAR_DAYS * Agenda.DAY_MS
        )) {
            val offset = if (event.allDay) 0 else zone.getOffset(event.startMs)
            booked.getOrPut(CivilDays.dayOf(event.startMs, offset)) { ArrayList() } +=
                Agenda.titleOf(event, untitled)
        }
        if (reminders.isEmpty() && booked.isEmpty()) return emptyMap()
        val busy = HashMap<Int, String>()
        val probe = Calendar.getInstance()
        for (month in 1..12) {
            probe.set(year, month - 1, 1)
            for (day in 1..probe.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                val epochDay = CivilDays.epochDay(year, month, day)
                val on = reminders.filter { it.occursOn(year, month, day) }
                    .map { it.label.ifBlank { getString(R.string.reminder_untitled) } } +
                    (booked[epochDay] ?: emptyList())
                if (on.isEmpty()) continue
                busy[epochDay] = on.joinToString(", ")
            }
        }
        return busy
    }

    private fun refreshCalendarMarks() {
        calendarView?.let { markMonth(it) }
        exhibitCalendarView?.let { markMonth(it) }
        alarmsMonthView?.let { markMonth(it) }
    }

    /** What is on each day of the month [cal] shows, put on it. */
    private fun markMonth(cal: CalendarPageView) {
        // A repeating reminder is on the calendar every time it comes round,
        // so the marks are asked date by date rather than read off the one
        // date it was created on.
        val daysInMonth = Calendar.getInstance().apply {
            set(cal.shownYear, cal.shownMonth1 - 1, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
        // Split by the half of the day each one falls in, so the calendar
        // says the same thing the dial does.
        // The phone's own diary for the month on screen, worked out once:
        // the two halves of the day and the year dots all want it, and
        // three queries for one month would be three copies of the same
        // answer.
        val monthStart = Calendar.getInstance().apply {
            clear()
            set(cal.shownYear, cal.shownMonth1 - 1, 1)
        }.timeInMillis
        val booked = agendaDays(monthStart, monthStart + (daysInMonth + 1) * Agenda.DAY_MS)
        fun bookedOn(day: Int): Boolean =
            booked.contains(CivilDays.epochDay(cal.shownYear, cal.shownMonth1, day))
        cal.morningDays = (1..daysInMonth).filter { day ->
            reminders.any {
                it.occursOn(cal.shownYear, cal.shownMonth1, day) &&
                    !DayNight.isDarkAt(it.hour, it.minute)
            } || bookedOn(day)
        }.toSet()
        cal.eveningDays = (1..daysInMonth).filter { day ->
            reminders.any {
                it.occursOn(cal.shownYear, cal.shownMonth1, day) &&
                    DayNight.isDarkAt(it.hour, it.minute)
            }
        }.toSet()
        // Year view dots every busy day of the whole year at once.
        val marks = mutableSetOf<Int>()
        val probe = Calendar.getInstance()
        val yearStart = Calendar.getInstance().apply {
            clear()
            set(cal.shownYear, 0, 1)
        }.timeInMillis
        val bookedYear = agendaDays(yearStart, yearStart + Agenda.YEAR_DAYS * Agenda.DAY_MS)
        for (m in 1..12) {
            probe.set(cal.shownYear, m - 1, 1)
            for (d in 1..probe.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                if (reminders.any { it.occursOn(cal.shownYear, m, d) } ||
                    bookedYear.contains(CivilDays.epochDay(cal.shownYear, m, d))
                ) {
                    marks.add((m - 1) * 100 + d)
                }
            }
        }
        cal.yearMarks = marks

        // And the cycle, day by day across the month on screen. Worked out
        // here because [Cycle] answers in days counted from 1970 and the
        // calendar thinks in days of a month, and this is the one place
        // that knows which month is being looked at.
        askAboutTheCalendarOnce()
        val record = CycleStore.all(this)
        cal.cyclePhases = if (record.isEmpty()) {
            emptyMap()
        } else {
            val now = Cycle.today(
                TimeKeeper.nowMs(),
                java.util.TimeZone.getDefault().getOffset(TimeKeeper.nowMs())
            )
            (1..daysInMonth).associateWith { day ->
                Cycle.phase(record, Cycle.epochDay(cal.shownYear, cal.shownMonth1, day), now)
            }.filterValues { it != Cycle.Phase.NONE }
        }

        // And the sky, the same way. The rarest thing on a day wins the
        // one corner there is room for — an eclipse on the night of a
        // shower is an eclipse, and that is the order [SkyEvents] answers
        // in already.
        cal.skyDays = (1..daysInMonth).mapNotNull { day ->
            SkyEvents.headline(
                CivilDays.epochDay(cal.shownYear, cal.shownMonth1, day)
            )?.let { day to it.kind }
        }.toMap()
    }

    /**
     * Writes a reminder down, keeping its identity when it is an edit rather
     * than minting a new one — an edited reminder used to come back with a
     * fresh id, which is a different reminder wearing the same name.
     */
    private fun commitReminder(existing: Reminder?, d: ReminderDraft) {
        existing?.let { reminders.remove(it) }
        reminders.add(
            Reminder(
                existing?.id ?: ReminderStore.nextId(reminders),
                d.year, d.month, d.day, d.hour, d.minute, d.label,
                d.duration, d.rings, d.sound, d.lead, d.repeat, d.notes
            )
        )
        persistReminders()
        if (d.rings) maybeRequestNotificationPermission()
    }

    private fun persistReminders() {
        ReminderStore.save(this)
        AlarmScheduler.update(this)
        refreshCalendarMarks()
        updateAlarmMarkers()
        keepARestorePoint()
    }

    private fun onCalendarDayTap(day: Int) {
        val cal = calendarView ?: return
        val year = cal.shownYear
        val month = cal.shownMonth1
        val dayReminders = reminders.filter { it.occursOn(year, month, day) }
        val cycleOn = prefs.getBoolean(Prefs.CYCLE, false)
        // Nothing on the day and nothing else to offer: straight to the
        // sheet, which is what a tap on an empty day has always meant.
        if (dayReminders.isEmpty() && !cycleOn) {
            showReminderSheet(null, year, month, day)
            return
        }

        val marking = if (cycleOn) cycleMarkLabel(year, month, day) else null
        val items = (
            dayReminders.map {
                "${HourText.of(prefs, it.hour, it.minute)}  ${it.label.ifBlank { getString(R.string.reminder_untitled) }}"
            } + getString(R.string.reminder_add) + listOfNotNull(marking)
            ).toTypedArray()
        // Owned by the calendar, so a swipe away from the calendar takes it
        // with it rather than leaving it standing over the clock.
        ownSheet(androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(dayTitle(year, month, day))
            .setItems(items) { _, which ->
                when {
                    which < dayReminders.size ->
                        showReminderSheet(dayReminders[which], year, month, day)
                    which == dayReminders.size ->
                        showReminderSheet(null, year, month, day)
                    else -> markCycleOn(year, month, day)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show())
    }

    /**
     * A tapped day's own name: the date, and what the sky is doing on it.
     *
     * The mark in the corner of the cell says *that* something happens;
     * this is where it says what. Without it the calendar has a symbol
     * nobody can look up.
     */
    private fun dayTitle(year: Int, month: Int, day: Int): String {
        val date = String.format(Locale.US, "%02d/%02d/%04d", day, month, year)
        val sky = SkyEvents.headline(CivilDays.epochDay(year, month, day))
            ?: return date
        return date + "  ·  " + OrreryDial.nameOf(resources, sky)
    }

    /**
     * What the cycle entry on a tapped day says it will do.
     *
     * Named for the outcome rather than for the feature — "period started
     * here", not "cycle" — because a menu entry that names a subject
     * rather than an action leaves you pressing it to find out.
     */
    private fun cycleMarkLabel(year: Int, month: Int, day: Int): String {
        val on = Cycle.marked(
            CycleStore.all(this), Cycle.epochDay(year, month, day)
        )
        return getString(if (on) R.string.cycle_unmark_day else R.string.cycle_mark_day)
    }

    /**
     * Marks or unmarks a day, from the calendar, in one tap.
     *
     * The sheet is still where a period's length is set and where the
     * history is edited. This is the two-second job that the sheet is too
     * much ceremony for — and the one that was asked for by name.
     */
    private fun markCycleOn(year: Int, month: Int, day: Int) {
        val at = Cycle.epochDay(year, month, day)
        CycleStore.replace(this, Cycle.tapped(CycleStore.all(this), at))
        refreshCalendarMarks()
    }

    // ------------------------------------------------- world-clock bubbles

    /** The world clocks live in their own file now; this is the handle. */
    private val bubblePhysics = object : Runnable {
        override fun run() {
            worldBubbles.step()
            if (bubblesAllowed && worldBubbles.needsFrames()) {
                handler.postDelayed(this, 16L)
            } else {
                bubblesRunning = false
            }
        }
    }

    /** Whether the loop above is currently posted. */
    private var bubblesRunning = false

    /** And whether it is allowed to be: only while the window is up. */
    private var bubblesAllowed = false

    /**
     * Starts the physics if there is anything for it to do.
     *
     * This used to be one line in [onResume] and the loop never stopped
     * again until [onPause] — sixty wake-ups a second for the whole time
     * the app was open, whether or not a single world clock existed. Now
     * the loop hangs itself up the moment the scene goes still, and every
     * event that could disturb it comes back through here: see
     * [WorldBubbles.needsFrames], which is what decides both.
     */
    private fun kickBubbles() {
        if (bubblesRunning || !bubblesAllowed) return
        if (!worldBubbles.needsFrames()) return
        bubblesRunning = true
        handler.post(bubblePhysics)
    }

    /** For the tests: whether the sixty-a-second loop is posted. */
    internal fun bubblesRunningForTest(): Boolean = bubblesRunning

    /**
     * Escalating damage, knock by knock: hands first (bubbles break loose
     * and a third of their movements seize up or run backwards), then the
     * numerals a third at a time, and finally the moon and the date.
     */
    private var knockCount = 0

    private fun onDialKnocked() {
        knockCount++
        worldBubbles.free()
        when (knockCount) {
            1 -> worldBubbles.seize(1f / 3f)
            2 -> {
                worldBubbles.seize(1f)
                worldBubbles.knockSomeHandsOff()
            }
            else -> worldBubbles.knockSomeHandsOff()
        }
    }

    private fun healBubbleClocks() {
        worldBubbles.heal()
        knockCount = 0
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // ------------------------------------------------------- preferences

    /**
     * The five questions the digits ask, and the two they share.
     *
     * Which numerals and how they are made are its own; whether the
     * seconds are shown and whether it ticks are the dial's questions
     * under different names — see [FaceOptions.titleFor] — so they are
     * read from the same stored answers here.
     */
    private fun applyDigitalPreferences(theme: ClockTheme) {
        val face = digitalView ?: return
        face.theme = theme
        face.style = DigitStyle.of(prefs)
        // The colour it is lit in and the face it is printed in, where
        // either has been chosen.
        face.tint = DigitLook.colour(prefs.getString(Prefs.DIGIT_COLOUR, null), theme)
        face.printFace = DigitLook.print(prefs.getString(Prefs.DIGIT_FONT, null))
        face.hour24 = prefs.getBoolean(Prefs.HOUR_24, true)
        face.leadingZero = prefs.getBoolean(Prefs.LEADING_ZERO, true)
        face.blinkColon = prefs.getBoolean(Prefs.BLINK_COLON, false)
        face.weight = when (prefs.getString(Prefs.SEGMENT_WEIGHT, Prefs.WEIGHT_NORMAL)) {
            Prefs.WEIGHT_HAIRLINE -> 0.70f
            Prefs.WEIGHT_HEAVY -> 1.45f
            else -> 1f
        }
        face.ghosts = prefs.getBoolean(Prefs.SEGMENT_GHOSTS, true)
        face.pokeable = prefs.getBoolean(Prefs.POKE_SEGMENTS, false)
        face.onPoked = {
            chimePlayer.playTick()
            showReassembleIfNeeded()
        }
        face.onCardsTurned = { cardsTurned(it) }
        // Its own switch, on its own page — see [Prefs.DIGITAL_SECONDS].
        face.showSeconds = prefs.getBoolean(Prefs.DIGITAL_SECONDS, false)
        face.smallSeconds = prefs.getBoolean(Prefs.SECONDS_SMALL, true)
        face.breathingColon = prefs.getBoolean(Prefs.COLON_BREATHES, false)
        face.colonPeriodMs = DigitalReadout.blinkMs(prefs)
        face.showDate = prefs.getBoolean(Prefs.SHOW_DATE, false)
        face.showWeekday = prefs.getBoolean(Prefs.SHOW_WEEKDAY, true)
        face.bedsideSeconds = prefs.getBoolean(Prefs.BEDSIDE_SECONDS, false)
        face.bedsideDate = prefs.getBoolean(Prefs.BEDSIDE_DATE, false)
        // And the size it was last pinched to there, kept when the
        // fingers lift.
        face.bedsideZoom = prefs.getFloat(Prefs.BEDSIDE_ZOOM, 1f)
        face.onBedsideZoomed = { zoom -> prefs.edit().putFloat(Prefs.BEDSIDE_ZOOM, zoom).apply() }
        // What is armed, asked of the same scheduler that arms it rather
        // than of the alarm list: a dated reminder can easily ring before
        // every alarm on the list, and a face that only knew about alarms
        // would say nothing on the night the reminder is the one thing
        // set.
        face.nextAlarmMs =
            if (prefs.getBoolean(Prefs.SHOW_NEXT_ALARM, true)) nextRingMs() else null
        face.dateDayFirst = DateShape.dayFirst(
            DateShape.order(prefs.getString(Prefs.DATE_ORDER, DateShape.AUTO)),
            phoneWritesDayFirst()
        )
    }

    private fun applyPreferences() {
        TimeKeeper.setSpeedPercent(prefs.getInt(Prefs.TIME_SPEED, 100))
        applySolarTime()
        // One coarse fix, asked for once, and the sunrise equation carries
        // the rest of the year from it. It is asked on the first run rather
        // than behind an option, because the thing it unlocks — a sun on the
        // face when the sun is actually up — is the default behaviour of the
        // sky complication, not an advanced setting. Declined, everything
        // still works; the moon simply never gives way to the sun.
        if (DayNight.wantsLocation(this)) askForLocationOnce()
        DayNight.configure(this)
        val cv = clockView ?: return

        cv.hoursOnDial = readHoursOnDial()
        cv.dialMarks = when (prefs.getString(Prefs.DIAL_MARKS, Prefs.MARKS_12)) {
            Prefs.MARKS_6 -> 6
            Prefs.MARKS_4 -> 4
            Prefs.MARKS_NONE -> 0
            else -> 12
        }
        cv.minuteMarks = prefs.getBoolean(Prefs.MINUTE_MARKS, true)
        cv.dialShape = readDialShape()
        // Off while a time is being wound, whatever the setting says — see
        // applyMode(). Anything that reapplies preferences mid-wind would
        // otherwise put it back under the user's finger.
        cv.showSecondHand = dialJob == null && prefs.getBoolean(Prefs.SECOND_HAND, true)
        // The minute hand, unlike the second one, stays on while a time is
        // being wound: it is one of the two hands you are placing.
        cv.showMinuteHand = prefs.getBoolean(Prefs.MINUTE_HAND, true)
        cv.secondMotion = DialSettings.secondMotion(prefs)
        val paint = paintWanted()
        showPaintIfPutOnByDay(paint, isNightNow())
        cv.lume = paint
        // Charged by the day and giving it back from the moment the night
        // began — or, shown by day, just now.
        cv.lumeChargedAtMs = if (paintShowing()) paintShownFrom else NightWindow.lastStart(
            TimeKeeper.nowMs(), prefs.getInt(Prefs.NIGHT_FROM, NightWindow.DEFAULT_FROM)
        )
        cv.mirrored = prefs.getBoolean(Prefs.MIRROR, false)
        cv.numeralStyle = readNumeralStyle()
        // Off while a time is being wound, like the second hand it belongs
        // to — see applyMode().
        cv.fastHand = if (dialJob != null) ClockView.FastHandMode.NONE else readFastHand()
        // Night mode: after 22:00 (and before 07:00) the whole outfit dims
        // to 30% so the bedroom stays dark, and the house goes quiet. The
        // dial's luminous paint brings the dark without the quiet: a paint
        // that glows only when another switch is on as well was one that,
        // switched on by itself, did nothing at all.
        nightWanted().let { (look, quiet) ->
            appliedNightLook = look
            appliedNightDim = quiet
        }
        val resolvedTheme = ClockThemes.resolve(this, prefs.getString(Prefs.THEME, "midnight"))
            // A pale theme chosen by name is a pale theme on the faces
            // that have a day. On the one that has not it is the night
            // one: the theme is asked for once for every face, and this
            // face's answer to "ivory" was a cream solar system beside a
            // black sky.
            .let { if (face.alwaysNight && ClockThemes.isPaleFace(it)) ClockThemes.MIDNIGHT else it }
            // And on its side at night, where the stage is the dark: a pale
            // dial dimmed was a grey disc on a grey card on a sheet of
            // paper, "mucha luz con tanto gris". The night twin, dimmed.
            .let { if (stageAtNight() && ClockThemes.isPaleFace(it)) ClockThemes.MIDNIGHT else it }
            // The digits on the black theme, or on any dark one at night,
            // stand on black: their pixels off — see [ClockThemes.PITCH].
            .let { if (face == Face.DIGITAL && ClockThemes.digitsOnBlack(it, appliedNightLook)) ClockThemes.pitch(it) else it }
            .let { if (appliedNightLook && face.goesDownAtNight) ClockThemes.dim(it) else it }
        cv.theme = resolvedTheme
        pagesOnBlack = resolvedTheme.face == ClockThemes.PITCH
        paintPages()
        // And the alarms, if they are lent to the stage and the night has
        // just come or gone.
        inkTheStage()
        // The buttons on the page go down with the clock. Drawn in the
        // phone's own grey at three fifths and three quarters, they were the
        // brightest thing on a screen dimmed for the night: 153, 149 and
        // 159 beside digits at 0, 68 and 76.
        val buttons = if (appliedNightLook) NIGHT_BUTTONS else 1f
        homeButtonRow?.alpha = buttons
        settingsButton?.alpha = settingsRest * buttons
        paintSurround()
        cv.showDate = prefs.getBoolean(Prefs.SHOW_DATE, false)
        cv.dateFormatStyle = when (prefs.getString(Prefs.DATE_FORMAT, Prefs.DATE_FORMAT_NUMBER)) {
            Prefs.DATE_FORMAT_TEXT -> ClockView.DateFormatStyle.TEXT
            Prefs.DATE_FORMAT_ROMAN -> ClockView.DateFormatStyle.ROMAN
            else -> ClockView.DateFormatStyle.NUMBER
        }
        cv.dateDayFirst = DateShape.dayFirst(
            DateShape.order(prefs.getString(Prefs.DATE_ORDER, DateShape.AUTO)),
            phoneWritesDayFirst()
        )
        // While a time is being wound the sky stays on whatever the setting
        // says, because there it is feedback rather than decoration — see
        // applyMode(). Without this, anything that reapplies preferences
        // mid-wind would take it away under the user's finger.
        dressSkyToken(cv, setting = dialJob != null)
        cv.cometsEnabled = prefs.getBoolean(Prefs.COMETS, false)
        cv.zodiacShown = prefs.getBoolean(Prefs.ZODIAC, false)
        // The shadows want the sun where it actually is, so they want a
        // place. DayNight has already read the stored fix; without one it
        // falls back to a middle latitude and the zone's nominal longitude,
        // because a switch that draws nothing when you turn it on is worse
        // than one that is honest about guessing — see [HandShadow].
        cv.handShadows = prefs.getBoolean(Prefs.HAND_SHADOWS, false)
        cv.glassGlint = prefs.getBoolean(Prefs.GLASS_GLINT, false)
        cv.shadowSurface = if (
            prefs.getString(Prefs.SHADOW_SURFACE, Prefs.SHADOW_GROUND) == Prefs.SHADOW_WALL
        ) {
            HandShadow.Surface.WALL
        } else {
            HandShadow.Surface.GROUND
        }
        DayNight.configure(this)
        cv.shadowLatitude =
            if (DayNight.hasFix()) DayNight.latitudeNow() else HandShadow.NO_FIX_LATITUDE
        cv.shadowLongitude =
            if (DayNight.hasFix()) DayNight.longitudeNow()
            else HandShadow.longitudeFromZone(
                java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())
            )
        updateAlarmMarkers()
        cv.touchHandsEnabled = prefs.getBoolean(Prefs.TOUCH_HANDS, true)
        cv.pinchZoomEnabled = prefs.getBoolean(Prefs.PINCH_ZOOM, true)
        // Only where a knock means something, and only on the card in
        // front of you — see [keepScreenAwake], which owns that half.
        cv.shakeDropEnabled = prefs.getBoolean(Prefs.SHAKE_DROP, true) &&
            current() == Card.CLOCK
        cv.dialScale = prefs.getFloat(Prefs.DIAL_SCALE, 1f)
        cv.setSelectedHours(
            prefs.getStringSet(Prefs.SELECTED_HOURS, emptySet())
                .orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        )
        cv.onSelectedHoursChanged = { hours ->
            prefs.edit()
                .putStringSet(Prefs.SELECTED_HOURS, hours.map { it.toString() }.toSet())
                .apply()
        }
        applyDigitalPreferences(cv.theme)
        applySundialPreferences(cv.theme)
        applyHemispherePreferences(cv.theme)
        // The sky on the calendar's card wears whatever the clock does,
        // and is told the same things about the solar system: it is the
        // same object doing the same job on a different page.
        for (sky in listOfNotNull(orreryCardView, deskSkyView)) {
            sky.theme = cv.theme
            sky.orreryEnabled = true
            sky.cometsEnabled = cv.cometsEnabled
            sky.zodiacShown = cv.zodiacShown
            sky.orreryBusyDays = cv.orreryBusyDays
        }

        // The other cities. On the dial they are bubbles to be thrown
        // about; on the face with no hands they are a ladder under the
        // time — one list of cities, two very different things drawn from
        // it, and only one of them ever built.
        digitalView?.cities = WorldClocks.chosen(prefs)
        worldBubbles.rebuild()
        worldBubbles.secondHands = prefs.getBoolean(Prefs.WORLD_SECONDS, true)
        worldBubbles.applyStyle(cv)

        // The chrono dials mirror the clock's styling — shape, scale and all
        // — so every face is the same size. They stay touchable regardless
        // of the grab-hands preference: winding is how you set them.
        for (dial in listOfNotNull(countdownClockView, stopwatchClockView)) {
            dial.hoursOnDial = cv.hoursOnDial
            dial.dialMarks = cv.dialMarks
            dial.minuteMarks = cv.minuteMarks
            dial.dialShape = cv.dialShape
            // Read from the settings rather than copied off C0: while a
            // time is being wound C0 puts its own second and tenths hands
            // away, and mirroring it took them off the stopwatch and the
            // countdown too — where they are the whole point — until the
            // next time preferences happened to be applied.
            dial.showSecondHand = prefs.getBoolean(Prefs.SECOND_HAND, true)
            dial.showMinuteHand = prefs.getBoolean(Prefs.MINUTE_HAND, true)
            dial.secondMotion = cv.secondMotion
            dial.mirrored = cv.mirrored
            dial.numeralStyle = cv.numeralStyle
            dial.fastHand = readFastHand()
            dial.theme = cv.theme
            dial.touchHandsEnabled = true
            dial.pinchZoomEnabled = cv.pinchZoomEnabled
            dial.dialScale = cv.dialScale
            // And the light in the room, which they were not getting: a
            // stopwatch is the same object lying on the same table as the
            // clock, and swapping between the two put the sun out. What a
            // chrono dial shows is an elapsed duration rather than a time
            // of day, so its light is the light of now — see
            // [ClockView.depictedMs].
            dial.handShadows = cv.handShadows
            dial.shadowLatitude = cv.shadowLatitude
            dial.shadowLongitude = cv.shadowLongitude
            dial.shadowSurface = cv.shadowSurface
            // The face with no hands has chronographs with no hands: the
            // same case, the same crown, the same two pushers, and a
            // screen where the movement was.
            dial.lcdChrono = !face.hands
            // But not on the turning world, whose chronographs are not
            // a drawing of anything: rings and a bar, and no case. See
            // [ClockView.flatChrono].
            dial.flatChrono = face.chartsItsChronographs
        }

        // The world clock's bubbles float over the dial, and over the
        // planets too until told otherwise. They leave with the hands.
        cv.onSkyFade = { fade -> worldBubbles.layer?.alpha = 1f - fade }
        cv.orreryBusyDays = busyDaysOfTheYear()

        // Whatever the sky is doing, if this clock has been allowed to
        // ask. Read out of what was written down last time so the face can
        // draw immediately, and a fetch started behind it when that is old
        // — see [WeatherStore], which opens a socket only ever with the
        // switch on.
        showWeather()
        askTheSky()

        // The month's card, and the month beside the dial on its side —
        // see [Exhibit] — dressed alike.
        for (it in listOfNotNull(calendarView, exhibitCalendarView, alarmsMonthView)) {
            it.theme = cv.theme
            // Its own answer, not the dial's. Roman numerals are a fine
            // thing to have on a clock face and a grid of thirty-one of
            // them is a puzzle, so the two questions were separated.
            it.numeralStyle = DialSettings.numerals(
                prefs, Prefs.calendarNumeralsKey(face), Prefs.calendarNumeralsDefault(face)
            )
            // The month behind the digits is a table of numbers: no
            // moons under the days and no marks for the sky.
            it.showsSky = face != Face.DIGITAL
            it.pastStyle = when (prefs.getString(Prefs.PAST_DAYS, Prefs.PAST_NONE)) {
                Prefs.PAST_DIM -> CalendarPageView.PastStyle.DIM
                Prefs.PAST_CROSS -> CalendarPageView.PastStyle.CROSS
                Prefs.PAST_RING -> CalendarPageView.PastStyle.RING
                else -> CalendarPageView.PastStyle.NONE
            }
            it.weekStartsMonday = prefs.getBoolean(
                Prefs.WEEK_START_MONDAY,
                Calendar.getInstance().firstDayOfWeek == Calendar.MONDAY
            )
            it.birthday = prefs.getInt(Prefs.BIRTHDAY, 0)
        }
        refreshCalendarMarks()
        s3Sand?.let {
            it.theme = cv.theme
            // A fixed number now. It was a slider, and a slider for "how
            // many grains" is a question nobody can answer without watching
            // the sand fall — which is the thing the setting was in the way
            // of. The hourglass is being rebuilt; the count comes back as
            // part of that or not at all.
            it.maxGrains = 600
            it.glassScale = cv.dialScale
            it.setTime(countdownTotalMs, countdownRemaining())
        }
        syncS3DurationChecks()

        // Night dims the alarms card too — it was the only bright one left.
        // Routed through the same fade rather than assigned: a raw alpha here
        // would fight whatever cross-fade the card is in the middle of, and
        // this way the dim itself arrives gently when 22:00 comes round.
        if (row == Row.MIDDLE && Card.ALARM in face.cards) fadeCard(alarmsContainer, true)
        // Hands or digits, and the shape and hour count the faces wear, are
        // all settings: the cards are rebuilt so they follow.
        alarmsRecycler?.let { if (!it.isComputingLayout) refreshAlarmsUi() }

        bellsEnabled = prefs.getBoolean(Prefs.BELLS, false)
        // The face on the screen's, which on a visit to a lent face is
        // the lent one's: a sundial blows its horn whoever's it is.
        bellStyle = Prefs.bellStyle(prefs, face)
        bellMarks = Bells.marksFrom(
            prefs.getString(Prefs.BELL_MARKS, null),
            prefs.getBoolean(Prefs.HALF_HOUR, false)
        )
        // Written back the first time, or the settings screen would show
        // "the hour only" to somebody whose clock is dinging at half past:
        // the old switch is honoured by everything that rings, and by
        // nothing that draws.
        if (!prefs.contains(Prefs.BELL_MARKS)) {
            prefs.edit().putString(Prefs.BELL_MARKS, bellMarks).apply()
        }
        tickingEnabled = prefs.getBoolean(Prefs.TICKING, false)
        beepEnabled = prefs.getBoolean(Prefs.DIGITAL_BEEP, false)
        // How loud each is: two sliders, one each, and the one does not
        // move the other — see [Ticker.volume].
        tickPosition = prefs.getInt(Prefs.TICK_VOLUME, Ticker.TICK_DEFAULT)
        beepPosition = prefs.getInt(Prefs.BEEP_VOLUME, Ticker.BEEP_DEFAULT)
        // And how often the beep is, and whether it is two notes.
        beepEvery = prefs.getInt(Prefs.BEEP_EVERY, 1)
        beepTwice = prefs.getBoolean(Prefs.BEEP_TWICE, false)
        // The cards' sound, which is theirs and on until it is switched off.
        flipEnabled = prefs.getBoolean(Prefs.FLIP_SOUND, true)
        flipPosition = prefs.getInt(Prefs.FLIP_VOLUME, Ticker.FLIP_DEFAULT)
        countdownPersistent = prefs.getBoolean(Prefs.COUNTDOWN_PERSISTENT, true)
    }

    /**
     * Asks for the calendar, once per run, if it has been switched on
     * without it.
     *
     * Once, because a permission dialog that comes back every time the app
     * is opened is how somebody learns to press Deny without reading it.
     * And the switch is left alone either way: refusing leaves it on and
     * the diary empty, which is exactly what happened — the owner said yes
     * to the feature and no to the permission — where turning it back off
     * would be the app arguing with them.
     */
    private fun askAboutTheCalendarOnce() {
        // Nothing is asked of whoever is looking at the bedside clock, which
        // may be over the lock in the dark: the app opened by hand asks.
        if (nightstand) return
        if (!prefs.getBoolean(Prefs.AGENDA, false)) return
        if (AgendaStore.allowed(this) || agendaAskedThisRun) return
        agendaAskedThisRun = true
        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
    }

    /**
     * Sundial mode: shifts the whole app's display time to local apparent
     * solar time using the last known longitude (one coarse fix, cached, no
     * network). Alarms keep ringing on civil time.
     */
    private fun applySolarTime() {
        if (!prefs.getBoolean(Prefs.SOLAR_TIME, false)) {
            TimeKeeper.solarOffsetMs = 0L
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            TimeKeeper.solarOffsetMs = 0L
            if (!locationAskedThisRun && !nightstand) {
                locationAskedThisRun = true
                locationPermissionLauncher.launch(locationPermissions)
            }
            return
        }
        val longitude = readLongitude()
        TimeKeeper.solarOffsetMs = if (longitude != null) {
            SolarTime.offsetMs(longitude, System.currentTimeMillis())
        } else {
            0L
        }
    }

    /**
     * One prompt, shared by sundial mode and the sky complication.
     *
     * Once per run, and — once the user has been asked and said no — never
     * again on its own. Being asked for your location every time you open a
     * clock is the behaviour of an app that does not take no for an answer.
     * The settings entry still asks, because that is the user asking.
     */
    private fun askForLocationOnce() {
        // Permission first, then the once-per-run guard. The other way round
        // — as it was — swallowed the one call that matters: granting the
        // permission calls back into here, and the guard was already set by
        // the request that produced the grant, so the fix was never read
        // until the next launch.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            if (readLongitude() == null) requestOneFix()
            return
        }
        if (locationAskedThisRun || nightstand) return
        if (prefs.getBoolean(Prefs.LOCATION_ASKED, false)) return
        locationAskedThisRun = true
        prefs.edit().putBoolean(Prefs.LOCATION_ASKED, true).apply()
        locationPermissionLauncher.launch(locationPermissions)
    }

    /**
     * Asks for one fix when the system has no last-known location to give.
     *
     * A phone that has not been asked where it is by anything else has an
     * empty cache, and then "one measurement serves the whole year" never
     * gets its one measurement. This listens for a single update and takes
     * itself off again — a clock has no business holding a location
     * subscription open.
     */
    private fun requestOneFix() {
        if (locationFixPending) return
        locationFixPending = true
        Whereabouts.oneFix(this, mainLooper) { got ->
            locationFixPending = false
            if (got) clockView?.invalidate()
        }
    }

    private fun readLongitude(): Double? {
        // The best fix anything on the phone already has, which costs no
        // radio at all — see [Whereabouts], which the weather widget's own
        // button goes through as well.
        Whereabouts.lastKnown(this)
        return if (prefs.contains(Prefs.LAST_LONGITUDE)) {
            prefs.getFloat(Prefs.LAST_LONGITUDE, 0f).toDouble()
        } else {
            null
        }
    }

    // What the stored settings mean, in one place — see [DialSettings].
    // They lived here as a dozen little `when` blocks among three thousand
    // lines about running an app, and twice this year the same rule turned
    // out to be written in two of them.

    private fun readFastHand(): ClockView.FastHandMode = DialSettings.fastHand(prefs)

    private fun readDialShape(): ClockView.DialShape = DialSettings.dialShape(prefs)

    private fun skyTokenWanted(): Boolean = DialSettings.skyTokenWanted(prefs)

    private fun moonPhaseWanted(): Boolean = DialSettings.moonPhaseWanted(prefs)

    /**
     * The sky token on the main dial: whether it is there, what it
     * tracks, and where pressing it goes.
     *
     * Asked in two places — when the settings are applied, and again when
     * the dial goes back to being a clock after a time has been wound on
     * it — and written once, because it was two copies of one rule the
     * last time and the copies came apart.
     *
     * It is there while a time is being wound whatever the settings say,
     * as the feedback that says which seven has been landed on, and it is
     * not a door then: a dial borrowed to set an alarm is not on its way
     * anywhere. Otherwise what is behind it is the weather's card, on the
     * face that has one. The solar system is not behind it any more; it
     * is a card of its own on the face that is a picture of the earth.
     */
    private fun dressSkyToken(dial: ClockView, setting: Boolean) {
        dial.showMoonPhase = setting || skyTokenWanted()
        dial.moonPhaseShown = moonPhaseWanted()
        dial.onSkyTokenTap =
            if (!setting && Card.WEATHER in face.cards) { { goTo(Card.WEATHER) } } else null
    }

    /**
     * Everything on screen that shows the weather, from what is written
     * down: the marks round the dial's token, the two brass instruments
     * on the plate, and the card.
     *
     * One function, called when the settings are applied and again when
     * an answer lands. Nothing used to be told when one landed, so a
     * reading fetched while the clock was being looked at was on the
     * dial the next time the app was opened and not before.
     */
    private fun showWeather() {
        val outside = WeatherStore.cached(this)
        clockView?.let {
            it.weather = Weather.look(outside)
            it.weatherSure = outside.cloudPercent.trust != Weather.Trust.LONE
        }
        sundialView?.outside = outside
        weatherCardView?.let { card ->
            clockView?.let { card.theme = it.theme }
            card.hour24 = android.text.format.DateFormat.is24HourFormat(this)
            val ahead = WeatherStore.forecast(this)
            card.sky = outside
            card.hours = ahead
            card.missing = when {
                !WeatherStore.wanted(this) -> WeatherCardView.Missing.OFF
                !DayNight.hasFix() -> WeatherCardView.Missing.NOWHERE
                !outside.known && ahead.isEmpty() -> WeatherCardView.Missing.WAITING
                else -> WeatherCardView.Missing.NOTHING
            }
        }
    }

    /**
     * Asks the services again if what is written down is old, and shows
     * what comes back when it does.
     *
     * Only with the switch on and a place to ask about — see
     * [WeatherStore], which makes the one request in this app that says
     * where the phone is.
     */
    private fun askTheSky(patient: Boolean = false) {
        if (!WeatherStore.wanted(this) || !DayNight.hasFix()) return
        WeatherStore.refreshInBackground(this, DayNight.latitudeNow(), DayNight.longitudeNow(), patient) {
            if (!isDestroyed) showWeather()
        }
    }

    /**
     * Once a minute, while the clock stands: goes back for whatever has
     * gone old.
     *
     * The clouds, the night's lights and the weather were sent for when
     * the settings were applied — coming back to the app, a card being
     * built, night falling — and by nothing else. A clock keeps its
     * screen on and can stand for a week without any of those
     * happening, and stood for a week under the clouds of the afternoon
     * it was put down. Each store answers for itself, from its own
     * files and the hour it last asked, whether there is anything worth
     * going back for: this opens no socket by asking.
     */
    private fun askAgainForWhatIsOld() {
        if (hemisphereView != null) {
            if (CloudStore.wanted(this)) CloudStore.refreshInBackground(this, patient = true)
            if (LiveCloudStore.wanted(this)) LiveCloudStore.refreshInBackground(this, patient = true)
            if (PhotoStore.wanted(this)) PhotoStore.refreshInBackground(this, patient = true)
            if (NightLightStore.wanted(this)) NightLightStore.refreshInBackground(this, patient = true)
        }
        askTheSky(patient = true)
    }

    /**
     * The switch on the weather's own card.
     *
     * The same switch as the one in the settings, pressed where its being
     * off was noticed: the card says what turning it on will do, in the
     * settings' own words, before it offers to.
     */
    private fun switchWeatherOn() {
        prefs.edit().putBoolean(Prefs.WEATHER, true).apply()
        applyPreferences()
    }

    private fun readNumeralStyle(key: String = Prefs.NUMERALS): ClockView.NumeralStyle =
        DialSettings.numerals(prefs, key)

    private fun readHoursOnDial(): Int = DialSettings.hoursOnDial(prefs)

    // ------------------------------------------------- chronograph modes

    /** The centred bottom button goes up to the hourglass ⏳ and back 🕐. */
    private fun cycleMode() {
        if (Card.HOURGLASS !in face.cards) return
        goTo(if (current() == Card.HOURGLASS) Card.CLOCK else Card.HOURGLASS)
    }

    /**
     * Whichever timer face is in use, for the ways in from outside.
     *
     * Nothing ever wrote this down, so the answer was always "the
     * hourglass": the notification of a running countdown, and the sand
     * widget, both landed on the sand even for somebody who only ever uses
     * the dial. It is written now, in [applyRow], as the rows are used.
     */
    private fun timerCard(): Card = when {
        // A face with no hourglass has one timer, and that is where every
        // way in from outside lands, whatever was written down last.
        Card.HOURGLASS !in face.cards -> Card.REVERSE
        prefs.getBoolean(Prefs.TIMER_ON_DIAL, false) -> Card.REVERSE
        else -> Card.HOURGLASS
    }

    /**
     * Go to [card], however far away it is.
     *
     * One function where there were four — a diagonal, a row swipe, a jump
     * to a chronograph and a way home — which were four spellings of "set
     * the row, set the page, and let the cards sort themselves out". A move
     * across a row scrolls, because that is what a row is for; a move that
     * changes rows cuts the page and lets the hands carry the story, because
     * a card sliding sideways while the row changes underneath says two
     * things at once and neither of them clearly.
     */
    private fun goTo(asked: Card, scroll: Boolean = true) {
        if (dialJob != null) return
        // A widget, a notification or a shortcut can name a card this face
        // has not got. There is nothing to show and nothing to animate, and
        // going anyway left the pager on a page with a hidden card on it.
        if (asked !in face.cards) return
        // On its side the month and the alarms are on the clock's card —
        // see [OnItsSide]: asked for, that is where they are, and the stage
        // goes on to the stand that has them, before anything moves. Going
        // to their own page first slid the alarms, lent to the stage, off
        // the screen behind it.
        val card = if (Bedside.landscape(pager.width, pager.height)) OnItsSide.card(face, asked) ?: asked else asked
        if (card != asked) {
            turnedFrom = asked
            if (exhibit) {
                stopStage()
                stage = standTurnedTo().toFloat()
                placeStage()
            }
        }
        closeSheetLeftBehind()
        handOverSource = visibleDial()
        val wasRow = row
        val wasPage = Cards.pageAt(pager.currentItem, face)
        // Which card is on screen *now*, asked before anything moves. Asked
        // afterwards it was "which card of the row I am leaving lives on
        // the page I have just arrived at", which on a diagonal names a
        // card that was never on screen at all — going to the countdown
        // brought the alarms up for one frame and then faded them away.
        val leaving = Cards.on(wasPage, wasRow, face)
        row = card.row
        keepScreenAwake()
        val turning = card.row != wasRow
        // Between the clock and its two watches, on every face, the card
        // being left fades as a picture of itself — see [dissolveThrough].
        // Taken before the pager has had a chance to take its page away.
        val pictured = turning && leaving in WATCHES && card in WATCHES
        if (pictured && leaving != null) {
            dissolveThrough(leaving, handsCarry = dialOf(leaving) != null && dialOf(card) != null)
        }
        if (Cards.pageAt(pager.currentItem, face) != card.page) {
            pager.setCurrentItem(Cards.positionOf(card.page, face), scroll && !turning)
        }
        // And only the page we stayed on can dissolve anything: on a
        // diagonal the pager takes the old page away in the same frame, so
        // there is nothing left there to fade.
        applyRow(wasRow, leaving.takeIf { wasPage == card.page }, across = wasPage != card.page, pictured = pictured)
        // Somebody has come to look at the weather: what is written down
        // is read again, so an hour that has gone since is off the card,
        // and asked about again if it is old.
        if (card == Card.WEATHER) {
            showWeather()
            askTheSky()
        }
        // And the clock put up on its side, asked for by a widget or a
        // tile, stays as it was put up: [applyRow] has just brought back the
        // buttons that belong to the card upright.
        applyBedside()
    }

    /**
     * Takes a card away by dissolving everything on it except its dial.
     *
     * The dial goes at once, because its story is already being told by the
     * hands travelling on the card that replaced it — two dials fading
     * through each other would tell it twice. Everything else the card was
     * carrying has no such stand-in: the world-clock bubbles and the row of
     * buttons simply blinked out of existence.
     *
     * Only possible at all because the clock and the stopwatch share a
     * page now. When they were a diagonal apart the pager cut the whole
     * page in the same frame and nothing drawn on it afterwards was seen by
     * anybody — which is what made me say this could not be done.
     */
    private fun dissolveChrome(card: Card) {
        val container = containerOf(card) ?: return
        if (container.visibility != View.VISIBLE) return
        dialOf(card)?.visibility = View.INVISIBLE
        fadeCard(container, false, raise = false)
    }

    /**
     * A sideways swipe on a row the pager is not allowed to drag through.
     *
     * The bottom row is two cards wide and the pager is three, so dragging
     * it freely lands you on a page with nothing on it. Dragging is off
     * there — see [applyRow] — and the dials carry the gesture themselves:
     * to the card the shape says is that way, or nowhere at all.
     *
     * Always consumed, either way. Handing back a swipe the pager cannot
     * act on leaves the finger doing nothing visible, which reads as the
     * app having missed it.
     */
    private fun swipeSideways(card: Card, fingerRight: Boolean): Boolean {
        val there = Cards.neighbour(card, if (fingerRight) Direction.LEFT else Direction.RIGHT, face)
        if (there != null) goTo(there)
        return true
    }

    private fun goHomeToClock() = goTo(Card.CLOCK)

    /** The pictures of cards being left, while they fade — see [dissolveThrough]. */
    private val pictures = ArrayList<android.widget.ImageView>()

    /**
     * Takes the card being left away by fading a picture of it over the move.
     *
     * Between the clock and its two watches, on every face. The stopwatch
     * came in with a fade and the countdown with a jump — on the digits and
     * the world the stopwatch slid — because the stopwatch shares the
     * clock's page and the countdown is a diagonal away: the pager takes a
     * page away in the frame it is asked to, and what is no longer there
     * cannot be faded. A picture of it can, and the same picture serves the
     * card that shares the page, so there is one way in and out of both.
     *
     * Where the hands go on to the next dial the dial is left out of the
     * picture: they are seen travelling there on the dial that stays, which
     * is the story the move tells. On the digits and the world there are no
     * hands to tell it, and the whole card fades.
     *
     * The buttons along the foot are a picture of their own and go in
     * [FOOT_FADE_MS], so the row leaving and the button arriving where it
     * stood are not seen through each other for the whole of the fade.
     */
    private fun dissolveThrough(leaving: Card, handsCarry: Boolean) {
        val container = containerOf(leaving) ?: return
        if (container.visibility != View.VISIBLE || container.width <= 0) return
        val root = findViewById<ViewGroup>(android.R.id.content)
        // A picture of an earlier move still fading is of a card long gone.
        for (old in pictures.toList()) dropPicture(old)
        val dial = if (handsCarry) dialOf(leaving) else null
        val foot = footOf(leaving)?.takeIf { it.visibility == View.VISIBLE }
        val dialWas = dial?.visibility ?: View.VISIBLE
        dial?.visibility = View.INVISIBLE
        foot?.visibility = View.INVISIBLE
        val card = picture(container, root, "card")
        foot?.visibility = View.VISIBLE
        dial?.visibility = dialWas
        val footPicture = foot?.let { picture(it, root, "foot") }
        card?.let { fadePicture(it, root, CARD_FADE_MS) }
        footPicture?.let { fadePicture(it, root, FOOT_FADE_MS) }
    }

    /** The buttons along the foot of a card — see [dissolveThrough]. */
    private fun footOf(card: Card): View? = when (card) {
        Card.CLOCK -> homeButtonRow
        Card.STOPWATCH -> stopwatchContainer?.findViewById(R.id.stopwatch_back_button)
        Card.REVERSE -> countdownContainer?.findViewById(R.id.countdown_back_button)
        else -> null
    }

    /**
     * [view] as it is drawn now, in a picture laid where it is on the
     * screen, as faint as it is.
     *
     * Written down, and not painted: a list of what the view draws, which
     * the phone's graphics go through when the screen is next put up, as
     * they do the view's own. It was painted into a bitmap here, by the
     * processor and on the thread that draws, with the finger already off
     * the button. A world with its cloud and its night is a dozen
     * pictures one over another the size of the screen, and they were all
     * painted before a tap on the stopwatch was answered: twenty-two
     * seconds of it on the emulated phone.
     */
    private fun picture(view: View, root: ViewGroup, name: String): android.widget.ImageView? {
        if (view.width <= 0 || view.height <= 0) return null
        val drawn = android.graphics.Picture()
        view.draw(drawn.beginRecording(view.width, view.height))
        drawn.endRecording()
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        val base = IntArray(2).also { root.getLocationInWindow(it) }
        return android.widget.ImageView(this).apply {
            tag = name
            setImageDrawable(android.graphics.drawable.PictureDrawable(drawn))
            // Gone through once, and it is what came of it that fades, and
            // not all of it over again at every frame of the fade.
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            layoutParams = android.widget.FrameLayout.LayoutParams(view.width, view.height)
            translationX = (at[0] - base[0]).toFloat()
            translationY = (at[1] - base[1]).toFloat()
            alpha = view.alpha
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    /** Lays [image] over everything and fades it away in [durationMs], hand-clocked like the cards. */
    private fun fadePicture(image: android.widget.ImageView, root: ViewGroup, durationMs: Float) {
        root.addView(image)
        pictures += image
        val from = image.alpha
        val start = SystemClock.uptimeMillis()
        val ease = android.view.animation.AccelerateDecelerateInterpolator()
        val choreographer = android.view.Choreographer.getInstance()
        choreographer.postFrameCallback(object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (image !in pictures) return
                val t = ((SystemClock.uptimeMillis() - start) / durationMs).coerceIn(0f, 1f)
                image.alpha = from * (1f - ease.getInterpolation(t))
                if (t < 1f && image.isAttachedToWindow) {
                    choreographer.postFrameCallback(this)
                } else {
                    dropPicture(image)
                }
            }
        })
    }

    private fun dropPicture(image: android.widget.ImageView) {
        pictures.remove(image)
        (image.parent as? ViewGroup)?.removeView(image)
    }

    /** Every dial shares one pinch scale; [source] is the one being pinched. */
    private fun shareDialScale(scale: Float, source: ClockView?) {
        prefs.edit().putFloat(Prefs.DIAL_SCALE, scale).apply()
        for (dial in listOfNotNull(clockView, stopwatchClockView, countdownClockView)) {
            if (dial !== source) dial.dialScale = scale
        }
        s3Sand?.glassScale = scale
        // Growing the main dial shoves any bubble it swallows out of the way.
        if (source === clockView) worldBubbles.kickFromDial()
    }

    /**
     * The fallen pieces follow you from card to card.
     *
     * ClockView has had syncFallenFrom since the beginning and lost its only
     * caller when the cards were reordered, so knocking the hands off the
     * clock and swiping to the stopwatch quietly tidied the workshop. Only
     * C0 can shed hands — the chrono faces refuse to, being wound by hand —
     * so the mess hops from the last dial you looked at to the next one,
     * and a piece dragged home on either face stays home on both.
     */
    private var lastVisibleDial: ClockView? = null

    private fun visibleDial(): ClockView? = current()?.let { dialOf(it) }

    /** Which dial a card shows, if it has one. */
    private fun dialOf(card: Card): ClockView? = when (card) {
        // Null on a face with no dial, and it matters: the hand-over that
        // carries one card's hands onto the next asks this, and a dial
        // that is not on the screen has no hands to lend.
        Card.CLOCK -> clockView.takeIf { face.hands }
        Card.STOPWATCH -> stopwatchClockView
        Card.REVERSE -> countdownClockView
        Card.HOURGLASS, Card.CALENDAR, Card.WEATHER, Card.ALARM -> null
    }

    /**
     * The buttons under the clock, and which card each one opens.
     *
     * The hourglass's is the middle one and is kept as a field because
     * the rest of the app talks to it; the other four are only ever
     * looked up here.
     */
    private fun doorsFrom(root: View): List<Pair<Card, View?>> = listOf(
        Card.CALENDAR to root.findViewById<View>(R.id.to_calendar_button),
        Card.STOPWATCH to root.findViewById<View>(R.id.to_stopwatch_button),
        Card.HOURGLASS to modeButton,
        Card.REVERSE to root.findViewById<View>(R.id.to_countdown_button),
        Card.ALARM to root.findViewById<View>(R.id.to_alarms_button)
    )

    /**
     * Hides every card this face has not got, wherever it lives.
     *
     * Called from all three page binders rather than only from the middle
     * one, because the pager builds its pages when it reaches them: the
     * alarm card's container does not exist yet when the clock's page is
     * bound, so hiding it there hid nothing and the alarms turned up on a
     * face with no alarm. Cheap and idempotent, which is what lets it be
     * called three times.
     */
    private fun hideCardsThisFaceHasNot() {
        for (card in Card.entries - face.cards) containerOf(card)?.visibility = View.GONE
    }

    /** And which view is the whole card. */
    private fun containerOf(card: Card): View? = when (card) {
        Card.HOURGLASS -> hourglassContainer
        Card.CALENDAR -> calendarContainer
        Card.WEATHER -> weatherContainer
        Card.CLOCK -> clockContainer
        Card.ALARM -> alarmsContainer
        Card.STOPWATCH -> stopwatchContainer
        Card.REVERSE -> countdownContainer
    }

    private fun carryFallenHands() {
        val now = visibleDial() ?: return
        val before = lastVisibleDial
        if (before != null && before !== now) now.syncFallenFrom(before)
        lastVisibleDial = now
    }

    /** Whether the app is in front: what the calendar's sky asks before coming in — see [watchTheSand]. */
    private var resumed = false

    /** Whether the weather's card is the one in front, as last seen — see [watchTheSand]. */
    private var weatherIn = false

    /** The keys that work the watches, drawn — see [hintTheKeys]. */
    private var volumeHint: VolumeKeysHint? = null

    /** The watch the keys were last shown for, for this arrival at it, or null away from the watches. */
    private var hintedFor: Card? = null

    /** For the tests: that drawing. */
    internal fun volumeHintForTest(): VolumeKeysHint? = volumeHint

    /**
     * The first few times a watch is arrived at, the volume keys are shown
     * working it — see [VolumeKeysHint] — and never again once they have
     * been used on one: whoever has used them knows. Once for each
     * arrival, however often the card is laid out again while it is there.
     */
    private fun hintTheKeys() {
        val hint = volumeHint ?: return
        val card = current()
        if (!takesVolumeKeys()) {
            hint.hide()
            hintedFor = null
            return
        }
        if (hintedFor == card) return
        hintedFor = card
        if (prefs.getBoolean(Prefs.VOLUME_KEYS_KNOWN, false)) return
        val shown = prefs.getInt(Prefs.VOLUME_HINTS, 0)
        if (shown >= VolumeKeysHint.TIMES) return
        prefs.edit().putInt(Prefs.VOLUME_HINTS, shown + 1).apply()
        // Light on a dark ground and dark on a light one; and gone down at
        // night with the watch it is beside.
        val ink = if (androidx.core.graphics.ColorUtils.calculateLuminance(surroundColour) < 0.5) {
            0xFFEDEDED.toInt()
        } else {
            0xFF1E2128.toInt()
        }
        hint.ink = if (appliedNightLook && face.goesDownAtNight) ClockThemes.dimColour(ink) else ink
        hint.downLaps = card == Card.STOPWATCH && stopwatchRunning
        hint.show()
    }

    /** The keys have worked a watch: whoever pressed them knows, and is not shown them again. */
    private fun keysKnown() {
        if (!prefs.getBoolean(Prefs.VOLUME_KEYS_KNOWN, false)) {
            prefs.edit().putBoolean(Prefs.VOLUME_KEYS_KNOWN, true).apply()
        }
        volumeHint?.hide()
    }

    /**
     * The sand feels the phone only while it is the card in front.
     *
     * Its page sits beside the clock's, built and laid out off the edge of
     * the screen so a swipe can bring it in, and to Android a view there is
     * on show: left to itself the glass read the accelerometer at game rate
     * the whole time the clock was being looked at.
     */
    private fun watchTheSand() {
        hintTheKeys()
        // And the weather's card, which comes in each time it is arrived
        // at — see [WeatherCardView.enter].
        val weather = current() == Card.WEATHER
        if (weather && !weatherIn) weatherCardView?.enter()
        weatherIn = weather
        s3Sand?.watched = current() == Card.HOURGLASS
        // And the sky on the calendar's card, which comes in to the year
        // each time it is arrived at — see [ClockView.calendarWatched].
        orreryCardView?.calendarWatched = current() == Card.CALENDAR && resumed
    }

    /** The toolbox appears with the mess and goes with it. */
    private fun showReassembleIfNeeded() {
        val wanted = dialJob == null && row == Row.MIDDLE && sceneIsDisarranged()
        reassembleButton?.visibility = if (wanted) View.VISIBLE else View.GONE
        orreryToolbox?.visibility =
            if (orreryCardView?.isDisarranged() == true) View.VISIBLE else View.GONE
    }

    private fun sceneIsDisarranged(): Boolean =
        digitalView?.isDisarranged() == true ||
            clockView?.isDisarranged() == true ||
            stopwatchClockView?.isDisarranged() == true ||
            countdownClockView?.isDisarranged() == true ||
            worldBubbles.anyMoving()

    private fun applyRow(from: Row = row, leaving: Card? = null, across: Boolean = false, pictured: Boolean = false) {
        val setting = dialJob != null
        clockView?.let {
            if (setting) {
                // C0 borrows the wind-to-set engine to pick an alarm time, a
                // reminder time, or how long an activity lasts.
                it.chronoProvider = alarmTimeProvider
                it.chronoSettable = true
                // On regardless of the setting while a time is being wound:
                // this is the one moment the sky has to be on the face,
                // because it is the feedback that says which seven you have
                // landed on. A length gets it too — it says whether the
                // thing ends in the light.
                dressSkyToken(it, setting = true)
                // And no second hand. Nobody sets an alarm for twenty past
                // seven and eleven seconds: the hand is one more thing to
                // catch by accident on a face where two others have to be
                // placed exactly, and it says nothing either of them does
                // not. The same goes for a length.
                it.showSecondHand = false
                // The minute hand comes back whatever the setting says.
                // Choosing an alarm for twenty past seven with the hour
                // hand alone is choosing it to the nearest half hour, and
                // this is the one screen where the hand is not decoration.
                it.showMinuteHand = true
                // And the tenths hand with it: it is the second hand's own
                // decoration, and leaving it spinning on a face with no
                // second hand on it is the strangest of both worlds.
                it.fastHand = ClockView.FastHandMode.NONE
                // A length is a length, whoever it belongs to. Only the
                // reminder's used the countdown magnets before, so winding
                // "how long does this last" on an alarm snapped to the grid
                // meant for times of day.
                it.magnetProfile = if (dialJob?.isLength == true) {
                    ClockView.MagnetProfile.COUNTDOWN
                } else {
                    ClockView.MagnetProfile.ALARM
                }
                // The detents count from the hour the thing starts at, so
                // "and it lasts twenty minutes" has a magnet to land on.
                it.magnetOrigin = dialMagnetOrigin
                // Both jobs wind a time of day, and a day is twenty-four
                // hours long: past that the dial reads 00:00.
                it.chronoWrapsDay = true
            } else {
                it.chronoProvider = null
                it.chronoSettable = false
                // Back to a clock telling the time, so the sky goes back to
                // being the user's choice. Wind the hands forward with it on
                // and the sun sets under your finger, which is both the
                // proof the sunrise arithmetic works and the only way to
                // watch a whole day go past without waiting for one.
                dressSkyToken(it, setting = false)
                it.cometsEnabled = prefs.getBoolean(Prefs.COMETS, false)
                it.zodiacShown = prefs.getBoolean(Prefs.ZODIAC, false)
                it.handShadows = prefs.getBoolean(Prefs.HAND_SHADOWS, false)
                it.shadowLatitude = clockView?.shadowLatitude ?: HandShadow.NO_FIX_LATITUDE
                it.shadowLongitude = clockView?.shadowLongitude ?: 0.0
                it.showSecondHand = prefs.getBoolean(Prefs.SECOND_HAND, true)
                it.showMinuteHand = prefs.getBoolean(Prefs.MINUTE_HAND, true)
                it.fastHand = readFastHand()
                it.magnetOrigin = 0L
                it.chronoWrapsDay = false
                it.magnetProfile = ClockView.MagnetProfile.COUNTDOWN
            }
            it.chronoButtons = false
        }
        // The digital answer to winding the hands: the digits themselves
        // are the setter, and a finger rolls them. Same banner, same
        // confirm, same working value — only the instrument differs.
        digitalView?.let {
            it.settingMs = if (setting) alarmWorkingMs else null
            it.onSettingChanged = { ms -> if (dialJob != null) alarmWorkingMs = ms }
            it.onDetent = { chimePlayer.playTick() }
        }
        stopwatchClockView?.chronoRunning = stopwatchRunning
        homeButtonRow?.visibility = if (setting) View.GONE else View.VISIBLE
        // Bubbles belong to the clock, and fade with it.
        fadeCard(bubbleLayer, row == Row.MIDDLE && !setting, raise = false)
        settingsButton?.visibility = if (setting) View.GONE else View.VISIBLE
        showReassembleIfNeeded()
        // The dial that is about to appear starts its hands where the one
        // leaving has them, and covers the distance itself. Seeded before
        // the swap, so the first frame it draws is already on its way — and
        // *before* the crowns below are switched off, because the arriving
        // dial inherits the outgoing one's crown by asking whether it had
        // one. Asked after, the answer was already no, so the inheritance
        // never once fired in the app however well it worked on its own.
        //
        // Only between rows: a move along a row scrolls the pager with both
        // cards on screen at once, and hands that jump across to start
        // travelling while you can see where they came from are not a
        // hand-over, they are a glitch.
        val handsCarryIt = from != row && handOverSource != null && visibleDial() != null
        if (from != row) handOverHands() else handOverSource = null
        // The crown and the pushers belong to the cards that have them, and
        // they arrive with them: setting the flag is what starts their
        // fade, so it is set on every move rather than once when the page
        // was built — which is why they used to be simply always there.
        // Which timer face was last looked at, so the notification and the
        // sand widget come back to the one actually in use.
        Cards.on(Cards.pageAt(pager.currentItem, face), row, face)?.let { here ->
            if (here == Card.REVERSE || here == Card.HOURGLASS) {
                prefs.edit().putBoolean(Prefs.TIMER_ON_DIAL, here == Card.REVERSE).apply()
            }
        }
        stopwatchClockView?.chronoButtons = row == Card.STOPWATCH.row
        countdownClockView?.chronoButtons = row == Card.REVERSE.row
        // A card arrives from the direction it lives in and the one it
        // replaces leaves the opposite way: the hourglass drops in from
        // above, the clock rises from below. A cross-fade said nothing
        // about where either of them was; a slide says it without a word.
        //
        // Unless there are hands to do the talking. Between two dials the
        // cards must not move at all: the whole point is one instrument
        // changing its job, and a card sliding underneath while the hands
        // travel tells the same story twice, badly. That used to fall out
        // of "is this a diagonal", which was true of clock-to-stopwatch
        // only for as long as they were on different pages — put them on
        // the same page and the slide came back.
        //
        // Nor when the page has changed as well as the row. The pager has
        // taken the card that was being looked at away in the same frame,
        // and what a slide then shows is the page arrived at, rearranging
        // itself: whatever card of the old row lives there, on its way
        // out. Coming back from the weather that was the hourglass, which
        // nobody had been looking at, sliding off the top of the clock's
        // page — reported from a phone as the sand glitching and
        // flickering before the clock came back. Going to the weather it
        // was the month page under it. [slideCard] has always said a
        // diagonal gets no movement; only the diagonals between two dials
        // ever got none.
        // Nor when a picture of the card being left is fading over the
        // move: the cards underneath change at once — see [dissolveThrough].
        val slide = if (handsCarryIt || across || pictured) 0f else Cards.slideFrom(from, row).toFloat()
        // The card being left, when the hands are carrying the move and it
        // is not the pager that takes it away, nor a picture of it.
        val dissolving = leaving?.takeIf { handsCarryIt && it.row != row && !pictured }
        for (card in face.cards) {
            if (card == dissolving) continue
            // A card that is about to show gets its dial back: the last
            // time it was left, the dial was hidden out from under it.
            if (card.row == row) dialOf(card)?.visibility = View.VISIBLE
            // Each card slides from its own side, so the one going up and
            // the one coming down pass each other rather than both drifting
            // the same way.
            val own = if (card.row.ordinal >= row.ordinal) slide else -slide
            slideCard(containerOf(card), card.row == row, own)
        }
        dissolving?.let { dissolveChrome(it) }
        // The bottom row is two cards wide, so there is a page under it
        // with nothing on it, and the pager will happily drag you onto it:
        // swallowing the gesture in the dial does not stop it, because by
        // the time a swipe has been recognised the pager has been scrolling
        // for a while already. Only the middle row is safe to drag through.
        pager.isUserInputEnabled = swipes()
        watchTheSand()
        // The watches stand upright. Asked for from a phone: on its side
        // the stopwatch laid its screen of digits over its dial, and a
        // watch is worked with the volume keys as well as a finger — which
        // is when a phone gets shaken about, after a win, and a screen
        // that turned over then went mad. Off them it is the phone's again.
        // And the bedside clock on its side — see [orientationWanted].
        requestedOrientation = orientationWanted()
        carryFallenHands()
        updateCountdownUi()
    }

    private fun updateCountdownUi() {
        countdownClockView?.chronoSettable = !countdownRunning
        countdownClockView?.chronoRunning = countdownRunning
        s3Sand?.setTime(countdownTotalMs, countdownRemaining())
        sandStartStop?.setText(if (countdownRunning) R.string.chrono_pause else R.string.chrono_start)
        syncS3DurationChecks()
    }

    /**
     * The sundial, dressed from the same stored answers.
     *
     * Latitude first, because it is the one number the instrument cannot
     * do without: it is the angle the style stands at and it is inside
     * every hour line. Taken from the last fix when there is one and the
     * owner has not overruled it, and from the slider otherwise — a face
     * that only works with a location is a face that does not work
     * indoors, on a plane, or for anybody who will not tell a clock where
     * they are.
     */
    private fun applySundialPreferences(theme: ClockTheme) {
        val dial = sundialView ?: return
        dial.theme = theme
        // On its wall, the wall's — see [Wall].
        dial.kind = Wall.kind(chosenSundialKind(), wall)
        dial.plate = Sundial.Plate.entries
            .firstOrNull { it.key == prefs.getString(Prefs.SUNDIAL_PLATE, null) }
            ?: Sundial.Plate.ROUND
        DayNight.configure(this)
        val byHand = prefs.getBoolean(Prefs.SUNDIAL_LATITUDE_FIXED, false)
        dial.latitude =
            if (!byHand && DayNight.hasFix()) DayNight.latitudeNow()
            else prefs.getInt(Prefs.SUNDIAL_LATITUDE, 40).toDouble()
        dial.longitude = if (DayNight.hasFix()) DayNight.longitudeNow() else 0.0
        dial.roman = prefs.getBoolean(Prefs.SUNDIAL_ROMAN, true)
        dial.motto = prefs.getBoolean(Prefs.SUNDIAL_MOTTO, true)
        dial.halfHours = prefs.getBoolean(Prefs.SUNDIAL_HALVES, true)
        dial.civilShadow = prefs.getBoolean(Prefs.SUNDIAL_CIVIL_SHADOW, false)
        dial.compass = prefs.getBoolean(Prefs.SUNDIAL_COMPASS, false)
        dial.instruments = prefs.getBoolean(Prefs.SUNDIAL_GLASS, false)
        // Read out of what was written down last time, the same as the
        // dial's own sky token — see [WeatherStore]. Nothing on this face
        // fetches anything.
        dial.outside = WeatherStore.cached(this)
        // One listener, two faces. Whichever of them wants it keeps it on.
        listenForBearing(dial.compass || worldIsPointing())
    }

    /**
     * The cloud for a globe showing [atMs]: the hourly frame near that
     * instant if that kind is chosen and the phone has one, with the
     * daily photograph's past where the hours' satellites see, and the
     * daily photograph's for the day if not — see [CloudLayers].
     */
    private fun cloudsAt(atMs: Long): SatelliteClouds.Field? = CloudLayers.at(this, atMs)

    /**
     * The world, dressed from the same stored answers.
     *
     * The dot is the only thing here that can be missing: a clock whose
     * hand sits at nought because it has never had a location fix is a
     * clock that is confidently wrong, so it is not drawn at all until
     * the app knows where it is.
     */
    private fun applyHemispherePreferences(theme: ClockTheme) {
        val world = hemisphereView ?: return
        world.theme = theme
        world.view = Hemisphere.View.entries
            .firstOrNull { it.key == prefs.getString(Prefs.HEMISPHERE_VIEW, null) }
            // Over you needs to know where you are: until the phone has
            // said, the view it would have had.
            ?.takeIf { it != Hemisphere.View.HERE || DayNight.hasFix() }
            ?: Hemisphere.defaultView(if (DayNight.hasFix()) DayNight.latitudeNow() else 0.0)
        // Nailed down, or pointed. Pointed needs a fix — the sun's bearing
        // is a fact about where you are standing — so a phone that has
        // never had one falls back to the setting rather than putting the
        // sun in a confidently wrong place.
        val pointing = prefs.getBoolean(Prefs.HEMISPHERE_COMPASS, false) && DayNight.hasFix()
        if (!pointing) world.sunAt = prefs.getInt(Prefs.HEMISPHERE_SUN_AT, 0).toDouble()
        listenForBearing(pointing || (sundialView?.compass ?: false))
        // All of the weather looked up somewhere else, now as much as when
        // the world is turned: see [HemisphereView.lookUp]. It was asked
        // for here as well, on the thread that draws and for each page the
        // app was built of, and nothing was on the screen until it had
        // been made.
        world.lookUp = HemisphereView.ELSEWHERE
        // The clouds, if they have been asked for and have arrived: the
        // hour's off the weather satellites where that kind is chosen
        // and a frame is near, and yesterday's photograph's otherwise.
        // Read off the disc and never fetched here — see [CloudStore]
        // and [LiveCloudStore], which fetch on threads of their own.
        world.cloudsOn = { at -> cloudsAt(at) }
        world.cloudsDayOn = { at -> CloudLayers.dayWorn(this, at) }
        // Or no veil at all and the day's photograph for the ground —
        // see [SatellitePhoto]. One kind of cloud is chosen, so of these
        // stores only the ones that kind uses have anything to hand over.
        // Asked for as the globe draws, the first frame included.
        world.photoOn = { at -> PhotoStore.cached(this, at) }
        if (CloudStore.wanted(this)) CloudStore.refreshInBackground(this)
        if (LiveCloudStore.wanted(this)) LiveCloudStore.refreshInBackground(this)
        if (PhotoStore.wanted(this)) PhotoStore.refreshInBackground(this)
        // And everything the phone already has, made ready before a finger
        // turns the world through it — once the world has on what it is to
        // wear now, which is not to wait for the hours it may be turned to.
        world.onDressed = { CloudLayers.preload(this) }
        // And last night's lights, the same way: read off the disc,
        // fetched on threads of their own that touch nothing but files.
        world.lightsOn = { at -> NightLightStore.skyFor(this, at) }
        if (NightLightStore.wanted(this)) NightLightStore.refreshInBackground(this)
        world.hourRing = prefs.getBoolean(Prefs.HEMISPHERE_RING, true)
        world.hourNumbers = prefs.getBoolean(Prefs.HEMISPHERE_NUMBERS, true)
        world.showSun = prefs.getBoolean(Prefs.HEMISPHERE_SUN, true)
        world.showMoon = prefs.getBoolean(Prefs.HEMISPHERE_MOON, true)
        world.moonlight = prefs.getBoolean(Prefs.HEMISPHERE_MOONLIGHT, true)
        // What is armed, so the rim of hours can carry it: everything that
        // rings in the day the world is showing, asked of the scheduler,
        // which is who rings it — see [AlarmScheduler.ringsInTheDayFrom].
        world.alarmsOn =
            if (!prefs.getBoolean(Prefs.HEMISPHERE_ALARMS, true)) null
            else { from -> AlarmScheduler.ringsInTheDayFrom(from, alarms, reminders) }
        // And the world clock's cities, a dot of its own colour on each,
        // with what it is called and what its clocks say.
        world.hour24 = prefs.getBoolean(Prefs.HOUR_24, true)
        world.places = WorldClocks.chosen(prefs).mapIndexedNotNull { i, city ->
            ZonePlaces.of(this, city.tzId)?.let {
                HemisphereView.Place(
                    it.lat, it.lon, city.zone,
                    HemisphereView.PLACE_COLOURS[i % HemisphereView.PLACE_COLOURS.size], city.name
                )
            }
        }
        DayNight.configure(this)
        world.located = DayNight.hasFix()
        if (DayNight.hasFix()) {
            world.latitude = DayNight.latitudeNow()
            world.longitude = DayNight.longitudeNow()
        }
        if (desk) fitTheDesk()
    }

    /**
     * Whatever rings first, alarm or reminder, or nothing.
     *
     * The same sum the quick-settings tile does — see [AlarmTileService] —
     * because they are answering the same question and two answers to it
     * that can disagree is worse than either.
     */
    private fun nextRingMs(): Long? {
        val now = TimeKeeper.nowMs()
        val alarm = AlarmStore.all(this)
            .filter { it.enabled }
            .minOfOrNull { AlarmScheduler.nextOccurrence(it) }
        val reminder = ReminderStore.all(this)
            .filter { it.rings }
            .map { it.ringAtMillis() }
            .filter { it > now }
            .minOrNull()
        return listOfNotNull(alarm, reminder).minOrNull()
    }

    /**
     * Which way round this phone writes dates.
     *
     * Asked of the system rather than guessed from the language: the two
     * are not the same question, and somebody living somewhere that writes
     * dates the other way round has already answered this once, in the
     * place every other app on the phone reads it from.
     */
    private fun phoneWritesDayFirst(): Boolean =
        android.text.format.DateFormat.getDateFormatOrder(this).firstOrNull() != 'M'

    private fun isNightNow(): Boolean {
        val cal = Calendar.getInstance()
        cal.timeInMillis = TimeKeeper.nowMs()
        return NightWindow.isNight(
            cal.get(Calendar.HOUR_OF_DAY),
            prefs.getInt(Prefs.NIGHT_FROM, NightWindow.DEFAULT_FROM),
            prefs.getInt(Prefs.NIGHT_TO, NightWindow.DEFAULT_TO)
        )
    }

    private fun stopwatchElapsed(): Long = stopwatch.elapsed()

    private fun countdownRemaining(): Long = countdown.remaining()

    /**
     * The last thing a pusher was felt to do. Only the tests read it: a
     * press that reaches [pushed] is a press that reached the vibrator, so
     * a call site that forgets to say what it did shows up here.
     */
    internal var lastPusherFeel: Pusher.Feel? = null
        private set

    /**
     * A pusher pressed, felt rather than seen.
     *
     * This used to ask the dial for haptic feedback — LONG_PRESS to start
     * and VIRTUAL_KEY for everything else — and on a real phone the second
     * of those cannot be felt at all through a case, so starting buzzed and
     * stopping appeared to do nothing. Stopping is the press that most
     * needs confirming, since it is the one that has to land on the
     * instant.
     */
    private fun pushed(feel: Pusher.Feel) {
        lastPusherFeel = feel
        Pusher.play(this, feel)
    }

    /** Start/Pause pusher on the stopwatch dial (S-1). */
    private fun toggleStartPause() {
        val nowRunning = stopwatch.startOrStop()
        stopwatchClockView?.chronoRunning = nowRunning
        // A running stopwatch is something you are watching, so it keeps
        // the screen; a stopped one has no such claim.
        keepScreenAwake()
        pushed(if (nowRunning) Pusher.Feel.START else Pusher.Feel.STOP)
        saveStopwatch()
    }

    /**
     * The lower pusher, by the convention real chronographs have: running,
     * it records a lap; stopped, it resets, and clears them.
     */
    private fun lapOrReset() {
        if (stopwatchRunning) {
            lapChrono()
        } else {
            resetChrono()
            stopwatchClockView?.clearLaps()
        }
        saveStopwatch()
    }

    private fun resetChrono() {
        // Remembered only when there is something to remember, so pressing
        // reset twice does not replace the last race with nothing.
        val was = stopwatch.elapsed()
        if (was > 0L) lastRunMs = was
        stopwatch.reset()
        stopwatchClockView?.chronoRunning = false
        stopwatchClockView?.glideChronoTo(was, 0L)
        pushed(Pusher.Feel.RESET)
    }

    /** The lower pusher on a running stopwatch: this lap goes on the list. */
    private fun lapChrono() {
        stopwatchClockView?.recordLap()
        chimePlayer.playTick()
        pushed(Pusher.Feel.LAP)
    }

    /** Start/Pause on the countdown dial (second page in chrono mode). */
    private fun toggleCountdown() {
        val was = countdown.running
        val nowRunning = countdown.startOrStop()
        if (nowRunning) {
            // Published straight away: the tile in the shade knows about a
            // countdown started in the app without the app telling it.
            CountdownService.publish(this, countdownEndsAt, countdownTotalMs)
            pushed(Pusher.Feel.START)
        } else if (was) {
            CountdownService.clearPublished(this)
            pushed(Pusher.Feel.STOP)
        }
        updateCountdownUi()
        // A countdown that has just been started, or stopped, changes
        // whether this card has any claim on the screen staying lit.
        keepScreenAwake()
        saveCountdown()
    }

    private fun resetCountdown() {
        // To nothing, like the stopwatch's reset beside it. It used to mean
        // "again" — back to the length it was last set to — which is what a
        // kitchen timer's reset means and is a perfectly good button. It is
        // also the opposite of what the pusher one card away does, and the
        // two dials are the same dial with different hands: a reset that
        // clears on one page and refills on the other is a button whose
        // meaning depends on which way you swiped to get there.
        //
        // Nothing is lost by it. The length goes to the crown, which is
        // where this watch already keeps its second thoughts — see
        // [restoreLastCountdown].
        //
        // The hands travel there rather than arriving: everything else on
        // this dial travels, and a jump reads as a glitch.
        val was = countdownRemaining()
        // What the crown remembers is the length somebody *set*, not what
        // was left of it. This wrote the remaining time here, so a ten
        // minute countdown stopped with three minutes to go and reset came
        // back as three minutes — the crown taking you to the end of the
        // count instead of to the beginning of it, which is the one thing
        // it exists not to do. The length is remembered where a length is
        // chosen: on release of the hands, and on adopting one from
        // outside.
        countdown.reset()
        countdownClockView?.glideChronoTo(was, 0L)
        pushed(Pusher.Feel.RESET)
        CountdownService.clearPublished(this)
        updateCountdownUi()
        HourglassWidgetProvider.pushIdle(this)
        saveCountdown()
    }

    /**
     * The crown on the countdown: the last length it was set to, put back.
     *
     * The stopwatch's crown does exactly this with the last race, and for
     * exactly the same reason — a dial reading zero has been either never
     * used or cleared, and only one of those is worth offering to undo. A
     * three-minute timer cleared by accident is three minutes to wind back
     * by hand, and the crown is where a mechanical watch keeps the way out
     * of that.
     *
     * Only from zero. A countdown with something on it is not asking to be
     * replaced, and the crown's other job — tidying the scene — still
     * happens either way.
     */
    private fun restoreLastCountdown() {
        if (countdownRunning) return
        val back = lastCountdownMs
        if (back <= 0L) return
        countdown.setTo(back)
        countdownClockView?.glideChronoTo(0L, back)
        updateCountdownUi()
        HourglassWidgetProvider.pushIdle(this)
    }

    /**
     * The click, or the bird.
     *
     * The cuckoo belongs to the crown having *done* something — put the
     * hands back, or torn up the cheater's stamp. Winding a tidy dial set a
     * whole bird off for nothing, several times a minute, which is how a
     * good joke becomes a bad one. A tidy dial gets a click.
     */
    private fun crownSound(tidied: Boolean) {
        if (tidied) chimePlayer.playCuckoo() else chimePlayer.playTick()
    }

    /**
     * The last race, put back on a stopwatch that has been cleared.
     *
     * A stopwatch reads zero for two different reasons — it has never been
     * run, or it has been run and cleared — and only one of them is worth
     * offering to undo. So the reading is remembered when it is cleared and
     * not when it is already zero, which is what keeps a second and third
     * press of reset from wiping the memory of the first.
     */
    private fun restoreLastRun() {
        val back = lastRunMs
        if (back <= 0L || stopwatchRunning || stopwatch.elapsed() != 0L) return
        stopwatch.restore(back, 0L, false)
        saveStopwatch()
        stopwatchClockView?.glideChronoTo(0L, back)
        stopwatchClockView?.invalidate()
    }

    /** The reading the stopwatch had when it was last cleared. */
    private var lastRunMs = 0L

    // ------------------------------------------------- scheduled chimes

    private fun onMinuteBoundary() {
        // Night mode keeps the house quiet: no bells while the dial is dim.
        if (!bellsEnabled || appliedNightDim) return
        // So does an alarm going off, unless the bells have been given the
        // right of way. The same rule the background bells follow, asked of
        // the same place — this used to be the half that could disagree.
        if (!Bells.mayStrike(
                prefs.getString(Prefs.BELL_PRIORITY, Bells.PRIORITY_ALARM),
                AlarmService.ringing
            )
        ) {
            return
        }
        val now = Calendar.getInstance()
        now.timeInMillis = TimeKeeper.nowMs()
        chimeAt(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
    }

    /**
     * The last peal struck and how many have been struck at all, for the
     * tests to check the wiring by.
     *
     * The count is not redundant. Two consecutive hours of the same style
     * sound identical, so the last peal alone cannot tell a bell that rang
     * twice from one that did not ring at all — and "rang when it should
     * have kept quiet" is precisely the failure worth catching.
     */
    internal var lastPeal: Bells.Peal? = null
        private set

    internal var pealsStruck = 0
        private set

    /**
     * The hour, or half past it, in whatever the bells are set to.
     *
     * Which strikes to play is [Bells]' decision and not this screen's: the
     * service that rings with the app closed and the preview button in the
     * settings both used to carry their own copy of the same rule.
     */
    internal fun chimeAt(hourOfDay: Int, minute: Int) {
        // Which minutes count is [Bells]' business too. This used to keep
        // its own list of them, which was fine while the list was "the hour
        // and half past" and wrong the moment there were quarters.
        val peal = Bells.peal(bellStyle, hourOfDay, minute, bellMarks) ?: return
        lastPeal = peal
        pealsStruck++
        chimePlayer.play(peal)
    }

    // -------------------------------------- winding-interaction sounds

    override fun onTickCrossed() {
        chimePlayer.playTick()
    }

    override fun onHourCrossed() {
        chimePlayer.playBellSequence(
            1, pairGrouping = false,
            frequency = ChimePlayer.WINDING_BELL_HZ, ringSeconds = 0.9
        )
    }

    override fun onBeadHourCrossed() {
        chimePlayer.playBeep(beepLevel())
    }

    override fun onDayCrossed() {
        chimePlayer.playBellSequence(
            3, pairGrouping = false,
            frequency = ChimePlayer.DAY_CHIME_HZ, ringSeconds = 0.8, interval = 0.18
        )
    }

    override fun onHandMounted() {
        chimePlayer.playTick()
        chimePlayer.playBellSequence(
            1, pairGrouping = false,
            frequency = ChimePlayer.DAY_CHIME_HZ, ringSeconds = 0.5
        )
    }

    override fun onExploded() {
        chimePlayer.playBellSequence(
            2, pairGrouping = false,
            frequency = 150.0, ringSeconds = 2.0, interval = 0.12
        )
    }

    override fun onCheater() {
        // Sad trombone-ish womp-womp for the stopwatch cheater.
        chimePlayer.playBellSequence(
            2, pairGrouping = false,
            frequency = 110.0, ringSeconds = 0.8, interval = 0.28
        )
    }

    companion object {
        /** How long the app has to have been on the screen to count as open — see [LastFall.opening]. */
        private const val UP_MS = 10_000L

        /**
         * How long the "just tomorrow" offer stays on screen.
         *
         * Long enough to read and notice; short enough that it is not a
         * thing to be dismissed. Ignoring it is a way of answering, and an
         * offer that has to be got rid of is the dialog again wearing a
         * different shape.
         */
        const val SKIP_BUBBLE_MS = 6_000L

        /**
         * What the running clock's tick has been doing, for whoever asks in
         * the settings.
         *
         * Here rather than on the instance because the settings are a
         * different activity, and the numbers worth reading are the ones
         * from the clock that has been ticking all night.
         */
        @Volatile
        var lastTickRecord: Ticker.Record? = null

        /**
         * Whether the clock is on screen, resumed, striking its own hours.
         *
         * Read by [BellService], which the background chain delivers to on
         * the same second whether the app is open or not: the chain is
         * re-armed every time the app is left and nothing disarmed it on
         * the way back in. With the app in front the hour is this screen's
         * to strike, and the service keeps quiet.
         */
        @Volatile
        var inFront = false
            internal set

        /** See [clockForTest]. */
        @Volatile
        internal var lastRecreateReason: String? = null

        /**
         * Whether the next screen to be built is to be a night one or a
         * day one because of a face a widget has lent, or null for
         * whatever the stored face says — see [attachBaseContext], which
         * cannot read the request the face is lent in, and which takes
         * this away as it reads it. Static, because the screen that
         * finds out is thrown away for the one that is told.
         */
        private var nightForALentFace: Boolean? = null

        /** Whether the screen before this one was thrown away for that reason. */
        private var rebuiltForNight = false

        /**
         * Set by an instance being rebuilt behind another screen, for the
         * instance built in its place to read once — see [behind].
         */
        private var builtBehind = false

        /**
         * How long after a face is tapped in the settings the screen
         * behind them is rebuilt for it: long enough for the settings to
         * have redrawn themselves around the answer first.
         */
        internal const val REBUILD_BEHIND_AFTER_MS = 450L

        /** The keypad a time is typed on, on the faces that type them — see [typeTheTime]. */
        internal const val TYPED_TIME = "typed_time"

        /**
         * When the window is handed back after the screen has arrived: past
         * the system's move between screens, which is about a third of a
         * second and half a second on the slower phones, and again later.
         */
        internal val WINDOW_SETTLES_AFTER_MS = longArrayOf(800L, 2_400L)

        /** How long a rebuild that has been asked for is taken to be on its way. */
        private const val REBUILD_GRACE_MS = 2_000L

        const val EXTRA_OPEN_ALARMS = "extra_open_alarms"
        const val EXTRA_OPEN_TIMER = "extra_open_timer"
        const val EXTRA_OPEN_CALENDAR = "extra_open_calendar"

        /**
         * From the solar-system widget: open the clock with the sky
         * already up.
         *
         * Somebody who taps a picture of the planets is asking for the
         * planets, not for the front page with the planets one gesture
         * away — and the gesture is a tap on the sun, which is not
         * something a first-time tapper of the widget necessarily knows.
         */
        const val EXTRA_OPEN_SKY = "extra_open_sky"
        const val EXTRA_OPEN_WEATHER = "extra_open_weather"

        /**
         * From a widget that is a picture of a clock: the clock, whatever
         * card the app was last left on.
         */
        const val EXTRA_OPEN_CLOCK = "extra_open_clock"

        /**
         * From a widget pinned to one clock: show me that clock, once.
         *
         * Tapping a picture of the globe and arriving at a dial is the
         * widget lying about what it is. Tapping it and having the app
         * *change* to the globe would be worse — a widget is not a
         * setting, and somebody with four of them on a home screen would
         * be reconfiguring their clock every time they looked at one. So
         * it is a visit: the face is borrowed for as long as the app is
         * open and given back on the way out.
         */
        const val EXTRA_SHOW_FACE = "extra_show_face"

        /**
         * From the bedside clock's watch — see [Nightstand]: the phone has
         * been put on its charger, and the clock comes up on its side, over
         * the lock, and stays lit until the charger comes out.
         */
        const val EXTRA_NIGHTSTAND = "extra_nightstand"

        /** Kept across a screen built again: whether it was the bedside clock. */
        private const val STATE_NIGHTSTAND = "state_nightstand"

        // The pager's three columns. Which card of each is showing is the
        // row's business, and both live in Cards, where the shape is.
        const val PAGE_LEFT = Cards.PAGE_LEFT
        const val PAGE_HOME = Cards.PAGE_HOME
        const val PAGE_RIGHT = Cards.PAGE_RIGHT

        private const val DEFAULT_COUNTDOWN_MS = 5 * 60_000L

        /**
         * How long a card takes to dissolve into the one behind it, and how
         * long everything else that fades on a mode change takes with it.
         *
         * One number, because the complaint that keeps coming back is not
         * that a fade is missing but that they do not agree: the crown used
         * to take 500 ms, the face 700, the bubbles 500, so whichever
         * finished first looked like the one thing that had been left out.
         * Matched to the dial's own transition, which is the motion the
         * whole gesture is built around.
         */
        private const val CARD_FADE_MS = 700f

        /** The buttons along a card's foot, going: quicker than the card — see [dissolveThrough]. */
        private const val FOOT_FADE_MS = 300f

        /** The clock and its two watches, between which the card being left fades. */
        private val WATCHES = setOf(Card.CLOCK, Card.STOPWATCH, Card.REVERSE)

        /**
         * How long a card takes to slide between the two rows. Shorter
         * than the fade it replaces: a movement reads as soon as it starts,
         * where a dissolve has to finish before you know what you are
         * looking at.
         */
        private const val CARD_SLIDE_MS = 320f

        /** The alarms card at night. */
        private const val NIGHT_DIM_ALPHA = 0.45f

        /** How much of themselves the page's buttons keep at night: what the night leaves of a colour. */
        private const val NIGHT_BUTTONS = 0.30f

        /** How long the dial shows its night to someone who has just put the luminous paint on by day: long enough to look, and go back. */
        private const val PAINT_SHOWN_MS = 8_000L

        /**
         * How fast a swipe on the stage must be going, in dp a second, to
         * count as flung — the pager's own feel. How it settles is the
         * stage's spring — see [Stage.Spring].
         */
        private const val STAGE_FLING_DP = 400f

        /**
         * How long the stage has stood at the dial alone before its bubbles
         * come up. Somebody going past it swipes again within the second.
         */
        private const val BUBBLES_WAIT_MS = 1_500L

        /** How far off the dial alone, in stands, the stage goes before its bubbles are let go. */
        private const val BUBBLES_LET_GO = 0.04f

        /** Room at the foot of the alarms' list on the stage, where there is no button over it. */
        private const val STAGE_LIST_FOOT_DP = 24f

        /**
         * How far the smoothed gravity may move, in m/s², and the phone
         * still be lying still: about two degrees of tilt — less than a
         * hand holding it ever keeps to, more than a table ever shakes.
         */
        private const val STILL_DRIFT = 0.35f
    }
}
