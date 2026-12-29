/* ball.c — see ball.h. */
#include <stdint.h>
#include "ball.h"
#include "turns.h"
#include "earthtab.h"

/* Everything is measured in halves of a pixel, for the middle of the ball is
 * at a corner of four of them: from it, the middle of a pixel is an odd
 * number of those away. And a place on it, in what it is to the right of
 * the middle, up from it and out to you, of its radius, Q22. */
#define ONE (1 << 22)
#define RIM_IN 3                     /* halves of a pixel within it that the line round it is over */
#define RIM_LINE 0x4A5163            /* the line round it: the theme's */

/* A colour with its three channels ten bits apart, so that a dither is
 * added to all of them at once; the maps' with the top bit for water. */
#define TEN(r, g, b) ((u32)(r) | (u32)(g) << 10 | (u32)(b) << 20)

/* Android's twilight: lit down to the sun 0.03 up, in cosine (Q14), and
 * dark from 0.10 down. The tables by its height are from an eighth down, a
 * step a 64th. */
#define DAY 492
#define NIGHT (DAY - 2132)
#define HIGHS 73
static inline int high(int cz) { return cz < -2048 ? 0 : (cz + 2048) >> 8; }

/* How a picture is turned: what every pixel of it is worked out from, at
 * hand on the stack. */
typedef struct {
    int unit, radius;                /* half a pixel, of the radius: Q22; and it in those */
    int near;                        /* and a quarter of one squared, of the radius squared, for BALL_NEAR: Q20 */
    int up_c, up_s;                  /* how far north the middle of it is: cosine and sine, Q14 */
    int on_c, on_s;                  /* and how far east; of how far its map reaches, Q8 */
    int sun[3];                      /* Q14 */
} Turned;

static void turned(Turned *t, const Ball *b, int far)
{
    t->radius = 2 * b->r;
    t->unit = ONE / t->radius;
    t->near = (1 << 28) / (b->r * b->r);
    t->up_c = cosq((u32)b->lat << 16) >> 16;
    t->up_s = sinq((u32)b->lat << 16) >> 16;
    t->on_c = (int)((s64)cosq(b->lon) * (far << 8) >> 30);
    t->on_s = (int)((s64)sinq(b->lon) * (far << 8) >> 30);
    for (int i = 0; i < 3; i++) t->sun[i] = b->sun[i];
}

/* How far from the middle column a row of a disc goes, whole pixels, whose
 * radius is so many halves of one; the row, in halves from its middle. */
static int reach(int y, int radius)
{
    int d = radius * radius - y * y;
    return d <= 0 ? 0 : ((int)isqrt((u32)d) + 1) >> 1;
}

/* ---- standing still ---------------------------------------------------------- */

typedef struct {
    Turned t;
    u32 night[256], day[256];
    u32 light[HIGHS];
    const u8 *npix, *dpix;
    int lean[3], turned;             /* the way a mirror would have to lean, Q14; and what it would give, of 256 */
} Fine;

/* What there is at a place on the map: the ground in the sun, with the sun
 * itself in it if it is sea; the night's; or between the two. near: how it
 * faces you, of 256; lean: how far from the way a mirror would, Q14. */
HOT_NEAR_IN(PART_EARTH) static u32 ground(const Fine *w, int at, int cz, int near, int lean)
{
    if (cz <= NIGHT) return w->night[w->npix[at]];
    u32 c = w->day[w->dpix[at]];
    int hi = high(cz);
    int r = c & 255, g = c >> 10 & 255, b = c >> 20 & 255;
    if (c >> 31 && cz > 0) {
        int far = (16384 - lean) >> 5;
        if (far < 150) {
            int s = EARTH_LEAN[far < 0 ? 0 : far] * w->turned >> 8;
            u32 d = EARTH_DOWN[hi], u = EARTH_UP[near * 3 >> 4];
            int gr = s * (int)(d & 1023) * (int)(u & 1023) >> 14;
            int gg = s * (int)(d >> 10 & 1023) * (int)(u >> 10 & 1023) >> 14;
            int gb = s * (int)(d >> 20) * (int)(u >> 20) >> 14;
            int most = gr > gg ? gr : gg;
            if (gb > most) most = gb;
            if (most > 256) most = 256;
            r += ((gr > 256 ? 256 : gr) * 255 - r * most) >> 8;
            g += ((gg > 256 ? 256 : gg) * 255 - g * most) >> 8;
            b += ((gb > 256 ? 256 : gb) * 255 - b * most) >> 8;
        }
    }
    u32 l = w->light[hi];
    r = r * (int)(l & 1023) >> 8;
    g = g * (int)(l >> 10 & 1023) >> 8;
    b = b * (int)(l >> 20) >> 8;
    if (cz < DAY) {
        int dark = (DAY - cz) * 123 >> 10;             /* 256 over 0.13 in Q14 */
        c = w->night[w->npix[at]];
        r += ((int)(c & 255) - r) * dark >> 8;
        g += ((int)(c >> 10 & 255) - g) * dark >> 8;
        b += ((int)(c >> 20 & 255) - b) * dark >> 8;
    }
    return TEN(r, g, b);
}

/* The air over it, with the sun on it. */
static inline __attribute__((always_inline)) u32 airy(u32 c, int air, int cz)
{
    int hi = high(cz), a = air * EARTH_AIR_LIT[hi] >> 8;
    if (!a) return c;
    u32 s = EARTH_AIR[hi];
    int r = c & 1023, g = c >> 10 & 1023, b = c >> 20;
    r += ((int)(s & 1023) - r) * a >> 8;
    g += ((int)(s >> 10 & 1023) - g) * a >> 8;
    b += ((int)(s >> 20) - b) * a >> 8;
    return TEN(r, g, b);
}

/* The edge: space where the world leaves off, the line round it, the air. */
HOT_NEAR_IN(PART_EARTH) static u32 rim(const Fine *w, int at, int cz, u32 edge, int near, int lean)
{
    int on = (int)(edge >> 16), line = edge >> 8 & 255, r = 5, g = 7, b = 13;
    if (cz > 16384) cz = 16384;                        /* further out than it is round */
    if (on) {
        u32 c = ground(w, at, cz, near, lean);
        r += ((int)(c & 1023) - 5) * on >> 8;
        g += ((int)(c >> 10 & 1023) - 7) * on >> 8;
        b += ((int)(c >> 20 & 1023) - 13) * on >> 8;
    }
    r += ((RIM_LINE >> 16) - r) * line >> 8;
    g += ((RIM_LINE >> 8 & 255) - g) * line >> 8;
    b += ((RIM_LINE & 255) - b) * line >> 8;
    return airy(TEN(r, g, b), edge & 255, cz);
}

/* Some of a row, pixel by pixel, from so many halves of one from the middle:
 * each is a place on the ball, which is a place on the map, and has the sun
 * so high. Those within `whole` halves are all of the world. Worked out in
 * eight bits and dithered to the screen's five, or the evening would be in
 * stripes. */
HOT_IN(PART_EARTH) static void fine_row(u16 *to, const Fine *w, int x, int n, int y, int whole)
{
    static const u32 BAYER[4] = {0x05010400, 0x03070206, 0x04000501, 0x02060307};      /* a byte a column */
    const Turned *t = &w->t;
    int unit = t->unit, up = y * unit >> 8, along = -up * t->up_s >> 6, axis = up * t->up_c >> 6;
    int cz0 = up * t->sun[1], lean0 = up * w->lean[1];
    int far = (x * x + y * y) >> 2, edge_from = whole * whole >> 2;
    const int radius = t->radius;
    u32 dither = BAYER[y >> 1 & 3];
    dither = x >> 1 & 3 ? dither >> 8 * (x >> 1 & 3) | dither << (32 - 8 * (x >> 1 & 3)) : dither;
    for (; n; n--, to++, far += x + 1, x += 2) {
        int near = far * t->near >> 18;
        near = near < 1024 ? BALL_NEAR[near] : 0;
        int across = x * unit >> 8;                                      /* Q14 */
        int q = (along + near * t->up_c) >> 8, p = (axis + near * t->up_s) >> 14;
        int cz = (cz0 + across * t->sun[0] + near * t->sun[2] * 64) >> 14;
        int lean = (lean0 + across * w->lean[0] + near * w->lean[2] * 64) >> 14;
        int k = BALL_SQUEEZE[p < 0 ? -p : p];
        q = q * k >> 15;
        across = across * k >> 15;
        int u = (q * t->on_c - across * t->on_s) >> 22, v = (q * t->on_s + across * t->on_c) >> 22;
        int at = (v + BALL_HALF / 2) * (2 * BALL_HALF) + u + BALL_HALF / 2 + (p < 0 ? BALL_HALF : 0);
        u32 c;
        if (far < edge_from) {
            if (cz <= NIGHT) c = w->night[w->npix[at]];
            else {
                c = w->day[w->dpix[at]];
                if (cz < DAY || (c >> 31 && lean > 16384 - 150 * 32)) c = ground(w, at, cz, near, lean);
                else {
                    u32 kept = w->light[high(cz)];
                    c = TEN((c & 255) * (kept & 1023) >> 8, (c >> 10 & 255) * (kept >> 10 & 1023) >> 8,
                            (c >> 20 & 255) * (kept >> 20) >> 8);
                }
                int veil = EARTH_VEIL[near];
                if (veil > 2) c = airy(c, veil, cz);
            }
        } else {
            /* How far out it is, 16ths of a pixel: near the edge, half of
             * how much further its square is, over the radius. */
            int out = ((far * t->near >> 12) - 65536) * radius >> 14;
            out += EARTH_RIM_FROM;
            if (out < 0) out = 0;
            c = rim(w, at, cz, out < (int)(sizeof EARTH_RIM / sizeof *EARTH_RIM) ? EARTH_RIM[out] : 0, near, lean);
        }
        u32 d = dither & 255;
        dither = dither >> 8 | dither << 24;
        c += d | d << 10 | d << 20;
        /* Over 255: all that there is of it. */
        u32 over = c & 0x10040100;
        if (over) c |= over - (over >> 5);
        *to = (u16)((c >> 3 & 0x001F) | (c >> 8 & 0x03E0) | (c >> 13 & 0x7C00));
    }
}

/* ---- on the move -------------------------------------------------------------------
 *
 * What the ground is under so much light is looked up: a row of 256 colours
 * for each of BALL_LIGHTS lights, and one of the night; and all of them
 * again with the air over them, so much of it, BALL_VEILS times. Between two
 * lights, or the last of them and the night, a pixel has the one and the
 * next the other: by four phases, two by two. */

/* The lights there are, by how high the sun is, in 64ths from an eighth
 * down: closer together where they change the most. */
static const u8 LIT[BALL_LIGHTS] = {3, 5, 7, 8, 9, 10, 11, 12, 14, 16, 18, 21, 24, 27, 31, 35, 39, 43, 48, 53, 58, 63, 68, 72};
/* And how much air, of 256. */
static const u8 VEIL[BALL_VEILS] = {0, 14, 36, 72};
#define ROW 256
#define VEILED ((BALL_LIGHTS + 1) * ROW)         /* from one's rows to the next's */
#define NIGHTS (BALL_LIGHTS * ROW)

/* Sixteen halfwords' worth of them at a time, of one light: each channel's
 * light in 5 bits, rounded. */
HOT_NEAR_IN(PART_EARTH) static void dye_row(u16 *to, const u8 *of, u32 kept, u32 air, int veil)
{
    int kr = (int)(kept & 1023) * (256 - veil) >> 8, kg = (int)(kept >> 10 & 1023) * (256 - veil) >> 8;
    int kb = (int)(kept >> 20) * (256 - veil) >> 8;
    int ar = (int)(air & 1023) * veil + 1024, ag = (int)(air >> 10 & 1023) * veil + 1024, ab = (int)(air >> 20) * veil + 1024;
    const u8 *end = of + 1024;
    for (; of < end; of += 4) {
        u32 c = *(const u32 *)(const void *)of;
        u32 r = (c & 255) * kr + ar, g = (c >> 8 & 255) * kg + ag, b = (c >> 16 & 255) * kb + ab;
        r = r > 65535 ? 31 : r >> 11;
        g = g > 65535 ? 31 : g >> 11;
        b = b > 65535 ? 31 : b >> 11;
        *to++ = (u16)(r | g << 5 | b << 10);
    }
}

typedef struct { int near, high, at[2]; } Place2;      /* and where those are, to the right and to the left */

/* What a row is worked out from: gba/ballspin.s has it in this order. */
typedef struct {
    u32 far, dfar;                   /* how far out, squared, of 2^32, and what the next is further, */
    int across;                      /* the pixels along the map's two ways, a half each, of its pixels, Q8, */
    Place2 *to;
    int c0, c1, s0, s1;              /* the middle of the row along them, and what it is more for being nearer, Q15, */
    int axis, up_s;                  /* along the axis, */
    int high, sun;                   /* and towards the sun, the same; */
    u32 more;                        /* what each of the first two and the third is more than the last. */
    int dacross;
    const u8 *near;                  /* The tables: BALL_NEAR, and after it the squeeze, of 256. */
} SpinRow;
typedef struct {
    const Place2 *from;
    u16 *right, *left;
    int side, dside;                 /* what the sun is higher there than in the middle */
    const BallShade *phase;
    intptr_t both;                   /* that and the next, added */
} SpinSides;

typedef struct {
    Turned t;
    u8 near[1024], squeeze[260];
    BallPhase phase[4];
    Place2 place[BALL_WIDE / 2];
} Spin;

#if defined(__arm__) && !defined(NO_IWRAM)
void ball_where(SpinRow *r);
void ball_colours(SpinSides *s);
/* The same, by the worlds near by. */
void orb_where(SpinRow *r);
void orb_colours(SpinSides *s);
#else
#define orb_where ball_where
#define orb_colours ball_colours
/* Of a row, from the middle out, both ways at once, for what is as far to
 * the right and to the left is as near, as far north, and so squeezed as
 * much: where each is on the map, and how high the sun is over the middle of
 * the two. How many there are is in the last six bits of dfar, less 64; and
 * more has a one there. */
static void ball_where(SpinRow *r)
{
    int *to = &r->to->near, across = r->across;
    do {
        int near = r->near[r->far >> 22];
        r->far += r->dfar;
        r->dfar += r->more;
        int q = r->c0 + near * r->c1, s = r->s0 + near * r->s1, p = r->axis + near * r->up_s, south = p < 0;
        int k = r->near[1024 + ((south ? -p : p) >> 14)], c = across >> 9, d = (int)((u32)across << 16) >> 9;
        across = (int)((u32)across + (u32)r->dacross);
        to[0] = near;
        to[1] = r->high + near * r->sun;
        to[2] = (2 * ((s + c) * k >> 23) + south) * 256 + ((q - d) * k >> 23);
        to[3] = (2 * ((s - c) * k >> 23) + south) * 256 + ((q + d) * k >> 23);
        to += 4;
    } while (r->dfar & 63);
}

/* And what colour each is, by the sun and by the air over it, from one phase
 * of the dither and the next by turns; how many, the same way. */
static void ball_colours(SpinSides *s)
{
    const BallShade *f = s->phase;
    do {
        const Place2 *p = s->from++;
        int veil = *(const u16 *)(const void *)((const u8 *)f - (p->near & ~1));
        for (int way = 0; way < 2; way++) {
            int high = way ? p->high - s->side : p->high + s->side;
            const BallShade *k = f + (high < 0 ? 0 : high >> 16);
            u16 c = *(const u16 *)(const void *)((const u8 *)(k->dye + k->map[p->at[way]]) + veil);
            if (way) *--s->left = c; else *s->right++ = c;
        }
        s->side += s->dside;
        f = (const BallShade *)(s->both - (intptr_t)f);
    } while (s->side & 63);
}
#endif

/* Every other row, which; or two at a time. */
HOT_IN(PART_SPIN) static void spin_rows(BallQuick *q, Spin *w, const Ball *b, const u8 *halves)
{
    const Turned *t = &w->t;
    const int coarse = q->how == BALL_COARSE, unit = t->unit;
    const u32 near = 0xFFFFFFFFu / (u32)(b->r * b->r);
    const int x = unit >> 7, side = (x * t->sun[0] >> 6) & ~63;       /* the middle of the first two, Q14 */
    SpinRow k;
    SpinSides s;
    k.c1 = t->up_c * t->on_c >> 15;
    k.s1 = t->up_c * t->on_s >> 15;
    k.up_s = t->up_s;
    k.sun = t->sun[2];
    k.more = (8 * near & ~63u) | 1;
    k.dacross = (int)(((u32)(x * t->on_c >> 13) << 16) + (u32)(x * t->on_s >> 13));
    k.near = w->near;
    s.dside = 2 * side + 1;
    for (int j = q->how == BALL_ODD, row = 0; j < b->r; j += 2, row++) {
        /* The nearer the middle of the two rows, the wider. */
        int n = halves[j] >> 1;
        if (!n) break;
        for (int below = 0; below < 2; below++) {
            /* From the middle, up and down, halves of a pixel. */
            int y = below ? -(2 * j + 1 + coarse) : 2 * j + 1 + coarse, up = y * unit >> 8, along = -up * t->up_s >> 14;
            k.far = (u32)(y * y + 4) * (near >> 2);
            k.dfar = (8 * near & ~63u) | (u32)(64 - n);
            k.across = (int)(((u32)(x * t->on_c >> 14) << 16) + (u32)(x * t->on_s >> 14));
            k.to = w->place;
            k.c0 = along * t->on_c >> 7;
            k.s0 = along * t->on_s >> 7;
            k.axis = up * t->up_c >> 6;
            k.high = (up * t->sun[1] >> 6) + ONE / 8;
            ball_where(&k);
            int first = (row + below) & 1 ? 3 : 0;
            s.from = w->place;
            s.right = s.left = q->px[below ? BALL_MOST / 2 + row : BALL_MOST / 2 - 1 - row] + BALL_WIDE / 2;
            s.side = side | (64 - n);
            s.phase = w->phase[first].by;
            s.both = (intptr_t)w->phase[first].by + (intptr_t)w->phase[first ^ 2].by;
            ball_colours(&s);
        }
    }
}

/* So many of them, on both sides of the middle, each two pixels across, and
 * on two rows if there is another; but for those there are not on that. */
HOT_NEAR_IN(PART_SPIN) static void widen(u16 *mid, int next, const u16 *of, int n, int n2)
{
    u32 *to = (u32 *)(void *)(mid - 2 * n);
    const u16 *from = of - n;
    int by = next / 2, more = n - n2, i = 2 * n2;
    for (int k = more; k; k--) { u32 c = *from++; *to++ = c | c << 16; }
    if (i && (n2 & 1)) { u32 c = *from++; c |= c << 16; to[by] = c; *to++ = c; i--; }
    for (; i >= 4; i -= 4, from += 4, to += 4) {
        u32 a = *(const u32 *)(const void *)from, b = *(const u32 *)(const void *)(from + 2);
        u32 c0 = a << 16, c1 = a >> 16, c2 = b << 16, c3 = b >> 16;
        c0 |= c0 >> 16;
        c1 |= c1 << 16;
        c2 |= c2 >> 16;
        c3 |= c3 << 16;
        to[0] = c0; to[1] = c1; to[2] = c2; to[3] = c3;
        if (by) { to[by] = c0; to[by + 1] = c1; to[by + 2] = c2; to[by + 3] = c3; }
    }
    for (; i; i--) { u32 c = *from++; c |= c << 16; to[by] = c; *to++ = c; }
    for (int k = more; k; k--) { u32 c = *from++; *to++ = c | c << 16; }
}

/* From the top down, for the beam not to be met on the way. */
HOT_IN(PART_SPIN) static void show_rows(u16 *fb, const BallQuick *q, const u8 *halves)
{
    const int coarse = q->how == BALL_COARSE, odd = q->how == BALL_ODD;
    u16 *mid = fb + q->cy * SCR_W + q->cx;
    for (int row = (q->r - 1 - odd) >> 1; row >= 0; row--) {
        int j = 2 * row + odd, n = halves[j] >> 1;
        if (n) widen(mid - (j + 1) * SCR_W, coarse ? -SCR_W : 0, q->px[BALL_MOST / 2 - 1 - row] + BALL_WIDE / 2, n, coarse ? halves[j + 1] >> 1 : n);
    }
    for (int row = 0; 2 * row + odd < q->r; row++) {
        int j = 2 * row + odd, n = halves[j] >> 1;
        if (n) widen(mid + j * SCR_W, coarse ? SCR_W : 0, q->px[BALL_MOST / 2 + row] + BALL_WIDE / 2, n, coarse ? halves[j + 1] >> 1 : n);
    }
}

/* The two ends of each row, or of one in so many, from which on: between the
 * last of those and the last of the air. Looked up, by how far out it is and
 * by how high the sun is there. */
HOT_IN(PART_SPIN) static void limb_rows(u16 *fb, const Turned *t, const Ball *b, const u8 *in, const u8 *halves, int which, int of)
{
    const int out = b->r + BALL_AIR, rr = b->r * b->r, k = (4 << 16) / b->r, unit = t->unit >> 8, sx = t->sun[0];
    for (int j = -out + which; j < out; j += of) {
        int y = 2 * j + 1, row = j < 0 ? -1 - j : j, n = halves[row], m = row < b->r ? in[row] & ~1 : 0;
        if (b->cy + j < 0 || b->cy + j >= SCR_H) continue;
        /* Half a pixel, Q14 of the radius; and something of it towards you. */
        int cz0 = (-y * unit * t->sun[1] >> 14) + t->sun[2] / 8 + 2048;
        for (int side = 0; side < 2; side++) {
            int x = side ? 2 * m + 1 : 1 - 2 * n, far = (x * x + y * y) >> 2;
            u16 *to = fb + (b->cy + j) * SCR_W + b->cx + (side ? m : -n);
            for (int i = n - m; i; i--, to++, far += x + 1, x += 2) {
                int at = ((far - rr) * k >> 16) + LIMB_OUTS / 2, high = cz0 + (x * unit * sx >> 14);
                if ((unsigned)at >= LIMB_OUTS) continue;
                high = high < 0 ? 0 : high >> 9;
                *to = EARTH_LIMB[(high < LIMB_HIGHS ? high : LIMB_HIGHS - 1) * LIMB_OUTS + at];
            }
        }
    }
}

HOT_IN(PART_SPIN) static void limb_copy(u16 *to, const u16 *from, const Ball *b, const u8 *in, const u8 *halves, int which, int of)
{
    const int out = b->r + BALL_AIR;
    for (int j = -out + which; j < out; j += of) {
        int row = j < 0 ? -1 - j : j, n = halves[row], m = row < b->r ? in[row] & ~1 : 0;
        if (b->cy + j < 0 || b->cy + j >= SCR_H) continue;
        int at = (b->cy + j) * SCR_W + b->cx;
        for (int i = -n; i < -m; i++) to[at + i] = from[at + i];
        for (int i = m; i < n; i++) to[at + i] = from[at + i];
    }
}

/* What is looked up for each phase of the four. */
static void shades(Dyes *to, const u8 *day_map, const u8 *night_map)
{
    const u8 *day = day_map + 1024 + (BALL_HALF / 2 << 9) + BALL_HALF / 2, *night = night_map + (day - day_map);
    for (int f = 0; f < 4; f++) {
        BallPhase *p = &to->phase[f];
        int more = 2 * f + 1, i = 0;                         /* of 8 */
        for (int h = 0; h <= HIGHS; h++) {
            /* The night there is of it in the twilight, of 256. */
            int dark = (DAY + 2048 - (h * 256 + 128)) * 123 >> 10;
            while (i < BALL_LIGHTS - 2 && h >= LIT[i + 1]) i++;
            int row = i + (h > LIT[i] && (h - LIT[i]) * 8 > more * (LIT[i + 1] - LIT[i]));
            int is_night = dark * 8 > more * 256;
            p->by[h] = is_night ? (BallShade){night, to->of + NIGHTS} : (BallShade){day, to->of + row * ROW};
        }
        /* In bytes, and backwards from the lights. */
        for (int n = 1; n <= 128; n++) {
            int veil = EARTH_VEIL[n < 128 ? 2 * n : 255], v = 0;
            while (v < BALL_VEILS - 1 && (veil - VEIL[v]) * 8 > more * (VEIL[v + 1] - VEIL[v])) v++;
            p->veil[128 - n] = (u16)(v * VEILED * 2);
        }
    }
}

void ball_dye(Dyes *to, const u8 *day, const u8 *night)
{
    u16 *dye = to->of;
    NEEDS(PART_EARTH);
    for (int v = 0; v < BALL_VEILS; v++, dye += VEILED) {
        for (int i = 0; i < BALL_LIGHTS; i++)
            dye_row(dye + i * ROW, day, EARTH_LIGHT[LIT[i]], EARTH_AIR[LIT[i]], VEIL[v] * EARTH_AIR_LIT[LIT[i]] >> 8);
        dye_row(dye + NIGHTS, night, TEN(256, 256, 256), 0, 0);
    }
    shades(to, day, night);
}

/* ---- where it is ----------------------------------------------------------------- */

void ball_at(const Ball *b, u32 lon, int lat, int at[3])
{
    int s = sinq((u32)lat << 16) >> 16, c = cosq((u32)lat << 16) >> 16;
    int us = sinq((u32)b->lat << 16) >> 16, uc = cosq((u32)b->lat << 16) >> 16;
    int on = c * (cosq(lon - b->lon) >> 16) >> 14;
    at[0] = c * (sinq(lon - b->lon) >> 16) >> 14;
    at[1] = (s * uc - on * us) >> 14;
    at[2] = (s * us + on * uc) >> 14;
}

void ball_sun(Ball *b, u32 lon, int lat) { ball_at(b, lon, lat, b->sun); }

/* What a still picture, or an edge, is worked out with. */
static void fine(Fine *w, const Ball *b)
{
    turned(&w->t, b, BALL_REACH);
    for (int i = 0; i < 256; i++) {
        const u8 *d = b->day + 4 * i, *n = b->night + 4 * i;
        w->day[i] = TEN(d[0], d[1], d[2]) | (u32)d[3] << 31;
        w->night[i] = TEN(n[0], n[1], n[2]);
    }
    for (int i = 0; i < HIGHS; i++) w->light[i] = EARTH_LIGHT[i];
    w->dpix = b->day + 1024;
    w->npix = b->night + 1024;
    /* Half way between the sun and the eye is how a mirror has to lean; and
     * by Fresnel, how much water gives back of a light that comes at it so
     * (SeaGlint.paint, mirrored): by the cosine, of 16. */
    static const u8 GIVES[17] = {255, 215, 181, 153, 130, 111, 95, 82, 72, 63, 57, 52, 49, 47, 45, 45, 44};
    int half = (int)isqrt((u32)(16384 + w->t.sun[2]) << 13);            /* its cosine, Q14 */
    if (half < 1) half = 1;
    w->lean[0] = w->t.sun[0] * 8192 / half;
    w->lean[1] = w->t.sun[1] * 8192 / half;
    w->lean[2] = half;
    int k = half >> 10;
    w->turned = k > 15 ? GIVES[16] : GIVES[k] + ((GIVES[k + 1] - GIVES[k]) * (half & 1023) >> 10);
}

/* Both take some thousands of bytes of the stack, and not while anything
 * else is there: hence apart. */
__attribute__((noinline)) void ball_draw(u16 *fb, const Ball *b, int from, int to)
{
    Fine w;
    int r = b->r, out = r + BALL_AIR;
    fine(&w, b);
    NEEDS(PART_EARTH);
    if (to > 2 * out) to = 2 * out;
    for (int j = from - out; j < to - out; j++) {
        int y = -(2 * j + 1), n = reach(y, 2 * out);
        if (b->cy + j < 0 || b->cy + j >= SCR_H || !n) continue;
        fine_row(fb + (b->cy + j) * SCR_W + b->cx - n, &w, 1 - 2 * n, 2 * n, y, 2 * r - RIM_IN);
    }
}

/* How far each row of a disc goes, from its middle one on: of the last two
 * there were, the world and it with its air. */
static const u8 *halves_of(int radius)
{
    static u8 half[2][80];
    static short of[2];
    static u8 last;
    if (of[last] == radius) return half[last];
    last ^= 1;
    if (of[last] == radius) return half[last];
    of[last] = (short)radius;
    for (int j = 0; j < 80; j++) half[last][j] = (u8)reach(2 * j + 1, radius);
    return half[last];
}

__attribute__((noinline)) static void spun(BallQuick *q, const Ball *b)
{
    Spin w;
    turned(&w.t, b, BALL_REACH);
    for (int i = 0; i < 1024 / 4; i++) ((u32 *)(void *)w.near)[i] = ((const u32 *)(const void *)BALL_NEAR)[i];
    for (int i = 0; i < 260; i++) w.squeeze[i] = BALL_SQUEEZED[i];
    for (int i = 0; i < 4; i++) w.phase[i] = b->dyes->phase[i];
    spin_rows(q, &w, b, halves_of(2 * b->r - RIM_IN));
}

void ball_spin(BallQuick *q, const Ball *b, int how)
{
    q->cx = (short)b->cx;
    q->cy = (short)b->cy;
    q->r = (short)b->r;
    q->how = (short)how;
    NEEDS(PART_SPIN);
    spun(q, b);
}

void ball_show(u16 *fb, const BallQuick *q)
{
    NEEDS(PART_SPIN);
    show_rows(fb, q, halves_of(2 * q->r - RIM_IN));
}

void ball_edge(u16 *fb, const Ball *b, int which, int of)
{
    Turned t;
    turned(&t, b, BALL_REACH);
    const u8 *in = halves_of(2 * b->r - RIM_IN), *out = halves_of(2 * (b->r + BALL_AIR));
    NEEDS(PART_SPIN);
    limb_rows(fb, &t, b, in, out, which, of);
}

void ball_edge_show(u16 *fb, const u16 *from, const Ball *b, int which, int of)
{
    const u8 *in = halves_of(2 * b->r - RIM_IN), *out = halves_of(2 * (b->r + BALL_AIR));
    NEEDS(PART_SPIN);
    limb_copy(fb, from, b, in, out, which, of);
}

void ball_mark(const Ball *b, Mask *m)
{
    const u8 *half = halves_of(2 * (b->r + BALL_AIR));
    int y0 = b->cy - b->r - BALL_AIR, y1 = b->cy + b->r + BALL_AIR;
    if (y0 < 0) y0 = 0;
    if (y1 > SCR_H) y1 = SCR_H;
    for (int y = y0; y < y1; y++) {
        int h = half[y < b->cy ? b->cy - 1 - y : y - b->cy], lo = b->cx - h, hi = b->cx + h - 1;
        if (lo < 0) lo = 0;
        if (hi >= SCR_W) hi = SCR_W - 1;
        if (lo < m->lo[y]) m->lo[y] = (short)lo;
        if (hi > m->hi[y]) m->hi[y] = (short)hi;
    }
    if (y0 < m->y0) m->y0 = y0;
    if (y1 > m->y1) m->y1 = y1;
}

/* ---- a world near by ---------------------------------------------------------------- */

#define ORB_REACH 63               /* of its map, from the pole to the equator (tools/gen_deep.py) */
#define ORB_VEILED (ORB_LIGHTS * ORB_COLOURS)

/* The lights there are, by how high what lights it is, in 64ths from an
 * eighth down: the sun, which is all there from half way up; or itself, by
 * how near to you each place is. */
static const u8 LIT_BY[2][ORB_LIGHTS] = {{0, 3, 6, 9, 12, 15, 18, 21, 25, 29, 33, 39}, {8, 14, 20, 26, 32, 38, 44, 50, 56, 61, 66, 72}};
/* Its edge, of 256. */
static const u8 EDGE[BALL_VEILS] = {0, 28, 76, 150};

static int orb_light(const Orb *w, int high)
{
    if (w->shines) return 128 + 2 * (high - 8);
    /* Smoothly, from 0.14 below to 0.48 above. */
    int x = (high * 4 + 4) * 256 / 159;
    x = x > 256 ? 256 : x;
    x = x * x * (768 - 2 * x) >> 16;
    return w->glow + ((256 - w->glow) * x >> 8);
}

void orb_shades(OrbDyes *to, const Orb *w)
{
    const u8 *lit = LIT_BY[w->shines];
    for (int f = 0; f < 4; f++) {
        BallPhase *p = &to->phase[f];
        int more = 2 * f + 1, i = 0;                         /* of 8 */
        for (int h = 0; h <= HIGHS; h++) {
            while (i < ORB_LIGHTS - 2 && h >= lit[i + 1]) i++;
            int row = i + (h > lit[i] && (h - lit[i]) * 8 > more * (lit[i + 1] - lit[i]));
            p->by[h] = (BallShade){w->map, to->of + row * ORB_COLOURS};
        }
        for (int n = 1; n <= 128; n++) {
            /* The cube of how far from facing you it is. */
            int off = 128 - n, veil = off * off / 64 * off >> 7, v = 0;
            while (v < BALL_VEILS - 1 && (veil - EDGE[v]) * 8 > more * (EDGE[v + 1] - EDGE[v])) v++;
            p->veil[128 - n] = (u16)(v * ORB_VEILED * 2);
        }
    }
}

/* Two colours of eight bits a channel, so much of 256 of the second. */
static inline __attribute__((always_inline)) u32 between(u32 a, u32 b, u32 k)
{
    u32 rb = ((a & 0xFF00FF) * (256 - k) + (b & 0xFF00FF) * k) >> 8 & 0xFF00FF;
    return rb | (((a >> 8 & 255) * (256 - k) + (b >> 8 & 255) * k) & 0xFF00);
}

HOT_IN(PART_ORB) static void orb_dyes(u16 *to, const u8 *of, const Orb *w, const u16 *light)
{
    u32 c[ORB_COLOURS];
    for (int i = 0; i < ORB_COLOURS; i++) {
        u32 a = *(const u32 *)(const void *)(of + 4 * i), b = *(const u32 *)(const void *)(of + 4 * (ORB_COLOURS + i));
        a = between(a, b, (u32)w->turned);
        c[i] = between(a, w->over, (u32)w->covered);
    }
    for (int v = 0; v < BALL_VEILS; v++) {
        u32 edge = (u32)(EDGE[v] * w->rimmed >> 8);
        for (int l = 0; l < ORB_LIGHTS; l++) {
            u32 k = light[l];
            for (int i = 0; i < ORB_COLOURS; i++) {
                u32 a = edge ? between(c[i], w->rim, edge) : c[i];
                u32 rb = (a & 0xFF00FF) * k + 0x04000400, g = (a >> 8 & 255) * k + 0x400;
                rb = rb & 0xFF00FF00;
                *to++ = (u16)((rb >> 11 & 31) | (g >> 11) << 5 | (rb >> 27) << 10);
            }
        }
    }
}

void orb_dye(OrbDyes *to, const Orb *w)
{
    u16 light[ORB_LIGHTS];
    Orb as = *w;
    for (int l = 0; l < ORB_LIGHTS; l++) {
        int k = orb_light(w, LIT_BY[w->shines][l]);
        light[l] = (u16)(k > 248 ? 248 : k);
    }
    /* The map's colours have the red first, and in a word it is the last. */
    as.over = (w->over & 0xFF00) | w->over >> 16 | (w->over & 255) << 16;
    as.rim = (w->rim & 0xFF00) | w->rim >> 16 | (w->rim & 255) << 16;
    NEEDS(PART_ORB);
    orb_dyes(to->of, w->colours, &as, light);
}

typedef struct {
    Turned t;
    u8 near[1024], squeeze[260];
    BallPhase phase[4];
    Place2 place[ORB_MOST + 2];
} Near;

HOT_IN(PART_ORB) static void orb_rows(u16 *mid, int wide, Near *w, int r, const u8 *half, int from, int of)
{
    const Turned *t = &w->t;
    const int unit = t->unit, x = unit >> 7, side = x * t->sun[0];
    /* Half a pixel further than its edge there is still something of it. */
    const u32 near = 0xFFFFFFFFu / (u32)((2 * r + 1) * (2 * r + 1)) << 2;
    SpinRow k;
    SpinSides s;
    k.c1 = t->up_c * t->on_c >> 15;
    k.s1 = t->up_c * t->on_s >> 15;
    k.up_s = t->up_s;
    k.sun = t->sun[2];
    k.more = (2 * near & ~63u) | 1;
    k.dacross = (int)(((u32)(x * t->on_c >> 14) << 16) + (u32)(x * t->on_s >> 14));
    k.near = w->near;
    s.dside = (side >> 6 & ~63) + 1;
    /* From the top down; or from the middle out, above it and below by
     * turns, for each to be wider than the one that is like it. */
    for (int i = from; i < 2 * r; i += of ? of : i & 1 ? 3 : 1) {
        int j = of ? i - r : i & 1 ? -1 - (i >> 1) : i >> 1;
        if (!of && i >> 1 >= r) break;
        int y = -(2 * j + 1), n = half[j < 0 ? -1 - j : j], up = y * unit >> 8, along = -up * t->up_s >> 14;
        k.far = (u32)(y * y + 1) * (near >> 2);
        k.dfar = (2 * near & ~63u) | (u32)(64 - n);
        k.across = (int)(((u32)(x * t->on_c >> 15) << 16) + (u32)(x * t->on_s >> 15));
        k.to = w->place;
        k.c0 = along * t->on_c >> 7;
        k.s0 = along * t->on_s >> 7;
        k.axis = up * t->up_c >> 6;
        k.high = (up * t->sun[1] >> 6) + ONE / 8;
        orb_where(&k);
        int first = j & 1 ? 3 : 0;
        s.from = w->place;
        s.right = s.left = mid + j * wide;
        s.side = (side >> 7 & ~63) | (64 - n);
        s.phase = w->phase[first].by;
        s.both = (intptr_t)w->phase[first].by + (intptr_t)w->phase[first ^ 2].by;
        orb_colours(&s);
        if (!of) {
            const u16 *a = mid + j * wide - n;
            u16 *b = (u16 *)a + (j < 0 ? -wide : wide);
            for (int c = 2 * n; c; c--) *b++ = *a++;
        }
    }
}

__attribute__((noinline)) void orb_draw(u16 *mid, int wide, const Ball *b, const OrbDyes *with, int from, int of)
{
    Near w;
    u8 half[ORB_MOST];
    turned(&w.t, b, ORB_REACH);
    w.t.unit = ONE / (2 * b->r + 1);                       /* it is as large as all that is drawn of it */
    for (int i = 0; i < 1024 / 4; i++) ((u32 *)(void *)w.near)[i] = ((const u32 *)(const void *)BALL_NEAR)[i];
    for (int i = 0; i < 260; i++) w.squeeze[i] = BALL_SQUEEZED[i];
    for (int i = 0; i < 4; i++) w.phase[i] = with->phase[i];
    /* As far as any of a pixel is of it. */
    for (int i = 0; i < b->r; i++) {
        int n = reach(2 * i + 1, 2 * b->r + 1);
        half[i] = (u8)(n > b->r ? b->r : n);
    }
    NEEDS(PART_ORB);
    orb_rows(mid, wide, &w, b->r, half, from, of);
}

typedef struct { u32 w[4]; } Eight;

HOT_IN(PART_ORB) void orb_put(u16 *fb, const u16 *mid, int wide, int radius, int x, int y, int cx, int cy, int r)
{
    const int rr = 4 * radius * radius, k = (32 << 16) / radius, most = 4 * r * r;
    int n = radius, room = r;                                       /* how far this row goes, and the disc's */
    for (int row = 0; row < radius; row++) {
        int yy = (2 * row + 1) * (2 * row + 1);
        /* Out to where there is a half of it left out, and half more. */
        while (n && (2 * n - 1) * (2 * n - 1) + yy > rr + 4 * radius) n--;
        for (int below = 0; below < 2; below++) {
            int j = below ? row : -1 - row, on = y + j, dy = 2 * (on - cy) + 1;
            if (on < 0 || on >= SCR_H || dy * dy >= most) continue;
            while (room < r && (2 * room + 1) * (2 * room + 1) + dy * dy <= most) room++;
            while (room && (2 * room - 1) * (2 * room - 1) + dy * dy > most) room--;
            int lo = x - n, hi = x + n;
            if (lo < cx - room) lo = cx - room;
            if (hi > cx + room) hi = cx + room;
            const u16 *from = mid + j * wide - x;
            u16 *to = fb + on * SCR_W;
            int i = lo;
            for (; i < hi; i++) {
                int d = 2 * (i - x) + 1, all = 128 + ((rr - d * d - yy) * k >> 16);
                if (all >= 252) break;
                to[i] = blend(to[i], from[i], all);
            }
            int end = hi;
            for (; end > i; end--) {
                int d = 2 * (end - x) - 1, all = 128 + ((rr - d * d - yy) * k >> 16);
                if (all >= 252) break;
                to[end - 1] = blend(to[end - 1], from[end - 1], all);
            }
            if (i & 1 && i < end) { to[i] = from[i]; i++; }
            for (; i + 8 <= end; i += 8) *(Eight *)(void *)(to + i) = *(const Eight *)(const void *)(from + i);
            for (; i < end; i++) to[i] = from[i];
        }
    }
}
