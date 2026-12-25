package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * The card the turning world keeps its solar system on, with a finger on it
 * and a choir that sings nothing and writes down what it is asked: for
 * whoever wants to know when the planets are heard — [SkyHeardTest] — or
 * comes for the chords, [SkyChordsTest].
 */
abstract class SkyStage {

    protected val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    protected val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    /** Noon in Madrid on the 25th of December of 2026. */
    protected val now = AstroCalendar.msOf(2026, 12, 25) + 11 * 3_600_000L

    @Before
    fun theGlobe() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
        PhoneZone.move("Europe/Madrid")
        TimeKeeper.standingAtForTest = now
    }

    @After
    fun clean() {
        PhoneZone.goHome()
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
    }

    /** A choir that writes down what it is told. */
    protected class Choir : SkySong.Singers {
        val told = ArrayList<String>()
        val parts = ArrayList<SkySong.Part>()

        override fun ready() {
            told += "ready"
        }

        override fun sing(part: SkySong.Part) {
            if (told.lastOrNull() != "sing") told += "sing"
            parts += part
        }

        override fun rest(holdMs: Long) {
            told += "rest $holdMs"
        }

        override fun hush() {
            told += "hush"
        }

        fun forget() {
            told.clear()
            parts.clear()
        }
    }

    protected fun SkySong.Part.heard() = open.indices.filter { open[it] > 0f }

    /** So long goes by, and [sky] is drawn all through it: a frame [every] so often, which is as a phone does unless nobody is looking at how it moves. */
    protected fun idle(ms: Long, sky: ClockView? = null, every: Long = 16L) {
        var left = ms
        while (left > 0) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(every, left)))
            sky?.drawn()
            left -= every
        }
    }

    private var glass: Bitmap? = null

    protected fun ClockView.drawn(): Bitmap {
        val map = glass?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { glass = it }
        map.eraseColor(0)
        draw(Canvas(map))
        return map
    }

    private var downAt = 0L

    protected fun ClockView.touch(action: Int, at: Pair<Float, Float>) {
        val ms = android.os.SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downAt = ms
        val e = MotionEvent.obtain(downAt, ms, action, at.first, at.second, 0)
        dispatchTouchEvent(e)
        e.recycle()
    }

    protected fun ClockView.placeOf(body: Orrery.Body): Pair<Float, Float> =
        OrreryDial.positionOf(
            body, width / 2f, height / 2f, dialRadiusForTest(), orreryMs(), orreryMoonLongitude(), orreryZoomForTest(), true
        ).let { it.x to it.y }

    /** The spot on [body]'s ring [deg] on from where it is, the way it goes. */
    protected fun ClockView.onFrom(body: Orrery.Body, deg: Double): Pair<Float, Float> {
        val (x, y) = placeOf(body)
        val a = Math.toRadians(-deg)
        val dx = x - width / 2f
        val dy = y - height / 2f
        return (width / 2f + dx * Math.cos(a) - dy * Math.sin(a)).toFloat() to (height / 2f + dx * Math.sin(a) + dy * Math.cos(a)).toFloat()
    }

    /** The card with the solar system on it, come to rest, and a choir that writes down. */
    protected fun onTheSky(then: (ClockView, Choir, ActivityController<MainActivity>) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            idle(100)
            app.goToForTest(Card.CALENDAR)
            val sky = app.orreryCardForTest()!!
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 300)
            sky.drawn()
            val choir = Choir()
            sky.singers = choir
            then(sky, choir, c)
        }
    }

    protected fun shoot(sky: ClockView, name: String) {
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { sky.drawn().compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name")
    }

    protected fun ClockView.notes(): DoubleArray = KeplerVoices.cents(SkySong.dayOf(orreryMs()))

    /** A finger held there for as long as it takes. */
    protected fun ClockView.press(at: Pair<Float, Float>) {
        touch(MotionEvent.ACTION_DOWN, at)
        idle(700, this)
        touch(MotionEvent.ACTION_UP, at)
    }

    /** And on the Sun. */
    protected fun ClockView.pressTheSun() = press(width / 2f to height / 2f)
}
