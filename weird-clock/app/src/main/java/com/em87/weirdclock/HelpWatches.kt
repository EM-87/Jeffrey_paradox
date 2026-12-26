package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.widget.FrameLayout
import kotlin.math.min

/**
 * The two watches on the help's stage, one at a time as they are on their
 * cards: the stopwatch and the countdown, each worked by its own pushers —
 * see [Chronograph] and [Countdown] — with nobody's race in them and nothing
 * to ring.
 */
@SuppressLint("ViewConstructor")
internal class HelpWatches(context: Context, private val prefs: SharedPreferences) : FrameLayout(context) {

    private val run = Chronograph { SystemClock.uptimeMillis() }
    private val count = Countdown({ SystemClock.uptimeMillis() }, FIVE_MINUTES)

    /** What each had before it was put back to nought, which its crown brings back. */
    private var lastRun = 0L
    private var goneShown = false

    private val stopwatch = watch().also {
        it.chronoProvider = { run.elapsed() }
        it.chronoLaps = true
        it.secondThoughts = { lastRun > 0L }
        it.onChronoStartStop = { it.chronoRunning = run.startOrStop() }
        it.onChronoReset = { if (run.running) it.recordLap() else clear() }
        it.onCrownTap = { _ -> bringBack() }
    }

    private val timer = watch().also {
        it.chronoProvider = { count.remaining() }
        it.bezelBeads = true
        it.chronoTotal = { count.totalMs }
        it.onChronoAdjusted = { ms -> if (!count.running) count.setTo(ms) }
        it.onChronoStartStop = {
            count.startOrStop()
            told()
        }
        it.onChronoReset = {
            count.reset()
            told()
        }
        it.secondReadout = { if (count.running && goneShown) count.totalMs - count.remaining() else null }
        it.onCrownTap = { _ -> goneShown = !goneShown }
    }

    init {
        // One beside the other, as their cards are: a swipe goes to the one that side.
        stopwatch.onHorizontalSwipe = { fingerRight -> if (!fingerRight) show(timer); true }
        timer.onHorizontalSwipe = { fingerRight -> if (fingerRight) show(stopwatch); true }
        addView(timer)
        addView(stopwatch)
        show(stopwatch)
    }

    /** One of them, dressed as the clock's own are: with hands, with a screen in it, or of rings and a bar. */
    private fun watch(): ClockView = GestureHelp.dressed(context, prefs).apply {
        shakeDropEnabled = false
        showDate = false
        showDigitalReadout = true
        footDp = 0f
        chronoButtons = true
        fastHand = DialSettings.fastHand(prefs)
        lcdChrono = !Face.of(prefs).hands
        flatChrono = Face.of(prefs).chartsItsChronographs
    }

    /**
     * Each of them taller than the stage and going off the top of it, and no
     * wider than leaves room under its dial for what is read there: the
     * reading, and the laps, which are for a finger too.
     */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val h = MeasureSpec.getSize(heightSpec)
        val wide = MeasureSpec.makeMeasureSpec(min(w, (h * WIDE).toInt()), MeasureSpec.EXACTLY)
        val tall = MeasureSpec.makeMeasureSpec((h * TALL).toInt(), MeasureSpec.EXACTLY)
        for (one in arrayOf(stopwatch, timer)) one.measure(wide, tall)
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (one in arrayOf(stopwatch, timer)) {
            val left = (width - one.measuredWidth) / 2
            one.layout(left, height - one.measuredHeight, left + one.measuredWidth, height)
            one.overTop = one.measuredHeight - height
        }
    }

    /** A place on the watch that is shown, on the stage it is shown on. */
    private fun here(on: Spot) = Spot(on.x + shown.left, on.y + shown.top)

    /** The one that is on the stage. */
    internal var shown: ClockView = stopwatch
        private set

    private fun show(watch: ClockView) {
        shown = watch
        for (one in arrayOf(stopwatch, timer)) one.visibility = if (one === watch) VISIBLE else INVISIBLE
        // The buttons stand up on the one that has come.
        watch.chronoButtons = true
    }

    private fun told() {
        timer.chronoSettable = !count.running
        timer.chronoRunning = count.running
        timer.invalidate()
    }

    private fun clear() {
        val was = run.elapsed()
        if (was > 0L) lastRun = was
        run.reset()
        stopwatch.chronoRunning = false
        stopwatch.clearLaps()
        stopwatch.glideChronoTo(was, 0L)
    }

    private fun bringBack() {
        if (lastRun <= 0L || run.running || run.elapsed() != 0L) return
        run.restore(lastRun, 0L, false)
        stopwatch.glideChronoTo(0L, lastRun)
    }

    /** Both put back: the stopwatch reading [ms], and the countdown at five minutes and stopped. */
    private fun fresh(ms: Long = 0L) {
        run.reset()
        run.accumMs = ms
        lastRun = 0L
        stopwatch.clearLaps()
        stopwatch.chronoRunning = false
        count.reset()
        count.setTo(FIVE_MINUTES)
        goneShown = false
        told()
        show(stopwatch)
    }

    /** For the tests, and for the words to be true: what each of them reads. */
    internal val runMs: Long get() = run.elapsed()
    internal val leftMs: Long get() = count.remaining()
    internal val going: Boolean get() = if (shown === timer) count.running else run.running
    internal val gone: Boolean get() = count.running && goneShown

    fun stand(): GestureHelp.Stand = GestureHelp.Stand(
        this,
        listOf(
            GestureHelp.Gesture("start", R.string.help_start, R.string.help_start_words) {
                tap { here(shown.spotOfPusher(1)) }
                rest(2400)
                tap { here(shown.spotOfPusher(1)) }
                rest(900)
                tap { here(shown.spotOfPusher(2)) }
                rest(1500)
            },
            GestureHelp.Gesture("lap", R.string.help_lap, R.string.help_lap_words, before = {
                fresh(74_310L)
                stopwatch.chronoRunning = run.startOrStop()
            }) {
                rest(500)
                repeat(3) {
                    tap { here(shown.spotOfPusher(2)) }
                    rest(900)
                }
                tap { here(shown.spotOfLaps()) }
                rest(1900)
                tap { here(shown.middle()) }
                rest(900)
            },
            GestureHelp.Gesture("crown", R.string.help_crown, R.string.help_crown_words, before = { fresh(83_200L) }) {
                rest(300)
                tap { here(shown.spotOfPusher(2)) }
                rest(1500)
                tap { here(shown.spotOfPusher(3)) }
                rest(2200)
            },
            GestureHelp.Gesture("wind", R.string.help_wind, R.string.help_wind_words, before = { show(timer) }) {
                drag(2000) { GestureScript.round(here(shown.middle()), here(shown.spotToWind()), 90f) }
                rest(900)
                tap { here(shown.spotOfPusher(1)) }
                rest(1800)
                tap { here(shown.spotOfPusher(3)) }
                rest(2400)
            },
            GestureHelp.Gesture("aside", R.string.help_aside, R.string.help_aside_words) {
                fun at(x: Float) = Spot(width * x, height * 0.88f)
                drag(260) { GestureScript.thrown(at(0.70f), at(0.24f)) }
                rest(1500)
                drag(260) { GestureScript.thrown(at(0.30f), at(0.76f)) }
                rest(1300)
            },
            GestureHelp.Gesture("keys", R.string.help_keys, R.string.help_keys_words) {
                once(500, GestureScript.Sign.KEY_UP) { stopwatch.onChronoStartStop?.invoke() }
                rest(1800)
                once(500, GestureScript.Sign.KEY_DOWN) { stopwatch.onChronoReset?.invoke() }
                rest(1400)
                once(500, GestureScript.Sign.KEY_UP) { stopwatch.onChronoStartStop?.invoke() }
                rest(1200)
            }
        )
    ) { fresh() }

    private companion object {
        const val FIVE_MINUTES = 5 * 60_000L

        /** A watch on the stage, against how tall the stage is. */
        const val WIDE = 0.68f
        const val TALL = 1.12f
    }
}
