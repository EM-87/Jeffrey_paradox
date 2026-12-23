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
        TimeKeeper.standingAtForTest = null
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
        // With the hands lying level, clear of both rows whichever way up
        // it is: at noon, at six and a minute past midnight one of them
        // knocked a parked bubble off the card, which is the golf.
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 22, 9, 15, 45)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun app(look: (MainActivity) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyExhibitForTest()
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
     * below the screen: when the stage has stood there a while — see
     * [`gone past on the way from the alarms to the month not one is seen`]
     * — every one is lower than its place and on its way up, and a while
     * later in its place.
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
            waited = 0
            while (shown(app).isEmpty() && waited < 300) {
                idle(16)
                waited++
            }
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

    /** The stage run on until it rests at the dial alone, a frame at a time, and then [more] of them, at each of which [look] is had. */
    private fun toTheDialAlone(app: MainActivity, more: Int, look: () -> Unit) {
        var waited = 0
        while ((app.settlingForTest() != null || app.stageForTest() != Stage.DIAL.toFloat()) && waited < 300) {
            idle(16)
            look()
            waited++
        }
        assertEquals("not at the dial alone", Stage.DIAL.toFloat(), app.stageForTest(), 0f)
        repeat(more) {
            idle(16)
            look()
        }
    }

    /**
     * From the alarms to the month the dial alone is on the way, and is
     * passed by: "se empeñan en aparecer para desaparecer". Looked at for a
     * second as it is gone past, and at every frame there is and after,
     * there is not one.
     */
    @Test
    fun `gone past on the way from the alarms to the month not one is seen`() {
        settle(Stage.DIAL_AND_ALARMS)
        app { app ->
            idle(3000)
            var most = 0
            val look = { most = maxOf(most, shown(app).size) }
            swipe(app, 0.3f, 0.8f)
            toTheDialAlone(app, 60, look)
            swipe(app, 0.3f, 0.8f)
            repeat(200) {
                idle(16)
                look()
            }
            assertEquals("not at the month", Stage.MONTH_AND_DIAL.toFloat(), app.stageForTest(), 0f)
            assertEquals("bubbles came to go", 0, most)
        }
    }

    /**
     * Left there a while and then moved as they are coming up: those that
     * have not come half way go back down, the way they came, and do not
     * cross the screen to leave it.
     */
    @Test
    fun `caught on their way up they go back the way they came`() {
        settle(Stage.DIAL_AND_ALARMS)
        app { app ->
            idle(3000)
            swipe(app, 0.3f, 0.8f)
            toTheDialAlone(app, 0) {}
            val layer = app.findViewById<View>(R.id.bubble_layer)
            var waited = 0
            // On, until the first of them has come up into sight.
            while (app.worldClocksForTest().none { it.visibility == View.VISIBLE && it.translationY < layer.height - it.height / 2f } && waited < 400) {
                idle(16)
                waited++
            }
            assertTrue("left there they never come", waited < 400)
            val caught = app.worldClocksForTest().map { it.translationY }
            swipe(app, 0.3f, 0.8f)
            var highest = caught
            repeat(70) {
                idle(16)
                val now = app.worldClocksForTest()
                highest = highest.mapIndexed { i, y -> if (now[i].visibility == View.VISIBLE) minOf(y, now[i].translationY) else y }
            }
            println("MEASURE caught at ${caught.map { "%.0f".format(it) }} on a stage ${layer.height} tall, they went no higher than ${highest.map { "%.0f".format(it) }}")
            // The swipe itself is eight frames of the finger, in which they are still coming.
            for (i in caught.indices) assertTrue("bubble $i went on up: from ${caught[i]} to ${highest[i]}", highest[i] > layer.height / 2f)
            assertEquals("a second on, still there", 0, shown(app).size)
        }
    }

    /**
     * And later than that, when the upper two are over the middle of the
     * screen and the lower two under it: each leaves by the nearer end of
     * it, and is seen all the way there.
     */
    @Test
    fun `caught further up, each leaves by the nearer end of the screen`() {
        settle(Stage.DIAL_AND_ALARMS)
        app { app ->
            idle(3000)
            swipe(app, 0.3f, 0.8f)
            toTheDialAlone(app, 0) {}
            val h = app.findViewById<View>(R.id.bubble_layer).height.toFloat()
            fun tops() = app.worldClocksForTest().map { it.translationY }
            fun middle(i: Int) = app.worldClocksForTest()[i].let { it.translationY + it.height / 2f }
            var waited = 0
            while (!(app.worldClocksForTest().any { it.visibility == View.VISIBLE } && (0..1).all { middle(it) < h / 2f - 20f }) && waited < 400) {
                idle(8)
                waited++
            }
            assertTrue("the first of each side never pass the middle", waited < 400)
            for (i in 2..3) assertTrue("the second of each side is over the middle already: ${middle(i)}", middle(i) > h / 2f + 20f)
            val caught = tops()
            swipe(app, 0.3f, 0.8f)
            // The last place each is seen at.
            val last = caught.toMutableList()
            repeat(120) {
                idle(8)
                for ((i, b) in app.worldClocksForTest().withIndex()) if (b.visibility == View.VISIBLE) last[i] = b.translationY
            }
            val size = app.worldClocksForTest()[0].height
            println("MEASURE caught at ${caught.map { "%.0f".format(it) }} on a stage $h tall, last seen at ${last.map { "%.0f".format(it) }}")
            assertEquals("still there", 0, shown(app).size)
            for (i in 0..1) assertTrue("bubble $i, over the middle, was last seen at ${last[i]} and not going off the top", last[i] < -size * 0.7f)
            for (i in 2..3) assertTrue("bubble $i, under the middle, was last seen at ${last[i]} and not going off the foot", last[i] > h - size * 0.3f)
        }
    }

    /**
     * Moved a little and let go to come back to the dial alone, the stage
     * has only just come to stand there: the wait is from then, not from
     * the first time.
     */
    @Test
    fun `back at the dial alone the wait begins again`() {
        settle(Stage.DIAL_AND_ALARMS)
        app { app ->
            idle(3000)
            swipe(app, 0.3f, 0.8f)
            // Nine tenths of a second there, a nudge, and back.
            toTheDialAlone(app, 56) {}
            swipe(app, 0.5f, 0.42f)
            var most = 0
            toTheDialAlone(app, 80) { most = maxOf(most, shown(app).size) }
            assertEquals("they came by the first time it stood there", 0, most)
            idle(1000)
            assertEquals("and never came", 4, shown(app).size)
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
            fun standUp(ms: Long) {
                screen.measure(
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
                )
                screen.layout(0, 0, h, w)
                app.applyExhibitForTest()
                idle(ms)
            }
            standUp(3000)
            // The window, which was not turned, has laid it out on its side again.
            standUp(0)
            val layer = app.findViewById<View>(R.id.bubble_layer)
            assertTrue("not stood up: ${layer.width}x${layer.height}", layer.height > layer.width)
            val bubbles = shown(app)
            assertEquals("not every one back on the card", 4, bubbles.size)
            for (b in bubbles) {
                assertTrue("off the card: ${b[0]},${b[1]} on ${layer.width}x${layer.height}",
                    b[0] >= 0f && b[1] >= 0f && b[0] + b[2] <= layer.width && b[1] + b[2] <= layer.height)
            }
        }
    }
}
