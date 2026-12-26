package com.em87.weirdclock

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import androidx.preference.PreferenceManager
import java.util.Calendar

/**
 * The hidden clock. There is no way into this screen from the normal UI: it
 * opens after tapping the version row in settings seven times, in the finest
 * Android tradition. It was a metronome until Eduardo asked for the clock
 * with the electron there instead — "sus matemáticas son mucho mejores y de
 * hecho es un reloj" — and for how it is read, "porque a cualquiera le pilla
 * desprevenido".
 *
 * So the clock is the first thing there is, with what it is doing said under
 * it every second, and further down how to read it, why it does that, and how
 * much of it is true.
 */
class ElectronActivity : AppCompatActivity() {

    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(this) }
    private val clock by lazy { findViewById<ElectronClockView>(R.id.electron_clock) }
    private val says by lazy { findViewById<TextView>(R.id.electron_says) }
    private val time by lazy { findViewById<TextView>(R.id.electron_time) }
    private val look by lazy { findViewById<TextView>(R.id.electron_look) }

    private val main = Handler(Looper.getMainLooper())

    /** What a look or a putting right said stays until then, by the phone's time. */
    private var heldUntil = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        // The lights are lights: by day they were nothing on a white page.
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_electron)
        SystemChrome.paint(this)
        SystemChrome.padForBars(findViewById(android.R.id.content))

        clock.fit = prefs.getFloat(Prefs.ELECTRON_FIT, 1f)
        clock.onLooked = ::said
        look.setOnClickListener { if (clock.clock.looked) setRight() else clock.lookAt() }
        val page = findViewById<NestedScrollView>(R.id.electron_page)
        findViewById<View>(R.id.electron_how).setOnClickListener {
            page.smoothScrollTo(0, findViewById<View>(R.id.electron_read).top, SCROLLS_MS)
        }
        findViewById<View>(R.id.electron_smaller).setOnClickListener { fit(1 / FIT_STEP) }
        findViewById<View>(R.id.electron_bigger).setOnClickListener { fit(FIT_STEP) }
        clock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> clock.post { sized() } }
        // Said here and not in their style, where they would be headings from Android 9 on and not before.
        for (part in (page.getChildAt(0) as ViewGroup).children) if (part.tag == "heading") ViewCompat.setAccessibilityHeading(part, true)

        findViewById<ElectronFigure>(R.id.electron_primes).shows = ElectronFigure.Shows.PRIMES
        val hands = findViewById<ElectronFigure>(R.id.electron_hands)
        hands.shows = ElectronFigure.Shows.HANDS
        val moment = findViewById<SeekBar>(R.id.electron_moment)
        moment.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, second: Int, fromUser: Boolean) = moved(hands, second)
            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
        })
        moved(hands, moment.progress)
    }

    override fun onStart() {
        super.onStart()
        tick()
    }

    override fun onStop() {
        main.removeCallbacksAndMessages(null)
        super.onStop()
    }

    /** At every second, just as it turns. */
    private fun tick() {
        val now = TimeKeeper.phoneMs()
        val at = Calendar.getInstance().apply { timeInMillis = now }
        val second = at.get(Calendar.SECOND)
        time.text = seconds(HourText.of(prefs, at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE)), second)
        if (!clock.clock.looked && now >= heldUntil) says.text = doing(second)
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ tick() }, 1000 - now % 1000)
    }

    /** The seconds after the minutes, and before the half of the day, where that is said. */
    private fun seconds(hour: String, second: Int): String {
        val digits = hour.indexOfLast { it.isDigit() } + 1
        return hour.substring(0, digits) + ":%02d".format(java.util.Locale.US, second) + hour.substring(digits)
    }

    /** What the electron is doing in the second [s] of a minute nobody has spoilt. */
    private fun doing(s: Int): String {
        val places = ElectronClock.PLACES[s]
        val where = resources.getQuantityString(R.plurals.electron_places, places, places)
        return when {
            s == 0 -> getString(R.string.electron_on_the_dot)
            s == 30 -> getString(R.string.electron_opposite)
            s == 1 -> getString(R.string.electron_one, where)
            s == 49 -> getString(R.string.electron_forty_nine, where)
            !ElectronClock.prime(s) -> where
            60 % s == 0 -> getString(R.string.electron_prime_divides, where, s)
            else -> getString(R.string.electron_prime, where, s)
        }
    }

    /** What whoever looked has found, and that it can be put right. */
    private fun said(found: ElectronClock.Look) {
        val by = found.by
        says.text = when {
            found.whole -> getString(R.string.electron_found_whole, found.mark)
            found.hours -> when {
                by == 0 -> getString(R.string.electron_hours_lucky)
                found.off > 0 -> resources.getQuantityString(R.plurals.electron_hours_fast, by, by)
                else -> resources.getQuantityString(R.plurals.electron_hours_slow, by, by)
            }
            by == 0 -> getString(R.string.electron_found_lucky, found.mark)
            found.acrossTheRing -> getString(R.string.electron_found_opposite)
            found.off > 0 -> resources.getQuantityString(R.plurals.electron_found_fast, by, by, found.mark)
            else -> resources.getQuantityString(R.plurals.electron_found_slow, by, by, found.mark)
        }
        heldUntil = TimeKeeper.phoneMs() + HELD_MS
        button()
    }

    private fun setRight() {
        clock.setRight(TimeKeeper.phoneMs())
        says.setText(R.string.electron_right_again)
        heldUntil = TimeKeeper.phoneMs() + HELD_MS
        button()
    }

    private fun button() = look.setText(if (clock.clock.looked) R.string.electron_set_right else R.string.electron_look)

    private fun fit(by: Float) {
        clock.fit = (clock.fit * by).coerceIn(0.5f, 2f)
        prefs.edit().putFloat(Prefs.ELECTRON_FIT, clock.fit).apply()
        sized()
    }

    /** On a glass it does not fit on it says so, and does not ask for a coin. */
    private fun sized() {
        val life = clock.lifeSize()
        findViewById<TextView>(R.id.electron_lead).setText(if (life) R.string.electron_lead else R.string.electron_lead_small)
        findViewById<TextView>(R.id.electron_coin).setText(if (life) R.string.electron_coin else R.string.electron_no_room)
        findViewById<View>(R.id.electron_fit).visibility = if (life || clock.fit != 1f) View.VISIBLE else View.GONE
    }

    /** The hands of its waves at a second of the minute, and what there is to be seen in them. */
    private fun moved(hands: ElectronFigure, second: Int) {
        hands.second = second
        val (every, over) = ElectronClock.repeats(second % 60)
        findViewById<TextView>(R.id.electron_repeats).text = when {
            second % 60 == 0 -> getString(R.string.electron_all_up, second)
            second == 30 -> getString(R.string.electron_all_across, second)
            over -> getString(R.string.electron_repeats_over, second, every)
            else -> getString(R.string.electron_repeats, second, every)
        }
    }

    private companion object {
        const val HELD_MS = 9_000L
        const val SCROLLS_MS = 600
        const val FIT_STEP = 1.01f
    }
}
