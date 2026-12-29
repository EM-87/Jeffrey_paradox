/* flight.h — time wound by hand, with some weight to it: the planets' sky
 * and the Moon's (Android's Momentum and ChordRoad).
 *
 * A press goes a day on, or back. Held, it gathers speed, the same share
 * more in every like stretch of time, up to centuries a second; let go of,
 * it goes on by itself and slows down, the longer and the further the
 * faster it went, and comes to rest on a whole day; pressed the other way,
 * it brakes first. And it goes by itself to any other day there is: gathering
 * speed and losing it the same way, or, to a chord of the planets', with the
 * last month and a half of the road slower and slower, for it to be heard
 * coming together; or, to an eclipse, the last hours, to see the shadow. */
#ifndef FLIGHT_H
#define FLIGHT_H

#include "turns.h"

#define A_DAY 65536                  /* everything is in days, Q16, from now */
#define HOLDS 260                    /* ms from which a press is more than one */

typedef struct {
    s64 at, goal;                    /* where it is; and where it is going by itself */
    float speed;                     /* days a second, less than none if it is going back */
    short held;                      /* for how long ↑ or ↓ has been, ms */
    signed char way;                 /* which of them: 1, −1; or 0 */
    u8 how;                          /* FLY_* */
} Flight;
enum { FLY_STILL, FLY_A_DAY, FLY_HELD, FLY_COASTS, FLY_THERE, FLY_CHORD, FLY_SHADOW };

/* The buttons: 1 on, −1 back, 0 neither; and to such a day by itself. */
void flight_wound(Flight *f, int way);
void flight_to(Flight *f, s64 goal, int how);
/* So many milliseconds later, going at most so many days a second and no
 * further than from first to last. Whether it has moved. */
int flight_step(Flight *f, int ms, float most, s64 first, s64 last);
/* How fast it goes, held for that long: the planets' most. */
float flight_centuries(int held);

#endif
