package com.em87.weirdclock

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Something worked out for each of a long row of points, none of which
 * waits for another, done by as many of the phone's processors as will
 * help and over when it is all done.
 *
 * For painting the world: a quarter of a million points of up to five
 * discs, on the thread that draws, since the frame it is for is waiting.
 * That is every few degrees of a turn when the ball is what is looked at, and
 * all at once on coming back to a world that has been sent its cloud and
 * its lights while another card was in front of it.
 */
object Strips {

    /** How many go at it besides whoever asked. */
    private val HELPERS = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(0, 3)

    /** How many pieces the row is cut into: enough that nobody waits long for the last of them. */
    private const val PIECES = 16

    private val helpers by lazy {
        ThreadPoolExecutor(HELPERS, HELPERS, 5L, TimeUnit.SECONDS, LinkedBlockingQueue()) { work ->
            Thread(work, "strips").apply { isDaemon = true }
        }.apply { allowCoreThreadTimeOut(true) }
    }

    /**
     * [work] on all of the row from nought to [count], a stretch at a time:
     * from the first number it is given up to and not including the second.
     *
     * A piece is taken by whoever is free, the one who asked among them,
     * so that a helper kept busy elsewhere is not waited for: only a
     * piece that somebody has begun is.
     */
    fun over(count: Int, work: (from: Int, until: Int) -> Unit) {
        val next = AtomicInteger()
        val undone = CountDownLatch(PIECES)
        val hand = Runnable {
            var piece = next.getAndIncrement()
            while (piece < PIECES) {
                try {
                    work((count.toLong() * piece / PIECES).toInt(), (count.toLong() * (piece + 1) / PIECES).toInt())
                } finally {
                    undone.countDown()
                }
                piece = next.getAndIncrement()
            }
        }
        repeat(HELPERS) { helpers.execute(hand) }
        hand.run()
        undone.await()
    }
}
