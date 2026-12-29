/* deeptime.h — all the time there is, past either end of the planets'
 * calendar: back to the beginning, on to when there is nothing left to tell
 * it by, and from there round to the beginning again (Android's DeepTime,
 * DeepRoad and DeepWords).
 *
 * The road goes by stops, at each of which something happens, and between
 * which the years go by in equal shares: as many times fewer to the next
 * one's half as to its other half. The calendar is one of them, 0; those of
 * the past are less than it and those to come more. Where one is on the road
 * is Q16; and what there is to be seen there is so many shares, Q12, each
 * coming and going between two places on it. */
#ifndef DEEPTIME_H
#define DEEPTIME_H

#include "types.h"
#include "orrery.h"

enum {
    DEEP_BEGINNING = -18, DEEP_FIRST_LIGHT, DEEP_FIRST_GALAXIES, DEEP_SWALLOWED, DEEP_SUN, DEEP_MOON, DEEP_URANUS,
    DEEP_HELLAS, DEEP_CALORIS, DEEP_LIFE, DEEP_OXYGEN, DEEP_VREDEFORT, DEEP_ANIMALS, DEEP_RINGS, DEEP_CHICXULUB,
    DEEP_PEOPLE, DEEP_ARIZONA, DEEP_TEMPLE,
    DEEP_CALENDAR,
    DEEP_VEGA, DEEP_GLIESE, DEEP_PHOBOS, DEEP_ECLIPSE, DEEP_SEAS, DEEP_GIANT, DEEP_DWARF, DEEP_ANDROMEDA,
    DEEP_LAST_STAR, DEEP_MATTER, DEEP_LAST_HOLE, DEEP_DARK,
    DEEP_ROUND = 31
};
#define A_STOP 65536
#define ALL_OF 4096                  /* a share */

/* The same place, from the beginning up to it again. */
int deep_wrapped(int s);
/* The stop it is at, or nearest to; and how near, a share: past an eighth of
 * the way to the next it starts to be less, and half way it is nothing. */
int deep_nearest(int s);
int deep_nearness(int s);
/* Where it is on the rail there is round the disc, clockwise from the top:
 * the past down the left of it, and what is to come down the right. */
u32 deep_angle(int s);

/* When it is, in words: "hace 4.510 millones de años"; a power of ten is
 * "10^37", its figures to be raised. Nothing at the calendar, nor when there
 * is no telling. */
char *deep_when(char *p, int s);
/* What happens at a stop, and what is told of it; and whose the map of it
 * is, if there is anybody to thank, or 0. */
const char *deep_name(int stop);
const char *deep_story(int stop);
const char *deep_credit(int stop);

/* A share, from where it starts to where it is all, or less than none and
 * more than all of it: slowly at either end. */
static inline int deep_eased(int x)
{
    x = x < 0 ? 0 : x > ALL_OF ? ALL_OF : x;
    return (x * x >> 12) * (3 * ALL_OF - 2 * x) >> 12;
}

/* What is to be seen at a place of the road. */
typedef struct {
    int s;
    int calendar;                    /* how much of it is the calendar's sky still */
    int fog, heat, begun;            /* the light there was before there was any; how white; and that of the next beginning */
    int stars, redness;              /* the stars there are; and how old they are */
    int galaxy, galaxy_near;         /* ours, from without; and from so near that we are in it */
    int disc;                        /* the cloud the planets were made of */
    int there[OR_BODIES];            /* the planets that have been made and are not lost, and the Moon */
    int moon_out, rings, spread;     /* how far the Moon is, how much of Saturn's rings there is, and how far all of them */
    int sun, sun_size, sun_red, sun_white;
    int veil, veil_shows;            /* what the Sun lets go of: how far out it is */
    int andromeda, adrift, last_star, hole, hole_size, flash;
    int daylight;                    /* how much light there is on the planets */
    int molten, haze, steam, bare, ice;          /* what the Earth is like */
    int turns;                       /* of the Earth, since the calendar: Q16 */
} DeepLook;
void deep_look(DeepLook *to, int s);

/* The road, by hand (DeepRoad). A tap goes to the next stop, and taps add
 * up; held, it runs, slower by each stop than between them; and let go of,
 * it is brought to rest at the next one. It never jumps, nor changes how fast
 * it goes from one moment to the next. */
typedef struct {
    float at, speed;                 /* stops; and stops a second */
    float from, to, push;            /* on its way: and what is left of how fast it was going */
    short done, lasts, held;         /* ms */
    signed char way;                 /* running: 1 on, -1 back */
    u8 goes;                         /* on its way to one */
} DeepRoad;
void road_step_on(DeepRoad *r, int way);
void road_run(DeepRoad *r, int way);
void road_let_go(DeepRoad *r);
/* Home, by the side of the calendar it is on. */
void road_home(DeepRoad *r);
/* So many milliseconds later; whether it has moved. Running, it stops at
 * the calendar, and road_still says so. */
int road_step(DeepRoad *r, int ms);
static inline int road_still(const DeepRoad *r) { return !r->way && !r->goes; }
static inline int road_at(const DeepRoad *r) { return deep_wrapped((int)(r->at * A_STOP)); }

#endif
