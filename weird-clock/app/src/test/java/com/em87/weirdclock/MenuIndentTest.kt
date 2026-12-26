package com.em87.weirdclock

import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The nested rows, as they land on the screen.
 *
 * There was a test for this before and it checked the XML — that the rows
 * meant to be nested carried the attribute that nests them. They did, and
 * the menu came out looking exactly as it had before, because an attribute
 * is a request and not a result. This one lays the list out and measures
 * where the words actually start.
 *
 * Which is the lesson twice over: a test that reads back the thing you
 * wrote is a test of your typing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class MenuIndentTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun wipe() {
        // Everything on, so the rows that hide under a switch are present
        // to be measured.
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.BELLS, true)
            .putBoolean(Prefs.NIGHT_DIM, true)
            .putBoolean(Prefs.MOON_PHASE, true)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .commit()
    }

    /**
     * Where the row for [key] starts, in pixels from the left of the list.
     *
     * The whole list, laid out for real. A single row bound on its own
     * looks right whatever the list would do with it — the inset that
     * indents these is applied by the list as it places its children, and
     * a test that measured one row in isolation could not see it. Which is
     * how the first version of this passed against a menu that had not
     * changed at all.
     */
    private fun rowLeft(fragment: PreferenceFragmentCompat, key: String): Int {
        val list = fragment.listView
        list.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(9000, android.view.View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1000, 9000)
        val wanted = fragment.findPreference<Preference>(key)?.title?.toString()
        assertTrue("$key is not on this screen", wanted != null)
        for (i in 0 until list.childCount) {
            val child = list.getChildAt(i)
            val title = child.findViewById<android.widget.TextView>(android.R.id.title)
            if (title?.text?.toString() == wanted) return child.left
        }
        throw AssertionError("$key was never laid out, so nothing was measured")
    }

    private fun rootScreen(c: Robolectric.() -> Unit = {}): PreferenceFragmentCompat {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        return controller.get().supportFragmentManager.fragments.first()
            as PreferenceFragmentCompat
    }

    /** The advanced page, where everything that refines a switch now lives. */
    private fun advancedScreen(): PreferenceFragmentCompat {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val fragment = SettingsActivity.AdvancedSettingsFragment()
        controller.get().supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, fragment).commitNow()
        return fragment
    }

    /** How faded a row is drawn, 1 for an ordinary one. */
    private fun rowAlpha(fragment: PreferenceFragmentCompat, key: String): Float {
        val list = fragment.listView
        list.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(9000, android.view.View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1000, 9000)
        val wanted = fragment.findPreference<Preference>(key)?.title?.toString()
        assertTrue("$key is not on this screen", wanted != null)
        for (i in 0 until list.childCount) {
            val child = list.getChildAt(i)
            val title = child.findViewById<android.widget.TextView>(android.R.id.title)
            if (title?.text?.toString() == wanted) return child.alpha
        }
        throw AssertionError("$key was never laid out, so nothing was measured")
    }

    /**
     * A row that hangs off the switch above it starts further in than the
     * switch does.
     *
     * Not "by a particular number of pixels": what matters is that the eye
     * can see one belongs to the other, and any indent that is visible at
     * all does that. What it must not be is zero, which is what it was.
     */
    @Test
    fun `the rows under the bells start where every other row does`() {
        // On the advanced page now, with the switch they hang off two
        // screens back — and so *not* indented. An indent is a claim about
        // the row above it: "I belong to that one". With no parent on the
        // page there is nothing above to belong to, and the step pointed
        // at whatever happened to be there instead.
        val fragment = advancedScreen()
        val ordinary = rowLeft(fragment, Prefs.NUMERALS)
        for (child in listOf(
            Prefs.BELL_MARKS, Prefs.BELL_STYLE, Prefs.BELLS_BACKGROUND,
            Prefs.BELL_PRIORITY, Prefs.TEST_BELLS,
            Prefs.MOON_PHASE, Prefs.NIGHT_WINDOW
        )) {
            assertEquals(
                "$child is drawn a step in, under a row it has nothing to do with",
                ordinary, rowLeft(fragment, child)
            )
        }
    }

    /**
     * And they are faded while the bells are off, and still there.
     *
     * The rule everywhere else on these screens is to hide a row until its
     * switch is on, and it is the wrong rule across a screen boundary:
     * somebody who opens the advanced page looking for the bell style and
     * finds nothing concludes the app has lost it. Faded says the same
     * thing and answers the question — and leaves the row working, so the
     * style can be chosen before the bells are turned on.
     */
    @Test
    fun `the bells' settings are faded while the bells are off, and still there`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().putBoolean(Prefs.BELLS, false).commit()
        val off = advancedScreen()
        assertTrue(
            "the bell style vanished with the bells switched off",
            off.findPreference<Preference>(Prefs.BELL_STYLE)?.isVisible == true
        )
        assertTrue(
            "and it is still usable",
            off.findPreference<Preference>(Prefs.BELL_STYLE)?.isEnabled == true
        )
        val faded = rowAlpha(off, Prefs.BELL_STYLE)
        assertTrue("the bell style is not faded: $faded", faded < 0.9f)
        assertEquals(
            "an ordinary row was faded too",
            1f, rowAlpha(off, Prefs.NUMERALS), 0.001f
        )

        prefs.edit().putBoolean(Prefs.BELLS, true).commit()
        assertEquals(
            "the bell style stayed faded with the bells on",
            1f, rowAlpha(advancedScreen(), Prefs.BELL_STYLE), 0.001f
        )
    }

    /**
     * And an ordinary row never inherits somebody else's fading.
     *
     * The list recycles its rows: the view that carried a faded one a
     * moment ago will carry an ordinary one next. A version that only ever
     * fades and never restores leaves grey rows scattered down the page,
     * in places that have nothing to do with any switch — and every row
     * being *somewhere* correct at some point means a test that checks one
     * row at a time can miss it entirely.
     *
     * So this asks the whole page at once, with the switches off, which is
     * the arrangement that has faded rows to spread around.
     */
    @Test
    fun `only the rows waiting on a switch are faded`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.BELLS, false)
            .putBoolean(Prefs.NIGHT_DIM, false)
            .putBoolean(Prefs.ALARM_MARKERS, false)
            .commit()
        val fragment = advancedScreen()
        val waiting = setOf(
            Prefs.BELL_MARKS, Prefs.BELL_STYLE, Prefs.BELLS_BACKGROUND,
            Prefs.BELL_PRIORITY, Prefs.TEST_BELLS,
            Prefs.NIGHT_WINDOW, Prefs.MARK_COLORS
        )
        val ordinary = listOf(
            Prefs.NUMERALS, Prefs.DIAL_SHAPE, Prefs.HOURS_PRESET, Prefs.MIRROR,
            Prefs.DIAL_MARKS, Prefs.MINUTE_MARKS, Prefs.HAND_SHADOWS,
            // The moon's row waited on the solar system's switch while
            // the token it describes was the solar system's door. It is
            // not, and the row waits on nothing.
            Prefs.MOON_PHASE,
            Prefs.CALENDAR_NUMERALS, Prefs.PAST_DAYS,
            Prefs.ALARM_RAMP, Prefs.RING_TIMEOUT_MIN, Prefs.ALARM_STYLE,
            Prefs.COUNTDOWN_PERSISTENT, Prefs.GENTLE_FLASH
        )
        for (key in ordinary) {
            assertEquals(
                "$key was faded, and it waits on nothing",
                1f, rowAlpha(fragment, key), 0.001f
            )
        }
        for (key in waiting) {
            assertTrue("$key waits on a switch that is off and is not faded",
                rowAlpha(fragment, key) < 0.9f)
        }
    }

    /**
     * And the ones that govern nothing start at the left edge.
     *
     * At the edge, not merely "no further in than the bells" — which is
     * what this asked first, and which stays true when every row in the
     * list is indented by the same amount. An indent everything shares is
     * not an indent; it says nothing about which row belongs to which.
     */
    @Test
    fun `a row that answers to nobody starts at the left`() {
        val fragment = rootScreen()
        for (key in listOf(Prefs.BELLS, Prefs.THEME, Prefs.SHOW_DATE, Prefs.WEATHER)) {
            assertEquals(
                "$key is indented as though it hung off something",
                0, rowLeft(fragment, key)
            )
        }
    }

    /**
     * A row arriving with somebody else's fading on it is restored.
     *
     * The list recycles its views: the one that carried a faded row a
     * moment ago will carry an ordinary one next, still carrying the
     * fading. A version that only ever fades and never restores leaves
     * grey rows scattered down the page — and it cannot be caught by
     * looking at a laid-out list, because a list long enough to hold every
     * row at once never recycles anything. So the arriving is asked
     * directly, with a view handed over in the state recycling leaves it
     * in.
     */
    @Test
    fun `a row arriving with an old fading on it is restored`() {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().putBoolean(Prefs.BELLS, false).commit()
        val fragment = advancedScreen() as SettingsActivity.Screen
        val list = fragment.listView
        list.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(9000, android.view.View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1000, 9000)
        val ordinary = fragment.findPreference<Preference>(Prefs.NUMERALS)?.title?.toString()
        var row: android.view.View? = null
        for (i in 0 until list.childCount) {
            val child = list.getChildAt(i)
            val title = child.findViewById<android.widget.TextView>(android.R.id.title)
            if (title?.text?.toString() == ordinary) row = child
        }
        assertTrue("the row to reuse was never laid out", row != null)
        // As recycling hands it over: still wearing the last row's fading.
        row!!.alpha = 0.45f
        fragment.paintRowForTest(row)
        assertEquals(
            "an ordinary row kept the fading of whatever the view held before",
            1f, row.alpha, 0.001f
        )
    }

    /**
     * The sky's rows are where the thing they describe is.
     *
     * They were three on the dial's page, faded while the solar system's
     * switch was off: the moon complication, the comets, the signs. The
     * switch has gone with the door it was the switch of — the token on
     * the dial opens the weather now — so the moon's row waits on
     * nothing, and the two about what is drawn in the solar system are
     * on the face that has one, under its name. On the dial the heading
     * they shared is over the moon alone and says so.
     */
    @Test
    fun `the sky's rows are on the face that has what they describe`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        fun heading(screen: PreferenceFragmentCompat): String? =
            screen.findPreference<Preference>(FaceOptions.CAT_SKY)?.title?.toString()

        val dial = advancedScreen()
        assertEquals("the moon's row is faded", 1f, rowAlpha(dial, Prefs.MOON_PHASE), 0.001f)
        for (key in listOf(Prefs.COMETS, Prefs.ZODIAC, Prefs.SKY_SONG, Prefs.ORRERY)) {
            assertTrue("$key is on the dial's page", dial.findPreference<Preference>(key) == null)
        }
        assertEquals(context.getString(R.string.category_sky), heading(dial))

        prefs.edit().putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        val world = advancedScreen()
        for (key in listOf(Prefs.COMETS, Prefs.ZODIAC)) {
            assertTrue(
                "$key is not on the page of the face that draws it",
                world.findPreference<Preference>(key)?.isVisible == true
            )
            assertEquals("$key is faded", 1f, rowAlpha(world, key), 0.001f)
        }
        assertTrue(world.findPreference<Preference>(Prefs.MOON_PHASE) == null)
        assertEquals(context.getString(R.string.category_orrery), heading(world))
        // And whether it sings, and how loud, on the first of that face's
        // pages, with nothing to look for it under.
        val first = rootScreen()
        for (key in listOf(Prefs.SKY_SONG, Prefs.SKY_SONG_VOLUME)) {
            assertTrue("$key is not on the first page", first.findPreference<Preference>(key)?.isVisible == true)
            assertEquals("$key is faded", 1f, rowAlpha(first, key), 0.001f)
            assertEquals(context.getString(R.string.category_orrery), first.findPreference<Preference>(key)!!.parent!!.title.toString())
        }

        // And the faces with neither have neither, and no heading over
        // the hole.
        for (face in listOf(Face.DIGITAL, Face.SUNDIAL)) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            val other = advancedScreen()
            for (key in listOf(Prefs.MOON_PHASE, Prefs.COMETS, Prefs.ZODIAC, Prefs.SKY_SONG, FaceOptions.CAT_SKY)) {
                assertTrue("$key is on $face's page", other.findPreference<Preference>(key) == null)
            }
        }
        // The switch that used to open the sky is on no first screen.
        for (face in Face.entries) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            assertTrue(
                "the solar system's switch is on $face's first screen",
                rootScreen().findPreference<Preference>(Prefs.ORRERY) == null
            )
        }
    }

    /**
     * A row that really does hang off the one above it is still stepped in.
     *
     * The rule did not go away — it moved to where it means something.
     * Where the switch and the question it governs are on the same page and
     * next to each other, the step is what says so; where they are two
     * screens apart, the fading says it instead.
     */
    @Test
    fun `a row under a switch on its own page is still stepped in`() {
        // The shadows' surface only appears once the shadows are on, and a
        // row that is not on the page cannot be measured.
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().putBoolean(Prefs.HAND_SHADOWS, true).commit()
        val fragment = advancedScreen()
        assertTrue(
            "the shadow surface is level with the switch it hangs off",
            rowLeft(fragment, Prefs.SHADOW_SURFACE) > rowLeft(fragment, Prefs.HAND_SHADOWS)
        )
    }

    /** The other screens nest the same way. */
    @Test
    fun `the refinements under the second hand start further in`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val fragment = SettingsActivity.VeryAdvancedSettingsFragment()
        controller.get().supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, fragment).commitNow()
        val parent = rowLeft(fragment, Prefs.SECOND_HAND)
        for (child in listOf(Prefs.SECOND_MOTION, Prefs.FAST_HAND, Prefs.TICKING)) {
            assertTrue(
                "$child starts level with the hand it belongs to",
                rowLeft(fragment, child) > parent
            )
        }
    }
}
