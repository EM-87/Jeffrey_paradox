package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The herdsman's horn the sundial marks its hours with.
 *
 * Asked for from a phone: on the sundial there ought to be a horn where
 * there are bells — the sort a herdsman blows, made of a cow's horn — as
 * nearer what an hour sounded like when a shadow was what told it.
 *
 * Two things, then. That the sundial blows a horn unless it is told to do
 * something else, while every other face goes on striking as it did. And
 * that what it blows is a horn, which nobody here can listen to: so it is
 * measured, for the things that make a blown note different from a struck
 * one. A bell is loudest in its first instant and dies from there. A horn
 * comes up, is held, and is let go; its pitch is found from underneath;
 * and it is brighter in the middle of a blast than at either end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HornTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val player = ChimePlayer()
    private val rate = 44_100.0

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    // ------------------------------------------------------------ the count

    @Test
    fun `it blows once for every hour, twelve at noon and at midnight`() {
        for (hour in 0..23) {
            val peal = Bells.peal(Prefs.BELL_STYLE_HORN, hour, 0, Bells.MARKS_HOUR)!!
            assertEquals("the voice at $hour", Bells.Voice.HORN, peal.voice)
            assertEquals("blasts at $hour", if (hour % 12 == 0) 12 else hour % 12, peal.count)
            assertEquals("the note at $hour", ChimePlayer.HORN_HZ, peal.frequency, 0.001)
        }
    }

    @Test
    fun `half past is one blast on its upper note, and a quarter says which quarter`() {
        assertEquals(null, Bells.peal(Prefs.BELL_STYLE_HORN, 9, 30, Bells.MARKS_HOUR))
        val half = Bells.peal(Prefs.BELL_STYLE_HORN, 9, 30, Bells.MARKS_HALF)!!
        assertEquals(Bells.Voice.HORN, half.voice)
        assertEquals(1, half.count)
        // A fifth above: half past nine is not one o'clock.
        assertEquals(ChimePlayer.HORN_HZ * 1.5, half.frequency, 0.001)
        for (quarter in 1..3) {
            val peal = Bells.peal(Prefs.BELL_STYLE_HORN, 9, quarter * 15, Bells.MARKS_QUARTERS)!!
            assertEquals("the voice at quarter $quarter", Bells.Voice.HORN, peal.voice)
            assertEquals("blasts at quarter $quarter", quarter, peal.count)
            assertEquals(ChimePlayer.HORN_HZ * 1.5, peal.frequency, 0.001)
            val hour = Bells.peal(Prefs.BELL_STYLE_HORN, 9, 0, Bells.MARKS_QUARTERS)!!
            assertTrue("a quarter's blast is as long as an hour's", peal.ringSeconds < hour.ringSeconds * 0.6)
        }
    }

    @Test
    fun `the peal is as long as the alarm is told it will be`() {
        for (peal in listOf(
            Bells.peal(Prefs.BELL_STYLE_HORN, 12, 0, Bells.MARKS_HOUR)!!,
            Bells.peal(Prefs.BELL_STYLE_HORN, 1, 0, Bells.MARKS_HOUR)!!,
            Bells.peal(Prefs.BELL_STYLE_HORN, 4, 30, Bells.MARKS_HALF)!!,
            Bells.peal(Prefs.BELL_STYLE_HORN, 4, 45, Bells.MARKS_QUARTERS)!!,
            Bells.sample(Prefs.BELL_STYLE_HORN)
        )) {
            val buffer = player.buffer(peal)
            assertEquals("seconds of $peal", buffer.size / rate, Bells.pealSeconds(peal), 0.001)
        }
        val noon = Bells.pealSeconds(Bells.peal(Prefs.BELL_STYLE_HORN, 12, 0, Bells.MARKS_HOUR)!!)
        val struck = Bells.pealSeconds(Bells.peal(Prefs.BELL_STYLE_COUNT, 12, 0, Bells.MARKS_HOUR)!!)
        println("MEASURE noon on the horn takes %.1f s, on the bell %.1f s".format(noon, struck))
        assertTrue("noon on the horn takes $noon s, longer than the bell's $struck", noon < struck)
    }

    // ------------------------------------------------------------ the sound

    /** How loud each stretch of [hop] seconds of a buffer is. */
    private fun loudness(b: FloatArray, hop: Double = 0.010): DoubleArray {
        val step = (hop * rate).toInt()
        return DoubleArray(b.size / step) { k ->
            var sum = 0.0
            for (i in k * step until (k + 1) * step) sum += b[i] * b[i]
            sqrt(sum / step)
        }
    }

    /** How much of the stretch of [b] from [from] for [seconds] is at [hz]. */
    private fun heightAt(b: FloatArray, hz: Double, from: Double, seconds: Double): Double {
        val start = (from * rate).toInt()
        val n = (seconds * rate).toInt()
        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            // Under a window, so that a stretch cut out of the middle of
            // a note does not ring at every pitch from its two ends.
            val shaped = b[start + i] * (0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / n))
            val a = 2.0 * Math.PI * hz * i / rate
            re += shaped * Math.cos(a)
            im += shaped * Math.sin(a)
        }
        return 2.0 * Math.hypot(re, im) / n
    }

    /** The pitch nearest [about] that a stretch of the buffer is at. */
    private fun pitch(b: FloatArray, about: Double, from: Double, seconds: Double): Double {
        var best = about
        var most = 0.0
        var hz = about * 0.90
        while (hz <= about * 1.10) {
            val h = heightAt(b, hz, from, seconds)
            if (h > most) {
                most = h
                best = hz
            }
            hz += about * 0.0025
        }
        return best
    }

    @Test
    fun `a blast comes up, is held and is let go - it is not struck`() {
        val one = player.hornBuffer(1, ChimePlayer.HORN_HZ, 0.62, 0.95)
        val loud = loudness(one)
        val most = loud.max()
        val at = loud.indexOfFirst { it >= most * 0.98 } * 0.010
        val seconds = 0.62 * Bells.HORN_LAST
        // A bell is loudest as it is hit. This is nowhere near its
        // loudest for the first few hundredths of a second.
        assertTrue("it is loudest ${at * 1000} ms in: it is struck", at >= 0.05)
        assertTrue("it starts at ${loud[0] / most} of its loudest", loud[0] < most * 0.15)
        val held = loud.count { it >= most * 0.8 } * 0.010
        assertTrue("it is at its height for $held s of $seconds", held > seconds * 0.6)
        // And it is over when it is over: nothing rings on.
        val after = loud.drop(((seconds + 0.02) / 0.010).toInt())
        assertTrue("it rings on after it is let go: ${after.maxOrNull()}", (after.maxOrNull() ?: 0.0) < most * 0.02)
        assertTrue("it ends with a step: ${one.last()}", abs(one.last()) < 0.001f)
        assertTrue("it starts with a step: ${one.first()}", abs(one.first()) < 0.001f)

        // Against a bell of the same pitch, to say the same thing by
        // comparison: where its loudest moment is.
        val bell = loudness(player.bellBuffer(1, false, ChimePlayer.HORN_HZ, 1.0, 1.0))
        val bellAt = bell.indexOfFirst { it >= bell.max() * 0.98 } * 0.010
        println("MEASURE loudest %.0f ms into a blast of the horn, %.0f ms into a strike of a bell; the blast is held %.2f s of %.2f".format(at * 1000, bellAt * 1000, held, seconds))
        assertTrue("a bell is loudest $bellAt s in", bellAt <= 0.02)
    }

    @Test
    fun `it is at its note, found from underneath and lost downwards`() {
        val one = player.hornBuffer(1, ChimePlayer.HORN_HZ, 1.0, 1.0)
        val seconds = 1.0 * Bells.HORN_LAST
        val middle = pitch(one, 349.23, seconds / 2 - 0.15, 0.30)
        assertEquals("the note in the middle of a blast: the F above middle C", 349.23, middle, 2.0)
        val opening = pitch(one, 349.23, 0.0, 0.05)
        val closing = pitch(one, 349.23, seconds - 0.06, 0.06)
        println("MEASURE the horn's note: %.1f Hz as it starts, %.1f in the middle, %.1f as it ends".format(opening, middle, closing))
        assertTrue("it starts on its note ($opening Hz) and not under it", opening < middle * 0.985)
        assertTrue("it ends on its note ($closing Hz) and does not sag", closing < middle * 0.995)
        // The half hour's is a fifth up, and really is.
        val upper = player.hornBuffer(1, ChimePlayer.HORN_HZ * Bells.HORN_UPPER, 0.42, 1.0)
        assertEquals("the upper note", 523.8, pitch(upper, 523.8, 0.2, 0.3), 3.0)
    }

    @Test
    fun `it is a horn's note and not a whistle's - and brighter in the middle than at the ends`() {
        val one = player.hornBuffer(1, ChimePlayer.HORN_HZ, 1.0, 1.0)
        val seconds = 1.0 * Bells.HORN_LAST
        fun partial(k: Int, from: Double, len: Double) = heightAt(one, pitch(one, 349.23, from, len) * k, from, len)
        val mid = seconds / 2 - 0.15
        val first = partial(1, mid, 0.30)
        val second = partial(2, mid, 0.30)
        val third = partial(3, mid, 0.30)
        val sixth = partial(6, mid, 0.30)
        println("MEASURE the horn's partials in the middle of a blast, against its first: second %.2f, third %.2f, sixth %.2f".format(second / first, third / first, sixth / first))
        // More than one partial, or it is a flute; and the first the
        // strongest, or it is a trumpet.
        assertTrue("its second partial is ${second / first} of its first: a whistle", second > first * 0.35)
        assertTrue("its third partial is ${third / first} of its first", third > first * 0.2)
        assertTrue("its second partial is louder than its first: brass", second < first)
        assertTrue("its sixth partial is ${sixth / first} of its first: a buzz", sixth < first * 0.2)
        // The upper partials come up after the note has: a twentieth of
        // a second in, the third is a smaller share of the first than it
        // is once the blast is full.
        val earlyFirst = partial(1, 0.012, 0.04)
        val earlyThird = partial(3, 0.012, 0.04)
        println("MEASURE the third partial against the first: %.3f as the blast comes up, %.3f in the middle".format(earlyThird / earlyFirst, third / first))
        assertTrue(
            "it is as bright coming up (${earlyThird / earlyFirst}) as it is full (${third / first})",
            earlyThird / earlyFirst < third / first * 0.6
        )
    }

    @Test
    fun `the last blast of a count is the long one, and the same peal is the same twice`() {
        val three = player.hornBuffer(3, ChimePlayer.HORN_HZ, 0.62, 0.95)
        val loud = loudness(three)
        val most = loud.max()
        // The stretches of sound, and of quiet between them.
        val blasts = ArrayList<Double>()
        var run = 0
        for (l in loud) {
            if (l > most * 0.1) run++ else if (run > 0) {
                blasts += run * 0.010
                run = 0
            }
        }
        if (run > 0) blasts += run * 0.010
        println("MEASURE three o'clock on the horn: blasts of ${blasts.map { "%.2f".format(it) }} s")
        assertEquals("blasts at three o'clock", 3, blasts.size)
        assertEquals("the first two are the same length", blasts[0], blasts[1], 0.021)
        assertTrue("the last (${blasts[2]} s) is not the long one", blasts[2] > blasts[0] * 1.4)
        // Every breath is a little different from the one before…
        val first = three.copyOfRange(0, (0.5 * rate).toInt())
        val second = three.copyOfRange((0.95 * rate).toInt(), (1.45 * rate).toInt())
        assertFalse("two blasts are the same samples", first.contentEquals(second))
        // …and the peal is the same peal every time it is made.
        assertTrue("the same peal came out differently twice", three.contentEquals(player.hornBuffer(3, ChimePlayer.HORN_HZ, 0.62, 0.95)))
    }

    @Test
    fun `it is no louder than the bells it stands in for`() {
        fun rms(b: FloatArray): Double {
            val sounding = b.filter { abs(it) > 0.005f }
            return sqrt(sounding.sumOf { (it * it).toDouble() } / sounding.size)
        }
        val horn = player.buffer(Bells.peal(Prefs.BELL_STYLE_HORN, 12, 0, Bells.MARKS_HOUR)!!)
        val bells = player.buffer(Bells.peal(Prefs.BELL_STYLE_COUNT, 12, 0, Bells.MARKS_HOUR)!!)
        val ratio = rms(horn) / rms(bells)
        println("MEASURE the horn at noon: peak %.2f, %.2f times as loud as the bells while it sounds".format(horn.maxOf { abs(it) }, ratio))
        assertTrue("the horn peaks at ${horn.maxOf { abs(it) }}", horn.maxOf { abs(it) } <= 0.6f)
        assertTrue("the horn is $ratio times as loud as the bells", ratio in 0.5..1.6)
        val out = File("build/sounds").apply { mkdirs() }
        player.writeWav(File(out, "horn-three.wav"), player.toPcm(player.hornBuffer(3, ChimePlayer.HORN_HZ, 0.62, 0.95)))
        player.writeWav(File(out, "horn-half.wav"), player.toPcm(player.buffer(Bells.peal(Prefs.BELL_STYLE_HORN, 3, 30, Bells.MARKS_HALF)!!)))
        player.writeWav(File(out, "horn-quarters.wav"), player.toPcm(player.buffer(Bells.peal(Prefs.BELL_STYLE_HORN, 3, 45, Bells.MARKS_QUARTERS)!!)))
    }

    // ------------------------------------------------------- whose it is

    @Test
    fun `the sundial blows a horn unless told otherwise, and the other faces strike as they did`() {
        for (face in Face.entries) {
            prefs.edit().clear().putString(Prefs.FACE, face.key).commit()
            val expected = if (face == Face.SUNDIAL) Prefs.BELL_STYLE_HORN else Prefs.BELL_STYLE_COUNT
            assertEquals("what $face strikes its hours on, never having been asked", expected, Prefs.bellStyle(prefs))
        }
        // What was chosen for the others is theirs, and is not the
        // sundial's; and the other way about.
        prefs.edit().clear()
            .putString(Prefs.BELL_STYLE, Prefs.BELL_STYLE_SHIPS)
            .putString(Prefs.BELL_STYLE_SUNDIAL, Prefs.BELL_STYLE_SINGLE)
            .commit()
        for (face in Face.entries) {
            val expected = if (face == Face.SUNDIAL) Prefs.BELL_STYLE_SINGLE else Prefs.BELL_STYLE_SHIPS
            assertEquals("what $face strikes", expected, Prefs.bellStyle(prefs, face))
        }
        prefs.edit().clear().putString(Prefs.BELL_STYLE, Prefs.BELL_STYLE_BEEP).commit()
        assertEquals("the sundial took the dial's bell", Prefs.BELL_STYLE_HORN, Prefs.bellStyle(prefs, Face.SUNDIAL))
    }

    @Test
    fun `each face has the one row, and the horn is on both lists`() {
        for (face in Face.entries) {
            assertEquals("the sundial's own row on $face", face == Face.SUNDIAL, FaceOptions.shows(face, Prefs.BELL_STYLE_SUNDIAL))
            assertEquals("the others' row on $face", face != Face.SUNDIAL, FaceOptions.shows(face, Prefs.BELL_STYLE))
        }
        val values = context.resources.getStringArray(R.array.bell_style_values)
        val entries = context.resources.getStringArray(R.array.bell_style_entries)
        assertEquals("names and values of the kinds of bell", values.size, entries.size)
        assertTrue("the horn cannot be chosen", Prefs.BELL_STYLE_HORN in values)
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.SUNDIAL.key).commit()
        Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            val advanced = SettingsActivity.AdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, advanced).commitNow()
            val own = advanced.findPreference<androidx.preference.ListPreference>(Prefs.BELL_STYLE_SUNDIAL)
            assertTrue("the sundial has no row for what it sounds its hours on", own != null && own.isVisible)
            assertEquals("what the row says before it is touched", Prefs.BELL_STYLE_HORN, own!!.value)
            val others = advanced.findPreference<androidx.preference.ListPreference>(Prefs.BELL_STYLE)
            assertTrue("the sundial shows the other faces' row as well", others == null || !others.isVisible)
        }
    }

    @Test
    fun `the app blows the horn on the sundial and strikes on the dial`() {
        for (face in listOf(Face.SUNDIAL, Face.ANALOG)) {
            prefs.edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
                .putBoolean(Prefs.BELLS, true)
                .putString(Prefs.FACE, face.key).commit()
            AlarmStore.forget()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                app.chimeAt(15, 0)
                val expected = if (face == Face.SUNDIAL) Bells.Voice.HORN else Bells.Voice.BELL
                assertEquals("what $face struck three o'clock on", expected, app.lastPeal?.voice)
                assertEquals("how many", 3, app.lastPeal?.count)
            }
        }
    }

    @Test
    fun `with the app closed the bells are the face's too`() {
        prefs.edit().clear().putString(Prefs.FACE, Face.SUNDIAL.key)
            .putString(Prefs.BELL_STYLE, Prefs.BELL_STYLE_SHIPS).commit()
        // A ship's bell wakes for half past whatever the marks say, and
        // the sundial is not striking a ship's bell: the dial is.
        assertEquals(Prefs.BELL_STYLE_HORN, Prefs.bellStyle(prefs))
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).commit()
        assertEquals(Prefs.BELL_STYLE_SHIPS, Prefs.bellStyle(prefs))
    }
}
