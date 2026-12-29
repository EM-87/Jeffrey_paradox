/* place.c — see place.h. */
#include "place.h"
#include "civil.h"

#include "placetab.h"

const int PLACE_COUNT = sizeof PLACES / sizeof PLACES[0];

const char *place_land(const Place *p) { return COUNTRIES[p->land].names[lang]; }
int place_twelve(const Place *p) { return COUNTRIES[p->land].twelve; }

int place_named(const char *name)
{
    for (int i = 0; i < PLACE_COUNT; i++) if (str_same(PLACES[i].names[SPANISH], name)) return i;
    return -1;
}

int place_rank(int place)
{
    for (int i = 0; i < PLACE_COUNT; i++) if (PLACE_ORDER[lang][i] == place) return i;
    return 0;
}

/* Whether a is further east than b, or as far and later in the list. */
static int beyond(int a, int b)
{
    int d = PLACES[a].lon - PLACES[b].lon;
    return d ? d > 0 : a > b;
}

int place_tour(int place, int home, int dir)
{
    int n = sizeof TOUR, best = -1, end = home;
    for (int i = 0; i <= n; i++) {
        int k = i < n ? TOUR[i] : home;
        /* The nearest on that side; and, past the last, the first. */
        if (dir > 0 ? beyond(k, place) : beyond(place, k))
            if (best < 0 || (dir > 0 ? beyond(best, k) : beyond(k, best))) best = k;
        if (dir > 0 ? beyond(end, k) : beyond(k, end)) end = k;
    }
    return best < 0 ? end : best;
}

/* The day a rule falls on, that year. */
static int day_of(int y, int m, int week, int wday)
{
    if (week == 5) {
        int last = civil_days(y, m, civil_days_in_month(y, m));
        return last - (civil_weekday(last) - wday + 7) % 7;
    }
    int first = civil_days(y, m, 1);
    return first + (wday - civil_weekday(first) + 7) % 7 + 7 * (week - 1);
}

/* How much of summer time there is at an instant, in minutes. */
static int summer(const Place *p, long long utc)
{
    const DstRule *r = &RULES[p->rule];
    if (!r->by) return 0;
    if (r->n && utc < JUMPS[r->from + r->n - 1]) {
        int k = 0;
        while (k < r->n && utc >= JUMPS[r->from + k]) k++;
        return k & 1 ? r->by : 0;
    }
    int days = (int)(utc >= 0 ? utc / 86400 : (utc - 86399) / 86400);
    int y, m, d;
    civil_from_days(days, &y, &m, &d);
    /* Both by the clock there was before; in the south it ends first. */
    long long on = day_of(y, r->m1, r->w1, r->d1) * 86400LL + (r->t1 - p->std) * 60;
    long long off = day_of(y, r->m2, r->w2, r->d2) * 86400LL + (r->t2 - p->std - r->by) * 60;
    return (on < off ? utc >= on && utc < off : utc >= on || utc < off) ? r->by : 0;
}

int place_offset_utc(const Place *p, long long utc)
{
    return p->std + summer(p, utc);
}

long long place_to_utc(const Place *p, u32 local)
{
    int by = RULES[p->rule].by * 60;
    long long guess = (long long)local - (long long)p->std * 60 - by;
    return summer(p, guess) ? guess : guess + by;
}

int place_zone_fix(const Place *p, u32 local, int zone, int *want)
{
    long long utc = (long long)local - (long long)zone * 60;
    *want = place_offset_utc(p, utc);
    return *want - zone;
}

long long place_next_change(const Place *p, long long utc, long long until)
{
    int was = place_offset_utc(p, utc);
    for (long long lo = utc, hi; lo < until; lo = hi) {
        hi = lo + 86400 < until ? lo + 86400 : until;
        if (place_offset_utc(p, hi) == was) continue;
        while (hi - lo > 1) {
            long long mid = lo + (hi - lo) / 2;
            if (place_offset_utc(p, mid) == was) lo = mid;
            else hi = mid;
        }
        return hi;
    }
    return until;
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
void place_fmt_lon(char *buf, int lon) { fmt_coord(buf, lon, 'E', T('O', 'W')); }
