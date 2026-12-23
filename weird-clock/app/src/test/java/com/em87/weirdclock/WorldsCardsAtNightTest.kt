package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The cards beside the turning world, at night: no darker than it is.
 *
 * "Joder con el orrery … por algún motivo se ve muy oscuro." From ten at
 * night until seven every clock is taken down to a third of its light, and
 * its cards with it. The world is not — it is a picture of the night
 * already — and its solar system was: a sixth of the light of the world it
 * stood beside, eight orbits nobody could see. A card is to be no darker
 * than its clock, as the digits' is not.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldsCardsAtNightTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun free() {
        TimeKeeper.standingAtForTest = null
    }

    private fun later(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** The app on [face] at half past eleven at night, the night's look on or [off][night], and [look] had at it. */
    private fun <T> late(face: Face, night: Boolean, look: (MainActivity) -> T): T {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putBoolean(Prefs.NIGHT_DIM, night)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .commit()
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 22, 23, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(Alarm(id = 1, hour = 7, minute = 15, enabled = true, sound = Prefs.ALARM_SOUND_BELLS))
        }
        AlarmStore.save(context)
        return Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            later(1_500)
            c.get().applyBedsideForTest()
            later(500)
            look(c.get())
        }
    }

    private fun shot(view: View, name: String): Bitmap =
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { map ->
            view.draw(Canvas(map))
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

    private fun pixels(map: Bitmap, x0: Int = 0, x1: Int = map.width): IntArray =
        IntArray((x1 - x0) * map.height).also { map.getPixels(it, 0, x1 - x0, x0, 0, x1 - x0, map.height) }

    private fun grey(p: Int): Double = 0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)

    private fun linear(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    /** The light these give, as a share of the screen's white. */
    private fun light(pixels: IntArray): Double =
        pixels.sumOf { 0.2126 * linear(Color.red(it)) + 0.7152 * linear(Color.green(it)) + 0.0722 * linear(Color.blue(it)) } / pixels.size

    /** The grey nine tenths of the way up what is written on [map]. */
    private fun ink(map: Bitmap): Double {
        val all = pixels(map).map { grey(it) }
        val ground = all.sorted()[all.size / 2]
        val written = all.filter { it > ground + 3 }.sorted()
        return written[written.size * 9 / 10]
    }

    /** Every card the world has, upright: as bright with the night's look as without it. */
    @Test
    @Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
    fun `none of the world's cards goes down at night, for the world does not`() {
        val cards = listOf(Card.CALENDAR, Card.STOPWATCH, Card.REVERSE, Card.ALARM)
        fun inks(face: Face, night: Boolean): List<Double> = late(face, night) { app ->
            cards.map { card ->
                app.goToForTest(card)
                later(3_000)
                ink(shot(app.window.decorView, "at-night-${face.key}-${card.name.lowercase()}-$night"))
            }
        }
        val by = inks(Face.HEMISPHERE, night = false)
        val at = inks(Face.HEMISPHERE, night = true)
        println("MEASURE the world's cards, what is written on them: ${cards.indices.map { "%s %.0f, at night %.0f".format(cards[it].name.lowercase(), by[it], at[it]) }}")
        for (i in cards.indices) assertEquals("${cards[i]} at night, and otherwise", by[i], at[i], 1.0)
        // And the digits' go down as the digits do.
        val digits = inks(Face.DIGITAL, night = false).zip(inks(Face.DIGITAL, night = true))
        println("MEASURE the digits' cards: ${digits.map { "%.0f, at night %.0f".format(it.first, it.second) }}")
        for ((i, pair) in digits.withIndex()) assertTrue("${cards[i]} of the digits' at night: $pair", pair.second < pair.first * 0.6)
    }

    /** On its side, the two together: the solar system no lamp beside the world, nor lost beside it. */
    @Test
    @Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun `on the desk at night the solar system is lit as the world is`() {
        val desk = late(Face.HEMISPHERE, night = true) { app ->
            repeat(20) {
                Thread.sleep(25)
                later(50)
                app.window.decorView.draw(Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)))
            }
            shot(app.window.decorView, "at-night-desk")
        }
        val sky = light(pixels(desk, 0, desk.width / 2))
        val world = light(pixels(desk, desk.width / 2, desk.width))
        println("MEASURE the desk at night: the solar system gives %.4f of the screen's white, the world %.4f".format(sky, world))
        assertTrue("the solar system is lost beside the world: $sky against $world", sky > world / 3.0)
        assertTrue("the solar system is a lamp beside the world: $sky against $world", sky < world)
    }

    /** Every orbit can be made out on a dark sky, the outer ones less than the inner ones. */
    @Test
    @Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
    fun `every orbit can be made out on the night`() {
        val size = 1080
        val map = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(map)
        canvas.drawColor(HemisphereView.SPACE)
        val r = size * 0.46f
        val at = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 22, 12, 0, 0)
        }.timeInMillis
        OrreryDial.draw(canvas, size / 2f, size / 2f, r, ClockThemes.MIDNIGHT.copy(face = HemisphereView.SPACE), at, 1f, Ephemeris.moonLongitudeOfDate(at))
        val ground = grey(HemisphereView.SPACE)
        // Along eight bearings, the brightest within two points of the ring
        // and the middle one of the eight: no planet stands on five of them.
        val seen = Orrery.planets.map { body ->
            val ring = OrreryDial.ringRadius(body, r, 1f, at, false)
            (0 until 8).map { k ->
                val a = Math.toRadians(11.0 + 45.0 * k)
                (-2..2).maxOf { d ->
                    grey(map.getPixel((size / 2f + (ring + d) * cos(a)).toInt(), (size / 2f + (ring + d) * sin(a)).toInt()))
                }
            }.sorted()[3] - ground
        }
        println("MEASURE the orbits over a ground of %.0f: %s".format(ground, Orrery.planets.zip(seen).joinToString { "%s %.0f".format(it.first.name.lowercase(), it.second) }))
        for ((i, s) in seen.withIndex()) assertTrue("${Orrery.planets[i]}'s orbit is $s greys over the sky", s >= 24.0)
        assertTrue("the outer rings are as loud as the inner ones: $seen", seen.last() < seen.first() * 0.75)
        assertNotEquals(0.0, seen.last(), 0.0)
    }
}
