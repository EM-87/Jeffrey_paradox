package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/**
 * Luminous paint on the dial at night — see [Lume].
 *
 * "Luminiscencia de noche: como opción está bien también." On, and with
 * the clock dimmed for the night, the hands carry a strip of the paint
 * and the hours a dot of it, glowing the yellow-green of the paint in the
 * dark and fading as it does from the moment the night began: bright,
 * then half as bright to the eye in ten minutes, a quarter in the hour,
 * and still a faint tenth at dawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LumeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val side = 720

    @Before
    fun wipe() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    @After
    fun free() {
        TimeKeeper.standingAtForTest = null
    }

    private fun at(hour: Int, minute: Int, second: Int): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 13, hour, minute, second)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** The dial at ten past ten and a half minute, painted or not, by night or by day, the light gone [since] ms before. */
    private fun dial(lume: Boolean, night: Boolean, since: Long): Bitmap {
        val now = at(22, 10, 30)
        val view = ClockView(context).apply {
            theme = if (night) ClockThemes.dim(ClockThemes.MIDNIGHT) else ClockThemes.MIDNIGHT
            this.lume = lume
            lumeChargedAtMs = now - since
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
            freezeAtForTest(now)
        }
        val map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        return map
    }

    private fun save(map: Bitmap, name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * How much greener [map] is than [bare] — the same dial without the
     * paint — at its most along the bearing [deg], from [from] to [to] of
     * the half side out. Laid over the dial at a strength α, the paint
     * adds α times its own green less the dial's, so this goes as the glow.
     */
    private fun greener(map: Bitmap, bare: Bitmap, deg: Double, from: Double, to: Double): Int {
        val c = side / 2.0
        var best = -255
        var d = from
        while (d <= to) {
            val a = Math.toRadians(deg)
            val x = (c + sin(a) * d * c).toInt()
            val y = (c - cos(a) * d * c).toInt()
            best = maxOf(best, Color.green(map.getPixel(x, y)) - Color.green(bare.getPixel(x, y)))
            d += 0.002
        }
        return best
    }

    /**
     * At night the minute hand (at 60°), the hour hand (at 305°), the second
     * hand (at 180°) and the mark at twelve glow the paint's green; by day,
     * and with the paint off, nothing.
     */
    @Test
    fun `at night the hands and the hours glow`() {
        val bare = dial(lume = false, night = true, since = 600_000L)
        val lit = dial(lume = true, night = true, since = 600_000L)
        save(lit, "lume-night-10min")
        val minute = greener(lit, bare, 60.0, 0.25, 0.75)
        val hour = greener(lit, bare, 305.25, 0.15, 0.5)
        // Short of the hours' dots, which the second hand points at.
        val second = greener(lit, bare, 180.0, 0.3, 0.75)
        val twelve = greener(lit, bare, 0.0, 0.75, 0.97)
        println("MEASURE the paint's green at night: the minute hand $minute, the hour hand $hour, the second hand $second, the mark at twelve $twelve")
        assertTrue("the minute hand does not glow: $minute", minute > 40)
        assertTrue("the hour hand does not glow: $hour", hour > 40)
        assertTrue("the second hand does not glow: $second", second > 40)
        assertTrue("the hours do not glow: $twelve", twelve > 40)
        // And round the dot at twelve the paint's light on the dial: a halo
        // twice its width, a quarter as bright — light at all twice as far
        // across as the dot is bright.
        val c = side / 2.0
        var faint = 0
        var strong = 0
        var d = 0.75
        while (d <= 0.97) {
            val y = (c - d * c).toInt()
            val diff = Color.green(lit.getPixel(c.toInt(), y)) - Color.green(bare.getPixel(c.toInt(), y))
            if (diff > 4) faint++
            if (diff > 60) strong++
            d += 0.0005
        }
        println("MEASURE through the dot at twelve: lit at all over $faint steps, brightly over $strong")
        assertTrue("no halo round the paint: $faint against $strong", faint > strong * 1.6)
        val day = dial(lume = true, night = false, since = 600_000L)
        val dayBare = dial(lume = false, night = false, since = 600_000L)
        val byDay = maxOf(greener(day, dayBare, 60.0, 0.25, 0.75), greener(day, dayBare, 0.0, 0.75, 0.97))
        println("MEASURE the paint's green by day: $byDay")
        assertTrue("by day the dial glows: $byDay", byDay < 3)
    }

    /**
     * The glow seen as the paint's afterglow falls: after an hour it looks
     * (L(1 h)/L(10 min))^⅓ as bright as at ten minutes — 0.54 — and at
     * dawn, nine hours on, 0.24. Measured as the dot at twelve's green
     * over the bare dial's.
     */
    @Test
    fun `it fades as the paint does`() {
        val bare = dial(lume = false, night = true, since = 600_000L)
        fun dot(since: Long): Int = greener(dial(lume = true, night = true, since = since), bare, 0.0, 0.75, 0.97)
        val ten = dot(600_000L)
        val hour = dot(3_600_000L)
        val dawn = dot(9 * 3_600_000L)
        save(dial(lume = true, night = true, since = 9 * 3_600_000L), "lume-night-9h")
        val wantHour = Lume.glow(3_600_000L) / Lume.glow(600_000L)
        val wantDawn = Lume.glow(9 * 3_600_000L) / Lume.glow(600_000L)
        println("MEASURE the dot at twelve: %d at ten minutes, %d at an hour (%.2f, the paint %.2f), %d at dawn (%.2f, the paint %.2f)".format(
            ten, hour, hour.toDouble() / ten, wantHour, dawn, dawn.toDouble() / ten, wantDawn
        ))
        assertEquals("an hour on", wantHour.toDouble(), hour.toDouble() / ten, 0.04)
        assertEquals("at dawn", wantDawn.toDouble(), dawn.toDouble() / ten, 0.04)
        assertTrue("gone by dawn", dawn > 8)
    }

    /**
     * The paint's own law: a power of the time, not an exponential — at
     * ten minutes a fifth of the first minute's light (0.187), at the hour
     * a thirtieth (0.030) — and the glow its cube root, as the eye sees it.
     */
    @Test
    fun `the afterglow falls as a power of the time`() {
        assertEquals(1.0, Lume.luminance(0L), 1e-12)
        assertEquals(Math.pow(1.0 + 600.0 / 90.0, -1.1), Lume.luminance(600_000L), 1e-12)
        val minute = Lume.luminance(60_000L)
        println("MEASURE the paint at ten minutes %.3f of the first minute's, at the hour %.4f".format(
            Lume.luminance(600_000L) / minute, Lume.luminance(3_600_000L) / minute
        ))
        assertEquals(0.187, Lume.luminance(600_000L) / minute, 0.002)
        assertEquals(0.0295, Lume.luminance(3_600_000L) / minute, 0.0005)
        assertEquals(Math.cbrt(Lume.luminance(3_600_000L)).toFloat(), Lume.glow(3_600_000L), 1e-6f)
        assertEquals("before the night, as at its start", 1f, Lume.glow(-5_000L), 0f)
    }

    /**
     * The paint was charged by the evening's light and the night began
     * when the clock dimmed: at half past eleven, with the night from ten,
     * the glow is an hour and a half old; at three in the morning, five.
     */
    @Test
    fun `the night's glow starts when the night does`() {
        assertEquals("half past eleven", at(22, 0, 0), NightWindow.lastStart(at(23, 30, 0), 22))
        val three = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 14, 3, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("three in the morning", at(22, 0, 0), NightWindow.lastStart(three, 22))
        prefs.edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.NIGHT_DIM, true)
            .putBoolean(Prefs.LUME, true)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .commit()
        TimeKeeper.standingAtForTest = at(23, 30, 0)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val clock = c.get().clockForTest()
            assertTrue("the paint is not on", clock.lume)
            assertEquals("charged when the night began", at(22, 0, 0), clock.lumeChargedAtMs)
        }
    }

    /** Offered on the dial's screen, for the dial only, with the night it belongs to. */
    @Test
    fun `offered for the dial, in both languages`() {
        assertTrue(FaceOptions.shows(Face.ANALOG, Prefs.LUME))
        assertFalse(FaceOptions.shows(Face.DIGITAL, Prefs.LUME))
        val english = context.getString(R.string.pref_lume_title)
        val spanish = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("es")) }
        ).getString(R.string.pref_lume_title)
        assertTrue("the same in both: $english", english != spanish)
    }
}
