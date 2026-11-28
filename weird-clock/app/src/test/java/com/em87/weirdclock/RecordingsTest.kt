package com.em87.weirdclock

import android.content.Intent
import android.media.MediaPlayer
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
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
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import java.util.concurrent.TimeUnit

/**
 * The alarm sounds that are recordings of the thing itself.
 *
 * Asked from a phone what had become of the realistic sounds: the crying
 * baby seemed broken, the predators had never been included, and there
 * had been more planned. The baby was a recording when an alarm played
 * it and this app's impression of one when it was chosen from the list,
 * which is where it was heard; and the animals were all impressions.
 *
 * What can be checked without ears: that each file is there and is what
 * it says, that an alarm is given the recording and not the impression,
 * and that the list plays what the alarm will. What they sound like was
 * measured where they were cut, and nobody has heard them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RecordingsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val recorded = listOf(
        Prefs.ALARM_SOUND_BABY, Prefs.ALARM_SOUND_WOLF, Prefs.ALARM_SOUND_COYOTE, Prefs.ALARM_SOUND_FOX
    )

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        // The test phone has no decoder, and opens no file it has not
        // been told the length of: any of ours is twenty seconds, as far
        // as it is concerned.
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(20_000, 0) }
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        ShadowMediaPlayer.resetStaticState()
        Recordings.opener = opener
    }

    private val opener = Recordings.opener

    @Test
    fun `four of the sounds are recordings, and each is a file of its own`() {
        assertEquals(recorded, Prefs.ALARM_SOUNDS.filter { Recordings.has(it) })
        assertEquals("each its own file", recorded.size, recorded.map { Recordings.of(it) }.distinct().size)
        assertEquals(R.raw.baby_cry, Recordings.of(Prefs.ALARM_SOUND_BABY))
        assertEquals(R.raw.wolves, Recordings.of(Prefs.ALARM_SOUND_WOLF))
        assertEquals(R.raw.coyotes, Recordings.of(Prefs.ALARM_SOUND_COYOTE))
        assertEquals(R.raw.red_fox, Recordings.of(Prefs.ALARM_SOUND_FOX))
        for (other in Prefs.ALARM_SOUNDS - recorded.toSet() + listOf(Prefs.ALARM_SOUND_CUSTOM, Prefs.ALARM_SOUND_SYSTEM, "nothing by this name")) {
            assertFalse("$other is said to be a recording", Recordings.has(other))
            assertNull(Recordings.player(context, other, looping = false, volume = 1f))
        }
        assertFalse(Recordings.has(null))
    }

    @Test
    fun `each is an Ogg that opens, and small`() {
        var all = 0
        for (sound in recorded) {
            val bytes = context.resources.openRawResource(Recordings.of(sound)).use { it.readBytes() }
            println("MEASURE the recording of $sound: ${bytes.size} bytes")
            assertEquals("the first four bytes of $sound", "OggS", String(bytes, 0, 4, Charsets.US_ASCII))
            // Vorbis, which every phone this runs on can play, and says
            // so in its first page.
            assertTrue("$sound is not Vorbis", String(bytes, 0, 64, Charsets.ISO_8859_1).contains("vorbis"))
            assertTrue("$sound is ${bytes.size} bytes", bytes.size in 20_000..600_000)
            all += bytes.size
        }
        // The three that came with the animals, together, are a third
        // of a megabyte and no more.
        val animals = recorded.drop(1).sumOf { context.resources.openRawResource(Recordings.of(it)).use { s -> s.readBytes().size } }
        println("MEASURE the three animals together: $animals bytes; all four $all")
        assertTrue("the animals are $animals bytes", animals < 330_000)
    }

    /** The alarm's own player, which it keeps to itself. */
    private fun playerOf(service: AlarmService): MediaPlayer? =
        AlarmService::class.java.getDeclaredField("mediaPlayer").apply { isAccessible = true }.get(service) as MediaPlayer?

    private fun ring(sound: String): AlarmService {
        val intent = Intent(context, AlarmService::class.java)
            .putExtra(AlarmScheduler.EXTRA_SOUND, sound)
            .putExtra(AlarmScheduler.EXTRA_VIBRATE, false)
            .putExtra(AlarmScheduler.EXTRA_FLASH, false)
        val service = Robolectric.buildService(AlarmService::class.java, intent).create().startCommand(0, 0).get()
        ShadowLooper.idleMainLooper(20, TimeUnit.SECONDS)
        return service
    }

    @Test
    fun `an alarm is given the recording, going round, and not the impression`() {
        for (sound in recorded) {
            val service = ring(sound)
            val player = playerOf(service)
            assertNotNull("an alarm of $sound has no recording playing", player)
            assertEquals("the file an alarm of $sound plays", Recordings.of(sound), shadowOf(player).sourceResId)
            assertTrue("the recording of $sound is not going round", player!!.isLooping)
            assertTrue("the recording of $sound was not started", player.isPlaying)
            service.onDestroy()
        }
        // And one that is worked out has none.
        val service = ring(Prefs.ALARM_SOUND_ROOSTER)
        assertNull("the cockerel is given a file", playerOf(service))
        service.onDestroy()
    }

    @Test
    fun `the list plays what the alarm will`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            prefs.edit().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).commit()
            c.setup()
            val cards = c.get().alarmCardsForTest()
            var picked: String? = null
            cards.pickSound(Prefs.ALARM_SOUND_BELLS, allowCustom = false) { picked = it }
            ShadowLooper.idleMainLooper()
            val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
            val list = dialog.listView
            fun choose(sound: String) {
                val i = Prefs.ALARM_SOUNDS.indexOf(sound)
                list.performItemClick(list.adapter.getView(i, null, list), i, list.adapter.getItemId(i))
                ShadowLooper.idleMainLooper()
            }
            for (sound in recorded) {
                choose(sound)
                assertEquals("what was heard on choosing $sound", sound to true, cards.previewed)
            }
            // And the three from the park say whose they are, there,
            // which is what the park asks; and nowhere else.
            for (sound in Prefs.ALARM_SOUNDS) {
                val row = list.adapter.getItem(Prefs.ALARM_SOUNDS.indexOf(sound)).toString()
                val credited = sound in listOf(Prefs.ALARM_SOUND_WOLF, Prefs.ALARM_SOUND_COYOTE, Prefs.ALARM_SOUND_FOX)
                assertEquals("the row for $sound, '$row', names the National Park Service", credited, row.contains("National Park Service"))
                assertTrue("the row for $sound, '$row', has lost its name", row.startsWith(cards.soundLabel(sound)))
                assertFalse("the name of $sound on a card carries the credit", cards.soundLabel(sound).contains("National Park Service"))
            }
            // One at a time: the last is stopped before the next is
            // heard, whatever the next is, and when the list closes.
            choose(Prefs.ALARM_SOUND_WOLF)
            val wolves = cards.heardForTest()!!
            assertEquals(R.raw.wolves, shadowOf(wolves).sourceResId)
            assertTrue("the wolves are not playing", wolves.isPlaying)
            assertFalse("a recording heard from the list goes round for ever", wolves.isLooping)
            choose(Prefs.ALARM_SOUND_ROOSTER)
            assertEquals(Prefs.ALARM_SOUND_ROOSTER to false, cards.previewed)
            assertNull(cards.heardForTest())
            assertEquals("the wolves, once the cockerel was chosen", ShadowMediaPlayer.State.END, shadowOf(wolves).state)
            choose(Prefs.ALARM_SOUND_COYOTE)
            val coyotes = cards.heardForTest()!!
            choose(Prefs.ALARM_SOUND_FOX)
            assertEquals("the coyotes, once the fox was chosen", ShadowMediaPlayer.State.END, shadowOf(coyotes).state)
            val fox = cards.heardForTest()!!
            assertTrue(fox.isPlaying)
            choose(Prefs.ALARM_SOUND_COYOTE)
            val last = cards.heardForTest()!!
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            ShadowLooper.idleMainLooper()
            assertEquals(Prefs.ALARM_SOUND_COYOTE, picked)
            assertEquals("the coyotes, once the list was closed", ShadowMediaPlayer.State.END, shadowOf(last).state)
            assertNull(cards.heardForTest())
        }
    }

    /**
     * And a file that will not open is not a silent alarm: the alarm
     * goes on to what this app can work out in its place. The test
     * phone opens nothing it has not been told about, which is the
     * failure wanted.
     */
    @Test
    fun `a recording that will not open leaves the alarm its impression`() {
        ShadowMediaPlayer.resetStaticState()
        assertNull(Recordings.player(context, Prefs.ALARM_SOUND_WOLF, looping = true, volume = 1f))
        val service = ring(Prefs.ALARM_SOUND_WOLF)
        assertNull(playerOf(service))
        // The loop that plays what is worked out is going round: it is
        // put back on the queue each time it runs.
        val loop = AlarmService::class.java.getDeclaredField("ringLoop").apply { isAccessible = true }.get(service) as Runnable
        val handler = AlarmService::class.java.getDeclaredField("handler").apply { isAccessible = true }.get(service) as android.os.Handler
        assertTrue("nothing is ringing in the recording's place", handler.hasCallbacks(loop))
        service.onDestroy()
    }

    /**
     * Nor one that throws. Opening a file is the phone's business and
     * what the phone throws is the phone's too: whatever it is, the
     * alarm is not to go down with it.
     */
    @Test
    fun `a recording that throws on being opened leaves the alarm its impression`() {
        Recordings.opener = { _, _ -> throw java.io.UncheckedIOException(java.io.IOException("no such file")) }
        assertNull(Recordings.player(context, Prefs.ALARM_SOUND_FOX, looping = true, volume = 1f))
        val service = ring(Prefs.ALARM_SOUND_FOX)
        assertNull(playerOf(service))
        val loop = AlarmService::class.java.getDeclaredField("ringLoop").apply { isAccessible = true }.get(service) as Runnable
        val handler = AlarmService::class.java.getDeclaredField("handler").apply { isAccessible = true }.get(service) as android.os.Handler
        assertTrue("nothing is ringing in the recording's place", handler.hasCallbacks(loop))
        service.onDestroy()
    }

    @Test
    fun `each has a name on the list, in both languages, and something to fall back to`() {
        val player = ChimePlayer()
        val bells = player.namedBuffer("nothing by this name")
        for (sound in recorded) {
            assertFalse("$sound falls back to the bells", player.namedBuffer(sound).contentEquals(bells))
        }
        player.release()
        val english = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.ENGLISH) }
        )
        val spanish = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("es")) }
        )
        assertEquals("Wolves", english.getString(R.string.alarm_sound_wolf))
        assertEquals("Lobos", spanish.getString(R.string.alarm_sound_wolf))
        assertEquals("Coyotes", english.getString(R.string.alarm_sound_coyote))
        assertEquals("Red fox", english.getString(R.string.alarm_sound_fox))
        assertEquals("Zorro rojo", spanish.getString(R.string.alarm_sound_fox))
    }
}
