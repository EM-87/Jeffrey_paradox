/* sand.c — see sand.h. */
#include "sand.h"
#include "shape.h"

/* ---- the glass ----------------------------------------------------------- */

#define CX (GLASS_X * 256 + GLASS_W * 128)                 /* Q8 */
#define CY (GLASS_Y * 256 + GLASS_H * 128)
#define HALF_H (GLASS_H * 128)
#define BULB (HALF_H * 58 / 100)
#define NECK 400                                           /* a pixel and a half */

/* Half the glass's width at a height, y from the middle: a smoothstep from
 * the neck to the bulb (halfWidthAt). */
static int half_width(int y)
{
    if (y < 0) y = -y;
    int t = y * 256 / HALF_H;                              /* Q8 */
    if (t > 256) t = 256;
    int k = t * t * (768 - 2 * t) >> 16;                   /* t^2 (3 - 2t) */
    return NECK + ((BULB - NECK) * k >> 8);
}

static u32 inside[GLASS_H][3] EWRAM_BSS;                   /* where a grain can be */
static int ready, room;                                    /* cells in a bulb */

static void make_inside(void)
{
    room = 0;
    for (int j = 0; j < GLASS_H; j++) {
        int most = half_width(j * 256 + 128 - HALF_H) - 350;
        for (int i = 0; i < GLASS_W; i++) {
            int x = (i - GLASS_W / 2) * 256;
            if (x < 0) x = -x;
            if (x && x > most) continue;
            inside[j][i >> 5] |= 1u << (i & 31);
            if (j < GLASS_NECK) room++;
        }
    }
    ready = 1;
}

/* ---- filling, turning, counting ------------------------------------------ */

/* A row from the middle outwards, as many as there are left. */
static int fill_row(Sand *s, int j, int left)
{
    int mid = GLASS_W / 2;
    for (int k = 0; k < GLASS_W && left > 0; k++) {
        int i = k & 1 ? mid - (k + 1) / 2 : mid + k / 2;
        u32 bit = 1u << (i & 31);
        if (!(inside[j][i >> 5] & bit)) break;             /* the glass is even either side */
        s->grain[j][i >> 5] |= bit;
        left--;
    }
    return left;
}

void sand_fill(Sand *s, ms_t total, ms_t remaining)
{
    if (!ready) make_inside();
    for (int j = 0; j < GLASS_H; j++) s->grain[j][0] = s->grain[j][1] = s->grain[j][2] = 0;
    if (total < 1000) total = 1000;
    if (remaining < 0) remaining = 0;
    if (remaining > total) remaining = total;
    s->total = room * 82 / 100;
    s->above = (int)(s->total * remaining / total);
    /* The time of a grain, so that every frame is one division of 32 bits. */
    s->shift = 0;
    while (total >> s->shift > 0x7FFFFF) s->shift++;
    s->per = (int)((total >> s->shift) * 256 / s->total);
    if (s->per < 1) s->per = 1;
    int rate = (int)((long long)s->total * 1000 * 256 * 14 / 10 / total);
    s->rate = rate < 24 * 256 ? 24 * 256 : rate > 240 * 256 ? 240 * 256 : rate;
    s->carry = s->loose = 0;
    if (!s->random) s->random = 0x2F6E2B1;
    int left = s->above;
    for (int j = GLASS_NECK - 1; j >= 0 && left > 0; j--) left = fill_row(s, j, left);
    left = s->total - s->above;
    for (int j = GLASS_H - 1; j >= GLASS_NECK && left > 0; j--) left = fill_row(s, j, left);
}

void sand_turn(Sand *s)
{
    for (int k = 0; k < 2; k++) {
        u32 (*g)[3] = k ? s->drawn : s->grain;
        for (int j = 0; j < GLASS_NECK; j++) {
            u32 a[3] = {0, 0, 0}, b[3] = {0, 0, 0};
            u32 *p = g[j], *q = g[GLASS_H - 1 - j];
            for (int i = 0; i < GLASS_W; i++) {
                int o = GLASS_W - 1 - i;
                a[i >> 5] |= (q[o >> 5] >> (o & 31) & 1) << (i & 31);
                b[i >> 5] |= (p[o >> 5] >> (o & 31) & 1) << (i & 31);
            }
            for (int w = 0; w < 3; w++) { p[w] = a[w]; q[w] = b[w]; }
        }
    }
    s->above = sand_count(s, 1);
    s->loose = 1;
}

int sand_count(const Sand *s, int upper)
{
    int n = 0;
    for (int j = upper ? 0 : GLASS_NECK; j < (upper ? GLASS_NECK : GLASS_H); j++)
        for (int w = 0; w < 3; w++)
            for (u32 v = s->grain[j][w]; v; v &= v - 1) n++;
    return n;
}

/* ---- falling --------------------------------------------------------------- */

/* One pass, from the bottom up, so that no grain moves twice: every row's
 * grains straight down where there is room; those that could not, down a
 * slope, five times in six, to one side first and then the other; and
 * those with nowhere down at all, along the row, once in eight. At the
 * neck only as many as the gate lets through. */
HOT_IN(PART_SAND) static int pass(u32 g[GLASS_H][3], u32 in[GLASS_H][3], int gate, u32 *random)
{
    u32 r = *random, moved = 0;
    int through = 0;
    for (int j = GLASS_H - 2; j >= 0; j--) {
        u32 *a = g[j], *b = g[j + 1];
        const u32 *o = in[j + 1], *own = in[j];
        u32 a0 = a[0], a1 = a[1], a2 = a[2];
        if (!(a0 | a1 | a2)) continue;
        u32 f0 = o[0] & ~b[0], f1 = o[1] & ~b[1], f2 = o[2] & ~b[2];     /* room below */
        u32 d0 = a0 & f0, d1 = a1 & f1, d2 = a2 & f2;
        if (j == GLASS_NECK - 1) {
            /* The neck is one grain wide, in the middle word. */
            if (gate <= 0 || !d1) continue;
            gate--;
            through++;
            a[1] = a1 & ~d1;
            b[1] |= d1;
            moved = 1;
            continue;
        }
        a0 &= ~d0; a1 &= ~d1; a2 &= ~d2;
        f0 &= ~d0; f1 &= ~d1; f2 &= ~d2;
        u32 any = d0 | d1 | d2;
        u32 n0 = d0, n1 = d1, n2 = d2;                                   /* what lands below */
        if (a0 | a1 | a2) {
            r ^= r << 13; r ^= r >> 17; r ^= r << 5;
            u32 q = r << 11 | r >> 21, often = r | q | (r >> 7 & (r << 5 | q >> 9));
            int side = r >> 30 & 1;
            for (int k = 0; k < 2; k++, side ^= 1) {
                u32 t0, t1, t2;
                if (side) {                                              /* to the right: a bit up */
                    t0 = a0 << 1; t1 = a1 << 1 | a0 >> 31; t2 = a2 << 1 | a1 >> 31;
                } else {
                    t0 = a0 >> 1 | a1 << 31; t1 = a1 >> 1 | a2 << 31; t2 = a2 >> 1;
                }
                t0 &= f0 & often; t1 &= f1 & often; t2 &= f2 & often;
                f0 &= ~t0; f1 &= ~t1; f2 &= ~t2;
                n0 |= t0; n1 |= t1; n2 |= t2;
                any |= t0 | t1 | t2;
                if (side) { a0 &= ~(t0 >> 1 | t1 << 31); a1 &= ~(t1 >> 1 | t2 << 31); a2 &= ~(t2 >> 1); }
                else { a0 &= ~(t0 << 1); a1 &= ~(t1 << 1 | t0 >> 31); a2 &= ~(t2 << 1 | t1 >> 31); }
            }
            /* Along the flat: neither slope free. */
            u32 seldom = r & q & (r >> 9 | r << 23);
            u32 c0 = a0 & seldom & ~(f0 << 1) & ~(f0 >> 1 | f1 << 31);
            u32 c1 = a1 & seldom & ~(f1 << 1 | f0 >> 31) & ~(f1 >> 1 | f2 << 31);
            u32 c2 = a2 & seldom & ~(f2 << 1 | f1 >> 31) & ~(f2 >> 1);
            if (c0 | c1 | c2) {
                u32 t0, t1, t2;
                if (r >> 29 & 1) {
                    t0 = c0 << 1 & own[0] & ~a0; t1 = (c1 << 1 | c0 >> 31) & own[1] & ~a1;
                    t2 = (c2 << 1 | c1 >> 31) & own[2] & ~a2;
                    a0 = (a0 & ~(t0 >> 1 | t1 << 31)) | t0; a1 = (a1 & ~(t1 >> 1 | t2 << 31)) | t1;
                    a2 = (a2 & ~(t2 >> 1)) | t2;
                } else {
                    t0 = (c0 >> 1 | c1 << 31) & own[0] & ~a0; t1 = (c1 >> 1 | c2 << 31) & own[1] & ~a1;
                    t2 = c2 >> 1 & own[2] & ~a2;
                    a0 = (a0 & ~(t0 << 1)) | t0; a1 = (a1 & ~(t1 << 1 | t0 >> 31)) | t1;
                    a2 = (a2 & ~(t2 << 1 | t1 >> 31)) | t2;
                }
                any |= t0 | t1 | t2;
            }
        }
        if (any) {
            a[0] = a0; a[1] = a1; a[2] = a2;
            b[0] |= n0; b[1] |= n1; b[2] |= n2;
            moved = 1;
        }
    }
    *random = r;
    return through << 1 | (int)moved;
}

#define DROPS 5                                            /* passes a frame, at the most */
#define LANDED 24                                          /* frames, and all of it is */

int sand_fall(Sand *s, ms_t remaining, int frames)
{
    if (remaining < 0) remaining = 0;
    int want = (int)(((u32)(remaining >> s->shift) << 8) / (u32)s->per);
    if (remaining > 0 && want < 1) want = 1;               /* the last one falls at the end */
    s->carry += s->rate * frames / 60;
    int n = s->carry >> 8, moved = 0;
    s->carry &= 255;
    /* What was hanging from the other end comes down, faster and faster,
     * and not at the unhurried pace of the stream. */
    if (s->loose) {
        n += 1 + s->loose / 3;
        if (n > DROPS) n = DROPS;
        s->loose += frames;
        if (s->loose > LANDED) s->loose = 0;
    }
    if (n > 6) n = 6;
    NEEDS(PART_SAND);
    while (n-- > 0) {
        int r = pass(s->grain, inside, s->above - want, &s->random);
        s->above -= r >> 1;
        moved |= r & 1;
    }
    return moved;
}

/* ---- drawing ------------------------------------------------------------- */

/* Sand.SHADES, and which one a place in the glass has: always the same, by
 * a scramble of where it is, and the same as its opposite's, so that the
 * glass turned over has the same speckles. */
static const u16 SHADE[4] = {HEX(0xB08E5C), HEX(0xC9AA76), HEX(0xDBC08E), HEX(0xEAD6AC)};

static inline __attribute__((always_inline)) u16 speckle(int i, int j)
{
    if (j >= GLASS_NECK) { j = GLASS_H - 1 - j; i = GLASS_W - 1 - i; }
    u32 n = (u32)i * 0x9E37u + (u32)j * 0x85EBu;
    n ^= n >> 7;
    n *= 0x2C1Bu;
    n = (n ^ n >> 9) & 127;
    return SHADE[n < 10 ? 0 : n < 45 ? 1 : n < 96 ? 2 : 3];
}

void sand_draw(u16 *fb, const u16 *bare, Sand *s, Mask *dirty)
{
    for (int j = 0; j < GLASS_H; j++) {
        int lo = SCR_W, hi = -1, y = GLASS_Y + j;
        for (int w = 0; w < 3; w++) {
            u32 is = s->grain[j][w], v = is ^ s->drawn[j][w];
            if (!v) continue;
            s->drawn[j][w] = is;
            int at = y * SCR_W + GLASS_X + w * 32;
            u16 *row = fb + at;
            const u16 *none = bare + at;
            int k = 0;
            while (v) {
                if (!(v & 0xFF)) { v >>= 8; is >>= 8; k += 8; continue; }
                if (v & 1) {
                    row[k] = is & 1 ? speckle(w * 32 + k, j) : none[k];
                    int x = GLASS_X + w * 32 + k;
                    if (x < lo) lo = x;
                    if (x > hi) hi = x;
                }
                v >>= 1; is >>= 1; k++;
            }
        }
        if (hi < 0) continue;
        if (lo < dirty->lo[y]) dirty->lo[y] = (short)lo;
        if (hi > dirty->hi[y]) dirty->hi[y] = (short)hi;
        if (y < dirty->y0) dirty->y0 = y;
        if (y >= dirty->y1) dirty->y1 = y + 1;
    }
}

void sand_undrawn(Sand *s)
{
    for (int j = 0; j < GLASS_H; j++) s->drawn[j][0] = s->drawn[j][1] = s->drawn[j][2] = 0;
}

Rect sand_glass_rect(void)
{
    Rect r = {GLASS_X - 9, GLASS_Y - 3, GLASS_X + GLASS_W + 9, GLASS_Y + GLASS_H + 3};
    return r;
}

void sand_draw_glass(u16 *fb, const Theme *t)
{
    Rect screen = {0, 0, SCR_W, SCR_H};
    enum { STEPS = 34 };
    for (int side = -1; side <= 1; side += 2) {
        int px = 0, py = 0;
        for (int k = 0; k <= STEPS; k++) {
            int y = CY - HALF_H + 2 * HALF_H * k / STEPS, x = CX + side * half_width(y - CY);
            if (k) draw_stroke(fb, screen, px, py, x, y, 190, 1, t->rim);
            px = x; py = y;
        }
    }
    /* The two plates it stands between, their edges on the first row of
     * grains and on the last. */
    int cap = BULB * 118 / 100, away = HALF_H + 330;
    draw_stroke(fb, screen, CX - cap, CY - away, CX + cap, CY - away, 330, 1, t->tick);
    draw_stroke(fb, screen, CX - cap, CY + away, CX + cap, CY + away, 330, 1, t->tick);
}
