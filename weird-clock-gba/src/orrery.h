/* orrery.h — the solar system as a mechanism: Android's Orrery.
 *
 * Eight planets and one moon, all turned by one shaft: every body is a
 * function of the same instant, so winding time (↑ ↓) carries Mercury
 * round in weeks and Neptune hardly at all. Each orbit is a real ellipse,
 * Kepler's equation solved with Standish's elements for 3000 BC to 3000
 * AD (with the giant planets' extra terms and each orbit laid flat on the
 * ecliptic); drawn, as Android draws them, on evenly spaced rings round
 * the sun, from the equinox of J2000 on the right, anticlockwise. The Moon
 * goes round the Earth with the thirteen largest of its wanderings. Three
 * planets or more within 12° are marked by a line.
 *
 * Cut from Android: the zoom and the year of days, grabbing a planet, the
 * comets, the far future, the sky's songs, the zodiac, and the year
 * written in the scripts of its age.
 */
#ifndef ORRERY_H
#define ORRERY_H

#include "render.h"

enum { OR_MERCURY, OR_VENUS, OR_EARTH, OR_MARS, OR_JUPITER, OR_SATURN, OR_URANUS, OR_NEPTUNE,
       OR_MOON, OR_BODIES };

/* The disc: in the middle of the screen, as the other round faces. */
#define ORRERY_X 120
#define ORRERY_Y 80
#define ORRERY_R 76

typedef struct {
    u32 turn[OR_BODIES];       /* from the equinox of J2000, in 2^-32 of a turn; the Moon's round the Earth */
    double lon[OR_BODIES];     /* the same, in degrees */
    unsigned aligned;          /* the planets in a line, a bit each; 0 if fewer than three */
    u32 align_turn;            /* where the line points */
} OrrerySky;

typedef struct {
    int year, month, day, wday;
    long offset;               /* days from today */
    unsigned aligned;          /* the planets in a line, a bit each */
} OrreryDate;

/* A body's longitude at t Julian centuries of TT from J2000 (sun.h). */
double orrery_longitude(int body, double t);
/* All of them at an instant, seconds of UTC since 2000. */
void orrery_sky(long long utc, OrrerySky *s);

Rect orrery_rect(void);
/* The face in two layers: what stands still (the page, space, the rings,
 * the sun) into still, once; and the bodies over it, into fb, which holds
 * a copy of still under them. The rectangles they take, ORRERY_PARTS of
 * them, into where. */
#define ORRERY_PARTS 9
void orrery_draw_still(u16 *still);
void orrery_draw(u16 *fb, const OrrerySky *s, Rect where[ORRERY_PARTS]);
/* How much of a pixel (dx, dy) from Saturn its ring covers, of 256. */
int orrery_saturn_ring(int dx, int dy);
/* What is written round it (around.h), of it what is not as it was; the
 * rectangles drawn into dirty, at most ORRERY_LINES; returns how many. was
 * is brought up to date; before the first time, all of it is to be 0. */
#define ORRERY_LINES 8
int orrery_write(u16 *fb, OrreryDate *was, const OrreryDate *now, Rect *dirty);

#endif
