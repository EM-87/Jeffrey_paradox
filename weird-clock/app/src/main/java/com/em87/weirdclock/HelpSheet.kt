package com.em87.weirdclock

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A sheet of the clock's coming up from the foot of the help's stage, with no
 * more in it than its head: what it is of, and what it has. Words that say
 * that something opens are not to be taken on trust.
 *
 * It comes up by the clock and not by the system's animations, which are off
 * on the phone this was written for.
 */
internal class HelpSheet(context: Context) : LinearLayout(context) {

    private val density = resources.displayMetrics.density
    private val named = TextView(context).apply {
        textSize = 18f
        setTextColor(context.getColor(R.color.text_primary))
    }

    /** What is under its name: the clocks of an alarm, the row that adds something to a day. */
    val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    private var moving: HandClocked? = null

    init {
        orientation = VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(20))
        setBackgroundResource(R.drawable.sheet_background)
        elevation = dp(12).toFloat()
        addView(named)
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, dp(76)))
        visibility = INVISIBLE
    }

    private fun dp(v: Int): Int = (v * density).toInt()

    /** Puts it on [stage], shut, at the foot of it. */
    fun on(stage: FrameLayout) = stage.addView(
        this, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
    )

    val open: Boolean get() = visibility == VISIBLE

    fun open(name: CharSequence) {
        named.text = name
        visibility = VISIBLE
        moving?.cancel()
        // Its height is not known till it has been laid out with what is in it now.
        moving = HandClocked(COMES_MS) { t -> translationY = height.coerceAtLeast(1) * (1f - GestureScript.eased(t)) }.also { it.start() }
        translationY = resources.displayMetrics.heightPixels.toFloat()
    }

    fun shut() {
        moving?.cancel()
        visibility = INVISIBLE
    }

    private companion object {
        const val COMES_MS = 280L
    }
}
