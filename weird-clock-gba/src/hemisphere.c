/* hemisphere.c — the earth as the clock (hemisphere.h). */
#include "hemisphere.h"
#include "around.h"
#include "civil.h"
#include "earthtab.h"
#include "moonsky.h"
#include "shape.h"
#include "turns.h"
#include "words.h"
#include <math.h>

#define CX 120
#define CY 80

#define SUN     HEX(0xFFC93C)
#define YOU     HEX(0xFF4B4B)
#define OFFICIAL HEMI_OFFICIAL
#define MOON    HEX(0xD8DEEA)
#define TICK    HEX(0x8A93A8)
#define NUMERAL HEX(0xE8E8E8)

/* Pixels, Q8 most of it. The world is as large as it goes; with the ring
 * round it, which at the console's size, in Android's proportions, left it
 * too small, and so hugs it, less. */
#define LARGE 76
#define RINGED 62
#define RING_IN Q8_(2.4)           /* the ticks, from the rim out */
#define MARKS_OUT Q8_(9.2)         /* the numbers and the moon, */
#define BEHIND 90                  /* of 256: how much there is of a dot round the back */
#define Q8_(v) ((int)((v) * 256 + 0.5))
#define TILT (int)(24.0 / 360.0 * 65536.0)
#define QUARTER 0x40000000u

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

Rect hemi_rect(void) { return (Rect){22, 0, 218, SCR_H}; }

/* ---- the arithmetic (Hemisphere) ------------------------------------------ */

static u32 turn32(double deg) { return (u32)(s64)floor(deg / 360.0 * 4294967296.0 + 0.5); }
/* The same of any number of turns, and quickly. */
u32 hemi_turn(float deg) { return turn_of(deg - 360 * floorf(deg * (1 / 360.0f) + 0.5f)); }

static u32 place_lon(const Place *p) { return (u32)((s64)p->lon * 4294967296LL / 36000); }
static int place_lat(const Place *p) { return p->lat * 65536 / 36000; }

void hemi_sky(const Place *p, u32 local, SunDay sun, Earth *e, EarthNote *pn)
{
    long long utc = place_to_utc(p, local);
    DateTime t;
    civil_from_secs(local, &t);
    e->lat = place_lat(p);
    e->lon = place_lon(p);
    e->sun_lat = (int)floor(sun.dec * (65536.0 / 360.0) + 0.5);
    /* Solar noon is where the hour angle is nought: the hour angle at
     * Greenwich, negated, is the longitude under the sun. */
    e->sun = turn32(-sun_hour_angle(utc, 0.0, sun.eot));
    e->moon_phase = moon_phase((u32)(utc < 0 ? 0 : utc));
    e->moon = e->sun + ((u32)e->moon_phase << 16);
    e->zone = turn32(place_offset_utc(p, utc) / 4.0);
    e->month = t.month;
    pn->name = place_name(p);
    pn->lat = p->lat;
    pn->lon = p->lon;
    pn->clock = t.hour * 60 + t.min;
    pn->away = 0;
    pn->solar = (int)((unsigned long long)(u32)(e->lon - e->sun + 2 * QUARTER) * 1440 >> 32);
}

Earth hemi_later(const Earth *e, float degrees)
{
    Earth l = *e;
    u32 by = hemi_turn(degrees);
    l.sun -= by;
    l.moon -= by;
    return l;
}

static int later(int minute, float degrees) { return ((minute + (int)floorf(degrees * 4)) % 1440 + 1440) % 1440; }

EarthNote hemi_note_later(const EarthNote *n, float degrees)
{
    EarthNote l = *n;
    l.clock = later(n->clock, degrees);
    l.solar = later(n->solar, degrees);
    return l;
}

Look hemi_look(const Earth *e, int view, int ring)
{
    int pole = view == HEMI_NORTH || view == HEMI_SOUTH;
    return (Look){(u8)view, (u8)(pole && ring), (u8)(view == HEMI_GLOBE && e->lon - e->sun < 2 * QUARTER)};
}

int hemi_radius(Look k) { return k.ring ? RINGED : LARGE; }

void hemi_over(const Earth *e, Look k, u32 *lon, int *lat)
{
    *lon = k.view == HEMI_HERE ? e->lon : k.left ? e->sun + QUARTER : e->sun - QUARTER;
    *lat = k.view == HEMI_HERE ? e->lat : k.view == HEMI_NORTH ? 16384 : k.view == HEMI_SOUTH ? -16384 : TILT;
}

static const u8 *day_map(int month)
{
    static const u8 *const MAPS[12] = {
        earth_day_01, earth_day_02, earth_day_03, earth_day_04, earth_day_05, earth_day_06,
        earth_day_07, earth_day_08, earth_day_09, earth_day_10, earth_day_11, earth_day_12};
    return MAPS[(month - 1) % 12];
}

Ball hemi_ball(const Earth *e, u32 lon, int lat, int r)
{
    Ball b = {.cx = CX, .cy = CY, .r = r, .lon = lon, .lat = lat, .day = day_map(e->month), .night = earth_night};
    ball_sun(&b, e->sun, e->sun_lat);
    return b;
}

u16 hemi_bearing(int view, u32 from_sun)
{
    u16 a = (u16)(from_sun >> 16);
    return view == HEMI_SOUTH ? (u16)-a : a;
}

/* ---- round it ------------------------------------------------------------------ */

/* So far from the middle at a bearing, Q8. */
static void at_bearing(u16 a, int dist, int *x, int *y)
{
    *x = CX * 256 + (dist * icos(a) >> 14);
    *y = CY * 256 - (dist * isin(a) >> 14);
}

void hemi_draw_sun(u16 *fb, int x, int y)
{
    disc_put(fb, SCREEN, x, y, Q8_(3.4), SUN, 256);
    for (int i = 0; i < 8; i++) {
        int c = icos((u16)(i << 13)), s = isin((u16)(i << 13));
        draw_stroke(fb, SCREEN, x + (c * Q8_(4.7) >> 14), y + (s * Q8_(4.7) >> 14), x + (c * Q8_(6.5) >> 14),
                    y + (s * Q8_(6.5) >> 14), Q8_(0.35), 0, blend(SPACE, SUN, 150));
    }
}

/* The sun, on one side: nailed there, where noon would be. */
static void draw_sun(u16 *fb, Look k)
{
    if (k.view == HEMI_HERE) return;
    int out = k.ring ? RINGED * 256 + MARKS_OUT : HEMI_SUN * 256;
    hemi_draw_sun(fb, CX * 256 + (k.left ? -out : out), CY * 256);
}

/* One of the ring's numbers: where it is put, x in Q8. */
static void number_at(Look k, int hour, char s[4], int *x, int *y)
{
    *w_num(s, hour) = 0;
    at_bearing(hemi_bearing(k.view, (u32)(hour - 12) * (u32)(4294967296ULL / 24)), RINGED * 256 + MARKS_OUT + 256, x, y);
    *x -= text_wide(&F_SMALL, s) / 2;
    *y = (*y + Q8_(3.8)) >> 8;
}

void hemi_draw_round(u16 *fb, Look k, int bare)
{
    fill_rect(fb, SCREEN, SPACE);
    if (bare) return;
    draw_sun(fb, k);
    if (!k.ring) return;
    /* The twenty-four hours of the sun round the outside, on the views from
     * over a pole, where the angle round the disc is a longitude. */
    for (int hour = 0; hour < 24; hour++) {
        u16 a = hemi_bearing(k.view, (u32)(hour - 12) * (u32)(4294967296ULL / 24));
        int major = hour % 6 == 0, x0, y0, x1, y1;
        at_bearing(a, RINGED * 256 + RING_IN, &x0, &y0);
        at_bearing(a, RINGED * 256 + RING_IN + (major ? Q8_(3) : Q8_(1.8)), &x1, &y1);
        draw_stroke(fb, SCREEN, x0, y0, x1, y1, major ? Q8_(0.45) : Q8_(0.3), 0, blend(SPACE, TICK, major ? 235 : 150));
        if (hour % 3 || hour == 12) continue;
        char s[4];
        number_at(k, hour, s, &x0, &y0);
        text_put(fb, SCREEN, x0, y0, s, &F_SMALL, NUMERAL, 230);
    }
}

void hemi_round(u16 *fb, const u16 *still, int r)
{
    for (int y = 0; y < SCR_H; y++) {
        int d = r * r * 4 - (2 * (y - CY) + 1) * (2 * (y - CY) + 1), half = d <= 0 ? 0 : ((int)isqrt((u32)d) + 1) >> 1;
        Rect a = around_row(y, hemi_rect().x0, hemi_rect().x1), b = a;
        a.x1 = CX - half;
        b.x0 = CX + half;
        for (int side = 0; side < 2; side++, a = b) {
            if (a.x1 <= a.x0) continue;
            if (still) copy_rect(fb, still, a);
            else fill_rect(fb, a, SPACE);
        }
    }
}

/* ---- over it --------------------------------------------------------------------- */

/* A dot, the ring round it and half of how thick that is, Q8; one over the
 * diameter of each, Q16 of Q8; and how much of the dot there is at its edge.
 * A city's is smaller than yours. */
typedef struct { short dot, ring, half, most_dot; int of_dot, of_ring; } Kind;
#define KIND(d, r, h) {Q8_(d), Q8_(r), Q8_(h), 128, (int)(32768 / (d)), (int)(32768 / (r))}
static const Kind A_CITY = KIND(1.4, 2.9, 0.4), IS_YOU = KIND(1.7, 3.7, 0.45);

typedef struct { int x, y, behind; } Spot;         /* Q8 */

static Spot spot_of(const Ball *b, u32 lon, int lat)
{
    int at[3];
    ball_at(b, lon, lat, at);
    return (Spot){b->cx * 256 + (at[0] * b->r >> 6), b->cy * 256 - (at[1] * b->r >> 6), at[2] < 0};
}

/* A bead is smaller than the pixels it falls on: of each, as much as there
 * is of a square as large as it, whose half side that is. */
#define BEAD Q8_(0.638)
HOT_NEAR_IN(PART_SPIN) static void bead(u16 *fb, int x, int y, u16 c, int alpha)
{
    const u32 ink = spread(c);
    const int x0 = x - BEAD, x1 = x + BEAD, y0 = y - BEAD, y1 = y + BEAD;
    for (int py = y0 & ~255; py < y1; py += 256) {
        int h = (y1 < py + 256 ? y1 : py + 256) - (y0 > py ? y0 : py);
        for (int px = x0 & ~255; px < x1; px += 256) {
            int w = (x1 < px + 256 ? x1 : px + 256) - (x0 > px ? x0 : px);
            u16 *p = fb + (py >> 8) * SCR_W + (px >> 8);
            *p = blend_spread(*p, ink, ((h * w >> 8) * alpha + 1024) >> 11);
        }
    }
}

/* The beads from the pole out along a bearing, short of the rim, and clear
 * of the dot (HemisphereView.beads). */
#define BEAD_STEP Q8_(3.85)
#define BEAD_CLEAR Q8_(3.1)
static void beads(u16 *fb, const Ball *b, u16 a, u16 c, int from, int dot, int alpha)
{
    for (int d = from; d <= b->r * 256 - Q8_(2.6); d += BEAD_STEP) {
        int x, y;
        if (d - dot <= BEAD_CLEAR && dot - d <= BEAD_CLEAR) continue;
        at_bearing(a, d, &x, &y);
        bead(fb, x, y, c, 230 * alpha >> 8);
    }
}

/* Those to your hour, red, and to your clock's, blue; if there are hours for
 * them to point at. */
static void hours(u16 *fb, const Earth *e, const Ball *b, Look k)
{
    if (!k.ring) return;
    NEEDS(PART_SPIN);
    Spot s = spot_of(b, e->lon, e->lat);
    int alpha = s.behind ? BEHIND : 256, far = icos((u16)e->lat) * b->r >> 6;
    if (far > 256) beads(fb, b, hemi_bearing(k.view, e->lon - e->sun), YOU, b->r * 41, far, alpha);
    beads(fb, b, hemi_bearing(k.view, e->zone - e->sun), OFFICIAL, b->r * 26, -100000, alpha);
}

/* A dot with its ring, within a rectangle; and how far a pixel is from
 * either, without a root: half of how much further its square is, over the
 * radius, and what that is too much by. */
HOT_NEAR_IN(PART_SPIN) static void spot_put(u16 *fb, Rect box, int cx, int cy, const Kind *k, u16 c, int alpha)
{
    const u32 ink = spread(c);
    const int most = 2 * k->half < 256 ? 2 * k->half : 256, d2_ = k->dot * k->dot >> 8, r2 = k->ring * k->ring >> 8;
    const int from = (k->ring - k->half - 128) * (k->ring - k->half - 128) >> 8, to = (k->ring + k->half + 128) * (k->ring + k->half + 128) >> 8;
    for (int y = box.y0; y < box.y1; y++) {
        int dy = y * 256 + 128 - cy, dx = box.x0 * 256 + 128 - cx;
        u16 *p = fb + y * SCR_W + box.x0;
        for (int i = box.x1 - box.x0; i > 0; i--, p++, dx += 256) {
            int far = (dx * dx + dy * dy) >> 8, cov;
            if (far >= to) continue;
            if (far < from) {
                int e = (far - d2_) * k->of_dot >> 16;
                cov = k->most_dot - e + ((e * e >> 8) * k->of_dot >> 16);
                if (cov > 256) cov = 256;
            } else {
                int e = (far - r2) * k->of_ring >> 16;
                e -= (e * e >> 8) * k->of_ring >> 16;
                cov = k->half + 128 - (e < 0 ? -e : e);
                if (cov > most) cov = most;
            }
            if (cov > 0) *p = blend_spread(*p, ink, ((cov * alpha >> 8) + 4) >> 3);
        }
    }
}

static void spot(u16 *fb, Rect box, Spot s, const Kind *k, u16 c)
{
    NEEDS(PART_SPIN);
    spot_put(fb, box, s.x, s.y, k, c, s.behind ? BEHIND : 256);
}

/* What there is of a row for either: as far as what is written in the
 * corners, which is what is put back. */
static Rect spot_room(Spot s)
{
    Rect r = {(s.x >> 8) - 5, (s.y >> 8) - 5, (s.x >> 8) + 6, (s.y >> 8) + 6}, h = hemi_rect();
    if (r.y0 < 0) r.y0 = 0;
    if (r.y1 > SCR_H) r.y1 = SCR_H;
    /* The least there is is at its first row or its last, or where the
     * corners begin or leave off. */
    const int rows[4] = {r.y0, r.y1 - 1, 3, 156};
    for (int i = 0; i < 4; i++) {
        if (rows[i] < r.y0 || rows[i] >= r.y1) continue;
        Rect row = around_row(rows[i], h.x0, h.x1);
        if (row.x0 > r.x0) r.x0 = row.x0;
        if (row.x1 < r.x1) r.x1 = row.x1;
    }
    return r;
}

/* ---- the world clock's cities ------------------------------------------------- */

#define WORD_H 11
#define WORD_NAME 60               /* a name's room in it */
#define WORD_BEHIND 166            /* one round the back is fainter, and still to be read */
#define SIDES 8                    /* of a dot: right, left, under, over, and between */

typedef struct { int x, y, w, clear; } Dot;      /* pixels; its word is that wide */
static Rect word[CITIES];
static u8 side_of[CITIES];

Rect hemi_word(int slot) { return word[slot]; }

/* What there is for a word whose top is at y, between what is written in the
 * corners: how wide, and from where. */
static int between(int y, int *x0)
{
    Rect h = hemi_rect(), top = around_row(y, h.x0, h.x1), foot = around_row(y + WORD_H - 1, h.x0, h.x1);
    *x0 = top.x0 > foot.x0 ? top.x0 : foot.x0;
    return (top.x1 < foot.x1 ? top.x1 : foot.x1) - *x0;
}

/* Where a word is, on a side of its dot: slid along until all of it is
 * where it can be, and towards the middle if it is wider than there is room
 * for (HemisphereView.wordAt). */
static Rect word_at(int side, const Dot *d)
{
    int across = side == 0 || side == 4 || side == 6 ? 1 : side == 1 || side == 5 || side == 7 ? -1 : 0;
    int down = side == 2 || side == 4 || side == 5 ? 1 : side == 3 || side == 6 || side == 7 ? -1 : 0;
    int reach = across && down ? d->clear * 7 / 10 : d->clear;
    int x = across > 0 ? d->x + reach : across < 0 ? d->x - reach - d->w : d->x - d->w / 2;
    int y = down > 0 ? d->y + reach : down < 0 ? d->y - reach - WORD_H : d->y - WORD_H / 2;
    y = clampi(y, 3, 157 - WORD_H);
    int from, wide;
    while ((wide = between(y, &from)) < d->w) y += y < CY ? 1 : -1;
    x = clampi(x, from, from + wide - d->w);
    return (Rect){x, y, x + d->w, y + WORD_H};
}

/* How much of each other two of them cover. */
static int covers(Rect a, Rect b)
{
    Rect c = rect_clip(a, b);
    return rect_empty(c) ? 0 : (c.x1 - c.x0) * (c.y1 - c.y0);
}

static Rect about(int x, int y, int half) { return (Rect){x - half, y - half, x + half + 1, y + half + 1}; }

/* Each city's dot; and its name and its clocks' time, on whichever side of
 * the dot covers least of the others, of you and of what they say; on the
 * one it was on, unless another is better by more than a sliver
 * (HemisphereView.sideFor). The ring's numbers and the moon are to be seen
 * too, if they can. */
__attribute__((noinline)) static void draw_cities(u16 *fb, const Earth *e, const Ball *b, Look k, const City *city, int n)
{
    Dot dot[CITIES];
    Rect round_it[9];
    int marks = 0, behind[CITIES];
    char said[CITIES][16];
    Spot you = spot_of(b, e->lon, e->lat);
    int yx = you.x >> 8, yy = you.y >> 8;
    for (int hour = 0; hour <= 24 && k.ring; hour += 3) {
        int x, y;
        at_bearing(hour < 24 ? (u16)(hour * 65536 / 24) : hemi_bearing(k.view, e->moon - e->sun), b->r * 256 + MARKS_OUT, &x, &y);
        round_it[marks++] = about(x >> 8, y >> 8, 5);
    }
    for (int i = 0; i < n; i++) {
        const Place *p = &PLACES[city[i].place];
        Spot s = spot_of(b, place_lon(p), place_lat(p));
        behind[i] = s.behind;
        spot(fb, spot_room(s), s, &A_CITY, world_colour(city[i].slot));
        char *q = w_hour(said[i], city[i].minute);
        if (city[i].days) q = w_str(q, city[i].days < 0 ? " -1" : " +1");
        *q = 0;
        int name = text_px(&F_TINY, place_name(p));
        dot[i] = (Dot){s.x >> 8, s.y >> 8, (name > WORD_NAME ? WORD_NAME : name) + 4 + text_px(&F_TINY, said[i]) + 6, 5};
        word[city[i].slot] = word_at(side_of[city[i].slot], &dot[i]);
    }
    /* Twice round: the first put down did not know where the last would
     * have to go. */
    for (int j = 0; j < 2 * n; j++) {
        int i = j % n, slot = city[i].slot, best = side_of[slot], least = 1 << 30;
        for (int side = 0; side < SIDES; side++) {
            Rect w = word_at(side, &dot[i]);
            int cost = 100 * covers(w, about(yx, yy, 4)) + side;
            for (int m = 0; m < marks; m++) cost += 60 * covers(w, round_it[m]);
            for (int m = 0; m < n; m++) {
                cost += 100 * covers(w, about(dot[m].x, dot[m].y, 3));
                if (m != i) cost += 100 * covers(w, word[city[m].slot]);
            }
            if (side == side_of[slot]) cost -= 100 * WORD_H * WORD_H / 5;
            if (cost < least) { least = cost; best = side; }
        }
        side_of[slot] = (u8)best;
        word[slot] = word_at(best, &dot[i]);
    }
    for (int i = 0; i < n; i++) {
        Rect w = word[city[i].slot];
        int alpha = behind[i] ? WORD_BEHIND : 256, name = dot[i].w - 10 - text_px(&F_TINY, said[i]);
        u16 c = blend(0, world_colour(city[i].slot), alpha);
        box_round(fb, SCREEN, w, 4, 0, 160 * alpha >> 8);
        text_fit(fb, w, w.x0 + 3, w.y1 - 2, place_name(&PLACES[city[i].place]), &F_TINY, c, name);
        text_put(fb, w, (w.x0 + 7 + name) * 256, w.y1 - 2, said[i], &F_TINY, INK, alpha);
    }
}

void hemi_dress(u16 *fb, const u16 *still, const Earth *e, const Ball *b, Look k, const City *city, int n)
{
    around_restore(fb, still, hemi_rect().x0, hemi_rect().x1);
    /* The moon, at the hour its own meridian keeps, with its phase. */
    if (k.ring) {
        int x, y;
        at_bearing(hemi_bearing(k.view, e->moon - e->sun), b->r * 256 + MARKS_OUT, &x, &y);
        /* A number that it would lean on gives way to it, whole. */
        for (int hour = 0; hour < 24; hour += 3) {
            char s[4];
            int nx, ny;
            if (hour == 12) continue;
            number_at(k, hour, s, &nx, &ny);
            Rect r = {nx >> 8, ny - 8, ((nx + text_wide(&F_SMALL, s)) >> 8) + 1, ny + 1};
            if (covers(r, about(x >> 8, y >> 8, 4))) fill_rect(fb, r, SPACE);
        }
        ring_put(fb, SCREEN, x, y, Q8_(3), Q8_(0.35), MOON, 120);
        draw_moon(fb, SCREEN, x, y, Q8_(3), e->moon_phase, MOON, SPACE);
    }
    if (n) draw_cities(fb, e, b, k, city, n);
    hours(fb, e, b, k);
    Spot you = spot_of(b, e->lon, e->lat);
    spot(fb, spot_room(you), you, &IS_YOU, YOU);
}

/* ---- on the move ------------------------------------------------------------------ */

void hemi_lift(u16 *fb, Dots *d)
{
    while (d->n) {
        const Rect r = d->dot[--d->n].r;
        const u16 *from = d->dot[d->n].under;
        for (int y = r.y0; y < r.y1; y++) for (int x = r.x0; x < r.x1; x++) fb[y * SCR_W + x] = *from++;
    }
}

static void put_down(u16 *fb, Dots *d, Spot s, const Kind *k, u16 c)
{
    const Rect r = d->dot[d->n].r = spot_room(s);
    u16 *to = d->dot[d->n++].under;
    for (int y = r.y0; y < r.y1; y++) for (int x = r.x0; x < r.x1; x++) *to++ = fb[y * SCR_W + x];
    spot(fb, r, s, k, c);
}

void hemi_undress(u16 *fb, const u16 *still) { around_restore(fb, still, hemi_rect().x0, hemi_rect().x1); }

void hemi_show(u16 *fb, const u16 *from, const BallQuick *q, const Ball *b, int edge, int of)
{
    ball_show(fb, q);
    if (edge >= 0) ball_edge_show(fb, from, b, edge, of);
}

void hemi_dots(u16 *fb, const Earth *e, const Ball *b, Look k, const City *city, int n, Dots *d)
{
    /* From the top down, or the beam is where the highest is to be before it
     * is there; you, the last, wherever that is. */
    Spot s[CITIES];
    u8 next[CITIES];
    for (int i = 0; i < n; i++) {
        const Place *p = &PLACES[city[i].place];
        s[i] = spot_of(b, place_lon(p), place_lat(p));
        int j = i;
        for (; j && s[next[j - 1]].y > s[i].y; j--) next[j] = next[j - 1];
        next[j] = (u8)i;
    }
    hours(fb, e, b, k);
    for (int i = 0; i < n; i++) put_down(fb, d, s[next[i]], &A_CITY, world_colour(city[next[i]].slot));
    put_down(fb, d, spot_of(b, e->lon, e->lat), &IS_YOU, YOU);
}

/* ---- the corners ------------------------------------------------------------ */

int hemi_write(u16 *fb, EarthNote *was, const EarthNote *now, Rect *dirty)
{
    char buf[24];
    int n = 0, all = !was->name;
    if (was->name != now->name) {
        around_place(fb, now->name, now->lat, now->lon, now->away ? CYAN : INK, SPACE, dirty);
        n = AROUND_PLACE;
    }
    /* The two hours, in the colours of the beads that point at them. */
    if (all || was->clock != now->clock) {
        *w_hour(buf, now->clock) = 0;
        dirty[n++] = around_line(fb, TOP_RIGHT, 3, 21, 17, buf, &F_BOLD, INK, SPACE);
    }
    if (all) dirty[n++] = around_line(fb, TOP_RIGHT, 21, 31, 28, T("hora oficial", "official time"), &F_TINY, OFFICIAL, SPACE);
    if (all || was->solar != now->solar) {
        *w_hour(buf, now->solar) = 0;
        dirty[n++] = around_line(fb, LOW_RIGHT, 134, 148, 146, buf, &F_BOLD, INK, SPACE);
    }
    if (all) dirty[n++] = around_line(fb, LOW_RIGHT, 148, 158, 156, T("hora solar", "solar time"), &F_TINY, HEMI_SOLAR, SPACE);
    *was = *now;
    return n;
}
