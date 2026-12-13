package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.util.TimeZone

/**
 * The world clock's cities on the turning world.
 *
 * "Varios puntos como el de la coordenada GPS, de distintos colores, no
 * otro punto rojo… sobre la ciudad a la que se le quiere ver la hora, de
 * modo que podamos tener varios puntos con varias líneas discontinuas
 * indicando la hora de varias ciudades simultáneamente." A dot of its
 * own colour on each city, where the time zone database says the city
 * is, and a string of beads in that colour pointing round the ring of
 * hours at the hour its clocks say.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldPlacesOnTheGlobeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        prefs.edit().clear().commit()
    }

    private val outDir = File("build/screenshots").apply { mkdirs() }

    /** The day the world is drawn on: late November, out of summer time. */
    private var day = "2026-11-22"

    private fun at(hour: Int): Long = DailyImageStore.msOf(day)!! + hour * 3_600_000L

    private val side = 1080

    private fun place(tz: String, colour: Int): HemisphereView.Place {
        val p = ZonePlaces.of(context, tz)!!
        return HemisphereView.Place(p.lat, p.lon, TimeZone.getTimeZone(tz), colour)
    }

    private fun globe(which: Hemisphere.View, hour: Int, places: List<HemisphereView.Place>): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = which
            atMs = at(hour)
            hourRing = true
            showSun = false
            showMoon = false
            moonlight = false
            located = false
            this.places = places
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
        }

    private fun glass(v: View, name: String? = null): IntArray {
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        if (name != null) {
            File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${bitmap.width}x${bitmap.height}")
        }
        val out = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(out, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return out
    }

    private fun IntArray.at(x: Double, y: Double): Int = this[y.toInt() * side + x.toInt()]

    private fun radius(which: Hemisphere.View): Double =
        side * Hemisphere.worldRadius(Hemisphere.ZOOM_MIN, ringed = Hemisphere.hasRimScale(which), moonOutside = false).toDouble()

    /** How much of [colour] has been laid over what was there: nought for none, one for all. */
    private fun share(under: Int, now: Int, colour: Int): Double {
        var most = 0.0
        var of = 0
        for (shift in intArrayOf(16, 8, 0)) {
            val u = (under shr shift) and 0xFF
            val n = (now shr shift) and 0xFF
            val c = (colour shr shift) and 0xFF
            if (Math.abs(c - u) > of) {
                of = Math.abs(c - u)
                most = (n - u).toDouble() / (c - u)
            }
        }
        return most
    }

    /** Where on the glass a place at [lat], [lon] is drawn, and whether behind the world. */
    private fun onGlass(which: Hemisphere.View, hour: Int, lat: Double, lon: Double): Triple<Double, Double, Boolean> {
        val on = Hemisphere.project(which, lat, lon, Hemisphere.subsolar(at(hour))[1], 0.0)
        val r = radius(which)
        return Triple(side / 2.0 + on[0] * r, side / 2.0 + on[1] * r, on[2] < 0.0)
    }

    /** The unit direction out from the middle along the meridian at [lon]. */
    private fun meridian(which: Hemisphere.View, hour: Int, lon: Double): Pair<Double, Double> {
        val on = Hemisphere.project(which, 30.0, lon, Hemisphere.subsolar(at(hour))[1], 0.0)
        val len = Math.hypot(on[0], on[1])
        return on[0] / len to on[1] / len
    }

    @Test
    fun `the table knows where the cities are, under their old names too`() {
        val madrid = ZonePlaces.of(context, "Europe/Madrid")!!
        assertEquals(40.4, madrid.lat, 1e-4)
        assertEquals(-3.6833, madrid.lon, 1e-4)
        assertEquals("an old name is not where its zone is", ZonePlaces.of(context, "Asia/Kolkata"), ZonePlaces.of(context, "Asia/Calcutta"))
        assertEquals(-34.6, ZonePlaces.of(context, "America/Buenos_Aires")!!.lat, 1e-4)
        assertNull("a zone that is nowhere has a place", ZonePlaces.of(context, "Nowhere/Atlantis"))
        val header = context.resources.openRawResource(R.raw.zone_places).bufferedReader().readLine()
        assertTrue("the table does not say which release it is from: $header", header.contains("2026f"))
        // Every city the picker offers on this phone, all but a handful.
        val offered = TimeZone.getAvailableIDs().filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
        val missing = offered.filter { ZonePlaces.of(context, it) == null }
        println("MEASURE ${offered.size} cities offered, ${missing.size} without a place: ${missing.take(12)}")
        assertTrue("cities with nowhere to put a dot: $missing", missing.size <= offered.size / 50)
    }

    @Test
    fun `each city is a dot of its own colour where it is`() {
        val tokyo = place("Asia/Tokyo", HemisphereView.PLACE_COLOURS[0])
        val york = place("America/New_York", HemisphereView.PLACE_COLOURS[1])
        val bare = glass(globe(Hemisphere.View.NORTH, 12, emptyList()))
        val drawn = glass(globe(Hemisphere.View.NORTH, 12, listOf(tokyo, york)), "world-places-north")
        for (p in listOf(tokyo, york)) {
            val (x, y, behind) = onGlass(Hemisphere.View.NORTH, 12, p.lat, p.lon)
            val dot = share(bare.at(x, y), drawn.at(x, y), p.colour)
            println("MEASURE a city's dot at (%.0f, %.0f)%s: %.2f of its colour".format(x, y, if (behind) ", behind" else "", dot))
            assertTrue("the dot is not on the city", dot > 0.9)
        }
        assertTrue("two cities in one colour", tokyo.colour != york.colour)
    }

    /** A city round the back of the world is there, faint, as you are when you are. */
    @Test
    fun `a city behind the world is faint`() {
        val sydney = place("Australia/Sydney", HemisphereView.PLACE_COLOURS[2])
        val bare = glass(globe(Hemisphere.View.NORTH, 12, emptyList()))
        val drawn = glass(globe(Hemisphere.View.NORTH, 12, listOf(sydney)), "world-places-behind")
        val (x, y, behind) = onGlass(Hemisphere.View.NORTH, 12, sydney.lat, sydney.lon)
        assertTrue("Sydney is not behind the north pole's world", behind)
        val dot = share(bare.at(x, y), drawn.at(x, y), sydney.colour)
        println("MEASURE Sydney behind the world: %.2f of its colour".format(dot))
        assertEquals("not as faint as a place behind the world is", HemisphereView.BEHIND.toDouble(), dot, 0.08)
    }

    /**
     * Madrid keeps the hour of fifteen degrees east, an hour from
     * Greenwich, and is itself nearly four degrees west of it: its beads
     * are on the meridian its clocks keep, nineteen degrees from its own.
     */
    @Test
    fun `a city's beads point at the hour its clocks keep, not at its own sun's`() {
        val madrid = place("Europe/Madrid", HemisphereView.PLACE_COLOURS[0])
        val hour = 12
        val bare = glass(globe(Hemisphere.View.NORTH, hour, emptyList()))
        val drawn = glass(globe(Hemisphere.View.NORTH, hour, listOf(madrid)), "world-places-madrid")
        val r = radius(Hemisphere.View.NORTH)
        val keeps = meridian(Hemisphere.View.NORTH, hour, 15.0)
        val own = meridian(Hemisphere.View.NORTH, hour, madrid.lon)
        var onKeeps = 0.0
        var onOwn = 0.0
        val beads = 6
        for (k in 1..beads) {
            val t = HemisphereView.PLACE_FROM + k * HemisphereView.BEAD_STEP
            onKeeps += share(bare.at(side / 2.0 + keeps.first * r * t, side / 2.0 + keeps.second * r * t),
                drawn.at(side / 2.0 + keeps.first * r * t, side / 2.0 + keeps.second * r * t), madrid.colour)
            onOwn += share(bare.at(side / 2.0 + own.first * r * t, side / 2.0 + own.second * r * t),
                drawn.at(side / 2.0 + own.first * r * t, side / 2.0 + own.second * r * t), madrid.colour)
        }
        println("MEASURE Madrid's beads: %.2f of its colour on the meridian its clocks keep, %.2f on its own".format(onKeeps / beads, onOwn / beads))
        assertTrue("the beads are not on the meridian Madrid's clocks keep", onKeeps / beads > 0.6)
        assertTrue("the beads are on Madrid's own meridian", onOwn / beads < 0.1)
    }

    /** And in summer, when Madrid's clocks keep thirty degrees east, the beads are there. */
    @Test
    fun `in summer a city's beads keep its summer hour`() {
        day = "2026-07-15"
        val madrid = place("Europe/Madrid", HemisphereView.PLACE_COLOURS[0])
        val hour = 12
        val bare = glass(globe(Hemisphere.View.NORTH, hour, emptyList()))
        val drawn = glass(globe(Hemisphere.View.NORTH, hour, listOf(madrid)), "world-places-madrid-summer")
        val r = radius(Hemisphere.View.NORTH)
        fun along(lon: Double): Double {
            val (ux, uy) = meridian(Hemisphere.View.NORTH, hour, lon)
            var sum = 0.0
            for (k in 1..6) {
                val t = HemisphereView.PLACE_FROM + k * HemisphereView.BEAD_STEP
                val x = side / 2.0 + ux * r * t
                val y = side / 2.0 + uy * r * t
                sum += share(bare.at(x, y), drawn.at(x, y), madrid.colour)
            }
            return sum / 6
        }
        val summer = along(30.0)
        val winter = along(15.0)
        println("MEASURE Madrid in July: %.2f of its colour on thirty degrees east, %.2f on fifteen".format(summer, winter))
        assertTrue("not on the meridian of Madrid's summer hour", summer > 0.6)
        assertTrue("on the meridian of its winter hour in July", winter < 0.1)
    }

    /** The ball has no ring of hours to point at: the dots, and no beads. */
    @Test
    fun `on the ball a city is a dot and no beads`() {
        val tokyo = place("Asia/Tokyo", HemisphereView.PLACE_COLOURS[0])
        val hour = 3
        val bare = glass(globe(Hemisphere.View.GLOBE, hour, emptyList()))
        val drawn = glass(globe(Hemisphere.View.GLOBE, hour, listOf(tokyo)), "world-places-ball")
        val (x, y, behind) = onGlass(Hemisphere.View.GLOBE, hour, tokyo.lat, tokyo.lon)
        assertTrue("Tokyo is behind the ball at three", !behind)
        assertTrue("no dot on the ball", share(bare.at(x, y), drawn.at(x, y), tokyo.colour) > 0.9)
        // Away from the dot and its ring, nothing.
        val clear = radius(Hemisphere.View.GLOBE) * HemisphereView.PLACE_RING * 1.4
        var away = 0
        for (i in bare.indices) {
            if (bare[i] == drawn[i]) continue
            if (Math.hypot(i % side - x, i / side - y) > clear) away++
        }
        println("MEASURE on the ball a city changes $away pixels away from its dot")
        assertEquals("beads on the ball", 0, away)
    }

    @Test
    fun `the clock hands the globe its world clock, each city in its colour`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Asia/Tokyo", "America/New_York", "America/Nowhere"))
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            val world = c.get().findViewById<HemisphereView>(R.id.hemisphere_view)
            assertNotNull(world)
            val places = world.places
            assertEquals("cities on the globe", 2, places.size)
            assertEquals("America/New_York", places[0].zone.id)
            assertEquals("Asia/Tokyo", places[1].zone.id)
            assertEquals(HemisphereView.PLACE_COLOURS[0], places[0].colour)
            // The third colour: America/Nowhere, between them in the list, took
            // the second and has nowhere to put it.
            assertEquals(HemisphereView.PLACE_COLOURS[2], places[1].colour)
            assertEquals(35.6544, places[1].lat, 1e-4)
        }
    }
}
