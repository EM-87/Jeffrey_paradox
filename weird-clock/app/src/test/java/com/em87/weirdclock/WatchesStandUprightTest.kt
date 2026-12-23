package com.em87.weirdclock

import android.content.pm.ActivityInfo
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * The two watches stand upright.
 *
 * Asked for from a phone: on its side the stopwatch laid its screen of
 * digits over the bottom of its dial — and a watch is worked with the
 * volume keys as well as a finger, which is exactly when a phone gets
 * shaken about, after a win, and a screen that turned over then went mad.
 * While a watch is on the screen the window asks to stand upright; off
 * them it is the phone's to turn again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchesStandUprightTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    @Test
    fun `while a watch is on the screen, the window stands upright`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL, Face.HEMISPHERE)) {
            PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .commit()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
                val free = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val upright = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                assertEquals("${face.key}: the clock", free, app.requestedOrientation)
                // The world's alarms stand upright too — see [OnItsSide.upright].
                val alarms = if (face == Face.HEMISPHERE) upright else free
                for ((card, wanted) in listOf(
                    Card.STOPWATCH to upright, Card.REVERSE to upright, Card.CLOCK to free,
                    Card.REVERSE to upright, Card.CLOCK to free, Card.ALARM to alarms
                )) {
                    app.goToForTest(card)
                    shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
                    assertEquals("${face.key}: the ${card.name.lowercase()}", wanted, app.requestedOrientation)
                }
            }
        }
    }
}
