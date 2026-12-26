package com.em87.weirdclock

import android.media.AudioAttributes
import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

/**
 * "Si no podriamos integrar este motor en el orrery para darle sonido
 * mientras rotas los planetas": with a finger, on the card the turning
 * world keeps its solar system on. What is sung is written down by a choir
 * that sings nothing; how it sounds is [KeplerOrganTest]'s and
 * [SkyChoirTest]'s, and the chords are [SkyChordsTest]'s.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyHeardTest : SkyStage() {

    /** A planet taken hold of is in front of the others, on its own note, and nothing is heard of it yet; carried, its song; let go of, no more. */
    @Test
    fun `a planet is heard for as long as it is held`() = onTheSky { sky, choir, _ ->
        idle(2_000, sky)
        assertEquals("a sky that is only looked at says something", listOf("ready"), choir.told)
        assertFalse(sky.isAnimatingForTest())
        // Held, and not moved.
        val from = sky.placeOf(Orrery.Body.MERCURY)
        val kicks = sky.tickerKicks
        sky.touch(MotionEvent.ACTION_DOWN, from)
        assertEquals(Orrery.Body.MERCURY, sky.orreryGrabbedForTest())
        assertTrue("its frames wait for the next second", sky.tickerKicks > kicks)
        idle(48, sky)
        assertTrue("nothing asks for the frames to hear it with", sky.isAnimatingForTest())
        assertEquals(listOf("ready", "sing"), choir.told)
        assertTrue("one frame in three was heard", choir.parts.size >= 3)
        choir.parts.last().let {
            assertArrayEquals(sky.notes(), it.cents.copyOf(6), 1e-9)
            assertEquals(listOf(0, 1, 2, 3, 4, 5), it.heard())
            assertTrue(it.open[KeplerVoices.MERCURY] > 3 * it.open[KeplerVoices.VENUS])
            assertTrue("a journey's voice for a hand", it.hand)
            assertEquals("heard before it is moved", 0f, it.loud, 0f)
        }
        // Carried a third of the way round in a second and a half.
        val before = sky.orreryMs()
        choir.parts.clear()
        val way = (1..90).map { sky.onFrom(Orrery.Body.MERCURY, it * 120.0 / 90) }
        val sung = ArrayList<Pair<Double, Double>>()
        for (spot in way) {
            sky.touch(MotionEvent.ACTION_MOVE, spot)
            idle(16, sky)
            sung += choir.parts.last().cents[KeplerVoices.MERCURY] to sky.notes()[KeplerVoices.MERCURY]
        }
        val days = (sky.orreryMs() - before) / 86_400_000.0
        println("MEASURE Mercury carried a third of the way round: %.1f days, from %.0f cents to %.0f, %.1f off its song at the most".format(
            days, sung.first().second, sung.last().second, sung.maxOf { Math.abs(it.first - it.second) }
        ))
        assertTrue("$days days", days in 15.0..45.0)
        assertTrue("it is not its song", sung.all { Math.abs(it.first - it.second) < 40 })
        assertEquals("a part to a frame", 90, choir.parts.size)
        assertTrue("a turn in four seconds and a half is not heard", choir.parts.drop(12).all { it.hand && it.loud > 0.5f })
        // Let go of, everybody is on the note of where they are, it still in front, and leaves off.
        sky.touch(MotionEvent.ACTION_UP, way.last())
        idle(16, sky)
        assertEquals(listOf("ready", "sing", "rest ${SkyChoir.LET_GO_MS}"), choir.told)
        assertArrayEquals(sky.notes(), choir.parts.last().cents.copyOf(6), 1e-3)
        assertTrue(choir.parts.last().open[KeplerVoices.MERCURY] > 1.5f)
        assertEquals("it stays when it is let go of", 0f, choir.parts.last().loud, 0f)
        val said = choir.parts.size
        idle(4_000, sky)
        assertEquals("it goes on being asked of", said, choir.parts.size)
        assertFalse("frames are asked for that nothing needs", sky.isAnimatingForTest())
        assertEquals(3, choir.told.size)
    }

    @Test
    fun `the Moon sings to herself, by the Earth`() = onTheSky { sky, choir, _ ->
        sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.MOON))
        assertEquals(Orrery.Body.MOON, sky.orreryGrabbedForTest())
        idle(64, sky)
        assertEquals(listOf(KeplerVoices.EARTH, KeplerVoices.MOON), choir.parts.last().heard())
        assertTrue("rings are lit for one voice", sky.ringLightForTest().all { it == 0f })
        sky.touch(MotionEvent.ACTION_UP, sky.placeOf(Orrery.Body.MOON))
        idle(32, sky)
        // The others do not come in as she leaves.
        assertEquals(listOf(KeplerVoices.EARTH, KeplerVoices.MOON), choir.parts.last().heard())
        assertEquals("rest ${SkyChoir.LET_GO_MS}", choir.told.last())
    }

    /** Sent a century on: a hum while it goes by, and each on its own note where it ends. */
    @Test
    fun `sent somewhere it is heard on the way and where it comes to`() = onTheSky { sky, choir, _ ->
        val to = sky.orreryMs() + 100 * Centuries.YEAR_MS
        assertTrue(sky.glideOrreryTo(to - now))
        idle(700, sky)
        choir.parts.last().let { p ->
            assertTrue("they sing at a century a second", (KeplerVoices.MARS..KeplerVoices.MERCURY).all { p.open[it] < 0.6f })
            assertTrue("a hand's voice for a journey", !p.hand && p.loud == 1f)
            assertTrue(p.bright < 0f)
        }
        idle(900, sky)
        assertEquals(to, sky.orreryMs())
        assertEquals(listOf("ready", "sing", "rest ${SkyChoir.ARRIVED_MS}"), choir.told)
        assertArrayEquals(sky.notes(), choir.parts.last().cents.copyOf(6), 1e-9)
        assertTrue(choir.parts.last().open.take(6).all { it == 1f })
        assertTrue(choir.parts.all { !it.hand && it.loud == 1f })
        // And home, with a tap on the Sun.
        choir.forget()
        val sun = sky.width / 2f to sky.height / 2f
        sky.touch(MotionEvent.ACTION_DOWN, sun)
        idle(48, sky)
        sky.touch(MotionEvent.ACTION_UP, sun)
        idle(2_400, sky)
        assertEquals(now, sky.orreryMs())
        assertEquals(listOf("sing", "rest ${SkyChoir.ARRIVED_MS}"), choir.told)
    }

    /** An arrow held, centuries: they hum all the way, and are themselves again when it is let go. */
    @Test
    fun `with the centuries running they hum`() = onTheSky { sky, choir, _ ->
        val arrow = sky.arrowsForTest().first.let { it.centerX() to it.centerY() }
        sky.touch(MotionEvent.ACTION_DOWN, arrow)
        idle(4_000, sky)
        assertTrue("nobody hums", choir.parts.last().open.take(6).all { it > 0.5f && it < 0.6f })
        sky.touch(MotionEvent.ACTION_UP, arrow)
        idle(64, sky)
        assertEquals(listOf("ready", "sing", "rest ${SkyChoir.ARRIVED_MS}"), choir.told)
        assertArrayEquals(sky.notes(), choir.parts.last().cents.copyOf(6), 1e-9)
    }

    // ------------------------------------------------------------- and when not

    /** Whoever leaves the planets hears no more of them, whatever they were doing. */
    @Test
    fun `it leaves off when it is left`() {
        onTheSky { sky, choir, c ->
            sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.VENUS))
            idle(100, sky)
            c.get().goToForTest(Card.CLOCK)
            idle(800)
            assertEquals("another card, and still singing: ${choir.told}", "hush", choir.told.last())
        }
        onTheSky { sky, choir, c ->
            sky.glideOrreryTo(50 * Centuries.YEAR_MS)
            idle(200, sky)
            c.pause()
            c.stop()
            idle(100)
            assertEquals("the app is not in front, and still singing: ${choir.told}", "hush", choir.told.last())
        }
        // The screen put out with the sky on its way: lit again, it does not then say where it got to.
        onTheSky { sky, choir, c ->
            sky.glideOrreryTo(50 * Centuries.YEAR_MS)
            idle(200, sky)
            val window = c.get().window.decorView
            window.dispatchWindowVisibilityChanged(View.GONE)
            assertEquals("the screen is out, and still singing: ${choir.told}", "hush", choir.told.last())
            idle(3_000)
            choir.forget()
            window.dispatchWindowVisibilityChanged(View.VISIBLE)
            idle(500, sky)
            assertEquals("it sings to whoever only lit the screen", emptyList<String>(), choir.told)
        }
        onTheSky { sky, choir, _ ->
            sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.VENUS))
            idle(100, sky)
            sky.singers = null
            assertEquals("switched off, and still singing", "hush", choir.told.last())
            idle(100, sky)
            assertTrue(sky.ringLightForTest().all { it == 0f })
        }
    }

    /** The sky beside the globe goes home by itself some minutes after the last touch: to a room with nobody in it. */
    @Test
    fun `going home by itself it says nothing`() = onTheSky { sky, choir, _ ->
        assertTrue(sky.glideOrreryTo(20 * Centuries.YEAR_MS))
        idle(1_700, sky)
        choir.forget()
        assertTrue(sky.glideOrreryHome(byItself = true))
        idle(1_700, sky)
        assertEquals(now, sky.orreryMs())
        assertEquals(emptyList<String>(), choir.told)
        // Caught on the way, it is somebody's again.
        sky.glideOrreryTo(20 * Centuries.YEAR_MS)
        idle(1_700, sky)
        sky.glideOrreryHome(byItself = true)
        idle(300, sky)
        choir.forget()
        sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.VENUS))
        idle(48, sky)
        assertEquals(listOf("sing"), choir.told)
    }

    /** Before anybody had written of the planets the Earth is by itself; one on the floor of the case is not in the sky. */
    @Test
    fun `whoever is not in the sky is not heard`() = onTheSky { sky, choir, _ ->
        sky.windOrreryToYearForTest(-3500)
        idle(32, sky)
        sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.EARTH))
        assertEquals(Orrery.Body.EARTH, sky.orreryGrabbedForTest())
        idle(48, sky)
        assertEquals(listOf(KeplerVoices.EARTH), choir.parts.last().heard())
        sky.touch(MotionEvent.ACTION_UP, sky.placeOf(Orrery.Body.EARTH))
        idle(1_000, sky)
    }

    // ------------------------------------------------------------ the settings

    @Test
    fun `on until it is switched off, and as loud as its slider`() {
        val audio = context.getSystemService(AudioManager::class.java)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            idle(100)
            app.goToForTest(Card.CALENDAR)
            idle(300)
            val sky = app.orreryCardForTest()!!
            val planets = sky.singers as SkySinger
            assertTrue(planets === app.planetsForTest())
            assertEquals(Ticker.volume(Ticker.SONG_DEFAULT, night = false), planets.volume, 0f)
            // Not over somebody's music, but over the clock's own tick.
            val music = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val tick = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val part = SkySong().still(2461400.5, KeplerVoices.MARS)
            shadowOf(audio).setIsMusicActive(true)
            shadowOf(audio).setActivePlaybackConfigurationsFor(listOf(music, tick))
            planets.sing(part)
            assertFalse("over somebody's music", planets.performingForTest())
            idle(120)
            shadowOf(audio).setActivePlaybackConfigurationsFor(listOf(tick))
            // Nor in the middle of a peal of bells.
            Bells.soundingUntil = android.os.SystemClock.elapsedRealtime() + 5_000
            planets.sing(part)
            assertFalse("over the bells", planets.performingForTest())
            Bells.soundingUntil = 0L
            idle(120)
            planets.sing(part)
            assertTrue("the clock's own tick is taken for music", planets.performingForTest())
            planets.release()
            shadowOf(audio).setIsMusicActive(false)
            shadowOf(audio).setActivePlaybackConfigurationsFor(emptyList())
            // Its slider and its switch.
            prefs.edit().putInt(Prefs.SKY_SONG_VOLUME, 40).commit()
            app.applyPreferencesForTest()
            assertEquals(Ticker.volume(40, night = false), planets.volume, 0f)
            // Night falls, by itself, and they go down with everything else.
            prefs.edit().putBoolean(Prefs.NIGHT_DIM, true).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7).commit()
            idle(1_100)
            assertEquals("quieter at noon", Ticker.volume(40, night = false), planets.volume, 0f)
            TimeKeeper.standingAtForTest = now + 11 * 3_600_000L
            idle(1_100)
            assertEquals("as loud at eleven at night", Ticker.volume(40, night = true), planets.volume, 0f)
            assertTrue(planets.volume < 0.4f * Ticker.volume(40, night = false))
            prefs.edit().putBoolean(Prefs.SKY_SONG, false).commit()
            app.applyPreferencesForTest()
            assertNull(sky.singers)
        }
    }

    @Test
    fun `its switch and its slider are on the globe's page`() {
        for (face in Face.entries) {
            assertEquals("$face", face == Face.HEMISPHERE, FaceOptions.shows(face, Prefs.SKY_SONG))
            assertEquals("$face", face == Face.HEMISPHERE, FaceOptions.shows(face, Prefs.SKY_SONG_VOLUME))
        }
        Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            // The first of its pages, where somebody looks.
            val screen = c.get().supportFragmentManager.fragments.first() as SettingsActivity.RootSettingsFragment
            val switch = screen.findPreference<SwitchPreferenceCompat>(Prefs.SKY_SONG)!!
            val slider = screen.findPreference<SeekBarPreference>(Prefs.SKY_SONG_VOLUME)!!
            assertTrue(switch.isChecked)
            assertEquals(Ticker.SONG_DEFAULT, slider.value)
            assertTrue(slider.isVisible)
            // Heard as it is moved.
            slider.callChangeListener(50)
            assertNotNull(screen.planetsForTest())
            assertEquals(Ticker.volume(50, night = false), screen.planetsForTest()!!.volume, 0f)
            assertTrue(screen.planetsForTest()!!.performingForTest())
        }
    }

    /** "Me lo bajas un poco": lower than it was, for whoever never touched the slider, though the settings had written down where it stood; and where somebody put it, there it stays. */
    @Test
    fun `it starts lower than it did, but where somebody had put it`() {
        assertTrue("no lower", Ticker.volume(Ticker.SONG_DEFAULT, night = false) < 0.5f * Ticker.volume(85, night = false))
        for ((was, now) in listOf(85 to null, 100 to 100, 40 to 40, 0 to 0)) {
            prefs.edit().remove(Prefs.SKY_SONG_VOLUME).putInt(Prefs.SKY_SONG_VOLUME_WAS, was).commit()
            Prefs.songVolumeCarriedOver(prefs)
            assertFalse(prefs.contains(Prefs.SKY_SONG_VOLUME_WAS))
            assertEquals("it stood at $was", now, if (prefs.contains(Prefs.SKY_SONG_VOLUME)) prefs.getInt(Prefs.SKY_SONG_VOLUME, -1) else null)
        }
        // Once: what is set after that is nobody's but theirs who set it.
        prefs.edit().putInt(Prefs.SKY_SONG_VOLUME, 85).commit()
        Prefs.songVolumeCarriedOver(prefs)
        assertEquals(85, prefs.getInt(Prefs.SKY_SONG_VOLUME, -1))
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            prefs.edit().remove(Prefs.SKY_SONG_VOLUME).putInt(Prefs.SKY_SONG_VOLUME_WAS, 85).commit()
            c.setup()
            assertFalse("the clock opens without looking", prefs.contains(Prefs.SKY_SONG_VOLUME_WAS))
        }
    }
}
