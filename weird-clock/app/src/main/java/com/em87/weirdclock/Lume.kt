package com.em87.weirdclock

/**
 * Luminous paint, as on a diver's watch, for the dial at night.
 *
 * "Luminiscencia de noche: que brille y se vaya apagando poco a poco, como
 * la pintura de verdad." The paint is strontium aluminate (Super-LumiNova
 * and its kind): charged by the light of the day, it gives the light back
 * in the dark, bright at first and then less and less all night — not
 * exponentially, as a single excited state would, but nearly as a power of
 * the time, because the charge is held in traps of every depth and the
 * shallow ones empty first: L(t) = L₀·(1 + t/[TAU_MS])^(−[POWER]), with τ
 * a minute and a half and the power 1.1 — the shape such afterglows are
 * found to have, a power a little over one. By it the paint gives at ten
 * minutes a fifth of what it gave at the first, and at the hour a
 * thirtieth.
 *
 * The eye does not see luminance; it sees brightness, which in the dark
 * goes roughly as its cube root (Stevens' law for a patch seen dark
 * adapted, exponent a third). So what is drawn is that: a glow that has
 * lost half of itself to the eye in the first ten minutes, a quarter is
 * left after an hour, and still a faint tenth at dawn — as the paint is
 * still just visible to an eye that has been in the dark all night.
 */
object Lume {

    /** The colour the paint glows: the green of its emission near 520 nm. */
    const val COLOUR = 0xFF8CFF7A.toInt()

    /** The afterglow's time constant, and the power it falls by. */
    const val TAU_MS = 90_000.0
    const val POWER = 1.1

    /** Stevens' exponent for brightness, seen dark adapted. */
    const val SEEN = 1.0 / 3.0

    /** The luminance [ms] after the light went, as a share of what it was. */
    fun luminance(ms: Long): Double = Math.pow(1.0 + maxOf(0L, ms) / TAU_MS, -POWER)

    /** And how bright that looks, from one at the start towards nought. */
    fun glow(ms: Long): Float = Math.pow(luminance(ms), SEEN).toFloat()

    /**
     * What such paint gives, measured: its luminance by DIN 67510-1, in
     * candelas a square metre, five, ten and sixty minutes after the
     * light went — 0.690, 0.350 and 0.050 for a strontium aluminate green
     * (Honeywell's Lumilux SN-F25) — against the minutes.
     */
    private val MEASURED_MINUTES = doubleArrayOf(5.0, 10.0, 60.0)
    private val MEASURED_CANDELAS = doubleArrayOf(0.690, 0.350, 0.050)

    /**
     * The paint's light just charged, in candelas a square metre: the
     * curve of [luminance] laid on the measurements by least squares in
     * the logarithm, its shape kept and its height fitted — 3.24. The
     * shape agrees with them to within a tenth: ten minutes give 0.53 of
     * five against 0.51 measured, the hour 0.16 of ten against 0.14.
     */
    val CANDELAS: Double = run {
        var sum = 0.0
        for (i in MEASURED_MINUTES.indices) {
            sum += Math.log(MEASURED_CANDELAS[i]) - Math.log(luminance((MEASURED_MINUTES[i] * 60_000.0).toLong()))
        }
        Math.exp(sum / MEASURED_MINUTES.size)
    }

    /** The paint's light [ms] after it was charged, in candelas a square metre. */
    fun candelas(ms: Long): Double = CANDELAS * luminance(ms)

    /** sRGB's curve undone: the light a channel's number [code], 0 to 255, stands for, nought to one. */
    fun light(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    /** And put back: the number, 0 to 255, for a light nought to one. */
    fun code(light: Double): Int {
        val l = light.coerceIn(0.0, 1.0)
        val v = if (l <= 0.0031308) 12.92 * l else 1.055 * Math.pow(l, 1.0 / 2.4) - 0.055
        return (v * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }

    /** How much of the light of the screen's white the paint's colour gives, at full: Rec. 709's weights on its channels' light. */
    val COLOUR_Y: Double =
        0.2126 * light((COLOUR shr 16) and 0xFF) + 0.7152 * light((COLOUR shr 8) and 0xFF) + 0.0722 * light(COLOUR and 0xFF)

    /**
     * The colour to light the screen's pixels with so that they give
     * [candelas] a square metre — [share] of them, for the light the paint
     * throws round it — on a screen whose white is [nits]: the paint's
     * colour taken down in light by candelas / (nits · Y), as far as the
     * screen goes. At its full colour it gives what the screen has, and no
     * more: "que al bajar el brillo de la pantalla suban su valor luminoso
     * de modo que se ajuste para conservar esas X candelas mientras pueda".
     */
    fun onScreen(candelas: Double, nits: Double, share: Double = 1.0): Int {
        val k = if (nits <= 0.0) 1.0 else (candelas * share / (nits * COLOUR_Y)).coerceIn(0.0, 1.0)
        fun channel(shift: Int) = code(light((COLOUR shr shift) and 0xFF) * k)
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * How much of its light the dial keeps, the paint aside, with the
     * screen at [level], nought to one: all of it from [DIM_FROM] up,
     * nothing from [DIM_OUT] down, and between them evenly in the
     * logarithm of the level, as the eye takes light. "A brillos bajos
     * (un 10 %, digamos) dimmar la esfera entera (a excepción del glow in
     * the dark)… y debería llegar un punto (digamos 1 %) donde
     * prácticamente solo se vean los puntos."
     */
    fun dialLeft(level: Double): Float {
        if (level >= DIM_FROM) return 1f
        if (level <= DIM_OUT) return 0f
        return (Math.log(level / DIM_OUT) / Math.log(DIM_FROM / DIM_OUT)).toFloat()
    }

    /** The screen's levels the dial starts going down at, and is gone by, leaving the paint. */
    const val DIM_FROM = 0.10
    const val DIM_OUT = 0.01
}
