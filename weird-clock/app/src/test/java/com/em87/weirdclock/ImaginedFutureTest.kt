package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The imagined future on the orrery — FUTURO.md — held to the scenarios
 * its design gives as the test of it (section 3.11), each by its number,
 * but for the ones about building it a day at a time by the clock on the
 * wall: "esto debería funcionar avanzando miles o cientos de años". It is
 * the years wound that build it, and nothing else — see [CenturiesTest]
 * for how they are gone about.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImaginedFutureTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    /** The wall clock: a Monday evening. */
    private val wall = 1_767_200_000_000L

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = wall
    }

    @After
    fun free() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    /** The works told of, a bit each: all of them unless said otherwise. */
    private fun toldOf(bits: Int = (1 shl Future.COUNT) - 1) {
        prefs.edit().putInt(Prefs.FUTURE_SEEN, bits).commit()
    }

    /** The middle of stretch [k], counted from one. */
    private fun middleOf(k: Int): Long = Future.endOfStretchMs(k - 1) + Future.STRETCH_MS / 2

    private fun sky(): ClockView {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        val clock = controller.get().clockForTest()
        clock.toggleOrrery()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(900))
        clock.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        )
        clock.layout(0, 0, 1080, 2000)
        return clock
    }

    /** The sky wound to the instant [atMs], and come to rest there. */
    private fun ClockView.windTo(atMs: Long) {
        nudgeOrreryForTest(atMs - orreryMsForTest())
        settleOrreryForTest()
    }

    // ------------------------------------------------------------ the model

    /** 1. The year 2999: nothing of the future, Mercury whole, a date to read. */
    @Test
    fun `1, before the year three thousand there is nothing of it`() {
        val utc = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(3000, java.util.Calendar.JANUARY, 1)
        }
        assertEquals("the year three thousand is not where it begins", utc.timeInMillis, Future.STARTS_MS)
        assertEquals(100 * 365.2425 * 86_400_000.0, Future.STRETCH_MS.toDouble(), 0.5)
        val late2999 = Future.STARTS_MS - 86_400_000L
        for (stage in Future.Stage.entries) assertEquals("$stage in 2999", 0f, Future.progress(stage, late2999), 0f)
        assertTrue(Future.goneAt(late2999).isEmpty())
        assertEquals(1f, Future.mercuryLeft(late2999), 0f)
        assertEquals(OrreryYear.Script.SCREEN, OrreryYear.scriptFor(2999))
        assertEquals(OrreryYear.Script.YAUTJA, OrreryYear.scriptFor(3000))
    }

    /** Century by century: each work across its own, the ones before it whole, the ones after it not begun; and which is spoken of. */
    @Test
    fun `each work is built across its own century, in order, by nothing but the year`() {
        for (k in 1..Future.COUNT) {
            val at = middleOf(k)
            for (stage in Future.Stage.entries) {
                val want = when {
                    stage.ordinal < k - 1 -> 1f
                    stage.ordinal == k - 1 -> 0.5f
                    else -> 0f
                }
                assertEquals("$stage in the middle of stretch $k", want, Future.progress(stage, at), 1e-4f)
            }
            assertEquals("the one spoken of in the middle of stretch $k", Future.Stage.entries[k - 1], Future.latestAt(at))
            // Hardly begun, it is still the one before that is spoken of.
            assertEquals(Future.Stage.entries.getOrNull(k - 2), Future.latestAt(Future.endOfStretchMs(k - 1) + Future.STRETCH_MS / 5))
        }
        // Past the last, they all stand.
        val after = Future.endOfStretchMs(Future.COUNT + 30)
        for (stage in Future.Stage.entries) assertEquals("$stage long after", 1f, Future.progress(stage, after), 0f)
        assertEquals(Future.Stage.MATRIOSHKA, Future.latestAt(after))
    }

    /** 5, 6 and 7: Mercury taken apart — gone and not to be taken hold of; half way, a volume halved; back below 3000, whole. */
    @Test
    fun `5 6 7, Mercury is taken apart as a volume, and is whole again before 3000`() {
        val r = 400f
        val end8 = Future.endOfStretchMs(8)
        assertTrue("Mercury is still there with the swarm built", Orrery.Body.MERCURY in Future.goneAt(end8))
        val there = OrreryDial.positionOf(Orrery.Body.MERCURY, 500f, 500f, r, end8, 0.0)
        assertEquals("Mercury taken apart was taken hold of", null, OrreryDial.bodyAt(there.x, there.y, 500f, 500f, r, end8, 0.0, future = true).takeIf { it == Orrery.Body.MERCURY })
        val half = middleOf(8)
        assertEquals("half way, Mercury is not a volume halved", Math.cbrt(0.5).toFloat(), Future.mercuryLeft(half), 1e-4f)
        assertEquals(0.794f, Future.mercuryLeft(half), 1e-3f)
        val atHalf = OrreryDial.positionOf(Orrery.Body.MERCURY, 500f, 500f, r, half, 0.0)
        assertEquals("half taken apart, Mercury cannot be taken hold of", Orrery.Body.MERCURY, OrreryDial.bodyAt(atHalf.x, atHalf.y, 500f, 500f, r, half, 0.0, future = true))
        val below = Future.STARTS_MS - 400L * 86_400_000L
        assertTrue(Future.goneAt(below).isEmpty())
        assertEquals(1f, Future.mercuryLeft(below), 0f)
    }

    /** 8. The Earth moved out: its ring at 0.406 of the dial; at the year of days, where it was. */
    @Test
    fun `8, the Earth moved out, and back where it was with the year of days on the rim`() {
        val end9 = Future.endOfStretchMs(9)
        val ring = OrreryDial.ringRadius(Orrery.Body.EARTH, 1f, 1f, end9, true)
        println("MEASURE the Earth's ring moved out: %.4f of the dial, from %.4f".format(ring, Orrery.ringFraction(Orrery.Body.EARTH)))
        assertEquals(0.406f, ring, 0.001f)
        assertEquals(
            "with the year of days on the rim the Earth is not where the calendar has it",
            OrreryDial.ringRadius(Orrery.Body.EARTH, 1f, Orrery.MAX_ZOOM, end9, false),
            OrreryDial.ringRadius(Orrery.Body.EARTH, 1f, Orrery.MAX_ZOOM, end9, true), 1e-6f
        )
    }

    /** 9. O'Neill's habitats sixty degrees either side of the Moon, wherever the Moon has been let go. */
    @Test
    fun `9, the habitats stand sixty degrees either side of the Moon`() {
        for (moon in listOf(0.0, 123.4, 271.0)) {
            val points = FutureDial.lagrangePoints(300f, 300f, 50f, moon)
            for ((point, side) in points.zip(listOf(60.0, -60.0))) {
                val at = OrreryDial.longitudeOf(300f, 300f, point.first, point.second)
                assertEquals("a habitat off its sixty degrees", 0.0, Orrery.shortWay(Orrery.wrap(moon + side), at), 1e-3)
                assertEquals(50.0, Math.hypot(point.first - 300.0, point.second - 300.0), 1e-3)
            }
        }
    }

    /** 10. The mirror at 280° whenever it is looked at: the one thing that goes round nothing. */
    @Test
    fun `10, the mirror stands at 280 degrees at any instant`() {
        val mirrors = listOf(middleOf(11), middleOf(11) + 37L * 86_400_000L, Future.endOfStretchMs(13)).map { at ->
            OrreryDial.futureSpots(500f, 500f, 400f, at, 0.0, 1f).first { it.stage == Future.Stage.SHKADOV_MIRROR }
        }
        for (m in mirrors) {
            assertEquals(mirrors[0].x, m.x, 1e-3f)
            assertEquals(mirrors[0].y, m.y, 1e-3f)
            assertEquals(280.0, OrreryDial.longitudeOf(500f, 500f, m.x, m.y), 1e-3)
        }
    }

    /** 11. The Sun is still the way out under the shells: nothing of the future answers a finger on it. */
    @Test
    fun `11, the Sun is still the way out with the shells built`() {
        val end = Future.endOfStretchMs(13)
        assertTrue(OrreryDial.futureAt(500f, 500f, 500f, 500f, 400f, end, 0.0, 1f, true).isEmpty())
        assertTrue(OrreryDial.futureAt(500f + 400f * 0.11f, 500f, 500f, 500f, 400f, end, 0.0, 1f, true).isEmpty())
        val swarm = OrreryDial.futureAt(500f, 500f - 400f * 0.15f, 500f, 500f, 400f, end, 0.0, 1f, true)
        assertTrue("the swarm is not there to be asked about: $swarm", Future.Stage.MERCURY_TO_SWARM in swarm)
    }

    /** 12. No dates: no number of four figures in any of the future's words, in either language. */
    @Test
    fun `12, the future's words name nobody's year`() {
        val four = Regex("\\d{4}")
        for (locale in listOf("en", "es")) {
            val res = context.createConfigurationContext(
                android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale(locale)) }
            ).resources
            for (stage in Future.Stage.entries) {
                val words = res.getString(FutureDial.creditOf(stage))
                assertFalse("$locale: $stage says a year: $words", four.containsMatchIn(words))
            }
        }
    }

    // ------------------------------------------------------- on the clock

    /**
     * 2. Come to rest among them, the sky says what it has got to: the
     * last work up, and who imagined it, where it stands; once, and it
     * breathes no more. One gone past is not told of and does.
     */
    @Test
    fun `2, come to rest the sky tells of the work it has got to`() {
        val clock = sky()
        fun restAt(atMs: Long) {
            clock.glideOrreryTo(clock.orreryTargetOffsetForTest() + atMs - clock.orreryTargetForTest())
            clock.drawn()
            clock.settleOrreryForTest()
            clock.drawn()
        }
        restAt(Future.endOfStretchMs(1))
        // And in what year, which the date under the sky is no longer in
        // figures anybody reads for.
        assertEquals("3100 · " + context.getString(R.string.future_orbital_ring) to ClockView.FUTURE_BUBBLE_MS, clock.bubbleForTest())
        assertEquals("told of, it is still not", 0, FutureLog.unseen(prefs) and 1)
        // And breathes all the same while its words are up: they say what
        // it is, and that says which.
        assertEquals("nothing says which it is", 1, clock.worksBreathingForTest() and 1)
        // Two on at once: the third is told of, the second goes on breathing.
        // Three hundred years of the mean length are some hours short of
        // the turn of the century.
        restAt(Future.endOfStretchMs(3))
        assertEquals("3299 · " + context.getString(R.string.future_venus_clouds), clock.bubbleForTest().first)
        assertEquals("the one gone past is taken as told of", 0b010, FutureLog.unseen(prefs) and 0b111)
        // A little further, inside the same: nothing more to say.
        clock.nameOnSkyForTest(540f, 1000f - clock.dialRadiusForTest() * Orrery.ringFraction(Orrery.Body.SATURN))
        assertEquals("told of, its words gone, it breathes on", 0, clock.worksBreathingForTest() and 0b101)
        val said = clock.bubbleForTest().first
        restAt(Future.endOfStretchMs(3) + Future.STRETCH_MS / 10)
        assertEquals("told of again for a little more of the same", said, clock.bubbleForTest().first)
        // Home, and there again: told of again.
        restAt(wall)
        restAt(Future.endOfStretchMs(3))
        assertEquals("3299 · " + context.getString(R.string.future_venus_clouds), clock.bubbleForTest().first)
    }

    /** What the sky says past the year three thousand is in letters that can be read — and in the century's own glyphs with the future off. */
    @Test
    fun `the works are told of in letters that can be read`() {
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(1))
        clock.drawn()
        val earth = clock.earth(true)
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        clock.drawn()
        assertEquals("the works are told of in glyphs nobody reads", null, clock.bubbleFaceForTest())
        prefs.edit().putBoolean(Prefs.ORRERY_FUTURE, false).commit()
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        clock.drawn()
        assertEquals(clock.eraFaceForTest(), clock.bubbleFaceForTest())
        assertTrue("the far future has no hand of its own", clock.eraFaceForTest() != null)
    }

    private fun ClockView.earth(future: Boolean) =
        OrreryDial.positionOf(Orrery.Body.EARTH, 540f, 1000f, dialRadiusForTest(), orreryMsForTest(), orreryMoonLongitude(), 1f, future)

    /** One frame of it. */
    private fun ClockView.drawn(): Bitmap =
        Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /**
     * Every work is to be seen, on the black sky, on the blue one of a pale
     * clock and at night: drawn alone — the sky at one instant with the
     * future to the end of its century, less the same sky at that instant
     * with it only to the beginning — it changes more than fifty pixels,
     * and stands out from what was there by a twentieth of white or more.
     * Mostly light grey and gold, on the blue sky they were light on light.
     *
     * And at night each is turned down as the planets are, white with them:
     * the clouds of Venus and the caps of Mars were as white as by day.
     */
    @Test
    fun `every work draws something of its own that can be seen, on every sky`() {
        val r = 460f
        fun shot(theme: ClockTheme, planetsAt: Long, builtTo: Long): IntArray {
            val map = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(map)
            canvas.drawColor(theme.face)
            FutureDial.drawUnder(canvas, 500f, 500f, r, theme, builtTo, 1f, 1f)
            for (body in Orrery.planets) {
                val p = OrreryDial.positionOf(body, 500f, 500f, r, planetsAt, 0.0)
                val dot = OrreryDial.dotRadius(body, r)
                android.graphics.Paint().apply { color = OrreryDial.colourOf(body, theme) }.let { canvas.drawCircle(p.x, p.y, dot, it) }
                FutureDial.drawOn(canvas, body, p.x, p.y, dot, 500f, 500f, r, theme, builtTo, 1f)
            }
            val earth = OrreryDial.positionOf(Orrery.Body.EARTH, 500f, 500f, r, planetsAt, 0.0)
            FutureDial.drawLagrange(canvas, earth.x, earth.y, Orrery.MOON_RING * r, OrreryDial.dotRadius(Orrery.Body.MOON, r), theme, 0.0, builtTo, 1f)
            return IntArray(1_000_000).also { map.getPixels(it, 0, 1000, 0, 0, 1000, 1000) }
        }
        fun light(c: Int) = 0.299 * (c shr 16 and 0xFF) + 0.587 * (c shr 8 and 0xFF) + 0.114 * (c and 0xFF)
        // The ones that are not a thing drawn but a change to the Sun or to
        // a ring are held to that by their own tests.
        val drawn = Future.Stage.entries - setOf(Future.Stage.EARTH_MOVED, Future.Stage.STAR_LIFTING)
        val lit = HashMap<Future.Stage, Double>()
        for ((sky, theme) in listOf("black" to ClockThemes.SKY, "blue" to ClockThemes.DAY_SKY, "night" to ClockThemes.dim(ClockThemes.SKY))) {
            val said = StringBuilder()
            for (stage in drawn) {
                val from = Future.endOfStretchMs(stage.ordinal)
                val to = Future.endOfStretchMs(stage.ordinal + 1)
                // The swarm turns as the years go by: where it would be at
                // the end of its century, less where the last frame before
                // it began had nothing.
                val a = shot(theme, from, from)
                val b = shot(theme, from, to)
                val apart = a.indices.filter { a[it] != b[it] }.sortedByDescending { Math.abs(light(a[it]) - light(b[it])) }
                val boldest = apart.take(50)
                val most = boldest.map { Math.abs(light(a[it]) - light(b[it])) }.average()
                val bright = boldest.map { light(b[it]) }.average()
                said.append(" $stage ${apart.size} px, $most, $bright bright;".replace(Regex("(\\.\\d)\\d+"), "$1"))
                assertTrue("$stage on the $sky sky draws nothing: ${apart.size} pixels", apart.size > 50)
                val white = if (sky == "night") 255 * 0.3 else 255.0
                assertTrue("$stage on the $sky sky cannot be seen: $most apart", most > white / 20)
                if (sky == "black") lit[stage] = bright
                if (sky == "night") assertTrue("$stage is as bright by night: $bright against ${lit[stage]}", bright < 0.6 * lit[stage]!!)
            }
            println("MEASURE each work on the $sky sky, pixels and how far its boldest fifty stand out:$said")
        }
    }

    /**
     * What the works turn Venus, Mars and the Sun into is held to what the
     * planets are: at every end of a century a dot by day against the blue
     * sky, and turned down at night. They were mixed with the colours of
     * the black sky whatever the sky was.
     */
    @Test
    fun `what the works tint is of the sky it is on`() {
        fun light(c: Int) = 0.299 * (c shr 16 and 0xFF) + 0.587 * (c shr 8 and 0xFF) + 0.114 * (c and 0xFF)
        val tinted = listOf<Pair<String, (ClockTheme, Long) -> Int>>(
            "Venus" to { t, at -> FutureDial.venusColour(t, at) }, "Mars" to { t, at -> FutureDial.marsColour(t, at) },
            "the Sun" to { t, at -> FutureDial.sunColour(t, at) }, "its glow" to { t, at -> FutureDial.haloColour(t, at) }
        )
        val night = ClockThemes.dim(ClockThemes.SKY)
        val blue = ClockThemes.DAY_SKY
        for (k in 0..Future.Stage.entries.size) {
            val at = Future.endOfStretchMs(k)
            for ((name, of) in tinted) {
                val black = light(of(ClockThemes.SKY, at))
                val dark = light(of(night, at))
                assertEquals("after $k works $name is not turned down as the planets are", 0.3, dark / black, 0.02)
            }
            for ((name, of) in tinted.take(2)) {
                val gap = Math.abs(light(of(blue, at)) - light(blue.face))
                assertTrue("after $k works $name is lost on the blue sky: $gap", gap > 45)
            }
        }
        val end = Future.endOfStretchMs(Future.Stage.entries.size)
        val start = Future.endOfStretchMs(0)
        for ((name, of) in tinted) for (theme in listOf(ClockThemes.SKY, blue, night)) {
            assertTrue("nothing was made of $name", of(theme, start) != of(theme, end))
        }
    }

    /** 14. Turned off: past 3000 the real sky, nothing told of, and the date goes on to what the sky does next. */
    @Test
    fun `14, turned off there is nothing of it`() {
        prefs.edit().putBoolean(Prefs.ORRERY_FUTURE, false).commit()
        val clock = sky()
        clock.glideOrreryTo(clock.orreryTargetOffsetForTest() + Future.endOfStretchMs(5) - clock.orreryTargetForTest())
        clock.drawn()
        clock.settleOrreryForTest()
        clock.drawn()
        assertEquals("told of though it is off", null, clock.bubbleForTest().first)
        val earth = clock.earth(false)
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        assertEquals("the Earth turned off still names its ring", context.getString(R.string.body_earth), clock.bubbleForTest().first)
        assertEquals("nothing told of", (1 shl Future.COUNT) - 1, FutureLog.unseen(prefs))
    }

    /** A work asked about: its name, who imagined it, under the body's; four seconds; and it stops breathing. */
    @Test
    fun `a work asked about is named with who imagined it, and stops breathing`() {
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(1))
        assertEquals("the ring is taken as told of", 1, FutureLog.unseen(prefs) and 1)
        assertEquals("not told of, it does not breathe", 1, clock.worksBreathingForTest() and 1)
        val earth = clock.earth(true)
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        val (words, life) = clock.bubbleForTest()
        println("MEASURE asked about the Earth with its ring built: \"$words\", ${life} ms")
        assertEquals(context.getString(R.string.body_earth) + "\n" + context.getString(R.string.future_orbital_ring), words)
        assertEquals(ClockView.FUTURE_BUBBLE_MS, life)
        assertEquals("it still breathes", 0, FutureLog.unseen(prefs) and 1)
        assertEquals("it still breathes", 0, clock.worksBreathingForTest() and 1)
    }

    /** All that stands on the Earth, on Venus and round the Sun by the end is said, each name and each of who imagined it, and none cut off. */
    @Test
    fun `everything that stands somewhere is told of when it is asked about`() {
        for (locale in listOf("en", "es")) {
            org.robolectric.RuntimeEnvironment.setQualifiers("+$locale")
            val clock = sky()
            val end = Future.endOfStretchMs(Future.COUNT)
            clock.windTo(end)
            val r = clock.dialRadiusForTest()
            val venus = OrreryDial.positionOf(Orrery.Body.VENUS, 540f, 1000f, r, end, clock.orreryMoonLongitude(), 1f, true)
            for ((where, x, y, works) in listOf(
                Asked("the Earth", clock.earth(true).x, clock.earth(true).y, listOf(Future.Stage.ORBITAL_RING, Future.Stage.EARTH_MOVED)),
                Asked("Venus", venus.x, venus.y, listOf(Future.Stage.VENUS_CLOUDS, Future.Stage.VENUS_SUNSHADE)),
                Asked("the swarm", 540f, 1000f - r * 0.15f, listOf(Future.Stage.MERCURY_TO_SWARM, Future.Stage.STAR_LIFTING, Future.Stage.MATRIOSHKA))
            )) {
                assertTrue(clock.nameOnSkyForTest(x, y))
                clock.drawn()
                val said = clock.bubbleLinesForTest()
                val words = said.joinToString(" ")
                for (work in works) {
                    val whole = clock.context.getString(FutureDial.creditOf(work)).replace("\n", " ")
                    assertTrue("$locale, $where: \"$whole\" is not in $said", whole in words)
                }
                println("MEASURE $locale, $where by the end: ${said.size} lines: ${said.joinToString(" / ")}")
            }
        }
    }

    private data class Asked(val where: String, val x: Float, val y: Float, val works: List<Future.Stage>)

    /**
     * A work not told of breathes — two frames a fraction of its 1.6 s
     * apart are not the same picture — and told of, it is still.
     */
    @Test
    fun `a work not told of breathes, and is still once it is`() {
        fun twoFrames(clock: ClockView): Int {
            val a = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(a))
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500))
            val b = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(b))
            var changed = 0
            for (y in 0 until 2000 step 2) for (x in 0 until 1080 step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) changed++
            return changed
        }
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(1))
        val breathing = twoFrames(clock)
        toldOf()
        val still = twoFrames(clock)
        println("MEASURE half a second apart: $breathing pixels change with the ring not told of, $still once it is")
        assertTrue("the new work does not breathe", breathing > 20)
        assertEquals("a work told of still breathes", 0, still)
    }

    /**
     * It breathes on coming to rest, to be noticed, and then holds its
     * breath: its ring is there and still, and the sky asks for no more
     * frames. It asked for sixty a second for as long as a work nobody had
     * asked about was in it, and there may be a dozen nobody ever does.
     * Moved on, or come back to, it breathes again.
     */
    @Test
    fun `a work not told of breathes on arrival, and then is a ring that stays`() {
        val clock = sky()
        clock.windTo(Future.endOfStretchMs(1))
        fun picture(): Bitmap = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888).also { clock.draw(Canvas(it)) }
        fun wait(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms))
        /** Whether, drawn, it has asked to be drawn again on the next frame. */
        fun asksForMore(): Boolean {
            val shadow = org.robolectric.Shadows.shadowOf(clock)
            // The second's own tick, which the wait has brought on.
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            picture()
            shadow.clearWasInvalidated()
            org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS)
            return shadow.wasInvalidated()
        }
        assertTrue("come to rest, it does not breathe", asksForMore())
        wait(4_000)
        assertTrue("four seconds on it has stopped", asksForMore())
        wait(2_000)
        assertFalse("six seconds on it is still asking for frames", asksForMore())
        val held = picture()
        wait(700)
        assertTrue("held, it moves", held.sameAs(picture()))
        toldOf()
        assertFalse("held, there is no ring round it", held.sameAs(picture()))
        toldOf(0)
        // Come back to, with the screen put away meanwhile.
        picture()
        wait(6_000)
        assertFalse(asksForMore())
        clock.dispatchWindowVisibilityChanged(View.GONE)
        clock.dispatchWindowVisibilityChanged(View.VISIBLE)
        assertTrue("come back to, it does not breathe", asksForMore())
        wait(6_000)
        assertFalse(asksForMore())
        // And moved on.
        clock.glideOrreryTo(clock.orreryTargetOffsetForTest() + Future.STRETCH_MS / 4)
        picture()
        clock.settleOrreryForTest()
        assertTrue("moved on, it does not breathe", asksForMore())
    }

    /** Pictures, at the end of stretches two, eight and thirteen: what has been imagined, on the glass. */
    @Test
    fun `the future on the glass`() {
        toldOf()
        val clock = sky()
        val dir = File("build/screenshots").apply { mkdirs() }
        var sunBare = 0
        for (k in listOf(0, 2, 8, 13)) {
            clock.windTo(if (k == 0) Future.STARTS_MS - 86_400_000L else Future.endOfStretchMs(k))
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
            val map = Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)
            clock.draw(Canvas(map))
            File(dir, "future-$k.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT future-$k")
            // How far the Sun stands out from the sky round it, in each
            // channel: a covered Sun is nearly the sky, on any theme.
            val sun = map.getPixel(540, 1000)
            val r = clock.dialRadiusForTest()
            val sky = map.getPixel((540 + r * 0.148f).toInt(), (1000 - r * 0.148f).toInt())
            val apart = Math.abs((sun shr 16 and 0xFF) - (sky shr 16 and 0xFF)) +
                Math.abs((sun shr 8 and 0xFF) - (sky shr 8 and 0xFF)) + Math.abs((sun and 0xFF) - (sky and 0xFF))
            if (k == 0) sunBare = apart
            println("MEASURE the Sun at the end of stretch $k: $apart apart from the sky round it")
            if (k == 13) assertTrue("the shells do not cover the Sun: $apart against $sunBare", apart < sunBare * 0.5)
        }
    }
}
