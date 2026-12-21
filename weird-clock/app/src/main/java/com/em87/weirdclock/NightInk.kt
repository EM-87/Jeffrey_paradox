package com.em87.weirdclock

/**
 * The night's ink, for things drawn in the day's colours that have to
 * stand on the night's dark: the alarms beside the dial on its side at
 * night — see [MainActivity].
 *
 * Drawn for light mode they are dark words on a pale page, and the night
 * cannot simply take that down, which leaves a grey page — "dan mucha luz
 * con tanto gris". So their light is turned the other way round first:
 * each colour's luminance Y, by Rec. 709's weights, becomes 1 − Y, and
 * its colour is kept — the same amount added to each of its channels,
 * 1 − 2Y, which leaves the differences between them, its hue and its
 * chroma, as they were. The page goes black, the words go light, a teal
 * switch stays teal. Then all of it is taken down to what the night
 * leaves of a colour, as the dial is. Drawn for dark mode they are light
 * words on the dark already, and are only taken down.
 */
object NightInk {

    /** Rec. 709's weights on the three channels. */
    private const val RED = 0.2126f
    private const val GREEN = 0.7152f
    private const val BLUE = 0.0722f

    /**
     * The colour matrix: [turned] round in luminance first if so, then
     * taken down to [keep] of itself — on the channels' numbers, 0 to 255,
     * as a colour matrix works.
     */
    fun matrix(turned: Boolean, keep: Float): android.graphics.ColorMatrix {
        val m = if (turned) floatArrayOf(
            1f - 2f * RED, -2f * GREEN, -2f * BLUE, 0f, 255f,
            -2f * RED, 1f - 2f * GREEN, -2f * BLUE, 0f, 255f,
            -2f * RED, -2f * GREEN, 1f - 2f * BLUE, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        ) else floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        for (row in 0 until 3) for (col in 0 until 5) m[row * 5 + col] *= keep
        return android.graphics.ColorMatrix(m)
    }

    /** What [matrix] does to one colour, for the tests. */
    internal fun ink(colour: Int, turned: Boolean, keep: Float): Int {
        val m = matrix(turned, keep).array
        val c = floatArrayOf(((colour shr 16) and 0xFF).toFloat(), ((colour shr 8) and 0xFF).toFloat(), (colour and 0xFF).toFloat())
        fun channel(row: Int): Int =
            (m[row * 5] * c[0] + m[row * 5 + 1] * c[1] + m[row * 5 + 2] * c[2] + m[row * 5 + 4]).toInt().coerceIn(0, 255)
        return (colour and 0xFF000000.toInt()) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
    }
}
