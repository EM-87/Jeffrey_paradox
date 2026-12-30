package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.view.MotionEvent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.hypot

/**
 * What has fallen on a world since there has been anybody to write down the
 * day — see [Blow] — stopped at by the arrows, seen, and told of.
 *
 * "Hay también meteoritos famosos impactando con otros planetas del sistema
 * solar, debería hacerte un repaso histórico preciso."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlowsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val now = AstroCalendar.msOf(2026, 12, 29) + 11 * 3_600_000L
    private val day = CivilDays.DAY_MS

    @Before
    fun theGlobe() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        PhoneZone.move("Europe/Madrid")
        TimeKeeper.standingAtForTest = now
    }

    @After
    fun clean() {
        PhoneZone.goHome()
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
    }

    // -------------------------------------------------------------- the days

    /** Each on its own days and no others, on the world it fell on. */
    @Test
    fun `each is on the day it fell`() {
        val said = mapOf(
            Triple(1908, 6, 30) to Blow.TUNGUSKA, Triple(1994, 7, 16) to Blow.SHOEMAKER_LEVY, Triple(1994, 7, 22) to Blow.SHOEMAKER_LEVY,
            Triple(2009, 7, 19) to Blow.WESLEY, Triple(2013, 2, 15) to Blow.CHELYABINSK, Triple(2021, 12, 24) to Blow.AMAZONIS
        )
        for ((on, blow) in said) assertEquals(blow, Blow.on(CivilDays.epochDay(on.first, on.second, on.third)))
        val all = (CivilDays.epochDay(1900, 1, 1)..CivilDays.epochDay(2030, 1, 1)).mapNotNull { d -> Blow.on(d)?.let { d to it } }
        assertEquals("five of them, and one for a week", 4 + 7, all.size)
        assertEquals(Blow.entries.toSet(), all.map { it.second }.toSet())
        assertEquals(setOf(Orrery.Body.EARTH, Orrery.Body.JUPITER, Orrery.Body.MARS), Blow.entries.map { it.body }.toSet())
    }

    /** It is what the sky is doing that day, before anything else it does; and a way there is only to the first of the week. */
    @Test
    fun `the sky and the calendar tell of them`() {
        for (blow in Blow.entries) {
            val event = SkyEvents.headline(blow.from)!!
            assertEquals(SkyEvents.Kind.IMPACT, event.kind)
            assertEquals(blow, event.blow)
            assertEquals(context.getString(blow.nameKey), OrreryDial.nameOf(context.resources, event))
            assertTrue("$blow is not worth a journey", SkyEvents.worthTravellingTo(blow.from))
        }
        val comet = Blow.SHOEMAKER_LEVY.from
        val small = setOf(SkyEvents.Kind.IMPACT, SkyEvents.Kind.FULL_MOON, SkyEvents.Kind.NEW_MOON)
        val others = (1..6).filter { d -> SkyEvents.on(comet + d).all { it.kind in small } }
        assertTrue("every day of that week has something else", others.isNotEmpty())
        for (d in others) assertFalse("day ${d + 1} of it is a journey of its own", SkyEvents.worthTravellingTo(comet + d))
    }

    /** The arrows stop at the two everybody has heard of, on the day itself whatever the clocks say, and at none of the others. */
    @Test
    fun `the arrows stop at two of them`() {
        for (hours in listOf(-11, 0, 1, 13)) {
            val zone = hours * 3_600_000
            var at = now
            val back = ArrayList<Triple<Int, Int, Int>>()
            repeat(5) {
                at = Centuries.from(at, back = true, zone)!!
                back += AstroCalendar.dateAt(at, zone).let { Triple(it.year, it.month, it.day) }
            }
            assertEquals(
                "at $hours hours", listOf(Triple(2000, 1, 1), Triple(1994, 7, 16), Triple(1908, 6, 30), Triple(1900, 1, 1), Triple(1800, 1, 1)), back
            )
            val on = ArrayList<Int>()
            repeat(5) {
                at = Centuries.from(at, back = false, zone)!!
                on += AstroCalendar.dateAt(at, zone).year
            }
            assertEquals("on again at $hours hours", listOf(1900, 1908, 1994, 2000, 2100), on)
        }
    }

    // ---------------------------------------------------------- how it is seen

    /** The comet's eleven, at the hours they fell at, in a planet that never turns back and comes to a stop. */
    @Test
    fun `the pieces fall one after another as it turns`() {
        val falls = BlowDial.fallsForTest()
        assertEquals(11, falls.size)
        for ((a, b) in falls.zipWithNext()) {
            assertTrue("they do not fall one after another", b.first > a.first)
            // At one place in the sky: so on Jupiter as far apart as it has turned.
            assertEquals("it does not turn evenly", (b.first - a.first) / 29f * 1.14f, b.second - a.second, 0.01f)
        }
        assertEquals("a week in four seconds", 3_826f, falls.last().first - falls.first().first, 2f)
        var was = -1000f
        for (ms in 0..BlowDial.LASTS_MS.toInt() step 16) {
            val turned = BlowDial.turnedForTest(ms.toFloat())
            assertTrue("it turns back at $ms", turned >= was)
            assertTrue("a jerk at $ms", ms == 0 || turned - was < 1f)
            was = turned
        }
        assertTrue("it has not stopped", BlowDial.turnedForTest(BlowDial.LASTS_MS) - BlowDial.turnedForTest(BlowDial.LASTS_MS - 200f) < 0.2f)
    }

    /** What is seen of [blow] so long after the sky stopped at it, with its world in the middle of a picture of [size]. */
    private fun seen(blow: Blow, ms: Float, size: Int = 220): Bitmap {
        val map = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val face = Path().apply { addRect(0f, 0f, size.toFloat(), size.toFloat(), Path.Direction.CW) }
        // The Sun to the left, and the world as near as it comes.
        BlowDial.draw(
            Canvas(map), context.resources, size / 2f, size / 2f, 8f, 496f, 220f, 0.0, ClockThemes.SKY, face, blow, ms, 1f, 1f
        )
        return map
    }

    private fun light(c: Int) = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10

    /** Each world is itself; the comet leaves eleven marks on it, and what went off in the air over the Earth none. */
    @Test
    fun `what falls leaves its mark`() {
        val radius = BlowDial.radius(Blow.SHOEMAKER_LEVY, 496f, 220f)
        assertTrue("it is not brought near: $radius", radius > 60f)
        fun worn(blow: Blow): Int {
            val before = seen(blow, BlowDial.LASTS_MS)
            var changed = 0
            // Against the same world with nothing fallen on it: the same frame, of a blow of no size.
            val bare = Bitmap.createBitmap(before.width, before.height, Bitmap.Config.ARGB_8888)
            BlowDial.draw(
                Canvas(bare), context.resources, 110f, 110f, 8f, 496f, 220f, 0.0, ClockThemes.SKY,
                Path().apply { addRect(0f, 0f, 220f, 220f, Path.Direction.CW) }, blow, BlowDial.LASTS_MS, 1f, 1f, marked = false
            )
            for (y in 0 until before.height) for (x in 0 until before.width) if (light(bare.getPixel(x, y)) - light(before.getPixel(x, y)) > 24) changed++
            return changed
        }
        val comet = worn(Blow.SHOEMAKER_LEVY)
        val wesley = worn(Blow.WESLEY)
        println("MEASURE marks: the comet $comet px, 2009 $wesley px, on a Jupiter of ${"%.0f".format(radius)} px")
        assertTrue("the comet leaves no marks: $comet", comet > 120)
        assertTrue("the one of 2009 leaves none, or more than the comet: $wesley", wesley in 12 until comet)
        assertEquals("a crater of what went off in the air", 0, worn(Blow.TUNGUSKA))
        assertEquals("a crater of what went off in the air", 0, worn(Blow.CHELYABINSK))
        // And as each of the others falls there is light where it does.
        for (blow in Blow.entries) {
            val lit = seen(blow, 1_000f)
            val after = seen(blow, BlowDial.LASTS_MS)
            var bright = 0
            for (y in 0 until lit.height) for (x in 0 until lit.width) if (light(lit.getPixel(x, y)) - light(after.getPixel(x, y)) > 60) bright++
            assertTrue("$blow falls without a flash: $bright px", bright > 60)
        }
    }

    // ------------------------------------------------------------- on the card

    private fun idle(ms: Long, sky: ClockView? = null) {
        var left = ms
        while (left > 0) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(16L, left)))
            sky?.drawn()
            left -= 16
        }
    }

    private var glass: Bitmap? = null

    private fun ClockView.drawn(): Bitmap {
        val map = glass?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { glass = it }
        map.eraseColor(0)
        draw(Canvas(map))
        return map
    }

    private fun ClockView.touch(x: Float, y: Float) {
        val at = android.os.SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val e = MotionEvent.obtain(at, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
            dispatchTouchEvent(e)
            e.recycle()
            if (action == MotionEvent.ACTION_DOWN) idle(48, this)
        }
    }

    private fun ClockView.arrow(on: Boolean) = arrowsForTest().let { if (on) it.second else it.first }.let { touch(it.centerX(), it.centerY()) }

    private fun onTheSky(then: (ClockView) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(100)
            c.get().goToForTest(Card.CALENDAR)
            val sky = c.get().orreryCardForTest()!!
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 300)
            sky.drawn()
            then(sky)
        }
    }

    private fun ClockView.spoken(): String = createAccessibilityNodeInfo().let { (it.text ?: it.contentDescription).toString() }

    /** How many colours there are about where [body] is. */
    private fun ClockView.madeOf(body: Orrery.Body, radius: Float): Int {
        val at = OrreryDial.positionOf(body, width / 2f, height / 2f, currentDialRadius(), orreryMsForTest(), 0.0, 1f, false)
        val map = drawn()
        val seen = HashSet<Int>()
        for (y in (at.y - radius).toInt()..(at.y + radius).toInt()) for (x in (at.x - radius).toInt()..(at.x + radius).toInt()) {
            if (x in 0 until map.width && y in 0 until map.height && hypot(x - at.x, y - at.y) < radius) seen += map.getPixel(x, y)
        }
        return seen.size
    }

    /**
     * Two touches back from today and the sky is at July of 1994, with
     * Jupiter near and a comet falling on it; told of under the date for as
     * long as it stands there, still when it is over, once more if it is
     * touched, and gone at the first move.
     */
    @Test
    fun `two touches back a comet falls on Jupiter`() = onTheSky { sky ->
        assertNull(sky.blowForTest())
        sky.arrow(on = false)
        idle(1_600, sky)
        assertNull("something fell at the turn of the century", sky.blowForTest())
        val plain = sky.madeOf(Orrery.Body.JUPITER, 20f)
        sky.arrow(on = false)
        // It comes to that day gently, and is on it for some frames before it stands still.
        var there = 0
        while (sky.orreryTravellingForTest()) {
            idle(4, sky)
            if (!sky.orreryTravellingForTest()) break
            if (Blow.on(CivilDays.dayOf(sky.orreryMsForTest(), 7_200_000)) != null) there++
            assertNull("it falls before the sky has stopped", sky.blowForTest())
        }
        assertTrue("it was never on that day on its way: $there", there > 0)
        idle(700, sky)
        assertEquals(Blow.SHOEMAKER_LEVY, sky.blowForTest())
        assertEquals(context.getString(R.string.blow_shoemaker), sky.captionsForTest().first)
        val near = sky.madeOf(Orrery.Body.JUPITER, 20f)
        assertTrue("Jupiter is not brought near: of $plain colours, and now of $near", near > plain * 4)
        assertTrue("it stands still while they fall", sky.isAnimatingForTest())
        assertTrue("it is not read out: ${sky.spoken()}", context.getString(R.string.blow_shoemaker_words) in sky.spoken())

        idle(BlowDial.LASTS_MS.toLong(), sky)
        assertEquals(Blow.SHOEMAKER_LEVY, sky.blowForTest())
        assertFalse("it is never over", sky.isAnimatingForTest())
        // Touched it is seen once more, and touched beside it something else is answered.
        val at = OrreryDial.positionOf(
            Orrery.Body.JUPITER, sky.width / 2f, sky.height / 2f, sky.currentDialRadius(), sky.orreryMsForTest(), 0.0, 1f, false
        )
        sky.touch(at.x + 12f, at.y - 8f)
        idle(500, sky)
        assertTrue("a touch does not begin it again", sky.isAnimatingForTest())
        assertNull("it is named besides", sky.markBubbleForTest())

        sky.arrow(on = false)
        idle(700, sky)
        assertNull("it goes along with the sky", sky.blowForTest())
        idle(1_600, sky)
        assertEquals(Blow.TUNGUSKA, sky.blowForTest())
        assertEquals(1908, AstroCalendar.dateAt(sky.orreryMsForTest(), 0).year)
    }

    /** At the calendar of the year, which is too near for it, there is its name and no more. */
    @Test
    fun `none of it at the year's calendar`() = onTheSky { sky ->
        sky.nudgeOrreryForTest(Blow.SHOEMAKER_LEVY.from * day + day / 2 - now)
        idle(3_000, sky)
        assertEquals(Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
        assertEquals(context.getString(R.string.blow_shoemaker), sky.captionsForTest().first)
        assertEquals("it is drawn over the year", 0f, sky.blowShowsForTest(), 0f)
    }

    /** Every story is on the glass, under the sky where there is room and over it where there is not: every line of it, and nothing cut. */
    private fun told(under: Boolean) = onTheSky { sky ->
        sky.arrow(on = false)
        idle(1_600, sky)
        for (blow in Blow.entries) {
            sky.standOff(blow.from * day + day / 2 - now)
            idle(1_600, sky)
            assertEquals(blow, sky.blowForTest())
            assertEquals("$blow is told of ${if (under) "over" else "under"} the sky", !under, sky.blowToldOverForTest())
        }
    }

    @Test
    fun `told of under the sky`() = told(under = true)

    @Test
    @Config(sdk = [33], qualifiers = "es-rES-w411dp-h891dp-mdpi")
    fun `told of under the sky in Spanish`() = told(under = true)

    @Test
    @Config(sdk = [33], qualifiers = "es-rES-w891dp-h411dp-land-mdpi")
    fun `told of over it lying down`() = told(under = false)
}
