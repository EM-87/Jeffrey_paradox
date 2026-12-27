/* digital.c — see digital.h. */
#include "digital.h"
#include "digitab.h"
#include "mechtab.h"
#include "shape.h"
#include "text.h"
#include "words.h"

extern const u8 DIGIT_PIX[];                     /* fonts.S */

const char *const DS_NAME[DSTYLES] = {"Segmentos", "Imprenta", "Paletas", "Rodillos", "Lumitime"};

#define NEON      HEX(0xFF6A1E)                  /* DigitalClockView.NEON */
static const int CHANGE_MS[DSTYLES] = {0, 0, 640, 520, 540};
static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* ---- the places ------------------------------------------------------------
 *
 * The app's, on a phone on its side (240 by 160 of it): a cell 43 pixels by
 * 78, a gap of 0.28 of it between two digits, 26 pixels round the colon;
 * the line under it a third of a digit lower. Rounded so that both halves
 * are the same and every bar's edge is on a pixel's. */

typedef struct { u8 w, h, y; u8 x[4]; } Row;
/* The time; the seconds; the alarm. Bars from the middle of one upright to
 * the middle of the other, cards and drums from edge to edge. */
static const Row TIME[DSTYLES] = {
    {43, 78, 18, {9, 64, 133, 188}}, {42, 78, 18, {9, 64, 134, 189}}, {42, 76, 19, {11, 65, 133, 187}},
    {42, 78, 18, {9, 64, 134, 189}}, {43, 78, 18, {9, 64, 133, 188}},
};
static const Row SECS[DSTYLES] = {
    {18, 34, 115, {189, 213}}, {18, 34, 115, {190, 213}}, {18, 34, 115, {188, 211}},
    {18, 34, 115, {190, 213}}, {18, 34, 115, {189, 213}},
};
static const Row NEXT[DSTYLES] = {
    {10, 18, 123, {104, 117, 134, 147}}, {10, 18, 123, {104, 117, 134, 147}}, {10, 18, 123, {104, 117, 134, 147}},
    {10, 19, 122, {104, 117, 134, 147}}, {10, 18, 123, {104, 117, 134, 147}},
};
#define COLON_X 120
#define NEXT_COLON_X 130                         /* and a half */
#define STAR_W 37

static const Row *place(int style, int i, int *k)
{
    *k = i < 4 ? i : i - 4;
    return i < 4 ? &TIME[style] : &SECS[style];
}

/* How far out of its card a leaf comes at its nearest, and the pins. */
#define LEANS(w) ((w) * 11 / 100 + 1)

Rect digital_cell(int style, int i)
{
    int k;
    const Row *r = place(style, i, &k);
    int x = r->x[k], out = 0, up = 0;
    if (style == DS_SEGMENT || style == DS_LUMITIME) {
        const DigitSet *s = style == DS_LUMITIME ? &NEON_BIG : i < 4 ? &SEG_BIG : &SEG_MID;
        Rect b = {x - s->x, r->y - s->y, x - s->x + s->w, r->y - s->y + s->h};
        return b;
    }
    if (style == DS_CARD) out = LEANS(r->w);
    Rect b = {x - out, r->y - up, x + r->w + out, r->y + r->h + up};
    return b;
}

Rect digital_star_rect(void) { Rect r = {195, 113, 195 + STAR_W, 113 + STAR_W}; return r; }
Rect digital_note_rect(void) { Rect r = {0, 112, 184, 152}; return r; }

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

/* The angle round a lamp's middle of every pixel of its picture, clockwise
 * from twelve, 0..255: the shutter's edge passes them in this order. And
 * for the star's window, each pixel's angle and its distance from the
 * middle. */
#define NEON_W 55
#define NEON_H 90
static u8 sweep_map[NEON_W * NEON_H] EWRAM_BSS;
static u16 star_ang[STAR_W * STAR_W] EWRAM_BSS;
static u16 star_rad[STAR_W * STAR_W] EWRAM_BSS;     /* pixels, Q8 */

/* What the numbers are drawn in: sixteen colours; and a card's or a drum's
 * a row, twice, for the even columns and the odd, because their light runs
 * from one shade to the next over a dozen rows and five bits are bands. */
static u16 flat[16];
static u16 lit_c, card_c[3];                      /* the lamp; a card's r, g, b */
static u16 row_pal[2][78][32] EWRAM_BSS;

static void star_init(void);

/* An angle from (x, y), 65536 a turn, counterclockwise from +x as usual.
 * Only for the tables: it divides. */
static u16 atan2_(int y, int x)
{
    if (!x && !y) return 0;
    int ax = x < 0 ? -x : x, ay = y < 0 ? -y : y;
    int t = ax >= ay ? (ay << 15) / ax : (ax << 15) / ay;         /* Q15, 0..1 */
    /* atan t ~ pi/4 t + 0.273 t (1 - t), in a turn of 65536 */
    int a = (8192 * t >> 15) + (int)((long long)2847 * t * (32768 - t) >> 30);
    if (ay > ax) a = 16384 - a;
    if (x < 0) a = 32768 - a;
    if (y < 0) a = -a;
    return (u16)a;
}

void digital_init(void)
{
    for (int y = 0; y < NEON_H; y++)
        for (int x = 0; x < NEON_W; x++) {
            int dx = 2 * x + 1 - NEON_W, dy = 2 * y + 1 - NEON_H;
            /* clockwise from twelve: atan2 of (x, -y) turned */
            sweep_map[y * NEON_W + x] = (u8)((u16)(16384 - atan2_(-dy, dx)) >> 8);
        }
    for (int y = 0; y < STAR_W; y++)
        for (int x = 0; x < STAR_W; x++) {
            int dx = 2 * x + 1 - STAR_W, dy = 2 * y + 1 - STAR_W;    /* half pixels */
            star_ang[y * STAR_W + x] = (u16)(16384 - atan2_(-dy, dx));
            /* isqrt of (2d)^2 << 14 is 2d << 7: d in Q8. */
            star_rad[y * STAR_W + x] = (u16)isqrt((u32)(dx * dx + dy * dy) << 14);
        }
    star_init();
}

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

static void drum_light(u16 pal[32], const DrumRow *r, int y)
{
    int p[3] = {card_c[0], card_c[1], card_c[2]};
    light_row(pal, p, r->light, r->gloss, y);
}

static void colours(int style, const Theme *t)
{
    /* The dial's own colour, unless it is made to be read on a white one. */
    int r = t->decimal & 31, g = t->decimal >> 5 & 31, b = t->decimal >> 10 & 31;
    lit_c = style == DS_LUMITIME ? NEON : r * 3 + g * 6 + b < 150 ? CYAN : t->decimal;
    if (style == DS_SEGMENT) {
        /* A bar that is off: the minor ticks', at 34 of 255. */
        int m[3];
        for (int j = 0; j < 3; j++) m[j] = (up8(t->minor >> 5 * j & 31) * 34 / 255 + 4) >> 3;
        for (int k = 0; k < 16; k++)
            flat[k] = k < 4 ? (u16)((m[0] * k + 1) / 3 | (m[1] * k + 1) / 3 << 5 | (m[2] * k + 1) / 3 << 10)
                            : blend(DIGITAL_BG, lit_c, (k - 3) * 256 / 12);
    } else if (style == DS_LUMITIME) {
        for (int k = 0; k < 16; k++) flat[k] = NEON_RAMP[k];
    } else {
        for (int k = 0; k < 16; k++) flat[k] = blend(DIGITAL_BG, lit_c, k * 256 / 15);
        /* A card is the rim's colour, a quarter of it (CARD_MIX). */
        const Theme *m = &THEMES[0];
        card_c[0] = (u16)(up8(m->rim & 31) * 235 / 1000);
        card_c[1] = (u16)(up8(m->rim >> 5 & 31) * 235 / 1000);
        card_c[2] = (u16)(up8(m->rim >> 10 & 31) * 235 / 1000);
        for (int k = 0; k < 2; k++) {
            const Row *row = k ? &SECS[style] : &TIME[style];
            for (int y = 0; y < row->h; y++) {
                if (style == DS_CARD) card_light(row_pal[k][y], y, row->h);
                if (style == DS_ROLLER) drum_light(row_pal[k][y], (k ? DRUM_MID : DRUM_BIG) + y, y);
            }
        }
    }
}

/* ---- the numbers, still ------------------------------------------------------ */

static const u8 *picture(const DigitSet *s, int ch)
{
    int n = ch >= '0' && ch <= '9' ? ch - '0' : 10;
    return DIGIT_PIX + s->off + n * s->h * ((s->w + 1) / 2);
}

/* A picture as it is, over what was there. */
HOT static void put_picture(u16 *o, const u8 *src, int w, int h, const u16 *pal)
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
    if (ch < '0' && (s == &TYPE_BIG || s == &TYPE_MID || s == &TYPE_LOW)) return;
    put_picture(fb + (y - s->y) * SCR_W + x - s->x, picture(s, ch), s->w, s->h, flat);
}

/* ---- a card --------------------------------------------------------------------- */

/* A line of a card, n pixels of it: u is where in the card (Q16, from its
 * left edge) the first one is, du what a pixel takes; outside in .. w - in
 * there is no card. src is the row of the number, off its first column. The
 * card is in the middle of the line, so its two edges are the same one, and
 * the pixel it cuts is as much of the card as there is in it. */
typedef struct { int u, du, w, in, off, wide; } Line;
HOT static void card_line(u16 *o, int n, const Line *l, const u8 *src, const u16 *pal)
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
HOT static void dim_row(u16 *to, const u16 *pal, int k)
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

/* The hinge: the slit, the lip of the lower leaf under it, and the pins out
 * of either side (drawHinge). */
static void card_hinge(u16 *fb, const Card *c)
{
    int mid = c->y + c->h / 2, big = c->h > 40;
    int lip[3];
    for (int j = 0; j < 3; j++) lip[j] = toned(card_c[j], 18) >> 3;
    if (big) fill_rect(fb, (Rect){c->x, mid - 1, c->x + c->w, mid + 1}, DIGITAL_BG);
    else fill_rect(fb, (Rect){c->x, mid, c->x + c->w, mid + 1}, DIGITAL_BG);
    if (big) fill_rect(fb, (Rect){c->x, mid + 1, c->x + c->w, mid + 2}, blend(c->pal[c->h / 2 + 1][0], (u16)(lip[0] | lip[1] << 5 | lip[2] << 10), 160));
    if (c->h < 20) return;
    u16 pin = blend(DIGITAL_BG, THEMES[0].rim, 192);
    int tall = big ? 3 : 1, wide = big ? 2 : 1;
    for (int s = 0; s < 2; s++) {
        int x = s ? c->x + c->w - (big ? 1 : 0) : c->x - wide;
        Rect p = {x, mid - tall, x + wide + (big ? 1 : 0), mid + tall};
        if (big) box_round(fb, SCREEN, p, 1, pin, 256);
        else fill_rect(fb, p, pin);
    }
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
    int shown = 90 + (166 * lit >> 14);
    int eye = c->h * 16 / 5;                             /* 3.2 of its height */
    /* Where its free edge is seen. */
    int reach = half * cs / 16384 * eye * 16 / (eye * 16 - half * sn / 1024);
    if (reach > half) reach = half;
    int stride = (t->w + 1) / 2, top = half - t->y;
    const u8 *pic = picture(t, front ? from : to);
    /* What is still in sight behind it, with the shadow it throws there;
     * and the old half under it, with its own. */
    if (front) card_flat(fb, c, to, 0, half - reach, 0, (115 * sn >> 14) * (half - reach) / half);
    else card_flat(fb, c, from, half + reach, c->h, 128 * (deg - 90 * 256) / (90 * 256), 0);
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

static Card card_at(int style, int i)
{
    int k;
    const Row *r = place(style, i, &k);
    Card c = {r->x[k], r->y, r->w, r->h, LEANS(r->w), i < 4 ? &TYPE_BIG : &TYPE_MID, (const u16 (*)[32])row_pal[i >= 4]};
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
HOT static void drum_rows(u16 *fb, const Drum *d, int at)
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

static void drum(u16 *fb, int i, int from, int to, int turn)
{
    static const u8 MOST[DCELLS] = {2, 9, 5, 9, 5, 9};
    int k;
    const Row *r = place(DS_ROLLER, i, &k);
    const DigitSet *t = i < 4 ? &TYPE_BIG : &TYPE_MID;
    Drum d = {r->x[k], r->y, r->w, r->h, i < 4 ? DRUM_BIG_PITCH : DRUM_MID_PITCH, t->w, t->h, (t->w + 1) / 2,
              i < 4 ? DRUM_BIG : DRUM_MID, (const u16 (*)[32])row_pal[i >= 4], {0}};
    int still = from == to;
    d.num[0] = picture(t, step_on(from, -1, MOST[i]));
    d.num[1] = picture(t, from);
    d.num[2] = picture(t, still ? step_on(to, 1, MOST[i]) : to);
    d.num[3] = still ? 0 : picture(t, step_on(to, 1, MOST[i]));
    drum_rows(fb, &d, still ? 0 : turn * d.pitch >> 8);
}

/* ---- the shutter -------------------------------------------------------------------- */

/* What its edge has passed, clockwise from twelve, is new. */
HOT static void shutter(u16 *o, const u8 *was, const u8 *now, const u16 *pal, int edge)
{
    const u8 *m = sweep_map;
    for (int y = 0; y < NEON_H; y++, o += SCR_W - NEON_W)
        for (int x = 0; x < NEON_W; x += 2) {
            int n = *now++, w = *was++;
            *o++ = pal[(*m++ < edge ? n : w) & 15];
            if (x + 1 < NEON_W) *o++ = pal[(*m++ < edge ? n : w) >> 4];
        }
}

/* ---- the star ------------------------------------------------------------- */

/* The plate does not move: what light it lets through each pixel is
 * worked out once. The disc turns, and what it lets through depends on a
 * pixel's angle against it and its distance from the middle: the tears'
 * widths at each distance, and how many pixels an angle is there, are
 * kept by the quarter pixel. A frame then has no division in it. */
static u8 star_plate[STAR_W * STAR_W] EWRAM_BSS;
#define RQ 112
static u16 half_long[RQ], half_short[RQ];  /* angle units each side; 0 none */
static int ppa[RQ];                         /* pixels per angle unit, Q16 */
#define STAR_R (STAR_W / 2)
#define RING_R (STAR_R * 256 * 89 / 100)    /* the holes' ring, Q8 px */
#define HOLE (STAR_R * 256 * 65 / 1000)     /* a hole's radius, Q8 px */

static int tear_half(int rad, int inner, int strip, int end, int round)
{
    const int R = STAR_R;
    int r = rad * 100 / R;
    if (r < inner * 256 || r > (end + round) * 256) return -1;
    if (r <= end * 256) {
        int t = (r - inner * 256) / (end - inner);
        return (strip * 256 + (round - strip) * t) * R / 100;
    }
    int along = (r - end * 256) * R / 100, rp = round * R * 256 / 100;
    int q = rp * rp - along * along;
    return q > 0 ? (int)isqrt((u32)q) : 0;
}

static void star_init(void)
{
    const int R = STAR_R;
    for (int q = 0; q < RQ; q++) {
        int rad = q * 64 + 32;
        ppa[q] = (int)((long long)rad * 256 / 10430);
        int hl = tear_half(rad, 4, 1, 62, 3), hs = tear_half(rad, 24, 1, 45, 3);
        half_long[q] = (u16)(hl < 0 ? 0 : hl * 10430 / rad + 1);
        half_short[q] = (u16)(hs < 0 ? 0 : hs * 10430 / rad + 1);
    }
    for (int i = 0; i < STAR_W * STAR_W; i++) {
        int rad = star_rad[i];
        u16 a = star_ang[i];
        int j = (int)(((u32)a * 14 + 32768) >> 16) % 14;
        int poff = (int)a - (int)((u32)j * 65536 / 14);
        if (poff > 32768) poff -= 65536;
        if (poff < 0) poff = -poff;
        int h = j & 1 ? tear_half(rad, 24, 1, 45, 2) : tear_half(rad, 4, 1, 62, 3);
        int across = (int)((long long)poff * rad / 10430);
        int pl = h < 0 ? 0 : h - across + 128;
        /* and the plate's hole at each hour */
        int hp = (int)(((u32)a * 12 + 32768) >> 16) % 12;
        int ho = (short)(u16)(a - (u16)(hp * 65536 / 12));
        int ap = (int)((long long)(ho < 0 ? -ho : ho) * rad / 10430), dr = rad - RING_R;
        int ep = HOLE - (int)isqrt((u32)(ap * ap + dr * dr)) + 128;
        if (ep > pl) pl = ep;
        if (rad < R * 256 * 6 / 100) pl = 256;              /* the lit hub */
        star_plate[i] = (u8)(pl < 0 ? 0 : pl > 255 ? 255 : pl);
    }
}

HOT static void star(u16 *fb, int ms)
{
    Rect w = digital_star_rect();
    const int R = STAR_R;
    /* The disc a turn in eight minutes, from a long slot at twelve. */
    u16 disc = (u16)((long long)(ms % 480000) * 65536 / 480000);
    const u16 *ang = star_ang, *rr = star_rad;
    const u8 *plate = star_plate;
    for (int y = 0; y < STAR_W; y++) {
        u16 *p = fb + (w.y0 + y) * SCR_W + w.x0;
        for (int x = 0; x < STAR_W; x++, p++, ang++, rr++, plate++) {
            int rad = *rr;
            if (rad > R * 256 + 128) { *p = DIGITAL_BG; continue; }
            int q = rad >> 6;
            u16 rel = (u16)(*ang - disc);
            int k = (rel + 2048) >> 12;
            int off = (short)(u16)(rel - (k << 12));
            if (off < 0) off = -off;
            int h = k & 1 ? half_short[q] : half_long[q];
            int d = h ? ((h - off) * ppa[q] >> 8) + 128 : 0;
            int dr = rad - RING_R;
            if (dr > -HOLE * 2 && dr < HOLE * 2) {
                /* the disc's forty holes */
                int hd = (int)(((u32)rel * 40 + 32768) >> 16);
                int hdo = (int)rel - (int)((u32)hd * 65536 / 40);
                if (hdo < 0) hdo = -hdo;
                int ap = hdo * ppa[q] >> 8, ar = dr < 0 ? -dr : dr;
                int dist = ap > ar ? ap + (ar >> 1) - (ar >> 3) : ar + (ap >> 1) - (ap >> 3);
                int ed = HOLE - dist + 128;
                if (ed > d) d = ed;
            }
            d = d < 0 ? 0 : d > 256 ? 256 : d;
            int pl = *plate;
            int lit = d < pl ? d : pl;
            if (pl == 255 && rad < R * 256 * 6 / 100) lit = 256;
            int glow = d * 40 >> 8;               /* the disc, faintly, through the glass */
            if (glow > lit) lit = glow;
            u16 c = blend(HEX(0x140C0A), NEON, lit);
            int edge = R * 256 + 128 - rad;
            *p = edge >= 256 ? c : blend(DIGITAL_BG, c, edge);
        }
    }
}

/* ---- the face --------------------------------------------------------------- */

/* A cell at rest. */
static void still(u16 *fb, int style, int i, int ch)
{
    int k;
    const Row *r = place(style, i, &k);
    int x = r->x[k];
    switch (style) {
    case DS_SEGMENT: put_at(fb, i < 4 ? &SEG_BIG : &SEG_MID, x, r->y, ch); break;
    case DS_LUMITIME: put_at(fb, &NEON_BIG, x, r->y, ch); break;
    case DS_PLAIN: put_at(fb, i < 4 ? &TYPE_BIG : &TYPE_MID, x + r->w / 2, r->y + r->h / 2, ch); break;
    case DS_CARD: { Card c = card_at(style, i); card_still(fb, &c, ch); break; }
    case DS_ROLLER: drum(fb, i, ch, ch, 0); break;
    }
}

static void colon(u16 *fb, int cx, int y, int h, int r, u16 c)
{
    disc_put(fb, SCREEN, cx, y * 256 + h * 256 * 32 / 100, r, c, 256);
    disc_put(fb, SCREEN, cx, y * 256 + h * 256 * 68 / 100, r, c, 256);
}

void digital_draw_note(u16 *fb, const Digital *d, const char *date, int alarm)
{
    fill_rect(fb, digital_note_rect(), DIGITAL_BG);
    text_left(fb, digital_note_rect(), 8, 136, date, &F_TEXT, blend(DIGITAL_BG, lit_c, 150));
    if (alarm < 0) return;
    const Row *r = &NEXT[d->style];
    icon_put(fb, digital_note_rect(), 92, 132, ICON_BELL, &F_DOCK, lit_c, 256);
    colon(fb, NEXT_COLON_X * 256 + 128, 123, 18, 260, lit_c);
    char t[8];
    *w_hhmm(t, alarm) = 0;
    for (int k = 0; k < 4; k++) {
        int ch = t[k < 2 ? k : k + 1], x = r->x[k];
        switch (d->style) {
        case DS_SEGMENT: put_at(fb, &SEG_LOW, x, r->y, ch); break;
        case DS_LUMITIME: put_at(fb, &NEON_LOW, x, r->y, ch); break;
        case DS_PLAIN: put_at(fb, &TYPE_LOW, x + r->w / 2, r->y + r->h / 2, ch); break;
        case DS_CARD: case DS_ROLLER: {
            u16 pal[19][32];
            for (int y = 0; y < r->h; y++) {
                if (d->style == DS_CARD) card_light(pal[y], y, r->h);
                else drum_light(pal[y], &DRUM_LOW[y], y);
            }
            if (d->style == DS_CARD) {
                Card c = {x, r->y, r->w, r->h, 0, &TYPE_LOW, (const u16 (*)[32])pal};
                card_still(fb, &c, ch);
            } else {
                Drum m = {x, r->y, r->w, r->h, DRUM_LOW_PITCH, TYPE_LOW.w, TYPE_LOW.h, (TYPE_LOW.w + 1) / 2, DRUM_LOW,
                          (const u16 (*)[32])pal, {picture(&TYPE_LOW, step_on(ch, -1, 9)), picture(&TYPE_LOW, ch),
                          picture(&TYPE_LOW, step_on(ch, 1, 9)), 0}};
                drum_rows(fb, &m, 0);
            }
        } break;
        }
    }
}

void digital_open(Digital *d, int style, const Theme *theme, const char *hhmmss, u16 *fb)
{
    d->style = style;
    d->star_ms = -1;
    colours(style, theme);
    fill_rect(fb, SCREEN, DIGITAL_BG);
    colon(fb, COLON_X * 256, 18, 78, 900, lit_c);
    for (int i = 0; i < DCELLS; i++) {
        d->shown[i] = d->from[i] = hhmmss[i];
        d->t0[i] = -1;
        d->past[i] = 0;
        if (style == DS_LUMITIME && i >= 4) continue;
        still(fb, style, i, hhmmss[i]);
    }
    if (style == DS_LUMITIME) star(fb, 0);
}

int digital_step(Digital *d, const char *hhmmss, int ms, int star_ms, u16 *fb, Rect *dirty)
{
    int n = 0, style = d->style, of = CHANGE_MS[style];
    for (int i = 0; i < DCELLS; i++) {
        if (style == DS_LUMITIME && i >= 4) continue;
        Rect c = digital_cell(style, i);
        if (hhmmss[i] != d->shown[i]) {
            d->from[i] = d->shown[i];
            d->shown[i] = hhmmss[i];
            d->t0[i] = ms;
            d->past[i] = 0;
        }
        if (d->t0[i] < 0) continue;
        int t = ms - d->t0[i], from = d->from[i], to = d->shown[i];
        if (t >= of || t < 0) {
            d->t0[i] = -1;
            still(fb, style, i, to);
        } else if (style == DS_CARD) {
            Card k = card_at(style, i);
            int deg = digital_leaf_angle(t, of);
            if (deg >= 90 * 256 && !d->past[i]) {
                /* Over the top: the new number's upper half is all there. */
                card_flat(fb, &k, to, 0, k.h / 2, 0, 0);
                d->past[i] = 1;
            } else {
                /* only the half the leaf is over */
                if (deg < 90 * 256) c.y1 = k.y + k.h / 2 + 3;
                else c.y0 = k.y + k.h / 2 - 3;
            }
            card_turn(fb, &k, from, to, deg);
        } else if (style == DS_ROLLER) drum(fb, i, from, to, digital_drum_turn(t, of));
        else
            shutter(fb + c.y0 * SCR_W + c.x0, picture(&NEON_BIG, from), picture(&NEON_BIG, to), flat,
                    digital_sweep(t, of) >> 8);
        dirty[n++] = c;
    }
    if (style == DS_LUMITIME && (d->star_ms < 0 || star_ms - d->star_ms >= 100 || star_ms < d->star_ms)) {
        d->star_ms = star_ms;
        star(fb, star_ms);
        dirty[n++] = digital_star_rect();
    }
    return n;
}
