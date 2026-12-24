package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * "Un punto de referencia o figura geométrica (rectángulo para dar módulo a
 * la flecha, o trapezoide para agrandarla) para dar a intuir al usuario que
 * debe poner ambas en paridad sin uso de lenguaje" — of the sundial's
 * compass.
 *
 * The arrow ran round its ring with nothing on the ring to bring it to.
 * Measured on the glass of a phone's card, upright: at the top of the ring
 * the arrow's own shape, larger and pale, that stays where it is whichever
 * way the phone is turned; the arrow, brought there, lying on it and both
 * green; and an arrow as long as it is wide, so that it points one way.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SundialArrowPlaceTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val w = 1233
    private val h = 2673

    /** As the card has it: the plate's radius with the compass on, and its middle. */
    private val r = SundialView.POINTED_PLATE * w
    private val cx = w / 2f
    private val cy = h / 2f

    /** Half past eleven on a June morning in Madrid: the sun well up. */
    private val morning = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.JUNE, 21, 11, 30, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** The dial with the top of the phone [off] degrees short of the meridian, as the arrow counts it. */
    private fun dial(off: Double, name: String): Bitmap {
        val view = SundialView(context).apply {
            theme = ClockThemes.IVORY
            latitude = 40.4
            longitude = -3.7
            compass = true
            // The arrow is off by the meridian's bearing less the phone's.
            phoneBearing = ((-off) % 360.0 + 360.0) % 360.0
            atMs = morning
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${w}x$h")
        return map
    }

    private fun red(p: Int) = (p shr 16 and 0xFF) > 120 &&
        (p shr 16 and 0xFF) > (p shr 8 and 0xFF) + 60 && (p shr 16 and 0xFF) > (p and 0xFF) + 60

    private fun greenish(p: Int) =
        (p shr 8 and 0xFF) > (p shr 16 and 0xFF) + 30 && (p shr 8 and 0xFF) > (p and 0xFF) + 30

    /** The pixel [share] of the plate's radius straight up from the middle, and [across] of it to the right. */
    private fun up(map: Bitmap, share: Float, across: Float = 0f): Int =
        map.getPixel(Math.round(cx + across * r), Math.round(cy - share * r))

    /**
     * Its place stands at the top of the ring, pixel for pixel the same
     * with the arrow a third of the way round and with it at the bottom;
     * and it is there, painted, between the ring and the arrow's letter,
     * where nothing else is.
     */
    @Test
    fun `the arrow's place stands at the top of the ring whichever way the phone points`() {
        val a = dial(35.0, "sundial-place-35")
        val b = dial(-150.0, "sundial-place-150")
        val ground = up(a, 0.6f, across = 1.30f)
        var painted = 0
        var differing = 0
        val x0 = Math.round(cx - 0.12f * r)
        val x1 = Math.round(cx + 0.12f * r)
        for (y in Math.round(cy - 1.36f * r)..Math.round(cy - 1.13f * r)) for (x in x0..x1) {
            if (a.getPixel(x, y) != b.getPixel(x, y)) differing++
        }
        // Above the ring's outer edge and below the place's tip: only the place is there.
        for (y in Math.round(cy - 1.31f * r)..Math.round(cy - 1.23f * r)) for (x in Math.round(cx - 0.05f * r)..Math.round(cx + 0.05f * r)) {
            val p = a.getPixel(x, y)
            val d = Math.abs((p shr 16 and 0xFF) - (ground shr 16 and 0xFF)) +
                Math.abs((p shr 8 and 0xFF) - (ground shr 8 and 0xFF)) + Math.abs((p and 0xFF) - (ground and 0xFF))
            if (d > 30) painted++
        }
        println("MEASURE the place at the top of the ring: $painted pixels painted above the ring, $differing differing between the arrow at 35° and at −150°")
        assertEquals("the place moved with the arrow", 0, differing)
        assertTrue("nothing at the top of the ring to bring the arrow to: $painted pixels", painted > 400)
        // Neither its colour nor the arrow's: the arrow is elsewhere, and red.
        assertTrue("the place is green with the phone 35° off", !greenish(up(a, 1.26f)))
        assertTrue("the place is the arrow's red", !red(up(a, 1.26f)))
    }

    /**
     * Brought to its place, the arrow lies on it: the arrow's green across
     * the middle of it, the place's paler green showing past the arrow's
     * tip and either side of its base — the arrow made larger — and no red
     * left anywhere on the ring.
     */
    @Test
    fun `brought to its place the arrow lies on it, made larger, and both are green`() {
        val map = dial(0.0, "sundial-place-0")
        val arrow = up(map, 1.24f)
        println("MEASURE brought to its place: the arrow's middle #%06X, past its tip #%06X, beside its base #%06X and #%06X".format(
            arrow and 0xFFFFFF, up(map, 1.315f) and 0xFFFFFF,
            up(map, 1.175f, -0.07f) and 0xFFFFFF, up(map, 1.175f, 0.07f) and 0xFFFFFF
        ))
        assertEquals("the arrow is not green on its place", SundialView.GREEN, arrow)
        for ((what, p) in listOf(
            "past the arrow's tip" to up(map, 1.315f),
            "left of the arrow's base" to up(map, 1.175f, -0.07f),
            "right of the arrow's base" to up(map, 1.175f, 0.07f)
        )) {
            assertTrue("$what the place is not a paler green: #%06X".format(p and 0xFFFFFF), greenish(p) && p != SundialView.GREEN)
        }
        var reds = 0
        for (y in Math.round(cy - 1.40f * r) until Math.round(cy + 1.40f * r) step 2) for (x in 0 until w step 2) {
            if (red(map.getPixel(x, y))) reds++
        }
        assertEquals("red left on the dial with the arrow on its place", 0, reds)
    }

    /**
     * The arrow points one way: a quarter of the way round, pointing out to
     * the right of the screen, it is at least as long along its ring's
     * radius as it is wide across it, and narrows to its tip on the outside.
     * The triangle it was, nearly as wide as long with its corners at 112°
     * either side of its nose, read at some turns as one pointing down. And
     * it is all on the screen, at either side of it.
     */
    @Test
    fun `the arrow is as long as it is wide, points out from the ring, and stays on the screen`() {
        for (off in listOf(90.0, -90.0)) {
            val map = dial(off, "sundial-arrow-${off.toInt()}")
            val y0 = Math.round(cy - 0.2f * r)
            val y1 = Math.round(cy + 0.2f * r)
            val xs = if (off > 0) Math.round(cx + 1.05f * r) until w else 0 until Math.round(cx - 1.05f * r)
            var left = Int.MAX_VALUE
            var right = Int.MIN_VALUE
            var top = Int.MAX_VALUE
            var bottom = Int.MIN_VALUE
            val across = HashMap<Int, Int>()
            for (y in y0..y1) for (x in xs) {
                if (!red(map.getPixel(x, y))) continue
                left = minOf(left, x); right = maxOf(right, x)
                top = minOf(top, y); bottom = maxOf(bottom, y)
                across[x] = (across[x] ?: 0) + 1
            }
            assertTrue("no arrow at $off°", left <= right)
            val long = right - left + 1
            val wide = bottom - top + 1
            // The inside of the ring is towards the middle of the screen.
            val inner = if (off > 0) left else right
            val outer = if (off > 0) right else left
            val step = if (off > 0) 1 else -1
            val atBase = across[inner + 2 * step] ?: 0
            val nearTip = across[outer - 2 * step] ?: 0
            println("MEASURE the arrow at $off°: $long px along the radius and $wide across, $atBase across near its base and $nearTip near its tip, from x $left to $right on a screen $w wide")
            assertTrue("the arrow at $off° is wider than it is long: $long by $wide", long >= 0.95 * wide)
            assertTrue("the arrow at $off° does not narrow outwards: $atBase near its base, $nearTip near its tip", atBase > 3 * nearTip)
            assertTrue("the arrow at $off° runs off the screen", left > 0 && right < w - 1)
        }
    }

    /**
     * The letter in front of the arrow's tip — N, or S below the equator —
     * is whole whichever way the arrow points: it was cut by the edge of
     * the screen with the arrow within twenty degrees of either side, and at
     * the side there was none. As large as it is at the foot of the ring,
     * where there is all the room it wants; and next to the tip, which it
     * does not touch.
     */
    @Test
    fun `the arrow's letter is whole all the way round, and clear of its tip`() {
        /** The letter's ink [off] degrees round: what is there past the arrow's place and is not with the arrow a quarter of the way on. */
        fun letter(off: Int): List<Pair<Int, Int>> {
            val map = dial(off.toDouble(), "sundial-letter-$off")
            val other = dial(off + 90.0, "sundial-letter-other")
            val at = Math.toRadians(off - 90.0)
            val found = ArrayList<Pair<Int, Int>>()
            for (y in Math.round(cy - 1.5f * r)..Math.round(cy + 1.5f * r)) for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                val from = Math.hypot(dx.toDouble(), dy.toDouble()) / r
                if (from < SundialView.ARROW_TIP + 0.005 || from > 1.55) continue
                if (Math.abs(Math.atan2(dy * Math.cos(at) - dx * Math.sin(at), dx * Math.cos(at) + dy * Math.sin(at))) > Math.toRadians(12.0)) continue
                val p = map.getPixel(x, y)
                val q = other.getPixel(x, y)
                val d = Math.abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                    Math.abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) + Math.abs((p and 0xFF) - (q and 0xFF))
                if (d > 200) found += x to y
            }
            return found
        }
        val whole = letter(180)
        fun wide(ink: List<Pair<Int, Int>>) = ink.maxOf { it.first } - ink.minOf { it.first } + 1
        fun high(ink: List<Pair<Int, Int>>) = ink.maxOf { it.second } - ink.minOf { it.second } + 1
        println("MEASURE the letter at the foot: ${wide(whole)} by ${high(whole)}, ${whole.size} pixels, the plate ${Math.round(r)}")
        assertTrue("no letter at the foot of the ring", whole.size > 100)
        for (off in listOf(-165, -135, -105, -95, -90, -85, -75, -60, -45, -30, 30, 45, 60, 75, 85, 90, 95, 105, 135, 165)) {
            val ink = letter(off)
            assertTrue("no letter at $off°", ink.isNotEmpty())
            assertEquals("the letter at $off° is not as wide", wide(whole).toFloat(), wide(ink).toFloat(), 2f)
            assertEquals("the letter at $off° is not as high", high(whole).toFloat(), high(ink).toFloat(), 2f)
            assertEquals("the letter at $off° has less ink", whole.size.toFloat(), ink.size.toFloat(), whole.size * 0.15f)
            val near = ink.minOf { (x, y) -> Math.hypot((x - cx).toDouble(), (y - cy).toDouble()) / r }
            assertTrue("the letter at $off° is on the arrow's tip: at $near", near > SundialView.ARROW_TIP + 0.02)
            assertTrue("the letter at $off° is out on its own: at $near", near < SundialView.ARROW_TIP + 0.09)
        }
    }
}
