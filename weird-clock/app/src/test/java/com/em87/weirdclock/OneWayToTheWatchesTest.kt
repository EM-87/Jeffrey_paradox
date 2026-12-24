package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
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
            // Whatever day this is run: a card with snow falling on it is never still.
            .putBoolean(Prefs.NEW_YEAR, false)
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

    /** What a picture shows, painted. */
    private fun shown(image: ImageView): Bitmap =
        Bitmap.createBitmap(image.drawable.intrinsicWidth, image.drawable.intrinsicHeight, Bitmap.Config.ARGB_8888).also {
            image.drawable.setBounds(0, 0, it.width, it.height)
            image.drawable.draw(Canvas(it))
        }

    private fun pixels(map: Bitmap): IntArray =
        IntArray(map.width * map.height).also { map.getPixels(it, 0, map.width, 0, 0, map.width, map.height) }

    /** How many points of two paintings are more than a level or two apart. */
    private fun apart(a: Bitmap, b: Bitmap): Int {
        assertEquals(a.width to a.height, b.width to b.height)
        val one = pixels(a)
        val other = pixels(b)
        return one.indices.count { i ->
            listOf(0, 8, 16, 24).any { Math.abs((one[i] ushr it and 0xFF) - (other[i] ushr it and 0xFF)) > 2 }
        }
    }

    /** How much of the middle of the picture of the card, a disc a third of its width across, has anything in it. */
    private fun inkInTheMiddle(app: MainActivity): Double {
        val map = shown(named(app, "card")!!)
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
        val root = app.findViewById<ViewGroup>(android.R.id.content)
        val buttons = app.findViewById<View>(
            when (from) {
                Card.STOPWATCH -> R.id.stopwatch_back_button
                Card.REVERSE -> R.id.countdown_back_button
                else -> R.id.home_button_row
            }
        )
        val stood = IntArray(2).also { buttons.getLocationInWindow(it) }
        val ground = IntArray(2).also { root.getLocationInWindow(it) }
        app.goToForTest(to)
        val card = named(app, "card")
        val foot = named(app, "foot")
        assertTrue("$what: nothing fading over the screen", card != null && foot != null)
        assertEquals("$what: how far across the foot's picture is", (stood[0] - ground[0]).toFloat(), foot!!.translationX, 0.5f)
        assertEquals("$what: how far down the foot's picture is", (stood[1] - ground[1]).toFloat(), foot.translationY, 0.5f)
        assertTrue("$what: the foot is at the top of the screen, and tells nothing of where it is", stood[1] - ground[1] > root.height / 2)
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
        val left = (0 until root.childCount).map { root.getChildAt(it) }.filter { it === card || it === foot }
        assertTrue("$what: faded away and still laid over the screen", left.isEmpty())
    }

    /** A thing on the card that remembers what it was drawn on, and paints one corner of itself. */
    private class Witness(context: android.content.Context) : View(context) {
        val drawnOn = ArrayList<Class<*>>()
        override fun onDraw(canvas: Canvas) {
            drawnOn += canvas.javaClass
            canvas.drawColor(0x40FF0000)
        }
    }

    /**
     * The card being left is written down, for the phone's graphics to
     * go through with everything else, and is not painted again by the
     * processor on the thread that draws. It was: a world with its cloud
     * and its night is a dozen pictures one over another the size of the
     * screen, and on a slow enough phone a tap on the stopwatch was
     * answered twenty-two seconds later.
     *
     * And what is written down is the card: painted, the same card, on
     * every face, whatever becomes of the views it was taken from.
     */
    @Test
    fun `the card being left is written down and not painted again`() {
        for (face in listOf(Face.HEMISPHERE, Face.DIGITAL, Face.ANALOG)) for (watch in listOf(Card.STOPWATCH, Card.REVERSE)) {
            settled(face)
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get().withEveryPage()
                idle(2_000)
                TimeKeeper.standingAtForTest = TimeKeeper.nowMs()
                val clock = containerOf(app, Card.CLOCK) as ViewGroup
                val witness = Witness(app)
                clock.addView(witness, ViewGroup.LayoutParams(40, 40))
                idle(200)
                // The card as it stands, without what is not in its picture.
                val foot = app.findViewById<View>(R.id.home_button_row)
                val dial = if (face.hands) app.findViewById<View>(R.id.clock_view) else null
                foot.visibility = View.INVISIBLE
                dial?.visibility = View.INVISIBLE
                fun painted() = Bitmap.createBitmap(clock.width, clock.height, Bitmap.Config.ARGB_8888).also { clock.draw(Canvas(it)) }
                // Once it stands still: the world comes sharp, and its night
                // apart from its lights, from threads of their own.
                var wanted = painted()
                var still = 0
                for (look in 1..200) {
                    Thread.sleep(25)
                    idle(25)
                    val next = painted()
                    still = if (apart(wanted, next) == 0) still + 1 else 0
                    wanted = next
                    if (still == 8) break
                }
                assertEquals("${face.key}: the card never stood still", 8, still)
                foot.visibility = View.VISIBLE
                dial?.visibility = View.VISIBLE
                witness.drawnOn.clear()

                app.goToForTest(watch)
                val what = "${face.key} to ${watch.name.lowercase()}"
                assertTrue("$what: the card was not drawn at all", witness.drawnOn.isNotEmpty())
                assertTrue("$what: painted by the processor, on ${witness.drawnOn}", witness.drawnOn.none { it == Canvas::class.java })
                val card = named(app, "card")!!
                val taken = shown(card)
                val off = apart(wanted, taken)
                println("MEASURE $what: $off of ${taken.width * taken.height} points of the picture are not the card's")
                assertTrue("$what: $off points of the picture are not the card's", off <= taken.width * taken.height / 10_000)
                // Gone through once and faded as it came out, and not at every frame.
                assertEquals("$what: drawn again at every frame of the fade", View.LAYER_TYPE_HARDWARE, card.layerType)
                // The pager takes the page away, and the world its discs with it.
                idle(48)
                assertEquals("$what: the picture went with the page", 0, apart(taken, shown(card)))
                TimeKeeper.standingAtForTest = null
            }
        }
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
