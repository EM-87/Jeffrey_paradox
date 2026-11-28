package com.em87.weirdclock

import android.content.Context
import android.media.MediaPlayer

/**
 * The alarm sounds that are recordings of the thing itself, and not
 * this app's impression of it.
 *
 * There was one, for a long time: a newborn crying, which is in the
 * public domain and which nothing worked out by arithmetic comes near.
 * The animals that came after it were all worked out — a recording
 * carries a licence and arithmetic does not, it was said then, and the
 * app shipped exactly one sound file. And then it was asked what had
 * become of the realistic sounds: the baby seemed to be broken, and the
 * predators had never arrived.
 *
 * The baby was not broken where it mattered and was where it was heard.
 * An alarm has always played the recording. The list an alarm's sound is
 * chosen from played the impression, which is what the recording exists
 * to be better than, so that whoever chose it by ear was choosing a
 * sound they would never be woken by — see [player], which both now go
 * through.
 *
 * And the predators are here: a pack of wolves, a pack of coyotes and a
 * red fox, each recorded in Yellowstone and published by the park's own
 * sound library, whose page says of every file in it that it is in the
 * public domain and may be used without limitation, and asks to be
 * credited, which the list of sounds does and the README does. A stretch
 * of each: the loudest that is all animal, with the rumble under a
 * hundred and fifty hertz taken off, brought to the level of the others
 * and left a breath of quiet at the end, since each goes round.
 *
 * What a recording cannot do is fail quietly, so each has an impression
 * to fall back to — see [ChimePlayer.namedBuffer] — and the wolf's is
 * the howl it always had.
 */
object Recordings {

    /** The file [sound] is played from, or nought where there is none and it is worked out. */
    fun of(sound: String?): Int = when (sound) {
        Prefs.ALARM_SOUND_BABY -> R.raw.baby_cry
        Prefs.ALARM_SOUND_WOLF -> R.raw.wolves
        Prefs.ALARM_SOUND_COYOTE -> R.raw.coyotes
        Prefs.ALARM_SOUND_FOX -> R.raw.red_fox
        else -> 0
    }

    /**
     * What opens a file: the phone's own way of it, and in a test that
     * wants one that will not open, something else.
     */
    internal var opener: (Context, Int) -> MediaPlayer? = { context, file -> MediaPlayer.create(context, file) }

    /** Whether [sound] is one of them. */
    fun has(sound: String?): Boolean = of(sound) != 0

    /**
     * Whose recording [sound]'s is, as words to put beside its name, or
     * nought where nobody has asked to be named. The park's library asks
     * that the National Park Service be credited where appropriate, and
     * the place somebody chooses the sound is where that is.
     */
    fun credit(sound: String?): Int = when (sound) {
        Prefs.ALARM_SOUND_WOLF, Prefs.ALARM_SOUND_COYOTE, Prefs.ALARM_SOUND_FOX -> R.string.recording_credit_nps
        else -> 0
    }

    /**
     * Something to play [sound]'s recording with, at [volume] and going
     * round for ever if [looping] — not yet started — or null where it
     * has none, or where the file could not be opened, which is for
     * whoever asked to do something about.
     */
    fun player(context: Context, sound: String?, looping: Boolean, volume: Float): MediaPlayer? {
        val file = of(sound)
        if (file == 0) return null
        return try {
            opener(context, file)?.apply {
                isLooping = looping
                setVolume(volume, volume)
            }
        } catch (e: RuntimeException) {
            android.util.Log.w("Recordings", "the recording of $sound could not be opened", e)
            null
        }
    }
}
