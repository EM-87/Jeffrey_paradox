/* moonsky.c — see moonsky.h. */
#include "moonsky.h"
#include <stdlib.h>
#include "render.h"
#include "turns.h"

/* ---- along its way (Meeus, chapter 47) ------------------------------------- */

/* What its wanderings go by: its mean longitude, how far from the Sun it
 * is, the Sun's anomaly and its own, and how far from its node. */
typedef struct { u32 l, d, m, mp, f; } Turns;

/* The multiples of the last four; how far along that takes it, and how much
 * further away, in metres. */
#define AMP(deg) ((int)((deg) / 360.0 * 4294967296.0))
static const struct { signed char d, m, mp, f; int along, away; } WAY[] = {
    {0, 0, 1, 0, AMP(6.288774), -20905355}, {2, 0, -1, 0, AMP(1.274027), -3699111},
    {2, 0, 0, 0, AMP(0.658314), -2955968},  {0, 0, 2, 0, AMP(0.213618), -569925},
    {0, 1, 0, 0, AMP(-0.185116), 48888},    {0, 0, 0, 2, AMP(-0.114332), -3149},
    {2, 0, -2, 0, AMP(0.058793), 246158},   {2, -1, -1, 0, AMP(0.057066), -152138},
    {2, 0, 1, 0, AMP(0.053322), -170733},   {2, -1, 0, 0, AMP(0.045758), -204586},
    {0, 1, -1, 0, AMP(-0.040923), -129620}, {1, 0, 0, 0, AMP(-0.034720), 108743},
    {0, 1, 1, 0, AMP(-0.030383), 104755},   {2, 0, 0, -2, AMP(0.015327), 10321},
    {0, 0, 1, 2, AMP(-0.012528), 0},        {0, 0, 1, -2, AMP(0.010980), 79661},
    {4, 0, -1, 0, AMP(0.010675), -34782},   {0, 0, 3, 0, AMP(0.010034), -23210},
    {4, 0, -2, 0, AMP(0.008548), -21636},   {2, 1, -1, 0, AMP(-0.007888), 24208},
    {2, 1, 0, 0, AMP(-0.006766), 30824},    {1, 0, -1, 0, AMP(-0.005163), -8379},
    {1, 1, 0, 0, AMP(0.004987), -16675},    {2, -1, 1, 0, AMP(0.004036), -12831},
    {2, 0, 2, 0, AMP(0.003994), -10445},    {4, 0, 0, 0, AMP(0.003861), -11650},
    {2, 0, -3, 0, AMP(0.003665), 14403},    {0, 1, -2, 0, AMP(-0.002689), -7003},
    {2, 0, -1, 2, AMP(-0.002602), 0},       {2, -1, -2, 0, AMP(0.002390), 10056},
    {1, 0, 1, 0, AMP(-0.002348), 6322},     {2, -2, 0, 0, AMP(0.002236), -9884},
};
/* And how far off the ecliptic. */
static const struct { signed char d, m, mp, f; int up; } OFF[] = {
    {0, 0, 0, 1, AMP(5.128122)},  {0, 0, 1, 1, AMP(0.280602)},   {0, 0, 1, -1, AMP(0.277693)},
    {2, 0, 0, -1, AMP(0.173237)}, {2, 0, -1, 1, AMP(0.055413)},  {2, 0, -1, -1, AMP(0.046271)},
    {2, 0, 0, 1, AMP(0.032573)},  {0, 0, 2, 1, AMP(0.017198)},   {2, 0, 1, -1, AMP(0.009266)},
    {0, 0, 2, -1, AMP(0.008822)}, {2, -1, 0, -1, AMP(0.008216)}, {2, 0, -2, -1, AMP(0.004324)},
};
#define COUNT(a) (int)(sizeof(a) / sizeof *(a))

static Turns turns_at(s64 d, float t)
{
    /* The square terms, a degree in six centuries. */
    float t2 = t * t;
    Turns a = {
        mean_at(TURN(218.3164477), RATE40(481267.88123421), d) + turn_of(-0.0015786f * t2),
        mean_at(TURN(297.8501921), RATE40(445267.1114034), d) + turn_of(-0.0018819f * t2),
        mean_at(TURN(357.5291092), RATE40(35999.0502909), d) + turn_of(-0.0001536f * t2),
        mean_at(TURN(134.9633964), RATE40(477198.8675055), d) + turn_of(0.0087414f * t2),
        mean_at(TURN(93.2720950), RATE40(483202.0175233), d) + turn_of(-0.0036539f * t2)};
    return a;
}

static u32 longitude(const Turns *a, int *km)
{
    u32 along = a->l;
    int away = 0;
    for (int i = 0; i < COUNT(WAY); i++) {
        u32 arg = WAY[i].d * a->d + WAY[i].m * a->m + WAY[i].mp * a->mp + WAY[i].f * a->f;
        along += (u32)mulq30(WAY[i].along, sinq(arg));
        if (km) away += mulq30(WAY[i].away, cosq(arg));
    }
    if (km) *km = 385001 + away / 1000;
    return along;
}

static u32 latitude(const Turns *a)
{
    u32 up = 0;
    for (int i = 0; i < COUNT(OFF); i++) {
        u32 arg = OFF[i].d * a->d + OFF[i].m * a->m + OFF[i].mp * a->mp + OFF[i].f * a->f;
        up += (u32)mulq30(OFF[i].up, sinq(arg));
    }
    return up;
}

u32 moon_longitude(long long d, float t)
{
    Turns a = turns_at(d, t);
    return longitude(&a, 0);
}

/* The Sun's, as it is seen: its mean one, how its year is not even, and the
 * aberration. */
static u32 sun_longitude(const Turns *a, s64 d, float t)
{
    return mean_at(TURN(280.46646 - 0.00569), RATE40(36000.76983), d) +
           (u32)mulq30((int)turn_of(1.914602f - 0.004817f * t), sinq(a->m)) +
           (u32)mulq30(AMP(0.019993), sinq(2 * a->m)) + (u32)mulq30(AMP(0.000289), sinq(3 * a->m));
}

/* ---- in the sky -------------------------------------------------------------- */

/* The time the orbits keep is ahead of the clocks: 64 seconds in 2000 and 69
 * in 2026, and what it will be is not known: a minute more or less is half a
 * minute of arc. */
#define AHEAD 69

/* Days, Q16, from noon on 1 January 2000. */
static s64 days_q16(s64 secs)
{
    s64 s = secs - 43200;
    /* This century, with no long division, which is a slow one. */
    if (s >= 0 && s < 4294967296LL) return (s64)((u32)s / 86400) << 16 | (u32)s % 86400 * 1024 / 1350;
    return s * 8192 / 10800;
}

static float centuries(s64 d) { return (float)(int)(d >> 16) / 36525.0f; }

/* Directions: from the middle of the Earth, x to the equinox and z to the
 * pole, Q30. */
typedef struct { int x, y, z; } Vec;

static int dot(Vec a, Vec b) { return mulq30(a.x, b.x) + mulq30(a.y, b.y) + mulq30(a.z, b.z); }

static Vec cross(Vec a, Vec b)
{
    return (Vec){mulq30(a.y, b.z) - mulq30(a.z, b.y), mulq30(a.z, b.x) - mulq30(a.x, b.z),
                 mulq30(a.x, b.y) - mulq30(a.y, b.x)};
}

static Vec towards(u32 lon, u32 lat)
{
    int c = cosq(lat);
    return (Vec){mulq30(c, cosq(lon)), mulq30(c, sinq(lon)), sinq(lat)};
}

/* From the ecliptic's frame to the equator's. */
static Vec tilted(Vec v, u32 tilt)
{
    int s = sinq(tilt), c = cosq(tilt);
    return (Vec){v.x, mulq30(c, v.y) - mulq30(s, v.z), mulq30(s, v.y) + mulq30(c, v.z)};
}

static u32 obliquity(float t) { return turn_of(23.439291f - 0.0130042f * t); }

/* Where overhead is, at a place, from the sidereal time there. */
static u32 sidereal(s64 utc, int lon)
{
    return mean_at(TURN(280.46061837), (s64)(1.00273790935 * 1099511627776.0), days_q16(utc)) + turn_of(lon * 0.01f);
}

static Vec across(Vec v, Vec moon)
{
    int k = dot(v, moon);
    return (Vec){v.x - mulq30(k, moon.x), v.y - mulq30(k, moon.y), v.z - mulq30(k, moon.z)};
}

/* Of what is up over there, what is up when the Moon is looked at. */
static Vec upwards(Vec over, Vec moon)
{
    /* The nearer it is to overhead the less there is of it: all that is not
     * across is taken out in two goes, and it is made longer, to be
     * measured. */
    Vec up = across(across(over, moon), moon);
    int big = abs(up.x) | abs(up.y) | abs(up.z);
    if (big < 1 << 16) return upwards((Vec){0, 0, 1 << 30}, moon);   /* overhead: any way is up */
    for (; big < 1 << 28; big *= 2) { up.x *= 2; up.y *= 2; up.z *= 2; }
    int len = (int)isqrt((u32)dot(up, up));                /* Q15 */
    return (Vec){(int)((s64)up.x * 32768 / len), (int)((s64)up.y * 32768 / len), (int)((s64)up.z * 32768 / len)};
}

static Vec moon_towards(s64 utc, int *km)
{
    s64 d = days_q16(utc + AHEAD);
    float t = centuries(d);
    Turns a = turns_at(d, t);
    u32 lon = longitude(&a, km);
    return tilted(towards(lon, latitude(&a)), obliquity(t));
}

/* Of an angle, whole degrees, -180..180. */
static int whole(u32 turn) { return (int)(((s64)(int)turn * 360 + (1LL << 31)) >> 32); }

void moon_sky(long long utc, int lat, int lon, MoonSky *s)
{
    s64 d = days_q16(utc + AHEAD);
    float t = centuries(d);
    Turns a = turns_at(d, t);
    u32 tilt = obliquity(t), along = longitude(&a, &s->km), sun_along = sun_longitude(&a, d, t);
    Vec moon = tilted(towards(along, latitude(&a)), tilt), sun = tilted(towards(sun_along, 0), tilt);
    s->phase = (u16)((along - sun_along) >> 16);
    s->lit = (short)((((1LL << 30) - dot(moon, sun)) * 100 + (1 << 30)) >> 31);

    /* Where it is in the place's sky. */
    u32 at = sidereal(utc, lon), up_there = turn_of(lat * 0.01f);
    Vec over = towards(at, up_there);
    Vec east = {-sinq(at), cosq(at), 0}, north = cross(over, east);
    int high = dot(over, moon), rest = (1 << 30) - mulq30(high, high);
    int flat = rest > 0 ? (int)isqrt((u32)rest) << 15 : 0;
    /* Seen from the ground and not from the middle of the Earth, it is lower. */
    int down = (int)((s64)flat * 6378 / s->km);
    s->alt = (short)whole(atan2q((high - down) >> 2, flat >> 2));
    s->az = (short)whole(atan2q(dot(east, moon) >> 2, dot(north, moon) >> 2));
    if (s->az < 0) s->az = (short)(s->az + 360);

    /* What is up when it is looked at, now and with the sky turned until it is
     * at its highest; and what is then to the right. */
    Vec now = upwards(over, moon), up = upwards(towards(atan2q(moon.y >> 2, moon.x >> 2), up_there), moon);
    Vec right = cross(moon, up);
    s->lean = (u16)(0 - (atan2q(dot(now, right) >> 2, dot(now, up) >> 2) >> 16));

    /* Its own axes (chapter 53): its equator is a degree and a half off the
     * ecliptic, down where its orbit goes up, and it turns as it goes round,
     * but evenly: hence what is seen beyond its edges. */
    u32 node = mean_at(TURN(125.0445479), RATE40(-1934.1362891), d);
    int sn = sinq(node), cn = cosq(node), sf = sinq(a.f), cf = cosq(a.f);
    int si = sinq(TURN(1.54242)), ci = cosq(TURN(1.54242));
    Vec pole = tilted((Vec){-mulq30(si, sn), mulq30(si, cn), ci}, tilt);
    Vec side = tilted((Vec){mulq30(sf, cn) + mulq30(mulq30(cf, ci), sn),
                            mulq30(sf, sn) - mulq30(mulq30(cf, ci), cn), mulq30(cf, si)}, tilt);
    const Vec *what[3] = {&sun, &side, &pole};
    short *seen[3] = {s->sun, s->east, s->north};
    for (int i = 0; i < 3; i++) {
        seen[i][0] = (short)(dot(*what[i], right) >> 16);
        seen[i][1] = (short)(dot(*what[i], up) >> 16);
        seen[i][2] = (short)(-dot(*what[i], moon) >> 16);
    }

    /* The shadow is opposite the Sun, and as wide as the Earth, less what the
     * Sun's own width takes from its dark and gives to its dusk on the way;
     * and a fiftieth more, for the air. */
    s->dark = (short)(959 - s->km / 1443);
    s->dusk = (short)(959 + s->km / 1417);
    s->shade[0] = s->shade[1] = s->shade[2] = 0;
    const Vec *way[2] = {&right, &up};
    int far = 0;
    for (int i = 0; i < 2; i++) {
        s64 off = -(s64)dot(sun, *way[i]) * s->km / 1737 >> 22;
        if (off > 2 * 959 || off < -2 * 959) off = 2 * 959;
        s->shade[i] = (short)off;
        far += (int)(off * off);
    }
    if (s->sun[2] < 0 || far >= (s->dusk + 256) * (s->dusk + 256)) s->dusk = 0;
}

u16 moon_phase(long long utc)
{
    s64 d = days_q16(utc + AHEAD);
    float t = centuries(d);
    Turns a = turns_at(d, t);
    return (u16)((longitude(&a, 0) - sun_longitude(&a, d, t)) >> 16);
}

/* ---- up and down ------------------------------------------------------------- */

/* A day and a bit of it: where it is at the beginning, in the middle and at
 * the end, and between them by the parabola. */
#define HALF 46800                     /* seconds: thirteen hours */
#define STEP 1800
typedef struct { Vec at[3]; u32 sidereal, lat; int edge; } Day;

static int between(int a, int b, int c, int u)     /* u: 0..2 halves, Q16 */
{
    s64 one = (s64)(b - a) * u >> 16, two = (s64)(c - 2 * (s64)b + a) * ((s64)u * (u - 65536) >> 17) >> 16;
    return (int)(a + one + two);
}

/* Whether, so many seconds in, its upper edge is over the horizon, which the
 * air lifts. */
static int over_horizon(const Day *k, int secs)
{
    int u = (int)(((s64)secs << 16) / HALF);
    const Vec *p = k->at;
    Vec m = {between(p[0].x, p[1].x, p[2].x, u), between(p[0].y, p[1].y, p[2].y, u), between(p[0].z, p[1].z, p[2].z, u)};
    u32 turned = (u32)((s64)secs * (s64)(1.00273790935 / 86400 * 1099511627776.0) >> 8);
    return dot(towards(k->sidereal + turned, k->lat), m) > k->edge;
}

int moon_rise_set(long long utc, int lat, int lon, long long *rise, long long *set)
{
    Day k;
    int km = 0;
    k.at[0] = moon_towards(utc, 0);
    k.at[1] = moon_towards(utc + HALF, &km);
    k.at[2] = moon_towards(utc + 2 * HALF, 0);
    k.sidereal = sidereal(utc, lon);
    k.lat = turn_of(lat * 0.01f);
    /* Its middle is then this high for the middle of the Earth: what it is
     * lower from the ground, less the 34' of the air and its own half. */
    k.edge = (int)((s64)(0.7275 * 6378.14 * 1073741824.0) / km) - (int)(0.0098902 * 1073741824.0);
    *rise = *set = NEVER_MOON;
    int up = over_horizon(&k, 0), was = up;
    for (int s = STEP; s <= 2 * HALF && (*rise < 0 || *set < 0); s += STEP) {
        int is = over_horizon(&k, s);
        if (is != was) {
            int lo = s - STEP, hi = s;
            while (hi - lo > 8) {
                int mid = (lo + hi) / 2;
                if (over_horizon(&k, mid) == was) lo = mid;
                else hi = mid;
            }
            long long *which = is ? rise : set;
            if (*which < 0) *which = utc + hi;
        }
        was = is;
    }
    return up;
}

int moon_pass(long long utc, int lat, int lon, long long *rise, long long *set)
{
    int up = moon_rise_set(utc, lat, lon, rise, set);
    if (up) {
        /* It comes up once a day, and not twice in this long. */
        long long down;
        moon_rise_set(utc - 22 * 3600, lat, lon, rise, &down);
        if (*rise > utc) *rise = NEVER_MOON;
    }
    return up;
}
