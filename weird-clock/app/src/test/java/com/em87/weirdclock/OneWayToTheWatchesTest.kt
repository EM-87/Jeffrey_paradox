package com.em87.weirdclock

import android.graphics.drawable.BitmapDrawable
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * One way in and out of the two watches, and it is a fade.
 *
 * Asked for from a phone, of every face: the stopwatch came in with a fade
 * and the countdown with a jump, or on the digits the stopwatch slid and
 * the countdown jumped. The stopwatch shares the clock's page and the
 * countdown is a diagonal away, and the pager takes a page away in the
 * frame it is asked to; what is no longer there cannot be faded, and a
 * picture of it can. The row of buttons along the foot goes quicker than
 * the rest, so it and the button arriving where it stood are not seen
 * through each other.
 *
 * Read off the screen at the moment of the move, three tenths of a second
 * in and eight tenths in, both ways, on the dial, the digits and the world.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OneWayToTheWatchesTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    /**
     * Frames at a phone's pace. Left to itself Robolectric hands over a
     * frame the moment one is asked for and moves its clock on to match,
     * and a fade asked for one frame at a time runs to its end inside the
     * first wait. Robolectric puts both back after every test.
     */
    @Before
    fun framesAtAPhonesPace() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settled(face: Face) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
    }

    private fun idle(ms: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun containerOf(app: MainActivity, card: Card): View = app.findViewById(
        when (card) {
            Card.STOPWATCH -> R.id.stopwatch_container
            Card.REVERSE -> R.id.countdown_container
            else -> R.id.clock_container
        }
    )

    private fun named(app: MainActivity, name: String) = app.picturesForTest().firstOrNull { it.tag == name }

    /** How much of the middle of the picture of the card, a disc a third of its width across, has anything in it. */
    private fun inkInTheMiddle(app: MainActivity): Double {
        val card = named(app, "card")!!
        val map = (card.drawable as BitmapDrawable).bitmap
        val cx = map.width / 2
        val cy = map.height / 2
        val r = map.width / 6
        var all = 0
        var inked = 0
        for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) > r * r) continue
            all++
            if ((map.getPixel(x, y) ushr 24) >= 16) inked++
        }
        return inked.toDouble() / all
    }

    private fun move(app: MainActivity, face: Face, from: Card, to: Card) {
        val what = "${face.key}, ${from.name.lowercase()} to ${to.name.lowercase()}"
        app.goToForTest(to)
        val card = named(app, "card")
        val foot = named(app, "foot")
        assertTrue("$what: nothing fading over the screen", card != null && foot != null)
        assertEquals("$what: the picture at first", 1f, card!!.alpha, 0.05f)
        val arriving = containerOf(app, to)
        assertEquals("$what: the card arriving is shown", View.VISIBLE, arriving.visibility)
        assertEquals("$what: the card arriving moves", 0f, arriving.translationY, 0.5f)
        assertEquals("$what: the card arriving is faint", 1f, arriving.alpha, 0.01f)
        // Where the hands go on to the next dial, the dial is not in the
        // picture: they are seen going there on the dial that stays.
        val ink = inkInTheMiddle(app)
        println("MEASURE $what: %.1f %% of the middle of the picture inked".format(ink * 100))
        if (face.hands) {
            assertTrue("$what: the dial is in the picture, ${"%.1f".format(ink * 100)} %", ink < 0.01)
        } else {
            assertTrue("$what: the card's middle is not in the picture, ${"%.1f".format(ink * 100)} %", ink > 0.02)
        }
        idle(300)
        if (from == Card.CLOCK && to == Card.REVERSE) {
            val view = app.window.decorView
            val map = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(map))
            val dir = java.io.File("build/screenshots").apply { mkdirs() }
            java.io.File(dir, "watches-fade-${face.key}.png").outputStream().use { map.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT watches-fade-${face.key} ${map.width}x${map.height}")
        }
        val half = named(app, "card")?.alpha ?: 0f
        val footHalf = named(app, "foot")?.alpha ?: 0f
        println("MEASURE $what: three tenths in, the card's picture at %.2f, the foot's at %.2f".format(half, footHalf))
        assertTrue("$what: the card's picture three tenths in at $half", half in 0.2f..0.95f)
        assertTrue("$what: the foot's picture three tenths in at $footHalf", footHalf < 0.05f)
        idle(500)
        assertTrue("$what: pictures left over ${app.picturesForTest().size}", app.picturesForTest().isEmpty())
    }

    @Test
    fun `to the watches and back is a fade, on every face`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL, Face.HEMISPHERE)) {
            settled(face)
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                idle(2_000)
                for (watch in listOf(Card.STOPWATCH, Card.REVERSE)) {
                    move(app, face, Card.CLOCK, watch)
                    idle(1_000)
                    move(app, face, watch, Card.CLOCK)
                    idle(1_000)
                }
            }
        }
    }
}
