package com.em87.weirdclock

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import kotlin.math.max

/**
 * An alarm's name and when it is next going to ring: one after the other on
 * one line of writing where both fit, and the second under the first where
 * they do not.
 *
 * It was a row, and a row gives the first of its words all it asks for and
 * the second what is left. "Add a label…", which every alarm without a name
 * says, left a phone on the digits room for the word "in"; and a morning
 * stood down, "today at 9:00 · then tomorrow at 9:00", never fitted at all.
 *
 * A name longer than the whole card is still cut: it is somebody's own, and
 * they know how it goes on. When it rings is not.
 */
class NameLine @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    /** Whether they stand one under another, the last time they were measured. */
    private var under = false

    private val written get() = (0 until childCount).map(::getChildAt).filter { it.visibility != View.GONE }
    private val View.after get() = (layoutParams as MarginLayoutParams).marginEnd

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE / 2
        else MeasureSpec.getSize(widthMeasureSpec)
        val high = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val words = written
        for (word in words) word.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), high)
        // The gap after the last of them is nobody's.
        val beside = words.sumOf { it.measuredWidth } + words.dropLast(1).sumOf { it.after }
        under = beside > room
        val wide = if (under) words.maxOf { it.measuredWidth } else beside
        val tall = if (under) words.sumOf { it.measuredHeight }
        else (words.maxOfOrNull { it.baseline } ?: 0) + (words.maxOfOrNull { it.measuredHeight - it.baseline } ?: 0)
        setMeasuredDimension(resolveSize(wide, widthMeasureSpec), resolveSize(tall, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val words = written
        val line = words.maxOfOrNull { it.baseline } ?: 0
        var x = 0
        var y = 0
        for (word in words) {
            val top = if (under) y else line - word.baseline
            val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - x - word.measuredWidth else x
            word.layout(left, top, left + word.measuredWidth, top + word.measuredHeight)
            if (under) y += word.measuredHeight else x += word.measuredWidth + max(0, word.after)
        }
    }

    override fun generateLayoutParams(attrs: AttributeSet?): LayoutParams = MarginLayoutParams(context, attrs)
    override fun generateDefaultLayoutParams(): LayoutParams = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
    override fun generateLayoutParams(p: LayoutParams): LayoutParams = MarginLayoutParams(p)
    override fun checkLayoutParams(p: LayoutParams?): Boolean = p is MarginLayoutParams
}
