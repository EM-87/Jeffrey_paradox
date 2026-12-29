/* skyevents.c — see skyevents.h. */
#include "skyevents.h"
#include "civil.h"
#include "skytab.h"
#include "words.h"

/* What the app has written down: a sun's or a moon's, and how much of it. */
typedef struct { short year; unsigned char month, day, moon, grade; } Eclipse;
enum { TOTAL, ANNULAR, PARTIAL };
static const Eclipse ECLIPSES[] = {
    {2026, 2, 17, 0, ANNULAR}, {2026, 3, 3, 1, TOTAL}, {2026, 8, 12, 0, TOTAL}, {2026, 8, 28, 1, PARTIAL},
    {2027, 2, 6, 0, ANNULAR}, {2027, 8, 2, 0, TOTAL}, {2028, 1, 12, 1, PARTIAL}, {2028, 1, 26, 0, ANNULAR},
    {2028, 7, 6, 1, PARTIAL}, {2028, 7, 22, 0, TOTAL}, {2028, 12, 31, 1, TOTAL}, {2029, 6, 26, 1, TOTAL},
    {2029, 12, 20, 1, TOTAL}, {2030, 6, 1, 0, ANNULAR}, {2030, 6, 15, 1, PARTIAL}, {2030, 11, 25, 0, TOTAL},
};

static const Eclipse *eclipse_on(int day)
{
    int y, m, d;
    civil_from_days(day, &y, &m, &d);
    for (unsigned i = 0; i < sizeof ECLIPSES / sizeof *ECLIPSES; i++)
        if (ECLIPSES[i].year == y && ECLIPSES[i].month == m && ECLIPSES[i].day == d) return &ECLIPSES[i];
    return 0;
}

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
    const Eclipse *e = eclipse_on(day);
    if (e) return e->moon ? SKY_MOON_ECLIPSE : SKY_SUN_ECLIPSE;
    int y, m, d;
    civil_from_days(day, &y, &m, &d);
    if (sky_shower(m, d) >= 0) return SKY_METEORS;
    return sky_opposed(day) >= 0 ? SKY_OPPOSITION : SKY_NOTHING;
}

void fmt_sky(char *buf, int day)
{
    static const char *const ECLIPSE[LANGUAGES][2][3] = {
        {{"Eclipse total de sol", "Eclipse anular de sol", "Eclipse parcial de sol"},
         {"Eclipse total de luna", "", "Eclipse parcial de luna"}},
        {{"Total solar eclipse", "Ring of fire eclipse", "Partial solar eclipse"},
         {"Total lunar eclipse", "", "Partial lunar eclipse"}}};
    static const char *const BODY[LANGUAGES][3] = {{"Marte", "Júpiter", "Saturno"}, {"Mars", "Jupiter", "Saturn"}};
    char *p = buf;
    const Eclipse *e = eclipse_on(day);
    int y, m, d, k;
    civil_from_days(day, &y, &m, &d);
    if (e) p = w_str(p, ECLIPSE[lang][e->moon][e->grade]);
    else if ((k = sky_shower(m, d)) >= 0) p = w_str(w_str(p, SHOWER_NAME[lang][k]), T(", máximo esta noche", " peak tonight"));
    else if ((k = sky_opposed(day)) >= 0) p = w_str(w_str(p, BODY[lang][k]), T(" en su punto más brillante", " at its brightest"));
    *p = 0;
}
