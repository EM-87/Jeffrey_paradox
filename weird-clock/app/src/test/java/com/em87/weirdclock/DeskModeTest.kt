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
            .commit()
        AlarmStore.forget()
    }

    private fun idle(seconds: Long = 1) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private fun app(look: (MainActivity) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyBedsideForTest()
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
    fun `it is the world's clock, on its side, and nothing else`() {
        for (face in Face.entries) for (card in Card.entries + null) for (landscape in listOf(true, false)) {
            assertEquals(
                "$face, $card, on its side $landscape",
                face == Face.HEMISPHERE && card == Card.CLOCK && landscape,
                Desk.wanted(face, card, landscape)
            )
        }
    }

    @Test
    fun `on its side the world has the left half and the solar system the right, at one size`() = app { app ->
        assertTrue("the phone is on its side on the world's clock and nothing happened", app.deskForTest())
        relaid(app)
        val world = app.hemisphereForTest()!!
        val sky = app.deskSkyForTest()!!
        val screen = app.findViewById<View>(android.R.id.content)
        assertEquals(View.VISIBLE, sky.visibility)
        assertEquals("the world's half", screen.width / 2, world.width)
        assertEquals("the sky's half", screen.width / 2, sky.width)
        assertEquals("where the world's half begins", 0, world.left)
        // To the right-hand edge, which on a screen an odd number of
        // pixels wide is a pixel past the middle.
        assertEquals("where the sky's half ends", screen.width, sky.right)
        assertEquals("where the sky's half begins", screen.width / 2f, sky.left.toFloat(), 1f)
        assertEquals(world.height, sky.height)
        val r = worldRadius(world)
        println("MEASURE on a screen ${screen.width}x${screen.height}: the world %.1f px in radius and the solar system %.1f, each in a half ${world.width} wide".format(r, sky.dialRadiusForTest()))
        assertEquals("the solar system's radius beside a world of $r", r, sky.dialRadiusForTest(), 1f)
        // As it comes: the world with its ring of hours round it, which
        // is the least it goes.
        assertEquals(Hemisphere.ZOOM_MIN, world.zoom, 0f)
        assertTrue("the world's ring of hours is off the glass", r * Hemisphere.WORLD_RINGED / world.worldShare() <= minOf(world.width, world.height) / 2f)
        // Neither runs out of its half, and they do not meet.
        assertTrue("the two meet in the middle", 2f * r < world.width)
        assertTrue(2f * r <= world.height)
        // And the card's furniture is out of the way.
        assertEquals(View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
        assertEquals(View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
        val map = shoot(app, "desk-as-it-comes")
        // On the glass: something of the world left of the middle and
        // something of the sky right of it, on the line through both.
        fun lit(x: Int): Boolean {
            val p = map.getPixel(x, map.height / 2 + (r * 0.5f).toInt())
            return (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF) > 40
        }
        assertTrue("nothing is drawn in the world's half", (0 until map.width / 2 step 3).any { lit(it) })
        assertTrue("nothing is drawn in the sky's half", (map.width / 2 until map.width step 3).any { lit(it) })
        // One piece of space behind both: either side of the middle, in
        // a corner where there is nothing, it is the same black.
        assertEquals("what is behind the sky's half", map.getPixel(map.width / 2 - 20, 12), map.getPixel(map.width / 2 + 20, 12))
        assertEquals(HemisphereView.SPACE, map.getPixel(map.width / 2 + 20, 12))
        // And the sky's date is under it, where there is room for it.
        assertEquals("the date under the solar system at its least", 8, sky.sevenBarCharsForTest())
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
        val least = worldRadius(world)
        // Two fingers on the sky, moved apart: well apart, since the
        // first centimetre of a pinch is the phone making up its mind.
        pinch(sky, 600f, 860f)
        val grown = worldRadius(world)
        println("MEASURE two fingers on the solar system from 600 to 860 px apart: both from %.1f px to %.1f".format(least, grown))
        assertTrue("a pinch on the sky left the world at $grown", grown > least * 1.05f)
        same("after a pinch on the sky")
        assertEquals("what was written down", world.zoom, prefs.getFloat(Prefs.DESK_ZOOM, 0f), 0f)
        // And on the world, moved together again.
        pinch(world, 860f, 640f)
        val shrunk = worldRadius(world)
        assertTrue("a pinch on the world left it at $shrunk", shrunk < grown * 0.97f)
        same("after a pinch on the world")
        assertEquals(world.zoom, prefs.getFloat(Prefs.DESK_ZOOM, 0f), 0f)
        // All the way in, and it stops at the least: the world with its
        // ring of hours.
        repeat(3) { pinch(sky, 900f, 520f) }
        assertEquals("the least the two go", least, worldRadius(world), 0.5f)
        assertEquals(Hemisphere.ZOOM_MIN, world.zoom, 0f)
        same("at the least")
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
        assertTrue("the most is $most and the least $least", most > least * 1.15f)
        val large = shoot(app, "desk-at-its-most")
        // Pinched out to the height of the screen there is no room
        // under the sky for its date, and it is not drawn across the
        // foot of it: nothing is lit in the row's colour there.
        val foot = sky.top + sky.height / 2 + (most * 0.92f).toInt()
        var dated = 0
        for (y in foot until large.height) for (x in sky.left + sky.width / 4 until sky.left + 3 * sky.width / 4) {
            val p = large.getPixel(x, y)
            if ((p and 0xFF) > 150 && (p shr 16 and 0xFF) < 80) dated++
        }
        assertEquals("pixels of a date across the foot of the sky", 0, dated)
        assertEquals(0, sky.sevenBarCharsForTest())
        // A pinch on the sky has not pushed its orbits out, which is
        // what it does on the sky's own card.
        assertEquals(1f, sky.orreryZoomForTest(), 0f)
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
        prefs.edit().putFloat(Prefs.DESK_ZOOM, Float.NaN).commit()
        app { app -> assertEquals(Hemisphere.ZOOM_MIN, app.hemisphereForTest()!!.zoom, 0f) }
        prefs.edit().putFloat(Prefs.DESK_ZOOM, 40f).commit()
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
        app.applyBedsideForTest()
        relaid(app)
        assertFalse("the alarms' card is a desk", app.deskForTest())
        assertEquals(View.GONE, sky.visibility)
        assertEquals("the world's width, off the desk", app.findViewById<View>(android.R.id.content).width, world.width)
        assertEquals("how far out the world is, off the desk", Hemisphere.ZOOM_MIN, world.zoom, 0f)
        assertEquals(Hemisphere.ZOOM_MAX, world.zoomMost, 0f)
        assertEquals(View.VISIBLE, app.findViewById<View>(R.id.settings_button).visibility)
        assertNull(sky.onPinched)
        // And back on it, the two are as they were left.
        app.goToForTest(Card.CLOCK)
        idle(2)
        app.applyBedsideForTest()
        relaid(app)
        assertTrue(app.deskForTest())
        assertEquals(prefs.getFloat(Prefs.DESK_ZOOM, 0f), world.zoom, 0f)
        assertEquals(worldRadius(world), sky.dialRadiusForTest(), 1f)
    }

    @Test
    fun `a tap beside the world brings the buttons back, and they go again`() = app { app ->
        relaid(app)
        val world = app.hemisphereForTest()!!
        val settings = app.findViewById<View>(R.id.settings_button)
        assertEquals(View.GONE, settings.visibility)
        // A corner of the world's half, which is not the world.
        val down = android.os.SystemClock.uptimeMillis()
        one(world, MotionEvent.ACTION_DOWN, 30f, 30f, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        one(world, MotionEvent.ACTION_UP, 30f, 30f, down)
        assertEquals("a tap beside the world", View.VISIBLE, settings.visibility)
        assertTrue("the buttons came back and the desk went", app.deskForTest())
        idle(Bedside.CHROME_MS / 1000 + 1)
        assertEquals("the buttons, a few seconds on", View.GONE, settings.visibility)
        // A tap on the world itself is the world's.
        val again = android.os.SystemClock.uptimeMillis()
        one(world, MotionEvent.ACTION_DOWN, world.width / 2f, world.height / 2f, again)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        one(world, MotionEvent.ACTION_UP, world.width / 2f, world.height / 2f, again)
        assertEquals("a tap on the world", View.GONE, settings.visibility)
    }

    @Test
    fun `no other face has a sky beside it`() {
        for (face in Face.entries - Face.HEMISPHERE) {
            settle(face)
            app { app ->
                assertFalse("$face on its side is a desk", app.deskForTest())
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
        assertFalse(app.deskForTest())
        assertEquals(View.GONE, app.deskSkyForTest()!!.visibility)
        assertEquals(app.findViewById<View>(android.R.id.content).width, app.hemisphereForTest()!!.width)
        assertEquals(View.VISIBLE, app.findViewById<View>(R.id.settings_button).visibility)
    }
}
