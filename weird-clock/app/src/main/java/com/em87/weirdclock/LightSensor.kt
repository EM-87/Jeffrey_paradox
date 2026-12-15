package com.em87.weirdclock

import android.content.Context
import android.hardware.Sensor
import androidx.preference.PreferenceManager
import java.util.Locale

/**
 * Whether the phone has a light sensor, and whether it gives a reading
 * worth believing.
 *
 * "Lo podemos identificar, ¿verdad? Si tiene o no tiene LDR y si da o no
 * señal." The glass reflects as much of the room as there is light in it,
 * read by the light sensor — see [Ambience] and [Glint] — and a sensor
 * that is there and says nothing but nought, covered by a screen put in
 * over it or dead, read as a room in the dark: no reflection, ever, on a
 * phone whose owner was looking for one. So a sensor is believed only once
 * it has been seen to see light — [SEEN] lux or more — and for
 * [BELIEVED_MS] after it last did, which a working one does every day;
 * until then the glass is lit as on a phone with none. When it last saw
 * light is written down, so that it is believed from the first reading on
 * the next day as well, and a sensor that has stopped seeing is let go of
 * two days later.
 */
object LightSensor {

    /** What can be said of the sensor. */
    enum class State {
        /** The phone has none. */
        NONE,

        /** It has one, and it has said nothing since it was asked. */
        SILENT,

        /** It has spoken, and not of any light lately: in the dark, covered, or not working. */
        DARK,

        /** It has seen light lately, and is believed. */
        WORKING
    }

    /** What is said of a sensor [present] or not that has given [readings] and is [believed] or not. */
    fun state(present: Boolean, readings: Int, believed: Boolean): State = when {
        !present -> State.NONE
        believed -> State.WORKING
        readings == 0 -> State.SILENT
        else -> State.DARK
    }

    /** Whether a sensor that last saw light at [seenAt], wall-clock milliseconds, is believed at [now]. */
    fun believed(seenAt: Long, now: Long): Boolean = seenAt > 0L && now - seenAt in 0L..BELIEVED_MS

    /** Whether this phone's sensor is believed now, as written down. */
    fun believed(context: Context): Boolean = believed(seenAt(context), now())

    /** The wall clock, for when light was seen. */
    fun now(): Long = clockForTest?.invoke() ?: System.currentTimeMillis()

    /** For the tests, whose wall clock is the machine's own: another one, or null for that. */
    @Volatile
    internal var clockForTest: (() -> Long)? = null

    /** When this phone's sensor last saw light, as written down; nought for never. */
    fun seenAt(context: Context): Long =
        PreferenceManager.getDefaultSharedPreferences(context).getLong(Prefs.LIGHT_SEEN_AT, 0L)

    /** It has seen light at [now]: written down, though not more often than every [WRITE_MS]. */
    fun saw(context: Context, now: Long) {
        val written = seenAt(context)
        if (written in (now - WRITE_MS)..now) return
        PreferenceManager.getDefaultSharedPreferences(context).edit().putLong(Prefs.LIGHT_SEEN_AT, now).apply()
    }

    /**
     * What the settings say of [sensor], which has given [readings], the
     * last of them [lux], and is [believed] or not: what it is, what it
     * reads, and what the glass is lit by.
     */
    fun describe(context: Context, sensor: Sensor?, readings: Int, lux: Double, believed: Boolean): String {
        val state = state(sensor != null, readings, believed)
        if (sensor == null) return context.getString(R.string.light_sensor_none)
        val name = listOfNotNull(sensor.name, sensor.vendor).filter { it.isNotBlank() }.joinToString(" · ")
            .ifEmpty { context.getString(R.string.pref_light_sensor_title) }
        val reading = if (lux.isNaN()) "" else String.format(Locale.getDefault(), if (lux >= 10.0) "%.0f" else "%.1f", lux)
        return when (state) {
            State.SILENT -> context.getString(R.string.light_sensor_silent, name)
            State.DARK -> context.getString(R.string.light_sensor_dark, name, reading)
            else -> if (lux.isNaN()) context.getString(R.string.light_sensor_silent, name) else context.getString(R.string.light_sensor_working, name, reading)
        }
    }

    /** At or over this, in lux, the sensor has seen light: a dim room is more, and a covered or dead one never says as much. */
    const val SEEN = 10.0

    /** How long a sensor is believed after it last saw light: two days. */
    const val BELIEVED_MS = 48L * 3_600_000L

    /** How often seeing light is written down, at most: every ten minutes. */
    private const val WRITE_MS = 10L * 60_000L
}
