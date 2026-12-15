package com.em87.weirdclock

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.view.Surface
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplay
import org.robolectric.shadows.ShadowSensor
import java.time.Duration
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gravity on a phone on its side.
 *
 * "Si inclino el móvil, se me van a la derecha… está usando el eje
 * equivocado del sensor de inclinación en el modo horizontal y se ha
 * perdido la paridad gravitatoria." A phone held on its side, its picture
 * turned with it, feels gravity along its own x; everything that falls or
 * flows on the screen has to feel it down the screen. Held each of the four
 * ways the picture can be turned, upright to the person holding it: the
 * dial's fallen hands, the reflection in its glass, the world clock's
 * bubbles and the hourglass's sand all fall down the screen, and the
 * compass's bearing is the way the top of the picture points.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OnItsSideGravityTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val sensors get() = shadowOf(context.getSystemService(SensorManager::class.java))

    @Before
    fun accelerometer() {
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR))
    }

    @After
    fun upright() {
        turn(Surface.ROTATION_0)
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    private fun turn(rotation: Int) = shadowOf(ShadowDisplay.getDefaultDisplay()).setRotation(rotation)

    /**
     * What the accelerometer reads with the picture turned [rotation] and
     * held up to whoever holds it, its right side dipped [dip] degrees: one
     * g along the way up, which leans to the picture's left by as much.
     * Turned a quarter, the phone's x points up the picture and its y to
     * the left; three quarters, x down and y to the right.
     */
    private fun held(rotation: Int, dip: Double = 0.0): FloatArray {
        val right = (-9.81 * sin(Math.toRadians(dip))).toFloat()
        val up = (9.81 * cos(Math.toRadians(dip))).toFloat()
        return when (rotation) {
            Surface.ROTATION_90 -> floatArrayOf(up, -right, 0f)
            Surface.ROTATION_180 -> floatArrayOf(-right, -up, 0f)
            Surface.ROTATION_270 -> floatArrayOf(-up, right, 0f)
            else -> floatArrayOf(right, up, 0f)
        }
    }

    /** The way down the picture leans to the right when it dips thirty degrees, and how far down it is. */
    private val across = sin(Math.toRadians(30.0)).toFloat()
    private val down = cos(Math.toRadians(30.0)).toFloat()

    private fun read(values: FloatArray, sensor: Sensor? = null, times: Int = 40) = repeat(times) {
        val event = sensors.createSensorEvent()
        SensorEvent::class.java.getField("values").apply { isAccessible = true }.set(event, values.copyOf())
        if (sensor == null) sensors.sendSensorEventToListeners(event) else sensors.sendSensorEventToListeners(event, sensor)
    }

    private val rotations = listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270)

    @Test
    fun `the phone's axes as the screen's, each way the picture turns`() {
        for (r in rotations) {
            val g = held(r, dip = 30.0)
            assertEquals("rotation $r: across", -9.81f * across, ScreenAxes.right(r, g[0], g[1]), 1e-5f)
            assertEquals("rotation $r: up", 9.81f * down, ScreenAxes.up(r, g[0], g[1]), 1e-5f)
        }
        // A phone lying flat with its top to the north: the picture's top
        // points north upright, east a quarter turn round, west three.
        val phone = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(phone, floatArrayOf(0f, 0f, 0f))
        val screen = FloatArray(9)
        val angles = FloatArray(3)
        for ((r, bearing) in listOf(Surface.ROTATION_0 to 0.0, Surface.ROTATION_90 to 90.0, Surface.ROTATION_180 to 180.0, Surface.ROTATION_270 to 270.0)) {
            ScreenAxes.remap(r, phone, screen)
            SensorManager.getOrientation(screen, angles)
            val degrees = (Math.toDegrees(angles[0].toDouble()) + 360.0) % 360.0
            assertEquals("rotation $r: the top of the picture", bearing, degrees, 1e-3)
        }
    }

    @Test
    fun `the dial's fallen hands and its glass feel gravity down the screen, whichever way it is held`() {
        for (r in rotations) {
            turn(r)
            Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
                c.setup()
                val dial = ClockView(context).apply { glassGlint = true }
                c.get().setContentView(dial)
                shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
                read(held(r, dip = 30.0))
                val g = dial.gravityForTest()
                val up = dial.glintUpForTest()
                println("MEASURE rotation $r, dipped right: the hands fall (%.2f, %.2f), the glass's up (%.2f, %.2f)".format(g[0], g[1], up[0], up[1]))
                assertEquals("rotation $r: the hands do not slide to the side that dips", across * DialDebris.BASE_GRAVITY, g[0], 0.02f * DialDebris.BASE_GRAVITY)
                assertEquals("rotation $r: the hands do not fall down the screen", down * DialDebris.BASE_GRAVITY, g[1], 0.02f * DialDebris.BASE_GRAVITY)
                assertEquals("rotation $r: the glass's up does not lean away from the dip", -9.81f * across, up[0], 0.05f)
                assertEquals("rotation $r: the glass's up not up the screen", 9.81f * down, up[1], 0.05f)
            }
        }
    }

    /**
     * A knock throws what it knocks off the way the phone was not going.
     * Struck from below the picture, the phone jumps up the screen and the
     * hands, left behind, fly down it — on a phone on its side that is a
     * blow along the phone's own x.
     */
    @Test
    fun `a knock on a phone on its side throws the hands down the screen, not across it`() {
        turn(Surface.ROTATION_90)
        Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
            c.setup()
            val dial = ClockView(context).apply { shakeDropEnabled = true }
            c.get().setContentView(dial)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            read(held(Surface.ROTATION_90), times = 30)
            read(floatArrayOf(9.81f + 40f, 0f, 0f), times = 1)
            val hands = dial.debrisForTest().filter { it.kind == DialDebris.Kind.HAND }
            assertTrue("the knock took nothing off", hands.isNotEmpty())
            val vx = hands.map { it.vx }.average()
            val vy = hands.map { it.vy }.average()
            println("MEASURE on its side, the knock throws the hands at (%.0f, %.0f)".format(vx, vy))
            assertEquals("the hands flew across the screen", 0.0, vx, 300.0)
            assertTrue("the hands did not fly down the screen: $vy", vy > 900.0)
        }
    }

    /**
     * And a lighter one, too light to take the hands off, shoves the
     * bubbles already in flight the same way: down the screen.
     */
    @Test
    @Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
    fun `a nudge on a phone on its side shoves the bubbles down the screen`() {
        turn(Surface.ROTATION_90)
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Europe/Madrid", "Asia/Tokyo"))
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            val app = c.get()
            read(held(Surface.ROTATION_90))
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            val bubbles = app.worldBubblesForTest()
            bubbles.free()
            val before = bubbles.velocitiesForTest()
            assertTrue("the cities did not arrive", before.isNotEmpty())
            read(floatArrayOf(9.81f + 10f, 0f, 0f), times = 1)
            val after = bubbles.velocitiesForTest()
            for ((was, now) in before.zip(after)) {
                val dx = now[0] - was[0]
                val dy = now[1] - was[1]
                println("MEASURE on its side, a nudge shoves a bubble by (%.0f, %.0f)".format(dx, dy))
                assertEquals("a bubble was shoved across the screen", 0f, dx, 1f)
                assertEquals("a bubble was not shoved down the screen", 260f, dy, 1f)
            }
        }
    }

    @Test
    fun `the bubbles, the sand and the compass on a phone on its side`() {
        turn(Surface.ROTATION_270)
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.SUNDIAL.key)
            .putBoolean(Prefs.SUNDIAL_COMPASS, true)
            .putFloat(Prefs.LAST_LATITUDE, 40.4f)
            .putFloat(Prefs.LAST_LONGITUDE, -3.7f)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            val app = c.get()
            read(held(Surface.ROTATION_270, dip = 30.0))
            val bubbles = app.bubbleGravityForTest()
            println("MEASURE on its side, dipped right, the bubbles feel (%.2f, %.2f)".format(bubbles[0], bubbles[1]))
            assertEquals("the bubbles' gravity not to the side that dips", across, bubbles[0], 0.02f)
            assertEquals("the bubbles' gravity not down the screen", down, bubbles[1], 0.02f)
            // The compass: lying flat with its top to the north, the
            // picture turned three quarters, its top points west.
            val compass = context.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            read(floatArrayOf(0f, 0f, 0f, 1f, 0f), compass, times = 1)
            val bearing = app.sundialForTest()!!.phoneBearing!!
            println("MEASURE on its side, the compass reads $bearing")
            assertEquals("the bearing is the phone's top, not the picture's", 270.0, bearing, 0.5)
        }
        val sand = SandHourglassView(context)
        Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
            c.setup()
            c.get().setContentView(sand)
            val listener = sand.sensorListenerForTest()
            val event = sensors.createSensorEvent()
            SensorEvent::class.java.getField("values").apply { isAccessible = true }.set(event, held(Surface.ROTATION_270, dip = 30.0))
            repeat(60) { listener.onSensorChanged(event) }
            val (gx, gy) = sand.gravityForTest()
            println("MEASURE on its side, dipped right, the sand feels (%.2f, %.2f)".format(gx, gy))
            assertEquals("the sand does not run to the side that dips", across, gx, 0.05f)
            assertEquals("the sand does not run down the screen", down, gy, 0.05f)
        }
    }
}
