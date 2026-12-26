package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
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

/**
 * The twenty times the six planets that Kepler knew are in one chord, on
 * the app's own sky: how a finger gets to them, and what is seen there. The
 * road by itself is [SkySongTest]'s.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyChordsTest : SkyStage() {

    /**
     * A finger held on the Sun: to the next time all six are in one chord,
     * and lifting it does not stop them; the rings light one after another
     * as they come into tune, the Sun last; it says which under the date,
     * and is held. And after the last of the twenty, the first the sky shows.
     */
    @Test
    fun `a finger held on the Sun goes to the next chord of the six`() = onTheSky { sky, choir, _ ->
        sky.pressTheSun()
        assertTrue("lifting the finger stopped it", sky.orreryTravellingForTest())
        val target = AstroCalendar.dateAt(sky.orreryTargetForTest(), 7_200_000)
        assertEquals(listOf(2075, 9, 12), listOf(target.year, target.month, target.day))
        val lit = ArrayList<Int>()
        var ms = 0L
        while (sky.orreryTravellingForTest() && ms < 20_000) {
            idle(16, sky)
            ms += 16
            lit += sky.ringLightForTest().take(6).count { it > 0.5f }
            if (ms == 9_008L) {
                // By a road that slows for them to be heard coming, and not in one leap.
                val off = kotlin.math.abs(SkySong.dayOf(sky.orreryMsForTest()) - SkySong.dayOf(sky.orreryTargetForTest()))
                assertTrue("five seconds before, $off days from it", off in 1.0..20.0)
                shoot(sky, "sky-chord-nearly")
            }
        }
        assertTrue("it has leapt there, in $ms ms", ms in 12_000..15_000)
        assertEquals("sing", choir.told.last { it != "rest ${SkyChoir.CHORD_MS}" })
        idle(1_000, sky)
        assertEquals("rest ${SkyChoir.CHORD_MS}", choir.told.last())
        assertEquals("not every ring is lit, or not the Sun", List(7) { 1f }, sky.ringLightForTest().toList())
        assertEquals("All six planets in one chord: E\u00A0minor", sky.orreryCaption())
        assertNull("told twice", sky.markBubbleForTest())
        println("MEASURE to the chord in %.1f s; rings lit, by quarters of a second: %s".format(ms / 1000.0, lit.chunked(15).joinToString(" ") { "${it.last()}" }))
        shoot(sky, "sky-chord")
        // It stands there lit, and asks for no more frames than a clock does.
        idle(12_000)
        idle(64, sky)
        assertTrue(sky.ringLightForTest().all { it == 1f })
        assertFalse(sky.isAnimatingForTest())
        // On and on, and round.
        val years = ArrayList<Int>()
        for (k in 0 until 3) {
            sky.pressTheSun()
            idle(ChordRoad.LASTS_MS - 200)
            idle(300, sky)
            years += AstroCalendar.dateAt(sky.orreryMsForTest(), 0).year
        }
        // Counted as astronomers do, with a year nought: 2466 BC.
        assertEquals(listOf(2491, 2986, -2465), years)
        assertEquals("under the signs there is no room to say it", "All six planets in one chord: C\u00A0major", sky.markBubbleForTest())
        shoot(sky, "sky-chord-uruk")
    }

    /**
     * All nineteen that the sky can show, one after another and round to the
     * first: each of them told once and in the words of its time — under the
     * date where there is room for it, over the sky where the date is in
     * signs and what is under it says what the signs do — and none of them
     * under the date of the day before or the day after.
     */
    @Test
    fun `each chord is told of once`() = onTheSky { sky, _, _ ->
        val said = LinkedHashMap<Int, String>()
        val seen = HashSet<KeplerVoices.Chord>()
        for (k in 0 until 19) {
            assertTrue(sky.goToNextChord())
            idle(48, sky)
            sky.settleOrreryForTest()
            idle(48, sky)
            val chord = KeplerVoices.chordOn(SkySong.dayOf(sky.orreryMsForTest()))!!
            assertTrue("back at one it had been to", seen.add(chord))
            val key = OrreryDial.chordName(context.resources, chord)
            val latin = OrreryDial.chordName(context.resources, chord, latin = true)
            val under = sky.captionsForTest().first.takeIf { it == key || it == latin }
            val over = sky.markBubbleForTest()
            val year = AstroCalendar.dateAt(sky.orreryMsForTest(), 0).year
            assertTrue("$year: under the date $under, over the sky $over", (under == null) != (over == null))
            assertTrue("$year: $over", over == null || over == key)
            said[year] = under ?: "($over)"
            sky.nudgeOrreryForTest(86_400_000L)
            assertTrue("the day after says it too", sky.captionsForTest().first.let { it != key && it != latin })
            sky.nudgeOrreryForTest(-2 * 86_400_000L)
            assertTrue("the day before says it too", sky.captionsForTest().first.let { it != key && it != latin })
            sky.nudgeOrreryForTest(86_400_000L)
            idle(9_000)
        }
        println("MEASURE the nineteen, over the sky in brackets: " + said.entries.joinToString("; ") { "${it.key} ${it.value}" })
        assertEquals("not the first again", 2075, sky.apply { goToNextChord() }.let { AstroCalendar.dateAt(it.orreryTargetForTest(), 0).year })
    }

    /** Nobody has to press the Sun for one: a planet carried to the day comes into it under the finger, which feels it and can stop. */
    @Test
    fun `a planet carried to the day finds the chord`() = onTheSky { sky, choir, _ ->
        val chord = KeplerVoices.CHORDS.first { it.day > SkySong.dayOf(now) }
        sky.nudgeOrreryForTest(SkySong.msOf(chord.day) - now - 2 * 86_400_000L)
        idle(32, sky)
        sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.MERCURY))
        assertEquals(Orrery.Body.MERCURY, sky.orreryGrabbedForTest())
        idle(48, sky)
        assertTrue("nothing is in tune two days before", sky.ringLightForTest().any { it > 0f })
        assertEquals("two days before is the day", 0f, sky.ringLightForTest()[6], 0f)
        var frames = 0
        while (sky.ringLightForTest()[6] == 0f && frames < 400) {
            // Something else to have been felt last, whatever a finger as slow as this one has had of its own.
            sky.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            sky.touch(MotionEvent.ACTION_MOVE, sky.onFrom(Orrery.Body.MERCURY, 0.1))
            idle(16, sky)
            frames++
        }
        val off = SkySong.dayOf(sky.orreryMsForTest()) - chord.day
        val round = Math.hypot((sky.placeOf(Orrery.Body.MERCURY).first - sky.width / 2f).toDouble(), (sky.placeOf(Orrery.Body.MERCURY).second - sky.height / 2f).toDouble())
        println("MEASURE Mercury carried two days in $frames frames came into the chord %.2f days from the best of it; a day of it is %.1f px under the finger".format(off, round * Math.toRadians(360 / 87.97)))
        assertTrue("$off days from it", kotlin.math.abs(off) < 0.32)
        assertEquals("not felt", HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(sky).lastHapticFeedbackPerformed())
        // Held there, still: it is all lit, and said, with the finger on it.
        idle(1_200, sky)
        assertEquals(List(7) { 1f }, sky.ringLightForTest().toList())
        assertEquals("All six planets in one chord: E\u00A0minor", sky.orreryCaption())
        shoot(sky, "sky-chord-by-hand")
        sky.touch(MotionEvent.ACTION_UP, sky.placeOf(Orrery.Body.MERCURY))
        idle(1_000, sky, every = 48)
        assertEquals("let go of, it goes out", List(7) { 1f }, sky.ringLightForTest().toList())
        // And heard, under the finger though it did not move, and let go of as if the sky had been sent there.
        assertTrue("a chord held is not heard", choir.parts[choir.parts.size - 2].let { it.hand && it.loud > 0.6f })
        assertTrue(choir.parts.last().let { !it.hand && it.loud == 1f })
        assertEquals("rest ${SkyChoir.CHORD_MS}", choir.told.last())
    }

    /** On a phone on its side there is no date under the sky, and it is told over it; and the world beside goes there with it. */
    @Test
    @Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun `on its side it is told over the sky`() {
        prefs.edit().putBoolean(Prefs.NEW_YEAR, false).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            idle(500)
            app.applyExhibitForTest()
            idle(500)
            val screen = app.findViewById<View>(android.R.id.content)
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, screen.width, screen.height)
            assertTrue(app.exhibitForTest())
            val sky = app.deskSkyForTest()!!
            assertTrue("nobody sings beside the world", sky.singers is SkySinger)
            val choir = Choir()
            sky.singers = choir
            sky.pressTheSun()
            assertTrue(sky.orreryTravellingForTest())
            idle(ChordRoad.LASTS_MS - 200)
            idle(1_000, sky)
            assertEquals("rest ${SkyChoir.CHORD_MS}", choir.told.last())
            assertEquals("All six planets in one chord: E\u00A0minor", sky.markBubbleForTest())
            assertEquals(List(7) { 1f }, sky.ringLightForTest().toList())
            val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
            screen.draw(Canvas(map))
            File("build/screenshots").apply { mkdirs() }.let { File(it, "sky-chord-desk.png") }.outputStream().use {
                map.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("SHOT sky-chord-desk")
            assertEquals(listOf("All six planets in one chord:", "E\u00A0minor"), sky.bubbleLinesForTest())
            // Told as it comes to it, and there for long enough to be read; and then the sky by itself.
            idle(2_500, sky, every = 80)
            assertNotNull("gone before it is read", sky.markBubbleForTest())
            idle(3_000, sky, every = 80)
            assertNull(sky.markBubbleForTest())
        }
    }

    /** Lit for as long as it stands on the chord: which is until the day has gone by, or it goes home by itself. */
    @Test
    fun `the light goes out when the chord is left`() = onTheSky { sky, choir, _ ->
        fun there() {
            sky.pressTheSun()
            idle(ChordRoad.LASTS_MS - 200)
            idle(2_000, sky, every = 48)
            assertEquals(List(7) { 1f }, sky.ringLightForTest().toList())
        }
        there()
        TimeKeeper.standingAtForTest = now + 3 * 3_600_000L
        idle(SkyChoir.CHORD_MS)
        idle(500, sky, every = 48)
        assertEquals("three hours on, the six are still in it", List(7) { 1f }, sky.ringLightForTest().toList())
        TimeKeeper.standingAtForTest = now + 30 * 3_600_000L
        idle(4_000, sky, every = 80)
        assertEquals("they have left it, and it is lit", List(7) { 0f }, sky.ringLightForTest().toList())
        TimeKeeper.standingAtForTest = now
        sky.backToNow()
        there()
        choir.forget()
        assertTrue(sky.glideOrreryHome(byItself = true))
        idle(500, sky)
        assertTrue("it goes home by itself with its light on: ${sky.ringLightForTest().toList()}", sky.ringLightForTest().all { it < 0.6f })
        idle(1_500, sky, every = 48)
        assertEquals(emptyList<String>(), choir.told)
    }

    /** It is the Sun that has to be held: anywhere else on the open sky asks what it always has, when some of them are next in line. */
    @Test
    fun `a finger held beside the Sun asks for the next alignment`() = onTheSky { sky, _, _ ->
        val r = sky.dialRadiusForTest()
        val planets = Orrery.planets.map { sky.placeOf(it) }
        // As near the Sun as is not the Sun, and as far as can be from any planet.
        val beside = (0 until 72).map { Math.toRadians(5.0 * it) }
            .map { (sky.width / 2f + 0.2f * r * Math.cos(it).toFloat()) to (sky.height / 2f + 0.2f * r * Math.sin(it).toFloat()) }
            .maxBy { at -> planets.minOf { Math.hypot((it.first - at.first).toDouble(), (it.second - at.second).toDouble()) } }
        assertFalse("that is the Sun", sky.sunAt(beside.first, beside.second))
        sky.press(beside)
        assertTrue("it asked for nothing", sky.orreryTravellingForTest())
        assertTrue("it asked for the chord", AstroCalendar.dateAt(sky.orreryTargetForTest(), 0).year < 2075)
        idle(1_700, sky)
        assertTrue("not an alignment", Orrery.aligned(sky.orreryMsForTest(), 12.0).size >= 3)
    }

    /** With nobody to sing it, or a planet on the floor, the Sun is as much of the sky as the rest of it: the next alignment. */
    @Test
    fun `without a choir a finger on the Sun is one on the open sky`() = onTheSky { sky, _, _ ->
        sky.singers = null
        sky.pressTheSun()
        idle(1_700, sky)
        assertTrue(sky.orreryMsForTest() > now)
        assertTrue("not an alignment", Orrery.aligned(sky.orreryMsForTest(), 12.0).size >= 3)
        assertTrue(AstroCalendar.dateAt(sky.orreryMsForTest(), 0).year < 2075)
        sky.singers = Choir()
        sky.knockHandsOff()
        idle(200, sky)
        assertTrue(sky.fallenPlanetsForTest().isNotEmpty())
        assertFalse("a chord of six with some of them on the floor", sky.goToNextChord())
    }
}
