package com.em87.weirdclock

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.ImageView
import android.widget.Spinner
import android.widget.ViewFlipper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * What one widget on a home screen keeps to itself.
 *
 * Three things asked for from a phone. That widgets be able to be held
 * to night or to day whatever the system and the app are doing. That a
 * globe's widget be seen from the north, the south or the side without
 * touching the app, so that three of them can stand on one screen, one
 * of each. And that the digits' widget have the choice of its two dots
 * blinking or breathing, so that like the dial's it can be seen to be
 * going.
 *
 * Everything a widget was told before this was told to its kind — every
 * globe at once. These are told to the one widget.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetOwnTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun tell(id: Int, name: String, value: String) {
        prefs.edit().putString(WidgetOwn.key(id, name), value).commit()
    }

    private fun save(map: Bitmap, name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${map.width}x${map.height}")
    }

    /** How light what is drawn is, of 255, over the pixels that have anything in them. */
    private fun light(map: Bitmap): Double {
        val px = IntArray(map.width * map.height)
        map.getPixels(px, 0, map.width, 0, 0, map.width, map.height)
        var sum = 0L
        var n = 0
        for (p in px) {
            if (p ushr 24 < 128) continue
            sum += ((p shr 16 and 0xFF) * 3 + (p shr 8 and 0xFF) * 6 + (p and 0xFF)) / 10
            n++
        }
        return if (n == 0) -1.0 else sum.toDouble() / n
    }

    /**
     * How many pixels two pictures of the globe a moment apart may be
     * that far apart in and still be the same picture: a few where a
     * light has come on. Two different views of it are tens of
     * thousands apart.
     */
    private val same = 360 * 360 / 200

    private fun differing(a: Bitmap, b: Bitmap): Int = apart(a, b, 0)

    /**
     * How many pixels of two pictures are more than [levels] apart, of
     * the 765 between black and white. Of two pictures of the world
     * drawn a moment apart thousands differ by a level or two, where
     * the edge of the night has crept on, and none by this much.
     */
    private fun apart(a: Bitmap, b: Bitmap, levels: Int = 36): Int {
        assertEquals(a.width, b.width)
        assertEquals(a.height, b.height)
        val pa = IntArray(a.width * a.height)
        val pb = IntArray(a.width * a.height)
        a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        b.getPixels(pb, 0, a.width, 0, 0, a.width, a.height)
        return pa.indices.count { i ->
            val p = pa[i]
            val q = pb[i]
            intArrayOf(0, 8, 16, 24).sumOf { kotlin.math.abs((p ushr it and 0xFF) - (q ushr it and 0xFF)) } > levels
        }
    }

    /** The widget as a launcher would inflate it. */
    private fun applied(views: android.widget.RemoteViews): View =
        views.apply(context, android.widget.FrameLayout(context))

    private fun picture(view: View, id: Int): Bitmap =
        (view.findViewById<ImageView>(id).drawable as BitmapDrawable).bitmap

    // ------------------------------------------------------ day or night

    @Test
    fun `a widget told night is the night theme and one told day the day one, whatever the phone is`() {
        tell(11, WidgetOwn.LOOK, WidgetOwn.LOOK_NIGHT)
        tell(12, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        tell(13, WidgetOwn.LOOK, WidgetOwn.LOOK_FOLLOW)
        // The phone in its light mode, which is how a test phone comes.
        assertEquals(ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 11))
        assertEquals(ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context, 12))
        assertEquals(ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context, 13))
        assertEquals("one that has been told nothing", ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context, 14))
        // And in its dark one.
        RuntimeEnvironment.setQualifiers("+night")
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 11))
        assertEquals(ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context, 12))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 13))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 14))
        // A theme chosen by name is kept where it is already what was
        // asked for, and gives way where it is not.
        prefs.edit().putString(Prefs.THEME, "ivory").commit()
        assertEquals(ClockThemes.IVORY, WidgetRenderer.themeOf(context, 12))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 11))
        prefs.edit().putString(Prefs.THEME, "neon").commit()
        assertEquals(ClockThemes.NEON, WidgetRenderer.themeOf(context, 11))
        assertEquals(ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context, 12))
        assertEquals(ClockThemes.NEON, WidgetRenderer.themeOf(context, 13))
    }

    @Test
    fun `every kind of widget is drawn in it`() {
        tell(11, WidgetOwn.LOOK, WidgetOwn.LOOK_NIGHT)
        tell(12, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        prefs.edit().putBoolean(Prefs.WEATHER, true).commit()
        val at = TimeKeeper.nowMs()
        val kinds: List<Pair<String, (Int) -> Bitmap>> = listOf(
            "the digits" to { id -> WidgetRenderer.dress(context, WidgetKind.DIGITS, WidgetRenderer.digitalBitmap(context, 480, 240, id), id) },
            "the dial" to { id -> WidgetRenderer.dress(context, WidgetKind.DIAL, WidgetRenderer.dialBitmap(context, 400, 255, id), id) },
            "the sundial" to { id -> WidgetRenderer.dress(context, WidgetKind.SUNDIAL, WidgetRenderer.sundialBitmap(context, 400, 400, id), id) },
            "the solar system" to { id -> OrreryWidgetProvider.bitmap(context, 400, at, id) },
            "the countdown" to { id -> HourglassWidgetProvider.renderForTest(context, 60_000L, 300_000L, 240, 360, id) },
            "the weather" to { id -> WidgetRenderer.dress(context, WidgetKind.WEATHER, WidgetRenderer.weatherBitmap(context, 300, 300, id), id) }
        )
        for ((what, draw) in kinds) {
            // On a card each, so that there is a ground to be dark or light.
            for (kind in WidgetKind.entries) prefs.edit().putBoolean(kind.pref("ground"), true).commit()
            val night = draw(11)
            val day = draw(12)
            val phone = draw(13)
            println("MEASURE $what on a phone in its light mode: %.0f of 255 told night, %.0f told day, %.0f told nothing".format(light(night), light(day), light(phone)))
            assertTrue("$what told night is ${light(night)} light", light(night) < 90.0)
            assertTrue("$what told day is ${light(day)} light", light(day) > 150.0)
            assertEquals("$what told nothing is not what the phone is", 0, differing(day, phone))
            if (what == "the digits") {
                save(night, "widget-digits-night")
                save(day, "widget-digits-day")
            }
        }
    }

    @Test
    fun `through the launcher, two widgets of one kind are a night one and a day one`() {
        tell(11, WidgetOwn.LOOK, WidgetOwn.LOOK_NIGHT)
        tell(12, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        val night = picture(applied(ClockWidgetProvider.viewsForTest(context, 11, Face.DIGITAL)), R.id.widget_digital_clock)
        val day = picture(applied(ClockWidgetProvider.viewsForTest(context, 12, Face.DIGITAL)), R.id.widget_digital_clock)
        assertTrue("the night one is ${light(night)} light", light(night) < 90.0)
        assertTrue("the day one is ${light(day)} light", light(day) > 150.0)
        // And the sundial, the solar system, the weather and the
        // countdown, each through its own provider.
        val stone = picture(applied(ClockWidgetProvider.viewsForTest(context, 11, Face.SUNDIAL)), R.id.widget_digital_clock)
        val stoneDay = picture(applied(ClockWidgetProvider.viewsForTest(context, 12, Face.SUNDIAL)), R.id.widget_digital_clock)
        assertTrue("the sundial told night is ${light(stone)} and told day ${light(stoneDay)}", light(stone) < light(stoneDay) - 60.0)
        val sky = picture(applied(OrreryWidgetProvider.viewsForTest(context, 11)), R.id.widget_orrery_image)
        val skyDay = picture(applied(OrreryWidgetProvider.viewsForTest(context, 12)), R.id.widget_orrery_image)
        assertTrue("the solar system told night is ${light(sky)} and told day ${light(skyDay)}", light(sky) < light(skyDay) - 60.0)
    }

    /**
     * And the dial's hands, which are not in its picture: the launcher
     * is handed each as a picture of its own and turns them itself.
     * Read back off the clock the launcher would have made of them.
     */
    @Test
    fun `the dial's hands are the night's or the day's with its face`() {
        tell(11, WidgetOwn.LOOK, WidgetOwn.LOOK_NIGHT)
        tell(12, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        fun hourHand(id: Int): Int {
            val clock = applied(ClockWidgetProvider.viewsForTest(context, id, Face.ANALOG))
                .findViewById<android.widget.AnalogClock>(R.id.widget_analog_clock)
            val hand = android.widget.AnalogClock::class.java.getDeclaredField("mHourHand")
                .apply { isAccessible = true }.get(clock) as android.graphics.drawable.Drawable
            val map = Bitmap.createBitmap(hand.intrinsicWidth, hand.intrinsicHeight, Bitmap.Config.ARGB_8888)
            hand.setBounds(0, 0, map.width, map.height)
            hand.draw(Canvas(map))
            val px = IntArray(map.width * map.height)
            map.getPixels(px, 0, map.width, 0, 0, map.width, map.height)
            return px.first { it ushr 24 == 255 }
        }
        assertEquals("the hour hand of a dial told night", ClockThemes.MIDNIGHT.hourHand, hourHand(11))
        assertEquals("the hour hand of a dial told day", ClockThemes.DAYLIGHT.hourHand, hourHand(12))
        assertEquals("the hour hand of a dial told nothing, on a phone in its light mode", ClockThemes.DAYLIGHT.hourHand, hourHand(13))
    }

    @Test
    fun `the globe is night whatever it is told, and whatever the phone is`() {
        tell(11, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        assertEquals(ClockThemes.DAYLIGHT, WidgetRenderer.themeOf(context))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, null, WidgetKind.GLOBE))
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 11, WidgetKind.GLOBE))
        prefs.edit().putString(Prefs.THEME, "ivory").commit()
        assertEquals(ClockThemes.MIDNIGHT, WidgetRenderer.themeOf(context, 11, WidgetKind.GLOBE))
        prefs.edit().putString(Prefs.THEME, "neon").commit()
        assertEquals("a dark theme chosen by name is the globe's too", ClockThemes.NEON, WidgetRenderer.themeOf(context, 11, WidgetKind.GLOBE))
        // On the glass: the same picture on a phone in its light mode
        // as on one in its dark, card and all.
        prefs.edit().remove(Prefs.THEME).commit()
        fun globe(): Bitmap = WidgetRenderer.dress(
            context, WidgetKind.GLOBE, WidgetRenderer.hemisphereBitmap(context, 360, 360, 11), 11
        )
        val byDay = globe()
        val again = globe()
        RuntimeEnvironment.setQualifiers("+night")
        val byNight = globe()
        val changed = apart(byDay, byNight)
        val anyway = apart(byDay, again)
        println("MEASURE pixels of the globe's widget that the phone's dark mode changes: $changed of ${360 * 360}; drawn twice running in one mode, $anyway")
        assertTrue("the phone's dark mode changes $changed pixels of the globe", changed < same)
    }

    // -------------------------------------------------- which way round

    @Test
    fun `three globes on one screen are seen three ways, and the app's is left alone`() {
        tell(31, WidgetOwn.VIEW, Hemisphere.View.NORTH.key)
        tell(32, WidgetOwn.VIEW, Hemisphere.View.SOUTH.key)
        tell(33, WidgetOwn.VIEW, Hemisphere.View.GLOBE.key)
        val north = WidgetRenderer.hemisphereBitmap(context, 360, 360, 31)
        val south = WidgetRenderer.hemisphereBitmap(context, 360, 360, 32)
        val side = WidgetRenderer.hemisphereBitmap(context, 360, 360, 33)
        save(north, "widget-globe-north")
        save(south, "widget-globe-south")
        save(side, "widget-globe-side")
        val few = 360 * 360 / 20
        println("MEASURE pixels apart: north and south ${apart(north, south)}, north and side ${apart(north, side)}, south and side ${apart(south, side)}")
        assertTrue("north and south are the same picture", apart(north, south) > few)
        assertTrue("north and the side are the same picture", apart(north, side) > few)
        assertTrue("south and the side are the same picture", apart(south, side) > few)
        assertNull("the app's own view was written to", prefs.getString(Prefs.HEMISPHERE_VIEW, null))
        // One told nothing sees what the app sees, as every globe did.
        prefs.edit().putString(Prefs.HEMISPHERE_VIEW, Hemisphere.View.SOUTH.key).commit()
        val following = WidgetRenderer.hemisphereBitmap(context, 360, 360, 34)
        println("MEASURE a globe told nothing and one told south, with the app at south: ${apart(following, south)} pixels apart; one told south drawn again, ${apart(WidgetRenderer.hemisphereBitmap(context, 360, 360, 32), south)}")
        assertTrue("a globe told nothing does not follow the app", apart(following, south) < same)
        tell(35, WidgetOwn.VIEW, WidgetOwn.VIEW_FOLLOW)
        assertTrue(apart(WidgetRenderer.hemisphereBitmap(context, 360, 360, 35), south) < same)
        // And the three keep theirs when the app changes its mind.
        val northAgain = WidgetRenderer.hemisphereBitmap(context, 360, 360, 31)
        println("MEASURE the north one after the app went south: ${apart(northAgain, north)} pixels from what it was, ${apart(northAgain, south)} from the south one")
        save(northAgain, "widget-globe-north-again")
        assertTrue("the north one went south with the app", apart(northAgain, north) < same)
        assertTrue("the side one went south with the app", apart(WidgetRenderer.hemisphereBitmap(context, 360, 360, 33), side) < same)
        // Through the launcher.
        val one = picture(applied(ClockWidgetProvider.viewsForTest(context, 31, Face.HEMISPHERE)), R.id.widget_digital_clock)
        val two = picture(applied(ClockWidgetProvider.viewsForTest(context, 33, Face.HEMISPHERE)), R.id.widget_digital_clock)
        assertTrue("two globes handed to the launcher are one picture", apart(one, two) > one.width * one.height / 20)
    }

    // ------------------------------------------------------ the two dots

    @Test
    fun `the digits' dots are handed over by themselves, and the launcher shows and hides them`() {
        tell(41, WidgetOwn.COLON, WidgetOwn.COLON_BLINK)
        tell(42, WidgetOwn.COLON, WidgetOwn.COLON_BREATHE)
        tell(43, WidgetOwn.COLON, WidgetOwn.COLON_STILL)
        prefs.edit().putBoolean(WidgetKind.DIGITS.pref("ground"), false).commit()
        val blinking = applied(ClockWidgetProvider.viewsForTest(context, 41, Face.DIGITAL))
        val breathing = applied(ClockWidgetProvider.viewsForTest(context, 42, Face.DIGITAL))
        val still = applied(ClockWidgetProvider.viewsForTest(context, 43, Face.DIGITAL))
        val untold = applied(ClockWidgetProvider.viewsForTest(context, 44, Face.DIGITAL))
        fun shown(view: View, id: Int) = view.findViewById<View>(id).visibility == View.VISIBLE
        assertTrue(shown(blinking, R.id.widget_colon_blink) && !shown(blinking, R.id.widget_colon_breathe))
        assertTrue(shown(breathing, R.id.widget_colon_breathe) && !shown(breathing, R.id.widget_colon_blink))
        for (quiet in listOf(still, untold)) {
            assertFalse(shown(quiet, R.id.widget_colon_blink) || shown(quiet, R.id.widget_colon_breathe))
        }
        // The one that switches: twice a second, by itself, the dots
        // and then nothing. The one that breathes: a second to swell
        // and a second to fade.
        val blink = blinking.findViewById<ViewFlipper>(R.id.widget_colon_blink)
        assertTrue("the flipper does not start by itself", blink.isAutoStart)
        assertEquals(500, blink.flipInterval)
        assertEquals(2, blink.childCount)
        assertNull("a blink that fades", blink.inAnimation)
        val breathe = breathing.findViewById<ViewFlipper>(R.id.widget_colon_breathe)
        assertTrue(breathe.isAutoStart)
        assertEquals(1000, breathe.flipInterval)
        assertEquals(2, breathe.childCount)
        assertEquals(1000L, breathe.inAnimation.duration)
        assertEquals(1000L, breathe.outAnimation.duration)
        // The pictures: the row with its dots out, the dots alone, and
        // the two laid one on the other are the row as it stands still.
        val row = picture(blinking, R.id.widget_digital_clock)
        val dots = picture(blinking, R.id.widget_colon_blink_dots)
        val whole = picture(still, R.id.widget_digital_clock)
        assertEquals(row.width, dots.width)
        assertEquals(row.height, dots.height)
        val px = IntArray(dots.width * dots.height)
        dots.getPixels(px, 0, dots.width, 0, 0, dots.width, dots.height)
        val inked = px.count { it ushr 24 != 0 }
        var left = dots.width
        var right = 0
        for (i in px.indices) if (px[i] ushr 24 != 0) {
            left = minOf(left, i % dots.width)
            right = maxOf(right, i % dots.width)
        }
        println("MEASURE the dots alone: $inked pixels of ${px.size}, between ${left} and ${right} of ${dots.width} across")
        assertTrue("the dots are $inked pixels", inked in 40..px.size / 50)
        assertTrue("the dots are ${right - left} across, which is more than two dots", right - left < dots.width / 6)
        val laid = row.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(laid).drawBitmap(dots, 0f, 0f, null)
        save(row, "widget-digits-dots-out")
        save(laid, "widget-digits-dots-lit")
        val apart = differing(laid, whole)
        println("MEASURE the row with its dots laid back on it and the row standing still: $apart pixels apart; with them out, ${differing(row, whole)}")
        assertTrue("the dots laid back are $apart pixels from the still row", apart <= inked / 4)
        assertTrue("the row handed over still has its dots lit", differing(row, whole) >= inked / 2)
        // And the still one is as it always was: dots and all, in one.
        assertEquals(0, differing(whole, picture(untold, R.id.widget_digital_clock)))
        // The dots are as strong as the digits they stand between, on a
        // widget that has been made a ghost of: no stronger.
        prefs.edit().putInt(WidgetKind.DIGITS.alphaKey, WidgetRenderer.MIN_OPACITY_PERCENT).commit()
        val ghost = applied(ClockWidgetProvider.viewsForTest(context, 41, Face.DIGITAL))
        fun strongest(map: Bitmap): Int {
            val all = IntArray(map.width * map.height)
            map.getPixels(all, 0, map.width, 0, 0, map.width, map.height)
            return all.maxOf { it ushr 24 }
        }
        val digitsAt = strongest(picture(ghost, R.id.widget_digital_clock))
        val dotsAt = strongest(picture(ghost, R.id.widget_colon_blink_dots))
        println("MEASURE on a widget at its faintest the digits are $digitsAt of 255 at their strongest and the dots $dotsAt")
        assertTrue("the digits were not faded: $digitsAt", digitsAt < 250)
        assertEquals("how strong the dots are beside digits at $digitsAt", digitsAt.toFloat(), dotsAt.toFloat(), 2f)
    }

    @Test
    fun `only the digits have dots to move`() {
        tell(41, WidgetOwn.COLON, WidgetOwn.COLON_BLINK)
        for (face in listOf(Face.SUNDIAL, Face.HEMISPHERE, Face.ANALOG)) {
            val view = applied(ClockWidgetProvider.viewsForTest(context, 41, face))
            assertEquals("$face", View.GONE, view.findViewById<View>(R.id.widget_colon_blink).visibility)
            assertEquals("$face", View.GONE, view.findViewById<View>(R.id.widget_colon_breathe).visibility)
        }
    }

    // ------------------------------------------------- kept, and let go

    @Test
    fun `what a widget was told goes when the widget does, and is not in a backup`() {
        tell(2, WidgetOwn.LOOK, WidgetOwn.LOOK_NIGHT)
        tell(21, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        tell(21, WidgetOwn.VIEW, "south")
        tell(210, WidgetOwn.COLON, WidgetOwn.COLON_BLINK)
        prefs.edit().putBoolean(WidgetKind.GLOBE.pref("sun"), false).commit()
        val backup = Backup.export(context)
        assertFalse("a backup carries what one widget was told", backup.contains("pref_widget_one_"))
        assertTrue("a backup has lost what a kind was told", backup.contains(WidgetKind.GLOBE.pref("sun")))
        WorldWidgetProvider().onDeleted(context, intArrayOf(21))
        assertNull(WidgetOwn.get(prefs, 21, WidgetOwn.LOOK))
        assertNull(WidgetOwn.get(prefs, 21, WidgetOwn.VIEW))
        // Its neighbours in the numbering keep theirs.
        assertEquals(WidgetOwn.LOOK_NIGHT, WidgetOwn.get(prefs, 2, WidgetOwn.LOOK))
        assertEquals(WidgetOwn.COLON_BLINK, WidgetOwn.get(prefs, 210, WidgetOwn.COLON))
        assertFalse(prefs.getBoolean(WidgetKind.GLOBE.pref("sun"), true))
        OrreryWidgetProvider().onDeleted(context, intArrayOf(2))
        HourglassWidgetProvider().onDeleted(context, intArrayOf(210))
        assertNull(WidgetOwn.get(prefs, 2, WidgetOwn.LOOK))
        assertNull(WidgetOwn.get(prefs, 210, WidgetOwn.COLON))
        tell(7, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        WeatherWidgetProvider().onDeleted(context, intArrayOf(7))
        assertNull(WidgetOwn.get(prefs, 7, WidgetOwn.LOOK))
        // And no widget at all keeps nothing.
        WidgetOwn.set(prefs, AppWidgetManager.INVALID_APPWIDGET_ID, WidgetOwn.LOOK, WidgetOwn.LOOK_DAY)
        assertNull(WidgetOwn.get(prefs, AppWidgetManager.INVALID_APPWIDGET_ID, WidgetOwn.LOOK))
        assertNull(WidgetOwn.get(prefs, null, WidgetOwn.LOOK))
        assertTrue(prefs.all.keys.none { WidgetOwn.owns(it) })
    }

    // ---------------------------------------------------------- the panel

    /** The panel the launcher's gear opens, for a widget of [provider] it has numbered [id]. */
    private fun panel(id: Int, provider: Class<*>, look: (WidgetSettingsActivity) -> Unit) {
        val manager = AppWidgetManager.getInstance(context)
        val info = AppWidgetProviderInfo().apply { this.provider = ComponentName(context, provider) }
        shadowOf(manager).addBoundWidget(id, info)
        val intent = Intent(context, WidgetSettingsActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        Robolectric.buildActivity(WidgetSettingsActivity::class.java, intent).setup().use { c ->
            ShadowLooper.idleMainLooper()
            look(c.get())
        }
    }

    private fun spinners(activity: WidgetSettingsActivity): Map<String, Spinner> {
        val found = HashMap<String, Spinner>()
        fun walk(view: View) {
            if (view is Spinner && view.tag is String) found[view.tag as String] = view
            if (view is android.view.ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        walk(activity.findViewById(android.R.id.content))
        return found
    }

    @Test
    fun `the panel asks each widget what is its own to answer`() {
        panel(51, WorldWidgetProvider::class.java) { activity ->
            val rows = spinners(activity)
            assertEquals("what a globe is asked", setOf(WidgetOwn.VIEW), rows.keys)
            assertEquals("a globe told nothing", 0, rows[WidgetOwn.VIEW]!!.selectedItemPosition)
            val before = ClockWidgetProvider.refreshes
            rows[WidgetOwn.VIEW]!!.setSelection(2)
            ShadowLooper.idleMainLooper()
            assertEquals(Hemisphere.View.SOUTH.key, WidgetOwn.get(prefs, 51, WidgetOwn.VIEW))
            assertTrue("the widget was not drawn again", ClockWidgetProvider.refreshes > before)
            assertNull(prefs.getString(Prefs.HEMISPHERE_VIEW, null))
        }
        // Opened again it stands at what was chosen.
        panel(51, WorldWidgetProvider::class.java) { activity ->
            assertEquals(2, spinners(activity)[WidgetOwn.VIEW]!!.selectedItemPosition)
        }
        // Another globe is asked afresh.
        panel(52, WorldWidgetProvider::class.java) { activity ->
            assertEquals(0, spinners(activity)[WidgetOwn.VIEW]!!.selectedItemPosition)
            assertNull(WidgetOwn.get(prefs, 52, WidgetOwn.VIEW))
        }
        panel(53, DigitalWidgetProvider::class.java) { activity ->
            val rows = spinners(activity)
            assertEquals("what the digits are asked", setOf(WidgetOwn.LOOK, WidgetOwn.COLON), rows.keys)
            rows[WidgetOwn.LOOK]!!.setSelection(2)
            rows[WidgetOwn.COLON]!!.setSelection(1)
            ShadowLooper.idleMainLooper()
            assertEquals(WidgetOwn.LOOK_NIGHT, WidgetOwn.get(prefs, 53, WidgetOwn.LOOK))
            assertEquals(WidgetOwn.COLON_BLINK, WidgetOwn.get(prefs, 53, WidgetOwn.COLON))
        }
        for (provider in listOf(
            AnalogWidgetProvider::class.java, SundialWidgetProvider::class.java, OrreryWidgetProvider::class.java,
            HourglassWidgetProvider::class.java, WeatherWidgetProvider::class.java
        )) {
            panel(54, provider) { activity ->
                assertEquals("what ${provider.simpleName} is asked", setOf(WidgetOwn.LOOK), spinners(activity).keys)
            }
        }
        // The one that follows the app is asked what the app's face
        // would be: on the dial, day or night and nothing else.
        panel(55, ClockWidgetProvider::class.java) { activity ->
            assertEquals(setOf(WidgetOwn.LOOK), spinners(activity).keys)
        }
        prefs.edit().putString(Prefs.FACE, Face.DIGITAL.key).commit()
        panel(55, ClockWidgetProvider::class.java) { activity ->
            assertEquals(setOf(WidgetOwn.LOOK, WidgetOwn.COLON), spinners(activity).keys)
        }
        prefs.edit().putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        panel(55, ClockWidgetProvider::class.java) { activity ->
            assertEquals(setOf(WidgetOwn.VIEW), spinners(activity).keys)
        }
        // And opened for no widget in particular it asks none of them.
        Robolectric.buildActivity(WidgetSettingsActivity::class.java).setup().use { c ->
            assertTrue(spinners(c.get()).isEmpty())
        }
        assertNotNull(context.resources.getStringArray(R.array.widget_view_values))
    }

    @Test
    fun `every choice has a name, and the names are in both languages`() {
        for ((entries, values) in listOf(
            R.array.widget_look_entries to R.array.widget_look_values,
            R.array.widget_view_entries to R.array.widget_view_values,
            R.array.widget_colon_entries to R.array.widget_colon_values
        )) {
            assertEquals(context.resources.getStringArray(values).size, context.resources.getStringArray(entries).size)
        }
        assertEquals(
            listOf(WidgetOwn.LOOK_FOLLOW, WidgetOwn.LOOK_DAY, WidgetOwn.LOOK_NIGHT),
            context.resources.getStringArray(R.array.widget_look_values).toList()
        )
        assertEquals(
            listOf(WidgetOwn.VIEW_FOLLOW) + Hemisphere.View.entries.map { it.key },
            context.resources.getStringArray(R.array.widget_view_values).toList()
        )
        assertEquals(
            listOf(WidgetOwn.COLON_STILL, WidgetOwn.COLON_BLINK, WidgetOwn.COLON_BREATHE),
            context.resources.getStringArray(R.array.widget_colon_values).toList()
        )
        val spanish = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("es")) }
        )
        assertEquals("Siempre de noche", spanish.resources.getStringArray(R.array.widget_look_entries)[2])
        assertEquals("Sobre el polo sur", spanish.resources.getStringArray(R.array.widget_view_entries)[2])
        assertEquals("Respiran", spanish.resources.getStringArray(R.array.widget_colon_entries)[2])
    }
}
