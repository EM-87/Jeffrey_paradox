package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * The dial opened on its side, the way a phone on a bedside table is.
 *
 * A picture, and the two things it has to show: no buttons, and a dial as
 * tall as the screen allows — the same size as upright, now the bars are
 * not taken out of the side it is as big as.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BedsideDialShotTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    @Test
    fun `a dial opened on its side`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            assertTrue("opened on its side, not a bedside clock", app.bedsideForTest())
            assertEquals(View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
            assertEquals(View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
            val view = app.window.decorView
            val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(map))
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "bedside-dial.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT bedside-dial ${view.width}x${view.height}")
            val dial = app.findViewById<ClockView>(R.id.clock_view)
            println("MEASURE the dial on its side: radius %.0f px on a screen %d px high".format(dial.dialRadiusForTest(), view.height))
            assertEquals("the dial's radius on its side", view.height / 2f * ClockView.DIAL_FILL, dial.dialRadiusForTest(), 2f)
        }
    }
}
