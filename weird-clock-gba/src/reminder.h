/* reminder.h — the calendar's notes, which are Android's reminders
 * (Reminder.kt, ReminderStore) the other way up: first what they say, for a
 * day; and then, if it is wanted, an hour, that is marked on the dial; that
 * it rings then, or some minutes ahead; and a repeat: never, every week,
 * month or year.
 *
 * A monthly one on the 31st skips the months without one, and a yearly one
 * on 29 February waits for the leap years: each time comes from the first
 * date, never by walking a calendar on (nextTimeInMillis). A weekly one
 * keeps its weekday. Spent ones are kept a year, for the calendar.
 * Cut: sounds, the duration wedge.
 */
#ifndef REMINDER_H
#define REMINDER_H

#include "types.h"
#include "civil.h"

#define MAX_REMINDERS 40
enum { REPEAT_NEVER, REPEAT_WEEKLY, REPEAT_MONTHLY, REPEAT_YEARLY, REPEATS };

typedef struct {
    u8 used, rings, repeat;
    u8 timed;                /* it has an hour; if not, it is the whole day's */
    u8 month, day;
    u8 text;                 /* which of the texts is its own, from 1; or 0, it says nothing */
    u16 year;
    u16 minute;              /* of the day */
    u16 lead;                /* minutes early it rings */
    u16 id;
    u16 read;                /* the last day it was put away on, days from 2000 and one more; or 0 */
} Reminder;

/* What they say is longer than all the rest of them, and is hardly ever
 * looked at: it is not kept with them but where the cartridge keeps things
 * (gba/main.c), one text after another, and read from there when it is to be
 * seen. There are more than there are notes, so that a new one is never
 * written over one that a note says yet: not even if the console is
 * switched off between the two. */
#define NOTE_LEN 72          /* letters */
#define NOTE_BYTES 96        /* and UTF-8, with its end */
#define NOTE_TEXTS (MAX_REMINDERS + 8)
extern void (*note_fetch)(int text, char out[NOTE_BYTES]);
extern void (*note_store)(int text, const char *s);
void note_text(const Reminder *r, char out[NOTE_BYTES]);

typedef struct {
    Reminder r[MAX_REMINDERS];
} Reminders;

void rem_none(Reminder *r);
void rem_new(Reminder *r, u16 id, int year, int month, int day, int minute);
/* The date it was first set for. */
u32 rem_first(const Reminder *r);
int rem_occurs_on(const Reminder *r, int y, int m, int d);
/* The next time it comes round strictly after now; its first time if that
 * is still ahead, or if it never repeats. */
u32 rem_next(const Reminder *r, u32 now);
/* When it next rings: early by its lead. */
u32 rem_ring_at(const Reminder *r, u32 now);

/* Those that fall on a day, by the time of day: how many, their indices. */
int rems_on_day(const Reminders *l, int y, int m, int d, int *out, int max);
/* Which of n days, from one on, have any: bit k of those with an hour before
 * noon, of those with one after, and of those with none. */
void rems_days(const Reminders *l, int first, int n, u32 *morning, u32 *evening, u32 *whole);
/* What rings in (from, from + span]. */
int rems_rings_between(const Reminders *l, u32 from, u32 span, u32 *out, int max);
/* The ones that never repeat and are more than a year gone: removed.
 * Returns whether any was. */
int rems_purge(Reminders *l, u32 now);
u16 rems_next_id(const Reminders *l);
/* A text that none of them says. */
int rems_free_text(const Reminders *l);
/* The first note of a day that nobody has put away on it yet, by the order
 * of rems_on_day; or -1. */
int rems_unread(const Reminders *l, int y, int m, int d);
void rem_put_away(Reminder *r, int y, int m, int d);

#endif
