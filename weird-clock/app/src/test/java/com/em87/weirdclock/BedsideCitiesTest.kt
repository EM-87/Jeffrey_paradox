package com.em87.weirdclock

import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The other cities on the digits with the screen to themselves.
 *
 * "No debería figurar el reloj mundial, o al menos no debería descentrar
 * el reloj principal ya que lo alza, o tan solo debería aparecer con un
 * fade si se reduce el tamaño pellizcando." The ladder of cities was part
 * of the block that was centred, so it lifted the time out of the middle
 * of the screen. Now the time is in the middle as it comes, with no
 * ladder; pinched small enough for the two of them to fit, the ladder
 * comes in under it, fading in as it rises from the foot of the screen,
 * and the pair are centred together. Measured on the rows as drawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BedsideCitiesTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val w = 2673
    private val h = 1233

    /**
     * One sheet to draw on, cleared each time: a picture of a screen this
     * size is thirteen megabytes held outside the heap, and the fade is
     * looked for at hundreds of sizes.
     */
    private val sheet: android.graphics.Bitmap by lazy {
        android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    }

    /** [view] drawn on the sheet, which is handed back. */
    private fun drawn(view: View): android.graphics.Bitmap {
        sheet.eraseColor(0)
        view.draw(android.graphics.Canvas(sheet))
        return sheet
    }

    private val tokyo = WorldClocks.City("Asia/Tokyo")
    private val lima = WorldClocks.City("America/Lima")
    private val sydney = WorldClocks.City("Australia/Sydney")

    private fun digits(cities: List<WorldClocks.City>, full: Boolean = true, zoom: Float = 1f): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            style = DigitStyle.SEGMENT
            hour24 = true
            fullScreen = full
            this.cities = cities
            bedsideZoom = zoom
            atMs = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.AUGUST, 27, 18, 19, 44)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }.also { drawn(it) }

    /** The middle of the time's row as drawn, from the top. */
    private fun middleOfTheTime(view: DigitalClockView): Float {
        val row = view.rowDrawnForTest("t")!!
        return (row.first + row.second) / 2f
    }

    /**
     * As it comes, with cities or without, the time is in the middle of
     * the screen and no city is drawn: the ladder lifted it before, by
     * half its own height.
     */
    @Test
    fun `as it comes the time is in the middle, cities or none, and no city is drawn`() {
        val bare = digits(emptyList())
        assertEquals("the time not in the middle", h / 2f, middleOfTheTime(bare), 1f)
        // One city, which very nearly fits under the clock as it comes,
        // and three, which do not.
        for (cities in listOf(listOf(tokyo), listOf(tokyo, lima, sydney))) {
            val with = digits(cities)
            println("MEASURE the time's middle on a screen $h tall: %.1f with no cities, %.1f with ${cities.size}".format(middleOfTheTime(bare), middleOfTheTime(with)))
            assertEquals("${cities.size}: the cities lifted the time", middleOfTheTime(bare), middleOfTheTime(with), 0.5f)
            assertEquals("${cities.size}: the cities shrank the time", bare.rowDrawnForTest("t")!!.second - bare.rowDrawnForTest("t")!!.first,
                with.rowDrawnForTest("t")!!.second - with.rowDrawnForTest("t")!!.first, 0.5f)
            assertEquals("${cities.size}: a city faded in as it comes", 0f, with.ladderShownForTest(), 0f)
            assertNull("${cities.size}: a city drawn as it comes", with.rowDrawnForTest("w${tokyo.tzId}"))
        }
    }

    /**
     * Pinched as small as it goes, one city fits under it: in full, on the
     * screen, under the time, and the two centred together.
     */
    @Test
    fun `pinched small the city comes in under the time, and the two are centred`() {
        val view = digits(listOf(tokyo), zoom = DigitalClockView.BEDSIDE_ZOOM_LEAST)
        assertEquals("the city not in full", 1f, view.ladderShownForTest(), 0f)
        val time = view.rowDrawnForTest("t")!!
        val city = view.rowDrawnForTest("w${tokyo.tzId}")
        assertNotNull("the city not drawn", city)
        println("MEASURE pinched to the least: the time ${time.first}..${time.second}, the city ${city!!.first}..${city.second}, on $h")
        assertTrue("the city over the time", city.first > time.second)
        assertTrue("the city off the foot of the screen", city.second < h)
        // The pair centred: as much room over the time as under the city.
        assertEquals("not centred together", time.first, h - city.second, 2f)
        assertTrue("the time still in the middle with a city under it", middleOfTheTime(view) < h / 2f - 1f)
    }

    /**
     * And between the two, a fade: pinched by stages from as it comes to
     * the least, the ladder is never less shown than at the stage before,
     * goes from none to all of it, and passes through some of it — it
     * comes in, it does not switch on — and the time rises only as far as
     * it does.
     */
    @Test
    fun `pinched by stages the city fades in, and the time rises with it`() {
        var was = -1f
        var some = false
        val steps = 40
        for (i in 0..steps) {
            val zoom = 1f - (1f - DigitalClockView.BEDSIDE_ZOOM_LEAST) * i / steps
            val view = digits(listOf(tokyo), zoom = zoom)
            val shown = view.ladderShownForTest()
            assertTrue("less shown pinched smaller: $shown after $was at $zoom", shown >= was - 1e-6f)
            if (shown > 0.05f && shown < 0.95f) some = true
            val time = view.rowDrawnForTest("t")!!
            if (shown == 0f) {
                assertEquals("the time off the middle with no city shown, at $zoom", h / 2f, middleOfTheTime(view), 1f)
            } else {
                // Centred on as much of the ladder as is shown: the room
                // over the time is the room under that much of it.
                val ladder = view.rowDrawnForTest("w${tokyo.tzId}")!!.second - time.second
                assertEquals("the pair not centred on what is shown, at $zoom", h.toFloat(), time.first + time.second + shown * ladder, 2f)
            }
            was = shown
        }
        assertEquals("never all of it", 1f, was, 0f)
        assertTrue("switched on, not faded in", some)
    }

    /**
     * Let go part way through the fade, the clock does not stay with the
     * cities half in and cut by the foot of the screen: it settles to the
     * nearer of the two — none of them or all of them — and what is
     * written down is the size it settled at.
     */
    @Test
    fun `let go part way, it settles to none of the cities or all of them`() {
        fun shownAt(zoom: Float) = digits(listOf(tokyo), zoom = zoom).ladderShownForTest()
        val zooms = (0..200).map { 1f - (1f - DigitalClockView.BEDSIDE_ZOOM_LEAST) * it / 200f }
        val little = zooms.first { shownAt(it) in 0.1f..0.45f }
        val most = zooms.first { shownAt(it) in 0.55f..0.9f }
        for ((zoom, all) in listOf(little to false, most to true)) {
            val view = digits(listOf(tokyo), zoom = zoom)
            var written = -1f
            view.onBedsideZoomed = { written = it }
            val was = view.ladderShownForTest()
            view.pinchEndedForTest()
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            drawn(view)
            println("MEASURE let go at %.3f with %.2f of the city shown: settled at %.3f with %.2f".format(zoom, was, view.bedsideZoomDrawnForTest(), view.ladderShownForTest()))
            assertEquals("let go at $zoom with $was shown", if (all) 1f else 0f, view.ladderShownForTest(), 1e-3f)
            assertEquals("not what was written down", view.bedsideZoomDrawnForTest(), written, 1e-4f)
            if (!all) assertNull("a city still said to be drawn", view.rowDrawnForTest("w${tokyo.tzId}"))
            assertTrue("it went the wrong way", if (all) view.bedsideZoomDrawnForTest() < zoom else view.bedsideZoomDrawnForTest() > zoom)
        }
        // And let go where nothing was fading, nothing moves.
        val still = digits(listOf(tokyo), zoom = 1f)
        var written = -1f
        still.onBedsideZoomed = { written = it }
        still.pinchEndedForTest()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(1f, written, 0f)
        assertEquals(1f, still.bedsideZoom, 0f)
    }

    /**
     * With the next alarm on the screen too, the alarm is the time's — in
     * the block that is centred, right under it — and the ladder comes in
     * under both of them.
     */
    @Test
    fun `the next alarm stays with the time and the cities come in under it`() {
        val view = digits(listOf(tokyo), zoom = DigitalClockView.BEDSIDE_ZOOM_LEAST).apply {
            nextAlarmMs = atMs!! + 9 * 3_600_000L
        }.also { drawn(it) }
        val time = view.rowDrawnForTest("t")!!
        val alarm = view.rowDrawnForTest("a")
        assertNotNull("no alarm line", alarm)
        val city = view.rowDrawnForTest("w${tokyo.tzId}")!!
        println("MEASURE with the next alarm: the time ${time.first}..${time.second}, the alarm ${alarm!!.first}..${alarm.second}, the city ${city.first}..${city.second}")
        assertTrue("the alarm not under the time", alarm.first > time.second)
        assertTrue("the city not under the alarm", city.first > alarm.second)
        assertTrue("the city off the screen", city.second < h)
        // And as it comes, the time and its alarm centred together, no city.
        val big = digits(listOf(tokyo)).apply {
            nextAlarmMs = atMs!! + 9 * 3_600_000L
        }.also { drawn(it) }
        val t = big.rowDrawnForTest("t")!!
        val a = big.rowDrawnForTest("a")!!
        assertEquals("the time and its alarm not centred together", t.first, h - a.second, 2f)
    }

    /**
     * The fade is a fade on the glass: part way in, the cities' lit bars
     * are as much fainter than all the way in as they are shown.
     */
    @Test
    fun `part way in the cities are drawn fainter`() {
        fun litOfTheCity(view: DigitalClockView): Int {
            val map = drawn(view)
            val row = view.rowDrawnForTest("w${tokyo.tzId}")!!
            var most = 0
            for (y in maxOf(0, row.first.toInt())..minOf(h - 1, row.second.toInt())) {
                for (x in 0 until w) most = maxOf(most, android.graphics.Color.green(map.getPixel(x, y)))
            }
            return most
        }
        val zooms = (0..200).map { 1f - (1f - DigitalClockView.BEDSIDE_ZOOM_LEAST) * it / 200f }
        val part = zooms.first { digits(listOf(tokyo), zoom = it).ladderShownForTest() in 0.3f..0.5f }
        val partly = digits(listOf(tokyo), zoom = part)
        val shown = partly.ladderShownForTest()
        val faint = litOfTheCity(partly)
        val full = litOfTheCity(digits(listOf(tokyo), zoom = DigitalClockView.BEDSIDE_ZOOM_LEAST))
        // The ground, from a corner of the glass where nothing is drawn.
        val ground = android.graphics.Color.green(drawn(partly).getPixel(4, 4))
        println("MEASURE the city's brightest green: %d all the way in, %d with %.2f of it shown, on a ground of %d".format(full, faint, shown, ground))
        assertEquals("not faded as shown", ground + shown * (full - ground), faint.toFloat(), 0.06f * full)
    }

    /** Taken hold of again while it settles, the fingers have it: the settling stops where it is. */
    @Test
    fun `taken hold of while it settles, it stops there`() {
        val zooms = (0..200).map { 1f - (1f - DigitalClockView.BEDSIDE_ZOOM_LEAST) * it / 200f }
        val most = zooms.first { digits(listOf(tokyo), zoom = it).ladderShownForTest() in 0.55f..0.9f }
        val view = digits(listOf(tokyo), zoom = most)
        view.pinchEndedForTest()
        val settling = view.zoomSettlingForTest()
        assertNotNull("not settling", settling)
        assertTrue("not settling for long", settling!!.running)
        // Run by hand to a fifth of the way: a frame in a test is not a frame on a phone.
        settling.standAtForTest(settling.lastsMs / 5)
        var written = -1f
        view.onBedsideZoomed = { written = it }
        val e = android.view.MotionEvent.obtain(0L, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_DOWN, w / 2f, h / 2f, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
        val held = view.bedsideZoom
        println("MEASURE let go at %.3f, taken hold of at %.3f".format(most, held))
        assertTrue("it had not begun to settle", held < most)
        assertTrue("it went on settling under the finger", !settling.running)
        assertNull(view.zoomSettlingForTest())
        assertEquals("the size it was stopped at is not written down", held, written, 0f)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("it went on settling under the finger", held, view.bedsideZoom, 0f)
    }

    /** Pictures of the three: as it comes, half way in, and in. */
    @Test
    fun `shot as it comes, coming in, and in`() {
        val dir = java.io.File("build/screenshots").apply { mkdirs() }
        for ((name, zoom) in listOf("as-it-comes" to 1f, "coming-in" to 0.8f, "in" to DigitalClockView.BEDSIDE_ZOOM_LEAST)) {
            val view = digits(listOf(tokyo, lima), zoom = zoom)
            val map = drawn(view)
            java.io.File(dir, "bedside-cities-$name.png").outputStream().use { map.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT bedside-cities-$name ${w}x$h at $zoom: %.2f of the ladder".format(view.ladderShownForTest()))
        }
    }

    /**
     * And eased at both ends: it begins and finishes without a jolt — a
     * twentieth of the way into the fade there is less than a hundredth
     * of the ladder, and a twentieth from its end more than ninety-nine
     * hundredths. Faded at an even rate, it would start and stop dead at
     * five hundredths.
     */
    @Test
    fun `the fade begins and ends without a jolt`() {
        fun shownAt(zoom: Float) = digits(listOf(tokyo), zoom = zoom).ladderShownForTest()
        val zooms = (0..400).map { 1f - (1f - DigitalClockView.BEDSIDE_ZOOM_LEAST) * it / 400f }
        val none = zooms.last { shownAt(it) == 0f }
        val all = zooms.first { shownAt(it) == 1f }
        val early = shownAt(none - 0.05f * (none - all))
        val late = shownAt(none - 0.95f * (none - all))
        println("MEASURE the fade from %.4f to %.4f: %.4f of it a twentieth in, %.4f a twentieth from the end".format(none, all, early, late))
        assertTrue("began with a jolt: $early", early in 0f..0.01f)
        assertTrue("ended with a jolt: $late", late in 0.99f..1f)
    }

    /** On the card the ladder is the card's, as it always was: shown, and the block centred with it. */
    @Test
    fun `on the card the cities are under the time as they were`() {
        val view = digits(listOf(tokyo, lima), full = false)
        assertEquals(1f, view.ladderShownForTest(), 0f)
        assertNotNull(view.rowDrawnForTest("w${lima.tzId}"))
        assertTrue("the time centred alone on the card", middleOfTheTime(view) < h / 2f - 1f)
    }
}
