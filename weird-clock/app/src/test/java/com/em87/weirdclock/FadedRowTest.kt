package com.em87.weirdclock

import android.view.View
import androidx.preference.PreferenceFragmentCompat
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
 * The rows drawn faded, measured off the row rather than off the rule.
 *
 * A row is faded when the thing that gives it its effect is off, and the
 * fading is looked up **on the screen the row is on**. That is the whole
 * of what this test exists for: a rule can be perfectly written, compile,
 * read correctly, and be registered on a different fragment from the row
 * it names — at which point nothing happens at all, silently, and the row
 * sits there bright and doing nothing.
 *
 * That is exactly what happened to the weekday. The panel cannot write a
 * day of the week — Rome's module has eight letters in it and every Latin
 * day name wants one it has not got — so the switch was told to fade on
 * that script, and the telling was done two screens away from the switch.
 * It shipped doing nothing.
 *
 * So this reads the alpha of the actual view, after the list has laid
 * itself out, which is the only place the answer is real.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class FadedRowTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun wearing(mechanism: DigitStyle) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putString(Prefs.DIGIT_STYLE, mechanism.key)
            .commit()
    }

    /**
     * The alpha the row with this title is drawn at, off the laid-out list.
     *
     * A preference list is a RecyclerView, so nothing is bound until it has
     * been measured — and the fading happens as a row is bound. The list is
     * the window's, though, and laid out as tall as the screen whatever it
     * is measured at: a row further down the page than that is brought into
     * view first, as a finger would — the night's hours went out of it when
     * the digits gained two rows above them.
     */
    private fun alphaOn(fragment: PreferenceFragmentCompat, title: String): Float? {
        val list = fragment.listView
        val tall = 300 * fragment.preferenceScreen.preferenceCount + 600
        list.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1080, tall)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        fun find(group: androidx.preference.PreferenceGroup): androidx.preference.Preference? {
            for (i in 0 until group.preferenceCount) {
                val row = group.getPreference(i)
                if (row.title?.toString() == title) return row
                if (row is androidx.preference.PreferenceGroup) find(row)?.let { return it }
            }
            return null
        }
        find(fragment.preferenceScreen)?.let { fragment.scrollToPreference(it) }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        fun walk(view: View): Float? {
            if (view is android.view.ViewGroup) {
                val label = view.findViewById<android.widget.TextView>(android.R.id.title)
                if (label?.text?.toString() == title) return view.alpha
                for (i in 0 until view.childCount) walk(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        return walk(list)
    }

    /** The reading on the first screen. */
    private fun alphaOf(title: String): Float? {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val fragment = controller.get().supportFragmentManager.fragments.first()
            as PreferenceFragmentCompat
        return alphaOn(fragment, title)
    }

    /**
     * The weekday is faded on the one mechanism that cannot write one, and
     * ordinary on the rest.
     *
     * Faded rather than taken away, and that is deliberate: turning it on
     * and then changing the mechanism is a perfectly ordinary thing to
     * want to do, and a row that had been removed would have refused it.
     */
    @Test
    fun `the weekday fades on the display that has no letters for it`() {
        val name = context.getString(R.string.pref_show_weekday_title)
        wearing(DigitStyle.COMET)
        val onThePanel = alphaOf(name)
        assertNotNull("the weekday row is not on the first screen at all", onThePanel)
        assertTrue(
            "the weekday is drawn at $onThePanel on a display that cannot write one",
            onThePanel!! < 0.99f
        )
        for (mechanism in DigitStyle.entries - DigitStyle.COMET) {
            wearing(mechanism)
            assertEquals("$mechanism lost its weekday", 1f, alphaOf(name)!!, 0.001f)
        }
    }

    /**
     * And the mechanism it borrowed still works for the switches it was
     * built for: the night hours wait on the night switch.
     */
    @Test
    fun `a row still fades behind the switch that gives it its effect`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.NIGHT_DIM, false)
            .commit()
        val dark = advancedAlphaOf(context.getString(R.string.pref_night_window_title))
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.NIGHT_DIM, true).commit()
        val lit = advancedAlphaOf(context.getString(R.string.pref_night_window_title))
        assertNotNull(dark)
        assertTrue("the night hours never faded", dark!! < 0.99f)
        assertEquals("and never came back", 1f, lit!!, 0.001f)
    }

    /**
     * The night's hours wait on the night mode, and on the dial's
     * luminous paint as well, which glows in them whether the night mode
     * is on or not — see [MainActivity]. With the paint on and the night
     * mode off they are not waiting on anything; with both off they are;
     * and on the digits, which have no paint, the paint left on from the
     * dial does not light them.
     */
    @Test
    fun `the night's hours wait on the night mode or the paint`() {
        val title = context.getString(R.string.pref_night_window_title)
        fun alphaWith(face: Face, nightMode: Boolean, paint: Boolean): Float {
            PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .putBoolean(Prefs.NIGHT_DIM, nightMode)
                .putBoolean(Prefs.LUME, paint)
                .commit()
            return advancedAlphaOf(title) ?: throw AssertionError("no night hours on the $face's screen")
        }
        val paintOnly = alphaWith(Face.ANALOG, nightMode = false, paint = true)
        val neither = alphaWith(Face.ANALOG, nightMode = false, paint = false)
        val digitsWithPaint = alphaWith(Face.DIGITAL, nightMode = false, paint = true)
        println("MEASURE the night's hours: %.2f with the paint alone, %.2f with neither, %.2f on the digits with the paint left on".format(paintOnly, neither, digitsWithPaint))
        assertEquals("the night's hours faded while the paint glows in them", 1f, paintOnly, 0.001f)
        assertTrue("the night's hours not faded with nothing to do", neither < 0.99f)
        assertTrue("the paint the digits have not got lit their night's hours", digitsWithPaint < 0.99f)
    }

    /**
     * And the paint's own switch, on the first screen, waits on nothing:
     * it brings its night with it.
     */
    @Test
    fun `the paint waits on no other switch`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.NIGHT_DIM, false)
            .commit()
        val alpha = alphaOf(context.getString(R.string.pref_lume_title))
        assertNotNull("no paint on the dial's first screen", alpha)
        assertEquals("the paint waits on the night mode", 1f, alpha!!, 0.001f)
    }

    /** The same reading, on the screen behind the first one. */
    private fun advancedAlphaOf(title: String): Float? {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val fragment = SettingsActivity.AdvancedSettingsFragment()
        controller.get().supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, fragment).commitNow()
        return alphaOn(fragment, title)
    }
}
