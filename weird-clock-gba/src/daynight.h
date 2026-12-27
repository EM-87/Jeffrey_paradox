/* daynight.h — what is in the sky at the time a dial shows (DayNight.kt):
 * the sun, the sun going under, or the moon as it is that night. */
#ifndef DAYNIGHT_H
#define DAYNIGHT_H

#include "place.h"
#include "render.h"

typedef struct {
    int day, place;              /* what it was worked out for */
    int turns;                   /* the sun rises and sets that day */
    int up;                      /* or is up all of it */
    short rise, set, dawn, dusk; /* local minutes; dawn and dusk the civil twilight's ends */
    u16 phase;                   /* the moon's, that midnight */
} DayNight;

/* Worked out again when the day or the place is another: some trigonometry
 * in doubles, a few frames of the console's. */
void daynight_of(DayNight *n, int place, u32 local);
/* The glyph for a time of that day, in steps of a sixteenth of a twilight. */
DialSky daynight_sky(const DayNight *n, u32 local);
int sky_same(DialSky a, DialSky b);

#endif
