package com.em87.weirdclock

import android.os.SystemClock
import android.view.Choreographer

/**
 * Something that moves for a while: [step] is told how far through its
 * time it is, nought to one, once a frame, and [ended] when it is over.
 *
 * By the phone's own clock, and not a ValueAnimator. Everything built on
 * one is multiplied by the system's animator duration scale, and on the
 * phone this is written for that is off: every duration is nought and the
 * thing is at its far end on the first frame. The slide that stops an
 * alarm, the sheets and the cards have kept clear of it since the
 * beginning; five things written later did not, and there each was a
 * jump — the world coming in over its dial, the sky pushed out to its
 * calendar, the stage settling on its spring, a drum thrown, the digits'
 * size after a pinch. "No hay animación de entrada al modo calendario en
 * el orrery, sí que da un salto violento": it was exactly that, and was
 * taken for a curve too steep.
 *
 * [afterMs] is how long it waits first, still. Cancelled, it stops where
 * it is and [ended] is not told.
 */
class HandClocked(
    val lastsMs: Long,
    private val afterMs: Long = 0L,
    private val ended: () -> Unit = {},
    private val step: (Float) -> Unit
) : Choreographer.FrameCallback {

    /** Whether it is on its way, the wait included. */
    var running = false
        private set

    private var beganAt = 0L

    fun start() {
        beganAt = SystemClock.uptimeMillis()
        running = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun cancel() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        at(SystemClock.uptimeMillis() - beganAt - afterMs)
    }

    /** Where it is [ms] into its time: told, and gone on with or ended. */
    private fun at(ms: Long) {
        if (ms < lastsMs) {
            if (ms >= 0L) step(ms.toFloat() / lastsMs)
            // Asked after the step, which may have stopped it.
            if (running) Choreographer.getInstance().postFrameCallback(this)
        } else {
            step(1f)
            if (!running) return
            running = false
            ended()
        }
    }

    /** For the tests: stood at [ms] into its time, a frame in a test being no frame of a phone's. */
    internal fun standAtForTest(ms: Long) = step((ms.toFloat() / lastsMs).coerceIn(0f, 1f))
}
