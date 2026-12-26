package com.em87.weirdclock

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * A planet thrown round with a finger, on the card the turning world keeps
 * its solar system on, and one put where it is wanted: see [Momentum].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyThrownTest : SkyStage() {

    private val dayMs = 86_400_000.0

    /** [body] taken hold of and carried round, so many degrees in each of [frames] frames, and lifted; where it was then. The card comes in on the year, with the Earth on the rim: for whoever goes round further out it is pinched out to the whole of it. */
    private fun ClockView.carry(body: Orrery.Body, degrees: Double, frames: Int = 14, lift: Int = MotionEvent.ACTION_UP): Long {
        if (body.ordinal > Orrery.Body.EARTH.ordinal && body != Orrery.Body.MOON) zoomOrrery(0.01f)
        val way = (0..frames).map { onFrom(body, it * degrees) }
        touch(MotionEvent.ACTION_DOWN, way[0])
        assertEquals(body, orreryGrabbedForTest())
        for (spot in way.drop(1)) {
            idle(16, this)
            touch(MotionEvent.ACTION_MOVE, spot)
        }
        val there = orreryMs()
        touch(lift, way.last())
        return there
    }

    private fun turned(sky: ClockView, from: Long, body: Orrery.Body) = (sky.orreryMs() - from) / dayMs / Orrery.periodDays(body)

    @Test
    fun `a planet thrown goes on round, singing, and comes to rest`() = onTheSky { sky, choir, _ ->
        // Twelve degrees a frame is two turns a second.
        val left = sky.carry(Orrery.Body.EARTH, 12.0)
        assertEquals("the finger is not on it any more", null, sky.orreryGrabbedForTest())
        assertEquals("it does not go on", Orrery.Body.EARTH, sky.thrownForTest())
        choir.parts.clear()
        idle(100, sky)
        val soon = turned(sky, left, Orrery.Body.EARTH)
        assertTrue("it leaves at $soon turns in a tenth of a second", soon in 0.15..0.21)
        assertTrue("it is not heard, or not in front", choir.parts.isNotEmpty() && choir.parts.all { it.open[KeplerVoices.EARTH] > 2 * it.open[KeplerVoices.VENUS] })
        assertTrue(sky.isAnimatingForTest())
        var last = sky.orreryMs()
        var frames = 0
        while (sky.thrownForTest() != null && frames < 400) {
            idle(16, sky)
            assertTrue("it went back", sky.orreryMs() >= last)
            last = sky.orreryMs()
            frames++
        }
        val went = turned(sky, left, Orrery.Body.EARTH)
        println("MEASURE the Earth thrown at two turns a second: %.2f turns more, in %.1f s".format(went, frames * 0.016 + 0.1))
        assertTrue("$went turns", went in 1.0..2.5)
        // Mercury, last of all, is singing before it stands.
        val tail = choir.parts.takeLast(20)
        assertTrue("it hums to the end", tail.all { it.open[KeplerVoices.MERCURY] > 0.45f })
        idle(48, sky)
        assertEquals("rest ${SkyChoir.LET_GO_MS}", choir.told.last())
        assertTrue("another is in front as it leaves off", choir.parts.last().open[KeplerVoices.EARTH] > 1.5f)
        // It is as loud as it goes round: at a turn in three seconds and more, all of it, and from there it dies away as the Earth slows.
        val loud = choir.parts.map { it.loud }
        println("MEASURE and heard of it: " + loud.chunked(30).joinToString { "%.2f".format(it.average()) })
        assertTrue(choir.parts.all { it.hand })
        assertEquals(loud.max(), loud.first(), 0.01f)
        assertTrue("louder as it slows", loud.zipWithNext().all { (a, b) -> b <= a + 0.02f })
        assertTrue("it stops short: ${loud.takeLast(4)}", loud[loud.size - 4] < 0.3f)
        assertEquals(0f, loud.last(), 0f)
        val stands = sky.orreryMs()
        idle(3_000, sky)
        assertEquals("it creeps", stands, sky.orreryMs())
        assertFalse("frames are asked for that nothing needs", sky.isAnimatingForTest())
    }

    /** To the day: where the finger left it. */
    @Test
    fun `a planet put somewhere stays there`() = onTheSky { sky, _, _ ->
        for (body in listOf(Orrery.Body.MERCURY, Orrery.Body.EARTH, Orrery.Body.JUPITER, Orrery.Body.NEPTUNE)) {
            if (body == Orrery.Body.JUPITER) sky.zoomOrrery(0.01f)
            // Seventy dp a second, whichever ring it is.
            val ring = OrreryDial.ringRadius(body, sky.dialRadiusForTest(), sky.orreryZoomForTest()) / context.resources.displayMetrics.density
            val there = sky.carry(body, Math.toDegrees(70.0 / ring) * 0.016)
            assertNull("$body, put down with care, goes on", sky.thrownForTest())
            assertFalse(sky.orreryTravellingForTest())
            idle(1_500, sky)
            assertEquals("$body", there, sky.orreryMs())
        }
        // Fast, and then held where it was wanted.
        val fast = sky.carry(Orrery.Body.EARTH, 12.0, lift = MotionEvent.ACTION_MOVE)
        idle(120, sky)
        sky.touch(MotionEvent.ACTION_UP, sky.placeOf(Orrery.Body.EARTH))
        idle(1_000, sky)
        assertEquals(fast, sky.orreryMs())
    }

    @Test
    fun `it goes back as well as on, and is thrown again from where it is caught`() = onTheSky { sky, _, _ ->
        val left = sky.carry(Orrery.Body.MARS, -10.0)
        idle(400, sky)
        assertTrue(sky.orreryMs() < left)
        val caught = sky.orreryMs()
        // Taken hold of as it goes: it stands under the finger.
        sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.MARS))
        assertEquals(Orrery.Body.MARS, sky.orreryGrabbedForTest())
        assertNull(sky.thrownForTest())
        idle(300, sky)
        assertEquals(caught, sky.orreryMs())
        sky.touch(MotionEvent.ACTION_UP, sky.placeOf(Orrery.Body.MARS))
        idle(300, sky)
        assertEquals("let go of without a push it went on", caught, sky.orreryMs())
    }

    /** A hand on the sky stops it, and asks nothing else of it: not the next line of planets, nor today. */
    @Test
    fun `a touch anywhere stops it, and does no more`() = onTheSky { sky, _, _ ->
        val empty = sky.width / 2f + sky.dialRadiusForTest() * 0.30f to sky.height / 2f - sky.dialRadiusForTest() * 0.02f
        val sun = sky.width / 2f to sky.height / 2f
        for ((where, held) in listOf(empty to 1_200L, sun to 1_200L, sun to 60L, empty to 60L)) {
            sky.carry(Orrery.Body.JUPITER, 14.0)
            idle(300, sky)
            assertEquals(Orrery.Body.JUPITER, sky.thrownForTest())
            // Where nobody is standing just then.
            val at = sky.orreryMs()
            sky.touch(MotionEvent.ACTION_DOWN, where)
            if (sky.orreryGrabbedForTest() == null) {
                idle(held, sky)
                assertEquals("held $held ms at $where", at, sky.orreryMs())
            }
            sky.touch(MotionEvent.ACTION_UP, where)
            idle(1_000, sky)
            assertEquals("lifted after $held ms at $where", at, sky.orreryMs())
        }
        // And the next touch asks what it always did: the Sun is the way back to today.
        sky.touch(MotionEvent.ACTION_DOWN, sun)
        idle(48, sky)
        sky.touch(MotionEvent.ACTION_UP, sun)
        idle(3_000, sky)
        assertEquals(now, sky.orreryMs())
    }

    /** The Moon goes round eighteen times in one turn of Jupiter's a second: let go of while he was in the hand, and until he stands. */
    @Test
    fun `the Moon stays out of it for as long as he goes on`() = onTheSky { sky, _, _ ->
        sky.zoomOrrery(0.01f)
        val stood = sky.orreryMoonLongitude()
        sky.touch(MotionEvent.ACTION_DOWN, sky.placeOf(Orrery.Body.JUPITER))
        assertEquals("she jumped as he was taken hold of", 0.0, Orrery.shortWay(stood, sky.orreryMoonLongitude()), 0.01)
        sky.touch(MotionEvent.ACTION_UP, sky.placeOf(Orrery.Body.JUPITER))
        idle(1_000, sky)
        val held = sky.orreryMoonLongitude()
        sky.carry(Orrery.Body.JUPITER, 14.0)
        var most = 0.0
        var frames = 0
        while (sky.thrownForTest() != null && frames++ < 400) {
            assertTrue("she is taken up with him still going", sky.orreryMoonDetached())
            most = maxOf(most, abs(Orrery.shortWay(held, sky.orreryMoonLongitude())))
            idle(16, sky)
        }
        assertTrue("$frames frames", frames > 60)
        assertEquals("she went with him", 0.0, most, 0.01)
        // And then back to her place, by the short way and not in one frame.
        assertFalse(sky.orreryMoonDetached())
        val soon = abs(Orrery.shortWay(held, sky.orreryMoonLongitude()))
        idle(1_000, sky)
        val live = Orrery.longitude(Orrery.Body.MOON, sky.orreryMs())
        assertEquals(live, sky.orreryMoonLongitude(), 1e-6)
        val whole = abs(Orrery.shortWay(held, live))
        println("MEASURE the Moon, %.1f degrees from her place when Jupiter stood, had gone %.2f of them a frame later".format(whole, soon))
        assertTrue("she jumped: $soon of $whole", soon <= whole * 0.05 + 0.01)
    }

    /** A touch the page takes away is no throw, and neither is what is left of a pinch. */
    @Test
    fun `only a finger that is lifted throws`() = onTheSky { sky, _, _ ->
        val there = sky.carry(Orrery.Body.EARTH, 12.0, lift = MotionEvent.ACTION_CANCEL)
        assertNull(sky.thrownForTest())
        idle(1_000, sky)
        assertEquals(there, sky.orreryMs())

        // Another finger comes down while the first is going round, and is lifted before it: and the one that is left goes on for a moment as fast as it was going.
        val way = (0..17).map { sky.onFrom(Orrery.Body.EARTH, it * 12.0) }
        val down = android.os.SystemClock.uptimeMillis()
        fun fingers(action: Int, vararg at: Pair<Float, Float>) {
            val who = Array(at.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
            val where = Array(at.size) { i -> MotionEvent.PointerCoords().apply { x = at[i].first; y = at[i].second; pressure = 1f; size = 1f } }
            val event = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, at.size, who, where, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            sky.dispatchTouchEvent(event)
            event.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        val still = sky.width * 0.5f to sky.height * 0.2f
        fingers(MotionEvent.ACTION_DOWN, way[0])
        assertEquals(Orrery.Body.EARTH, sky.orreryGrabbedForTest())
        for (i in 1..8) { idle(16, sky); fingers(MotionEvent.ACTION_MOVE, way[i]) }
        fingers(MotionEvent.ACTION_POINTER_DOWN or second, way[8], still)
        for (i in 9..12) { idle(16, sky); fingers(MotionEvent.ACTION_MOVE, way[i], still) }
        fingers(MotionEvent.ACTION_POINTER_UP or second, way[12], still)
        for (i in 13..17) { idle(16, sky); fingers(MotionEvent.ACTION_MOVE, way[i]) }
        fingers(MotionEvent.ACTION_UP, way[17])
        assertNull("two fingers threw it", sky.thrownForTest())
    }

    /** There is a sky from 4001 before Christ to the year 9900, and a throw ends where it does. */
    @Test
    fun `it goes no further than there is a sky`() = onTheSky { sky, _, _ ->
        // Neptune's turn is a hundred and sixty-five years: in the hand, a fifth of one; and let go of, it would be a whole one more.
        sky.windOrreryToYearForTest(9850)
        val there = sky.carry(Orrery.Body.NEPTUNE, 12.0, frames = 6)
        assertEquals(9883, SkyAge.yearOf(there))
        var frames = 0
        while (sky.thrownForTest() != null && frames++ < 400) idle(16, sky)
        println("MEASURE thrown at the end of time it stands in $frames frames")
        assertEquals("not at the end of the sky", Centuries.turnMs(Centuries.LAST_YEAR, 3_600_000), sky.orreryMs())
        assertTrue("it is held at the end of the sky for what is left of the throw: $frames frames", frames < 60)
        // And back from it, all the same.
        val left = sky.carry(Orrery.Body.NEPTUNE, -12.0, frames = 6)
        idle(1_000, sky)
        assertTrue(sky.orreryMs() < left - 20 * Centuries.YEAR_MS)
    }
}
