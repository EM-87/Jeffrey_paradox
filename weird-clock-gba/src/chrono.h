/* chrono.h — the stopwatch, the countdown and the hourglass, as arithmetic.
 * Ported from the Android app at 40.40: Chronograph.kt (Chronograph,
 * Countdown), Hourglass.kt, and the laps, the CHEATER stamp, the countdown's
 * magnets and the crown from ClockView and MainActivity.
 *
 * Every time is in milliseconds on a clock that only goes forward (the
 * console's cycles, not the RTC), passed in, as on the phone, so the tests
 * can move it by hand.
 */
#ifndef CHRONO_H
#define CHRONO_H

#include "types.h"

typedef long long ms_t;

#define A_DAY_MS (24LL * 60 * 60 * 1000)

/* ---- the stopwatch ------------------------------------------------------ */

#define MAX_LAPS 40                  /* kept, as on the phone */
#define FAKE_LAP_TOLERANCE_MS 400    /* how far a lap may be from the truth */
#define CHEATER_MS 600000            /* how long the stamp stays: ten minutes */

typedef struct {
    ms_t ms;                         /* what the dial showed */
    int fake;                        /* and it was not the truth */
    u16 ang[3];                      /* where the hands were: the ghost */
} Lap;

typedef struct {
    ms_t accum;                      /* banked from earlier runs */
    ms_t started_at;                 /* when this run began */
    int running;
    Lap laps[MAX_LAPS];
    int nlaps;
    int cheater_flagged;             /* this grab has already been caught */
    ms_t cheater_until;              /* the stamp shows until then (0: never) */
    int cheater_fade;                /* tenths washed off by honest laps */
    ms_t last_run;                   /* what the crown gives back */
} Stopwatch;

void stopwatch_init(Stopwatch *s);
ms_t stopwatch_elapsed(const Stopwatch *s, ms_t now);
/* The upper pusher. Returns whether it runs now. */
int stopwatch_start_stop(Stopwatch *s, ms_t now);
/* The lower pusher: running, a lap (shown: what the dial shows, which may
 * have been wound away from the truth; ang: its hands); stopped, back to
 * nothing and the laps cleared. Returns 1 for a lap, 0 for a reset. */
int stopwatch_lap_or_reset(Stopwatch *s, ms_t now, ms_t shown, const u16 ang[3]);
/* Taking hold of a hand to wind it (it may be caught once per grab). */
void stopwatch_grab(Stopwatch *s);
/* Wound forward this many turns of the hand held (Q16) since the grab:
 * a full turn on a running stopwatch is cheating. Returns 1 if it was
 * caught just now. */
int stopwatch_wound(Stopwatch *s, ms_t now, int turns_q16);
/* Whether the stamp is on the dial, and how strongly (0..256). */
int stopwatch_stamp(const Stopwatch *s, ms_t now);
/* The crown: the faked laps and the stamp go; and a watch at zero gets
 * its last race back. Returns whether anything changed. */
int stopwatch_crown(Stopwatch *s, ms_t now);

/* ---- the countdown ------------------------------------------------------ */

typedef struct {
    ms_t total;                      /* what it was set to: the sand draws against it */
    ms_t remaining;                  /* what is left while stopped */
    ms_t ends_at;                    /* when it reaches zero, running */
    int running;
    ms_t chosen;                     /* the last length set: the crown's */
} Countdown;

void countdown_init(Countdown *c, ms_t length);
ms_t countdown_remaining(const Countdown *c, ms_t now);
/* Starting one with nothing left does nothing. Returns whether it runs. */
int countdown_start_stop(Countdown *c, ms_t now);
void countdown_reset(Countdown *c);
/* Wound to a length by hand: never more than a day. */
void countdown_set(Countdown *c, ms_t ms);
/* The crown: from zero, and stopped, the last length set. */
int countdown_crown(Countdown *c);
/* The console's one button for all of it: back to its length, whether it
 * runs or not; at it already, to nothing (unless it is a glass, which is
 * always one of its lengths); and from nothing, its length again. Returns
 * whether it did anything. */
int countdown_again(Countdown *c, int glass);
/* Whether it ran out: running and nothing left. */
int countdown_done(const Countdown *c, ms_t now);

/* The magnets (ClockView.magnetFor, gridFor; MagnetProfile.COUNTDOWN):
 * the next detent from ms in direction dir (+1 or -1) for the hand that
 * is being wound, strictly past ms, within 0 .. a day. The minute hand's
 * grid coarsens with the length (minutes up to five, fives up to half an
 * hour, quarters up to two hours, hours beyond); the hour hand's is the
 * hour; the second hand's are its detents within the minute. */
ms_t countdown_step(ms_t ms, int hand, int dir);

/* ---- the hourglass ------------------------------------------------------ */

/* The glass turned over while it runs: what had run through is what is
 * left now, against the same total. Returns whether it was turned. */
int countdown_turn(Countdown *c, ms_t now);
/* Turned over: what had run through is what is left (Hourglass.turned). */
ms_t hourglass_turned(ms_t total, ms_t remaining);
/* How full the top bulb is, as a height of a bulb of h pixels, Q8: the
 * bulbs are cones, so the level is the square root of the fraction. */
int hourglass_level(ms_t total, ms_t remaining, int h);

/* ---- with the console off -------------------------------------------------- */

/* The two of them at an instant of a clock that goes on without the console
 * (universal time, in ms), which is what is kept of them (save.h). */
typedef struct {
    ms_t at;
    u8 sw_running, cd_running;
    ms_t sw_ms, sw_last;             /* what the stopwatch had, and its last race */
    ms_t cd_ms, cd_total;            /* what the countdown had left, and of how much */
    ms_t cheater_ms;                 /* what the stamp had left */
    int cheater_fade;
    int nlaps;
    Lap laps[MAX_LAPS];
} Watches;

void watches_clear(Watches *k);
void watches_keep(Watches *k, const Stopwatch *s, const Countdown *c, ms_t now, ms_t utc);
/* As they are by now, over what stopwatch_init and countdown_init left. The
 * one that ran has run all the while, if the clock says how long that was
 * (known); if not, it is stopped at what it had. A countdown that ran out
 * meanwhile is left running, past its end, if that was less than late ago;
 * or stopped at nothing, and that is what is returned: how long ago, or 0. */
ms_t watches_back(const Watches *k, Stopwatch *s, Countdown *c, ms_t now, ms_t utc, int known, ms_t late);

/* ---- readouts ------------------------------------------------------------ */

/* Android's formatDuration with its marks (ClockView.unitsFor): under the
 * hour minutes, seconds and hundredths, 01':23":45; from the hour hours,
 * minutes and seconds, 02°:15':00"; a minus sign when below zero. buf: 16
 * bytes. */
void fmt_duration(char *buf, ms_t ms);

#endif
