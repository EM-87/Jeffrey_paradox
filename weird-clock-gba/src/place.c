/* place.c — see place.h. */
#include "place.h"
#include "civil.h"

/* Coordinates of the zones' own cities from the IANA tz database's
 * zone.tab, as in Android's zone_places.txt; the Spanish cities, which
 * have no zone of their own, from their town halls. */
const Place PLACES[] = {
    {"Madrid",        4042,   -370,   60, DST_EU},
    {"Barcelona",     4139,    217,   60, DST_EU},
    {"Valencia",      3947,    -38,   60, DST_EU},
    {"Sevilla",       3739,   -598,   60, DST_EU},
    {"Zaragoza",      4165,    -89,   60, DST_EU},
    {"Málaga",        3672,   -442,   60, DST_EU},
    {"Bilbao",        4326,   -293,   60, DST_EU},
    {"A Coruña",      4337,   -840,   60, DST_EU},
    {"Palma",         3957,    265,   60, DST_EU},
    {"Las Palmas",    2810,  -1541,    0, DST_EU},
    {"Lisboa",        3872,   -913,    0, DST_EU},
    /* And the world, from west to east. */
    {"Honolulu",      2131, -15786, -600, DST_NONE},
    {"Anchorage",     6122, -14990, -540, DST_US},
    {"Los Ángeles",   3405, -11824, -480, DST_US},
    {"Denver",        3974, -10499, -420, DST_US},
    {"México",        1943,  -9913, -360, DST_NONE},
    {"Chicago",       4188,  -8763, -360, DST_US},
    {"Nueva York",    4071,  -7401, -300, DST_US},
    {"Bogotá",         471,  -7407, -300, DST_NONE},
    {"Quito",          -18,  -7847, -300, DST_NONE},
    {"Lima",         -1205,  -7704, -300, DST_NONE},
    {"Caracas",       1049,  -6688, -240, DST_NONE},
    {"Santiago",     -3345,  -7067, -240, DST_CL},
    {"Buenos Aires", -3460,  -5838, -180, DST_NONE},
    {"São Paulo",    -2355,  -4663, -180, DST_NONE},
    {"Ushuaia",      -5480,  -6830, -180, DST_NONE},
    {"Reikiavik",     6415,  -2195,    0, DST_NONE},
    {"Londres",       5151,    -13,    0, DST_EU},
    {"Lagos",          645,    340,   60, DST_NONE},
    {"París",         4886,    235,   60, DST_EU},
    {"Roma",          4190,   1248,   60, DST_EU},
    {"Berlín",        5252,   1340,   60, DST_EU},
    {"Estocolmo",     5933,   1807,   60, DST_EU},
    {"Longyearbyen",  7822,   1565,   60, DST_EU},
    {"Atenas",        3798,   2373,  120, DST_EU},
    {"Helsinki",      6017,   2494,  120, DST_EU},
    {"El Cairo",      3004,   3124,  120, DST_EG},
    {"Johannesburgo",-2620,   2805,  120, DST_NONE},
    {"Estambul",      4101,   2898,  180, DST_NONE},
    {"Moscú",         5576,   3762,  180, DST_NONE},
    {"Nairobi",       -128,   3682,  180, DST_NONE},
    {"Teherán",       3569,   5142,  210, DST_NONE},
    {"Dubái",         2527,   5530,  240, DST_NONE},
    {"Karachi",       2486,   6701,  300, DST_NONE},
    {"Bombay",        1908,   7288,  330, DST_NONE},
    {"Katmandú",      2772,   8532,  345, DST_NONE},
    {"Daca",          2381,   9041,  360, DST_NONE},
    {"Bangkok",       1375,  10050,  420, DST_NONE},
    {"Singapur",       129,  10385,  480, DST_NONE},
    {"Perth",        -3195,  11586,  480, DST_NONE},
    {"Hong Kong",     2232,  11417,  480, DST_NONE},
    {"Pekín",         3990,  11640,  480, DST_NONE},
    {"Manila",        1460,  12098,  480, DST_NONE},
    {"Seúl",          3757,  12698,  540, DST_NONE},
    {"Tokio",         3568,  13969,  540, DST_NONE},
    {"Adelaida",     -3493,  13860,  570, DST_AU},
    {"Sídney",       -3387,  15121,  600, DST_AU},
    {"Auckland",     -3685,  17476,  720, DST_NZ},
    {"McMurdo",      -7785,  16667,  720, DST_NZ},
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
