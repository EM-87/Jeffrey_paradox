package com.em87.weirdclock

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.preference.PreferenceViewHolder
import androidx.preference.SeekBarPreference

/**
 * A slider whose number is a length of time in tenths of a second, and
 * which says it beside itself in seconds — "1.5 s", "1,5 s" — where the
 * plain slider would say "15". The blink's length, as wide as the slider
 * for the seconds between beeps — see [Prefs.COLON_TENTHS].
 *
 * The plain slider writes its own number into that place whenever it
 * moves, so it is told not to have one, and this writes the seconds there
 * instead: when the row is drawn, and on every change as the thumb moves.
 */
class SecondsBarPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SeekBarPreference(context, attrs) {

    /** Where the seconds are said, as the row was last drawn. */
    private var said: TextView? = null

    init {
        showSeekBarValue = false
        updatesContinuously = true
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        said = (holder.findViewById(androidx.preference.R.id.seekbar_value) as? TextView)?.also {
            it.visibility = View.VISIBLE
            it.text = seconds(context, value)
        }
    }

    override fun callChangeListener(newValue: Any?): Boolean {
        val taken = super.callChangeListener(newValue)
        if (taken && newValue is Int) said?.text = seconds(context, newValue)
        return taken
    }

    companion object {
        /** [tenths] of a second, written in seconds the way the phone writes numbers: no point where there is no tenth. */
        fun seconds(context: Context, tenths: Int): String {
            val locale = context.resources.configuration.locales[0]
            val number = java.text.NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = 0
                maximumFractionDigits = 1
            }
            return number.format(tenths / 10.0) + " s"
        }
    }
}
