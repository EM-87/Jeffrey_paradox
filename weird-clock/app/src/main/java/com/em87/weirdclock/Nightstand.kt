package com.em87.weirdclock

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

    /** How often it glances, on the clock that does not wake the phone. */
    const val GLANCE_MS = 2 * 60_000L

    /** How often it makes its round, on the one that does. */
    const val ROUND_MS = 10 * 60_000L

    /** How soon it looks again at a phone on its charger and in somebody's hands. */
    const val SOON_MS = 60_000L

    /** And at one on its charger somewhere that is not home, or not known to be. */
    const val AWAY_MS = 5 * 60_000L
}
