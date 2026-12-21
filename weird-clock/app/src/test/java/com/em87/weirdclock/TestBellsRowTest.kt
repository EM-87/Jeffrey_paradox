package com.em87.weirdclock

import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Test the bells no suena." The row moved to the second screen with the
 * bells' other rows, and what it did when pressed stayed behind on the
 * first, in that screen's list of the rows it answers: pressed where it
 * is, it was nobody's. Pressed where it is, it plays the sample of the
 * bells this face strikes — the horn on the stone, bells on the dial.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TestBellsRowTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `the bells are heard from the row that tests them, where it is`() {
        for (face in listOf(Face.ANALOG, Face.SUNDIAL, Face.DIGITAL)) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            prefs.edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .putBoolean(Prefs.BELLS, true)
                .commit()
            Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
                c.setup()
                val screen = SettingsActivity.AdvancedSettingsFragment()
                c.get().supportFragmentManager.beginTransaction()
                    .replace(R.id.settings_container, screen).commitNow()
                val row = screen.findPreference<Preference>(Prefs.TEST_BELLS)
                assertNotNull("no row to test the bells on the $face's second screen", row)
                assertTrue("the $face's bells row is hidden", row!!.isVisible)
                assertTrue("the press went nowhere on the $face", screen.onPreferenceTreeClick(row))
                val struck = Bells.sample(Prefs.bellStyle(prefs, face))
                println("MEASURE the $face's bells row played ${screen.pealTestedForTest}")
                assertEquals("the $face's row played the wrong bells, or none", struck, screen.pealTestedForTest)
            }
        }
    }
}
