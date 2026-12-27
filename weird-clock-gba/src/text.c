/* text.c — see text.h. */
#include "text.h"
#include "fonttab.h"

extern const u8 FONT_COVER[];            /* assets/fonts.bin, by fonts.S */

int utf8_next(const char **s)
{
    const unsigned char *p = (const unsigned char *)*s;
    int c = *p;
    if (!c) return 0;
    p++;
    int more = c >= 0xF0 ? 3 : c >= 0xE0 ? 2 : c >= 0xC0 ? 1 : 0;
    if (more) c &= 0x3F >> more;
    while (more-- && (*p & 0xC0) == 0x80) c = c << 6 | (*p++ & 0x3F);
    *s = (const char *)p;
    return c;
}

/* Where a character is in a face, or -1. The printable ASCII comes first,
 * whole, in the faces that have it, and there it is a subtraction. */
static int find(const Font *f, int code)
{
    int i = code - f->codes[0];
    if (i >= 0 && i < f->n && f->codes[i] == code) return i;
    for (i = 0; i < f->n; i++) if (f->codes[i] == code) return i;
    return -1;
}

/* A coverage of 0 to 15 as a share of 32, for the blend of all three
 * channels in one multiplication: red and blue in the low half of a word
 * and green in the high one, five free bits over each. */
static const u8 SHARE[16] = {0, 2, 4, 6, 9, 11, 13, 15, 17, 19, 21, 23, 26, 28, 30, 32};
#define SPREAD 0x03E07C1Fu

HOT static void blit(u16 *fb, const u8 *src, int stride, Rect at, int sx, const u8 *share, u32 c)
{
    u32 ink = (c | c << 16) & SPREAD;
    int w = at.x1 - at.x0;
    u16 *row = fb + at.y0 * SCR_W + at.x0;
    for (int y = at.y0; y < at.y1; y++, src += stride, row += SCR_W) {
        for (int x = 0; x < w; x++) {
            int k = x + sx, a = src[k >> 1];
            a = k & 1 ? a >> 4 : a & 15;
            if (!a) continue;
            u32 t = share[a];
            if (t == 32) { row[x] = (u16)c; continue; }
            u32 d = row[x];
            d = (d | d << 16) & SPREAD;
            d = (d + (((ink - d) * t) >> 5)) & SPREAD;
            row[x] = (u16)(d | d >> 16);
        }
    }
}

static void put_glyph(u16 *fb, Rect clip, int x, int y, const Glyph *g, u16 c, const u8 *share)
{
    if (!g->w) return;
    int x0 = x + g->x, y0 = y - g->y;
    Rect at = rect_clip((Rect){x0, y0, x0 + g->w, y0 + g->h}, clip);
    if (rect_empty(at)) return;
    int stride = (g->w + 1) >> 1;
    blit(fb, FONT_COVER + g->off + (at.y0 - y0) * stride, stride, at, at.x0 - x0, share, c);
}

/* The faces' shares, or those times an alpha. */
static const u8 *shares(u8 mine[16], int alpha)
{
    if (alpha >= 256) return SHARE;
    for (int i = 0; i < 16; i++) mine[i] = (u8)((SHARE[i] * alpha + 128) >> 8);
    return mine;
}

int text_wide(const Font *f, const char *s)
{
    int w = 0, code;
    while ((code = utf8_next(&s)) != 0) {
        int i = find(f, code);
        if (i >= 0) w += f->adv[i];
    }
    return w * 4;
}

int text_put(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int alpha)
{
    u8 mine[16];
    const u8 *share = shares(mine, alpha);
    int code, step = 256 / f->phases, half = step / 2;
    while ((code = utf8_next(&s)) != 0) {
        int i = find(f, code);
        if (i < 0) continue;
        int at = x + half;
        put_glyph(fb, clip, at >> 8, y, &f->glyphs[i * f->phases + ((at & 255) / step)], c, share);
        x += f->adv[i] * 4;
    }
    return x;
}

void text_left(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c)
{
    text_put(fb, clip, x * 256, y, s, f, c, 256);
}

void text_mid(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c)
{
    text_put(fb, clip, x * 256 - text_wide(f, s) / 2, y, s, f, c, 256);
}

void text_right(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c)
{
    text_put(fb, clip, x * 256 - text_wide(f, s), y, s, f, c, 256);
}

void text_fit(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int room)
{
    if (text_px(f, s) <= room) { text_left(fb, clip, x, y, s, f, c); return; }
    int left = room * 256 - text_wide(f, "…"), at = x * 256;
    char one[5];
    while (*s) {
        const char *was = s;
        utf8_next(&s);
        int n = 0;
        while (was + n < s && n < 4) { one[n] = was[n]; n++; }
        one[n] = 0;
        left -= text_wide(f, one);
        if (left < 0) break;
        at = text_put(fb, clip, at, y, one, f, c, 256);
    }
    text_put(fb, clip, at, y, "…", f, c, 256);
}

void icon_put(u16 *fb, Rect clip, int cx, int cy, int icon, const Font *f, u16 c, int alpha)
{
    int i = find(f, icon);
    if (i < 0) return;
    u8 mine[16];
    /* An icon's box is as wide as it is told and as tall as the face. */
    int x = cx - (f->adv[i] >> 7), y = cy - f->cap / 2 + f->cap;
    put_glyph(fb, clip, x, y, &f->glyphs[i], c, shares(mine, alpha));
}

/* ---- handed out ---------------------------------------------------------- */

static void plot_glyph(TextPlot plot, void *to, int x, int y, const Glyph *g)
{
    const u8 *src = FONT_COVER + g->off;
    int stride = (g->w + 1) >> 1;
    for (int j = 0; j < g->h; j++, src += stride)
        for (int i = 0; i < g->w; i++) {
            int a = src[i >> 1];
            a = i & 1 ? a >> 4 : a & 15;
            if (a) plot(to, x + g->x + i, y - g->y + j, a);
        }
}

int text_plot(TextPlot plot, void *to, int x, int y, const char *s, const Font *f)
{
    int code, step = 256 / f->phases, half = step / 2;
    while ((code = utf8_next(&s)) != 0) {
        int i = find(f, code);
        if (i < 0) continue;
        int at = x + half;
        plot_glyph(plot, to, at >> 8, y, &f->glyphs[i * f->phases + ((at & 255) / step)]);
        x += f->adv[i] * 4;
    }
    return x;
}

void icon_plot(TextPlot plot, void *to, int cx, int cy, int icon, const Font *f)
{
    int i = find(f, icon);
    if (i < 0) return;
    plot_glyph(plot, to, cx - (f->adv[i] >> 7), cy - f->cap / 2 + f->cap, &f->glyphs[i]);
}

/* ---- turned ---------------------------------------------------------------- */

/* The coverage of a glyph at (u, v), Q8 pixels of its own box, between its
 * four nearest: 0 to 15 * 256. */
static int sample(const Glyph *g, int u, int v)
{
    int x = (u - 128) >> 8, y = (v - 128) >> 8, fx = (u - 128) & 255, fy = (v - 128) & 255;
    int stride = (g->w + 1) >> 1, sum = 0;
    for (int j = 0; j < 2; j++) {
        int yy = y + j;
        if (yy < 0 || yy >= g->h) continue;
        const u8 *row = FONT_COVER + g->off + yy * stride;
        for (int i = 0; i < 2; i++) {
            int xx = x + i;
            if (xx < 0 || xx >= g->w) continue;
            int a = row[xx >> 1];
            a = xx & 1 ? a >> 4 : a & 15;
            sum += a * (i ? fx : 256 - fx) * (j ? fy : 256 - fy) >> 8;
        }
    }
    return sum;
}

void text_turned(u16 *fb, Rect clip, int cx, int cy, const char *s, const Font *f,
                 int scale, u16 ang, u16 c, int alpha)
{
    int co = icos(ang), si = isin(ang);
    int along = -text_wide(f, s) / 2, code;              /* Q8 of the face's pixels */
    int middle = f->cap * 128;                           /* above the baseline */
    while ((code = utf8_next(&s)) != 0) {
        int i = find(f, code);
        if (i < 0) continue;
        const Glyph *g = &f->glyphs[i * f->phases];
        if (g->w) {
            /* The glyph's box, in the line's own axes from its middle; its
             * centre on the screen; and a square there that holds it. */
            int bx = along + g->x * 256, by = middle - g->y * 256;
            int mx = (bx + g->w * 128) * scale / 256, my = (by + g->h * 128) * scale / 256;
            int sx = cx + (int)(((long long)mx * co - (long long)my * si) >> 14);
            int sy = cy + (int)(((long long)mx * si + (long long)my * co) >> 14);
            int reach = ((g->w + g->h) * scale >> 1) / 256 + 2;
            Rect box = rect_clip((Rect){(sx >> 8) - reach, (sy >> 8) - reach,
                                        (sx >> 8) + reach + 1, (sy >> 8) + reach + 1}, clip);
            int inv = 65536 / scale;                     /* Q8 */
            for (int y = box.y0; y < box.y1; y++)
                for (int x = box.x0; x < box.x1; x++) {
                    /* Four samples a pixel, turned back into the glyph. */
                    int sum = 0;
                    for (int k = 0; k < 4; k++) {
                        int dx = x * 256 + 64 + (k & 1) * 128 - sx, dy = y * 256 + 64 + (k >> 1) * 128 - sy;
                        int u = ((dx * (co >> 4) + dy * (si >> 4)) >> 10) * inv >> 8;
                        int v = ((-dx * (si >> 4) + dy * (co >> 4)) >> 10) * inv >> 8;
                        u += g->w * 128;
                        v += g->h * 128;
                        if (u < 0 || v < 0 || u >= g->w * 256 || v >= g->h * 256) continue;
                        sum += sample(g, u, v);
                    }
                    if (sum) {
                        u16 *p = &fb[y * SCR_W + x];
                        *p = blend(*p, c, (sum / 60) * alpha >> 8);
                    }
                }
        }
        along += f->adv[i] * 4;
    }
}

void text_arc(u16 *fb, Rect clip, int cx, int cy, int r, const char *s, const Font *f,
              int scale, u16 c, int alpha)
{
    int along = -text_wide(f, s) / 2;
    /* 65536 a turn: 10430 a radian. */
    int per = 10430 * scale / 256;
    while (*s) {
        const char *from = s;
        char one[5];
        int n = 0;
        if (!utf8_next(&s)) break;
        while (from < s && n < 4) one[n++] = *from++;
        one[n] = 0;
        int wide = text_wide(f, one);
        u16 a = (u16)((along + wide / 2) * per / r);
        text_turned(fb, clip, cx + (r * isin(a) >> 14), cy - (r * icos(a) >> 14), one, f, scale, a, c, alpha);
        along += wide;
    }
}
