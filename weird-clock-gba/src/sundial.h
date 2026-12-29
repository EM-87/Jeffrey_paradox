/* sundial.h — the sundial: Android's Sundial and SundialView, on the table.
 *
 * A horizontal dial, round, standing as it should with noon towards the
 * pole: the plate, its hour lines for the latitude (tan θ = sin φ · tan H)
 * and their Roman numbers, the half hours on the rim, the gnomon in plan,
 * the shadow where the sun puts it, as long as the sun makes it, and the
 * motto of the day cut round the edge. Optionally the blue shadow of the
 * official hour, where the first would fall if the sun kept the clock's
 * time: the distance between the two is the equation of time, the place
 * inside its zone, and summer time.
 *
 * In the corners the place, the sun's own time (and the clock's, when its
 * shadow is asked for) and when the sun comes up and goes down.
 *
 * Cut from Android: the wall and equatorial dials, the square and
 * octagonal plates (the motto wants the round one), the compass and the
 * dial in the hand, the weather glass and the thermometer (sensors the
 * console has not got).
 */
#ifndef SUNDIAL_H
#define SUNDIAL_H

#include "render.h"
#include "place.h"
#include "sun.h"

typedef struct {
    long long utc;                 /* seconds since 2000 */
    double lat, lon;               /* degrees */
    double hours, clock_hours;     /* from noon: the sun's, the clock's */
    double alt, clock_alt, dec;    /* degrees */
    int doy;                       /* day of the year, 1..366: the motto */
    int civil;                     /* the official hour's shadow too */
} SunSky;

/* The arithmetic (Sundial.kt). */
int sundial_collapses(double lat);
double sundial_readable(double lat);
double sundial_line_angle(double lat, double hours);   /* degrees, clockwise from noon */
int sundial_shadow(double lat, double hours, double alt, double *angle);
double sundial_reach(double alt);                      /* of the plate's radius */
int sundial_motto(int doy);            /* its number, from 1 */
const char *roman_hour(int h);         /* 1..12, as Roman.of writes them */

/* What it is cut in, by the look there is: slate or limestone. The plate and
 * its rim; what is cut, and what is cut less deep. */
typedef struct { u16 plate, rim, tick, minor, shadow, clock, clock_said; u8 depth, clock_depth; } Stone;
const Stone *sundial_stone(void);

/* Where the plate is: in the middle, a little low, so that the motto has
 * room over it. The nocturnal stands on it at night. */
#define DIAL_X 120
#define DIAL_Y 84
#define DIAL_R 73

/* The plate and its motto; and what of a row is theirs. */
Rect sundial_plate_rect(void);
Rect sundial_row(int y);
/* In layers. What stands still for a place and a day, by day (the plate, its
 * lines, its gnomon) and by night (the nocturnal's sky and its ring of
 * hours), both with the motto round it; and over the one or the other what
 * moves: the shadows, or the stars and the arm. As the twilight goes the
 * night opens on the plate from the middle, like a diaphragm. */
enum { SUN_DAY, SUN_TWILIGHT, SUN_NIGHT };
int sundial_regime(const SunSky *k);
void sundial_draw_day(u16 *still, const SunSky *k);
void sundial_draw_night(u16 *still, const SunSky *k);
/* What there is of it on fb: nothing, if it is all 0; the plate, whole but
 * for where the shadows are; the nocturnal, whole; or something of both. */
typedef struct {
    enum { ON_NOTHING, ON_PLATE, ON_RING, ON_BOTH } on;
    Rect at;                       /* the shadows */
    int open;                      /* how far from the middle it is night, Q8 pixels */
} SunRun;
/* Which of the two pictures the next will have something of. */
enum { WANTS_DAY = 1, WANTS_NIGHT = 2 };
int sundial_wants(const SunRun *r, const SunSky *k);
/* The plate over what there was of it, so many milliseconds after that; day
 * and night: the pictures, or 0 if it is not wanted. What is new is added to
 * out. Whether the night is still opening on it, or closing: with the day
 * going by it would be too quick to be seen, and takes a time of its own. */
int sundial_draw_plate(u16 *fb, SunRun *r, const u16 *day, const u16 *night, const SunSky *k, int ms, Mask *out);

/* What is written round it. solar: the sun's time, minutes of the day, or
 * -1 when there is no sun to tell it. clock: the clock's, while its own
 * shadow is shown, or -1. rise and set: local minutes; or polar, 1 for the
 * midnight sun, 2 for the polar night. */
typedef struct {
    const char *name;
    short lat, lon;                /* hundredths of a degree */
    int solar, clock;
    int rise, set, polar;
    int there;                     /* somewhere else is being looked at: the
                                    * time it is there, minutes of the day; or -1 */
} SunNote;

/* Both, for a place at a local time. The sun's declination and equation
 * of time are the costly part, so the caller keeps them, a minute old at
 * most: sun_at(place_to_utc(...)). */
void sundial_sky(const Place *p, u32 local, SunDay sun, int civil, SunSky *k, SunNote *n);
/* The same day, so many degrees of it later or, less than none, before: 15 an
 * hour. There is always a time to tell while it goes by. */
void sundial_later(SunSky *k, SunNote *n, float degrees);
/* The clock's shadow, whether it is asked for or not, where it is at an hour
 * of the sun's (from noon). */
void sundial_clock_at(SunSky *k, double hours);

/* The corners (around.h), of them what is not as it was; what was drawn
 * into dirty, at most SUN_LINES; returns how many. was is brought up to
 * date, and is all 0 the first time. */
#define SUN_LINES 10
int sundial_write(u16 *fb, SunNote *was, const SunNote *now, Rect *dirty);

#endif
