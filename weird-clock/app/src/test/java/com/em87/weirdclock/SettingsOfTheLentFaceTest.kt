package com.em87.weirdclock

import android.content.Intent
import android.view.View
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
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
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * The settings are about the clock that is on the screen.
 *
 * Reported from a phone: come in by a widget, go to the settings, and
 * they think the clock is the kind last chosen. A widget lends its face
 * for a visit — see [MainActivity.EXTRA_SHOW_FACE] — and the settings
 * were built for the face that is stored, so the globe lent to a phone
 * that keeps a dial was set up from a list of rows about hands.
 *
 * Followed from the button itself: what pressing it starts is what the
 * settings are opened with.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsOfTheLentFaceTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() = settled(Face.ANALOG)

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settled(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
    }

    private fun idle() = Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    private fun fromTheWidgetOf(face: Face): Intent =
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SHOW_FACE, face.key)
            .putExtra(MainActivity.EXTRA_OPEN_CLOCK, true)

    /** The settings as the button on [main] opens them: with what pressing it starts. */
    private fun settingsFrom(main: MainActivity): ActivityController<SettingsActivity> {
        Shadows.shadowOf(context as android.app.Application).clearNextStartedActivities()
        Shadows.shadowOf(main).clearNextStartedActivities()
        main.openSettingsForTest()
        val started = Shadows.shadowOf(main).nextStartedActivity
        assertNotNull("the settings button started nothing", started)
        assertEquals(SettingsActivity::class.java.name, started.component?.className)
        return Robolectric.buildActivity(SettingsActivity::class.java, started).setup()
    }

    private fun keysOn(fragment: PreferenceFragmentCompat): Set<String> {
        val found = HashSet<String>()
        fun walk(group: PreferenceGroup) {
            for (i in 0 until group.preferenceCount) {
                val row = group.getPreference(i)
                row.key?.let { found += it }
                if (row is PreferenceGroup) walk(row)
            }
        }
        walk(fragment.preferenceScreen)
        return found
    }

    /** The settings' second screen, where most of what is the face's own is. */
    private fun advancedOf(settings: ActivityController<SettingsActivity>): PreferenceFragmentCompat {
        val advanced = SettingsActivity.AdvancedSettingsFragment()
        settings.get().supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, advanced).commitNow()
        return advanced
    }

    private fun root(settings: ActivityController<SettingsActivity>): PreferenceFragmentCompat =
        settings.get().supportFragmentManager.fragments.first() as PreferenceFragmentCompat

    /** Which face the settings' first row says is worn, read off the cells it draws. */
    private fun wornIn(settings: ActivityController<SettingsActivity>): Face? {
        val cells = Face.entries.mapNotNull { face ->
            settings.get().window.decorView.findViewWithTag<View>(face)?.let { face to it }
        }
        assertEquals("the settings' first row has not got all four faces", Face.entries.size, cells.size)
        return cells.singleOrNull { it.second.isSelected }?.first
    }

    @Test
    fun `a globe lent by a widget is the globe in the settings`() {
        Robolectric.buildActivity(MainActivity::class.java, fromTheWidgetOf(Face.HEMISPHERE)).use { main ->
            main.setup()
            idle()
            assertEquals(Face.HEMISPHERE, main.get().faceForTest())
            val settings = settingsFrom(main.get())
            idle()
            assertEquals("the face the settings say is worn", Face.HEMISPHERE, wornIn(settings))
            // Which way round it is seen is on the first screen — see
            // [SettingsOrderTest] — and the rest of the world's own rows
            // on the advanced one.
            assertTrue("the globe's settings have no row for which way round it is seen", Prefs.HEMISPHERE_VIEW in keysOn(root(settings)))
            val rows = keysOn(advancedOf(settings))
            assertTrue("the globe's settings have no row for where the sun is", Prefs.HEMISPHERE_SUN_AT in rows)
            assertFalse("the globe's settings ask about the numerals round a dial", Prefs.NUMERALS in rows)
            assertEquals("the face stored on the phone", Face.ANALOG, Face.of(prefs))
            settings.pause().stop().destroy()
        }
    }

    /**
     * The way a sundial's compass came to be left on in the world.
     *
     * Shown off on a phone that keeps the world, the sundial is lent by
     * its widget. Its settings were the world's: no "Hold it in your
     * hand" anywhere, and "Point the phone at the sun" where it might be
     * — which, switched on for the sundial's sake, did nothing to the
     * sundial and was waiting in the world when the phone went back to
     * it. The two are kept apart: each face's settings have its own and
     * not the other's.
     */
    @Test
    fun `a sundial lent to a phone that keeps the world has the sundial's compass in its settings`() {
        settled(Face.HEMISPHERE)
        Robolectric.buildActivity(MainActivity::class.java, fromTheWidgetOf(Face.SUNDIAL)).use { main ->
            main.setup()
            idle()
            assertEquals(Face.SUNDIAL, main.get().faceForTest())
            val settings = settingsFrom(main.get())
            idle()
            val rows = keysOn(advancedOf(settings))
            assertTrue("the lent sundial's settings have no way to hold it in the hand", Prefs.SUNDIAL_COMPASS in rows)
            assertFalse("the lent sundial's settings offer to point the world at the sun", Prefs.HEMISPHERE_COMPASS in rows)
            settings.pause().stop().destroy()
        }
    }

    /** And with no face lent, they are the stored face's, as they were. */
    @Test
    fun `with nothing lent the settings are the stored face's`() {
        for (stored in Face.entries) {
            settled(stored)
            Robolectric.buildActivity(MainActivity::class.java).use { main ->
                main.setup()
                idle()
                val settings = settingsFrom(main.get())
                idle()
                assertEquals(stored, wornIn(settings))
                assertEquals("$stored: the globe's row", stored == Face.HEMISPHERE, Prefs.HEMISPHERE_VIEW in keysOn(root(settings)))
                val rows = keysOn(advancedOf(settings))
                assertEquals("$stored: the globe's sun", stored == Face.HEMISPHERE, Prefs.HEMISPHERE_SUN_AT in rows)
                settings.pause().stop().destroy()
            }
        }
    }

    /**
     * A face picked in the settings is the answer, whichever it is: the
     * stored one, which takes the lent one's place in the settings
     * straight away; or the lent one, which is written down for good.
     */
    @Test
    fun `a face picked in the settings of a lent face is the one they are about`() {
        // The stored one, tapped while the globe is lent.
        Robolectric.buildActivity(MainActivity::class.java, fromTheWidgetOf(Face.HEMISPHERE)).use { main ->
            main.setup()
            idle()
            val settings = settingsFrom(main.get())
            idle()
            settings.get().window.decorView.findViewWithTag<View>(Face.ANALOG).performClick()
            idle()
            assertEquals("the face the settings say is worn, after the dial was tapped", Face.ANALOG, wornIn(settings))
            // The first screen too, which was built for the globe: the
            // dial's marks for its alarms are a row only a dial has.
            assertTrue("the dial tapped and the first screen still the globe's", Prefs.ALARM_MARKERS in keysOn(root(settings)))
            assertFalse("the dial tapped and the first screen still asks how the world is seen", Prefs.HEMISPHERE_VIEW in keysOn(root(settings)))
            assertFalse("the dial tapped and the settings still about the globe", Prefs.HEMISPHERE_SUN_AT in keysOn(advancedOf(settings)))
            assertEquals(Face.ANALOG, Face.of(prefs))
            settings.pause().stop().destroy()
        }
        // The lent one, tapped: written down.
        settled(Face.ANALOG)
        Robolectric.buildActivity(MainActivity::class.java, fromTheWidgetOf(Face.SUNDIAL)).use { main ->
            main.setup()
            idle()
            val settings = settingsFrom(main.get())
            idle()
            assertEquals(Face.SUNDIAL, wornIn(settings))
            settings.get().window.decorView.findViewWithTag<View>(Face.SUNDIAL).performClick()
            idle()
            assertEquals("the lent face tapped in the settings was not kept", Face.SUNDIAL, Face.of(prefs))
            assertEquals(Face.SUNDIAL, wornIn(settings))
            settings.pause().stop().destroy()
        }
    }

    /** The bells the settings play are the shown face's: a sundial lent blows its horn. */
    @Test
    fun `the bells played from the settings of a lent sundial are its horn`() {
        Robolectric.buildActivity(MainActivity::class.java, fromTheWidgetOf(Face.SUNDIAL)).use { main ->
            main.setup()
            idle()
            val settings = settingsFrom(main.get())
            idle()
            assertEquals(Prefs.BELL_STYLE_HORN, (root(settings) as SettingsActivity.Screen).bellStyleForTest())
            settings.pause().stop().destroy()
        }
    }
}
