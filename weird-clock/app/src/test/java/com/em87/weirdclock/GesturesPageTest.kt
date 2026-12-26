package com.em87.weirdclock

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.view.children
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit

/** The help for the gestures as a page: how it is come to, what is on it, and who has the clock on its stage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GesturesPageTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val outDir = File("build/screenshots").apply { mkdirs() }

    @Before
    fun frames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        SpringsForTest.fresh()
        prefs.edit().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).commit()
    }

    @After
    fun clean() {
        prefs.edit().clear().commit()
    }

    /** A frame at a time: gone through in one go it is one frame, however long. */
    private fun idle(ms: Long) = repeat((ms / 16).toInt() + 1) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }

    private fun door(a: SettingsActivity) = a.findViewById<MaterialToolbar>(R.id.toolbar).menu.findItem(R.id.action_gestures)

    private fun page(a: SettingsActivity) =
        a.supportFragmentManager.findFragmentById(R.id.settings_container) as? GesturesFragment

    private fun stage(a: SettingsActivity) = a.findViewById<GestureStage>(R.id.gesture_stage)

    /** Goes in by the bar of the settings, as somebody would. */
    private fun help(lent: Face? = null, look: (ActivityController<SettingsActivity>) -> Unit) {
        val to = Intent(context, SettingsActivity::class.java)
        lent?.let { to.putExtra(SettingsActivity.EXTRA_FACE, it.key) }
        Robolectric.buildActivity(SettingsActivity::class.java, to).setup().use { c ->
            idle(50)
            val a = c.get()
            assertTrue("no door to it", door(a).isVisible)
            a.findViewById<MaterialToolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.action_gestures, 0)
            idle(400)
            assertNotNull("it does not open", page(a))
            look(c)
        }
    }

    private fun parts(a: SettingsActivity) = a.findViewById<ChipGroup>(R.id.gesture_parts).children.map { (it as Chip).text.toString() }.toList()

    @Test
    fun `it is one tap from the settings, and back is where it was asked for`() = help { c ->
        val a = c.get()
        assertEquals(context.getString(R.string.title_gestures), a.supportActionBar?.title)
        assertFalse("a door to where one is", door(a).isVisible)
        a.onBackPressedDispatcher.onBackPressed()
        idle(100)
        assertNull(page(a))
        assertEquals(context.getString(R.string.settings_title), a.supportActionBar?.title)
        assertTrue(door(a).isVisible)
    }

    @Test
    fun `and one from any of their pages`() {
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
            val a = c.get()
            a.supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsActivity.AdvancedSettingsFragment()).addToBackStack(null).commit()
            idle(100)
            assertTrue(door(a).isVisible)
            a.findViewById<MaterialToolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.action_gestures, 0)
            idle(400)
            assertNotNull(page(a))
            a.onBackPressedDispatcher.onBackPressed()
            idle(100)
            assertTrue(a.supportFragmentManager.findFragmentById(R.id.settings_container) is SettingsActivity.AdvancedSettingsFragment)
        }
    }

    @Test
    fun `each clock has its own part first, and all of them after`() {
        val first = mapOf(
            Face.ANALOG to R.string.help_part_dial, Face.DIGITAL to R.string.help_part_digits,
            Face.SUNDIAL to R.string.help_part_sundial, Face.HEMISPHERE to R.string.help_part_world
        )
        for (face in Face.entries) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            help { c ->
                val names = parts(c.get())
                println("MEASURE ${face.key}: $names")
                assertEquals("$face", context.getString(first.getValue(face)), names.first())
                assertEquals("$face: not all of them, or one twice", GestureHelp.Part.entries.size, names.toSet().size)
                assertEquals(GestureHelp.Part.entries.size, names.size)
            }
        }
    }

    @Test
    fun `it is the help of the clock that is on the screen, lent by a widget or not`() {
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).commit()
        help(lent = Face.HEMISPHERE) { c ->
            assertEquals(context.getString(R.string.help_part_world), parts(c.get()).first())
            c.get().findViewById<ChipGroup>(R.id.gesture_parts).check(GestureHelp.Part.CARDS.ordinal + 1)
            idle(100)
            val map = stage(c.get()).thing as HelpCards
            assertEquals("the cards of another clock", Face.HEMISPHERE, map.face)
        }
    }

    @Test
    fun `what is tapped in the list is what is done on the clock, and it is done again and again`() = help { c ->
        val a = c.get()
        val stage = stage(a)
        assertTrue(stage.thing is HelpCities)
        val first = stage.playingForTest()
        assertNotNull("nothing is being shown", first)
        val list = a.findViewById<RecyclerView>(R.id.gesture_list)
        val row = list.findViewHolderForAdapterPosition(1)!!.itemView
        assertFalse(row.isSelected)
        row.performClick()
        idle(100)
        assertTrue("not marked in the list", list.findViewHolderForAdapterPosition(1)!!.itemView.isSelected)
        assertFalse("two of them marked", list.findViewHolderForAdapterPosition(0)!!.itemView.isSelected)
        val second = stage.playingForTest()!!
        assertNotSame(first, second)
        val dial = (stage.thing as HelpCities).dial
        var said = 0
        repeat(((second.lastsMs + 200) / 40).toInt()) {
            idle(40)
            if (dial.bubbleForTest().first?.contains(context.getString(R.string.help_example_dentist)) == true) said++
        }
        assertTrue("the second of the list is not the mark's name", said > 5)
        assertNotSame("it is done once and no more", second, stage.playingForTest())
        assertNotNull(stage.playingForTest())
    }

    @Test
    fun `another part is another clock, begun from its first`() = help { c ->
        val a = c.get()
        val list = a.findViewById<RecyclerView>(R.id.gesture_list)
        list.findViewHolderForAdapterPosition(2)!!.itemView.performClick()
        idle(100)
        a.findViewById<ChipGroup>(R.id.gesture_parts).check(GestureHelp.Part.SAND.ordinal + 1)
        idle(300)
        assertTrue(stage(a).thing is SandHourglassView)
        assertTrue(list.findViewHolderForAdapterPosition(0)!!.itemView.isSelected)
        assertNotNull(stage(a).playingForTest())
    }

    @Test
    fun `on its side it goes on with what was being looked at`() = help { c ->
        val a = c.get()
        a.findViewById<ChipGroup>(R.id.gesture_parts).check(GestureHelp.Part.WORLD.ordinal + 1)
        idle(100)
        a.findViewById<RecyclerView>(R.id.gesture_list).findViewHolderForAdapterPosition(1)!!.itemView.performClick()
        idle(100)
        org.robolectric.RuntimeEnvironment.setQualifiers("+land")
        // Said to have changed: by now the page under test has the new size too, and nothing would seem to have.
        val turned = a.resources
        c.configurationChange(turned.configuration, turned.displayMetrics, ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE)
        c.visible()
        idle(400)
        val b = c.get()
        assertFalse("not turned", a === b)
        assertTrue("another clock", stage(b).thing is HemisphereView)
        assertTrue("another gesture", b.findViewById<RecyclerView>(R.id.gesture_list).findViewHolderForAdapterPosition(1)!!.itemView.isSelected)
        assertEquals(context.getString(R.string.title_gestures), b.supportActionBar?.title)
        assertFalse(door(b).isVisible)
        val glass = b.resources.displayMetrics
        val words = b.findViewById<View>(R.id.gesture_list)
        println("MEASURE on its side: a glass of ${glass.widthPixels} by ${glass.heightPixels}, the clock ${stage(b).width} by ${stage(b).height}, the words ${words.width} by ${words.height}")
        val on = IntArray(2)
        words.getLocationInWindow(on)
        val (left, _) = on
        stage(b).getLocationInWindow(on)
        assertTrue("the words are not beside the clock", left >= on[0] + stage(b).width)
        assertTrue("no room for the clock on its side", stage(b).height > 0.5f * glass.heightPixels)
        assertTrue("no room for the words", words.width > 0.3f * glass.widthPixels)
    }

    @Test
    fun `a hand on the stage has it, and it is shown again when the hand has gone`() = help { c ->
        val stage = stage(c.get())
        val dial = (stage.thing as HelpCities).dial
        idle(900)
        assertTrue("no finger on it yet", stage.fingerDownForTest())
        val down = SystemClock.uptimeMillis()
        fun hand(action: Int, x: Float, y: Float) = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).also {
            it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            stage.dispatchTouchEvent(it)
            it.recycle()
        }
        val at = dial.spotOfNumeral(3)
        val said = ArrayList<Set<Int>>()
        dial.onSelectedHoursChanged = { said.add(it) }
        hand(MotionEvent.ACTION_DOWN, at.x, at.y)
        assertNull("two fingers on it", stage.playingForTest())
        assertFalse(stage.fingerDownForTest())
        assertTrue("a hand is not felt", dial.isHapticFeedbackEnabled)
        idle(60)
        hand(MotionEvent.ACTION_UP, at.x, at.y)
        idle(500)
        assertEquals("the clock does not answer the hand", listOf(setOf(3)), said)
        assertNull("it is taken from the hand at once", stage.playingForTest())
        idle(7000)
        assertNotNull("it is never shown again", stage.playingForTest())
        assertFalse("a finger that is drawn is felt", dial.isHapticFeedbackEnabled)
        assertEquals("the clock is not put back", emptySet<Int>(), dial.selectedHoursForTest())
    }

    @Test
    fun `nothing goes on by itself behind another screen`() = help { c ->
        val stage = stage(c.get())
        idle(900)
        assertNotNull(stage.playingForTest())
        c.pause().stop()
        stage.dispatchWindowVisibilityChanged(View.GONE)
        assertNull("a finger goes on with nobody looking", stage.playingForTest())
        idle(8000)
        assertNull(stage.playingForTest())
        c.restart().start().resume()
        stage.dispatchWindowVisibilityChanged(View.VISIBLE)
        idle(100)
        assertNotNull("it does not go on when it is looked at", stage.playingForTest())
    }

    /** Each part of it as it is on a phone, for the eye; and that every word of it can be read to its end. */
    private fun pictures(name: String) = help { c ->
        val a = c.get()
        val whole = a.window.decorView
        val picture = Bitmap.createBitmap(whole.width, whole.height, Bitmap.Config.ARGB_8888)
        for (part in GestureHelp.Part.entries) {
            a.findViewById<ChipGroup>(R.id.gesture_parts).check(part.ordinal + 1)
            idle(1500)
            picture.eraseColor(0)
            whole.draw(Canvas(picture))
            File(outDir, "gestures-page-$name-${part.name.lowercase()}.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val list = a.findViewById<RecyclerView>(R.id.gesture_list)
            for (row in list.children) for (words in arrayOf(R.id.gesture_name, R.id.gesture_words)) {
                val line = row.findViewById<TextView>(words).layout ?: continue
                for (i in 0 until line.lineCount) assertEquals("$part: cut short: ${line.text}", 0, line.getEllipsisCount(i))
            }
            assertTrue("$part: the clock has ${stage(a).height} of ${whole.height}", stage(a).height > 0.3f * whole.height)
        }
    }

    @Test
    @Config(qualifiers = "es-w411dp-h891dp-xhdpi")
    fun `as it is seen`() = pictures("day")

    @Test
    @Config(qualifiers = "es-w411dp-h891dp-night-xhdpi")
    fun `as it is seen by night`() = pictures("night")

    @Test
    @Config(qualifiers = "es-w891dp-h411dp-land-night-xhdpi")
    fun `as it is seen on its side`() = pictures("side")

    @Test
    fun `it leaves nothing written down but what the clock had`() {
        prefs.edit().putString(Prefs.FACE, Face.DIGITAL.key).commit()
        val before = prefs.all.toMap()
        for (part in GestureHelp.Part.entries) help { c ->
            c.get().findViewById<ChipGroup>(R.id.gesture_parts).check(part.ordinal + 1)
            idle(3000)
            assertSame(part, GestureHelp.Part.entries[c.get().findViewById<ChipGroup>(R.id.gesture_parts).checkedChipId - 1])
        }
        assertEquals("the help writes in the clock's settings", before, prefs.all.filterKeys { it in before })
        println("MEASURE written besides: ${prefs.all.keys - before.keys}")
    }
}
