/* nextring.h — which rings next, alarm or reminder, and when; the two nights
 * of the year that the clocks are changed as well.
 *
 * Their hours are the wall's clock's, and twice a year it jumps. Over an
 * hour: what was to ring in it does so as much later, which is the moment it
 * would have rung at (half past two rings at half past three; the phone's
 * calendar makes the same of it). And back: what has rung in the hour that
 * comes again has rung, once is enough. When in doubt, it rings. */
#ifndef NEXTRING_H
#define NEXTRING_H

#include "alarm.h"
#include "place.h"
#include "reminder.h"

typedef struct {
    int alarm, rem;          /* the next of each, or -1, */
    u32 alarm_at, rem_at;    /* and when, by the clock as it goes now, or NEVER */
    u32 rung_to;             /* what the last that rang was for */
    u32 skip_end;            /* where the hour that was skipped ended, */
    int skip;                /* and how long it was, seconds, while there may be
                              * something of it yet to ring; or 0 */
} NextRing;

/* The clock has been set, or taken elsewhere: what went before is no guide. */
void next_forget(NextRing *n);
/* Found, after any change in them. Returns whether it has changed something
 * in them itself, which is to be saved: and so do the other two. */
int next_find(NextRing *n, Alarms *a, Reminders *r, u32 now);
/* The one that was next rings now, the alarm or the reminder: what comes
 * after it, of its own. */
int next_rang(NextRing *n, Alarms *a, Reminders *r, u32 now, int rem);
/* The place's clocks have jumped, and this one with them: it is now by it,
 * so many minutes east, `by` seconds more than it was. It may have been a
 * while ago, with nobody to see it. */
int next_jumped(NextRing *n, Alarms *a, Reminders *r, u32 now, const Place *p, int zone, int by);

/* When one alarm rings next, by the clock as it goes now; and in how many
 * seconds, whatever it jumps on the way there. Or NEVER, both. */
u32 next_of(const NextRing *n, const Alarm *a, u32 now);
u32 next_in(const NextRing *n, const Alarm *a, u32 now, const Place *p, int zone);

#endif
