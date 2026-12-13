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
 * se vean los puntos." The paint gives what such paint gives, measured —
 * see [Lume.CANDELAS] — and the screen gives it back as far as it can;
 * the dial round it goes down from a tenth of the screen's brightness to
 * nothing at a hundredth.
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
    }

    /** Eight minutes past ten and a quarter: no hand near twelve. */
    private fun at(): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 13, 22, 8, 15)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Ten minutes into the night. */
    private val charged = 600_000L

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
     * The paint's light just charged: the measurements — 0.690, 0.350 and
     * 0.050 cd/m² at five, ten and sixty minutes — over the curve's own
     * shape at those times, their geometric mean. And how near the shape
     * comes to each.
     */
    @Test
    fun `the paint gives what such paint is measured to give`() {
        val minutes = doubleArrayOf(5.0, 10.0, 60.0)
        val measured = doubleArrayOf(0.690, 0.350, 0.050)
        fun shape(m: Double) = (1.0 + m * 60_000.0 / 90_000.0).pow(-1.1)
        val worked = exp(minutes.indices.sumOf { ln(measured[it] / shape(minutes[it])) } / minutes.size)
        println("MEASURE the paint just charged: %.4f cd/m², worked out %.4f".format(Lume.CANDELAS, worked))
        assertEquals(worked, Lume.CANDELAS, 1e-9)
        for (i in minutes.indices) {
            val given = Lume.candelas((minutes[i] * 60_000).toLong())
            println("MEASURE at %.0f minutes: %.3f cd/m², measured %.3f".format(minutes[i], given, measured[i]))
            assertEquals("at ${minutes[i]} minutes", 1.0, given / measured[i], 0.12)
        }
    }

    /**
     * The screen gives the paint's candelas back while it can: a pixel of
     * [Lume.onScreen], its light by Rec. 709 times the screen's white,
     * comes to what was asked, to within its rounding; and where the
     * screen's white is too little for it, the paint's full colour.
     */
    @Test
    fun `the screen gives the paint's candelas back while it can`() {
        val full = luminance(Lume.COLOUR)
        var worst = 0.0
        for (nits in doubleArrayOf(500.0, 201.2, 51.8, 15.0, 6.98, 2.0)) {
            for (candelas in doubleArrayOf(3.24, 1.0, 0.344, 0.054)) {
                val p = Lume.onScreen(candelas, nits)
                if (candelas >= nits * full) {
                    assertEquals("at $nits nits, $candelas cd/m² is more than the screen has", Lume.COLOUR, p)
                    continue
                }
                val given = luminance(p) * nits
                // A pixel is a whole number in each channel: within half a
                // step of the green that carries most of the light.
                val g = Color.green(p)
                val step = (linear(minOf(255, g + 1)) - linear(maxOf(0, g - 1))) / 2 * 0.7152 * nits
                worst = maxOf(worst, abs(given - candelas) / step)
                assertEquals("at $nits nits, $candelas cd/m²", candelas, given, step)
            }
        }
        println("MEASURE the paint on screen against what was asked: at worst %.2f of a step of its green".format(worst))
        assertEquals(0.0, Lume.dialLeft(0.005).toDouble(), 0.0)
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

    /**
     * In the exhibit at night the paint keeps its candelas as the screen
     * goes down: the dot on twelve, its light by the pixel times the
     * screen's white, is the paint's ten minutes into the night at every
     * level the screen can give it at — and at the bottom of the slider,
     * where it cannot, as much as the screen has.
     */
    @Test
    fun `in the exhibit the paint keeps its candelas as the screen goes down`() {
        val want = Lume.candelas(charged)
        for (level in doubleArrayOf(0.6, 0.2, 0.05, 0.02, 0.0)) {
            val view = clock(exhibit = true, level = level)
            val p = shot(view, "exhibit-lume-%.2f".format(level))[twelve(view)]
            val nits = Surroundings.screenNits(level)
            val given = luminance(p) * nits
            println("MEASURE the screen at %.2f, %.1f nits: the paint's dot %08x gives %.3f cd/m², the paint %.3f".format(level, nits, p, given, want))
            if (want < nits * luminance(Lume.COLOUR)) {
                assertEquals("not the paint's candelas at $level", want, given, want * 0.05)
            } else {
                assertEquals("not as much as the screen has at $level", luminance(Lume.COLOUR) * nits, given, 0.05 * nits)
            }
        }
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
        // And upright at night the paint is as it was, as strong as the eye
        // takes its glow — not the few candelas it gives, which on a screen
        // half up are hardly a level of its green.
        val upright = clock(exhibit = false, level = 0.5)
        val p = shot(upright)[twelve(upright)]
        val exhibited = clock(exhibit = true, level = 0.5)
        val q = shot(exhibited)[twelve(exhibited)]
        println("MEASURE the paint's dot with the screen half up: upright %08x, in the exhibit %08x".format(p, q))
        assertTrue("upright the paint is not as the eye takes it", Color.green(p) > 100)
        assertTrue("in the exhibit the paint is not its candelas", Color.green(q) < 20)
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

    companion object {
        const val WINDOWS_VISIBLE = "robolectric.areWindowsMarkedVisible"
    }
}
