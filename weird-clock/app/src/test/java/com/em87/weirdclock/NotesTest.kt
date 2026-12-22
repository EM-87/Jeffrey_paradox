package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The notes have to describe what is under them.
 *
 * This app is documented in its own margins rather than anywhere else, so
 * a comment that has come adrift is not a tidiness problem — it is the
 * documentation being wrong. And they do come adrift: when two functions
 * are merged into one, or a property is renamed, or a doc is rewritten
 * above the old one, what is left is a block describing something that no
 * longer exists, sitting immediately above something it never described.
 *
 * Fourteen of them had accumulated. One sat above `chronoSettable`
 * explaining a property that had been deleted two versions earlier; two
 * others had drifted off the only two functions in the file that format
 * the digital readout, leaving both of those undocumented and a third
 * function wearing both descriptions. Every one of them was silent —
 * nothing compiles differently, and nothing reads differently until
 * somebody trusts one.
 *
 * The shape is what makes it findable: a doc block closing and another
 * opening with nothing at all in between can only mean one of them has
 * lost what it belonged to. Cheap to check, so it is checked.
 */
class NotesTest {

    /**
     * The Kotlin sources, read off disk.
     *
     * Gradle runs unit tests with the module directory as the working
     * directory, so this is the module's own source and not a copy of it.
     */
    private fun sources(): List<File> =
        File("src/main/java/com/em87/weirdclock")
            .listFiles { f -> f.name.endsWith(".kt") }
            .orEmpty()
            .sortedBy { it.name }

    @Test
    fun `the source is where this test thinks it is`() {
        val files = sources()
        assertTrue(
            "no Kotlin found — the working directory is not the module",
            files.size > 20
        )
        assertTrue(
            "ClockView is the biggest thing here and it is missing",
            files.any { it.name == "ClockView.kt" }
        )
    }

    /**
     * No test moves the machine's time zone, except through the one place
     * that knows how.
     *
     * See [PhoneZone] for why it matters and what goes wrong. Found the
     * hard way: two tests of a sundial's shadow failed on a day when the
     * weather's tests ran before them, and passed every time anybody
     * looked. A rule that is one line long to break is held here rather
     * than remembered.
     */
    @Test
    fun `only one place moves the phone's time zone`() {
        val tests = File("src/test/java/com/em87/weirdclock")
            .listFiles { f -> f.name.endsWith(".kt") }.orEmpty()
        assertTrue("no tests found — the working directory is not the module", tests.size > 100)
        // Spelt in two halves, so that this file is not one of them.
        val moving = "TimeZone." + "setDefault("
        val movers = tests.filter { moving in it.readText() }.map { it.name }.sorted()
        assertEquals(
            "tests that change the JVM's default time zone themselves",
            listOf("PhoneZone.kt"), movers
        )
        assertTrue(
            "nothing in the app itself should move it either",
            sources().none { moving in it.readText() }
        )
    }

    /**
     * No doc block may close onto the opening of another.
     *
     * Both spellings count. A note written on a single line closes its
     * block just as much as a closing marker sitting alone on one does,
     * and the first version of this test only knew the second: an adrift
     * one-liner walked straight past it, which is the shape half the notes
     * in this app are written in.
     *
     * (Written out in words rather than shown, because a closing marker
     * quoted inside a comment closes the comment. Which is how this test
     * first arrived: with the example in it, and the rest of the file
     * outside the comment and not compiling.)
     */
    @Test
    fun `no note has come adrift from what it describes`() {
        val adrift = mutableListOf<String>()
        for (file in sources()) {
            val lines = file.readLines()
            // A plain block of words about a whole section is not a note on
            // what is under it, and may stand over one that is.
            var note = false
            for (i in 0 until lines.size - 1) {
                val here = lines[i].trim()
                if (here.startsWith("/*")) note = here.startsWith("/**")
                val closes = here == "*/" ||
                    (here.startsWith("/**") && here.endsWith("*/") && here.length > 4)
                // The line under it, blank ones or not: two notes with a
                // gap between them walked past this for longer still.
                val next = (i + 1 until lines.size).firstOrNull { lines[it].isNotBlank() } ?: continue
                if (note && closes && lines[next].trim().startsWith("/**")) {
                    adrift += "${file.name}:${next + 1}"
                }
            }
        }
        assertEquals(
            "a note here describes something that is not under it: $adrift",
            emptyList<String>(), adrift
        )
    }
}
