/* reminder.h — the calendar's reminders, as Android 40.40 has them
 * (Reminder.kt, ReminderStore): a date and a time, a label, whether it
 * rings or only marks the calendar and the dial, a warning some minutes
 * ahead, and a repeat: never, every week, month or year.
 *
 * A monthly one on the 31st skips the months without one, and a yearly one
 * on 29 February waits for the leap years: each time comes from the first
 * date, never by walking a calendar on (nextTimeInMillis). A weekly one
 * keeps its weekday. Spent ones are kept a year, for the calendar.
 * Cut: sounds, notes, the duration wedge.
 */
#ifndef REMINDER_H
#define REMINDER_H

#include "types.h"
#include "civil.h"

#define MAX_REMINDERS 40
enum { REPEAT_NEVER, REPEAT_WEEKLY, REPEAT_MONTHLY, REPEAT_YEARLY, REPEATS };

typedef struct {
    u8 used, rings, repeat;
    u8 month, day;
    u16 year;
    u16 minute;              /* of the day */
    u16 lead;                /* minutes early it rings */
    u16 id;
    char label[LABEL_LEN * 2 + 1];  /* UTF-8 */
} Reminder;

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

/* Which rings next, and when; -1 for none. */
int rems_next_ring(const Reminders *l, u32 now, u32 *at);
/* Those that fall on a day, by the time of day: how many, their indices. */
int rems_on_day(const Reminders *l, int y, int m, int d, int *out, int max);
/* Bit d-1 set for each day of the month with one: before noon and after. */
void rems_month(const Reminders *l, int y, int m, u32 *morning, u32 *evening);
/* What rings in (from, from + span]. */
int rems_rings_between(const Reminders *l, u32 from, u32 span, u32 *out, int max);
/* The ones that never repeat and are more than a year gone: removed.
 * Returns whether any was. */
int rems_purge(Reminders *l, u32 now);
u16 rems_next_id(const Reminders *l);

#endif
