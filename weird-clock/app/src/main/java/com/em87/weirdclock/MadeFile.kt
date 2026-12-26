package com.em87.weirdclock

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/**
 * What was made of the pictures of the world's cloud, kept on the disc
 * beside them.
 *
 * Making one takes a phone the better part of a second, there are a dozen
 * hours and a week of days, and every time the app was opened it began
 * again: the globe stood there bare and the clouds came on when they came —
 * "no cargan las nubes". Read back it is a few milliseconds.
 */
object MadeFile {

    /**
     * Which making of them this is, of all there have been: to be put one up
     * by whoever changes anything they are made with, for what is on the
     * disc is then no longer what would be made — and there is a test that
     * knows what comes of one hour and of one day, and says so when it does
     * not.
     *
     * It was when the app had been put on the phone. So every new version
     * began by making all of it again, to end nearly always with what it had
     * just thrown away.
     */
    const val BY = 1

    /** What [reading] reads of the file [from], or null: for one that is not there, or is cut short, or is of something else than [key] says. */
    fun <T : Any> read(from: File, key: String, reading: (DataInputStream) -> T): T? = try {
        DataInputStream(InflaterInputStream(from.inputStream().buffered(1 shl 16))).use { on ->
            if (on.readUTF() == "$key/$BY") reading(on) else null
        }
    } catch (e: Exception) {
        null
    }

    /** Writes in the file [to] what [writing] writes, as being of [key]. */
    fun write(to: File, key: String, writing: (DataOutputStream) -> Unit) {
        whole(to, packed(Deflater(Deflater.BEST_SPEED)) { out ->
            out.writeUTF("$key/$BY")
            writing(out)
        })
    }

    /** Some [bytes] put in a file all at once: written beside it and moved into its place — see [DailyImageStore]. Whether they were. */
    fun whole(to: File, bytes: ByteArray): Boolean = try {
        val part = File(to.path + ".part")
        part.writeBytes(bytes)
        part.renameTo(to) || run { part.delete(); false }
    } catch (e: Exception) {
        false
    }

    /** What [writing] writes, by a [packer] that is let go of here: a stream gives back only one of its own. */
    internal fun packed(packer: Deflater, writing: (DataOutputStream) -> Unit): ByteArray = try {
        val bytes = ByteArrayOutputStream(1 shl 18)
        DataOutputStream(DeflaterOutputStream(bytes, packer)).use(writing)
        bytes.toByteArray()
    } finally {
        packer.end()
    }
}
