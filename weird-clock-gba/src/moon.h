/* moon.h — the Moon as it is tonight: the side of it that is seen, lit by
 * the sun of that moment, craters and all.
 *
 * Its ground is a picture of NASA's (tools/gen_moon.py) and the light is
 * worked out for every pixel from where the Sun, the Moon and the clock's
 * place are (moonsky.h): so its mountains catch the light along the edge of
 * the night, the dark part shows by the Earth's, it nods and shakes its
 * head with the weeks, in the south it is upside down, and when it goes
 * through the Earth's shadow it turns red. */
#ifndef MOON_H
#define MOON_H

#include "around.h"
#include "moonsky.h"
#include "render.h"

#define MOON_X 120
#define MOON_Y 80
#define MOON_R 76                    /* these two are tools/gen_moon.py's too */
#define MOON_PAGE HEX(0x05070D)

/* The disc, over the page, turned clockwise by so much from how it is at its
 * highest. */
void moon_draw(u16 *fb, const MoonSky *s, u16 turn);
/* The same, but only every other row, for who makes it smaller; or every
 * other pixel, as a chequer's, and the next time the rest of them: for one
 * that moves, which is then in less time, and with what is left of the last
 * in it, as if one melted into the other. */
enum { MOON_ALL, MOON_ROWS, MOON_THESE, MOON_THOSE };
void moon_draw_part(u16 *fb, const MoonSky *s, u16 turn, int part);
Rect moon_rect(void);
void moon_mark(Mask *m);               /* the same, but round */

/* What is said round it (around.h): what the phase is called, how much of it
 * is lit, and where in the sky it is to be looked for; the time and the
 * place, or the day if it is another; when it comes up there and goes down. */
typedef struct {
    const char *place;
    int phase;                   /* moon_name's */
    int lit;                     /* hundredths */
    int alt, az;                 /* degrees; not up, or not now: 0 */
    int minute;                  /* of the day, on the clock */
    int days;                    /* from today */
    int year, month, day;        /* of the day shown */
    int other_year;              /* it is not this one */
    int rise, set;               /* minutes of the day, or MOON_NEVER, or MOON_UNSAID */
    int next;                    /* which of them is to come first: 1 it comes up; 0 it goes
                                  * down, for it came up already; or -1, of another day */
    int eclipse, eclipse_at;     /* 0, or one more than how much of it there is (skyevents.h);
                                  * and when, minute of the day: instead of the phase and of
                                  * how much is lit, which are known */
} MoonNote;
#define MOON_NEVER (-1)
#define MOON_UNSAID (-2)
/* What a phase is called: 0 new, 2 the first quarter, 4 full, 6 the last,
 * each on the day nearest its instant; and what is between them. */
int moon_name(u16 phase);
const char *moon_called(int phase);
/* Where that is in the sky, degrees from the north by the east: "SE". */
const char *moon_wind(int az);
/* And an eclipse of it, by how much of it there is: EC_*. */
const char *moon_eclipsed(int grade);

#define MOON_LINES (AROUND_PLACE + 5)
/* As the others': of it, what is not as it was, the rectangles into dirty;
 * before the first time, all of was is to be 0. */
int moon_write(u16 *fb, MoonNote *was, const MoonNote *now, Rect *dirty);

#endif
