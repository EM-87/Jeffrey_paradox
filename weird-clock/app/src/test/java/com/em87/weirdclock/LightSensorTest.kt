package com.em87.weirdclock

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * The light sensor: whether the phone has one, and whether it gives a
 * reading worth believing.
 *
 * "No me funciona el reflejo en el cristal … le he levantado el cristal de
 * mi LCD a la altura de la cámara y no veo sensor de iluminación … Tengo
 * un Samsung M31 con la pantalla OLED cambiada por un LCD … lo podemos
 * identificar, ¿verdad? Si tiene o no tiene LDR y si da o no señal." The
 * glass is lit by what the sensor reads, and a sensor that is there and
 * reads nothing but nought — covered by a screen put in over it, or dead —
 * read as a room in the dark, so there was no reflection, ever. It is
 * believed now only once it has been seen to see light, and for two days
 * after it last did; and the settings say what it is and what it reads.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LightSensorTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val sensors get() = shadowOf(context.getSystemService(SensorManager::class.java))

    /** The wall clock, which here is moved by hand. */
    private var wall = 1_765_800_000_000L

    private fun later(hours: Long) {
        wall += hours * 3_600_000L
        ShadowSystemClock.advanceBy(Duration.ofHours(hours))
    }

    @Before
    fun clean() {
        LightSensor.clockForTest = { wall }
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .commit()
    }

    @After
    fun cleanAgain() {
        LightSensor.clockForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun light(): Sensor = ShadowSensor.newInstance(Sensor.TYPE_LIGHT).also { sensors.addSensor(it) }

    /** The sensor saying [lux], [times] times, half a second apart. */
    private fun reads(sensor: Sensor, lux: Float, times: Int = 30) = repeat(times) {
        val event = sensors.createSensorEvent()
        event.sensor = sensor
        SensorEvent::class.java.getField("values").apply { isAccessible = true }.set(event, floatArrayOf(lux, 0f, 0f))
        sensors.sendSensorEventToListeners(event, sensor)
        wall += 500L
        ShadowSystemClock.advanceBy(Duration.ofMillis(500))
    }

    @Test
    fun `what the light sensor is, from what it has said`() {
        assertEquals(LightSensor.State.NONE, LightSensor.state(present = false, readings = 0, believed = false))
        assertEquals(LightSensor.State.SILENT, LightSensor.state(present = true, readings = 0, believed = false))
        assertEquals(LightSensor.State.DARK, LightSensor.state(present = true, readings = 12, believed = false))
        assertEquals(LightSensor.State.WORKING, LightSensor.state(present = true, readings = 12, believed = true))
        val now = 1_765_000_000_000L
        val hour = 3_600_000L
        assertFalse("never seen light", LightSensor.believed(0L, now))
        assertTrue(LightSensor.believed(now - 47 * hour, now))
        assertFalse("two days without light", LightSensor.believed(now - 49 * hour, now))
        assertFalse("seen light in a clock put back", LightSensor.believed(now + hour, now))
    }

    @Test
    fun `a sensor that has only ever read nought does not put the glass out`() {
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        val sensor = light()
        Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
            c.setup()
            val dial = ClockView(context).apply { glassGlint = true }
            c.get().setContentView(dial)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            val none = dial.glintLightForTest()
            reads(sensor, 0f)
            val dead = dial.glintLightForTest()
            println("MEASURE the glass's exposure: %.3g with nothing said, %.3g with nought said thirty times".format(none[0], dead[0]))
            assertEquals("a sensor reading nought put the glass out", none[0], dead[0], none[0] * 1e-9)
            assertEquals("and under a roof, as with none", 1.0, dead[1], 0.0)
            // It sees light, and is believed: the room, then the dark.
            reads(sensor, 300f)
            val lit = dial.glintLightForTest()[0]
            reads(sensor, 0f)
            val dark = dial.glintLightForTest()[0]
            println("MEASURE then %.3g at 300 lux, and %.3g in the dark after".format(lit, dark))
            assertTrue("300 lux not followed: $lit", lit > none[0])
            assertTrue("the dark not followed once it had seen light: $dark", dark < none[0] / 100)
            // Two days on without light, not believed any longer.
            later(49)
            reads(sensor, 0f, times = 2)
            assertEquals("still believed two days on", none[0], dial.glintLightForTest()[0], none[0] * 1e-9)
        }
    }

    /**
     * Seen light is written down: on another day, and in another dial, it
     * is still believed. Written once, though the sensor goes on seeing it
     * several times a second — not every time.
     */
    @Test
    fun `light seen is remembered`() {
        val sensor = light()
        var written = 0
        val count = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == Prefs.LIGHT_SEEN_AT) written++
        }
        prefs.registerOnSharedPreferenceChangeListener(count)
        val first = Ambience(context)
        first.start(light = true)
        reads(sensor, 300f, times = 20)
        first.stop()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        prefs.unregisterOnSharedPreferenceChangeListener(count)
        assertEquals("written down at every reading", 1, written)
        val second = Ambience(context)
        assertTrue("forgotten", second.believed)
        later(49)
        assertFalse("believed two days on", Ambience(context).believed)
    }

    /**
     * The row under the reflection's: none on the phone; one, and nothing
     * said yet; nought, and not believed; light, and believed — what it
     * reads as it reads it. Only on the dial's settings, as the
     * reflection's own row is.
     */
    @Test
    fun `the settings say whether there is a light sensor and what it reads`() {
        fun row(): Preference? {
            val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
            val fragment = SettingsActivity.AdvancedSettingsFragment()
            controller.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, fragment).commitNow()
            return fragment.findPreference(Prefs.LIGHT_SENSOR)
        }
        val none = row()!!
        println("MEASURE with none: ${none.summary}")
        assertEquals(context.getString(R.string.light_sensor_none), none.summary.toString())
        val sensor = light()
        val there = row()!!
        // A sensor that does not give its name is called a light sensor.
        val name = context.getString(R.string.pref_light_sensor_title)
        println("MEASURE before it says anything: ${there.summary}")
        assertEquals(context.getString(R.string.light_sensor_silent, name), there.summary.toString())
        reads(sensor, 0f, times = 2)
        println("MEASURE reading nought: ${there.summary}")
        assertEquals(context.getString(R.string.light_sensor_dark, name, "0.0"), there.summary.toString())
        reads(sensor, 250f, times = 1)
        println("MEASURE seeing light: ${there.summary}")
        assertEquals(context.getString(R.string.light_sensor_working, name, "250"), there.summary.toString())
        assertTrue("light seen in the settings not written down", Ambience(context).believed)
        // And not on the digits' settings, which have no glass to light.
        prefs.edit().putString(Prefs.FACE, Face.DIGITAL.key).commit()
        assertTrue("a light sensor's row on the digits' settings", row() == null)
    }
}
