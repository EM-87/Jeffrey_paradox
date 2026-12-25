package com.em87.weirdclock

import android.content.Context
import android.media.AudioAttributes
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

    /**
     * Whether something else is playing, for what would be music over
     * somebody's music: the planets — see [SkySinger].
     *
     * The phone says whether anything is, and this clock's own tick is
     * something: it goes through the same speaker. What is playing says
     * what it is for, though, and every sound of this clock's says that it
     * is a signal, which nobody's music does. Phones older than that are
     * taken at their word, and a planet touched on the tick sings on the
     * next.
     */
    fun music(context: Context): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        if (!audio.isMusicActive) return false
        if (Build.VERSION.SDK_INT < 26) return true
        return audio.activePlaybackConfigurations.any {
            it.audioAttributes.usage in MUSICAL && it.audioAttributes.contentType != AudioAttributes.CONTENT_TYPE_SONIFICATION
        }
    }

    /** What a player says it is for that somebody is listening to: or that it does not say. */
    private val MUSICAL = setOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME, AudioAttributes.USAGE_UNKNOWN)
}
