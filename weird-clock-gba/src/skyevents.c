/* skyevents.c — see skyevents.h. */
#include "skyevents.h"
#include "civil.h"
#include "skytab.h"
#include "words.h"

/* ---- eclipses ------------------------------------------------------------------ */

#define ECLIPSE_COUNT (int)(sizeof ECLIPSES / sizeof *ECLIPSES)
#define MOONS(e) ((e) & 4)
#define GRADE(e) (int)((e) & 3)
#define MINUTE(e) (int)((e) >> 3)

static const Place *home_place;
void sky_from(const Place *home) { home_place = home; }

/* The first of them from a minute on. */
static int eclipse_from(long minute)
{
    int lo = 0, hi = ECLIPSE_COUNT;
    while (lo < hi) {
        int m = (lo + hi) / 2;
        if (MINUTE(ECLIPSES[m]) < minute) lo = m + 1;
        else hi = m;
    }
    return lo;
}

/* What there is on a day, and at which minute of it, over there; or 0. What is
 * of the shadow's dusk alone is no reason to look at the sky. */
static u32 eclipse_on(int day, int *minute)
{
    for (int i = eclipse_from((day - 1) * 1440L); i < ECLIPSE_COUNT && MINUTE(ECLIPSES[i]) < (day + 2) * 1440L; i++) {
        u32 e = ECLIPSES[i];
        int at = MINUTE(e) + (home_place ? place_offset_utc(home_place, MINUTE(e) * 60LL) : 0);
        if (at / 1440 != day || (MOONS(e) && GRADE(e) == EC_DUSK)) continue;
        *minute = at % 1440;
        return e;
    }
    return 0;
}

int moon_eclipse(long long from, long long *at)
{
    for (int i = eclipse_from((long)((from + 59) / 60)); i < ECLIPSE_COUNT; i++) {
        if (!MOONS(ECLIPSES[i])) continue;
        *at = MINUTE(ECLIPSES[i]) * 60LL;
        return GRADE(ECLIPSES[i]);
    }
    return -1;
}

/* ---- the rest --------------------------------------------------------------------- */

static const char *const SHOWER_NAME[LANGUAGES][SHOWERS] = {
    {"Cuadrántidas", "Líridas", "Eta Acuáridas", "Perseidas", "Oriónidas", "Leónidas", "Gemínidas", "Úrsidas"},
    {"Quadrantids", "Lyrids", "Eta Aquariids", "Perseids", "Orionids", "Leonids", "Geminids", "Ursids"}};
static const unsigned char SHOWER[SHOWERS][2] = {{1, 3}, {4, 22}, {5, 6}, {8, 12}, {10, 21}, {11, 17}, {12, 14}, {12, 22}};

int sky_shower(int month, int d)
{
    for (int i = 0; i < SHOWERS; i++) if (SHOWER[i][0] == month && SHOWER[i][1] == d) return i;
    return -1;
}

static int in(const unsigned short *t, int n, int day)
{
    int lo = 0, hi = n - 1;
    while (lo <= hi) {
        int m = (lo + hi) / 2;
        if (t[m] == day) return 1;
        if (t[m] < day) lo = m + 1;
        else hi = m - 1;
    }
    return 0;
}

int sky_opposed(int day)
{
    if (in(OPPOSED_MARS, sizeof OPPOSED_MARS / sizeof *OPPOSED_MARS, day)) return 0;
    if (in(OPPOSED_JUPITER, sizeof OPPOSED_JUPITER / sizeof *OPPOSED_JUPITER, day)) return 1;
    if (in(OPPOSED_SATURN, sizeof OPPOSED_SATURN / sizeof *OPPOSED_SATURN, day)) return 2;
    return -1;
}

int sky_event(int day)
{
    int y, m, d;
    u32 e = eclipse_on(day, &y);
    if (e) return MOONS(e) ? SKY_MOON_ECLIPSE : SKY_SUN_ECLIPSE;
    civil_from_days(day, &y, &m, &d);
    if (sky_shower(m, d) >= 0) return SKY_METEORS;
    return sky_opposed(day) >= 0 ? SKY_OPPOSITION : SKY_NOTHING;
}

static const char *const BODY[LANGUAGES][3] = {{"Marte", "Júpiter", "Saturno"}, {"Mars", "Jupiter", "Saturn"}};

void fmt_sky(char *buf, int day)
{
    static const char *const ECLIPSE[LANGUAGES][2][EC_GRADES] = {
        {{"Eclipse total de sol", "Eclipse anular de sol", "Eclipse parcial de sol", "Eclipse híbrido de sol"},
         {"Eclipse total de luna, ", "", "Eclipse parcial de luna, ", ""}},
        {{"Total solar eclipse", "Ring of fire eclipse", "Partial solar eclipse", "Hybrid solar eclipse"},
         {"Total lunar eclipse, ", "", "Partial lunar eclipse, ", ""}}};
    char *p = buf;
    int y, m, d, k, minute;
    u32 e = eclipse_on(day, &minute);
    civil_from_days(day, &y, &m, &d);
    if (e) {
        p = w_str(p, ECLIPSE[lang][MOONS(e) != 0][GRADE(e)]);
        if (MOONS(e)) p = w_hour(p, minute);
    }
    else if ((k = sky_shower(m, d)) >= 0)
        p = w_str(w_str(p, SHOWER_NAME[lang][k]), T(", máximo esta noche", " peak tonight"));
    else if ((k = sky_opposed(day)) >= 0)
        p = w_str(w_str(p, BODY[lang][k]), T(" en su punto más brillante", " at its brightest"));
    *p = 0;
}

void fmt_sky_two(char *what, char *when, int day, int tonight)
{
    static const char *const HOW[LANGUAGES][EC_GRADES] = {{"total", "anular", "parcial", "híbrido"}, {"total", "ring of fire", "partial", "hybrid"}};
    int y, m, d, k, minute;
    u32 e = eclipse_on(day, &minute);
    char *p = when;
    civil_from_days(day, &y, &m, &d);
    *what = *when = 0;
    if (e) {
        *w_str(what, MOONS(e) ? T("Eclipse de luna", "Lunar eclipse") : T("Eclipse de sol", "Solar eclipse")) = 0;
        p = w_str(w_str(p, HOW[lang][GRADE(e)]), ", ");
        if (tonight) p = MOONS(e) ? w_hour(p, minute) : w_str(p, T("hoy", "today"));
    } else if ((k = sky_shower(m, d)) >= 0) {
        *w_str(what, SHOWER_NAME[lang][k]) = 0;
        p = w_str(p, tonight ? T("esta noche", "tonight") : T("meteoros, ", "meteors, "));
    } else if ((k = sky_opposed(day)) >= 0) {
        *w_str(what, BODY[lang][k]) = 0;
        p = w_str(p, tonight ? T("en su mejor noche", "at its best") : T("lo mejor, ", "best, "));
    } else return;
    if (!tonight) p = w_date(p, -1, m, d);
    *p = 0;
}

int sky_next(int day)
{
    for (int k = 0; k < 183; k++) if (sky_event(day + k) != SKY_NOTHING) return day + k;
    return -1;
}
