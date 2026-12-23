package com.em87.weirdclock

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
import java.time.Duration

/**
 * The world's bubbles on a phone turned over.
 *
 * Parked, a bubble is put where it goes when the cities are chosen, the
 * crown is touched or the scene tidied, and never again; and the physics
 * leaves a parked bubble alone. So with four cities or more, the row
 * under the dial — put there for a screen held upright — was off the
 * bottom of the screen once the phone was turned on its side, and nothing
 * would ever have brought it back. A turned screen keeps every bubble
 * where it was as a share of the screen, and on it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class BubblesTurnedTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        TimeKeeper.standingAtForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    @Test
    fun `where a bubble goes when the table changes size`() {
        // In the middle, it stays in the middle.
        assertEquals(500f - 50f, WorldBubbles.refit(1000f - 50f, 100f, 2000f, 1000f), 1e-3f)
        // A third of the way across, a third of the way across.
        assertEquals(400f - 50f, WorldBubbles.refit(1000f / 3f * 2f - 50f, 100f, 2000f, 1200f), 1e-2f)
        // And never off it, whichever side.
        assertEquals(0f, WorldBubbles.refit(-80f, 100f, 1000f, 1000f), 0f)
        assertEquals(900f, WorldBubbles.refit(990f, 100f, 1000f, 1000f), 0f)
        assertEquals(0f, WorldBubbles.refit(40f, 100f, 1000f, 60f), 0f)
        // A table that was nothing — its first size — moves nobody.
        assertEquals(30f, WorldBubbles.refit(30f, 100f, 0f, 1000f), 0f)
    }

    @Test
    fun `turned on its side, every bubble is still on the screen`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Europe/Madrid", "Asia/Tokyo", "America/New_York", "Australia/Sydney", "Africa/Cairo"))
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val looper = shadowOf(android.os.Looper.getMainLooper())
            looper.idleFor(Duration.ofMillis(300))
            val app = c.get()
            val screen = app.findViewById<View>(android.R.id.content)
            val w = screen.width
            val h = screen.height
            val layer = app.findViewById<View>(R.id.bubble_layer)
            fun lay(width: Int, height: Int) {
                screen.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
                )
                screen.layout(0, 0, width, height)
                looper.idleFor(Duration.ofMillis(100))
            }
            // Written as what is on the screen, so that a bubble nowhere —
            // at no number at all — is not on it either.
            fun off(): List<String> = app.worldClocksForTest().filterNot { b ->
                b.translationX >= -0.5f && b.translationY >= -0.5f &&
                    b.translationX + b.width <= layer.width + 0.5f && b.translationY + b.height <= layer.height + 0.5f
            }.map { "(%.0f, %.0f) on %dx%d".format(it.translationX, it.translationY, layer.width, layer.height) }
            assertEquals(5, app.worldClocksForTest().size)
            assertTrue("off the screen upright: ${off()}", off().isEmpty())
            lay(h, w)
            println("MEASURE on its side, the bubbles at " + app.worldClocksForTest().joinToString { "(%.0f, %.0f)".format(it.translationX, it.translationY) } + " on ${layer.width}x${layer.height}")
            assertTrue("off the screen on its side: ${off()}", off().isEmpty())
            lay(w, h)
            assertTrue("off the screen upright again: ${off()}", off().isEmpty())
        }
    }

    /**
     * The ones parked over and under the dial are parked over and under it
     * on the new table. Kept by their share of it like one left where a
     * finger put it, a row laid out on its side came back upright with
     * each half over the next; and one laid out upright came back lower.
     */
    @Test
    fun `turned and turned back, the parked ones are parked where they were`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Europe/Madrid", "Asia/Tokyo", "America/New_York", "Australia/Sydney", "Africa/Cairo"))
            .commit()
        // With the hands lying level, clear of both rows whichever way up
        // it is: a hand going by strikes a parked one, which is the golf.
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 22, 9, 15, 45)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val looper = shadowOf(android.os.Looper.getMainLooper())
            looper.idleFor(Duration.ofMillis(300))
            val app = c.get()
            val screen = app.findViewById<View>(android.R.id.content)
            val w = screen.width
            val h = screen.height
            // A finger on it, and set down gently there.
            fun carry(b: View, x: Float, y: Float) {
                val down = android.os.SystemClock.uptimeMillis()
                fun touch(action: Int, rawX: Float, rawY: Float) {
                    val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, rawX, rawY, 0)
                    e.offsetLocation(-b.translationX, -b.translationY)
                    b.dispatchTouchEvent(e)
                    e.recycle()
                    looper.idleFor(Duration.ofMillis(16))
                }
                val fromX = b.translationX + b.width / 2f
                val fromY = b.translationY + b.height / 2f
                val toX = x + b.width / 2f
                val toY = y + b.height / 2f
                touch(android.view.MotionEvent.ACTION_DOWN, fromX, fromY)
                for (k in 1..60) touch(android.view.MotionEvent.ACTION_MOVE, fromX + (toX - fromX) * k / 60, fromY + (toY - fromY) * k / 60)
                repeat(20) { touch(android.view.MotionEvent.ACTION_MOVE, toX, toY) }
                touch(android.view.MotionEvent.ACTION_UP, toX, toY)
            }
            fun lay(width: Int, height: Int) {
                screen.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
                )
                screen.layout(0, 0, width, height)
                looper.idleFor(Duration.ofMillis(100))
            }
            fun where() = app.worldClocksForTest().map { it.translationX.toInt() to it.translationY.toInt() }
            fun over(): List<String> {
                val all = app.worldClocksForTest()
                return all.indices.flatMap { i -> (i + 1 until all.size).map { i to it } }.filter { (i, j) ->
                    Math.abs(all[i].translationX - all[j].translationX) < all[i].width - 1 &&
                        Math.abs(all[i].translationY - all[j].translationY) < all[i].height - 1
                }.map { (i, j) -> "$i over $j" }
            }
            fun turn(width: Int, height: Int) {
                lay(width, height)
                app.applyExhibitForTest()
                looper.idleFor(Duration.ofSeconds(1))
                lay(width, height)
            }
            val upright = where()
            assertEquals("$upright", emptyList<String>(), over())
            // Laid down beside the alarms, off that stage to the stopwatch,
            // and stood up there.
            app.goToForTest(Card.ALARM)
            looper.idleFor(Duration.ofSeconds(2))
            turn(h, w)
            app.goToForTest(Card.STOPWATCH)
            looper.idleFor(Duration.ofSeconds(2))
            println("MEASURE off the stage and on its side they are at ${where()}, ${over()}")
            turn(w, h)
            app.goToForTest(Card.CLOCK)
            looper.idleFor(Duration.ofSeconds(2))
            assertEquals("turned and turned back", upright, where())
            // One left where a finger put it is somebody's: it keeps its share.
            carry(app.worldClocksForTest()[1], w * 0.02f, h * 0.7f)
            looper.idleFor(Duration.ofSeconds(1))
            assertTrue("it has not come to rest", !app.worldBubblesForTest().anyMoving())
            val put = where()[1]
            assertTrue("it was not carried anywhere: $put", put.second - upright[1].second > h / 4)
            lay(h, w)
            lay(w, h)
            assertEquals("the rest are not where they were", upright.filterIndexed { i, _ -> i != 1 }, where().filterIndexed { i, _ -> i != 1 })
            assertEquals("the one put there is not", put.first.toDouble(), where()[1].first.toDouble(), 3.0)
            assertEquals("the one put there is not", put.second.toDouble(), where()[1].second.toDouble(), 3.0)
        }
    }

    /**
     * Stood up while the dial alone waits for its bubbles to come — see
     * [BubblesOnTheStageTest]: they are the card's by then, over and under
     * the dial, and do not go off to stand beside it.
     */
    @Test
    fun `stood up before they come in beside the dial, they are where they were`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Europe/Madrid", "Asia/Tokyo", "America/New_York", "Australia/Sydney"))
            .putInt(Prefs.EXHIBIT_STAND, Stage.DIAL_AND_ALARMS)
            .commit()
        // With the hands lying level: see above.
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 22, 9, 15, 45)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val looper = shadowOf(android.os.Looper.getMainLooper())
            looper.idleFor(Duration.ofMillis(1000))
            val app = c.get()
            val screen = app.findViewById<View>(android.R.id.content)
            val w = screen.width
            val h = screen.height
            fun turn(width: Int, height: Int) {
                fun lay() {
                    screen.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
                    )
                    screen.layout(0, 0, width, height)
                }
                lay()
                app.applyExhibitForTest()
                looper.idleFor(Duration.ofMillis(300))
                lay()
            }
            fun places() = app.worldClocksForTest().map { listOf(it.visibility, Math.round(it.translationX), Math.round(it.translationY)) }
            val were = places()
            assertEquals("not every city over and under the dial", 4, were.count { it[0] == View.VISIBLE })
            turn(h, w)
            assertEquals("not beside the alarms", Stage.DIAL_AND_ALARMS.toFloat(), app.stageForTest(), 0f)
            val stage = app.findViewById<View>(R.id.clock_container)
            val down = android.os.SystemClock.uptimeMillis()
            fun send(action: Int, fx: Float) {
                val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, stage.width * fx, stage.height * 0.5f, 0)
                stage.dispatchTouchEvent(e)
                e.recycle()
            }
            send(android.view.MotionEvent.ACTION_DOWN, 0.3f)
            for (i in 1..8) {
                org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(25))
                send(android.view.MotionEvent.ACTION_MOVE, 0.3f + 0.0625f * i)
            }
            send(android.view.MotionEvent.ACTION_UP, 0.8f)
            var waited = 0
            while ((app.settlingForTest() != null || app.stageForTest() != Stage.DIAL.toFloat()) && waited < 300) {
                looper.idleFor(Duration.ofMillis(16))
                waited++
            }
            assertEquals("not at the dial alone", Stage.DIAL.toFloat(), app.stageForTest(), 0f)
            turn(w, h)
            looper.idleFor(Duration.ofMillis(3000))
            turn(w, h)
            assertEquals("not where they were", were, places())
        }
    }
}
