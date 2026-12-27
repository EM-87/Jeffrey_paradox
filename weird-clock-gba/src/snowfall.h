/* snowfall.h — what falls on the last night of a year, inside the clock's
 * case or over the whole of the screen (SnowGlobe.kt, Snowfall.kt): snow, and
 * at the last stroke a handful of paper thrown from the middle, which goes up,
 * tumbles down and lies there.
 *
 * Each of them is one of the console's sprites (gba/party.c), eight pixels by
 * eight, and what is worked out here is where it is and which of its pictures
 * (nighttab.h) it is seen in. The speeds are the phone's: so much of the
 * dial's radius in a second. */
#ifndef SNOWFALL_H
#define SNOWFALL_H

#include "render.h"

#define FLAKES 88

typedef struct {
    int x, y;                        /* its middle, Q12 */
    short vx, vy;                    /* a frame's, Q12 */
    u16 phase, rate;                 /* as it sways and turns, 65536 a turn */
    u8 kind, state;
    short least;                     /* paper: how fast it comes down once it does, Q12 */
} Flake;

typedef struct {
    /* Where there is air: of each column the first row and the last, or 1
     * and 0. */
    u8 top[SCR_W], foot[SCR_W];
    short x0, x1;                    /* the first and the last column with any */
    short cx, cy, unit;              /* the middle, and the radius */
    short wave;                      /* where the drift's picture begins (nighttab.h, BUMP) */
    int level;                       /* the top of what lies, a row, Q8 */
    int due;                         /* of the next to come down */
    int paper;                       /* it is paper there is */
    int shown;                       /* how many are to be seen: they come and go little by little */
    u32 seed;
    Flake flake[FLAKES];
} Snow;

/* In a dial's case (render.h, dial_room), or all over the screen; with
 * nothing in the air yet. */
void snow_in_dial(Snow *s, const Dial *d, u32 seed);
void snow_in_screen(Snow *s, u32 seed);
/* As if it had been coming down for a long time. */
void snow_falling(Snow *s);
/* The paper, from the middle. */
void snow_throw(Snow *s);
/* A frame: whether more is to come down, whether what there is stays, and
 * the row what lies comes up to, Q8. Whether there is anything left; and 2,
 * if any of it moves. */
int snow_step(Snow *s, int falls, int stays, int level);
/* Where the top left corner of the i-th goes, its tile, its colour (0 snow,
 * 1 to 6 paper) and whether it is turned over; or 0 if it is not there. */
#define HUES 6
typedef struct { short x, y; u8 tile, hue, flip; } Falling;
int snow_look(const Snow *s, int i, Falling *f);

#endif
