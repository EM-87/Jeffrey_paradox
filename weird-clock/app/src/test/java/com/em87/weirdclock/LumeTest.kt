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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/**
 * Luminous paint on the dial at night — see [LumePaint]; what each paint
 * gives, and what light does to it, is [LumeChargeTest]'s.
 *
 * "Luminiscencia de noche: como opción está bien también." On, and with
 * the clock dimmed for the night, the hands carry a strip of the paint
 * and the hours a dot of it, glowing the yellow-green of the paint in the
 * dark and fading as it does from the moment the night began: bright,
 * then half as bright to the eye in ten minutes, over a quarter in the
 * hour, and still an eighth at dawn.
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
        // There is one dial, and what light another test has given its
        // paint is that night's: this is not it.
        LumeCharge.tonight.nightFrom(-1L)
    }

    /** How bright [paint] looks [since] ms into a night, nothing having lit it since; its light at twelve, or the rest of it. */
    private fun glow(since: Long, paint: LumePaint = LumePaint.GREEN, light: LumePaint.Light = paint.light): Float =
        paint.glow(light, LumeCharge().apply { nightFrom(0L) }, since)

    @After
    fun free() {
        TimeKeeper.standingAtForTest = null
        System.clearProperty(WINDOWS_VISIBLE)
    }

    private fun at(hour: Int, minute: Int, second: Int): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 13, hour, minute, second)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** The dial at ten past ten and a half minute, painted or not and with [paint], by night or by day, the light gone [since] ms before, in [theme] or midnight's. */
    private fun clock(lume: Boolean, night: Boolean, since: Long, theme: ClockTheme = ClockThemes.MIDNIGHT, paint: LumePaint = LumePaint.GREEN): ClockView {
        val now = at(22, 10, 30)
        return ClockView(context).apply {
            this.theme = if (night) ClockThemes.dim(theme) else theme
            this.lume = lume
            lumeKind = paint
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
     * the paint's colour, whichever paint it is — and never lays a veil
     * over it. Laid over as a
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
        val paints = LumePaint.entries.filter { !it.tubes }
        for (paint in paints) for (theme in listOf(ClockThemes.MIDNIGHT, ClockThemes.DAYLIGHT)) for (since in longArrayOf(600_000L, 5_400_000L, 32_400_000L)) {
            val view = clock(lume = true, night = true, since = since, theme = theme, paint = paint)
            val lit = shot(view)
            if (theme === ClockThemes.DAYLIGHT && since == 5_400_000L) save(lit, "lume-daylight-90min-${paint.key}")
            val bare = shot(clock(lume = false, night = true, since = since, theme = theme))
            val share = glow(since, paint).toDouble()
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
                val want = share * linear((paint.light.colour shr shift) and 0xFF)
                val room = halfStep(a) + halfStep(b) + 1e-9
                worst = maxOf(worst, Math.abs(added - want) / room)
                assertEquals(
                    "$paint: $where, its $name, ${since / 60_000} minutes into the night on ${if (theme === ClockThemes.MIDNIGHT) "midnight" else "daylight"}: %02x over %02x".format(a, b),
                    want, added, room
                )
            }
        }
        println("MEASURE the paint's light over what it is painted on: at worst %.2f of what a pixel's rounding allows".format(worst))
    }

    /**
     * The glow as the paint's afterglow falls: after an hour it gives 0.56
     * of the light it gave at ten minutes, and at dawn, nine hours on,
     * 0.26, and still there. Measured as the light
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
        val wantHour = glow(3_600_000L) / glow(600_000L)
        val wantDawn = glow(9 * 3_600_000L) / glow(600_000L)
        println("MEASURE the dot at twelve adds %.4f of the green's light at ten minutes, %.4f at an hour (%.3f, the paint %.3f), %.4f at dawn (%.3f, the paint %.3f)".format(
            ten, hour, hour / ten, wantHour, dawn, dawn / ten, wantDawn
        ))
        assertEquals("an hour on", wantHour.toDouble(), hour / ten, 0.01)
        assertEquals("at dawn", wantDawn.toDouble(), dawn / ten, 0.01)
        assertTrue("gone by dawn", dawn > 0.05)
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

    /**
     * The phone's light sensor is listened to at night, while the dial is on
     * the screen, for a paint that light charges — and at no other time and
     * for no other paint. What it reads charges the paint; and off the
     * screen, where nobody can say what light there is, it is in the dark.
     */
    @Test
    fun `the light sensor charges the paint, at night and on the screen`() {
        System.setProperty(WINDOWS_VISIBLE, "true")
        val sensors = shadowOf(context.getSystemService(android.hardware.SensorManager::class.java))
        val meter = org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_LIGHT)
        sensors.addSensor(meter)
        fun metering(): Boolean = sensors.getListeners().any { sensors.hasListener(it, meter) }
        Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
            c.setup()
            val began = at(22, 0, 0)
            val now = began + 4 * 3_600_000L
            TimeKeeper.standingAtForTest = now
            val view = ClockView(c.get()).apply { shakeDropEnabled = false; theme = ClockThemes.MIDNIGHT; lumeChargedAtMs = began }
            c.get().setContentView(view)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            view.lume = true
            assertFalse("listening by day", metering())
            view.theme = ClockThemes.dim(ClockThemes.MIDNIGHT)
            assertTrue("the night fell and the paint does not hear the light", metering())
            view.lumeKind = LumePaint.TRITIUM
            assertFalse("listening for tubes that no light charges", metering())
            view.lumeKind = LumePaint.BLUE
            assertTrue("not listening for the blue", metering())
            view.lume = false
            assertFalse("listening with the paint off", metering())
            view.lume = true

            fun glowing(on: Long) = LumePaint.BLUE.glow(LumePaint.BLUE.light, LumeCharge.tonight, now + on)
            val dark = glowing(10_000L)
            assertEquals("not the night's", glow(4 * 3_600_000L + 10_000L, LumePaint.BLUE), dark, 0f)
            view.lightWatchForTest()!!.read(20_000.0, 1_000L)
            TimeKeeper.standingAtForTest = now + 5_000L
            view.lightWatchForTest()!!.read(0.0, 6_000L)
            val after = glowing(10_000L)
            println("MEASURE five seconds of a torch on the sensor, five seconds after: %.2f, and %.2f without it".format(after, dark))
            assertTrue("the torch charged nothing: $after", after > 10 * dark)
            // A lamp on, and the dial taken off the screen with it on it:
            // what it would be in an hour, under the lamp and out of it.
            view.lightWatchForTest()!!.read(200.0, 7_000L)
            val lamp = glowing(3_600_000L)
            view.dispatchWindowVisibilityChanged(View.GONE)
            assertFalse("listening off the screen", metering())
            val off = glowing(3_600_000L)
            println("MEASURE an hour of a lamp on the sensor: %.2f, and %.2f off the screen".format(lamp, off))
            assertTrue("charging off the screen: $off for $lamp", off < lamp / 2)
            // And another dial, elsewhere, leaving the screen does not put this one in the dark.
            view.dispatchWindowVisibilityChanged(View.VISIBLE)
            view.lightWatchForTest()!!.read(200.0, 8_000L)
            val other = ClockView(c.get()).apply { theme = ClockThemes.dim(ClockThemes.MIDNIGHT) }
            other.dispatchWindowVisibilityChanged(View.VISIBLE)
            other.dispatchWindowVisibilityChanged(View.GONE)
            assertEquals("another view put the dial's paint in the dark", lamp, glowing(3_600_000L), 0f)
        }
    }

    /**
     * The night falling on a dial whose glass was following the light
     * already, under a lamp that has not changed since: the sensor has
     * nothing new to say, and the paint is charged by what it last said.
     * Come back to the screen, the sensor says how it is there, and not how
     * it was.
     */
    @Test
    fun `the night falls under a lamp`() {
        System.setProperty(WINDOWS_VISIBLE, "true")
        val sensors = shadowOf(context.getSystemService(android.hardware.SensorManager::class.java))
        sensors.addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_LIGHT))
        Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
            c.setup()
            val began = at(22, 0, 0)
            TimeKeeper.standingAtForTest = began
            val view = ClockView(c.get()).apply { shakeDropEnabled = false; theme = ClockThemes.MIDNIGHT; glassGlint = true; lume = true }
            c.get().setContentView(view)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            view.lightWatchForTest()!!.read(200.0, 1_000L)
            view.lumeChargedAtMs = began
            view.theme = ClockThemes.dim(ClockThemes.MIDNIGHT)
            fun inAnHour() = LumePaint.GREEN.glow(LumePaint.GREEN.light, LumeCharge.tonight, began + 3_600_000L)
            val lamp = inAnHour()
            println("MEASURE an hour after the night fell under a lamp: %.2f, and %.2f in the dark".format(lamp, glow(3_600_000L)))
            assertTrue("the lamp that was on already charges nothing: $lamp", lamp > 2 * glow(3_600_000L))
            view.dispatchWindowVisibilityChanged(View.GONE)
            view.dispatchWindowVisibilityChanged(View.VISIBLE)
            assertEquals("lit by a lamp of before", glow(3_600_000L), inAnHour(), 0.01f)
        }
    }

    /** What is not blazing is drawn no more than it takes: each dot of paint and the light round it, once. */
    @Test
    fun `the spill is drawn only when there is one`() {
        fun circles(since: Long): Int {
            var drawn = 0
            clock(lume = true, night = true, since = since).draw(object : Canvas(Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)) {
                override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: android.graphics.Paint) {
                    drawn++
                    super.drawCircle(cx, cy, radius, paint)
                }
            })
            return drawn
        }
        val settled = circles(600_000L)
        val bare = clock(lume = false, night = true, since = 0L).let { view ->
            var drawn = 0
            view.draw(object : Canvas(Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)) {
                override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: android.graphics.Paint) {
                    drawn++
                    super.drawCircle(cx, cy, radius, paint)
                }
            })
            drawn
        }
        println("MEASURE circles in a dial: $bare bare, $settled painted, ${circles(0L)} blazing")
        assertEquals("thirteen dots and the light round each", bare + 26, settled)
        assertTrue("no spill while it blazes", circles(0L) > settled)
    }

    /**
     * A paint fading fast is drawn as soon as there is a step of it to be
     * seen, and one fading slowly, or not at all, with the second hand. A
     * light on it changes how fast, so it is asked again there and then.
     */
    @Test
    fun `a paint fading fast is drawn as fast`() {
        TimeKeeper.standingAtForTest = at(22, 10, 30)
        fun wait(since: Long, paint: LumePaint = LumePaint.GREEN) = clock(lume = true, night = true, since = since, paint = paint).tickDelayMs()
        println("MEASURE drawn again in ${wait(0L)} ms as the light goes, ${wait(10_000L)} ten seconds on, ${wait(600_000L)} ten minutes on, ${wait(0L, LumePaint.TRITIUM)} with tubes")
        assertTrue("as the light goes, every ${wait(0L)} ms", wait(0L) in 16L..80L)
        assertTrue("ten seconds on, every ${wait(10_000L)} ms", wait(10_000L) in 100L..900L)
        assertEquals("ten minutes on, drawn for nothing", 1000L, wait(600_000L))
        assertEquals("tubes, which never change, drawn for nothing", 1000L, wait(0L, LumePaint.TRITIUM))
        assertEquals("with the paint off", 1000L, clock(lume = false, night = true, since = 0L).tickDelayMs())
        System.setProperty(WINDOWS_VISIBLE, "true")
        shadowOf(context.getSystemService(android.hardware.SensorManager::class.java)).addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_LIGHT))
        Robolectric.buildActivity(android.app.Activity::class.java).use { c ->
            c.setup()
            val view = clock(lume = true, night = true, since = 600_000L)
            c.get().setContentView(view)
            val kicks = view.tickerKicks
            view.lightWatchForTest()!!.read(20_000.0, 1_000L)
            assertTrue("a torch on it, and drawn at the next second", view.tickerKicks > kicks && view.tickDelayMs() < 100L)
        }
    }

    /**
     * Which paint is asked under the switch while it is on, and what each
     * of them is and does is said there for the one chosen, in both
     * languages.
     */
    @Test
    fun `the settings ask which paint, and say what each is`() {
        fun screen(look: (androidx.preference.PreferenceFragmentCompat) -> Unit) {
            Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
                c.setup()
                look(c.get().supportFragmentManager.findFragmentById(R.id.settings_container) as androidx.preference.PreferenceFragmentCompat)
            }
        }
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).putBoolean(Prefs.LUME, false).commit()
        screen { assertFalse("asked with the paint off", it.findPreference<androidx.preference.Preference>(Prefs.LUME_PAINT)!!.isVisible) }
        prefs.edit().putBoolean(Prefs.LUME, true).commit()
        screen { fragment ->
            val row = fragment.findPreference<androidx.preference.ListPreference>(Prefs.LUME_PAINT)!!
            assertTrue("not asked with the paint on", row.isVisible)
            assertEquals("not every paint is offered", LumePaint.entries.map { it.key }, row.entryValues.map { it.toString() })
            assertEquals(LumePaint.GREEN.key, row.value)
            val said = LumePaint.entries.map { paint ->
                assertTrue(row.callChangeListener(paint.key))
                row.value = paint.key
                row.summary.toString()
            }
            assertEquals("two paints said to be the same", LumePaint.entries.size, said.toSet().size)
            for ((paint, words) in LumePaint.entries.zip(said)) {
                val name = row.entries[paint.ordinal].toString()
                assertTrue("$paint is said to be: $words", words.startsWith(name))
            }
        }
        prefs.edit().putString(Prefs.LUME_PAINT, LumePaint.RADIUM.key).commit()
        screen { assertTrue("the one chosen is not the one told of", it.findPreference<androidx.preference.Preference>(Prefs.LUME_PAINT)!!.summary!!.startsWith(context.resources.getStringArray(R.array.lume_paint_entries)[3])) }
    }

    /** Another paint put on by day is shown as well: it is to see it that it was chosen. */
    @Test
    fun `another paint put on by day shows its night too`() {
        opened(Face.ANALOG, lume = true, at = at(12, 0, 0)) { a ->
            assertFalse("dark at noon", a.clockForTest().theme.dimmed)
            prefs.edit().putString(Prefs.LUME_PAINT, LumePaint.TRITIUM.key).commit()
            a.applyPreferencesForTest()
            assertEquals("not the paint chosen", LumePaint.TRITIUM, a.clockForTest().lumeKind)
            assertTrue("the tubes put on by day are not shown", a.clockForTest().theme.dimmed)
        }
    }

    /** A point of the dial at [deg] and [out] of its half width from the middle. */
    private fun place(deg: Double, out: Double): Pair<Int, Int> {
        val c = side / 2.0
        val a = Math.toRadians(deg)
        return (c + sin(a) * out).toInt() to (c - cos(a) * out).toInt()
    }

    /**
     * The tubes are tubes: at each hour a bar of light laid along the way
     * to the middle, three times as long as it is wide, square at its ends,
     * the glass darker down either side; orange at twelve and green at the
     * rest; and one let into each hand.
     */
    @Test
    fun `tritium is in tubes, and orange at twelve`() {
        val view = clock(lume = true, night = true, since = 5_400_000L, paint = LumePaint.TRITIUM)
        val lit = shot(view)
        save(lit, "lume-tritium")
        val bare = shot(clock(lume = false, night = true, since = 0L))
        val full = linear(Color.green(LumePaint.TRITIUM.light.colour)) * glow(0L, LumePaint.TRITIUM)
        // Three o'clock, clear of the hands: how far the light goes along
        // the way to the middle, and how far across it.
        val dot = view.lumeHourForTest(3)
        fun light(dx: Int, dy: Int): Double {
            val x = dot[0].toInt() + dx
            val y = dot[1].toInt() + dy
            return linear(Color.green(lit.getPixel(x, y))) - linear(Color.green(bare.getPixel(x, y)))
        }
        val along = (-60..60).filter { it + dot[0].toInt() < side && light(it, 0) > full * 0.7 }
        val across = (-60..60).filter { light(0, it) > full * 0.2 }
        val within = (-60..60).filter { light(0, it) > full * 0.7 }
        println("MEASURE the tube at three: ${along.size} long, ${across.size} wide, ${within.size} of it within the glass")
        assertTrue("not a tube: ${along.size} by ${across.size}", along.size > 2 * across.size)
        assertTrue("no glass to it: ${within.size} of ${across.size}", within.size * 4 <= across.size * 3)
        // And the light round it goes round its ends as well.
        val past = light(along.max() + across.size / 3, 0)
        assertTrue("no light past the end of it: $past", past > 0.0)
        // Square: as wide a step short of its end as at its middle.
        val end = along.max() - 1
        assertEquals("round at the end", within.size, (-60..60).count { linear(Color.green(lit.getPixel(dot[0].toInt() + end, dot[1].toInt() + it))) - linear(Color.green(bare.getPixel(dot[0].toInt() + end, dot[1].toInt() + it))) > full * 0.7 })
        val twelve = view.lumeHourForTest(0).let { lit.getPixel(it[0].toInt(), it[1].toInt()) }
        val three = lit.getPixel(dot[0].toInt(), dot[1].toInt())
        println("MEASURE the tube at twelve %08x and at three %08x".format(twelve, three))
        assertTrue("twelve is not orange: %08x".format(twelve), Color.red(twelve) > Color.green(twelve) && Color.green(twelve) > Color.blue(twelve))
        assertTrue("three is not green: %08x".format(three), Color.green(three) > Color.red(three) && Color.red(three) > Color.blue(three))
        for ((deg, what, from, to) in listOf(Quad(63.0, "minute", 0.35, 0.6), Quad(305.25, "hour", 0.2, 0.45), Quad(180.0, "second", 0.4, 0.75))) {
            assertTrue("no tube on the $what hand", greener(lit, bare, deg, from, to) > 40)
        }
        // A tube, which is shorter than the strip there is of paint: a
        // third of the way out on the hour hand there is only the hand, and
        // the light that falls on it.
        val middle = view.lumeOnForTest(ClockView.Hand.HOUR).let { Math.hypot(it[0] - side / 2.0, it[1] - side / 2.0) }
        val third = middle / 0.58 * 0.35 / (side / 2.0)
        val tubed = greener(lit, bare, 305.25, third - 0.005, third + 0.005)
        val painted = greener(shot(clock(lume = true, night = true, since = 1_200_000L)), bare, 305.25, third - 0.005, third + 0.005)
        println("MEASURE a third of the way out on the hour hand: $tubed greener by a tube, $painted by the paint")
        assertTrue("paint on the hour hand with tubes on it: $tubed", tubed < painted / 2)
    }

    private data class Quad(val deg: Double, val what: String, val from: Double, val to: Double)

    /** The light [map] has along a hand fallen as [b] says, over what [bare] has there: every pixel of the way from its middle to its tip, and the other way to its tail. */
    private fun along(b: DialDebris.Body, map: Bitmap, bare: Bitmap): List<Int> {
        val a = Math.toRadians(b.angleDeg.toDouble())
        return (-b.halfLen.toInt()..b.halfLen.toInt()).map { d ->
            val x = (b.x + sin(a) * d).toInt().coerceIn(0, side - 1)
            val y = (b.y - cos(a) * d).toInt().coerceIn(0, side - 1)
            Color.green(map.getPixel(x, y)) - Color.green(bare.getPixel(x, y))
        }
    }

    /**
     * "Tontería, pero cuando las agujas se caen desaparece el glow in the
     * dark." The paint is on the hand and not on its place: the moment they
     * come off nothing of it changes, and where they roll to it goes, on
     * the same stretch of each and as bright.
     */
    @Test
    fun `the paint goes with the hands when they come off`() {
        // The whole clock stands, and not only the dial: hands that come off
        // are no longer frozen at any hour.
        TimeKeeper.standingAtForTest = at(22, 10, 30)
        for (paint in listOf(LumePaint.GREEN, LumePaint.TRITIUM)) for (mirrored in listOf(false, true)) {
            val view = clock(lume = true, night = true, since = 600_000L, paint = paint)
            view.mirrored = mirrored
            fun both(): Pair<Bitmap, Bitmap> {
                view.lume = true
                val lit = shot(view)
                view.lume = false
                val bare = shot(view)
                view.lume = true
                return lit to bare
            }
            val (on, onBare) = both()
            view.knockHandsOff()
            val hands = view.debrisForTest().filter { it.kind == DialDebris.Kind.HAND }
            assertEquals(3, hands.size)
            // As they were, on the hands where they stood: the bodies have not moved yet.
            val stood = hands.associate { it.hand to along(it, on, onBare) }
            val (off, offBare) = both()
            save(off, "lume-fallen-${paint.name.lowercase()}-$mirrored")
            for (b in hands) {
                val now = along(b, off, offBare)
                val was = stood.getValue(b.hand)
                assertTrue("there was no paint on the ${b.hand}", was.maxOrNull()!! > 40)
                val worst = was.indices.maxByOrNull { Math.abs(was[it] - now[it]) }!!
                // But where one hand is laid over another, which they are in another order when they lie.
                val apart = was.indices.count { Math.abs(was[it] - now[it]) > 12 }
                println("MEASURE ${paint.name}, mirrored $mirrored, the ${b.hand} come off: at worst ${was[worst]} was ${now[worst]}, $apart of ${was.size} pixels apart")
                assertTrue("the paint of the ${b.hand} went when it came off: $apart of ${was.size}", apart <= was.size / 12)
            }
            // Three seconds of rolling about, which ends somewhere else each
            // time: under another hand, or under the digits the time is told
            // in while there are none. So then each is put down clear of
            // everything, and turned as no hand of a clock at that hour is.
            repeat(180) {
                org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(16))
                view.draw(Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)))
            }
            save(both().first, "lume-lies-${paint.name.lowercase()}-$mirrored")
            val lying = view.debrisForTest().filter { it.kind == DialDebris.Kind.HAND }
            for (b in lying) {
                val (x, y, turned) = when (b.hand) {
                    ClockView.Hand.HOUR -> Triple(0.40f, 0.34f, 70f)
                    ClockView.Hand.MINUTE -> Triple(0.62f, 0.47f, 155f)
                    else -> Triple(0.46f, 0.60f, 260f)
                }
                b.x = side * x
                b.y = side * y
                b.angleDeg = turned
            }
            val (lies, liesBare) = both()
            save(lies, "lume-put-down-${paint.name.lowercase()}-$mirrored")
            for (b in lying) {
                val lit = along(b, lies, liesBare).count { it > 40 }
                val was = stood.getValue(b.hand).count { it > 40 }
                println("MEASURE the ${b.hand} where it lies: $lit pixels of paint, and $was where it stood")
                assertTrue("no paint on the ${b.hand} where it lies: $lit of $was", lit > was * 0.9)
            }
        }
        TimeKeeper.standingAtForTest = null
    }

    /**
     * Charged past its full colour, what is over spills round the paint,
     * wider and brighter the more there is; at its colour or under it, the
     * light round it goes no further than it did.
     */
    @Test
    fun `what the colour has no room for spills round it`() {
        val now = at(22, 10, 30)
        val bare = shot(clock(lume = false, night = true, since = 0L))
        /** How far from the middle of the dot at three light reaches, in its widths, [ms] after the light went. */
        fun reach(since: Long): Double {
            val view = clock(lume = true, night = true, since = since)
            val lit = shot(view)
            if (since == 0L) save(lit, "lume-blazing")
            val dot = view.lumeHourForTest(3)
            val far = (0..200).last { d ->
                val x = dot[0].toInt() - d
                Color.green(lit.getPixel(x, dot[1].toInt())) > Color.green(bare.getPixel(x, dot[1].toInt())) + 2
            }
            return far / dot[2].toDouble()
        }
        val blazing = reach(0L)
        val settling = reach(10_000L)
        val settled = reach(120_000L)
        println("MEASURE the light round a dot reaches %.1f of its radius as the light goes, %.1f ten seconds on and %.1f at two minutes ($now)".format(blazing, settling, settled))
        assertTrue("no spill as the light goes: $blazing", blazing > 3.2)
        assertTrue("not drawing in: $settling after $blazing", settling < blazing - 0.4 && settling > settled)
        assertEquals("a spill with nothing over", 2.0, settled, 0.15)
    }

    /** Offered on the dial's screen, for the dial only, with the night it belongs to. */
    @Test
    fun `offered for the dial, in both languages`() {
        assertTrue(FaceOptions.shows(Face.ANALOG, Prefs.LUME))
        assertFalse(FaceOptions.shows(Face.DIGITAL, Prefs.LUME))
        for (face in Face.entries) assertEquals("the paint asked of $face", FaceOptions.shows(face, Prefs.LUME), FaceOptions.shows(face, Prefs.LUME_PAINT))
        val english = context.getString(R.string.pref_lume_title)
        val spanish = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("es")) }
        ).getString(R.string.pref_lume_title)
        assertTrue("the same in both: $english", english != spanish)
    }

    private companion object {
        const val WINDOWS_VISIBLE = "robolectric.areWindowsMarkedVisible"
    }
}
