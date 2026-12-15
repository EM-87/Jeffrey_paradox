package com.em87.weirdclock

import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What has fallen off the dial, on a phone turned over.
 *
 * The pieces lying in the case are kept in the view's own pixels, and the
 * dial is drawn round the middle of the view as large as its shorter side
 * allows. Turned on its side, the view is another shape: its middle moves
 * and the dial is another size, and the pieces were left where they had
 * been — outside the new case, and the old dial's size. Carried with the
 * dial instead, as they already are when the dial is pinched larger: each
 * as far round and as far out as it was, at the dial's new size.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DebrisTurnedTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun lay(dial: ClockView, w: Int, h: Int) {
        dial.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        dial.layout(0, 0, w, h)
    }

    /** Where each piece is, as a share of the dial: across and down from its middle, over its radius. */
    private fun shares(dial: ClockView): List<Pair<Float, Float>> {
        val r = dial.dialRadiusForTest()
        return dial.debrisForTest().map { (it.x - dial.width / 2f) / r to (it.y - dial.height / 2f) / r }
    }

    @Test
    fun `turned over, what has fallen stays where it lay in the case`() {
        val dial = ClockView(context)
        lay(dial, 1080, 2000)
        dial.knockHandsOff()
        val before = shares(dial)
        val lengths = dial.debrisForTest().map { it.halfLen / dial.dialRadiusForTest() }
        assertTrue("nothing fell", before.isNotEmpty())
        lay(dial, 2000, 1080)
        val after = shares(dial)
        println("MEASURE upright " + before.joinToString { "(%.3f, %.3f)".format(it.first, it.second) } +
            "; on its side " + after.joinToString { "(%.3f, %.3f)".format(it.first, it.second) })
        for ((was, now) in before.zip(after)) {
            assertEquals("across", was.first, now.first, 1e-4f)
            assertEquals("down", was.second, now.second, 1e-4f)
        }
        for ((was, now) in lengths.zip(dial.debrisForTest().map { it.halfLen / dial.dialRadiusForTest() })) {
            assertEquals("the dial's size", was, now, 1e-4f)
        }
        // And a shape whose shorter side is shorter: a smaller dial, with
        // the pieces smaller in it and as far out.
        lay(dial, 1300, 900)
        for ((was, now) in before.zip(shares(dial))) {
            assertEquals("across, smaller", was.first, now.first, 1e-4f)
            assertEquals("down, smaller", was.second, now.second, 1e-4f)
        }
        for ((was, now) in lengths.zip(dial.debrisForTest().map { it.halfLen / dial.dialRadiusForTest() })) {
            assertEquals("the smaller dial's size", was, now, 1e-4f)
        }
    }
}
