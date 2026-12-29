/* moonsky.h — where the Moon is, what lights it and which side of it is seen.
 *
 * Meeus's chapters 47 and 53, the longest of their terms: within some
 * hundredths of a degree and a hundred kilometres over the RTC's century,
 * which is a quarter of a minute in a moonrise and three in a full moon.
 * In integers (turns.h): a few tens of thousands of cycles a call. */
#ifndef MOONSKY_H
#define MOONSKY_H

#include "types.h"

typedef struct {
    /* As it is seen at its highest: to the right, up and towards us, Q14. */
    short sun[3];                /* where its light comes from */
    short east[3], north[3];     /* its own east and north: it nods, and shakes its head */
    u16 lean;                    /* and how far the sky has carried it over since, clockwise:
                                  * not yet, as it comes up in the north, and the other way in
                                  * the south; of a turn */
    u16 phase;                   /* of a turn: 0 new, a quarter of it the first quarter */
    short lit;                   /* of its disc, hundredths */
    short alt, az;               /* how high in the sky, and where, from the north by the east: degrees */
    int km;                      /* how far */
    /* The Earth's shadow, over there: where its middle is, to the right and
     * up, and how far its dark goes and its dusk; by 1/256 of the Moon's own
     * half. No dusk at all, if none of it is on the Moon. */
    short shade[3];
    short dark, dusk;
} MoonSky;

/* From a place (hundredths of a degree) at an instant, seconds of UTC since
 * 2000. */
void moon_sky(long long utc, int lat, int lon, MoonSky *s);

/* When it next comes up there, and goes down, within a day and a bit: or
 * NEVER_MOON, near a pole. Returns whether it is up at the beginning. */
#define NEVER_MOON (-1LL)
int moon_rise_set(long long utc, int lat, int lon, long long *rise, long long *set);
/* The time it is up there, this one if it is or else the next: when it came
 * up, or will, and when it goes down. Up for a day already, NEVER_MOON. */
int moon_pass(long long utc, int lat, int lon, long long *rise, long long *set);

/* Its phase alone, of a turn. */
u16 moon_phase(long long utc);
/* Its mean longitude's and its wanderings', from the date's equinox, d days
 * (Q16) from J2000.0 and t centuries: what the orrery turns it by. */
u32 moon_longitude(long long d, float t);

#endif
