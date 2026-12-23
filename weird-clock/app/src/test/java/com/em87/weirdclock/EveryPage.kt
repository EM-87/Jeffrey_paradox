package com.em87.weirdclock

import android.os.Looper
import android.view.ViewGroup
import androidx.viewpager2.widget.ViewPager2
import org.junit.Assert.assertEquals
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * This screen, once every page of it is made and in the pager's row.
 *
 * The app opens on the clock and makes the pages either side of it after,
 * one thing to a frame — see [ClockFirstTest]. Left to itself Robolectric
 * hands its frames over back to back, and they are all there by the time a
 * test gets hold of the screen. With the frames at a phone's pace they
 * come as they do on a phone, and a test that starts from a screen
 * standing still waits for them here.
 */
internal fun MainActivity.withEveryPage(): MainActivity = apply {
    val pager = findViewById<ViewPager2>(R.id.pager)
    val row = pager.getChildAt(0) as ViewGroup
    val all = pager.adapter!!.itemCount
    repeat(60) { if (row.childCount < all) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
    assertEquals("not every page is made", all, row.childCount)
}
