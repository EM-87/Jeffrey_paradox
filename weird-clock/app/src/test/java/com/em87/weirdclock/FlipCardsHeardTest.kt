package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/**
 * "Que las Flip cards del mecanismo digital hagan sonido al pasar." The
 * cards say when they begin to turn, and how big they are; the clock plays
 * them, while it is the clock on the glass and they are wanted; and the
 * settings have a switch for them and a slider, heard as it is moved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class FlipCardsHeardTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private fun at(hour: Int, minute: Int, second: Int): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.AUGUST, 27, hour, minute, second)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun idle() = Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    private val sheet = Bitmap.createBitmap(1233, 2673, Bitmap.Config.ARGB_8888)

    private fun digits(style: DigitStyle, cities: List<WorldClocks.City> = emptyList()) = DigitalClockView(context).apply {
        theme = ClockThemes.MIDNIGHT
        this.style = style
        hour24 = true
        this.cities = cities
        measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2673, View.MeasureSpec.EXACTLY))
        layout(0, 0, 1233, 2673)
    }

    /**
     * A card that begins to turn says so once, after the frame it began on,
     * with its height beside the time's; a face drawn for the first time
     * turns nothing, nor does a frame with nothing new on it; and type and
     * drums, which are not cards, say nothing.
     */
    @Test
    fun `the cards say when they turn, and how big they are`() {
        val heard = ArrayList<List<FlipSound.Turn>>()
        val face = digits(DigitStyle.CARD, listOf(WorldClocks.City("Asia/Tokyo")))
        face.onCardsTurned = { heard += it }
        face.atMs = at(18, 19, 59)
        face.draw(Canvas(sheet))
        idle()
        assertTrue("a face drawn for the first time turned: $heard", heard.isEmpty())
        face.atMs = at(18, 20, 0)
        face.draw(Canvas(sheet))
        idle()
        assertEquals("one frame, one say", 1, heard.size)
        val turns = heard.single()
        println("MEASURE 18:19 to 18:20 turned $turns")
        val time = turns.filter { it.place.startsWith("t") }
        assertEquals("the minutes' two cards", listOf("2", "0"), time.map { it.text })
        assertTrue(time.all { it.size == 1f })
        val tokyo = turns.filter { it.place.startsWith("wAsia/Tokyo") }
        assertEquals("and Tokyo's", 2, tokyo.size)
        assertTrue("Tokyo's cards are ${tokyo.map { it.size }}", tokyo.all { it.size in 0.2f..0.32f })
        face.draw(Canvas(sheet))
        idle()
        assertEquals("a frame with nothing new turned again", 1, heard.size)
        for (style in listOf(DigitStyle.PLAIN, DigitStyle.ROLLER, DigitStyle.SEGMENT)) {
            val other = digits(style)
            val quiet = ArrayList<List<FlipSound.Turn>>()
            other.onCardsTurned = { quiet += it }
            other.atMs = at(18, 19, 59)
            other.draw(Canvas(sheet))
            other.atMs = at(18, 20, 0)
            other.draw(Canvas(sheet))
            idle()
            assertTrue("$style turned cards: $quiet", quiet.isEmpty())
        }
    }

    /**
     * And the player plays each card as its own size and cut, at its own
     * loudness, out of the pool the tick is in — and nothing at all while
     * somebody is on the phone.
     */
    @Test
    fun `the player plays each card as its own sound, at its own level`() {
        val player = ChimePlayer()
        player.prepareTick(context)
        val files = (0 until FlipSound.COUNT).map { File(context.cacheDir, ChimePlayer.flipFile(it)) }
        val until = System.currentTimeMillis() + 120_000
        while (!files.last().exists() && System.currentTimeMillis() < until) Thread.sleep(50)
        Thread.sleep(500)
        val pool = Shadows.shadowOf(player.poolForTest()!!)
        for (file in files) pool.notifyPathLoaded(file.path, true)
        val turns = listOf(FlipSound.Turn(1f, "2", "t3"), FlipSound.Turn(0.26f, "0", "wAsia/Tokyo4"))
        val started = player.playFlips(turns, 0.5f)
        val played = files.indices.associateWith { pool.getPathPlaybacks(files[it].path) }.filterValues { it.isNotEmpty() }
        val wanted = FlipSound.plays(turns).associate { it.sound to 0.5f * it.gain }
        println("MEASURE played ${played.mapValues { (_, p) -> p.map { it.leftVolume } }}, wanted $wanted")
        assertEquals("sounds started", 2, started)
        assertEquals(wanted.keys, played.keys)
        for ((sound, level) in wanted) assertEquals(level, played.getValue(sound).single().leftVolume, 1e-6f)
        pool.clearPlayed()
        player.hushed = { true }
        assertEquals("the cards were heard over a call", 0, player.playFlips(turns, 0.5f))
        assertTrue(files.none { pool.wasPathPlayed(it.path) })
        player.release()
    }

    private fun settled(style: String, flips: Boolean?) {
        val edit = prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putString(Prefs.DIGIT_STYLE, style)
        if (flips != null) edit.putBoolean(Prefs.FLIP_SOUND, flips)
        edit.commit()
        AlarmStore.forget()
        AlarmStore.all(context).clear()
        AlarmStore.save(context)
    }

    /** The clock's own face turned over a minute, and how many times the player was asked for the cards. */
    private fun aMinuteTurned(app: MainActivity): Int {
        val face = app.digitalForTest()!!
        val before = app.flipsAskedForTest()
        face.atMs = at(18, 19, 59)
        face.draw(Canvas(sheet))
        idle()
        face.atMs = at(18, 20, 0)
        face.draw(Canvas(sheet))
        idle()
        return app.flipsAskedForTest() - before
    }

    /**
     * On the clock, with cards, the minute turning is heard: on by itself,
     * since the cards are a mechanism and this is the sound it makes; not
     * once it is switched off; not over the alarms; and at night as much
     * quieter as everything else this clock makes by itself.
     */
    @Test
    fun `the clock plays its cards while they are on the glass`() {
        settled(Prefs.DIGITS_CARD, flips = null)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(1_100))
            assertEquals("the minute turned unheard", 1, aMinuteTurned(app))
            assertEquals("by day", Ticker.volume(Ticker.FLIP_DEFAULT, night = false), app.flipLevelAskedForTest(), 1e-6f)
            app.goToForTest(Card.ALARM)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(1_100))
            assertEquals("the cards were heard over the alarms", 0, aMinuteTurned(app))
        }
        settled(Prefs.DIGITS_CARD, flips = false)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(1_100))
            assertEquals("switched off, the cards were heard", 0, aMinuteTurned(c.get()))
        }
        // And in the night's hours, with the night mode on.
        settled(Prefs.DIGITS_CARD, flips = null)
        prefs.edit().putBoolean(Prefs.NIGHT_DIM, true).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7).commit()
        try {
            TimeKeeper.standingAtForTest = at(23, 30, 0)
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(1_100))
                assertEquals("at night the minute turned unheard", 1, aMinuteTurned(c.get()))
                assertEquals("at night", Ticker.volume(Ticker.FLIP_DEFAULT, night = true), c.get().flipLevelAskedForTest(), 1e-6f)
            }
        } finally {
            TimeKeeper.standingAtForTest = null
        }
    }

    /**
     * The switch and the slider, on the digits' second screen: the slider
     * under the switch, the two faded while the mechanism is not cards, and
     * the slider heard as it is moved — the cards, at the level it is put
     * at.
     */
    @Test
    fun `the cards have a switch and a slider, heard as it is moved`() {
        for ((style, cards) in listOf(Prefs.DIGITS_CARD to true, "plain" to false)) {
            settled(style, flips = null)
            Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
                c.setup()
                val screen = SettingsActivity.AdvancedSettingsFragment()
                c.get().supportFragmentManager.beginTransaction()
                    .replace(R.id.settings_container, screen).commitNow()
                val switch = screen.findPreference<SwitchPreferenceCompat>(Prefs.FLIP_SOUND)
                val slider = screen.findPreference<SeekBarPreference>(Prefs.FLIP_VOLUME)
                assertNotNull("no switch for the cards", switch)
                assertNotNull("no slider for the cards", slider)
                assertTrue("the cards are not heard until asked for", switch!!.isChecked)
                assertTrue("the slider is hidden under its switch", slider!!.isVisible)
                assertEquals("$style: the switch faded", !cards, screen.waitingForTest(Prefs.FLIP_SOUND))
                assertEquals("$style: the slider faded", !cards, screen.waitingForTest(Prefs.FLIP_VOLUME))
                slider.callChangeListener(80)
                assertEquals(Ticker.volume(80, night = false), screen.heardAtForTest, 1e-6f)
                assertEquals("the slider played no cards", 1, screen.sounderForTest()?.flipsAsked)
            }
        }
        // And they are the digits' rows: the dial has a tick for that.
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).commit()
        Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            val screen = SettingsActivity.AdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, screen).commitNow()
            assertNull("the dial has a switch for cards", screen.findPreference<SwitchPreferenceCompat>(Prefs.FLIP_SOUND))
            assertFalse(screen.findPreference<SeekBarPreference>(Prefs.FLIP_VOLUME)?.isVisible == true)
        }
    }
}
