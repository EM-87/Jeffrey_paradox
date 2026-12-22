package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * "Que las Flip cards del mecanismo digital hagan sonido al pasar." What
 * the cards sound like, measured, since nobody here can listen to them:
 * the plate their notes come from against the numbers every book has for
 * it, the blows against the leaf as it is drawn, and the sounds against
 * both. Each is written out as well, for somebody who can.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FlipSoundTest {

    private val rate = ChimePlayer.SAMPLE_RATE.toDouble()

    private fun at(ms: Double): Int = (ms / 1000.0 * rate).toInt()

    private fun loudest(s: FloatArray, fromMs: Double, toMs: Double): Double {
        var top = 0.0
        for (i in at(fromMs).coerceAtLeast(0) until at(toMs).coerceAtMost(s.size)) top = maxOf(top, abs(s[i].toDouble()))
        return top
    }

    /**
     * The plate is a free square one with nothing pinned, among the modes
     * alike either side of both its middles: the two lowest of those that
     * bend are, in every table of plate vibration since Leissa's, 19.60 and
     * 24.27 for a Poisson's ratio of 0.3 — the saddle and the dish — and
     * before them the plate moving up and down whole, at nothing.
     */
    @Test
    fun `the plate rings as a free square plate does`() {
        val even = IntArray(6) { 2 * it }
        val plate = FlipSound.Plate(1.0, 0.3, even, even)
        val p = plate.parameters
        println("MEASURE free square plate, doubly symmetric modes: %.4f %.4f %.4f %.4f".format(p[0], p[1], p[2], p[3]))
        assertTrue("moving whole is not still: ${p[0]}", p[0] < 0.5)
        assertEquals("the saddle", 19.596, p[1], 19.596 * 0.01)
        assertEquals("the dish", 24.270, p[2], 24.270 * 0.01)
    }

    /**
     * And the leaf: pinned at the ends of its axle, it has one way of
     * moving that bends nothing — turning on the axle, which is the flip —
     * and its notes start, for a card the time's size, in the range a desk
     * flip clock's plastic leaf has them.
     */
    @Test
    fun `the leaf turns on its axle freely and rings above it`() {
        val p = FlipSound.leaf.parameters
        val notes = FlipSound.notes
        println("MEASURE leaf parameters %s".format(p.take(6).joinToString { "%.2f".format(it) }))
        println("MEASURE leaf notes (Hz, struck, heard): %s".format(notes.joinToString { "%.0f/%.2f/%.2f".format(it.hz, it.struck, it.heard) }))
        assertTrue("turning on its axle bends it: ${p[0]}", p[0] < 0.5)
        assertTrue("its next way of moving is still: ${p[1]}", p[1] > 2.0)
        assertTrue("its lowest note is ${notes.first().hz} Hz", notes.first().hz in 250.0..1500.0)
        assertTrue("only ${notes.size} notes under the highest", notes.size >= 6)
    }

    /**
     * When the leaf strikes, as the drawing has it: down on its stop at
     * 0.64 of the flip, up and down again at the middle and the end of what
     * is left, each time slower than the last.
     */
    @Test
    fun `the blows fall when the drawn leaf lands`() {
        val blows = FlipSound.landings
        println("MEASURE blows: %s, let go at %.3f".format(blows.joinToString { "%.2f ms at %.4f".format(it.atMs, it.speed) }, FlipSound.letGo))
        assertEquals("landing, and twice more", 3, blows.size)
        val flip = DigitalClockView.FLIP_MS.toDouble()
        assertEquals("the landing", 0.64 * flip, blows[0].atMs, 0.2)
        assertEquals("up and down once", (0.64 + 0.36 / 2) * flip, blows[1].atMs, 0.2)
        assertEquals("and again", flip, blows[2].atMs, 0.2)
        assertEquals(1.0, blows[0].speed, 1e-9)
        assertTrue("the first bounce no slower than the landing", blows[1].speed < 0.3)
        assertTrue("the second no slower than the first", blows[2].speed < blows[1].speed / 2.0)
        assertTrue("the catch lets go harder than it lands", FlipSound.letGo < blows[0].speed / 4.0)
        // The catch lets go as fast as the drawn leaf starts to fall,
        // against how fast it lands: what the nudge gives it of the energy
        // it lands with.
        val step = 1e-4
        val starts = DigitalClockView.leafAngle(step) - DigitalClockView.leafAngle(0.0)
        val lands = DigitalClockView.leafAngle(0.64) - DigitalClockView.leafAngle(0.64 - step)
        println("MEASURE the drawn leaf starts at %.4f of the speed it lands at".format(starts / lands))
        assertEquals("the catch lets go as the leaf starts", starts / lands, FlipSound.letGo, 0.01)
    }

    /**
     * And so heard: the loudest moment of the time's card is its landing;
     * the catch is heard before it, softer; nothing is heard as it falls;
     * the two bounces stand out of the dying landing after it; and the end
     * is silence, for a speaker to have nothing to click on.
     */
    @Test
    fun `the card is heard when it is drawn`() {
        val s = FlipSound.samples(FlipSound.sound(0, 0))
        val lead = ChimePlayer.TICK_LEAD_SECONDS * 1000.0
        val flip = DigitalClockView.FLIP_MS.toDouble()
        val land = lead + 0.64 * flip
        val peak = loudest(s, 0.0, s.size / rate * 1000.0)
        // Where the landing is heard from: the first of it a tenth as
        // loud as the loudest, after the fall.
        val onset = (at(land - 20.0) until s.size).first { abs(s[it]) > 0.1 * peak }
        val onsetMs = onset / rate * 1000.0
        var top = 0
        for (i in s.indices) if (abs(s[i]) > abs(s[top])) top = i
        val topMs = top / rate * 1000.0
        val caught = loudest(s, lead - 3.0, lead + 5.0)
        val falling = loudest(s, lead + 150.0, land - 4.0)
        val bounce1 = lead + 0.82 * flip
        val bounce2 = lead + flip
        println(
            "MEASURE card: heard from %.2f ms, loudest %.3f at %.1f ms (landing drawn at %.1f); catch %.4f; falling %.2e; bounce %.4f over %.4f; again %.4f over %.4f; end %.2e"
                .format(
                    onsetMs, peak, topMs, land, caught, falling,
                    loudest(s, bounce1 - 3.0, bounce1 + 5.0), loudest(s, bounce1 - 25.0, bounce1 - 4.0),
                    loudest(s, bounce2 - 3.0, bounce2 + 5.0), loudest(s, bounce2 - 25.0, bounce2 - 4.0),
                    loudest(s, s.size / rate * 1000.0 - 2.0, s.size / rate * 1000.0)
                )
        )
        assertEquals("the landing is not heard when it is drawn", land, onsetMs, 2.5)
        assertTrue("the loudest is not the landing: $topMs", topMs - land in -2.5..8.0)
        assertTrue("the catch is not heard: $caught", caught > peak * 0.02)
        assertTrue("the catch is as loud as the landing: $caught", caught < peak * 0.5)
        assertTrue("the leaf is heard falling: $falling", falling < peak * 1e-4)
        assertTrue(
            "the first bounce is not heard",
            loudest(s, bounce1 - 3.0, bounce1 + 5.0) > 3.0 * loudest(s, bounce1 - 25.0, bounce1 - 4.0)
        )
        assertTrue("the first bounce is as loud as the landing", loudest(s, bounce1 - 3.0, bounce1 + 5.0) < peak * 0.5)
        assertTrue(
            "the second bounce is not heard",
            loudest(s, bounce2 - 3.0, bounce2 + 5.0) > 3.0 * loudest(s, bounce2 - 25.0, bounce2 - 4.0)
        )
        assertTrue("it ends on a click", loudest(s, s.size / rate * 1000.0 - 2.0, s.size / rate * 1000.0) < peak * 1e-3)
    }

    /** How strong the note at [hz] is in the 20 ms of [s] around [atMs]. */
    private fun noteAt(s: FloatArray, hz: Double, atMs: Double): Double {
        val n = at(20.0)
        val from = at(atMs) - n / 2
        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            val x = s[from + i] * (0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / n))
            val a = 2.0 * Math.PI * hz * i / rate
            re += x * Math.cos(a)
            im -= x * Math.sin(a)
        }
        return Math.hypot(re, im)
    }

    /**
     * Falling free, the leaf rings longer than lying on the half below,
     * where the air between the two, squeezed as it rings, stops it: its
     * lowest note, the same note, dies half as fast after the catch as
     * after the landing — the two losses' ratio.
     */
    @Test
    fun `the leaf rings longer falling free than lying down`() {
        val s = FlipSound.samples(FlipSound.sound(0, 0))
        val hz = lowestNote(s, onsetMs(s) + 10.0, 60.0)
        val catch = ChimePlayer.TICK_LEAD_SECONDS * 1000.0
        val land = onsetMs(s)
        val free = Math.log(noteAt(s, hz, catch + 15.0) / noteAt(s, hz, catch + 45.0)) / 0.030
        val lying = Math.log(noteAt(s, hz, land + 12.0) / noteAt(s, hz, land + 32.0)) / 0.020
        println("MEASURE the %.0f Hz note dies at %.1f a second falling free and %.1f lying down".format(hz, free, lying))
        assertEquals("lying down, it dies %.2f times as fast".format(lying / free), 2.0, lying / free, 0.3)
    }

    /** Where in the spectrum a sound's energy is, around its landing. */
    private fun centroid(s: FloatArray, fromMs: Double): Double {
        val n = 2048
        val start = at(fromMs)
        var weighted = 0.0
        var total = 0.0
        for (k in 1 until n / 2) {
            var re = 0.0
            var im = 0.0
            for (i in 0 until n) {
                val x = s.getOrElse(start + i) { 0f } * (0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / n))
                val a = 2.0 * Math.PI * k * i / n
                re += x * Math.cos(a)
                im -= x * Math.sin(a)
            }
            val power = re * re + im * im
            weighted += power * k * rate / n
            total += power
        }
        return weighted / total
    }

    /**
     * A card half as tall is the same card made smaller: its notes an
     * octave up, and its energy the fifth power of its size — a
     * thirty-second — so heard at about a sixth of the loudness.
     */
    @Test
    fun `a smaller card is higher and quieter`() {
        val big = FlipSound.samples(FlipSound.sound(0, 0))
        val half = FlipSound.samples(FlipSound.sound(1, 0))
        val from = ChimePlayer.TICK_LEAD_SECONDS * 1000.0 + 0.64 * DigitalClockView.FLIP_MS - 8.0
        val cBig = centroid(big, from)
        val cHalf = centroid(half, from)
        val energy = half.sumOf { it.toDouble() * it } / big.sumOf { it.toDouble() * it }
        println("MEASURE centroids %.0f Hz and %.0f Hz (%.2f times); energy %.4f of the time's card".format(cBig, cHalf, cHalf / cBig, energy))
        assertTrue("half the size is %.2f times as high".format(cHalf / cBig), cHalf / cBig in 1.5..2.6)
        assertEquals("and its energy", 1.0 / 32.0, energy, 1.0 / 32.0 * 0.01)
    }

    /** Where [s]'s landing is first heard: a tenth as loud as its loudest, after the fall. */
    private fun onsetMs(s: FloatArray): Double {
        val land = ChimePlayer.TICK_LEAD_SECONDS * 1000.0 + 0.64 * DigitalClockView.FLIP_MS
        val peak = loudest(s, 0.0, 1e6)
        return (at(land - 20.0) until s.size).first { abs(s[it]) > 0.1 * peak } / rate * 1000.0
    }

    /** The lowest note standing out of [lengthMs] of [s] from [fromMs]: the lowest peak a fifth as strong as the strongest. */
    private fun lowestNote(s: FloatArray, fromMs: Double, lengthMs: Double): Double {
        val from = at(fromMs)
        val n = at(lengthMs)
        val hz = (100..8000 step 2).map { it.toDouble() }
        val strength = hz.map { f ->
            var re = 0.0
            var im = 0.0
            for (i in 0 until n) {
                val x = s[from + i] * (0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / n))
                val a = 2.0 * Math.PI * f * i / rate
                re += x * Math.cos(a)
                im -= x * Math.sin(a)
            }
            Math.hypot(re, im)
        }
        val top = strength.max()
        val i = (1 until hz.size - 1).first { strength[it] > 0.2 * top && strength[it] >= strength[it - 1] && strength[it] >= strength[it + 1] }
        return hz[i]
    }

    /**
     * Its notes, too: the same card made half the size rings an octave
     * up, every note — its lowest, listened to once the blow and its
     * highest notes have gone, and over a time half as long, since half
     * the size dies twice as fast.
     */
    @Test
    fun `a smaller card's notes are higher in proportion`() {
        val big = FlipSound.samples(FlipSound.sound(0, 0))
        val half = FlipSound.samples(FlipSound.sound(1, 0))
        val low = lowestNote(big, onsetMs(big) + 10.0, 60.0)
        val high = lowestNote(half, onsetMs(half) + 5.0, 30.0)
        println("MEASURE lowest notes %.0f Hz and %.0f Hz, %.3f times".format(low, high, high / low))
        assertEquals("half the size rings %.3f times as high".format(high / low), 2.0, high / low, 0.12)
    }

    /**
     * Hertz's contact: a blow at a fifth of the speed keeps the two in
     * touch the fifth root of five as long, which is a duller blow; a card
     * half the size, half to the four-fifths as long. A landing on the
     * time's card is a fraction of a millisecond.
     */
    @Test
    fun `a gentler blow is a longer one, and a smaller card's a shorter one`() {
        val full = FlipSound.touch(1.0, 1.0)
        println("MEASURE in touch %.3f ms landing, %.3f ms at the first bounce".format(full * 1000, FlipSound.touch(1.0, FlipSound.landings[1].speed) * 1000))
        assertEquals(Math.pow(5.0, 0.2), FlipSound.touch(1.0, 0.2) / full, 1e-9)
        assertEquals(Math.pow(0.5, 0.8), FlipSound.touch(0.5, 1.0) / full, 1e-9)
        assertTrue("a landing in touch for ${full * 1000} ms", full in 1e-4..1e-3)
    }

    /**
     * Struck where it lands: in the middle of the edge that comes down on
     * the half below, which is where the leaf turning on its axle is going
     * fastest — measured on the plate's own way of turning, the one mode
     * of it that bends nothing.
     */
    @Test
    fun `the leaf is struck where it is falling fastest`() {
        val leaf = FlipSound.leaf
        val turning = leaf.parameters.indexOfFirst { it <= 0.5 }
        val up = (0..40).map { -1.0 + it / 20.0 }
        val fastest = up.maxBy { abs(leaf.shape(turning, 0.0, it)) }
        val k = leaf.parameters.indexOfFirst { it > 0.5 }
        println("MEASURE the turning leaf is fastest at %.2f of the way up it; its lowest note moves %.3f there and %.3f on the axle".format(fastest, leaf.shape(k, 0.0, fastest), leaf.shape(k, 0.0, -1.0)))
        assertEquals("the turning leaf is fastest on its far edge", 1.0, fastest, 1e-9)
        assertEquals("the leaf is struck elsewhere", leaf.shape(k, 0.0, fastest), FlipSound.notes.first().struck, 1e-9)
    }

    /**
     * Loud enough to be heard and never more than a speaker can give: the
     * loudest of them made as high as [FlipSound.FLIP_HEIGHT], and none
     * cut off; and the cuts different pieces of plastic, not one sound
     * twice.
     */
    @Test
    fun `the sounds are as high as they are made and the cuts differ`() {
        val peaks = (0 until FlipSound.COUNT).map { loudest(FlipSound.samples(it), 0.0, 1e6) }
        println("MEASURE peaks %s".format(peaks.joinToString { "%.3f".format(it) }))
        assertEquals(FlipSound.FLIP_HEIGHT, peaks.max(), 1e-3)
        val a = FlipSound.samples(FlipSound.sound(0, 0))
        val b = FlipSound.samples(FlipSound.sound(0, 1))
        var ab = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in 0 until minOf(a.size, b.size)) {
            ab += a[i] * b[i]
            aa += a[i] * a[i]
            bb += b[i] * b[i]
        }
        val alike = ab / sqrt(aa * bb)
        println("MEASURE two cuts of the time's card alike by %.3f".format(alike))
        assertTrue("two cuts are one sound: $alike", alike < 0.9)
        val out = File("build/sounds").apply { mkdirs() }
        val player = ChimePlayer()
        for (i in 0 until FlipSound.COUNT) {
            val (size, cut) = FlipSound.sizeAndCut(i)
            player.writeWav(File(out, "flip-size$size-cut$cut.wav"), player.toPcm(FlipSound.samples(i)))
        }
    }

    /**
     * What a frame's cards play: each its own size's, at its own loudness;
     * the city's card a little quieter than the small size made; the same
     * card twice one sound as loud as two.
     */
    @Test
    fun `the cards that turn together are played together`() {
        val minutes = FlipSound.plays(listOf(FlipSound.Turn(1f, "2", "t3"), FlipSound.Turn(1f, "0", "t4")))
        assertEquals("two cards of the time, as loud as two", 2.0, minutes.sumOf { it.gain.toDouble() * it.gain }, 1e-6)
        assertTrue(minutes.all { FlipSound.sizeAndCut(it.sound).first == 0 })
        val city = FlipSound.plays(listOf(FlipSound.Turn(0.26f, "0", "wAsia/Tokyo4"))).single()
        assertEquals("a city's card is the small rows'", 2, FlipSound.sizeAndCut(city.sound).first)
        assertEquals(Math.pow(0.26 / 0.3, 2.5), city.gain.toDouble(), 1e-4)
        val seconds = FlipSound.plays(listOf(FlipSound.Turn(0.5f, "7", "t7"))).single()
        assertEquals("the small seconds' are their own", 1, FlipSound.sizeAndCut(seconds.sound).first)
        val twice = FlipSound.plays(listOf(FlipSound.Turn(1f, "5", "t3"), FlipSound.Turn(1f, "5", "t3"))).single()
        assertEquals(sqrt(2.0), twice.gain.toDouble(), 1e-6)
    }
}
