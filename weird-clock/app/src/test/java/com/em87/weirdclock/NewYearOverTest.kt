package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import org.robolectric.shadows.ShadowAudioTrack
import org.robolectric.shadows.ShadowSensor
import java.io.File
import java.time.Duration
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The last night of a year over the clocks that have no hands — see [NewYearView]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewYearOverTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private var midnight = 0L

    /** A loudspeaker takes its time to say what it is given: without one the bells of a minute are over in a moment. */
    private val held = CountDownLatch(1)
    private val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _, _, _ -> held.await(120, TimeUnit.SECONDS) }

    @Before
    fun setUp() {
        ShadowAudioTrack.addAudioDataListener(listener)
        PhoneZone.move("Europe/Madrid")
        midnight = GregorianCalendar().run { clear(); set(2027, Calendar.JANUARY, 1); timeInMillis }
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .commit()
        AlarmStore.forget()
    }

    @After
    fun tearDown() {
        ChimePlayer.silencePeal()
        held.countDown()
        ShadowAudioTrack.removeAudioDataListener(listener)
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        PhoneZone.goHome()
    }

    private fun at(h: Int, m: Int, s: Int = 0): Long =
        ((h * 60L + m) * 60 + s) * 1000 - if (h >= 12) 86_400_000L else 0L

    private fun up(face: Face, since: Long, look: (MainActivity) -> Unit) {
        prefs.edit().putString(Prefs.FACE, face.key).commit()
        TimeKeeper.standingAtForTest = midnight + since
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            go(c.get(), 1.5)
            look(c.get())
        }
    }

    private var map: Bitmap? = null

    /**
     * The screen's frames for [seconds], drawn as a screen would. Of a
     * length that goes into a second, or what is asked for on the next
     * one comes while the clock is still standing at the last frame.
     */
    private fun go(app: MainActivity, seconds: Double, frame: Long = 50L): Bitmap {
        val root = app.window.decorView
        val shot = map?.takeIf { it.width == root.width } ?: Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { map = it }
        repeat((seconds * 1000 / frame).toInt()) {
            TimeKeeper.standingAtForTest = TimeKeeper.standingAtForTest!! + frame
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(frame))
            root.draw(Canvas(shot))
        }
        return shot
    }

    @Test
    fun `a sheet of them to look at`() {
        val faces = listOf(Face.DIGITAL, Face.SUNDIAL, Face.HEMISPHERE)
        val whens = listOf(at(23, 55, 10), -9_000L, PuertaDelSol.strokeMs(5) - 6_000L, at(0, 0, 31))
        val wide = 411
        val tall = 891
        val sheet = Bitmap.createBitmap(wide * whens.size, tall * faces.size, Bitmap.Config.ARGB_8888)
        val on = Canvas(sheet)
        for ((j, face) in faces.withIndex()) for ((i, since) in whens.withIndex()) up(face, since) { app ->
            val shot = go(app, 3.0)
            on.drawBitmap(
                shot, null, android.graphics.Rect(i * wide, j * tall, (i + 1) * wide, (j + 1) * tall),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "nochevieja-otras.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** On its side, as a clock that is put up to be looked at. */
    @Test
    @Config(qualifiers = "es-w891dp-h411dp-land-mdpi")
    fun `a sheet of them on their side`() {
        val whens = listOf(at(23, 55, 10), PuertaDelSol.strokeMs(5) - 6_000L, at(0, 0, 41))
        val sheet = Bitmap.createBitmap(891, 411 * without.size * whens.size, Bitmap.Config.ARGB_8888)
        val on = Canvas(sheet)
        for ((j, face) in without.withIndex()) for ((i, since) in whens.withIndex()) up(face, since) { app ->
            on.drawBitmap(go(app, 3.0), 0f, (j * whens.size + i) * 411f, null)
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "nochevieja-tumbados.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** There they stand in a row, that is filled and eaten as it is read. */
    @Test
    @Config(qualifiers = "es-w891dp-h411dp-land-mdpi")
    fun `on their side the twelve are in a row, and go from the first to the last`() {
        for (face in without) {
            up(face, at(23, 55, 10)) { app -> assertEquals("$face", (0..7).toList(), bunch(app, go(app, 0.2))) }
            up(face, at(23, 59, 40)) { app -> assertEquals("$face", (0..11).toList(), bunch(app, go(app, 0.2))) }
            up(face, PuertaDelSol.strokeMs(5) - 1_600L) { app ->
                assertEquals("$face", (4..11).toList(), bunch(app, go(app, 0.05)))
                assertEquals("$face", (5..11).toList(), bunch(app, go(app, 0.5)))
            }
        }
    }

    /** What is rehearsed is on every face; and the digits, that tell the second, go there and come back. */
    @Test
    fun `it is rehearsed on all of them`() {
        for (face in without) {
            MainActivity.rehearsalAsked = true
            up(face, -9 * 86_400_000L + 512L) { app ->
                assertTrue("$face", app.yearAheadForTest() > 0L)
                assertEquals("not by whole seconds", 0L, app.yearAheadForTest() % 1_000L)
                assertTrue(over(app).kept)
                app.digitalForTest()?.let { assertEquals(app.yearAheadForTest(), it.aheadMs) }
                go(app, 10.0, 100L)
                assertTrue("in silence on the $face", ChimePlayer.ringingTheYear())
                assertEquals("$face", (0..11).toList(), bunch(app, go(app, 0.2)))
                go(app, 9.0, 250L)
                assertEquals("Los cuartos: ¡todavía no!", over(app).saidForTest)
                go(app, 60.0, 250L)
                assertEquals("the year it is, and not the one that comes", "¡Feliz 2027!", over(app).saidForTest)
                assertEquals("$face", 0L, app.yearAheadForTest())
                app.digitalForTest()?.let { assertEquals(0L, it.aheadMs) }
                go(app, 3.0)
                assertNull("snow on the $face after it", over(app).snowForTest())
            }
        }
    }

    private fun over(app: MainActivity): NewYearView = app.findViewById(R.id.new_year_view)

    private val without = listOf(Face.DIGITAL, Face.SUNDIAL, Face.HEMISPHERE)

    /** Which places of the bunch have a grape in them, from the end of it up. */
    private fun bunch(app: MainActivity, shot: Bitmap): List<Int> {
        val view = over(app)
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        return (0 until 12).filter { n ->
            val (x, y) = view.placeForTest(n)
            // More of it than what a flake in front of it hides, or the snow it stands in.
            (0 until 49).count { k ->
                val c = shot.getPixel((x + at[0]).toInt() + 2 * (k % 7 - 3), (y + at[1]).toInt() + 2 * (k / 7 - 3))
                Color.green(c) > 110 && Color.green(c) > Color.blue(c) + 40 && Color.green(c) >= Color.red(c)
            } >= 20
        }
    }

    @Test
    fun `the bunch fills from its shoulders down, one a minute, and is eaten from its end up`() {
        for (face in without) {
            up(face, at(23, 47, 20)) { app -> assertEquals("$face", emptyList<Int>(), bunch(app, go(app, 0.2))) }
            // Five to: the eighth has just come.
            up(face, at(23, 55, 10)) { app -> assertEquals("$face", (4..11).toList(), bunch(app, go(app, 0.2))) }
            up(face, at(23, 59, 40)) { app -> assertEquals("$face", (0..11).toList(), bunch(app, go(app, 0.2))) }
            up(face, PuertaDelSol.strokeMs(5) - 1_600L) { app ->
                assertEquals("$face", (4..11).toList(), bunch(app, go(app, 0.05)))
                assertEquals("$face", (5..11).toList(), bunch(app, go(app, 0.5)))
            }
            up(face, at(0, 1)) { app -> assertEquals("$face", emptyList<Int>(), bunch(app, go(app, 0.2))) }
        }
    }

    @Test
    fun `the dial has none over it, and the others have their snow`() {
        up(Face.ANALOG, at(18, 0)) { app ->
            assertNull(app.findViewById<View>(R.id.new_year_view))
            assertNotNull(app.clockForTest().snowForTest())
        }
        for (face in without) {
            up(face, at(18, 0)) { app ->
                val view = over(app)
                val snow = view.snowForTest()!!
                go(app, 1.0)
                assertEquals("$face", 1f, snow.seen, 0f)
                assertEquals("$face", 0.75, snow.globe!!.lying(), 0.03)
                // The whole of the screen, and no more than the foot of it: under the doors.
                assertEquals(view.height.toDouble() / view.width, snow.globe!!.wall[SnowGlobe.BINS / 4], 0.01)
                val deep = (snow.globe!!.wall[60] - snow.globe!!.top[60]) * view.width / 2
                assertTrue("$deep deep", deep in 10.0..28.0)
                assertFalse("it keeps the touches for itself", view.dispatchTouchEvent(MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 200f, 200f, 0)))
            }
            up(face, -2 * 86_400_000L) { app ->
                assertNull("$face on the thirtieth", over(app).snowForTest())
                assertEquals("looked at on a day with nothing to see", 0, over(app).looksForTest)
            }
        }
        prefs.edit().putBoolean(Prefs.NEW_YEAR, false).commit()
        up(Face.DIGITAL, at(18, 0)) { app -> assertNull("switched off", over(app).snowForTest()) }
    }

    /** What it is laid over: the page's own ground, or the night there is behind the world whatever the page is. */
    @Test
    fun `it is seen on what it is laid over`() {
        // The phone by day and by night, and a theme chosen by name on each: neon is dark, and ivory is not.
        for ((night, face, theme, pale) in listOf(
            listOf(false, Face.DIGITAL, "neon", true), listOf(false, Face.SUNDIAL, "daylight", true),
            listOf(false, Face.HEMISPHERE, "daylight", false),
            listOf(true, Face.SUNDIAL, "ivory", false), listOf(true, Face.DIGITAL, "midnight", false)
        )) {
            org.robolectric.RuntimeEnvironment.setQualifiers(if (night == true) "+night" else "+notnight")
            prefs.edit().putString(Prefs.THEME, theme as String).commit()
            up(face as Face, at(18, 0)) { app ->
                assertEquals("$face, $theme, night: $night", pale, over(app).pale)
                assertFalse(over(app).dimmed)
            }
        }
        // Turned down with the clock and the page, and the ink of a pale page all the same.
        org.robolectric.RuntimeEnvironment.setQualifiers("+notnight")
        prefs.edit().putString(Prefs.THEME, "daylight").putBoolean(Prefs.NIGHT_DIM, true).commit()
        up(Face.SUNDIAL, at(23, 50)) { app ->
            assertTrue("as bright at night", over(app).dimmed)
            assertTrue(over(app).pale)
        }
    }

    @Test
    fun `it is the clock's, and not the other cards', nor over a time being set`() {
        up(Face.DIGITAL, at(18, 0)) { app ->
            val view = over(app)
            assertTrue(view.isShown)
            fun looks(): Int = view.looksForTest.let { was ->
                go(app, 2.0, 100L)
                view.looksForTest - was
            }
            assertTrue(looks() > 10)
            app.goToForTest(Card.STOPWATCH)
            go(app, 1.0, 50L)
            assertFalse("over the stopwatch", view.isShown)
            assertEquals("frames for what is not to be seen", 0, looks())
            app.goToForTest(Card.CLOCK)
            go(app, 1.0, 50L)
            assertTrue("it does not come back", view.isShown)
            assertTrue("and goes on", looks() > 10)
            app.windAlarmForTest(7, 20)
            go(app, 1.0, 50L)
            assertFalse("over a time being set", view.isShown)
        }
    }

    @Test
    fun `looked at once a second when it lies, and at every frame when it falls`() {
        up(Face.DIGITAL, at(15, 0, 8)) { app ->
            val view = over(app)
            fun looks(seconds: Double, frame: Long): Int = view.looksForTest.let { was ->
                go(app, seconds, frame)
                view.looksForTest - was
            }
            assertTrue("falling, and looked at once a second", looks(2.0, 20L) > 60)
            // A minute and a half, and what fell at the beginning of the
            // third minute, that is half of that in coming down.
            go(app, 142.0)
            assertTrue(Math.floorMod(TimeKeeper.nowMs(), 60_000L) in 31_000L..36_000L)
            val idle = looks(4.0, 50L)
            println("MEASURE looked at $idle times in four seconds with nothing falling")
            assertTrue("$idle", idle in 3..5)
            // Away to another card and back, with nothing falling, it is looked at again.
            app.goToForTest(Card.STOPWATCH)
            go(app, 4.0)
            assertFalse(view.isShown)
            app.goToForTest(Card.CLOCK)
            go(app, 1.0)
            val back = looks(4.0, 50L)
            assertTrue("$back since it came back", back in 3..5)
            // And it begins again by itself, a little on the minute.
            go(app, 15.0)
            assertTrue("none on the minute", view.snowForTest()!!.globe!!.flying > 5)
            // A finger on the clock, wherever it is, when that is down.
            go(app, 36.0)
            val still = looks(2.0, 50L)
            assertTrue("$still", still <= 3)
            val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 200f, 500f, 0)
            app.dispatchTouchEvent(down)
            assertTrue("not for a finger", looks(2.0, 20L) > 60)
        }
    }

    @Test
    fun `which way is down is asked while it is there to be seen`() {
        val sensors = shadowOf(context.getSystemService(SensorManager::class.java))
        val accelerometer = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        sensors.addSensor(accelerometer)
        fun reading(x: Float, y: Float, z: Float) {
            val event = sensors.createSensorEvent()
            SensorEvent::class.java.getField("values").apply { isAccessible = true }.set(event, floatArrayOf(x, y, z))
            sensors.sendSensorEventToListeners(event, accelerometer)
        }
        prefs.edit().putString(Prefs.FACE, Face.DIGITAL.key).commit()
        fun asking(since: Long): Pair<Int, Int> {
            TimeKeeper.standingAtForTest = midnight + since
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                go(c.get(), 1.5)
                val seen = sensors.listeners.size
                if (since == at(18, 0)) {
                    val globe = over(c.get()).snowForTest()!!.globe!!
                    repeat(30) { reading(0f, 9.81f, 0f) }
                    val before = globe.bits.count { it.vyForTest() < -0.2 }
                    reading(14f, 9.81f, 14f)
                    val after = globe.bits.count { it.vyForTest() < -0.2 }
                    assertTrue("a shake does nothing: $before, $after", after > before + 30)
                    repeat(120) { reading(9.81f, 0f, 0f) }
                    go(c.get(), 0.2)
                    assertTrue("turned, down is where it was", globe.downX < -0.9)
                }
                c.pause().stop()
                c.get().window.decorView.visibility = View.INVISIBLE
                shadowOf(Looper.getMainLooper()).idle()
                return seen to sensors.listeners.size
            }
        }
        val (plain, plainAway) = asking(-3 * 86_400_000L)
        val (snowing, snowingAway) = asking(at(18, 0))
        assertEquals("nobody asks for the snow", plain + 1, snowing)
        assertEquals("it goes on asking with the clock put away", plainAway, snowingAway)
    }

    /** What is written, said: once, and what is said is what is written. */
    @Test
    fun `it is read out for whoever cannot see it`() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        val shadow = shadowOf(manager)
        shadow.setEnabled(true)
        var before = 0
        fun said() = shadow.sentAccessibilityEvents.drop(before)
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }.map { it.text.joinToString("") }
        for (face in listOf(Face.DIGITAL, Face.ANALOG)) {
            before = shadow.sentAccessibilityEvents.size
            up(face, -20_000L) { app ->
                assertEquals(emptyList<String>(), said())
                go(app, 15.0, 250L)
                assertEquals(listOf("Los cuartos: ¡todavía no!"), said())
                go(app, 45.0, 250L)
                assertEquals(listOf("Los cuartos: ¡todavía no!", "¡Feliz 2027!"), said())
            }
        }
    }
}
