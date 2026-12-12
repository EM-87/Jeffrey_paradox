package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Nothing cut into the plate but its hours and its motto.
 *
 * Asked for from a phone: take the date and the latitude off the
 * sundial. Read off what the plate writes as it is drawn — every word
 * put down on the canvas, straight or round the rim — on a ground dial
 * and a wall dial, with the date switch on as it could be left.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BarePlateTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /** What a plate writes, word by word, as it is drawn. */
    private fun written(kind: Sundial.Kind): List<String> {
        val dial = SundialView(context).apply {
            theme = ClockThemes.IVORY
            this.kind = kind
            latitude = 40.4
            longitude = -3.7
            motto = true
            atMs = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.JUNE, 21, 16, 0, 0)
            }.timeInMillis
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1000, 1000)
        }
        val words = ArrayList<String>()
        val canvas = object : Canvas(Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)) {
            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                words += text
                super.drawText(text, x, y, paint)
            }

            override fun drawTextOnPath(text: String, path: Path, hOffset: Float, vOffset: Float, paint: Paint) {
                words += text
                super.drawTextOnPath(text, path, hOffset, vOffset, paint)
            }
        }
        dial.draw(canvas)
        return words
    }

    @Test
    fun `the plate carries neither the date nor the latitude`() {
        for (kind in listOf(Sundial.Kind.HORIZONTAL, Sundial.Kind.VERTICAL)) {
            val words = written(kind)
            println("MEASURE what a ${kind.name.lowercase()} plate writes: $words")
            assertFalse("${kind.name}: the latitude is cut into the plate: $words", words.any { it.contains("°") })
            assertFalse("${kind.name}: a date is cut into the plate: $words", words.any { it.contains("·") || it.contains("/") })
            assertTrue("${kind.name}: the motto went with them: $words", words.any { it.length > 12 })
        }
    }
}
