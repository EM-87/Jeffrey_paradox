package com.em87.weirdclock

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.provider.Settings
import android.view.View
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.After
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings

/**
 * The bedside clock in the settings: a switch on the first screen, off
 * until turned on; its two refinements on the advanced page, on until
 * turned off and faded while the switch is; and a line that says what it
 * is waiting for — see [Nightstand.describe].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NightstandSettingsTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun setUp() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .commit()
        KeysForTest.fresh()
        Residence.forget(context)
        ShadowSettings.setCanDrawOverlays(true)
    }

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
        Residence.forget(context)
        Residence.networkForTest = null
        Residence.linkForTest = null
        KeysForTest.gone()
    }

    private fun root(look: (PreferenceFragmentCompat) -> Unit) {
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
            look(c.get().supportFragmentManager.fragments.first() as PreferenceFragmentCompat)
        }
    }

    private fun advanced(look: (PreferenceFragmentCompat) -> Unit) {
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
            val fragment = SettingsActivity.AdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction().replace(R.id.settings_container, fragment).commitNow()
            look(fragment)
        }
    }

    /** Five nights slept at one place, at one in the morning on the charger, on [network] — nought for none known. */
    private fun home(network: Long) {
        Residence.keepForTest(
            context,
            (1..5).map { k ->
                val at = java.util.Calendar.getInstance().apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -k)
                    set(java.util.Calendar.HOUR_OF_DAY, 1)
                    set(java.util.Calendar.MINUTE, 0)
                }.timeInMillis
                val offset = java.util.TimeZone.getDefault().getOffset(at) / 60_000
                Residence.Sighting(at, 40.4168, -3.7038, 20.0, offset, true, null, network)
            }
        )
    }

    @Test
    fun `off until turned on, and its refinements on until turned off`() {
        root { f ->
            val row = f.findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND)!!
            assertFalse(row.isChecked)
            assertEquals(context.getString(R.string.pref_nightstand_summary), row.summary.toString())
        }
        advanced { f ->
            assertTrue("only in the night hours", f.findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND_NIGHT)!!.isChecked)
            assertTrue("only at home", f.findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND_HOME)!!.isChecked)
        }
    }

    @Test
    fun `turned on without leave to come up from behind, the phone's screen for it opens`() {
        ShadowSettings.setCanDrawOverlays(false)
        val app = context as Application
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
            val f = c.get().supportFragmentManager.fragments.first() as PreferenceFragmentCompat
            val row = f.findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND)!!
            if (row.callChangeListener(true)) row.isChecked = true
            val asked = shadowOf(app).nextStartedActivity
            assertNotNull("not taken to the leave", asked)
            assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, asked!!.action)
            assertEquals("package:${context.packageName}", asked.dataString)
            ShadowLooper.idleMainLooper()
            assertEquals(context.getString(R.string.nightstand_needs_overlay), row.summary.toString())
            // Given on the phone's own screen, and back: the line has moved on.
            ShadowSettings.setCanDrawOverlays(true)
            c.pause().resume()
            assertEquals(Nightstand.describe(context), row.summary.toString())
            assertFalse(row.summary.toString() == context.getString(R.string.nightstand_needs_overlay))
        }
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, false).commit()
        ShadowSettings.setCanDrawOverlays(true)
        root { f ->
            val row = f.findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND)!!
            if (row.callChangeListener(true)) row.isChecked = true
            assertNull("taken to a leave it already has", shadowOf(app).nextStartedActivity)
        }
    }

    @Test
    fun `it says what it is waiting for`() {
        fun said() = Nightstand.describe(context)
        fun s(id: Int, vararg args: Any) = context.getString(id, *args)
        assertEquals("off", s(R.string.pref_nightstand_summary), said())
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).commit()
        ShadowSettings.setCanDrawOverlays(false)
        assertEquals(s(R.string.nightstand_needs_overlay), said())
        ShadowSettings.setCanDrawOverlays(true)
        prefs.edit().putInt(Prefs.NIGHT_FROM, 5).putInt(Prefs.NIGHT_TO, 29).commit()
        assertEquals("a night of no hours", s(R.string.nightstand_no_night), said())
        prefs.edit().putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7).commit()
        assertEquals("no home", s(R.string.nightstand_no_home), said())
        home(network = 0L)
        assertEquals("a home with no network", s(R.string.nightstand_no_home_network), said())
        home(network = 77L)
        val window = NightWindow.label(22, 7)
        assertEquals(s(R.string.nightstand_ready_night_home, window), said())
        prefs.edit().putBoolean(Prefs.RESIDENCE, false).commit()
        assertEquals("not learning", s(R.string.nightstand_no_home), said())
        prefs.edit().putBoolean(Prefs.RESIDENCE, true).commit()
        prefs.edit().putBoolean(Prefs.NIGHTSTAND_NIGHT, false).commit()
        assertEquals(s(R.string.nightstand_ready_home), said())
        prefs.edit().putBoolean(Prefs.NIGHTSTAND_HOME, false).commit()
        assertEquals(s(R.string.nightstand_ready_always), said())
        prefs.edit().putBoolean(Prefs.NIGHTSTAND_NIGHT, true).putInt(Prefs.NIGHT_FROM, 5).putInt(Prefs.NIGHT_TO, 5).commit()
        assertEquals("no night, with home not asked", s(R.string.nightstand_no_night), said())
        prefs.edit().putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7).commit()
        Residence.forget(context)
        assertEquals("no home, not asked", s(R.string.nightstand_ready_night, window), said())
        // When it came, and when it tried and never came, as the phone
        // writes a date and a time.
        fun at(ms: Long) = android.text.format.DateUtils.formatDateTime(
            context,
            ms,
            android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_SHOW_DATE or
                android.text.format.DateUtils.FORMAT_ABBREV_MONTH
        )
        val now = System.currentTimeMillis()
        val cameAt = now - 599_000L
        prefs.edit().putLong(Prefs.NIGHTSTAND_TRIED, now - 600_000L).putLong(Prefs.NIGHTSTAND_CAME, cameAt).commit()
        val came = said()
        println("MEASURE came: $came")
        assertEquals(s(R.string.nightstand_ready_night, window) + " " + s(R.string.nightstand_came, at(cameAt)), came)
        val triedAt = now - 120_000L
        prefs.edit().putLong(Prefs.NIGHTSTAND_TRIED, triedAt).commit()
        val refused = said()
        println("MEASURE refused: $refused")
        assertEquals(s(R.string.nightstand_refused, at(triedAt)), refused)
        prefs.edit().putLong(Prefs.NIGHTSTAND_TRIED, now - 10_000L).commit()
        assertTrue("a screen still on its way, refused", said().startsWith(s(R.string.nightstand_ready_night, window)))
    }

    @Test
    fun `the first screen's row says it`() {
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).commit()
        home(network = 77L)
        root { f ->
            assertEquals(Nightstand.describe(context), f.findPreference<SwitchPreferenceCompat>(Prefs.NIGHTSTAND)!!.summary.toString())
        }
    }

    @Test
    fun `leaving the settings sets the watch going, and stops it`() {
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        fun rounds() = alarms.scheduledAlarms.count {
            it.operation != null && shadowOf(it.operation).savedIntent.action == Nightstand.ACTION_ROUND
        }
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).commit()
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c -> c.pause() }
        assertEquals("from the first screen", 1, rounds())
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, false).commit()
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c -> c.pause() }
        assertEquals("off", 0, rounds())
        // Turned on with the advanced page up, and that page left: the
        // first screen behind it had looked, with it off.
        advanced { f ->
            assertEquals(0, rounds())
            prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).commit()
            f.onPause()
        }
        assertEquals("from the advanced page", 1, rounds())
    }

    /**
     * The alpha the row [key] is drawn at, off the list as the window lays
     * it out — see [FadedRowTest] — on a screen tall enough to hold the
     * whole of the advanced page.
     */
    private fun alphaOf(f: PreferenceFragmentCompat, key: String): Float? {
        ShadowLooper.idleMainLooper()
        val title = f.findPreference<androidx.preference.Preference>(key)!!.title.toString()
        val list = f.listView
        fun walk(view: View): Float? {
            if (view is android.view.ViewGroup) {
                val label = view.findViewById<android.widget.TextView>(android.R.id.title)
                if (label?.text?.toString() == title) return view.alpha
                for (i in 0 until view.childCount) walk(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        val found = walk(list)
        if (found == null) println("MEASURE '$title' not among ${list.childCount} rows laid out of ${list.adapter?.itemCount}, ${list.height} px")
        return found
    }

    @Test
    @Config(qualifiers = "w411dp-h6000dp")
    fun `its refinements wait, faded, on its switch`() {
        val rows = listOf(Prefs.NIGHTSTAND_NIGHT, Prefs.NIGHTSTAND_HOME)
        advanced { f ->
            for (r in rows) {
                val a = alphaOf(f, r)
                assertNotNull("$r not laid out", a)
                assertTrue("$r drawn at $a with the switch off", a!! < 0.99f)
            }
        }
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).commit()
        advanced { f ->
            for (r in rows) assertEquals("$r with the switch on", 1f, alphaOf(f, r)!!, 0.001f)
        }
    }
}
