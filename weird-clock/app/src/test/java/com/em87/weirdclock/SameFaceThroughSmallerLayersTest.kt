package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * The same face, through smaller layers.
 *
 * A dial taking the hands over from another fades its own furniture in
 * and the other's out, each lot through a layer. The layers were the size
 * of the whole card and are cut to what is drawn into them now — see
 * [ClockView] and [HandOverLayersTest], which counts them. A layer that is
 * cut too close takes a piece of the picture with it, and nothing would
 * say so: a moon with its rain cut off is still a moon.
 *
 * So two things are asked of every dial here, on every shape of face, at
 * more than one size, wearing everything a dial can wear and going both
 * ways.
 *
 * That nothing it draws falls outside the rectangle its layer is cut to.
 * Each lot of furniture is drawn alone on an empty picture and every
 * pixel that has anything in it must be inside: to the pixel, the faint
 * ones at the edge of a curve included.
 *
 * And that the frame is the same picture drawn through the cut layers and
 * through layers the size of the view. Not to the pixel, and it cannot
 * be: a curve drawn into a layer is worked out from the layer's corner,
 * and from a different corner a pixel here and there on its edge rounds
 * the other way. Two layers the size of the view do it to each other when
 * one starts thirty-seven pixels in — measured, while this was written: up
 * to fifty-eight pixels of nine hundred thousand, by a level or two. So a
 * few pixels may differ by a little, and no more than that.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SameFaceThroughSmallerLayersTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    /** A card taller than it is wide, as they are: there is view above and below the dial. */
    private val w = 720
    private val h = 1280

    /** Noon on the twentieth of June 2026, by the clock of whoever is running this. */
    private val day: Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JUNE, 20, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun at(hour: Int, minute: Int): Long = day + (hour - 12) * 3_600_000L + minute * 60_000L

    @Before
    fun somewhere() {
        // A place, so that the sky token has a sun to show and to set.
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putFloat(Prefs.LAST_LATITUDE, 40.4f)
            .putFloat(Prefs.LAST_LONGITUDE, -3.7f)
            .commit()
        DayNight.configure(context)
        TimeKeeper.standingAtForTest = day
    }

    @After
    fun nowhere() {
        TimeKeeper.standingAtForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        DayNight.configure(context)
    }

    // ------------------------------------------------------------- the dials

    private fun ClockView.onACard(): ClockView {
        measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, w, h)
        // Whatever it was born in the middle of is over, and it has been
        // looked at once.
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        handAngleForTest(ClockView.Hand.HOUR)
        draw(Canvas(alone))
        return this
    }

    /** A clock telling a fixed time, wearing its date and its sky. */
    private fun clock(atMs: Long = at(10, 9), dress: ClockView.() -> Unit = {}): ClockView =
        ClockView(context).apply {
            freezeAtForTest(atMs)
            showDate = true
            showMoonPhase = true
            dress()
        }.onACard()

    /** A chronograph standing at [reading], with its crown. */
    private fun chrono(reading: Long = 83_450L, dress: ClockView.() -> Unit = {}): ClockView =
        ClockView(context).apply {
            chronoProvider = { reading }
            chronoButtons = true
            dress()
        }.onACard()

    /** A chronograph with laps on it, each taken with the hands somewhere else. */
    private fun lapped(laps: Int, dress: ClockView.() -> Unit = {}): ClockView {
        var reading = 0L
        val dial = ClockView(context).apply {
            chronoProvider = { reading }
            chronoButtons = true
            dress()
        }.onACard()
        for (i in 1..laps) {
            reading = i * 47_310L + i * i * 1_000L
            dial.recordLap()
        }
        reading += 12_340L
        return dial
    }

    /** Marks all the way round: a dot at every compass point and between, some from the calendar. */
    private fun dots(): List<DialMark> =
        listOf(0f, 45f, 90f, 137f, 180f, 225f, 270f, 318f).mapIndexed { i, angle ->
            DialMark(angle, pm = i % 2 == 0, fromCalendar = i % 3 == 0)
        }

    /** Wedges: one whole and ahead, one the hand is half-way through, one that is over. */
    private fun wedges(): List<DialArc> = listOf(
        DialArc(330f, 45f, pm = false, fromCalendar = true, startMinute = 660, endMinute = 750),
        DialArc(285f, 40f, pm = false, fromCalendar = true, startMinute = 570, endMinute = 650),
        DialArc(150f, 60f, pm = true, fromCalendar = false, startMinute = 300, endMinute = 420),
        DialArc(200f, 30f, pm = true, fromCalendar = true, startMinute = 0, endMinute = 0)
    )

    // ----------------------------------------------------------- the frames

    /** A canvas that notes every layer asked of it. */
    private class Counting(bitmap: Bitmap) : Canvas(bitmap) {
        var layers = 0
        var covered = 0f
        private val whole = bitmap.width.toFloat() * bitmap.height

        @Suppress("OVERRIDE_DEPRECATION")
        override fun saveLayer(left: Float, top: Float, right: Float, bottom: Float, paint: Paint?, saveFlags: Int): Int {
            layers++
            covered += (right - left) * (bottom - top) / whole
            return super.saveLayer(left, top, right, bottom, paint, saveFlags)
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun saveLayerAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Int, saveFlags: Int): Int {
            layers++
            covered += (right - left) * (bottom - top) / whole
            return super.saveLayerAlpha(left, top, right, bottom, alpha, saveFlags)
        }
    }

    private class Frame(val picture: Bitmap, val layers: Int, val covered: Float)

    /**
     * The pictures everything here is drawn into, kept and wiped rather
     * than made afresh: a picture is three and a half megabytes that the
     * machine does not count against the test until it has run out.
     */
    private val smallPicture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val largePicture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val alone = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    private fun frame(dial: ClockView, whole: Boolean, other: ClockView? = null): Frame {
        dial.wholeLayersForTest = whole
        other?.wholeLayersForTest = whole
        val picture = if (whole) largePicture else smallPicture
        picture.eraseColor(0)
        val canvas = Counting(picture)
        dial.draw(canvas)
        dial.wholeLayersForTest = false
        other?.wholeLayersForTest = false
        return Frame(picture, canvas.layers, canvas.covered)
    }

    /** How two pictures differ: how many pixels, by how much at most and in all, and where. */
    private class Gap(val pixels: Int, val most: Int, val sum: Int, val where: String) {
        override fun toString(): String = "$pixels pixels differ, by up to $most of 255 and $sum in all, in $where"
    }

    private val one = IntArray(w * h)
    private val other = IntArray(w * h)

    private fun gap(a: Bitmap, b: Bitmap): Gap? {
        if (a.sameAs(b)) return null
        // Taken out of the pictures whole and gone through here: asked
        // for a pixel at a time, a frame that had a piece cut out of it
        // took a second to say so, and a rectangle cut too small is
        // hundreds of such frames.
        a.getPixels(one, 0, w, 0, 0, w, h)
        b.getPixels(other, 0, w, 0, 0, w, h)
        var n = 0
        var most = 0
        var sum = 0
        var minX = w
        var maxX = -1
        var minY = h
        var maxY = -1
        for (i in one.indices) {
            val p = one[i]
            val q = other[i]
            if (p == q) continue
            n++
            for (shift in SHIFTS) {
                val d = kotlin.math.abs(((p shr shift) and 0xFF) - ((q shr shift) and 0xFF))
                if (d > most) most = d
                sum += d
            }
            val x = i % w
            val y = i / w
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        return Gap(n, most, sum, "$minX,$minY..$maxX,$maxY")
    }

    private var looked = 0
    private var cut = 0
    private var exact = 0
    private var mostPixels = 0
    private var mostLevels = 0
    private var mostSum = 0

    /** The two ways of drawing one frame, held against each other. */
    private fun same(what: String, small: Frame, large: Frame): List<String> {
        val wrong = ArrayList<String>()
        looked++
        cut += small.layers
        val gap = gap(small.picture, large.picture)
        if (gap == null) {
            exact++
        } else {
            mostPixels = maxOf(mostPixels, gap.pixels)
            mostLevels = maxOf(mostLevels, gap.most)
            mostSum = maxOf(mostSum, gap.sum)
            if (gap.pixels > FEW || gap.sum > SLIGHT) wrong += "$what: $gap"
        }
        if (small.covered > large.covered) {
            wrong += "$what: the cut layers cover ${small.covered} of the view, the whole ones ${large.covered}"
        }
        return wrong
    }

    private val seen = IntArray(w * h)
    private var nearest = Float.MAX_VALUE
    private var drawnAlone = 0

    /**
     * Each lot of [dial]'s furniture, drawn alone on nothing: every pixel
     * with anything in it must be inside the rectangle the layer for that
     * lot is cut to.
     */
    private fun contained(what: String, dial: ClockView): List<String> {
        val wrong = ArrayList<String>()
        for (group in ClockView.Furniture.entries) {
            alone.eraseColor(0)
            // With the marks' own layer left whole, so that what is looked
            // at is everything there is to draw and not what a cut left.
            dial.wholeLayersForTest = true
            val box = dial.furnitureForTest(Canvas(alone), group)
            dial.wholeLayersForTest = false
            alone.getPixels(seen, 0, w, 0, 0, w, h)
            var minX = w
            var maxX = -1
            var minY = h
            var maxY = -1
            for (i in seen.indices) {
                if (seen[i] == 0) continue
                val x = i % w
                val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            if (maxX < 0) {
                // And a layer for nothing is still a layer.
                if (box != null) wrong += "$what: it says it has a $group, and draws none"
                continue
            }
            drawnAlone++
            if (box == null) {
                wrong += "$what: its $group is drawn in $minX,$minY..$maxX,$maxY and it says it has none"
                continue
            }
            // A layer is as big as its rectangle rounded out to whole pixels.
            val left = kotlin.math.floor(box.left).toInt()
            val top = kotlin.math.floor(box.top).toInt()
            val right = kotlin.math.ceil(box.right).toInt()
            val bottom = kotlin.math.ceil(box.bottom).toInt()
            if (minX < left || minY < top || maxX >= right || maxY >= bottom) {
                wrong += "$what: its $group is drawn in $minX,$minY..$maxX,$maxY and its layer is cut to $left,$top..${right - 1},${bottom - 1}"
            }
            // And no bigger than it need be, where what is drawn is one
            // thing with an edge: a screen cut into a face, with no
            // ladder of laps under it. A layer is paid for by its size.
            if (group == ClockView.Furniture.READOUT && dial.lcdChrono && !dial.flatChrono &&
                dial.chronoProvider != null && dial.exportLaps().isEmpty()
            ) {
                val cut = (right - left).toLong() * (bottom - top)
                val drawn = (maxX - minX + 1).toLong() * (maxY - minY + 1)
                if (cut * 10 > drawn * 13) {
                    wrong += "$what: a screen's layer is $cut pixels for the $drawn that are drawn in it"
                }
            }
            // How near it came, on the sides the view itself does not end.
            if (left > 0) nearest = minOf(nearest, (minX - left).toFloat())
            if (top > 0) nearest = minOf(nearest, (minY - top).toFloat())
            if (right < w) nearest = minOf(nearest, (right - 1 - maxX).toFloat())
            if (bottom < h) nearest = minOf(nearest, (bottom - 1 - maxY).toFloat())
        }
        return wrong
    }

    /**
     * [arriving] takes the hands over from [leaving], and three frames
     * of the journey are drawn both ways. Returns what was wrong.
     */
    private fun handOver(what: String, leaving: ClockView, arriving: ClockView): List<String> {
        val wrong = ArrayList<String>()
        wrong += contained("$what, the dial left", leaving)
        wrong += contained("$what, the dial arriving", arriving)
        arriving.handOverFrom(leaving)
        var behind = 0L
        for (ms in listOf(110L, 350L, 620L)) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(ms - behind))
            behind = ms
            val small = frame(arriving, whole = false, other = leaving)
            val large = frame(arriving, whole = true, other = leaving)
            assertTrue("$what: the hand-over was over by $ms ms", arriving.isTravelling())
            wrong += same("$what at $ms ms", small, large)
            // One of them kept, to be looked at.
            if (ms == 350L && what.startsWith("OCTAGON at 1.0, ")) {
                val name = "handover-${if (what.endsWith("out")) "to-the-stopwatch" else "to-the-clock"}"
                shoot(small.picture, "$name-cut")
                shoot(large.picture, "$name-whole")
            }
        }
        // And let it land.
        ShadowSystemClock.advanceBy(Duration.ofMillis(800))
        arriving.draw(Canvas(alone))
        return wrong
    }

    private fun shoot(picture: Bitmap, name: String) {
        val dir = java.io.File("build/screenshots").apply { mkdirs() }
        // On the dark the app stands a dial on, not on nothing.
        val shown = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(shown).apply {
            drawColor(0xFF10141C.toInt())
            drawBitmap(picture, 0f, 0f, null)
        }
        java.io.File(dir, "$name.png").outputStream().use {
            shown.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("SHOT $name ${w}x$h")
    }

    @After
    fun said() {
        if (looked == 0) return
        println(
            "MEASURE $looked frames drawn both ways through $cut cut layers: $exact the same to the pixel, " +
                "the rest by at most $mostPixels pixels, $mostLevels levels of 255, $mostSum levels in all; " +
                "$drawnAlone lots of furniture drawn alone, the nearest $nearest px from the edge of its layer"
        )
    }

    /** Both ways between two dials. */
    private fun bothWays(what: String, a: () -> ClockView, b: () -> ClockView): List<String> =
        handOver("$what, out", a(), b()) + handOver("$what, back", b(), a())

    // ------------------------------------------------------------ the tests

    /** Every shape, two sizes, both ways round, and wearing the lot. */
    @Test
    fun `a dial wearing everything, on every shape of face`() {
        val wrong = ArrayList<String>()
        for (shape in ClockView.DialShape.entries) {
            for (scale in listOf(1f, 0.55f)) {
                for (mirror in listOf(false, true)) {
                    val fit: ClockView.() -> Unit = {
                        dialShape = shape
                        dialScale = scale
                        mirrored = mirror
                    }
                    wrong += bothWays(
                        "$shape at $scale${if (mirror) " mirrored" else ""}",
                        {
                            clock {
                                fit()
                                dateFormatStyle = ClockView.DateFormatStyle.TEXT
                                weather = Weather.Look.STORM
                                alarmMarkers = dots()
                                eventArcs = wedges()
                                fastHand = ClockView.FastHandMode.TENTHS
                            }
                        },
                        { lapped(5) { fit(); secondReadout = { 754_210L } } }
                    )
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
        assertTrue("no layer was ever asked for: $cut in $looked frames", cut >= looked * 4)
        assertTrue("nothing was ever drawn alone: $drawnAlone", drawnAlone >= looked)
    }

    /** The sky token in each of its states, with each kind of weather in front of it. */
    @Test
    fun `the sun, the setting sun and the moon, under every weather`() {
        // A minute of the day the sun is half-way down in, found rather
        // than assumed: it is a different one in every time zone.
        val dusk = (0 until 1440).firstOrNull {
            val sky = DayNight.skyMs(it * 60_000L, day)
            sky is DayNight.Sky.Twilight && sky.sunk in 0.3f..0.7f && it > 720
        }
        assertTrue("the sun never sets on this test", dusk != null)
        val noon = (0 until 1440).first { DayNight.skyMs(it * 60_000L, day) == DayNight.Sky.Day && it >= 660 }
        val night = (0 until 1440).first { DayNight.skyMs(it * 60_000L, day) == DayNight.Sky.Night }
        val wrong = ArrayList<String>()
        for ((name, minute) in listOf("the sun" to noon, "the setting sun" to dusk!!, "the moon" to night)) {
            for (look in listOf(null) + Weather.Look.entries) {
                for (sure in listOf(true, false)) {
                    if (look == null && !sure) continue
                    wrong += bothWays(
                        "$name under ${look ?: "no weather"}${if (sure) "" else ", unsure"}",
                        {
                            clock(at(minute / 60, minute % 60)) {
                                weather = look
                                weatherSure = sure
                            }
                        },
                        { chrono { showMoonPhase = true; weather = look; weatherSure = sure } }
                    )
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** The date in each of the ways it is written, which are not the same width. */
    @Test
    fun `the date, however it is written`() {
        val wrong = ArrayList<String>()
        for (style in ClockView.DateFormatStyle.entries) {
            for (first in listOf(true, false)) {
                for (shape in listOf(ClockView.DialShape.CIRCLE, ClockView.DialShape.TRIANGLE)) {
                    wrong += bothWays(
                        "the date as $style, ${if (first) "day" else "month"} first, on a $shape",
                        {
                            clock(at(23, 58)) {
                                dialShape = shape
                                dateFormatStyle = style
                                dateDayFirst = first
                                showMoonPhase = false
                            }
                        },
                        { chrono { dialShape = shape } }
                    )
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** Marks by themselves: one dot, dots, wedges, and a day whose events are all over. */
    @Test
    fun `the marks, few and many`() {
        val wrong = ArrayList<String>()
        val bare: ClockView.() -> Unit = { showDate = false; showMoonPhase = false }
        val cases: List<Pair<String, ClockView.() -> Unit>> = listOf(
            "one alarm" to { alarmMarkers = listOf(DialMark(212f, pm = true)) },
            "one appointment" to { alarmMarkers = listOf(DialMark(3f, pm = false, fromCalendar = true)) },
            "dots all round" to { alarmMarkers = dots() },
            "wedges" to { eventArcs = wedges() },
            "one wedge across the top" to {
                eventArcs = listOf(DialArc(340f, 50f, pm = false, fromCalendar = true, startMinute = 700, endMinute = 800))
            },
            "a day that is over" to {
                eventArcs = listOf(DialArc(30f, 30f, pm = false, fromCalendar = true, startMinute = 60, endMinute = 120))
            },
            "the lot" to { alarmMarkers = dots(); eventArcs = wedges() }
        )
        for ((name, marks) in cases) {
            for (shape in listOf(ClockView.DialShape.CIRCLE, ClockView.DialShape.SQUARE, ClockView.DialShape.TRIANGLE)) {
                val what = "$name on a $shape"
                wrong += bothWays(what, { clock { bare(); dialShape = shape; marks() } }, { chrono { dialShape = shape } })
                // And standing still, which is where the marks have always
                // had a layer of their own.
                val still = clock { bare(); dialShape = shape; marks() }
                wrong += contained("$what, at rest", still)
                val small = frame(still, whole = false)
                val large = frame(still, whole = true)
                wrong += same("$what, at rest", small, large)
                if (small.layers > 1) wrong += "$what, at rest: ${small.layers} layers"
                if (small.covered > 0.6f) wrong += "$what, at rest: its layer covers ${small.covered} of the view"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** One alarm is one dot, and the layer it is drawn through is the size of a dot. */
    @Test
    fun `one alarm on the dial asks for a layer the size of its dot`() {
        val one = clock {
            showDate = false
            showMoonPhase = false
            alarmMarkers = listOf(DialMark(212f, pm = true))
        }
        val small = frame(one, whole = false)
        val large = frame(one, whole = true)
        println("MEASURE one alarm at rest: %d layer covering %.4f of the view, where it was %.2f".format(small.layers, small.covered, large.covered))
        assertEquals(1, small.layers)
        assertTrue("the layer for one dot covers ${small.covered} of the view", small.covered < 0.01f)
        assertEquals("it was a layer the size of the view", 1f, large.covered, 0.001f)
        // And a day with nothing left in it asks for none at all.
        val over = clock {
            showDate = false
            showMoonPhase = false
            eventArcs = listOf(DialArc(30f, 30f, pm = false, fromCalendar = true, startMinute = 60, endMinute = 120))
        }
        assertEquals("layers for a day that is over", 0, frame(over, whole = false).layers)
    }

    /** The row of digits: under the dial and inside it, with and without what hangs below. */
    @Test
    fun `the readout, under the dial and in a screen cut into it`() {
        val wrong = ArrayList<String>()
        val readings = listOf(83_450L, 4_271_000L, -9_500L)
        for (screen in listOf(false, true)) {
            for (shape in ClockView.DialShape.entries) {
                for (scale in listOf(1f, 0.6f)) {
                    val fit: ClockView.() -> Unit = { dialShape = shape; dialScale = scale; lcdChrono = screen }
                    val where = "${if (screen) "a screen" else "a caption"} on a $shape at $scale"
                    for (reading in readings) {
                        wrong += bothWays("$where reading $reading", { clock { fit() } }, { chrono(reading) { fit() } })
                    }
                    wrong += bothWays(
                        "$where with a second row", { clock { fit() } },
                        { chrono { fit(); secondReadout = { 3_725_000L } } }
                    )
                    wrong += bothWays("$where with laps", { clock { fit() } }, { lapped(7) { fit() } })
                    wrong += bothWays(
                        "$where with laps and a second row", { clock { fit() } },
                        { lapped(3) { fit(); secondReadout = { 59_990L } } }
                    )
                    wrong += bothWays(
                        "$where winding a time of day", { clock { fit() } },
                        { chrono(7 * 3_600_000L + 20 * 60_000L) { fit(); chronoSettable = true; chronoWrapsDay = true } }
                    )
                    wrong += bothWays(
                        "$where with no digits", { clock { fit() } },
                        { chrono { fit(); showDigitalReadout = false } }
                    )
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** Between two chronographs, and from a clock whose hands are lying in the case. */
    @Test
    fun `between two chronographs, and from a clock that has been knocked`() {
        val wrong = ArrayList<String>()
        wrong += bothWays(
            "stopwatch and countdown",
            { lapped(4) },
            { chrono(600_000L) { chronoSettable = true; secondReadout = { 12_000L } } }
        )
        wrong += bothWays(
            "stopwatch and a countdown with a screen",
            { lapped(2) { showSecondHand = false } },
            { chrono(600_000L) { lcdChrono = true } }
        )
        // A countdown with a screen in it is wound by beads on its bezel,
        // which fade with the rest of what is the chronograph's: a track
        // all the way round, a lit part of it, and a halo round a bead.
        for (shape in listOf(ClockView.DialShape.CIRCLE, ClockView.DialShape.SQUARE, ClockView.DialShape.TRIANGLE)) {
            for (minutes in listOf(0L, 17L, 44L, 59L)) {
                val beads: ClockView.() -> Unit = {
                    dialShape = shape
                    lcdChrono = true
                    bezelBeads = true
                    chronoSettable = minutes != 44L
                }
                wrong += bothWays(
                    "a stopwatch and a countdown wound by beads, at $minutes minutes on a $shape",
                    { lapped(2) { dialShape = shape; lcdChrono = true } },
                    { chrono(minutes * 60_000L + 40_000L, beads) }
                )
                // And the two that are charts and no watch: rings, a
                // bar and digits on nothing, with laps marked on the one
                // and beads riding the other.
                val charts: ClockView.() -> Unit = {
                    dialShape = shape
                    lcdChrono = true
                    flatChrono = true
                    mirrored = minutes == 17L
                    // Asked to wear the sky's token, which it does not:
                    // and a layer is not to be cut for it.
                    showMoonPhase = true
                }
                wrong += bothWays(
                    "a stopwatch and a countdown that are charts, at $minutes on a $shape",
                    { lapped(2) { charts(); chronoLaps = true } },
                    {
                        chrono(minutes * 60_000L + 40_000L) {
                            charts()
                            bezelBeads = true
                            chronoSettable = minutes != 44L
                            chronoTotal = { 3_600_000L }
                            secondReadout = { 75_000L }.takeIf { minutes == 44L }
                        }
                    }
                )
            }
        }
        // A knocked clock spells the hour out under the dial, where a
        // chronograph has its reading.
        val knocked = { clock { alarmMarkers = dots() }.also { it.knockHandsOff() } }
        wrong += handOver("a knocked clock to the stopwatch", knocked(), chrono())
        wrong += handOver("the stopwatch to a knocked clock", lapped(3), knocked())
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * The scale of tenths is under the laps and not across them.
     *
     * A lap is the hands where they stood, and ten division marks drawn
     * over them were lines through every lap on the dial. The order is
     * two lines of code that have just been moved, and nothing held it.
     */
    @Test
    fun `a lap lies over the scale of tenths, not under it`() {
        // One lap at six minutes exactly: its minute hand on the mark at
        // thirty-six degrees, which it is wider than.
        var reading = 360_000L
        val dial = ClockView(context).apply {
            chronoProvider = { reading }
            chronoButtons = true
            showDigitalReadout = false
        }.onACard()
        dial.recordLap()
        // And the hands themselves taken somewhere else.
        reading = 20 * 60_000L + 30_000L
        val picture = frame(dial, whole = false).picture
        val r = dial.dialRadiusForTest()
        fun at(degrees: Double, out: Float): Int {
            val a = Math.toRadians(degrees)
            return picture.getPixel(
                (w / 2f + Math.sin(a).toFloat() * r * out).toInt(),
                (h / 2f - Math.cos(a).toFloat() * r * out).toInt()
            )
        }
        fun apart(p: Int, q: Int): Int =
            intArrayOf(0, 8, 16).sumOf { kotlin.math.abs(((p shr it) and 0xFF) - ((q shr it) and 0xFF)) }
        val crossing = at(36.0, 0.33f)
        // The lap's hand a little further out, clear of the marks, and a
        // mark with no hand near it.
        val hand = at(36.0, 0.50f)
        val mark = at(108.0, 0.33f)
        println("MEASURE where a lap's hand crosses a mark of the scale: %08x; the hand alone %08x, a mark alone %08x".format(crossing, hand, mark))
        assertTrue("the hand and the mark are the same colour, and the test says nothing", apart(hand, mark) > 60)
        // The colour of the hand, then, with a little of the mark showing
        // through it: a lap is drawn fainter than a hand. The other way
        // up it is more than half the mark's.
        assertTrue(
            "the mark is drawn across the lap: ${apart(crossing, hand)} from the hand, ${apart(crossing, mark)} from the mark",
            apart(crossing, hand) < apart(crossing, mark) && apart(crossing, hand) < 80
        )
    }

    /**
     * And the one place the picture was meant to change. A chronograph
     * with a screen in it has no tenths hand and no scale for one, and
     * handed its hands back to a clock that then faded a ring of ten
     * marks out over its own middle: marks the dial being left had never
     * worn.
     */
    @Test
    fun `a dial with a screen in it leaves no ring of tenths behind`() {
        fun midway(leaving: ClockView): Bitmap {
            val arriving = clock { showDate = false; showMoonPhase = false; showSecondHand = false }
            arriving.handOverFrom(leaving)
            ShadowSystemClock.advanceBy(Duration.ofMillis(200))
            return frame(arriving, whole = false, other = leaving).picture
                .copy(Bitmap.Config.ARGB_8888, false).also {
                    ShadowSystemClock.advanceBy(Duration.ofMillis(800))
                }
        }
        // The middle of the dial, where the ring is: ink that is neither
        // the face nor a hand is a mark.
        fun ring(picture: Bitmap, plain: Bitmap): Int {
            var n = 0
            val r = 720 / 2f * 0.92f
            for (y in (h / 2 - (r * 0.40f).toInt())..(h / 2 + (r * 0.40f).toInt())) {
                for (x in (w / 2 - (r * 0.40f).toInt())..(w / 2 + (r * 0.40f).toInt())) {
                    if (picture.getPixel(x, y) != plain.getPixel(x, y)) n++
                }
            }
            return n
        }
        // The same chronograph without a second hand has no scale on any
        // face, so it is what the middle of the clock looks like with
        // nothing fading out over it.
        val plain = midway(chrono { lcdChrono = true; showSecondHand = false; showDigitalReadout = false })
        val screen = midway(chrono { lcdChrono = true; showDigitalReadout = false })
        val hands = midway(chrono { showDigitalReadout = false })
        println("MEASURE pixels of a tenths ring left on the clock: ${ring(screen, plain)} by a dial with a screen, ${ring(hands, plain)} by one with hands")
        assertEquals("a dial with a screen left a ring of tenths on the clock", 0, ring(screen, plain))
        assertTrue("and a dial with hands leaves none either, which is not so", ring(hands, plain) > 200)
    }

    private companion object {
        /**
         * How many pixels of a frame may come out differently through
         * the cut layers, and by how many levels between them all: the
         * edges of curves, rounded from another corner. The most seen is
         * printed with every run; a lot of furniture left out, or drawn
         * at the wrong strength, is thousands of pixels and tens of
         * thousands of levels.
         */
        const val FEW = 100
        const val SLIGHT = 800

        private val SHIFTS = intArrayOf(0, 8, 16, 24)
    }
}
