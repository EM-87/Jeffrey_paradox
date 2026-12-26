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
 * On the left, the sun's own time, the place and its sunrise and sunset.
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
const char *sundial_motto(int doy);
const char *roman_hour(int h);         /* 1..12, as Roman.of writes them */

/* Where the plate is: over the hands' dial, the size that leaves the
 * motto room round the rim. The nocturnal stands on it at night. */
#define DIAL_X 160
#define DIAL_Y 80
#define DIAL_R 68

/* The plate, right of the panel: all of it, once a minute. */
Rect sundial_plate_rect(void);
/* In two layers. What stands still for a place, a day and the regime
 * (the plate and its lines and the motto by day, the nocturnal's sky and
 * ring by night) into still, and then each minute that and what moves
 * over it into fb: the shadows and the gnomon, or the stars, the hours
 * and the arm. In the twilight the nocturnal is drawn whole in scratch,
 * a screen, and laid over the plate as far as the twilight has gone. */
enum { SUN_DAY, SUN_TWILIGHT, SUN_NIGHT };
int sundial_regime(const SunSky *k);
void sundial_draw_still(u16 *still, const SunSky *k);
void sundial_draw_plate(u16 *fb, const u16 *still, u16 *scratch, const SunSky *k);

/* The panel. solar: the sun's time, seconds of the day, or -1 when there
 * is no sun to tell it. rise and set: local minutes, or -1 and polar 1
 * for the midnight sun, 2 for the polar night. */
typedef struct {
    const char *name;
    int lat, lon;                  /* hundredths of a degree */
    int solar;
    int rise, set, polar;
} SunPanel;

/* Both, for a place at a local time. The sun's declination and equation
 * of time are the costly part, so the caller keeps them, a minute old at
 * most: sun_at(place_to_utc(...)). */
void sundial_sky(const Place *p, u32 local, SunDay sun, int civil, SunSky *k, SunPanel *pn);

enum { SP_ALL, SP_TIME, SP_SECONDS };
Rect sundial_panel_rect(int level);
void sundial_draw_panel(u16 *fb, const SunPanel *p, int level);

#endif
