/* sun.h — where the Sun is: Android's Ephemeris and SolarTime, for one body.
 *
 * The Earth's orbit by Kepler's equation from the JPL mean elements
 * (Standish), carried to the equinox of date by the IAU precession, less
 * the aberration; the obliquity of Laskar; ΔT of Espenak and Meeus for the
 * time the orbits keep. Within a hundredth of a degree and a few seconds
 * of the equation of time of NOAA's, over the RTC's century.
 *
 * In doubles, which the console does in software: a few hundred
 * thousand cycles a call, so the clock asks once a minute and keeps the
 * answer — the declination moves less than a hundredth of a degree in
 * that time, and the hour angle is the one thing that runs, worked out
 * from the clock each time.
 */
#ifndef SUN_H
#define SUN_H

typedef struct {
    double dec;          /* declination, degrees */
    double eot;          /* equation of time, minutes: sundial ahead of the mean */
} SunDay;

/* At a universal time, seconds since 2000-01-01 00:00 UTC. */
SunDay sun_at(long long utc);
/* Julian centuries of Terrestrial Time from J2000.0: the orbits' time,
 * and the precession's. */
double sun_centuries(long long utc);
/* The hour angle, degrees: 0 at the place's solar noon, negative in the
 * morning, -180..180. */
double sun_hour_angle(long long utc, double lon, double eot);
/* Degrees above the horizon, from where it stands in the sky. */
double sun_altitude(double lat, double hour_angle, double dec);
/* When the sun comes up through an angle from overhead and when it goes
 * down through it, local minutes of the day, for a zone offset; 0 when it
 * does neither. At the horizon, sunrise and sunset, and then 0 is the polar
 * day or night; six degrees under it, the ends of the civil twilight. */
#define ZENITH_HORIZON 90.833
#define ZENITH_CIVIL 96.0
int sun_crossings(double lat, double lon, SunDay s, int offset_min, double zenith,
                  int *up, int *down);
int sun_rise_set(double lat, double lon, SunDay s, int offset_min,
                 int *rise, int *set);

#endif
