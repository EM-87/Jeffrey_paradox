/* nocturnal.h — the sundial's night: Android's Nocturnal, standing.
 *
 * After sunset a dial has no shadow; a nocturnal tells the time by the
 * stars. The real sky round the pole that is up where the place is: the
 * stars of the fourth magnitude or brighter within 55° of it, and the
 * fainter ones of the Little Bear, from the Bright Star Catalogue, carried
 * to the date by the IAU 2006 precession and turned by the sidereal time
 * of IERS 2010; drawn as the sky is seen facing the pole, in a
 * stereographic projection, each star the colour of its temperature. What
 * is below the horizon is under the ground. The arm lies through the
 * Pointers of the Great Bear (in the south, through Acrux), and where it
 * crosses the ring of hours, turned for the date, is the sun's own time.
 *
 * It stands over the plate as the twilight goes: from the sun 2° down,
 * all of it at 10°.
 *
 * Cut from Android: held up to the sky in the hand (the sighting, the
 * other stars, their names, the moon and the quarters), proper motions
 * (a twentieth of a degree in the RTC's century, under a pixel).
 */
#ifndef NOCTURNAL_H
#define NOCTURNAL_H

#include "render.h"

typedef struct {
    long long utc;             /* seconds since 2000-01-01 00:00 UTC */
    double lat, lon;           /* degrees */
    double solar;              /* the sun's time, hours 0..24 */
    double dec;                /* the sun's declination: which hours are night */
} NightSky;

/* How much of the nocturnal stands over the plate, 0..1, by the sun's
 * altitude in degrees. */
double noct_nightness(double alt);
/* Greenwich mean sidereal time, radians 0..2π. */
double noct_gmst(long long utc);
/* The angle of the arm, radians clockwise from the top of the screen. */
double noct_arm(const NightSky *s);
/* Centred on the plate (sundial.h). What stands still for a place and the
 * day: the window's sky and its ground, and the ring with its hours, that
 * the arm goes round with the sun and so has to be turned a degree a day
 * only; and over it what goes round: the figures, the stars and the arm. */
void noct_draw_still(u16 *fb, const NightSky *s);
void noct_draw_moving(u16 *fb, const NightSky *s);
#define NOCT_FAR 67             /* how far from the middle any of that comes */

#endif
