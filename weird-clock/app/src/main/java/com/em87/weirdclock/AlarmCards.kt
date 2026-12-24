package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar
import java.util.Locale

/**
 * The alarm micro-cards on C1, and the little faces they are made of.
 *
 * Everything here is presentation: given the list of alarms and what the big
 * dial is currently wearing, it draws the cards. It owns no alarm data and
 * saves nothing — a switch flicked or a card tapped is handed straight back
 * to the host, which is the only thing that writes to the store.
 *
 * It has since become the home for everything the cards and the two sheets
 * share — the little faces, the weekday strip, the sound and lead-time
 * names, and the two pickers — which is what let the reminder sheet leave.
 *
 * Second piece lifted out of MainActivity, and the reason for the order:
 * the alarm and reminder sheets cannot move cleanly while the helpers they
 * share with the cards — the mini dials, the weekday strip, the sound names
 * — still live in the activity. They live here now.
 *
 * A move, not a rewrite: the layout arithmetic, the dial mosaic and the
 * wording are unchanged.
 */
class AlarmCards(
    private val host: Context,
    private val prefs: SharedPreferences,
    private val alarms: List<Alarm>,
    private val dialTheme: () -> ClockTheme,
    private val hoursOnDial: () -> Int,
    private val dialShape: () -> ClockView.DialShape,
    private val onToggled: (Alarm, Boolean) -> Unit,
    private val onOpen: (Alarm) -> Unit,
    /** A card's little clock held down on the stage: the alarm, which of its times — see [Alarm.timeAt] — and the card. */
    private val onHeld: (Alarm, Int, View) -> Unit = { _, _, _ -> }
) {

    val adapter = Adapter()

    /**
     * Set while the list is on the exhibit's stage, where it is switches,
     * and little clocks that can be held to be set — see [holdToSet]: a
     * card with no label says nothing there, rather than ask for one it
     * cannot be given. Read as each card is bound, so they are bound
     * afresh: turned on its side from their own card, the ones on the
     * screen stayed as they were there.
     */
    var onStage = false
        set(value) {
            if (field == value) return
            field = value
            adapter.notifyDataSetChanged()
        }

    /**
     * How early a reminder speaks up. Minutes for the same-day nudge, days
     * for the ones you need to prepare for — a birthday is no use to anyone
     * fifteen minutes early.
     */
    fun leadLabel(minutes: Int): String = when {
        minutes <= 0 -> host.getString(R.string.reminder_lead_none)
        minutes < 60 -> host.getString(R.string.reminder_lead_min, minutes)
        minutes == 60 -> host.getString(R.string.reminder_lead_hour)
        minutes < 1440 -> host.getString(R.string.reminder_lead_hours, minutes / 60)
        minutes == 1440 -> host.getString(R.string.reminder_lead_day)
        minutes < 10080 -> host.getString(R.string.reminder_lead_days, minutes / 1440)
        minutes == 10080 -> host.getString(R.string.reminder_lead_week)
        else -> host.getString(R.string.reminder_lead_weeks, minutes / 10080)
    }

    /** Warn-me offsets, in minutes: the same-day nudges, then days out. */
    val leadChoicesList = listOf(0, 15, 30, 60, 1440, 4320, 10080)

    /** A plain single-choice list, the way a row of options should ask. */
    fun pickFromList(
        titleRes: Int,
        labels: List<String>,
        checked: Int,
        onPicked: (Int) -> Unit
    ) {
        androidx.appcompat.app.AlertDialog.Builder(host)
            .setTitle(titleRes)
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                onPicked(which)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /**
     * The sounds on offer, shown as a list you can hear.
     *
     * Cycling through them one tap at a time meant walking past "your own
     * file", and every pass through it threw you out into a file browser.
     * So: a list. And now that the list is eight long and half of it is
     * animals, tapping a name plays it and the choice is only made when you
     * say so — picking a cockerel blind and finding out at six the next
     * morning is not choosing, it is gambling.
     *
     * "Your own file" is the one that cannot be previewed here: it has no
     * sound until the file browser has been through, which is the whole
     * reason it is last.
     */
    fun pickSound(current: String, allowCustom: Boolean, onPicked: (String) -> Unit) {
        val sounds = Prefs.ALARM_SOUNDS.toMutableList()
        if (allowCustom) {
            sounds.add(Prefs.ALARM_SOUND_SYSTEM)
            sounds.add(Prefs.ALARM_SOUND_CUSTOM)
        }
        var chosen = sounds.indexOf(current).coerceAtLeast(0)
        val player = ChimePlayer()
        androidx.appcompat.app.AlertDialog.Builder(host)
            .setTitle(R.string.alarm_sound_title)
            .setSingleChoiceItems(
                sounds.map { pickerLabel(it) }.toTypedArray(),
                chosen
            ) { _, which ->
                chosen = which
                // Everything the app makes itself can be heard as it is
                // picked. The two that are a file somewhere cannot: there
                // is no file until the picker after this one has been
                // through, and that picker plays its own previews.
                //
                // And heard as the alarm will be: the recording, where
                // there is one. This played the impression that stands
                // in for it, so that the crying baby chosen by ear from
                // this list was a sound no alarm had ever made.
                hush()
                heard = Recordings.player(host, sounds[which], looping = false, volume = 1f)
                heard?.start()
                previewed = sounds[which] to (heard != null)
                if (heard == null && !Prefs.playsFromUri(sounds[which])) player.playNamed(sounds[which])
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> onPicked(sounds[chosen]) }
            .setNegativeButton(android.R.string.cancel, null)
            // Whichever way it closes. A preview left playing over the top
            // of the sheet you have just come back to is worse than no
            // preview at all.
            .setOnDismissListener {
                hush()
                player.release()
            }
            .show()
    }

    /** The recording being heard from that list, while one is. */
    private var heard: android.media.MediaPlayer? = null

    /** Stops it, and lets it go: before the next is heard, and when the list closes. */
    private fun hush() {
        heard?.let {
            try {
                it.stop()
            } catch (e: IllegalStateException) {
                // Already over, or never begun: silent either way.
            }
            it.release()
        }
        heard = null
    }

    /** For the tests: the sound last heard from that list, and whether it was heard from a recording. */
    internal var previewed: Pair<String, Boolean>? = null

    /** For the tests: what is playing it, if it is a recording. */
    internal fun heardForTest(): android.media.MediaPlayer? = heard

    /**
     * How many times this one may be put off, in words.
     *
     * Here beside the other three so that "off" is the same word in all
     * four, and so that none of them repeats the row it hangs under. It
     * was written out inside the sheet, which is how it came to say "As
     * often as you like" while its three neighbours said "Off".
     */
    fun snoozeLimitLabel(limit: Int): String =
        if (limit > 0) {
            host.resources.getQuantityString(R.plurals.alarm_snooze_limit_times, limit, limit)
        } else {
            host.getString(R.string.alarm_snooze_limit_none)
        }

    /** How long this alarm's screen takes to come up, in words. */
    fun gentleLabel(seconds: Int): String = when {
        seconds <= 0 -> host.getString(R.string.alarm_gentle_off)
        seconds % 60 == 0 -> host.getString(R.string.alarm_gentle_min, seconds / 60)
        else -> host.getString(R.string.alarm_gentle_sec, seconds)
    }

    companion object {
        /**
         * Every mission you can pick, flattened: no mission, one entry per
         * rung of the arithmetic ladder, and shaking.
         */
        val MISSION_CHOICES: List<Pair<String, Int>> =
            listOf(Mission.NONE to Mission.DEFAULT_LEVEL) +
                (1..Mission.LEVELS).map { Mission.MATHS to it } +
                listOf(Mission.SHAKE to Mission.DEFAULT_LEVEL)

        /** What stands between an alarm's other times, written in a line. */
        private const val BETWEEN_TIMES = "  "

        /** How far past a card's little clock a finger holding it may land. */
        private const val HELD_SLACK_DP = 10f
    }

    /**
     * Which icon says what this alarm will want.
     *
     * Two, not one: being woken to do arithmetic and being woken to shake
     * the thing are quite different mornings, and a single mark saying
     * only "there is a mission" leaves you opening the alarm to find out
     * which.
     */
    internal fun missionIcon(mission: String?): Int =
        if (Mission.required(mission) == Mission.SHAKE) R.drawable.ic_shake
        else R.drawable.ic_sigma

    /** And what it will want before it stops, rung included. */
    fun missionLabel(mission: String?, level: Int = Mission.DEFAULT_LEVEL): String =
        when (Mission.required(mission)) {
            Mission.MATHS -> host.getString(
                R.string.alarm_mission_maths_level, Mission.level(level)
            )
            Mission.SHAKE -> host.getString(R.string.alarm_mission_shake)
            else -> host.getString(R.string.alarm_mission_none)
        }

    /**
     * A sound's name as the list it is chosen from has it: the name, and
     * whose recording it is where that is to be said — see
     * [Recordings.credit].
     */
    fun pickerLabel(sound: String): String {
        val credit = Recordings.credit(sound)
        return if (credit == 0) soundLabel(sound) else host.getString(R.string.alarm_sound_credited, soundLabel(sound), host.getString(credit))
    }

    /** The names the sound picker and the cards both use. */
    fun soundLabel(sound: String): String = host.getString(
        when (sound) {
            Prefs.ALARM_SOUND_DIGITAL -> R.string.alarm_sound_digital
            Prefs.ALARM_SOUND_BABY -> R.string.alarm_sound_baby
            Prefs.ALARM_SOUND_RING_BELL -> R.string.alarm_sound_ring_bell
            Prefs.ALARM_SOUND_ROOSTER -> R.string.alarm_sound_rooster
            Prefs.ALARM_SOUND_SNAKE -> R.string.alarm_sound_snake
            Prefs.ALARM_SOUND_WOLF -> R.string.alarm_sound_wolf
            Prefs.ALARM_SOUND_COYOTE -> R.string.alarm_sound_coyote
            Prefs.ALARM_SOUND_FOX -> R.string.alarm_sound_fox
            Prefs.ALARM_SOUND_DOG -> R.string.alarm_sound_dog
            Prefs.ALARM_SOUND_SILENT -> R.string.alarm_sound_silent
            Prefs.ALARM_SOUND_SYSTEM -> R.string.alarm_sound_system
            Prefs.ALARM_SOUND_CUSTOM -> R.string.alarm_sound_custom
            else -> R.string.alarm_sound_bells
        }
    )

    /** Where the alarm [id] is in the list, or −1. */
    fun placeOf(id: Int): Int = alarms.indexOfFirst { it.id == id }

    inner class AlarmHolder(view: View) : RecyclerView.ViewHolder(view) {
        val dials: LinearLayout = view.findViewById(R.id.alarm_dials)
        val timeBox: View = view.findViewById(R.id.alarm_time_box)
        val next: TextView = view.findViewById(R.id.alarm_next)
        val time: TextView = view.findViewById(R.id.alarm_time)
        val extraTimes: TextView = view.findViewById(R.id.alarm_extra_times)
        val name: TextView = view.findViewById(R.id.alarm_name)
        val days: TextView = view.findViewById(R.id.alarm_days)
        val soundName: TextView = view.findViewById(R.id.alarm_sound_name)
        val snoozeMin: TextView = view.findViewById(R.id.alarm_snooze_min)
        val iconDayNight: ImageView = view.findViewById(R.id.icon_daynight)
        val iconSnooze: ImageView = view.findViewById(R.id.icon_snooze)
        val iconVibrate: ImageView = view.findViewById(R.id.icon_vibrate)
        val iconFlash: ImageView = view.findViewById(R.id.icon_flash)
        val iconGentle: ImageView = view.findViewById(R.id.icon_gentle)
        val iconMission: ImageView = view.findViewById(R.id.icon_mission)
        val iconCalendar: ImageView = view.findViewById(R.id.icon_calendar)
        val enabled: SwitchCompat = view.findViewById(R.id.alarm_enabled)
    }

    inner class Adapter : RecyclerView.Adapter<AlarmHolder>() {

        override fun getItemCount(): Int = alarms.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AlarmHolder =
            AlarmHolder(
                LayoutInflater.from(parent.context).inflate(R.layout.item_alarm, parent, false)
            )

        override fun onBindViewHolder(holder: AlarmHolder, position: Int) {
            val alarm = alarms[position]
            val times = alarm.allTimes()
            val analog = alarmsAreAnalog()

            // Faces wind themselves into place when they are born, so they are
            // only born when they would actually show something different —
            // otherwise every switch flicked anywhere in the list set every
            // clock on screen winding again.
            val signature = listOf(
                analog, times, dialShape(), hoursOnDial(), dialTheme()
            )
            if (holder.dials.tag != signature) {
                holder.dials.tag = signature
                holder.dials.removeAllViews()
                if (analog) fillDials(holder.dials, times)
            }
            dress(holder, alarm, times)

            holder.enabled.setOnCheckedChangeListener(null)
            holder.enabled.isChecked = alarm.enabled
            holder.enabled.setOnCheckedChangeListener { _, checked ->
                onToggled(alarm, checked)
            }
            holder.itemView.setOnClickListener { onOpen(alarm) }
            holdToSet(holder, alarm, times)
        }
    }

    /**
     * On the exhibit's stage, a card's little clock held down is the big
     * one's to set: "ya tenemos la esfera y las tarjetas lado a lado,
     * quizás una pulsación larga sobre el minireloj para que la esfera
     * grande entre en modo configuración". With several clocks on it, the
     * one held; and where nothing says which — a screen reader holds a
     * card and not a place on it — the first.
     *
     * The clock's side of the card, from its edge to a little past the
     * clock, so that a thumb need not be exact; and the rest of the card
     * goes on being nothing there. On the list's own page a card held is
     * picked up to be carried, and this is taken off it.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun holdToSet(holder: AlarmHolder, alarm: Alarm, times: List<Pair<Int, Int>>) {
        val card = holder.itemView
        if (!onStage) {
            card.setOnLongClickListener(null)
            card.isLongClickable = false
            card.setOnTouchListener(null)
            ViewCompat.replaceAccessibilityAction(card, AccessibilityActionCompat.ACTION_LONG_CLICK, null, null)
            return
        }
        var at: PointF? = null
        card.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> at = PointF(event.x, event.y)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> at = null
            }
            false
        }
        card.setOnLongClickListener {
            val which = at?.let { heldClock(holder, times.size, it) } ?: 0
            if (which < 0) return@setOnLongClickListener false
            onHeld(alarm, (0 until alarm.timeCount()).first { alarm.timeAt(it) == times[which] }, card)
            true
        }
        ViewCompat.replaceAccessibilityAction(
            card, AccessibilityActionCompat.ACTION_LONG_CLICK, host.getString(R.string.alarm_hold_to_set), null
        )
    }

    /** Which of the [count] times on [holder]'s card is at [at] on it: the nearest of its little clocks, or −1 past them. */
    private fun heldClock(holder: AlarmHolder, count: Int, at: PointF): Int {
        val card = holder.itemView as ViewGroup
        fun place(view: View): RectF {
            val box = Rect(0, 0, view.width, view.height)
            card.offsetDescendantRectToMyCoords(view, box)
            return RectF(box)
        }
        val analog = holder.dials.visibility == View.VISIBLE
        val clock = place(if (analog) holder.dials else holder.timeBox)
        if (at.x > clock.right + HELD_SLACK_DP * host.resources.displayMetrics.density) return -1
        if (count == 1) return 0
        if (!analog) {
            // In type: the first over the others, which are one line.
            val line = place(holder.extraTimes)
            if (at.y < line.top) return 0
            val letter = holder.extraTimes.getOffsetForPosition(at.x - line.left, at.y - line.top)
            return 1 + holder.extraTimes.text.take(letter).split(BETWEEN_TIMES).lastIndex.coerceIn(0, count - 2)
        }
        val faces = facesOf(holder.dials).map { place(it) }
        return faces.indices.minByOrNull { Math.hypot((faces[it].centerX() - at.x).toDouble(), (faces[it].centerY() - at.y).toDouble()) } ?: 0
    }

    /** The little clocks in [dials], in the order of the times they were made for — see [fillDials]. */
    private fun facesOf(dials: ViewGroup): List<View> = (0 until dials.childCount).flatMap { i ->
        val child = dials.getChildAt(i)
        if (child is ClockView || child is DigitalClockView) listOf(child) else facesOf(child as ViewGroup)
    }

    /**
     * Puts [alarm] on [holder]'s card, its times being [times]: all of it
     * but the little clocks, which are made — see [fillDials] — and what
     * its switch and a finger on it do, which is the list's.
     */
    fun dress(holder: AlarmHolder, alarm: Alarm, times: List<Pair<Int, Int>>) {
        val analog = alarmsAreAnalog()
        holder.timeBox.visibility = if (analog) View.GONE else View.VISIBLE
        holder.dials.visibility = if (analog) View.VISIBLE else View.GONE

        holder.time.text = HourText.large(prefs, times[0].first, times[0].second)
        // A concept that happens four times a day says so under its
        // first time, rather than pretending to be four alarms.
        holder.extraTimes.text = times.drop(1).joinToString(BETWEEN_TIMES) {
            written(it.first, it.second)
        }
        holder.extraTimes.visibility =
            if (times.size > 1) View.VISIBLE else View.GONE

        paintNextRing(holder, alarm)

        holder.name.text = alarm.label.ifBlank { host.getString(R.string.alarm_label_hint) }
        holder.name.alpha = if (alarm.label.isBlank()) 0.45f else 1f
        holder.name.visibility = if (onStage && alarm.label.isBlank()) View.GONE else View.VISIBLE

        // The weekday strip: lit letters are the days it rings on. A
        // one-shot has no days to light, so it says what it is instead
        // of showing seven dim letters that mean nothing.
        val letters = weekdayLetters()
        val lit = ContextCompat.getColor(host, R.color.accent)
        val dim = ContextCompat.getColor(host, R.color.text_secondary)
        val strip = SpannableString(letters.joinToString(" "))
        var at = 0
        for ((i, letter) in letters.withIndex()) {
            val dayOfWeek = weekdayOrder()[i]
            val on = (alarm.daysMask and (1 shl (dayOfWeek - 1))) != 0
            strip.setSpan(
                ForegroundColorSpan(if (on) lit else dim),
                at, at + letter.length, 0
            )
            at += letter.length + 1
        }
        if (alarm.once) holder.days.setText(R.string.alarm_once)
        else holder.days.text = strip

        // Leading the row: whether this one goes off in the light or in
        // the dark. No colour filter at all — the drawable carries the
        // same tint as every other icon beside it, and forcing pure
        // white made this one glyph stand out from a row it is supposed
        // to belong to.
        //
        // An alarm that rings in the light *and* in the dark gets
        // neither glyph. It used to be judged by its first time, so an
        // alarm set for seven in the morning and eleven at night showed
        // a sun and said nothing true: the icon is there to be read at
        // a glance, and one that is half wrong is worse than none.
        //
        // Gone rather than merely invisible: an invisible one still
        // holds its sixteen density-independent pixels open and the
        // row begins with a hole. The rest of the marks move up and
        // the line starts where a line should start.
        //
        // Beside a little dial it is which of the dial's two turns
        // this is, the same as the colour of its dot on the big one.
        // Digits have no turns to tell apart, and what is left to say
        // beside them is what a sun says anywhere: that it is light.
        val split = times.map { (h, m) ->
            val up = if (analog) null else DayNight.sunIsUp(h * 60 + m)
            up?.not() ?: DayNight.isDarkAt(h, m)
        }.distinct()
        if (split.size > 1) {
            holder.iconDayNight.visibility = View.GONE
            holder.iconDayNight.contentDescription = null
        } else {
            val dark = split.first()
            holder.iconDayNight.visibility = View.VISIBLE
            holder.iconDayNight.setImageResource(
                if (dark) R.drawable.ic_moon else R.drawable.ic_sun
            )
            holder.iconDayNight.contentDescription = host.getString(
                if (dark) R.string.a11y_night else R.string.a11y_day
            )
        }
        // Views are recycled, and a filter set on a previous binding
        // would otherwise still be on this one.
        holder.iconDayNight.clearColorFilter()

        // Icons appear only for what is actually switched on.
        holder.soundName.text = soundLabel(alarm.sound)
        val hasSnooze = alarm.snoozeMinutes > 0
        holder.iconSnooze.visibility = if (hasSnooze) View.VISIBLE else View.GONE
        // The glyph alone. The minutes were there because the number
        // was known, not because anybody needed it: what a card is for
        // is what this alarm will do to you, and "there is a snooze" is
        // that. How long it is for is a question you ask inside the
        // alarm, where you can change it.
        holder.snoozeMin.visibility = View.GONE
        holder.iconVibrate.visibility = if (alarm.vibrate) View.VISIBLE else View.GONE
        holder.iconFlash.visibility = if (alarm.flash) View.VISIBLE else View.GONE
        // Two things that are easy to set and then forget, and both
        // change what happens at six in the morning: a sunrise for the
        // screen that comes up slowly, and a multiplication sign for
        // the alarm that will want an answer before it stops.
        holder.iconGentle.visibility =
            if (alarm.gentleWakeSeconds > 0) View.VISIBLE else View.GONE
        holder.iconMission.visibility =
            if (Mission.any(alarm.mission)) View.VISIBLE else View.GONE
        // Which mission, not merely that there is one: a sum sign for
        // the one that wants arithmetic, a phone shaking for the one
        // that wants shaking. Two icons for two quite different things
        // to be woken by is worth the extra drawable.
        holder.iconMission.setImageResource(missionIcon(alarm.mission))
        holder.iconMission.contentDescription =
            missionLabel(alarm.mission, alarm.missionLevel)
        holder.iconCalendar.visibility =
            if (alarm.durationMinutes > 0) View.VISIBLE else View.GONE

        val alpha = if (alarm.enabled) 1f else 0.4f
        holder.time.alpha = alpha
        holder.dials.alpha = alpha
        holder.extraTimes.alpha = alpha
        holder.days.alpha = alpha
        holder.itemView.findViewById<View>(R.id.alarm_icons).alpha = alpha
    }

    /**
     * The faces on an alarm card. One time is one face filling the block;
     * more than one and they are all the same size, quartered into a 2×2
     * mosaic inside that same block.
     *
     * No lead face, on purpose. A concept that happens four times a day
     * does not have a main one — keeping the alarm's own time big and the
     * repetitions small said it did, and left the mosaic unable to be a
     * mosaic. And the block is the same square whether it holds one face
     * or four, so the icon rows underneath line up all the way down the
     * list however the alarms are set.
     *
     * The one of the [wound]-th time, if there is one, is not still: it
     * says what [now] says each time it is drawn — see [SettingSign].
     */
    fun fillDials(row: LinearLayout, times: List<Pair<Int, Int>>, wound: Int = -1, now: () -> Long = { 0L }) {
        val density = host.resources.displayMetrics.density
        val gap = (4 * density).toInt()
        val block = (46 * density).toInt()
        fun face(i: Int): View {
            val (hour, minute) = times[i]
            return if (i == wound && alarmsAreAnalog()) miniDial(hour, minute, now = now) else miniFace(hour, minute)
        }

        if (times.size == 1) {
            row.addView(
                face(0),
                LinearLayout.LayoutParams(block, block)
            )
            return
        }

        // Four is the most an alarm can hold, so two rows of two is the
        // whole of it. Centred both ways: two times fill one row and three
        // leave a hole, and neither should sit off in a corner.
        val small = (block - gap) / 2
        val mosaic = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val shown = times.take(4)
        for (line in 0..1) {
            val inLine = shown.drop(line * 2).take(2)
            if (inLine.isEmpty()) break
            val strip = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (column in inLine.indices) {
                strip.addView(
                    face(line * 2 + column),
                    LinearLayout.LayoutParams(small, small).apply {
                        if (column > 0) marginStart = gap
                    }
                )
            }
            mosaic.addView(
                strip,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { if (line > 0) topMargin = gap }
            )
        }
        row.addView(mosaic, LinearLayout.LayoutParams(block, block))
    }

    /**
     * Retimes the cards in place. Rebinding the whole list every minute
     * would be a lot of work to change eight characters, and would set
     * every face winding again.
     */
    fun retimeVisible(recycler: RecyclerView) {
        for (i in 0 until recycler.childCount) {
            val holder = recycler.getChildViewHolder(recycler.getChildAt(i)) as? AlarmHolder
                ?: continue
            val position = holder.bindingAdapterPosition
            if (position !in alarms.indices) continue
            paintNextRing(holder, alarms[position])
        }
    }

    /** The one line that tells you whether you set the alarm right. */
    private fun paintNextRing(holder: AlarmHolder, alarm: Alarm) {
        holder.next.visibility = if (alarm.enabled) View.VISIBLE else View.GONE
        if (!alarm.enabled) return
        val now = System.currentTimeMillis()
        // An alarm standing down for one morning says so. It is armed, and
        // the line above would otherwise read as an ordinary wait — an
        // alarm that looks armed and does not ring is worse than one that
        // is plainly off.
        if (AlarmScheduler.isSkippingNext(alarm, now)) {
            holder.next.text = host.getString(
                R.string.alarm_skipping,
                whenIs(alarm.skippedOccurrence),
                whenIs(AlarmScheduler.nextOccurrence(alarm, now))
            )
            return
        }
        holder.next.text = host.getString(
            R.string.alarm_rings_in,
            describeWait(AlarmScheduler.nextOccurrence(alarm, now) - now)
        )
    }

    /**
     * A day and a time, in as few words as it takes to be sure which one.
     *
     * "Tomorrow 07:00" rather than a date, because everything this is used
     * for is within the week and a date makes you count.
     */
    fun whenIs(at: Long): String {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = at }
        val today = java.util.Calendar.getInstance()
        val time = android.text.format.DateFormat.getTimeFormat(host).format(cal.time)
        fun dayOf(c: java.util.Calendar) = CivilDays.epochDay(
            c.get(java.util.Calendar.YEAR),
            c.get(java.util.Calendar.MONTH) + 1,
            c.get(java.util.Calendar.DAY_OF_MONTH)
        )
        return when (dayOf(cal) - dayOf(today)) {
            0 -> host.getString(R.string.alarm_when_today, time)
            1 -> host.getString(R.string.alarm_when_tomorrow, time)
            else -> host.getString(
                R.string.alarm_when_weekday,
                java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault())
                    .format(cal.time),
                time
            )
        }
    }

    /** "2 d 3 h", "7 h 20 min", "45 min" — as coarse as the wait deserves. */
    private fun describeWait(ms: Long): String {
        val minutes = (ms / 60_000L).toInt()
        if (minutes < 1) return host.getString(R.string.alarm_rings_soon)
        val days = minutes / 1440
        val hours = minutes / 60
        return when {
            days > 0 -> host.getString(R.string.duration_d_h, days, hours % 24)
            hours > 0 -> host.getString(R.string.duration_h_m, hours, minutes % 60)
            else -> host.getString(R.string.duration_m, minutes)
        }
    }

    /** An hour in type, as this clock writes them — see [HourText]. */
    fun written(hour: Int, minute: Int): String = HourText.of(prefs, hour, minute)

    /**
     * Whether alarms show their times on little faces rather than in digits.
     *
     * Never on a face with no hands. The row that asks this is not on that
     * face's settings at all — a clock with no dial has no opinion about
     * little dials — so the answer has to come from what the clock is, or
     * a digital user gets a page of miniature analogue faces and no way to
     * say otherwise.
     */
    fun alarmsAreAnalog(): Boolean {
        if (!Face.of(prefs).hands) return false
        return prefs.getString(Prefs.ALARM_STYLE, Prefs.ALARM_STYLE_ANALOG) !=
            Prefs.ALARM_STYLE_DIGITAL
    }

    /**
     * A small, still face showing one fixed time — a dial on the face that
     * has dials, a readout on the one that has not.
     *
     * Both are the same size, both are clickable and both say the same
     * thing. Everything that puts one of these on screen goes through
     * here rather than asking which kind it wants, because the two places
     * that did ask disagreed: the list showed digits and the editor
     * showed a row of little clock faces on a clock with no face.
     */
    fun miniFace(hour: Int, minute: Int, sky: Boolean = false): View {
        if (alarmsAreAnalog()) return miniDial(hour, minute, sky)
        return DigitalClockView(host).apply {
            chip = true
            frozenMs = (hour * 3_600_000L) + (minute * 60_000L)
            showSeconds = false
            showDate = false
            theme = dialTheme()
            style = DigitStyle.of(prefs)
            // The big readout's colour and face: these are the same
            // display, smaller.
            tint = DigitLook.colour(prefs.getString(Prefs.DIGIT_COLOUR, null), dialTheme())
            printFace = DigitLook.print(prefs.getString(Prefs.DIGIT_FONT, null))
            hour24 = prefs.getBoolean(Prefs.HOUR_24, true)
            ghosts = prefs.getBoolean(Prefs.SEGMENT_GHOSTS, true)
        }
    }

    /**
     * The dial half of it: a small, still face showing one fixed time of
     * day, wearing whatever shape and hour count the big clock wears; or,
     * given [now], the time that says.
     */
    fun miniDial(hour: Int, minute: Int, sky: Boolean = false, now: (() -> Long)? = null): ClockView {
        val fixedMs = (hour * 3_600_000L) + (minute * 60_000L)
        return ClockView(host).apply {
            touchHandsEnabled = false
            pinchZoomEnabled = false
            shakeDropEnabled = false
            showDate = false
            showSecondHand = false
            showDigitalReadout = false
            theme = dialTheme()
            hoursOnDial = this@AlarmCards.hoursOnDial()
            dialShape = this@AlarmCards.dialShape()
            numeralStyle = ClockView.NumeralStyle.NONE
            // Only where nothing else says it. On the alarm cards the icon
            // at the head of the row already does, and two answers to the
            // same question on one card is one too many — a face that small
            // has no room to spare on a thing already said.
            showMoonPhase = sky
            // A constant "duration" makes the dial a static clock — and
            // saying so out loud is what lets it stop redrawing.
            staticFace = true
            chronoProvider = now ?: { fixedMs }
        }
    }

    /** Weekday order for the strip, honoring the calendar's week start. */
    fun weekdayOrder(): List<Int> {
        val mondayFirst = prefs.getBoolean(
            Prefs.WEEK_START_MONDAY,
            Calendar.getInstance().firstDayOfWeek == Calendar.MONDAY
        )
        val base = listOf(
            Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
            Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
        )
        return if (mondayFirst) base.drop(1) + base.first() else base
    }

    /**
     * The seven initials over the alarm's days, and the seven buttons that
     * turn them on.
     *
     * Cut to a narrow name rather than trusted to be one — see
     * [Weekday.narrow]. The calendar was handing back SUNDAY MONDAY
     * TUESDAY and the strip was wrapping to three lines of an alarm card
     * that has room for one.
     */
    fun weekdayLetters(): List<String> {
        val format = java.text.SimpleDateFormat("EEEEE", Locale.getDefault())
        val cal = Calendar.getInstance()
        return weekdayOrder().map { dow ->
            cal.set(Calendar.DAY_OF_WEEK, dow)
            Weekday.narrow(format.format(cal.time).uppercase(Locale.getDefault()))
        }
    }
}
