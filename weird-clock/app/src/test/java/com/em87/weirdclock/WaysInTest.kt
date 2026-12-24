package com.em87.weirdclock

import android.content.Intent
import android.view.View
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * The ways into the clock from outside it, and what a visit through one of
 * them changes: which is what is looked at, and nothing else.
 *
 * "Si el reloj está configurado en analógico por ejemplo, y trato de entrar
 * por widget se bugea y si lo intentas dos veces se reinicia la aplicación.
 * … Los widgets deben servir para acceder fácilmente a su card, pero no
 * podemos hacer que suenen cornetas porque el último widget que tocaste fue
 * el reloj solar."
 *
 * Followed on a phone as it was reported — in by the dial's widget, to the
 * settings, a face and back, home from the settings, and in by the globe's
 * — the second widget opened the settings. What it asks for never arrived:
 * Android takes a request for a clock that is already open as one for
 * whatever is over it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WaysInTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private fun settled(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
    }

    @Before
    fun clean() = settled(Face.ANALOG)

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(seconds: Long = 1) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    /** To the clock there is, closing what is over it; and by the icon's own request, or the two would be two clocks. */
    private fun assertIsTheDoor(what: String, asked: Intent) {
        val closing = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals("$what leaves what is over the clock where it is", closing, asked.flags and closing)
        val icon = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)
        assertTrue("$what opens another clock than the icon does: $asked", icon.filterEquals(asked))
    }

    /** What pressing [view], or the first thing in it that can be pressed, starts. */
    private fun pressed(view: View): Intent {
        shadowOf(context as android.app.Application).clearNextStartedActivities()
        fun press(v: View): Boolean {
            if (v.visibility == View.VISIBLE && v.hasOnClickListeners() && v.performClick() &&
                shadowOf(context as android.app.Application).peekNextStartedActivity() != null
            ) return true
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) if (press(v.getChildAt(i))) return true
            return false
        }
        assertTrue("nothing to press", press(view))
        return shadowOf(context as android.app.Application).nextStartedActivity
    }

    @Test
    fun `every clock's widget is the one door, with what it asks for`() {
        for (kind in listOf(WidgetKind.FOLLOWING, WidgetKind.DIAL, WidgetKind.DIGITS, WidgetKind.SUNDIAL, WidgetKind.GLOBE)) {
            val views = ClockWidgetProvider.viewsForTest(context, 7, kind.pinned)
            val asked = pressed(views.apply(context, android.widget.FrameLayout(context)))
            assertIsTheDoor("the $kind widget", asked)
            assertEquals("the $kind widget's face", kind.pinned?.key, asked.getStringExtra(MainActivity.EXTRA_SHOW_FACE))
            assertTrue(asked.getBooleanExtra(MainActivity.EXTRA_OPEN_CLOCK, false))
        }
    }

    /**
     * And so is everything else. Read in the source: each of these ways in
     * was written on its own, a widget, a tile, a notice, the next alarm at
     * the top of the phone, and the next one will be too.
     */
    @Test
    fun `nothing asks for the clock but by the one door`() {
        val sources = File("src/main/java/com/em87/weirdclock").listFiles { f -> f.name.endsWith(".kt") }.orEmpty()
        assertTrue("the sources are not where they were", sources.size > 100)
        val plain = Regex("""Intent\(\s*(this|context|app|activity)\s*,\s*MainActivity::class\.java""")
        // The bedside clock's opens a clock of its own on purpose, by itself over the lock.
        val others = sources.filter { it.name != "Nightstand.kt" && plain.containsMatchIn(it.readText()) }.map { it.name }
        assertEquals("a way in that is not MainActivity.door", emptyList<String>(), others)
        assertTrue("nobody uses it", sources.count { "MainActivity.door(" in it.readText() } > 8)
        assertIsTheDoor("the door", MainActivity.door(context))
    }

    /**
     * Asked by the phone under a number each, and two ways in with one
     * number are one: the second is what both open. Nor the number each had
     * before there was a door, which the phone still has the old request
     * under.
     */
    @Test
    fun `each way in keeps to a number of its own`() {
        val sources = File("src/main/java/com/em87/weirdclock").listFiles { f -> f.name.endsWith(".kt") }.orEmpty()
        val numbers = HashMap<Int, String>()
        val door = Regex("""PendingIntent\.getActivity\(\s*\w+,\s*(\d+),\s*MainActivity\.door""")
        for (file in sources) for (found in door.findAll(file.readText())) {
            val n = found.groupValues[1].toInt()
            assertEquals("the number $n is ${file.name}'s and", null, numbers.put(n, file.name))
        }
        println("MEASURE the ways in with a number written out: $numbers")
        assertTrue("$numbers", numbers.size >= 5)
        val before = listOf(0, 1, 2, 3, 4, 5, 6, 7, 101, 103)
        assertEquals("a request the phone still has the old one under", emptySet<Int>(), numbers.keys.intersect(before.toSet()))
        // The clocks' own are ten, for the one that follows, and eleven on for each face.
        assertEquals(emptySet<Int>(), numbers.keys.intersect((10..11 + Face.entries.size).toSet()))
    }

    /**
     * A world lent to a phone that keeps a dial is built once. It is always
     * at night and the dial goes by the phone, and what the screen found
     * out as it was made — that it had been made for the wrong one — the
     * screen before it knew already.
     */
    @Test
    fun `a face lent to a clock that is open is built once, whatever its night`() {
        for ((stored, lent) in listOf(Face.ANALOG to Face.HEMISPHERE, Face.HEMISPHERE to Face.ANALOG, Face.ANALOG to Face.SUNDIAL)) {
            settled(stored)
            val request = MainActivity.door(context)
            Robolectric.buildActivity(MainActivity::class.java, request).use { c ->
                c.setup()
                idle()
                c.pause().stop()
                c.restart().start()
                request.putExtra(MainActivity.EXTRA_SHOW_FACE, lent.key).putExtra(MainActivity.EXTRA_OPEN_CLOCK, true)
                c.newIntent(request)
                c.resume()
                idle()
                val app = c.get()
                assertEquals(lent, app.faceForTest())
                assertEquals("made for the night or the day", lent.alwaysNight, app.attachedAtNightForTest())
                assertTrue(
                    "$lent lent to $stored was built again after it was built: ${MainActivity.lastRecreateReason}",
                    MainActivity.lastRecreateReason!!.startsWith("borrowed")
                )
                // And what is kept is what was kept.
                assertEquals("the widget set the clock", stored, Face.of(prefs))
            }
        }
    }

    /** "No podemos hacer que suenen cornetas porque el último widget que tocaste fue el reloj solar." */
    @Test
    fun `the bells of a visit are the clock's own`() {
        settled(Face.ANALOG)
        prefs.edit().putBoolean(Prefs.BELLS, true).commit()
        val own = Bells.peal(Prefs.bellStyle(prefs, Face.ANALOG), 12, 0, Bells.MARKS_HOUR)!!
        val horn = Bells.peal(Prefs.bellStyle(prefs, Face.SUNDIAL), 12, 0, Bells.MARKS_HOUR)!!
        assertFalse("the two sound the same here, and this says nothing", own == horn)
        val visit = MainActivity.door(context).putExtra(MainActivity.EXTRA_SHOW_FACE, Face.SUNDIAL.key)
        Robolectric.buildActivity(MainActivity::class.java, visit).use { c ->
            c.setup()
            idle()
            assertEquals(Face.SUNDIAL, c.get().faceForTest())
            c.get().chimeAt(12, 0)
            assertEquals("the sundial somebody looked in on blows its horn at noon", own, c.get().lastPeal)
        }
        // A sundial that is the phone's own does blow it.
        settled(Face.SUNDIAL)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().chimeAt(12, 0)
            assertEquals(horn, c.get().lastPeal)
            assertNotNull(c.get().lastPeal)
        }
    }
}
