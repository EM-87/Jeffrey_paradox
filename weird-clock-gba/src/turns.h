/* turns.h — angles for the sky, in integers.
 *
 * The console has no floating point, and in software doubles, from ROM,
 * the nine bodies of the orrery took five frames. So an angle is a u32 of a
 * turn, which wraps by itself; a sine is the dial's table, interpolated
 * (Q30, to some 3e-5); an arctangent is CORDIC's; and a mean longitude,
 * the one place where a millionth matters (Mercury goes round four
 * thousand times in a thousand years), is a 64-bit product of days and a
 * rate in 2^-40 of a turn a day. */
#ifndef TURNS_H
#define TURNS_H

#include "types.h"

typedef long long s64;

#define TURN(deg) ((u32)(s64)((deg) / 360.0 * 4294967296.0))
#define RATE40(per_century) ((s64)((per_century) / 36525.0 / 360.0 * 1099511627776.0))
#define Q30 1073741824.0f

int sinq(u32 a);                       /* Q30 */
int cosq(u32 a);
int mulq30(int a, int b);
/* The angle of (x, y), in turns, for x and y under 2^29. */
u32 atan2q(int y, int x);
/* What was at_epoch, d days (Q16) from then. */
u32 mean_at(u32 at_epoch, s64 rate40, s64 d);
u32 turn_of(float deg);

#endif
