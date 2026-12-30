package com.em87.weirdclock

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException

/**
 * Where what the clock has learnt of its owner is kept: three doors —
 * [keep], [open] and [raze] — and nobody outside knows what is behind
 * them.
 *
 * First a moat. What is kept is as little as will do, and goes in thirty
 * days — see [Places] — and it lies in the one folder no backup takes: not
 * Android's to the Google account, not the copy it makes across to a new
 * phone, and not the clock's own file.
 *
 * Then a wall. It is sealed with a key that lives in the phone's security
 * chip — see [Rampart] — so that the file by itself, on another phone or in
 * anybody's hands, says nothing. A phone with no such chip keeps nothing:
 * what is learnt there lasts as long as the clock is running.
 *
 * And whatever goes wrong, it starts again. What does not open is thrown
 * away and learnt anew, in three nights, and the clock is a clock all the
 * while.
 *
 * With nothing learnt there is nothing here, neither a file nor a key.
 */
internal object Castle {

    /** What it is called. */
    const val FILE = "castle"

    /** What is in it, which is sealed with it: so far, one thing. */
    private const val PLACES = "places"

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE)

    /** Whether anything is kept. */
    fun kept(context: Context): Boolean = file(context).isFile

    /** There is something the phone would not open just now: nothing is written over it. */
    @Volatile
    private var shut = false

    /**
     * [text] kept, in place of whatever was: all of it or, if there is no
     * room or nowhere to keep a key, none, and what there was is still
     * there. It is on the flash before it takes the other's place, so that
     * a battery pulled out between the two leaves one of them and not half
     * of either. Unless, by the time its turn has come, it is [still]
     * wanted no more. Whether it was.
     */
    @Synchronized
    fun keep(context: Context, text: String, still: () -> Boolean = { true }): Boolean {
        if (shut || !still()) return false
        val bytes = text.toByteArray(Charsets.UTF_8)
        val sealed = Rampart.seal(bytes.copyOf((bytes.size / EVEN + 1) * EVEN), PLACES) ?: return false
        val spare = File(context.noBackupFilesDir, "$FILE.new")
        return try {
            FileOutputStream(spare).use {
                it.write(sealed)
                it.fd.sync()
            }
            spare.renameTo(file(context))
        } catch (e: IOException) {
            spare.delete()
            false
        }
    }

    /**
     * What is kept, or null for nothing. What the build before the wall
     * left there in the clear is sealed as it is read, or on a phone that
     * will not seal it, taken away; and so is what is sealed with a key
     * that the phone no longer has in a safe place.
     *
     * What has been touched, or has lost its key, is thrown away; and so is
     * anything in the clear once there is a key, which this clock cannot
     * have left there. What the phone will not open just now, though
     * nothing is wrong with it — its keystore is busy, or has only just
     * been started — is left for the next time the clock is; and so for
     * [SHUT_MS] after it was last written, which a home is every day, after
     * which it is thrown away as well.
     */
    @Synchronized
    fun open(context: Context): String? {
        shut = false
        val file = file(context)
        val bytes = try {
            if (!file.isFile) return null
            file.readBytes()
        } catch (e: IOException) {
            return null
        }
        repeat(TRIES) {
            try {
                if (Rampart.isSealed(bytes)) {
                    return Rampart.open(bytes, PLACES).toString(Charsets.UTF_8).trimEnd('\u0000').also { if (Rampart.isAdrift()) raze(context) }
                }
                if (Rampart.hasKey()) throw Rampart.Broken("in the clear")
                return bytes.toString(Charsets.UTF_8).also { if (!keep(context, it)) raze(context) }
            } catch (e: Rampart.Broken) {
                raze(context)
                return null
            } catch (e: GeneralSecurityException) {
                // Not just now.
            } catch (e: ProviderException) {
                // Nor so.
            }
        }
        shut = Math.abs(System.currentTimeMillis() - file.lastModified()) < SHUT_MS
        if (!shut) raze(context)
        return null
    }

    /** Nothing kept, and no key that would open what there was if anybody had a copy of it. */
    @Synchronized
    fun raze(context: Context) {
        shut = false
        file(context).delete()
        File(context.noBackupFilesDir, "$FILE.new").delete()
        Rampart.raze()
    }

    /** What is sealed is made up to a whole number of these, in bytes, so that how long it is does not say how many places there are. */
    private const val EVEN = 1024

    /** How many times it is tried in one go, and for how long it is left there to be tried again. */
    private const val TRIES = 2
    private const val SHUT_MS = 3 * 24 * 3_600_000L
}
