package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w412dp-h732dp-420dpi")
class SandInTheGlassTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun glass(theme: ClockTheme = ClockThemes.byKey("light")): SandHourglassView = SandHourglassView(context).apply {
        this.theme = theme
        measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY))
        layout(0, 0, 1080, 1920)
    }

    private val map = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)

    private fun frame(view: SandHourglassView, ms: Long = 16L) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
        map.eraseColor(view.theme.face)
        view.draw(Canvas(map))
    }

    private fun shot(name: String) {
        File("build/screenshots").apply { mkdirs() }
        File("build/screenshots", "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name")
    }

    /** As the app does it: told once a second. */
    private fun run(view: SandHourglassView, total: Long, from: Long, ms: Long, each: (Long) -> Unit = {}): Long {
        var left = from
        var gone = 0L
        while (gone < ms) {
            if (gone % 1008L < 16L) view.setTime(total, maxOf(0L, left))
            frame(view)
            gone += 16
            left -= 16
            each(gone)
        }
        return maxOf(0L, left)
    }

    @Test
    fun look() {
        val view = glass(ClockThemes.byKey("daylight"))
        val total = 300_000L
        for (left in listOf(0.99, 0.75, 0.5, 0.1)) {
            view.setTime(total, (total * left).toLong() + 600)
            frame(view, 600)
            run(view, total, (total * left).toLong() + 600, 640)
            shot("sand-%03d".format((left * 1000).toInt()))
        }
        val passed = ArrayList<Double>()
        var was = view.bedForTest()!!.above()
        run(view, total, 30_000, 3000) { view.bedForTest()!!.above().let { passed.add(was - it); was = it } }
        val steady = passed.drop(10)
        println("MEASURE a frame lets by from %.3f to %.3f, %.3f on average".format(steady.min(), steady.max(), steady.average()))
        // Tilted, both ways, and on its head.
        for ((name, degrees) in listOf("lean20" to 20.0, "lean45" to 45.0, "side" to 90.0, "head" to 180.0)) {
            view.setTime(1000, 1000)
            view.lean(0f, 1f)
            frame(view, 600)
            view.setTime(total, (total * 0.6).toLong())
            frame(view, 600)
            run(view, total, (total * 0.6).toLong(), 160)
            val a = Math.toRadians(degrees)
            view.lean(Math.sin(a).toFloat(), Math.cos(a).toFloat())
            run(view, total, (total * 0.6).toLong() - 160, 160)
            shot("sand-$name-0")
            run(view, total, (total * 0.6).toLong() - 320, 1200)
            shot("sand-$name-1")
            println("MEASURE $name: above %.4f of it".format(view.bedForTest()!!.above() / view.bedForTest()!!.total))
        }
        for (minutes in listOf(3, 15, 60)) {
            view.lean(0f, 1f)
            view.setTime(minutes * 60_000L, minutes * 40_000L)
            frame(view, 600)
            run(view, minutes * 60_000L, minutes * 40_000L, 640)
            shot("sand-count-$minutes")
        }
        val began = System.nanoTime()
        repeat(200) { frame(view) }
        println("MEASURE a frame takes %.2f ms".format((System.nanoTime() - began) / 200e6))
    }
}
