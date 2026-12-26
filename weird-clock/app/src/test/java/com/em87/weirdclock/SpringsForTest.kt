package com.em87.weirdclock

/**
 * The springs, as a phone that has just been turned on has them.
 *
 * The library that runs them keeps one list of what is moving for each thread,
 * for as long as there is a JVM, and asks for a frame when the first of them
 * is put on it and not again until it is empty. A test that ends with a hand
 * still on its way home leaves the hand on the list and takes the frame it was
 * waiting for away with it: and in every test after it, on that thread, no
 * spring moves at all. Which is how a hand of the help's came to stay where
 * the finger had left it, in the whole suite and never by itself.
 */
internal object SpringsForTest {

    fun fresh() {
        val list = Class.forName("androidx.dynamicanimation.animation.AnimationHandler").getField("sAnimatorHandler")
        list.isAccessible = true
        (list.get(null) as ThreadLocal<*>).remove()
    }
}
