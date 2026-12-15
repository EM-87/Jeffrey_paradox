package com.em87.weirdclock

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * A frame some of whose children stand on one half of it, the left or the
 * right, measured at that half of whatever width it has, every time it is
 * measured.
 *
 * They used to be given their half in pixels, worked out once from the
 * width the screen had then; and on a phone just turned on its side that
 * is the width with the navigation bar still in it. The bars went, the
 * screen widened, and the halves stayed halves of the narrower screen: a
 * strip down the middle of the world's desk, the dial off its half, and
 * the month beside the alarms peeking in at the edge of the digits. Two
 * halves of an odd width, each rounded down, left a pixel between them.
 *
 * So the half at the start is the width halved and rounded down and the
 * half at the end the rest of it, each time: they meet, and they reach
 * both edges.
 */
open class HalvesLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    /** How a child stands on a half: [gravity] says which, and where on it up and down. */
    class Half(gravity: Int, height: Int = ViewGroup.LayoutParams.MATCH_PARENT) :
        FrameLayout.LayoutParams(0, height, gravity)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val inside = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        for (i in 0 until childCount) {
            val half = getChildAt(i).layoutParams as? Half ?: continue
            val atTheEnd = (half.gravity and Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) == Gravity.END
            half.width = if (atTheEnd) inside - inside / 2 else inside / 2
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
