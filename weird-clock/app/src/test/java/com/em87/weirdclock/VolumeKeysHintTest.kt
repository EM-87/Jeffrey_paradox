package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * The volume keys work the watches, and the watches say so without a word.
 *
 * "En todos los cronómetros deberíamos mostrar algún tipo de
 * señalización, al menos durante los primeros usos, dando a entender que
 * los botones de volumen también accionan el cronómetro, lo ideal sería
 * evitar usar lenguaje." A rocker drawn against the edge of the glass
 * where the phone's own is, pressed in turn, and beside each half the
 * sign for what it does: the first few times a watch is arrived at, and
 * never again once the keys have been used on one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VolumeKeysHintTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun anAnalogueClockAtAPhonesPace() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .commit()
    }

    @After
    fun clean() {
        prefs.edit().clear().commit()
    }

    private fun idle(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(16L, left)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(step))
            left -= step
        }
    }

    private fun hint(app: MainActivity): VolumeKeysHint = app.volumeHintForTest()!!

    @Test
    fun `the first few times a watch is arrived at, the keys are shown working it`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(500)
            val app = c.get()
            assertFalse("shown on the clock", hint(app).showingForTest())
            for (time in 1..VolumeKeysHint.TIMES) {
                app.goToForTest(if (time % 2 == 1) Card.STOPWATCH else Card.REVERSE)
                idle(200)
                assertTrue("not shown the ${time}th time a watch was arrived at", hint(app).showingForTest())
                if (time == 1) shoot(app, "volume-keys-hint")
                idle(VolumeKeysHint.SHOWN_MS + 300)
                assertFalse("still there after it had said it", hint(app).showingForTest())
                app.goToForTest(Card.CLOCK)
                idle(400)
            }
            assertEquals(VolumeKeysHint.TIMES, prefs.getInt(Prefs.VOLUME_HINTS, 0))
            // And after that, not again.
            app.goToForTest(Card.STOPWATCH)
            idle(200)
            assertFalse("shown more than the first few times", hint(app).showingForTest())
        }
    }

    /** At night it goes down with the watch it is beside, and was the one bright thing on the screen; beside the world, which does not, it does not. */
    @Test
    fun `at night it is no brighter than the watch`() {
        fun ink(face: Face, night: Boolean): Int {
            prefs.edit().putString(Prefs.FACE, face.key).putInt(Prefs.VOLUME_HINTS, 0)
                .putBoolean(Prefs.NIGHT_DIM, night).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7).commit()
            TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.DECEMBER, 22, 23, 30, 0)
            }.timeInMillis
            return try {
                Robolectric.buildActivity(MainActivity::class.java).use { c ->
                    c.setup()
                    idle(500)
                    c.get().goToForTest(Card.STOPWATCH)
                    idle(200)
                    assertTrue("not shown on ${face.key}", hint(c.get()).showingForTest())
                    hint(c.get()).ink
                }
            } finally {
                TimeKeeper.standingAtForTest = null
            }
        }
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            assertEquals("${face.key} at night", ClockThemes.dimColour(ink(face, night = false)), ink(face, night = true))
        }
        assertEquals("the world's at night", ink(Face.HEMISPHERE, night = false), ink(Face.HEMISPHERE, night = true))
    }

    @Test
    fun `once the keys have been used on a watch it is never shown again`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(500)
            val app = c.get()
            app.goToForTest(Card.STOPWATCH)
            idle(200)
            assertTrue(hint(app).showingForTest())
            // The key that starts the watch, pressed: understood.
            app.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP))
            app.onKeyUp(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_UP))
            idle(100)
            assertFalse("still saying what has just been done", hint(app).showingForTest())
            assertTrue(prefs.getBoolean(Prefs.VOLUME_KEYS_KNOWN, false))
            app.goToForTest(Card.CLOCK)
            idle(400)
            app.goToForTest(Card.REVERSE)
            idle(200)
            assertFalse("shown to somebody who uses the keys", hint(app).showingForTest())
        }
    }

    @Test
    fun `it says it without a word, and takes no touch from the watch`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(500)
            val app = c.get()
            app.goToForTest(Card.STOPWATCH)
            idle(200)
            val hint = hint(app)
            assertTrue(hint.showingForTest())
            assertFalse("a hint made of words", hint is android.widget.TextView)
            // Said in words to whoever cannot see it.
            assertNotNull(hint.contentDescription)
            val down = android.os.SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, hint.width * 0.95f, hint.height * 0.32f, 0)
            assertFalse("the hint took a touch", hint.onTouchEvent(e))
            e.recycle()
            assertFalse(hint.isClickable)
            // And in an ink that stands out from the ground it is drawn on.
            val root = app.window.decorView
            val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(picture))
            val ground = androidx.core.graphics.ColorUtils.calculateLuminance(picture.getPixel(20, root.height / 2))
            val ink = androidx.core.graphics.ColorUtils.calculateLuminance(hint.ink)
            assertTrue("ink of %.2f on a ground of %.2f".format(ink, ground), Math.abs(ink - ground) > 0.5)
        }
    }

    private fun shoot(app: MainActivity, name: String) {
        val root = app.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${bitmap.width}x${bitmap.height}")
    }
}
