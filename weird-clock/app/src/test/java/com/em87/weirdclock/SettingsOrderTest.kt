package com.em87.weirdclock

import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The first screen of the settings, in the order it was asked for.
 *
 * "Sube opciones avanzadas justo debajo de Kind of clock, y justo debajo
 * de estas que empiecen todas las opciones casuales comunes que ya
 * tenemos, y ya abajo donde está, opciones demasiado avanzadas." And the
 * one thing that was a chore to change — which way round the world is
 * seen — on the first screen, first of the everyday rows, on the face
 * it belongs to and nowhere else.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsOrderTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        prefs.edit().clear().commit()
    }

    // The keys of a built screen, in the order they are on it, headings left out.
    private fun keysOf(fragment: PreferenceFragmentCompat): List<String> {
        val out = ArrayList<String>()
        fun walk(group: PreferenceGroup) {
            for (i in 0 until group.preferenceCount) {
                val row = group.getPreference(i)
                if (row is PreferenceGroup) walk(row) else row.key?.let { out += it }
            }
        }
        walk(fragment.preferenceScreen)
        return out
    }

    @Test
    fun `the kind of clock, then the advanced, then the everyday, then the too advanced`() {
        for (face in Face.entries) {
            prefs.edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .commit()
            Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
                val root = c.get().supportFragmentManager.fragments.first() as PreferenceFragmentCompat
                val keys = keysOf(root)
                println("MEASURE the first screen on the ${face.key} face: ${keys.joinToString(" ")}")
                assertEquals("${face.key}: not the kind of clock first", Prefs.FACE, keys[0])
                assertEquals("${face.key}: the advanced options not under the kind of clock", "pref_advanced", keys[1])
                assertEquals("${face.key}: the too advanced not at the foot", listOf("pref_very_advanced", "pref_version"), keys.takeLast(2))
                if (face == Face.HEMISPHERE) {
                    assertEquals("the world's view not first of the everyday rows", Prefs.HEMISPHERE_VIEW, keys[2])
                    val advanced = SettingsActivity.AdvancedSettingsFragment()
                    c.get().supportFragmentManager.beginTransaction()
                        .replace(R.id.settings_container, advanced).commitNow()
                    assertFalse("the world's view in two places", Prefs.HEMISPHERE_VIEW in keysOf(advanced))
                } else {
                    assertFalse("${face.key}: the world's view on a face with no world", Prefs.HEMISPHERE_VIEW in keys)
                }
                assertTrue(keys.size > 6)
            }
        }
    }

    /**
     * A row's text stands under its switch whichever way the switch is, so
     * it cannot begin by saying which: the weather's said "Off. Turning it
     * on…" under a switch that was visibly on, and so did the calendar's
     * and the house's, in both languages.
     */
    @Test
    fun `no row says it is off under a switch that is on`() {
        val state = Regex("^(Off|On|Apagad[oa]|Encendid[oa]|Desactivad[oa]|Activad[oa])\\.")
        var read = 0
        for (language in listOf("en", "es")) {
            val said = context.createConfigurationContext(
                android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale(language)) }
            )
            for (field in R.string::class.java.fields.filter { it.name.startsWith("pref_") && it.name.endsWith("_summary") }) {
                val text = said.getString(field.getInt(null))
                read++
                assertFalse("${field.name} in $language: $text", state.containsMatchIn(text))
            }
        }
        println("MEASURE $read summaries read, in two languages: none says which way its switch is")
        assertTrue("only $read summaries", read > 150)
    }
}
