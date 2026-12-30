package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Duration
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * The help for the gestures, held to its word.
 *
 * Every gesture in it is made here as it is made in the help, by its own
 * finger on its own clock, and what the line under it says is what has to have
 * happened. One with nothing said of it here fails too: see [Stage.done].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GesturesTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val outDir = File("build/screenshots").apply { mkdirs() }

    /** A frame every 16 ms, as on a phone, and none of them for nothing. */
    @Before
    fun frames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        SpringsForTest.fresh()
    }

    @After
    fun clean() {
        prefs.edit().clear().commit()
    }

    /** A part of the help on its stage, with what is made on it one at a time. */
    private inner class Stage(val part: GestureHelp.Part, activity: AppCompatActivity) {
        val stage = GestureStage(activity)
        val stand = part.stand(activity, prefs)
        private val made = ArrayList<String>()
        private val strip = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(strip)

        init {
            activity.setContentView(FrameLayout(activity).apply { addView(stage, FrameLayout.LayoutParams(SIDE, SIDE)) })
            ShadowLooper.idleMainLooper()
            stage.put(stand.view)
            idle(50)
        }

        fun idle(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

        /** Makes the gesture called [key], from beginning to end, and has [watch] look at it all the while. */
        fun make(key: String, watch: () -> Unit) {
            val gesture = stand.gestures.single { it.key == key }
            made.add(key)
            stage.play({ stand.ready(gesture) }) { GestureScript(gesture.script) }
            idle(20)
            val script = checkNotNull(stage.playingForTest()) { "$part $key does not begin" }
            val sheet = Bitmap.createBitmap(SIDE * SHOTS / 2, SIDE / 2, Bitmap.Config.ARGB_8888)
            var shots = 0
            val from = SystemClock.uptimeMillis()
            var frames = 0
            while (true) {
                val at = SystemClock.uptimeMillis() - from
                if (at > script.lastsMs - 90 || stage.playingForTest() !== script) break
                if (frames++ % 3 == 0 || !stage.fingerDownForTest()) {
                    canvas.drawColor(0xFF000000.toInt())
                    stage.draw(canvas)
                }
                watch()
                if (at * SHOTS >= (shots + 0.5) * script.lastsMs && shots < SHOTS) {
                    canvas.drawColor(0xFF000000.toInt())
                    stage.draw(canvas)
                    Canvas(sheet).drawBitmap(strip, null, android.graphics.Rect(shots * SIDE / 2, 0, (shots + 1) * SIDE / 2, SIDE / 2), null)
                    shots++
                }
                idle(if (stage.fingerDownForTest()) 16 else 40)
            }
            watch()
            File(outDir, "gesture-${part.name.lowercase()}-$key.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        /** All that the part has has been made, and each of them looked at. */
        fun done() = assertEquals("not looked at", stand.gestures.map { it.key }, made)
    }

    private fun on(part: GestureHelp.Part, all: Boolean = true, look: Stage.() -> Unit) = Robolectric.buildActivity(AppCompatActivity::class.java).use { c ->
        c.get().setTheme(R.style.Theme_WeirdClock)
        c.setup()
        val began = System.currentTimeMillis()
        Stage(part, c.get()).run {
            look()
            if (all) done()
            stage.stop()
        }
        println("MEASURE $part took ${(System.currentTimeMillis() - began) / 1000} s")
    }

    @Test
    fun `the dial does what is said of it`() = on(GestureHelp.Part.DIAL) {
        val table = stand.view as HelpCities
        val dial = table.dial
        var wound = 0.0
        make("hand") { wound = maxOf(wound, abs(dial.handWindForTest())) }
        assertFalse("the cities are there before they are told of", table.shownForTest())
        println("MEASURE the hand was wound ${wound / 60} minutes")
        assertTrue("it is not wound: $wound", wound > 15 * 60)
        assertEquals("it does not spring back", 0.0, dial.handWindForTest(), 30.0)

        val said = HashSet<String?>()
        make("mark") { said.add(dial.bubbleForTest().first?.lines()?.first()) }
        assertTrue("it says $said", said.filterNotNull().any { "Dentist" in it })

        val marked = ArrayList<Set<Int>>()
        dial.onSelectedHoursChanged = { marked.add(it) }
        make("numeral") {}
        assertEquals(listOf(setOf(5), setOf(5, 8), setOf(8), emptySet()), marked)

        val whole = dial.currentDialRadius()
        var least = whole
        make("size") { least = minOf(least, dial.currentDialRadius()) }
        assertTrue("$least of $whole", least < 0.75f * whole)
        assertEquals("the fingers go on with nothing following them", GestureHelp.near(dial) / GestureHelp.far(dial), least / whole, 0.1f)
        assertEquals("two taps do not put it back", whole, dial.currentDialRadius(), 1f)

        val fell = HashSet<ClockView.Hand>()
        make("knock") { fell.addAll(ClockView.Hand.entries.filter { dial.isFallenForTest(it) }) }
        assertEquals("they do not all fall", ClockView.Hand.entries.toSet(), fell)
        assertEquals("they are not all carried home", emptyList<ClockView.Hand>(), ClockView.Hand.entries.filter { dial.isFallenForTest(it) })

        // One carried and left where it was put; and then it is struck by the other, that nobody holds any more.
        val fast = floatArrayOf(0f, 0f)
        var put: Spot? = null
        make("cities") {
            if (put == null && !stage.fingerDownForTest() && table.spotOf(0).y > 0.4f * SIDE) {
                put = table.spotOf(0)
                assertTrue("it goes on by itself: ${table.speedsForTest()}", table.speedsForTest()[0] < 1f)
            }
            if (!stage.fingerDownForTest()) table.speedsForTest().forEachIndexed { i, v -> fast[i] = maxOf(fast[i], v) }
        }
        println("MEASURE the cities: put at $put, struck at ${fast[0]} by one thrown at ${fast[1]}")
        assertNotNull("it is not carried", put)
        assertTrue("it is not thrown: ${fast[1]}", fast[1] > 400f)
        assertTrue("it is not struck: ${fast[0]}", fast[0] > 200f)
        assertTrue(table.shownForTest())
    }

    /** Another is asked for with one half done: what that one had done is not there for the next. */
    @Test
    fun `one cut short leaves nothing behind it`() = on(GestureHelp.Part.DIAL, all = false) {
        val table = stand.view as HelpCities
        val dial = table.dial
        val whole = dial.currentDialRadius()
        fun begin(key: String, until: () -> Boolean) {
            val gesture = stand.gestures.single { it.key == key }
            stage.play({ stand.ready(gesture) }) { GestureScript(gesture.script) }
            repeat(400) { if (!until()) idle(16) }
            assertTrue("$key gets nowhere", until())
        }
        begin("numeral") { dial.selectedHoursForTest().size == 2 }
        begin("hand") { true }
        assertEquals("the hours are still marked", emptySet<Int>(), dial.selectedHoursForTest())
        begin("cities") { table.shownForTest() && table.speedsForTest()[1] > 100f }
        assertTrue("the dial makes them no room", dial.currentDialRadius() < 0.7f * whole)
        begin("hand") { true }
        assertFalse("the cities stay", table.shownForTest())
        assertEquals("the dial stays small", whole, dial.currentDialRadius(), 1f)
        begin("knock") { ClockView.Hand.entries.all { dial.isFallenForTest(it) } }
        begin("hand") { true }
        idle(400)
        assertEquals("the hands stay fallen", emptyList<ClockView.Hand>(), ClockView.Hand.entries.filter { dial.isFallenForTest(it) })
    }

    /** What is only drawn is not felt in the hand; and a hand on it feels what it does. */
    @Test
    fun `a finger that is only drawn is not felt`() = on(GestureHelp.Part.MONTH, all = false) {
        fun felt(v: View): List<View> = listOfNotNull(v.takeIf { it.isHapticFeedbackEnabled }) + ((v as? android.view.ViewGroup)?.children?.flatMap { felt(it) }?.toList() ?: emptyList())
        make("page") {}
        assertEquals("felt", emptyList<View>(), felt(stand.view))
        val e = android.view.MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_DOWN, 5f, 5f, 0)
        stage.dispatchTouchEvent(e)
        assertTrue("a hand does not feel it", felt(stand.view).size > 1)
    }

    @Test
    fun `the digits do what is said of them`() = on(GestureHelp.Part.DIGITS) {
        val face = stand.view as DigitalClockView
        val times = LinkedHashSet<Pair<Int, Int>>()
        make("roll") { face.settingMs?.let { (it / 60_000).toInt() }?.let { times.add(it / 60 to it % 60) } }
        println("MEASURE rolled through $times")
        assertTrue("no other hour in $times", times.map { it.first }.toSet().size > 2)
        assertTrue("no other minute in $times", times.map { it.second }.toSet().size > 3)

        val out = ArrayList<Boolean>()
        make("bar") { if (out.lastOrNull() != face.isDisarranged()) out.add(face.isDisarranged()) }
        assertEquals("a bar goes out, and comes back", listOf(false, true, false), out)

        val sizes = ArrayList<Float>()
        make("bedside") { sizes.add(face.bedsideZoomDrawnForTest()) }
        assertTrue("${sizes.min()} of ${sizes.first()}", sizes.min() < 0.75f * sizes.first())
        assertEquals(sizes.first(), sizes.last(), 0.05f)
    }

    @Test
    fun `the sundial does what is said of it`() = on(GestureHelp.Part.SUNDIAL) {
        val dial = stand.view as SundialView
        val found = ArrayList<Boolean>()
        make("star") { dial.sightingForTest().found.let { if (found.lastOrNull() != it) found.add(it) } }
        assertEquals("the star is looked for and found", listOf(false, true), found)

        val sizes = ArrayList<Float>()
        make("window") { sizes.add(dial.zoom) }
        assertTrue("it opens to ${sizes.max()}", sizes.max() > 1.4f)
        assertEquals("two taps do not put it back", 1f, sizes.last(), 0.01f)

        val off = ArrayList<Double>()
        make("turn") { dial.arrowOffForTest?.let { off.add(it) } }
        assertTrue("it begins at the north: ${off.first()}", abs(off.first()) > 30)
        assertTrue("it does not come to it: ${off.last()}", abs(off.last()) <= Sundial.ALIGNED_DEGREES)
    }

    @Test
    fun `the world does what is said of it`() = on(GestureHelp.Part.WORLD) {
        val world = stand.view as HemisphereView
        var wound = 0L
        make("turn") { wound = maxOf(wound, abs(world.woundForTest())) }
        println("MEASURE the world was wound ${wound / 3_600_000.0} hours")
        assertTrue("$wound", wound > 6 * 3_600_000L)
        assertEquals("it does not come back to now", 0.0, world.woundForTest() / 60_000.0, 4.0)

        var spun = 0
        wound = 0
        make("spin") {
            if (world.spinningForTest()) spun++
            wound = maxOf(wound, abs(world.woundForTest()))
        }
        println("MEASURE thrown, it went ${wound / 3_600_000.0} hours by itself")
        assertTrue("it does not go on by itself", spun > 20 && wound > 24 * 3_600_000L)

        val moon = ArrayList<Double>()
        make("moon") { if (stage.fingerDownForTest()) moon.add(world.moonBearingForTest()) }
        assertTrue("the moon goes nowhere: ${moon.first()} to ${moon.last()}", apart(moon.first(), moon.last()) > 60)

        var held = 0
        val sun = ArrayList<Double>()
        make("sun") {
            if (world.sunHeldForTest()) held++
            if (stage.fingerDownForTest()) sun.add(world.sunBearingForTest())
        }
        assertTrue("the sun is not taken", held > 20)
        assertTrue("the sun goes nowhere", apart(sun.first(), sun.last()) > 40)

        val sizes = ArrayList<Float>()
        make("size") { sizes.add(world.zoom) }
        assertTrue("${sizes.first()} to ${sizes.max()}", sizes.max() > 1.5f * sizes.first())
        assertTrue(sizes.last() < 0.8f * sizes.max())
    }

    private fun apart(a: Double, b: Double) = abs(((a - b) % 360 + 540) % 360 - 180)

    @Test
    fun `the planetarium does what is said of it`() = on(GestureHelp.Part.SKY) {
        val sky = stand.view as ClockView
        val day = CivilDays.DAY_MS.toDouble()
        fun off() = sky.orreryTargetOffsetForTest() / day
        val held = HashSet<Orrery.Body?>()
        make("carry") { held.add(sky.orreryGrabbedForTest()) }
        println("MEASURE the Earth carried: ${off()} days")
        assertTrue("it takes hold of $held", Orrery.Body.EARTH in held)
        assertTrue("it does not stay where it was put: ${off()}", abs(off()) in 60.0..200.0 && !sky.orreryTravellingForTest())

        var thrown = 0
        make("throw") { if (sky.thrownForTest() == Orrery.Body.MARS) thrown++ }
        println("MEASURE Mars thrown: $thrown frames by itself, ${off()} days")
        assertTrue("it does not go on", thrown > 15)
        assertFalse("a touch does not stop it", sky.orreryTravellingForTest())

        val names = LinkedHashSet<String?>()
        make("name") { names.add(sky.markBubbleForTest()?.lines()?.first()) }
        assertTrue("$names", names.any { it?.startsWith("Jupiter") == true } && names.any { it?.startsWith("Saturn") == true })

        val offs = ArrayList<Double>()
        make("home") { offs.add((sky.orreryMsForTest() - System.currentTimeMillis()) / day) }
        assertTrue("it begins ${offs.first()} days from today", offs.first() < -8000)
        assertEquals("it is not today", 0L, sky.orreryTargetOffsetForTest())
        assertFalse(sky.orreryTravellingForTest())

        make("chord") {}
        val chord = SkySong.msOf(SkySong.chordAfter(System.currentTimeMillis()).day)
        println("MEASURE the chord: ${off() / 365.25} years on, in tune: ${KeplerVoices.chordOn(SkySong.dayOf(sky.orreryMsForTest()))}")
        assertEquals("not the next chord", chord.toDouble(), sky.orreryTargetForTest().toDouble(), day)
        assertNotNull("they are not in tune where it stops", KeplerVoices.chordOn(SkySong.dayOf(sky.orreryMsForTest())))

        make("line") {}
        assertTrue("in line: ${sky.inLineForTest()}", sky.inLineForTest().size >= 3)

        val zooms = ArrayList<Float>()
        names.clear()
        make("far") {
            zooms.add(sky.orreryZoomForTest())
            names.add(sky.markBubbleForTest())
        }
        assertEquals("the year is not reached", Orrery.MAX_ZOOM, zooms.max(), 0.05f)
        assertTrue("$names", names.any { it != null && "Dentist" in it })

        val ways = HashSet<Int>()
        offs.clear()
        make("arrows") {
            ways.add(sky.runningWayForTest())
            offs.add(sky.orreryTargetOffsetForTest() / day)
        }
        println("MEASURE by the arrows: as far as ${offs.max() / 365.25} years on, and ${offs.last() / 365.25} at the end")
        val next = Calendar.getInstance().apply { set((get(Calendar.YEAR) / 100 + 1) * 100, Calendar.JANUARY, 1, 12, 0) }
        assertEquals("a tap does not go to the turn of the century", (next.timeInMillis - System.currentTimeMillis()) / day, offs.max(), 2.0)
        assertTrue("held it does not run: $ways", -1 in ways)
        assertTrue("held it goes ${(offs.max() - offs.last()) / 365.25} years and no more", (offs.max() - offs.last()) / 365.25 > 80)

        // All of time: from before the crater on to it, and round by the ring to the end of the Sun.
        val places = ArrayList<Double>()
        make("ages") { sky.deepForTest().road.takeIf { it.away() }?.let { places.add(it.at()) } }
        println("MEASURE all of time: from ${places.first()} by ${places.max()} to ${places.last()}")
        assertEquals("not from before the crater", -5.0, places.first(), 0.0)
        assertTrue("the crater is not stopped at", places.count { it == -4.0 } > 30)
        assertEquals("not to the end of the Sun", 6.0, places.last(), 0.0)

        make("date") {}
        assertTrue("still in all of time", !sky.inDeepTime())
        assertTrue("nothing next: ${off()}", off() > 0.0)
    }

    @Test
    fun `the watches do what is said of them`() = on(GestureHelp.Part.WATCHES) {
        val watches = stand.view as HelpWatches
        val going = ArrayList<Boolean>()
        var most = 0L
        make("start") {
            if (going.lastOrNull() != watches.going) going.add(watches.going)
            most = maxOf(most, watches.runMs)
        }
        assertEquals("it starts and stops", listOf(false, true, false), going)
        assertTrue("$most", most in 2000..4000)
        assertEquals("it is not put back", 0L, watches.runMs)

        val laps = LinkedHashSet<Pair<Int, Boolean>>()
        var rungs = 0
        make("lap") {
            laps.add(watches.shown.lapsForTest())
            rungs = maxOf(rungs, watches.shown.rungsForTest())
        }
        println("MEASURE laps, and unfolded: $laps, with room for $rungs under the reading")
        assertEquals("no room for them under the reading", 3, rungs)
        assertTrue("$laps", (3 to true) in laps)
        assertTrue("the last of them is off the top of the stage", watches.shown.top + watches.shown.lapListTop() > 0)
        assertEquals("they are not folded again", 3 to false, watches.shown.lapsForTest())

        val read = LinkedHashSet<Long>()
        make("crown") { read.add(watches.runMs) }
        assertEquals("nought, and then what it was", listOf(83_200L, 0L, 83_200L).distinct(), read.toList())
        assertEquals(83_200L, watches.runMs)

        val left = ArrayList<Long>()
        var gone = 0
        make("wind") {
            left.add(watches.leftMs)
            if (watches.gone) gone++
        }
        println("MEASURE wound from ${left.first() / 60_000.0} minutes to ${left.max() / 60_000.0}")
        assertEquals(5 * 60_000L, left.first())
        assertTrue("${left.max()}", left.max() in 10 * 60_000L..30 * 60_000L)
        assertTrue("it does not start", watches.going)
        assertTrue("the crown does not show what has gone", gone > 5)

        val cards = LinkedHashSet<View>()
        make("aside") { cards.add(watches.shown) }
        assertEquals("only one of them is seen", 2, cards.size)
        assertEquals("it does not come back", cards.first(), watches.shown)

        going.clear()
        laps.clear()
        make("keys") {
            if (going.lastOrNull() != watches.going) going.add(watches.going)
            laps.add(watches.shown.lapsForTest())
        }
        assertEquals(listOf(false, true, false), going)
        assertTrue("$laps", (1 to false) in laps)
    }

    @Test
    fun `the month does what is said of it`() = on(GestureHelp.Part.MONTH) {
        val stage = stand.view as FrameLayout
        val page = stage.getChildAt(0) as CalendarPageView
        val sheet = stage.getChildAt(1) as HelpSheet
        val now = Calendar.getInstance().let { it.get(Calendar.YEAR) * 12 + it.get(Calendar.MONTH) }
        val months = LinkedHashSet<Int>()
        make("page") { months.add(page.shownMonthForTest() - now) }
        assertEquals(listOf(0, 1, 2), months.toList())
        assertEquals("the name does not bring it back", now, page.shownMonthForTest())

        val years = ArrayList<Boolean>()
        make("year") { page.yearViewForTest().let { if (years.lastOrNull() != it) years.add(it) } }
        assertEquals("the year, and a month of it", listOf(false, true, false), years)
        assertEquals("not the month that was tapped", 6, page.shownMonth1 - 1)

        val first = ArrayList<Boolean>()
        make("week") { page.weekStartsMonday.let { if (first.lastOrNull() != it) first.add(it) } }
        assertEquals("the other day first, and back", listOf(first[0], !first[0], first[0]), first)

        make("day") {}
        assertTrue("the day does not open", sheet.open)
    }

    @Test
    fun `the alarms do what is said of them`() = on(GestureHelp.Part.ALARMS) {
        val alarms = stand.view as HelpAlarms
        make("open") {}
        assertNotNull("it does not open", alarms.opened)

        val before = alarms.orderForTest()
        make("order") {}
        assertEquals("nothing changes place", listOf(before[1], before[0]) + before.drop(2), alarms.orderForTest())

        val rings = ArrayList<Boolean>()
        make("stop") { if (rings.lastOrNull() != alarms.ringing) rings.add(alarms.ringing) }
        assertEquals("it rings, and stops", listOf(true, false), rings)
    }

    @Test
    fun `the sand does what is said of it`() = on(GestureHelp.Part.SAND) {
        val glass = stand.view as SandHourglassView
        val leans = ArrayList<Float>()
        make("lean") { leans.add(glass.gravityForTest().first) }
        assertTrue("it leans from ${leans.min()} to ${leans.max()}", leans.min() < -0.9f && leans.max() > 0.9f)
        assertEquals(0f, leans.last(), 0.01f)
        make("stir") {}
    }

    /** The cards of each of the four clocks: all there is to be got to is got to, and it ends at home. */
    private fun cards(face: Face) {
        prefs.edit().putString(Prefs.FACE, face.key).commit()
        on(GestureHelp.Part.CARDS) {
            val map = stand.view as HelpCards
            val seen = ArrayList<Card>()
            fun see() { if (seen.lastOrNull() != map.card) seen.add(map.card) }
            make("cards", ::see)
            println("MEASURE $face swiped through $seen")
            assertTrue("$seen", Card.CALENDAR in seen && seen.last() == Card.CLOCK)
            if (Cards.neighbour(Card.CLOCK, Direction.RIGHT, face) != null) assertTrue("$seen", Cards.neighbour(Card.CLOCK, Direction.RIGHT, face)!! in seen)
            if (Card.STOPWATCH in face.cards) {
                seen.clear()
                make("foot", ::see)
                assertEquals(listOf(Card.CLOCK, Card.STOPWATCH, Card.REVERSE, Card.CLOCK), seen)
            }
            if (Card.WEATHER in face.cards) {
                seen.clear()
                make("door", ::see)
                assertEquals(listOf(Card.CLOCK, Card.WEATHER, Card.CLOCK), seen)
            }
            val pairs = LinkedHashSet<Int>()
            var over = 0
            make("side") {
                if (map.onItsSide) {
                    over++
                    pairs.add(map.pair)
                }
            }
            assertTrue("it is not turned", over > 10)
            assertEquals("not all of them", map.pairs.indices.toSet(), pairs)
            assertFalse("it is not stood up again", map.onItsSide)
        }
    }

    /** By a finger, on its side: the dial's three stop at either end as they do on the clock, and the digits' two go round. */
    @Test
    fun `past the last of them there is nothing, and round the digits' two there is no last`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            on(GestureHelp.Part.CARDS, all = false) {
                val map = stand.view as HelpCards
                map.turn(true)
                idle(800)
                fun swipe(way: Int): Int {
                    val down = SystemClock.uptimeMillis()
                    for ((action, x) in listOf(0 to 0f, 2 to 60f, 2 to 160f, 1 to 160f)) {
                        val e = android.view.MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, SIDE / 2f + way * x, SIDE / 2f, 0)
                        map.onTouchEvent(e)
                        e.recycle()
                    }
                    var far = map.atPair
                    repeat(30) {
                        idle(16)
                        if (abs(map.atPair - 0.5f) > abs(far - 0.5f)) far = map.atPair
                    }
                    if (!com.em87.weirdclock.Stage.loops(face)) assertTrue("$face goes to $far", far in 0f..map.pairs.size - 1f)
                    return map.pair
                }
                val left = List(4) { swipe(-1) }
                val right = List(4) { swipe(1) }
                println("MEASURE $face on its side: to the left $left, to the right $right")
                if (face == Face.DIGITAL) assertEquals(listOf(1, 0, 1, 0, 1, 0, 1, 0), left + right)
                else assertEquals(listOf(2, 2, 2, 2, 1, 0, 0, 0), left + right)
            }
        }
    }

    @Test fun `the cards of the analogue clock`() = cards(Face.ANALOG)
    @Test fun `the cards of the digital clock`() = cards(Face.DIGITAL)
    @Test fun `the cards of the sundial`() = cards(Face.SUNDIAL)
    @Test fun `the cards of the globe`() = cards(Face.HEMISPHERE)

    private companion object {
        /** The side of the stage, and how many times it is drawn for somebody to look at. */
        const val SIDE = 720
        const val SHOTS = 6
    }
}
