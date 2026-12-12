package com.em87.weirdclock

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import java.time.Duration

/**
 * Each clock's compass is its own.
 *
 * Reported from a phone: showing somebody the sundial, held in the hand,
 * and then changing to the turning world — and the world went on turning
 * with the phone, as if it had been told to point at the sun. Options of
 * that sort belong to the clock they are set on; this one is the
 * sundial's best trick, and nothing else's.
 *
 * The two faces share one listener to the phone's compass, and it was
 * asked for whenever either of the two settings was on, whichever face
 * was being worn — and once running, it turned the sun on whichever of
 * the two faces was there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class CompassOfOneFaceTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val shadow: ShadowSensorManager
        get() = Shadows.shadowOf(context.getSystemService(SensorManager::class.java))

    private lateinit var rotation: Sensor

    @Before
    fun sensors() {
        rotation = ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR)
        shadow.addSensor(rotation)
    }

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settled(face: Face, sundial: Boolean, world: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putBoolean(Prefs.SUNDIAL_COMPASS, sundial)
            .putBoolean(Prefs.HEMISPHERE_COMPASS, world)
            // Where you are: pointing needs a fix, and without one the
            // world never asks for the compass whatever it is told.
            .putFloat(Prefs.LAST_LATITUDE, 40.4f)
            .putFloat(Prefs.LAST_LONGITUDE, -3.7f)
            .putInt(Prefs.HEMISPHERE_SUN_AT, 0)
            .commit()
    }

    private fun idle() = Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    /** Whether anything at all is listening to the compass. */
    private fun anyoneHears(): Boolean = shadow.getListeners().any { shadow.hasListener(it, rotation) }

    /** The phone turned a quarter of the way round from north, as a reading from the compass. */
    private fun turned() {
        val event = shadow.createSensorEvent()
        val field = SensorEvent::class.java.getField("values")
        field.isAccessible = true
        // A rotation of ninety degrees about the vertical, as a unit quaternion's vector part.
        val s = kotlin.math.sin(Math.PI / 4).toFloat()
        field.set(event, floatArrayOf(0f, 0f, s, kotlin.math.cos(Math.PI / 4).toFloat(), 0f))
        shadow.sendSensorEventToListeners(event, rotation)
    }

    @Test
    fun `the sundial held in the hand does not set the world turning with the phone`() {
        settled(Face.HEMISPHERE, sundial = true, world = false)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            val world = c.get().hemisphereForTest()
            assertNotNull(world)
            assertNull("the world asked for the compass for the sundial's sake", c.get().bearingListenerForTest())
            assertTrue("nothing listening to the compass", !anyoneHears())
            turned()
            assertEquals("where the sun is on a world nailed at nought, after the phone was turned", 0.0, world!!.sunAt, 0.0)
        }
    }

    @Test
    fun `the world pointed at the sun does not set the sundial's arrow going`() {
        settled(Face.SUNDIAL, sundial = false, world = true)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            assertNull("the sundial asked for the compass for the world's sake", c.get().bearingListenerForTest())
            turned()
            assertNull("the sundial was told which way the phone is turned", c.get().sundialForTest()!!.phoneBearing)
        }
    }

    /**
     * The way it was reported: the sundial in the hand, and the face
     * changed in the settings to the world. The screen of the world is
     * built behind the settings while the sundial's is still alive.
     */
    @Test
    fun `changing from the sundial in the hand to the world leaves the world nailed`() {
        settled(Face.SUNDIAL, sundial = true, world = false)
        val main = Robolectric.buildActivity(MainActivity::class.java)
        main.setup()
        idle()
        assertNotNull("set up wrong: the sundial in the hand has no compass", main.get().bearingListenerForTest())
        turned()
        // Into the settings the way a finger goes, and the world picked.
        main.get().openSettingsForTest()
        main.pause()
        val settings = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        main.stop()
        idle()
        settings.get().window.decorView.findViewWithTag<android.view.View>(Face.HEMISPHERE).performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(MainActivity.REBUILD_BEHIND_AFTER_MS + 200))
        // And back.
        settings.get().finish()
        settings.pause()
        main.restart().start().resume()
        settings.stop().destroy()
        idle()
        val app = main.get()
        assertEquals(Face.HEMISPHERE, app.faceForTest())
        assertNull("the world kept the sundial's compass", app.bearingListenerForTest())
        turned()
        assertEquals("the world turned with the phone after the sundial had been in the hand", 0.0, app.hemisphereForTest()!!.sunAt, 0.0)
        main.pause().stop().destroy()
    }

    /** And each, asked by its own setting, still has it. */
    @Test
    fun `each face's own setting still turns it`() {
        settled(Face.SUNDIAL, sundial = true, world = false)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            assertNotNull("the sundial in the hand has no compass", c.get().bearingListenerForTest())
            turned()
            assertNotNull("the sundial in the hand was not told which way it is turned", c.get().sundialForTest()!!.phoneBearing)
        }
        settled(Face.HEMISPHERE, sundial = false, world = true)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            assertNotNull("the world pointed at the sun has no compass", c.get().bearingListenerForTest())
            turned()
            assertTrue("the world pointed at the sun did not turn with the phone", c.get().hemisphereForTest()!!.sunAt != 0.0)
        }
    }
}
