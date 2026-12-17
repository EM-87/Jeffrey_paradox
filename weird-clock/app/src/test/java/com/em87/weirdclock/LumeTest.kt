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

    /** The dial at ten past ten and a half minute, painted or not, by night or by day, the light gone [since] ms before, in [theme] or midnight's. */
    private fun clock(lume: Boolean, night: Boolean, since: Long, theme: ClockTheme = ClockThemes.MIDNIGHT): ClockView {
        val now = at(22, 10, 30)
        return ClockView(context).apply {
            this.theme = if (night) ClockThemes.dim(theme) else theme
            this.lume = lume
            lumeChargedAtMs = now - since
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
            freezeAtForTest(now)
        }
    }

    private fun shot(view: View): Bitmap {
        val map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        return map
    }

    private fun dial(lume: Boolean, night: Boolean, since: Long): Bitmap = shot(clock(lume, night, since))

    /** sRGB's curve undone, written out again rather than borrowed from the app. */
    private fun linear(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    /** Half a step of a channel's light at [code]: as far as a whole number can be from the light it stands for. */
    private fun halfStep(code: Int): Double = (linear(minOf(255, code + 1)) - linear(maxOf(0, code - 1))) / 4

    /** The channels by name, and where each sits in a colour. */
    private val channels = listOf("red" to 16, "green" to 8, "blue" to 0)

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
     * The paint is a light: it adds its own to the light of what it is
     * painted on, channel by channel as light adds — the share of the
     * screen's white that the eye's brightness gives it, [Lume.glow], in
     * the paint's colour — and never lays a veil over it. Laid over as a
     * veil it was a green tint on grey hands by midnight, and in the
     * exhibit, where its share is kept as the screen goes down, a black
     * stripe. Measured on the hour and minute hands' paint against the same
     * hand bare near its tip, on the second hand's dot of paint against the
     * marks' colour it is the paint of, and on the dot at twelve against
     * the dial without the paint: ten minutes, an hour and a half and nine
     * hours into the night,
     * on midnight's dial and on its white twin, which the default theme is
     * on a phone in light mode.
     */
    @Test
    fun `the paint's light is added to what it is painted on`() {
        var worst = 0.0
        for (theme in listOf(ClockThemes.MIDNIGHT, ClockThemes.DAYLIGHT)) for (since in longArrayOf(600_000L, 5_400_000L, 32_400_000L)) {
            val view = clock(lume = true, night = true, since = since, theme = theme)
            val lit = shot(view)
            if (theme === ClockThemes.DAYLIGHT && since == 5_400_000L) save(lit, "lume-daylight-90min")
            val bare = shot(clock(lume = false, night = true, since = since, theme = theme))
            val share = Lume.glow(since).toDouble()
            val dot = view.lumeHourForTest(0)
            // The strips over their hands, bare by the tip; the dot on the
            // second hand, a dot of the paint as at the hours, over the
            // marks' colour; and the dot at twelve over its mark.
            val places = ClockView.Hand.entries.map { hand ->
                val on = view.lumeOnForTest(hand)
                val off = view.bareHandForTest(hand)
                val under = if (hand == ClockView.Hand.SECOND) ClockThemes.dim(theme).tick else lit.getPixel(off[0].toInt(), off[1].toInt())
                Triple("the $hand hand", lit.getPixel(on[0].toInt(), on[1].toInt()), under)
            } + Triple("the dot at twelve", lit.getPixel(dot[0].toInt(), dot[1].toInt()), bare.getPixel(dot[0].toInt(), dot[1].toInt()))
            for ((where, p, under) in places) for ((name, shift) in channels) {
                val a = (p shr shift) and 0xFF
                val b = (under shr shift) and 0xFF
                val added = linear(a) - linear(b)
                val want = share * linear((Lume.COLOUR shr shift) and 0xFF)
                val room = halfStep(a) + halfStep(b) + 1e-9
                worst = maxOf(worst, Math.abs(added - want) / room)
                assertEquals(
                    "$where, its $name, ${since / 60_000} minutes into the night on ${if (theme === ClockThemes.MIDNIGHT) "midnight" else "daylight"}: %02x over %02x".format(a, b),
                    want, added, room
                )
            }
        }
        println("MEASURE the paint's light over what it is painted on: at worst %.2f of what a pixel's rounding allows".format(worst))
    }

    /**
     * The glow as the paint's afterglow falls: after an hour it gives
     * (L(1 h)/L(10 min))^⅓ of the light it gave at ten minutes — 0.54 — and
     * at dawn, nine hours on, 0.24, and still there. Measured as the light
     * the dot at twelve adds to the bare dial's, its green channel's.
     */
    @Test
    fun `it fades as the paint does`() {
        val bare = dial(lume = false, night = true, since = 600_000L)
        val c = clock(lume = true, night = true, since = 600_000L)
        val dot = c.lumeHourForTest(0)
        fun added(since: Long): Double {
            val p = dial(lume = true, night = true, since = since).getPixel(dot[0].toInt(), dot[1].toInt())
            return linear(Color.green(p)) - linear(Color.green(bare.getPixel(dot[0].toInt(), dot[1].toInt())))
        }
        val ten = added(600_000L)
        val hour = added(3_600_000L)
        val dawn = added(9 * 3_600_000L)
        save(dial(lume = true, night = true, since = 9 * 3_600_000L), "lume-night-9h")
        save(dial(lume = true, night = true, since = 90 * 60_000L), "lume-night-90min")
        val wantHour = Lume.glow(3_600_000L) / Lume.glow(600_000L)
        val wantDawn = Lume.glow(9 * 3_600_000L) / Lume.glow(600_000L)
        println("MEASURE the dot at twelve adds %.4f of the green's light at ten minutes, %.4f at an hour (%.3f, the paint %.3f), %.4f at dawn (%.3f, the paint %.3f)".format(
            ten, hour, hour / ten, wantHour, dawn, dawn / ten, wantDawn
        ))
        assertEquals("an hour on", wantHour.toDouble(), hour / ten, 0.01)
        assertEquals("at dawn", wantDawn.toDouble(), dawn / ten, 0.01)
        assertTrue("gone by dawn", dawn > 0.05)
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

    /** The app opened on [face] at [at], the paint [lume] and the night mode left as it comes, the night from ten to seven; [look] at it. */
    private fun opened(face: Face, lume: Boolean, at: Long, look: (MainActivity) -> Unit) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putBoolean(Prefs.LUME, lume)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .commit()
        TimeKeeper.standingAtForTest = at
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            look(c.get())
        }
    }

    /** How much greener the dot at twelve is with the paint than without, on the dial as the app has it. */
    private fun paintAtTwelve(clock: ClockView): Int {
        assertTrue("the dial has no size", clock.width > 0 && clock.height > 0)
        fun shotOfIt(): Bitmap = Bitmap.createBitmap(clock.width, clock.height, Bitmap.Config.ARGB_8888).also { clock.draw(Canvas(it)) }
        val dot = clock.lumeHourForTest(0)
        val was = clock.lume
        val with = shotOfIt().getPixel(dot[0].toInt(), dot[1].toInt())
        clock.lume = false
        val without = shotOfIt().getPixel(dot[0].toInt(), dot[1].toInt())
        clock.lume = was
        return Color.green(with) - Color.green(without)
    }

    /**
     * "Night luminescence no funciona." The paint glowed only on a dial
     * dimmed for the night, and the dimming is another switch — the night
     * mode, off unless asked for — so with that off the paint was on and
     * nothing ever glowed. Now the paint brings its night with it: on the
     * dial, in the night's hours, the dial goes dark round the glow with
     * the night mode off, and by day nothing. What it does not bring is the
     * rest of the night mode, the ticking turned down and the bells kept
     * quiet: those are the night mode's, and stay as they were. Nor does
     * it darken the digits, which have no paint, when it is left on from
     * the dial.
     */
    @Test
    fun `the paint brings its own night`() {
        opened(Face.ANALOG, lume = true, at = at(23, 30, 0)) { a ->
            val clock = a.clockForTest()
            assertTrue("the dial was not darkened for the paint's night", clock.theme.dimmed)
            val green = paintAtTwelve(clock)
            println("MEASURE the paint at half past eleven, the night mode off: the dot at twelve $green greener than without it")
            assertTrue("the paint does not glow at night: $green", green > 20)
            assertEquals("the paint turned the ticking down", Ticker.tickVolume(false), a.tickLevelForTest(), 0.001f)
        }
        opened(Face.ANALOG, lume = true, at = at(12, 0, 0)) { a ->
            assertFalse("the paint darkened the dial at noon", a.clockForTest().theme.dimmed)
        }
        opened(Face.ANALOG, lume = false, at = at(23, 30, 0)) { a ->
            assertFalse("the dial darkened at night with neither the paint nor the night mode", a.clockForTest().theme.dimmed)
        }
        opened(Face.DIGITAL, lume = true, at = at(23, 30, 0)) { a ->
            assertFalse("the digits darkened for a paint they do not have", a.digitalForTest()!!.theme.dimmed)
        }
    }

    /** And its night falls at ten with the app open, as the night mode's does. */
    @Test
    fun `the paint's night falls with the app open`() {
        opened(Face.ANALOG, lume = true, at = at(21, 59, 58)) { a ->
            assertFalse("dark before the night", a.clockForTest().theme.dimmed)
            TimeKeeper.standingAtForTest = at(22, 0, 1)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
            assertTrue("the night came and the dial did not go dark round its paint", a.clockForTest().theme.dimmed)
            TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
                timeInMillis = at(7, 0, 1)
                add(java.util.Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
            assertFalse("the morning came and the dial stayed dark", a.clockForTest().theme.dimmed)
        }
    }

    /**
     * "Acabo de probar ambas activadas, tampoco aparecen las marcas
     * luminiscentes" — at a quarter to nine in the evening, before the
     * night's hours, when the paint had no night to glow in. Put on by
     * day, the paint is shown: back on the dial, it has its night for a
     * few seconds, the paint just charged, and then its day again. Not
     * when the app opens with the paint already on, which is nobody
     * asking to see it.
     */
    @Test
    fun `the paint put on by day shows its night for a moment`() {
        opened(Face.ANALOG, lume = false, at = at(20, 43, 0)) { a ->
            assertFalse("dark by day before the paint", a.clockForTest().theme.dimmed)
            prefs.edit().putBoolean(Prefs.LUME, true).commit()
            a.applyPreferencesForTest()
            val clock = a.clockForTest()
            assertTrue("the paint put on by day showed nothing", clock.theme.dimmed)
            assertEquals("the paint shown is not just charged", at(20, 43, 0), clock.lumeChargedAtMs)
            val green = paintAtTwelve(clock)
            println("MEASURE the paint put on at a quarter to nine: the dot at twelve $green greener than without it")
            assertTrue("the paint shown does not glow: $green", green > 60)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5))
            assertTrue("the night shown was over at five seconds", a.clockForTest().theme.dimmed)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5))
            assertFalse("the night shown by day never ended", a.clockForTest().theme.dimmed)
            a.applyPreferencesForTest()
            assertFalse("shown again with nothing put on", a.clockForTest().theme.dimmed)
        }
        opened(Face.ANALOG, lume = true, at = at(20, 43, 0)) { a ->
            assertFalse("the app opened by day with the paint on, and dark", a.clockForTest().theme.dimmed)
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
