/* nocturnal.c — see nocturnal.h. Nocturnal.kt, standing (inHand null).
 *
 * The geometry in doubles once a minute: the precession and the sidereal
 * time, a dozen sines. The stars and the pixels in integers: each star's
 * J2000 direction in Q14 through the precession matrix in Q14, turned by
 * the sidereal time, and projected; the sky's glow by each pixel's
 * altitude, a division a pixel.
 */
#include "nocturnal.h"
#include "sundial.h"
#include "shape.h"
#include "text.h"
#include "sun.h"
#include "startab.h"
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

static double arm_of(const NightSky *s, const double m[9])
{
    int p = s->lat >= 0 ? NORTH_POINTER : SOUTH_POINTER;
    double v[3];
    for (int i = 0; i < 3; i++)
        v[i] = (m[i * 3] * STAR_XYZ[p][0] + m[i * 3 + 1] * STAR_XYZ[p][1] +
                m[i * 3 + 2] * STAR_XYZ[p][2]) / 16384.0;
    double h = noct_gmst(s->utc) + s->lon * RAD - atan2(v[1], v[0]);
    double a = s->lat >= 0 ? -h : h;
    return a - 2.0 * PI * floor(a / (2.0 * PI));
}

double noct_arm(const NightSky *s)
{
    double m[9];
    precession(sun_centuries(s->utc), m);
    return arm_of(s, m);
}

/* ---- drawing ------------------------------------------------------------- */

/* A convex polygon, Q8 corners, each edge antialiased or, where it is
 * shared with another polygon, a hard half of the pixels (so the two meet
 * without a seam): hard[i] 1 takes d >= 0, 2 takes d > 0. */
HOT static void convex_rows(u16 *fb, const int (*p)[2], int n, const int *hard, const int *nx,
                            const int *ny, Rect box, u16 c, int alpha);

static void fill_convex(u16 *fb, const int (*p)[2], int n, const int *hard, u16 c, int alpha)
{
    int nx[6], ny[6], x0 = 1 << 30, x1 = -(1 << 30), y0 = 1 << 30, y1 = -(1 << 30);
    /* Clockwise on the screen or not: the normals point in either way. */
    long long area = 0;
    for (int i = 0; i < n; i++) {
        const int *a = p[i], *b = p[(i + 1) % n];
        area += (long long)a[0] * b[1] - (long long)b[0] * a[1];
    }
    for (int i = 0; i < n; i++) {
        const int *a = p[i], *b = p[(i + 1) % n];
        double ex = b[0] - a[0], ey = b[1] - a[1], len = hypot(ex, ey);
        double mx = -ey / len, my = ex / len;
        if (area < 0) { mx = -mx; my = -my; }
        nx[i] = q14(mx);
        ny[i] = q14(my);
        if (a[0] < x0) x0 = a[0];
        if (a[0] > x1) x1 = a[0];
        if (a[1] < y0) y0 = a[1];
        if (a[1] > y1) y1 = a[1];
    }
    Rect box = {(x0 >> 8) - 1, (y0 >> 8) - 1, (x1 >> 8) + 2, (y1 >> 8) + 2};
    convex_rows(fb, p, n, hard, nx, ny, box, c, alpha);
}

HOT static void convex_rows(u16 *fb, const int (*p)[2], int n, const int *hard, const int *nx,
                            const int *ny, Rect box, u16 c, int alpha)
{
    for (int y = box.y0; y < box.y1; y++)
        for (int x = box.x0; x < box.x1; x++) {
            int cov = 256;
            for (int i = 0; i < n && cov; i++) {
                int d = ((x * 256 + 128 - p[i][0]) * nx[i] + (y * 256 + 128 - p[i][1]) * ny[i]) >> 14;
                int e = hard[i] == 1 ? (d >= 0 ? 256 : 0) : hard[i] == 2 ? (d > 0 ? 256 : 0)
                                                          : clamp256(d + 128);
                if (e < cov) cov = e;
            }
            if (cov) fb[y * SCR_W + x] = blend(fb[y * SCR_W + x], c, cov * alpha >> 8);
        }
}

static const unsigned char BAYER4[16] = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

static inline __attribute__((always_inline)) u16 dithered(unsigned rgb, int x, int y)
{
    int b = BAYER4[(y & 3) * 4 + (x & 3)] >> 1;      /* 0..7: under one step of 5 bits */
    int r = ((rgb >> 16 & 255) + b) >> 3, g = ((rgb >> 8 & 255) + b) >> 3, bl = ((rgb & 255) + b) >> 3;
    if (r > 31) r = 31;
    if (g > 31) g = 31;
    if (bl > 31) bl = 31;
    return (u16)(r | g << 5 | bl << 10);
}

/* The window: the sky by each pixel's altitude, brighter to the horizon
 * by the airmass (skyPixels), and the ground under it. Facing the pole,
 * the altitude of a point of the projection is
 * (2y'·cos φ + (1 − ρ²)·|sin φ|) / (1 + ρ²). */
HOT static void window_rows(u16 *fb, int step, int cphi, int sphi, const u16 *recip);

static void draw_window(u16 *fb, double lat)
{
    /* 63 / (1 + ρ²), Q22, by ρ² in 64ths of the Q16: no division a pixel. */
    static u16 recip[260];
    for (int i = 0; i < 260; i++) recip[i] = (u16)((63u << 22) / (65536u + (u32)i * 64u + 32u));
    double t = tan(REACH / 2.0 * RAD);
    int step = (int)(t / RW * 32768.0);              /* Q16 per half pixel */
    int cphi = (int)(cos(lat * RAD) * 65536.0), sphi = (int)(fabs(sin(lat * RAD)) * 65536.0);
    window_rows(fb, step, cphi, sphi, recip);
}

HOT static void window_rows(u16 *fb, int step, int cphi, int sphi, const u16 *recip)
{
    int rw2 = (int)(RW * RW * 4.0);                   /* in half pixels, squared */
    for (int y = CY - (int)RW - 1; y <= CY + (int)RW + 1; y++) {
        int dy = 2 * y + 1 - 2 * CY;
        for (int x = CX - (int)RW - 1; x <= CX + (int)RW + 1; x++) {
            int dx = 2 * x + 1 - 2 * CX;
            if (dx * dx + dy * dy > rw2) continue;
            /* In 32 bits: a 64-bit division a pixel would be half a
             * second of the console's every minute. */
            int xq = dx * step, yq = -dy * step;           /* Q16, under 0.5 */
            int rho2 = (int)(((u32)(xq * xq) + (u32)(yq * yq)) >> 16);
            int num = ((2 * yq) * (cphi >> 6) >> 10) + ((65536 - rho2) * (sphi >> 6) >> 10);
            u16 *px = &fb[y * SCR_W + x];
            if (num < 0) {
                *px = blend(dithered(SKY_GLOW[0], x, y), HEX(0x0B0907), 226);
                continue;
            }
            int i = num * recip[rho2 >> 6] >> 22;
            *px = dithered(SKY_GLOW[i > 63 ? 63 : i], x, y);
        }
    }
}

/* A star: a soft disc, the Gaussian of starLight, as wide as its
 * magnitude makes it and at least a pixel, the colour of its
 * temperature. Its size and how bright, by tenths of magnitude. */
#define MAG_LO (-20)                     /* tenths: Sirius is -1.46 */
#define MAGS 90
static short halo_q8[MAGS], alpha_of[MAGS];

static void star_sizes(void)
{
    if (halo_q8[0]) return;
    for (int m = 0; m < MAGS; m++) {
        double v = (m + MAG_LO) / 10.0;
        double size = RW * 0.0105 * pow(10.0, -0.2 * (v - 1.0));
        if (size < RW * 0.0032) size = RW * 0.0032;
        if (size > RW * 0.016) size = RW * 0.016;
        double halo = size * 2.6;
        if (halo < 1.1) halo = 1.1;      /* at least a pixel: the faintest are under one */
        int alpha = (int)(256.0 * (1.0 - 0.1 * (v - 1.0)));
        alpha_of[m] = (short)(alpha < 140 ? 140 : alpha > 256 ? 256 : alpha);
        halo_q8[m] = (short)q8(halo);
    }
}

HOT static void draw_star(u16 *fb, int sx, int sy, int mag10, u16 rgb)
{
    int m = mag10 - MAG_LO;
    m = m < 0 ? 0 : m >= MAGS ? MAGS - 1 : m;
    int alpha = alpha_of[m];
    int hr = halo_q8[m], hr2 = hr * hr >> 8;                   /* Q8 */
    for (int y = (sy - hr) >> 8; y <= (sy + hr) >> 8; y++)
        for (int x = (sx - hr) >> 8; x <= (sx + hr) >> 8; x++) {
            int dx = x * 256 + 128 - sx, dy = y * 256 + 128 - sy;
            int d2 = (dx * dx + dy * dy) >> 8;                    /* Q8 */
            if (d2 >= hr2) continue;
            int u = d2 * 64 / hr2;                                /* (d/halo)², 0..63 */
            /* exp(−u² / 2σ²), σ = 0.352 of the halo */
            static const unsigned char G[64] = {
                255, 239, 224, 210, 197, 185, 173, 162, 152, 142, 133, 125, 117, 110, 103, 96,
                90, 85, 79, 74, 70, 65, 61, 57, 54, 50, 47, 44, 41, 39, 36, 34,
                32, 30, 28, 26, 25, 23, 22, 20, 19, 18, 17, 16, 15, 14, 13, 12,
                11, 10, 10, 9, 8, 8, 7, 7, 6, 6, 5, 5, 5, 4, 4, 4};
            int a = G[u] * alpha >> 8;
            u16 *px = &fb[y * SCR_W + x];
            *px = blend(*px, rgb, a);
        }
}

/* The brass ring round the window, both its edges a line. In IWRAM, in
 * integers: a double here would be the library's, every pixel. */
#define RWQ8 (R * 256 * 84 / 100)
HOT static void draw_ring(u16 *fb)
{
    const int in = RWQ8, out = R * 256, line = 102;
    const int lo = (RWQ8 - 256) * (RWQ8 - 256) >> 14, hi = (R + 2) * (R + 2) * 4;
    for (int y = CY - R - 1; y <= CY + R + 1; y++) {
        int dy = 2 * y + 1 - 2 * CY;
        for (int x = CX - R - 1; x <= CX + R + 1; x++) {
            int dx = 2 * x + 1 - 2 * CX;
            int d2 = dx * dx + dy * dy;                    /* half pixels, squared */
            if (d2 < lo || d2 > hi) continue;
            int d = (int)isqrt((u32)d2 << 14);              /* Q8 pixels */
            int ring = clamp256(out - d + 128) * clamp256(d - in + 128) >> 8;
            int e1 = clamp256(line - (d > out ? d - out : out - d) + 128);
            int e2 = clamp256(line - (d > in ? d - in : in - d) + 128);
            u16 *px = &fb[y * SCR_W + x];
            *px = blend(blend(blend(*px, RING, ring), BRASS, e1), BRASS, e2);
        }
    }
}

void noct_draw_still(u16 *fb, double lat)
{
    draw_window(fb, lat);
    /* Which way it faces, under the pole. */
    const char *name = lat >= 0 ? "SEPTENTRIO" : "MERIDIES";
    text_turned(fb, SCREEN, CX * 256, q8(CY + RW * 0.885), name, &F_SERIF, 172, 0, blend(GROUND, BRASS, 170), 256);
    draw_ring(fb);
}

void noct_draw(u16 *fb, const NightSky *s)
{
    noct_draw_still(fb, s->lat);
    noct_draw_moving(fb, s);
}

void noct_draw_moving(u16 *fb, const NightSky *s)
{
    int north = s->lat >= 0, side = north ? 1 : -1;
    double t = sun_centuries(s->utc), m[9];
    precession(t, m);
    int mq[9];
    for (int i = 0; i < 9; i++) mq[i] = q14(m[i]);
    double lst = noct_gmst(s->utc) + s->lon * RAD;
    int cl = q14(cos(lst)), sl = q14(sin(lst));
    int cphi = q14(cos(s->lat * RAD)), sphi = q14(sin(s->lat * RAD));
    double glass = RW / tan(REACH / 2.0 * RAD);
    int gq = q8(glass);
    const int edge = q14(cos((REACH + 1.0) * RAD));
    const int rwq4 = (int)(RW * RW * 256.0);

    star_sizes();

    /* Where each star is on the screen, Q8; 0x7FFF off it or underground. */
    static short at_x[STARS], at_y[STARS];
    for (int i = 0; i < STARS; i++) {
        const short *v0 = STAR_XYZ[i];
        int vx = (mq[0] * v0[0] + mq[1] * v0[1] + mq[2] * v0[2]) >> 14;
        int vy = (mq[3] * v0[0] + mq[4] * v0[1] + mq[5] * v0[2]) >> 14;
        int vz = (mq[6] * v0[0] + mq[7] * v0[1] + mq[8] * v0[2]) >> 14;
        int ahead = side * vz;
        at_x[i] = 0x7FFF;
        if (ahead < edge) continue;
        int X = side * ((-sl * vx + cl * vy) >> 14), Y = (cl * vx + sl * vy) >> 14;
        if (((Y * cphi) >> 14) + ((vz * sphi) >> 14) < 0) continue;     /* below the horizon */
        int k = gq * 16384 / (16384 + ahead);                            /* Q8 pixels a unit */
        int x = CX * 256 + (k * X >> 14), y = CY * 256 - (k * Y >> 14);
        int dx = (x >> 4) - CX * 16, dy = (y >> 4) - CY * 16;            /* Q4 */
        if (dx * dx + dy * dy > rwq4) continue;                          /* past the window */
        at_x[i] = (short)(x >> 2);                                        /* Q6, to fit a short */
        at_y[i] = (short)(y >> 2);
    }
    /* The figures, faint, under the stars. */
    u16 fig = blend(HEX(0x111935), FIGURE_INK, 72);
    for (int f = 0; f < FIGURE_LINES; f++) {
        int a = FIGURE[f][0], b = FIGURE[f][1];
        if (at_x[a] == 0x7FFF || at_x[b] == 0x7FFF) continue;
        draw_stroke(fb, SCREEN, at_x[a] << 2, at_y[a] << 2, at_x[b] << 2, at_y[b] << 2, q8(0.3), 1, fig);
    }
    for (int i = 0; i < STARS; i++) {
        if (at_x[i] == 0x7FFF) continue;
        draw_star(fb, at_x[i] << 2, at_y[i] << 2, STAR_MAG[i], STAR_RGB[i]);
    }
    /* The ring of hours, turned for the date: the sun's time now under the
     * arm (ringAngle). */
    double arm = arm_of(s, m);
    /* The ring's angles in turns of 65536, to the table's sines: two
     * hundred of the library's would be a good part of a second. */
    u16 arm16 = (u16)(int)floor(arm / (2.0 * PI) * 65536.0 + 0.5);
    int now16 = (int)floor(s->solar / 24.0 * 65536.0 + 0.5);
    int rwq = q8(RW);
    for (int q = 0; q < 96; q++) {
        u16 a = (u16)(arm16 - side * (q * 65536 / 96 - now16));
        int len = q8(R * (q % 4 == 0 ? TICK : q % 2 == 0 ? 0.035 : 0.02));
        int sa = isin(a), ca = icos(a);
        draw_stroke(fb, SCREEN, CX * 256 + (rwq * sa >> 14), CY * 256 - (rwq * ca >> 14),
                    CX * 256 + ((rwq + len) * sa >> 14), CY * 256 - ((rwq + len) * ca >> 14),
                    q8(q % 4 == 0 ? 0.35 : 0.25), 0, BRASS);
    }
    double mid = R * NUMERALS;
    /* Which hours are night today: the sun's altitude at each, by its
     * sine, which between 2 and 10 degrees down is near enough straight. */
    double ka = sin(s->lat * RAD) * sin(s->dec * RAD), kb = cos(s->lat * RAD) * cos(s->dec * RAD);
    const double dusk = sin(-2.0 * RAD), dark = sin(-10.0 * RAD);
    for (int hour = 0; hour < 24; hour++) {
        u16 a16 = (u16)(arm16 - side * (hour * 65536 / 24 - now16));
        double x = CX + mid * isin(a16) / 16384.0, y = CY - mid * icos(a16) / 16384.0;
        if (hour == 12) {
            draw_stroke(fb, SCREEN, q8(x), q8(y), q8(x), q8(y), q8(R * 0.016), 1, blend(RING, BRASS, 150));
            continue;
        }
        /* Brighter the hours that are night today, where the place is. */
        double sa = ka + kb * icos((u16)((hour - 12) * 65536 / 24)) / 16384.0;
        double lit = (dusk - sa) / (dusk - dark);
        lit = lit < 0 ? 0 : lit > 1 ? 1 : lit * lit * (3.0 - 2.0 * lit);
        int alpha = (int)((DAY_HOUR + (255 - DAY_HOUR) * lit) * 256 / 255);
        /* Turned round the ring, their feet to the pole; and in the lower
         * half of it the other way up, so that none is upside down. */
        const char *n = roman_hour(hour % 12 ? hour % 12 : 12);
        int over = a16 > 16384 && a16 < 49152;
        text_turned(fb, SCREEN, q8(x), q8(y), n, &F_SERIF, 180, (u16)(a16 + (over ? 32768 : 0)),
                    blend(RING, BRASS, alpha), 256);
    }

    /* The arm: a blade beside the line through the pointer, a boss round
     * the hole at the pole, and the line, broken where a bright star is. */
    double ux = sin(arm), uy = -cos(arm), nx = -uy * side, ny = ux * side;
    double boss = R * 0.058, gap = R * 0.012, wide = R * 0.026, hole = R * 0.03;
    double apex = RW + R * (TICK - 0.004), foot = boss * 0.75;
#define P(t, o) {q8(CX + ux * (t) + nx * (o)), q8(CY + uy * (t) + ny * (o))}
    int quad[4][2] = {P(foot, gap), P(RW, gap), P(RW, gap + wide * 0.45), P(foot, gap + wide)};
    int tri[3][2] = {P(RW, gap), P(apex, 0), P(RW, gap + wide * 0.45)};
    int qh[4] = {0, 1, 0, 0}, th[3] = {0, 0, 2};
    fill_convex(fb, quad, 4, qh, BLADE, 256);
    fill_convex(fb, tri, 3, th, BLADE, 256);
    int outline[5][2] = {P(foot, gap), P(RW, gap), P(apex, 0), P(RW, gap + wide * 0.45), P(foot, gap + wide)};
#undef P
    for (int i = 0; i < 5; i++) {
        const int *a = outline[i], *b = outline[(i + 1) % 5];
        draw_stroke(fb, SCREEN, a[0], a[1], b[0], b[1], q8(0.3), 1, BRASS);
    }
    /* The boss, with the sky through its hole. */
    int bq = q8(boss), hq = q8(hole), lw = q8(0.3);
    for (int y = CY - 5; y <= CY + 5; y++)
        for (int x = CX - 5; x <= CX + 5; x++) {
            int dx = x * 256 + 128 - CX * 256, dy = y * 256 + 128 - CY * 256;
            int d = (int)isqrt((u32)(dx * dx + dy * dy));
            int cov = clamp256(bq - d + 128) * clamp256(d - hq + 128) >> 8;
            int e1 = clamp256(lw - (d > bq ? d - bq : bq - d) + 128);
            int e2 = clamp256(lw - (d > hq ? d - hq : hq - d) + 128);
            u16 *px = &fb[y * SCR_W + x];
            *px = blend(blend(blend(*px, BLADE, cov), BRASS, e1), BRASS, e2);
        }
    double from[16], to[16];
    int gaps = 0;
    for (int i = 0; i < STARS && gaps < 16; i++) {
        if (at_x[i] == 0x7FFF || STAR_MAG[i] > 30) continue;
        double dx = at_x[i] / 64.0 - CX, dy = at_y[i] / 64.0 - CY;
        double along = dx * ux + dy * uy, across = fabs(dx * nx + dy * ny);
        if (along <= boss || along >= apex || across >= 1.6) continue;
        int g = gaps++;
        while (g > 0 && from[g - 1] > along - 1.8) { from[g] = from[g - 1]; to[g] = to[g - 1]; g--; }
        from[g] = along - 1.8;
        to[g] = along + 1.8;
    }
    u16 edge_c = blend(BLADE, BRASS, 235);
    double here = boss;
    for (int g = 0; g <= gaps; g++) {
        double stop = g < gaps ? from[g] : apex;
        if (stop > here)
            draw_stroke(fb, SCREEN, q8(CX + ux * here), q8(CY + uy * here), q8(CX + ux * stop),
                        q8(CY + uy * stop), q8(0.3), 0, edge_c);
        if (g < gaps && to[g] > here) here = to[g];
    }
}
