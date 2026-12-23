package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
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
import java.io.File
import java.time.Duration

/**
 * The works of the future all together — see [FutureCatalogue]: a page to be
 * filled by coming across them, and the two ways into it.
 *
 * "Obras del futuro: falta un catálogo que las reúna."
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class FutureCatalogueTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).commit()
        TimeKeeper.standingAtForTest = AstroCalendar.msOf(2026, 12, 23) + 12 * 3_600_000L
    }

    @After
    fun free() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    private fun toldOf(vararg stages: Future.Stage) = FutureLog.see(prefs, stages.toList())

    private fun settings(works: Boolean): SettingsActivity {
        val intent = android.content.Intent(context, SettingsActivity::class.java)
            .putExtra(SettingsActivity.EXTRA_FACE, Face.HEMISPHERE.key).putExtra(SettingsActivity.EXTRA_WORKS, works)
        return Robolectric.buildActivity(SettingsActivity::class.java, intent).setup().get()
    }

    private val SettingsActivity.page get() = supportFragmentManager.fragments.last() as PreferenceFragmentCompat

    private fun rowsOf(page: PreferenceFragmentCompat): List<Preference> =
        (0 until page.preferenceScreen.preferenceCount).map { page.preferenceScreen.getPreference(it) }

    // ------------------------------------------------------------- the page

    /** A row to a work, in order: the ones come across with their name, whose they are, what they would be and where it was published; the others with nothing. */
    @Test
    fun `it tells of the works come across, and of the rest that there are more`() {
        for (locale in listOf("en", "es")) {
            org.robolectric.RuntimeEnvironment.setQualifiers("+$locale")
            prefs.edit().remove(Prefs.FUTURE_SEEN).commit()
            val known = listOf(Future.Stage.ORBITAL_RING, Future.Stage.MARS_WARMING, Future.Stage.MATRIOSHKA)
            toldOf(*known.toTypedArray())
            val page = settings(works = true)
            val rows = rowsOf(page.page)
            assertEquals("a row for each and one over them", Future.COUNT + 1, rows.size)
            assertTrue("$locale: the first says how many: ${rows[0].summary}", "3 " in rows[0].summary.toString() && "13" in rows[0].summary.toString())
            for ((stage, row) in Future.Stage.entries.zip(rows.drop(1))) {
                assertFalse("$stage can be pressed and nothing comes of it", row.isSelectable)
                val picture = (row.icon as android.graphics.drawable.BitmapDrawable).bitmap
                assertTrue("$stage has another's picture, or is given away by its own", picture.sameAs(FutureCatalogue.picture(stage, picture.width, stage in known)))
                val (name, whose) = page.getString(FutureDial.creditOf(stage)).split('\n')
                if (stage in known) {
                    assertEquals(name, row.title)
                    val said = row.summary.toString()
                    assertEquals(
                        listOf(whose.replaceFirstChar { it.uppercase() } + ".", page.getString(FutureCatalogue.aboutOf(stage))) +
                            page.getString(FutureCatalogue.sourceOf(stage)).split('\n'),
                        said.split('\n')
                    )
                } else {
                    assertEquals("???", row.title)
                    assertNull("$stage is told of before it is come across", row.summary)
                }
            }
        }
    }

    /** Each has its own words, in both languages, and none so many that it is a page by itself; and each a source, with the year it is of. */
    @Test
    fun `each work has words of its own and a source with a year that is past`() {
        for (locale in listOf("en", "es")) {
            org.robolectric.RuntimeEnvironment.setQualifiers("+$locale")
            val abouts = Future.Stage.entries.map { context.getString(FutureCatalogue.aboutOf(it)) }
            assertEquals("two works say the same", Future.COUNT, abouts.toSet().size)
            for (about in abouts) assertTrue("${about.length}: $about", about.length in 120..290)
            val sources = Future.Stage.entries.map { context.getString(FutureCatalogue.sourceOf(it)) }
            assertEquals("two works are out of the same paper", Future.COUNT, sources.toSet().size)
            for (line in sources.flatMap { it.split('\n') }) {
                val year = Regex("(19|20)[0-9]{2}$").find(line)?.value?.toInt()
                assertTrue("no year at the end of $line", year != null && year in 1960..2026)
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("+en")
        val en = Future.Stage.entries.map { context.getString(FutureCatalogue.aboutOf(it)) }
        org.robolectric.RuntimeEnvironment.setQualifiers("+es")
        val es = Future.Stage.entries.map { context.getString(FutureCatalogue.aboutOf(it)) }
        for ((a, b) in en.zip(es)) assertTrue("not in Spanish: $b", a != b)
    }

    // --------------------------------------------------------- the pictures

    /**
     * What is in each is the work: the same piece of sky at the same instant
     * with nothing built in it is another picture. And in the middle of it,
     * for the ones that stand somewhere.
     */
    @Test
    fun `each picture is of the sky with the work in it`() {
        val size = 231
        val sheet = Bitmap.createBitmap((size + 20) * 7 + 20, (size + 20) * 2 + 20, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(Color.rgb(0xf4, 0xf1, 0xea)) }
        val pictures = Future.Stage.entries.map { FutureCatalogue.picture(it, size, seen = true) }
        val dark = Future.Stage.entries.map { FutureCatalogue.picture(it, size, seen = false) }
        for ((i, one) in (pictures + dark[0]).withIndex()) canvas.drawBitmap(one, 20f + (i % 7) * (size + 20f), 20f + (i / 7) * (size + 20f), null)
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "works.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT works")
        for ((i, stage) in Future.Stage.entries.withIndex()) {
            val picture = pictures[i]
            // The same with nothing of the future's in it.
            val frame = FutureCatalogue.frameOf(stage, size)
            assertEquals("$stage is not built in its picture", 1f, Future.progress(stage, frame.atMs), 0f)
            Future.Stage.entries.getOrNull(i + 1)?.let { assertEquals("$it is begun in the picture of $stage", 0f, Future.progress(it, frame.atMs), 0f) }
            val before = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(before).apply {
                clipPath(android.graphics.Path().apply { addCircle(size / 2f, size / 2f, size / 2f, android.graphics.Path.Direction.CW) })
                drawColor(ClockThemes.SKY.face)
            }
            OrreryDial.draw(
                c, frame.cx, frame.cy, frame.r, ClockThemes.SKY, frame.atMs, 1f,
                Orrery.longitude(Orrery.Body.MOON, frame.atMs), comets = false, future = false
            )
            var changed = 0
            var inTheMiddle = 0
            var nearest = Int.MAX_VALUE
            for (y in 0 until size) for (x in 0 until size) {
                val a = picture.getPixel(x, y)
                val b = before.getPixel(x, y)
                if (kotlin.math.abs(Color.red(a) - Color.red(b)) + kotlin.math.abs(Color.green(a) - Color.green(b)) + kotlin.math.abs(Color.blue(a) - Color.blue(b)) > 45) {
                    changed++
                    val out = kotlin.math.hypot(x - size / 2.0, y - size / 2.0)
                    nearest = minOf(nearest, out.toInt())
                    if (out < size * 0.04) inTheMiddle++
                }
            }
            println("MEASURE $stage changes $changed points of its picture, the nearest $nearest from its middle")
            assertTrue("$stage is not to be seen in its picture: $changed", changed > 170)
            assertTrue("$stage is at the edge of its picture: $nearest", nearest < size * 0.4)
            // One place to live among all of them, from near enough to be one.
            if (stage == Future.Stage.BELT_HABITATS) assertTrue("$stage from too far to be seen: $inTheMiddle", inTheMiddle > 25)
            val over = (0 until size * size).count {
                kotlin.math.hypot(it % size + 0.5 - size / 2.0, it / size + 0.5 - size / 2.0) > size / 2.0 + 1 && Color.alpha(picture.getPixel(it % size, it / size)) > 0
            }
            assertEquals("$stage runs over the edge of its picture", 0, over)
        }
        // The one not come across is the same dark disc for them all, and none of theirs.
        assertTrue("a dark disc gives away which it is", dark.all { it.sameAs(dark[0]) })
        assertTrue("two works have the same picture", pictures.indices.all { i -> pictures.indices.all { j -> i == j || !pictures[i].sameAs(pictures[j]) } })
    }

    /** The Earth's has the way it went before in it, in dashes, a little nearer the Sun than the one it goes. */
    @Test
    fun `the Earth moved out is seen against where it was`() {
        val size = 400
        val picture = FutureCatalogue.picture(Future.Stage.EARTH_MOVED, size, seen = true)
        val frame = FutureCatalogue.frameOf(Future.Stage.EARTH_MOVED, size)
        fun lit(share: Float): List<Boolean> {
            val out = ArrayList<Boolean>()
            for (tenth in 0 until 3600) {
                val a = Math.toRadians(tenth / 10.0)
                val x = frame.cx + frame.r * share * Math.cos(a).toFloat()
                val y = frame.cy - frame.r * share * Math.sin(a).toFloat()
                // On the picture, and clear of the Earth and what is round it.
                val out2 = kotlin.math.hypot(x - size / 2f, y - size / 2f)
                if (out2 > size * 0.47f || out2 < size * 0.36f) continue
                out += Color.red(picture.getPixel(x.toInt(), y.toInt())) > 60
            }
            return out
        }
        val was = lit(Orrery.ringFraction(Orrery.Body.EARTH))
        assertTrue("no dashes where it was: $was", was.count { it } in was.size / 4..was.size * 3 / 4 && was.size > 20)
        val between = lit(Orrery.ringFraction(Orrery.Body.EARTH) + Future.EARTH_STEP / 2f)
        assertTrue("there is something between the two", between.none { it })
    }

    /** The engine's has all of its jet in it, to where that ends, and the Sun it pulls. */
    @Test
    fun `the engine is seen with all of its jet and the Sun`() {
        val size = 400
        val picture = FutureCatalogue.picture(Future.Stage.CAPLAN_ENGINE, size, seen = true)
        val frame = FutureCatalogue.frameOf(Future.Stage.CAPLAN_ENGINE, size)
        fun out(x: Float, y: Float) = kotlin.math.hypot(x - size / 2f, y - size / 2f) / size
        assertTrue("the Sun is not in it", out(frame.cx, frame.cy) < 0.5f)
        val engine = OrreryDial.futureSpots(frame.cx, frame.cy, frame.r, frame.atMs, Orrery.longitude(Orrery.Body.MOON, frame.atMs), 1f)
            .first { it.stage == Future.Stage.CAPLAN_ENGINE }
        val far = kotlin.math.hypot(engine.x - frame.cx, engine.y - frame.cy)
        val x = (engine.x - frame.cx) / far
        val y = (engine.y - frame.cy) / far
        // Out from the engine, on the side away from the Sun, for as long as there is light.
        var end = far
        while (out(frame.cx + x * end, frame.cy + y * end) < 0.49f && Color.red(picture.getPixel((frame.cx + x * end).toInt(), (frame.cy + y * end).toInt())) > 90) end += 1f
        assertTrue("its jet is ${end - far} long", end - far > size * 0.3f)
        assertTrue("its jet runs off the picture", out(frame.cx + x * end, frame.cy + y * end) < 0.48f)
    }

    /** The two of them that go round with the Moon, both. */
    @Test
    fun `both habitats are in their picture`() {
        val size = 400
        val frame = FutureCatalogue.frameOf(Future.Stage.LAGRANGE_HABITATS, size)
        val both = OrreryDial.futureSpots(frame.cx, frame.cy, frame.r, frame.atMs, Orrery.longitude(Orrery.Body.MOON, frame.atMs), 1f)
            .filter { it.stage == Future.Stage.LAGRANGE_HABITATS }
        assertEquals(2, both.size)
        for (one in both) assertTrue("one is out of it", kotlin.math.hypot(one.x - size / 2f, one.y - size / 2f) < size * 0.42f)
    }

    /** The page as it is on a phone. */
    @Test
    fun `the page`() {
        for (locale in listOf("es", "en")) {
            org.robolectric.RuntimeEnvironment.setQualifiers("+$locale")
            toldOf(*Future.Stage.entries.take(5).toTypedArray(), Future.Stage.STAR_LIFTING)
            val root = settings(works = true).window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2673, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 1233, 2673)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
            val picture = Bitmap.createBitmap(1233, 2673, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            val out = File("build/screenshots").apply { mkdirs() }
            File(out, "works-page-$locale.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT works-page-$locale")
        }
    }

    // ------------------------------------------------------------ the ways in

    /** Under the switch the future has, for as long as it is on, saying how many have been come across; and back out of it the way it was come in by. */
    @Test
    fun `it is opened from under the future's own switch`() {
        toldOf(Future.Stage.ORBITAL_RING, Future.Stage.VENUS_CLOUDS)
        val activity = settings(works = false)
        val advanced = SettingsActivity.AdvancedSettingsFragment()
        activity.supportFragmentManager.beginTransaction().replace(R.id.settings_container, advanced).commitNow()
        val row = advanced.findPreference<Preference>(Prefs.FUTURE_WORKS)!!
        val switch = advanced.findPreference<SwitchPreferenceCompat>(Prefs.ORRERY_FUTURE)!!
        assertTrue(row.isVisible)
        assertEquals("2 of 13 seen", row.summary)
        assertEquals("it is not right under its switch", switch.order + 1, row.order)
        switch.onPreferenceChangeListener!!.onPreferenceChange(switch, false)
        assertFalse("there with the future off", row.isVisible)
        switch.onPreferenceChangeListener!!.onPreferenceChange(switch, true)
        assertTrue(row.isVisible)
        row.performClick()
        activity.supportFragmentManager.executePendingTransactions()
        assertTrue("the row opens ${activity.page}", activity.page is FutureCatalogueFragment)
        assertEquals("Works of the future", activity.supportActionBar!!.title.toString())
        activity.onBackPressedDispatcher.onBackPressed()
        activity.supportFragmentManager.executePendingTransactions()
        assertTrue("back out of it is ${activity.page}", activity.page is SettingsActivity.AdvancedSettingsFragment)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `only the clocks with a solar system in them have the row`() {
        for (face in Face.entries) {
            assertEquals("$face", FaceOptions.shows(face, Prefs.ORRERY_FUTURE), FaceOptions.shows(face, Prefs.FUTURE_WORKS))
        }
        assertTrue(FaceOptions.shows(Face.HEMISPHERE, Prefs.FUTURE_WORKS))
        assertFalse(FaceOptions.shows(Face.DIGITAL, Prefs.FUTURE_WORKS))
    }

    /** The sky of an app on [face], wound to the end of the first work's century and come to rest: it has just told of it. */
    private fun skyThatTells(): Pair<MainActivity, ClockView> {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val clock = activity.clockForTest()
        clock.toggleOrrery()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(900))
        clock.nudgeOrreryForTest(Future.endOfStretchMs(1) - clock.orreryMsForTest())
        clock.settleOrreryForTest()
        val earth = OrreryDial.positionOf(
            Orrery.Body.EARTH, clock.width / 2f, clock.height / 2f, clock.dialRadiusForTest(), clock.orreryMsForTest(), clock.orreryMoonLongitude(), 1f, true
        )
        assertTrue(clock.nameOnSkyForTest(earth.x, earth.y))
        clock.draw(Canvas(Bitmap.createBitmap(clock.width, clock.height, Bitmap.Config.ARGB_8888)))
        return activity to clock
    }

    /** A finger down and up at ([x], [y]), and the wait that says it was only the one. */
    private fun ClockView.tap(x: Float, y: Float) {
        val at = android.os.SystemClock.uptimeMillis()
        dispatchTouchEvent(MotionEvent.obtain(at, at, MotionEvent.ACTION_DOWN, x, y, 0))
        dispatchTouchEvent(MotionEvent.obtain(at, at + 40, MotionEvent.ACTION_UP, x, y, 0))
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
    }

    @Test
    fun `a finger on what the sky tells of a work opens the page`() {
        val (activity, clock) = skyThatTells()
        val box = clock.bubbleBoxForTest()
        assertTrue("it does not say that there is more: ${clock.bubbleLinesForTest()}", clock.bubbleLinesForTest().last().endsWith("›"))
        while (shadowOf(activity).nextStartedActivity != null) Unit
        // Beside it, it is the sky that is touched.
        clock.tap(box.centerX(), box.top - 12f)
        assertNull("beside the bubble", shadowOf(activity).nextStartedActivity)
        val (again, sky) = skyThatTells()
        while (shadowOf(again).nextStartedActivity != null) Unit
        val there = sky.bubbleBoxForTest()
        sky.tap(there.centerX(), there.centerY())
        val opened = shadowOf(again).nextStartedActivity
        assertEquals(SettingsActivity::class.java.name, opened?.component?.className)
        assertTrue("the first page of the settings", opened!!.getBooleanExtra(SettingsActivity.EXTRA_WORKS, false))
        assertEquals("about another clock", Face.ANALOG.key, opened.getStringExtra(SettingsActivity.EXTRA_FACE))
        // And there the page is, with nothing under it to go back to but the sky.
        val page = Robolectric.buildActivity(SettingsActivity::class.java, opened).setup().get()
        assertTrue(page.page is FutureCatalogueFragment)
        assertEquals("Works of the future", page.supportActionBar!!.title.toString())
        page.onBackPressedDispatcher.onBackPressed()
        assertTrue("back is not back to the sky", page.isFinishing)
    }

    /** By the bubble as by the button, the app's own settings are not a way out of the app: what counts down goes on doing it here and not in a notification. */
    @Test
    fun `going to the settings is not leaving`() {
        for ((how, go) in listOf<Pair<String, (MainActivity) -> Unit>>(
            "home" to {}, "by the button" to { it.openSettingsForTest() }, "by the bubble" to { it.clockForTest().onWorksAsked!!.invoke() }
        )) {
            // None left running by the one before, which would be stopped by starting it.
            CountdownService.publish(context, 0L, 0L)
            val screen = Robolectric.buildActivity(MainActivity::class.java).setup()
            val activity = screen.get()
            activity.startCountdownForTest(5 * 60_000L)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            assertTrue("$how: nothing counts down", activity.countdownRemainingForTest() < 5 * 60_000L)
            go(activity)
            while (shadowOf(activity).nextStartedService != null) Unit
            screen.pause()
            val outside = generateSequence { shadowOf(activity).nextStartedService }.any { it.component?.className == CountdownService::class.java.name }
            assertEquals(how, how == "home", outside)
        }
    }

    /** Gone, it is not there to be touched; and a planet's name has no page behind it, nor says so. */
    @Test
    fun `only a work's bubble does, and only while it is up`() {
        val (activity, clock) = skyThatTells()
        val box = clock.bubbleBoxForTest()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(ClockView.FUTURE_BUBBLE_MS + 50))
        clock.draw(Canvas(Bitmap.createBitmap(clock.width, clock.height, Bitmap.Config.ARGB_8888)))
        while (shadowOf(activity).nextStartedActivity != null) Unit
        clock.tap(box.centerX(), box.centerY())
        assertNull("a bubble that has gone", shadowOf(activity).nextStartedActivity)
        val at = clock.orreryMsForTest()
        val saturn = OrreryDial.positionOf(Orrery.Body.SATURN, clock.width / 2f, clock.height / 2f, clock.dialRadiusForTest(), at, clock.orreryMoonLongitude(), 1f, true)
        assertTrue(clock.nameOnSkyForTest(saturn.x, saturn.y))
        clock.draw(Canvas(Bitmap.createBitmap(clock.width, clock.height, Bitmap.Config.ARGB_8888)))
        assertEquals(listOf(context.getString(R.string.body_saturn)), clock.bubbleLinesForTest())
        val name = clock.bubbleBoxForTest()
        clock.tap(name.centerX(), name.centerY())
        assertNull("a planet's name", shadowOf(activity).nextStartedActivity)
    }

    /** The sky on the turning world's own card, and the one at its side on a desk, have the same page behind theirs. */
    @Test
    fun `the world's sky opens it too`() {
        prefs.edit().putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(1500))
        val sky = activity.orreryCardForTest()!!
        while (shadowOf(activity).nextStartedActivity != null) Unit
        sky.onWorksAsked!!.invoke()
        val opened = shadowOf(activity).nextStartedActivity
        assertTrue(opened!!.getBooleanExtra(SettingsActivity.EXTRA_WORKS, false))
        assertEquals(Face.HEMISPHERE.key, opened.getStringExtra(SettingsActivity.EXTRA_FACE))
    }
}
