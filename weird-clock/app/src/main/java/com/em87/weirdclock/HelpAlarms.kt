package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.sin

/**
 * The alarms on the help's stage: the list, with the examples a new clock
 * comes with — see [AlarmExamples] — on the same cards, carried by the same
 * hand — see [AlarmDrag]; the clocks of the one that is opened, as they are at
 * the head of its sheet; and one ringing, with what stops it. None of them is
 * anybody's, and none of them rings.
 */
@SuppressLint("ViewConstructor")
internal class HelpAlarms(context: Context, prefs: SharedPreferences) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val alarms = ArrayList<Alarm>()
    private val theme = GestureHelp.themeOf(context, prefs)

    /** The one opened, or null: what a tap on a card does. */
    internal var opened: Alarm? = null
        private set

    /** Whether the one that rings goes on ringing. */
    internal var ringing = false
        private set

    private val cards = AlarmCards(
        host = context,
        prefs = prefs,
        alarms = alarms,
        dialTheme = { theme },
        hoursOnDial = { DialSettings.hoursOnDial(prefs) },
        dialShape = { DialSettings.dialShape(prefs) },
        onToggled = { alarm, on -> alarm.enabled = on },
        onOpen = { alarm -> open(alarm) }
    )

    private val list = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = cards.adapter
        setPadding(dp(10), dp(10), dp(10), dp(10))
        clipToPadding = false
        overScrollMode = OVER_SCROLL_NEVER
        ItemTouchHelper(AlarmDrag(alarms, cards.adapter)).attachToRecyclerView(this)
    }

    private val sheet = HelpSheet(context)

    private val bell = ImageView(context).apply {
        setImageResource(R.drawable.ic_alarm_clock)
        setColorFilter(theme.numeral)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val slide = SlideToStopView(context).apply { onSlid = { ringing = false } }
    private val ring = FrameLayout(context).apply {
        setBackgroundColor(theme.face)
        addView(bell, LayoutParams(dp(96), dp(96), Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL).apply { bottomMargin = dp(70) })
        addView(slide, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            setMargins(dp(20), 0, dp(20), dp(28))
        })
    }

    init {
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        sheet.on(this)
        addView(ring, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun dp(v: Int): Int = (v * density).toInt()

    private fun open(alarm: Alarm) {
        opened = alarm
        sheet.row.removeAllViews()
        for ((hour, minute) in alarm.allTimes()) {
            sheet.row.addView(
                cards.miniFace(hour, minute, sky = true),
                LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginEnd = dp(8) }
            )
        }
        sheet.open(alarm.label)
    }

    private fun shut() {
        opened = null
        sheet.shut()
    }

    private val shaking = object : Runnable {
        override fun run() {
            bell.rotation = if (ringing) sin(SystemClock.uptimeMillis() / 1000f * 40f) * 14f else 0f
            if (ringing) postOnAnimation(this)
        }
    }

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    private fun fresh() {
        shut()
        ringing = false
        ring.visibility = INVISIBLE
        val some = AlarmExamples.list(context).take(MOST)
        // Two of them on, so that a switch is seen to be one.
        some.forEachIndexed { i, alarm -> alarm.enabled = i % 2 == 0 }
        alarms.clear()
        alarms.addAll(some)
        cards.adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
    }

    /** The middle of the card at [place], where there is no switch and no clock. */
    private fun card(place: Int): Spot {
        val holder = list.findViewHolderForAdapterPosition(place)?.itemView ?: return Spot(width / 2f, height / 2f)
        return Spot(holder.left + holder.width * 0.55f, holder.top + holder.height * 0.5f)
    }

    /** For the tests: the list as it stands. */
    internal fun orderForTest(): List<Int> = alarms.map { it.id }

    fun stand(): GestureHelp.Stand = GestureHelp.Stand(
        this,
        listOf(
            GestureHelp.Gesture("open", R.string.help_open, R.string.help_open_words) {
                tap { card(0) }
                rest(2800)
            },
            GestureHelp.Gesture("order", R.string.help_order, R.string.help_order_words) {
                drag(2600) {
                    val from = card(0)
                    val to = card(1)
                    val way = GestureScript.along(from, Spot(to.x, to.y + (to.y - from.y) * 0.12f));
                    // Held till it lifts, and only then carried.
                    { t: Float -> if (t < HELD) from else way((t - HELD) / (1f - HELD)) }
                }
                rest(1600)
            },
            GestureHelp.Gesture("stop", R.string.help_stop, R.string.help_stop_words, before = {
                ringing = true
                ring.visibility = VISIBLE
                postOnAnimation(shaking)
            }) {
                fun at(x: Float) = Spot(slide.left + slide.width * x, slide.top + slide.height / 2f)
                rest(900)
                drag(1300) { GestureScript.along(at(0.12f), at(0.94f)) }
                rest(1600)
            }
        )
    ) { fresh() }

    private companion object {
        /** How many of the examples there is room for, and to spare. */
        const val MOST = 4

        /** How much of the carrying is holding. */
        const val HELD = 0.36f
    }
}
