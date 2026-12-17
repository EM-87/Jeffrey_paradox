package com.em87.weirdclock

/**
 * How a face comes in to the part of it that is read: the world opening
 * out over its dial — see [HemisphereView.enter] — and the solar system
 * pushed out to the year's calendar — see [ClockView.calendarWatched].
 *
 * "No hay animación de entrada al modo calendario en el orrery, sí que da
 * un salto violento. Habría que revisar las nuevas animaciones." Both came
 * in on the curve the material guidelines call emphasised, away briskly
 * and a long time arriving, and both drew the zoom along it as a number:
 * a quarter of the time took more than half the way, and the way was
 * counted in the wrong units. A zoom is seen as a ratio — from one to two
 * looks as far as from two to four — so a zoom moved evenly as a number
 * does most of its visible moving at the start, where each step is the
 * largest share of the size it is. Together the two made the first few
 * hundred milliseconds a jump.
 *
 * So the way is counted as a ratio, the zoom going along the logarithm of
 * itself, and timed by the smootherstep 6t⁵ − 15t⁴ + 10t³: it sets off and
 * arrives with neither speed nor acceleration, and in between goes at most
 * 15/8 of its average pace — the gentlest a polynomial can be and still
 * start and stop without a jerk.
 */
object Entrance {

    /** How far along it is, nought to one, at [fraction] of its time. */
    fun ease(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        return t * t * t * (t * (6f * t - 15f) + 10f)
    }

    /** The zoom at [fraction] of the way from [from] to [to], both above nought, counted as a ratio. */
    fun scale(from: Float, to: Float, fraction: Float): Float =
        (from * Math.pow((to / from).toDouble(), ease(fraction).toDouble())).toFloat()
}
