package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

/**
 * The light on the dial's own curve, on a dial of any shape.
 *
 * It was a round one on all of them: drawn before anything was cut to the
 * face, on a triangle it was a grey disc half as large again as the clock,
 * on the card behind it. Seen on a sheet of the shapes side by side, and
 * by nobody before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialDomeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun plain() {
        prefs.edit().clear().commit()
        PhoneZone.goHome()
    }

    private fun picture(shape: ClockView.DialShape, lit: Boolean, backwards: Boolean = false): Bitmap {
        val themed = androidx.appcompat.view.ContextThemeWrapper(context, R.style.Theme_WeirdClock)
        val v = ClockView(themed).apply {
            dialShape = shape
            mirrored = backwards
            handShadows = lit
            shadowLatitude = 40.0
            shadowLongitude = 0.0
            freezeAtForTest(Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 5, 21, 8, 0) }.timeInMillis)
            measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
            layout(0, 0, 600, 600)
        }
        return Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }

    /** How many points of [lit] have light or shade on them where there is no dial in [plain], a point or more off it; and how many of the dial's own are other than they were. */
    private fun spilt(plain: Bitmap, lit: Bitmap): Pair<Int, Int> {
        var off = 0
        var on = 0
        for (y in 1 until plain.height - 1) for (x in 1 until plain.width - 1) {
            if (plain.getPixel(x, y) == lit.getPixel(x, y)) continue
            if ((-1..1).all { dy -> (-1..1).all { dx -> Color.alpha(plain.getPixel(x + dx, y + dy)) == 0 } }) off++ else on++
        }
        return off to on
    }

    @Test
    fun `the light falls on the face, whatever shape it is, and on nothing else`() {
        for (shape in ClockView.DialShape.entries) for (backwards in listOf(false, true)) {
            val (off, on) = spilt(picture(shape, lit = false, backwards), picture(shape, lit = true, backwards))
            println("MEASURE the light on a ${shape.name.lowercase()}: $on points of the dial, and $off beside it")
            assertTrue("$shape: no light on it", on > 10_000)
            assertTrue("$shape: $off points beside the dial have its light", off == 0)
        }
    }

    /**
     * What there is to be seen of a side: the bevel along it, against the
     * dial just inside of it, at three places along it. More is lighter.
     */
    private fun along(sides: Int, corner: Float, side: Int, toward: Float, backwards: Boolean): List<Int> {
        val picture = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        DialDome.draw(Canvas(picture), 200f, 200f, 180f, 1f, toward, backwards, sides = sides, cornerDeg = corner)
        val inscribed = 180.0 * Math.cos(Math.PI / sides)
        val bearing = Math.toRadians(corner + (side + 0.5) * 360.0 / sides)
        val across = if (backwards) -1 else 1
        return listOf(-0.5, 0.0, 0.5).map { share ->
            val on = share * 180.0 * Math.sin(Math.PI / sides)
            fun at(out: Double): Int {
                val x = Math.sin(bearing) * out + Math.cos(bearing) * on
                val y = -Math.cos(bearing) * out + Math.sin(bearing) * on
                return Color.red(picture.getPixel((200 + across * x).toInt(), (200 + y).toInt()))
            }
            at(inscribed * 0.98) - at(inscribed * 0.92)
        }
    }

    @Test
    fun `the side that looks to the light is lit, the one that looks away is dark, and each is one thing from end to end`() {
        for ((sides, corner) in listOf(3 to 0f, 4 to 45f, 6 to 0f, 8 to 22.5f)) for (backwards in listOf(false, true)) for (lit in 0 until sides) {
            val toward = corner + (lit + 0.5f) * 360f / sides
            val bright = (0 until sides).map { along(sides, corner, it, toward, backwards) }
            if (lit == 0 && !backwards) println("MEASURE $sides sides, the light on the first: how much lighter each is than the dial, at three places along it: $bright")
            for (side in 0 until sides) assertTrue("$sides sides, the ${side}th from end to end: ${bright[side]}", bright[side].max() - bright[side].min() <= 6)
            assertTrue("$sides sides: the one in the light is no lighter than the dial: $bright", bright[lit].min() > 25)
            assertTrue("$sides sides: another is as light as the one in the light: $bright", (0 until sides).all { it == lit || bright[it].max() < bright[lit].min() })
            val back = (0 until sides).minBy { bright[it].sum() }
            val turned = Math.abs(((back - lit) * 360f / sides + 540f) % 360f - 180f)
            assertTrue("$sides sides: the darkest is $turned degrees round from the light", turned > 119f)
            assertTrue("$sides sides: none is darker than the dial: $bright", bright[back].max() < -8)
        }
    }

    /** The app and its widgets are painted with the one brush, and a dial with sides leaves it as it found it. */
    @Test
    fun `a round one is the same after one with sides as before it`() {
        fun round() = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also { DialDome.draw(Canvas(it), 100f, 100f, 90f, 1f, 30f) }
        val before = round()
        DialDome.draw(Canvas(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)), 100f, 100f, 90f, 1f, 30f, sides = 6)
        assertTrue("the light on it is another's", round().sameAs(before))
    }

    @Test
    fun `and on the widget's`() {
        // Where it is the middle of the morning now, for there to be a sun.
        val hour = Calendar.getInstance(TimeZone.getTimeZone("UTC")).get(Calendar.HOUR_OF_DAY)
        val east = (9 - hour + 36) % 24 - 12
        PhoneZone.move("GMT%+03d:00".format(east))
        for (shape in listOf(Prefs.SHAPE_CIRCLE, Prefs.SHAPE_TRIANGLE, Prefs.SHAPE_SQUARE, Prefs.SHAPE_HEXAGON, Prefs.SHAPE_OCTAGON)) {
            prefs.edit().clear().putString(Prefs.DIAL_SHAPE, shape).commit()
            val plain = WidgetRenderer.dialBitmap(context, 400)
            prefs.edit().putBoolean(Prefs.HAND_SHADOWS, true).commit()
            val (off, on) = spilt(plain, WidgetRenderer.dialBitmap(context, 400))
            println("MEASURE the light on a widget's $shape: $on points of the dial, and $off beside it")
            assertTrue("$shape: no light on it", on > 4_000)
            assertTrue("$shape: $off points beside the widget's dial have its light", off == 0)
        }
    }
}
