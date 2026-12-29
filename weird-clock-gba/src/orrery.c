/* orrery.c — the solar system (orrery.h). Orrery.kt, OrreryDial.kt and the
 * Moon of Ephemeris.kt. */
#include "orrery.h"
#include "around.h"
#include "sun.h"
#include "shape.h"
#include "song.h"
#include "moonsky.h"
#include "turns.h"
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

/* The angles in integers (turns.h), all of it: the slow terms as well — an
 * eccentricity, a perihelion, the giants' inequalities — which move a
 * fraction of a degree a century. */
#define CO(x) ((int)((x) * 1073741824.0))
static double degrees(u32 a) { return a * (360.0 / 4294967296.0); }

/* ---- where they are (Orrery) ---------------------------------------------- */

/* Standish's Table 2a, with Table 2b's extra terms for the giants: each
 * element at J2000 and its rate per Julian century. Turns, or shares Q30. */
typedef struct {
    u32 l;
    s64 ldot;
    int e, edot, peri, peridot, incl, incldot, node, nodedot, b, c, s, f;
} Turn;

#define T_(l, ld, e, ed, p, pd, i, id, n, nd, b, c, s, f) \
    {TURN(l), RATE40(ld), CO(e), CO(ed), (int)TURN(p), (int)TURN(pd), (int)TURN(i), (int)TURN(id), \
     (int)TURN(n), (int)TURN(nd), (int)TURN(b), (int)TURN(c), (int)TURN(s), (int)TURN(f)}
static const Turn TURNS[8] = {
    T_(252.25166724, 149472.67486623, 0.20563661, 0.00002123, 77.45771895, 0.15940013, 7.00559432, -0.00590158,
       48.33961819, -0.12214182, 0, 0, 0, 0),
    T_(181.97970850, 58517.81560260, 0.00676399, -0.00005107, 131.76755713, 0.05679648, 3.39777545, 0.00043494,
       76.67261496, -0.27274174, 0, 0, 0, 0),
    T_(100.46691572, 35999.37306329, 0.01673163, -0.00003661, 102.93005885, 0.31795260, -0.00054346, -0.01337178,
       -5.11260389, -0.24123856, 0, 0, 0, 0),
    T_(-4.56813164, 19140.29934243, 0.09336511, 0.00009149, -23.91744784, 0.45223625, 1.85181869, -0.00724757,
       49.71320984, -0.26852431, 0, 0, 0, 0),
    T_(34.33479152, 3034.90371757, 0.04853590, 0.00018026, 14.27495244, 0.18199196, 1.29861416, -0.00322699,
       100.29282654, 0.13024619, -0.00012452, 0.06064060, -0.35635438, 38.35125000),
    T_(50.07571329, 1222.11494724, 0.05550825, -0.00032044, 92.86136063, 0.54179478, 2.49424102, 0.00451969,
       113.63998702, -0.25015002, 0.00025899, -0.13434469, 0.87320147, 38.35125000),
    T_(314.20276625, 428.49512595, 0.04685740, -0.00001550, 172.43404441, 0.09266985, 0.77298127, -0.00180155,
       73.96250215, 0.05739699, 0.00058331, -0.97731848, 0.17689245, 7.67025000),
    T_(304.22289287, 218.46515314, 0.00895439, 0.00000818, 46.68158724, 0.01009938, 1.77005520, 0.00022400,
       131.78635853, -0.00606302, -0.00041348, 0.68346318, -0.10162547, 7.67025000),
};

/* The square root of 1 + e, Q30, for one as lopsided as a planet's orbit. */
static int root_about_one(int e)
{
    static const int BY[] = {CO(1), CO(1.0 / 2), CO(-1.0 / 8), CO(1.0 / 16), CO(-5.0 / 128), CO(7.0 / 256), CO(-21.0 / 1024), CO(33.0 / 2048)};
    return series(BY, 8, e);
}

/* What moves by so much a century, t of them (Q24) on. */
static inline int moved(int at, int by, int t) { return at + (int)((s64)by * t >> 24); }

static u32 planet_turn(int body, s64 d, int t)
{
    const Turn *k = &TURNS[body];
    u32 peri = (u32)moved(k->peri, k->peridot, t), m = mean_at(k->l, k->ldot, d) - peri;
    if (k->f) {
        u32 ft = (u32)moved(0, k->f, t);
        m += (u32)(moved(0, moved(0, k->b, t), t) + mulq30(k->c, cosq(ft)) + mulq30(k->s, sinq(ft)));
    }
    int e = moved(k->e, k->edot, t);
    u32 ecc = kepler(m, mulq30(e, (int)(4294967296.0 / 6.283185307179586)), e > CO(0.15) ? 12 : e > CO(0.05) ? 8 : 5);
    /* The true anomaly: tan v/2 = sqrt((1 + e)/(1 - e)) tan E/2. */
    int k1 = root_about_one(e) >> 2, k2 = root_about_one(-e) >> 2;
    u32 half = ecc >> 1;               /* E/2 within a half turn: cos E/2 may be < 0 */
    u32 v = atan2q(mulq30(k1, sinq(half)), mulq30(k2, cosq(half))) << 1;
    /* Laid flat onto the ecliptic (Orrery.projected). */
    u32 node = (u32)moved(k->node, k->nodedot, t), tilt = (u32)moved(k->incl, k->incldot, t), u = v + peri - node;
    return node + atan2q(mulq30(cosq(tilt), sinq(u)) >> 2, cosq(u) >> 2);
}

static s64 sky_turns(double t, u32 *out)
{
    s64 d = (s64)floor(t * 36525.0 * 65536.0);
    int c = (int)(t * 16777216.0);
    for (int b = 0; b < 8; b++) out[b] = planet_turn(b, d, c);
    /* From the equinox of the date back to J2000's, where the planets are. */
    out[OR_MOON] = moon_longitude(d, (float)t) -
                   (u32)moved(0, moved((int)TURN(5029.0966 / 3600), (int)TURN(1.11113 / 3600), c), c);
    return d;
}

double orrery_longitude(int body, double t)
{
    u32 a[OR_BODIES];
    sky_turns(t, a);
    return degrees(a[body]);
}

void orrery_sky(long long utc, OrrerySky *s)
{
    s->day = sky_turns(sun_centuries(utc), s->turn);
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

const u16 ORRERY_INK[OR_BODIES] = {
    HEX(0x9E9689), HEX(0xE8C87A), HEX(0x4E8FD6), HEX(0xC1553A), HEX(0xCBA37A),
    HEX(0xDCC58C), HEX(0x8FD3D8), HEX(0x4C63C4), HEX(0xCFD3DA),
};
/* Compressed hard, as Android: the order and the grouping, not the sizes. */
static const double SIZE[OR_BODIES] = {0.31, 0.43, 0.44, 0.35, 1.00, 0.94, 0.70, 0.69, 0.34};

static int q8(double v) { return (int)floor(v * 256.0 + 0.5); }

/* The rings, evenly spaced from a fifth of the disc to 0.88 of it; the
 * planets' radii, a pixel at the least; all Q8. */
#define RING_Q8(b) ((int)(R * (0.20 + 0.68 * (b) / 7.0) * 256))
const int ORRERY_RING[8] = {RING_Q8(0), RING_Q8(1), RING_Q8(2), RING_Q8(3),
                            RING_Q8(4), RING_Q8(5), RING_Q8(6), RING_Q8(7)};
#define RINGQ ORRERY_RING
#define DOT_Q8(b) ((int)((R * 0.052 * SIZE[b] < 1.1 ? 1.1 : R * 0.052 * SIZE[b]) * 256))
#define MOON_RING_Q8 ORRERY_MOON_RING
int orrery_dot(int b) { return DOT_Q8(b); }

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

static const Rect ALL = {0, 0, SCR_W, SCR_H};

static void ring(u16 *fb, int b) { ring_put(fb, ALL, CX * 256, CY * 256, RINGQ[b], q8(0.35), RING, 96 - 44 * b / 7); }

/* The sun, in its glow; and lit, in a wider one, as far as there is before
 * the first ring. */
#define SUN_ROOM q8(R * 0.165)
static void sun(u16 *fb, int lit)
{
    if (lit) for (int k = 5; k > 0; k--)
        disc_put(fb, ALL, CX * 256, CY * 256, q8(R * 0.055) + (SUN_ROOM - q8(R * 0.055)) * k / 5, SUN, lit * 44 >> 8);
    for (int k = 3; k > 0; k--)
        disc_put(fb, ALL, CX * 256, CY * 256, q8(R * (0.055 + 0.018 * k)), SUN, 34 + (lit * 40 >> 8));
    disc_put(fb, ALL, CX * 256, CY * 256, q8(R * 0.055), blend(SUN, HEX(0xFFFFFF), lit * 150 >> 8), 256);
}

void orrery_draw_still(u16 *fb)
{
    fill_rect(fb, ALL, PAGE_BG);
    disc_put(fb, ALL, CX * 256, CY * 256, R * 256, SPACE, 256);
    ring_put(fb, ALL, CX * 256, CY * 256, R * 256, q8(0.7), RIM, 256);
    for (int b = 0; b < 8; b++) ring(fb, b);
    sun(fb, 0);
}

/* How far to either side of a ring its light reaches, and how much of it
 * there is, of 31, at so far from the middle of the ring, Q8: a line and a
 * haze round it. */
#define GLOWS q8(2.6)
static int glow(int d)
{
    int line = 230 - d, haze = GLOWS - d;
    line = line <= 0 ? 0 : line * line / 1900;
    return (haze <= 0 ? 0 : haze * 9 / GLOWS) + (line > 22 ? 22 : line);
}

static void trace_put(const u16 *still, const u16 *thin, u32 *list, int *n, int x, int y, int g)
{
    int at = y * SCR_W + x, s = 0;
    /* How much of the ring there is there: it is drawn, and so many ways of
     * it there are. */
    while (s < 32 && thin[s] != still[at]) s++;
    if (*n < ORRERY_TRACE) list[(*n)++] = (u32)at | (u32)g << 16 | (u32)s << 21;
}

void orrery_trace(const u16 *still, u32 *list, u16 ends[LIT_RINGS + 1])
{
    int n = 0;
    u16 thin[33];
    for (int s = 0; s <= 32; s++) thin[s] = blend_spread(SPACE, spread(RING), s);
    ends[0] = 0;
    for (int b = 0; b < LIT_RINGS; b++) {
        /* A quarter of it; the other three are the same from the middle. */
        int out = (RINGQ[b] + GLOWS + 255) >> 8, far = RINGQ[b] + GLOWS, near = RINGQ[b] - GLOWS;
        for (int y = 0; y < out; y++)
            for (int x = out - 1; x >= 0; x--) {
                int dx = x * 256 + 128, dy = y * 256 + 128;
                u32 d2 = (u32)(dx * dx + dy * dy);
                if (d2 >= (u32)(far * far)) continue;
                if (d2 <= (u32)(near * near)) break;
                int d = (int)isqrt(d2) - RINGQ[b], g = glow(d < 0 ? -d : d);
                trace_put(still, thin, list, &n, CX + x, CY + y, g);
                trace_put(still, thin, list, &n, CX - 1 - x, CY + y, g);
                trace_put(still, thin, list, &n, CX + x, CY - 1 - y, g);
                trace_put(still, thin, list, &n, CX - 1 - x, CY - 1 - y, g);
            }
        ends[b + 1] = (u16)n;
    }
}

HOT_IN(PART_PLANETS) static void paint_ring(u16 *still, u16 *fb, const u32 *p, const u32 *end, const u16 *lone, const u16 *thin, const u8 *much, u32 ink)
{
    for (; p < end; p++) {
        u32 e = *p, at = e & 0xFFFF, s = e >> 21;
        u16 c = s ? blend_spread(thin[s], ink, much[e >> 16 & 31]) : lone[e >> 16 & 31];
        still[at] = c;
        fb[at] = c;
    }
}

void orrery_light(u16 *still, u16 *fb, const u32 *list, const u16 *ends, int b, int lit)
{
    u16 lone[32], thin[33];
    u8 much[32];
    u32 ink = spread(ORRERY_INK[b]);
    for (int g = 0; g < 32; g++) {
        much[g] = (u8)((g * lit + 128) >> 8);
        lone[g] = blend_spread(SPACE, ink, much[g]);
    }
    for (int s = 0; s <= 32; s++) thin[s] = blend_spread(SPACE, spread(RING), s);
    NEEDS(PART_PLANETS);
    paint_ring(still, fb, list + ends[b], list + ends[b + 1], lone, thin, much, ink);
}

void orrery_light_sun(u16 *still, int lit)
{
    disc_put(still, ALL, CX * 256, CY * 256, SUN_ROOM + 160, SPACE, 256);
    sun(still, lit);
}

Rect orrery_lit_rect(int b)
{
    int r = ((b == OR_SUN ? SUN_ROOM : RINGQ[b] + GLOWS) >> 8) + 2;
    return (Rect){CX - r, CY - r, CX + r, CY + r};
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
    for (int i = 0; i < ORRERY_LINE; i++) where[OR_MOON + i] = (Rect){0, 0, 0, 0};
    if (s->aligned) {
        int out = 0;
        for (int b = 0; b < 8; b++)
            if ((s->aligned & (1u << b)) && RINGQ[b] * 106 / 100 > out) out = RINGQ[b] * 106 / 100;
        if (out > R * 256 * 98 / 100) out = R * 256 * 98 / 100;
        int x, y;
        point_on(CX * 256, CY * 256, out, s->align_turn, &x, &y);
        draw_stroke(fb, box, CX * 256, CY * 256, x, y, 115, 0, blend(SPACE, LINE, 150));
        x -= CX * 256;
        y -= CY * 256;
        for (int i = 0; i < ORRERY_LINE; i++)
            where[OR_MOON + i] = rect_union(round_it(CX * 256 + x * i / ORRERY_LINE, CY * 256 + y * i / ORRERY_LINE, 128),
                                            round_it(CX * 256 + x * (i + 1) / ORRERY_LINE, CY * 256 + y * (i + 1) / ORRERY_LINE, 128));
    }
    for (int b = 0; b < 8; b++) {
        int x, y;
        point_on(CX * 256, CY * 256, RINGQ[b], s->turn[b], &x, &y);
        if (b == OR_SATURN) {
            x = (x & ~255) + 128;          /* on a pixel's centre, with its ring */
            y = (y & ~255) + 128;
            saturn_ring(fb, x >> 8, y >> 8, ORRERY_INK[b]);
        }
        where[b] = round_it(x, y, b == OR_SATURN ? SAT_W * 128 : b == OR_EARTH ? MOON_RING_Q8 + 256 : DOT_Q8(b));
        disc_put(fb, box, x, y, DOT_Q8(b), ORRERY_INK[b], 256);
        if (b == OR_EARTH) {
            /* The Moon on its own small ring round the Earth. */
            int mx, my;
            ring_put(fb, box, x, y, MOON_RING_Q8, 64, RING, 90);
            point_on(x, y, MOON_RING_Q8, s->turn[OR_MOON], &mx, &my);
            disc_put(fb, box, mx, my, 230, ORRERY_INK[OR_MOON], 256);
        }
    }
}

/* ---- the corners ------------------------------------------------------------ */

/* What a chord is called: "mi menor". */
static void chord_name(char *buf, int which)
{
    static const char *const DO[LANGUAGES][12] = {
        {"do", "do sost.", "re", "mi bemol", "mi", "fa", "fa sost.", "sol", "la bemol", "la", "si bemol", "si"},
        {"C", "C sharp", "D", "E flat", "E", "F", "F sharp", "G", "A flat", "A", "B flat", "B"}};
    int minor, on = song_chord_name(which, &minor);
    *w_str(w_str(buf, DO[lang][on]), minor ? T(" menor", " minor") : T(" mayor", " major")) = 0;
}

int orrery_write(u16 *fb, OrreryDate *was, const OrreryDate *now, Rect *dirty)
{
    static const char *const NAME[LANGUAGES][8] = {
        {"Mercurio", "Venus", "Tierra", "Marte", "Júpiter", "Saturno", "Urano", "Neptuno"},
        {"Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune"}};
    char buf[32], *p;
    int n = 0;
    if (was->day != now->day || was->month != now->month || was->year != now->year) {
        *w_date(buf, now->wday, now->month, now->day) = 0;
        dirty[n++] = around_name(fb, buf, CYAN, PAGE_BG);
        if (was->year != now->year || !was->day) {
            *w_year(buf, now->year) = 0;
            dirty[n++] = around_about(fb, 0, buf, PAGE_BG);
        }
    }
    if (was->offset != now->offset || !was->day) {
        /* How far from today: in days, and past a couple of years in those. */
        long d = now->offset, a = d < 0 ? -d : d;
        p = w_str(buf, d > 0 ? "+" : d < 0 ? "−" : T("hoy", "today"));
        if (d) {
            if (a < 1000) { p = w_num(p, (int)a); p = w_str(p, a == 1 ? T(" día", " day") : T(" días", " days")); }
            else { p = w_num(p, (int)(a * 100 / 36525)); p = w_str(p, T(" años", " years")); }
        }
        *p = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 3, 17, 14, buf, &F_SMALL, INK_2, PAGE_BG);
    }
    if (was->aligned != now->aligned || was->chord != now->chord || was->here != now->here) {
        /* From the bottom up: what they are, and over it which; or what
         * chord it is, or is on its way to. */
        int row = 0, old = 0;
        for (int b = 0; b < 8; b++) old += was->aligned >> b & 1;
        old = was->chord ? 2 : old > 4 ? 5 : old + !!old;
        if (now->chord) {
            chord_name(buf, now->chord - 1);
            dirty[n++] = around_low(fb, row++, buf, now->here ? CYAN : INK, PAGE_BG);
            dirty[n++] = around_low(fb, row++, now->here ? T("los seis a una", "all six in tune") : T("al acorde de", "bound for"), INK_2, PAGE_BG);
        } else if (now->aligned) {
            dirty[n++] = around_low(fb, row++, T("alineados", "in line"), INK_2, PAGE_BG);
            for (int b = 7; b >= 0 && row < 5; b--)
                if (now->aligned >> b & 1) dirty[n++] = around_low(fb, row++, NAME[lang][b], blend(LINE, INK, 70), PAGE_BG);
        }
        for (; row < old; row++) dirty[n++] = around_low(fb, row, "", INK, PAGE_BG);
    }
    *was = *now;
    return n;
}
