/* setclock.h — putting the clock right, by winding the dial.
 *
 * The cartridge's RTC has no idea what time it is until someone tells it,
 * and a cartridge without one (the EZ-Flash IV) needs telling every time it
 * is switched on. On the phone the system set the time; here it is a
 * screen, worked like the crown of a watch (PLAN.md, "Navegación"):
 *
 *   UP / DOWN          minute hand forward / back (the hour hand follows,
 *                      and the date with it past midnight)
 *   A + UP / DOWN      hour hand
 *   RIGHT / LEFT       one day
 *   A + RIGHT / LEFT   one month
 *   R / L              one year
 *   START              keep it (seconds to zero, as when a watch is hacked)
 *   B                  leave it as it was
 *
 * Holding a direction repeats it, faster the longer it is held. "Up" is
 * clockwise: it was one of the open questions, settled this way.
 *
 * No platform here: it takes the buttons and gives back the time being
 * set, so tests/ drives it on the host.
 */
#ifndef SETCLOCK_H
#define SETCLOCK_H

#include "civil.h"

typedef struct {
    u32 secs;            /* the time being set, seconds since 2000 */
    unsigned dir;        /* the direction being held, and its modifier */
    int held;            /* frames it has been held */
} SetClock;

enum { SC_EDITING, SC_SAVE, SC_CANCEL };

/* Opens on the time it is now, seconds dropped. */
/* Whether a direction held for this many frames fires this frame: on the
 * press, then after 0.4 s, then ever faster. Every held button that steps
 * something uses it. */
int key_repeat(int held);

void setclock_open(SetClock *s, u32 now);
/* One frame: the buttons held and the ones just pressed. Returns
 * SC_SAVE (s->secs is the time to keep), SC_CANCEL or SC_EDITING. */
int setclock_step(SetClock *s, unsigned held, unsigned hit);

/* The range it lets the time go through: the RTC's years. */
#define SETCLOCK_MIN 0u
#define SETCLOCK_MAX ((u32)civil_days(CIVIL_MAX_YEAR + 1, 1, 1) * 86400u - 60u)

#endif
