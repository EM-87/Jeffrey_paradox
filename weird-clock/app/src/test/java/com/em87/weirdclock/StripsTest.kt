package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicIntegerArray

/** A row shared out among the phone's processors: all of it, once, by more than one, and waiting for nobody who has not begun. */
class StripsTest {

    @Test
    fun `every point is done once, and all of them by the time it is over`() {
        for (count in listOf(0, 1, 3, 15, 16, 17, 97, 1_000, 128 * 128, 512 * 512)) {
            val done = AtomicIntegerArray(maxOf(count, 1))
            Strips.over(count) { from, until -> for (at in from until until) done.incrementAndGet(at) }
            assertEquals("$count points, and not each of them once", count, (0 until count).count { done.get(it) == 1 })
        }
    }

    /** Two pieces that cannot end until both have been begun: one pair of hands would wait for ever. */
    @Test
    fun `more than one processor goes at it`() {
        if (Runtime.getRuntime().availableProcessors() < 2) return
        val both = CountDownLatch(2)
        var met = 0
        Strips.over(16) { _, _ ->
            both.countDown()
            if (both.await(10, TimeUnit.SECONDS)) synchronized(this) { met++ }
        }
        assertEquals("the pieces were done one after another", 16, met)
    }

    /** A piece somebody else has begun is waited for, however long they are about it: a world with a strip missing is no world. */
    @Test
    fun `nobody goes on before the last piece is done`() {
        if (Runtime.getRuntime().availableProcessors() < 2) return
        val asked = Thread.currentThread()
        val helped = CountDownLatch(1)
        val done = AtomicIntegerArray(16)
        Strips.over(16) { from, until ->
            if (Thread.currentThread() === asked) {
                helped.await(10, TimeUnit.SECONDS)
            } else {
                helped.countDown()
                Thread.sleep(300)
            }
            for (at in from until until) done.incrementAndGet(at)
        }
        assertEquals("over before it was done", 16, (0 until 16).count { done.get(it) == 1 })
    }

    /** With every helper kept busy by somebody else, whoever asks does it all and does not wait for them. */
    @Test
    fun `helpers kept busy elsewhere are not waited for`() {
        val free = CountDownLatch(1)
        val busy = Thread {
            Strips.over(16) { _, _ -> free.await(20, TimeUnit.SECONDS) }
        }.apply { start() }
        Thread.sleep(200)
        val began = System.nanoTime()
        val done = AtomicIntegerArray(1_000)
        Strips.over(1_000) { from, until -> for (at in from until until) done.incrementAndGet(at) }
        val took = (System.nanoTime() - began) / 1_000_000
        free.countDown()
        busy.join()
        assertEquals(1_000, (0 until 1_000).count { done.get(it) == 1 })
        assertTrue("waited $took ms for helpers who had not begun", took < 5_000)
    }
}
