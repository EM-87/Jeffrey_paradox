package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A sky on its way: how [SkyWinding] goes when it goes on and on, and what
 * a planet is drawn as that goes round faster than an eye can follow — see
 * [OrreryDial.draw].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyOnTheMoveTest {

    private var clock = 5_000L
    private val winding = SkyWinding(android.view.animation.LinearInterpolator(), 1000f) { clock }

    // ------------------------------------------------------------ the winding

    @Test
    fun `it runs at the pace it is told, and stops where it is stopped`() {
        winding.nudge(700L)
        val asked = ArrayList<Pair<Long, Long>>()
        winding.run(1_000_000L) { ranMs, offsetMs -> asked += ranMs to offsetMs; if (ranMs < 50) 10.0 else 20.0 }
        assertTrue(winding.running() && winding.travelling())
        clock += 40
        assertEquals(700L + 400L, winding.windBack())
        clock += 40
        assertEquals("not told how long it had run", 1_100L + 800L, winding.windBack())
        assertEquals("not told where it was", listOf(40L to 700L, 80L to 1_100L), asked)
        assertEquals("where it is going is where it is", 1_900L, winding.targetOffsetMs())
        clock += 10
        winding.stopHere()
        assertEquals(1_900L + 200L, winding.windBack())
        clock += 400
        assertEquals("it went on after it was stopped", 2_100L, winding.windBack())
        assertTrue(!winding.running() && !winding.travelling())
    }

    /** One instant asked twice is one place, and a frame that comes late is a short step. */
    @Test
    fun `one frame is one place, and a late one no leap`() {
        winding.run(Long.MAX_VALUE / 4) { _, _ -> 100.0 }
        clock += 16
        val once = winding.windBack()
        assertEquals("the Moon and the Earth of one frame are of two instants", once, winding.windBack())
        clock += 60_000
        assertEquals("a minute away was a minute's run", once + 25_000L, winding.windBack())
    }

    /** Up to its end and no further, either way; and from past it, not carried back to it. */
    @Test
    fun `it stands at its end`() {
        winding.run(1_000L) { _, _ -> 100.0 }
        clock += 16
        assertEquals(1_000L, winding.windBack())
        winding.stopHere()
        winding.run(-500L) { _, _ -> -100.0 }
        clock += 16
        assertEquals(-500L, winding.windBack())
        winding.stopHere()
        winding.nudge(9_000L)
        winding.run(1_000L) { _, _ -> 100.0 }
        clock += 16
        assertEquals("carried back to the end from past it", 8_500L, winding.windBack())
    }

    /** Taken anywhere else it runs no more. */
    @Test
    fun `a journey, or home, ends the running`() {
        winding.run(1_000_000L) { _, _ -> 10.0 }
        clock += 16
        assertTrue(winding.glideTo(5_000L))
        assertTrue("still running on its way somewhere", !winding.running())
        clock += 1_000
        assertEquals(5_000L, winding.windBack())
        winding.run(1_000_000L) { _, _ -> 10.0 }
        clock += 16
        winding.reset()
        clock += 16
        assertEquals("closed, it ran on", 0L, winding.windBack())
    }

    /**
     * By a road of its own: where that says, frame by frame, and there when
     * it is due; told where it ends to whoever asks; stopped by a hand, and
     * left for anywhere else, for good.
     */
    @Test
    fun `it goes by the road it is given`() {
        winding.nudge(100L)
        winding.goBy(5_000L, 400L) { ranMs -> 100.0 + ranMs * 2 }
        assertTrue(winding.travelling() && !winding.running())
        assertEquals("where it is going", 5_000L, winding.targetOffsetMs())
        clock += 100
        assertEquals(300L, winding.windBack())
        assertEquals("one frame is two places", 300L, winding.windBack())
        clock += 299
        assertEquals(898L, winding.windBack())
        clock += 1
        assertEquals("not there when it is due", 5_000L, winding.windBack())
        assertTrue(!winding.travelling())
        // Stopped, it stays; and the next journey is an ordinary one.
        winding.goBy(9_000L, 400L) { ranMs -> 5_000.0 + ranMs }
        clock += 50
        winding.stopHere()
        assertEquals(5_050L, winding.windBack())
        clock += 1_000
        assertEquals(5_050L, winding.windBack())
        winding.goBy(9_000L, 400L) { ranMs -> 5_050.0 + ranMs }
        clock += 50
        winding.glideTo(6_100L)
        clock += 500
        assertEquals("still on the road it had left", 5_600L, winding.windBack())
        clock += 500
        assertEquals(6_100L, winding.windBack())
        winding.goBy(9_000L, 400L) { ranMs -> 6_100.0 + ranMs }
        clock += 16
        winding.run(1_000_000L) { _, _ -> 10.0 }
        clock += 10
        assertEquals(6_116L + 100L, winding.windBack())
        winding.stopHere()
        winding.goBy(9_000L, 60_000L) { 1.0 }
        winding.settleForTest()
        assertEquals("not settled", 9_000L, winding.windBack())
        winding.goBy(1L, 60_000L) { 1.0 }
        winding.reset()
        assertEquals(0L, winding.windBack())
    }

    // ------------------------------------------------------------ the drawing

    private val r = 460f
    private val at = AstroCalendar.msOf(2300, 3, 3)
    private val day = CivilDays.DAY_MS

    private fun sky(sweptMs: Long, atMs: Long = at): Bitmap {
        val map = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(map)
        canvas.drawColor(ClockThemes.SKY.face)
        OrreryDial.draw(canvas, 500f, 500f, r, ClockThemes.SKY, atMs, 1f, 30.0, comets = false, sweptMs = sweptMs)
        return map
    }

    private fun light(c: Int) = 0.299 * (c shr 16 and 0xFF) + 0.587 * (c shr 8 and 0xFF) + 0.114 * (c and 0xFF)

    /** How light it is on [body]'s ring, [deg] on from where the body is. */
    private fun Bitmap.on(body: Orrery.Body, deg: Double): Double {
        val a = Math.toRadians(Orrery.longitude(body, at) + deg)
        val ring = Orrery.ringFraction(body) * r
        return light(getPixel((500 + ring * Math.cos(a)).toInt(), (500 - ring * Math.sin(a)).toInt()))
    }

    /**
     * Standing, or going no further than its own width between two frames,
     * a planet is a dot. Going round and round between them it is its
     * ring, all of it as light as any of it and much less so than the dot;
     * and in between, a streak from where it is back the way it came.
     */
    @Test
    fun `what goes too fast to follow is the streak it leaves`() {
        val out = File("build/screenshots").apply { mkdirs() }
        val still = sky(0L)
        // Ten hours a frame: every planet within its own width.
        assertTrue("a planet moved a little is no longer a dot", sky(10 * 3_600_000L).sameAs(still))
        for ((name, days) in listOf("a week" to 7L, "a season" to 90L, "five years" to 1_826L)) {
            sky(days * day).let { b -> File(out, "streaks-${days}d.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            println("SHOT streaks-${days}d")
            val map = sky(days * day)
            for (body in listOf(Orrery.Body.MERCURY, Orrery.Body.EARTH, Orrery.Body.JUPITER, Orrery.Body.NEPTUNE)) {
                val went = 360.0 * days / Orrery.periodDays(body)
                val half = Math.toDegrees(OrreryDial.dotRadius(body, r).toDouble() / (Orrery.ringFraction(body) * r))
                val ground = still.on(body, 180.0)
                val dot = still.on(body, 0.0) - ground
                val here = (map.on(body, 0.0) - ground) / dot
                // It begins where the frame before it ended, half a dot on
                // from where the body was then.
                val far = (map.on(body, -Math.min(went - 2 * half, 180.0).coerceAtLeast(0.0)) - ground) / dot
                println("MEASURE $name a frame, $body goes %.1f degrees of a dot %.1f wide: %.2f of its light where it is, %.2f where it came from".format(went, 2 * half, here, far))
                if (went <= 2 * half) {
                    assertEquals("$body, $name a frame, is not a dot", 1.0, here, 0.02)
                } else {
                    val share = Math.pow(2 * half / Math.min(went, 360.0 + 2 * half), 1 / 2.2)
                    assertEquals("$body, $name a frame, is not as light as it is spread", share, here, 0.06)
                    assertEquals("$body, $name a frame, is not the same all along", here, far, 0.06)
                    if (went < 200.0) {
                        assertEquals("$body, $name a frame, is where it has yet to go", 0.0, (map.on(body, half * 3) - ground) / dot, 0.05)
                    }
                }
            }
        }
    }

    /**
     * And what is there to be looked at is left out while nothing can be:
     * the ring that breathes round a work not told of, which asks for a
     * finger; and a visitor, which goes round in less than a second and is
     * nowhere, only its way.
     */
    @Test
    fun `on the run nothing breathes, and a visitor is nowhere`() {
        fun shot(sweptMs: Long, atMs: Long, unseen: Int = 0, comets: Boolean = false): Bitmap {
            val map = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(map)
            canvas.drawColor(ClockThemes.SKY.face)
            OrreryDial.draw(
                canvas, 500f, 500f, r, ClockThemes.SKY, atMs, 1f, 30.0, comets = comets, future = true,
                unseen = unseen, restedMs = 400L, sweptMs = sweptMs
            )
            return map
        }
        val built = Future.endOfStretchMs(3)
        assertTrue("standing, nothing breathes", !shot(0L, built, unseen = 0b111).sameAs(shot(0L, built)))
        assertTrue("on the run something breathes", shot(20 * day, built, unseen = 0b111).sameAs(shot(20 * day, built)))
        // Halley's, the winter after it comes round: how much lighter the
        // sky is where it stands than with no visitors at all.
        val winter = AstroCalendar.msOf(2062, 1, 15)
        val at = OrreryDial.placeOf(Comets.Comet.HALLEY, 500f, 500f, r, winter)!!
        val x = at.x.toInt()
        val y = at.y.toInt()
        fun there(sweptMs: Long) = light(shot(sweptMs, winter, comets = true).getPixel(x, y)) - light(shot(sweptMs, winter).getPixel(x, y))
        val standing = there(0L)
        val running = there(3 * 365 * day)
        println("MEASURE Halley's in the winter of 2062: %.0f levels over the sky standing, %.0f at three years a frame".format(standing, running))
        assertTrue("it is not there when the sky stands: $standing", standing > 60)
        assertTrue("it is somewhere at three years a frame: $running", running < standing / 2)
    }

    /** Going back, the streak is ahead of it, which is where it came from. */
    @Test
    fun `back through the years the streak is the other way`() {
        val ground = sky(0L).on(Orrery.Body.EARTH, 180.0)
        val on = sky(60 * day)
        val back = sky(-60 * day)
        assertTrue(on.on(Orrery.Body.EARTH, -30.0) > ground + 20 && on.on(Orrery.Body.EARTH, 30.0) < ground + 5)
        assertTrue(back.on(Orrery.Body.EARTH, 30.0) > ground + 20 && back.on(Orrery.Body.EARTH, -30.0) < ground + 5)
    }
}
