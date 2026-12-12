package com.em87.weirdclock

import android.content.Intent
import android.media.AudioManager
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

/**
 * Nothing strikes while somebody is on the phone.
 *
 * Asked for from a phone: during a call the bells should not sound, nor
 * anything like them. The hours struck with the app open and with it
 * shut, the horn, the quarters, the dial's tick and the digits' beep, the
 * sounds of hands being wound: all of it is the clock talking, and a
 * clock talking into somebody's call is a clock in the way.
 *
 * What a call is, here, is what the phone's own audio says it is doing: a
 * call, a call over the internet, or a call ringing in. Asked of the
 * phone's sound, which needs no permission to answer.
 *
 * Alarms are not a clock talking. They still ring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class QuietOnTheLineTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val audio: AudioManager
        get() = context.getSystemService(AudioManager::class.java)

    @Before
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.BELLS, true)
            .commit()
        Bells.soundingUntil = 0L
        audio.mode = AudioManager.MODE_NORMAL
    }

    @After
    fun cleanAgain() {
        audio.mode = AudioManager.MODE_NORMAL
        Bells.soundingUntil = 0L
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    @Test
    fun `a call is what the phone's sound says it is doing`() {
        val modes = mapOf(
            AudioManager.MODE_NORMAL to false,
            AudioManager.MODE_IN_CALL to true,
            AudioManager.MODE_IN_COMMUNICATION to true,
            AudioManager.MODE_RINGTONE to true
        )
        for ((mode, busy) in modes) {
            audio.mode = mode
            assertEquals("the phone's sound in mode $mode", busy, OnTheLine.now(context))
        }
    }

    @Test
    fun `the hours struck with the app open wait for the call to end`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            audio.mode = AudioManager.MODE_IN_CALL
            app.chimeAt(15, 0)
            assertEquals("the bells struck three during a call", 0L, Bells.soundingUntil)
            // And the tick, and the sounds of the hands.
            val held = app.hushedForTest()
            app.onTickCrossed()
            app.onHourCrossed()
            assertEquals("the tick and the bell of a wound hour during a call", held + 2, app.hushedForTest())
            // Off the phone, they sound again.
            audio.mode = AudioManager.MODE_NORMAL
            app.chimeAt(15, 0)
            assertTrue("the bells did not strike after the call", Bells.soundingUntil > 0L)
        }
    }

    @Test
    fun `the hours struck with the app shut wait for the call to end`() {
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        val strike = Intent(context, BellService::class.java)
            .putExtra(BellScheduler.EXTRA_HOUR, 15)
            .putExtra(BellScheduler.EXTRA_MINUTE, 0)
        Robolectric.buildService(BellService::class.java, strike).create().startCommand(0, 1)
        assertEquals("the bells struck three in the background during a call", 0L, Bells.soundingUntil)
        audio.mode = AudioManager.MODE_NORMAL
        Robolectric.buildService(BellService::class.java, strike).create().startCommand(0, 2)
        assertTrue("the bells in the background did not strike after the call", Bells.soundingUntil > 0L)
    }

    @Test
    fun `an alarm still rings`() {
        audio.mode = AudioManager.MODE_IN_CALL
        val player = ChimePlayer()
        assertFalse("an alarm's player is hushed by a call", player.hushed())
    }
}
