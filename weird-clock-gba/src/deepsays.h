/* deepsays.h — what is written beside the disc (deepsky.h) once it has moved
 * to the left for it: what the stop is called, at the top; what is told of
 * it; and how long ago it was or in how long it will be, at the foot, which
 * runs with the road. Every line begins at the edge of the disc, wherever
 * that is at its height, and so they go round it. */
#ifndef DEEPSAYS_H
#define DEEPSAYS_H

#include "deeptime.h"
#include "render.h"

/* How far to the left the disc is at a place of the road, an even number of
 * pixels: not at all at the calendar, and all of it half a stop away. And
 * how much of what is written there is to be seen, a share. */
#define DEEP_ASIDE 42
int deep_aside(int s);
int deep_beside(int s);

/* All that there is to be told of a stop, in lines: the first ones its name,
 * the last whose map it is, if it is anybody's. */
#define DEEP_LINES 18
typedef struct {
    signed char stop, names, lines;
    struct { const char *s; u8 n, credit; short x, y; } line[DEEP_LINES];
} DeepSaid;
void deep_set(DeepSaid *to, int stop);
/* One of them anew, so much of 256 of it; and nothing of it, of 0. What it
 * takes. */
Rect deep_line(u16 *fb, const DeepSaid *said, int line, int alpha);
/* When: into two rectangles, of which the first may be empty; or 0, if it
 * reads as it did. */
#define DEEP_WHEN 96
int deep_counter(u16 *fb, int s, int alpha, char was[DEEP_WHEN], Rect took[2]);

#endif
