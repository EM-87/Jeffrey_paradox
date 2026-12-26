package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The hidden clock on its screen: how it is come to, that its lights are
 * where the electron is, that it is as big as it says, and what becomes of
 * it when somebody looks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ElectronScreenTest {

    private val context: android.content.Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val outDir = File("build/screenshots").apply { mkdirs() }

    /** Twenty past ten at night, and so many seconds. */
    private fun at(seconds: Double): Long = Calendar.getInstance().run {
        set(2026, Calendar.DECEMBER, 27, 22, 20, 0)
        set(Calendar.MILLISECOND, 0)
        timeInMillis + (seconds * 1000).toLong()
    }

    @Before
    fun stand() {
        TimeKeeper.standingAtForTest = at(20.0)
    }

    @After
    fun clean() {
        PhoneZone.goHome()
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
    }

    private fun onTheScreen(run: (ElectronActivity) -> Unit) = Robolectric.buildActivity(ElectronActivity::class.java).use { c ->
        c.setup()
        ShadowLooper.idleMainLooper()
        run(c.get())
    }

    private fun ElectronActivity.clock() = findViewById<ElectronClockView>(R.id.electron_clock)
    private fun ElectronActivity.text(id: Int) = findViewById<TextView>(id).text.toString()

    /** The dial as it is once it has worked its past out, on the page's ground. */
    private fun drawn(view: ElectronClockView): Bitmap {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var frames = 0
        do {
            map.eraseColor(view.context.getColor(R.color.app_background))
            view.draw(Canvas(map))
        } while (view.workingForTest() && ++frames < 400)
        assertTrue("its past is never done with", frames < 400)
        return map
    }

    private fun save(map: Bitmap, name: String) {
        File(outDir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${map.width}x${map.height}")
    }

    private fun light(c: Int) = Color.red(c) + Color.green(c) + Color.blue(c)

    /** Seven taps on the version, as it always was; and what is behind it is a clock. */
    @Test
    fun `seven taps on the version open it`() {
        Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
            val root = c.get().supportFragmentManager.fragments.first() as PreferenceFragmentCompat
            val version = root.findPreference<androidx.preference.Preference>("pref_version")!!
            repeat(6) {
                root.onPreferenceTreeClick(version)
                assertNull("it opened at tap ${it + 1}", shadowOf(c.get()).nextStartedActivity)
                if (it == 3) assertEquals("There is another clock 3 taps away", ShadowToast.getTextOfLatestToast())
            }
            assertEquals("There is another clock one tap away", ShadowToast.getTextOfLatestToast())
            root.onPreferenceTreeClick(version)
            assertEquals(ElectronActivity::class.java.name, shadowOf(c.get()).nextStartedActivity?.component?.className)
        }
    }

    /** At each second there is a light wherever the electron is, and none between; and on the dot there is one, on the minute's mark. */
    @Test
    fun `its lights are where the electron is`() = onTheScreen { a ->
        val view = a.clock()
        for (second in listOf(0, 12, 20, 23, 30)) {
            TimeKeeper.standingAtForTest = at(second + 0.05)
            val map = drawn(view)
            save(map, "electron-at-$second")
            val places = ElectronClock.PLACES[second]
            assertEquals("at second $second", places, view.lightsForTest(at(second.toDouble())))
            // The lights go round just outside the rim: their middles are white, and half way from one to the next it is as dark as the ground.
            val r = view.ringForTest() + 6.5f * view.unitForTest()
            fun look(turn: Double) = map.getPixel((view.width / 2f + r * sin(2 * PI * turn)).toInt(), (view.height / 2f - r * cos(2 * PI * turn)).toInt()).let(::light)
            val first = view.clock.minute.places(at(second.toDouble()).toDouble()).map { it.at }
            for (place in first) assertTrue("at second $second nothing at ${place * 60}: ${look(place)}", look(place) > 560)
            if (places < 12) for (place in first) assertTrue("at second $second something at ${(place + 0.5 / places) * 60}: ${look(place + 0.5 / places)}", look(place + 0.5 / places) < 200)
            if (second == 0) assertEquals("on the dot it is not on the 4", 20.0, first.single() * 60, 0.05)
        }
    }

    /** On the hour the muon is whole on the hour's number, and what it leaves down the red well points at it for a while. */
    @Test
    fun `the hour it has just struck is to be seen`() = onTheScreen { a ->
        val view = a.clock()
        for (minutes in listOf(0, 5, 10, 20, 40)) {
            TimeKeeper.standingAtForTest = at((minutes - 20) * 60 + 3.0)
            val map = drawn(view)
            save(map, "electron-hour-$minutes")
            if (minutes !in 5..20) continue
            // As deep as it is old, all round: where is it lightest?
            val r = view.ringOfHoursForTest() / (1 + (minutes * 60 + 3) / 576f)
            val turn = (0 until 360).maxByOrNull { a ->
                (-2..2).sumOf { d -> light(map.getPixel((view.width / 2f + (r + d) * sin(2 * PI * a / 360)).toInt(), (view.height / 2f - (r + d) * cos(2 * PI * a / 360)).toInt())) }
            }!!
            println("MEASURE $minutes minutes after ten what is left of it is lightest at ${turn / 30.0} of the dial")
            assertEquals("$minutes minutes after the hour", 10.0, turn / 30.0, 0.35)
        }
    }

    /** Forty-seven millimetres across and twenty-five, by what the phone says of its glass; put right by hand, by so much, and that is kept. */
    @Test
    fun `it is as big as it says`() {
        onTheScreen { a ->
            val view = a.clock()
            val mm = a.resources.displayMetrics.xdpi / 25.4f
            println("MEASURE on a glass %.0f points wide of %.0f to the inch the rings are %.2f and %.2f mm".format(view.width.toFloat(), a.resources.displayMetrics.xdpi, 2 * view.ringForTest() / mm, 2 * view.ringOfHoursForTest() / mm))
            assertEquals(47.02f, 2 * view.ringForTest() / mm, 0.02f)
            assertEquals(25.33f, 2 * view.ringOfHoursForTest() / mm, 0.02f)
            assertTrue(view.lifeSize())
            assertEquals(a.getString(R.string.electron_lead), a.text(R.id.electron_lead))
            assertEquals(View.VISIBLE, a.findViewById<View>(R.id.electron_fit).visibility)
            repeat(3) { a.findViewById<View>(R.id.electron_bigger).performClick() }
            assertEquals(47.02f * 1.0303f, 2 * view.ringForTest() / mm, 0.02f)
        }
        onTheScreen { a -> assertEquals("it was not kept", 1.0303f, a.clock().fit, 1e-3f) }
    }

    /** On a phone too narrow for it, it is as big as there is room for, and it says so and asks for no coin. */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun `where there is no room it says so`() = onTheScreen { a ->
        val view = a.clock()
        assertFalse(view.lifeSize())
        assertTrue("its figures are off the glass", view.ringForTest() + 43 * view.unitForTest() <= view.width / 2f)
        assertEquals(a.getString(R.string.electron_lead_small), a.text(R.id.electron_lead))
        assertEquals(a.getString(R.string.electron_no_room), a.text(R.id.electron_coin))
        assertEquals(View.GONE, a.findViewById<View>(R.id.electron_fit).visibility)
    }

    private fun tap(view: View, x: Float, y: Float, end: Int = MotionEvent.ACTION_UP): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val took = view.dispatchTouchEvent(down)
        down.recycle()
        if (took) MotionEvent.obtain(now, now + 30, end, x, y, 0).let { view.dispatchTouchEvent(it); it.recycle() }
        return took
    }

    /** What it is doing is said under it, and changes with the second; and once somebody has looked, what they found, until it is set right. */
    @Test
    @Config(qualifiers = "es-w411dp-h891dp-xxhdpi")
    fun `it says what it is doing, and what was found`() = onTheScreen { a ->
        assertEquals("22:20:20", a.text(R.id.electron_time))
        assertEquals("Está en 3 sitios a la vez.", a.text(R.id.electron_says))
        for ((second, words) in listOf(
            21 to "Está en 10 sitios a la vez.", 1 to "Está en 30 sitios a la vez. Parece primo, pero el 1 no cuenta.", 3 to "Está en 10 sitios a la vez. El 3 es primo, pero divide a 60.", 23 to "Está en 30 sitios a la vez. El 23 es primo.", 30 to "Entero otra vez, pero justo enfrente.",
            45 to "Está en 2 sitios a la vez.", 49 to "Está en 30 sitios a la vez. Parece primo, y es 7 × 7.", 60 to "En punto: está entero, y en su minuto."
        )) {
            TimeKeeper.standingAtForTest = at(second.toDouble())
            ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals(words, a.text(R.id.electron_says))
        }
        val view = a.clock()
        val middle = view.width / 2f
        TimeKeeper.standingAtForTest = at(83.0)
        assertFalse("a touch on the page outside it is taken", tap(view, 4f, 4f))
        tap(view, middle + view.ringForTest() * 0.8f, view.height / 2f, MotionEvent.ACTION_CANCEL)
        assertFalse("the page was moved, and it was taken for a look", view.clock.looked)
        tap(view, middle + view.ringForTest() * 0.8f, view.height / 2f)
        assertTrue(view.clock.looked)
        println("MEASURE looked at 23 seconds past: ${a.text(R.id.electron_says)}")
        assertTrue(a.text(R.id.electron_says).startsWith("Podía estar en muchos sitios"))
        assertEquals(a.getString(R.string.electron_set_right), a.text(R.id.electron_look))
        // A minute later it says that still: what is under it is not true of it any more.
        TimeKeeper.standingAtForTest = at(143.0)
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue(a.text(R.id.electron_says).startsWith("Podía estar en muchos sitios"))
        a.findViewById<View>(R.id.electron_look).performClick()
        assertFalse(view.clock.looked)
        assertEquals(a.getString(R.string.electron_right_again), a.text(R.id.electron_says))
        assertEquals(a.getString(R.string.electron_look), a.text(R.id.electron_look))
        assertEquals(1, view.lightsForTest(at(180.0)))
        // And the ring inside is the hours'.
        tap(view, middle, view.height / 2f + view.ringOfHoursForTest() * 0.5f)
        println("MEASURE and the hours: ${a.text(R.id.electron_says)}")
        assertTrue(a.text(R.id.electron_says).startsWith("Has mirado la aguja de las horas"))
    }

    /** Looked at on the dot it is whole: it says so, there is nothing to set right, and it goes on as it was. */
    @Test
    @Config(qualifiers = "es-w411dp-h891dp-xxhdpi")
    fun `looked at on the dot it is as if nobody had`() = onTheScreen { a ->
        val view = a.clock()
        TimeKeeper.standingAtForTest = at(60.0)
        view.lot = { 0.5 }
        a.findViewById<View>(R.id.electron_look).performClick()
        assertEquals("¡En punto! Estaba entero en el minuto 21, y ahí sigue. Es el único momento en que se puede mirar.", a.text(R.id.electron_says))
        assertFalse(view.clock.looked)
        assertEquals(a.getString(R.string.electron_look), a.text(R.id.electron_look))
        assertEquals(22.0, view.clock.minute.places(at(120.0).toDouble()).single().at * 60, 0.05)
        // What it says is only for a while: after it, what the electron is doing.
        TimeKeeper.standingAtForTest = at(72.0)
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("Está en 5 sitios a la vez.", a.text(R.id.electron_says))
    }

    /** From where a look found it it starts again, whole: what had been worked out of it after that is worked out afresh, and its lights change a second after the look. */
    @Test
    fun `from a look on it is another past`() = onTheScreen { a ->
        val view = a.clock()
        TimeKeeper.standingAtForTest = at(23.0)
        drawn(view)
        var where = 0.0
        view.onLooked = { where = it.at }
        view.lot = { 0.3 }
        view.lookAt(at(22.7))
        val map = drawn(view)
        // A tenth of a second after the look it has hardly come apart. That is two tenths ago, and so far down.
        val r = view.ringForTest() / (1 + 0.2f / 7f)
        fun light(turn: Double) = light(map.getPixel((view.width / 2f + r * sin(2 * PI * turn)).toInt(), (view.height / 2f - r * cos(2 * PI * turn)).toInt()))
        val near = (-20..20).map { light(where + it / 360.0) }.average()
        val far = (60..300).map { light(where + it / 360.0) }.average()
        println("MEASURE found at ${where * 60}: under the rim it is $near there and $far everywhere else")
        assertTrue("$near there and $far elsewhere", near > 3 * far)
        // Whole at the look, a second after it in thirty places; and at the seconds of the clock it is nothing in particular.
        assertEquals(1, view.lightsForTest(at(23.6)))
        assertEquals(30, view.lightsForTest(at(23.75)))
    }

    /** Taken to another country it is the hour there, with half an hour in it too where they have one. */
    @Test
    fun `in another country it is their hour`() = onTheScreen { a ->
        val view = a.clock()
        drawn(view)
        assertEquals(10.0, view.clock.hour.places(at(-20 * 60.0).toDouble()).single().at * 12, 0.05)
        PhoneZone.move("UTC")
        TimeKeeper.standingAtForTest = at(20.0)
        drawn(view)
        PhoneZone.move("Asia/Kolkata")
        drawn(view)
        // Twenty past ten at night is ten to four in the morning there: it was three o'clock fifty minutes ago.
        val now = TimeKeeper.phoneMs()
        assertEquals(3.0, view.clock.hour.places((now - (50 * 60 + 20) * 1000).toDouble()).single().at * 12, 0.05)
        assertEquals(51.0, view.clock.minute.places((now + 40_000).toDouble()).single().at * 60, 0.05)
    }

    /** With the page moved on it does nothing, since nobody can see it; and as soon as it comes back it is on time. */
    @Test
    fun `off the glass it rests`() = onTheScreen { a ->
        val view = a.clock()
        val page = a.findViewById<androidx.core.widget.NestedScrollView>(R.id.electron_page)
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        page.scrollTo(0, view.bottom + 40)
        view.draw(Canvas(map))
        assertEquals("it is drawn where nobody sees it", 0, map.getPixel(view.width / 2, (view.height / 2f - view.ringForTest()).toInt()))
        shadowOf(view).clearWasInvalidated()
        page.scrollTo(0, 0)
        // Said by the window as it draws, which here it does not do by itself.
        android.view.ViewTreeObserver::class.java.getDeclaredMethod("dispatchOnScrollChanged").apply { isAccessible = true }.invoke(view.viewTreeObserver)
        assertTrue("it does not wake", shadowOf(view).wasInvalidated())
        view.draw(Canvas(map))
        assertTrue(light(map.getPixel(view.width / 2, (view.height / 2f - view.ringForTest()).toInt())) > 200)
    }

    /** Out of twelve, where the clock is, with the half of the day after the seconds. */
    @Test
    fun `the hour under it is written as the clock writes it`() {
        prefs.edit().putBoolean(Prefs.HOUR_24, false).commit()
        onTheScreen { a -> assertEquals("10:20:20 PM", a.text(R.id.electron_time).replace('\u202F', ' ')) }
    }

    /** With another app in front it says nothing; and with the phone turned round it is not built again, as if nobody had looked. */
    @Test
    fun `it rests with the page away, and is turned with the phone`() = Robolectric.buildActivity(ElectronActivity::class.java).use { c ->
        c.setup()
        val a = c.get()
        c.pause().stop()
        TimeKeeper.standingAtForTest = at(23.0)
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("22:20:20", a.text(R.id.electron_time))
        c.start().resume()
        assertEquals("22:20:23", a.text(R.id.electron_time))
        val turns = context.packageManager.getActivityInfo(android.content.ComponentName(context, ElectronActivity::class.java), 0).configChanges
        assertTrue(turns and android.content.pm.ActivityInfo.CONFIG_ORIENTATION != 0 && turns and android.content.pm.ActivityInfo.CONFIG_SCREEN_SIZE != 0)
    }

    /** The pictures by the words: five lights and one, the hands of a second, and the primes in gold with the two that are not in red. */
    @Test
    fun `the pictures are of what is said`() = onTheScreen { a ->
        fun of(id: Int): Pair<ElectronFigure, Bitmap> = a.findViewById<ElectronFigure>(id).let { it to Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888).also { map -> it.draw(Canvas(map)) } }
        val dp = a.resources.displayMetrics.density
        val (seconds, dials) = of(R.id.electron_seconds)
        val each = seconds.width / 4f
        for ((i, places) in listOf(1, 5, 3, 1).withIndex()) {
            // Round the ring, how many times it goes from no light to a light.
            val on = (0 until 720).map { k ->
                val t = 2 * PI * k / 720
                val c = dials.getPixel((each * (i + 0.5f) + (each * 0.34f + 2.2f * dp) * sin(t)).toInt(), (each * 0.5f - (each * 0.34f + 2.2f * dp) * cos(t)).toInt())
                light(c) > 330
            }
            assertEquals("at second ${ElectronFigure.MOMENTS[i]}", places, on.indices.count { on[it] && !on[(it + 719) % 720] })
        }
        a.findViewById<SeekBar>(R.id.electron_moment).progress = 30
        val (figure, hands) = of(R.id.electron_hands)
        val one = figure.width / 10f
        for (n in 1..10) {
            fun at(up: Float) = light(hands.getPixel((one * (n - 0.5f)).toInt(), (one * 0.5f - up * one).toInt()))
            assertEquals("hand $n at second 30", n % 2 == 0, at(0.25f) > at(-0.25f))
        }
        val (table, primes) = of(R.id.electron_primes)
        val cell = table.width / 12f
        for (s in 0 until 60) {
            val c = primes.getPixel((cell * (s % 12) + 3.5f * dp).toInt(), (cell * (s / 12 + 0.5f)).toInt())
            val gold = Color.red(c) > 200 && Color.green(c) > 150
            val red = Color.red(c) > 150 && Color.green(c) < 100
            assertEquals("$s in gold", s > 5 && ElectronClock.prime(s), gold)
            assertEquals("$s in red", s == 1 || s == 49, red)
        }
    }

    /** The hands under its slider, and what is to be seen in them. */
    @Test
    @Config(qualifiers = "es-w411dp-h891dp-xxhdpi")
    fun `the hands say how often they repeat`() = onTheScreen { a ->
        val bar = a.findViewById<SeekBar>(R.id.electron_moment)
        for ((second, words) in listOf(
            0 to "Segundo 0. Todas arriba: el electrón está entero.",
            12 to "Segundo 12. El dibujo se repite de 5 en 5: está en 5 sitios.",
            20 to "Segundo 20. El dibujo se repite de 3 en 3: está en 3 sitios.",
            30 to "Segundo 30. Una abajo, otra arriba, y así todas: está entero, pero justo enfrente.",
            60 to "Segundo 60. Todas arriba: el electrón está entero."
        )) {
            bar.progress = second
            assertEquals(words, a.text(R.id.electron_repeats))
            assertEquals(second, a.findViewById<ElectronFigure>(R.id.electron_hands).second)
        }
        bar.progress = 23
        println("MEASURE ${a.text(R.id.electron_repeats)}")
        assertTrue("30 sitios" in a.text(R.id.electron_repeats))
    }

    /** All of it, for somebody to look at; and nothing of it is wider than the page. */
    private fun wholePage(name: String) = onTheScreen { a ->
        val page = (a.findViewById<android.view.ViewGroup>(R.id.electron_page)).getChildAt(0) as android.view.ViewGroup
        drawn(a.clock())
        for (i in 0 until page.childCount) page.getChildAt(i).let { assertTrue("${it.id} is off the page", it.left >= 0 && it.right <= page.width) }
        val map = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        map.eraseColor(a.getColor(R.color.app_background))
        page.draw(Canvas(map))
        save(map, name)
    }

    /** What heads each part of the page is a heading to whoever goes through it by ear. */
    @Test
    fun `its headings are said to be headings`() = onTheScreen { a ->
        val page = a.findViewById<android.view.ViewGroup>(R.id.electron_page).getChildAt(0) as android.view.ViewGroup
        val headings = (0 until page.childCount).map(page::getChildAt)
            .filter { AccessibilityNodeInfoCompat.wrap(it.createAccessibilityNodeInfo()).isHeading }
        val said = listOf(
            R.string.electron_title, R.string.electron_read_title, R.string.electron_why_title,
            R.string.electron_primes_title, R.string.electron_size_title, R.string.electron_spoilt_title, R.string.electron_true_title
        ).map(a::getString)
        assertEquals(said, headings.map { (it as TextView).text.toString() })
    }

    @Test
    @Config(qualifiers = "es-w411dp-h891dp-xxhdpi")
    fun `the page in Spanish`() = wholePage("electron-page-es")

    @Test
    fun `the page in English`() = wholePage("electron-page-en")

    /** The page is dark by day too: its lights are lights. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun `it is dark by day`() = onTheScreen { a ->
        assertTrue(light(a.getColor(R.color.app_background)) < 150)
        assertTrue(hypot(a.clock().width.toFloat(), 0f) > 0)
    }
}
