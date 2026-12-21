package com.em87.weirdclock

import android.view.View
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.preference.SeekBarPreference
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Igual que hay un slider absurdamente amplio para seconds between
 * beeps, haz otro igual para how long a blink lasts." The blink's length
 * was a list of three — half a second, one, two — and is now a slider from
 * half a second to ten, a tenth at a time, its length said beside it in
 * seconds as it moves. Whoever had chosen from the list keeps the choice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class BlinkLengthTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun digits() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putBoolean(Prefs.BLINK_COLON, true)
            .commit()
    }

    /** The digits' second screen, laid out tall enough for every row to be bound; and [look] at it. */
    private fun onTheScreen(look: (SettingsActivity.AdvancedSettingsFragment, View) -> Unit) {
        Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            val screen = SettingsActivity.AdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, screen).commitNow()
            val list = screen.listView
            val tall = 300 * screen.preferenceScreen.preferenceCount + 600
            list.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY)
            )
            list.layout(0, 0, 1080, tall)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            look(screen, list)
        }
    }

    /** The row titled [title] in [list], as it was bound. */
    private fun rowTitled(list: View, title: String): View? {
        if (list is android.view.ViewGroup) {
            val label = list.findViewById<TextView>(android.R.id.title)
            if (label?.text?.toString() == title && list.findViewById<View>(androidx.preference.R.id.seekbar) != null) return list
            for (i in 0 until list.childCount) rowTitled(list.getChildAt(i), title)?.let { return it }
        }
        return null
    }

    @Test
    fun `the blink's length is a slider from half a second to ten`() {
        onTheScreen { screen, _ ->
            assertNull("the old list is still there", screen.findPreference<androidx.preference.Preference>(Prefs.COLON_PERIOD))
            val row = screen.findPreference<SeekBarPreference>(Prefs.COLON_TENTHS)
            assertNotNull("no slider for the blink's length", row)
            assertTrue("the blink's slider is hidden", row!!.isVisible)
            assertEquals("its shortest", 5, row.min)
            assertEquals("its longest", 100, row.max)
            assertEquals("a blink does not last a second to begin with", 10, row.value)
            assertEquals(context.getString(R.string.pref_colon_period_title), row.title.toString())
        }
    }

    @Test
    fun `the slider says its length in seconds as it moves`() {
        onTheScreen { screen, list ->
            val row = screen.findPreference<SeekBarPreference>(Prefs.COLON_TENTHS)!!
            val view = rowTitled(list, context.getString(R.string.pref_colon_period_title))
            assertNotNull("the blink's slider was never drawn", view)
            val said = view!!.findViewById<TextView>(androidx.preference.R.id.seekbar_value)
            assertNotNull("the slider says nothing", said)
            assertEquals("the slider's length is hidden", View.VISIBLE, said.visibility)
            assertEquals("1 s", said.text.toString())
            for ((tenths, words) in listOf(15 to "1.5 s", 5 to "0.5 s", 100 to "10 s", 37 to "3.7 s")) {
                assertTrue(row.callChangeListener(tenths))
                assertEquals("moved to $tenths tenths", words, said.text.toString())
            }
        }
    }

    @Test
    fun `a blink lasts what the slider says`() {
        prefs.edit().putInt(Prefs.COLON_TENTHS, 25).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertEquals(2_500L, c.get().digitalForTest()!!.colonPeriodMs)
        }
    }

    /** Whoever chose from the list keeps the choice: half a second, a second, two. */
    @Test
    fun `the list's choice is kept`() {
        for ((was, tenths) in listOf("500" to 5, "1000" to 10, "2000" to 20)) {
            digits()
            prefs.edit().putString(Prefs.COLON_PERIOD, was).commit()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                assertEquals("$was ms lost on the way", tenths * 100L, c.get().digitalForTest()!!.colonPeriodMs)
            }
            assertEquals("$was ms not carried to the slider", tenths, prefs.getInt(Prefs.COLON_TENTHS, -1))
            assertFalse("the list's choice left behind", prefs.contains(Prefs.COLON_PERIOD))
        }
        // And straight to the settings, the slider already where the list was.
        digits()
        prefs.edit().putString(Prefs.COLON_PERIOD, "2000").commit()
        onTheScreen { screen, _ ->
            assertEquals(20, screen.findPreference<SeekBarPreference>(Prefs.COLON_TENTHS)!!.value)
        }
    }
}
