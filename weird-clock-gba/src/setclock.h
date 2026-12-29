/* setclock.h — putting the clock right: a form with a dial, like the one of
 * an alarm.
 *
 * The cartridge's RTC has no idea what time it is until someone tells it,
 * and a cartridge without one needs telling every time it is switched on.
 * On the phone the system set the time; here it is a screen, with the same
 * buttons as every form there is:
 *
 *   UP / DOWN      the field: the hour, the minute, the day, the month, the
 *                  year
 *   LEFT / RIGHT   one less or one more: the hour hand follows the minute's,
 *                  and the date with it past midnight
 *   A              on to the next field
 *   START          keep it (seconds to zero, as when a watch is hacked)
 *   B              leave it as it was
 *
 * Holding a direction repeats it, faster the longer it is held.
 */
#ifndef SETCLOCK_H
#define SETCLOCK_H

#include "civil.h"
#include "keys.h"
#include "render.h"

enum { SC_HOUR, SC_MINUTE, SC_DAY, SC_MONTH, SC_YEAR, SC_FIELDS };

typedef struct {
    u32 secs;            /* the time being set, seconds since 2000 */
    Fields f;            /* the one the cursor is on, SC_* */
} SetClock;

enum { SC_EDITING, SC_SAVE, SC_CANCEL };

/* How many minutes the hand goes at a time, held so long: one, and once it
 * has been spinning a while, five, so that half a day round is a few seconds
 * and not twelve. */
int minute_step(int held);

/* Opens on the time it is now, seconds dropped. */
void setclock_open(SetClock *s, u32 now);
/* One frame: the buttons held and the ones just pressed. Returns
 * SC_SAVE (s->secs is the time to keep), SC_CANCEL or SC_EDITING. */
int setclock_step(SetClock *s, unsigned held, unsigned hit);
/* All of it but the dial. source: where the time comes from (screens.h),
 * which is why it has to be set, when it has to. */
void setclock_draw(u16 *fb, const SetClock *s, int source);

/* The range it lets the time go through: the RTC's years. */
#define SETCLOCK_MIN 0u
#define SETCLOCK_MAX ((u32)civil_days(CIVIL_MAX_YEAR + 1, 1, 1) * 86400u - 60u)

#endif
