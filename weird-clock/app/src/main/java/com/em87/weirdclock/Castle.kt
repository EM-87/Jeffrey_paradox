package com.em87.weirdclock

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Where what the clock has learnt of its owner is kept: three doors —
 * [keep], [open] and [raze] — and nobody outside knows what is behind
 * them.
 *
 * So far it is a moat. What is kept is as little as will do, and goes in
 * thirty days — see [Places] — and it lies in the one folder no backup
 * takes: not Android's to the Google account, not the copy it makes across
 * to a new phone, and not the clock's own file. Beyond that it is as safe
 * as anything of an app's is on a phone, which is that no other app can
 * read it, and that it is sealed from when the phone is started until it
 * is first unlocked.
 *
 * With nothing learnt there is nothing here, not so much as an empty file.
 */
internal object Castle {

    /** What it is called. */
    const val FILE = "castle"

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE)

    /**
     * [text] kept, in place of whatever was: all of it or, if there is no
     * room, none, and what there was is still there. It is on the flash
     * before it takes the other's place, so that a battery pulled out
     * between the two leaves one of them and not half of either. Whether
     * it was.
     */
    fun keep(context: Context, text: String): Boolean {
        val spare = File(context.noBackupFilesDir, "$FILE.new")
        return try {
            FileOutputStream(spare).use {
                it.write(text.toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            spare.renameTo(file(context))
        } catch (e: IOException) {
            spare.delete()
            false
        }
    }

    /** What is kept, or null for nothing. */
    fun open(context: Context): String? = try {
        file(context).takeIf { it.isFile }?.readText()
    } catch (e: IOException) {
        null
    }

    /** Nothing kept. */
    fun raze(context: Context) {
        file(context).delete()
        File(context.noBackupFilesDir, "$FILE.new").delete()
    }
}
