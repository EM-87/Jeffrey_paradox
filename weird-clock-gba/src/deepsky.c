/* deepsky.c — see deepsky.h: the sky; and the stories, in deepstory.c. */
#include "deepsky.h"
#include "shape.h"
#include "turns.h"
#include <math.h>

/* tools/gen_deep.py */
extern const u8 deep_first_light[], deep_stars[], deep_grains[];
#define STARS 160
#define ARMS 560
#define BETWEEN 860
#define GRAINS 1100

#define DARK 0x05070D                /* space, */
#define RIM 0x4A5163                 /* the edge of the disc, */
#define ORBIT 0x8A93A8
#define SUN 0xF8C93C
#define WHITE 0xF8F8F8               /* and as light as it gets: there is a dither yet to be added */

#define NOT(a) (ALL_OF - (a))
#define SHARE(a, b) ((a) * (b) >> 12)
#define OF_256(a) ((a) >> 4)

static inline int least(int a, int b) { return a < b ? a : b; }
static inline int most(int a, int b) { return a > b ? a : b; }

/* ---- by how far from the middle ------------------------------------------------------ */

u32 deep_mix(u32 a, u32 b, int k)
{
    u32 rb = ((a & 0xFF00FF) * (u32)(256 - k) + (b & 0xFF00FF) * (u32)k) >> 8 & 0xFF00FF;
    return rb | (((a >> 8 & 255) * (u32)(256 - k) + (b >> 8 & 255) * (u32)k) & 0xFF00);
}

u16 deep_ink(u32 c) { return HEX(c); }
static u32 rgb(u16 c) { return (u32)(c & 31) << 19 | (u32)(c >> 5 & 31) << 11 | (u32)(c >> 10 & 31) << 3; }

/* So many of them, with so much ink, Q16 of 256, and so much more each, and
 * so much more of that. */
HOT_IN(PART_DEEP) static void tone_mix(u32 *t, int n, u32 ink, int a, int by, int more)
{
    u32 rb = ink & 0xFF00FF, g = ink >> 8 & 255;
    for (; n > 0; n--, t++, a += by, by += more) {
        u32 k = (u32)(a >> 16), c = *t;
        if (k > 256) k = a < 0 ? 0 : 256;
        u32 to = ((c & 0xFF00FF) * (256 - k) + rb * k) >> 8 & 0xFF00FF;
        *t = to | (((c >> 8 & 255) * (256 - k) + g * k) & 0xFF00);
    }
}

void tone_slope(u32 *t, int from, int to, u32 ink, int a, int b)
{
    int n = to - from;
    if (n <= 0 || (a <= 0 && b <= 0)) return;
    int at = a * 65536, by = (b - a) * 65536 / n;
    if (from < 0) { at -= by * from; from = 0; }
    NEEDS(PART_DEEP);
    tone_mix(t + from, least(to, TONES) - from, ink, at, by, 0);
}

void tone_soft(u32 *t, int from, int to, u32 ink, int a)
{
    int n = to - from;
    if (n <= 0 || a <= 0) return;
    int more = 2 * (a << 16) / (n * n), at = a << 16, by = -(2 * (a << 16) / n) + more / 2;
    if (from < 0) from = 0;
    NEEDS(PART_DEEP);
    tone_mix(t + from, least(to, TONES) - from, ink, at, by, more);
}

/* How much of a pixel at so far, Q2, is within so far, Q8: of 256. */
static inline int within(int i, int r)
{
    int d = r - i * 64 + 128;
    return d < 0 ? 0 : d > 256 ? 256 : d;
}

void tone_line(u32 *t, int r, int half, u32 ink, int a)
{
    int from = most((r - half - 128) >> 6, 0), to = least(((r + half + 128) >> 6) + 1, TONES - 1);
    if (a <= 0) return;
    for (int i = from; i <= to; i++) t[i] = deep_mix(t[i], ink, (within(i, r + half) - within(i, r - half)) * a >> 8);
}

void tone_disc(u32 *t, int r, u32 ink, int a)
{
    if (a <= 0 || r <= 0) return;
    int all = most((r - 128) >> 6, 0), to = least((r + 128) >> 6, TONES - 1);
    tone_slope(t, 0, least(all, TONES), ink, a, a);
    for (int i = all; i <= to; i++) t[i] = deep_mix(t[i], ink, within(i, r) * a >> 8);
}

/* A ring lit for what its planet was singing (orrery.c, glow), going out. */
static void lit_ring(u32 *t, int r, u32 ink, int lit)
{
    tone_line(t, r, 90, ink, lit * 11 >> 4);
    tone_line(t, r, 420, ink, lit * 3 >> 4);
}

/* The Sun, and its light round it: as the calendar has it, or grown or
 * shrunk, and whatever colour it is by then. */
static void sun(u32 *t, const DeepLook *d, int lit)
{
    int r = ORRERY_SUN * (d->sun_size >> 4) >> 8, a = OF_256(d->sun);
    u32 ink = deep_mix(deep_mix(SUN, 0xF07030, OF_256(d->sun_red) * 3 / 4), 0xE8F0F8, OF_256(d->sun_white));
    if (a <= 0) return;
    int wide = 1150 + r * 3 / 4 + 6 * OF_256(d->sun_white);                 /* Q8 */
    if (lit) tone_soft(t, r >> 6, (r + 1900) >> 6, SUN, lit * 100 >> 8);
    tone_soft(t, (r - 128) >> 6, (r + wide) >> 6, ink, a * 150 >> 8);
    tone_disc(t, r, deep_mix(ink, WHITE, lit * 150 >> 8), a);
}

/* The cloud there was: brighter the nearer the middle, in rings, no two the
 * same. */
static void cloud(u32 *t, int share)
{
    for (int k = 0; k < 72; k++) {
        int x = k * 256 / 72, a = OF_256(share) * (190 - x * 3 / 4) >> 8, grain = deep_motes[k];
        a = a * (256 + grain) >> 8;
        tone_slope(t, k * 4, k * 4 + 4, deep_mix(0xF0B070, 0x5A3626, least(256, x * 3 / 2)), a, a);
    }
}

/* What the Sun lets go of: green within and red at the edge. */
static void veil(u32 *t, const DeepLook *d)
{
    int r = 34 + (d->veil * 238 >> 12), a = OF_256(d->veil_shows);       /* Q2 */
    if (a <= 0) return;
    tone_slope(t, r / 4, r * 13 / 16, 0x4FD8B8, 0, a * 90 >> 8);
    tone_slope(t, r * 13 / 16, r, 0xE05048, a * 90 >> 8, a * 130 >> 8);
    tone_slope(t, r, r * 9 / 8, 0xC03840, a * 130 >> 8, 0);
}

/* The last hole: nothing at all, in a line of light that is bent round it. */
static void hole(u32 *t, const DeepLook *d)
{
    int r = 3300 * (d->hole_size >> 4) >> 8, a = OF_256(d->hole);
    if (a <= 0) return;
    tone_soft(t, r >> 6, (r * 9 / 4) >> 6, 0x8FA8D8, a * 60 >> 8);
    tone_disc(t, r, 0x000000, least(a * 3, 256));
    tone_line(t, r + 60, 150, 0xF0E0C0, a);
}

static void tones(Deep *p)
{
    const DeepLook *d = &p->look;
    const DeepScene *k = p->k;
    u32 *t = p->room->tone;
    for (int i = 0; i < TONES; i++) t[i] = DARK;
    if (d->disc) cloud(t, d->disc);
    for (int b = 0; b < 8; b++) {
        int r = ORRERY_RING[b] * (d->spread >> 4) >> 8, a = SHARE(d->there[b], NOT(d->adrift));
        tone_line(t, r, 90, ORBIT, (96 - 44 * b / 7) * a >> 12);
        if (k->lit[b]) lit_ring(t, r, rgb(ORRERY_INK[b]), k->lit[b]);
    }
    veil(t, d);
    sun(t, d, k->sun_lit);
    hole(t, d);
    if (d->flash) tone_soft(t, 0, TONES, 0xE8F0F8, OF_256(d->flash));
    if (d->begun) {
        /* From the middle on, and then all. */
        int a = OF_256(d->begun);
        tone_slope(t, 0, TONES, WHITE, least(a * 3, 256), a * 3 - 512);
    }
    if (d->fog) tone_slope(t, 0, TONES, WHITE, 256, 256);
    story_tones(p);
}

/* In the screen's five bits a channel, with an eighth of a step more each in
 * one pixel of four, three in the next, and so on. */
HOT_IN(PART_DEEP) static void dither(u16 (*to)[TONES], const u32 *t, int page)
{
    static const u8 MORE[4] = {1, 5, 7, 3};
    for (int f = 0; f < 4; f++) {
        u32 more = MORE[f] * 0x010101u;
        u16 *p = to[f];
        const u32 *from = t;
        for (int n = 4 * DEEP_R + 5; n; n--) {
            u32 c = *from++ + more;
            *p++ = (u16)((c >> 19 & 31) | (c >> 6 & 0x3E0) | (c << 7 & 0x7C00));
        }
        for (int n = TONES - 4 * DEEP_R - 5; n; n--) *p++ = (u16)page;
    }
}

/* All of it: a quarter, and the other three the same from the middle. Not
 * what is within so many pixels of it, if there is to be something there;
 * and so many more of the page's to one side or the other, in pairs. */
typedef struct { int bare, left, right; u16 page; } Round;
HOT_IN(PART_DEEP) static void fill(u16 *mid, const u16 *far, u16 (*dyed)[TONES], const Round *r)
{
    int n = DEEP_EDGE / 2, in = r->bare / 2, bare = r->bare * r->bare;
    u32 pages = r->page | (u32)r->page << 16;
    for (int y = 0; y < DEEP_EDGE; y++, far += DEEP_EDGE) {
        while (n && (2 * n - 1) * (2 * n - 1) + y * y >= DEEP_EDGE * DEEP_EDGE) n--;
        while (in && 4 * in * in + (y + 1) * (y + 1) > bare) in--;
        const u16 *a = dyed[2 * (y & 1)], *b = dyed[2 * (y & 1) + 1];
        u32 *up = (u32 *)(void *)(mid - (y + 1) * SCR_W), *down = (u32 *)(void *)(mid + y * SCR_W);
        const u32 *f = (const u32 *)(const void *)(far + 2 * in);
        for (int i = in; i < n; i++) {
            u32 d = *f++, c0 = a[d & 0xFFFF], c1 = b[d >> 16], right = c0 | c1 << 16, left = c1 | c0 << 16;
            up[i] = right;
            down[i] = right;
            up[-1 - i] = left;
            down[-1 - i] = left;
        }
        for (int i = n; i < n + r->right; i++) up[i] = down[i] = pages;
        for (int i = n; i < n + r->left; i++) up[-1 - i] = down[-1 - i] = pages;
    }
}

/* ---- the light there was before there was any --------------------------------------------- */

HOT_IN(PART_DEEP) static void light_rows(u16 *mid, const u8 *px, const u16 *pal)
{
    int n = 0;
    for (int y = -DEEP_R; y < DEEP_R; y++, px += 2 * DEEP_R) {
        int d = 2 * y + 1;
        while (n < DEEP_R && (2 * n + 1) * (2 * n + 1) + d * d < 4 * DEEP_R * DEEP_R) n++;
        while (n && (2 * n - 1) * (2 * n - 1) + d * d >= 4 * DEEP_R * DEEP_R) n--;
        const u8 *from = px + DEEP_R - n;
        for (u16 *to = mid + y * SCR_W - n, *end = to + 2 * n; to < end; ) *to++ = pal[*from++];
    }
}

/* It is let go, and there is nothing: as hot as it is, and as much of it as
 * there is left. */
static void first_light(const Deep *p)
{
    u16 pal[32];
    int hot = OF_256(p->look.heat), left = OF_256(p->look.fog);
    for (int i = 0; i < 32; i++) {
        const u8 *c = deep_first_light + 4 * i;
        u32 ink = deep_mix((u32)c[0] << 16 | (u32)c[1] << 8 | c[2], WHITE, hot);
        pal[i] = deep_ink(deep_mix(DARK, ink, left));
    }
    NEEDS(PART_DEEP);
    light_rows(p->mid, deep_first_light + 128, pal);
}

/* ---- what there is over it ----------------------------------------------------------------- */

/* One after another, in no order, there are so many of them; but not in
 * front of what is in the middle, so many pixels, squared. */
HOT_IN(PART_DEEP) static void star_field(u16 *mid, const u8 *star, int lit, const u32 *ink, int before)
{
    for (int i = 0; i < STARS; i++, star += 4) {
        int a = (lit - i) * 32, x = ((const s8 *)star)[0], y = ((const s8 *)star)[1];
        if (a <= 0) break;
        if (x * x + y * y < before) continue;
        a = (a > 256 ? 256 : a) * star[2] >> 8;
        u16 *p = mid + y * SCR_W + x;
        *p = blend_spread(*p, ink[star[3] >> 6], a >> 3);
    }
}

static void stars(const Deep *p, int before)
{
    static const u32 WARM[4] = {0xB8C8F0, 0xE0E8F8, 0xF8F0E0, 0xF8D8A8};
    u32 ink[4];
    if (p->look.stars <= 0) return;
    for (int i = 0; i < 4; i++) ink[i] = spread(deep_ink(deep_mix(WARM[i], 0xD05028, OF_256(p->look.redness) * 7 / 8)));
    NEEDS(PART_DEEP);
    star_field(p->mid, deep_stars, SHARE(p->look.stars, STARS + 8), ink, before * before);
}

HOT_IN(PART_DEEP) static void grain_field(u16 *mid, const u8 *g, int n, const short *sine, const int m[4], int round, int x0, int y0, u32 ink, int a)
{
    for (; n; n--, g += 2) {
        int r = g[0], at = (g[1] + round) & 255, c = r * sine[at + 64], s = r * sine[at];          /* Q8 */
        int x = x0 + ((c * m[0] + s * m[1]) >> 18), y = y0 + ((c * m[2] + s * m[3]) >> 18);
        if (x * x + y * y >= (DEEP_R - 1) * (DEEP_R - 1)) continue;
        u16 *p = mid + y * SCR_W + x;
        *p = blend_spread(*p, ink, a >> (n >> 1 & 3));
    }
}

void deep_galaxy(const Deep *d, int x, int y, int size, int deep, int lean, int round, int grains, int a)
{
    short sine[320];
    if (a <= 0) return;
    for (int i = 0; i < 320; i++) sine[i] = (short)(isin((u16)(i << 8)) >> 6);
    int c = icos((u16)(lean << 8)), s = isin((u16)(lean << 8));
    /* Of a radius of 240: Q10 of a pixel for each of it, and its height. */
    int across = size * 4 / 240, m[4] = {across * c >> 14, -(across * deep >> 8) * s >> 14, across * s >> 14, (across * deep >> 8) * c >> 14};
    NEEDS(PART_DEEP);
    int share = a >> 3;
    grain_field(d->mid, deep_grains, least(grains, ARMS), sine, m, round, x, y, spread(deep_ink(0xA8C8F0)), share);
    if (grains > ARMS) grain_field(d->mid, deep_grains + 2 * ARMS, BETWEEN - ARMS, sine, m, round, x, y, spread(deep_ink(0xC8C0D0)), share * 3 / 4);
    grain_field(d->mid, deep_grains + 2 * BETWEEN, (GRAINS - BETWEEN) * grains / GRAINS, sine, m, round, x, y, spread(deep_ink(0xF8D8A0)), share);
}

/* q, Q16, is how far out it is, squared, of where there is none of it left:
 * a dx² + b dx dy + c dy². */
HOT_IN(PART_DEEP) static void glow_rows(u16 *mid, int x, int y, int a, int b, int c, int wide, int high, u32 ink, int much)
{
    const int far = (DEEP_R - 1) * (DEEP_R - 1);
    for (int j = -high; j <= high; j++) {
        int on = y + j;
        if (on * on >= far) continue;
        int q = a * wide * wide - b * wide * j + c * j * j, by = a * (1 - 2 * wide) + b * j;
        u16 *p = mid + on * SCR_W + x - wide;
        for (int i = -wide; i <= wide; i++, p++, q += by, by += 2 * a) {
            if (q >= 65536) continue;
            int at = x + i, k = (65536 - q) >> 8;
            if (at * at + on * on >= far) continue;
            k = (k * k >> 8) * much >> 11;
            if (k) *p = blend_spread(*p, ink, k);
        }
    }
}

void deep_patch(const Deep *d, int x, int y, int tx, int ty, int z, int r, u32 ink, int much)
{
    if (much <= 0 || r <= 0) return;
    if (z < 3000) z = 3000;
    int a = 65536 / (r * r), b = 0, c = a, dx = x - tx, dy = y - ty;
    int far = (int)isqrt((u32)(dx * dx + dy * dy));
    if (z < 16000 && far > 256) {
        /* So much shallower the way it leans. */
        int ux = dx * 256 / far, uy = dy * 256 / far, k = (int)((s64)a * 268435456 / (z * z)) - a;
        b = 2 * (int)((s64)k * ux * uy >> 16);
        c = a + (int)((s64)k * uy * uy >> 16);
        a += (int)((s64)k * ux * ux >> 16);
    }
    NEEDS(PART_DEEP);
    glow_rows(d->mid, (x + 128) >> 8, (y + 128) >> 8, a, b, c, r, r, spread(deep_ink(ink)), least(much, 256));
}

void deep_glow(const Deep *d, int x, int y, int r, u32 ink, int a) { deep_patch(d, x, y, x, y, 16384, r, ink, a); }

static const Rect ALL = {0, 0, SCR_W, SCR_H};

void deep_dot(const Deep *d, int x, int y, int r, u32 ink, int a)
{
    int far = DEEP_R * 256 - 200 - r;
    if (a <= 0 || far < 0 || (x >> 4) * (x >> 4) + (y >> 4) * (y >> 4) > (far >> 4) * (far >> 4)) return;
    disc_put(d->fb, ALL, d->cx + x, DEEP_CY + y, r, deep_ink(ink), least(a, 256));
}

void deep_way(int r, u32 turn, int *x, int *y)
{
    *x = mulq30(r, cosq(turn));
    *y = -mulq30(r, sinq(turn));
}

/* ---- the planets ------------------------------------------------------------------------------ */

/* How many times as fast as the Earth each of them goes round, and the Moon
 * round it: Q16. */
#define GOES(days) ((int)(365.25 / (days) * 65536))
static const int PACE[OR_BODIES] = {GOES(87.969), GOES(224.701), GOES(365.25), GOES(686.98), GOES(4332.59), GOES(10759.2),
                                    GOES(30688.5), GOES(60182), GOES(27.3217)};

static u32 where_is(const DeepScene *k, const DeepLook *d, int body) { return k->turn[body] + (u32)((s64)d->turns * PACE[body]); }

/* What the Earth is painted: it has been of all these. */
static u32 earth_ink(const DeepLook *d)
{
    u32 c = rgb(ORRERY_INK[OR_EARTH]);
    c = deep_mix(c, 0xC09058, OF_256(d->haze) * 5 / 8);
    c = deep_mix(c, 0xF0F0F0, OF_256(d->ice));
    c = deep_mix(c, 0xC8A070, OF_256(d->bare));
    c = deep_mix(c, 0xE8E0D0, OF_256(d->steam) * 3 / 4);
    return deep_mix(c, 0xF07030, OF_256(d->molten));
}

static void planets(const Deep *p)
{
    const DeepLook *d = &p->look;
    for (int b = 0; b < 8; b++) {
        int a = SHARE(d->there[b], NOT(d->adrift));
        if (a <= 0) continue;
        int ring = ORRERY_RING[b] * (d->spread >> 4) >> 8, r = orrery_dot(b), x, y;
        u32 at = where_is(p->k, d, b), ink = b == OR_EARTH ? earth_ink(d) : rgb(ORRERY_INK[b]);
        ink = deep_mix(DARK, ink, OF_256(d->daylight));
        /* It has come from where it was: all that way, if that is further
         * than it is wide. */
        int gone = (int)((s64)p->k->swept * PACE[b] >> 16), far = (int)((s64)gone * ring >> 14);          /* Q8, times π/2 */
        int n = (far < 0 ? -far : far) * 3 / (4 * r);
        n = n > 6 ? 6 : n;
        for (int i = n; i > 0; i--) {
            deep_way(ring, at - (u32)(gone * i / (n + 1)) * 65536u, &x, &y);
            deep_dot(p, x, y, r, ink, OF_256(a) * (n + 1 - i) / (n + 2));
        }
        deep_way(ring, at, &x, &y);
        if (b == OR_SATURN && n < 2) {
            int cx = (p->cx + x) >> 8, cy = (DEEP_CY + y) >> 8, share = OF_256(SHARE(a, d->rings));
            x = cx * 256 + 128 - p->cx;                /* on a pixel's centre, with its ring */
            y = cy * 256 + 128 - DEEP_CY;
            for (int j = -2; j <= 3; j++)
                for (int i = -8; i <= 8; i++) {
                    int c = orrery_saturn_ring(i, j) * share >> 8;
                    u16 *to = p->fb + (cy + j) * SCR_W + cx + i;
                    if (c) *to = blend(*to, deep_ink(ink), c);
                }
        }
        deep_dot(p, x, y, r, ink, OF_256(a));
        if (b == OR_EARTH && d->there[OR_MOON] && n < 3) {
            int mx, my, out = ORRERY_MOON_RING * (d->moon_out >> 4) >> 8, seen = OF_256(SHARE(a, d->there[OR_MOON]));
            ring_put(p->fb, ALL, p->cx + x, DEEP_CY + y, out, 64, deep_ink(ORBIT), 90 * seen >> 8);
            deep_way(out, where_is(p->k, d, OR_MOON), &mx, &my);
            deep_dot(p, x + mx, y + my, 230, rgb(ORRERY_INK[OR_MOON]), seen);
        }
    }
}

/* Where a planet is, from the middle, Q8. */
void deep_planet(const Deep *p, int body, int *x, int *y)
{
    deep_way(ORRERY_RING[body] * (p->look.spread >> 4) >> 8, where_is(p->k, &p->look, body), x, y);
}

/* ---- the road, round it ------------------------------------------------------------------------- */

#define RAIL_R (DEEP_R * 256 * 955 / 1000)
static void rail(const Deep *p)
{
    int seen = OF_256(NOT(p->look.calendar)), x, y;
    /* Against the light there was, they are dark. */
    int light = OF_256(most(p->look.fog, p->look.begun));
    u32 here = deep_mix(0x40D8E8, 0x103840, light), ink = spread(deep_ink(deep_mix(0x9098A8, 0x7A4820, light)));
    if (seen <= 0) return;
    for (int i = 0; i < p->room->rails; i++) {
        u16 *to = p->mid + p->room->rail[i].at;
        *to = blend_spread(*to, ink, p->room->rail[i].share * seen >> 11);
    }
    deep_way(RAIL_R, TURN(90) - deep_angle(p->k->s), &x, &y);
    disc_put(p->fb, ALL, p->cx + x, DEEP_CY + y, 620, deep_ink(here), seen);
}

/* The stops there are, which are always at the same place: a dot each, and
 * the calendar a ring. */
static void rail_made(DeepRoom *room)
{
    room->rails = 0;
    for (int k = DEEP_BEGINNING; k <= DEEP_DARK; k++) {
        int x, y;
        deep_way(RAIL_R, TURN(90) - deep_angle(k * A_STOP), &x, &y);
        for (int j = (y >> 8) - 3; j <= (y >> 8) + 3; j++)
            for (int i = (x >> 8) - 3; i <= (x >> 8) + 3; i++) {
                int dx = i * 256 + 128 - x, dy = j * 256 + 128 - y, d = (int)isqrt((u32)(dx * dx + dy * dy));
                int share = k ? 230 + 128 - d : least(640 + 128 - d, d - 400 + 128);
                share = most(0, least(share, k ? 256 : 240)) * (k ? 170 : 230) >> 8;
                if (share < 8 || room->rails >= RAIL) continue;
                room->rail[room->rails].at = (short)(j * SCR_W + i);
                room->rail[room->rails++].share = (u16)share;
            }
    }
}

/* ---- all of it ------------------------------------------------------------------------------------- */

void deep_room(DeepRoom *room)
{
    room->radius = room->little_radius = 0;
    room->covered = -1;
    room->little_looks = 0;
    room->stop = 0;
    room->was[0] = 0xFFFFFFFF;       /* no colour: it has been painted nothing yet */
    rail_made(room);
}

void deep_picture(u16 *fb, DeepRoom *room, const DeepScene *k)
{
    Deep p = {.fb = fb, .mid = fb + DEEP_Y * SCR_W + k->cx, .cx = k->cx * 256, .room = room, .k = k};
    DeepLook *d = &p.look;
    int moved = k->cx - k->was, strip = ((moved < 0 ? -moved : moved) + 1) / 2 + 1;
    deep_look(d, k->s);
    story_look(&p);
    int bare = 0, flat = d->fog && d->heat < ALL_OF;
    /* The world that is in the middle, whole, is not to be painted under. */
    if (k->near >= ALL_OF && room->radius && room->stop == k->stop) bare = room->radius - 1;
    if (!flat) tones(&p);
    else {
        /* The picture; and round it, the page. */
        for (int i = 0; i < TONES; i++) room->tone[i] = DARK;
        bare = DEEP_R - 1;
    }
    /* The edge, and past it the page. */
    tone_line(room->tone, DEEP_R * 256, 180, RIM, 256);
    u32 page = rgb(PAGE_BG);
    for (int i = 4 * DEEP_R; i < 4 * DEEP_R + 5; i++) room->tone[i] = deep_mix(room->tone[i], page, 256 - within(i, DEEP_R * 256 + 180));
    NEEDS(PART_DEEP);
    /* Along most of the road it is the same as it was. */
    int new = 0;
    for (int i = 0; i < 4 * DEEP_R + 5; i++) if (room->was[i] != room->tone[i]) { room->was[i] = room->tone[i]; new = 1; }
    if (new) dither(room->dyed, room->tone, PAGE_BG);
    fill(p.mid, deep_far, room->dyed, &(Round){bare, moved > 0 ? strip : 0, moved < 0 ? strip : 0, PAGE_BG});
    if (flat) {
        first_light(&p);
        ring_put(fb, ALL, p.cx, DEEP_CY, DEEP_R * 256, 180, deep_ink(RIM), 256);
    }
    int before = d->sun ? (ORRERY_SUN * (d->sun_size >> 4) >> 16) + 2 : 0;
    stars(&p, most(before, most(bare, d->hole ? 14 : 0)));
    if (d->galaxy) {
        /* Ours; and then we go into it. */
        int size = (int)(DEEP_R * 0.66f * 256 * expf((float)d->galaxy_near * (1.9f / 4096)));
        deep_glow(&p, 0, 0, least(size >> 10, 40), 0xF8D8A0, OF_256(d->galaxy) * 5 / 8);
        deep_galaxy(&p, 0, 0, size, 133, 256 - 17, d->turns >> 11, GRAINS, OF_256(d->galaxy));
    }
    if (d->andromeda) {
        deep_patch(&p, -10 * 256, -14 * 256, -29 * 256, 21 * 256, 5200, 52, 0xB8C0E0, OF_256(d->andromeda) / 2);
        deep_galaxy(&p, -10, -14, 50 * 256, 70, 20, d->turns >> 12, ARMS, OF_256(d->andromeda));
    }
    planets(&p);
    story_told(&p);
    rail(&p);
}
