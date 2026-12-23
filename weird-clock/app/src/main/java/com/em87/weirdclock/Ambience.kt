package com.em87.weirdclock

import android.content.Context
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.preference.PreferenceManager
import kotlin.math.exp
import kotlin.math.ln

/**
 * The light round the phone and the screen's own, as they are now: what
 * the light sensor reads, how bright the screen has been set, and how
 * likely that light is a room's rather than the sky's — see
 * [Surroundings]. Listened for only between [start] and [stop], which the
 * dial calls as it comes on screen and goes off it.
 *
 * Smoothed: the light sensor reads every passing hand and shadow, so its
 * reading is followed in the logarithm, as light is seen, a step [LUX_MS]
 * long; and the room or the sky is decided over [PLACE_MS], in the odds,
 * so walking past a window does not take the ceiling out of the glass.
 */
class Ambience(private val context: Context) : SensorEventListener {

    /** The light falling on the phone, in lux, smoothed; NaN until the sensor has said, or with none. */
    var lux = Double.NaN
        private set

    /** How likely the phone is to be indoors, nought to one, smoothed. */
    var indoors = Surroundings.OFF_WIFI
        private set

    /** How bright the screen has been set, nought to one. */
    var brightness = DEFAULT_BRIGHTNESS
        private set

    /** Told whenever any of the three changes. */
    var onChange: (() -> Unit)? = null

    /**
     * Told of each reading of the light sensor as it came, in lux: what the
     * smoothing is there to lose is what charges the dial's paint — see
     * [LumeCharge].
     */
    var onLight: ((Double) -> Unit)? = null

    /**
     * What the light sensor last read, in lux, and still reads: it is
     * listened to, and only speaks up when the light changes, so a paint
     * that begins its night under a lamp would hear nothing of it. Nought
     * while it is not listened to.
     */
    val reading: Double get() = if (metering) lastReading else 0.0
    private var lastReading = 0.0

    /** How many readings the light sensor has given this one. */
    var readings = 0
        private set

    /** When the light sensor last saw light — see [LightSensor] — as written down, or since. */
    private var seenAt = LightSensor.seenAt(context)

    /**
     * Whether what the light sensor reads is believed: it has seen light
     * lately — see [LightSensor]. A sensor reading nothing but nought,
     * covered or dead, is not, and the glass is lit as with none.
     */
    val believed: Boolean
        get() = LightSensor.believed(seenAt, LightSensor.now())

    private var listening = false
    private var luxAt = 0L
    private var oddsAt = 0L
    private var logLux = Double.NaN
    private var odds = Double.NaN
    private var onWifi = false

    /** Whether that network is the home's own — see [Residence.onHomeNetwork]. */
    private var home = false

    private val sensors: SensorManager? = context.getSystemService(SensorManager::class.java)

    private val brightnessWatch = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            readBrightness()
            onChange?.invoke()
        }
    }

    /**
     * Starts listening to the screen's brightness, and to the light sensor
     * too where [light] is asked for — or stops listening to it where it
     * no longer is — and reads what can be read straight away.
     */
    fun start(light: Boolean = true) {
        if (!listening) {
            listening = true
            readBrightness()
            onWifi = wifi()
            home = Residence.onHomeNetwork(context)
            indoors = if (odds.isNaN()) Surroundings.indoors(Double.NaN, 0.0, onWifi, home = home) else indoors
            val resolver = context.contentResolver
            resolver.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, brightnessWatch)
            resolver.registerContentObserver(Settings.System.getUriFor(BRIGHTNESS_FLOAT), false, brightnessWatch)
        }
        if (light && !metering) {
            sensors?.getDefaultSensor(Sensor.TYPE_LIGHT)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            metering = true
        } else if (!light && metering) {
            sensors?.unregisterListener(this)
            metering = false
        }
    }

    /** Stops listening; what was read is kept. */
    fun stop() {
        if (!listening) return
        listening = false
        if (metering) sensors?.unregisterListener(this)
        metering = false
        context.contentResolver.unregisterContentObserver(brightnessWatch)
    }

    /** Whether the light sensor is being listened to. */
    private var metering = false

    /** For the tests: whether it is listening. */
    internal fun listeningForTest(): Boolean = listening

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_LIGHT) return
        read(event.values[0].toDouble(), android.os.SystemClock.uptimeMillis())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /**
     * A reading of [reading] lux at [atMs]: followed in the logarithm,
     * and the room or the sky weighed again with it.
     */
    internal fun read(reading: Double, atMs: Long) {
        readings++
        lastReading = reading
        onLight?.invoke(reading)
        if (reading >= LightSensor.SEEN) {
            val now = LightSensor.now()
            seenAt = now
            LightSensor.saw(context, now)
        }
        val l = ln(reading.coerceAtLeast(MIN_LUX))
        logLux = if (logLux.isNaN()) l else {
            val k = 1.0 - exp(-(atMs - luxAt).coerceAtLeast(0L).toDouble() / LUX_MS)
            logLux + k * (l - logLux)
        }
        luxAt = atMs
        lux = exp(logLux)
        // The network once in a while, not with every reading.
        if (atMs - wifiAt > WIFI_MS || wifiAt == 0L) {
            onWifi = wifi()
            home = Residence.onHomeNetwork(context)
            wifiAt = atMs
        }
        val p = Surroundings.indoors(lux, sunHeight(), onWifi, dayOfYear(), home).coerceIn(1e-4, 1.0 - 1e-4)
        val o = ln(p / (1.0 - p))
        odds = if (odds.isNaN()) o else {
            val k = 1.0 - exp(-(atMs - oddsAt).coerceAtLeast(0L).toDouble() / PLACE_MS)
            odds + k * (o - odds)
        }
        oddsAt = atMs
        indoors = 1.0 / (1.0 + exp(-odds))
        onChange?.invoke()
    }

    private var wifiAt = 0L

    /**
     * The brightness the screen has been set to: the setting with a
     * point in it where the phone has one and lets it be read, the whole
     * number out of 255 where not. Both are linear in the light. From
     * Android 12 a setting kept out of the platform's public list may be
     * refused to an app outright, with a SecurityException rather than
     * "not found": refused is as good as missing.
     */
    private fun readBrightness() {
        val resolver = context.contentResolver
        val float = try {
            Settings.System.getFloat(resolver, BRIGHTNESS_FLOAT)
        } catch (e: Settings.SettingNotFoundException) {
            Float.NaN
        } catch (e: SecurityException) {
            Float.NaN
        }
        brightness = if (!float.isNaN() && float in 0f..1f) {
            float.toDouble()
        } else {
            try {
                Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS) / 255.0
            } catch (e: Settings.SettingNotFoundException) {
                DEFAULT_BRIGHTNESS
            } catch (e: SecurityException) {
                DEFAULT_BRIGHTNESS
            }
        }.coerceIn(0.0, 1.0)
    }

    /** Whether the phone's network is a wireless one. */
    private fun wifi(): Boolean = try {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val now = cm?.activeNetwork
        cm?.getNetworkCapabilities(now)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
    } catch (e: SecurityException) {
        false
    }

    /** The sun's height where the phone was last found, in degrees; straight up from the zone's own meridian at forty degrees north with none. */
    private fun sunHeight(): Double {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val now = TimeKeeper.nowMs()
        val lat = prefs.getFloat(Prefs.LAST_LATITUDE, Float.NaN).toDouble().takeUnless { it.isNaN() } ?: FALLBACK_LATITUDE
        val lon = prefs.getFloat(Prefs.LAST_LONGITUDE, Float.NaN).toDouble().takeUnless { it.isNaN() }
            ?: (java.util.TimeZone.getDefault().getOffset(now) / 3_600_000.0 * 15.0)
        val sun = Hemisphere.subsolar(now)
        val cosZ = Hemisphere.cosZenith(lat, Hemisphere.wrap(lon - sun[1]), sun[0])
        return Math.toDegrees(Math.asin(cosZ.coerceIn(-1.0, 1.0)))
    }

    private fun dayOfYear(): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs() }.get(java.util.Calendar.DAY_OF_YEAR)

    companion object {
        /** The setting with a point in it, which the whole-number one is kept for — public in the platform, not in its constants. */
        const val BRIGHTNESS_FLOAT = "screen_brightness_float"

        /** How long a step the light is followed by, and the room or the sky decided over, in milliseconds. */
        const val LUX_MS = 1_500.0
        const val PLACE_MS = 10_000.0

        /** How often the network is looked at, in milliseconds. */
        const val WIFI_MS = 10_000L

        /** As dark as a light sensor tells, in lux. */
        const val MIN_LUX = 0.05

        /** A brightness to go by when the phone says none: two fifths. */
        const val DEFAULT_BRIGHTNESS = 0.4

        /** Where to put the phone when it has never been found, in degrees north. */
        const val FALLBACK_LATITUDE = 40.0
    }
}
