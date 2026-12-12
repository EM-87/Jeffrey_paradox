package com.em87.weirdclock

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Full-screen ringing UI shown over the lock screen. */
class AlarmRingActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Before anything is laid out, let alone drawn. Set after the
        // window was up, the screen came on at whatever brightness the
        // phone was on and *then* dropped to the glow — a blink, which is
        // the opposite of a gentle wake.
        startGentleWake()
        setContentView(R.layout.activity_alarm_ring)
        SystemChrome.paint(this)
        // Clear of the keypad too, which a sum brings up: see
        // [SystemChrome.padForBars]. What is above it is the screen that
        // is left, and the sum stands in the middle of that.
        SystemChrome.padForBars(findViewById(android.R.id.content), keypad = true)

        // Stopped from the notification, or given up after three minutes:
        // either way this screen has nothing left to offer.
        AlarmService.onStopped = { runOnUiThread { finish() } }

        // Time since it went off, ticking up. Based on when the service
        // started ringing rather than on when this screen opened, so the
        // count survives the screen being rebuilt — and so it is still
        // honest if the screen arrives a moment late.
        findViewById<android.widget.Chronometer>(R.id.alarm_time_text).apply {
            val since = AlarmService.ringingSince
            base = if (since > 0L) since else android.os.SystemClock.elapsedRealtime()
            start()
        }

        // A countdown that has run out is not an alarm going off. Same screen,
        // but it wears a stopwatch instead of a bell, and falls back to
        // "Time's up!" rather than the app's alarm line when nothing named it.
        //
        // Asked of the service first and of the intent second. Whoever rang
        // knows; an intent only knows what the caller remembered to put on
        // it, and for two versions one caller did not.
        val fromTimer = AlarmService.ringingFromTimer ||
            intent.getBooleanExtra(AlarmScheduler.EXTRA_FROM_TIMER, false)
        val glyph = findViewById<TextView>(R.id.ring_glyph)
        glyph.text = if (fromTimer) "⏱" else "🔔"
        glyph.contentDescription =
            getString(if (fromTimer) R.string.countdown_done else R.string.alarm_ringing)

        val subtitle = findViewById<TextView>(R.id.ring_subtitle)
        if (fromTimer) subtitle.setText(R.string.countdown_done)
        intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.takeIf { it.isNotBlank() }?.let {
            subtitle.text = it
        }
        findViewById<SlideToStopView>(R.id.stop_slider).onSlid = { stopRinging() }
        setUpMission()
        val snoozeButton = findViewById<Button>(R.id.snooze_button)
        val snoozeMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE, 0)
        val already = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0)
        val limit = AlarmScheduler.snoozeLimit(intent)
        // Offered only while it would do something. A Snooze button that
        // silently does nothing is worse than no button: the whole reason
        // for a limit is that the last one has to be got up for, and that
        // has to be visible before you press it, not after.
        val spent = limit in 1..already
        if (snoozeMinutes > 0 && !spent) {
            snoozeButton.visibility = android.view.View.VISIBLE
            snoozeButton.text = getString(R.string.alarm_snooze_fmt, snoozeMinutes)
            snoozeButton.setOnClickListener {
                // The snooze takes over from here, so anything already
                // booked would land in the middle of it.
                Nag.callOff(this)
                // The whole intent, not a sound and a URI picked out of it:
                // what comes back in ten minutes is this alarm, mission and
                // sunrise and all, and not a stripped-down copy of it.
                AlarmScheduler.snooze(this, intent, snoozeMinutes, already)
                // The house is told how long it has got, so a sunrise
                // scene can stand down and come back rather than finishing
                // its ramp to an empty room.
                IftttStore.fire(
                    this, Ifttt.Event.SNOOZE,
                    intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "",
                    null,
                    snoozeMinutes.toString()
                )
                startService(Intent(this, AlarmService::class.java).setAction(AlarmService.ACTION_STOP))
                finish()
            }
        }
    }

    private fun stopRinging() {
        // Dealt with properly, so nothing is coming back. Called on every
        // stop and not only after a mission: a nag left armed from an
        // earlier round would otherwise go off after a morning that had
        // already been got up for.
        Nag.callOff(this)
        // And the house, which is the one that means somebody is awake —
        // the point at which a bedroom's sunrise has done its job and the
        // rest of the morning can start.
        IftttStore.fire(
            this, Ifttt.Event.DISMISS,
            intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: ""
        )
        startService(Intent(this, AlarmService::class.java).setAction(AlarmService.ACTION_STOP))
        finish()
    }

    // -------------------------------------------------------- gentle wake

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** How long the screen takes to come up, in ms; 0 for straight on. */
    internal var gentleRampMs = 0L
        private set

    /** What the window is set to now, for the tests to read. */
    internal val screenBrightness: Float
        get() = window.attributes.screenBrightness

    /**
     * When the screen was first touched, and how bright it was then.
     *
     * A sunrise is for somebody asleep. The moment they pick the phone up
     * it is for somebody awake, and going on creeping up from a twelfth
     * of full brightness leaves them holding a screen they cannot read —
     * with, if the alarm has a sum on it, numbers they cannot make out
     * well enough to answer. Worse in a room that is already light, where
     * a dim screen is simply invisible.
     */
    private var touchedAt = 0L
    private var touchedFrom = 0f

    /** How light the room is, if this phone can tell. */
    private var lux: Float? = null

    /** What the screen settles at once somebody is holding it. */
    private fun litEnough(): Float =
        lux?.let { GentleWake.forRoom(it) } ?: GentleWake.NO_SENSOR

    private val brighten = object : Runnable {
        override fun run() {
            val elapsed = ringingFor()
            if (!GentleWake.ramping(elapsed, gentleRampMs)) {
                // The sunrise is over. The screen goes back to whatever
                // the phone was set to rather than sitting at full — which
                // is what it did, and is a slab of white light at the end
                // of a mode whose whole purpose is not being one.
                setBrightness(GentleWake.THE_PHONE_S_OWN)
                // And the light meter with it: how bright the room is only
                // ever decided where a sunrise hands over, and there is no
                // sunrise left to hand over from.
                sensors?.unregisterListener(lightListener)
                return
            }
            setBrightness(
                if (touchedAt > 0L) {
                    GentleWake.handover(
                        android.os.SystemClock.elapsedRealtime() - touchedAt,
                        touchedFrom, litEnough()
                    )
                } else {
                    GentleWake.brightness(elapsed, gentleRampMs)
                }
            )
            handler.postDelayed(this, 100L)
        }
    }

    /**
     * Somebody is awake and holding it, so the sunrise gives way.
     *
     * Called by the framework for every touch and key press the window
     * sees, which is exactly the question being asked: not "has the ramp
     * finished" but "is anybody looking".
     */
    override fun onUserInteraction() {
        super.onUserInteraction()
        if (gentleRampMs <= 0L || touchedAt > 0L) return
        touchedAt = android.os.SystemClock.elapsedRealtime()
        touchedFrom = screenBrightness.coerceAtLeast(GentleWake.FLOOR)
        handler.removeCallbacks(brighten)
        handler.post(brighten)
    }

    /** For the tests: pretend the screen has been touched. */
    internal fun touchForTest() = onUserInteraction()

    /** And that the room is this bright. */
    internal fun roomForTest(value: Float?) {
        lux = value
    }

    private val lightListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(event: android.hardware.SensorEvent) {
            lux = event.values.firstOrNull()
        }

        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
    }

    /**
     * How long this alarm has been ringing — measured from when the
     * service started, not from when this screen was built.
     *
     * A screen rebuilt half way through (a rotation, the system rebuilding
     * it over the lock screen) would otherwise start the ramp again from
     * the dark, which is the one moment it must not: by then somebody is
     * looking at it.
     */
    private fun ringingFor(): Long = GentleWake.elapsed(
        AlarmService.ringingSince, android.os.SystemClock.elapsedRealtime()
    )

    private fun setBrightness(value: Float) {
        window.attributes = window.attributes.apply { screenBrightness = value }
    }

    private fun startGentleWake() {
        gentleRampMs = GentleWake.clamp(
            intent.getIntExtra(AlarmScheduler.EXTRA_GENTLE, 0)
        ) * 1000L
        // Nothing asked for means the window is left exactly as it was —
        // taking the screen brightness over at all is a thing to do only
        // when somebody has said so.
        if (gentleRampMs <= 0L) return
        // The light meter that goes with it is asked for in listen(), so
        // that it is read only while this screen is in front of somebody.
        // Set here and now, not on the next pass of the looper: a posted
        // message runs after this window has had its first frame, which is
        // the frame that was arriving at full brightness.
        setBrightness(GentleWake.brightness(ringingFor(), gentleRampMs))
        handler.post(brighten)
    }

    // ----------------------------------------------------------- missions

    private var problem: Mission.Problem? = null

    /** For the tests: the answer wanted right now, whatever the rung. */
    internal val wantedAnswer: Int?
        get() = problem?.answer
    private var shakes: Mission.Shakes? = null

    /** What a shake mission listens to; null when there is none. */
    private var accelerometer: android.hardware.Sensor? = null

    /** Which mission this screen is showing, once it has been asked. */
    internal var missionKind = Mission.NONE
        private set

    /** And on which rung of the ladder, when it is a sum. */
    internal var missionLevel = Mission.DEFAULT_LEVEL
        private set

    private val shakeListener = object : android.hardware.SensorEventListener {
        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit

        override fun onSensorChanged(event: android.hardware.SensorEvent) {
            val counter = shakes ?: return
            // Readings already on their way when the last shake landed must
            // not finish it again: each one would stop the alarm afresh.
            if (counter.done) return
            val done = counter.feed(
                Mission.magnitude(event.values[0], event.values[1], event.values[2])
            )
            showShakeProgress()
            if (done) {
                sensors?.unregisterListener(this)
                stopRinging()
            }
        }
    }

    /**
     * The mission takes the slider's place, or the slider stays.
     *
     * Never both: a mission beside a working slide-to-stop is decoration,
     * and the one thing this feature is for is that there is no easier way
     * out than the one that needs you awake.
     */
    private fun setUpMission() {
        // The alarm's own, carried on the intent. It used to be a setting
        // of the app, which meant one answer for the alarm that wakes you
        // and the reminder that says the bread is done.
        missionKind = Mission.required(intent.getStringExtra(AlarmScheduler.EXTRA_MISSION))
        missionLevel = Mission.level(
            intent.getIntExtra(AlarmScheduler.EXTRA_MISSION_LEVEL, Mission.DEFAULT_LEVEL)
        )
        // A finished countdown is not a wake-up. Making somebody do sums to
        // silence the pasta timer would be a joke that stops being funny
        // the first time it happens.
        val fromTimer = AlarmService.ringingFromTimer ||
            intent.getBooleanExtra(AlarmScheduler.EXTRA_FROM_TIMER, false)
        if (fromTimer) missionKind = Mission.NONE
        if (missionKind == Mission.NONE) return

        findViewById<android.view.View>(R.id.stop_slider).visibility = android.view.View.GONE
        val block = findViewById<android.view.View>(R.id.mission_block)
        block.visibility = android.view.View.VISIBLE

        val prompt = findViewById<TextView>(R.id.mission_prompt)
        val answer = findViewById<android.widget.EditText>(R.id.mission_answer)
        val button = findViewById<Button>(R.id.mission_button)

        if (missionKind == Mission.SHAKE) {
            accelerometer =
                sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
            if (accelerometer == null) {
                // No accelerometer, no shaking — and a shake mission on a
                // phone that cannot feel one is an alarm with no way to
                // turn it off at all. The slider comes back rather than
                // leaving somebody with a screen that asks for something
                // impossible.
                missionKind = Mission.NONE
                block.visibility = android.view.View.GONE
                findViewById<android.view.View>(R.id.stop_slider).visibility =
                    android.view.View.VISIBLE
                return
            }
            answer.visibility = android.view.View.GONE
            button.visibility = android.view.View.GONE
            shakes = Mission.Shakes()
            showShakeProgress()
            // Listened to from listen(), once the screen is in front of
            // somebody, and not before.
            return
        }

        // The numeric keypad takes the bottom half of the screen, and what
        // it was covering was the question, the box and the button — all
        // three of the things the mission is made of. The bell and the
        // running count are decoration next to that, so they stand down.
        findViewById<android.view.View>(R.id.ring_glyph).visibility = android.view.View.GONE
        findViewById<android.view.View>(R.id.alarm_time_text).visibility =
            android.view.View.GONE

        askAnother(prompt, answer)
        button.setOnClickListener {
            val typed = answer.text.toString()
            if (Mission.solved(problem ?: return@setOnClickListener, typed)) {
                stopRinging()
            } else {
                // A fresh one, so a wrong answer cannot be got past by
                // pressing the button again until it happens to be right.
                Pusher.play(this, Pusher.Feel.STOP)
                askAnother(prompt, answer)
            }
        }
    }

    private fun askAnother(prompt: TextView, answer: android.widget.EditText) {
        val next = Mission.problem(missionLevel)
        problem = next
        prompt.text = next.text
        answer.text = null
    }

    private fun showShakeProgress() {
        val counter = shakes ?: return
        findViewById<TextView>(R.id.mission_prompt).text =
            getString(R.string.mission_shake_fmt, counter.count, counter.needed)
    }

    // ------------------------------------------------ only while it is seen

    private val sensors: android.hardware.SensorManager? by lazy {
        getSystemService(SENSOR_SERVICE) as? android.hardware.SensorManager
    }

    /**
     * The sensors are read while this screen is in front of somebody, and
     * given back the moment it is not.
     *
     * They used to be asked for in onCreate and given back in onDestroy —
     * and a ringing alarm whose screen has been switched off, or sent
     * behind the home screen, is stopped but not destroyed, while the
     * service ringing in the foreground keeps the app alive the whole time.
     * So the accelerometer went on at fifty readings a second into a
     * pocket, for nobody.
     *
     * A screen switched off and on again is the same screen, though, and
     * it comes back exactly where it was: the same count of shakes, the
     * same sunrise. This is the screen that stops an alarm, and a mission
     * that could not be finished after the power button had been pressed
     * would be an alarm nobody could turn off.
     */
    override fun onResume() {
        super.onResume()
        listen()
    }

    override fun onPause() {
        sensors?.unregisterListener(lightListener)
        sensors?.unregisterListener(shakeListener)
        super.onPause()
    }

    /** Asks for whichever readings this screen still has a use for. */
    private fun listen() {
        val manager = sensors ?: return
        // How light the room is, so that a screen somebody picks up is
        // bright enough to read in *that* room rather than at a level
        // chosen for a dark one. Only for a sunrise still coming up, and
        // at the slowest rate the framework offers.
        if (GentleWake.ramping(ringingFor(), gentleRampMs)) {
            manager.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT)?.let { sensor ->
                manager.registerListener(
                    lightListener, sensor,
                    android.hardware.SensorManager.SENSOR_DELAY_NORMAL
                )
            }
        }
        // And the shaking, for as long as there is any left to do.
        val counter = shakes
        val sensor = accelerometer
        if (counter != null && !counter.done && sensor != null) {
            manager.registerListener(
                shakeListener, sensor, android.hardware.SensorManager.SENSOR_DELAY_GAME
            )
        }
    }

    override fun onDestroy() {
        AlarmService.onStopped = null
        handler.removeCallbacks(brighten)
        super.onDestroy()
    }
}
