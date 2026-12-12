package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/**
 * A month in Roman numerals is a month in Latin — see [Latin].
 *
 * Read off what the page writes as it is drawn, word by word: the
 * sundial's August, the March in which the Nones fall on the seventh, and
 * the same August in our own figures, which keeps the phone's language.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "en-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LatinMonthTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun then() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2))
    }

    @After
    fun now() {
        TimeKeeper.standingAtForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /** What the page writes, word by word, showing [month] of 2026. */
    private fun written(month: Int, roman: Boolean, name: String? = null): List<String> {
        TimeKeeper.standingAtForTest = Calendar.getInstance().apply {
            set(2026, month, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val page = CalendarPageView(context).apply {
            theme = ClockThemes.IVORY
            showsSky = true
            numeralStyle = if (roman) ClockView.NumeralStyle.ROMAN else ClockView.NumeralStyle.ARABIC
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1000, 1600)
        }
        val words = ArrayList<String>()
        val map = Bitmap.createBitmap(1000, 1600, Bitmap.Config.ARGB_8888)
        val canvas = object : Canvas(map) {
            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                words += text
                super.drawText(text, x, y, paint)
            }
        }
        page.draw(canvas)
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name 1000x1600")
        }
        return words
    }

    @Test
    fun `a month in roman numerals is named and dated in latin`() {
        val august = written(Calendar.AUGUST, roman = true, name = "month-latin-august")
        println("MEASURE the sundial's August writes: $august")
        assertTrue("the month's name: $august", "AVGVSTVS MMXXVI" in august)
        assertEquals("the days of the week", Latin.DAYS_SHORT.toSet(), august.filter { it in Latin.DAYS_SHORT }.toSet())
        assertFalse("a day of the week in English: $august", august.any { it.equals("TUE", true) || it == "T" })
        // The Kalends on the first, the Nones on the fifth, the Ides on the thirteenth.
        assertEquals("the three days of August", listOf("KAL", "NON", "ID"), august.filter { it == "KAL" || it == "NON" || it == "ID" })
        assertEquals("what the Nones are drawn beside", "V", august[august.indexOf("NON") - 1])
        assertEquals("what the Ides are drawn beside", "XIII", august[august.indexOf("ID") - 1])
        // In March they come two days later.
        val march = written(Calendar.MARCH, roman = true)
        assertEquals("the Nones of March", "VII", march[march.indexOf("NON") - 1])
        assertEquals("the Ides of March", "XV", march[march.indexOf("ID") - 1])
        assertTrue("MARTIVS MMXXVI" in march)
        // And in our own figures the page keeps the phone's language.
        val ours = written(Calendar.AUGUST, roman = false)
        assertTrue("the month in English: $ours", ours.any { it.startsWith("August") })
        assertFalse("the Kalends on a page in our figures", "KAL" in ours)
    }

    @Test
    fun `the nones and the ides fall where rome kept them`() {
        val nones = (1..12).map { Latin.nones(it) }
        assertEquals(listOf(5, 5, 7, 5, 7, 5, 7, 5, 5, 7, 5, 5), nones)
        assertEquals((1..12).map { nones[it - 1] + 8 }, (1..12).map { Latin.ides(it) })
        assertEquals("KAL", Latin.marker(2, 1))
        assertEquals(null, Latin.marker(2, 2))
    }
}
