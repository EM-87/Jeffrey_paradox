package com.em87.weirdclock

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Why the app last went down, as far as it and the phone know, for a row
 * in the settings that says so and can be sent to somebody.
 *
 * "Se me acaba de crashear la app… ya no abre… el whitescreen me ha
 * saltado." Three messages from the one person who could see it, and
 * nothing in any of them that says where: Android writes the reason down
 * and shows it to nobody without a cable. So two things are read here.
 * What the app itself wrote as it fell — see [listen] — and, from Android
 * 11, what the phone keeps of the last times it ended: an error, a screen
 * that stopped answering and what it was doing, the memory running out.
 * The second is there for falls from before this was.
 *
 * Nothing of it leaves the phone but by the hand of whoever is holding it:
 * it is in the folder no backup takes.
 */
object LastFall {

    /** What the app wrote as it went down. */
    private const val FILE = "last-fall.txt"

    /** There from the moment the app starts to open until it is up — see [opening]. */
    private const val OPENING = "opening"

    /** How many of the phone's own notes are read. */
    private const val MOST = 5

    /** As much of a stack as says where it was. */
    private const val LINES = 60

    /** A fall: when, and what kind, as a phrase of the settings row. */
    class Fall(val atMs: Long, val kind: Int, val told: String)

    @Volatile
    private var listening = false

    /** Where [name] is, brought from where every build before this one had it, which is copied to the Google account. */
    private fun place(context: Context, name: String): File {
        val here = File(context.noBackupFilesDir, name)
        val before = File(context.filesDir, name)
        if (before.exists() && (here.exists() || !before.renameTo(here))) before.delete()
        return here
    }

    /** What an older build wrote brought here without waiting for anybody to ask for it, which may be never: see [PhoneOnly.tidy]. */
    fun moveOut(context: Context) {
        place(context, FILE)
        place(context, OPENING)
    }

    /** Writes down any error that ends the app, on whatever thread, and then lets it end it. */
    fun listen(context: Context) {
        if (listening) return
        listening = true
        val app = context.applicationContext ?: context
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            note(app, thread, error)
            before?.uncaughtException(thread, error)
        }
    }

    /** The note: when, on which thread, and the error with its causes. */
    internal fun note(context: Context, thread: Thread, error: Throwable) {
        try {
            place(context, FILE).writeText(
                "${System.currentTimeMillis()}\n${thread.name}\n" +
                    error.stackTraceToString().lineSequence().take(3 * LINES).joinToString("\n")
            )
        } catch (e: Throwable) {
            // With no room for a note there is nothing to do about it here.
        }
    }

    // ------------------------------------------------------------ the opening

    /**
     * Says the app has begun to open, and whether the last time it did it
     * never got as far as being open: [opened] was not called.
     */
    fun opening(context: Context): Boolean = try {
        !place(context, OPENING).createNewFile()
    } catch (e: java.io.IOException) {
        false
    }

    /** It is up, or has been left as anybody leaves it. */
    fun opened(context: Context) {
        place(context, OPENING).delete()
    }

    // -------------------------------------------------------------- the telling

    /** The app's own note, if it has ever written one. */
    private fun own(context: Context): Fall? = try {
        val lines = place(context, FILE).readLines()
        Fall(lines[0].toLong(), R.string.fall_error, "[${lines[1]}] " + lines.drop(2).joinToString("\n"))
    } catch (e: Exception) {
        null
    }

    /** Every unexpected end on record, the last first. */
    fun falls(context: Context): List<Fall> {
        val out = ArrayList<Fall>()
        own(context)?.let { out += it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) out += phones(context)
        return out.sortedByDescending { it.atMs }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun phones(context: Context): List<Fall> = try {
        context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, 0)
            .mapNotNull { exit ->
                val kind = when (exit.reason) {
                    ApplicationExitInfo.REASON_CRASH,
                    ApplicationExitInfo.REASON_CRASH_NATIVE,
                    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> R.string.fall_error
                    ApplicationExitInfo.REASON_ANR -> R.string.fall_frozen
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> R.string.fall_closed
                    // Out of memory with the clock on the screen, that is:
                    // ended while nobody was looking it is how a phone lives.
                    ApplicationExitInfo.REASON_LOW_MEMORY,
                    ApplicationExitInfo.REASON_SIGNALED ->
                        if (exit.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) R.string.fall_memory else null
                    else -> null
                } ?: return@mapNotNull null
                Fall(
                    exit.timestamp, kind,
                    "reason ${exit.reason}, status ${exit.status}, importance ${exit.importance}, " +
                        "pss ${exit.pss shr 10} MB, rss ${exit.rss shr 10} MB\n${exit.description.orEmpty()}\n" +
                        (if (exit.reason == ApplicationExitInfo.REASON_ANR) stuckAt(exit) else "")
                )
            }
            .take(MOST)
    } catch (e: Exception) {
        emptyList()
    }

    /** What the thread that draws was doing when it stopped answering: its stack, out of the phone's trace of them all. */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun stuckAt(exit: ApplicationExitInfo): String = try {
        exit.traceInputStream?.bufferedReader()?.use { mainOf(it.lineSequence()) }.orEmpty()
    } catch (e: Exception) {
        ""
    }

    /** The main thread's own paragraph of a trace of all of them. */
    internal fun mainOf(trace: Sequence<String>): String =
        trace.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.take(LINES).joinToString("\n")

    /** When and what the last one was, for the row; null with none on record. */
    fun summary(context: Context): String? {
        val last = falls(context).firstOrNull() ?: return null
        val at = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last.atMs))
        return context.getString(R.string.pref_last_fall_at, at, context.getString(last.kind))
    }

    /** All of it, to be read or sent: which build, which phone, and each fall with where it was. */
    fun report(context: Context): String {
        val build = context.packageManager.getPackageInfo(context.packageName, 0)
        val head = "Weird Clock ${build.versionName}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), " +
            "${Build.MANUFACTURER} ${Build.MODEL}, heap ${Runtime.getRuntime().maxMemory() shr 20} MB"
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        return falls(context).joinToString("\n\n", prefix = "$head\n\n") {
            "== ${stamp.format(Date(it.atMs))} ${context.getString(it.kind)}\n${it.told.trim()}"
        }
    }
}
