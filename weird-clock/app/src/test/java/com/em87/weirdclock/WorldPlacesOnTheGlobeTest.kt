package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        // And its beads as faint: the most of its colour anywhere on the way
        // to its hour, as much as a bead is given, by as much.
        val r = radius(Hemisphere.View.NORTH)
        val hourOnRim = rim(Hemisphere.View.NORTH, 12, Hemisphere.zoneMeridian(sydney.zone.getOffset(at(12))))
        val length = Math.hypot(hourOnRim.first - x, hourOnRim.second - y)
        var beads = 0.0
        // Past the ring round the dot, which is as bright as the dot.
        var s = (HemisphereView.PLACE_RING + 0.008) * r
        while (s <= length) {
            val px = x + (hourOnRim.first - x) * s / length
            val py = y + (hourOnRim.second - y) * s / length
            beads = maxOf(beads, share(bare.at(px, py), drawn.at(px, py), sydney.colour))
            s += 1.0
        }
        println("MEASURE Sydney behind the world: %.2f of its colour, its beads at most %.2f".format(dot, beads))
        assertEquals("not as faint as a place behind the world is", HemisphereView.BEHIND.toDouble(), dot, 0.08)
        assertEquals("its beads not as faint", HemisphereView.BEHIND * 210.0 / 255.0, beads, 0.08)
    }

    /** Where on the rim the meridian at [lon] meets it. */
    private fun rim(which: Hemisphere.View, hour: Int, lon: Double): Pair<Double, Double> {
        val (ux, uy) = meridian(which, hour, lon)
        val r = radius(which)
        return side / 2.0 + ux * r to side / 2.0 + uy * r
    }

    /**
     * How much of [colour] is laid along the line from [a] to [b], from
     * [from] to [until] of the way: in each stretch a bead's step long, the
     * most of it on any pixel of the line; and the average of those.
     */
    private fun along(
        bare: IntArray, drawn: IntArray, a: Pair<Double, Double>, b: Pair<Double, Double>,
        from: Double, until: Double, colour: Int, r: Double
    ): Double {
        val length = Math.hypot(b.first - a.first, b.second - a.second)
        val step = r * HemisphereView.BEAD_STEP
        var at = from * length
        var sum = 0.0
        var stretches = 0
        while (at + step <= until * length) {
            var most = 0.0
            var s = at
            while (s < at + step) {
                val x = a.first + (b.first - a.first) * s / length
                val y = a.second + (b.second - a.second) * s / length
                most = maxOf(most, share(bare.at(x, y), drawn.at(x, y), colour))
                s += 1.0
            }
            sum += most
            stretches++
            at += step
        }
        return sum / stretches
    }

    /**
     * Madrid keeps the hour of fifteen degrees east, an hour from
     * Greenwich, and is itself nearly four degrees west of it: its beads
     * run from its dot to the hour its clocks keep on the rim, nineteen
     * degrees round from its own.
     */
    @Test
    fun `a city's beads run from it to the hour its clocks keep, not its own sun's`() {
        val madrid = place("Europe/Madrid", HemisphereView.PLACE_COLOURS[0])
        val hour = 12
        val bare = glass(globe(Hemisphere.View.NORTH, hour, emptyList()))
        val drawn = glass(globe(Hemisphere.View.NORTH, hour, listOf(madrid)), "world-places-madrid")
        val r = radius(Hemisphere.View.NORTH)
        val (x, y, _) = onGlass(Hemisphere.View.NORTH, hour, madrid.lat, madrid.lon)
        val dot = x to y
        val keeps = along(bare, drawn, dot, rim(Hemisphere.View.NORTH, hour, 15.0), 0.3, 1.0, madrid.colour, r)
        val own = along(bare, drawn, dot, rim(Hemisphere.View.NORTH, hour, madrid.lon), 0.5, 1.0, madrid.colour, r)
        println("MEASURE Madrid's beads: %.2f of its colour on the way to the hour its clocks keep, %.2f to its own".format(keeps, own))
        assertTrue("the beads do not run to the hour Madrid's clocks keep", keeps > 0.6)
        assertTrue("the beads run to Madrid's own hour", own < 0.1)
    }

    /** And in summer, when Madrid's clocks keep thirty degrees east, the beads go there. */
    @Test
    fun `in summer a city's beads keep its summer hour`() {
        day = "2026-07-15"
        val madrid = place("Europe/Madrid", HemisphereView.PLACE_COLOURS[0])
        val hour = 12
        val bare = glass(globe(Hemisphere.View.NORTH, hour, emptyList()))
        val drawn = glass(globe(Hemisphere.View.NORTH, hour, listOf(madrid)), "world-places-madrid-summer")
        val r = radius(Hemisphere.View.NORTH)
        val (x, y, _) = onGlass(Hemisphere.View.NORTH, hour, madrid.lat, madrid.lon)
        val summer = along(bare, drawn, x to y, rim(Hemisphere.View.NORTH, hour, 30.0), 0.3, 1.0, madrid.colour, r)
        val winter = along(bare, drawn, x to y, rim(Hemisphere.View.NORTH, hour, 15.0), 0.5, 1.0, madrid.colour, r)
        println("MEASURE Madrid in July: %.2f of its colour on the way to thirty degrees east, %.2f to fifteen".format(summer, winter))
        assertTrue("not on the way to Madrid's summer hour", summer > 0.6)
        assertTrue("on the way to its winter hour in July", winter < 0.1)
    }

    /**
     * "La ristra sale del punto de la ciudad y va en línea recta hasta su
     * hora en el anillo." Sydney in its summer keeps the hour of 165° east
     * and stands at 151°: its beads ran out from the middle along 165°,
     * fourteen degrees from its own dot, and read as another city's. Now
     * they start at its dot, just outside the ring round it, and go
     * straight to its hour — and there are none between the middle and
     * the dot where they used to be.
     */
    @Test
    fun `a city's beads start at its own dot, even where its zone keeps another meridian`() {
        day = "2026-12-21"
        val sydney = place("Australia/Sydney", HemisphereView.PLACE_COLOURS[2])
        val hour = 3
        val which = Hemisphere.View.SOUTH
        val bare = glass(globe(which, hour, emptyList()))
        val drawn = glass(globe(which, hour, listOf(sydney)), "world-places-sydney")
        val r = radius(which)
        val (x, y, behind) = onGlass(which, hour, sydney.lat, sydney.lon)
        assertFalse("Sydney is behind the south pole's world", behind)
        val dot = x to y
        val hourOnRim = rim(which, hour, 165.0)
        val length = Math.hypot(hourOnRim.first - x, hourOnRim.second - y)
        val first = (r * HemisphereView.PLACE_RING) / length
        val near = along(bare, drawn, dot, hourOnRim, first, first + 2 * HemisphereView.BEAD_STEP * r / length, sydney.colour, r)
        val way = along(bare, drawn, dot, hourOnRim, 0.3, 1.0, sydney.colour, r)
        // The old string: out from the middle along 165°, short of the dot.
        val (ux, uy) = meridian(which, hour, 165.0)
        val middle = side / 2.0 to side / 2.0
        val dotOut = Math.hypot(x - side / 2.0, y - side / 2.0) / r
        val old = along(bare, drawn, middle, side / 2.0 + ux * r to side / 2.0 + uy * r, 0.25, dotOut * 0.8, sydney.colour, r)
        // And the last bead within a step of the rim, where the hour is.
        var last = 0.0
        var s = length - HemisphereView.BEAD_STEP * r
        while (s <= length) {
            val px = x + (hourOnRim.first - x) * s / length
            val py = y + (hourOnRim.second - y) * s / length
            last = maxOf(last, share(bare.at(px, py), drawn.at(px, py), sydney.colour))
            s += 1.0
        }
        println("MEASURE Sydney's beads in December: %.2f of its colour just outside its dot, %.2f on the way to 165° east, %.2f in the last step before the rim, %.2f where they used to run from the middle".format(near, way, last, old))
        assertTrue("the beads do not start at Sydney's dot", near > 0.6)
        assertTrue("the beads stop short of Sydney's hour", last > 0.6)
        assertTrue("the beads do not run to Sydney's hour", way > 0.6)
        assertTrue("the beads still run from the middle", old < 0.1)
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
            assertEquals("New York", places[0].name)
            assertTrue("not out of twenty-four from the start", world.hour24)
        }
        prefs.edit().putBoolean(Prefs.HOUR_24, false).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            assertEquals("the clock's own setting", false, c.get().findViewById<HemisphereView>(R.id.hemisphere_view).hour24)
        }
    }

    // ------------------------------------------------ "ni el reloj mundial"

    private fun named(tz: String, i: Int): HemisphereView.Place {
        val p = ZonePlaces.of(context, tz)!!
        return HemisphereView.Place(p.lat, p.lon, TimeZone.getTimeZone(tz), HemisphereView.PLACE_COLOURS[i], WorldClocks.nameOf(tz, java.util.Locale("es")))
    }

    private val six = listOf("Asia/Tokyo", "America/New_York", "Europe/London", "Australia/Sydney", "America/Mexico_City", "Asia/Kolkata")

    /** Tokio and not Tokyo, to somebody whose phone is in Spanish: by what it is called there, and by what it is spelled like here. */
    @Test
    fun `cities go by their names in the phone's language, and are found by either`() {
        val es = java.util.Locale("es")
        assertEquals(listOf("Tokio", "Nueva York", "Londres"), listOf("Asia/Tokyo", "America/New_York", "Europe/London").map { WorldClocks.nameOf(it, es) })
        assertEquals("Tokyo", WorldClocks.nameOf("Asia/Tokyo", java.util.Locale.ENGLISH))
        assertEquals("the zone's new name has no name of its own", "Calcuta", WorldClocks.nameOf("Asia/Kolkata", es))
        assertEquals("a zone nobody has heard of has its own", "Atlantis", WorldClocks.nameOf("Nowhere/Atlantis", es))
        val was = java.util.Locale.getDefault()
        java.util.Locale.setDefault(es)
        try {
            val finder = CityFinder(context)
            fun first(typed: String) = finder.find(typed).firstOrNull()?.tzId
            assertEquals("Asia/Tokyo", first("tokio"))
            assertEquals("Asia/Tokyo", first("TOKYO"))
            assertEquals("America/New_York", first("nueva york"))
            assertEquals("America/New_York", first("new york"))
            assertEquals("Europe/London", first("londr"))
            // By a name with an accent that its zone does not spell.
            assertEquals("accents are minded", "America/Mexico_City", first("ciudad de mexico"))
            assertEquals("and typed, they are", "America/Mexico_City", first("Ciudad de México"))
            assertEquals(0, finder.find("atlantis").size)
            assertEquals("nothing typed is not every city", finder.all.size, finder.find("  ").size)
            println("MEASURE ${finder.all.size} cities to find; the first by name: ${finder.all.take(4).map { it.name }}")
        } finally {
            java.util.Locale.setDefault(was)
        }
    }

    /**
     * What each says: its name, its own hour, and the day where it is
     * another day. Out of twenty-four or of twelve as the clock's own
     * setting has it, whatever the phone's is — which here is the other —
     * and what is written on the glass is written again when it changes.
     */
    @Test
    fun `a city says its name and its hour, and the day when it is another`() {
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "12")
        PhoneZone.move("Europe/Madrid")
        try {
            day = "2026-12-22"
            val world = globe(Hemisphere.View.NORTH, 12, emptyList())
            assertEquals("Tokio 21:00", world.placeSays(named("Asia/Tokyo", 0), at(12)))
            assertEquals("Tokio 03:00 +1", world.placeSays(named("Asia/Tokyo", 0), at(18)))
            assertEquals("Honolul\u00fa 22:00 \u22121", world.placeSays(named("Pacific/Honolulu", 0), at(8)))
            assertEquals("Londres 12:00", world.placeSays(named("Europe/London", 0), at(12)))
            val tokyo = named("Asia/Tokyo", 0)
            world.places = listOf(tokyo)
            glass(world, "world-names-24")
            assertEquals("Tokio 21:00", tokyo.said)
            // And goes on telling it: a minute later it is a minute later there.
            world.atMs = world.atMs!! + 60_000L
            glass(world)
            assertEquals("Tokio 21:01", tokyo.said)
            world.atMs = world.atMs!! - 60_000L
            glass(world)
            android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
            world.hour24 = false
            glass(world, "world-names-12")
            assertEquals("Tokio 9:00", tokyo.said.take(10))
            assertTrue("morning or afternoon: ${tokyo.said}", tokyo.said.lowercase().filter { it.isLetter() }.endsWith("pm"))
        } finally {
            PhoneZone.goHome()
        }
    }

    /** And the list a city is chosen from tells its hours the same way, whatever the phone's own is. */
    @Test
    fun `the cities to choose from tell their hours as the clock does`() {
        for ((all, shape) in listOf(true to Regex("[0-2]\\d:[0-5]\\d"), false to Regex("1?\\d:[0-5]\\d\\s\\S.*"))) {
            android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, if (all) "12" else "24")
            prefs.edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, Face.HEMISPHERE.key)
                .putBoolean(Prefs.WORLD_CLOCK, true)
                .putBoolean(Prefs.HOUR_24, all)
                .commit()
            Robolectric.buildActivity(SettingsActivity::class.java).setup().use { c ->
                val root = c.get().supportFragmentManager.fragments.first() as androidx.preference.PreferenceFragmentCompat
                root.findPreference<androidx.preference.Preference>(Prefs.WORLD_CITIES)!!.performClick()
                shadowOf(android.os.Looper.getMainLooper()).idle()
                fun list(dialog: android.app.Dialog): android.widget.ListView {
                    fun find(v: View): android.widget.ListView? = v as? android.widget.ListView
                        ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
                    return find(dialog.window!!.decorView)!!
                }
                val chosen = list(org.robolectric.shadows.ShadowDialog.getLatestDialog())
                chosen.performItemClick(chosen, chosen.adapter.count - 1, 0L)
                shadowOf(android.os.Looper.getMainLooper()).idle()
                val cities = list(org.robolectric.shadows.ShadowDialog.getLatestDialog())
                assertTrue("only ${cities.adapter.count} cities", cities.adapter.count > 300)
                val said = cities.adapter.getView(0, null, cities).findViewById<android.widget.TextView>(android.R.id.text2).text.toString()
                assertTrue("out of twenty-four $all: $said", shape.matches(said))
            }
        }
    }

    /** Switched on with nothing chosen, there is something on the globe. It was UTC, which is nowhere. */
    @Test
    fun `switched on for the first time the world clock has cities, and all of them a place`() {
        prefs.edit().clear().putBoolean(Prefs.WORLD_CLOCK, true).commit()
        try {
            for (home in listOf("Europe/Madrid", "Europe/London", "Asia/Tokyo", "America/New_York", "America/Lima", "Pacific/Auckland")) {
                PhoneZone.move(home)
                val cities = WorldClocks.chosen(prefs)
                assertEquals("from $home: ${cities.map { it.tzId }}", 3, cities.size)
                for (city in cities) {
                    assertNotNull("$city has nowhere to put its dot", ZonePlaces.of(context, city.tzId))
                    assertTrue("${city.tzId} keeps the hour of $home", city.zone.getOffset(TimeKeeper.nowMs()) != TimeZone.getDefault().getOffset(TimeKeeper.nowMs()))
                }
            }
        } finally {
            PhoneZone.goHome()
        }
        // And what somebody has chosen is left as it is, one or none.
        prefs.edit().putStringSet(Prefs.WORLD_TZS, emptySet()).commit()
        assertEquals(0, WorldClocks.chosen(prefs).size)
        prefs.edit().remove(Prefs.WORLD_TZS).putString(Prefs.WORLD_TZ, "UTC").commit()
        assertEquals(listOf("UTC"), WorldClocks.chosen(prefs).map { it.tzId })
        assertEquals("universal time is kept nowhere", 51.4769, ZonePlaces.of(context, "UTC")!!.lat, 1e-4)
    }

    /**
     * Six cities, from every side of the world and at every hour of a day,
     * at both ends of the pinch: every word on the glass, and none over
     * another or over a dot by more than a corner of it.
     */
    @Test
    fun `the cities' words keep off each other and stay on the glass`() {
        day = "2026-12-22"
        val places = six.mapIndexed { i, tz -> named(tz, i) }
        var worst = 0.0
        var drawnWords = 0
        for (which in Hemisphere.View.entries) for (zoom in listOf(Hemisphere.ZOOM_MIN, Hemisphere.ZOOM_MAX)) for (hour in 0..23) {
            val world = globe(which, hour, places)
            world.measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2 * side, View.MeasureSpec.EXACTLY)
            )
            world.layout(0, 0, side, 2 * side)
            world.zoom = zoom
            world.located = true
            world.draw(Canvas(Bitmap.createBitmap(side, 2 * side, Bitmap.Config.ARGB_8888)))
            val words = world.placeWordsForTest()
            assertEquals(6, words.size)
            for ((i, a) in words.withIndex()) {
                drawnWords++
                assertTrue("$which at $hour: ${six[i]} is off the glass at $a", a.left >= 0f && a.right <= side && a.top >= 0f && a.bottom <= 2 * side)
                for (b in words.drop(i + 1)) {
                    val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
                    val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                    if (w > 0 && h > 0) worst = maxOf(worst, (w * h / minOf(a.width() * a.height(), b.width() * b.height())).toDouble())
                }
            }
        }
        println("MEASURE $drawnWords words of six cities round a day: the most of one under another %.3f".format(worst))
        assertTrue("one city's word is written over another's: $worst", worst < 0.05)
    }

    /** Drawn, in the city's colour, and there with no ring of hours to point at. */
    @Test
    fun `the world opened out says which city is which and what time it is there`() {
        day = "2026-12-22"
        val places = six.mapIndexed { i, tz -> named(tz, i) }
        for (which in Hemisphere.View.entries) {
            val world = globe(which, 10, places)
            world.zoom = Hemisphere.ZOOM_MAX
            val drawn = glass(world, "world-names-${which.key}")
            val bare = glass(globe(which, 10, emptyList()).apply { zoom = Hemisphere.ZOOM_MAX })
            for ((i, at) in world.placeWordsForTest().withIndex()) {
                var inked = 0
                for (y in at.top.toInt() until at.bottom.toInt()) for (x in at.left.toInt() until at.right.toInt()) {
                    val p = y * side + x
                    if (p in drawn.indices && drawn[p] != bare[p] && near(drawn[p], places[i].colour)) inked++
                }
                assertTrue("$which: nothing is written beside ${six[i]}: $inked", inked > 60)
            }
        }
    }

    /** Within a few shades of [colour], or of it as faint as a place behind the world is written. */
    private fun near(argb: Int, colour: Int): Boolean {
        val most = maxOf((colour shr 16) and 0xFF, (colour shr 8) and 0xFF, colour and 0xFF)
        val now = maxOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
        if (now < most * 0.5) return false
        return listOf(16, 8, 0).all { Math.abs(((argb shr it) and 0xFF).toDouble() / now - ((colour shr it) and 0xFF).toDouble() / most) < 0.15 }
    }
}
