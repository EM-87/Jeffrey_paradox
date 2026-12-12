package com.em87.weirdclock

import android.content.Context
import android.media.AudioManager
import android.os.Build

/**
 * Whether somebody is on the phone.
 *
 * Asked for from a phone: during a call the bells should not sound, nor
 * anything like them — the clock talking into somebody's call is a clock
 * in the way. What a call is, here, is what the phone's own sound says it
 * is doing: a call, a call over the internet, one ringing in, or one being
 * screened. Asked of the phone's sound rather than of the telephone, which
 * would want a permission for something that needs none.
 *
 * The clock's own voices ask this — see [ChimePlayer.hushed]. An alarm
 * does not: it is not the clock talking, it is the reason it was set.
 */
object OnTheLine {

    fun now(context: Context): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        return when (audio.mode) {
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_RINGTONE -> true
            else -> Build.VERSION.SDK_INT >= 30 && audio.mode == AudioManager.MODE_CALL_SCREENING
        }
    }
}
