/* digital.h — the face with no hands (DigitalClockView, DigitalReadout).
 *
 * The time, from one side of the screen to the other, as one of the
 * mechanisms of Android 40.40: seven bars, which a turning shutter uncovers
 * (SWEEP_MS 540) and which by night are lamps, with their glow, and by day
 * a crystal's; plain type, a number giving way to the next; hinged cards
 * that fall (FLIP_MS 640); and drums that turn on a spring (ROLL_MS 520).
 * Under it the date, the next alarm in the same mechanism, small, and the
 * seconds on the right. In any of five colours; and what is type, in three
 * weights.
 *
 * The numbers are pictures (tools/gen_digits.py) of sixteen colours, so
 * that a card's or a drum's light is a palette a row and a frame of it is
 * within the console's reach. It draws where it is told; nothing is kept.
 * With other cities (world.h) all of it moves up, and what is type and has
 * less room is smaller; and under it there is a row of theirs, each its name
 * and its time in the same mechanism.
 * With the hours out of twelve, the sun after noon and the moon before it,
 * where another clock says PM and AM (DigitalReadout.Token): by the seconds,
 * and a small one by each of the small times.
 * Cut: the comet panel (its curved nine bars), bedside zoom, burning out
 * bars, setting the time on the drums; and the Lumitime's star, which was
 * its seconds: its lamps are what the bars are by night.
 */
#ifndef DIGITAL_H
#define DIGITAL_H

#include "render.h"

enum { DS_SEGMENT, DS_PLAIN, DS_CARD, DS_ROLLER, DSTYLES };
/* Sky blue, white, green, red and the Lumitime's orange (INKS, save.h); and
 * how heavy the type is: medium, light or black. */
#define DWEIGHTS 3

#define DCELLS 6                 /* HH MM SS */

typedef struct {
    int style, weight;
    int cells;                   /* how many there are: without the seconds, four */
    char shown[DCELLS];          /* what each cell shows, or is turning to */
    char from[DCELLS];           /* and what it was */
    int t0[DCELLS];              /* when its change began, ms; -1 still */
    u8 past[DCELLS];             /* a card: its leaf is past the hinge */
    unsigned began;              /* the cells whose change began in the last step, a bit each */
} Digital;

/* The page behind it all: by night a lamp's glass is black. */
#define DIGITAL_BG (paint->digits)
/* Such a colour, on that page. */
u16 digital_ink(int ink);

/* What a cell covers, cards leaning out of it and all; of the last that was
 * opened. */
Rect digital_cell(const Digital *d, int i);
/* The line under the time, left of the seconds. */
Rect digital_note_rect(void);

/* The whole face: hhmmss the time, or hhmm if there are to be no seconds;
 * with room at the foot for the cities', or none. */
void digital_open(Digital *d, int style, int ink, int weight, const char *hhmmss, int cities, u16 *fb);
/* Whether any of its numbers is turning. */
int digital_turning(const Digital *d);
/* One of those, the i-th of n: what it takes, and it. */
Rect digital_city_rect(int i, int n);
void digital_draw_city(u16 *fb, const Digital *d, int i, int n, const char *name, int minute);
/* And the line under it: the date, and the next alarm if there is one
 * within the day, minutes of the day, or -1; and, out of twelve, which half
 * of the day it is, now being its minute. */
void digital_draw_note(u16 *fb, const Digital *d, const char *date, int alarm, int now);

/* A frame at ms (any clock that goes on: the cells keep when they began on
 * it): cells whose number changed begin to change, those changing move.
 * What was drawn is added to dirty (at most DCELLS rects); returns how
 * many. */
int digital_step(Digital *d, const char *hhmmss, int ms, u16 *fb, Rect *dirty);

/* For the tests: how far over a falling leaf is (degrees x 256), and how
 * far a drum has turned (x 256, past 256 when it overshoots). */
int digital_leaf_angle(int t, int of);
int digital_drum_turn(int t, int of);
/* And the shutter's share of a turn, 0..65536. */
int digital_sweep(int t, int of);

#endif
