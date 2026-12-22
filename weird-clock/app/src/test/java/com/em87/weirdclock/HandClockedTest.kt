package com.em87.weirdclock

import android.animation.ValueAnimator
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * What moves, moves on a phone whose animations are turned off — which is
 * the one this is written for, and where anything on a ValueAnimator is at
 * its far end on its first frame. See [HandClocked].
 *
 * "No hay animación de entrada al modo calendario en el orrery, sí que da
 * un salto violento." Every test here runs with that setting off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HandClockedTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private fun animatorsAt(scale: Float) {
        ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }

    @Before
    fun aPhoneWithItsAnimationsOff() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .commit()
        animatorsAt(0f)
    }

    @After
    fun clean() {
        animatorsAt(1f)
        prefs.edit().clear().commit()
    }

    /** A frame at a time, as a phone draws them; what [look] saw at each. */
    private fun frames(ms: Long, look: () -> Unit = {}) {
        var left = ms
        while (left > 0) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            look()
            left -= 16
        }
    }

    // ------------------------------------------------------------ by itself

    /** The setting is off here, and an animator of the system's is over at once; ours takes its time. */
    @Test
    fun `with the system's animations off, it takes its time`() {
        val theirs = ArrayList<Float>()
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 400
            addUpdateListener { theirs += it.animatedFraction }
            start()
        }
        frames(48)
        assertEquals("the setting is not off in this test", 1f, theirs.last(), 0f)
        val told = ArrayList<Pair<Long, Float>>()
        var over = -1L
        val began = android.os.SystemClock.uptimeMillis()
        fun since() = android.os.SystemClock.uptimeMillis() - began
        val ours = HandClocked(400L, ended = { over = since() }) { told += since() to it }
        ours.start()
        frames(600)
        println("MEASURE 400 ms with animations off: %d frames, over at %d ms".format(told.size, over))
        assertTrue("over in $over ms", over in 400L..433L)
        for ((ms, at) in told) assertEquals("at $ms ms", (ms / 400f).coerceAtMost(1f), at, 1e-4f)
        assertTrue("only ${told.size} frames", told.size >= 24)
        assertTrue("still running", !ours.running)
    }

    /** It waits first, and says nothing while it does. */
    @Test
    fun `it waits first, still`() {
        val told = ArrayList<Float>()
        val it = HandClocked(160L, afterMs = 320L) { t -> told += t }
        it.start()
        frames(304)
        assertEquals("moved while it was to wait", emptyList<Float>(), told)
        assertTrue(it.running)
        frames(96)
        assertTrue("not on its way after the wait: $told", told.isNotEmpty() && told.last() in 0.2f..0.8f)
        frames(160)
        assertEquals(1f, told.last(), 0f)
    }

    /** Stopped, from outside or from within its own step, it goes no further and is not over. */
    @Test
    fun `stopped, it stays where it is and nothing is told it is over`() {
        var at = 0f
        var over = false
        val outside = HandClocked(320L, ended = { over = true }) { at = it }
        outside.start()
        frames(160)
        outside.cancel()
        val held = at
        assertTrue("not on its way: $held", held in 0.3f..0.7f)
        frames(480)
        assertEquals(held, at, 0f)
        lateinit var within: HandClocked
        var steps = 0
        within = HandClocked(320L, ended = { over = true }) { steps++; within.cancel() }
        within.start()
        frames(480)
        assertEquals("it went on after stopping itself", 1, steps)
        // And in its last step.
        lateinit var last: HandClocked
        last = HandClocked(320L, ended = { over = true }) { if (it >= 1f) last.cancel() }
        last.start()
        frames(480)
        assertTrue("told it was over though it had been stopped", !over)
    }

    // ------------------------------------------------------------ on the clock

    private fun appWith(face: Face, then: (MainActivity) -> Unit) {
        prefs.edit().putString(Prefs.FACE, face.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            then(c.get())
        }
    }

    /** How many frames saw it on its way from one end to the other, neither here nor there. */
    private fun between(ms: Long, from: Float, to: Float, value: () -> Float): Int {
        var seen = 0
        frames(ms) { if (value() > from + 1e-3f && value() < to - 1e-3f) seen++ }
        return seen
    }

    @Test
    fun `the world comes in over its dial with the animations off`() = appWith(Face.HEMISPHERE) { app ->
        frames(200)
        val world = app.hemisphereForTest()!!
        assertEquals("already opened out", Hemisphere.ZOOM_MIN, world.zoom, 0f)
        val seen = between(HemisphereView.ENTRANCE_HOLD_MS + HemisphereView.ENTRANCE_MS + 200, Hemisphere.ZOOM_MIN, Hemisphere.ZOOM_MAX) { world.zoom }
        println("MEASURE the world coming in, animations off: $seen frames on the way")
        assertTrue("it jumped: $seen frames on the way", seen > HemisphereView.ENTRANCE_MS / 16 / 2)
        assertEquals(Hemisphere.ZOOM_MAX, world.zoom, 1e-4f)
    }

    @Test
    fun `the sky goes into its calendar with the animations off`() = appWith(Face.HEMISPHERE) { app ->
        frames(200)
        val sky = app.orreryCardForTest()!!
        app.goToForTest(Card.CALENDAR)
        frames(16)
        assertEquals("already at the calendar", 1f, sky.orreryZoomForTest(), 0f)
        val seen = between(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 200, 1f, Orrery.MAX_ZOOM) { sky.orreryZoomForTest() }
        println("MEASURE the sky going into its calendar, animations off: $seen frames on the way")
        assertTrue("it jumped: $seen frames on the way", seen > ClockView.CALENDAR_ZOOM_MS / 16 / 2)
        assertEquals(Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
    }

    /** And nothing in the app is on one of the system's animators, now or later. */
    @Test
    fun `nothing here is on an animator of the system's`() {
        val sources = File("src/main/java/com/em87/weirdclock").listFiles { f -> f.name.endsWith(".kt") }.orEmpty()
        assertTrue("no sources found", sources.size > 100)
        val theirs = Regex("""android\.animation\.|\b(Value|Object)Animator\.of|\.animate\(\)|AnimationUtils\.load|android\.view\.animation\.(Translate|Alpha|Scale|Rotate)Animation""")
        val using = sources.flatMap { f ->
            f.readLines().withIndex().filter { (_, line) -> theirs.containsMatchIn(line) && !line.trim().startsWith("*") }
                .map { (i, _) -> "${f.name}:${i + 1}" }
        }
        assertEquals("on an animator that a phone with its animations off does not run", emptyList<String>(), using)
    }
}
