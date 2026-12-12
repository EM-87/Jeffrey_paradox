package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * What is made of the pictures, kept to a budget — see [Shelf]: the same
 * thing handed back for the same key, the first kept of two made at once,
 * and the one used longest ago let go of first when the budget is spent.
 */
class ShelfTest {

    private class Made(val bytes: Long)

    @Test
    fun `the same thing is handed back for the same key`() {
        val shelf = Shelf<Made>(100L) { it.bytes }
        val one = Made(10)
        assertSame(one, shelf.keep("a", one))
        assertSame(one, shelf["a"])
        // Two threads that made the same thing at once are both handed
        // the one kept first, so the globe projects it once.
        assertSame("the second made was kept over the first", one, shelf.keep("a", Made(10)))
        assertEquals(1, shelf.size)
    }

    @Test
    fun `the one used longest ago goes first when the budget is spent`() {
        val shelf = Shelf<Made>(30L) { it.bytes }
        val a = Made(10)
        val b = Made(10)
        val c = Made(10)
        shelf.keep("a", a)
        shelf.keep("b", b)
        shelf.keep("c", c)
        assertEquals(3, shelf.size)
        // Used now, so "b" is the one used longest ago.
        shelf["a"]
        shelf.keep("d", Made(10))
        assertNull("the one used longest ago was kept", shelf["b"])
        assertSame(a, shelf["a"])
        assertSame(c, shelf["c"])
        assertEquals(3, shelf.size)
    }

    @Test
    fun `something larger than the budget is kept by itself`() {
        val shelf = Shelf<Made>(30L) { it.bytes }
        shelf.keep("a", Made(10))
        val big = Made(50)
        assertSame(big, shelf.keep("big", big))
        assertSame("the one just made was let go of", big, shelf["big"])
        assertEquals(1, shelf.size)
        shelf.clear()
        assertEquals(0, shelf.size)
        assertNull(shelf["big"])
    }
}
