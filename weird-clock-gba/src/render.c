/* render.c — see render.h. */
#include "render.h"
#include <string.h>
#include <stdint.h>
#include "sintab.h"

/* The Android app's themes (ClockTheme.kt), turned to 15-bit colour. The
 * last field is the alarm mark (sunMark there). */
const Theme THEMES[] = {
    {"MIDNIGHT", HEX(0x1B1E28), HEX(0x4A5163), HEX(0xE8E8E8), HEX(0x6B7284), HEX(0xE8E8E8),
     HEX(0xF5F5F5), HEX(0xD8DCE8), HEX(0xFF5252), HEX(0xF5F5F5), HEX(0xFFC93C), HEX(0x00E5FF)},
    {"IVORY", HEX(0xF5EFE0), HEX(0x8A7B5C), HEX(0x3A3226), HEX(0xB0A488), HEX(0x3A3226),
     HEX(0x2A2318), HEX(0x4A4030), HEX(0xB03A2E), HEX(0x2A2318), HEX(0xC08400), HEX(0x1F6FB2)},
    {"NEON", HEX(0x0D0221), HEX(0xFF00E5), HEX(0x00FFC8), HEX(0x4D2B7A), HEX(0x00FFC8),
     HEX(0xFF00E5), HEX(0x00FFC8), HEX(0xFFEB3B), HEX(0xFFFFFF), HEX(0xFFC93C), HEX(0x00B0FF)},
    {"TERMINAL", HEX(0x041204), HEX(0x1F7A1F), HEX(0x33FF33), HEX(0x146114), HEX(0x33FF33),
     HEX(0x33FF33), HEX(0x66FF66), HEX(0xCCFF00), HEX(0x33FF33), HEX(0xFFC93C), HEX(0x00FFAA)},
    {"SUNSET", HEX(0x2B1B3D), HEX(0xFF8C42), HEX(0xFFD8A8), HEX(0x6E4A7E), HEX(0xFFD8A8),
     HEX(0xFFEAD0), HEX(0xFFC58F), HEX(0xFF5E5B), HEX(0xFFEAD0), HEX(0xFFC93C), HEX(0x7FDBDA)},
    {"DAYLIGHT", HEX(0xFFFFFF), HEX(0x9AA2B4), HEX(0x1B1E28), HEX(0x8A93A8), HEX(0x1B1E28),
     HEX(0x10121A), HEX(0x2E3444), HEX(0xD32F2F), HEX(0x10121A), HEX(0xD09000), HEX(0x00796B)},
};
const int THEME_COUNT = sizeof THEMES / sizeof *THEMES;

/* ---- fixed point ------------------------------------------------------ */

int isin(u16 a) { return SINTAB[a >> 6]; }
int icos(u16 a) { return SINTAB[(u16)(a + 16384) >> 6]; }

HOT u32 isqrt(u32 v)
{
    u32 r = 0, bit = 1u << 30;
    while (bit > v) bit >>= 2;
    while (bit) {
        if (v >= r + bit) { v -= r + bit; r = (r >> 1) + bit; }
        else r >>= 1;
        bit >>= 2;
    }
    return r;
}

static inline __attribute__((always_inline)) int clampi(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }
static inline __attribute__((always_inline)) int absi(int v) { return v < 0 ? -v : v; }
/* ---- pixels ----------------------------------------------------------- */

Rect rect_union(Rect a, Rect b)
{
    if (rect_empty(a)) return b;
    if (rect_empty(b)) return a;
    Rect u = { a.x0 < b.x0 ? a.x0 : b.x0, a.y0 < b.y0 ? a.y0 : b.y0,
               a.x1 > b.x1 ? a.x1 : b.x1, a.y1 > b.y1 ? a.y1 : b.y1 };
    return u;
}

/* Two pixels at a time where it can: a store costs the same for one pixel
 * as for two. */
HOT void fill_rect(u16 *fb, Rect r, u16 c)
{
    typedef u32 __attribute__((may_alias)) pair;
    pair cc = (u32)c | (u32)c << 16;
    for (int y = r.y0; y < r.y1; y++) {
        u16 *p = fb + y * SCR_W + r.x0, *e = fb + y * SCR_W + r.x1;
        if (p < e && ((unsigned long)p & 2)) *p++ = c;
        for (; p + 2 <= e; p += 2) *(pair *)p = cc;
        if (p < e) *p = c;
    }
}

/* In words, from IWRAM: newlib's memcpy, built small, went a byte at a
 * time, and a face's still layer took seven frames to copy. */
HOT void copy_rect(u16 *dst, const u16 *src, Rect r)
{
    if (rect_empty(r)) return;
    for (int y = r.y0; y < r.y1; y++) {
        u16 *d = dst + y * SCR_W + r.x0;
        const u16 *s = src + y * SCR_W + r.x0;
        int n = r.x1 - r.x0;
        if (((unsigned)(uintptr_t)d & 2) && n > 0) { *d++ = *s++; n--; }
        u32 *dw = (u32 *)d;
        const u32 *sw = (const u32 *)s;
        int w = n >> 1;
        while (w >= 4) { dw[0] = sw[0]; dw[1] = sw[1]; dw[2] = sw[2]; dw[3] = sw[3]; dw += 4; sw += 4; w -= 4; }
        while (w-- > 0) *dw++ = *sw++;
        if (n & 1) *(u16 *)dw = *(const u16 *)sw;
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
    int m = hw + 256;                      /* reach, with a pixel of fringe */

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
     * single tick of the second hand. Each interval is widened by a pixel
     * on both sides so that the rounding of the steps can never cut a
     * pixel off; the coverage below decides what is really drawn. All of
     * it in 32 bits: a 64-bit division is thousands of cycles in software,
     * and the 1/256-pixel it would have kept is inside that margin. */
    int ry0 = box.y0 * 256 + 128 - ay;
    int across = absi(uy) >= 256, along = absi(ux) >= 256;
    int a_lo = 0, a_hi = 0, a_step = 0, t_lo = 0, t_hi = 0, t_step = 0;
    if (across) {
        int M = m * 16384, k = ry0 * ux;
        int lo = (k - M) / uy * 256, hi = (k + M) / uy * 256;
        if (lo > hi) { int t = lo; lo = hi; hi = t; }
        a_lo = ax * 256 + lo - 65536; a_hi = ax * 256 + hi + 65536;
        a_step = ux * 65536 / uy;
    }
    if (along) {
        int k = ry0 * uy;
        int lo = (-m * 16384 - k) / ux * 256, hi = ((len + m) * 16384 - k) / ux * 256;
        if (lo > hi) { int t = lo; lo = hi; hi = t; }
        t_lo = ax * 256 + lo - 65536; t_hi = ax * 256 + hi + 65536;
        t_step = -uy * 65536 / ux;
    }
    /* Moving one pixel right moves t and d by exactly this, before the
     * shift that brings them back to Q8. */
    int tdx = ux * 256, ddx = uy * 256;
    int fr = hw + 128, nr = hw - 128;
    u32 far2 = (u32)(fr * fr), near2 = nr > 0 ? (u32)(nr * nr) : 0;

    for (int py = box.y0; py < box.y1; py++) {
        int ry = py * 256 + 128 - ay;
        int x0 = box.x0, x1 = box.x1 - 1;
        if (across) {
            int lo = (a_lo - 32768) >> 16, hi = ((a_hi - 32768) >> 16) + 1;
            if (lo > x0) x0 = lo;
            if (hi < x1) x1 = hi;
            a_lo += a_step; a_hi += a_step;
        }
        if (along) {
            int lo = (t_lo - 32768) >> 16, hi = ((t_hi - 32768) >> 16) + 1;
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
        u16 *row = fb + py * SCR_W;
        int rx = x0 * 256 + 128 - ax;
        int T = rx * ux + ry * uy, SD = rx * uy - ry * ux;
        for (int px = x0; px <= x1; px++, T += tdx, SD += ddx) {
            int t = T >> 14, d = absi(SD >> 14);
            int cov;
            if (round) {
                int dist = d, e = t < 0 ? -t : t > len ? t - len : 0;
                /* In a round end the distance needs a square root, but only
                 * in the pixel-wide ring where it decides the coverage:
                 * inside it the pixel is covered and outside it is not. */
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
            if (cov) row[px] = blend(row[px], c, cov);
        }
    }
}

HOT void draw_stroke(u16 *fb, Rect clip, int ax, int ay, int bx, int by, int hw,
                     int round, u16 c)
{
    stroke(fb, clip, 0, 0, ax, ay, bx, by, hw, round, c, 256);
}

void mask_clear(Mask *m)
{
    for (int y = 0; y < SCR_H; y++) { m->lo[y] = SCR_W; m->hi[y] = -1; }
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

u16 moon_phase(u32 secs)
{
    /* CalendarPageView.drawMiniMoon: the mean synodic month from the new
     * moon of 6 January 2000, 18:14. Local seconds for UTC: an error of
     * hours, a fraction of a pixel on a moon this size. */
    const u32 SYNODIC = 2551443;                 /* 29.530588853 days */
    const u32 EPOCH = 497664;                    /* 5.76 days after 2000-01-01 */
    long long t = (long long)secs - EPOCH;
    long long m = t % SYNODIC;
    if (m < 0) m += SYNODIC;
    return (u16)(m * 65536 / SYNODIC);
}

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

/* ---- turned text ------------------------------------------------------ */

HOT void draw_text_turned(u16 *fb, Rect clip, int cx, int cy, const char *s, int scale,
                          u16 ang, u16 c, int alpha, int font)
{
    /* The glyphs, side by side, in a small bitmap of the text's cells. */
    enum { MAXC = 16 };
    const unsigned char *rows[MAXC];
    int n = 0;
    while (*s && n < MAXC) rows[n++] = font_rows(&s, font);
    int adv = font == FONT_3X5 ? 4 : 6, gw = adv - 1;
    int tw = n * adv - 1, th = font == FONT_3X5 ? 5 : 7;
    /* The text's own cells, flat: one bit a cell, so a sample is a shift.
     * Rows of up to 16 glyphs of 6 columns: 96 bits, three words. */
    u32 bits[7][3];
    for (int y = 0; y < th; y++) {
        bits[y][0] = bits[y][1] = bits[y][2] = 0;
        for (int k = 0; k < n; k++)
            for (int col = 0; col < gw; col++)
                if (rows[k][y] & ((1 << (gw - 1)) >> col)) {
                    int gx = k * adv + col;
                    bits[y][gx >> 5] |= 1u << (gx & 31);
                }
    }
    /* Every pixel of the turned box, back into the text's own axes, four
     * samples a pixel. The text's coordinates are a linear function of the
     * screen's, so they are stepped, never divided: Q16, a pixel of the
     * screen being (cos, sin) / scale of the text's. */
    int co = icos(ang) * 4 / scale, si = isin(ang) * 4 / scale;
    int half = (tw * scale / 2 + th * scale / 2 + 2);
    Rect box = rect_clip((Rect){cx - half, cy - half, cx + half + 1, cy + half + 1}, clip);
    if (rect_empty(box)) return;
    int ox = tw << 15, oy = th << 15;                  /* the text's centre, Q16 */
    int hco = co / 2, hsi = si / 2;                    /* half a pixel's step */
    /* At the box's first pixel's first sample, a quarter in. */
    int dx0 = box.x0 - cx, dy0 = box.y0 - cy;
    int u_row = dx0 * co + dy0 * si + (co + si) / 4 + ox;
    int v_row = -dx0 * si + dy0 * co + (co - si) / 4 + oy;
    int umax = tw << 16, vmax = th << 16;
    for (int py = box.y0; py < box.y1; py++, u_row += si, v_row += co) {
        /* Only the pixels whose samples can land on the text: where u and
         * v, linear along the row, are within it, a pixel to spare. Two
         * divisions a row, instead of four samples of every pixel of the
         * box, most of it empty. */
        int a = 0, b = box.x1 - box.x0;
        int lim[2][3] = {{u_row, co, umax}, {v_row, -si, vmax}};
        for (int k = 0; k < 2; k++) {
            int s0 = lim[k][0], st = lim[k][1], lo = -65536, hi = lim[k][2] + 65536;
            if (st == 0) { if (s0 < lo || s0 > hi) a = b; continue; }
            /* s0 + i * st within [lo, hi]. */
            int i0 = (lo - s0) / st, i1 = (hi - s0) / st;
            if (i0 > i1) { int t = i0; i0 = i1; i1 = t; }
            if (i0 - 1 > a) a = i0 - 1;
            if (i1 + 2 < b) b = i1 + 2;
        }
        if (a < 0) a = 0;
        if (a >= b) continue;
        int u = u_row + a * co, v = v_row - a * si;
        u16 *p = fb + py * SCR_W + box.x0 + a;
        for (int px = a; px < b; px++, p++, u += co, v -= si) {
            int lit = 0;
            for (int sy = 0; sy < 2; sy++)
                for (int sx = 0; sx < 2; sx++) {
                    int su = u + sx * hco + sy * hsi, sv = v - sx * hsi + sy * hco;
                    if ((unsigned)su >= (unsigned)umax || (unsigned)sv >= (unsigned)vmax) continue;
                    int gx = su >> 16;
                    lit += bits[sv >> 16][gx >> 5] >> (gx & 31) & 1;
                }
            if (lit) *p = blend(*p, c, lit * alpha >> 2);
        }
    }
}

/* ---- seven segments --------------------------------------------------- */

/* Segments a..g of each digit, as bits g f e d c b a. */
static const unsigned char SEG[10] = {
    0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F };

int segments_width(const char *s, int h)
{
    int w = h * 6 / 11, gap = h / 6 + 1, n = 0;
    for (; *s; s++) n += (*s == ':' ? h / 4 + gap : w + gap);
    return n - gap;
}

void draw_segments(u16 *fb, Rect clip, int x, int y, int h, const char *s,
                   u16 lit, u16 unlit)
{
    int w = h * 6 / 11, gap = h / 6 + 1;
    int hw = h * 256 / 18;               /* bar half-width, Q8 */
    int in = hw + 128;                   /* bars stop short of the corners */
    for (; *s; s++) {
        int X = x * 256, Y = y * 256, W = w * 256 - 256, H = h * 256 - 256;
        int M = Y + H / 2;
        if (*s == ':') {
            int cx = X + (h / 4) * 128;
            draw_stroke(fb, clip, cx, Y + H * 3 / 10, cx, Y + H * 3 / 10, hw, 1, lit);
            draw_stroke(fb, clip, cx, Y + H * 7 / 10, cx, Y + H * 7 / 10, hw, 1, lit);
            x += h / 4 + gap;
            continue;
        }
        int bits = (*s >= '0' && *s <= '9') ? SEG[*s - '0'] : *s == '-' ? 0x40 : 0;
        int xl = X + hw, xr = X + W - hw, yt = Y + hw, yb = Y + H - hw;
        int seg[7][4] = {
            {xl + in, yt, xr - in, yt},   /* a */
            {xr, yt + in, xr, M - in},    /* b */
            {xr, M + in, xr, yb - in},    /* c */
            {xl + in, yb, xr - in, yb},   /* d */
            {xl, M + in, xl, yb - in},    /* e */
            {xl, yt + in, xl, M - in},    /* f */
            {xl + in, M, xr - in, M},     /* g */
        };
        for (int i = 0; i < 7; i++) {
            u16 c = (bits >> i) & 1 ? lit : unlit;
            draw_stroke(fb, clip, seg[i][0], seg[i][1], seg[i][2], seg[i][3], hw, 1, c);
        }
        x += w + gap;
    }
}

/* A glyph's cell in the strip: its advance, with the glyph a pixel in from
 * the left so the antialiasing on that side is kept. */
static int seg_cell(int h) { return h * 6 / 11 + h / 6 + 1; }

int segments_strip_width(int h) { return 12 * seg_cell(h); }

void segments_cache(u16 *strip, int row, int h, u16 lit, u16 unlit, u16 bg)
{
    Rect all = {0, row, segments_strip_width(h), row + h};
    fill_rect(strip, all, bg);
    static const char G[] = "0123456789:-";
    for (int i = 0; i < 12; i++) {
        char one[2] = {G[i], 0};
        Rect cell = {i * seg_cell(h), row, (i + 1) * seg_cell(h), row + h};
        draw_segments(strip, cell, cell.x0 + 1, row, h, one, lit, unlit);
    }
}

HOT void segments_blit(u16 *fb, Rect clip, int x, int y, int h, const char *s,
                       const u16 *strip, int row)
{
    int w = h * 6 / 11, gap = h / 6 + 1, cell = seg_cell(h);
    for (; *s; s++) {
        int colon = *s == ':';
        int i = colon ? 10 : *s == '-' ? 11 : (*s >= '0' && *s <= '9') ? *s - '0' : -1;
        int adv = colon ? h / 4 + gap : w + gap;
        if (i >= 0) {
            /* The glyph sits a pixel in, so its cell starts a pixel left. */
            Rect dst = rect_clip((Rect){x - 1, y, x - 1 + adv, y + h}, clip);
            for (int py = dst.y0; py < dst.y1; py++) {
                const u16 *src = strip + (row + py - y) * SCR_W + i * cell + (dst.x0 - (x - 1));
                u16 *out = fb + py * SCR_W + dst.x0;
                for (int px = dst.x0; px < dst.x1; px++) *out++ = *src++;
            }
        }
        x += adv;
    }
}

/* ---- the dial --------------------------------------------------------- */

/* The polygon's apothem: half the distance between opposite edges. */
static int apothem(const Dial *d)
{
    if (!d->sides) return d->r;
    return (int)((long long)d->r * icos((u16)(32768 / d->sides)) >> 14);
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

/* What the face fill needs to know about the dial's edge, worked out once
 * per dial and not once per pixel: the first version divided to find each
 * edge's direction at every pixel, and a hexagon took six seconds. */
typedef struct {
    int r, lo2, hi2, ap, sides;
    int nx[12], ny[12];
} Edge;

static void edge_setup(Edge *e, const Dial *d)
{
    e->r = d->r;
    e->sides = d->sides;
    int lo = d->r - 512, hi = d->r + 512;
    e->lo2 = lo > 0 ? lo * lo : 0;       /* Q16: fits, a radius is < 32768 */
    e->hi2 = hi * hi;
    e->ap = apothem(d);
    for (int k = 0; k < d->sides && k < 12; k++) {
        u16 a = (u16)(k * 65536 / d->sides);
        /* Normal of edge k, measured clockwise from 12 o'clock. */
        e->nx[k] = isin(a);
        e->ny[k] = -icos(a);
    }
}

/* Signed distance of a point (Q8, relative to the centre) from the edge:
 * negative inside. All in 32 bits: a coordinate is under 64 pixels from
 * the centre and its square under 2^31. */
static int edge_distance(const Edge *e, int x, int y)
{
    if (!e->sides) {
        int d2 = x * x + y * y;
        if (d2 < e->lo2) return -1024;
        if (d2 > e->hi2) return 1024;
        return (int)isqrt((u32)d2) - e->r;
    }
    int best = -(1 << 30);
    for (int k = 0; k < e->sides; k++) {
        int dot = (x * e->nx[k] + y * e->ny[k]) >> 14;
        if (dot > best) best = dot;
    }
    return best - e->ap;
}

static void polar(const Dial *d, u16 a, int dist, int *x, int *y)
{
    *x = d->cx * 256 + (int)((long long)dist * isin(a) >> 14);
    *y = d->cy * 256 - (int)((long long)dist * icos(a) >> 14);
}

static const char *ROMAN[] = {
    "XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI" };

void dial_prerender(u16 *fb, const Dial *d)
{
    const Theme *t = d->theme;
    int r = d->r, ext = r + 512;
    Rect screen = {0, 0, SCR_W, SCR_H};
    Rect box = { (d->cx * 256 - ext) >> 8, (d->cy * 256 - ext) >> 8,
                 ((d->cx * 256 + ext) >> 8) + 1, ((d->cy * 256 + ext) >> 8) + 1 };
    box = rect_clip(box, screen);
    int rim_hw = r * 2 / 100 / 2 + 64;   /* the rim: r*0.02 wide, and never a hairline */

    /* Face and rim in one pass. */
    Edge edge;
    edge_setup(&edge, d);
    for (int py = box.y0; py < box.y1; py++)
        for (int px = box.x0; px < box.x1; px++) {
            int x = px * 256 + 128 - d->cx * 256, y = py * 256 + 128 - d->cy * 256;
            int sd = edge_distance(&edge, x, y);
            u16 *p = &fb[py * SCR_W + px];
            int face = clampi(128 - sd, 0, 256);
            if (face) *p = blend(*p, t->face, face);
            int rim = band_cover(absi(sd), rim_hw);
            if (rim) *p = blend(*p, t->rim, rim);
        }

    /* Ticks: minutes on a 12-hour dial, quarters on a 24-hour one. */
    int per_hour = d->hours == 12 ? 5 : 4, n = d->hours * per_hour;
    for (int i = 0; i < n; i++) {
        u16 a = (u16)(i * 65536 / n);
        int major = i % per_hour == 0;
        int b = boundary(d, a) * 97 / 100;
        int len = r * (major ? 80 : 45) / 1000;
        int hw = r * (major ? 18 : 8) / 1000 / 2 + 40;
        int x0, y0, x1, y1;
        polar(d, a, b - len, &x0, &y0);
        polar(d, a, b, &x1, &y1);
        draw_stroke(fb, screen, x0, y0, x1, y1, hw, 0, major ? t->tick : t->minor);
    }

    /* Numerals, upright, centred on their point. */
    if (d->numerals != NUM_NONE) {
        int gh = d->font == FONT_3X5 ? 5 : 7;
        for (int h = 0; h < d->hours; h++) {
            char buf[8];
            const char *s = buf;
            if (d->numerals == NUM_ROMAN && d->hours == 24) {
                /* Twenty-four Roman numerals do not fit round a dial of
                 * 150 pixels (XVIII is five letters): every third hour. */
                static const char *const ROMAN24[8] = {"XXIV", "III", "VI", "IX", "XII", "XV", "XVIII", "XXI"};
                if (h % 3) continue;
                s = ROMAN24[h / 3];
            } else if (d->numerals == NUM_ROMAN) s = ROMAN[h % 12];
            else {
                int v = d->hours == 12 ? (h ? h : 12) : h;
                if (v >= 10) { buf[0] = (char)('0' + v / 10); buf[1] = (char)('0' + v % 10); buf[2] = 0; }
                else { buf[0] = (char)('0' + v); buf[1] = 0; }
            }
            u16 a = (u16)(h * 65536 / d->hours);
            int w = text_width(s, d->font);
            /* The Android app puts numerals at 0.76 (or 0.68) of the
             * radius. Kept as a fixed inset from the edge instead, so that
             * on a polygon they stay clear of the ticks in the corners; and
             * a wide numeral at three or nine is moved in by half its
             * width, which a Roman VIII at 120 pixels needs. */
            int rad = boundary(d, a) - d->r * (d->hours == 12 ? 24 : d->font == FONT_3X5 ? 17 : 32) / 100;
            rad -= (w * 128) * absi(isin(a)) >> 14;
            int x, y;
            polar(d, a, rad, &x, &y);
            draw_text(fb, screen, ((x + 128) >> 8) - w / 2, ((y + 128) >> 8) - gh / 2,
                      s, d->font, t->numeral);
        }
    }

    dial_draw_label(fb, d);

    /* An alarm on the dial: a dot at its time, inside the ticks. */
    if (d->alarm_min >= 0) {
        u16 a = (u16)((d->alarm_min % (d->hours * 60)) * 65536 / (d->hours * 60));
        int x, y;
        polar(d, a, boundary(d, a) * 84 / 100, &x, &y);
        draw_stroke(fb, screen, x, y, x, y, r * 22 / 1000 + 64, 1, t->mark);
    }
}

/* The date window, where the Android dial prints it. */
Rect dial_label_rect(const Dial *d)
{
    int y = d->cy - (apothem(d) * 42 / 100 >> 8) - 3;
    Rect r = {d->cx - 24, y - 1, d->cx + 24, y + 8};
    return r;
}

void dial_draw_label(u16 *fb, const Dial *d)
{
    if (!d->label) return;
    Rect r = dial_label_rect(d);
    fill_rect(fb, r, d->theme->face);
    draw_text(fb, r, d->cx - text_width(d->label, FONT_5X7) / 2, r.y0 + 1,
              d->label, FONT_5X7, d->theme->numeral);
}

void dial_angles(const Dial *d, int sec_of_day, int frac_q16, int sweep, u16 out[3])
{
    int s = sec_of_day + d->offset_min * 60;
    s %= 86400;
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
    Rect screen = {0, 0, SCR_W, SCR_H};
    return rect_clip(b, screen);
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
    Rect screen = {0, 0, SCR_W, SCR_H};
    for (int h = 0; h < 3; h++) {
        if (!dial_has_hand(d, h)) continue;
        int x0, y0, x1, y1, hw;
        hand_ends(d, h, ang[h], &x0, &y0, &x1, &y1, &hw);
        stroke(fb, screen, 0, 0, x0, y0, x1, y1, hw, 1, hand_colour(d->theme, h), alpha);
    }
}

void dial_draw_mark(u16 *fb, const Dial *d, u16 ang, u16 c)
{
    /* A dot inside the rim, where the hour hand will point when it rings:
     * a round stroke of no length. */
    Rect screen = {0, 0, SCR_W, SCR_H};
    int x, y;
    polar(d, ang, apothem(d) * 88 / 100, &x, &y);
    stroke(fb, screen, 0, 0, x, y, x, y, 640, 1, c, 256);
}

void dial_draw_fast_scale(u16 *fb, const Dial *d)
{
    Rect screen = {0, 0, SCR_W, SCR_H};
    int r = apothem(d), hw = r * 12 / 1000 / 2;
    if (hw < 96) hw = 96;
    for (int i = 0; i < 10; i++) {
        u16 a = (u16)(i * 65536 / 10);
        int x0, y0, x1, y1;
        polar(d, a, r * 30 / 100, &x0, &y0);
        polar(d, a, r * 36 / 100, &x1, &y1);
        stroke(fb, screen, 0, 0, x0, y0, x1, y1, hw, 0, d->theme->decimal, 140);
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
    Rect screen = {0, 0, SCR_W, SCR_H};
    stroke(0, screen, 0, out, x0, y0, x1, y1, hw, 1, 0, 256);
}
