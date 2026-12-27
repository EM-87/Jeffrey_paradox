/* orrery.c — the solar system (orrery.h). Orrery.kt, OrreryDial.kt and the
 * Moon of Ephemeris.kt. */
#include "orrery.h"
#include "around.h"
#include "sun.h"
#include "shape.h"
#include "sintab.h"
#include "words.h"
#include <math.h>

#define PI 3.14159265358979323846
#define RAD (PI / 180.0)
#define CX ORRERY_X
#define CY ORRERY_Y
#define R ORRERY_R

#define SPACE   HEX(0x05070D)
#define RIM     HEX(0x4A5163)
#define RING    HEX(0x8A93A8)
#define SUN     HEX(0xFFC93C)
#define LINE    HEX(0xE0533C)

/* ---- arithmetic ------------------------------------------------------------
 *
 * In integers. The console has no floating point, and in software doubles,
 * from ROM, the nine bodies took five frames, which is no way to wind a
 * solar system. So an angle is a u32 of a turn, which wraps by itself; a
 * sine is the dial's table, interpolated (Q30, to some 3e-5); an
 * arctangent is CORDIC's; and the mean longitudes, the one place where a
 * millionth matters (Mercury goes round four thousand times in a
 * thousand years), are 64-bit products of whole days and a rate in 2^-40
 * of a turn a day. The slow terms — an eccentricity, a perihelion, the
 * giants' inequalities — move a fraction of a degree a century, and are
 * done in single floats, a handful of them. */

typedef long long s64;

#define TURN(deg) ((u32)(s64)((deg) / 360.0 * 4294967296.0))
#define RATE40(per_century) ((s64)((per_century) / 36525.0 / 360.0 * 1099511627776.0))
#define Q30 1073741824.0f

static int sinq(u32 a)                 /* Q30 */
{
    u32 i = a >> 22;
    int f = (int)((a >> 6) & 0xFFFF);
    int s0 = SINTAB[i], s1 = SINTAB[(i + 1) & 1023];
    return s0 * 65536 + (s1 - s0) * f;
}

static int cosq(u32 a) { return sinq(a + 0x40000000u); }

static int mulq30(int a, int b) { return (int)(((s64)a * b) >> 30); }

/* atan(2^-i), in turns. */
static const u32 ATAN[28] = {
    0x20000000, 0x12E4051E, 0x09FB385B, 0x051111D4, 0x028B0D43, 0x0145D7E1, 0x00A2F61E,
    0x00517C55, 0x0028BE53, 0x00145F2F, 0x000A2F98, 0x000517CC, 0x00028BE6, 0x000145F3,
    0x0000A2FA, 0x0000517D, 0x000028BE, 0x0000145F, 0x00000A30, 0x00000518, 0x0000028C,
    0x00000146, 0x000000A3, 0x00000051, 0x00000029, 0x00000014, 0x0000000A, 0x00000005,
};

/* The angle of (x, y), in turns, for x and y under 2^29. */
static u32 atan2q(int y, int x)
{
    u32 a = 0;
    if (x < 0) { x = -x; y = -y; a = 0x80000000u; }
    for (int i = 0; i < 28; i++) {
        int dx = y >> i, dy = x >> i;
        if (y > 0) { x += dx; y -= dy; a += ATAN[i]; }
        else       { x -= dx; y += dy; a -= ATAN[i]; }
    }
    return a;
}

/* A mean longitude, at d days (Q16) from J2000. */
static u32 mean_at(u32 at_epoch, s64 rate40, s64 d)
{
    s64 whole = d >> 16, frac = d & 0xFFFF;
    s64 acc = rate40 * whole + ((rate40 * frac) >> 16);
    return at_epoch + (u32)(acc >> 8);
}

static u32 turn_of(float deg) { return (u32)(int)(deg * (4294967296.0f / 360.0f)); }
static double degrees(u32 a) { return a * (360.0 / 4294967296.0); }

/* ---- where they are (Orrery) ---------------------------------------------- */

/* Standish's Table 2a, with Table 2b's extra terms for the giants: each
 * element at J2000 and its rate per Julian century. */
typedef struct {
    u32 l;
    s64 ldot;
    float e, edot, peri, peridot, incl, incldot, node, nodedot, b, c, s, f;
} Turn;

#define T_(l, ld, e, ed, p, pd, i, id, n, nd, b, c, s, f) \
    {TURN(l), RATE40(ld), e, ed, p, pd, i, id, n, nd, b, c, s, f}
static const Turn TURNS[8] = {
    T_(252.25166724, 149472.67486623, 0.20563661f, 0.00002123f, 77.45771895f, 0.15940013f,
       7.00559432f, -0.00590158f, 48.33961819f, -0.12214182f, 0, 0, 0, 0),
    T_(181.97970850, 58517.81560260, 0.00676399f, -0.00005107f, 131.76755713f, 0.05679648f,
       3.39777545f, 0.00043494f, 76.67261496f, -0.27274174f, 0, 0, 0, 0),
    T_(100.46691572, 35999.37306329, 0.01673163f, -0.00003661f, 102.93005885f, 0.31795260f,
       -0.00054346f, -0.01337178f, -5.11260389f, -0.24123856f, 0, 0, 0, 0),
    T_(-4.56813164, 19140.29934243, 0.09336511f, 0.00009149f, -23.91744784f, 0.45223625f,
       1.85181869f, -0.00724757f, 49.71320984f, -0.26852431f, 0, 0, 0, 0),
    T_(34.33479152, 3034.90371757, 0.04853590f, 0.00018026f, 14.27495244f, 0.18199196f,
       1.29861416f, -0.00322699f, 100.29282654f, 0.13024619f, -0.00012452f, 0.06064060f,
       -0.35635438f, 38.35125000f),
    T_(50.07571329, 1222.11494724, 0.05550825f, -0.00032044f, 92.86136063f, 0.54179478f,
       2.49424102f, 0.00451969f, 113.63998702f, -0.25015002f, 0.00025899f, -0.13434469f,
       0.87320147f, 38.35125000f),
    T_(314.20276625, 428.49512595, 0.04685740f, -0.00001550f, 172.43404441f, 0.09266985f,
       0.77298127f, -0.00180155f, 73.96250215f, 0.05739699f, 0.00058331f, -0.97731848f,
       0.17689245f, 7.67025000f),
    T_(304.22289287, 218.46515314, 0.00895439f, 0.00000818f, 46.68158724f, 0.01009938f,
       1.77005520f, 0.00022400f, 131.78635853f, -0.00606302f, -0.00041348f, 0.68346318f,
       -0.10162547f, 7.67025000f),
};

/* The Moon's longest wanderings in longitude (Meeus, chapter 47): the
 * multiples of D, M, M' and F, and the amplitude, in turns. */
#define W_(d, m, mp, f, amp) {d, m, mp, f, (int)((amp) / 360.0 * 4294967296.0)}
static const struct { signed char d, m, mp, f; int amp; } ALONG[13] = {
    W_(0, 0, 1, 0, 6.288774), W_(2, 0, -1, 0, 1.274027), W_(2, 0, 0, 0, 0.658314),
    W_(0, 0, 2, 0, 0.213618), W_(0, 1, 0, 0, -0.185116), W_(0, 0, 0, 2, -0.114332),
    W_(2, 0, -2, 0, 0.058793), W_(2, -1, -1, 0, 0.057066), W_(2, 0, 1, 0, 0.053322),
    W_(2, -1, 0, 0, 0.045758), W_(0, 1, -1, 0, -0.040923), W_(1, 0, 0, 0, -0.034720),
    W_(0, 1, 1, 0, -0.030383),
};

static u32 moon_turn(s64 d, float t)
{
    /* The square terms, a degree in six centuries, in floats. */
    float t2 = t * t;
    u32 mean = mean_at(TURN(218.3164477), RATE40(481267.88123421), d) + turn_of(-0.0015786f * t2);
    u32 dd = mean_at(TURN(297.8501921), RATE40(445267.1114034), d) + turn_of(-0.0018819f * t2);
    u32 m = mean_at(TURN(357.5291092), RATE40(35999.0502909), d) + turn_of(-0.0001536f * t2);
    u32 mp = mean_at(TURN(134.9633964), RATE40(477198.8675055), d) + turn_of(0.0087414f * t2);
    u32 f = mean_at(TURN(93.2720950), RATE40(483202.0175233), d) + turn_of(-0.0036539f * t2);
    u32 sum = 0;
    for (int i = 0; i < 13; i++) {
        u32 arg = ALONG[i].d * dd + ALONG[i].m * m + ALONG[i].mp * mp + ALONG[i].f * f;
        sum += (u32)mulq30(ALONG[i].amp, sinq(arg));
    }
    /* From the equinox of the date back to J2000's, where the planets are. */
    return mean + sum - turn_of((5029.0966f * t + 1.11113f * t2) / 3600.0f);
}

static u32 planet_turn(int body, s64 d, float t)
{
    const Turn *k = &TURNS[body];
    u32 mean = mean_at(k->l, k->ldot, d);
    float e = k->e + k->edot * t;
    u32 peri = turn_of(k->peri + k->peridot * t);
    u32 m = mean - peri;
    if (k->f != 0) {
        u32 ft = turn_of(k->f * t);
        float extra = k->b * t * t + k->c * (cosq(ft) / Q30) + k->s * (sinq(ft) / Q30);
        m += turn_of(extra);
    }
    /* Kepler's equation, E = M + e sin E, by iterating it: a tenth of the
     * error goes each time for Mercury, less for the rest, and with no
     * division in it. E in turns: e sin E over 2π. */
    int ek = (int)(e * (4294967296.0f / 6.2831853f));
    u32 ecc = m;
    int rounds = e > 0.15f ? 12 : e > 0.05f ? 8 : 5;
    for (int i = 0; i < rounds; i++) ecc = m + (u32)mulq30(ek, sinq(ecc));
    /* The true anomaly: tan v/2 = sqrt((1 + e)/(1 - e)) tan E/2. */
    int k1 = (int)(sqrtf(1 + e) * (1 << 28)), k2 = (int)(sqrtf(1 - e) * (1 << 28));
    u32 half = ecc >> 1;               /* E/2 within a half turn: cos E/2 may be < 0 */
    u32 v = atan2q(mulq30(k1, sinq(half)), mulq30(k2, cosq(half))) << 1;
    u32 in_orbit = v + peri;
    /* Laid flat onto the ecliptic (Orrery.projected). */
    u32 node = turn_of(k->node + k->nodedot * t);
    u32 tilt = turn_of(k->incl + k->incldot * t);
    u32 u = in_orbit - node;
    return node + atan2q(mulq30(cosq(tilt), sinq(u)) >> 2, cosq(u) >> 2);
}

static void sky_turns(double t, u32 *out)
{
    s64 d = (s64)floor(t * 36525.0 * 65536.0);
    float tf = (float)t;
    for (int b = 0; b < 8; b++) out[b] = planet_turn(b, d, tf);
    out[OR_MOON] = moon_turn(d, tf);
}

double orrery_longitude(int body, double t)
{
    u32 a[OR_BODIES];
    sky_turns(t, a);
    return degrees(a[body]);
}

void orrery_sky(long long utc, OrrerySky *s)
{
    sky_turns(sun_centuries(utc), s->turn);
    for (int b = 0; b < OR_BODIES; b++) s->lon[b] = degrees(s->turn[b]);
    /* Orrery.aligned: the longest run of planets round the sun, sorted by
     * angle, that fits within 12°; three or more. */
    const u32 arc = TURN(12.0);
    s->aligned = 0;
    int best = 0;
    for (int a = 0; a < 8; a++) {
        unsigned run = 0;
        int n = 0;
        for (int b = 0; b < 8; b++)
            if (s->turn[b] - s->turn[a] <= arc) { run |= 1u << b; n++; }
        if (n > best) { best = n; s->aligned = run; }
    }
    if (best < 3) { s->aligned = 0; return; }
    int first = -1;
    s64 sum = 0;
    for (int b = 0; b < 8; b++) {
        if (!(s->aligned & (1u << b))) continue;
        if (first < 0) first = b;
        sum += (int)(s->turn[b] - s->turn[first]);
    }
    s->align_turn = s->turn[first] + (u32)(int)(sum / best);
}

/* ---- drawing (OrreryDial) ------------------------------------------------- */

Rect orrery_rect(void) { return (Rect){CX - R - 2, CY - R - 2, CX + R + 2, CY + R + 2}; }

static const u16 COLOUR[OR_BODIES] = {
    HEX(0x9E9689), HEX(0xE8C87A), HEX(0x4E8FD6), HEX(0xC1553A), HEX(0xCBA37A),
    HEX(0xDCC58C), HEX(0x8FD3D8), HEX(0x4C63C4), HEX(0xCFD3DA),
};
/* Compressed hard, as Android: the order and the grouping, not the sizes. */
static const double SIZE[OR_BODIES] = {0.31, 0.43, 0.44, 0.35, 1.00, 0.94, 0.70, 0.69, 0.34};

static int q8(double v) { return (int)floor(v * 256.0 + 0.5); }

/* The rings, evenly spaced from a fifth of the disc to 0.88 of it; the
 * planets' radii, a pixel at the least; all Q8. */
#define RING_Q8(b) ((int)(R * (0.20 + 0.68 * (b) / 7.0) * 256))
static const int RINGQ[8] = {RING_Q8(0), RING_Q8(1), RING_Q8(2), RING_Q8(3),
                             RING_Q8(4), RING_Q8(5), RING_Q8(6), RING_Q8(7)};
#define DOT_Q8(b) ((int)((R * 0.052 * SIZE[b] < 1.1 ? 1.1 : R * 0.052 * SIZE[b]) * 256))
#define MOON_RING_Q8 ((int)((R * 0.055 + 1.0) * 256))

static void point_on(int cx, int cy, int radius, u32 lon, int *x, int *y)
{
    *x = cx + mulq30(radius, cosq(lon));
    *y = cy - mulq30(radius, sinq(lon));
}

/* Saturn's ring, an ellipse 2.1 of its radii across and 0.55 down, 0.17
 * thick either way, and behind the planet at the top: how much of each
 * pixel it covers, of 256, round the one in the middle of which Saturn is.
 * tests/test_core.c works it out again. */
#define SAT_W 17
#define SAT_H 6
typedef char saturn_fits[R == 76 ? 1 : -1];
static const u8 SAT_MASK[SAT_H][SAT_W] = {
    {0, 0, 0, 73, 148, 0, 0, 0, 0, 0, 0, 0, 148, 73, 0, 0, 0},
    {34, 205, 113, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 113, 205, 34},
    {195, 69, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 69, 195},
    {34, 205, 113, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 113, 205, 34},
    {0, 0, 0, 73, 148, 200, 210, 210, 210, 210, 210, 200, 148, 73, 0, 0, 0},
    {0, 0, 0, 0, 0, 0, 0, 24, 36, 24, 0, 0, 0, 0, 0, 0, 0},
};

int orrery_saturn_ring(int dx, int dy)
{
    int i = dx + SAT_W / 2, j = dy + 2;
    return i < 0 || i >= SAT_W || j < 0 || j >= SAT_H ? 0 : SAT_MASK[j][i];
}

static void saturn_ring(u16 *fb, int px, int py, u16 c)
{
    for (int j = 0; j < SAT_H; j++) {
        u16 *p = fb + (py + j - 2) * SCR_W + px - SAT_W / 2;
        for (int i = 0; i < SAT_W; i++) p[i] = blend(p[i], c, SAT_MASK[j][i]);
    }
}

void orrery_draw_still(u16 *fb)
{
    Rect all = {0, 0, SCR_W, SCR_H};
    fill_rect(fb, all, PAGE_BG);
    disc_put(fb, all, CX * 256, CY * 256, R * 256, SPACE, 256);
    ring_put(fb, all, CX * 256, CY * 256, R * 256, q8(0.7), RIM, 256);
    for (int b = 0; b < 8; b++)
        ring_put(fb, all, CX * 256, CY * 256, RINGQ[b], q8(0.35), RING, 96 - 44 * b / 7);
    /* The sun, in its glow. */
    for (int k = 3; k > 0; k--)
        disc_put(fb, all, CX * 256, CY * 256, q8(R * (0.055 + 0.018 * k)), SUN, 34);
    disc_put(fb, all, CX * 256, CY * 256, q8(R * 0.055), SUN, 256);
}

/* What a disc of a radius takes, all Q8. */
static Rect round_it(int x, int y, int r)
{
    r += 256;
    return (Rect){(x - r) >> 8, (y - r) >> 8, ((x + r) >> 8) + 1, ((y + r) >> 8) + 1};
}

void orrery_draw(u16 *fb, const OrrerySky *s, Rect where[ORRERY_PARTS])
{
    Rect box = orrery_rect();
    where[8] = (Rect){0, 0, 0, 0};
    if (s->aligned) {
        int out = 0;
        for (int b = 0; b < 8; b++)
            if ((s->aligned & (1u << b)) && RINGQ[b] * 106 / 100 > out) out = RINGQ[b] * 106 / 100;
        if (out > R * 256 * 98 / 100) out = R * 256 * 98 / 100;
        int x, y;
        point_on(CX * 256, CY * 256, out, s->align_turn, &x, &y);
        draw_stroke(fb, box, CX * 256, CY * 256, x, y, 115, 0, blend(SPACE, LINE, 150));
        where[8] = rect_union(round_it(CX * 256, CY * 256, 128), round_it(x, y, 128));
    }
    for (int b = 0; b < 8; b++) {
        int x, y;
        point_on(CX * 256, CY * 256, RINGQ[b], s->turn[b], &x, &y);
        if (b == OR_SATURN) {
            x = (x & ~255) + 128;          /* on a pixel's centre, with its ring */
            y = (y & ~255) + 128;
            saturn_ring(fb, x >> 8, y >> 8, COLOUR[b]);
        }
        where[b] = round_it(x, y, b == OR_SATURN ? SAT_W * 128 : b == OR_EARTH ? MOON_RING_Q8 + 256 : DOT_Q8(b));
        disc_put(fb, box, x, y, DOT_Q8(b), COLOUR[b], 256);
        if (b == OR_EARTH) {
            /* The Moon on its own small ring round the Earth. */
            int mx, my;
            ring_put(fb, box, x, y, MOON_RING_Q8, 64, RING, 90);
            point_on(x, y, MOON_RING_Q8, s->turn[OR_MOON], &mx, &my);
            disc_put(fb, box, mx, my, 230, COLOUR[OR_MOON], 256);
        }
    }
}

/* ---- the corners ------------------------------------------------------------ */

int orrery_write(u16 *fb, OrreryDate *was, const OrreryDate *now, Rect *dirty)
{
    static const char *const NAME[8] = {"Mercurio", "Venus", "Tierra", "Marte", "Júpiter", "Saturno", "Urano", "Neptuno"};
    char buf[32], *p;
    int n = 0;
    if (was->day != now->day || was->month != now->month || was->year != now->year) {
        fmt_day(buf, now->year, now->month, now->day, 1);
        dirty[n++] = around_name(fb, buf, CYAN, PAGE_BG);
        if (was->year != now->year) {
            *w_num(buf, now->year) = 0;
            dirty[n++] = around_about(fb, 0, buf, PAGE_BG);
        }
    }
    if (was->offset != now->offset || !was->day) {
        /* How far from today: in days, and past a couple of years in those. */
        long d = now->offset, a = d < 0 ? -d : d;
        p = w_str(buf, d > 0 ? "+" : d < 0 ? "−" : "hoy");
        if (d) {
            if (a < 1000) { p = w_num(p, (int)a); p = w_str(p, a == 1 ? " día" : " días"); }
            else { p = w_num(p, (int)(a * 100 / 36525)); p = w_str(p, " años"); }
        }
        *p = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 3, 17, 14, buf, &F_SMALL, INK_2, PAGE_BG);
    }
    if (was->aligned != now->aligned) {
        /* From the bottom up: what they are, and over it which. */
        int row = 0, old = 0;
        for (int b = 0; b < 8; b++) old += was->aligned >> b & 1;
        old = old > 4 ? 4 : old;
        old += !!old;
        if (now->aligned) {
            dirty[n++] = around_low(fb, row++, "alineados", INK_2, PAGE_BG);
            for (int b = 7; b >= 0 && row < 5; b--)
                if (now->aligned >> b & 1) dirty[n++] = around_low(fb, row++, NAME[b], blend(LINE, INK, 70), PAGE_BG);
        }
        for (; row < old; row++) dirty[n++] = around_low(fb, row, "", INK, PAGE_BG);
    }
    *was = *now;
    return n;
}
