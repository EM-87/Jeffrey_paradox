/* charts.c — see charts.h. */
#include "charts.h"
#include "ringtab.h"
#include "shape.h"
#include "text.h"
#include "words.h"

/*   y  60..79   the figures
 *      84..93   what a countdown has run
 *      95..99   what is marked over the bar
 *     101..104  the bar
 *     106..108  the ruler, and 110..115 its names
 *     136..154  the signs, in the corners */
#define C CHART_C
#define FIGURES_Y 80
#define RAN_Y 94
#define MARKS_Y 95
#define BAR_X 34
#define BAR_W 92
#define BAR_Y 101
#define BAR_H 4
#define RULER_Y 106
#define NAMES_Y 116
#define SIGN_X 14
#define SIGN_Y 145
#define STAMP_Y 43

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

static void changed(Mask *out, Rect r) { if (out) mask_add_rect(out, r); }

/* ---- the rings --------------------------------------------------------------- */

static u16 ink_of(const Theme *t, int hand) { return hand == HAND_SECOND ? t->second : hand == HAND_MINUTE ? t->decimal : t->tick; }
static u16 unlit(const Theme *t) { return blend(PAGE_BG, t->minor, 80); }

/* The pixels of one between two angles, lit so far. */
static void ring_draw(u16 *fb, const Theme *t, int hand, int from, int to, int lit, Mask *out)
{
    u16 dark = unlit(t), light = blend(PAGE_BG, ink_of(t, hand), 245), tone[2][16];
    for (int i = 0; i < 16; i++) {
        tone[0][i] = blend(PAGE_BG, dark, i * 256 / 15);
        tone[1][i] = blend(PAGE_BG, light, i * 256 / 15);
    }
    int round = RING_ROUND[hand], a0 = from < 0 ? 0 : from >> 4, a1 = to >> 4;
    const u32 *p = RING_PIXELS + RING_AT[hand][a0 >> 6], *end = RING_PIXELS + RING_AT[hand][64];
    for (; p < end; p++) {
        int a = *p >> 16 & 4095;
        if (a < a0) continue;
        if (a > a1) break;
        unsigned at = *p & 0xFFFF, cover = *p >> 28;
        /* How much of a pixel along the ring it goes past this one. */
        int f = (lit - (a << 4)) * round >> 11;
        fb[at] = f <= 0 ? tone[0][cover] : f >= 32 ? tone[1][cover]
                 : blend(PAGE_BG, blend_spread(dark, spread(light), f), (int)cover * 256 / 15);
        if (!out) continue;
        int y = (int)(at / SCR_W), x = (int)at - y * SCR_W;
        if (x < out->lo[y]) out->lo[y] = (short)x;
        if (x > out->hi[y]) out->hi[y] = (short)x;
        if (y < out->y0) out->y0 = y;
        if (y >= out->y1) out->y1 = y + 1;
    }
}

static void ring_move(u16 *fb, const Theme *t, int hand, int was, int lit, Mask *out)
{
    if (was == lit) return;
    int px = 65536 / RING_ROUND[hand] + 16;
    ring_draw(fb, t, hand, (was < lit ? was : lit) - px, was < lit ? lit : was, lit, out);
}

/* The bead: what up and down wind, and by how much. */
static const u16 BEAD_R[3] = {870, 1090, 760};

static void bead_off(u16 *fb, Chart *c, Mask *out)
{
    if (rect_empty(c->box)) return;
    const u16 *s = c->under;
    for (int y = c->box.y0; y < c->box.y1; y++)
        for (int x = c->box.x0; x < c->box.x1; x++) fb[y * SCR_W + x] = *s++;
    changed(out, c->box);
    c->box = (Rect){0, 0, 0, 0};
}

static void bead_on(u16 *fb, Chart *c, const Theme *t, Mask *out)
{
    int hand = c->is.bead;
    if (hand < 0) return;
    u16 a = c->is.at[hand], ink = ink_of(t, hand);
    int x = C * 256 + (RING_OUT[hand] * isin(a) >> 14), y = C * 256 - (RING_OUT[hand] * icos(a) >> 14), r = BEAD_R[hand];
    c->box = rect_clip((Rect){(x >> 8) - BEAD_BOX / 2, (y >> 8) - BEAD_BOX / 2, (x >> 8) + BEAD_BOX / 2, (y >> 8) + BEAD_BOX / 2}, SCREEN);
    u16 *s = c->under;
    for (int j = c->box.y0; j < c->box.y1; j++)
        for (int i = c->box.x0; i < c->box.x1; i++) *s++ = fb[j * SCR_W + i];
    disc_put(fb, c->box, x, y, r * 17 / 10, ink, 60);
    disc_put(fb, c->box, x, y, r, ink, 256);
    disc_put(fb, c->box, x, y, r * 42 / 100, PAGE_BG, 256);
    changed(out, c->box);
}

/* ---- the bar --------------------------------------------------------------------- */

int chart_along(ms_t ms)
{
    if (ms < 0) ms = -ms;
    if (ms <= 1000) return 0;
    if (ms >= A_DAY_MS) return BAR_LONG;
    /* Its logarithm: the octave it is in, and how far into it, from the
     * table and between two of its entries. */
    u32 v = (u32)ms;
    int octave = 31;
    while (!(v >> 31)) { v <<= 1; octave--; }
    int i = (int)(v >> 26 & 31), part = (int)(v >> 18 & 255);
    int log = octave * 4096 + LOG2[i] + ((LOG2[i + 1] - LOG2[i]) * part >> 8);
    int x = (log - BAR_FIRST) * BAR_OCTAVE >> 12;
    return x < 0 ? 0 : x > BAR_LONG ? BAR_LONG : x;
}

#define BAR_LEFT (C * 256 - BAR_LONG / 2)        /* where a second is, Q8 */

/* Its columns from one to another, lit so far; its ends are round. */
static void bar_draw(u16 *fb, const Theme *t, int from, int to, int lit, Mask *out)
{
    static const u8 ENDS[2][BAR_H] = {{12, 29, 29, 12}, {29, 32, 32, 29}};
    u16 dark = unlit(t);
    u32 light = spread(blend(PAGE_BG, t->decimal, 245));
    from = clampi(from, 0, BAR_W);
    to = clampi(to, 0, BAR_W);
    if (from >= to) return;
    if (lit) lit += BAR_LEFT - BAR_X * 256;
    for (int i = from; i < to; i++) {
        u16 ink = blend_spread(dark, light, clampi((lit - i * 256 + 4) >> 3, 0, 32));
        int end = i < BAR_W - 1 - i ? i : BAR_W - 1 - i;
        for (int j = 0; j < BAR_H; j++)
            fb[(BAR_Y + j) * SCR_W + BAR_X + i] = end < 2 ? blend_spread(PAGE_BG, spread(ink), ENDS[end][j]) : ink;
    }
    changed(out, (Rect){BAR_X + from, BAR_Y, BAR_X + to, BAR_Y + BAR_H});
}

/* A pixel's width of ink, between two of them: a mark at x, Q8. */
static void notch(u16 *fb, int x, int y0, int y1, u16 c, int alpha)
{
    x -= 128;
    int i = x >> 8, f = x & 255;
    for (int y = y0; y < y1; y++) {
        u16 *p = fb + y * SCR_W + i;
        p[0] = blend(p[0], c, (256 - f) * alpha >> 8);
        p[1] = blend(p[1], c, f * alpha >> 8);
    }
}

static void ruler_draw(u16 *fb, const Theme *t)
{
    for (unsigned i = 0; i < sizeof BAR_NOTCHES / sizeof *BAR_NOTCHES; i++)
        notch(fb, BAR_LEFT + BAR_NOTCHES[i], RULER_Y, RULER_Y + 2, t->minor, 150);
    for (unsigned i = 0; i < sizeof BAR_NAMES / sizeof *BAR_NAMES; i++) {
        int x = BAR_LEFT + BAR_NAMES[i].x;
        notch(fb, x, RULER_Y, RULER_Y + 3, t->minor, 230);
        /* Under its notch; the first, from it on, for the ring is there. */
        text_put(fb, SCREEN, x - (i ? text_wide(&F_TINY, BAR_NAMES[i].name) / 2 : 128), NAMES_Y, BAR_NAMES[i].name, &F_TINY, INK_2, 256);
    }
}

/* What the reading is to be seen against: where each lap was taken; or, as a
 * wedge standing on the bar, not to be taken for one, what it was set to. */
static void marks_draw(u16 *fb, const ChartLook *l, const Theme *t, Mask *out)
{
    Rect r = {BAR_X - 2, MARKS_Y, BAR_X + BAR_W + 3, BAR_Y - 1};
    fill_rect(fb, r, PAGE_BG);
    changed(out, r);
    for (int i = 0; i < l->nlaps; i++)
        if (l->laps[i].ms >= 1000)
            notch(fb, BAR_LEFT + chart_along(l->laps[i].ms), r.y1 - 4, r.y1, l->laps[i].fake ? t->second : t->tick, 220);
    if (l->total < 1000) return;
    int x = BAR_LEFT + chart_along(l->total);
    for (int y = r.y0; y < r.y1; y++) {
        /* Its half width at the middle of the row. */
        int half = (2 * (r.y1 - y) - 1) * 72, from = x - half, to = x + half;
        for (int i = from >> 8; i <= (to - 1) >> 8; i++) {
            int a = i * 256 > from ? i * 256 : from, b = (i + 1) * 256 < to ? (i + 1) * 256 : to;
            u16 *p = fb + y * SCR_W + i;
            *p = blend(*p, t->tick, (b - a) * 220 >> 8);
        }
    }
}

/* ---- the figures, the signs and the stamp ----------------------------------------- */

/* A reading, in the middle: all of it, or from the first figure that is
 * another. Its sign, if it has one, hangs out at the left, in the little
 * that the ring leaves it there. */
static void figures(u16 *fb, char was[READING_LEN], const char *now, const Font *f, int y, u16 c, int alpha, Mask *out)
{
    if (str_same(was, now)) return;
    int minus = now[0] == '-', had = was[0] == '-', k = 0;
    const char *w = was + had, *n = now + minus;
    int wide = text_wide(f, n), left = (C * 256 - wide / 2) & ~63, old = text_wide(f, w), most = old > wide ? old : wide;
    /* Not so the small ones, which stand too close for one to be taken away
     * and leave all of the one before. */
    if (old == wide && f == &F_SEG_L) while (n[k] && n[k] == w[k]) k++;
    if (k && (n[k] & 0xC0) == 0x80) k--;
    char head[READING_LEN];
    for (int i = 0; i < k; i++) head[i] = n[i];
    head[k] = 0;
    int x = left + text_wide(f, head);
    Rect r = {((k ? x : C * 256 - most / 2) >> 8) - 1, y - f->cap - 4, ((C * 256 + most / 2) >> 8) + 2, y + 1};
    fill_rect(fb, r, PAGE_BG);
    text_put(fb, r, x, y, n + k, f, c, alpha);
    changed(out, r);
    if (minus || had) {
        int mid = y - f->cap / 2;
        r = (Rect){(left >> 8) - 7, mid - 2, (left >> 8) - 1, mid + 2};
        fill_rect(fb, r, PAGE_BG);
        if (minus) draw_stroke(fb, r, left - 7 * 256, mid * 256, left - 2 * 256, mid * 256, 243, 0, c);
        changed(out, r);
    }
    str_take(was, now);
}

static void ran_draw(u16 *fb, Chart *c, const ChartLook *l, const Theme *t, Mask *out)
{
    char now[READING_LEN] = "";
    if (l->ran >= 0) fmt_duration(now, l->ran);
    figures(fb, c->ran, now, &F_SEG_S, RAN_Y, t->decimal, 170, out);
}

static void sign_draw(u16 *fb, int right, int icon, const Theme *t, Mask *out)
{
    int x = right ? 2 * C - 1 - SIGN_X : SIGN_X;
    Rect r = {x - 9, SIGN_Y - 9, x + 10, SIGN_Y + 10};
    fill_rect(fb, r, PAGE_BG);
    changed(out, r);
    if (!icon) return;
    ring_put(fb, r, x * 256 + 128, SIGN_Y * 256 + 128, 2150, 128, t->minor, 200);
    icon_put(fb, r, x, SIGN_Y, icon, &F_ICON, icon == ICON_PAUSE ? t->second : icon == ICON_PLAY ? t->decimal : t->tick, 256);
}

static void stamp_draw(u16 *fb, int alpha, const Theme *t, Mask *out)
{
    /* Between the figures and the rings, and nothing of them. */
    for (int y = STAMP_Y - 14; y < FIGURES_Y - F_SEG_L.cap - 4; y++) {
        int dy = C - y, half = (int)isqrt((u32)(58 * 58 - dy * dy));
        Rect r = {C - half, y, C + half, y + 1};
        fill_rect(fb, r, PAGE_BG);
        changed(out, r);
    }
    if (alpha) icon_put(fb, SCREEN, C, STAMP_Y, T(ENGRAVED_CHEATER_S, ENGRAVED_CHEATER_S_EN), &F_ENGRAVED, t->second, alpha);
}

/* ---- all of it --------------------------------------------------------------------- */

void chart_draw(u16 *fb, Chart *c, const ChartLook *l, const Theme *t)
{
    char now[READING_LEN];
    fill_rect(fb, SCREEN, PAGE_BG);
    c->is = *l;
    c->box = (Rect){0, 0, 0, 0};
    c->reading[0] = c->ran[0] = 0;
    for (int h = 0; h < 3; h++) ring_draw(fb, t, h, 0, 65535, l->at[h], 0);
    c->bar = chart_along(l->ms);
    bar_draw(fb, t, 0, BAR_W, c->bar, 0);
    ruler_draw(fb, t);
    marks_draw(fb, l, t, 0);
    stamp_draw(fb, l->stamp, t, 0);
    fmt_duration(now, l->ms);
    figures(fb, c->reading, now, &F_SEG_L, FIGURES_Y, t->decimal, 256, 0);
    ran_draw(fb, c, l, t, 0);
    sign_draw(fb, 0, l->back, t, 0);
    sign_draw(fb, 1, l->start, t, 0);
    bead_on(fb, c, t, 0);
}

void chart_move(u16 *fb, Chart *c, const ChartLook *l, const Theme *t, Mask *out)
{
    char now[READING_LEN];
    ChartLook was = c->is;
    int turned = l->ms != was.ms || l->bead != was.bead;
    for (int h = 0; h < 3; h++) turned |= l->at[h] != was.at[h];
    /* The bead lies over it all, and its box over the figures' too. */
    if (turned) bead_off(fb, c, out);
    fmt_duration(now, l->ms);
    figures(fb, c->reading, now, &F_SEG_L, FIGURES_Y, t->decimal, 256, out);
    ran_draw(fb, c, l, t, out);
    int bar = chart_along(l->ms);
    if (bar != c->bar) {
        bar_draw(fb, t, ((bar < c->bar ? bar : c->bar) >> 8) - 1, ((bar < c->bar ? c->bar : bar) >> 8) + 3, bar, out);
        c->bar = bar;
    }
    if (l->nlaps != was.nlaps || l->total != was.total) marks_draw(fb, l, t, out);
    if (l->stamp != was.stamp) stamp_draw(fb, l->stamp, t, out);
    for (int h = 0; h < 3; h++) ring_move(fb, t, h, was.at[h], l->at[h], out);
    if (l->back != was.back) sign_draw(fb, 0, l->back, t, out);
    if (l->start != was.start) sign_draw(fb, 1, l->start, t, out);
    c->is = *l;
    if (turned) bead_on(fb, c, t, out);
}

/* ---- beside it --------------------------------------------------------------------- */

#define LAP_X 186
#define LAP_Y 33
#define LAP_STEP 13

Rect chart_laps_rect(void)
{
    return (Rect){2 * C + 1, LAP_Y - 13, SCR_W, LAP_Y + LAP_STEP * (CHART_LAPS - 1) + 2};
}

void chart_draw_laps(u16 *fb, const Lap *laps, int nlaps, const Theme *t)
{
    Rect r = chart_laps_rect();
    fill_rect(fb, r, PAGE_BG);
    int alpha = 220;
    for (int i = 0; i < CHART_LAPS && i < nlaps; i++, alpha = alpha * 88 / 100) {
        const Lap *l = &laps[nlaps - 1 - i];
        char buf[READING_LEN], n[8];
        int y = LAP_Y + LAP_STEP * i, x = LAP_X * 256;
        *w_num(n, nlaps - i) = 0;
        text_put(fb, r, (LAP_X - 6) * 256 - text_wide(&F_TINY, n), y - 2, n, &F_TINY, INK_2, alpha);
        fmt_duration(buf, l->ms);
        if (buf[0] == '-') x -= text_wide(&F_SEG_S, "-");
        text_put(fb, r, x, y, buf, &F_SEG_S, l->fake ? t->second : t->decimal, alpha);
    }
}
