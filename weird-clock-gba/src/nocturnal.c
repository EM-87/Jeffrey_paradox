/* nocturnal.c — see nocturnal.h. Nocturnal.kt, standing (inHand null).
 *
 * Of a place and a day, once: each star's J2000 direction through the
 * precession matrix, both in Q14, and projected; as the pole is in the
 * middle, all that is left to do with it afterwards is to turn it by the
 * sidereal time. The sky's glow by each pixel's altitude.
 */
#include "nocturnal.h"
#include "sundial.h"
#include "shape.h"
#include "text.h"
#include "sun.h"
#include "startab.h"
#include "turns.h"
#include <math.h>

#define PI 3.14159265358979323846
#define RAD (PI / 180.0)
#define ARCSEC (PI / 648000.0)

#define CX DIAL_X
#define CY DIAL_Y
#define R DIAL_R
#define RW (R * 0.84)                       /* the window: WINDOW */
#define REACH 50.0                          /* degrees from the pole to its edge */
#define TICK 0.055
#define NUMERALS ((0.84 + TICK + 1.0) / 2.0 - 0.002)
#define DAY_HOUR 105                        /* how lit a daytime hour is, of 255 */

#define BRASS  HEX(0xD8B06A)
#define RING   HEX(0x402D17)                /* the brass at 30, 26 and 22 per cent */
#define BLADE  HEX(0x70522A)                /* at 52, 47 and 40 */
#define GROUND HEX(0x0B0907)
#define FIGURE_INK HEX(0xAFC4FF)

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};
#define Q8_(v) ((int)((v) * 256.0 + 0.5))        /* of what is known beforehand */

static int q8(double v) { return (int)floor(v * 256.0 + 0.5); }
static int q14(double v) { return (int)floor(v * 16384.0 + 0.5); }
static inline __attribute__((always_inline)) int clamp256(int v) { return v < 0 ? 0 : v > 256 ? 256 : v; }

double noct_nightness(double alt)
{
    double x = (-2.0 - alt) / 8.0;
    x = x < 0 ? 0 : x > 1 ? 1 : x;
    return x * x * (3.0 - 2.0 * x);
}

/* ---- the time and the sky's turning ------------------------------------- */

double noct_gmst(long long utc)
{
    double du = (double)utc / 86400.0 - 0.5;          /* days of UT1 from J2000.0 */
    double turns = 0.7790572732640 + 0.00273781191135448 * du + (du - floor(du));
    double era = 2.0 * PI * (turns - floor(turns));
    double t = sun_centuries(utc);
    double arcsec = 0.014506 + t * (4612.156534 + t * (1.3915817 + t * (-0.00000044 +
                    t * (-0.000029956 + t * -0.0000000368))));
    double g = era + arcsec * ARCSEC;
    return g - 2.0 * PI * floor(g / (2.0 * PI));
}

/* From J2000 to the equator and equinox of the date (Capitaine, Wallace
 * and Chapront 2003): about z by ζ, about y by θ, about z by z. */
static void precession(double t, double m[9])
{
    double zeta = (2.650545 + t * (2306.083227 + t * (0.2988499 + t * (0.01801828 +
                   t * (-0.000005971 + t * -0.0000003173))))) * ARCSEC;
    double z = (-2.650545 + t * (2306.077181 + t * (1.0927348 + t * (0.01826837 +
                t * (-0.000028596 + t * -0.0000002904))))) * ARCSEC;
    double th = t * (2004.191903 + t * (-0.4294934 + t * (-0.04182264 + t * (-0.000007089 +
                t * -0.0000001274)))) * ARCSEC;
    double a[9] = {cos(zeta), -sin(zeta), 0, sin(zeta), cos(zeta), 0, 0, 0, 1};
    double b[9] = {cos(th), 0, -sin(th), 0, 1, 0, sin(th), 0, cos(th)};
    double c[9] = {cos(z), -sin(z), 0, sin(z), cos(z), 0, 0, 0, 1};
    double ba[9];
    for (int i = 0; i < 3; i++)
        for (int j = 0; j < 3; j++) {
            ba[i * 3 + j] = 0;
            for (int k = 0; k < 3; k++) ba[i * 3 + j] += b[i * 3 + k] * a[k * 3 + j];
        }
    for (int i = 0; i < 3; i++)
        for (int j = 0; j < 3; j++) {
            m[i * 3 + j] = 0;
            for (int k = 0; k < 3; k++) m[i * 3 + j] += c[i * 3 + k] * ba[k * 3 + j];
        }
}

/* The right ascension of the star that the arm goes through, of the date. */
static double pointer(double lat, const double m[9])
{
    int p = lat >= 0 ? NORTH_POINTER : SOUTH_POINTER;
    double v[2];
    for (int i = 0; i < 2; i++)
        v[i] = m[i * 3] * STAR_XYZ[p][0] + m[i * 3 + 1] * STAR_XYZ[p][1] + m[i * 3 + 2] * STAR_XYZ[p][2];
    return atan2(v[1], v[0]);
}

/* From here on, of a turn (turns.h). The sidereal time of the place; and the
 * arm, which is as far from that as the pointer is. */
static u32 in_turns(double a) { return (u32)(long long)floor(a / (2.0 * PI) * 4294967296.0 + 0.5); }
static u32 sidereal(const NightSky *s) { return in_turns(noct_gmst(s->utc) + s->lon * RAD); }
static u32 arm_at(const NightSky *s, u32 lst, u32 ra) { return s->lat >= 0 ? ra - lst : lst - ra; }

double noct_arm(const NightSky *s)
{
    double m[9];
    precession(sun_centuries(s->utc), m);
    return arm_at(s, sidereal(s), in_turns(pointer(s->lat, m))) / 4294967296.0 * 2.0 * PI;
}

/* ---- drawing ------------------------------------------------------------- */

/* The window: the sky by each pixel's altitude, brighter to the horizon
 * by the airmass (skyPixels), and the ground under it. Facing the pole,
 * the altitude of a point of the projection is
 * (2y'·cos φ + (1 − ρ²)·|sin φ|) / (1 + ρ²): the same on both sides, so
 * each row goes from the middle out, and only the dither is not. No
 * division a pixel, and in 32 bits. */
HOT_IN(PART_SUNDIAL) static void window_rows(u16 *fb, int step, int cphi, int sphi)
{
    static const unsigned char BAYER[4][4] = {{0, 4, 1, 5}, {6, 2, 7, 3}, {1, 5, 0, 4}, {7, 3, 6, 2}};
    const int rw2 = (int)(RW * RW * 4.0);             /* in half pixels, squared */
    for (int y = CY - (int)RW - 1; y <= CY + (int)RW + 1; y++) {
        int dy = 2 * y + 1 - 2 * CY, room = rw2 - dy * dy;
        int yq = -dy * step;                           /* Q16, under 0.5 */
        u32 yy = (u32)(yq * yq);
        int up = (2 * yq) * cphi >> 10;
        const unsigned char *bayer = BAYER[y & 3];
        u16 *right = fb + y * SCR_W + CX, *left = right - 1;
        for (int dx = 1, xq = step; dx * dx <= room; dx += 2, xq += 2 * step, right++, left--) {
            int rho2 = (int)(((u32)(xq * xq) + yy) >> 16);
            int num = up + ((65536 - rho2) * sphi >> 10);
            int i = num < 0 ? 64 : num * GLOW_OVER[rho2 >> 6] >> 22;
            const u16 *sky = SKY_GLOW[num >= 0 && i > 63 ? 63 : i];
            *right = sky[bayer[(CX + (dx >> 1)) & 3]];
            *left = sky[bayer[(CX - 1 - (dx >> 1)) & 3]];
        }
    }
}

static void draw_window(u16 *fb, double lat)
{
    double t = tan(REACH / 2.0 * RAD);
    int step = (int)(t / RW * 32768.0);              /* Q16 per half pixel */
    int cphi = (int)(cos(lat * RAD) * 65536.0), sphi = (int)(fabs(sin(lat * RAD)) * 65536.0);
    NEEDS(PART_SUNDIAL);
    window_rows(fb, step, cphi >> 6, sphi >> 6);
}

/* What of the sky is of the place and the day: the stars that there are in
 * the window, each where it is at no sidereal time, Q8 pixels right of the
 * pole and up from it, and how far up it has to be not to be under the
 * ground; which of them the figures' lines go between; and where the
 * pointer is. */
#define MOST_UP 240
#define NONE 255
typedef struct { short x, y, low, star; } Round;
static Round sky[MOST_UP] EWRAM_BSS;
static u8 ends[FIGURE_LINES][2] EWRAM_BSS;
static u16 share[MAGS] EWRAM_BSS;            /* 64 over the square of a halo, Q16 */
static int nsky;
static u32 pointer_ra;

static void work_out(const NightSky *s)
{
    static long long of_utc;
    static double of_lat;
    long long since = s->utc - of_utc;
    if (nsky && s->lat == of_lat && since < 129600 && since > -129600) return;
    of_utc = s->utc;
    of_lat = s->lat;
    double m[9];
    precession(sun_centuries(s->utc), m);
    pointer_ra = in_turns(pointer(s->lat, m));
    int mq[9], side = s->lat >= 0 ? 1 : -1;
    for (int i = 0; i < 9; i++) mq[i] = q14(m[i]);
    int cphi = q14(cos(s->lat * RAD)), sphi = q14(sin(s->lat * RAD));
    if (cphi < 1) cphi = 1;
    int gq = q8(RW / tan(REACH / 2.0 * RAD));
    const int edge = q14(cos((REACH + 1.0) * RAD)), rwq4 = (int)(RW * RW * 256.0);
    for (int m = 0; m < MAGS; m++) share[m] = (u16)((64 << 16) / (STAR_HALO[m] * STAR_HALO[m] >> 8));
    u8 at[STARS];
    nsky = 0;
    for (int i = 0; i < STARS; i++) {
        const short *v = STAR_XYZ[i];
        at[i] = NONE;
        int vz = (mq[6] * v[0] + mq[7] * v[1] + mq[8] * v[2]) >> 14, ahead = side * vz;
        if (ahead < edge || nsky == MOST_UP) continue;
        int k = gq * 16384 / (16384 + ahead);                            /* Q8 pixels a unit */
        int x = side * k * ((mq[3] * v[0] + mq[4] * v[1] + mq[5] * v[2]) >> 14) >> 14;
        int y = k * ((mq[0] * v[0] + mq[1] * v[1] + mq[2] * v[2]) >> 14) >> 14;
        if ((x >> 4) * (x >> 4) + (y >> 4) * (y >> 4) > rwq4) continue;  /* past the window */
        int low = -((vz * sphi >> 14) * k >> 14) * 16384 / cphi;
        sky[nsky] = (Round){(short)x, (short)y, (short)(low < -32000 ? -32000 : low > 32000 ? 32000 : low), (short)i};
        at[i] = (u8)nsky++;
    }
    for (int f = 0; f < FIGURE_LINES; f++)
        for (int e = 0; e < 2; e++) ends[f][e] = at[FIGURE[f][e]];
}

/* Where one of them is, turned; and whether it is over the ground. */
static inline __attribute__((always_inline)) int turned(const Round *p, int c, int s, int *x, int *y)
{
    int up = (p->y * c + p->x * s) >> 14;
    *x = CX * 256 + ((p->x * c - p->y * s) >> 14);
    *y = CY * 256 - up;
    return up >= p->low;
}

/* A star: a soft disc, the Gaussian of starLight, as wide as its
 * magnitude makes it and at least a pixel, the colour of its
 * temperature (tools/gen_stars.py). */
typedef char stars_fit[STAR_DIAL_R == DIAL_R ? 1 : -1];

HOT_IN(PART_SUNDIAL) static void draw_stars(u16 *fb, const Round *p, int n, int c, int s)
{
    /* exp(−u² / 2σ²), σ = 0.352 of the halo */
    static const unsigned char G[64] = {
        255, 239, 224, 210, 197, 185, 173, 162, 152, 142, 133, 125, 117, 110, 103, 96,
        90, 85, 79, 74, 70, 65, 61, 57, 54, 50, 47, 44, 41, 39, 36, 34,
        32, 30, 28, 26, 25, 23, 22, 20, 19, 18, 17, 16, 15, 14, 13, 12,
        11, 10, 10, 9, 8, 8, 7, 7, 6, 6, 5, 5, 5, 4, 4, 4};
    for (; n; n--, p++) {
        int sx, sy;
        if (!turned(p, c, s, &sx, &sy)) continue;
        int m = STAR_MAG[p->star] - MAG_LO;
        m = m < 0 ? 0 : m >= MAGS ? MAGS - 1 : m;
        int alpha = STAR_ALPHA[m];
        u16 rgb = STAR_RGB[p->star];
        int hr = STAR_HALO[m], hr2 = hr * hr >> 8;                /* Q8 */
        int inv = share[m];                                       /* (d/halo)², 0..63 */
        for (int y = (sy - hr) >> 8; y <= (sy + hr) >> 8; y++)
            for (int x = (sx - hr) >> 8; x <= (sx + hr) >> 8; x++) {
                int dx = x * 256 + 128 - sx, dy = y * 256 + 128 - sy;
                int d2 = (dx * dx + dy * dy) >> 8;                /* Q8 */
                if (d2 >= hr2) continue;
                u16 *px = &fb[y * SCR_W + x];
                *px = blend(*px, rgb, G[d2 * inv >> 16] * alpha >> 8);
            }
    }
}

/* A line as fine as a hair, three fifths of a pixel, from one point to another
 * (Q8): a figure's, for which there is no time for more. */
HOT_IN(PART_SUNDIAL) static void hair(u16 *fb, int ax, int ay, int bx, int by, u16 c)
{
    int dx = bx - ax, dy = by - ay, flat = (dx < 0 ? -dx : dx) > (dy < 0 ? -dy : dy);
    if (!flat) { int t = ax; ax = ay; ay = t; t = bx; bx = by; by = t; t = dx; dx = dy; dy = t; }
    if (dx < 0) { ax = bx; ay = by; dx = -dx; dy = -dy; }
    if (dx < 256) return;
    /* The middle of a pixel along it, and where the line is across: the two it is between. */
    int along = flat ? 1 : SCR_W, over = flat ? SCR_W : 1, lean = dy * 256 / dx;
    int at = (ax + 127) >> 8, y = ay + ((at * 256 + 128 - ax) * lean >> 8) - 128;
    u16 *p = fb + at * along;
    for (int n = dx >> 8; n; n--, p += along, y += lean) {
        u16 *q = p + (y >> 8) * over;
        int much = (y & 255) * 154 >> 8;
        q[0] = blend(q[0], c, 154 - much);
        q[over] = blend(q[over], c, much);
    }
}

/* The brass ring round the window, both its edges a line; and its hours,
 * turned for the date: the sun's time now under the arm (ringAngle). In turns
 * of 65536. Those that are night are the brightest, by the sun's altitude at
 * each: by its sine, which between 2 and 10 degrees down is near enough
 * straight. */
static void draw_ring(u16 *fb, const NightSky *s)
{
    const int in = R * 256 * 84 / 100, out = R * 256;
    ring_put(fb, SCREEN, CX * 256, CY * 256, (in + out) / 2, (out - in) / 2, RING, 256);
    ring_put(fb, SCREEN, CX * 256, CY * 256, out, 115, BRASS, 256);
    ring_put(fb, SCREEN, CX * 256, CY * 256, in, 115, BRASS, 256);

    int side = s->lat >= 0 ? 1 : -1;
    u32 noon = arm_at(s, sidereal(s), pointer_ra) + (u32)(side * (long long)((s->solar - 12.0) * (4294967296.0 / 24.0)));
    for (int q = 0; q < 96; q++) {
        u32 a = noon - (u32)(side * (q - 48)) * TURN(3.75);
        int from = Q8_(RW), to = from + (q % 4 == 0 ? Q8_(R * TICK) : q % 2 == 0 ? Q8_(R * 0.035) : Q8_(R * 0.02));
        int x = sinq(a) >> 16, y = -(cosq(a) >> 16);
        draw_stroke(fb, SCREEN, CX * 256 + (from * x >> 14), CY * 256 + (from * y >> 14),
                    CX * 256 + (to * x >> 14), CY * 256 + (to * y >> 14), q % 4 == 0 ? Q8_(0.35) : Q8_(0.25), 0, BRASS);
    }
    double ka = sin(s->lat * RAD) * sin(s->dec * RAD), kb = cos(s->lat * RAD) * cos(s->dec * RAD);
    const double dusk = sin(-2.0 * RAD), dark = sin(-10.0 * RAD);
    for (int hour = 0; hour < 24; hour++) {
        u32 turn = noon - (u32)(side * (hour - 12)) * TURN(15);
        u16 a = (u16)(turn >> 16);
        int x = CX * 256 + (Q8_(R * NUMERALS) * (sinq(turn) >> 16) >> 14), y = CY * 256 - (Q8_(R * NUMERALS) * (cosq(turn) >> 16) >> 14);
        if (hour == 12) {
            draw_stroke(fb, SCREEN, x, y, x, y, Q8_(R * 0.016), 1, blend(RING, BRASS, 150));
            continue;
        }
        double sa = ka + kb * icos((u16)((hour - 12) * 65536 / 24)) / 16384.0, l = (dusk - sa) / (dusk - dark);
        l = l < 0 ? 0 : l > 1 ? 1 : l * l * (3.0 - 2.0 * l);
        /* Turned round the ring, their feet to the pole; and in the lower
         * half of it the other way up, so that none is upside down. */
        const char *n = roman_hour(hour % 12 ? hour % 12 : 12);
        int over = a > 16384 && a < 49152;
        numeral_turned(fb, SCREEN, x, y, n, (u16)(a + (over ? 32768 : 0)), blend(RING, BRASS, (int)(DAY_HOUR + (255 - DAY_HOUR) * l) + 1));
    }
}

void noct_draw_still(u16 *fb, const NightSky *s)
{
    work_out(s);
    draw_window(fb, s->lat);
    /* Which way it faces, under the pole. */
    icon_put(fb, SCREEN, CX, CY, s->lat >= 0 ? ENGRAVED_NORTH : ENGRAVED_SOUTH, &F_ENGRAVED,
             blend(GROUND, BRASS, 170), 256);
    draw_ring(fb, s);
}

/* The arm: a blade beside the line through the pointer, a boss with the sky
 * through its hole, which is the pole, and the line, broken where a bright
 * star is. c and s: the sky's turning. */
enum { BOSS = Q8_(R * 0.058), HOLE = Q8_(R * 0.03), FOOT = BOSS * 3 / 4, GAP = Q8_(R * 0.012), WIDE = Q8_(R * 0.026),
       TO = Q8_(RW), APEX = Q8_(RW + R * (TICK - 0.004)), TIP = Q8_(R * 0.012 + R * 0.026 * 0.45), ROUND = Q8_(1.8), NEAR = Q8_(1.6) };
typedef char arm_reaches[APEX + 256 <= NOCT_FAR * 256 ? 1 : -1];

static void draw_arm(u16 *fb, u32 arm, int side, int c, int s)
{
    int ux = sinq(arm) >> 16, uy = -(cosq(arm) >> 16), nx = -uy * side, ny = ux * side;
#define P(t, o) {CX * 256 + ((ux * (t) + nx * (o)) >> 14), CY * 256 + ((uy * (t) + ny * (o)) >> 14)}
    int inside[2][2] = {P(FOOT, GAP + WIDE / 2), P(TO, (GAP + TIP) / 2)};
    int outline[5][2] = {P(FOOT, GAP), P(TO, GAP), P(APEX, 0), P(TO, TIP), P(FOOT, GAP + WIDE)};
    draw_stroke(fb, SCREEN, inside[0][0], inside[0][1], inside[1][0], inside[1][1], Q8_(0.62), 0, BLADE);
    for (int i = 0; i < 4; i++)
        draw_stroke(fb, SCREEN, outline[i][0], outline[i][1], outline[i + 1][0], outline[i + 1][1], Q8_(0.3), 1, BRASS);
    ring_put(fb, SCREEN, CX * 256, CY * 256, (BOSS + HOLE) / 2, (BOSS - HOLE) / 2, BLADE, 256);
    ring_put(fb, SCREEN, CX * 256, CY * 256, BOSS, 102, BRASS, 256);
    ring_put(fb, SCREEN, CX * 256, CY * 256, HOLE, 102, BRASS, 256);

    int from[16], to[16], gaps = 0;
    for (int i = 0; i < nsky && gaps < 16; i++) {
        int x, y;
        if (STAR_MAG[sky[i].star] > 30 || !turned(&sky[i], c, s, &x, &y)) continue;
        x -= CX * 256;
        y -= CY * 256;
        int along = (x * ux + y * uy) >> 14, across = (x * nx + y * ny) >> 14;
        if (along <= BOSS || along >= APEX || across >= NEAR || across <= -NEAR) continue;
        int g = gaps++;
        while (g > 0 && from[g - 1] > along - ROUND) { from[g] = from[g - 1]; to[g] = to[g - 1]; g--; }
        from[g] = along - ROUND;
        to[g] = along + ROUND;
    }
    u16 line = blend(BLADE, BRASS, 235);
    for (int g = 0, here = BOSS; g <= gaps; g++) {
        int stop = g < gaps ? from[g] : APEX;
        if (stop > here) {
            int a[2] = P(here, 0), b[2] = P(stop, 0);
            draw_stroke(fb, SCREEN, a[0], a[1], b[0], b[1], Q8_(0.3), 0, line);
        }
        if (g < gaps && to[g] > here) here = to[g];
    }
#undef P
}

void noct_draw_moving(u16 *fb, const NightSky *s)
{
    work_out(s);
    int side = s->lat >= 0 ? 1 : -1;
    u32 lst = sidereal(s);
    int cl = cosq(lst) >> 16, sl = side * (sinq(lst) >> 16);
    /* The figures, faint, under the stars. */
    u16 fig = blend(HEX(0x111935), FIGURE_INK, 72);
    NEEDS(PART_SUNDIAL);
    for (int f = 0; f < FIGURE_LINES; f++) {
        int ax, ay, bx, by, a = ends[f][0], b = ends[f][1];
        if (a == NONE || b == NONE || !turned(&sky[a], cl, sl, &ax, &ay) || !turned(&sky[b], cl, sl, &bx, &by)) continue;
        hair(fb, ax, ay, bx, by, fig);
    }
    draw_stars(fb, sky, nsky, cl, sl);
    draw_arm(fb, arm_at(s, lst, pointer_ra), side, cl, sl);
}
