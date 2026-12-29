/* gen_sky.c — what a century's sky has, as src/skytab.h: the days on which
 * Mars, Jupiter and Saturn are opposite the sun (SkyEvents.crossesOpposition),
 * by the orrery's own orbits; and the eclipses, by Meeus's chapter 54. Run by
 * hand (make sky): the file is kept in git, and tests/ checks it against
 * those orbits, and against where the Moon is (moonsky.h). */
#include <math.h>
#include <stdio.h>
#include "../src/civil.h"
#include "../src/orrery.h"
#include "../src/skyevents.h"
#include "../src/sun.h"

static double ahead(int body, int day)
{
    double t = sun_centuries((long long)day * 86400);
    double d = fmod(orrery_longitude(body, t) - orrery_longitude(OR_EARTH, t), 360.0);
    return d > 180 ? d - 360 : d <= -180 ? d + 360 : d;
}

/* ---- eclipses ------------------------------------------------------------------ */

#define RAD (3.14159265358979323846 / 180)
#define AHEAD (69 / 86400.0)         /* moonsky.c's: the orbits' time over the clocks' */
static double sn(double deg) { return sin(fmod(deg, 360) * RAD); }
static double cs(double deg) { return cos(fmod(deg, 360) * RAD); }

/* At the new or the full moon so many halves of a lunation from the first of
 * 2000: how much of it there is, as skyevents.h has it, or -1; and at which
 * minute from the beginning of 2000 it is at its greatest. */
static int eclipse(int half, long *minute)
{
    double k = half / 2.0, T = k / 1236.85, T2 = T * T;
    double at = 1.59766 + 29.530588861 * k + 0.00015437 * T2;                        /* days, from 0 h on 5 January */
    double m = 2.5534 + 29.10535670 * k - 0.0000014 * T2;                            /* the Sun's anomaly */
    double mm = 201.5643 + 385.81693528 * k + 0.0107582 * T2;                        /* the Moon's */
    double f = 160.7108 + 390.67050284 * k - 0.0016118 * T2;                         /* how far from its node */
    double node = 124.7746 - 1.56375588 * k + 0.0020672 * T2;
    double e = 1 - 0.002516 * T, f1 = f - 0.02665 * sn(node), a1 = 299.77 + 0.107408 * k - 0.009173 * T2;
    if (fabs(sn(f)) > 0.36) return -1;
    int moon = half & 1;
    at += (moon ? -0.4065 : -0.4075) * sn(mm) + (moon ? 0.1727 : 0.1721) * e * sn(m) + 0.0161 * sn(2 * mm)
        - 0.0097 * sn(2 * f1) + 0.0073 * e * sn(mm - m) - 0.0050 * e * sn(mm + m) - 0.0023 * sn(mm - 2 * f1)
        + 0.0021 * e * sn(2 * m) + 0.0012 * sn(mm + 2 * f1) + 0.0006 * e * sn(2 * mm + m) - 0.0004 * sn(3 * mm)
        - 0.0003 * e * sn(m + 2 * f1) + 0.0003 * sn(a1) - 0.0002 * e * sn(m - 2 * f1) - 0.0002 * e * sn(2 * mm - m)
        - 0.0002 * sn(node);
    *minute = lround((at + 4 - AHEAD) * 1440);
    /* How far from the middle the shadow goes, in the Earth's halves, and how
     * wide it is there. */
    double p = 0.2070 * e * sn(m) + 0.0024 * e * sn(2 * m) - 0.0392 * sn(mm) + 0.0116 * sn(2 * mm)
             - 0.0073 * e * sn(mm + m) + 0.0067 * e * sn(mm - m) + 0.0118 * sn(2 * f1);
    double q = 5.2207 - 0.0048 * e * cs(m) + 0.0020 * e * cs(2 * m) - 0.3299 * cs(mm)
             - 0.0060 * e * cs(mm + m) + 0.0041 * e * cs(mm - m);
    double g = fabs((p * cs(f1) + q * sn(f1)) * (1 - 0.0048 * fabs(cs(f1))));
    double u = 0.0059 + 0.0046 * e * cs(m) - 0.0182 * cs(mm) + 0.0004 * cs(2 * mm) - 0.0005 * cs(m + mm);
    if (moon) {
        /* The shadow is wider than the book's by this, as NASA's catalogue has
         * it: once in the century a partial one was total. */
        const double WIDER = 0.0025;
        double dark = (1.0128 + WIDER - u - g) / 0.5450, dusk = (1.5573 + WIDER + u - g) / 0.5450;
        /* Of the shadow's dusk alone there is nothing to be seen until most of
         * the Moon is in it. */
        return dark >= 1 ? EC_TOTAL : dark >= 0 ? EC_PARTIAL : dusk > 0.6 ? EC_DUSK : -1;
    }
    if (g < 0.9972) return u < 0 ? EC_TOTAL : u < 0.00464 * sqrt(1 - g * g) ? EC_BOTH : EC_RING;
    if (g < 0.9972 + fabs(u)) return u < 0 ? EC_TOTAL : EC_RING;
    return g < 1.5433 + u ? EC_PARTIAL : -1;
}

int main(void)
{
    static const struct { const char *name; int body; } P[] = {{"MARS", OR_MARS}, {"JUPITER", OR_JUPITER}, {"SATURN", OR_SATURN}};
    int last = civil_days(CIVIL_MAX_YEAR + 1, 1, 1);
    printf("/* Written by tools/gen_sky.c: do not edit. Days since 2000-01-01. */\n#ifndef SKYTAB_H\n#define SKYTAB_H\n");
    printf("/* By eight, the minute of UTC of each since then; 4 if it is the Moon's; and how much of it. */\n");
    printf("static const unsigned ECLIPSES[] = {");
    for (int half = 0, n = 0; half < 2 * 1240; half++) {
        long minute;
        int grade = eclipse(half, &minute);
        if (grade < 0 || minute >= last * 1440L) continue;
        printf("%s%lu", n++ ? (n % 12 == 1 ? ",\n    " : ",") : "\n    ", (unsigned long)minute * 8 + (half & 1) * 4 + (unsigned)grade);
    }
    printf("};\n");
    for (int p = 0; p < 3; p++) {
        printf("static const unsigned short OPPOSED_%s[] = {", P[p].name);
        double was = ahead(P[p].body, 0);
        int n = 0;
        for (int day = 0; day < last; day++) {
            double now = ahead(P[p].body, day + 1);
            if (was > 0 && now <= 0) printf("%s%d", n++ ? (n % 16 == 1 ? ",\n    " : ",") : "\n    ", day);
            was = now;
        }
        printf("};\n");
    }
    printf("#endif\n");
    return 0;
}
