/* wind.h — winding the hands on the clock card, and the spring that
 * brings them back (PLAN.md, phase 2).
 *
 * As on the phone (ClockView, 40.40): winding moves a single offset added
 * to the time shown. While a hand is held the time shown stands still; let
 * go, and a spring (stiffness 38, damping 0.30) takes the offset back to
 * zero, overshooting and swinging as it does there. Taking hold again on
 * the way back catches the hands where they are.
 *
 * The buttons: up winds forward (clockwise), down back. Alone they turn the
 * second hand; with A, the minute hand; with B, the hour hand.
 */
#ifndef WIND_H
#define WIND_H

#include "types.h"

enum { WIND_HOUR, WIND_MINUTE, WIND_SECOND };

/* At most this far from the real time, either way: three days. */
#define WIND_MAX_Q8 (3LL * 86400 * 256)

typedef struct {
    long long x;     /* the offset, seconds Q8 */
    long long v;     /* its speed while springing, seconds per second Q8 */
    int winding;     /* a direction is held */
    int hand, dir;   /* what is being wound, and which way (+1 forward) */
    int held;        /* frames the same hand has been wound the same way */
    int turns;       /* turns of the hand held since it was taken, Q16, + forward */
    int grabbed;     /* set when a hand is taken hold of; the caller clears it */
} Wind;

void wind_reset(Wind *w);
/* One frame. keys: the buttons held (keys.h). live_q8: how far the real
 * time moved since the last frame, seconds Q8 (it is taken back out while
 * winding, so the time shown stands still). hours: the dial's (one turn of
 * the hour hand). */
void wind_step(Wind *w, unsigned keys, int live_q8, int hours);
/* Whether anything is moving the hands but the time: winding or the spring. */
static inline int wind_busy(const Wind *w) { return w->winding || w->x || w->v; }

/* Exposed for the tests. How far a hand turns in a frame after being wound
 * for held frames, in turns Q16. */
int wind_rate(int held);
/* One frame of the spring alone. */
void spring_step(long long *x, long long *v);

#endif
