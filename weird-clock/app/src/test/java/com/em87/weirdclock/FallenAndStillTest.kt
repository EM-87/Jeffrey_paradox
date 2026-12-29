package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * What falls off a dial, and lies still when it is down.
 *
 * Found with a film of the hands coming off: they reached the floor of the
 * case in two thirds of a second and then never lay still, three pixels a
 * frame, for as long as anybody looked, with the dial drawn sixty times a
 * second for it. Each time a piece touched the case it was given a spin at
 * random, and touching the case is what lying there is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FallenAndStillTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun dial(shape: ClockView.DialShape = ClockView.DialShape.CIRCLE, size: Int = 1000): ClockView = ClockView(context).apply {
        dialShape = shape
        showDate = true
        showMoonPhase = true
        measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        layout(0, 0, size, size)
    }

    private fun ClockView.step(ms: Long = 16L) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
        stepPhysicsForTest()
    }

    private class Lies(val x: Float, val y: Float, val angle: Float)

    private fun ClockView.lies(): List<Lies> = debrisForTest().map { Lies(it.x, it.y, it.angleDeg) }

    /** How far the end that went furthest has gone from [was]. */
    private fun ClockView.moved(was: List<Lies>): Float = debrisForTest().zip(was).maxOf { (b, w) ->
        listOf(-1f, 1f).maxOf { side ->
            fun end(x: Float, y: Float, angle: Float): Pair<Float, Float> {
                val a = Math.toRadians(angle.toDouble())
                return x + side * b.halfLen * sin(a).toFloat() to y - side * b.halfLen * cos(a).toFloat()
            }
            val (ax, ay) = end(b.x, b.y, b.angleDeg)
            val (bx, by) = end(w.x, w.y, w.angle)
            hypot(ax - bx, ay - by)
        }
    }

    /** Milliseconds until nothing on the floor of the case moves again for a second, or minus one if it goes on for more than [most]. */
    private fun ClockView.rests(most: Int = 8_000): Int {
        var still = 0
        var gone = 0
        while (gone < most) {
            val was = lies()
            step()
            gone += 16
            still = if (moved(was) < 0.05f) still + 16 else 0
            if (still >= 1000) return gone - still
        }
        return -1
    }

    /** Which way is down, this many degrees round from the bottom of the screen towards its left. */
    private fun ClockView.held(degrees: Double) {
        val a = Math.toRadians(degrees)
        val g = DialDebris.BASE_GRAVITY
        setCarrierAcceleration((-sin(a) * g).toFloat(), ((cos(a) - 1) * g).toFloat())
    }

    @Test
    fun `what has fallen comes to rest, in a case of any shape`() {
        for (shape in ClockView.DialShape.values()) for (bare in listOf(true, false)) {
            val took = (1..40).map {
                val dial = dial(shape)
                if (bare) {
                    dial.showDate = false
                    dial.showMoonPhase = false
                }
                dial.knockForTest(if (it % 2 == 0) 14f else -9f, -6f)
                assertTrue("nothing fell", dial.debrisForTest().size >= 3)
                dial.rests()
            }.sorted()
            println("MEASURE in a $shape ${if (bare) "the hands are" else "it all is"} at rest in ${took.first()}, ${took[20]} and ${took.last()} ms")
            assertTrue("in a $shape it never lies still: $took", took.first() >= 0)
            assertTrue("in a $shape it takes too long: $took", took.last() < 7_000)
        }
    }

    @Test
    fun `and then does not move again, nor has the dial drawn for it`() {
        for (shape in ClockView.DialShape.values()) {
            val dial = dial(shape)
            dial.knockForTest(8f, -9f)
            assertTrue("it falls and no frames are asked for", dial.isAnimatingForTest())
            assertTrue(dial.rests() >= 0)
            assertTrue(dial.debrisForTest().all { it.asleep })
            assertFalse("in a $shape sixty frames a second for what lies still", dial.isAnimatingForTest())
            val lay = dial.lies()
            repeat(600) { dial.step() }
            assertEquals("in a $shape it moved", 0f, dial.moved(lay), 0f)
        }
    }

    @Test
    fun `nothing leaves the case, however hard it is knocked`() {
        for (shape in ClockView.DialShape.values()) {
            var out = -1f
            repeat(12) { n ->
                val dial = dial(shape)
                dial.knockForTest(sin(n * 1.9f) * 45f, cos(n * 2.7f) * 45f)
                repeat(4) { dial.knockForTest(sin(n + it * 2.1f) * 30f, -20f) }
                repeat(240) {
                    dial.step(if (it % 7 == 0) 48L else 16L)
                    out = max(out, dial.caseForTest().outsideForTest())
                }
            }
            println("MEASURE in a $shape no piece is ever more than %.1f px over its edge".format(out))
            assertTrue("in a $shape a piece is $out px out of it", out < 12f)
        }
    }

    /** What falls has what it falls by, and no more: a heap that gains by lying there would be kept going for ever. */
    @Test
    fun `what makes them go only goes away`() {
        var most = 0.0
        for (shape in ClockView.DialShape.values()) repeat(8) { n ->
            val dial = dial(shape)
            dial.knockForTest(if (n % 2 == 0) 12f else -15f, -4f - n)
            val case = dial.caseForTest()
            var had = case.vigourForTest()
            val fell = dial.debrisForTest().sumOf { (it.halfLen * it.strokeWidth).toDouble() } * DialDebris.BASE_GRAVITY * 500
            repeat(300) {
                dial.step()
                val has = case.vigourForTest()
                most = max(most, (has - had) / fell)
                had = has
            }
        }
        println("MEASURE the most a frame has given a heap is %.4f of what it fell by".format(most))
        assertTrue("a heap gains by itself: $most", most < 0.02)
    }

    @Test
    fun `held another way it goes where down is, and lies still there`() {
        val dial = dial()
        dial.knockForTest(6f, -6f)
        assertTrue(dial.rests() >= 0)
        // A hand is never still, and nothing that lies there feels it.
        val lay = dial.lies()
        for (d in listOf(1.5, -1.5, 2.0, 0.0)) {
            dial.held(d)
            repeat(20) { dial.step() }
        }
        assertEquals("it stirs in a hand that only holds it", 0f, dial.moved(lay), 0f)
        for (d in listOf(40.0, 90.0, 180.0, 270.0, 0.0)) {
            val kicks = dial.tickerKicks
            dial.held(d)
            assertTrue("at $d nobody has the frames begin again", dial.tickerKicks > kicks)
            assertTrue("at $d nothing asks for frames", dial.isAnimatingForTest())
            val took = dial.rests()
            assertTrue("at $d it never lies still", took in 100..6000)
            val a = Math.toRadians(d)
            val down = dial.debrisForTest().filter { it.kind == DialDebris.Kind.HAND }.map { -(it.x - 500) * sin(a) + (it.y - 500) * cos(a) }
            println("MEASURE held at %.0f the hands lie %s px down from the middle after %d ms".format(d, down.map { it.toInt() }, took))
            assertTrue("at $d they are not where down is: $down", down.all { it > 150 })
        }
    }

    @Test
    fun `one that is picked up is let go of where it is, and falls again`() {
        val dial = dial()
        dial.knockForTest(6f, -6f)
        assertTrue(dial.rests() >= 0)
        val hand = dial.debrisForTest().first { it.hand == ClockView.Hand.MINUTE }
        val case = dial.caseForTest()
        case.carried = hand
        assertTrue(dial.isAnimatingForTest())
        repeat(40) {
            hand.x += (500f - hand.x) * 0.2f
            hand.y += (300f - hand.y) * 0.2f
            dial.step()
        }
        assertEquals("it does not stay in the fingers", 300f, hand.y, 2f)
        case.carried = null
        val took = dial.rests()
        println("MEASURE let go of it is at rest again in $took ms, at %.0f".format(hand.y))
        assertTrue("it never lies still again: $took", took in 300..5000)
        assertTrue("it hangs in the air at ${hand.y}", hand.y > 700f)
    }

    /** A dial shaken till its numbers come off too: a heap of sixteen, that rests, and what a frame of it costs. */
    @Test
    fun `with all its numbers down it lies still too`() {
        for (shape in ClockView.DialShape.values()) {
            val dial = dial(shape)
            var knocks = 0
            while (dial.debrisForTest().count { it.kind == DialDebris.Kind.NUMERAL } < 12 && knocks++ < 60) {
                dial.knockForTest(if (knocks % 2 == 0) 14f else -9f, -8f)
                repeat(6) { dial.step() }
            }
            val pieces = dial.debrisForTest().size
            var worst = 0L
            var all = 0L
            repeat(60) {
                val t = System.nanoTime()
                dial.step()
                val took = System.nanoTime() - t
                worst = max(worst, took)
                all += took
            }
            val took = dial.rests(15_000)
            println("MEASURE in a $shape $pieces pieces rest in $took ms; a frame of them takes %.2f ms, %.2f at the most".format(all / 60e6, worst / 1e6))
            assertTrue("in a $shape $pieces pieces never lie still", took >= 0)
        }
    }

    /** How long it takes the hands to be down, from the knock: for a film of it. And to look at. */
    @Test
    fun `how long the hands take to fall`() {
        val down = ArrayList<Int>()
        val still = ArrayList<Int>()
        repeat(200) {
            val dial = dial()
            dial.showDate = false
            dial.showMoonPhase = false
            dial.knockHandsOff()
            var ms = 0
            var floor = -1
            while (floor < 0 && ms < 3000) {
                dial.step()
                ms += 16
                if (dial.debrisForTest().all { it.y > 700f }) floor = ms
            }
            down.add(floor)
            still.add(ms + dial.rests())
        }
        down.sort()
        still.sort()
        println("MEASURE all the hands down in ${down[2]}..${down[100]}..${down[197]} ms, and still in ${still[2]}..${still[100]}..${still[197]} ms")
        File("build/screenshots").mkdirs()
        for (shape in ClockView.DialShape.values()) {
            val dial = dial(shape, 420)
            val sheet = Bitmap.createBitmap(420 * 7, 420, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(0xFFF2EEE4.toInt())
            dial.knockForTest(10f, -8f)
            var ms = 0
            for ((n, at) in listOf(0, 160, 320, 480, 720, 1200, 6000).withIndex()) {
                while (ms < at) {
                    dial.step()
                    ms += 16
                }
                canvas.save()
                canvas.translate(420f * n, 0f)
                dial.draw(canvas)
                canvas.restore()
            }
            File("build/screenshots", "fallen-$shape.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
