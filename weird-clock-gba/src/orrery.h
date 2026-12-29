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
 * While they are turned the six that Kepler knew sing (song.h), and the
 * rings of those that are in tune light up; and the Sun, when all six are.
 *
 * Cut from Android: the zoom and the year of days, grabbing a planet, the
 * comets, what is to be built round the Sun, the zodiac, and the year
 * written in the scripts of its age.
 */
#ifndef ORRERY_H
#define ORRERY_H

#include "render.h"
#include "turns.h"

enum { OR_MERCURY, OR_VENUS, OR_EARTH, OR_MARS, OR_JUPITER, OR_SATURN, OR_URANUS, OR_NEPTUNE,
       OR_MOON, OR_BODIES };

/* The disc: in the middle of the screen, as the other round faces. */
#define ORRERY_X 120
#define ORRERY_Y 80
#define ORRERY_R 76

typedef struct {
    u32 turn[OR_BODIES];       /* from the equinox of J2000, in 2^-32 of a turn; the Moon's round the Earth */
    unsigned aligned;          /* the planets in a line, a bit each; 0 if fewer than three */
    u32 align_turn;            /* where the line points */
    s64 day;                   /* the time they keep: days Q16 from noon of the 1st of January, 2000 */
} OrrerySky;

typedef struct {
    int year, month, day, wday;          /* civil.h's history */
    long offset;               /* days from today */
    unsigned aligned;          /* the planets in a line, a bit each */
    int chord;                 /* 0; or one more than which of the twenty (song.h) it goes to, or is */
    int here;                  /* it is */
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
#define ORRERY_LINE 4                  /* what a line takes, in so many pieces: it is mostly slanted */
#define ORRERY_PARTS (OR_MOON + ORRERY_LINE)
void orrery_draw_still(u16 *still);
void orrery_draw(u16 *fb, const OrrerySky *s, Rect where[ORRERY_PARTS]);
/* Their light. The pixels of the six inner rings and about them, a number
 * each, worked out once from still as it has just been drawn: into list,
 * of ORRERY_TRACE, and where each ring's end into ends, one more than rings.
 * Then a ring lit so much of 256, in still and in fb: at 0 it is as it was.
 * The Sun's own the same way; and what of the picture they may change. */
#define ORRERY_TRACE 7000
#define LIT_RINGS 6
#define OR_SUN OR_BODIES
void orrery_trace(const u16 *still, u32 *list, u16 ends[LIT_RINGS + 1]);
void orrery_light(u16 *still, u16 *fb, const u32 *list, const u16 *ends, int body, int lit);
void orrery_light_sun(u16 *still, int lit);
Rect orrery_lit_rect(int body);
/* How much of a pixel (dx, dy) from Saturn its ring covers, of 256. */
int orrery_saturn_ring(int dx, int dy);
/* What each is painted, and how large, for whoever else draws them
 * (deepsky.h): its ring's radius and its own, Q8. */
extern const u16 ORRERY_INK[OR_BODIES];
extern const int ORRERY_RING[8];
int orrery_dot(int body);
#define ORRERY_MOON_RING ((int)((ORRERY_R * 0.055 + 1.0) * 256))
#define ORRERY_SUN ((int)(ORRERY_R * 0.055 * 256))
/* What is written round it (around.h), of it what is not as it was; the
 * rectangles drawn into dirty, at most ORRERY_LINES; returns how many. was
 * is brought up to date; before the first time, all of it is to be 0. */
#define ORRERY_LINES 8
int orrery_write(u16 *fb, OrreryDate *was, const OrreryDate *now, Rect *dirty);

#endif
