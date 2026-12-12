package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app with a shadow on it.
 *
 * The face axis was built for exactly this: a third clock that keeps some
 * cards, loses others, and answers a different set of questions. What is
 * worth checking is the structural half — that what it has not got is
 * gone *and* unreachable, and that what it has kept is genuinely there —
 * because that is the half a screenshot cannot show.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class SundialFaceTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs: android.content.SharedPreferences
        get() = PreferenceManager.getDefaultSharedPreferences(context)

    private fun settled(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
    }

    /**
     * A shadow cannot wake you and has nothing to start or stop.
     *
     * Three cards go and each one goes for a reason about the object
     * rather than about the app: an alarm needs something that rings at a
     * time you are not looking, and a stopwatch and a countdown need a
     * moving part. What is left is the dial, the sand and the calendar —
     * which are exactly the two things a sundial cannot do and would have
     * had on the same table.
     */
    @Test
    fun `there is no alarm and no chronograph on a sundial`() {
        settled(Face.SUNDIAL)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            assertEquals(Face.SUNDIAL, app.faceForTest())
            for (card in listOf(Card.ALARM, Card.STOPWATCH, Card.REVERSE)) {
                app.goToForTest(card)
                assertFalse("$card is on screen", app.cardShowingForTest(card))
            }
            // And the two it keeps are reachable.
            app.goToForTest(Card.HOURGLASS)
            assertTrue("the sand went with the alarm", app.cardShowingForTest(Card.HOURGLASS))
            app.goToForTest(Card.CALENDAR)
            assertTrue("the calendar went too", app.cardShowingForTest(Card.CALENDAR))
        }
    }

    /** And the clock card is a plate with a shadow on it, not a dial. */
    @Test
    fun `the clock card is the shadow`() {
        settled(Face.SUNDIAL)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            assertNotNull("there is no sundial on the sundial face", app.sundialForTest())
            assertNull("the digits came along", app.digitalForTest())
            assertFalse("the dial is still in the card", app.dialIsInTheCardForTest())
        }
        settled(Face.ANALOG)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertNull("a sundial turned up on the dial", c.get().sundialForTest())
        }
    }

    /**
     * The latitude reaches the dial, from the slider when it is set by
     * hand.
     *
     * The one number the instrument cannot do without — it is the angle
     * the style stands at and it is inside every hour line — and the one
     * a face that only worked with a location fix would not have indoors.
     */
    @Test
    fun `the latitude set by hand is the one the dial uses`() {
        settled(Face.SUNDIAL)
        prefs.edit()
            .putBoolean(Prefs.SUNDIAL_LATITUDE_FIXED, true)
            .putInt(Prefs.SUNDIAL_LATITUDE, 57)
            .putString(Prefs.SUNDIAL_KIND, Sundial.Kind.VERTICAL.key)
            .putString(Prefs.SUNDIAL_PLATE, Sundial.Plate.OCTAGON.key)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val dial = c.get().sundialForTest()!!
            assertEquals(57.0, dial.latitude, 0.0001)
            assertEquals(Sundial.Kind.VERTICAL, dial.kind)
            assertEquals(Sundial.Plate.OCTAGON, dial.plate)
        }
    }

    /**
     * The rows about a thing that rings are gone with the thing that
     * rings.
     *
     * Not "analogue only" and not "digital only": these are rows about a
     * card this face has not got, which is a third reason for a row to be
     * missing and needed a rule of its own.
     */
    @Test
    fun `a face with no alarm has no rows about one`() {
        for (key in listOf(
            Prefs.ALARM_RAMP, Prefs.RING_TIMEOUT_MIN,
            Prefs.GENTLE_FLASH, Prefs.BELL_PRIORITY
        )) {
            assertFalse(
                "$key is on a clock that cannot wake anybody",
                FaceOptions.shows(Face.SUNDIAL, key)
            )
            assertTrue("$key vanished from the dial", FaceOptions.shows(Face.ANALOG, key))
            assertTrue("$key vanished from the digits", FaceOptions.shows(Face.DIGITAL, key))
        }
        // What happens when the sand runs out was in that list, and it is
        // not a row about an alarm: it is a row about the sand, which this
        // face has. Hidden, the glass went on ringing until it was stopped
        // — that is what the setting does when nobody has touched it — on
        // the one face with no way to say otherwise. See [SundialMenuTest].
        for (face in Face.entries) {
            assertTrue(
                "the sand's row is missing on $face",
                FaceOptions.shows(face, Prefs.COUNTDOWN_PERSISTENT)
            )
        }
    }

    /** And the sundial's own rows are on nobody else's screens. */
    @Test
    fun `the plate's rows belong to the plate`() {
        for (key in listOf(
            Prefs.SUNDIAL_KIND, Prefs.SUNDIAL_PLATE, Prefs.SUNDIAL_LATITUDE,
            Prefs.SUNDIAL_LATITUDE_FIXED, Prefs.SUNDIAL_COMPASS,
            Prefs.SUNDIAL_MOTTO, Prefs.SUNDIAL_HALVES, Prefs.SUNDIAL_ROMAN
        )) {
            assertTrue(key, FaceOptions.shows(Face.SUNDIAL, key))
            assertFalse("$key is on a dial", FaceOptions.shows(Face.ANALOG, key))
            assertFalse("$key is on a screenful of digits", FaceOptions.shows(Face.DIGITAL, key))
        }
        // And the digits' rows are not on the plate, which is the check
        // that adding a third face did not quietly widen the second.
        for (key in listOf(Prefs.DIGIT_STYLE, Prefs.BLINK_COLON, Prefs.BEDSIDE_DATE)) {
            assertFalse("$key is on a sundial", FaceOptions.shows(Face.SUNDIAL, key))
        }
    }

    /**
     * The pedestal is bare unless its owner asks for the two brass
     * instruments: on a phone that has never been asked, there are none,
     * and the switch that would put them there starts off.
     */
    @Test
    fun `the weather glass and the thermometer are not there unless asked for`() {
        settled(Face.SUNDIAL)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertFalse("the two instruments came with the plate", c.get().sundialForTest()!!.instruments)
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(Prefs.SUNDIAL_GLASS, true).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertTrue("asked for, the two instruments are not there", c.get().sundialForTest()!!.instruments)
        }
        // And the row says the same as the plate does: the switch's own
        // starting place, as the settings page has it written down.
        val page = context.resources.getXml(R.xml.advanced_preferences)
        var starts: String? = null
        while (page.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (page.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) continue
            if (page.getAttributeValue("http://schemas.android.com/apk/res/android", "key") != Prefs.SUNDIAL_GLASS) continue
            starts = page.getAttributeValue("http://schemas.android.com/apk/res/android", "defaultValue")
        }
        assertEquals("the switch for the two instruments starts on", "false", starts)
    }

    /**
     * Why they were still there on a phone that never asked for them.
     *
     * A switch on a settings screen writes down where it starts the first
     * time the screen is opened, as if it had been answered — so every
     * phone that opened the second screen while the instruments started
     * on had them written down as wanted. Measured here: a phone that has
     * never been asked, the screen opened once, and the switch is in the
     * phone's settings without anybody having touched it.
     *
     * So the answer written down is put back to where the switch starts
     * now, once, on every phone; and from then on an answer given is kept.
     */
    @Test
    fun `an answer the settings wrote down by themselves is taken back once, and a real one kept`() {
        settled(Face.SUNDIAL)
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        assertFalse(prefs.contains(Prefs.SUNDIAL_GLASS))
        Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            c.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsActivity.AdvancedSettingsFragment()).commitNow()
        }
        assertTrue("opening the screen did not write the switch down", prefs.contains(Prefs.SUNDIAL_GLASS))
        // A phone from before, then: the screen wrote down that they start on.
        settled(Face.SUNDIAL)
        prefs.edit().putBoolean(Prefs.SUNDIAL_GLASS, true).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertFalse("the instruments the screen wrote down are still on the pedestal", c.get().sundialForTest()!!.instruments)
        }
        // And asked for after that, they stay asked for.
        prefs.edit().putBoolean(Prefs.SUNDIAL_GLASS, true).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertTrue("asked for again, the instruments were taken away again", c.get().sundialForTest()!!.instruments)
        }
    }
}
