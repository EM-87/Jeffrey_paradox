/* render.c — see render.h. */
#include "shape.h"
#include "text.h"
#include <string.h>
#include <stdint.h>
#include "sintab.h"

/* The Android app's themes (ClockTheme.kt), turned to 15-bit colour, in
 * the order of Theme's fields. */
const Theme THEMES[] = {
    {HEX(0x1B1E28), HEX(0x4A5163), HEX(0xE8E8E8), HEX(0x6B7284), HEX(0xE8E8E8), HEX(0xF5F5F5),
     HEX(0xD8DCE8), HEX(0xFF5252), HEX(0xF5F5F5), HEX(0x00E5FF), HEX(0x43C463), HEX(0x5C8DF6)},
    {HEX(0xF5EFE0), HEX(0x8A7B5C), HEX(0x3A3226), HEX(0xB0A488), HEX(0x3A3226), HEX(0x2A2318),
     HEX(0x4A4030), HEX(0xB03A2E), HEX(0x2A2318), HEX(0x1F6FB2), HEX(0x1B7D42), HEX(0x2A5EA8)},
    {HEX(0x0D0221), HEX(0xFF00E5), HEX(0x00FFC8), HEX(0x4D2B7A), HEX(0x00FFC8), HEX(0xFF00E5),
     HEX(0x00FFC8), HEX(0xFFEB3B), HEX(0xFFFFFF), HEX(0x00B0FF), HEX(0x43C463), HEX(0x5C8DF6)},
    {HEX(0x041204), HEX(0x1F7A1F), HEX(0x33FF33), HEX(0x146114), HEX(0x33FF33), HEX(0x33FF33),
     HEX(0x66FF66), HEX(0xCCFF00), HEX(0x33FF33), HEX(0x00FFAA), HEX(0x43C463), HEX(0x5C8DF6)},
    {HEX(0x2B1B3D), HEX(0xFF8C42), HEX(0xFFD8A8), HEX(0x6E4A7E), HEX(0xFFD8A8), HEX(0xFFEAD0),
     HEX(0xFFC58F), HEX(0xFF5E5B), HEX(0xFFEAD0), HEX(0x7FDBDA), HEX(0x43C463), HEX(0x5C8DF6)},
    {HEX(0xFFFFFF), HEX(0x9AA2B4), HEX(0x1B1E28), HEX(0x8A93A8), HEX(0x1B1E28), HEX(0x10121A),
     HEX(0x2E3444), HEX(0xD32F2F), HEX(0x10121A), HEX(0x00796B), HEX(0x1E8E4A), HEX(0x2E5FD0)},
};
const int THEME_COUNT = sizeof THEMES / sizeof *THEMES;

const Theme *theme_worn(int theme) { return &THEMES[theme == 0 && DAYLIT ? THEME_COUNT - 1 : theme]; }

const Paint PAINTS[2] = {
    {.page = HEX(0x10121A), .digits = 0, .ink = HEX(0xE8E8E8), .ink_2 = HEX(0x8A93A8), .ink_3 = HEX(0x5A6172),
     .accent = HEX(0x00B8D4), .card = HEX(0x1B1E28), .card_line = HEX(0x343A47), .card_up = HEX(0x262B38),
     .pill = HEX(0x1F2430), .cyan = HEX(0x00E5FF), .primary = HEX(0x97CBFF), .on_primary = HEX(0x003353),
     .primary_box = HEX(0x004A76), .on_box = HEX(0xCDE5FF), .quiet_box = HEX(0x41484D), .knob = HEX(0xB9C0CC),
     .red = HEX(0xFF5252), .morning = HEX(0x43C463), .evening = HEX(0x5C8DF6), .amber = HEX(0xFFB74D),
     .gold = HEX(0xF0CB62), .minor = HEX(0x6B7284), .moon_lit = HEX(0xE8E8E8), .moon_dark = HEX(0x4A5163),
     .paper = HEX(0xE6D8A8), .paper_fold = HEX(0xB9A870), .paper_ink = HEX(0x2A2517), .paper_ink_2 = HEX(0x6E6136)},
    {.page = HEX(0xF2F3F7), .digits = HEX(0xDFE3EA), .ink = HEX(0x1B1E28), .ink_2 = HEX(0x5A6172), .ink_3 = HEX(0x868DA0),
     .accent = HEX(0x0097A7), .card = HEX(0xFFFFFF), .card_line = HEX(0xC6CCD8), .card_up = HEX(0xE0EAF6),
     .pill = HEX(0xDFE4EC), .cyan = HEX(0x00796B), .primary = HEX(0x00639B), .on_primary = HEX(0xFFFFFF),
     .primary_box = HEX(0xCDE5FF), .on_box = HEX(0x001D33), .quiet_box = HEX(0xD3D9E2), .knob = HEX(0x71787E),
     .red = HEX(0xD32F2F), .morning = HEX(0x1E8E4A), .evening = HEX(0x2E5FD0), .amber = HEX(0xB26A00),
     .gold = HEX(0x9A6A00), .minor = HEX(0x8A93A8), .moon_lit = HEX(0xFFFFFF), .moon_dark = HEX(0x5A6172),
     .paper = HEX(0xFFF3C4), .paper_fold = HEX(0xE6CF86), .paper_ink = HEX(0x33301F), .paper_ink_2 = HEX(0x85754A)},
};
const Paint *paint = PAINTS;

void paint_take(int daylit) { paint = &PAINTS[!!daylit]; }

/* ---- fixed point ------------------------------------------------------ */

int isin(u16 a) { return SINTAB[a >> 6]; }
int icos(u16 a) { return SINTAB[(u16)(a + 16384) >> 6]; }

/* From a table of 1/sqrt, a step of Newton's, and set right by hand: a
 * quarter of what a bit at a time took, and there is one in every row of
 * every ring. */
HOT u32 isqrt(u32 v)
{
    int s = 0;
    if (v < 4) return v > 0;
    if (v < 1u << 16) { v <<= 16; s = 8; }
    if (v < 1u << 24) { v <<= 8; s += 4; }
    if (v < 1u << 28) { v <<= 4; s += 2; }
    if (v < 1u << 30) { v <<= 2; s += 1; }
    u32 y = RSQRT[(v >> 24) - 64], x = (v >> 16) * y >> 8;
    if (x > 65535) x = 65535;
    x += (u32)(((int)(v - x * x) >> 4) * (int)y >> 21);
    if (x > 65535) x = 65535;
    while (x * x > v) x--;
    while (v - x * x > 2 * x) x++;
    return x >> s;
}

static inline __attribute__((always_inline)) int absi(int v) { return v < 0 ? -v : v; }
static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* ---- pixels ----------------------------------------------------------- */

Rect rect_union(Rect a, Rect b)
{
    if (rect_empty(a)) return b;
    if (rect_empty(b)) return a;
    Rect u = { a.x0 < b.x0 ? a.x0 : b.x0, a.y0 < b.y0 ? a.y0 : b.y0,
               a.x1 > b.x1 ? a.x1 : b.x1, a.y1 > b.y1 ? a.y1 : b.y1 };
    return u;
}

typedef u32 __attribute__((may_alias)) pair;      /* two pixels, in one store */

/* Sixteen pixels at a time, blocks of them: the console's processor has an
 * instruction that stores eight registers, and one that loads them, in half
 * the time of eight. */
static inline __attribute__((always_inline)) pair *fill_blocks(pair *p, int blocks, u32 cc)
{
#ifdef __arm__
    __asm__("mov r2, %2\n\tmov r3, r2\n\tmov r4, r2\n\tmov r5, r2\n\t"
            "mov r6, r2\n\tmov r8, r2\n\tmov r9, r2\n\tmov r10, r2\n"
            "1:\tstmia %0!, {r2, r3, r4, r5, r6, r8, r9, r10}\n\tsubs %1, %1, #1\n\tbne 1b"
            : "+r"(p), "+r"(blocks) : "r"(cc) : "r2", "r3", "r4", "r5", "r6", "r8", "r9", "r10", "cc", "memory");
#else
    for (int i = 0; i < 8 * blocks; i++) *p++ = cc;
#endif
    return p;
}

static inline __attribute__((always_inline)) void copy_blocks(pair **to, const pair **from, int blocks)
{
    pair *d = *to;
    const pair *s = *from;
#ifdef __arm__
    __asm__("1:\tldmia %1!, {r2, r3, r4, r5, r6, r8, r9, r10}\n\tstmia %0!, {r2, r3, r4, r5, r6, r8, r9, r10}\n\t"
            "subs %2, %2, #1\n\tbne 1b"
            : "+r"(d), "+r"(s), "+r"(blocks) : : "r2", "r3", "r4", "r5", "r6", "r8", "r9", "r10", "cc", "memory");
#else
    for (int i = 0; i < 8 * blocks; i++) *d++ = *s++;
#endif
    *to = d;
    *from = s;
}

HOT void fill_rect(u16 *fb, Rect r, u16 c)
{
    u32 cc = (u32)c | (u32)c << 16;
    u16 *row = fb + r.y0 * SCR_W + r.x0;
    int wide = r.x1 - r.x0, rows = r.y1 - r.y0;
    if (wide <= 0) return;
    if (wide == SCR_W) { wide *= rows; rows = rows > 0; }
    for (; rows > 0; rows--, row += SCR_W) {
        u16 *p = row;
        int n = wide;
        if ((uintptr_t)p & 2) { *p++ = c; n--; }
        pair *w = (pair *)p;
        if (n >= 16) w = fill_blocks(w, n >> 4, cc);
        for (n &= 15; n >= 2; n -= 2) *w++ = cc;
        if (n) *(u16 *)w = c;
    }
}

/* Both have to be at the same distance from a word's start. */
HOT void copy_rect(u16 *dst, const u16 *src, Rect r)
{
    int at = r.y0 * SCR_W + r.x0, wide = r.x1 - r.x0, rows = r.y1 - r.y0;
    if (wide <= 0) return;
    if (wide == SCR_W) { wide *= rows; rows = rows > 0; }
    for (; rows > 0; rows--, at += SCR_W) {
        u16 *d = dst + at;
        const u16 *s = src + at;
        int n = wide;
        if ((uintptr_t)d & 2) { *d++ = *s++; n--; }
        pair *dw = (pair *)d;
        const pair *sw = (const pair *)s;
        if (n >= 16) copy_blocks(&dw, &sw, n >> 4);
        for (n &= 15; n >= 2; n -= 2) *dw++ = *sw++;
        if (n) *(u16 *)dw = *(const u16 *)sw;
    }
}

/* How much of a pixel a band of half-width hw covers when its centre line
 * is dist away (both Q8). A band thinner than a pixel never covers more
 * than its own width, or a hairline would come out as bright as a bar. */
static inline __attribute__((always_inline)) int band_cover(int dist, int hw)
{
    int c = hw + 128 - dist;
    int most = hw * 2 < 256 ? hw * 2 : 256;
    return clampi(c, 0, most);
}

/* ---- strokes ---------------------------------------------------------- */

/* Pixel spans rather than the bounding box: a long diagonal hand has a
 * box of 100x100 pixels and covers 300 of them, and testing the other
 * 9,700 every frame is most of the frame. For each row the pixels that
 * can be within reach of the line are an interval worked out from the
 * line's equation, once for the distance across and once along. */
/* The stroke itself. With `in`, only the pixels inside that mask are
 * drawn; with `out`, nothing is drawn and the pixels it would touch are
 * added to that mask instead. */
HOT static void stroke(u16 *fb, Rect clip, const Mask *in, Mask *out,
                       int ax, int ay, int bx, int by, int hw, int round, u16 c, int alpha)
{
    int dx = bx - ax, dy = by - ay;
    int len = (int)isqrt((u32)(dx * dx + dy * dy));
    int ux, uy;
    if (len == 0) { ux = 16384; uy = 0; }
    else { ux = dx * 16384 / len; uy = dy * 16384 / len; }
    int m = hw + 128;                      /* where its coverage ends */

    /* The box with >> 8 rather than a division: shifting a negative number
     * right floors it on every compiler this builds with. */
    Rect box = {
        ((ax < bx ? ax : bx) - m) >> 8, ((ay < by ? ay : by) - m) >> 8,
        (((ax > bx ? ax : bx) + m) >> 8) + 1, (((ay > by ? ay : by) + m) >> 8) + 1 };
    box = rect_clip(box, clip);
    if (rect_empty(box)) return;

    /* The two intervals of each row, as positions in Q16 that move by a
     * fixed step from one row to the next: one division per stroke for
     * each, never one per row. The GBA has no divide instruction and the
     * first version, dividing four times a row, spent eight frames on a
     * single tick of the second hand. Each interval is widened by a
     * sixteenth of a pixel on both sides, which is more than the rounding
     * of the steps can come to in the length of a hand; the coverage below
     * decides what is really drawn. All of it in 32 bits: a 64-bit division
     * is thousands of cycles in software. Half a pixel is taken off here,
     * so that a position is that of a pixel's centre. */
    int ry0 = box.y0 * 256 + 128 - ay;
    int across = absi(uy) >= 256, along = absi(ux) >= 256;
    int a_lo = 0, a_hi = 0, a_step = 0, t_lo = 0, t_hi = 0, t_step = 0;
    enum { SLACK = 65536 / 16 };
    if (across) {
        int M = m * 16384, k = ry0 * ux;
        int lo = (k - M) / uy * 256, hi = (k + M) / uy * 256;
        if (lo > hi) { int t = lo; lo = hi; hi = t; }
        a_lo = ax * 256 - 32768 + lo - SLACK; a_hi = ax * 256 - 32768 + hi + SLACK;
        a_step = ux * 65536 / uy;
    }
    if (along) {
        int k = ry0 * uy;
        int lo = (-m * 16384 - k) / ux * 256, hi = ((len + m) * 16384 - k) / ux * 256;
        if (lo > hi) { int t = lo; lo = hi; hi = t; }
        t_lo = ax * 256 - 32768 + lo - SLACK; t_hi = ax * 256 - 32768 + hi + SLACK;
        t_step = -uy * 65536 / ux;
    }
    /* Moving one pixel right moves t and d by exactly this, before the
     * shift that brings them back to Q8. */
    int tdx = ux * 256, ddx = uy * 256;
    int fr = hw + 128, nr = hw - 128;
    u32 far2 = (u32)(fr * fr), near2 = nr > 0 ? (u32)(nr * nr) : 0;
    /* Where the pixel is all inside: so far across, and from here to there
     * along (a round end is, up to its centre); one comparison each. */
    int in_from = round ? 0 : 128 * 16384, in_to = (round ? len : len - 128) * 16384;
    int solid = nr >= 0 && in_to >= in_from;
    u32 half = solid ? (u32)nr << 14 : 0, run = solid ? (u32)(in_to - in_from) : 0;
    u32 ink = spread(c);
    int whole = alpha >= 252 ? 32 : (alpha + 4) >> 3;

    for (int py = box.y0; py < box.y1; py++) {
        int ry = py * 256 + 128 - ay;
        int x0 = box.x0, x1 = box.x1 - 1;
        if (across) {
            int lo = (a_lo + 65535) >> 16, hi = a_hi >> 16;
            if (lo > x0) x0 = lo;
            if (hi < x1) x1 = hi;
            a_lo += a_step; a_hi += a_step;
        }
        if (along) {
            int lo = (t_lo + 65535) >> 16, hi = t_hi >> 16;
            if (lo > x0) x0 = lo;
            if (hi < x1) x1 = hi;
            t_lo += t_step; t_hi += t_step;
        }
        if (out) {
            if (x0 <= x1) {
                if (x0 < out->lo[py]) out->lo[py] = (short)x0;
                if (x1 > out->hi[py]) out->hi[py] = (short)x1;
                if (py < out->y0) out->y0 = py;
                if (py >= out->y1) out->y1 = py + 1;
            }
            continue;
        }
        if (in) {
            if (in->lo[py] > x0) x0 = in->lo[py];
            if (in->hi[py] < x1) x1 = in->hi[py];
        }
        if (x0 > x1) continue;
        u16 *p = fb + py * SCR_W + x0, *end = p + (x1 - x0);
        int rx = x0 * 256 + 128 - ax;
        int T = rx * ux + ry * uy, SD = rx * uy - ry * ux;
        for (; p <= end; p++, T += tdx, SD += ddx) {
            int share = whole;
            if (!solid || (u32)(SD + (int)half) > 2 * half || (u32)(T - in_from) > run) {
                int t = T >> 14, d = absi(SD >> 14), cov;
                if (round) {
                    int dist = d, e = t < 0 ? -t : t > len ? t - len : 0;
                    /* In a round end the distance needs a square root, but
                     * only in the pixel-wide ring where it decides the
                     * coverage: inside it the pixel is covered and outside
                     * it is not. */
                    if (e) {
                        u32 d2 = (u32)(e * e + d * d);
                        if (d2 >= far2) continue;
                        dist = d2 <= near2 ? 0 : (int)isqrt(d2);
                    }
                    cov = band_cover(dist, hw);
                } else {
                    cov = band_cover(d, hw);
                    int e = clampi(t + 128, 0, 256);
                    int f = clampi(len - t + 128, 0, 256);
                    if (e < cov) cov = e;
                    if (f < cov) cov = f;
                }
                if (alpha < 256) cov = cov * alpha >> 8;
                share = (cov + 4) >> 3;
                if (!share) continue;
            }
            *p = share >= 32 ? c : blend_spread(*p, ink, share);
        }
    }
}

HOT void draw_stroke(u16 *fb, Rect clip, int ax, int ay, int bx, int by, int hw,
                     int round, u16 c)
{
    stroke(fb, clip, 0, 0, ax, ay, bx, by, hw, round, c, 256);
}

/* Several a frame, so in words: two rows at a time. */
HOT void mask_clear(Mask *m)
{
    typedef u32 __attribute__((may_alias)) pair;
    pair *lo = (pair *)m->lo, *hi = (pair *)m->hi;
    for (int i = 0; i < SCR_H / 2; i += 4) {
        lo[i] = lo[i + 1] = lo[i + 2] = lo[i + 3] = (u32)SCR_W << 16 | SCR_W;
        hi[i] = hi[i + 1] = hi[i + 2] = hi[i + 3] = 0xFFFFFFFFu;
    }
    m->y0 = SCR_H;
    m->y1 = 0;
}

void mask_add_rect(Mask *m, Rect r)
{
    if (rect_empty(r)) return;
    for (int y = r.y0; y < r.y1; y++) {
        if (r.x0 < m->lo[y]) m->lo[y] = (short)r.x0;
        if (r.x1 - 1 > m->hi[y]) m->hi[y] = (short)(r.x1 - 1);
    }
    if (r.y0 < m->y0) m->y0 = r.y0;
    if (r.y1 > m->y1) m->y1 = r.y1;
}

Rect mask_box(const Mask *m)
{
    Rect b = {SCR_W, m->y0, 0, m->y1};
    for (int y = m->y0; y < m->y1; y++) {
        if (m->lo[y] < b.x0) b.x0 = m->lo[y];
        if (m->hi[y] + 1 > b.x1) b.x1 = m->hi[y] + 1;
    }
    if (rect_empty(b)) { Rect z = {0, 0, 0, 0}; return z; }
    return b;
}

u16 mix(u16 a, u16 b, int t) { return blend(a, b, t); }

void draw_moon(u16 *fb, Rect clip, int cx, int cy, int r, u16 phase, u16 lit, u16 dark)
{
    /* Row by row, four rows a pixel: the chord of the disc at that height,
     * and of it the lit part, between the terminator (the chord times the
     * cosine of the phase) and the limb on the lit side: the right while
     * it waxes, the left while it wanes. Coverage across, exact. Q8. */
    int k = icos(phase) >> 6;                    /* Q8 */
    int waxing = phase < 32768;
    for (int py = (cy - r) >> 8; py <= (cy + r) >> 8; py++) {
        if (py < clip.y0 || py >= clip.y1) continue;
        int cov_lit[24] = {0}, cov_all[24] = {0};
        int x0 = (cx - r) >> 8, n = ((cx + r) >> 8) - x0 + 1;
        if (n > 24) n = 24;
        for (int sy = 0; sy < 4; sy++) {
            int y = py * 256 + 32 + sy * 64 - cy;
            if (y <= -r || y >= r) continue;
            int w = (int)isqrt((u32)(r * r - y * y));
            int t = (int)((long long)w * k >> 8);
            int a = waxing ? t : -w, b = waxing ? w : -t;     /* the lit part */
            for (int i = 0; i < n; i++) {
                int pl = (x0 + i) * 256 - cx, pr = pl + 256;
                int lo = pl > -w ? pl : -w, hi = pr < w ? pr : w;
                if (hi > lo) cov_all[i] += hi - lo;
                lo = pl > a ? pl : a; hi = pr < b ? pr : b;
                if (hi > lo) cov_lit[i] += hi - lo;
            }
        }
        for (int i = 0; i < n; i++) {
            int px = x0 + i;
            if (px < clip.x0 || px >= clip.x1 || !cov_all[i]) continue;
            u16 *p = fb + py * SCR_W + px;
            int all = cov_all[i] >> 2, l = cov_lit[i] >> 2;  /* 0..256 */
            if (!all) continue;                          /* a sliver under a 256th */
            /* The disc's own colour here, lit and dark mixed, then laid
             * over what is under it as far as the disc covers the pixel. */
            u16 c = blend(dark, lit, l * 256 / all);
            *p = blend(*p, c, all);
        }
    }
}

/* ---- the dial --------------------------------------------------------- */

/* Where a polygon's corners are: further out than the round dial it takes
 * the place of, or its flat sides would leave a small clock in a big hole
 * (ClockView.shapeBoost). */
static int corner(const Dial *d)
{
    int k = d->sides == 4 ? 333 : d->sides == 6 ? 287 : d->sides == 8 ? 271 : d->sides ? 262 : 256;
    return d->r * k >> 8;
}

/* Half the distance between opposite edges: the circle everything on the
 * face is placed by. */
static int apothem(const Dial *d)
{
    if (!d->sides) return d->r;
    return (int)((long long)corner(d) * icos((u16)(32768 / d->sides)) >> 14);
}

/* Distance from the centre to the dial's edge along an angle (Q8). */
static int boundary(const Dial *d, u16 a)
{
    if (!d->sides) return d->r;
    u16 step = (u16)(65536 / d->sides);
    u16 rel = (u16)(a % step);
    int delta = rel > step / 2 ? (int)rel - step : rel;
    return apothem(d) * 16384 / icos((u16)delta);
}

int dial_reach(const Dial *d) { return ((d->sides ? corner(d) : d->r) * 113 / 100 >> 8) + 2; }

int dial_half(const Dial *d, int out, int dy)
{
    int a = apothem(d) + out * 256, far = SCR_W * 256;
    dy = (dy < 0 ? -dy : dy) * 256;
    if (dy >= a) return 0;                                  /* the edge on top is flat, or there is none */
    if (!d->sides) return ((int)isqrt((u32)(a * a - dy * dy)) + 255) >> 8;
    for (int k = 1; 4 * k <= d->sides; k++) {
        u16 at = (u16)(k * 65536 / d->sides);
        int x = (a * 16384 - dy * icos(at)) / isin(at);
        if (x < far) far = x;
    }
    return (far + 255) >> 8;
}

/* What the face fill needs to know about the dial's edge, worked out once
 * per dial and not once per pixel: the first version divided to find each
 * edge's direction at every pixel, and a hexagon took six seconds. */
typedef struct {
    int r, ap, sides;
    int nx[12], ny[12];
} Edge;

static void edge_setup(Edge *e, const Dial *d)
{
    e->r = d->r;
    e->sides = d->sides;
    e->ap = apothem(d);
    for (int k = 0; k < d->sides && k < 12; k++) {
        u16 a = (u16)(k * 65536 / d->sides);
        /* Normal of edge k, measured clockwise from 12 o'clock. */
        e->nx[k] = isin(a);
        e->ny[k] = -icos(a);
    }
}

/* Signed distance of a point (Q8, relative to the centre) from the edge:
 * negative inside. All in 32 bits: a coordinate is under 100 pixels from
 * the centre and its square under 2^30. */
static int edge_distance(const Edge *e, int x, int y)
{
    if (!e->sides) return (int)isqrt((u32)(x * x + y * y)) - e->r;
    int best = -(1 << 30);
    for (int k = 0; k < e->sides; k++) {
        int dot = (x * e->nx[k] + y * e->ny[k]) >> 14;
        if (dot > best) best = dot;
    }
    return best - e->ap;
}

/* The face and its rim. A row at a time from the left: the distance to the
 * edge says how many pixels cannot be touching it, and those are skipped;
 * the few on the rim are worked out, each with its mirror on the right,
 * every shape being the same either side; and between them the face is one
 * run. The first version asked the distance of every pixel in the box. */
static void draw_face(u16 *fb, const Dial *d)
{
    const Theme *t = d->theme;
    Edge e;
    edge_setup(&e, d);
    int ext = corner(d) + 512, rim = apothem(d) / 100 + 40;
    int cx = d->cx * 256, cy = d->cy * 256;
    int y0 = (cy - ext) >> 8, y1 = ((cy + ext) >> 8) + 1;
    if (y0 < 0) y0 = 0;
    if (y1 > SCR_H) y1 = SCR_H;
    for (int py = y0; py < y1; py++) {
        int y = py * 256 + 128 - cy, px = (cx - ext) >> 8;
        u16 *row = fb + py * SCR_W;
        while (px < d->cx) {
            int sd = edge_distance(&e, px * 256 + 128 - cx, y);
            int far = sd - rim - 128;
            if (far >= 0) { px += far >= 256 ? far >> 8 : 1; continue; }
            if (sd <= -rim - 128) break;
            int face = clampi(128 - sd, 0, 256), line = band_cover(absi(sd), rim);
            for (int k = 0; k < 2; k++) {
                int x = k ? 2 * d->cx - 1 - px : px;
                if (x < 0 || x >= SCR_W) continue;
                row[x] = blend(blend(row[x], t->face, face), t->rim, line);
            }
            px++;
        }
        if (px < d->cx)
            fill_rect(fb, (Rect){px > 0 ? px : 0, py, 2 * d->cx - px < SCR_W ? 2 * d->cx - px : SCR_W, py + 1},
                      t->face);
    }
}

static void polar(const Dial *d, u16 a, int dist, int *x, int *y)
{
    *x = d->cx * 256 + (int)((long long)dist * isin(a) >> 14);
    *y = d->cy * 256 - (int)((long long)dist * icos(a) >> 14);
}

/* A line outwards along an angle, from one distance to another. */
static void spoke(u16 *fb, const Dial *d, u16 a, int from, int to, int hw, u16 c, int alpha)
{
    int x0, y0, x1, y1;
    polar(d, a, from, &x0, &y0);
    polar(d, a, to, &x1, &y1);
    stroke(fb, SCREEN, 0, 0, x0, y0, x1, y1, hw, 0, c, alpha);
}

static const char *const ROMAN[] = {
    "XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI" };
/* Twenty-four Roman numerals do not fit round a dial of 150 pixels (XVIII
 * is five letters): every third hour. */
static const char *const ROMAN_24[] = {"XXIV", "III", "VI", "IX", "XII", "XV", "XVIII", "XXI"};

/* The face the numerals are set in: 0.16 of the radius, or 0.11 with
 * twenty-four of them. */
static const Font *numeral_face(const Dial *d)
{
    int px = apothem(d) * (d->hours == 12 ? 16 : 11) / 100;
    return px >= 2790 ? &F_NUM : px >= 2300 && d->numerals == NUM_ARABIC ? &F_SMALL : &F_TINY;
}

/* What an hour has written on it, or 0: twenty-four figures need a big
 * dial, and a small one has every other; twenty-four Roman ones, every
 * third. */
static const char *numeral_text(const Dial *d, int h, char buf[4])
{
    int by = d->hours == 24 && d->r < 60 * 256 ? 2 : 1;
    if (d->numerals == NUM_NONE || h % by) return 0;
    if (d->numerals == NUM_ROMAN) {
        if (d->hours == 12) return ROMAN[h];
        return h % (by > 1 ? 6 : 3) ? 0 : ROMAN_24[h / 3];
    }
    int v = d->hours == 12 && !h ? 12 : h, n = 0;
    if (v >= 10) buf[n++] = (char)('0' + v / 10);
    buf[n++] = (char)('0' + v % 10);
    buf[n] = 0;
    return buf;
}

static void numeral_at(const Dial *d, int h, int *x, int *y)
{
    polar(d, (u16)(h * 65536 / d->hours), apothem(d) * (d->hours == 12 ? 76 : 68) / 100, x, y);
    /* The longest of them is on the left, XVIII: not over the mark there. */
    char buf[4];
    const char *s = h * 4 == d->hours * 3 ? numeral_text(d, h, buf) : 0;
    int over = s ? d->cx * 256 - *x + text_wide(numeral_face(d), s) / 2 + 256 - dial_marks_from(d) : 0;
    if (over > 0) *x += over;
}

/* A line of text with its middle at (x, y), Q8. */
static void text_at(u16 *fb, int x, int y, const char *s, const Font *f, u16 c, int alpha)
{
    int top = (y - f->cap * 128 + 128) >> 8;
    text_put(fb, SCREEN, x - text_wide(f, s) / 2, top + f->cap, s, f, c, alpha);
}

static void draw_case(u16 *fb, const Dial *d)
{
    /* The crown at twelve, a stub with a band on it and a jewel in the
     * band, and the pushers at half past one and at half past ten. */
    const Theme *t = d->theme;
    int a = apothem(d), hw = (a * 85 / 1000 + 128) >> 8;
    int top = d->cy - ((a * 112 / 100 + 128) >> 8), rim = d->cy - (a >> 8);
    box_round(fb, SCREEN, (Rect){d->cx - hw, top + 1, d->cx + hw, rim + 1}, 1, t->rim, 256);
    for (int x = d->cx - hw + 2; x < d->cx + hw - 1; x += 3)
        fill_rect(fb, (Rect){x, top + 3, x + 1, rim}, blend(t->rim, PAGE_BG, 90));
    box_round(fb, SCREEN, (Rect){d->cx - hw - 1, top, d->cx + hw + 1, top + 3}, 1, t->tick, 256);
    fill_rect(fb, (Rect){d->cx - 1, top, d->cx + 1, top + 2}, t->decimal);
    dial_draw_pusher(fb, d, 0);
    u16 at = 57344;
    int b = boundary(d, at);
    spoke(fb, d, at, b + 192, b * 109 / 100, a * 42 / 1000, t->rim, 256);
}

#define PUSHER 8192                      /* an eighth of a turn */

Rect dial_pusher_rect(const Dial *d)
{
    int x, y, b = boundary(d, PUSHER);
    polar(d, PUSHER, b * 106 / 100, &x, &y);
    Rect r = {(x >> 8) - 7, (y >> 8) - 7, (x >> 8) + 8, (y >> 8) + 8};
    return rect_clip(r, SCREEN);
}

void dial_draw_pusher(u16 *fb, const Dial *d, int running)
{
    int a = apothem(d), b = boundary(d, PUSHER);
    spoke(fb, d, PUSHER, b + 192, b * 111 / 100, a * 60 / 1000, running ? d->theme->second : d->theme->rim, 256);
}

void dial_prerender(u16 *fb, const Dial *d)
{
    const Theme *t = d->theme;
    int a = apothem(d);
    draw_face(fb, d);

    /* Sixty minutes round the edge, the hours among them longer; on a dial
     * of twenty-four the hours do not fall on fifths, and have a ring of
     * their own inside (ClockView.drawTicks). */
    int out = a * 97 / 100;
    int major = a * 18 / 2000 + 40, minor = a * 8 / 2000 + 40;
    for (int i = 0; i < 60; i++) {
        int hour = d->hours == 12 && i % 5 == 0;
        spoke(fb, d, (u16)(i * 65536 / 60), out - a * (hour ? 80 : 45) / 1000, out, hour ? major : minor,
              hour ? t->tick : t->minor, 256);
    }
    if (d->hours != 12)
        for (int i = 0; i < d->hours; i++)
            spoke(fb, d, (u16)(i * 65536 / d->hours), a * 80 / 100, a * 87 / 100, major, t->tick, 256);

    /* Numerals, upright, each centred on its point. */
    for (int h = 0; h < d->hours; h++) {
        char buf[4];
        const char *s = numeral_text(d, h, buf);
        if (!s) continue;
        int x, y;
        numeral_at(d, h, &x, &y);
        text_at(fb, x, y, s, numeral_face(d), t->numeral, 256);
    }
    dial_draw_label(fb, d);
    dial_draw_sky(fb, d);
    if (d->watch) draw_case(fb, d);
}

/* The date, where the Android dial prints it. */
static int label_y(const Dial *d) { return d->cy * 256 - apothem(d) * 42 / 100; }

Rect dial_label_rect(const Dial *d)
{
    /* As much as a date takes, and no more: beside it, on a small dial, the
     * ten and the two begin. */
    int y = label_y(d) >> 8, w = d->r < 50 * 256 ? 18 : 28;
    Rect r = {d->cx - w, y - 6, d->cx + w, y + 7};
    return r;
}

void dial_draw_label(u16 *fb, const Dial *d)
{
    if (!d->label) return;
    fill_rect(fb, dial_label_rect(d), d->theme->face);
    text_at(fb, d->cx * 256, label_y(d), d->label, &F_TINY, d->theme->numeral, 210);
}

/* SkyGlyph's, under the centre: everything from the moon's radius. */
static int sky_radius(const Dial *d) { return apothem(d) * 76 / 1000; }
static int sky_y(const Dial *d) { return d->cy * 256 + apothem(d) * 45 / 100; }

Rect dial_sky_rect(const Dial *d)
{
    int m = (sky_radius(d) * 128 / 100 >> 8) + 2, y = sky_y(d) >> 8;
    Rect r = {d->cx - m, y - m, d->cx + m, y + m + 1};
    return r;
}

void dial_draw_sky(u16 *fb, const Dial *d)
{
    if (d->sky.kind == SKY_OFF) return;
    const Theme *t = d->theme;
    Rect r = dial_sky_rect(d);
    int cx = d->cx * 256, cy = sky_y(d), m = sky_radius(d);
    u16 lit = blend(t->face, t->numeral, 235);
    fill_rect(fb, r, t->face);
    if (d->sky.kind == SKY_MOON) {
        draw_moon(fb, r, cx, cy, m, d->sky.phase, lit, blend(t->face, t->minor, 90));
        ring_put(fb, r, cx, cy, m, 90, t->minor, 256);
        return;
    }
    /* The sun, or as much of it as is over the horizon. */
    int disc = m * 62 / 100, y = cy;
    Rect over = r;
    if (d->sky.kind == SKY_SETTING) {
        cy = ((cy + 128) >> 8) * 256;
        y = cy - disc * (256 - 2 * d->sky.sunk) / 256;
        over.y1 = cy >> 8;
    }
    disc_put(fb, over, cx, y, disc, lit, 256);
    for (int i = 0; i < 8; i++) {
        int s = isin((u16)(i * 8192)), c = icos((u16)(i * 8192));
        int in = m * 88 / 100, out = m * 122 / 100;
        stroke(fb, over, 0, 0, cx + (in * s >> 14), y - (in * c >> 14), cx + (out * s >> 14), y - (out * c >> 14),
               m / 10 > 110 ? m / 10 : 110, 0, lit, 256);
    }
    if (d->sky.kind == SKY_SETTING)
        fill_rect(fb, (Rect){(cx - m * 125 / 100) >> 8, cy >> 8, (cx + m * 125 / 100) >> 8, (cy >> 8) + 1}, t->minor);
}

void dial_angles(const Dial *d, int sec_of_day, int frac_q16, int sweep, u16 out[3])
{
    int s = sec_of_day % 86400;
    if (s < 0) s += 86400;
    /* In 32 bits, every frame: 65536/period is 4096/(period/16), and
     * every period here is a multiple of 16. */
    int period = d->hours * 3600;          /* one turn of the hour hand */
    /* The hour and minute hands move in steps of 64 units (a third of a
     * degree): at their lengths on a 160-pixel dial that is a quarter of a
     * pixel at the tip, below what the antialiasing shows, and it means
     * they are redrawn every half minute and every three seconds rather
     * than with every tick of the second hand. */
    out[0] = (u16)((s % period) * 4096 / (period / 16)) & 0xFFC0;
    out[1] = (u16)((s % 3600) * 4096 / 225) & 0xFFC0;
    int sec = (s % 60) * 65536 + (sweep ? frac_q16 : 0);   /* Q16 seconds */
    out[2] = (u16)(sec / 60);
}

/* The Android proportions (ClockView: *_LEN, tailOf, widthOf). The width
 * there is a stroke of twice the number, so it is the half-width here. */
static const int LEN[HANDS] = {520, 740, 820, 300}, TAIL[HANDS] = {100, 120, 180, 50},
                 HALF[HANDS] = {45, 30, 12, 8};

static void hand_ends(const Dial *d, int hand, u16 ang, int *x0, int *y0, int *x1, int *y1, int *hw)
{
    int r = apothem(d);
    polar(d, ang, r * LEN[hand] / 1000, x1, y1);
    polar(d, (u16)(ang + 32768), r * TAIL[hand] / 1000, x0, y0);
    *hw = r * HALF[hand] / 1000;
    if (*hw < 128) *hw = 128;              /* never thinner than one pixel */
}

Rect hand_box(const Dial *d, int hand, u16 ang)
{
    int x0, y0, x1, y1, hw;
    hand_ends(d, hand, ang, &x0, &y0, &x1, &y1, &hw);
    int m = hw + 512;
    Rect b = { ((x0 < x1 ? x0 : x1) - m) >> 8, ((y0 < y1 ? y0 : y1) - m) >> 8,
               (((x0 > x1 ? x0 : x1) + m) >> 8) + 1, (((y0 > y1 ? y0 : y1) + m) >> 8) + 1 };
    return rect_clip(b, SCREEN);
}

int dial_has_hand(const Dial *d, int h)
{
    if (h == HAND_SECOND) return !d->no_seconds;
    if (h == HAND_FAST) return d->fast && !d->no_seconds;
    return 1;
}

static u16 hand_colour(const Theme *t, int h)
{
    return h == HAND_HOUR ? t->hour : h == HAND_MINUTE ? t->minute :
           h == HAND_SECOND ? t->second : t->decimal;
}

static void draw_hands(u16 *fb, Rect clip, const Mask *in, const Dial *d, const u16 ang[HANDS])
{
    const Theme *t = d->theme;
    /* The tenths hand first, under the others, at the alpha Android gives
     * it (200), as it is drawn before them there. */
    static const int ORDER[HANDS] = {HAND_FAST, HAND_HOUR, HAND_MINUTE, HAND_SECOND};
    for (int i = 0; i < HANDS; i++) {
        int h = ORDER[i];
        if (!dial_has_hand(d, h)) continue;
        int x0, y0, x1, y1, hw;
        hand_ends(d, h, ang[h], &x0, &y0, &x1, &y1, &hw);
        stroke(fb, clip, in, 0, x0, y0, x1, y1, hw, 1, hand_colour(t, h), h == HAND_FAST ? 200 : 256);
    }
    int c = apothem(d) * 35 / 1000;
    if (c < 192) c = 192;
    stroke(fb, clip, in, 0, d->cx * 256, d->cy * 256, d->cx * 256, d->cy * 256, c, 1, t->center, 256);
}

void dial_draw_ghost(u16 *fb, const Dial *d, const u16 ang[3], int alpha)
{
    for (int h = 0; h < 3; h++) {
        if (!dial_has_hand(d, h)) continue;
        int x0, y0, x1, y1, hw;
        hand_ends(d, h, ang[h], &x0, &y0, &x1, &y1, &hw);
        stroke(fb, SCREEN, 0, 0, x0, y0, x1, y1, hw, 1, hand_colour(d->theme, h), alpha);
    }
}

void dial_draw_mark(u16 *fb, const Dial *d, u16 ang, int kind, u16 c)
{
    int x, y;
    polar(d, ang, boundary(d, ang) + 1100, &x, &y);
    if (kind == MARK_REMINDER) ring_put(fb, SCREEN, x, y, 400, 120, c, 230);
    else disc_put(fb, SCREEN, x, y, 450, c, 230);
}

void dial_draw_fast_scale(u16 *fb, const Dial *d)
{
    int r = apothem(d), hw = r * 12 / 1000 / 2;
    if (hw < 96) hw = 96;
    for (int i = 0; i < 10; i++)
        spoke(fb, d, (u16)(i * 65536 / 10), r * 30 / 100, r * 36 / 100, hw, d->theme->decimal, 140);
}

void dial_draw_coin(u16 *fb, Rect clip, int cx, int cy, int r, int minute, int faint)
{
    const Theme *t = theme_worn(0);
    int alpha = faint ? 90 : 256, X = cx * 256, Y = cy * 256, R = r * 256;
    ring_put(fb, clip, X, Y, R - 128, 110, t->rim, faint ? 150 : 256);
    for (int i = 0; i < 12; i++) {
        int s = isin((u16)(i * 65536 / 12)), c = icos((u16)(i * 65536 / 12));
        int o = R - 512, n = o - (i % 3 ? 128 : 384);
        stroke(fb, clip, 0, 0, X + (n * s >> 14), Y - (n * c >> 14), X + (o * s >> 14), Y - (o * c >> 14),
               110, 0, t->minor, faint ? 150 : 256);
    }
    u16 a[2] = {(u16)(minute % 720 * 65536 / 720), (u16)(minute % 60 * 65536 / 60)};
    for (int h = 0; h < 2; h++) {
        int s = isin(a[h]), c = icos(a[h]), l = R * LEN[h] / 1000, b = R * TAIL[h] / 1000;
        stroke(fb, clip, 0, 0, X - (b * s >> 14), Y + (b * c >> 14), X + (l * s >> 14), Y - (l * c >> 14),
               h ? 150 : 220, 1, h ? t->minute : t->hour, alpha);
    }
}

/* ---- what else is put on it (newyear.h) -------------------------------------- */

#define LEAST_BUMP 512               /* no hollow in the snow is deeper, Q8 */

static int twelfth(const Dial *d, int k) { return k % 12 * d->hours / 12; }

void dial_twelfth(const Dial *d, int k, int *x, int *y) { numeral_at(d, twelfth(d, k), x, y); }

Rect dial_numeral_rect(const Dial *d, int k)
{
    char buf[4];
    const char *s = numeral_text(d, twelfth(d, k), buf);
    if (!s) return (Rect){0, 0, 0, 0};
    const Font *f = numeral_face(d);
    int x, y, w = text_wide(f, s) / 2;
    dial_twelfth(d, k, &x, &y);
    int top = (y - f->cap * 128 + 128) >> 8;
    return (Rect){((x - w) >> 8) - 1, top - 1, ((x + w) >> 8) + 2, top + f->cap + 1};
}

int dial_marks_from(const Dial *d) { return apothem(d) * (d->hours == 12 ? 88 : 79) / 100; }

int dial_apothem(const Dial *d) { return apothem(d); }

/* Every shape is the same either side and upside down: a quarter of it. */
void dial_room(const Dial *d, int in, u8 top[SCR_W], u8 foot[SCR_W])
{
    Edge e;
    edge_setup(&e, d);
    int far = apothem(d) / 100 + 40 + in, up = d->cy;            /* rows from the middle, up to where it is clear */
    for (int i = 0; i < SCR_W; i++) { top[i] = 1; foot[i] = 0; }
    for (int i = 0; i < d->cx && i < SCR_W - d->cx; i++) {
        while (up > 0 && edge_distance(&e, i * 256 + 128, up * 256 - 128) > -far) up--;
        if (!up) break;
        top[d->cx + i] = top[d->cx - 1 - i] = (u8)(d->cy - up);
        foot[d->cx + i] = foot[d->cx - 1 - i] = (u8)(d->cy + up - 1);
    }
}

Rect dial_lying_rect(const Dial *d, int depth)
{
    int m = (apothem(d) * 99 / 100), half = (corner(d) >> 8) + 1;
    Rect r = {d->cx - half, ((d->cy * 256 + m - depth) >> 8) - 2, d->cx + half, ((d->cy * 256 + m) >> 8) + 2};
    return rect_clip(r, SCREEN);
}

/* A row at a time from the left, as the face was, each pixel on the rim with
 * its mirror; the rim lies over the snow, and between its two sides the snow
 * is one run, but for the few rows its top goes through. */
void dial_draw_lying(u16 *fb, const Dial *d, int depth, const u16 shade[16], const s8 bump[64])
{
    Edge e;
    edge_setup(&e, d);
    Rect r = dial_lying_rect(d, depth);
    int rim = apothem(d) / 100 + 40, low = d->cy * 256 + apothem(d) * 99 / 100, level = low - depth;
    for (int py = r.y0; py < r.y1; py++) {
        u16 *row = fb + py * SCR_W, c = shade[clampi(15 - ((low - py * 256) >> 8), 0, 15)];
        int under = (py + 1) * 256 - level;                   /* its foot, from the top of the snow */
        for (int x = r.x0; x < d->cx; x++) {
            int sd = edge_distance(&e, (x - d->cx) * 256 + 128, py * 256 + 128 - d->cy * 256);
            if (sd >= 0) { if (sd > 512) x += (sd >> 8) - 1; continue; }
            int inside = sd <= -rim - 128, end = inside ? 2 * d->cx - x : x + 1;
            int cover = inside ? 256 : 256 - band_cover(-sd, rim);
            if (inside && under >= 256 + LEAST_BUMP) { fill_rect(fb, (Rect){x, py, end, py + 1}, c); break; }
            for (int i = x; i < end; i++) {
                int left = clampi(under + bump[(i - d->cx) & 63] * 4, 0, 256) * cover >> 8;
                int m = 2 * d->cx - 1 - i;
                row[i] = blend(row[i], c, left);
                if (!inside) row[m] = blend(row[m], c, clampi(under + bump[(m - d->cx) & 63] * 4, 0, 256) * cover >> 8);
            }
            if (inside) break;
        }
    }
}

/* As wide as that whatever its shape: a hexagon stands on a side, and has a
 * corner to the left and to the right. */
static Dial mini(const Dial *like, int cx, int cy, int half)
{
    Dial d = {.cx = cx, .cy = cy, .r = half * 256, .sides = like->sides, .hours = like->hours, .theme = like->theme};
    d.r = d.r * (half * 256) / (d.sides == 6 ? corner(&d) : apothem(&d));
    return d;
}

void dial_draw_mini(u16 *fb, const Dial *like, int cx, int cy, int half, int day)
{
    Theme t = *like->theme;
    /* The lighter of the two is the day: on a dark dial, not its own. */
    int dark = (t.face >> 5 & 31) < (t.numeral >> 5 & 31);
    if (dark == !!day) t.face = blend(t.face, t.numeral, dark ? 44 : 62);
    Dial d = mini(like, cx, cy, half);
    d.theme = &t;
    draw_face(fb, &d);
    int a = apothem(&d), out = a * 91 / 100;
    for (int i = 0; i < 12; i++) {
        int main = i % 3 == 0;
        spoke(fb, &d, (u16)(i * 65536 / 12), out - a * (main ? 20 : 11) / 100, out, main ? 150 : 110,
              main ? t.tick : t.minor, 256);
    }
}

void dial_draw_mini_hands(u16 *fb, const Dial *like, int cx, int cy, int half, int minute)
{
    Dial d = mini(like, cx, cy, half);
    int a = apothem(&d), turn = d.hours * 60;
    u16 at[2] = {(u16)(minute % turn * 65536 / turn), (u16)(minute % 60 * 65536 / 60)};
    for (int h = 0; h < 2; h++) {
        int x0, y0, x1, y1;
        polar(&d, (u16)(at[h] + 32768), a * TAIL[h] / 1000, &x0, &y0);
        polar(&d, at[h], a * (h ? 760 : LEN[h]) / 1000, &x1, &y1);
        stroke(fb, SCREEN, 0, 0, x0, y0, x1, y1, h ? 195 : 310, 1, h ? d.theme->minute : d.theme->hour, 256);
    }
}

void dial_draw_hands(u16 *fb, Rect clip, const Dial *d, const u16 ang[HANDS])
{
    draw_hands(fb, clip, 0, d, ang);
}

void dial_draw_hands_masked(u16 *fb, const Mask *m, const Dial *d, const u16 ang[HANDS])
{
    Rect box = mask_box(m);
    if (!rect_empty(box)) draw_hands(fb, box, m, d, ang);
}

void hand_mask(const Dial *d, int hand, u16 ang, Mask *out)
{
    int x0, y0, x1, y1, hw;
    hand_ends(d, hand, ang, &x0, &y0, &x1, &y1, &hw);
    stroke(0, SCREEN, 0, out, x0, y0, x1, y1, hw, 1, 0, 256);
}
