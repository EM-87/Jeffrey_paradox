package com.em87.weirdclock

import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * Where the cloud went between one picture of the sky and the next: how far
 * and which way, at every place.
 *
 * "En los 90 se puso de moda una técnica llamada morphing para «cambiar la
 * cara de una persona a otra», podría venir muy bien para transformar un
 * mapa de nubes a otro sin salto." In those films somebody said by hand
 * which point of one face was which of the other. Nobody has to here: an
 * hour later a cloud is still much the same cloud, and it has gone where
 * the wind took it. So the wind is looked for — the one that, carrying each
 * picture half of the way to the other, leaves the least difference between
 * the two — and in between, each piece of cloud is on its way.
 *
 * It is found as Lucas and Kanade did, from how the picture slopes and how
 * much has changed; on the two pictures made small first, where a cloud that
 * has gone a long way has gone a pixel or two, and then on larger ones.
 *
 * Measured on twelve hours of 22 December and of 20 June 2026, each left
 * out and made again of the hour before it and the hour after: the infrared
 * alone is 12.0 out of 255 from what it was, against 16.1 for one picture
 * faded into the other, and 22.6 for the hour before as it stands.
 */
class CloudWind private constructor(internal val width: Int, internal val height: Int, internal val goes: FloatArray) {

    /** What [use] makes of how far the cloud over a place of the map goes: eastward in parts of the map's width, and southward in parts of its height. */
    internal inline fun <R> at(u: Double, v: Double, use: (east: Double, south: Double) -> R): R {
        val x = u * width - 0.5
        val y = (v * height - 0.5).coerceIn(0.0, height - 1.0)
        val left = Math.floor(x).toInt()
        val top = y.toInt()
        val x0 = Math.floorMod(left, width)
        val x1 = if (x0 + 1 == width) 0 else x0 + 1
        val row0 = top * width
        val row1 = if (top + 1 < height) row0 + width else row0
        val across = x - left
        val down = y - top
        return use(
            mixed(2 * (row0 + x0), 2 * (row0 + x1), 2 * (row1 + x0), 2 * (row1 + x1), across, down),
            mixed(2 * (row0 + x0) + 1, 2 * (row0 + x1) + 1, 2 * (row1 + x0) + 1, 2 * (row1 + x1) + 1, across, down)
        )
    }

    internal fun mixed(a: Int, b: Int, c: Int, d: Int, across: Double, down: Double): Double {
        val upper = goes[a] + (goes[b] - goes[a]) * across
        val lower = goes[c] + (goes[d] - goes[c]) * across
        return upper + (lower - upper) * down
    }

    /** Written down in two bytes a number, which is finer than it is known: a part in [UNIT] of the map is a hundredth of a pixel. */
    fun write(to: DataOutputStream) {
        to.writeShort(width)
        to.writeShort(height)
        for (far in goes) to.writeShort(Math.round(far * UNIT).coerceIn(-32768, 32767))
    }

    /** One size of the two pictures, and what is believed of each place of them. */
    private class Size(val w: Int, val h: Int, val a: FloatArray, val b: FloatArray, val sure: FloatArray?) {

        fun half() = Size(w / 2, (h + 1) / 2, half(softer(a)), half(softer(b)), sure?.let(::half))

        private fun half(p: FloatArray): FloatArray {
            val wide = w / 2
            return FloatArray(wide * ((h + 1) / 2)) { i ->
                val above = i / wide * 2 * w + i % wide * 2
                val below = if (above + w < p.size) above + w else above
                (p[above] + p[above + 1] + p[below] + p[below + 1]) * 0.25f
            }
        }

        /** A quarter, a half and a quarter each way, so that nothing is left finer than the next size can show. */
        private fun softer(p: FloatArray): FloatArray {
            val across = FloatArray(p.size) { i ->
                val x = i % w
                0.25f * p[if (x == 0) i + w - 1 else i - 1] + 0.5f * p[i] + 0.25f * p[if (x == w - 1) i - w + 1 else i + 1]
            }
            return FloatArray(p.size) { i ->
                0.25f * across[if (i < w) i else i - w] + 0.5f * across[i] + 0.25f * across[if (i + w < p.size) i + w else i]
            }
        }

        /** What was found on the size below, on this one: twice as fine each way, and twice as many pixels far. */
        fun doubled(p: FloatArray, wide: Int): FloatArray = FloatArray(w * h) { i -> 2f * read(p, wide, p.size / wide, (i % w - 0.5f) / 2f, (i / w - 0.5f) / 2f) }
    }

    /** What it takes to look for the wind on one size of the pictures. */
    private class Search(private val on: Size) {
        private val w = on.w
        private val h = on.h
        private val n = w * h
        private val mean = FloatArray(n)
        private val change = FloatArray(n)
        private val sloped = Array(5) { FloatArray(n) }
        private val spare = FloatArray(n)
        private val sums = FloatArray(w)

        /** The wind of [east] and [south], in pixels, put right in place. */
        fun improve(east: FloatArray, south: FloatArray) = repeat(ROUNDS) {
            val (xx, yy, xy, xc, yc) = sloped
            for (i in 0 until n) {
                val x = (i % w).toFloat()
                val y = (i / w).toFloat()
                val p = read(on.a, w, h, x - east[i] / 2f, y - south[i] / 2f)
                val q = read(on.b, w, h, x + east[i] / 2f, y + south[i] / 2f)
                mean[i] = (p + q) / 2f
                change[i] = p - q
            }
            for (i in 0 until n) {
                val x = i % w
                val by = if (on.sure == null) 1f else on.sure[i] / 255f
                val gx = (mean[if (x == w - 1) i - w + 1 else i + 1] - mean[if (x == 0) i + w - 1 else i - 1]) / 2f
                val gy = if (i < w || i + w >= n) 0f else (mean[i + w] - mean[i - w]) / 2f
                xx[i] = gx * gx * by
                yy[i] = gy * gy * by
                xy[i] = gx * gy * by
                xc[i] = gx * change[i] * by
                yc[i] = gy * change[i] * by
            }
            for (one in sloped) soften(one, ROUND_ABOUT)
            for (i in 0 until n) {
                val across = xx[i] + STILL
                val down = yy[i] + STILL
                val whole = across * down - xy[i] * xy[i]
                east[i] += ((down * xc[i] - xy[i] * yc[i]) / whole).coerceIn(-STRIDE, STRIDE)
                south[i] += ((across * yc[i] - xy[i] * xc[i]) / whole).coerceIn(-STRIDE, STRIDE)
            }
            soften(east, EVENED)
            soften(south, EVENED)
        }

        /** A mean over so many places either way, once for each of [reaches], round the world and held at the poles: three of them are as good as a bell. */
        private fun soften(p: FloatArray, reaches: IntArray) {
            for (r in reaches) {
                val share = 1f / (2 * r + 1)
                for (y in 0 until h) {
                    val row = y * w
                    var sum = 0f
                    for (x in -r..r) sum += p[row + Math.floorMod(x, w)]
                    for (x in 0 until w) {
                        spare[row + x] = sum * share
                        val next = x + r + 1
                        val last = x - r
                        sum += p[row + if (next >= w) next - w else next] - p[row + if (last < 0) last + w else last]
                    }
                }
                sums.fill(0f)
                for (k in -r..r) {
                    val row = k.coerceIn(0, h - 1) * w
                    for (x in 0 until w) sums[x] += spare[row + x]
                }
                for (y in 0 until h) {
                    val row = y * w
                    val next = minOf(y + r + 1, h - 1) * w
                    val last = maxOf(y - r, 0) * w
                    for (x in 0 until w) {
                        p[row + x] = sums[x] * share
                        sums[x] += spare[next + x] - spare[last + x]
                    }
                }
            }
        }
    }

    companion object {

        /**
         * The wind that took the cloud of [a] to where it is in [b], two
         * pictures of the whole world of [width] by [height], each place
         * believed as far as [sure] says, out of 255; or null for pictures
         * too small to look for it in.
         */
        fun between(a: ByteArray, b: ByteArray, width: Int, height: Int, sure: ByteArray? = null): CloudWind? {
            if (width < LEAST || height < LEAST / 2 || a.size != width * height || b.size != a.size) return null
            val sizes = arrayListOf(Size(width, height, floats(a), floats(b), sure?.let(::floats)))
            while (sizes.size < SIZES && sizes.last().w % 2 == 0 && sizes.last().w >= 2 * LEAST) sizes += sizes.last().half()
            var east = FloatArray(sizes.last().a.size)
            var south = FloatArray(sizes.last().a.size)
            for (n in sizes.indices.reversed()) {
                if (n < sizes.size - 1) {
                    east = sizes[n].doubled(east, sizes[n + 1].w)
                    south = sizes[n].doubled(south, sizes[n + 1].w)
                }
                Search(sizes[n]).improve(east, south)
            }
            return kept(east, south, width, height)
        }

        /**
         * As much of it as there is to keep: a mean of so many places each
         * way, for a wind that has been evened out over twice as many. It
         * makes no odds to what is made with it, and is a sixteenth of the
         * numbers.
         */
        private fun kept(east: FloatArray, south: FloatArray, w: Int, h: Int): CloudWind {
            val by = (w / KEPT_ACROSS).coerceAtLeast(1).let { if (w % it == 0 && h % it == 0) it else 1 }
            val wide = w / by
            val high = h / by
            val goes = FloatArray(2 * wide * high)
            for (y in 0 until h) for (x in 0 until w) {
                val to = 2 * (y / by * wide + x / by)
                goes[to] += east[y * w + x] / (w * by * by)
                goes[to + 1] += south[y * w + x] / (h * by * by)
            }
            // As it will be read back, so that a sky is the same one tomorrow.
            for (i in goes.indices) goes[i] = Math.round(goes[i] * UNIT) / UNIT
            return CloudWind(wide, high, goes)
        }

        /** One that was written down by [write]. */
        fun read(from: DataInputStream): CloudWind {
            val width = from.readUnsignedShort()
            val height = from.readUnsignedShort()
            return CloudWind(width, height, FloatArray(2 * width * height) { from.readShort() / UNIT })
        }

        /** A picture of the world half as fine each way, for the wind to be looked for on. */
        fun smaller(p: ByteArray, width: Int, height: Int): ByteArray {
            val wide = width / 2
            return ByteArray(wide * (height / 2)) { i ->
                val above = i / wide * 2 * width + i % wide * 2
                val below = above + width
                (((p[above].toInt() and 0xFF) + (p[above + 1].toInt() and 0xFF) +
                    (p[below].toInt() and 0xFF) + (p[below + 1].toInt() and 0xFF) + 2) shr 2).toByte()
            }
        }

        private fun floats(p: ByteArray) = FloatArray(p.size) { (p[it].toInt() and 0xFF).toFloat() }

        /** A picture between its pixels, round the world and held at the poles. */
        private fun read(p: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
            val down = y.coerceIn(0f, h - 1f)
            val top = down.toInt().coerceAtMost(h - 2)
            val fy = down - top
            val left = Math.floor(x.toDouble()).toInt()
            val fx = x - left
            val x0 = Math.floorMod(left, w)
            val x1 = if (x0 + 1 == w) 0 else x0 + 1
            val row = top * w
            val upper = p[row + x0] + (p[row + x1] - p[row + x0]) * fx
            val lower = p[row + w + x0] + (p[row + w + x1] - p[row + w + x0]) * fx
            return upper + (lower - upper) * fy
        }

        /** How many sizes of the pictures are looked at, each half of the one before, and how many times each. */
        private const val SIZES = 3
        private const val ROUNDS = 3

        /** How far about a place is asked for its wind, and how far that is evened out: means of so many places either way, one after another. */
        private val ROUND_ABOUT = intArrayOf(4, 4, 4)
        private val EVENED = intArrayOf(3, 2, 3)

        /** What there has to be to a cloud for it to be said to have moved: by a clear sky there is no telling, and it stays. */
        private const val STILL = 100f

        /** The most a wind is put right by at a time, in pixels. */
        private const val STRIDE = 2f

        /** The fewest places round the world there have to be to look in, and how many it is kept at. */
        private const val LEAST = 32
        private const val KEPT_ACROSS = 90

        private const val UNIT = 65536f
    }
}
