package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a frame of the turning world costs, and what it does not do twice.
 *
 * The spinning globe was reported seizing up, and it was: every six
 * degrees of turn it projected a quarter of a million points through two
 * inverse trigonometric functions each, on the thread that draws, and
 * copied three maps' worth of pixels out of their bitmaps to read them.
 * The projection is kept now and the maps are read out once, and these
 * tests hold it to that by counting rather than by timing — a count is
 * the same on every machine, and the timing is printed beside it for
 * whoever is curious.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldFramesTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun noon(): Long =
        java.util.Calendar.getInstance().apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
            set(2026, java.util.Calendar.JUNE, 21, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun globe(which: Hemisphere.View = Hemisphere.View.GLOBE): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = which
            atMs = noon()
            clouds = cloudOf(
                Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFFFFFFFF.toInt()) }
            )
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1000, 1000)
        }

    private fun frame(v: View) {
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
    }

    /**
     * The world turned through a dozen steps is a dozen bakes of one
     * projection, not a dozen projections.
     */
    @Test
    fun `the projection is worked out once however far the world turns`() {
        val world = globe()
        val start = noon()
        val began = System.nanoTime()
        for (step in 0 until 12) {
            // Six minutes is a degree and a half, which is one step of the
            // bake's own quantisation, so every frame here is a new bake.
            world.atMs = start + step * 6 * 60_000L
            frame(world)
        }
        val took = (System.nanoTime() - began) / 1_000_000
        println("twelve turned frames of the globe with clouds: $took ms")
        assertTrue("only ${world.bakesForTest()} bakes for twelve turns", world.bakesForTest() >= 12)
        assertEquals("the projection was worked out again", 1, world.projectionsForTest())
    }

    /**
     * A new cloud is a new cloud and not a new world: its own disc is
     * painted again, and the ground, the night, the lights, the sun's
     * light and the air are left as they were.
     *
     * Every new field used to throw all of them away, so a world turned
     * through the hours, which is a new field every hour of it, painted
     * the whole world again on the thread that draws each time one was
     * worn: "sigue habiendo saltos al girar la esfera mientras las capas
     * cargan". And what is drawn is the same, to the pixel, as a world
     * that wore that cloud all along.
     */
    @Test
    fun `a new cloud repaints the cloud and nothing else`() {
        for (which in listOf(Hemisphere.View.NORTH, Hemisphere.View.SOUTH, Hemisphere.View.GLOBE)) {
            val world = globe(which)
            // And last night's lights, so there is a fourth disc to leave be.
            world.lights = NightLightStore.Sky(
                NightLights.Mode.CLEAN,
                NightLightStore.Layer(720, 360, ByteArray(720 * 360) { 200.toByte() }, "2026-06-20", 1),
                null,
                NightLights.RESIDUE_FLOOR_LEAST
            )
            frame(world)
            val painted = world.paintedForTest()
            val lightings = world.lightingsForTest()
            // Cloud over the top half of the map and none under it.
            val next = cloudOf(
                Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(0xFF000000.toInt())
                    Canvas(it).drawRect(0f, 0f, 720f, 180f, android.graphics.Paint().apply { color = 0xFFFFFFFF.toInt() })
                }
            )
            world.clouds = next
            val here = world.projectedHereForTest()
            val began = System.nanoTime()
            val worn = picture(world)
            val took = (System.nanoTime() - began) / 1_000_000
            val after = world.paintedForTest()
            println("MEASURE a new cloud on the ${which.key} view: painted $painted before, $after after, in $took ms")
            assertEquals("the ground was painted again for a new cloud", painted[0], after[0])
            assertEquals("the night was painted again for a new cloud", painted[1], after[1])
            assertEquals("the new cloud was not painted", painted[2] + 1, after[2])
            // Handed in by hand, with nobody to paint it elsewhere: here.
            assertEquals(here + 1, world.projectedHereForTest())
            assertEquals("the lights were painted again for a new cloud", painted[3], after[3])
            assertEquals("the sun's light and the air were worked out again for a new cloud", lightings, world.lightingsForTest())
            val fresh = picture(globe(which).apply {
                clouds = next
                lights = world.lights
            })
            var differ = 0
            for (y in 0 until worn.height) for (x in 0 until worn.width) if (worn.getPixel(x, y) != fresh.getPixel(x, y)) differ++
            assertEquals("not the picture of a world that wore the new cloud all along", 0, differ)
        }
    }

    private fun picture(v: View): Bitmap =
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    // Cloud over the northern half of the map and none over the southern.
    private fun halfCloud(): SatelliteClouds.Field = cloudOf(
        Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(0xFF000000.toInt())
            Canvas(it).drawRect(0f, 0f, 720f, 180f, android.graphics.Paint().apply { color = 0xFFFFFFFF.toInt() })
        }
    )

    /**
     * And on the two flat views, where the disc is turned when it is drawn
     * and not painted turned, a new cloud is painted where it is looked
     * up, off the thread that draws, and that thread only copies it in.
     */
    @Test
    fun `a flat world's new cloud is painted where it is looked up`() {
        for (which in listOf(Hemisphere.View.NORTH, Hemisphere.View.SOUTH, Hemisphere.View.GLOBE)) {
            val world = globe(which)
            val first = world.clouds!!
            val next = halfCloud()
            world.cloudsOn = { ms -> if (ms < noon() - 30 * 60_000L) next else first }
            world.lookUp = HemisphereView.ELSEWHERE
            frame(world)
            val painted = world.paintedForTest()
            val here = world.projectedHereForTest()
            // Two hours back, which has a cloud of its own.
            world.windForTest(-2 * 3_600_000L)
            frame(world)
            world.handedWhatItAskedFor()
            val worn = picture(world)
            assertSame("not wearing the cloud of the hour it was turned to", next, world.clouds)
            if (which == Hemisphere.View.GLOBE) {
                // The ball's disc is painted turned, at each step of its
                // turn, so on the ball it is painted here: once for the
                // two hours it was turned, with the cloud it had, and once
                // for the new one.
                assertEquals(painted[2] + 2, world.paintedForTest()[2])
                assertEquals(here + 2, world.projectedHereForTest())
            } else {
                assertEquals("the new cloud was not painted", painted[2] + 1, world.paintedForTest()[2])
                assertEquals("the new cloud was projected on the thread that draws", here, world.projectedHereForTest())
            }
            // Drawn first at now and then turned, as the other was: the
            // sun's light and the night are kept until the sun has moved
            // far enough to be worth working out again, and two hours of
            // June are not that far.
            val fresh = picture(globe(which).apply {
                clouds = next
                frame(this)
                windForTest(-2 * 3_600_000L)
            })
            var differ = 0
            for (y in 0 until worn.height) for (x in 0 until worn.width) if (worn.getPixel(x, y) != fresh.getPixel(x, y)) differ++
            assertEquals("not the picture of a world that wore the new cloud all along", 0, differ)
        }
    }

    /**
     * And a disc painted elsewhere is copied in only for the cloud and the
     * view it was painted for: a cloud set in the meantime, or the world
     * looked at from the other pole, is painted here.
     */
    @Test
    fun `a disc painted elsewhere is worn only for its own cloud and view`() {
        for (meantime in listOf("another cloud", "another view")) {
            val world = globe(Hemisphere.View.NORTH)
            val first = world.clouds!!
            val next = halfCloud()
            world.cloudsOn = { ms -> if (ms < noon() - 30 * 60_000L) next else first }
            world.lookUp = HemisphereView.ELSEWHERE
            frame(world)
            world.windForTest(-2 * 3_600_000L)
            frame(world)
            world.handedWhatItAskedFor()
            // Handed in and not yet copied, and then: a clear sky, which
            // the northern half of the new cloud is not.
            val third = cloudOf(Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF000000.toInt()) })
            if (meantime == "another cloud") world.clouds = third else world.view = Hemisphere.View.SOUTH
            world.cloudsOn = null
            val worn = picture(world)
            // With the same history: the sun's light and the night are
            // kept until the sun has moved, and a new view works them out
            // again where the world is.
            val fresh = picture(globe(world.view).apply {
                clouds = if (meantime == "another cloud") third else next
                if (meantime == "another cloud") frame(this)
                windForTest(-2 * 3_600_000L)
            })
            var differ = 0
            for (y in 0 until worn.height) for (x in 0 until worn.width) if (worn.getPixel(x, y) != fresh.getPixel(x, y)) differ++
            assertEquals("with $meantime in the meantime, the disc painted elsewhere was worn", 0, differ)
        }
    }

    /**
     * Another hour is asked about at once, as another day always was.
     * The hourly clouds are a picture an hour, and a world turned through
     * them that asked only once a second wore one hour for several and
     * then jumped them all at once.
     */
    @Test
    fun `another hour is asked about at once`() {
        val world = globe()
        var asked = 0
        val sky = SatelliteClouds.Field(4, 2, ByteArray(8))
        world.cloudsOn = { asked++; sky }
        frame(world)
        assertEquals(1, asked)
        // Noon to one o'clock, the same day and the same second.
        world.windForTest(3_600_000L)
        frame(world)
        assertEquals("the hour the world was turned to was not asked about", 2, asked)
        // And a minute more, inside the hour: not again.
        world.windForTest(3_660_000L)
        frame(world)
        assertEquals("asked again inside the hour", 2, asked)
    }

    /** And the weather is looked up once a second, not once a frame. */
    @Test
    fun `the clouds are asked for once a second`() {
        val world = globe()
        var asked = 0
        val sky = SatelliteClouds.Field(4, 2, ByteArray(8))
        world.cloudsOn = { asked++; sky }
        repeat(10) { frame(world) }
        assertEquals("asked $asked times inside one second", 1, asked)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1000))
        frame(world)
        assertEquals("not asked again after a second", 2, asked)
        // A day wound back is a different day's weather, at once.
        world.atMs = noon() - 86_400_000L
        frame(world)
        assertEquals("not asked for the day the world was wound to", 3, asked)
    }
}
