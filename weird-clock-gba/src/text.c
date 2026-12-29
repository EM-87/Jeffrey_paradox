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
    int i = code - f->codes[0], lo = 0, hi = f->n;
    if (i >= 0 && i < f->n && f->codes[i] == code) return i;
    /* They are in order: by halves. */
    while (lo < hi) {
        int mid = (lo + hi) >> 1;
        if (f->codes[mid] == code) return mid;
        if (f->codes[mid] < code) lo = mid + 1;
        else hi = mid;
    }
    return -1;
}

/* A coverage of 0 to 15 as a share of 32, for blend_spread. */
static const u8 SHARE[16] = {0, 2, 4, 6, 9, 11, 13, 15, 17, 19, 21, 23, 26, 28, 30, 32};

HOT static void blit(u16 *fb, const u8 *src, int stride, Rect at, int sx, const u8 *share, u32 c)
{
    u32 ink = spread((u16)c);
    int w = at.x1 - at.x0;
    u16 *row = fb + at.y0 * SCR_W + at.x0;
    for (int y = at.y0; y < at.y1; y++, src += stride, row += SCR_W) {
        for (int x = 0; x < w; x++) {
            int k = x + sx, a = src[k >> 1];
            a = k & 1 ? a >> 4 : a & 15;
            if (!a) continue;
            int t = share[a];
            row[x] = t == 32 ? (u16)c : blend_spread(row[x], ink, t);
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

#ifndef __arm__
/* ---- watched, for the tests ------------------------------------------------ */

int text_cuts, text_overs, text_faint = TEXT_CLEAR;
char text_bad[2][80], text_faintest[80];
/* What the last lines left on each of two screens: a pixel that still has
 * the colour that one of them gave it is that one's. */
static struct Left { const u16 *fb; int line; u16 is; } left_by[2][SCR_W * SCR_H];
static char lines[256][80];
static int line, cut_line = -1, over_line;
/* Of the middle of the strokes of the last line: the light there was, that
 * of the letters, and how many pixels. */
static double lit_under, lit_ink;
static int lit_of;

/* How much light a colour gives, 0 to 1. */
static double light_of(u16 c)
{
    double v[3], sum = 0;
    static const double OF[3] = {0.2126, 0.7152, 0.0722};
    for (int i = 0; i < 3; i++) {
        v[i] = (c >> 5 * i & 31) / 31.0;
        sum += OF[i] * v[i] * v[i] * (0.8 + 0.2 * v[i]);
    }
    return sum;
}

/* The last line is whole: how well it can be told from what it is on. */
static void weigh(void)
{
    if (lit_of) {
        double a = lit_under / lit_of + 0.05, b = lit_ink / lit_of + 0.05;
        int is = (int)(100 * (a > b ? a / b : b / a));
        if (is < text_faint) {
            text_faint = is;
            for (int i = 0; i < 80; i++) text_faintest[i] = lines[line & 255][i];
        }
    }
    lit_under = lit_ink = lit_of = 0;
}

int text_clarity(void)
{
    weigh();
    int is = text_faint;
    text_faint = TEXT_CLEAR;
    return is;
}

void text_forget(void) { weigh(); line += 1000; }

static void begin(const char *s)
{
    int n = 0;
    weigh();
    line++;
    for (; s[n] && n < 79; n++) lines[line & 255][n] = s[n];
    lines[line & 255][n] = 0;
}

static struct Left *left_at(const u16 *fb, int i)
{
    static const u16 *screen[2];
    int k = screen[1] == fb;
    if (screen[k] != fb) { screen[1] = screen[0]; screen[0] = fb; }
    return &left_by[k][i];
}

static void bad(int k, int other)
{
    for (int i = 0; i < 80; i++) { text_bad[0][i] = lines[line & 255][i]; text_bad[1][i] = k ? lines[other & 255][i] : 0; }
}

static void cut(void)
{
    if (cut_line == line) return;
    cut_line = line;
    text_cuts++;
    bad(0, 0);
}

void text_cut(const char *s)
{
    begin(s);
    cut();
}

/* A letter about to be put, and once it has been. */
static void watch(const u16 *fb, Rect clip, int x, int y, const Glyph *g, int put)
{
    const u8 *src = FONT_COVER + g->off;
    int stride = (g->w + 1) >> 1, on = 0, other = 0, out = 0;
    for (int j = 0; j < g->h; j++, src += stride)
        for (int i = 0; i < g->w; i++) {
            int a = i & 1 ? src[i >> 1] >> 4 : src[i >> 1] & 15, px = x + g->x + i, py = y - g->y + j;
            if (a < 5) continue;
            if (py < clip.y0 || py >= clip.y1 || py < 0 || py >= SCR_H) continue;
            if (px < clip.x0 || px >= clip.x1 || px < 0 || px >= SCR_W) { out++; continue; }
            struct Left *l = left_at(fb, py * SCR_W + px);
            u16 is = fb[py * SCR_W + px];
            if (a > 9) {
                if (put) lit_ink += light_of(is);
                else { lit_under += light_of(is); lit_of++; }
            }
            if (put) *l = (struct Left){fb, line, is};
            else if (l->fb == fb && l->is == is && l->line != line && line - l->line < 200) { on++; other = l->line; }
        }
    if (put) return;
    if (out) cut();
    if (on > 1 && over_line != line) { over_line = line; text_overs++; bad(1, other); }
}
#else
#define begin(s) (void)0
#define watch(fb, clip, x, y, g, put) (void)0
#endif

int text_wide(const Font *f, const char *s)
{
    int w = 0, code;
    while ((code = utf8_next(&s)) != 0) {
        int i = find(f, code);
        if (i >= 0) w += f->adv[i];
    }
    return w * 4;
}

/* A line, or some more of one. */
static int put_on(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int alpha)
{
    u8 mine[16];
    const u8 *share = shares(mine, alpha);
    int code, step = 256 / f->phases, half = step / 2;
    while ((code = utf8_next(&s)) != 0) {
        int i = find(f, code);
        if (i < 0) continue;
        int at = x + half;
        const Glyph *g = &f->glyphs[i * f->phases + ((at & 255) / step)];
        watch(fb, clip, at >> 8, y, g, 0);
        put_glyph(fb, clip, at >> 8, y, g, c, share);
        watch(fb, clip, at >> 8, y, g, 1);
        x += f->adv[i] * 4;
    }
    return x;
}

int text_put(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int alpha)
{
    begin(s);
    return put_on(fb, clip, x, y, s, f, c, alpha);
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
    begin(s);
#ifndef __arm__
    cut();
#endif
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
        at = put_on(fb, clip, at, y, one, f, c, 256);
    }
    put_on(fb, clip, at, y, "…", f, c, 256);
}

const char *text_break(const Font *f, const char *s, int room, const char **next)
{
    const char *p = s, *space = 0;
    int left = room * 256;
    while (*p) {
        const char *was = p;
        int code = utf8_next(&p), i = find(f, code);
        if (code == ' ') space = was;
        if (i >= 0) left -= f->adv[i] * 4;
        /* A space may hang out of the line: there is nothing of it to see. */
        if (left >= 0 || code == ' ') continue;
        /* At the last space; or in the middle of a word as long as the line. */
        const char *end = space ? space : was > s ? was : p;
        for (*next = end; **next == ' ';) ++*next;
        return end;
    }
    *next = 0;
    return p;
}

int text_lines(const Font *f, const char *s, int room)
{
    int n = 0;
    while (s) { text_break(f, s, room, &s); n++; }
    return n;
}

int text_wrap(u16 *fb, Rect clip, int x, int y, const char *s, const Font *f, u16 c, int room, int leading, int most, int mid)
{
    char part[100];
    int n = 0;
    while (s && n < most) {
        const char *next, *end = text_break(f, s, room, &next);
        int k = 0;
        /* The last there is room for has all that is left, to be cut. */
        if (next && n == most - 1) while (*end) end++;
        while (s + k < end && k < (int)sizeof part - 1) { part[k] = s[k]; k++; }
        part[k] = 0;
        int w = text_px(f, part);
        text_fit(fb, clip, mid ? x - (w < room ? w : room) / 2 : x, y + leading * n, part, f, c, room);
        s = next;
        n++;
    }
    return n;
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

/* ---- leaning ---------------------------------------------------------------- */

void numeral_turned(u16 *fb, Rect clip, int cx, int cy, const char *s, u16 ang, u16 c)
{
    static const char LETTER[] = "IVX";
    int co = icos(ang), si = isin(ang), wide = 0;
    int k = (((short)ang + 16384) * RING_TURNS + 16384) >> 15;
    if (k < 0) k = 0;
    if (k > RING_TURNS) k = RING_TURNS;
    for (const char *p = s; *p; p++) wide += RING_ADV[*p == LETTER[0] ? 0 : *p == LETTER[1] ? 1 : 2];
    int along = -wide / 2;
    for (; *s; s++) {
        int i = *s == LETTER[0] ? 0 : *s == LETTER[1] ? 1 : 2, at = along + RING_ADV[i] / 2;
        /* To the half pixel. */
        int x = cx + (at * co >> 14) + 64, y = cy + (at * si >> 14) + 64;
        put_glyph(fb, clip, x >> 8, y >> 8, &RING_GLYPHS[i][k][(y >> 7 & 1) << 1 | (x >> 7 & 1)], c, SHARE);
        along += RING_ADV[i];
    }
}
