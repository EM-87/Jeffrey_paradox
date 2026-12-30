package com.em87.weirdclock

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.lang.ref.SoftReference
import java.util.Random
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The worlds of [DeepTime] as globes: each a map of the whole of it, sixteen
 * of them on one sheet, put round a ball and lit from one side.
 *
 * The Earth of the first animals and of the last dinosaurs have their land
 * where it was then, as far as it has been worked out: Merdith and others,
 * 2021, "Extending full-plate tectonic models into deep time", by the
 * GPlates Web Service, CC BY 4.0. Mars is Viking's, Mercury MESSENGER's, the
 * Moon the Lunar Reconnaissance Orbiter's and the first light WMAP's, all of
 * them NASA's and in the public domain. The rest is made up, there being
 * nobody who can say; tools/deep_worlds.py makes the sheet.
 */
internal object DeepGlobe {

    /** What is on the sheet, from the top. */
    enum class World {
        FIRST_LIGHT, OLD, ALIVE, ANIMALS, DINOSAURS, TODAY, ICE_AGE, FUTURE, DRY, MOLTEN, MARS, MERCURY, MOON, GIANT, SATURN, URANUS, JUPITER
    }

    const val WIDE = 256
    const val HIGH = 128

    private var kept = SoftReference<IntArray>(null)

    /** The sheet, read off once for as long as there is memory to spare for it. */
    fun sheet(resources: Resources): IntArray = kept.get() ?: read(resources).also { kept = SoftReference(it) }

    private fun read(resources: Resources): IntArray {
        val as_is = BitmapFactory.Options().apply { inScaled = false }
        val all = BitmapFactory.decodeResource(resources, R.drawable.deep_worlds, as_is)
        val out = IntArray(WIDE * HIGH * World.entries.size)
        all.getPixels(out, 0, WIDE, 0, 0, WIDE, HIGH * World.entries.size)
        all.recycle()
        return out
    }

    /**
     * How a globe is to be seen: whose map, and as far as [share] into
     * another; the place in the middle of it, in degrees north and east;
     * where the light comes from, to the right, down and towards whoever
     * looks, all noughts for what shines by itself; and what it is seen
     * through, a [tint] all over it and a [rim] where the air is thickest.
     */
    data class Look(
        val world: World,
        val into: World = world,
        val share: Float = 0f,
        val lat: Float = 0f,
        val lon: Float = 0f,
        val sunX: Float = 0f,
        val sunY: Float = 0f,
        val sunZ: Float = 0f,
        val tint: Int = 0,
        val tinted: Float = 0f,
        val rim: Int = 0,
        val rimmed: Float = 0f,
        val flat: Boolean = false
    ) {
        val shines: Boolean get() = sunX == 0f && sunY == 0f && sunZ == 0f
    }

    /** One of them, [size] pixels across, painted again only when it is to look different. */
    class Ball(private val size: Int) {

        private val bitmap: Bitmap by lazy { Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888) }
        private val pixels = IntArray(size * size)
        private val along = FloatArray(size * size)
        private val down = FloatArray(size * size)
        private val near = FloatArray(size * size)

        /** How much of each pixel it covers, half a pixel in from its edge and half a pixel out. */
        private val shown = FloatArray(size * size) {
            val x = (it % size + 0.5f) * 2 / size - 1
            val y = (it / size + 0.5f) * 2 / size - 1
            ((1f - sqrt(x * x + y * y)) * size / 2f + 0.5f).coerceIn(0f, 1f)
        }
        private var from = Float.NaN
        private var last: Look? = null

        fun look(look: Look, sheet: IntArray): Bitmap {
            if (look == last) return bitmap
            paint(look, sheet)
            bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
            last = look
            return bitmap
        }

        /** For the tests: without a glass to put it on. */
        internal fun paintForTest(look: Look, sheet: IntArray): IntArray {
            paint(look, sheet)
            return pixels
        }

        /** Where on the map each pixel is, from the meridian in the middle: the same for as long as it is seen from over the same latitude. */
        private fun lay(lat: Float) {
            if (lat == from) return
            from = lat
            val up = sin(Math.toRadians(lat.toDouble()))
            val out = cos(Math.toRadians(lat.toDouble()))
            for (row in 0 until size) for (column in 0 until size) {
                val n = row * size + column
                val x = (column + 0.5) * 2 / size - 1
                val y = 1 - (row + 0.5) * 2 / size
                val flat = x * x + y * y
                // Past the edge of it, what is at the edge.
                val squeeze = if (flat > 0.9999) sqrt(0.9999 / flat) else 1.0
                val z = sqrt(1 - flat * squeeze * squeeze)
                near[n] = z.toFloat()
                val north = (y * squeeze * out + z * up).coerceIn(-1.0, 1.0)
                val ahead = z * out - y * squeeze * up
                along[n] = (atan2(x * squeeze, ahead) * WIDE / (2 * Math.PI)).toFloat()
                down[n] = ((0.5 - asin(north) / Math.PI) * HIGH - 0.5).toFloat()
            }
        }

        private fun paint(look: Look, sheet: IntArray) {
            lay(look.lat)
            val shift = (look.lon / 360f + 0.5f) * WIDE - 0.5f
            val one = look.world.ordinal * WIDE * HIGH
            val two = look.into.ordinal * WIDE * HIGH
            val share = if (look.into == look.world) 0f else look.share.coerceIn(0f, 1f)
            for (row in 0 until size) for (column in 0 until size) {
                val n = row * size + column
                val shown = if (look.flat) 1f else shown[n]
                if (shown <= 0f) {
                    pixels[n] = 0
                    continue
                }
                val deep = near[n]
                var u = along[n] + shift
                u -= WIDE * floor(u / WIDE)
                val v = down[n].coerceIn(0f, HIGH - 1.001f)
                val column0 = u.toInt() % WIDE
                val row0 = v.toInt()
                val right = u - floor(u)
                val under = v - row0
                val at = row0 * WIDE + column0
                val next = row0 * WIDE + (column0 + 1) % WIDE
                var r = 0f
                var g = 0f
                var b = 0f
                for (corner in 0..3) {
                    val w = (if (corner and 1 == 0) 1f - right else right) * (if (corner < 2) 1f - under else under)
                    val spot = (if (corner and 1 == 0) at else next) + (if (corner < 2) 0 else WIDE)
                    if (share < 1f) {
                        val c = sheet[one + spot]
                        val k = w * (1f - share)
                        r += k * ((c shr 16) and 0xFF)
                        g += k * ((c shr 8) and 0xFF)
                        b += k * (c and 0xFF)
                    }
                    if (share > 0f) {
                        val c = sheet[two + spot]
                        val k = w * share
                        r += k * ((c shr 16) and 0xFF)
                        g += k * ((c shr 8) and 0xFF)
                        b += k * (c and 0xFF)
                    }
                }
                if (look.tinted > 0f) {
                    r += (((look.tint shr 16) and 0xFF) - r) * look.tinted
                    g += (((look.tint shr 8) and 0xFF) - g) * look.tinted
                    b += ((look.tint and 0xFF) - b) * look.tinted
                }
                val light: Float
                if (look.flat) light = 1f else if (look.shines) {
                    // What shines by itself is seen less far into at its edge.
                    light = 0.5f + 0.5f * deep
                } else {
                    val d = ((column + 0.5f) * 2 / size - 1) * look.sunX + ((row + 0.5f) * 2 / size - 1) * look.sunY + deep * look.sunZ
                    val t = ((d + 0.14f) / 0.62f).coerceIn(0f, 1f)
                    light = 0.05f + 0.95f * t * t * (3f - 2f * t)
                }
                if (look.rimmed > 0f) {
                    val edge = (1f - deep)
                    val k = edge * edge * edge * look.rimmed
                    r += (((look.rim shr 16) and 0xFF) - r) * k
                    g += (((look.rim shr 8) and 0xFF) - g) * k
                    b += ((look.rim and 0xFF) - b) * k
                }
                pixels[n] = ((255 * shown).toInt() shl 24) or
                    ((r * light).toInt().coerceIn(0, 255) shl 16) or
                    ((g * light).toInt().coerceIn(0, 255) shl 8) or
                    (b * light).toInt().coerceIn(0, 255)
            }
        }
    }

    // ------------------------------------------------- places on a globe

    /**
     * Where the place at [lat] and [lon] is on a globe seen from over
     * [overLat] and [overLon]: right, down and towards whoever looks, in
     * radii of it.
     */
    fun spotOf(lat: Double, lon: Double, overLat: Double, overLon: Double): FloatArray {
        val f = Math.toRadians(lat)
        val f0 = Math.toRadians(overLat)
        val l = Math.toRadians(lon - overLon)
        return floatArrayOf(
            (cos(f) * sin(l)).toFloat(),
            -(cos(f0) * sin(f) - sin(f0) * cos(f) * cos(l)).toFloat(),
            (sin(f0) * sin(f) + cos(f0) * cos(f) * cos(l)).toFloat()
        )
    }

    /** And from over where it is to be seen for that place to be so far to the right of the middle and so far down, north up: latitude and longitude. */
    fun facing(lat: Double, lon: Double, right: Double, down: Double): DoubleArray {
        val f = Math.toRadians(lat)
        val l = asin((right / cos(f)).coerceIn(-0.99, 0.99))
        val level = cos(f) * cos(l)
        val reach = sqrt(sin(f) * sin(f) + level * level)
        val f0 = atan2(sin(f), level) - asin((-down / reach).coerceIn(-0.99, 0.99))
        return doubleArrayOf(Math.toDegrees(f0), lon - Math.toDegrees(l))
    }

    /** So many places in the shallow water by the shores of [world]: north, east, one after another. */
    fun shallows(world: World, sheet: IntArray, many: Int): FloatArray {
        val dice = Random(539L)
        val out = FloatArray(many * 2)
        var found = 0
        val from = world.ordinal * WIDE * HIGH
        for (tries in 0 until 40_000) {
            if (found == many) break
            val v = (HIGH * (0.5 - asin(dice.nextDouble() * 2 - 1) / Math.PI)).toInt().coerceIn(0, HIGH - 1)
            val u = dice.nextInt(WIDE)
            val c = sheet[from + v * WIDE + u]
            val g = (c shr 8) and 0xFF
            // Lighter than the open sea, and bluer than the land.
            if (g < 104 || (c and 0xFF) < ((c shr 16) and 0xFF) + 60) continue
            out[found * 2] = 90f - (v + 0.5f) * 180f / HIGH
            out[found * 2 + 1] = (u + 0.5f) * 360f / WIDE - 180f
            found++
        }
        return out.copyOf(found * 2)
    }
}
