/* digital.c — see digital.h. */
#include "digital.h"
#include "digitab.h"
#include "mechtab.h"
#include "save.h"
#include "shape.h"
#include "text.h"
#include "words.h"

extern const u8 DIGIT_PIX[];                     /* fonts.S */

static const int CHANGE_MS[DSTYLES] = {540, 340, 640, 520};
static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* By night, light; by day, ink. */
u16 digital_ink(int ink)
{
    static const u16 INK_OF[2][INKS] = {
        {HEX(0x00E5FF), HEX(0xF4F6FB), HEX(0x74E39A), HEX(0xFF3B30), HEX(0xFF6A1E)},
        {HEX(0x007C9E), HEX(0x1B1E28), HEX(0x2E7D32), HEX(0xD32F2F), HEX(0xC25400)}};
    return INK_OF[DAYLIT][ink];
}

/* ---- the places ------------------------------------------------------------
 *
 * Bars, the app's, on a phone on its side (240 by 160 of it): a cell 43
 * pixels by 78, a gap of 0.28 of it between two digits, 26 pixels round the
 * colon; the line under it a third of a digit lower. Rounded so that both
 * halves are the same and every bar's edge is on a pixel's. Type, as large
 * as there is room for, and its cards almost touching; and when there are
 * cities under them, cards and drums smaller. */

typedef struct { u8 w, h, y; u8 x[4]; } Row;
/* The time; the seconds. Bars from the middle of one upright to the middle
 * of the other, all the rest from edge to edge. */
static const Row BARS = {43, 78, 18, {9, 64, 133, 188}}, BARS_SECS = {18, 34, 116, {189, 213}};
static const Row WIDE = {51, 92, 10, {6, 61, 128, 183}}, WIDE_SECS = {20, 34, 113, {191, 214}};
static const Row LESS = {46, 80, 4, {15, 65, 129, 179}}, LESS_SECS = {20, 34, 88, {182, 205}};
static const Row PLAIN = {51, 80, 4, {6, 61, 128, 183}}, PLAIN_SECS = {20, 34, 88, {191, 214}};
#define COLON_X 120
/* The alarm's, and a city's: a number 10 pixels wide and 18 high, four of
 * them and their colon. The cities' are closer, so that four of those are
 * four and not one line: bars, which are half outside, less than the rest. */
#define LOW_H 18
typedef struct { u8 at[4]; u8 wide; } Low;
static const Low ALARM = {{0, 13, 30, 43}, 53}, CITY = {{0, 11, 26, 37}, 47}, CITY_BARS = {{0, 12, 27, 39}, 49};
#define NEXT_X 104
#define NEXT_Y 123
#define CITY_Y 139
#define CITY_WIDE 60

/* Whether there are cities under it: how much further up the time is, if it
 * is bars, and the rest. Lamps go as far as their glow is off the screen, so
 * that what is under them is clear of it. */
static int cities_under, up_time, up_rest;

static Row place(int style, int i, int *k)
{
    Row r;
    *k = i < 4 ? i : i - 4;
    if (style == DS_SEGMENT) {
        r = i < 4 ? BARS : BARS_SECS;
        r.y = (u8)(r.y - (i < 4 ? up_time : up_rest));
        return r;
    }
    if (!cities_under) return i < 4 ? WIDE : WIDE_SECS;
    return style == DS_PLAIN ? i < 4 ? PLAIN : PLAIN_SECS : i < 4 ? LESS : LESS_SECS;
}

/* How far out of its card a leaf comes at its nearest, from an eye that is
 * so many of its heights away. */
#define EYE 5
#define LEANS(w) ((w) * 6 / 100 + 1)

/* The bars' pictures: lamps by night. */
static const DigitSet *bars(int i)
{
    return i < 4 ? DAYLIT ? &SEG_BIG : &NEON_BIG : DAYLIT ? &SEG_MID : &NEON_MID;
}

Rect digital_cell(const Digital *d, int i)
{
    int k;
    Row r = place(d->style, i, &k);
    int x = r.x[k], out = d->style == DS_CARD ? LEANS(r.w) : 0;
    if (d->style == DS_SEGMENT) {
        const DigitSet *s = bars(i);
        int y = r.y - s->y;
        return (Rect){x - s->x, y < 0 ? 0 : y, x - s->x + s->w, y + s->h};
    }
    return (Rect){x - out, r.y, x + r.w + out, r.y + r.h};
}

Rect digital_note_rect(void) { Rect r = {0, 114 - up_rest, 180, 152 - up_rest}; return r; }
Rect digital_city_rect(int i, int n)
{
    int x = (SCR_W - n * CITY_WIDE) / 2 + i * CITY_WIDE;
    return (Rect){x, CITY_Y - 11, x + CITY_WIDE, SCR_H};
}

/* ---- the tables ---------------------------------------------------------- */

static int interp(const int *t, int at, int of)
{
    if (at <= 0) return t[0];
    if (at >= of) return t[MECH_STEPS];
    int u = (int)((long long)at * MECH_STEPS * 256 / of);
    int i = u >> 8, f = u & 255;
    return t[i] + ((t[i + 1] - t[i]) * f >> 8);
}

int digital_leaf_angle(int t, int of) { return interp(LEAF, t, of); }
int digital_drum_turn(int t, int of) { return interp(DRUM, t, of); }
int digital_sweep(int t, int of) { return interp(SWEEP, t, of); }

/* What the numbers are drawn in: sixteen colours; and a card's or a drum's
 * a row, twice, for the even columns and the odd, because their light runs
 * from one shade to the next over a dozen rows and five bits are bands: the
 * time's, the seconds' and the small ones'. */
static u16 flat[16];
static u16 lit_c, card_c[3];                      /* the numbers'; a card's r, g, b */
#define MID_ROWS 34
static u16 row_pal[92 + MID_ROWS + LOW_H + 1][32] EWRAM_BSS;
#define MID_PAL (row_pal + 92)
#define LOW_PAL (row_pal + 92 + MID_ROWS)

/* ---- the colours ------------------------------------------------------------ */

static int up8(int v5) { return v5 << 3 | v5 >> 2; }

/* toned: towards white by a share of 100, or towards black. */
static int toned(int v, int by) { return by >= 0 ? v + (255 - v) * by / 100 : v * (100 + by) / 100; }

/* A row's thirty-two colours: paper (r, g, b, of 255) with ink on it, both
 * under a light of 256 and with a gleam of 255 over them. */
static void light_row(u16 pal[32], const int paper[3], int light, int gleam, int y)
{
    /* Two by two: an eighth, five, seven and three eighths of a step. */
    static const u8 DITHER[4] = {1, 5, 7, 3};
    int ink[3] = {(lit_c & 31) << 3, (lit_c >> 5 & 31) << 3, (lit_c >> 10 & 31) << 3};
    for (int odd = 0; odd < 2; odd++) {
        int d = DITHER[(y & 1) * 2 + odd];
        for (int k = 0; k < 16; k++) {
            int c[3];
            for (int j = 0; j < 3; j++) {
                int v = ((paper[j] * (15 - k) + ink[j] * k) * light >> 8) / 15 + gleam;
                v = (v + d) >> 3;
                c[j] = v > 31 ? 31 : v;
            }
            pal[odd * 16 + k] = (u16)(c[0] | c[1] << 5 | c[2] << 10);
        }
    }
}

/* Row y of a card h tall: its upper half from a tenth lighter at the top to
 * a tenth darker at the hinge, and the lower from its shadow down (cardHalf). */
static void card_light(u16 pal[32], int y, int h)
{
    int half = h / 2, top = y < half, at = top ? y : y - half, p[3];
    int a = top ? 10 : -16, b = top ? -10 : 3;
    for (int j = 0; j < 3; j++) {
        int va = toned(card_c[j], a), vb = toned(card_c[j], b);
        p[j] = va + (vb - va) * (2 * at + 1) / (2 * half);
    }
    light_row(pal, p, 256, 0, y);
}

/* How much darker, of 256: on paper, by day, less than on a lamp's glass. */
static int shaded(int by) { return DAYLIT ? by * 5 / 8 : by; }

static void drum_light(u16 pal[32], const DrumRow *r, int y)
{
    int p[3] = {card_c[0], card_c[1], card_c[2]};
    light_row(pal, p, 256 - shaded(256 - r->light), r->gloss, y);
}

/* A lamp's sixteen (tools/gen_digits.py): the page; the smoked glass of one
 * that is off; its glow, more and more; the lamp; and its middle, which is
 * nearly white. */
static void lamp(void)
{
    static const u8 GLOW[12] = {0, 34, 18, 31, 46, 66, 92, 122, 156, 189, 222, 255};
    for (int k = 0; k < 16; k++) {
        int c[3];
        for (int j = 0; j < 3; j++) {
            int v = up8(lit_c >> 5 * j & 31);
            v = k < 12 ? v * GLOW[k] / 255 : v + (255 - v) * 45 * (k - 11) / 400;
            c[j] = (v + 4) >> 3;
            if (c[j] > 31) c[j] = 31;
        }
        flat[k] = (u16)(c[0] | c[1] << 5 | c[2] << 10);
    }
}

static void colours(int style, int ink)
{
    lit_c = digital_ink(ink);
    if (style == DS_SEGMENT) {
        if (!DAYLIT) { lamp(); return; }
        /* On a crystal, a bar that is off is a shade of the page. */
        for (int k = 0; k < 16; k++)
            flat[k] = k < 4 ? blend(DIGITAL_BG, HEX(0x8A93A8), k * 52 / 3) : blend(DIGITAL_BG, lit_c, (k - 3) * 256 / 12);
        return;
    }
    for (int k = 0; k < 16; k++) flat[k] = blend(DIGITAL_BG, lit_c, k * 256 / 15);
    if (style == DS_PLAIN) return;
    /* A card is the rim's colour, a quarter of it (CARD_MIX); by day, paper. */
    static const u8 PAPER_OF[2][3] = {{17, 19, 23}, {246, 247, 250}};
    for (int j = 0; j < 3; j++) card_c[j] = PAPER_OF[DAYLIT][j];
    int tall = cities_under ? LESS.h : WIDE.h;
    for (int y = 0; y < tall; y++) {
        if (style == DS_CARD) card_light(row_pal[y], y, tall);
        else drum_light(row_pal[y], (cities_under ? DRUM_BIG : DRUM_HUGE) + y, y);
    }
    for (int y = 0; y < MID_ROWS; y++) {
        if (style == DS_CARD) card_light(MID_PAL[y], y, MID_ROWS);
        else drum_light(MID_PAL[y], DRUM_MID + y, y);
    }
    for (int y = 0; y < LOW_H + 1; y++) {
        if (style == DS_CARD && y < LOW_H) card_light(LOW_PAL[y], y, LOW_H);
        if (style == DS_ROLLER) drum_light(LOW_PAL[y], &DRUM_LOW[y], y);
    }
}

/* ---- the numbers, still ------------------------------------------------------ */

static const u8 *picture(const DigitSet *s, int ch)
{
    int n = ch >= '0' && ch <= '9' ? ch - '0' : 10;
    return DIGIT_PIX + s->off + n * s->h * ((s->w + 1) / 2);
}

/* A picture as it is, over what was there. */
HOT_IN(PART_DIGITS) static void put_picture(u16 *o, const u8 *src, int w, int h, const u16 *pal)
{
    for (; h; h--, o += SCR_W - w) {
        int n = w;
        for (; n > 1; n -= 2, o += 2) {
            int b = *src++;
            o[0] = pal[b & 15];
            o[1] = pal[b >> 4];
        }
        if (n) *o++ = pal[*src++ & 15];
    }
}

static void put_at(u16 *fb, const DigitSet *s, int x, int y, int ch)
{
    int top = y - s->y, off = top < 0 ? -top : 0;                     /* a lamp's glow */
    NEEDS(PART_DIGITS);
    put_picture(fb + (top + off) * SCR_W + x - s->x, picture(s, ch) + off * ((s->w + 1) / 2), s->w, s->h - off, flat);
}

/* ---- a card --------------------------------------------------------------------- */

/* A line of a card, n pixels of it: u is where in the card (Q16, from its
 * left edge) the first one is, du what a pixel takes; outside in .. w - in
 * there is no card. src is the row of the number, off its first column. The
 * card is in the middle of the line, so its two edges are the same one, and
 * the pixel it cuts is as much of the card as there is in it. */
typedef struct { int u, du, w, in, off, wide; } Line;
HOT_IN(PART_DIGITS) static void card_line(u16 *o, int n, const Line *l, const u8 *src, const u16 *pal)
{
    int du = l->du, wide = l->wide, off = l->off;
    int cut = (l->in - l->u) * 256 / du + 128;                 /* where the edge is, Q8 */
    int first = cut < 0 ? 0 : cut >> 8;
    int u = l->u + du * first;
    for (int i = 0; i < first; i++) o[i] = o[n - 1 - i] = DIGITAL_BG;
    for (int i = first; i < n - first; i++, u += du) {
        const u16 *p = pal + ((i & 1) << 4);
        int k = (u >> 16) - off;
        if (src && (unsigned)k < (unsigned)wide) {
            int b = src[k >> 1];
            p += k & 1 ? b >> 4 : b & 15;
        }
        o[i] = *p;
    }
    if (cut > 0 && (cut & 255)) {
        int a = 256 - (cut & 255);
        o[first] = blend(DIGITAL_BG, o[first], a);
        o[n - 1 - first] = blend(DIGITAL_BG, o[n - 1 - first], a);
    }
}

/* Every channel of a row's colours by k of 256. */
HOT_IN(PART_DIGITS) static void dim_row(u16 *to, const u16 *pal, int k)
{
    for (int i = 0; i < 32; i++) {
        int c = pal[i];
        to[i] = (u16)(((c & 31) * k + 128) >> 8 | (((c >> 5 & 31) * k + 128) >> 8) << 5 |
                      (((c >> 10) * k + 128) >> 8) << 10);
    }
}

typedef struct {
    int x, y, w, h;                               /* the card */
    int out;                                      /* how far either side of it is drawn */
    const DigitSet *type;
    const u16 (*pal)[32];
} Card;

/* How far in the rounded corner is at row y, Q8 (CARD_CORNER). */
static int corner(const Card *c, int y)
{
    int rad = c->h * 256 * 85 / 1000, d = y < c->h / 2 ? y : c->h - 1 - y;
    int up = rad - d * 256 - 128;
    if (up <= 0) return 0;
    return rad - (int)isqrt((u32)(rad * rad - up * up));
}

/* Rows y0 to y1 of a card lying flat, with a shadow over them that goes
 * from s0 of 256 at the first to s1 at the last. */
static void card_flat(u16 *fb, const Card *c, int ch, int y0, int y1, int s0, int s1)
{
    const DigitSet *t = c->type;
    const u8 *pic = ch >= '0' ? picture(t, ch) : 0;
    int top = c->h / 2 - t->y, stride = (t->w + 1) / 2;
    Line l = {-c->out * 65536 + 32768, 65536, c->w << 16, 0, c->w / 2 - t->x, t->w};
    NEEDS(PART_DIGITS);
    for (int y = y0; y < y1; y++) {
        const u16 *pal = c->pal[y];
        u16 dark[32];
        int s = y1 - y0 > 1 ? s0 + (s1 - s0) * (y - y0) / (y1 - y0 - 1) : s0;
        if (s > 0) { dim_row(dark, pal, 256 - s); pal = dark; }
        l.in = corner(c, y) << 8;
        card_line(fb + (c->y + y) * SCR_W + c->x - c->out, c->w + 2 * c->out, &l,
                  y >= top && y < top + t->h && pic ? pic + (y - top) * stride : 0, pal);
    }
}

/* The hinge: the slit, the lip of the lower leaf under it, and on either
 * side the end of its pin, let into the card (drawHinge). */
static void card_hinge(u16 *fb, const Card *c)
{
    int mid = c->y + c->h / 2, big = c->h > 40;
    int lip[3];
    for (int j = 0; j < 3; j++) lip[j] = toned(card_c[j], 18) >> 3;
    fill_rect(fb, (Rect){c->x, mid - big, c->x + c->w, mid + 1}, DAYLIT ? HEX(0xB9C0CC) : DIGITAL_BG);
    if (!big) return;
    fill_rect(fb, (Rect){c->x, mid + 1, c->x + c->w, mid + 2}, blend(c->pal[c->h / 2 + 1][0], (u16)(lip[0] | lip[1] << 5 | lip[2] << 10), 160));
    u16 pin = blend(c->pal[c->h / 2 - 1][0], HEX(0x8A93A8), 72);
    fill_rect(fb, (Rect){c->x, mid - 2, c->x + 2, mid + 2}, pin);
    fill_rect(fb, (Rect){c->x + c->w - 2, mid - 2, c->x + c->w, mid + 2}, pin);
}

static void card_still(u16 *fb, const Card *c, int ch)
{
    card_flat(fb, c, ch, 0, c->h, 0, 0);
    card_hinge(fb, c);
}

/* The leaf over its hinge at deg (x 256): the old top falling towards you,
 * then the new bottom coming down, wider the nearer it is (LEAF_EYE), lit
 * from above by how it faces the light; under it a shadow (drawAsCard). */
static void card_turn(u16 *fb, const Card *c, int from, int to, int deg)
{
    const DigitSet *t = c->type;
    int half = c->h / 2, front = deg < 90 * 256;
    u16 a16 = (u16)((u32)deg * 32 / 45);                 /* 65536 / 360 / 256 */
    int sn = isin(a16), cs = icos(a16);
    if (cs < 0) cs = -cs;
    if (sn < 0) sn = 0;
    /* Lambert, from above and in front. */
    int lit = front ? cs - (sn * 450 / 1000) : cs + (sn * 450 / 1000);
    lit = lit < 0 ? 0 : lit > 16384 ? 16384 : lit;
    int shown = 256 - shaded(166 - (166 * lit >> 14));
    int eye = c->h * EYE;
    /* Where its free edge is seen. */
    int reach = half * cs / 16384 * eye * 16 / (eye * 16 - half * sn / 1024);
    if (reach > half) reach = half;
    int stride = (t->w + 1) / 2, top = half - t->y;
    const u8 *pic = picture(t, front ? from : to);
    NEEDS(PART_DIGITS);
    /* What is still in sight behind it, with the shadow it throws there;
     * and the old half under it, with its own. */
    if (front) card_flat(fb, c, to, 0, half - reach, 0, shaded(115 * sn >> 14) * (half - reach) / half);
    else {
        /* less and less of it as the leaf closes on the last rows */
        int left = half - reach < 8 ? half - reach : 8;
        card_flat(fb, c, from, half + reach, c->h, shaded(16 * left) * (deg - 90 * 256) / (90 * 256), 0);
    }
    for (int v = 0; v < reach; v++) {
        /* The point of the leaf on this row: v = d cos . eye / (eye - d sin). */
        int num = (2 * v + 1) * eye * 128;                                    /* Q8 */
        int den = (eye * cs + (((2 * v + 1) * sn) >> 1)) >> 8;                   /* Q6 */
        int d = den > 0 ? num / den * 64 / 256 : half;
        if (d >= half) d = half - 1;
        int row = front ? half - 1 - d : half + d;
        int dy = front ? half - 1 - v : half + v;
        /* and how much nearer it is: eye / (eye - d sin). */
        int du = 65536 - (d * sn / eye * 4);
        Line l = {0, du, c->w << 16, corner(c, row) << 8, c->w / 2 - t->x, t->w};
        l.u = (c->w << 15) - (int)((long long)du * (c->w + 2 * c->out - 1) / 2);
        u16 pal[32];
        dim_row(pal, c->pal[row], shown);
        card_line(fb + (c->y + dy) * SCR_W + c->x - c->out, c->w + 2 * c->out, &l,
                  row >= top && row < top + t->h ? pic + (row - top) * stride : 0, pal);
    }
    card_hinge(fb, c);
}

/* The type there is room for. */
static const DigitSet *type(const Digital *d, int i)
{
    if (i >= 4) return &TYPE_MID[d->weight];
    return cities_under && d->style != DS_PLAIN ? &TYPE_BIG[d->weight] : &TYPE_HUGE[d->weight];
}

static Card card_at(const Digital *d, int i)
{
    int k;
    Row r = place(DS_CARD, i, &k);
    Card c = {r.x[k], r.y, r.w, r.h, LEANS(r.w), type(d, i), (const u16 (*)[32])(i < 4 ? row_pal : MID_PAL)};
    return c;
}

/* ---- a drum ----------------------------------------------------------------------- */

typedef struct {
    int x, y, w, h, pitch, wide, tall, stride;
    const DrumRow *row;
    const u16 (*pal)[32];
    const u8 *num[4];                             /* the one before, the one leaving, the one coming, the next */
} Drum;

/* The band seen through its window, turned at (Q8 pixels) from the number
 * that is leaving. */
HOT_IN(PART_DIGITS) static void drum_rows(u16 *fb, const Drum *d, int at)
{
    int off = d->w / 2 - d->wide / 2;
    for (int y = 0; y < d->h; y++) {
        int p = d->row[y].arc + at + d->pitch + (d->pitch >> 1), n = 0;
        while (p >= d->pitch && n < 3) { p -= d->pitch; n++; }
        int r = ((p - (d->pitch >> 1)) >> 8) + (d->tall >> 1);
        const u8 *src = d->num[n] && (unsigned)r < (unsigned)d->tall ? d->num[n] + r * d->stride : 0;
        const u16 *pal = d->pal[y];
        u16 *o = fb + (d->y + y) * SCR_W + d->x;
        for (int x = 0; x < d->w; x++) {
            int k = x - off, v = 0;
            if (src && (unsigned)k < (unsigned)d->wide) { v = src[k >> 1]; v = k & 1 ? v >> 4 : v & 15; }
            o[x] = pal[((x & 1) << 4) + v];
        }
        /* It is narrower where it goes away from you. */
        int in = d->w * (256 - d->row[y].narrow) >> 1;
        for (int x = 0; in > 0; x++, in -= 256) {
            int a = in > 256 ? 0 : 256 - in;
            o[x] = blend(DIGITAL_BG, o[x], a);
            o[d->w - 1 - x] = blend(DIGITAL_BG, o[d->w - 1 - x], a);
        }
    }
}

/* The number n steps from one, on a band that has them from 0 to most. */
static int step_on(int ch, int n, int most)
{
    int v = ch - '0';
    if (v < 0 || v > 9) return ' ';
    v = (v + n + most + 1) % (most + 1);
    return '0' + v;
}

static void drum(u16 *fb, const Digital *of, int i, int from, int to, int turn)
{
    static const u8 MOST[DCELLS] = {2, 9, 5, 9, 5, 9};
    int k, big = i < 4, less = cities_under;
    Row r = place(DS_ROLLER, i, &k);
    const DigitSet *t = type(of, i);
    Drum d = {r.x[k], r.y, r.w, r.h, !big ? DRUM_MID_PITCH : less ? DRUM_BIG_PITCH : DRUM_HUGE_PITCH, t->w, t->h, (t->w + 1) / 2,
              !big ? DRUM_MID : less ? DRUM_BIG : DRUM_HUGE, (const u16 (*)[32])(big ? row_pal : MID_PAL), {0}};
    int still = from == to;
    NEEDS(PART_DIGITS);
    d.num[0] = picture(t, step_on(from, -1, MOST[i]));
    d.num[1] = picture(t, from);
    d.num[2] = picture(t, still ? step_on(to, 1, MOST[i]) : to);
    d.num[3] = still ? 0 : picture(t, step_on(to, 1, MOST[i]));
    drum_rows(fb, &d, still ? 0 : turn * d.pitch >> 8);
}

/* ---- the shutter -------------------------------------------------------------------- */

/* What its edge has passed, clockwise from twelve, is new: of w by h pixels,
 * when it gets to each. What is the same in both numbers, most of it, is as
 * it was. */
HOT_IN(PART_DIGITS) static void shutter(u16 *o, const u8 *was, const u8 *now, const u8 *when, int w, int h, int edge)
{
    const u16 *pal = flat;
    for (; h; h--, o += SCR_W, when += w)
        for (int x = 0; x < w; x += 2) {
            int n = *now++, k = *was++;
            if (n == k) continue;
            o[x] = pal[(when[x] < edge ? n : k) & 15];
            if (x + 1 < w) o[x + 1] = pal[(when[x + 1] < edge ? n : k) >> 4];
        }
}

static void uncovered(u16 *fb, int i, Rect c, int from, int to, int turn)
{
    const DigitSet *s = bars(i);
    int when = i < 4 ? DAYLIT ? SWEEP_BIG_OFF : SWEEP_LAMP_BIG_OFF : DAYLIT ? SWEEP_MID_OFF : SWEEP_LAMP_MID_OFF;
    int off = s->h - (c.y1 - c.y0), at = off * ((s->w + 1) / 2);
    shutter(fb + c.y0 * SCR_W + c.x0, picture(s, from) + at, picture(s, to) + at, DIGIT_PIX + when + off * s->w, s->w, s->h - off, turn >> 8);
}

/* ---- giving way ------------------------------------------------------------------------ */

/* One goes up as it goes out, and the next comes from under it as it comes
 * in: how much of each of 256, and how many rows from its place. */
typedef struct { const u8 *was, *now; int stride, wide, tall, out, in, up, down; } Pass;
HOT_IN(PART_DIGITS) static void passing(u16 *o, int w, int h, const Pass *p)
{
    int off = (w - p->wide) >> 1, top = (h - p->tall) >> 1;
    int out = p->out, in = p->in;
    const u16 *pal = flat;
    for (int y = 0; y < h; y++, o += SCR_W) {
        int a = y - top + p->up, b = y - top - p->down;
        const u8 *was = p->was && (unsigned)a < (unsigned)p->tall ? p->was + a * p->stride : 0;
        const u8 *now = (unsigned)b < (unsigned)p->tall ? p->now + b * p->stride : 0;
        u16 *to = o + off;
        for (int x = p->stride; x; x--, to += 2) {
            int k = was ? *was++ : 0, n = now ? *now++ : 0;
            if (!(k | n)) { to[0] = to[1] = pal[0]; continue; }
            to[0] = pal[((k & 15) * out + (n & 15) * in + 128) >> 8];
            to[1] = pal[((k >> 4) * out + (n >> 4) * in + 128) >> 8];
        }
    }
}

/* Slowly at either end; of 256. */
static int eased(int x) { x = x < 0 ? 0 : x > 256 ? 256 : x; return x * x * (768 - 2 * x) >> 16; }

static void gives_way(u16 *fb, const Digital *d, int i, Rect c, int from, int to, int t)
{
    const DigitSet *s = type(d, i);
    int far = s->h / 5, gone = eased(t * 9 / 5), came = eased((t - 72) * 256 / 184), left = 256 - t;
    Pass p = {from >= '0' ? picture(s, from) : 0, picture(s, to), (s->w + 1) / 2, s->w, s->h, 256 - gone, came, far * gone >> 8, far * left * left >> 16};
    if (p.out + p.in > 256) p.in = 256 - p.out;
    passing(fb + c.y0 * SCR_W + c.x0, c.x1 - c.x0, c.y1 - c.y0, &p);
}

/* ---- the face --------------------------------------------------------------- */

/* A cell at rest. */
static void still(u16 *fb, const Digital *d, int i, int ch)
{
    int k;
    Row r = place(d->style, i, &k);
    switch (d->style) {
    case DS_SEGMENT: put_at(fb, bars(i), r.x[k], r.y, ch); break;
    case DS_PLAIN:
        fill_rect(fb, digital_cell(d, i), DIGITAL_BG);
        if (ch >= '0') put_at(fb, type(d, i), r.x[k] + r.w / 2, r.y + r.h / 2, ch);
        break;
    case DS_CARD: { Card c = card_at(d, i); card_still(fb, &c, ch); break; }
    case DS_ROLLER: drum(fb, d, i, ch, ch, 0); break;
    }
}

static void colon(u16 *fb, int cx, int y, int h, int r, u16 c)
{
    disc_put(fb, SCREEN, cx, y * 256 + h * 256 * 32 / 100, r, c, 256);
    disc_put(fb, SCREEN, cx, y * 256 + h * 256 * 68 / 100, r, c, 256);
}

/* One of them whose glow, or whose margin, is on the next one: whichever of
 * the two is further from the page. The sixteen colours go from it all the
 * same way, up by night and down by day, so as numbers too. */
static void put_beside(u16 *fb, const DigitSet *s, int x, int y, int ch)
{
    const u8 *from = picture(s, ch);
    u16 *p = fb + (y - s->y) * SCR_W + x - s->x;
    for (int k = 0; k < s->h; k++, p += SCR_W, from += (s->w + 1) / 2)
        for (int i = 0; i < s->w; i++) {
            u16 c = flat[from[i >> 1] >> (i & 1) * 4 & 15];
            if (DAYLIT ? c < p[i] : c > p[i]) p[i] = c;
        }
}

/* The sun, which is for the afternoon, or the moon: which half of the day a
 * time out of twelve is in, round (cx, cy) in Q8 (DigitalClockView.drawToken).
 * Neither the sky's nor the moon's own: always the same two. A small sun has
 * no room for its rays. */
static void token(u16 *fb, Rect clip, int cx, int cy, int r, int sun)
{
    if (sun) {
        if (r < 4 * 256) { disc_put(fb, clip, cx, cy, r * 85 / 100, lit_c, 256); return; }
        disc_put(fb, clip, cx, cy, r * 62 / 100, lit_c, 256);
        for (int i = 0; i < 8; i++) {
            u16 a = (u16)(i * 8192);
            int x = icos(a) * r >> 14, y = isin(a) * r >> 14;
            draw_stroke(fb, clip, cx + x * 97 / 100, cy + y * 97 / 100, cx + x * 135 / 100, cy + y * 135 / 100, 150, 1, lit_c);
        }
        return;
    }
    /* A disc with another out of it: how much of each pixel, of sixteen. */
    int bx = cx + r * 62 / 100, by = cy - r * 24 / 100, b = r * 92 / 100;
    for (int y = (cy - r) >> 8; y <= (cy + r) >> 8; y++)
        for (int x = (cx - r) >> 8; x <= (cx + r) >> 8; x++) {
            int in = 0;
            for (int k = 0; k < 16; k++) {
                int px = x * 256 + 32 + (k & 3) * 64, py = y * 256 + 32 + (k >> 2) * 64;
                in += (px - cx) * (px - cx) + (py - cy) * (py - cy) < r * r && (px - bx) * (px - bx) + (py - by) * (py - by) >= b * b;
            }
            if (in && x >= clip.x0 && x < clip.x1 && y >= clip.y0 && y < clip.y1) {
                u16 *p = &fb[y * SCR_W + x];
                *p = blend(*p, lit_c, in * 16);
            }
        }
}

/* A time of the small ones, from (x, y). Out of twelve it has no nought in
 * front, or four of them with their tokens would be one line; and its token on
 * its right. */
#define TOKEN_R 3
#define TOKEN_GAP 4
static int low_from(const Low *l, int minute) { return hours12 && (minute / 60 + 11) % 12 < 9 ? l->at[1] : 0; }
static int low_wide(const Low *l, int minute)
{
    return l->wide - low_from(l, minute) + (hours12 ? TOKEN_GAP + 2 * TOKEN_R : 0);
}
static void low(u16 *fb, const Digital *d, const Low *l, int x, int y, int minute)
{
    const DigitSet *type = &TYPE_LOW[d->weight];
    char t[8];
    int hour = minute / 60, from = low_from(l, minute);
    if (hours12) {
        token(fb, SCREEN, (x + low_wide(l, minute) - TOKEN_R) * 256, (y + LOW_H / 2) * 256, TOKEN_R * 256, minute >= 720);
        hour = (hour + 11) % 12 + 1;
    }
    x -= from;
    *w_2(w_str(w_2(t, hour), ":"), minute % 60) = 0;
    colon(fb, x * 256 + l->wide * 128, y, LOW_H, 260, lit_c);
    for (int k = from ? 1 : 0; k < 4; k++) {
        int ch = t[k < 2 ? k : k + 1], at = x + l->at[k];
        switch (d->style) {
        case DS_SEGMENT: put_beside(fb, DAYLIT ? &SEG_LOW : &NEON_LOW, at, y, ch); break;
        case DS_PLAIN: put_at(fb, type, at + 5, y + LOW_H / 2, ch); break;
        case DS_CARD: {
            Card c = {at, y, 10, LOW_H, 0, type, (const u16 (*)[32])LOW_PAL};
            card_still(fb, &c, ch);
        } break;
        case DS_ROLLER: {
            Drum m = {at, y - 1, 10, LOW_H + 1, DRUM_LOW_PITCH, type->w, type->h, (type->w + 1) / 2, DRUM_LOW,
                      (const u16 (*)[32])LOW_PAL, {picture(type, step_on(ch, -1, 9)), picture(type, ch), picture(type, step_on(ch, 1, 9)), 0}};
            NEEDS(PART_DIGITS);
            drum_rows(fb, &m, 0);
        } break;
        }
    }
}

/* The time's own token: between the alarm and the seconds. */
#define TOKEN_X 171
#define TOKEN_Y 132

void digital_draw_note(u16 *fb, const Digital *d, const char *date, int alarm, int now)
{
    Rect r = digital_note_rect();
    fill_rect(fb, r, DIGITAL_BG);
    text_left(fb, r, 8, 136 - up_rest, date, &F_TEXT, blend(DIGITAL_BG, lit_c, DAYLIT ? 216 : 168));
    if (hours12) token(fb, r, TOKEN_X * 256, (TOKEN_Y - up_rest) * 256, 5 * 256, now >= 720);
    if (alarm < 0) return;
    int x = NEXT_X - (hours12 ? 8 : 0);                         /* the two tokens, apart */
    icon_put(fb, r, x - 12, 132 - up_rest, ICON_BELL, &F_DOCK, lit_c, 256);
    low(fb, d, &ALARM, x, NEXT_Y - up_rest, alarm);
}

void digital_draw_city(u16 *fb, const Digital *d, int i, int n, const char *name, int minute)
{
    Rect r = digital_city_rect(i, n);
    int mid = (r.x0 + r.x1) / 2, w = text_px(&F_TINY, name), room = CITY_WIDE - 3;
    fill_rect(fb, r, DIGITAL_BG);
    if (w <= room) text_mid(fb, r, mid, CITY_Y - 4, name, &F_TINY, INK_2);
    else text_fit(fb, r, r.x0 + 2, CITY_Y - 4, name, &F_TINY, INK_2, room);
    const Low *l = d->style == DS_SEGMENT ? &CITY_BARS : &CITY;
    low(fb, d, l, mid - low_wide(l, minute) / 2, CITY_Y, minute);
}

void digital_open(Digital *d, int style, int ink, int weight, const char *hhmmss, int cities, u16 *fb)
{
    int k;
    d->style = style;
    d->weight = weight;
    cities_under = cities > 0;
    up_time = !cities ? 0 : DAYLIT ? 12 : 14;
    up_rest = cities ? 25 : 0;
    colours(style, ink);
    fill_rect(fb, SCREEN, DIGITAL_BG);
    Row r = place(style, 0, &k);
    colon(fb, COLON_X * 256, r.y + (r.h - 78) / 2, 78, 900, lit_c);
    d->cells = hhmmss[4] ? DCELLS : 4;
    for (int i = 0; i < DCELLS; i++) d->t0[i] = -1;
    for (int i = 0; i < d->cells; i++) {
        d->shown[i] = d->from[i] = hhmmss[i];
        d->past[i] = 0;
        still(fb, d, i, hhmmss[i]);
    }
}

int digital_step(Digital *d, const char *hhmmss, int ms, u16 *fb, Rect *dirty)
{
    int n = 0, style = d->style, of = CHANGE_MS[style];
    NEEDS(PART_DIGITS);
    d->began = 0;
    for (int i = 0; i < d->cells; i++) {
        Rect c = digital_cell(d, i);
        int late = 0;
        if (hhmmss[i] != d->shown[i]) {
            late = d->t0[i] >= 0;                                      /* still at the last */
            if (late) still(fb, d, i, d->shown[i]);
            d->from[i] = d->shown[i];
            d->shown[i] = hhmmss[i];
            d->t0[i] = ms;
            d->past[i] = 0;
            d->began |= 1u << i;
        }
        if (d->t0[i] < 0) continue;
        int t = ms - d->t0[i], from = d->from[i], to = d->shown[i];
        if (t >= of || t < 0) {
            d->t0[i] = -1;
            still(fb, d, i, to);
        } else if (style == DS_CARD) {
            Card k = card_at(d, i);
            int deg = digital_leaf_angle(t, of);
            if (deg >= 90 * 256 && !d->past[i]) {
                /* Over the top: the new number's upper half is all there. */
                card_flat(fb, &k, to, 0, k.h / 2, 0, 0);
                d->past[i] = 1;
            } else if (!late) {
                /* only the half the leaf is over */
                if (deg < 90 * 256) c.y1 = k.y + k.h / 2 + 3;
                else c.y0 = k.y + k.h / 2 - 3;
            }
            card_turn(fb, &k, from, to, deg);
        } else if (style == DS_ROLLER) drum(fb, d, i, from, to, digital_drum_turn(t, of));
        else if (style == DS_PLAIN) gives_way(fb, d, i, c, from, to, t * 256 / of);
        else uncovered(fb, i, c, from, to, digital_sweep(t, of));
        dirty[n++] = c;
    }
    return n;
}

int digital_turning(const Digital *d)
{
    for (int i = 0; i < DCELLS; i++) if (d->t0[i] >= 0) return 1;
    return 0;
}
