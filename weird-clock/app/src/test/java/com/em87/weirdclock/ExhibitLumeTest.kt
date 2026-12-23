package com.em87.weirdclock

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import android.provider.Settings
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSensor
import java.io.File
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * "El efecto Glow in the dark debería tener una propiedad especial en
 * horizontal (modo exposición): cuanto más bajes el brillo de la
 * pantalla, menos se dimman estos puntos… si emiten X candelas, que al
 * bajar el brillo de la pantalla suban su valor luminoso de modo que se
 * ajuste para conservar esas X candelas mientras pueda… a brillos bajos
 * (un 10 %, digamos) dimmar la esfera entera (a excepción del Glow in the
 * dark)… y debería llegar un punto (digamos 1 %) donde prácticamente solo
 * se vean los puntos." The paint gives, with the screen at the top of its
 * slider, the light it gives upright, and keeps those candelas as the
 * screen is turned down, as far as the screen can give them — see
 * [Lume.kept] — always added to the light of what it is painted on; the
 * dial round it goes down from a tenth of the screen's brightness to
 * nothing at a hundredth.
 *
 * Its candelas were once those a real paint is measured to give, a
 * twentieth of one an hour into the night: on a screen half up, under
 * one level of its green, and laid over the hands rather than added to
 * them — a black stripe down each, which is what "no funciona" was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExhibitLumeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 720

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    @After
    fun asItWas() {
        System.clearProperty(WINDOWS_VISIBLE)
        TimeKeeper.standingAtForTest = null
    }

    /** Eight minutes past ten and a quarter: no hand near twelve. */
    private fun at(): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 13, 22, 8, 15)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Ten minutes into the night. */
    private val charged = 600_000L

    /** The green paint's colour, which is the one these dials wear. */
    private val paint = LumePaint.GREEN.light.colour

    /** The dial at night, its paint on, [exhibit] or not, with the screen at [level]. */
    private fun clock(exhibit: Boolean, level: Double, night: Boolean = true): ClockView = ClockView(context).apply {
        theme = if (night) ClockThemes.dim(ClockThemes.MIDNIGHT) else ClockThemes.MIDNIGHT
        shakeDropEnabled = false
        lume = true
        this.exhibit = exhibit
        ambienceForTest(50.0, level, 1.0)
        measure(
            View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, side, side)
        freezeAtForTest(at())
        lumeChargedAtMs = at() - charged
    }

    private fun shot(view: View, name: String? = null): IntArray {
        val map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        map.eraseColor(0xFF000000.toInt())
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return IntArray(side * side).also { map.getPixels(it, 0, side, 0, 0, side, side) }
    }

    /** sRGB's curve undone, written out again. */
    private fun linear(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    /** The light a pixel gives, as a share of the screen's white: Rec. 709's weights on its channels' light. */
    private fun luminance(p: Int): Double =
        0.2126 * linear(Color.red(p)) + 0.7152 * linear(Color.green(p)) + 0.0722 * linear(Color.blue(p))

    /**
     * The paint's light added to a pixel's, as light adds: each channel's
     * light, undone from sRGB, is what was there and the share asked of
     * the paint's colour, to within a pixel's rounding — over black, over
     * the dimmed dial's greys and over a colour. Where the screen cannot
     * give that much, as much as it can in the paint's own colour: the
     * channel nearest its top at its top, and the light added in each
     * channel still in the paint's proportions.
     */
    @Test
    fun `the paint's light is added as light adds, while the screen can`() {
        val unders = intArrayOf(0xFF000000.toInt(), 0xFF080810.toInt(), 0xFF454545.toInt(), 0xFF4C1818.toInt(), 0xFF05090C.toInt())
        var worst = 0.0
        for (under in unders) for (share in doubleArrayOf(0.0, 0.013, 0.12, 0.47, 0.9, 3.0)) {
            val p = Lume.over(under, share, paint)
            assertEquals("not opaque", 0xFF, p ushr 24)
            val added = DoubleArray(3) { i -> val shift = 16 - 8 * i; linear((p shr shift) and 0xFF) - linear((under shr shift) and 0xFF) }
            val gives = DoubleArray(3) { i -> linear((paint shr (16 - 8 * i)) and 0xFF) }
            val room = DoubleArray(3) { i -> val shift = 16 - 8 * i; (1.0 - linear((under shr shift) and 0xFF)) / gives[i] }
            val can = room.minOrNull()!!
            val given = minOf(share, can)
            for (i in 0..2) {
                val code = (p shr (16 - 8 * i)) and 0xFF
                val step = (linear(minOf(255, code + 1)) - linear(maxOf(0, code - 1))) / 4 + 1e-9
                worst = maxOf(worst, Math.abs(added[i] - given * gives[i]) / step)
                assertEquals("over %08x, %.3f of the paint, channel $i".format(under, share), given * gives[i], added[i], step)
            }
            if (share > can) {
                val top = room.indices.minByOrNull { room[it] }!!
                assertEquals("over %08x, %.3f of the paint: the screen's most not given".format(under, share), 255, (p shr (16 - 8 * top)) and 0xFF)
            }
        }
        println("MEASURE the paint's light over a pixel's: at worst %.2f of a half step off what was asked".format(worst))
    }

    /** The dial goes down from a tenth of the screen's brightness to nothing at a hundredth, evenly in the logarithm. */
    @Test
    fun `the dial goes down between a tenth and a hundredth`() {
        assertEquals(1f, Lume.dialLeft(0.5), 0f)
        assertEquals(1f, Lume.dialLeft(0.1), 0f)
        assertEquals(0f, Lume.dialLeft(0.01), 0f)
        assertEquals(0f, Lume.dialLeft(0.0), 0f)
        assertEquals(0.5f, Lume.dialLeft(sqrt(0.1 * 0.01)), 1e-6f)
        var before = 0f
        for (i in 0..100) {
            val left = Lume.dialLeft(0.01 * 10.0.pow(i / 100.0))
            assertTrue("going down as the screen goes up at $i", left >= before)
            before = left
        }
    }

    /** Where the paint's dot on twelve is drawn, in this view: its middle. */
    private fun twelve(view: ClockView): Int {
        val dot = view.lumeHourForTest(0)
        return dot[1].toInt() * side + dot[0].toInt()
    }

    /** A pixel's light against what was under it, in candelas, on a screen whose white is [nits]: Rec. 709's weights on what each channel added. */
    private fun addedCandelas(p: Int, under: Int, nits: Double): Double =
        (0.2126 * (linear(Color.red(p)) - linear(Color.red(under))) +
            0.7152 * (linear(Color.green(p)) - linear(Color.green(under))) +
            0.0722 * (linear(Color.blue(p)) - linear(Color.blue(under)))) * nits

    /**
     * In the exhibit at night the paint keeps its candelas as the screen
     * goes down: five hours into the night, on the minute hand, its light
     * over the hand's own — the same hand bare by its tip — comes to what
     * it gives upright with the screen at the top of its slider, at every
     * level the screen can give it at; where the screen cannot, its green
     * is at the screen's most. And at no level is it darker than the hand
     * it is painted on, in any channel: the black stripe it was.
     */
    @Test
    fun `in the exhibit the paint keeps its candelas as the screen goes down`() {
        // Five hours into the night, when the screen can give it down to
        // a fifth of its brightness and not below a twentieth.
        val since = 5 * 3_600_000L
        val glow = LumePaint.GREEN.glow(LumePaint.GREEN.light, LumeCharge().apply { nightFrom(0L) }, since)
        val want = glow * Surroundings.SCREEN_MOST * luminance(paint)
        for (level in doubleArrayOf(1.0, 0.6, 0.2, 0.05, 0.02, 0.0)) {
            val view = clock(exhibit = true, level = level).apply { lumeChargedAtMs = at() - since }
            val map = shot(view, "exhibit-lume-%.2f".format(level))
            val on = view.lumeOnForTest(ClockView.Hand.MINUTE)
            val off = view.bareHandForTest(ClockView.Hand.MINUTE)
            val p = map[on[1].toInt() * side + on[0].toInt()]
            val under = map[off[1].toInt() * side + off[0].toInt()]
            val nits = Surroundings.screenNits(level)
            val given = addedCandelas(p, under, nits)
            println("MEASURE the screen at %.2f, %.1f nits: the minute hand's paint %08x over the hand's %08x gives %.2f cd/m², the paint %.2f".format(level, nits, p, under, given, want))
            for ((name, shift) in listOf("red" to 16, "green" to 8, "blue" to 0)) {
                assertTrue("darker than the hand in its $name at $level: %08x over %08x".format(p, under), (p shr shift and 0xFF) >= (under shr shift and 0xFF))
            }
            val can = (1.0 - linear(Color.green(under))) * luminance(paint) * nits
            if (want < can * 0.98) {
                assertEquals("not the paint's candelas at $level", want, given, want * 0.04)
            } else {
                assertTrue("not as much as the screen has at $level: %08x".format(p), Color.green(p) >= 254)
            }
        }
    }

    /**
     * The light the paint throws round it is a twentieth of what it gives,
     * however far the screen is turned down: round the dot at twelve, on
     * the face beside it, against the face further out. Taken from what
     * the paint asks rather than what it gives, at a fiftieth of the
     * screen's brightness the light round each dot was as strong as the
     * dot — a ring of the paint round every mark.
     */
    @Test
    fun `the paint's light round it is a twentieth of what it gives`() {
        for (level in doubleArrayOf(0.6, 0.2, 0.02)) {
            val view = clock(exhibit = true, level = level)
            val map = shot(view)
            val dot = view.lumeHourForTest(0)
            val y = dot[1].toInt()
            fun at(x: Float) = map[y * side + x.toInt()]
            val core = at(dot[0])
            val round = at(dot[0] + dot[2] * 1.5f)
            val face = at(dot[0] + dot[2] * 3f)
            val mark = keptMark(level)
            val gives = linear(Color.green(core)) - linear(Color.green(mark))
            val throws = linear(Color.green(round)) - linear(Color.green(face))
            println("MEASURE at %.2f: the dot %08x over its mark %08x gives %.4f of the green's light, and round it %08x over the face %08x %.4f — %.3f of it".format(level, core, mark, gives, round, face, throws, throws / gives))
            assertEquals("the light round the dot at $level", 0.05, throws / gives, 0.012)
        }
    }

    /** The mark at twelve as the dial going down leaves it at [level]: the dimmed theme's mark, taken down to what the dial keeps. */
    private fun keptMark(level: Double): Int {
        val tick = ClockThemes.dim(ClockThemes.MIDNIGHT).tick
        val keep = (Lume.dialLeft(level) * 255f + 0.5f).toInt()
        fun channel(shift: Int) = (((tick shr shift) and 0xFF) * keep + 127) / 255
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Whether a pixel is the paint's colour, at any strength: green well over red and blue, or nothing. */
    private fun painty(p: Int): Boolean =
        Color.green(p) >= Color.red(p) && Color.green(p) >= Color.blue(p) && Color.green(p) * 10 >= Color.red(p) * 13

    /**
     * And the dial goes down round it: at a hundredth of the screen's
     * brightness nothing of it is lit but the paint, its hands and all;
     * at a twentieth it keeps some of its light, and at half all of it.
     */
    @Test
    fun `at a hundredth only the paint is left`() {
        val dark = shot(clock(exhibit = true, level = 0.01), "exhibit-lume-only-the-paint")
        val lit = dark.count { (Color.red(it) > 2 || Color.green(it) > 2 || Color.blue(it) > 2) && !painty(it) }
        val paint = dark.count { Color.green(it) > 8 && painty(it) }
        println("MEASURE at a hundredth: %d pixels lit that are not the paint, %d of the paint".format(lit, paint))
        assertEquals("something lit besides the paint", 0, lit)
        assertTrue("no paint left", paint > 500)
        fun dial(level: Double): Int {
            val view = clock(exhibit = true, level = level)
            val map = shot(view)
            return map.count { !painty(it) && (Color.red(it) + Color.green(it) + Color.blue(it)) > 30 }
        }
        val half = dial(0.5)
        val twentieth = dial(0.05)
        println("MEASURE the dial lit outside the paint: %d pixels at half, %d at a twentieth".format(half, twentieth))
        assertTrue("the dial gone at half the screen's brightness", half > 2_000)
        assertTrue("the dial not going down at a twentieth", twentieth < half)
    }

    /**
     * Upright, or by day, nothing of this: the paint as it was, laid over
     * the dial as the eye takes it, and the dial as bright at a hundredth
     * of the screen as at half — the screen's brightness is the phone's
     * business there.
     */
    @Test
    fun `upright or by day the screen's brightness changes nothing`() {
        for ((what, exhibit, night) in listOf(Triple("upright at night", false, true), Triple("in the exhibit by day", true, false))) {
            val bright = shot(clock(exhibit = exhibit, level = 0.5, night = night))
            val dim = shot(clock(exhibit = exhibit, level = 0.01, night = night))
            val changed = bright.indices.count { bright[it] != dim[it] }
            println("MEASURE %s: %d pixels changed between half the screen's brightness and a hundredth".format(what, changed))
            assertEquals("$what: the screen's brightness changed the dial", 0, changed)
        }
        // And with the screen at the top of its slider the exhibit's paint
        // is the paint upright: the light it keeps is the light it had.
        val upright = clock(exhibit = false, level = 1.0)
        val p = shot(upright)[twelve(upright)]
        val exhibited = clock(exhibit = true, level = 1.0)
        val q = shot(exhibited)[twelve(exhibited)]
        println("MEASURE the paint's dot with the screen at its most: upright %08x, in the exhibit %08x".format(p, q))
        assertEquals("the exhibit's paint is not the upright paint at the top of the slider", p, q)
    }

    /**
     * The paint's halo is light it throws on the dial round it: added to
     * the dial's own, never laid over it — round each hour's dot, the dial
     * with the paint is nowhere darker than without it.
     */
    @Test
    fun `the paint's halo adds its light to the dial's`() {
        val with = clock(exhibit = true, level = 0.5)
        val lit = shot(with)
        val without = clock(exhibit = true, level = 0.5).apply { lume = false }
        val bare = shot(without)
        var looked = 0
        var darker = 0
        for (i in 0 until 12) {
            val dot = with.lumeHourForTest(i)
            val core = dot[2]
            for (y in (dot[1] - 2 * core).toInt()..(dot[1] + 2 * core).toInt()) for (x in (dot[0] - 2 * core).toInt()..(dot[0] + 2 * core).toInt()) {
                val d = Math.hypot((x + 0.5 - dot[0]).toDouble(), (y + 0.5 - dot[1]).toDouble())
                if (d < core * 1.25 || d > core * 1.9 || x !in 0 until side || y !in 0 until side) continue
                val a = lit[y * side + x]
                val b = bare[y * side + x]
                looked++
                if (Color.red(a) < Color.red(b) - 1 || Color.green(a) < Color.green(b) - 1 || Color.blue(a) < Color.blue(b) - 1) darker++
            }
        }
        println("MEASURE round the paint's dots: %d pixels looked at, %d darker with the paint than without".format(looked, darker))
        assertTrue(looked > 500)
        assertEquals("the halo laid over the dial", 0, darker)
    }

    /**
     * And the month beside the dial is told how much the dial keeps, after
     * the frame in which it changed.
     */
    @Test
    fun `the month is told how much the dial keeps`() {
        var told = -1f
        val view = clock(exhibit = true, level = 0.05).apply { onDialLeft = { told = it } }
        shot(view)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        println("MEASURE at a twentieth the dial keeps %.3f, and the month was told %.3f".format(Lume.dialLeft(0.05), told))
        assertEquals(Lume.dialLeft(0.05), told, 1e-6f)
    }

    /**
     * What is listened to: in the exhibit with the paint on, the screen's
     * brightness and not the light sensor — that is the glass's; with the
     * glass on as well, both; with neither, nothing.
     */
    @Test
    fun `in the exhibit the screen's brightness is listened to, and only that`() {
        System.setProperty(WINDOWS_VISIBLE, "true")
        val sensors = Shadows.shadowOf(context.getSystemService(SensorManager::class.java))
        val meter = ShadowSensor.newInstance(Sensor.TYPE_LIGHT)
        sensors.addSensor(meter)
        fun metering(): Boolean = sensors.getListeners().any { sensors.hasListener(it, meter) }
        Robolectric.buildActivity(Activity::class.java).use { c ->
            c.setup()
            val resolver = c.get().contentResolver
            fun watching(): Boolean = Shadows.shadowOf(resolver).getContentObservers(Settings.System.getUriFor(Ambience.BRIGHTNESS_FLOAT)).isNotEmpty()
            val view = ClockView(c.get()).apply { shakeDropEnabled = false }
            c.get().setContentView(view)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse(watching())
            view.lume = true
            assertFalse("the paint upright wants the screen's brightness", watching())
            view.exhibit = true
            assertTrue("the paint in the exhibit does not hear the screen's brightness", watching())
            assertFalse("the paint in the exhibit took the light sensor", metering())
            view.glassGlint = true
            assertTrue("the glass in the exhibit has no light sensor", metering())
            view.glassGlint = false
            assertFalse("the light sensor kept with the glass off", metering())
            assertTrue("the screen's brightness let go with the glass off", watching())
            view.exhibit = false
            assertFalse("the screen's brightness kept upright", watching())
            // The other way round: exhibited first, then the paint put on.
            view.lume = false
            view.exhibit = true
            assertFalse("exhibited without paint, and listening", watching())
            view.lume = true
            assertTrue("the paint put on in the exhibit, and not listening", watching())
        }
    }

    /**
     * "El analógico en modo horizontal pierde el glow in the dark." Through
     * the app itself, on its side at half past eleven with the paint on and
     * the night mode off: the dial is the exhibit's, dark for the night,
     * and its paint glows on it — measured on the dot at twelve against the
     * same dial with the paint taken off, and on the minute hand's strip
     * against the hand bare by its tip.
     */
    @Test
    fun `on its side the dial keeps its glow`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.LUME, true)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .commit()
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 13, 23, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val app = c.get()
            val dial = app.clockForTest()
            assertTrue("not on the stage on its side", app.exhibitForTest())
            assertTrue("the dial does not know it is exhibited", dial.exhibit)
            assertTrue("the dial is not dark for the paint's night", dial.theme.dimmed)
            assertTrue("the dial has no size", dial.width > 0 && dial.height > 0)
            fun shotOfIt(name: String): IntArray {
                val map = Bitmap.createBitmap(dial.width, dial.height, Bitmap.Config.ARGB_8888)
                map.eraseColor(0xFF000000.toInt())
                dial.draw(Canvas(map))
                save(map, name)
                return IntArray(dial.width * dial.height).also { map.getPixels(it, 0, dial.width, 0, 0, dial.width, dial.height) }
            }
            val dot = dial.lumeHourForTest(0)
            val on = dial.lumeOnForTest(ClockView.Hand.MINUTE)
            val off = dial.bareHandForTest(ClockView.Hand.MINUTE)
            fun at(map: IntArray, p: FloatArray) = map[p[1].toInt() * dial.width + p[0].toInt()]
            val lit = shotOfIt("exhibit-lume-app")
            dial.lume = false
            val bare = shotOfIt("exhibit-lume-app-bare")
            dial.lume = true
            val greener = Color.green(at(lit, dot)) - Color.green(at(bare, dot))
            val strip = at(lit, on)
            val hand = at(lit, off)
            println("MEASURE on its side at half past eleven: the dot at twelve %08x, %d greener than without the paint; the minute hand's strip %08x over the hand's %08x".format(at(lit, dot), greener, strip, hand))
            assertTrue("the dot at twelve does not glow on its side: $greener", greener > 60)
            assertTrue("the minute hand's strip is not brighter than the hand: %08x over %08x".format(strip, hand), Color.green(strip) > Color.green(hand) + 40)
        }
    }

    /** Saves [map] where the pictures go. */
    private fun save(map: Bitmap, name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        const val WINDOWS_VISIBLE = "robolectric.areWindowsMarkedVisible"
    }
}
