/* lunation.c — see lunation.h. */
#include "lunation.h"
#include "around.h"
#include "civil.h"
#include "moon.h"
#include "shape.h"
#include "skyevents.h"
#include "words.h"

/* ---- when they are ------------------------------------------------------------------ */

#define MONTH 2551443                  /* a mean one, seconds */
#define BROWNS 953                     /* the first new moon of 2000, and when it was, near enough */
#define ONE_WAS 497640

/* When it is so much of a turn past new, the time nearest to t: as if it went
 * always as it does on the whole, and then as it does there. Within a minute. */
static long long moon_at(long long t, int phase)
{
    int off = (short)(moon_phase(t) - phase);
    long long at = t - off * (long long)MONTH / 65536;
    int still = (short)(moon_phase(at) - phase);
    return still == off ? at : at - still * (t - at) / (off - still);
}
/* Of so many new moons on from that one: the same, whichever way it is come to. */
static long long new_moon(int n) { return moon_at(ONE_WAS + n * (long long)MONTH, 0); }

static int day_there(const Place *home, long long utc, int *minute)
{
    long long secs = utc + place_offset_utc(home, utc) * 60;
    int day = (int)(secs / 86400) - (secs % 86400 < 0);
    if (minute) *minute = (int)((secs - day * 86400LL) / 60);
    return day;
}

/* What the almanacs call each month's full moon; the second one of a month;
 * and the nearest to the autumn's equinox, by the light of which they got
 * the harvest in. */
enum { BLUE = 12, HARVEST };
static int full_name(long long full, const Place *home, int south)
{
    int y, m, d, last;
    civil_from_days(day_there(home, full, 0), &y, &m, &d);
    if (d > 29) {
        civil_from_days(day_there(home, moon_at(full - MONTH, 32768), 0), &y, &last, &d);
        if (last == m) return BLUE;
        d = 30;
    }
    /* A fortnight either side of the 22nd of September; or of the 20th of March. */
    if (south ? (m == 3 && d > 5) || (m == 4 && d < 4) : (m == 9 && d > 7) || (m == 10 && d < 8)) return HARVEST;
    return (m + 11 + 6 * south) % 12;
}

void lunation_of(int day, const Place *home, Lunation *l)
{
    long long into = day * 86400LL + 43200 - ONE_WAS;
    int n = (int)(into / MONTH) - (into < 0);
    long long at = new_moon(n), next = 0;
    for (;;) {
        if (day_there(home, at, 0) > day) { next = at; at = new_moon(--n); continue; }
        if (!next) next = new_moon(n + 1);
        if (day_there(home, next, 0) > day) break;
        at = next; next = 0; n++;
    }
    l->number = BROWNS + n;
    l->at[NEW_MOON] = at;
    l->at[QUARTERS] = next;
    for (int q = FIRST_QUARTER; q < QUARTERS; q++) l->at[q] = moon_at(at + (next - at) * q / QUARTERS, q * 16384);
    for (int q = 0; q <= QUARTERS; q++) l->on[q] = day_there(home, l->at[q], 0);
    l->south = home->lat < 0;
    l->name = full_name(l->at[FULL_MOON], home, l->south);
}

/* Noon there; but for an hour, before there were rules for it. */
static long long noon(const Place *home, int day)
{
    return day < 0 ? day * 86400LL + 43200 - home->std * 60 : place_to_utc(home, (u32)day * 86400u + 43200u);
}

void lunation_day(const Lunation *l, const Place *home, int day, long long now, MoonDay *d)
{
    long long at = day == l->today ? now : noon(home, day), shade;
    int q = 0;
    d->day = day;
    d->minute = -1;
    d->eclipse = SKY_NOTHING;
    while (q < QUARTERS && l->on[q] <= day) q++;
    q--;
    d->phase = 2 * q + 1;
    if (l->on[q] == day) {
        at = l->at[q];
        d->phase = 2 * q;
        day_there(home, at, &d->minute);
    }
    int grade = d->phase == 2 * FULL_MOON ? moon_eclipse(at - 7200, &shade) : -1;
    if (grade >= 0 && shade < at + 7200) {
        /* At its darkest, which is not at its fullest but nearly. */
        at = shade;
        day_there(home, at, &d->minute);
        d->eclipse = SKY_MOON_ECLIPSE;
        d->grade = grade;
    } else if (d->phase == 2 * NEW_MOON && sky_event(day) == SKY_SUN_ECLIPSE) d->eclipse = SKY_SUN_ECLIPSE;
    moon_sky(at, home->lat, home->lon, &d->sky);
}

/* ---- the wreath ---------------------------------------------------------------------- */

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};
#define CX 80
#define CY 80
#define HUB (MOON_R / 2)               /* the one in the middle */
#define HAND 11264                     /* its hand's middle, from there; the dates', the moons' and the notes': Q8 */
#define DATES 13950
#define MOONS 17792
#define NOTES 19712
#define SMALL 1459                     /* a moon's half */
#define ROUND 1790                     /* and that of a ring round it, and half its line */
#define LINE 112
#define CELL 2086                      /* what is its own, and none of the next one's moon is in it */
#define REACH 79                       /* and all there is, pixels */

typedef struct { int sn, cs; } Way;
static Way way(const Lunation *l, int k)
{
    u16 a = (u16)(65536 * k / lunation_days(l));
    return (Way){isin(a), icos(a)};
}
static int along_x(Way w, int r) { return CX * 256 + (r * w.sn >> 14); }
static int along_y(Way w, int r) { return CY * 256 - (r * w.cs >> 14); }

/* The page, and nothing else, as far as that from a place. */
static void wipe(u16 *fb, int cx, int cy, int r)
{
    for (int y = (cy - r) >> 8; y <= (cy + r) >> 8; y++) {
        int dy = y * 256 + 128 - cy, left = r * r - dy * dy;
        if (y < 0 || y >= SCR_H || left <= 0) continue;
        int w = (int)isqrt((u32)left);
        fill_rect(fb, rect_clip((Rect){(cx - w + 127) >> 8, y, ((cx + w - 128) >> 8) + 1, y + 1}, SCREEN), MOON_PAGE);
    }
}

/* How far round it is at a day's noon: a turn is a quarter from each of the
 * four to the next, and between them it goes much as if it were even. */
static u16 phase_of(const Lunation *l, int day)
{
    long long t = l->at[NEW_MOON] + (day - l->on[NEW_MOON]) * 86400LL;
    int q = 0;
    while (q < QUARTERS - 1 && t >= l->at[q + 1]) q++;
    return (u16)(q * 16384 + (t - l->at[q]) * 16384 / (l->at[q + 1] - l->at[q]));
}

static Rect cell(Way w)
{
    int x = along_x(w, MOONS), y = along_y(w, MOONS), nx = along_x(w, NOTES), ny = along_y(w, NOTES);
    int x0 = x < nx ? x : nx, y0 = y < ny ? y : ny, x1 = x > nx ? x : nx, y1 = y > ny ? y : ny;
    return rect_clip((Rect){(x0 - CELL) >> 8, (y0 - CELL) >> 8, (x1 + CELL + 255) >> 8, (y1 + CELL + 255) >> 8}, SCREEN);
}

static void wipe_moon(u16 *fb, const Lunation *l, int k)
{
    Way w = way(l, k);
    wipe(fb, along_x(w, MOONS), along_y(w, MOONS), CELL);
    wipe(fb, along_x(w, NOTES), along_y(w, NOTES), 1500);
}

static void put_moon(u16 *fb, const Lunation *l, int k)
{
    Way w = way(l, k);
    int day = lunation_first(l) + k, past = day < l->today, x = along_x(w, MOONS), y = along_y(w, MOONS);
    u16 lit = paint->moon_lit, dark = mix(MOON_PAGE, paint->moon_dark, 150), phase = phase_of(l, day);
    if (l->south) phase = (u16)-phase;
    if (day == l->on[FULL_MOON] && sky_event(day) == SKY_MOON_ECLIPSE) lit = HEX(0xD0633C);
    draw_moon(fb, SCREEN, x, y, SMALL, phase, past ? mix(MOON_PAGE, lit, 120) : lit, past ? mix(MOON_PAGE, dark, 160) : dark);
    if (day == l->on[NEW_MOON] && sky_event(day) == SKY_SUN_ECLIPSE) ring_put(fb, SCREEN, x, y, SMALL - 80, 120, AMBER, past ? 130 : 256);
}

/* What is round it, over it and its neighbours: today's ring, or the cursor's;
 * and its notes'. */
static void put_round(u16 *fb, const Lunation *l, int k, const MoonDay *d)
{
    Way w = way(l, k);
    int day = lunation_first(l) + k, past = day < l->today, nx = along_x(w, NOTES), ny = along_y(w, NOTES), n = -1;
    int on = d->cross && day == d->day;
    if (on || day == l->today)
        ring_put(fb, SCREEN, along_x(w, MOONS), along_y(w, MOONS), ROUND, LINE, !on ? CYAN : day == l->today ? INK : PRIMARY, 256);
    const struct { u32 has; u16 ink; } DOT[3] = {{l->whole, AMBER}, {l->morning, MORNING}, {l->evening, EVENING}};
    for (int i = 0; i < 3; i++) n += DOT[i].has >> k & 1;
    for (int i = 0, off = -n * 500; i < 3; i++) {
        if (!(DOT[i].has >> k & 1)) continue;
        disc_put(fb, SCREEN, nx + (off * w.cs >> 14), ny + (off * w.sn >> 14), 380, DOT[i].ink, past ? 150 : 256);
        off += 1000;
    }
}

Rect lunation_draw_moon(u16 *fb, const Lunation *l, int k, const MoonDay *d)
{
    put_moon(fb, l, k);
    put_round(fb, l, k, d);
    return cell(way(l, k));
}

/* Its date, on the inside. */
static void put_date(u16 *fb, const Lunation *l, int k)
{
    Way w = way(l, k);
    int day = lunation_first(l) + k, y, m, d;
    char buf[4];
    civil_from_days(day, &y, &m, &d);
    *w_num(buf, d) = 0;
    u16 ink = civil_weekday(day) == 0 ? RED : day == l->today ? CYAN : INK;
    text_put(fb, SCREEN, along_x(w, DATES) - text_wide(&F_TINY, buf) / 2, (along_y(w, DATES) + 3 * 256 + 128) >> 8, buf, &F_TINY, ink,
             day < l->today ? 110 : 256);
}

/* ---- the one in the middle, and its hand ------------------------------------------------ */

/* Four pixels, two of a row and two of another, down pixels on, are one. */
HOT_NEAR_IN(PART_MOON) static void halve(u16 *to, const u16 *from, int down, int n)
{
    const u32 RB = 0x7C1F7C1F, G = 0x03E003E0;
    for (; n; n--, from += 2) {
        u32 a = *(const u32 *)(const void *)from, b = *(const u32 *)(const void *)(from + down);
        u32 rb = (a & RB) + (b & RB), g = (a & G) + (b & G);
        rb = (rb & 0xFFFF) + (rb >> 16) + 0x0802;
        g = (g & 0xFFFF) + (g >> 16) + 0x40;
        *to++ = (u16)((rb >> 2 & 0x7C1F) | (g >> 2 & 0x03E0));
    }
}

Rect lunation_draw_hub(u16 *fb, u16 *room, const MoonDay *d, int fine)
{
    fill_rect(room, moon_rect(), MOON_PAGE);
    moon_draw_part(room, &d->sky, 0, fine ? MOON_ALL : MOON_ROWS);
    NEEDS(PART_MOON);
    for (int y = -HUB; y <= HUB; y++) {
        int w = (int)isqrt((u32)((HUB + 1) * (HUB + 1) - y * y));
        if (w > HUB) w = HUB;
        halve(fb + (CY + y) * SCR_W + CX - w, room + (MOON_Y + 2 * y) * SCR_W + MOON_X - 2 * w, fine ? SCR_W : 0, 2 * w + 1);
    }
    return (Rect){CX - HUB - 1, CY - HUB - 1, CX + HUB + 2, CY + HUB + 2};
}

/* To that day, from behind it. */
static void put_hand(u16 *fb, const Lunation *l, const MoonDay *d, int there)
{
    Way w = way(l, d->day - lunation_first(l));
    if (!there) wipe(fb, along_x(w, HAND), along_y(w, HAND), 1100);
    else draw_stroke(fb, SCREEN, along_x(w, HAND - 640), along_y(w, HAND - 640), along_x(w, HAND + 640), along_y(w, HAND + 640), 260, 1,
                     d->cross ? PRIMARY : CYAN);
}

/* ---- what is said beside it --------------------------------------------------------------- */

#define EDGE (SCR_W - 5)
/* The rows of a line, clear of the wreath. */
static Rect beside(int y0, int y1)
{
    int d = CY < y0 ? y0 - CY : CY >= y1 ? CY - y1 + 1 : 0;
    return (Rect){CX + (int)isqrt((u32)(REACH * REACH - d * d)) + 2, y0, SCR_W, y1};
}

static void line(u16 *fb, int y, const char *s, const Font *f, u16 c) { text_right(fb, beside(y - 9, y + 3), EDGE, y, s, f, c); }

static void put_title(u16 *fb, const Lunation *l)
{
    static const char *const NAME[LANGUAGES][14] = {
        {"Luna del Lobo", "Luna de Nieve", "Luna del Gusano", "Luna Rosa", "Luna de las Flores", "Luna de Fresa", "Luna del Ciervo",
         "Luna del Esturión", "Luna del Maíz", "Luna del Cazador", "Luna del Castor", "Luna Fría", "Luna Azul", "Luna de la Cosecha"},
        {"Wolf Moon", "Snow Moon", "Worm Moon", "Pink Moon", "Flower Moon", "Strawberry Moon", "Buck Moon",
         "Sturgeon Moon", "Corn Moon", "Hunter's Moon", "Beaver Moon", "Cold Moon", "Blue Moon", "Harvest Moon"}};
    char buf[32];
    Rect r = beside(3, 18);
    const char *name = NAME[lang][l->name];
    text_right(fb, r, EDGE, 14, name, text_px(&F_BOLD, name) > EDGE - r.x0 ? &F_TEXT : &F_BOLD, INK);
    *w_num(w_str(buf, T("lunación ", "lunation ")), l->number) = 0;
    line(fb, 26, buf, &F_SMALL, INK_2);
}

#define SAID_Y0 50
#define SAID_Y1 112
static void put_said(u16 *fb, const Lunation *l, const MoonDay *d)
{
    char buf[40], *p;
    int y, m, md, at = 60;
    fill_rect(fb, beside(SAID_Y0, SAID_Y1), MOON_PAGE);
    civil_from_days(d->day, &y, &m, &md);
    fmt_day(buf, y, m, md, 1);
    line(fb, at, buf, &F_TEXT, d->day == l->today ? CYAN : INK);
    *w_num(buf, y) = 0;
    line(fb, at += 11, buf, &F_SMALL, INK_2);

    const char *name = d->eclipse == SKY_MOON_ECLIPSE ? moon_eclipsed(d->grade)
                     : d->eclipse == SKY_SUN_ECLIPSE ? T("Eclipse de sol", "Solar eclipse") : moon_called(d->phase);
    int room = EDGE - beside(at, at + 20).x0;
    const char *rest = text_px(&F_TEXT, name) > room ? broken(name, buf, room, room, &F_TEXT) : 0;
    line(fb, at += 16, rest ? buf : name, &F_TEXT, INK);
    if (rest) line(fb, at += 11, rest, &F_TEXT, INK);
    if (d->minute >= 0) p = w_hour(w_str(buf, T(hours12 ? "" : "a las ", "at ")), d->minute);
    else p = w_str(w_num(buf, d->sky.lit), " %");
    *p = 0;
    line(fb, at + 11, buf, &F_SMALL, INK_2);
}

/* ---- the page ------------------------------------------------------------------------------- */

void lunation_draw_page(u16 *fb, const Lunation *l, const MoonDay *d)
{
    fill_rect(fb, SCREEN, MOON_PAGE);
    put_title(fb, l);
    put_said(fb, l, d);
    for (int k = 0; k < lunation_days(l); k++) put_date(fb, l, k);
    put_hand(fb, l, d, 1);
}

void lunation_draw(u16 *fb, u16 *room, const Lunation *l, const MoonDay *d)
{
    lunation_draw_page(fb, l, d);
    lunation_draw_hub(fb, room, d, 1);
    for (int k = 0; k < lunation_days(l); k++) lunation_draw_moon(fb, l, k, d);
}

/* The first is by the last. */
static int beside_it(int a, int b, int days) { int apart = (a - b + days) % days; return apart <= 1 || apart == days - 1; }

int lunation_move(u16 *fb, const Lunation *l, const MoonDay *was, const MoonDay *d, Rect *dirty)
{
    int n = 0, first = lunation_first(l);
    if (was->day != d->day) { put_said(fb, l, d); dirty[n++] = beside(SAID_Y0, SAID_Y1); }
    put_hand(fb, l, was, 0);
    put_hand(fb, l, d, 1);
    dirty[n++] = (Rect){CX - 49, CY - 49, CX + 50, CY + 50};
    /* Those that have a ring, or had: and today's, beside one of them, whose
     * is over that. */
    int days = lunation_days(l), now = l->today - first;
    u32 with = 0;
    if (now >= 0 && now < days && (beside_it(now, was->day - first, days) || beside_it(now, d->day - first, days))) with |= 1u << now;
    if (was->cross) with |= 1u << (was->day - first);
    if (d->cross) with |= 1u << (d->day - first);
    for (int k = 0; k < days; k++) if (with >> k & 1) wipe_moon(fb, l, k);
    for (int k = 0; k < days; k++) if (with >> k & 1) put_moon(fb, l, k);
    for (int k = 0; k < days; k++) if (with >> k & 1) { put_round(fb, l, k, d); dirty[n++] = cell(way(l, k)); }
    return n;
}
