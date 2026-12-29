/* alarm.h — the alarms, as Android 40.40 has them (Alarm.kt,
 * AlarmScheduler.kt, AlarmReceiver.retireIfOnce), in local seconds since
 * 2000 like everything else here (civil.h).
 *
 * Kept: a label, the hours (up to four a day: one alarm is one concept, "pills",
 * that can happen four times), the days of the week or none (a one-shot,
 * which rings at each of its hours once and then switches itself off),
 * one occurrence let off ("not tomorrow"), snooze of 5, 10 or 15 minutes or
 * none, how many times it may be put off, the day breaking on the screen
 * (dawn.h) and the sum that stops it (mission.h); and the ones that a
 * newcomer finds made, all of them off (AlarmExamples.kt).
 * Cut: sound files, vibration, the torch, shaking it, notes, the
 * hand-arranged order (the list is by the clock), the duration wedge.
 *
 * Android's one second of grace is kept, in seconds.
 */
#ifndef ALARM_H
#define ALARM_H

#include "types.h"

#define MAX_ALARMS 12
#define MAX_TIMES 4
#define ALL_DAYS 0x7F
#define WEEKDAYS 0x3E
#define WEEKENDS 0x41
#define NEVER 0xFFFFFFFFu

/* As the phone's, but for the recordings: those it makes itself. */
enum { SOUND_BELLS, SOUND_DIGITAL, SOUND_RING, SOUND_ROOSTER, SOUND_RATTLE, SOUND_WOLF, SOUND_DOG, SOUND_BABY,
       ALARM_SOUNDS };

typedef struct {
    u8 used;
    u8 enabled;
    u8 days;             /* bit 0 Sunday .. bit 6 Saturday; 0 a one-shot */
    u8 ntimes;           /* 1..MAX_TIMES */
    u16 times[MAX_TIMES];/* minutes past midnight; [0] is the alarm's own */
    u8 snooze;           /* minutes: 0, 5, 10 or 15 */
    u8 snooze_limit;     /* times it may be put off; 0 as often as liked */
    u8 sound;            /* what it sounds like: SOUND_* */
    u8 dawn;             /* how long the day takes to break before it: which of DAWNS */
    u8 mission;          /* the rung of the sum that stops it, or 0 */
    u16 id;
    u32 skipped;         /* the occurrence let off, or 0 */
    u32 armed;           /* since when a one-shot is armed, or 0 */
    char label[LABEL_LEN * 2 + 1];  /* UTF-8 */
} Alarm;

void alarm_none(Alarm *a);
void alarm_new(Alarm *a, u16 id, int minute_of_day);
int alarm_once(const Alarm *a);
int alarm_rings_on(const Alarm *a, int wday);
/* Its hours, sorted, each once: returns how many. */
int alarm_all_times(const Alarm *a, u16 out[MAX_TIMES]);
/* The next instant at minute past midnight `m` strictly after now + 1 s,
 * on a day it rings. */
u32 alarm_next_of(const Alarm *a, int m, u32 now);
/* When it next rings, the one let off excepted (nextOccurrence). */
u32 alarm_next(const Alarm *a, u32 now);
/* The hours a one-shot has left since it was armed: how many, and when. */
int alarm_left(const Alarm *a, u32 now, u32 out[MAX_TIMES]);
/* A one-shot's arming kept straight (sinceWhen): returns whether it changed. */
int alarm_since_when(Alarm *a, u32 now);
/* After it rang: a one-shot with nothing left switches itself off. */
void alarm_rang(Alarm *a, u32 now);
/* Off, or on with the next occurrence let off (the bubble's offer). */
void alarm_switch(Alarm *a, int on, u32 now);
void alarm_skip_next(Alarm *a, u32 now);
int alarm_skipping(const Alarm *a, u32 now);

/* The whole list. */
typedef struct {
    Alarm a[MAX_ALARMS];
} Alarms;

/* By the clock: the earliest hour each rings at, then the id. Returns how
 * many there are, their indices in `order`. */
int alarms_sorted(const Alarms *l, int order[MAX_ALARMS]);
/* Everything that rings in (from, from + span], for the marks on the dial
 * (ringsInTheDayFrom). Returns how many, at most max. */
int alarms_rings_between(const Alarms *l, u32 from, u32 span, u32 now, u32 *out, int max);
/* A new one's id. */
u16 alarms_next_id(const Alarms *l);
/* The ones most people want, called what they are in a language (words.h),
 * all of them off: to switch on, to change, and to see what an alarm can do.
 * Those there is room for. */
void alarm_examples(Alarms *l, int language);

#endif
