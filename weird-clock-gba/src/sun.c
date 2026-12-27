/* sun.c — see sun.h. Ephemeris.kt, Orrery.kt (the Earth) and SolarTime.kt. */
#include "sun.h"
#include "civil.h"
#include <math.h>

#define RAD (3.14159265358979323846 / 180.0)

static double wrap(double d) { d = fmod(d, 360.0); return d < 0 ? d + 360.0 : d; }
static double wrap_signed(double d) { d = wrap(d); return d > 180.0 ? d - 360.0 : d; }

/* ΔT, seconds, by Espenak and Meeus's polynomials, at the middle of a month. */
static double delta_t(int year, int month)
{
    double y = year + (month - 0.5) / 12.0;
    if (y < 2005) {
        double t = y - 2000;
        return 63.86 + 0.3345 * t - 0.060374 * t * t + 0.0017275 * t * t * t +
               0.000651814 * t * t * t * t + 0.00002373599 * t * t * t * t * t;
    }
    if (y < 2050) {
        double t = y - 2000;
        return 62.92 + 0.32217 * t + 0.005589 * t * t;
    }
    double u = (y - 1820) / 100;
    return -20 + 32 * u * u - 0.5628 * (2150 - y);
}

double sun_centuries(long long utc)
{
    int days = (int)(utc >= 0 ? utc / 86400 : (utc - 86399) / 86400);
    int y, m, d;
    civil_from_days(days, &y, &m, &d);
    /* J2000.0 is 2000-01-01 12:00 TT. */
    return ((double)utc / 86400.0 - 0.5 + delta_t(y, m) / 86400.0) / 36525.0;
}

SunDay sun_at(long long utc)
{
    double t = sun_centuries(utc);

    /* The Earth. */
    double mean = wrap(100.46691572 + 35999.37306329 * t);
    double e = 0.01673163 - 0.00003661 * t;
    double perihelion = 102.93005885 + 0.31795260 * t;
    double ma = wrap_signed(mean - perihelion) * RAD;
    double ecc = ma + e * sin(ma);
    for (int i = 0; i < 6; i++) {
        double step = (ecc - e * sin(ecc) - ma) / (1 - e * cos(ecc));
        ecc -= step;
        if (fabs(step) < 1e-12) break;
    }
    double v = 2.0 * atan2(sqrt(1 + e) * sin(ecc / 2), sqrt(1 - e) * cos(ecc / 2));
    double in_orbit = v / RAD + perihelion;
    double node = -5.11260389 - 0.24123856 * t;
    double tilt = (-0.00054346 - 0.01337178 * t) * RAD;
    double u = (in_orbit - node) * RAD;
    double earth = node + atan2(cos(tilt) * sin(u), cos(u)) / RAD;

    /* The Sun, opposite, in the frame of date. */
    double precession = (5029.0966 * t + 1.11113 * t * t - 0.000006 * t * t * t) / 3600.0;
    double eps = (23.0 + (26.0 + 21.448 / 60.0) / 60.0 -
                  (46.8150 * t + 0.00059 * t * t - 0.001813 * t * t * t) / 3600.0) * RAD;
    double lambda = wrap(earth + 180.0 + precession - 0.00569) * RAD;
    double sun_mean = wrap(mean + 180.0 + precession);
    double ra = wrap(atan2(cos(eps) * sin(lambda), cos(lambda)) / RAD);
    SunDay s;
    double sd = sin(eps) * sin(lambda);
    s.dec = asin(sd > 1 ? 1 : sd < -1 ? -1 : sd) / RAD;
    s.eot = 4.0 * wrap_signed(sun_mean - ra);
    return s;
}

double sun_hour_angle(long long utc, double lon, double eot)
{
    long long sod = utc % 86400;
    if (sod < 0) sod += 86400;
    double solar = sod / 60.0 + 4.0 * lon + eot;      /* minutes past solar midnight */
    return wrap_signed(solar / 4.0 - 180.0);
}

double sun_altitude(double lat, double hour_angle, double dec)
{
    double p = lat * RAD, h = hour_angle * RAD, d = dec * RAD;
    double s = sin(p) * sin(d) + cos(p) * cos(d) * cos(h);
    return asin(s > 1 ? 1 : s < -1 ? -1 : s) / RAD;
}

int sun_rise_set(double lat, double lon, SunDay s, int offset_min, int *rise, int *set)
{
    return sun_crossings(lat, lon, s, offset_min, ZENITH_HORIZON, rise, set);
}

int sun_crossings(double lat, double lon, SunDay s, int offset_min, double zenith, int *rise, int *set)
{
    double p = lat * RAD, d = s.dec * RAD, z = zenith * RAD;
    double cos_h = (cos(z) - sin(p) * sin(d)) / (cos(p) * cos(d));
    if (cos_h > 1.0 || cos_h < -1.0) return 0;
    double half = acos(cos_h) / RAD * 4.0;
    double noon = 720.0 - lon * 4.0 - s.eot + offset_min;
    int r = (int)floor(noon - half + 0.5), t = (int)floor(noon + half + 0.5);
    *rise = (r % 1440 + 1440) % 1440;
    *set = (t % 1440 + 1440) % 1440;
    return 1;
}
