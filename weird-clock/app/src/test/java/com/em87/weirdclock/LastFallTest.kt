package com.em87.weirdclock

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowActivityManager
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration

/**
 * "Se me acaba de crashear la app por primera vez… ya no abre."
 *
 * What the app writes down as it falls, what it reads of what the phone
 * wrote down, and what it does about an opening that never finished:
 * opens the next time without the pictures the last one may have fallen
 * over, instead of falling over them again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LastFallTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    @After
    fun aCleanPhone() {
        (context.filesDir.listFiles()!! + context.noBackupFilesDir.listFiles()!!).forEach { it.delete() }
        prefs.edit().clear().commit()
    }

    private fun phoneNotes(reason: Int, importance: Int, atMs: Long, says: String = "", trace: String = "") {
        val shadow = Shadows.shadowOf(context.getSystemService(ActivityManager::class.java))
        shadow.addApplicationExitInfo(
            ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
                .setProcessName(context.packageName).setReason(reason).setImportance(importance)
                .setTimestamp(atMs).setDescription(says).setTraceInputStream(trace.byteInputStream()).build()
        )
    }

    /**
     * "Nothing of it leaves the phone": which was not so. It was in the
     * folder Android copies to the Google account. It is in the one it does
     * not, and what an older build wrote is brought there.
     */
    @Test
    fun `the note of a fall is in nothing that is copied`() {
        LastFall.note(context, Thread(Runnable { }, "pictures"), IllegalStateException("the sky fell"))
        LastFall.opening(context)
        assertEquals("copied to the Google account", emptyList<String>(), context.filesDir.list()!!.toList())
        assertEquals(1, LastFall.falls(context).size)
        val note = context.noBackupFilesDir.listFiles()!!.single { "the sky fell" in it.readText() }
        aCleanPhone()
        File(context.filesDir, note.name).writeText("5\nmain\nan older fall")
        assertTrue("an older note, lost", "an older fall" in LastFall.falls(context).single().told)
        assertEquals("still copied", emptyList<String>(), context.filesDir.list()!!.toList())
    }

    /**
     * And without waiting for anybody to look at it. On an emulated phone,
     * with this build put over an older one and Android asked for its copy,
     * the note was still in it: only reading it brought it out of there.
     */
    @Test
    fun `an older note is taken out of the copy the moment this build is on the phone`() {
        for (name in listOf("last-fall.txt", "opening")) File(context.filesDir, name).writeText("5\nmain\nan older fall")
        RearmReceiver().onReceive(context, android.content.Intent(android.content.Intent.ACTION_MY_PACKAGE_REPLACED))
        assertEquals("still copied", emptyList<String>(), context.filesDir.list()!!.toList())
        assertTrue("lost", "an older fall" in LastFall.falls(context).single().told)
        assertTrue("an opening that never finished, forgotten", LastFall.opening(context))
    }

    @Test
    fun `with nothing on record there is nothing to say`() {
        assertNull(LastFall.summary(context))
        assertTrue(LastFall.falls(context).isEmpty())
    }

    @Test
    fun `an error that ends the app is written down, with its causes and its thread`() {
        val error = IllegalStateException("the sky fell", ArithmeticException("by nought"))
        LastFall.note(context, Thread(Runnable { }, "pictures"), error)
        val fall = LastFall.falls(context).single()
        assertEquals(R.string.fall_error, fall.kind)
        assertTrue("just now: ${fall.atMs}", kotlin.math.abs(System.currentTimeMillis() - fall.atMs) < 60_000)
        val told = LastFall.report(context)
        for (word in listOf("[pictures]", "the sky fell", "ArithmeticException: by nought", "LastFallTest", "Weird Clock ", "Android 13 (33)")) {
            assertTrue("not in the report: $word\n$told", word in told)
        }
    }

    /** The app listens from the first moment of its process, and does not keep the error to itself. */
    @Test
    fun `an error on any thread is written down and still ends the app`() {
        assertTrue("the process is not ours", context is WeirdClockApp)
        val handler = Thread.getDefaultUncaughtExceptionHandler()!!
        assertTrue("nobody is listening: ${handler.javaClass}", handler.javaClass.name.startsWith("com.em87.weirdclock.LastFall"))
        // Whoever was listening before is the phone, and it is its listening
        // that ends the app.
        var ended: Pair<Thread, Throwable>? = null
        try {
            Thread.setDefaultUncaughtExceptionHandler { thread, error -> ended = thread to error }
            ReflectionHelpers.setStaticField(LastFall::class.java, "listening", false)
            LastFall.listen(context)
            val thread = Thread(Runnable { }, "pictures")
            val error = IllegalStateException("the sky fell")
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(thread, error)
            assertTrue("not written down", "the sky fell" in LastFall.report(context))
            assertEquals("kept from the phone", thread to error, ended)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(handler)
        }
    }

    /** What the phone kept of the falls from before the app wrote any of it down. */
    @Test
    fun `the phone's own notes are read, the unexpected ones and the last first`() {
        val fg = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        val gone = ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED
        phoneNotes(ApplicationExitInfo.REASON_CRASH, fg, 1_000_000L, "crash")
        phoneNotes(ApplicationExitInfo.REASON_ANR, fg, 5_000_000L, "Input dispatching timed out")
        phoneNotes(ApplicationExitInfo.REASON_USER_REQUESTED, fg, 9_000_000L, "swiped away")
        phoneNotes(ApplicationExitInfo.REASON_LOW_MEMORY, gone, 8_000_000L, "cached and let go")
        phoneNotes(ApplicationExitInfo.REASON_LOW_MEMORY, fg, 3_000_000L, "with the clock on the screen")
        val falls = LastFall.falls(context)
        println("MEASURE of five ends the phone kept, told: ${falls.map { context.getString(it.kind) }}")
        assertEquals(listOf(5_000_000L, 3_000_000L, 1_000_000L), falls.map { it.atMs })
        assertEquals(listOf(R.string.fall_frozen, R.string.fall_memory, R.string.fall_error), falls.map { it.kind })
        assertTrue(LastFall.summary(context)!!.contains(context.getString(R.string.fall_frozen)))
        assertTrue("Input dispatching timed out" in LastFall.report(context))
    }

    /** A screen that stopped answering is told with what it was doing. */
    @Test
    fun `where it was stuck is in what is sent`() {
        phoneNotes(
            ApplicationExitInfo.REASON_ANR, ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND, 5_000_000L,
            "Input dispatching timed out",
            "\"main\" prio=5 tid=1 Runnable\n  at com.em87.weirdclock.NightGround.split(NightGround.kt:90)\n\n\"pictures\" prio=5\n"
        )
        val told = LastFall.report(context)
        assertTrue("not where it was:\n$told", "NightGround.split(NightGround.kt:90)" in told)
        assertFalse("and all the rest of it:\n$told", "\"pictures\"" in told)
    }

    @Test
    fun `of a phone's trace only the thread that draws is told`() {
        val trace = """
            ----- pid 4571 at 2026-12-22 09:41:00 -----
            "Signal Catcher" daemon prio=10
              at nothing.much(Nowhere.java:1)

            "main" prio=5 tid=1 Runnable
              | group="main"
              at com.em87.weirdclock.LiveClouds.kept(LiveClouds.kt:438)

            "pictures" daemon prio=5
              at something.else(Elsewhere.java:2)
        """.trimIndent()
        val main = LastFall.mainOf(trace.lineSequence())
        assertTrue(main.startsWith("\"main\""))
        assertTrue("LiveClouds.kept" in main)
        assertFalse("Elsewhere" in main || "Nowhere" in main)
    }

    // ------------------------------------------------------------ the opening

    private fun globe() = prefs.edit()
        .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
        .putString(Prefs.FACE, Face.HEMISPHERE.key).commit()

    private fun aPicture() = File(context.cacheDir, "clouds-2026-12-01.jpg").apply { writeText("whatever it fell over") }

    @Test
    fun `an opening that never finished is not tried again with the same pictures`() {
        globe()
        val picture = aPicture()
        assertFalse(LastFall.opening(context))
        // And the process ended there: nothing said it was up.
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertFalse("it opened over what the last one fell over", picture.exists())
        }
    }

    @Test
    fun `an opening that finished, or was left, keeps its pictures`() {
        globe()
        val picture = aPicture()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertTrue(picture.exists())
            assertTrue("nothing says it is opening", LastFall.opening(context))
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(12))
            assertFalse("up for twelve seconds and still opening", LastFall.opening(context))
            LastFall.opened(context)
        }
        // Opened and left at once.
        Robolectric.buildActivity(MainActivity::class.java).use { it.setup() }
        assertFalse("left, and taken for a fall", LastFall.opening(context))
        LastFall.opened(context)
        assertTrue(picture.exists())
    }

    // ------------------------------------------------------------------ the row

    @Test
    fun `the row says when and what, and is only pressed with something to tell`() {
        fun row(): Preference {
            val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
            val f = SettingsActivity.VeryAdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction().replace(R.id.settings_container, f).commitNow()
            return f.findPreference("pref_last_fall")!!
        }
        row().let {
            assertEquals(context.getString(R.string.pref_last_fall_none), it.summary)
            assertFalse(it.isSelectable)
        }
        LastFall.note(context, Thread.currentThread(), RuntimeException("once"))
        row().let {
            assertTrue("${it.summary}", context.getString(R.string.fall_error) in it.summary!!)
            assertTrue(it.isSelectable)
        }
    }
}
