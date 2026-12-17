package com.em87.weirdclock

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.preference.PreferenceManager
import java.util.Calendar

/**
 * The clock on the bedside table: put on its charger at night, at home,
 * the phone comes up by itself as the clock on its side — see [Exhibit].
 *
 * "¿Sería posible lanzar la app cuando se detecte carga? … La idea es
 * poner el modo exposición, pero que solo ocurra (opcionalmente) en los
 * horarios del modo nocturno, y haciendo uso de la detección de
 * domicilio. De esta manera salta solo cuando te vas a la cama, y como
 * dices no en el coche ni cuando le pides al del bar que te lo cargue un
 * rato."
 *
 * Android tells no app that is not running that a charger has gone in:
 * the broadcast that says so stopped reaching apps that were asleep in
 * Android 8, and what the scheduler offers instead waits until the
 * battery has gained a percent and then a quarter of an hour more. So
 * the app looks, and looks the way that costs nothing while nothing can
 * happen: with an alarm on the clock that does not wake the phone, which
 * a sleeping phone holds back and delivers the moment anything wakes it
 * — and putting it on a charger is what wakes it, screen and all. A
 * second, slower look does wake it, for the phone whose screen stays dark
 * when the charger goes in, and the phone's deep sleep holds that one
 * back until the charger ends the sleep. All of it only in the night's
 * hours, when asked to keep to them — see [NightWindow] — and outside
 * them a single call at their start.
 *
 * Once each time it goes on the charger, and only for a time on the
 * charger that began while something was watching — see [armedAfter]: a
 * clock put away is not brought back until the phone has been taken off
 * and put on again. Never over a phone in somebody's hands, a call, or an
 * alarm ringing; and, when asked, only at home — known by the home's own
 * network, or by a fix of the last minutes — see [Residence.atHomeNow].
 * Not knowing is not being at home.
 *
 * What it decides is pure, here, from what is true now — see [decide]
 * and [plan] — and the phone's side of it is below them.
 */
object Nightstand {

    /** What a look decides. */
    enum class Verdict {
        /** Switched off: nothing watches. */
        OFF,

        /** On, but Android would not let it come up by itself: nothing watches until that changes — see [Facts.mayOpen]. */
        BARRED,

        /** Outside the night's hours, when asked to keep to them: nothing until they begin. */
        DAY,

        /** Off its charger: armed, so that the next time it is put on, it comes up. */
        LOOSE,

        /** On its charger, but this time on it has had its clock already, or began before anything was watching. */
        SPENT,

        /** On its charger and due, but the phone is in somebody's hands, or on a call, or an alarm is ringing. */
        BUSY,

        /** On its charger and due, but not at home, or not known to be, when asked to be. */
        AWAY,

        /** Up it comes. */
        SHOW
    }

    /**
     * What is true now: whether it is switched [on]; whether Android lets
     * it come up from behind — [mayOpen]; whether it keeps to the night's
     * hours — [nightOnly] — and the hour now and the window's two pins;
     * whether the phone is on a charger, null when the battery will not
     * say; whether it is [armed]; whether the phone is [inHand] — its
     * screen on and unlocked; whether a call or an alarm makes it [busy];
     * and whether it keeps to home — [homeOnly] — with the question of
     * where the phone is, asked only if it comes to that.
     */
    class Facts(
        val on: Boolean,
        val mayOpen: Boolean,
        val nightOnly: Boolean,
        val hour: Int,
        val from: Int,
        val to: Int,
        val plugged: Boolean?,
        val armed: Boolean,
        val inHand: Boolean,
        val busy: Boolean,
        val homeOnly: Boolean,
        val atHome: () -> Boolean?
    )

    /** What to do, given [f] — see [Verdict]. Where the phone is is asked last, and only when it is all that is left. */
    fun decide(f: Facts): Verdict = when {
        !f.on -> Verdict.OFF
        !f.mayOpen -> Verdict.BARRED
        f.nightOnly && !NightWindow.isNight(f.hour, f.from, f.to) -> Verdict.DAY
        f.plugged != true -> Verdict.LOOSE
        !f.armed -> Verdict.SPENT
        f.inHand || f.busy -> Verdict.BUSY
        f.homeOnly && f.atHome() != true -> Verdict.AWAY
        else -> Verdict.SHOW
    }

    /**
     * Whether the next look finds it armed, after one that decided
     * [verdict] with it [armed]: armed by a look that found the phone off
     * its charger; disarmed by coming up, by the day, and by anything that
     * stopped the watching; and left as it was by the rest.
     */
    fun armedAfter(verdict: Verdict, armed: Boolean): Boolean = when (verdict) {
        Verdict.LOOSE -> true
        Verdict.OFF, Verdict.BARRED, Verdict.DAY, Verdict.SHOW -> false
        Verdict.SPENT, Verdict.BUSY, Verdict.AWAY -> armed
    }

    /**
     * When to look again: [glanceAt] on the clock that never wakes the
     * phone, [wakeAt] on the one that does, and whether that one may wake
     * it [throughDoze] — out of the deep sleep a phone left alone falls
     * into. Null for not at all.
     */
    class Plan(val glanceAt: Long?, val wakeAt: Long?, val throughDoze: Boolean)

    /**
     * When to look again after [verdict], at [nowMs], with the night
     * starting at [from] o'clock.
     *
     * The day: once, at the start of the night, even out of the deep
     * sleep, because it is what tells a phone already on its charger when
     * the night began from one put on it since. Waiting for the charger to
     * go in or come out: a glance every [GLANCE_MS] that never wakes the
     * phone, and a round every [ROUND_MS] that does, which the deep sleep
     * holds back and the charger, ending it, lets through. On the charger
     * and due: the phone is awake and plugged in, and what it waits for —
     * a screen put down, a network found — wakes nothing, so it looks
     * for itself, [SOON_MS] or [AWAY_MS] on.
     */
    fun plan(verdict: Verdict, nowMs: Long, from: Int): Plan = when (verdict) {
        Verdict.OFF, Verdict.BARRED -> Plan(null, null, false)
        Verdict.DAY -> Plan(null, NightWindow.nextStart(nowMs, from), true)
        Verdict.LOOSE, Verdict.SPENT, Verdict.SHOW -> Plan(nowMs + GLANCE_MS, nowMs + ROUND_MS, false)
        Verdict.BUSY -> Plan(null, nowMs + SOON_MS, true)
        Verdict.AWAY -> Plan(null, nowMs + AWAY_MS, true)
    }

    // ------------------------------------------------------------ the phone

    /**
     * Looks: what is true now, decided — see [decide] — acted on, and the
     * next look booked — see [plan]. Called by its own two alarms, by the
     * phone starting, the app being updated and the clock being set or
     * moved — see [RearmReceiver] — by the settings, by the clock coming
     * to the front, and by the charger coming out under the clock. What
     * it decided, for whoever asks.
     */
    fun look(context: Context, nowMs: Long = System.currentTimeMillis()): Verdict {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val from = prefs.getInt(Prefs.NIGHT_FROM, NightWindow.DEFAULT_FROM)
        val armed = prefs.getBoolean(Prefs.NIGHTSTAND_ARMED, false)
        val verdict = decide(
            Facts(
                on = prefs.getBoolean(Prefs.NIGHTSTAND, false),
                mayOpen = mayOpen(context),
                nightOnly = prefs.getBoolean(Prefs.NIGHTSTAND_NIGHT, true),
                hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY),
                from = from,
                to = prefs.getInt(Prefs.NIGHT_TO, NightWindow.DEFAULT_TO),
                plugged = Residence.charging(context),
                armed = armed,
                inHand = inHand(context),
                busy = AlarmService.ringing || OnTheLine.now(context),
                homeOnly = prefs.getBoolean(Prefs.NIGHTSTAND_HOME, true),
                atHome = { Residence.atHomeNow(context, nowMs) }
            )
        )
        // Written before the screen is asked for, so that the screen's own
        // first look, or a second alarm due at the same moment, finds it
        // spent.
        val after = armedAfter(verdict, armed)
        if (after != armed) prefs.edit().putBoolean(Prefs.NIGHTSTAND_ARMED, after).apply()
        if (verdict == Verdict.SHOW) open(context, nowMs)
        book(context, plan(verdict, nowMs, from))
        return verdict
    }

    /**
     * Whether Android lets the app bring its screen up from behind: before
     * Android 10, always; from it, with leave to draw over other apps,
     * which the owner gives in the phone's settings.
     */
    fun mayOpen(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)

    /** Whether the phone is in somebody's hands: its screen on, and not locked. */
    fun inHand(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true

    /** What brings the clock up as the bedside clock: a screen of its own, over whatever was left before. */
    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        .putExtra(MainActivity.EXTRA_NIGHTSTAND, true)

    /**
     * Asks for the screen, and notes when: a screen that never says it
     * came — see [cameUp] — is Android having said no, which the settings
     * then say.
     */
    private fun open(context: Context, nowMs: Long) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putLong(Prefs.NIGHTSTAND_TRIED, nowMs).apply()
        try {
            context.startActivity(intent(context))
        } catch (e: RuntimeException) {
            // Refused outright: the same as refused in silence, and noted
            // the same way, by the screen never saying it came.
        }
    }

    /** The screen came, at [nowMs]: see [open]. */
    fun cameUp(context: Context, nowMs: Long = System.currentTimeMillis()) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putLong(Prefs.NIGHTSTAND_CAME, nowMs).apply()
    }

    /**
     * Books the next look: the glance on the clock that does not wake the
     * phone, exact, and allowed through the deep sleep so that the ration
     * Android keeps on an app's ordinary alarms by how recently it was
     * opened never holds it back — see [ClockWidgetProvider] — and the
     * round on the one that does, through the deep sleep or not as the
     * plan says. Either one not wanted is taken back.
     */
    private fun book(context: Context, plan: Plan) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val glance = pending(context, ACTION_GLANCE)
        val round = pending(context, ACTION_ROUND)
        if (plan.glanceAt == null) manager.cancel(glance) else exact(manager, AlarmManager.RTC, plan.glanceAt, glance, true)
        if (plan.wakeAt == null) manager.cancel(round) else exact(manager, AlarmManager.RTC_WAKEUP, plan.wakeAt, round, plan.throughDoze)
    }

    private fun exact(manager: AlarmManager, type: Int, at: Long, operation: PendingIntent, throughDoze: Boolean) {
        try {
            if (throughDoze) manager.setExactAndAllowWhileIdle(type, at, operation) else manager.setExact(type, at, operation)
        } catch (e: SecurityException) {
            // No exact alarms on this phone: a look a little late is still
            // a look.
            if (throughDoze) manager.setAndAllowWhileIdle(type, at, operation) else manager.set(type, at, operation)
        }
    }

    private fun pending(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, NightstandReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /**
     * What the settings say under its switch: what it is, while it is off;
     * on, what it is waiting for, which is the thing to know about
     * something that happens while nobody is looking — leave to come up
     * from behind, a night with hours in it, a home known, and known by
     * its network, which is how it is told in the dark — and with nothing
     * missing, when it comes up and when it last came; or that it tried
     * and Android said no.
     */
    fun describe(context: Context, nowMs: Long = System.currentTimeMillis()): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (!prefs.getBoolean(Prefs.NIGHTSTAND, false)) return context.getString(R.string.pref_nightstand_summary)
        if (!mayOpen(context)) return context.getString(R.string.nightstand_needs_overlay)
        val nightOnly = prefs.getBoolean(Prefs.NIGHTSTAND_NIGHT, true)
        val homeOnly = prefs.getBoolean(Prefs.NIGHTSTAND_HOME, true)
        val from = prefs.getInt(Prefs.NIGHT_FROM, NightWindow.DEFAULT_FROM)
        val to = prefs.getInt(Prefs.NIGHT_TO, NightWindow.DEFAULT_TO)
        if (nightOnly && Math.floorMod(from, 24) == Math.floorMod(to, 24)) {
            return context.getString(R.string.nightstand_no_night)
        }
        if (homeOnly) {
            val learned = if (Residence.learning(context)) Residence.learned(context, nowMs) else null
            if (learned?.home == null) return context.getString(R.string.nightstand_no_home)
            if (learned.networks.isEmpty()) return context.getString(R.string.nightstand_no_home_network)
        }
        val tried = prefs.getLong(Prefs.NIGHTSTAND_TRIED, 0L)
        val came = prefs.getLong(Prefs.NIGHTSTAND_CAME, 0L)
        if (tried > 0L && came < tried && nowMs - tried > ARRIVAL_MS) {
            return context.getString(R.string.nightstand_refused, whenOf(context, tried))
        }
        val window = NightWindow.label(from, to)
        val ready = when {
            nightOnly && homeOnly -> context.getString(R.string.nightstand_ready_night_home, window)
            nightOnly -> context.getString(R.string.nightstand_ready_night, window)
            homeOnly -> context.getString(R.string.nightstand_ready_home)
            else -> context.getString(R.string.nightstand_ready_always)
        }
        return if (came > 0L) ready + " " + context.getString(R.string.nightstand_came, whenOf(context, came)) else ready
    }

    /** A moment, as the phone writes a date and a time. */
    private fun whenOf(context: Context, ms: Long): String = android.text.format.DateUtils.formatDateTime(
        context,
        ms,
        android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_SHOW_DATE or
            android.text.format.DateUtils.FORMAT_ABBREV_MONTH
    )

    /** How long a screen asked for may take to say it came, before it is taken to have been refused. */
    const val ARRIVAL_MS = 60_000L

    /** The two alarms' own names: the glance, which never wakes the phone, and the round, which does. */
    const val ACTION_GLANCE = "com.em87.weirdclock.action.NIGHTSTAND_GLANCE"
    const val ACTION_ROUND = "com.em87.weirdclock.action.NIGHTSTAND_ROUND"

    /** How often it glances, on the clock that does not wake the phone. */
    const val GLANCE_MS = 2 * 60_000L

    /** How often it makes its round, on the one that does. */
    const val ROUND_MS = 10 * 60_000L

    /** How soon it looks again at a phone on its charger and in somebody's hands. */
    const val SOON_MS = 60_000L

    /** And at one on its charger somewhere that is not home, or not known to be. */
    const val AWAY_MS = 5 * 60_000L
}
