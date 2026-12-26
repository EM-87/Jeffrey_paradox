package com.em87.weirdclock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Everything written on the cards, the sheets, the banners and the ringing
 * screen, measured to see whether it fits where it is.
 *
 * [RowFitTest] asks it of the settings, and nothing asked it of the rest:
 * the button that adds an hour to an alarm said «Añad / ir» in its little
 * circle for five months, because in English it is a plus; and a card with
 * no name on it cut short when it was going to ring, because "add a label"
 * took the line first.
 *
 * A word is cut when a line of it was given an ellipsis, when it is taller
 * or wider than its box, or when it is broken in the middle.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WordsFitTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val seen = LinkedHashSet<String>()
    private var looked = 0

    @After
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        RuntimeEnvironment.setFontScale(1f)
    }

    private fun idle(ms: Long = 800) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** What is wrong with how [text] is written, or null. */
    private fun cut(text: TextView): String? {
        if (text.text.isEmpty() || text is EditText) return null
        val lines = text.layout ?: return null
        looked++
        val wide = text.width - text.compoundPaddingLeft - text.compoundPaddingRight
        val tall = text.height - text.compoundPaddingTop - text.compoundPaddingBottom
        for (i in 0 until lines.lineCount) {
            if (lines.getEllipsisCount(i) > 0) return "loses ${lines.getEllipsisCount(i)} letters"
            if (lines.getLineWidth(i) > wide + 1) return "is ${lines.getLineWidth(i).toInt()} wide in $wide"
            val end = lines.getLineEnd(i)
            if (end in 1 until text.text.length && text.text[end - 1].isLetterOrDigit() && text.text[end].isLetterOrDigit()) {
                return "is broken in the middle of a word"
            }
        }
        return if (lines.height > tall + 1) "is ${lines.height} tall in $tall" else null
    }

    private fun look(view: View?, where: String) {
        if (view is TextView && view.isShown) cut(view)?.let { seen += "$where: «${view.text}» $it" }
        if (view is ViewGroup) for (i in 0 until view.childCount) look(view.getChildAt(i), where)
    }

    private fun screen(app: Activity, where: String) = look(app.window.decorView, where)

    /** The app on [face], with an alarm of every kind there is a line for on a card, arranged by hand or not. */
    private fun app(face: Face, byHand: Boolean = false, look: (MainActivity) -> Unit) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key).commit()
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(Alarm(id = 1, hour = 7, minute = 10, enabled = true, sound = Prefs.ALARM_SOUND_BELLS))
            add(Alarm(id = 2, hour = 8, minute = 20, enabled = true, sound = Prefs.ALARM_SOUND_BELLS, label = "Gimnasio").also {
                it.extraTimes.addAll(listOf(12 * 60 + 45, 18 * 60 + 5))
                it.durationMinutes = 90
            })
            add(Alarm(id = 3, hour = 9, minute = 0, enabled = true, sound = Prefs.ALARM_SOUND_BELLS).also {
                it.daysMask = 0x7f
                it.skippedOccurrence = AlarmScheduler.nextOccurrence(it, System.currentTimeMillis())
            })
            if (byHand) AlarmOrder.renumber(this)
        }
        AlarmStore.save(context)
        Robolectric.buildActivity(MainActivity::class.java).use {
            it.setup()
            idle()
            look(it.get())
        }
    }

    private fun sheets(app: MainActivity, face: Face) {
        app.showReminderSheetForTest(2026, 12, 28)
        idle()
        look(app.openSheetForTest()?.window?.decorView, "$face, a reminder's sheet")
        app.openSheetForTest()?.dismiss()
        idle()
        if (!face.setsTimes) return
        app.showAlarmSheetForTest(AlarmStore.all(context).first { it.id == 2 })
        idle()
        look(app.openSheetForTest()?.window?.decorView, "$face, an alarm's sheet")
        app.openSheetForTest()!!.findViewById<View>(R.id.sheet_row_duration)!!.performClick()
        idle()
        screen(app, "$face, how long it lasts")
    }

    /** Every screen with something written on it, on a phone of [qualifiers] whose letters are [scale] times their size. */
    private fun everything(qualifiers: String, scale: Float = 1f) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(scale)
        for (face in listOf(Face.ANALOG, Face.DIGITAL, Face.SUNDIAL)) app(face) { app ->
            for (card in Card.entries) if (Cards.positionOf(card.page, face) >= 0) {
                app.showCardForTest(card)
                idle()
                screen(app, "$face, $card")
            }
            sheets(app, face)
        }
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) app(face, byHand = true) { app ->
            app.showCardForTest(Card.ALARM)
            idle()
            screen(app, "$face, arranged by hand")
            app.windNewAlarmForTest(7, 30)
            idle()
            screen(app, "$face, an hour being set")
        }
        for (mission in listOf(null, Mission.MATHS, Mission.SHAKE)) for (timer in listOf(false, true)) {
            val ringing = Intent(context, AlarmRingActivity::class.java)
                .putExtra(AlarmScheduler.EXTRA_LABEL, "Gimnasio").putExtra(AlarmScheduler.EXTRA_SNOOZE, 5)
                .putExtra(AlarmScheduler.EXTRA_FROM_TIMER, timer).putExtra(AlarmScheduler.EXTRA_MISSION, mission)
            Robolectric.buildActivity(AlarmRingActivity::class.java, ringing).use {
                it.setup()
                idle()
                screen(it.get(), "ringing, mission $mission, timer $timer")
            }
        }
        assertTrue("only $looked texts were looked at", looked > 150)
        assertEquals("cut short:\n" + seen.joinToString("\n") + "\n", 0, seen.size)
    }

    @Test
    fun `everything written fits on his phone`() = everything("es-w411dp-h891dp-xxhdpi")

    @Test
    fun `everything written fits on a narrow phone`() = everything("es-w360dp-h740dp-xxhdpi")

    @Test
    fun `everything written fits in English`() = everything("en-w360dp-h740dp-xxhdpi")

    @Test
    fun `everything written fits in letters a third larger`() = everything("es-w411dp-h891dp-xxhdpi", 1.3f)

    @Test
    fun `everything written fits with the phone on its side`() = everything("es-w740dp-h360dp-land-xxhdpi")

    // ------------------------------------------------- the button for another hour

    @Test
    fun `the button for another hour is a plus in both languages and says what it is`() {
        for ((language, said) in listOf("es" to "Añadir otra hora", "en" to "Add another time")) {
            RuntimeEnvironment.setQualifiers("$language-w411dp-h891dp-xxhdpi")
            app(Face.ANALOG) { app ->
                app.showAlarmSheetForTest(AlarmStore.all(context).first { it.id == 1 })
                idle()
                val add = app.openSheetForTest()!!.findViewById<Button>(R.id.sheet_add_time)!!
                assertEquals("+", add.text.toString())
                assertEquals(said, add.contentDescription?.toString())
            }
        }
    }

    // ------------------------------------------------- an alarm's name and when it rings

    private fun line(name: String?, next: String?, dp: Int): Pair<View, List<Rect?>> {
        val line = android.view.LayoutInflater.from(android.view.ContextThemeWrapper(context, R.style.Theme_WeirdClock))
            .inflate(R.layout.item_alarm, null).findViewById<ViewGroup>(R.id.alarm_name_line)
        for ((id, text) in listOf(R.id.alarm_name to name, R.id.alarm_next to next)) line.findViewById<TextView>(id).let {
            it.text = text.orEmpty()
            it.visibility = if (text == null) View.GONE else View.VISIBLE
        }
        val wide = (dp * context.resources.displayMetrics.density).toInt()
        line.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        line.layout(0, 0, line.measuredWidth, line.measuredHeight)
        return line to listOf(R.id.alarm_name, R.id.alarm_next).map { id ->
            line.findViewById<View>(id).takeIf { it.visibility == View.VISIBLE }?.let { Rect(it.left, it.top, it.right, it.bottom) }
        }
    }

    @Test
    fun `when it rings is beside the name where both fit, on one line of writing`() {
        val (line, at) = line("Gimnasio", "dentro de 6 h 7 min", 220)
        val (name, next) = at.map { it!! }
        assertEquals("not at the start", 0, name.left)
        assertEquals("no gap", 6 * context.resources.displayMetrics.density, (next.left - name.right).toFloat(), 1f)
        assertEquals(
            "not on the same line of writing",
            name.top + line.findViewById<View>(R.id.alarm_name).baseline, next.top + line.findViewById<View>(R.id.alarm_next).baseline
        )
        assertTrue("taller than its writing", line.height <= maxOf(name.height(), next.height()) + 3)
    }

    @Test
    fun `and under it where they do not, with neither of them cut`() {
        val (line, at) = line("Añadir etiqueta…", "dentro de 6 h 7 min", 160)
        val (name, next) = at.map { it!! }
        assertEquals(0, name.left)
        assertEquals(0, next.left)
        assertTrue("one over the other", next.top >= name.bottom)
        assertEquals(line.height, next.bottom)
        for (id in listOf(R.id.alarm_name, R.id.alarm_next)) assertEquals(null, cut(line.findViewById(id)))
    }

    @Test
    fun `a name longer than the card gives way and when it rings does not`() {
        val (line, at) = line("Clase de inglés con la profesora nueva del instituto", "dentro de 6 h 7 min", 200)
        assertTrue(at[1]!!.top >= at[0]!!.bottom)
        assertTrue("the name is not cut", cut(line.findViewById(R.id.alarm_name))!!.startsWith("loses"))
        assertEquals(null, cut(line.findViewById(R.id.alarm_next)))
    }

    @Test
    fun `either of them alone has the line to itself`() {
        val (_, off) = line("Gimnasio", null, 200)
        assertEquals(0, off[0]!!.left)
        val (_, unnamed) = line(null, "dentro de 6 h 7 min", 200)
        assertEquals("a gap where the name is not", 0, unnamed[1]!!.left)
    }

    /** Standing down a morning says two of them, and it is longer than any card: two lines of it, whole. */
    @Test
    fun `a morning stood down is said whole`() {
        val (line, at) = line("Añadir etiqueta…", "Se salta mañana 07:00 · luego miércoles 07:00", 180)
        assertTrue(at[1]!!.top >= at[0]!!.bottom)
        assertEquals(null, cut(line.findViewById(R.id.alarm_next)))
        assertEquals(2, line.findViewById<TextView>(R.id.alarm_next).lineCount)
    }
}
