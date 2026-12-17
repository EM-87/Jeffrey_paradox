package com.em87.weirdclock

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * Two of the world's bubbles knocking together, felt in the hand.
 *
 * "Por gamificación haz que cuando las burbujas del reloj mundial choquen
 * se produzca una breve vibración." Brief, because it is a knock and not a
 * notification, and as hard as the two met: where the phone has the tick
 * its own controls make, that, played as loud as the knock; where it can
 * only buzz, [MS] milliseconds of it, as strong as the knock where the
 * motor can be told how strong. On the phone's own word about touch
 * feedback, as the chronograph's pushers are — see [Pusher.wanted].
 */
object Knock {

    /** How long a knock buzzes, where the phone has no tick to play. */
    const val MS = 12L

    /** Felt as hard as [strength], nought to one. */
    fun buzz(context: Context, strength: Float) {
        if (!Pusher.wanted(context)) return
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        val hard = strength.coerceIn(0f, 1f)
        when {
            Build.VERSION.SDK_INT >= 30 &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) ->
                vibrator.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, hard)
                        .compose()
                )
            Build.VERSION.SDK_INT >= 26 ->
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        MS,
                        if (vibrator.hasAmplitudeControl()) amplitude(hard) else VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            else -> {
                @Suppress("DEPRECATION")
                vibrator.vibrate(MS)
            }
        }
    }

    /** The motor's strength, one to 255, for a knock as hard as [strength]: never nothing, which the motor refuses. */
    fun amplitude(strength: Float): Int = (1f + strength.coerceIn(0f, 1f) * 254f).let { Math.round(it) }
}
