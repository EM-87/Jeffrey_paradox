/* place.c — see place.h. */
#include "place.h"
#include "civil.h"

/* Coordinates of the zones' own cities from the IANA tz database's
 * zone.tab, as in Android's zone_places.txt; the Spanish cities, which
 * have no zone of their own, from their town halls. */
const Place PLACES[] = {
    {"MADRID",        4042,   -370,   60, DST_EU},
    {"BARCELONA",     4139,    217,   60, DST_EU},
    {"VALENCIA",      3947,    -38,   60, DST_EU},
    {"SEVILLA",       3739,   -598,   60, DST_EU},
    {"ZARAGOZA",      4165,    -89,   60, DST_EU},
    {"MÁLAGA",        3672,   -442,   60, DST_EU},
    {"BILBAO",        4326,   -293,   60, DST_EU},
    {"A CORUÑA",      4337,   -840,   60, DST_EU},
    {"PALMA",         3957,    265,   60, DST_EU},
    {"LAS PALMAS",    2810,  -1541,    0, DST_EU},
    {"LISBOA",        3872,   -913,    0, DST_EU},
    /* And the world, from west to east. */
    {"HONOLULU",      2131, -15786, -600, DST_NONE},
    {"ANCHORAGE",     6122, -14990, -540, DST_US},
    {"LOS ÁNGELES",   3405, -11824, -480, DST_US},
    {"DENVER",        3974, -10499, -420, DST_US},
    {"MÉXICO",        1943,  -9913, -360, DST_NONE},
    {"CHICAGO",       4188,  -8763, -360, DST_US},
    {"NUEVA YORK",    4071,  -7401, -300, DST_US},
    {"BOGOTÁ",         471,  -7407, -300, DST_NONE},
    {"QUITO",          -18,  -7847, -300, DST_NONE},
    {"LIMA",         -1205,  -7704, -300, DST_NONE},
    {"CARACAS",       1049,  -6688, -240, DST_NONE},
    {"SANTIAGO",     -3345,  -7067, -240, DST_CL},
    {"BUENOS AIRES", -3460,  -5838, -180, DST_NONE},
    {"SAO PAULO",    -2355,  -4663, -180, DST_NONE},
    {"USHUAIA",      -5480,  -6830, -180, DST_NONE},
    {"REIKIAVIK",     6415,  -2195,    0, DST_NONE},
    {"LONDRES",       5151,    -13,    0, DST_EU},
    {"LAGOS",          645,    340,   60, DST_NONE},
    {"PARÍS",         4886,    235,   60, DST_EU},
    {"ROMA",          4190,   1248,   60, DST_EU},
    {"BERLÍN",        5252,   1340,   60, DST_EU},
    {"ESTOCOLMO",     5933,   1807,   60, DST_EU},
    {"LONGYEARBYEN",  7822,   1565,   60, DST_EU},
    {"ATENAS",        3798,   2373,  120, DST_EU},
    {"HELSINKI",      6017,   2494,  120, DST_EU},
    {"EL CAIRO",      3004,   3124,  120, DST_EG},
    {"JOHANNESBURGO",-2620,   2805,  120, DST_NONE},
    {"ESTAMBUL",      4101,   2898,  180, DST_NONE},
    {"MOSCÚ",         5576,   3762,  180, DST_NONE},
    {"NAIROBI",       -128,   3682,  180, DST_NONE},
    {"TEHERÁN",       3569,   5142,  210, DST_NONE},
    {"DUBÁI",         2527,   5530,  240, DST_NONE},
    {"KARACHI",       2486,   6701,  300, DST_NONE},
    {"BOMBAY",        1908,   7288,  330, DST_NONE},
    {"KATMANDÚ",      2772,   8532,  345, DST_NONE},
    {"DACA",          2381,   9041,  360, DST_NONE},
    {"BANGKOK",       1375,  10050,  420, DST_NONE},
    {"SINGAPUR",       129,  10385,  480, DST_NONE},
    {"PERTH",        -3195,  11586,  480, DST_NONE},
    {"HONG KONG",     2232,  11417,  480, DST_NONE},
    {"PEKÍN",         3990,  11640,  480, DST_NONE},
    {"MANILA",        1460,  12098,  480, DST_NONE},
    {"SEÚL",          3757,  12698,  540, DST_NONE},
    {"TOKIO",         3568,  13969,  540, DST_NONE},
    {"ADELAIDA",     -3493,  13860,  570, DST_AU},
    {"SÍDNEY",       -3387,  15121,  600, DST_AU},
    {"AUCKLAND",     -3685,  17476,  720, DST_NZ},
    {"MCMURDO",      -7785,  16667,  720, DST_NZ},
};
const int PLACE_COUNT = sizeof PLACES / sizeof PLACES[0];

/* The day of the first Sunday (wday 0; 5 for Friday) on or after a date,
 * and of the last one of a month: days since 2000-01-01. */
static int on_or_after(int y, int m, int d, int wday)
{
    int days = civil_days(y, m, d);
    return days + (wday - civil_weekday(days) + 7) % 7;
}

static int last_of(int y, int m, int wday)
{
    int days = civil_days(y, m, civil_days_in_month(y, m));
    return days - (civil_weekday(days) - wday + 7) % 7;
}

#define AT(day, minutes) ((long long)(day) * 86400 + (long long)(minutes) * 60)

static int summer(const Place *p, long long utc)
{
    if (p->dst == DST_NONE) return 0;
    int days = (int)(utc >= 0 ? utc / 86400 : (utc - 86399) / 86400);
    int y, m, d;
    civil_from_days(days, &y, &m, &d);
    int std = p->std;
    long long on, off;            /* in UTC; on > off in the south */
    switch (p->dst) {
    case DST_EU:                  /* last Sunday of March to that of October, 01:00 UTC */
        on = AT(last_of(y, 3, 0), 60);
        off = AT(last_of(y, 10, 0), 60);
        break;
    case DST_US:                  /* second Sunday of March 02:00 to first of November 02:00 */
        on = AT(on_or_after(y, 3, 8, 0), 120 - std);
        off = AT(on_or_after(y, 11, 1, 0), 120 - std - 60);
        break;
    case DST_AU:                  /* first Sunday of October 02:00 to first of April 03:00 */
        on = AT(on_or_after(y, 10, 1, 0), 120 - std);
        off = AT(on_or_after(y, 4, 1, 0), 180 - std - 60);
        break;
    case DST_NZ:                  /* last Sunday of September 02:00 to first of April 03:00 */
        on = AT(last_of(y, 9, 0), 120 - std);
        off = AT(on_or_after(y, 4, 1, 0), 180 - std - 60);
        break;
    case DST_CL:                  /* the Sunday from the 2nd of September to that of April, by UTC */
        on = AT(on_or_after(y, 9, 2, 0), 240);
        off = AT(on_or_after(y, 4, 2, 0), 180);
        break;
    default:                      /* DST_EG: last Friday of April 00:00 to last Thursday of October 24:00 */
        on = AT(last_of(y, 4, 5), -std);
        off = AT(last_of(y, 10, 4) + 1, -std - 60);
        break;
    }
    return on < off ? utc >= on && utc < off : utc >= on || utc < off;
}

int place_offset_utc(const Place *p, long long utc)
{
    return p->std + (summer(p, utc) ? 60 : 0);
}

long long place_to_utc(const Place *p, u32 local)
{
    long long guess = (long long)local - (long long)p->std * 60 - 3600;
    if (summer(p, guess)) return guess;
    return guess + 3600;
}

int place_zone_fix(const Place *p, u32 local, int zone, int *want)
{
    long long utc = (long long)local - (long long)zone * 60;
    *want = place_offset_utc(p, utc);
    return *want - zone;
}

int place_zone_of(const Place *p, u32 local)
{
    return place_offset_utc(p, place_to_utc(p, local));
}

static void fmt_coord(char *buf, int v, char pos, char neg)
{
    char c = v < 0 ? neg : pos;
    if (v < 0) v = -v;
    int deg = v / 100, min = (v % 100) * 60 / 100;
    char *p = buf;
    if (deg >= 100) *p++ = (char)('0' + deg / 100);
    if (deg >= 10) *p++ = (char)('0' + deg / 10 % 10);
    *p++ = (char)('0' + deg % 10);
    *p++ = (char)0xC2; *p++ = (char)0xB0;            /* ° */
    *p++ = (char)('0' + min / 10);
    *p++ = (char)('0' + min % 10);
    *p++ = '\'';
    *p++ = c;
    *p = 0;
}

void place_fmt_lat(char *buf, int lat) { fmt_coord(buf, lat, 'N', 'S'); }
void place_fmt_lon(char *buf, int lon) { fmt_coord(buf, lon, 'E', 'O'); }
