package com.em87.weirdclock

import android.graphics.Canvas

/**
 * What there is behind the world: the sky that is there.
 *
 * The world hung in a black that was a colour and nothing else. But it is
 * known which way it is being looked at from, and so what stands on the other
 * side of it: with the sun pinned to the right of a ball in December that is
 * the Whale and the Phoenix, and by June it has gone half way round and is
 * the Raven and the Centaur. So it is they that are there, each of the nine
 * hundred stars of [Nocturnal] and [StarBand] that is not hidden by the
 * world, where it is and the colour it is. The world turns in front of them
 * and they do not move, but for the four minutes a day it goes on round the
 * sun; from over you it is they that go round, as you go with the ground.
 *
 * And the moon, when that is where it is: it goes by behind the world once a
 * month, lit from where the world is lit from.
 *
 * No camera would have them in the picture. Beside a world in the sun a star
 * is thousands of times too faint, and an eye would see them with the world hid
 * by a hand. They are faint here, and they do not twinkle, for there is no
 * air to look at them through.
 */
internal object SkyBehind {

    /**
     * How wide the world is taken to be, in degrees, from where it is seen
     * from: as if from fifteen thousand kilometres off. It is drawn as it is
     * from very far, from where all there is behind it would be one point of
     * the sky; and a world that is brought nearer with two fingers is brought
     * nearer, and what is behind it stays as large as it was.
     */
    const val WORLD_DEG = 50.0

    /** The brightest are this many times as wide as the shorter side is, to where they are half as bright as in their middle; and none is less than so much. */
    private const val STAR = 0.0030
    private const val LEAST = 0.0011

    /** The moon's radius, of the shorter side: twice what it would be. */
    private const val MOON = 0.0105f

    /** How bright a star of the first magnitude is, of 255, how much less one a magnitude fainter, and the faintest. */
    private const val BRIGHT = 235.0
    private const val FAINTER = 40.0
    private const val FAINTEST = 80

    /** How far to the side of straight ahead there is anything to be asked of: the glass is not so tall. */
    private const val AHEAD = -0.2

    /**
     * Draws it on a glass [width] by [height] with the world in its middle,
     * [r] to its edge: the sky of [ms], turned as [Nocturnal.Paints.turn] of
     * [p] says — see [Hemisphere.amongStars]. With the moon in it, as it is
     * at [moonMs], or null for without.
     */
    fun draw(canvas: Canvas, width: Float, height: Float, r: Float, ms: Long, moonMs: Long?, p: Nocturnal.Paints) {
        Nocturnal.findStars(Nocturnal.centuriesTt(ms), p)
        val cx = width / 2f
        val cy = height / 2f
        val short = minOf(width, height)
        // Laid on the glass stereographically, as the nocturnal's are.
        val glass = short * Hemisphere.WORLD_BARE / Math.tan(Math.toRadians(WORLD_DEG / 4.0))
        val turn = p.turn
        for (i in 0 until Nocturnal.everywhere) {
            val a = p.directions[3 * i]
            val b = p.directions[3 * i + 1]
            val c = p.directions[3 * i + 2]
            val ahead = turn[6] * a + turn[7] * b + turn[8] * c
            if (ahead < AHEAD) continue
            val k = glass / (1.0 + ahead)
            val x = (k * (turn[0] * a + turn[1] * b + turn[2] * c)).toFloat()
            val y = (-k * (turn[3] * a + turn[4] * b + turn[5] * c)).toFloat()
            if (x * x + y * y < r * r || Math.abs(x) > cx || Math.abs(y) > cy) continue
            val v = Nocturnal.magnitude(i)
            val size = maxOf(short * STAR * Math.pow(10.0, -0.2 * (v - 1.0)).coerceAtMost(1.5), short * LEAST).toFloat()
            Nocturnal.drawStar(canvas, i, cx + x, cy + y, size, (BRIGHT - FAINTER * (v - 1.0)).toInt().coerceIn(FAINTEST, 255), p)
        }
        p.star.shader = null
        if (moonMs != null) Nocturnal.drawMoon(canvas, cx, cy, short * MOON, moonMs, glass, 1f, p)
    }
}
