package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SnowArtTest {

    @Test
    fun `a sheet of it, to be looked at`() {
        val side = 640
        val art = SnowArt()
        val shots = ArrayList<Pair<String, (SnowGlobe) -> Unit>>()
        shots += "falling" to { g -> g.level = 0.6; g.settle(); g.falling = 1.0; repeat(600) { g.go(1.0 / 60) } }
        shots += "midnight" to { g -> g.level = 1.0; g.settle() }
        shots += "shaken" to { g -> g.level = 1.0; g.settle(); g.stir(1.0); repeat(40) { g.go(1.0 / 60) } }
        shots += "down again" to { g -> g.level = 1.0; g.settle(); g.stir(1.0); repeat(900) { g.go(1.0 / 60) } }
        shots += "leant" to { g -> g.level = 1.0; g.settle(); g.lean(0.6, 0.6); repeat(20) { g.go(1.0 / 60) } }
        shots += "upside down" to { g -> g.level = 1.0; g.settle(); g.lean(0.0, -1.0); repeat(75) { g.go(1.0 / 60) } }
        shots += "paper" to { g -> g.level = 1.0; g.settle(); g.burst(130); repeat(70) { g.go(1.0 / 60) } }
        shots += "paper lies" to { g -> g.level = 1.0; g.settle(); g.burst(130); repeat(900) { g.go(1.0 / 60) } }
        val sheet = Bitmap.createBitmap(side * 4, side * 4, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for ((n, shot) in shots.withIndex()) for (pale in listOf(false, true)) {
            val globe = SnowGlobe()
            shot.second(globe)
            val x = (n % 4) * side
            val y = (n / 4) * 2 * side + if (pale) side else 0
            canvas.save()
            canvas.translate(x.toFloat(), y.toFloat())
            canvas.clipRect(0, 0, side, side)
            canvas.drawColor(if (pale) Color.rgb(241, 243, 247) else Color.rgb(12, 14, 20))
            paint.color = if (pale) Color.WHITE else Color.rgb(24, 28, 40)
            canvas.drawCircle(side / 2f, side / 2f, side * 0.46f, paint)
            art.draw(canvas, globe, side / 2f, side / 2f, side * 0.4554f, 1f, pale, false)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = side * 0.0092f
            paint.color = Color.rgb(154, 162, 182)
            canvas.drawCircle(side / 2f, side / 2f, side * 0.46f, paint)
            paint.style = Paint.Style.FILL
            canvas.restore()
        }
        val out = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(out, "nieve.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
