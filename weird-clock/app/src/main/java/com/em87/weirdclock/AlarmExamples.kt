package com.em87.weirdclock

import android.content.Context
import android.content.SharedPreferences

/**
 * The alarms a new clock arrives with: six of them, all switched off.
 *
 * An alarm here can do a good deal that an empty list says nothing about.
 * It can refuse to stop until a sum has been done, bring its screen up
 * like a sunrise, ring three times a day as one thing, last an hour and
 * be drawn on the dial as one, ring once and retire, flash the torch, or
 * only shake. Each of those is a switch on a sheet nobody has a reason to
 * open until they already know it is there.
 *
 * So the list starts with the six alarms people set most, at the hours
 * they most often set them for, each wearing the settings that suit it —
 * taken from a list in daily use rather than invented. Between them they
 * show a week of working days, a weekend, a scatter of days, every day
 * and no day at all.
 *
 * All off. An alarm that goes off on somebody's first morning with an
 * app, at an hour they never chose, is the last one that app is allowed
 * to ring. They are there to be read, set to the right hour and switched
 * on, or deleted — or left off for ever, waiting for the gym.
 */
object AlarmExamples {

    /** Wednesday and both days of the weekend: bit 0 is Sunday. */
    private const val LATE_DAYS = 0b1001001

    /** Tuesday and Friday. */
    private const val BIN_DAYS = 0b0100100

    /** The six, in the order of their hours, labelled in the phone's own language. */
    fun list(context: Context): List<Alarm> = listOf(
        // The one that has to work: five more minutes, five times at
        // most, a sum before it will stop, and three minutes of dawn.
        Alarm(
            id = 1, hour = 9, minute = 30, enabled = false,
            sound = Prefs.ALARM_SOUND_DIGITAL,
            daysMask = Alarm.WEEKDAYS,
            snoozeMinutes = 5, snoozeLimit = 5,
            label = context.getString(R.string.alarm_example_wake_up),
            vibrate = false,
            mission = Mission.MATHS, missionLevel = 1,
            gentleWakeSeconds = 180
        ),
        // The one for days with nowhere to be: bells, ten minutes of
        // dawn, and one long snooze.
        Alarm(
            id = 2, hour = 10, minute = 0, enabled = false,
            sound = Prefs.ALARM_SOUND_BELLS,
            daysMask = LATE_DAYS,
            snoozeMinutes = 15, snoozeLimit = 1,
            label = context.getString(R.string.alarm_example_wake_up_late),
            vibrate = false,
            gentleWakeSeconds = 600
        ),
        // One thing that happens three times a day, six hours apart,
        // with what it is for written on it, and a light for a phone
        // left across the room. (The list these were taken from had the
        // last of the three at 22:33, which was a slip of a finger.)
        Alarm(
            id = 3, hour = 10, minute = 30, enabled = false,
            sound = Prefs.ALARM_SOUND_RING_BELL,
            daysMask = Alarm.ALL_DAYS,
            snoozeMinutes = 0,
            label = context.getString(R.string.alarm_example_pills),
            vibrate = false, flash = true,
            notes = context.getString(R.string.alarm_example_pills_notes),
            extraTimes = mutableListOf(16 * 60 + 30, 22 * 60 + 30)
        ),
        // Something that lasts: an hour, which puts it on the dial as a
        // wedge. In a pocket, so it shakes.
        Alarm(
            id = 4, hour = 17, minute = 0, enabled = false,
            sound = Prefs.ALARM_SOUND_DIGITAL,
            daysMask = Alarm.WEEKDAYS,
            snoozeMinutes = 0,
            label = context.getString(R.string.alarm_example_gym),
            vibrate = true,
            durationMinutes = 60
        ),
        // No days at all: the next time six o'clock comes round, and
        // then never again.
        Alarm(
            id = 5, hour = 18, minute = 0, enabled = false,
            sound = Prefs.ALARM_SOUND_BELLS,
            daysMask = 0,
            snoozeMinutes = 5,
            label = context.getString(R.string.alarm_example_once),
            vibrate = true
        ),
        // And two evenings a week, with nothing to put off.
        Alarm(
            id = 6, hour = 21, minute = 0, enabled = false,
            sound = Prefs.ALARM_SOUND_DIGITAL,
            daysMask = BIN_DAYS,
            snoozeMinutes = 0,
            label = context.getString(R.string.alarm_example_trash),
            vibrate = false
        )
    )

    /**
     * Puts the examples in the list of somebody opening the app for the
     * first time, and returns whether it did.
     *
     * Once, and only into a list with nothing in it. [newcomer] is the
     * activity's own word for somebody who has never been asked anything
     * by this app: a person who has been using it for months does not
     * find six alarms they never made on the morning after an update. An
     * alarm set through the assistant before the app was ever opened is a
     * list already, and is left alone. And whoever deletes all six has an
     * empty list, which is theirs: it is never filled again.
     */
    fun offer(context: Context, prefs: SharedPreferences, newcomer: Boolean): Boolean {
        if (!newcomer || prefs.contains(Prefs.ALARM_EXAMPLES)) return false
        prefs.edit().putBoolean(Prefs.ALARM_EXAMPLES, true).apply()
        val alarms = AlarmStore.all(context)
        if (alarms.isNotEmpty()) return false
        alarms += list(context)
        AlarmStore.save(context)
        return true
    }
}
