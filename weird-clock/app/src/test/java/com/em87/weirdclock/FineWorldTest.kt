package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * The world as fine as the glass, when it stands still — see [FineWorld].
 *
 * "Nitidez: con mapas del doble de tamaño se vería mejor." What is held
 * here is that it is the same world, only sharper; that it comes when the
 * world has stopped and is gone the moment it is turned; that the hour's own
 * turning does not put it out of focus; and that nobody waits for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FineWorldTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val noon = AstroCalendar.msOf(2026, 7, 10) + 12 * 3_600_000L

    /** Work put by until it is asked for, as a thread that has not got to it yet. */
    private class Later : java.util.concurrent.Executor {
        val put = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) {
            put += command
        }

        fun doIt() {
            while (put.isNotEmpty()) put.removeFirst().run()
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    private val later = Later()

    private fun globe(
        which: Hemisphere.View = Hemisphere.View.GLOBE, fine: Boolean = true, size: Int = 1080, context: android.content.Context = this.context
    ): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = which
            atMs = noon
            latitude = 40.4
            longitude = -3.7
            hourRing = false
            showSun = false
            showMoon = false
            moonlight = false
            located = false
            finer = later.takeIf { fine }
            measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            layout(0, 0, size, size)
        }

    private fun picture(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun pass(ms: Long) = ShadowSystemClock.advanceBy(Duration.ofMillis(ms))

    /** Stood still, painted and come into focus. */
    private fun HemisphereView.settled(): Bitmap {
        picture(this)
        pass(HemisphereView.STILL_MS)
        picture(this)
        later.doIt()
        picture(this)
        pass(HemisphereView.FOCUS_MS)
        return picture(this)
    }

    private fun light(c: Int): Double = 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)

    /** How much there is of edge on the world: the mean of how fast its light changes from one point to the next, over all of it but its rim, or only its middle. */
    private fun edges(b: Bitmap, within: Double = 0.93): Double {
        val n = b.width
        val pixels = IntArray(n * n).also { b.getPixels(it, 0, n, 0, 0, n, n) }
        val world = Hemisphere.worldRadius(1f, false, false) * n * within
        var sum = 0.0
        var count = 0
        for (y in 1 until n - 1) for (x in 1 until n - 1) {
            if (kotlin.math.hypot(x - n / 2.0, y - n / 2.0) > world) continue
            sum += kotlin.math.hypot(light(pixels[y * n + x + 1]) - light(pixels[y * n + x]), light(pixels[(y + 1) * n + x]) - light(pixels[y * n + x]))
            count++
        }
        return sum / count
    }

    /** How bright the middle of the world is. */
    private fun glow(b: Bitmap): Double {
        val n = b.width
        val from = (n * 0.3).toInt()
        val side = n - 2 * from
        val pixels = IntArray(side * side).also { b.getPixels(it, 0, side, from, from, side, side) }
        return pixels.sumOf { light(it) } / pixels.size
    }

    // ---------------------------------------------------------- the same, sharper

    /** How far apart two pictures are once both are brought down to where neither has any detail: on the whole, and at the most. */
    private fun apart(one: Bitmap, other: Bitmap): Pair<Double, Double> {
        val a = Bitmap.createScaledBitmap(one, 54, 54, true)
        val b = Bitmap.createScaledBitmap(other, 54, 54, true)
        val off = (0 until 54 * 54).map { kotlin.math.abs(light(a.getPixel(it % 54, it / 54)) - light(b.getPixel(it % 54, it / 54))) }
        return off.average() to off.max()
    }

    /** On all four views, and by night, when what there is to see is the cities: every place where it was, and with more of an edge to it. */
    @Test
    fun `at rest it is the same world and sharper`() {
        for ((which, hours) in Hemisphere.View.entries.map { it to 0 } + (Hemisphere.View.HERE to 12)) {
            fun world(fine: Boolean) = globe(which, fine).apply { atMs = noon + hours * 3_600_000L }
            val name = if (hours == 0) which.key else "${which.key} by night"
            val quick = picture(world(fine = false))
            val sharp = world(fine = true).settled()
            val out = File("build/screenshots").apply { mkdirs() }
            for ((how, one) in listOf("quick" to quick, "fine" to sharp)) {
                File(out, "sharp-${name.replace(' ', '-')}-$how.png").outputStream().use { one.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val (off, worst) = apart(quick, sharp)
            // At midnight in July there is day over the pole, at the top of it.
            val within = if (hours == 0) 0.93 else 0.5
            val before = edges(quick, within)
            val after = edges(sharp, within)
            println("MEASURE $name: edges $before before and $after at rest, ${after / before}; off by $off on the whole and $worst at the most")
            assertTrue("$name at rest is another world: off by $off", off < 2.0)
            // Not by much where it is nearly all sea and ice, nor on the ball, whose
            // coasts are a flight of steps as it turns, which are edges too.
            assertTrue("$name is no sharper at rest: $after of $before", after > before * 1.05)
        }
    }

    /** With whatever there can be on it, half way into focus and all of it: as bright as it was, everywhere. */
    @Test
    fun `what is on it is on it at rest`() {
        val squares = { step: Int, a: Int, b: Int -> IntArray(1024 * 512) { if ((it % 1024 / step + it / 1024 / step) % 2 == 0) a else b } }
        // Cities no bigger than a point of the picture they are in, one in a dozen of them.
        fun lamps(lit: Int) = ByteArray(1440 * 720) { (if ((it * 40503 ushr 7) % 12 == 0) lit else 0).toByte() }
        val dressed = listOf<Pair<String, HemisphereView.() -> Unit>>(
            "clouds" to { clouds = cloudOf(Bitmap.createBitmap(squares(64, 0xFFFFFFFF.toInt(), 0xFF000000.toInt()), 1024, 512, Bitmap.Config.ARGB_8888)) },
            "the photograph" to { photo = SatellitePhoto.Picture(1024, 512, squares(64, 0xFFC04020.toInt(), 0xFF205080.toInt())) },
            "the lights, clean" to {
                mapLights = false
                lights = NightLightStore.Sky(NightLights.Mode.CLEAN, NightLightStore.Layer(1440, 720, lamps(250), "2026-07-08", 1), null, NightLights.RESIDUE_FLOOR_LEAST)
            },
            // The glow of a whole country, where the one lies on the other everywhere.
            "a wide glow" to {
                val wide = ByteArray(720 * 360) { (if ((it % 720 / 40 + it / 720 / 40) % 2 == 0) 230 else 0).toByte() }
                lights = NightLightStore.Sky(NightLights.Mode.RAW, null, NightLightStore.Layer(720, 360, wide, "2026-07-10", 1), NightLights.RESIDUE_FLOOR_LEAST)
            },
            "the lights, raw" to {
                mapLights = false
                lights = NightLightStore.Sky(NightLights.Mode.RAW, null, NightLightStore.Layer(1440, 720, lamps(250), "2026-07-10", 1), NightLights.RESIDUE_FLOOR_LEAST)
            }
        )
        for ((what, wear) in dressed) for (which in listOf(Hemisphere.View.GLOBE, Hemisphere.View.HERE)) {
            // In the evening; and the lights from over a place, at midnight, with nothing else to be seen.
            val dark = "lights" in what && which == Hemisphere.View.HERE
            fun world(fine: Boolean) = globe(which, fine).apply { atMs = noon + (if (dark) 12 else 8) * 3_600_000L }
            val bare = picture(world(fine = false))
            val quick = picture(world(fine = false).apply(wear))
            assertTrue("$what cannot be seen from ${which.key}", apart(bare, quick).first > 0.8)
            val world = world(fine = true).apply(wear)
            picture(world)
            pass(HemisphereView.STILL_MS)
            picture(world)
            later.doIt()
            picture(world)
            pass(HemisphereView.FOCUS_MS / 2)
            val half = picture(world)
            assertEquals(0.5f, world.focusForTest(), 0.05f)
            pass(HemisphereView.FOCUS_MS)
            val fine = picture(world)
            println("MEASURE $what from ${which.key}: off by ${apart(quick, half)} half way and by ${apart(quick, fine)}; ${glow(half) / glow(quick)} and ${glow(fine) / glow(quick)} as bright, edges ${edges(fine, 0.5) / edges(quick, 0.5)}")
            if ("lights" in what) {
                // Points of light fall where they fall on the one and on the other: it is all of them together that shine as much.
                assertEquals("$what from ${which.key} half way", 1.0, glow(half) / glow(quick), 0.08)
                assertEquals("$what from ${which.key}", 1.0, glow(fine) / glow(quick), 0.08)
            } else {
                assertTrue("$what from ${which.key} half way: off by ${apart(quick, half)}", apart(quick, half).first < 2.0)
                assertTrue("$what from ${which.key}: off by ${apart(quick, fine)}", apart(quick, fine).first < 2.0)
            }
            if (dark) assertTrue("$what no sharper: ${edges(fine, 0.5)} of ${edges(quick, 0.5)}", edges(fine, 0.5) > edges(quick, 0.5) * 1.05)
        }
    }

    /** The maps it is painted from are the turning world's, twice as fine: month by month, and with sea where the rest of the app knows it. */
    @Test
    fun `the maps are twice as fine as the turning world's and of the same months`() {
        val options = BitmapFactory.Options().apply { inScaled = false }
        val world = globe(fine = false)
        val small = (1..12).map { month ->
            world.atMs = AstroCalendar.msOf(2026, month, 15) + 12 * 3_600_000L
            world.dayMapForTest().let { map ->
                assertEquals("a bigger one for the thread that draws to read", FineWorld.MAP_WIDTH / 2, map.width)
                IntArray(1024 * 512).also { map.getPixels(it, 0, 1024, 0, 0, 1024, 512) }
            }
        }
        for (month in 1..12) {
            val map = BitmapFactory.decodeResource(context.resources, FineWorld.MAPS[month - 1], options)
            assertEquals(FineWorld.MAP_WIDTH, map.width)
            assertEquals(FineWorld.MAP_WIDTH / 2, map.height)
            for ((lat, lon) in listOf(35.0 to -45.0, -10.0 to -120.0, 5.0 to 80.0)) {
                val c = map.getPixel(((lon + 180) / 360 * map.width).toInt(), ((90 - lat) / 180 * map.height).toInt())
                assertTrue("month $month has no sea at $lat, $lon: ${Integer.toHexString(c)}", SatellitePhoto.sea(c))
            }
            val half = Bitmap.createScaledBitmap(map, 1024, 512, true)
            val pixels = IntArray(1024 * 512).also { half.getPixels(it, 0, 1024, 0, 0, 1024, 512) }
            fun off(from: IntArray) = (0 until 1024 * 512 step 7).sumOf { kotlin.math.abs(light(pixels[it]) - light(from[it])) } / (1024 * 512 / 7)
            val by = small.map(::off)
            assertEquals("the fine map of month $month is nearest the small one of ${by.indexOf(by.min()) + 1}: $by", month, by.indexOf(by.min()) + 1)
            assertTrue("month $month is $by from the small ones", by[month - 1] < 2.0)
        }
        val lamps = BitmapFactory.decodeResource(context.resources, R.drawable.earth_lamps, options)
        assertEquals(FineWorld.MAP_WIDTH, lamps.width)
        val nile = light(lamps.getPixel(((31.24 + 180) / 360 * 2048).toInt(), ((90 - 30.05) / 180 * 1024).toInt()))
        val sahara = light(lamps.getPixel(((10.0 + 180) / 360 * 2048).toInt(), ((90 - 22.0) / 180 * 1024).toInt()))
        assertTrue("Cairo $nile, the desert $sahara", nile > 120 && sahara < 12)
    }

    // -------------------------------------------------------------- when it comes

    /** Not at once, nor all at once: after it has stood for a moment, and over another. */
    @Test
    fun `it comes into focus once the world has stood for a moment`() {
        val world = globe()
        picture(world)
        assertTrue("sent for before it was known to stand", later.put.isEmpty())
        pass(HemisphereView.STILL_MS - 20)
        picture(world)
        assertTrue("sent for too soon", later.put.isEmpty())
        pass(20)
        picture(world)
        assertEquals("not sent for", 1, later.put.size)
        picture(world)
        assertEquals("sent for twice", 1, later.put.size)
        assertEquals(0f, world.focusForTest(), 0f)
        later.doIt()
        assertEquals("all at once", 0f, world.focusForTest(), 0.01f)
        assertEquals("the sun stops at another coast than is seen", HemisphereView.BAKE, world.landWideForTest())
        pass(HemisphereView.FOCUS_MS / 2)
        assertEquals(0.5f, world.focusForTest(), 0.05f)
        pass(HemisphereView.FOCUS_MS)
        assertEquals(1f, world.focusForTest(), 0f)
        assertEquals("the sun stops at another coast than is seen", FineWorld.SIZE, world.landWideForTest())
        picture(world)
        assertTrue("sent for again with it there", later.put.isEmpty())
    }

    /** Turned by a finger it is the quick one there and then, and at every frame of the turn; and sent for once it is let be, and once only. */
    @Test
    fun `a world that is turned is soon out of it, and none is painted on the way`() {
        val world = globe()
        world.settled()
        assertEquals(1f, world.focusForTest(), 0f)
        // One that has never been fine, and has gone the same way.
        val fresh = globe().apply { finer = java.util.concurrent.Executor { } }
        picture(fresh)
        for (step in 1..12) {
            world.windForTest(-step * 6 * 60_000L)
            fresh.windForTest(-step * 6 * 60_000L)
            pass(16)
            val a = picture(world)
            val b = picture(fresh)
            // Three degrees it can be turned as it is — see [BallTurn].
            if (step <= 2) {
                assertEquals("out of focus for a nudge", 1f, world.focusForTest(), 0f)
                continue
            }
            assertEquals("turned and still in focus", 0f, world.focusForTest(), 0f)
            assertTrue("not the picture of a world that is turning", a.sameAs(b))
            assertTrue("one sent for on the way", later.put.isEmpty())
        }
        pass(HemisphereView.STILL_MS)
        picture(world)
        assertEquals(1, later.put.size)
        later.doIt()
        pass(HemisphereView.FOCUS_MS)
        assertEquals(1f, world.focusForTest(), 0f)
    }

    /** One that comes when the world has been turned on from it is not worn, and the one wanted now is sent for. */
    @Test
    fun `one painted for where the world no longer is is thrown away`() {
        val world = globe()
        picture(world)
        pass(HemisphereView.STILL_MS)
        picture(world)
        assertEquals(1, later.put.size)
        world.windForTest(-3 * 3_600_000L)
        picture(world)
        later.doIt()
        picture(world)
        pass(HemisphereView.FOCUS_MS)
        assertEquals("wearing the one of three hours on", 0f, world.focusForTest(), 0f)
        picture(world)
        assertEquals("the one wanted now is not sent for", 1, later.put.size)
        later.doIt()
        pass(HemisphereView.FOCUS_MS)
        assertEquals(1f, world.focusForTest(), 0f)
        // And one that was done in time, and is on its way when the world is turned on again.
        world.windForTest(-5 * 3_600_000L)
        picture(world)
        pass(HemisphereView.STILL_MS)
        picture(world)
        later.put.removeFirst().run()
        world.windForTest(-8 * 3_600_000L)
        picture(world)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        pass(HemisphereView.FOCUS_MS)
        assertEquals("wearing the one that came late", 0f, world.focusForTest(), 0f)
    }

    /** The ball goes round by itself, a step every six minutes, and nobody is to see it go out of focus and come back every six minutes. */
    @Test
    fun `the hours go by and it stays in focus`() {
        val world = globe()
        world.settled()
        for (step in 1..3) {
            world.atMs = noon + step * 6 * 60_000L
            pass(6 * 60_000L)
            picture(world)
            assertEquals("out of focus at step $step", 1f, world.focusForTest(), 0f)
            pass(HemisphereView.STILL_MS)
            picture(world)
            assertEquals("the next is not sent for", 1, later.put.size)
            later.doIt()
            assertEquals("the next came into focus from nothing", 1f, world.focusForTest(), 0f)
            // And it is the next, and not the one before for ever.
            val there = picture(world)
            val again = globe().apply { atMs = world.atMs }.settled()
            var off = 0
            for (y in 0 until there.height step 3) for (x in 0 until there.width step 3) {
                if (kotlin.math.abs(light(there.getPixel(x, y)) - light(again.getPixel(x, y))) > 12) off++
            }
            assertTrue("$off points are where they were six minutes ago", off < 400)
        }
    }

    /** On the three that are painted once and turned, or not turned, a finger on them takes nothing out of focus. */
    @Test
    fun `a flat world is in focus while it turns`() {
        for (which in listOf(Hemisphere.View.NORTH, Hemisphere.View.SOUTH, Hemisphere.View.HERE)) {
            val world = globe(which)
            world.settled()
            for (step in 1..5) {
                world.windForTest(-step * 20 * 60_000L)
                pass(16)
                picture(world)
                assertEquals("${which.key} at step $step", 1f, world.focusForTest(), 0f)
            }
            assertTrue("another was sent for", later.put.isEmpty())
        }
    }

    /** Another month, another place, another view, other lights, the photograph on or off: each is another picture. */
    @Test
    fun `whatever it is a picture of, another of it is another picture`() {
        val changes = listOf<Pair<String, HemisphereView.() -> Unit>>(
            "a month" to { atMs = noon + 40L * 86_400_000L },
            "a place" to { latitude = -33.0 },
            "a longitude" to { longitude = 80.0 },
            "a view" to { view = Hemisphere.View.NORTH },
            "the lights" to {
                lights = NightLightStore.Sky(
                    NightLights.Mode.CLEAN, NightLightStore.Layer(720, 360, ByteArray(720 * 360) { 90 }, "2026-07-08", 1), null, NightLights.RESIDUE_FLOOR_LEAST
                )
            },
            "the photograph" to { photo = SatellitePhoto.Picture(1024, 512, IntArray(1024 * 512) { 0xFF808080.toInt() }) }
        )
        for ((what, change) in changes) {
            val world = globe(Hemisphere.View.HERE)
            world.settled()
            world.change()
            pass(5)
            picture(world)
            assertEquals("still in focus after $what", 0f, world.focusForTest(), 0f)
            pass(HemisphereView.STILL_MS)
            picture(world)
            assertEquals("not sent for after $what", 1, later.put.size)
            later.doIt()
            pass(HemisphereView.FOCUS_MS)
            assertEquals("never in focus after $what", 1f, world.focusForTest(), 0f)
            // And of that, as one that was never of anything else.
            val (off, worst) = apart(picture(world), globe(Hemisphere.View.HERE).apply(change).settled())
            assertTrue("after $what it is of something else: off by $off and $worst", off < 0.2 && worst < 6)
        }
    }

    /** What is seen of the photograph changes while a finger takes the world ahead of now, and none is painted of a thing that is going. */
    @Test
    fun `none is painted while the photograph goes`() {
        val world = globe().apply { photo = SatellitePhoto.Picture(1024, 512, IntArray(1024 * 512) { 0xFF808080.toInt() }) }
        world.settled()
        assertEquals(1f, world.focusForTest(), 0f)
        world.windForTest(WeatherAhead.GONE_MS / 2)
        for (n in 1..3) {
            picture(world)
            pass(HemisphereView.STILL_MS)
        }
        assertEquals(0f, world.focusForTest(), 0f)
        assertTrue("one sent for of half a photograph", later.put.isEmpty())
        // With all of it gone it is the map's.
        world.windForTest(WeatherAhead.GONE_MS)
        world.settled()
        assertEquals(1f, world.focusForTest(), 0f)
        val bare = globe().apply { windForTest(WeatherAhead.GONE_MS) }.settled()
        assertTrue("the photograph is in it still: ${apart(picture(world), bare)}", apart(picture(world), bare).first < 0.2)
    }

    /** Nobody has to touch it: it asks to be drawn when it is time to send for it, when it has come, and for as long as it is coming into focus; and then no more. */
    @Test
    fun `it comes by itself`() {
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        /** Whether, drawn and then left alone for so long, it asks to be drawn again. */
        fun HemisphereView.asks(ms: Long): Boolean {
            // What was asked for before and is due is not what this one asks for.
            shadowOf(android.os.Looper.getMainLooper()).idle()
            picture(this)
            val shadow = shadowOf(this as View)
            shadow.clearWasInvalidated()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
            return shadow.wasInvalidated()
        }
        val world = globe()
        activity.setContentView(world)
        assertTrue("not drawn again when it is time to send for it", world.asks(HemisphereView.STILL_MS))
        picture(world)
        assertEquals(1, later.put.size)
        shadowOf(world as View).clearWasInvalidated()
        later.doIt()
        assertTrue("not drawn when it has come", shadowOf(world as View).wasInvalidated())
        assertTrue("not drawn on the way into focus", world.asks(20))
        pass(HemisphereView.FOCUS_MS)
        assertFalse("drawn again for nothing", world.asks(400))
        // Down a pole a world stays in focus as it turns, and there is only its clouds to ask for them to be lit again.
        val flat = globe(Hemisphere.View.NORTH)
        flat.clouds = cloudOf(Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFFFFFFFF.toInt()) })
        activity.setContentView(flat)
        flat.settled()
        for (step in 1..3) {
            flat.windForTest(-step * 12 * 60_000L)
            pass(16)
            picture(flat)
        }
        assertEquals(HemisphereView.BAKE / 2, flat.cloudsWideForTest())
        assertTrue("left half as fine", flat.asks(HemisphereView.STILL_MS))
        assertEquals(HemisphereView.BAKE, flat.apply { picture(this) }.cloudsWideForTest())
        assertFalse("drawn again for nothing", flat.asks(400))
    }

    /** Painting one takes the time it takes, and is given up half way when it is not wanted any more. */
    @Test
    fun `one that is not wanted is not finished`() {
        val painter = FineWorld(context.resources)
        val of = FineWorld.Of(Hemisphere.View.NORTH, 0.0, 0.0, 7, null, null)
        var asked = 0
        org.junit.Assert.assertNull(painter.paint(of, null) { ++asked < 3 })
        assertEquals("painted on", 3, asked)
        org.junit.Assert.assertNotNull(painter.paint(of, null) { true })
    }

    // ------------------------------------------------------------------ for whom

    /** A widget is a small picture and wants it now; and a world nobody is looking at lets go of what it holds. */
    @Test
    fun `only a world on a screen, and only while it is on it`() {
        val small = globe(fine = false)
        picture(small)
        pass(1000)
        picture(small)
        assertTrue(later.put.isEmpty())
        assertEquals(0f, small.focusForTest(), 0f)
        val world = globe()
        world.settled()
        world.dispatchWindowVisibilityChanged(View.GONE)
        assertEquals("kept with nobody looking", 0f, world.focusForTest(), 0f)
        world.dispatchWindowVisibilityChanged(View.VISIBLE)
        world.settled()
        assertEquals(1f, world.focusForTest(), 0f)
    }

    /** On a phone with the room for it, which is what it says it gives an app; and not on one that says it has little. */
    @Test
    fun `the app has it on a phone with room for it`() {
        fun world(megabytes: Int, low: Boolean): HemisphereView {
            shadowOf(context.getSystemService(android.app.ActivityManager::class.java)).apply {
                setMemoryClass(megabytes)
                setIsLowRamDevice(low)
            }
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).edit().putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
            return org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup().get().hemisphereForTest()!!
        }
        assertTrue(world(256, low = false).finer === FineWorld.ELSEWHERE)
        assertEquals("with ${FineWorld.ROOM_MB - 64} MB", null, world(FineWorld.ROOM_MB - 64, low = false).finer)
        assertEquals("with little of everything", null, world(256, low = true).finer)
    }

    /** With a map that cannot be read, or no room for it, the world is the one that turns, the app goes on, and it is not tried again at every frame. */
    @Test
    fun `one that cannot be painted leaves the world as it was`() {
        var none = false
        val base = context.resources
        val poor = object : android.content.ContextWrapper(context) {
            private val own = object : android.content.res.Resources(base.assets, base.displayMetrics, base.configuration) {
                override fun openRawResource(id: Int, value: android.util.TypedValue): java.io.InputStream =
                    if (none) throw NotFoundException("no room") else super.openRawResource(id, value)
            }

            override fun getResources(): android.content.res.Resources = own
        }
        val world = globe(context = poor)
        val quick = picture(world)
        none = true
        pass(HemisphereView.STILL_MS)
        picture(world)
        assertEquals(1, later.put.size)
        later.doIt()
        pass(HemisphereView.FOCUS_MS)
        assertTrue("not the world as it was", picture(world).sameAs(quick))
        assertEquals(0f, world.focusForTest(), 0f)
        assertTrue("tried again", later.put.isEmpty())
    }

    // ---------------------------------------------------------------- the clouds

    /** On all four views, under a finger they are lit half as fine; stopped, as fine as they are; and by the hour's own turn never less. */
    @Test
    fun `clouds are lit half as fine while they fly by`() {
        val cloud = cloudOf(Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFFFFFFFF.toInt()) })
        fun HemisphereView.wide(): Int {
            picture(this)
            return cloudsWideForTest()
        }
        for (which in Hemisphere.View.entries) {
            val world = globe(which).apply { clouds = cloud }
            assertEquals("${which.key} at first", HemisphereView.BAKE, world.wide())
            for (step in 1..6) {
                world.windForTest(-step * 12 * 60_000L)
                pass(16)
                val wide = world.wide()
                if (step > 1) assertEquals("${which.key} at step $step", HemisphereView.BAKE / 2, wide)
            }
            pass(HemisphereView.STILL_MS)
            assertEquals("${which.key} left as it was", HemisphereView.BAKE, world.wide())
            for (step in 1..3) {
                world.atMs = noon + step * 6 * 60_000L
                pass(6 * 60_000L)
                assertEquals("${which.key} by itself", HemisphereView.BAKE, world.wide())
            }
        }
        // And on a widget not either, however fast it is asked for them.
        val small = globe(Hemisphere.View.NORTH, fine = false).apply { clouds = cloud }
        for (step in 0..4) {
            small.windForTest(-step * 12 * 60_000L)
            pass(16)
            assertEquals(HemisphereView.BAKE, small.wide())
        }
    }

    /** Half as fine is the same light, a point in four of it. */
    @Test
    fun `lit half as fine they have the same light`() {
        val disc = DiscProjection(Hemisphere.View.NORTH, 256)
        val cover = ByteArray(256 * 256) { if (disc.onWorld(it)) (((it % 256) / 16 + (it / 256) / 16) % 2 * 200).toByte() else 0 }
        val sun = doubleArrayOf(0.8, 0.1, 0.5916)
        val whole = IntArray(256 * 256).also { CloudLight.paint(disc, cover, sun, it) }
        val half = IntArray(128 * 128).also { CloudLight.paint(disc, cover, sun, it, step = 2) }
        for (y in 0 until 128) for (x in 0 until 128) assertEquals("at $x, $y", whole[2 * y * 256 + 2 * x], half[y * 128 + x])
        assertFalse("nothing was lit", half.all { it == 0 })
    }
}
