package com.em87.weirdclock

import android.content.SharedPreferences
import android.graphics.Paint
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * What is being set on the clock: what to call it — "Set alarm time" —
 * whether it is a length and not an hour of the day, and, when it is an
 * alarm's, the alarm, and which of its times it is, as [Alarm.timeAt]
 * counts them, or −1 for how long it lasts.
 */
class BeingSet(val label: Int, val length: Boolean, val alarm: Alarm?, val which: Int)

/**
 * What stands beside the dial while a time is wound on it on its side: what
 * is being set, the card of the alarm it is for, and the time in digits
 * with the tick and the cross.
 *
 * "Ya tenemos la esfera y las tarjetas lado a lado, quizás una pulsación
 * larga sobre el minireloj para que la esfera grande entre en modo
 * configuración." So the dial is on the left and this on the right, in the
 * place of the list, always the same and always there: the banner used to
 * lie across the top of the dial, and the digits over its six, cut by its
 * rim, wherever on the stage the dial was — see [ExhibitRoom].
 *
 * The card is the alarm's own as the list has it, and goes on being: its
 * little clock turns with the big one, and what it says of when it rings
 * is of the hour on the dial and not of the one it had. Its switch is not
 * there: a card on the sign is to be looked at.
 */
class SettingSign(
    val view: View,
    private val prefs: SharedPreferences,
    private val cards: AlarmCards,
    confirm: () -> Unit,
    cancel: () -> Unit
) {
    val card: View = view.findViewById(R.id.alarm_sign_card)
    private val label: TextView = view.findViewById(R.id.alarm_sign_label)
    private val reading: DigitalClockView = view.findViewById(R.id.alarm_sign_reading)
    private val answers: View = view.findViewById(R.id.alarm_sign_answers)
    private val holder = cards.AlarmHolder(card)
    private val dials: LinearLayout = holder.dials

    private var what: BeingSet? = null

    /** The alarm whose card is on it, by its id. */
    val alarmId: Int? get() = what?.alarm?.id

    /** The alarm's times in the order its card has them, and which of them is being wound. */
    private var times: List<Pair<Int, Int>> = emptyList()
    private var wound = -1

    /** What the dial is at: a time of day, in milliseconds since midnight. */
    private var at = 0L

    init {
        view.findViewById<View>(R.id.alarm_sign_confirm).setOnClickListener { confirm() }
        view.findViewById<View>(R.id.alarm_sign_cancel).setOnClickListener { cancel() }
        // To be looked at: neither its switch nor a touch on it is anything.
        holder.enabled.visibility = View.GONE
        card.isClickable = false
        card.isFocusable = false
        reading.apply {
            // The digits the dial would have at its foot, on no panel of their own.
            chip = true
            ground = false
            showSeconds = false
            showDate = false
            style = DigitStyle.SEGMENT
            ghosts = false
        }
    }

    /** Made to say [what] is being set, on [dial]. */
    fun put(what: BeingSet, dial: ClockView) {
        this.what = what
        label.setText(what.label)
        card.visibility = if (what.alarm == null) View.GONE else View.VISIBLE
        val alarm = what.alarm
        at = dial.settingValueMs() ?: 0L
        times = alarm?.allTimes() ?: emptyList()
        wound = if (alarm != null && what.which >= 0) times.indexOf(alarm.timeAt(what.which)) else -1
        dials.removeAllViews()
        if (alarm != null && cards.alarmsAreAnalog()) cards.fillDials(dials, times, wound) { at }
        wear(dial.theme)
        // A length is hours and minutes and no time of any day.
        reading.hour24 = what.length || prefs.getBoolean(Prefs.HOUR_24, true)
        says(at, dial.settingReadoutMs())
    }

    /** The digits in the dial's colours: the night's while it is night. */
    fun wear(theme: ClockTheme) {
        reading.theme = theme
        reading.tint = theme.decimal
    }

    /** The dial is at [at], a time of day, and says [read]: that, or how long after the hour it is wound from. */
    fun says(at: Long, read: Long) {
        this.at = at
        reading.frozenMs = read
        val what = what ?: return
        val alarm = what.alarm ?: return
        val shown = alarm.copy(extraTimes = alarm.extraTimes.toMutableList())
        val now = times.toMutableList()
        if (wound >= 0) {
            val hour = (at / 3_600_000L % 24).toInt()
            val minute = (at / 60_000L % 60).toInt()
            shown.setTime(what.which, hour, minute)
            now[wound] = hour to minute
            invalidateFaces(dials)
        }
        cards.dress(holder, shown, now)
    }

    private fun invalidateFaces(row: android.view.ViewGroup) {
        for (i in 0 until row.childCount) row.getChildAt(i).let { if (it is android.view.ViewGroup) invalidateFaces(it) else it.invalidate() }
    }

    /** What is drawn in the page's colours, in the night's ink or out of it — see [NightInk]; not the digits, which have the dial's. */
    fun ink(ink: Paint?) {
        for (drawn in listOf(label, card, answers)) drawn.setLayerType(if (ink != null) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, ink)
    }
}
