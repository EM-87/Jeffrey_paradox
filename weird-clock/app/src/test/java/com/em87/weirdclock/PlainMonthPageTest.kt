package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/**
 * The month behind the digits: numbers, and nothing of the sky.
 *
 * Asked for from a phone: on the digital clock's calendar, take away the
 * moons and the marks for what the sky is doing, and give the days' own
 * digits more presence. The page under the dial keeps its moons and so
 * does the one under the sundial; the digits' is a table.
 *
 * Looked at as a picture, in the squares themselves: under each number,
 * where the moon was, there is nothing; and the number is larger and
 * stands in the middle of its square.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlainMonthPageTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val w = 1000
    private val h = 1600

    /** The middle of August 2026: thirty-one days, the Perseids on the twelfth, an eclipse the same day. */
    private val august: Long =
        Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Before
    fun then() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
        TimeKeeper.standingAtForTest = august
        // The page grows out of the year for its first quarter of a
        // second, and it counts that from when the phone was switched
        // on — which here was a tenth of a second ago.
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2))
    }

    @After
    fun now() {
        TimeKeeper.standingAtForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    private fun page(sky: Boolean, dress: CalendarPageView.() -> Unit = {}): CalendarPageView =
        CalendarPageView(context).apply {
            theme = ClockThemes.MIDNIGHT
            showsSky = sky
            // Something in the sky on four days of the month, so that
            // "no marks" is said of a month that has some.
            skyDays = mapOf(
                3 to SkyEvents.Kind.METEORS, 12 to SkyEvents.Kind.SOLAR_ECLIPSE,
                20 to SkyEvents.Kind.OPPOSITION, 28 to SkyEvents.Kind.LUNAR_ECLIPSE
            )
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }

    private fun shoot(view: View, name: String? = null): Bitmap {
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${w}x$h")
        }
        return map
    }

    // The grid, as the page lays it out: seven columns between six
    // hundredths of the width and ninety-four, six rows between nineteen
    // hundredths of the height and eighty-eight.
    private val gridLeft = w * 0.06f
    private val cellW = (w * 0.94f - w * 0.06f) / 7f
    private val gridTop = h * 0.19f
    private val cellH = (h * 0.88f - h * 0.19f) / 6f

    /** The square of [day] of August 2026, which begins on a Saturday in a week begun on Sunday. */
    private fun square(day: Int): IntArray {
        val slot = 6 + day - 1
        val left = (gridLeft + cellW * (slot % 7)).toInt()
        val top = (gridTop + cellH * (slot / 7)).toInt()
        return intArrayOf(left, top, (left + cellW).toInt(), (top + cellH).toInt())
    }

    /** The rows of [day]'s square, from [from] to [to] of the way down it, that have ink in them. */
    private fun inkRows(map: Bitmap, day: Int, from: Float = 0f, to: Float = 1f): List<Int> {
        val (left, top, right, bottom) = square(day)
        val ground = map.getPixel(left + 2, top + 2)
        val rows = ArrayList<Int>()
        for (y in (top + (bottom - top) * from).toInt() until (top + (bottom - top) * to).toInt()) {
            var ink = false
            for (x in left until right) {
                if (map.getPixel(x, y) != ground) { ink = true; break }
            }
            if (ink) rows += y
        }
        return rows
    }

    @Test
    fun `under each number there is nothing, where the moon was`() {
        val sky = shoot(page(sky = true), "month-with-the-sky")
        val plain = shoot(page(sky = false), "month-plain")
        var moons = 0
        for (day in 1..31) {
            // The bottom fifth of the square: under a number of either
            // size, and where the lower half of every moon is.
            if (inkRows(sky, day, 0.80f, 0.98f).isNotEmpty()) moons++
            assertEquals("rows of ink under the $day on the plain page", emptyList<Int>(), inkRows(plain, day, 0.80f, 0.98f))
        }
        assertEquals("days with a moon under them on the page with the sky", 31, moons)
    }

    @Test
    fun `and no mark for what the sky is doing - the plain page is the same whatever it is doing`() {
        val busy = shoot(page(sky = false))
        val quiet = shoot(page(sky = false) { skyDays = emptyMap() })
        assertTrue("the plain page shows what the sky is doing", busy.sameAs(quiet))
        // Which is not so of the page that has a sky.
        val marked = shoot(page(sky = true))
        val unmarked = shoot(page(sky = true) { skyDays = emptyMap() })
        assertTrue("the page with the sky does not show what it is doing either", !marked.sameAs(unmarked))
    }

    @Test
    fun `the days' numbers are larger, and in the middle of their squares`() {
        val sky = shoot(page(sky = true))
        val plain = shoot(page(sky = false))
        // The eighth, a day with nothing on it but its number — and on
        // the page with the sky, its moon, which is lower down.
        val day = 8
        val (_, top, _, bottom) = square(day)
        val small = inkRows(sky, day, 0f, 0.62f)
        val large = inkRows(plain, day)
        val smallTall = small.last() - small.first() + 1
        val largeTall = large.last() - large.first() + 1
        val middle = (large.first() + large.last()) / 2f
        val centre = (top + bottom) / 2f
        val smallMiddle = (small.first() + small.last()) / 2f
        println(
            "MEASURE the 8 of August: %d px tall with the sky, %d px without; its middle %.0f px above the middle of its square with, %.0f without"
                .format(smallTall, largeTall, centre - smallMiddle, centre - middle)
        )
        assertTrue("the number is $largeTall px tall where it was $smallTall", largeTall >= smallTall * 1.3f)
        assertTrue("the number's middle is ${centre - middle} px from the middle of its square", kotlin.math.abs(centre - middle) < cellH * 0.04f)
        assertTrue("with a moon under it the number stands higher", centre - smallMiddle > cellH * 0.05f)
        // And two digits side by side still stand inside the ring round
        // today, which is the fifteenth: the ring is the widest thing in
        // the square and nothing of the number is outside it.
        val today = square(15)
        val ground = plain.getPixel(today[0] + 2, today[1] + 2)
        var leftmost = today[2]
        var rightmost = today[0]
        for (y in today[1] until today[3]) {
            for (x in today[0] until today[2]) {
                if (plain.getPixel(x, y) != ground) {
                    if (x < leftmost) leftmost = x
                    if (x > rightmost) rightmost = x
                }
            }
        }
        val ring = minOf(cellW, cellH) * 0.40f
        val cx = (today[0] + today[2]) / 2f
        assertTrue("today's square has ink from $leftmost to $rightmost, outside its ring", leftmost >= cx - ring - 4 && rightmost <= cx + ring + 4)
    }

    @Test
    fun `what else a day can carry is still there - a reminder, a birthday, a cycle`() {
        val bare = shoot(page(sky = false))
        val dressed = shoot(
            page(sky = false) {
                morningDays = setOf(17)
                eveningDays = setOf(17, 18)
                birthday = 819
                cyclePhases = mapOf(20 to Cycle.Phase.PERIOD, 21 to Cycle.Phase.PREDICTED)
                pastStyle = CalendarPageView.PastStyle.CROSS
            },
            "month-plain-dressed"
        )
        fun rowsChanged(day: Int): List<Int> {
            val (left, top, right, bottom) = square(day)
            return (top until bottom).filter { y ->
                (left until right).any { x -> bare.getPixel(x, y) != dressed.getPixel(x, y) }
            }
        }
        // Two reminders, a birthday, two days of a cycle, and a day that
        // is over and crossed off.
        for (day in listOf(17, 18, 19, 20, 21, 2)) {
            assertTrue("nothing was drawn on the $day", rowsChanged(day).isNotEmpty())
        }
        assertEquals("and something on a day with nothing on it", emptyList<Int>(), rowsChanged(25))
        // The cycle's bar is under the number and not through it, and the
        // reminder's dot over it and not on it: the rows each is on are
        // clear of the rows the number is on.
        val number = inkRows(bare, 20)
        val bar = rowsChanged(20)
        assertTrue("the cycle's bar (${bar.first()}..${bar.last()}) is across the number (${number.first()}..${number.last()})", bar.first() > number.last())
        val seventeen = inkRows(bare, 17)
        val dot = rowsChanged(17)
        assertTrue("the reminder's dot (${dot.first()}..${dot.last()}) is on the number (${seventeen.first()}..${seventeen.last()})", dot.last() < seventeen.first())
        val nineteen = inkRows(bare, 19)
        val star = rowsChanged(19)
        assertTrue("the birthday's star (${star.first()}..${star.last()}) is on the number (${nineteen.first()}..${nineteen.last()})", star.last() < nineteen.first())
    }

    @Test
    fun `the digits' page is the plain one, and the dial's and the sundial's keep their sky`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL, Face.SUNDIAL)) {
            PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .commit()
            AlarmStore.forget()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                app.goToForTest(Card.CALENDAR)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
                val page = app.calendarViewForTest()
                assertTrue("$face has no month page", page != null)
                assertEquals("the sky on the month page of $face", face != Face.DIGITAL, page!!.showsSky)
            }
        }
    }
}
