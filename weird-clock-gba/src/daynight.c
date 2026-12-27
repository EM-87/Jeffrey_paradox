/* daynight.c — see daynight.h. */
#include "daynight.h"
#include "moonsky.h"
#include "sun.h"

void daynight_of(DayNight *n, int place, u32 local)
{
    int day = (int)(local / 86400u);
    if (n->day == day + 1 && n->place == place) return;    /* kept as day + 1: 0 is none */
    n->day = day + 1;
    n->place = place;
    const Place *p = &PLACES[place];
    u32 noon = (u32)day * 86400u + 43200u;
    long long utc = place_to_utc(p, noon);
    SunDay s = sun_at(utc);
    double lat = p->lat / 100.0, lon = p->lon / 100.0;
    int off = place_offset_utc(p, utc), a, b;
    n->turns = sun_rise_set(lat, lon, s, off, &a, &b);
    if (n->turns) {
        n->rise = (short)a;
        n->set = (short)b;
        /* Where the sun goes under but never by six degrees, half an hour
         * stands for the twilight, as there. */
        if (sun_crossings(lat, lon, s, off, ZENITH_CIVIL, &a, &b)) { n->dawn = (short)a; n->dusk = (short)b; }
        else { n->dawn = (short)((n->rise + 1410) % 1440); n->dusk = (short)((n->set + 30) % 1440); }
    } else n->up = sun_altitude(lat, 0, s.dec) > 0;
    n->phase = moon_phase((u32)day * 86400u);
}

/* How far a minute is into a stretch of the day, of 256; -1 outside it. */
static int into(int minute, int from, int to)
{
    int span = (to - from + 1440) % 1440, at = (minute - from + 1440) % 1440;
    return span && at < span ? at * 256 / span : -1;
}

DialSky daynight_sky(const DayNight *n, u32 local)
{
    DialSky s = {SKY_MOON, 0, n->phase};
    int minute = (int)(local % 86400u / 60), k;
    if (!n->turns) {
        if (n->up) s.kind = SKY_SUN;
    } else if ((k = into(minute, n->dawn, n->rise)) >= 0) {
        s.kind = SKY_SETTING;
        s.sunk = (short)((256 - k) & ~15);
    } else if ((k = into(minute, n->set, n->dusk)) >= 0) {
        s.kind = SKY_SETTING;
        s.sunk = (short)(k & ~15);
    } else if (into(minute, n->rise, n->set) >= 0) s.kind = SKY_SUN;
    /* The moon turns by a sixty-fourth of a phase from one night to the
     * next: within a night it is one. */
    if (s.kind != SKY_MOON) s.phase = 0;
    return s;
}

int sky_same(DialSky a, DialSky b)
{
    return a.kind == b.kind && a.sunk == b.sunk && a.phase == b.phase;
}
