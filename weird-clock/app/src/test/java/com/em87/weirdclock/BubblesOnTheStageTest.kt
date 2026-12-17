package com.em87.weirdclock

import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * The world clock's bubbles on the dial's stage.
 *
 * "No debería figurar el reloj mundial, he estado pensando cómo encajarlo
 * pero debería presentarse solo a los laterales de la card en la que la
 * esfera está sola, y expulsarse de la pantalla al swipear … podrías
 * 'soltar' las burbujas para que floten, y eliminar el techo … al volver a
 * swipear … no hay manera elegante de hacerlos aparecer." Beside the dial
 * alone they stand down either side of it, clear of it; swiped from there
 * they are let go and float up off the top, there being no ceiling over
 * them; beside the month or the alarms there are none; and swiped back to
 * the dial alone they rise from below the screen into their places. Upright,
 * the card's, docked over and under the dial as they always were.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BubblesOnTheStageTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settle(stand: Int) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Asia/Tokyo", "Europe/Paris", "America/Lima", "Australia/Sydney"))
            .putInt(Prefs.EXHIBIT_STAND, stand)
            .commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun app(look: (MainActivity) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyBedsideForTest()
            idle()
            look(c.get())
        }
    }

    private fun stage(app: MainActivity): View = app.findViewById(R.id.clock_container)

    /** A finger across the stage from [from] to [to] of its width, lifted, and the settling run out. */
    private fun swipe(app: MainActivity, from: Float, to: Float) {
        val view = stage(app)
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, fx: Float) {
            val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, view.width * fx, view.height * 0.5f, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from)
        for (i in 1..8) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(25))
            send(MotionEvent.ACTION_MOVE, from + (to - from) * i / 8f)
        }
        send(MotionEvent.ACTION_UP, to)
    }

    /** The bubbles that can be seen, each as left, top, size, in the layer they float on. */
    private fun shown(app: MainActivity): List<FloatArray> =
        app.worldClocksForTest().filter { it.visibility == View.VISIBLE }.map {
            floatArrayOf(it.translationX, it.translationY, it.width.toFloat())
        }

    /** Beside the dial alone: down either side of it, half on each, every one on the screen and clear of the dial. */
    @Test
    fun `beside the dial alone they stand down either side of it`() {
        settle(Stage.DIAL)
        app { app ->
            idle(3000)
            val layer = app.findViewById<View>(R.id.bubble_layer)
            val w = layer.width.toFloat()
            val h = layer.height.toFloat()
            val r = app.clockForTest().currentDialRadius()
            val bubbles = shown(app)
            assertEquals("not every city beside the dial", 4, bubbles.size)
            var left = 0
            var right = 0
            for (b in bubbles) {
                val (x, y, size) = Triple(b[0], b[1], b[2])
                assertTrue("off the screen: $x,$y on ${w}x$h", x >= 0f && y >= 0f && x + size <= w && y + size <= h)
                val d = Math.hypot((x + size / 2 - w / 2).toDouble(), (y + size / 2 - h / 2).toDouble())
                assertTrue("on the dial: ${d - size / 2} from its middle, the dial $r", d >= r + size / 2 - 1)
                if (x + size / 2 < w / 2) left++ else right++
            }
            println("MEASURE beside the dial of $r on ${w}x$h: $left on the left, $right on the right")
            val screen = app.findViewById<View>(android.R.id.content)
            val map = android.graphics.Bitmap.createBitmap(screen.width, screen.height, android.graphics.Bitmap.Config.ARGB_8888)
            screen.draw(android.graphics.Canvas(map))
            val dir = java.io.File("build/screenshots").apply { mkdirs() }
            java.io.File(dir, "stage-bubbles-beside.png").outputStream().use { map.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT stage-bubbles-beside ${map.width}x${map.height}")
            assertEquals("not half on each side", left, right)
        }
    }

    /**
     * Swiped from the dial alone, they float up: every one higher than it
     * was a moment later, none of them stopped by the top of the screen,
     * and soon none of them to be seen — beside the alarms, or the month.
     */
    @Test
    fun `swiped from the dial alone they float up and off the top`() {
        settle(Stage.DIAL)
        app { app ->
            idle(3000)
            val before = shown(app).map { it[1] }
            swipe(app, 0.8f, 0.3f)
            idle(200)
            val rising = app.worldClocksForTest().map { it.translationY }
            for ((i, y) in rising.withIndex()) {
                assertTrue("bubble $i not rising: from ${before[i]} to $y", y < before[i] - 1f)
            }
            idle(3000)
            assertEquals("beside the alarms, a bubble", 0, shown(app).size)
            assertTrue("held under a ceiling: ${app.worldClocksForTest().map { it.translationY }}",
                app.worldClocksForTest().all { it.translationY + it.width <= 0f })
        }
    }

    /**
     * Swiped back to the dial alone they rise into their places from
     * below the screen: a moment after the stage has come to rest every
     * one is lower than its place and on its way up, and a while later in
     * its place.
     */
    @Test
    fun `swiped back to the dial alone they rise from below into their places`() {
        settle(Stage.DIAL)
        app { app ->
            idle(3000)
            val places = shown(app).map { it.copyOf() }
            swipe(app, 0.8f, 0.3f)
            idle(3000)
            assertEquals(0, shown(app).size)
            swipe(app, 0.3f, 0.8f)
            // The moment the stage comes to rest, a frame at a time.
            var waited = 0
            while ((app.settlingForTest() != null || app.stageForTest() != Stage.DIAL.toFloat()) && waited < 300) {
                idle(16)
                waited++
            }
            assertEquals("back at the dial alone", Stage.DIAL.toFloat(), app.stageForTest(), 0f)
            val coming = app.worldClocksForTest().map { it.translationY }
            val h = app.findViewById<View>(R.id.bubble_layer).height.toFloat()
            for ((i, y) in coming.withIndex()) assertTrue("bubble $i not below the foot of the screen: $y of $h", y >= h)
            idle(150)
            val rising = app.worldClocksForTest().map { it.translationY }
            for (i in coming.indices) assertTrue("bubble $i not on its way up: ${coming[i]} then ${rising[i]}", rising[i] < coming[i])
            idle(3000)
            val there = shown(app)
            assertEquals("not every one back", places.size, there.size)
            for ((i, p) in places.withIndex()) {
                assertEquals("bubble $i not back in its place across", p[0], there[i][0], 1f)
                assertEquals("bubble $i not back in its place down", p[1], there[i][1], 1f)
                assertTrue("bubble $i came from above: $coming then ${p[1]}", coming[i] > p[1])
            }
            println("MEASURE on a stage $h tall, as it came to rest: ${coming.map { "%.0f".format(it) }}, 150 ms on ${rising.map { "%.0f".format(it) }}, at rest ${places.map { "%.0f".format(it[1]) }}")
        }
    }

    /** Put up beside the month they are not there at all, nor floating off: they were never beside it. */
    @Test
    fun `beside the month at first there are none`() {
        settle(Stage.MONTH_AND_DIAL)
        app { app ->
            idle(3000)
            assertEquals(0, shown(app).size)
        }
    }

    /** Stood up, the card's again: every one on the screen, over and under the dial as they were. */
    @Test
    fun `stood up they are the card's again`() {
        settle(Stage.DIAL)
        app { app ->
            idle(3000)
            swipe(app, 0.8f, 0.3f)
            idle(3000)
            val screen = app.findViewById<View>(android.R.id.content)
            val w = screen.width
            val h = screen.height
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, h, w)
            app.applyBedsideForTest()
            idle(3000)
            screen.layout(0, 0, h, w)
            idle(500)
            val layer = app.findViewById<View>(R.id.bubble_layer)
            val bubbles = shown(app)
            assertEquals("not every one back on the card", 4, bubbles.size)
            for (b in bubbles) {
                assertTrue("off the card: ${b[0]},${b[1]} on ${layer.width}x${layer.height}",
                    b[0] >= 0f && b[1] >= 0f && b[0] + b[2] <= layer.width && b[1] + b[2] <= layer.height)
            }
        }
    }
}
