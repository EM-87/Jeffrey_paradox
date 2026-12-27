/* gen_sky.c — the days of a century on which Mars, Jupiter and Saturn are
 * opposite the sun (SkyEvents.crossesOpposition), by the orrery's own
 * orbits, as src/skytab.h. Run by hand (make sky): the file is kept in git,
 * and tests/ checks it against the same orbits. */
#include <math.h>
#include <stdio.h>
#include "../src/civil.h"
#include "../src/orrery.h"
#include "../src/sun.h"

static double ahead(int body, int day)
{
    double t = sun_centuries((long long)day * 86400);
    double d = fmod(orrery_longitude(body, t) - orrery_longitude(OR_EARTH, t), 360.0);
    return d > 180 ? d - 360 : d <= -180 ? d + 360 : d;
}

int main(void)
{
    static const struct { const char *name; int body; } P[] = {{"MARS", OR_MARS}, {"JUPITER", OR_JUPITER}, {"SATURN", OR_SATURN}};
    int last = civil_days(CIVIL_MAX_YEAR + 1, 1, 1);
    printf("/* Written by tools/gen_sky.c: do not edit. Days since 2000-01-01. */\n#ifndef SKYTAB_H\n#define SKYTAB_H\n");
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
