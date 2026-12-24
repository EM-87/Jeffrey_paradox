package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The last night of a year on the dial: the hours that are grapes, the
 * ball down the hands and what is said of it — see [NewYear].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewYearDialTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 560
    private val zone = TimeZone.getDefault()
    private val midnight = GregorianCalendar(zone).run { clear(); set(2027, Calendar.JANUARY, 1); timeInMillis }

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    @After
    fun time() {
        TimeKeeper.standingAtForTest = null
    }

    private fun at(h: Int, m: Int, s: Int = 0, ms: Int = 0): Long =
        ((h * 60L + m) * 60 + s) * 1000 + ms - if (h >= 12) 86_400_000L else 0L

    private fun dial(since: Long, keeps: Boolean = true, dress: ClockView.() -> Unit = {}): ClockView {
        TimeKeeper.standingAtForTest = midnight + since
        return ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            shakeDropEnabled = false
            showDigitalReadout = false
            newYear = keeps
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
        }
    }

    private fun shot(view: View): Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(0xFF101014.toInt())
        view.draw(Canvas(it))
    }

    @Test
    fun `a sheet of it to look at`() {
        val shots = listOf(
            dial(at(23, 52, 30)) { showDate = true; showMoonPhase = true },
            dial(at(23, 59, 38)) { showDate = true; showMoonPhase = true },
            dial(at(23, 59, 50)) { showMoonPhase = true },
            dial(PuertaDelSol.strokeMs(5) + 90) { showMoonPhase = true },
            dial(at(0, 0, 41)) { showDate = true; showMoonPhase = true },
            dial(at(23, 59, 50)) { theme = ClockThemes.dim(ClockThemes.MIDNIGHT) },
            dial(at(23, 59, 50)) { theme = ClockThemes.DAYLIGHT; showDate = true },
            dial(at(0, 3, 0)) { theme = ClockThemes.IVORY; showDate = true; numeralStyle = ClockView.NumeralStyle.ROMAN },
            dial(at(23, 56, 30)) { hoursOnDial = 24; theme = ClockThemes.SUNSET },
            dial(at(23, 59, 40)) { dialShape = ClockView.DialShape.SQUARE; theme = ClockThemes.NEON },
            dial(at(0, 0, 20)) { mirrored = true; theme = ClockThemes.TERMINAL },
            dial(at(23, 55, 20)) { theme = ClockThemes.dim(ClockThemes.DAYLIGHT); showMoonPhase = true }
        )
        val across = 4
        val sheet = Bitmap.createBitmap(side * across, side * (shots.size / across), Bitmap.Config.ARGB_8888)
        val on = Canvas(sheet)
        for ((i, view) in shots.withIndex()) {
            TimeKeeper.standingAtForTest = midnight + when (i) {
                0 -> at(23, 52, 30); 1 -> at(23, 59, 38); 2 -> at(23, 59, 50); 3 -> PuertaDelSol.strokeMs(5) + 90
                4 -> at(0, 0, 41); 5 -> at(23, 59, 50); 6 -> at(23, 59, 50); 7 -> at(0, 3, 0)
                8 -> at(23, 56, 30); 9 -> at(23, 59, 40); 10 -> at(0, 0, 20); else -> at(23, 55, 20)
            }
            on.drawBitmap(shot(view), (i % across * side).toFloat(), (i / across * side).toFloat(), null)
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "nochevieja-esferas.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // And as big as it is on a phone.
        val near = Bitmap.createBitmap(900, 560, Bitmap.Config.ARGB_8888)
        val close = Canvas(near)
        val art = NewYearArt()
        close.drawColor(ClockThemes.MIDNIGHT.face)
        close.drawRect(450f, 0f, 900f, 560f, android.graphics.Paint().apply { color = Color.WHITE })
        for (x in listOf(110f, 560f)) {
            art.grape(close, x, 110f, 46f, 0f, 1f, false)
            art.grape(close, x + 220f, 110f, 46f, 150f, 1f, false)
            art.grape(close, x + 50f, 340f, 120f, 40f, 1f, false)
            art.ball(close, x + 260f, 300f, 60f, 1f, false)
            art.grape(close, x + 260f, 460f, 46f, 0f, 0.35f, false)
        }
        File(dir, "nochevieja-uvas.png").outputStream().use { near.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
