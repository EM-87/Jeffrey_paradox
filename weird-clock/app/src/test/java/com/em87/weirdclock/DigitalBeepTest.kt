package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * The digits' beep: a quiet one, every second, for whoever asks for it.
 *
 * The dial has a tick and the digits were given nothing in its place when
 * the tick was taken off them — rightly, a screenful of numbers ticking
 * like an escapement is a costume. What a digital clock makes is a beep.
 * Off unless it is switched on, because a sound every second is company
 * to the one person who wanted it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class DigitalBeepTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private fun settled(face: Face, beep: Boolean?) {
        val edit = prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
        if (beep != null) edit.putBoolean(Prefs.DIGITAL_BEEP, beep)
        edit.commit()
        AlarmStore.forget()
        AlarmStore.all(context).clear()
        AlarmStore.save(context)
    }

    /** Lets the once-a-second loop go round a couple of times. */
    private fun aFewSeconds() =
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(2_100))

    // ---------------------------------------------------------- the sound

    /**
     * Half a sound on the disc is written again and not played for ever as
     * the nothing it is: the tick and the beep are written the first time
     * the app is opened, and it may be closed in the middle of it. And
     * written so that there is never half of one.
     */
    @Test
    fun `a sound cut short is written again`() {
        val player = ChimePlayer()
        val dir = File(context.cacheDir, "sounds").apply { mkdirs() }
        val file = File(dir, "tick.wav")
        assertFalse("one that is not there is whole", player.whole(file))
        player.writeWav(file, player.toPcm(player.tickSamples()))
        assertTrue(player.whole(file))
        assertEquals("left something beside it", listOf("tick.wav"), dir.list()!!.toList())
        val all = file.readBytes()
        // Written beside it and put in its place whole: whoever has the old
        // one open goes on having all of the old one.
        file.inputStream().use { old ->
            player.writeWav(file, player.toPcm(player.beepSamples()))
            assertTrue("written over the one that is there", old.readBytes().contentEquals(all))
        }
        assertFalse(file.readBytes().contentEquals(all))
        file.writeBytes(all)
        for (left in listOf(0, 20, 44, 1_000, all.size - 2)) {
            file.writeBytes(all.copyOf(left))
            assertFalse("$left bytes of ${all.size} are taken for all of it", player.whole(file))
        }
        // And the app's own, found cut short as it opens: the tick, the
        // beep and the cards, the last of them written last.
        val own = listOf("tick3.wav", "beep3.wav", ChimePlayer.flipFile(FlipSound.COUNT - 1))
            .map { File(context.cacheDir, it) }
        for (sound in own) sound.writeBytes(all.copyOf(1_000))
        player.prepareTick(context)
        val deadline = System.currentTimeMillis() + 20_000L
        while (own.any { !player.whole(it) } && System.currentTimeMillis() < deadline) Thread.sleep(20)
        for (sound in own) assertTrue("${sound.name} is half a sound still", player.whole(sound))
    }

    /** How much of [samples] is at [hz], as the height of a sine of that pitch. */
    private fun heightAt(samples: FloatArray, hz: Double, rate: Double): Double {
        var re = 0.0
        var im = 0.0
        for (n in samples.indices) {
            val a = 2.0 * Math.PI * hz * n / rate
            re += samples[n] * Math.cos(a)
            im += samples[n] * Math.sin(a)
        }
        return 2.0 * Math.hypot(re, im) / samples.size
    }

    /**
     * What the beep is, measured, since nobody here can listen to it.
     *
     * Asked for from a phone: more like the monitors beside a hospital
     * bed, and muffled, so that the patient can sleep. It was a pip — a
     * twentieth of a second of a high note, loudest four milliseconds in
     * and dying from there.
     *
     * A monitor's note is held: most of this one is spent at its full
     * height. Muffled is slow edges and nothing sharp: it takes a
     * hundredth of a second to come up and three times that to go, and
     * next to none of it is anywhere but at its own pitch. Quiet: under a
     * third of the height of the tick, which is 0.3 of full scale. And
     * still a note and not a knock, with no step at either end for a
     * speaker to turn into a click.
     *
     * Written out as a file too, for somebody with ears.
     */
    @Test
    fun `the beep is a monitor's held note, muffled and quiet`() {
        val player = ChimePlayer()
        val samples = player.beepSamples()
        val rate = 44_100.0
        val seconds = samples.size / rate
        assertTrue("the beep lasts $seconds s", seconds in 0.09..0.13)

        val peak = samples.maxOf { abs(it) }
        // Quiet as it is heard, which is the sample at the level its
        // slider starts at: the sample itself is louder, so that the
        // slider has room above — see [Ticker.volume].
        val heard = peak * Ticker.volume(Ticker.BEEP_DEFAULT, night = false)
        assertTrue("the beep is heard at $heard of full scale", heard in 0.04f..0.08f)
        assertTrue("it starts at ${samples.first()}", abs(samples.first()) < 0.001f)
        assertTrue("it ends at ${samples.last()}", abs(samples.last()) < 0.001f)
        // No step anywhere: the biggest jump between two samples is what
        // the tone itself makes at its loudest, 2π·f/rate of its height.
        val biggestStep = (1 until samples.size).maxOf { abs(samples[it] - samples[it - 1]) }
        val toneStep = (2 * Math.PI * ChimePlayer.BEEP_HZ / rate * peak).toFloat()
        assertTrue("a jump of $biggestStep between two samples", biggestStep <= toneStep * 1.05f)

        // How high it stands, turn by turn of the tone.
        val turn = (rate / ChimePlayer.BEEP_HZ).toInt()
        val height = FloatArray(samples.size / turn) { k ->
            (k * turn until (k + 1) * turn).maxOf { abs(samples[it]) }
        }
        fun firstAt(level: Float) = height.indexOfFirst { it >= peak * level } * turn / rate
        fun lastAt(level: Float) = (height.indexOfLast { it >= peak * level } + 1) * turn / rate
        val rise = firstAt(0.9f) - firstAt(0.1f)
        val fall = lastAt(0.1f) - lastAt(0.9f)
        val held = lastAt(0.9f) - firstAt(0.9f)
        assertTrue("it comes up in ${rise * 1000} ms: that is a knock", rise >= 0.006)
        assertTrue("it dies away in ${fall * 1000} ms", fall >= 0.020)
        assertTrue("it goes faster than it came: ${fall * 1000} ms after ${rise * 1000}", fall > rise * 2)
        assertTrue("it is at its height for ${held * 1000} ms of ${seconds * 1000}: that is a pip", held >= 0.045)

        var crossings = 0
        for (i in 1 until samples.size) {
            if ((samples[i - 1] < 0f) != (samples[i] < 0f)) crossings++
        }
        val hz = crossings / 2.0 / seconds
        assertEquals("the pitch of the beep", ChimePlayer.BEEP_HZ, hz, 25.0)
        assertTrue("$hz Hz is not where a monitor sounds", hz in 550.0..900.0)

        // Muffled: what is in it besides its own note. Looked for where
        // a click, a buzz or a hiss would be.
        val own = heightAt(samples, ChimePlayer.BEEP_HZ, rate)
        var sharpest = 0.0
        for (other in listOf(1400.0, 2100.0, 2800.0, 3500.0, 5000.0, 8000.0, 12000.0)) {
            sharpest = maxOf(sharpest, heightAt(samples, other, rate) / own)
        }
        val db = 20.0 * Math.log10(sharpest)
        assertTrue("there is something sharp in it, %.1f dB under the note".format(db), db < -60.0)

        val out = File("build/sounds").apply { mkdirs() }
        player.writeWav(File(out, "digital-beep.wav"), player.toPcm(samples))
        println(
            "BEEP %.0f ms at %.0f Hz, peak %.3f; up in %.1f ms, held %.1f ms, away in %.1f ms; nothing sharper than %.0f dB under it"
                .format(seconds * 1000, hz, peak, rise * 1000, held * 1000, fall * 1000, db)
        )
    }

    // -------------------------------------------------------- the setting

    /** The row is the digits' and nobody else's, and it comes switched off. */
    @Test
    fun `the beep is a row on the digital face only, and off until asked for`() {
        for (face in Face.entries) {
            assertEquals(
                "the beep's row on $face",
                face == Face.DIGITAL, FaceOptions.shows(face, Prefs.DIGITAL_BEEP)
            )
        }
        settled(Face.DIGITAL, beep = null)
        Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            val advanced = SettingsActivity.AdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, advanced).commitNow()
            val row = advanced.findPreference<androidx.preference.SwitchPreferenceCompat>(Prefs.DIGITAL_BEEP)
            assertTrue("the digital face has no row for its beep", row != null && row.isVisible)
            assertFalse("the beep comes switched on", row!!.isChecked)
        }
        assertFalse("and the setting was written as on", prefs.getBoolean(Prefs.DIGITAL_BEEP, false))
    }

    // ----------------------------------------------------------- the beat

    /** Off, there is no beep; on, there is one every second the clock is on the glass. */
    @Test
    fun `the digits beep when asked and not before`() {
        settled(Face.DIGITAL, beep = null)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            aFewSeconds()
            assertFalse("the digits beep without being asked", c.get().beepsWantedForTest())
        }
        settled(Face.DIGITAL, beep = true)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            aFewSeconds()
            assertTrue("asked for, the beep is not wanted", c.get().beepsWantedForTest())
            assertFalse("and the digits tick as well", c.get().ticksWantedForTest())
        }
    }

    /**
     * A bead's slider taken past an hour asks for the beep and not a bell
     * — see [ClockView.SoundListener.onBeadHourCrossed] — whether or not
     * the beat is on: it is the slider's sound, not the second's.
     */
    @Test
    fun `a bead past the hour beeps`() {
        settled(Face.DIGITAL, beep = null)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val (_, before) = c.get().soundsAskedForTest()
            c.get().onBeadHourCrossed()
            val (_, after) = c.get().soundsAskedForTest()
            assertEquals("a bead past the hour asked for no beep", before + 1, after)
        }
    }

    /**
     * And what the beat plays is the beep, on the thread that keeps the
     * beat: wanted and never asked for is a switch that does nothing.
     */
    @Test
    fun `the beat plays a beep on the digits and a tick on the dial`() {
        try {
            for ((face, beeps) in listOf(Face.DIGITAL to true, Face.ANALOG to false)) {
                settled(face, beep = true)
                prefs.edit().putBoolean(Prefs.TICKING, true).putBoolean(Prefs.SECOND_HAND, true).commit()
                Robolectric.buildActivity(MainActivity::class.java).use { c ->
                    c.setup()
                    val app = c.get()
                    aFewSeconds()
                    val (ticksBefore, beepsBefore) = app.soundsAskedForTest()
                    // The beat reads the wall clock to see whether its
                    // second has gone; put it early in one.
                    TimeKeeper.solarOffsetMs = 300L - Math.floorMod(System.currentTimeMillis(), 1000L)
                    repeat(3) {
                        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(1_000))
                        ticksLooper()?.let { Shadows.shadowOf(it).idle() }
                    }
                    val (ticks, beepsNow) = app.soundsAskedForTest()
                    if (beeps) {
                        assertTrue("the digits' beat asked for no beep", beepsNow - beepsBefore >= 2)
                        assertEquals("and it ticked", 0, ticks - ticksBefore)
                    } else {
                        assertTrue("the dial's beat asked for no tick", ticks - ticksBefore >= 2)
                        assertEquals("and it beeped", 0, beepsNow - beepsBefore)
                    }
                }
            }
        } finally {
            TimeKeeper.solarOffsetMs = 0L
        }
    }

    /** Once every so many seconds, counted so that every gap is the same. */
    @Test
    fun `a beep every few seconds is a beep every few seconds`() {
        for (every in 1..10) {
            val beeps = (0 until 600).filter { Ticker.beepsAt(it * 1000L + 300L, every) }
            assertTrue("every $every: ${beeps.take(5)}", beeps.zipWithNext().all { (a, b) -> b - a == every })
            assertEquals("every $every, in ten minutes", (600 + every - 1) / every, beeps.size)
        }
        // Off the ends of the slider it is the ends of the slider.
        assertEquals(Ticker.beepsAt(7_000L, 10), Ticker.beepsAt(7_000L, 40))
        assertTrue((0 until 10).all { Ticker.beepsAt(it * 1000L, 0) })
    }

    /**
     * On the beat: three seconds apart over nine of them is three beeps,
     * and two notes each when two are asked for.
     */
    @Test
    fun `the beat beeps every few seconds, and twice when asked`() {
        try {
            for ((every, twice) in listOf(1 to false, 3 to false, 1 to true, 3 to true)) {
                settled(Face.DIGITAL, beep = true)
                prefs.edit().putInt(Prefs.BEEP_EVERY, every).putBoolean(Prefs.BEEP_TWICE, twice).commit()
                Robolectric.buildActivity(MainActivity::class.java).use { c ->
                    c.setup()
                    val app = c.get()
                    aFewSeconds()
                    // The clock the beat reads, held three tenths into a
                    // second and moved on a second at a time with the beat:
                    // this machine's own clock does not move with the
                    // test's, and nine seconds of it are one second here.
                    var at = Math.floorDiv(System.currentTimeMillis(), 1000L) * 1000L + 300L
                    TimeKeeper.standingAtForTest = at
                    // A beat about to come and a second note asked for by a
                    // beat before the count are theirs, and are let go first.
                    settleTheTicks()
                    val (_, before) = app.soundsAskedForTest()
                    repeat(9) {
                        at += 1000L
                        TimeKeeper.standingAtForTest = at
                        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(1_000))
                        ticksLooper()?.let { Shadows.shadowOf(it).idle() }
                    }
                    // And the last second note, if there is one.
                    org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(300))
                    ticksLooper()?.let { Shadows.shadowOf(it).idle() }
                    val (_, after) = app.soundsAskedForTest()
                    val asked = after - before
                    val notes = if (twice) 2 else 1
                    println("MEASURE a beep every $every s${if (twice) ", twice" else ""}: $asked notes asked for in nine seconds")
                    assertEquals("a beep every $every s${if (twice) ", twice" else ""}, over nine seconds", 9 / every * notes, asked)
                }
            }
        } finally {
            TimeKeeper.standingAtForTest = null
        }
    }

    /**
     * Runs the ticks' thread until nothing on it is due for three tenths of
     * a second: whatever is let go here is not counted, and the next beat
     * is the first of the count. Where that beat falls was where the one
     * laid out in the activity's own start fell, and a second note asked
     * for by it in the last moment before the count was one note too many,
     * one run in three.
     */
    private fun settleTheTicks() {
        val looper = ticksLooper() ?: return
        val shadow = Shadows.shadowOf(looper)
        repeat(8) {
            val next = shadow.nextScheduledTaskTime.toMillis()
            val now = android.os.SystemClock.uptimeMillis()
            if (next == 0L || next - now > 300L) return
            if (next > now) org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(next - now))
            shadow.idle()
        }
    }

    /**
     * The beat's thread: the newest of that name still running. Any one
     * of the name was taken before, and after other tests it could be a
     * screen's from one of them, left running, while this screen's beat
     * went unsettled and counted a note of the second before.
     */
    private fun ticksLooper() =
        (Thread.getAllStackTraces().keys.filter { it.name == "ticks" && it.isAlive }.maxByOrNull { it.id } as? android.os.HandlerThread)?.looper

    /** Only while the clock is the card on screen: not over the alarms, not over a chronograph. */
    @Test
    fun `the beep stops when the clock is not the card on screen`() {
        settled(Face.DIGITAL, beep = true)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            aFewSeconds()
            assertTrue(app.beepsWantedForTest())
            for (card in listOf(Card.ALARM, Card.STOPWATCH)) {
                app.goToForTest(card)
                aFewSeconds()
                assertFalse("the digits beep over $card", app.beepsWantedForTest())
            }
            app.goToForTest(Card.CLOCK)
            aFewSeconds()
            assertTrue("back on the clock, the beep did not come back", app.beepsWantedForTest())
        }
    }

    /** And it is the digits' sound: a dial with the switch left on from another face does not beep. */
    @Test
    fun `no other face beeps`() {
        for (face in Face.entries.filter { it != Face.DIGITAL }) {
            settled(face, beep = true)
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                aFewSeconds()
                assertFalse("$face beeps", c.get().beepsWantedForTest())
            }
        }
    }
}
