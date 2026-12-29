package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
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
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * The turning world and the solar system side by side, on a phone lying
 * on its side.
 *
 * Asked for from a phone: on the hemisphere's clock, with the phone put
 * on its side, the orrery and the globe together, half the screen each
 * and at one radius, a pinch setting the radius of both and held to a
 * least — something like a desk mode.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskModeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        settle(Face.HEMISPHERE)
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settle(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            // Whatever day this is run: on the last of a year it snows over both halves.
            .putBoolean(Prefs.NEW_YEAR, false)
            .commit()
        AlarmStore.forget()
    }

    private fun idle(seconds: Long = 1) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private fun app(look: (MainActivity) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyExhibitForTest()
            idle()
            look(c.get())
        }
    }

    private fun worldRadius(world: HemisphereView): Float =
        world.worldShare() * minOf(world.width, world.height)

    private fun shoot(app: MainActivity, name: String): Bitmap {
        val screen = app.findViewById<View>(android.R.id.content)
        screen.measure(
            View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
        )
        screen.layout(0, 0, screen.width, screen.height)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${screen.width}x${screen.height}")
        return map
    }

    private fun relaid(app: MainActivity) {
        val screen = app.findViewById<View>(android.R.id.content)
        screen.measure(
            View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
        )
        screen.layout(0, 0, screen.width, screen.height)
    }

    /** Whether the system's own bars are showing, as the window has been told. */
    private fun barsShown(app: MainActivity): Boolean =
        app.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.statusBars())

    /** How wide what is lit is on one [row] of the glass, between two columns of it. */
    private fun chord(map: Bitmap, from: Int, until: Int, row: Int): Int {
        var first = -1
        var last = -1
        for (x in from until until) {
            val p = map.getPixel(x, row)
            if ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF) > 60) {
                if (first < 0) first = x
                last = x
            }
        }
        return if (first < 0) 0 else last - first + 1
    }

    /**
     * The two measured on the glass, rather than each asked how large
     * it is: on six rows above and below the middle, how wide what is
     * lit is in the left half and in the right. A row of a round thing
     * is a chord of it, and two round things with the same chords at
     * the same heights are one size.
     *
     * Four rows of the six, since the sun's mark and the moon's stand
     * outside the world wherever the hour has put them, and a row that
     * crosses one is wider by it. And rows chosen to pass between the
     * notches of the world's ring of hours, which are fifteen degrees
     * apart and as bright as anything on it: a tenth of the height up
     * from the middle is exactly where the first of them is.
     */
    private fun oneSizeOnTheGlass(map: Bitmap, what: String) {
        var agreeing = 0
        val seen = StringBuilder()
        for (share in listOf(-0.233f, -0.146f, -0.05f, 0.05f, 0.146f, 0.233f)) {
            val row = map.height / 2 + (map.height * share).toInt()
            val ofWorld = chord(map, 0, map.width / 2, row)
            val ofSky = chord(map, map.width / 2, map.width, row)
            seen.append(" $ofWorld/$ofSky")
            if (ofWorld > 0 && kotlin.math.abs(ofWorld - ofSky) <= 12) agreeing++
        }
        println("MEASURE $what, the world's chord and the sky's on six rows of the glass, in pixels:$seen")
        assertTrue("$what, the world and the sky are not one size on the glass:$seen", agreeing >= 4)
    }

    /**
     * The screen become [w] by [h], as far as anything laid out on it
     * can tell: the phone stood up or laid down, which this app is not
     * built again for, or the window given another width.
     */
    private fun turned(app: MainActivity, w: Int, h: Int) {
        val screen = app.findViewById<View>(android.R.id.content)
        fun lay() {
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, w, h)
        }
        lay()
        app.applyExhibitForTest()
        idle()
        lay()
    }

    /** A reading of the phone's own gravity, and then a rap on the glass hard enough to take a dial apart. */
    private fun rap() {
        val shadow = shadowOf(context.getSystemService(android.hardware.SensorManager::class.java))
        fun reading(y: Float, times: Int = 1) = repeat(times) {
            val event = shadow.createSensorEvent()
            android.hardware.SensorEvent::class.java.getField("values")
                .apply { isAccessible = true }.set(event, floatArrayOf(0f, y, 0f))
            shadow.sendSensorEventToListeners(event)
        }
        reading(9.81f, times = 30)
        reading(9.81f + 40f)
    }

    // ------------------------------------------------------------ fingers

    private fun one(view: View, action: Int, x: Float, y: Float, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun two(view: View, action: Int, x0: Float, x1: Float, y: Float, down: Long) {
        val props = arrayOf(
            MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
            MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply { x = x0; this.y = y; pressure = 1f; size = 1f },
            MotionEvent.PointerCoords().apply { x = x1; this.y = y; pressure = 1f; size = 1f }
        )
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, 2, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    /**
     * One finger put down at [x], [y], kept there [heldMs], and taken
     * up — or the touch taken away from it, if [taken] — at [toX].
     */
    private fun touch(view: View, x: Float, y: Float, heldMs: Long = 60, toX: Float = x, taken: Boolean = false) {
        val down = android.os.SystemClock.uptimeMillis()
        one(view, MotionEvent.ACTION_DOWN, x, y, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(heldMs))
        if (toX != x) {
            for (step in 1..6) one(view, MotionEvent.ACTION_MOVE, x + (toX - x) * step / 6f, y, down)
        }
        one(view, if (taken) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, toX, y, down)
    }

    /**
     * Two fingers, the first left where it came down at [x], [y] and
     * the second moved away from it, and all of it inside the time a
     * tap takes.
     */
    private fun quickPinchFrom(view: View, x: Float, y: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        val second = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val secondUp = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        one(view, MotionEvent.ACTION_DOWN, x, y, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, second, x, x + 300f, y, down)
        for (step in 1..6) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            two(view, MotionEvent.ACTION_MOVE, x, x + 300f + 60f * step, y, down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, secondUp, x, x + 660f, y, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        one(view, MotionEvent.ACTION_UP, x, y, down)
        assertTrue("that took longer than a tap may", android.os.SystemClock.uptimeMillis() - down < HemisphereView.TAP_MS)
    }

    /** Two fingers put down [from] apart and moved to [to] apart, across the middle of [view]. */
    private fun pinch(view: View, from: Float, to: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        val cx = view.width / 2f
        val cy = view.height / 2f
        one(view, MotionEvent.ACTION_DOWN, cx - from / 2, cy, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), cx - from / 2, cx + from / 2, cy, down)
        for (step in 1..12) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            val span = from + (to - from) * step / 12f
            two(view, MotionEvent.ACTION_MOVE, cx - span / 2, cx + span / 2, cy, down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), cx - to / 2, cx + to / 2, cy, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        one(view, MotionEvent.ACTION_UP, cx - to / 2, cy, down)
        idle()
    }

    // -------------------------------------------------------------- tests

    @Test
    fun `on its side the solar system has the left half and the world the right, at one size`() = app { app ->
        assertTrue("the phone is on its side on the world's clock and nothing happened", app.exhibitForTest())
        relaid(app)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        val screen = app.findViewById<View>(android.R.id.content)
        assertEquals(View.VISIBLE, sky.visibility)
        // The left half the width halved and rounded down, the right half
        // the rest — see [HalvesLayout]: they meet, and reach both edges.
        assertEquals("the world's half", screen.width - screen.width / 2, world.width)
        assertEquals("the sky's half", screen.width / 2, sky.width)
        // The sky on the left and the world on the right, as the two
        // stand in the list of clocks: asked for from a phone.
        assertEquals("where the sky's half begins", 0, sky.left)
        assertEquals("where the world's half ends", screen.width, world.right)
        assertEquals("where the world's half begins", sky.right, world.left)
        assertEquals(world.height, sky.height)
        val r = worldRadius(world)
        println("MEASURE on a screen ${screen.width}x${screen.height}: the world %.1f px in radius and the solar system %.1f, each in a half ${world.width} wide".format(r, sky.dialRadiusForTest()))
        assertEquals("the solar system's radius beside a world of $r", r, sky.dialRadiusForTest(), 1f)
        // As it comes: the size it always came at, the bare world's —
        // which is a world opened out past where its ring of hours has
        // faded, so with no dial round it, and no date under the sky.
        assertEquals("the world's size as it comes", Hemisphere.WORLD_BARE, world.worldShare(), 1e-4f)
        assertEquals("the ring round the world as it comes", 0f, Hemisphere.ringFade(world.zoom), 0f)
        assertEquals("the sky's date as it comes", 0f, sky.dateShare, 0f)
        // Neither runs out of its half, and they do not meet.
        assertTrue("the two meet in the middle", 2f * r < world.width)
        assertTrue(2f * r <= world.height)
        // And the card's furniture is out of the way.
        assertEquals(View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
        assertEquals(View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
        assertFalse("the system's bars are across the top of the two", barsShown(app))
        val map = shoot(app, "desk-as-it-comes")
        oneSizeOnTheGlass(map, "as it comes")
        // On the glass: something of the sky left of the middle and
        // something of the world right of it, on the line through both.
        fun lit(x: Int): Boolean {
            val p = map.getPixel(x, map.height / 2 + (r * 0.5f).toInt())
            return (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF) > 40
        }
        assertTrue("nothing is drawn in the sky's half", (0 until map.width / 2 step 3).any { lit(it) })
        assertTrue("nothing is drawn in the world's half", (map.width / 2 until map.width step 3).any { lit(it) })
        // One piece of space behind both: either side of the middle, in
        // a corner where there is nothing, it is the same black.
        assertEquals("what is behind the sky's half", map.getPixel(map.width / 2 - 20, 12), map.getPixel(map.width / 2 + 20, 12))
        assertEquals(HemisphereView.SPACE, map.getPixel(map.width / 2 + 20, 12))
        // No dial: round the world, outside its air, nothing is lit — no
        // hour, no tick, no sun and no moon.
        val wx = world.left + world.width / 2
        val wy = world.top + world.height / 2
        var dial = 0
        for (y in 0 until map.height step 2) for (x in world.left until world.right step 2) {
            if (Math.hypot((x - wx).toDouble(), (y - wy).toDouble()) < r * 1.12) continue
            val p = map.getPixel(x, y)
            if ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF) > 120) dial++
        }
        println("MEASURE what is lit round the world beside the sky: $dial pixels")
        assertEquals("pixels of a dial round the world beside the sky", 0, dial)
        // And no date under the sky: the world beside it says when it is.
        assertEquals("the date under the solar system at its least", 0, sky.sevenBarCharsForTest() + sky.screenCharsForTest())
        assertTrue("a date that is not there can be touched", sky.dateRowForTest().isEmpty)
    }

    /**
     * "En el modo exposición del hemisférico se nota una raya divisoria en
     * medio." The two halves were laid out in pixels, half of the width
     * the screen had when the desk was put up — with the navigation bar
     * still in it — and stayed so when the bars went: a strip of the card
     * between the sky and the world as wide as the bar had been. And on a
     * screen an odd number of pixels wide, a pixel of it between two
     * halves each rounded down. Two halves of the screen as it is, meeting
     * in the middle, with space behind them right across.
     */
    @Test
    fun `the two halves meet in the middle, whatever width the screen has come to`() = app { app ->
        val screen = app.findViewById<View>(android.R.id.content)
        val w = screen.width
        val h = screen.height
        val strip = (48 * app.resources.displayMetrics.density).toInt()
        fun lay(width: Int) {
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, width, h)
        }
        lay(w - strip)
        app.applyExhibitForTest()
        idle()
        lay(w - strip)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        for (width in listOf(w, w - 1)) {
            lay(width)
            idle()
            println("MEASURE $width wide: the sky ${sky.left}..${sky.right}, the world ${world.left}..${world.right}")
            assertEquals("the sky's half", 0, sky.left)
            assertEquals("the sky and the world do not meet", sky.right, world.left)
            assertEquals("the world's half does not reach the edge", width, world.right)
            assertTrue("halves not halves: ${sky.width} and ${world.width}", Math.abs(sky.width - world.width) <= 1)
            val map = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
            screen.draw(Canvas(map))
            var line = 0
            for (x in sky.right - 3..sky.right + 2) for (y in 0 until h step 4) {
                if (map.getPixel(x, y) != HemisphereView.SPACE) line++
            }
            println("MEASURE $width wide: $line pixels down the middle that are not space")
            assertEquals("a line down the middle, $width wide", 0, line)
        }
    }

    @Test
    fun `a pinch on either is the size of both, between a least and a most`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        fun same(what: String) {
            relaid(app)
            assertEquals("$what: the sky's radius beside a world of ${worldRadius(world)}", worldRadius(world), sky.dialRadiusForTest(), 1f)
        }
        val start = worldRadius(world)
        shoot(app, "desk-before-the-pinch")
        // "Si reduces mucho el radio de ambos … ahí cuadra meter dial para
        // el globo y fecha para el orrery": all the way in, and it stops at
        // the least — the world inside its ring of hours, as on its own
        // card, and the sky's date under it.
        repeat(3) { pinch(sky, 900f, 520f) }
        val least = worldRadius(world)
        println("MEASURE all the way in: from %.1f px to %.1f".format(start, least))
        assertEquals(Hemisphere.ZOOM_MIN, world.zoom, 0f)
        assertEquals("the world's size at the least", Hemisphere.WORLD_RINGED, world.worldShare(), 1e-4f)
        assertEquals("the ring round the world at the least", 1f, Hemisphere.ringFade(world.zoom), 0f)
        assertEquals("the sky's date at the least", 1f, sky.dateShare, 0f)
        same("at the least")
        val small = shoot(app, "desk-at-its-least")
        assertTrue("no date drawn under the sky at the least", sky.sevenBarCharsForTest() + sky.screenCharsForTest() > 0)
        assertFalse("a date drawn and not to be touched", sky.dateRowForTest().isEmpty)
        // The ring on the glass: round the world, outside its air, lit.
        val wx = world.left + world.width / 2
        val wy = world.top + world.height / 2
        var dial = 0
        for (y in 0 until small.height step 2) for (x in world.left until world.right step 2) {
            if (Math.hypot((x - wx).toDouble(), (y - wy).toDouble()) < least * 1.12) continue
            val p = small.getPixel(x, y)
            if ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF) > 120) dial++
        }
        println("MEASURE what is lit round the world at the least: $dial pixels")
        assertTrue("no dial round the world at the least: $dial pixels", dial > 500)
        // How bright the date is: the most of blue over the black in its row.
        fun dateLight(map: Bitmap): Int {
            val row = sky.dateRowForTest()
            var most = 0
            for (y in (sky.top + row.top).toInt() until (sky.top + row.bottom).toInt().coerceAtMost(map.height)) {
                for (x in (sky.left + row.left).toInt() until (sky.left + row.right).toInt()) {
                    most = maxOf(most, map.getPixel(x, y) and 0xFF)
                }
            }
            return most - (HemisphereView.SPACE and 0xFF)
        }
        val whole = dateLight(small)
        // Part of the way back out, both part there, faded in together.
        app.sizeTheDeskForTest(Hemisphere.worldRadius(Hemisphere.ZOOM_MIN + 0.16f * (Hemisphere.ZOOM_MAX - Hemisphere.ZOOM_MIN), ringed = true))
        println("MEASURE part of the way out: the ring %.3f there, the date %.3f".format(Hemisphere.ringFade(world.zoom), sky.dateShare))
        assertTrue("the ring is all or nothing", Hemisphere.ringFade(world.zoom) in 0.2f..0.8f)
        assertEquals("the date does not come with the ring", Hemisphere.ringFade(world.zoom), sky.dateShare, 0f)
        val part = dateLight(shoot(app, "desk-part-way"))
        println("MEASURE the date's light: %d over the black whole, %d with %.2f of it".format(whole, part, sky.dateShare))
        assertEquals("the date drawn other than as much as it is there", whole * sky.dateShare, part.toFloat(), whole * 0.12f)
        repeat(3) { pinch(sky, 900f, 520f) }
        // Two fingers on the sky, moved apart — well apart, since the
        // first centimetre of a pinch is the phone making up its mind —
        // and still short of the most.
        pinch(sky, 600f, 800f)
        val grown = worldRadius(world)
        println("MEASURE two fingers on the solar system from 600 to 800 px apart: both from %.1f px to %.1f".format(least, grown))
        assertTrue("a pinch on the sky left the world at $grown", grown > least * 1.05f)
        assertTrue("a pinch short of the most reached it", world.zoom < world.zoomMost)
        same("after a pinch on the sky")
        // And short of the most it has not pushed the sky's orbits out,
        // which is what a pinch does on the sky's own card.
        assertEquals("how far out the sky's orbits are after a pinch on it", 1f, sky.orreryZoomForTest(), 0f)
        assertEquals("what was written down", world.worldShare(), prefs.getFloat(Prefs.DESK_SHARE, 0f), 1e-6f)
        // And on the world, moved together again.
        pinch(world, 860f, 700f)
        val shrunk = worldRadius(world)
        assertTrue("a pinch on the world left it at $shrunk", shrunk < grown * 0.98f)
        same("after a pinch on the world")
        assertEquals(world.worldShare(), prefs.getFloat(Prefs.DESK_SHARE, 0f), 1e-6f)
        // All the way out, and it stops at the most: the largest the
        // sky's own dial is drawn, inside its half.
        repeat(4) { pinch(world, 520f, 1000f) }
        val most = worldRadius(world)
        println("MEASURE the two at their least %.1f px and at their most %.1f, in halves %d wide and %d tall".format(least, most, world.width, world.height))
        // The world as far out as it goes here: which is as large as
        // the sky's own dial can be drawn, or short of that by the room
        // the moon's mark on the rim is left.
        assertEquals("how far out the world is at the most", world.zoomMost, world.zoom, 0f)
        assertTrue("the world at its most is larger than the sky can be drawn", world.worldShare() <= Desk.WORLD_MOST + 1e-4f)
        assertTrue("the sky beside it is ${sky.dialScale} of its full size", sky.dialScale > 0.95f && sky.dialScale <= ClockView.MAX_SCALE)
        same("at the most")
        assertTrue("the most, $most, runs out of a half ${world.height} tall", 2f * most <= world.height)
        assertTrue("the two meet in the middle at their most", 2f * most < world.width)
        assertTrue("the most is $most and the least $least", most > least * 1.2f)
        val large = shoot(app, "desk-at-its-most")
        oneSizeOnTheGlass(large, "at their most")
        // Pinched out to the height of the screen there is no date drawn
        // across the foot of the sky either: nothing is lit in the row's
        // colour there.
        val foot = sky.top + sky.height / 2 + (most * 0.92f).toInt()
        var dated = 0
        for (y in foot until large.height) for (x in sky.left + sky.width / 4 until sky.left + 3 * sky.width / 4) {
            val p = large.getPixel(x, y)
            if ((p and 0xFF) > 150 && (p shr 16 and 0xFF) < 80) dated++
        }
        assertEquals("pixels of a date across the foot of the sky", 0, dated)
        assertEquals(0, sky.sevenBarCharsForTest() + sky.screenCharsForTest())
        assertTrue("a date that is not drawn can still be touched at ${sky.dateRowForTest()}", sky.dateRowForTest().isEmpty)
    }

    /**
     * The sky's date stands under its rim and never on it, whichever way
     * the world beside it is looked at. The two views with no ring of
     * hours did not come in as small as the two that have one, and the
     * date came all the same, across the foot of the solar system: on the
     * ball and from over you, at the least there was.
     */
    @Test
    fun `the date under the sky never stands on its rim, whichever way the world is seen`() {
        for (view in Hemisphere.View.entries) for (ring in listOf(true, false)) {
            prefs.edit()
                .putString(Prefs.HEMISPHERE_VIEW, view.key)
                .putBoolean(Prefs.HEMISPHERE_RING, ring)
                .putFloat(Prefs.LAST_LATITUDE, 40.4f)
                .putFloat(Prefs.LAST_LONGITUDE, -3.7f)
                .commit()
            app { app ->
                relaid(app)
                val world = app.hemisphereForTest()!!
                val sky = app.deskSkyForTest()!!
                assertEquals(view, world.view)
                var dated = 0
                val map = Bitmap.createBitmap(sky.width, sky.height, Bitmap.Config.ARGB_8888)
                for (step in 0..20) {
                    app.sizeTheDeskForTest(0.34f + step * 0.005f)
                    sky.draw(Canvas(map))
                    val r = sky.dialRadiusForTest()
                    if (sky.dateShare <= 0.01f) {
                        assertTrue("no date, and one to be touched", sky.dateRowForTest().isEmpty)
                        continue
                    }
                    dated++
                    // The figures begin 0.45 of their own height, which is 0.13 of the dial's, under the top of what is touched.
                    val figures = sky.dateRowForTest().top + 0.45f * 0.13f * r
                    val rim = sky.height / 2f + r
                    assertTrue("$view, ring $ring: the date at $figures on a rim at $rim, the world ${world.worldShare()}", figures > rim + 2f)
                }
                println("MEASURE the desk, ${view.key}, ring $ring: a date at $dated of 21 sizes")
                assertTrue("$view, ring $ring: never a date", dated > 4)
            }
        }
    }

    /**
     * "Permite también hacer zoom dentro del Orrery para dejarlo como
     * calendario": at their most, opening the sky further pushes its
     * orbits out towards the year's calendar, as on its own card, and the
     * two stay as large as they are; closing it brings the orbits back in
     * before it makes the two smaller.
     */
    @Test
    fun `at their most a pinch on the sky opens it into the year's calendar`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        repeat(4) { pinch(world, 520f, 1000f) }
        val most = world.zoom
        assertEquals(world.zoomMost, most, 0f)
        pinch(sky, 500f, 800f)
        val pushed = sky.orreryZoomForTest()
        println("MEASURE at their most, two fingers on the sky from 500 to 800 px: its orbits pushed out %.3f times, the world at %.3f".format(pushed, world.zoom))
        assertTrue("the sky's orbits were not pushed out: $pushed", pushed > 1.3f)
        assertEquals("the world moved with the sky's orbits", most, world.zoom, 0f)
        shoot(app, "desk-sky-as-calendar")
        // Closing it: the orbits first, and the two not until they are home.
        pinch(sky, 800f, 600f)
        assertTrue("the orbits did not come in", sky.orreryZoomForTest() < pushed)
        assertEquals("the two got smaller with the orbits still out", most, world.zoom, 0f)
        repeat(3) { pinch(sky, 900f, 500f) }
        assertEquals("the orbits are not home", 1f, sky.orreryZoomForTest(), 0f)
        assertTrue("and then the two did not get smaller", world.zoom < most)
    }

    /**
     * Past either end of its calendar — see [DeepSky] — the sky has no room
     * under it for all there is to tell, and tells it over itself, for a
     * while; and the world beside it says no date, there being none.
     */
    @Test
    fun `beside the world the sky tells of all of time, and there is no date to say`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        val map = Bitmap.createBitmap(sky.width, sky.height, Bitmap.Config.ARGB_8888)
        app.sizeTheDeskForTest(0.44f)
        sky.draw(Canvas(map))
        assertTrue("there is a date under the sky at its largest: ${sky.dateShare}", sky.dateShare < 0.5f)
        assertTrue("and none beside it", world.dayBeside!!.invoke() != null)
        sky.standInDeepTime(DeepTime.Station.CHICXULUB.place)
        sky.draw(Canvas(map))
        assertEquals("the day there is not is said beside it", null, world.dayBeside!!.invoke())
        assertTrue("it is not told of over the sky for long enough to be read", sky.deepForTest().asksForFrames())
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(12))
        sky.draw(Canvas(map))
        assertTrue("it never rests", !sky.deepForTest().asksForFrames())
    }

    /**
     * With no moon's mark on the rim the world by itself goes out to
     * the edge of its room, which is further than the sky beside it can
     * be drawn. Here it stops where the sky does.
     */
    @Test
    fun `with nothing on its rim the world still stops where the sky does`() {
        prefs.edit().putBoolean(Prefs.HEMISPHERE_MOON, false).commit()
        app { app ->
            relaid(app)
            val world = app.hemisphereForTest()!!
            val sky = app.deskSkyForTest()!!
            repeat(4) { pinch(world, 520f, 1000f) }
            relaid(app)
            println("MEASURE with no moon on the rim, at the most: the world %.1f px and the sky %.1f, of a half %d tall".format(worldRadius(world), sky.dialRadiusForTest(), world.height))
            assertEquals("the sky at its largest", ClockView.MAX_SCALE, sky.dialScale, 0.002f)
            assertEquals(worldRadius(world), sky.dialRadiusForTest(), 1f)
            assertEquals(Desk.WORLD_MOST, world.worldShare(), 0.002f)
            assertTrue("the world could be opened no further by itself", world.zoomMost < Hemisphere.ZOOM_MAX)
        }
    }

    /**
     * What stands round the world is what its size hangs on — the ring of
     * hours, the moon, the side it is looked at from — and a setting of
     * those changed over the desk made it one size and left the solar
     * system another, until the phone was stood up or the app opened
     * again: they are what they are from a fresh start.
     */
    @Test
    fun `the two are one size after what stands round the world is changed`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyExhibitForTest()
            idle()
            relaid(c.get())
            val came = worldRadius(c.get().hemisphereForTest()!!)
            for (kept in listOf(null, 0.39f)) {
                prefs.edit().also { if (kept == null) it.remove(Prefs.DESK_SHARE) else it.putFloat(Prefs.DESK_SHARE, kept) }.commit()
                for (change in listOf<Pair<String, Any?>>(
                    Prefs.HEMISPHERE_VIEW to "globe", Prefs.HEMISPHERE_VIEW to "south",
                    Prefs.HEMISPHERE_RING to false, Prefs.HEMISPHERE_MOON to false, Prefs.HEMISPHERE_MOON to null
                )) {
                    // As it is done: the settings opened over the clock, and closed.
                    c.pause().stop()
                    prefs.edit().remove(Prefs.HEMISPHERE_VIEW).remove(Prefs.HEMISPHERE_RING).remove(Prefs.HEMISPHERE_MOON).also {
                        when (val v = change.second) { is Boolean -> it.putBoolean(change.first, v); is String -> it.putString(change.first, v) }
                    }.commit()
                    c.restart().resume()
                    idle()
                    relaid(c.get())
                    val world = c.get().hemisphereForTest()!!
                    val r = worldRadius(world)
                    val sky = c.get().deskSkyForTest()!!.dialRadiusForTest()
                    println("MEASURE kept at $kept, ${change.first} to ${change.second}: the world %.1f px and the sky %.1f".format(r, sky))
                    assertEquals("${change.first} to ${change.second}: the sky beside a world of $r", r, sky, 1f)
                    assertEquals("${change.first} to ${change.second}: not the size it was left", if (kept == null) came else kept * world.height, r, 1f)
                    assertTrue("it can be opened past where the sky stops", world.worldShareAtForTest(world.zoomMost) <= Desk.WORLD_MOST + 0.002f)
                }
            }
        }
    }

    /**
     * A size written down before it was kept as a share was the zoom of
     * the world without its ring: read as the size it gave, once.
     */
    @Test
    fun `a size written down the old way is read as the size it was`() {
        prefs.edit().putFloat(Prefs.DESK_ZOOM, 1.5f).commit()
        app { app ->
            relaid(app)
            val world = app.hemisphereForTest()!!
            assertEquals("the old size", Hemisphere.worldRadius(1.5f, ringed = false), world.worldShare(), 1e-4f)
        }
    }

    @Test
    fun `the size is kept for the next time, and a broken one is the least`() {
        var kept = 0f
        app { app ->
            relaid(app)
            pinch(app.deskSkyForTest()!!, 600f, 860f)
            kept = app.hemisphereForTest()!!.zoom
            assertTrue(kept > Hemisphere.ZOOM_MIN)
        }
        app { app ->
            relaid(app)
            assertEquals("how far out the world is the next time", kept, app.hemisphereForTest()!!.zoom, 0f)
            assertEquals(worldRadius(app.hemisphereForTest()!!), app.deskSkyForTest()!!.dialRadiusForTest(), 1f)
        }
        prefs.edit().putFloat(Prefs.DESK_SHARE, Float.NaN).commit()
        app { app -> assertEquals(Hemisphere.ZOOM_MIN, app.hemisphereForTest()!!.zoom, 0f) }
        prefs.edit().putFloat(Prefs.DESK_SHARE, 40f).commit()
        app { app ->
            relaid(app)
            val world = app.hemisphereForTest()!!
            assertEquals("a size past the most", world.zoomMost, world.zoom, 0f)
            assertEquals(worldRadius(world), app.deskSkyForTest()!!.dialRadiusForTest(), 1f)
        }
    }

    @Test
    fun `off the clock's card the world has its screen back, and what it was opened to`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        pinch(sky, 600f, 860f)
        assertTrue(world.zoom > Hemisphere.ZOOM_MIN)
        app.goToForTest(Card.ALARM)
        idle(2)
        app.applyExhibitForTest()
        relaid(app)
        assertFalse("the alarms' card is a desk", app.exhibitForTest())
        assertEquals(View.GONE, sky.visibility)
        assertEquals("the world's width, off the desk", app.findViewById<View>(android.R.id.content).width, world.width)
        assertEquals("how far out the world is, off the desk", Hemisphere.ZOOM_MIN, world.zoom, 0f)
        assertEquals(Hemisphere.ZOOM_MAX, world.zoomMost, 0f)
        assertEquals(View.VISIBLE, app.findViewById<View>(R.id.settings_button).visibility)
        assertEquals(View.VISIBLE, app.findViewById<View>(R.id.home_button_row).visibility)
        assertTrue("the system's bars did not come back with the card", barsShown(app))
        assertNull(sky.onPinched)
        assertNull("the world still sizes a sky that is not there", world.onZoomed)
        assertNull(world.onMarginTapped)
        // And back on it, the two are as they were left.
        app.goToForTest(Card.CLOCK)
        idle(2)
        app.applyExhibitForTest()
        relaid(app)
        assertTrue(app.exhibitForTest())
        assertEquals(prefs.getFloat(Prefs.DESK_SHARE, 0f), world.worldShare(), 1e-6f)
        assertEquals(worldRadius(world), sky.dialRadiusForTest(), 1f)
    }

    @Test
    fun `a tap beside the world brings the buttons back, and they go again`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        val settings = app.findViewById<View>(R.id.settings_button)
        assertEquals(View.GONE, settings.visibility)
        assertFalse(barsShown(app))
        // A corner of the world's half, which is not the world — and
        // not so far into the corner that a finger which had come down
        // at nowhere at all would be near enough to it to pass.
        touch(world, 90f, 60f)
        assertEquals("a tap beside the world", View.VISIBLE, settings.visibility)
        assertEquals(View.VISIBLE, app.findViewById<View>(R.id.home_button_row).visibility)
        assertTrue("the buttons came back and the system's bars did not", barsShown(app))
        assertTrue("the buttons came back and the desk went", app.exhibitForTest())
        idle(Exhibit.CHROME_MS / 1000 + 1)
        assertEquals("the buttons, a few seconds on", View.GONE, settings.visibility)
        assertFalse("the system's bars, a few seconds on", barsShown(app))
        // A tap on the world itself is the world's.
        touch(world, world.width / 2f, world.height / 2f)
        assertEquals("a tap on the world", View.GONE, settings.visibility)
        // And beside it, only a tap is a tap. A finger that came down
        // there and went somewhere is the beginning of a swipe to
        // another card; one that stayed is nothing being asked; and one
        // the touch was taken from did not finish.
        touch(world, 60f, world.height - 130f, toX = 360f)
        assertEquals("a swipe from beside the world", View.GONE, settings.visibility)
        touch(world, 90f, 60f, heldMs = 900)
        assertEquals("a finger left beside the world", View.GONE, settings.visibility)
        touch(world, 90f, 60f, taken = true)
        assertEquals("a touch beside the world that was taken away", View.GONE, settings.visibility)
        // Nor are two fingers, however still the first is kept and
        // however quick they are: on the world or beside it, that is a
        // pinch.
        quickPinchFrom(world, world.width / 2f, world.height / 2f)
        assertEquals("a quick pinch on the world", View.GONE, settings.visibility)
        quickPinchFrom(world, 90f, 60f)
        assertEquals("a quick pinch from beside the world", View.GONE, settings.visibility)
        // After all of which a tap is still one, somewhere else.
        touch(world, world.width - 90f, world.height - 60f)
        assertEquals("a tap beside the world, after those", View.VISIBLE, settings.visibility)
    }

    /**
     * This app is not built again when the phone is turned over, so the
     * world that is laid down is the world that was standing: opened
     * out as far as somebody had opened it, which is not the size of
     * the two. Each is kept and neither is the other's.
     */
    @Test
    fun `stood up again the world is as it was before it was laid down, and the two keep their own size`() {
        // With nothing on its rim, so that the most the world goes here
        // is short of the most it goes by itself.
        prefs.edit().putBoolean(Prefs.HEMISPHERE_MOON, false).commit()
        app { app ->
            relaid(app)
            val world = app.hemisphereForTest()!!
            val sky = app.deskSkyForTest()!!
            val screen = app.findViewById<View>(android.R.id.content)
            val wide = screen.width
            val tall = screen.height
            assertTrue(app.exhibitForTest())
            assertTrue("the most the world goes beside the sky is all the way", world.zoomMost < Hemisphere.ZOOM_MAX)
            // Stood up: one world the width of the screen, opened out
            // by hand as far as it goes.
            turned(app, tall, wide)
            assertFalse("a phone standing up is a desk", app.exhibitForTest())
            assertEquals(tall, world.width)
            assertEquals(View.GONE, sky.visibility)
            // The card's own furniture back, which on the same card
            // nothing but the desk going gives it.
            assertEquals("the settings button, stood up", View.VISIBLE, app.findViewById<View>(R.id.settings_button).visibility)
            assertEquals("the row of buttons, stood up", View.VISIBLE, app.findViewById<View>(R.id.home_button_row).visibility)
            assertTrue("the system's bars, stood up", barsShown(app))
            repeat(4) { pinch(world, 300f, 900f) }
            val standing = world.zoom
            assertEquals("how far the world opens standing up", Hemisphere.ZOOM_MAX, standing, 0f)
            assertFalse("a pinch on the world standing up was written down as the size of the two", prefs.contains(Prefs.DESK_SHARE))
            // Laid down: the two at their own size, which is the bare
            // world's until it has been set.
            turned(app, wide, tall)
            assertTrue(app.exhibitForTest())
            assertEquals("the size of the two, never set", Hemisphere.WORLD_BARE, world.worldShare(), 1e-4f)
            pinch(sky, 680f, 580f)
            val lying = world.zoom
            assertTrue(lying > Hemisphere.ZOOM_MIN && lying < standing)
            // The window given another width while it lies there: the
            // halves are halves of what it is now.
            turned(app, 2000, tall)
            assertTrue(app.exhibitForTest())
            assertEquals("the world's half of a window 2000 wide", 1000, world.width)
            assertEquals("the sky's half of a window 2000 wide", 1000, sky.width)
            assertEquals(2000, world.right)
            assertEquals(0, sky.left)
            assertEquals("the size of the two in a narrower window", lying, world.zoom, 0f)
            assertEquals(worldRadius(world), sky.dialRadiusForTest(), 1f)
            // And stood up again, the world is where it was left
            // standing, and the size of the two is still written.
            turned(app, tall, wide)
            assertFalse(app.exhibitForTest())
            println("MEASURE the world opened to %.2f standing up, the two to %.2f lying down, and stood up again the world at %.2f".format(standing, lying, world.zoom))
            assertEquals("how far out the world is, stood up again", standing, world.zoom, 0f)
            // And at its least, with no ring round it, as large as a bare
            // world by itself: only beside the sky does it come in to
            // where the ring would leave it.
            val opened = world.zoom
            world.hourRing = false
            world.zoom = Hemisphere.ZOOM_MIN
            assertEquals("a bare world, stood up again", Hemisphere.WORLD_BARE, world.worldShare(), 1e-4f)
            world.hourRing = true
            world.zoom = opened
            assertEquals("the size of the two, after standing up", world.worldShareAtForTest(lying), prefs.getFloat(Prefs.DESK_SHARE, 0f), 1e-6f)
            turned(app, wide, tall)
            assertEquals("the size of the two, laid down again", lying, world.zoom, 0f)
        }
    }

    /**
     * The sky beside the world is the one on the solar system's own
     * card, told the same things — and one thing more. A knock takes
     * that one apart, and its card has a toolbox to put it back; this
     * one has no toolbox, and is not to be taken apart.
     */
    @Test
    fun `the sky beside the world is told what the solar system's card is, and a knock leaves it whole`() {
        prefs.edit().putBoolean(Prefs.ZODIAC, true).putBoolean(Prefs.COMETS, true).commit()
        shadowOf(context.getSystemService(android.hardware.SensorManager::class.java))
            .addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_ACCELEROMETER))
        app { app ->
            relaid(app)
            val sky = app.deskSkyForTest()!!
            val card = app.orreryCardForTest()!!
            assertTrue("the sky beside the world is a dial with hands", sky.skyOnly)
            assertEquals("what the sky beside the world wears", card.theme, sky.theme)
            assertTrue("the zodiac that was asked for", card.zodiacShown && sky.zodiacShown)
            assertTrue("the comets that were asked for", card.cometsEnabled && sky.cometsEnabled)
            rap()
            idle()
            assertFalse("a knock took the solar system beside the world apart, and nothing puts it back", sky.isDisarranged())
            // And that was a knock: heard, the same one takes it apart.
            sky.shakeDropEnabled = true
            ShadowSystemClock.advanceBy(Duration.ofSeconds(3))
            rap()
            assertTrue("what was tried was not a knock", sky.isDisarranged())
        }
    }

    /**
     * No date is for the sky beside the world and for no other. The same
     * sky on its own card, in a room just as short and drawn just as
     * large, keeps its date: across the foot of its orbits, which is
     * where it has always been put when there is nowhere else, and which
     * on its own card is better than a sky that cannot say when it is.
     */
    @Test
    fun `only the sky beside the world writes no date`() = app { app ->
        relaid(app)
        val beside = app.deskSkyForTest()!!
        val own = app.orreryCardForTest()!!
        for (sky in listOf(beside, own)) {
            sky.dialScale = ClockView.MAX_SCALE
            sky.measure(
                View.MeasureSpec.makeMeasureSpec(1336, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY)
            )
            sky.layout(0, 0, 1336, 1233)
            sky.draw(Canvas(Bitmap.createBitmap(1336, 1233, Bitmap.Config.ARGB_8888)))
        }
        // Written in whichever face its year is written in: bars to
        // 2012, the phone's own type from 2013 — see [OrreryYear].
        assertEquals("the date of the sky beside the world", 0, beside.sevenBarCharsForTest() + beside.screenCharsForTest())
        assertTrue(beside.dateRowForTest().isEmpty)
        assertEquals(
            "the date of the sky on its own card, with no room under it",
            own.orreryDateDigits().length, own.sevenBarCharsForTest() + own.screenCharsForTest()
        )
        assertFalse("the date on the sky's own card cannot be touched", own.dateRowForTest().isEmpty)
        val row = own.dateRowForTest()
        assertTrue("it is at $row, which is not across the foot of the sky", row.top > 1233f * 0.75f && row.top < 1233f)
    }

    /**
     * The most the world may be opened is a limit on where it stands as
     * well as on where it goes: told a most that is short of where it
     * is, it comes in to it.
     */
    /**
     * No way from the desk to the month or the alarms. Asked for from a
     * phone: neither button among the ones a tap brings back, and no
     * swiping across to them. Stood up, both are back.
     */
    @Test
    fun `on its side there is no way to the month or the alarms`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        touch(world, 90f, 60f)
        assertEquals("the buttons a tap brings back", View.VISIBLE, app.findViewById<View>(R.id.home_button_row).visibility)
        assertEquals("the way to the month", View.GONE, app.findViewById<View>(R.id.to_calendar_button).visibility)
        assertEquals("the way to the alarms", View.GONE, app.findViewById<View>(R.id.to_alarms_button).visibility)
        assertEquals("the way to the stopwatch", View.VISIBLE, app.findViewById<View>(R.id.to_stopwatch_button).visibility)
        val pager = app.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager)
        assertFalse("the desk can be swiped off", pager.isUserInputEnabled)
        val screen = app.findViewById<View>(android.R.id.content)
        turned(app, screen.height, screen.width)
        assertFalse(app.exhibitForTest())
        assertEquals("the way to the month, stood up", View.VISIBLE, app.findViewById<View>(R.id.to_calendar_button).visibility)
        assertEquals("the way to the alarms, stood up", View.VISIBLE, app.findViewById<View>(R.id.to_alarms_button).visibility)
        assertTrue("stood up, the clock cannot be swiped off", pager.isUserInputEnabled)
    }

    @Test
    fun `a most set short of where the world stands brings it in`() {
        val world = HemisphereView(context)
        world.zoom = Hemisphere.ZOOM_MAX
        world.zoomMost = 1.4f
        assertEquals("where the world stands, told its most is 1.4", 1.4f, world.zoom, 0f)
        world.zoom = 1.9f
        assertEquals("opened past its most", 1.4f, world.zoom, 0f)
        // And a most past all the way is all the way.
        world.zoomMost = 5f
        assertEquals(Hemisphere.ZOOM_MAX, world.zoomMost, 0f)
        world.zoom = 1.9f
        assertEquals(1.9f, world.zoom, 0f)
    }

    @Test
    fun `no other face has a sky beside it`() {
        for (face in Face.entries - Face.HEMISPHERE) {
            settle(face)
            app { app ->
                assertNull("$face has a sky waiting beside it", app.deskSkyForTest())
                assertNull(app.findViewById<View>(R.id.desk_sky_view))
            }
        }
    }

    /** And with the phone the usual way up there is one world, the width of the screen. */
    @Test
    @Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
    fun `upright, the world has the screen to itself`() = app { app ->
        relaid(app)
        assertFalse(app.exhibitForTest())
        assertEquals(View.GONE, app.deskSkyForTest()!!.visibility)
        assertEquals(app.findViewById<View>(android.R.id.content).width, app.hemisphereForTest()!!.width)
        assertEquals(View.VISIBLE, app.findViewById<View>(R.id.settings_button).visibility)
    }
}
