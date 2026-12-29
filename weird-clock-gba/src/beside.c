/* beside.c — see beside.h. */
#include "beside.h"
#include "around.h"
#include "form.h"
#include "hemisphere.h"
#include "shape.h"
#include "sundial.h"
#include "text.h"

#define EDGE 6                       /* from the edge of the screen */
#define WIDE 71                      /* the column, */
#define HAIR_Y 80                    /* and what parts it in two */
#define OFF_DIAL 7                   /* clear of a dial's marks, */
#define OFF_DISC 3                   /* and of whatever there is round a disc */
#define GAP 5                        /* from a word to the next */

/* Where the face is, and how far to either side it goes in each row. */
static struct { int side, cx, cy; u16 page; u8 half[SCR_H]; } on EWRAM_BSS;

int aside_by(int sides) { return sides == 4 ? 45 : sides == 6 ? 31 : ASIDE_DISC; }

void beside_open(int side, const Dial *dial, int plate, u16 page)
{
    on.side = side;
    on.page = page;
    on.cx = (dial ? dial->cx : AROUND_X) + side * (dial ? aside_by(dial->sides) : ASIDE_DISC);
    on.cy = dial ? dial->cy : plate ? DIAL_Y : AROUND_Y;
    for (int y = 0; y < SCR_H; y++) {
        int near = y < on.cy ? on.cy - y - 1 : y - on.cy, half;
        if (dial) half = dial_half(dial, OFF_DIAL, near);
        else if (plate) half = DIAL_X - sundial_row(y).x0;
        else half = near >= AROUND_R ? 0 : (int)isqrt((u32)(AROUND_R * AROUND_R - near * near)) + 1;
        if (!dial && side) half += OFF_DISC;
        on.half[y] = (u8)(half > 255 ? 255 : half);
    }
    form_forget();
}

Rect beside_face(int y) { return rect_clip((Rect){on.cx - on.half[y], y, on.cx + on.half[y], y + 1}, (Rect){0, 0, SCR_W, SCR_H}); }

Rect beside_room(int y0, int y1)
{
    int half = 0;
    for (int y = y0; y < y1; y++) if (on.half[y] > half) half = on.half[y];
    return on.side == ASIDE_DAY ? (Rect){on.cx + half, y0, SCR_W, y1} : (Rect){0, y0, on.cx - half, y1};
}

/* A line of it: what of the screen is its own, and from where to where it
 * goes: as wide as the column, or less, if the face comes into it. */
typedef struct { Rect r; int x0, x1; } Line;

static Line line(int y0, int y1)
{
    Line l = {.r = beside_room(y0, y1)};
    if (on.side == ASIDE_DAY) {
        l.x1 = SCR_W - EDGE;
        l.x0 = l.r.x0 > l.x1 - WIDE ? l.r.x0 : l.x1 - WIDE;
    } else {
        l.x0 = EDGE;
        l.x1 = l.r.x1 < EDGE + WIDE ? l.r.x1 : EDGE + WIDE;
    }
    return l;
}

/* All there is of it from the edge of the screen to the face. */
static int room(const Line *l) { return on.side == ASIDE_DAY ? l->x1 - l->r.x0 : l->r.x1 - l->x0; }

/* By the edge of the screen, and as far towards the face as it needs. */
static void put(u16 *fb, const Line *l, int y, const char *s, const Font *f, u16 c)
{
    if (on.side == ASIDE_TIME) text_fit(fb, l->r, l->x0, y, s, f, c, room(l));
    else if (text_px(f, s) <= room(l)) text_right(fb, l->r, l->x1, y, s, f, c);
    else text_fit(fb, l->r, l->r.x0, y, s, f, c, room(l));
}

/* That, on a line of its own. */
static void say(u16 *fb, int y, const char *s, const Font *f, u16 c)
{
    Line l = line(y - f->cap - 2, y + 2);
    if (form_part(fb, l.r, says(c, s))) put(fb, &l, y, s, f, c);
}

/* What something is called, and what it is, at either end of the column. */
static void pair(u16 *fb, int y, const char *what, u16 c, const char *is)
{
    Line l = line(y - 8, y + 2);
    if (!form_part(fb, l.r, says(says(c, what), is))) return;
    text_left(fb, l.r, l.x0, y, what, &F_TINY, c);
    text_right(fb, l.r, l.x1, y, is, &F_TINY, INK);
}

static void hair(u16 *fb, int y, int from)
{
    Line l = line(y, y + 1);
    if (l.x0 < from) l.x0 = from;
    if (form_part(fb, l.r, (u32)l.x0)) fill_rect(fb, (Rect){l.x0, y, l.x1, y + 1}, CARD_LINE);
}

/* When the sun comes up and goes down; or that it does not. */
static void sun_line(u16 *fb, int y, const DayNight *s)
{
    char buf[24], *p = buf;
    Line l = line(y - 10, y + 2);
    if (s->turns) p = w_figures(w_str(w_figures(p, s->rise), " – "), s->set);
    else p = w_str(p, s->up ? T("no se pone", "does not set") : T("no sale", "does not rise"));
    *p = 0;
    if (!form_part(fb, l.r, says(1, buf))) return;
    icon_put(fb, l.r, l.x0 + 5, y - 4, ICON_SUN, &F_ICON, AMBER, 256);
    text_right(fb, l.r, l.x1, y, buf, &F_TINY, INK);
}

int week_of(int day)
{
    /* It is of the year its Thursday is of. */
    int thursday = day - (civil_weekday(day) + 6) % 7 + 3, y, m, d;
    civil_from_days(thursday, &y, &m, &d);
    return (thursday - civil_days(y, 1, 1)) / 7 + 1;
}

/* A sheet of paper with a corner turned up, and so many more behind it. */
static void sheet(u16 *fb, Rect r, const char *s, int more)
{
    enum { FOLD = 6 };
    if (more) box_round(fb, r, (Rect){r.x0 + 3, r.y0 + 3, r.x1, r.y1}, 1, SHEET_FOLD, 256);
    r.x1 -= 2;
    r.y1 -= 2;
    for (int y = r.y0; y < r.y1; y++) {
        int cut = y - (r.y1 - FOLD);
        fill_rect(fb, (Rect){r.x0, y, r.x1 - (cut > 0 ? cut : 0), y + 1}, SHEET);
        if (cut >= 0) fill_rect(fb, (Rect){r.x1 - FOLD, y, r.x1 - cut, y + 1}, SHEET_FOLD);
    }
    text_wrap(fb, r, r.x0 + 4, r.y0 + 9, s, &F_TINY, SHEET_INK, r.x1 - r.x0 - 4 - FOLD, 9, 2, 0);
}

void beside_day(u16 *fb, const BesideDay *d)
{
    const DateTime *t = &d->t;
    const int minute = t->hour * 60 + t->min;
    char buf[48], *p;
    form_page_on(fb, 0, 0, 1, on.page);
    /* The time by the edge, and the day of the week as it fits before it. */
    Line l = line(4, 18);
    if (form_part(fb, l.r, says_n((u32)t->wday, minute))) {
        const Font *f = &F_TEXT;
        const char *s = DAY_NAMES[lang][t->wday];
        int x = l.x1 - hour_wide(minute, &F_BOLD), most = x - GAP - l.r.x0;
        hour_put(fb, l.r, x, 15, minute, &F_BOLD, INK);
        if (text_px(f, s) > most) f = &F_SMALL;
        if (text_px(f, s) > most) { f = &F_TEXT; s = DAY_3[lang][t->wday]; }
        x -= GAP + text_px(f, s);
        text_left(fb, l.r, x < l.x0 ? x : l.x0, 15, s, f, CYAN);
    }
    *w_num(buf, t->day) = 0;
    say(fb, 54, buf, &F_BIG, INK);
    l = line(59, 69);
    *w_num(w_str(w_str(buf, MONTH_NAMES[lang][t->month - 1]), " "), t->year) = 0;
    if (text_px(&F_TINY, buf) > room(&l)) *w_num(w_str(w_str(buf, MONTH_3[lang][t->month - 1]), " "), t->year) = 0;
    say(fb, 67, buf, &F_TINY, INK_2);
    hair(fb, HAIR_Y, 0);
    /* What day that is of others; and its sun and its moon. */
    int y = 95, today = civil_days(t->year, t->month, t->day);
    *w_num(buf, week_of(today)) = 0;
    pair(fb, y, T("semana", "week"), INK_2, buf);
    y += 11;
    p = w_num(buf, today - civil_days(t->year, 1, 1) + 1);
    *w_num(w_str(p, T(" de ", " of ")), civil_is_leap(t->year) ? 366 : 365) = 0;
    pair(fb, y, T("día", "day"), INK_2, buf);
    sun_line(fb, y += 13, d->sun);
    y += 13;
    l = line(y - 9, y + 2);
    *w_str(w_num(buf, d->lit), " %") = 0;
    if (form_part(fb, l.r, says_n((u32)d->lit, d->phase >> 8))) {
        const int mx = (l.x0 + 5) * 256, my = (y - 4) * 256, r = 4 * 256 + 64;
        draw_moon(fb, l.r, mx, my, r, d->phase, paint->moon_lit, paint->moon_dark);
        ring_put(fb, l.r, mx, my, r, 100, paint->moon_dark, 256);      /* the lit side is as light as paper */
        text_right(fb, l.r, l.x1, y, buf, &F_TINY, INK);
    }
    /* What is noted down for it; or else what there is next to see. */
    l = line(137, 159);
    if (!form_part(fb, l.r, says(says(says_n(says(1, d->note ? d->note : ""), d->notes), d->sky), d->when))) return;
    if (d->note) sheet(fb, (Rect){l.x0 - 2, 137, l.x1 + 3, 159}, d->note, d->notes > 1);
    else {
        put(fb, &l, 147, d->sky, &F_TINY, d->tonight ? AMBER : INK_2);
        put(fb, &l, 156, d->when, &F_TINY, d->tonight ? AMBER : INK_3);
    }
}

/* ---- the Moon ------------------------------------------------------------------- */

/* One of its days: the Moon as it is on it, and which it is. */
static void moon_line(u16 *fb, int y, int day, int full)
{
    char buf[24] = "";
    Line l = line(y - 8, y + 3);
    if (day != NO_DAY) {
        int year, m, d;
        civil_from_days(day, &year, &m, &d);
        *w_date(buf, civil_weekday(day), m, d) = 0;
    }
    if (!form_part(fb, l.r, says((u32)full, buf)) || !buf[0]) return;
    draw_moon(fb, l.r, (l.x0 + 4) * 256 + 128, (y - 3) * 256, 4 * 256, full ? 32768 : 0, paint->moon_lit, paint->moon_dark);
    text_right(fb, l.r, l.x1, y, buf, &F_TINY, INK);
}

void beside_moon(u16 *fb, const MoonNote *m, int km, int renewed, int full)
{
    char buf[40], *p;
    form_page_on(fb, 0, 0, 2, on.page);
    say(fb, 15, m->eclipse ? moon_eclipsed(m->eclipse - 1) : moon_called(m->phase), &F_TEXT, INK);
    /* When that is, and whose sky; or what day, if it is another. */
    if (m->days) {
        int d = m->days < 0 ? -m->days : m->days;
        p = w_date(buf, civil_weekday(civil_days(m->year, m->month, m->day)), m->month, m->day);
        if (m->other_year) p = w_num(w_str(p, " "), m->year);
        *p = 0;
        Line l = line(19, 30);
        if (form_part(fb, l.r, says(0, buf))) put(fb, &l, 28, buf, &F_SMALL, CYAN);
        *w_str(w_num(w_str(buf, m->days > 0 ? "+" : "−"), d), d == 1 ? T(" día", " day") : T(" días", " days")) = 0;
        say(fb, 39, buf, &F_TINY, INK_2);
    } else {
        char day[16];
        *w_hour(buf, m->minute) = 0;
        Line l = line(19, 30);
        int wide = text_px(&F_SMALL, buf), left = room(&l) - wide - GAP - 2;
        for (int k = 1; k >= 0; k--) {
            fmt_day(day, m->year, m->month, m->day, k);
            if (text_px(&F_SMALL, day) <= left) break;
        }
        if (form_part(fb, l.r, says(says(1, day), buf))) {
            text_right(fb, l.r, l.x1, 28, buf, &F_SMALL, INK);
            text_right(fb, l.r, l.x1 - wide - GAP - 2, 28, day, &F_SMALL, CYAN);
        }
        say(fb, 39, m->place, &F_TINY, INK_2);
    }
    /* How much of it; or when it is at its darkest. */
    Line l = line(41, 65);
    if (form_part(fb, l.r, says_n((u32)m->eclipse, m->eclipse ? m->eclipse_at : m->lit))) {
        if (m->eclipse) hour_put(fb, l.r, l.x1 - hour_wide(m->eclipse_at, &F_MID), 61, m->eclipse_at, &F_MID, INK);
        else {
            *w_num(buf, m->lit) = 0;
            text_right(fb, l.r, l.x1, 63, "%", &F_TEXT, INK_2);
            text_right(fb, l.r, l.x1 - text_px(&F_TEXT, "%") - 2, 63, buf, &F_LIGHT, INK);
        }
    }
    p = buf;
    if (m->alt > 0) p = w_str(w_str(w_num(p, m->alt), T("° al ", "° ")), moon_wind(m->az));
    else if (!m->days) p = w_str(p, T("no ha salido", "not up"));
    *p = 0;
    say(fb, 74, buf, &F_TINY, INK_2);
    hair(fb, HAIR_Y, 0);
    /* It comes up and goes down, that which it does next the brighter. */
    for (int k = 0; k < 2; k++) {
        int up = m->next == 0 ? k : !k, when = up ? m->rise : m->set, y = 95 + 11 * k;
        p = when >= 0 ? w_hour(buf, when) : w_str(buf, when == MOON_NEVER ? "–" : "");
        *p = 0;
        l = line(y - 8, y + 2);
        if (!form_part(fb, l.r, says_n(says((u32)up, buf), m->next)) || !*buf) continue;
        text_left(fb, l.r, l.x0, y, up ? m->next == 0 ? T("salió", "rose") : T("sale", "rises") : T("se pone", "sets"), &F_TINY, INK_2);
        text_right(fb, l.r, l.x1, y, buf, &F_TINY, m->next == up ? INK : INK_2);
    }
    /* How far it is, by thousands. */
    p = w_num(w_str(buf, T("a ", "")), km / 1000);
    p = w_str(p, T(".", ","));
    *p++ = (char)('0' + km / 100 % 10);
    *w_str(w_2(p, km % 100), T(" km", " km away")) = 0;
    say(fb, 119, buf, &F_TINY, INK_2);
    int first = renewed != NO_DAY && renewed < full;
    moon_line(fb, 133, first ? renewed : full, !first);
    moon_line(fb, 146, first ? full : renewed, first);
}

/* ---- a place -------------------------------------------------------------------- */

void beside_place(u16 *fb, const BesidePlace *b)
{
    static const char *const CALLED[LANGUAGES][2][2] = {{{"hora oficial", "oficial"}, {"hora solar", "solar"}},
                                                        {{"official time", "official"}, {"solar time", "solar"}}};
    char buf[48], *p;
    form_page_on(fb, 0, 0, 3 + (u32)b->solar_first, on.page);
    Line l = line(5, 17);
    say(fb, 15, b->name, text_px(&F_TEXT, b->name) <= room(&l) ? &F_TEXT : &F_SMALL, b->away ? CYAN : INK);
    place_fmt_lat(buf, b->lat);
    for (p = buf; *p; p++) { }
    p = w_str(p, "  ");
    place_fmt_lon(p, b->lon);
    say(fb, 26, buf, &F_TINY, INK_2);
    /* The one in large, with what it is under it, and which half of the day,
     * for there is no room for that after it; and the other. */
    int solar = b->solar_first, minute = solar ? b->solar : b->clock;
    l = line(28, 53);
    if (form_part(fb, l.r, (u32)minute) && minute >= 0) {
        *w_figures(buf, minute) = 0;
        text_right(fb, l.r, l.x1 + 1, 51, buf, &F_LIGHT, INK);
    }
    l = line(53, 63);
    if (form_part(fb, l.r, says_n((u32)solar, hours12 && minute >= 0 ? minute / 720 : -1))) {
        int x = l.x1;
        if (hours12 && minute >= 0) {
            text_right(fb, l.r, x, 61, HALF_OF(minute), &F_TINY, INK);
            x -= text_px(&F_TINY, HALF_OF(minute)) + 4;
        }
        text_right(fb, l.r, x, 61, CALLED[lang][solar][0], &F_TINY, solar ? b->solar_ink : b->clock_ink);
    }
    minute = solar ? b->clock : b->solar;
    l = line(64, 75);
    if (form_part(fb, l.r, (u32)minute) && minute >= 0) {
        *w_hour(buf, minute) = 0;
        int wide = text_px(&F_SMALL, buf), longer = l.x1 - l.x0 - wide - GAP >= text_px(&F_TINY, CALLED[lang][!solar][0]);
        const char *s = CALLED[lang][!solar][!longer];
        text_right(fb, l.r, l.x1, 73, buf, &F_SMALL, INK);
        text_right(fb, l.r, l.x1 - wide - GAP, 73, s, &F_TINY, solar ? b->clock_ink : b->solar_ink);
    }
    hair(fb, HAIR_Y, 0);
    p = w_num(buf, b->t.day);
    *w_str(w_str(p, " "), MONTH_3[lang][b->t.month - 1]) = 0;
    l = line(88, 98);
    if (form_part(fb, l.r, says((u32)b->t.wday, buf))) {
        const char *name = DAY_NAMES[lang][b->t.wday];
        if (text_px(&F_TINY, name) + GAP + text_px(&F_TINY, buf) > l.x1 - l.x0) name = DAY_3[lang][b->t.wday];
        text_left(fb, l.r, l.x0, 96, name, &F_TINY, CYAN);
        text_right(fb, l.r, l.x1, 96, buf, &F_TINY, CYAN);
    }
    sun_line(fb, 110, b->sun);
    int light = b->sun->turns ? (b->sun->set - b->sun->rise + 1440) % 1440 : b->sun->up ? 1440 : 0;
    if (b->sun->turns) *w_hour(buf, (b->sun->rise + light / 2) % 1440) = 0;
    else *w_str(buf, "–") = 0;
    pair(fb, 123, T("mediodía", "noon"), INK_2, buf);
    p = w_str(w_num(buf, light / 60), " h");
    if (light % 60) p = w_str(w_num(w_str(p, " "), light % 60), " min");
    *p = 0;
    pair(fb, 135, T("de sol", "sun"), INK_2, buf);
    *world_ahead(buf, b->ahead) = 0;
    pair(fb, 147, b->away ? T("diferencia", "difference") : "UTC", INK_2, b->away && !b->ahead ? T("ninguna", "none") : buf);
}

/* ---- the time, and what rings --------------------------------------------------- */

static void ring_line(u16 *fb, const BesideTime *b)
{
    static const u8 ICON[] = {ICON_ALARM, ICON_ALARM, ICON_NOTE, ICON_TIMER};
    char buf[40] = "", day[16] = "", *p;
    int minute = (int)(b->at % 86400u / 60), late = minute >= 720;
    u16 c = b->rings == RINGS_ALARM ? late ? EVENING : MORNING : b->rings == RINGS_NOTE ? AMBER : b->rings ? CYAN : INK_3;
    Line l = line(83, 95);
    if (b->rings) {
        int here = civil_days(b->t.year, b->t.month, b->t.day), then = (int)(b->at / 86400u), y, m, d;
        civil_from_days(then, &y, &m, &d);
        if (then - here >= 7) *w_date(day, -1, m, d) = 0;
        else if (then != here) *w_str(day, DAY_3[lang][civil_weekday(then)]) = 0;
        *w_figures(buf, minute) = 0;
    }
    if (form_part(fb, l.r, says(says(says_n((u32)b->rings, late), buf), day))) {
        const char *none = T("sin alarmas", "no alarms");
        int x = l.x0 + 14, half = hours12 ? 2 + text_px(&F_TINY, HALF_OF(minute)) : 0;
        if (!b->rings && x + text_px(&F_TINY, none) > l.r.x1) x = l.x0;
        else icon_put(fb, l.r, l.x0 + 5, 89, ICON[b->rings], &F_ICON, c, 256);
        if (!b->rings) text_left(fb, l.r, x, 93, none, &F_TINY, INK_2);
        else {
            const Font *f = x + text_px(&F_TEXT, buf) + half <= l.r.x1 ? &F_TEXT : &F_SMALL;
            text_left(fb, l.r, x, 93, buf, f, INK);
            x += text_px(f, buf) + half;
            if (half) text_right(fb, l.r, x, 93, HALF_OF(minute), &F_TINY, INK);
            /* What day, if it is not this one and there is room for it. */
            int to = x + 4 + text_px(&F_TINY, day);
            if (*day && to <= l.r.x1) text_right(fb, l.r, to < l.x1 ? l.x1 : to, 93, day, &F_TINY, INK_2);
        }
    }
    say(fb, 103, b->rings ? b->what : "", &F_TINY, INK_2);
    p = buf;
    if (b->rings) p = w_in(p, b->in, 1);
    *p = 0;
    say(fb, 113, buf, &F_TINY, INK_2);
}

/* Until when there is sun, or from when; or just when, if there is no room
 * for that. */
static void light(char *p, const BesideTime *b, int brief)
{
    const DayNight *s = b->sun;
    int minute = b->t.hour * 60 + b->t.min, up = s->rise < s->set ? minute >= s->rise && minute < s->set : minute >= s->rise || minute < s->set;
    if (!s->turns) p = w_str(p, s->up ? T("no se pone", brief ? "all day" : "does not set") : T("no sale", brief ? "none" : "does not rise"));
    else if (up) p = w_hour(w_str(p, brief ? "" : T("hasta ", "until ")), s->set);
    else p = w_hour(w_str(p, brief ? "" : T("desde ", "from ")), minute < s->rise || b->again < 0 ? s->rise : b->again);
    *p = 0;
}

static const char *day_of(const City *c) { return !c->days ? "" : c->days < 0 ? " -1" : " +1"; }

/* "20:20", "8:20 pm", or "8:20p". */
static char *city_hour(char *p, int minute, int brief)
{
    if (!brief) return w_hour(p, minute);
    p = w_figures(p, minute);
    *p++ = HALF_OF(minute)[0];
    return p;
}

void beside_time(u16 *fb, const BesideTime *b)
{
    const DateTime *t = &b->t;
    const int minute = t->hour * 60 + t->min;
    char buf[64], *p;
    form_page_on(fb, 0, 0, 5, on.page);
    /* In large; and out of twelve, which half of the day it is after it, if
     * there is room for that by the longest of them, or else over it. */
    Line l = line(3, 37);
    if (form_part(fb, l.r, (u32)minute)) {
        *w_figures(buf, minute) = 0;
        text_left(fb, l.r, l.x0 - 1, 35, buf, &F_LIGHT, INK);
        if (hours12) {
            int after = l.x0 + text_px(&F_LIGHT, "12:20") + text_px(&F_TINY, "pm") <= l.r.x1;
            text_left(fb, l.r, after ? l.x0 + text_px(&F_LIGHT, buf) : l.x0, after ? 35 : 10, HALF_OF(minute), &F_TINY, INK);
        }
    }
    p = w_num(w_str(w_str(buf, DAY_NAMES[lang][t->wday]), ", "), t->day);
    *w_str(w_str(p, " "), MONTH_3[lang][t->month - 1]) = 0;
    l = line(40, 51);
    if (text_px(&F_SMALL, buf) > room(&l)) fmt_date(buf, t);
    say(fb, 49, buf, &F_SMALL, CYAN);
    say(fb, 61, b->place, &F_TINY, b->away ? CYAN : INK_2);
    l = line(63, 75);
    for (int brief = 0; brief < 2 && !b->about; brief++) {
        light(buf, b, brief);
        if (l.x0 + 14 + text_px(&F_TINY, buf) <= l.r.x1) break;
    }
    if (form_part(fb, l.r, says(!b->about, b->about ? b->about : buf))) {
        if (!b->about) icon_put(fb, l.r, l.x0 + 5, 69, ICON_SUN, &F_ICON, AMBER, 256);
        text_left(fb, l.r, b->about ? l.x0 : l.x0 + 14, 73, b->about ? b->about : buf, &F_TINY, INK_2);
    }
    hair(fb, HAIR_Y, 0);
    ring_line(fb, b);
    /* The other cities, as a table: as wide as it has to be, and if that is
     * too much, with one letter for the half of the day; and if it is yet, a
     * name is cut, but not what day it is there. */
    if (!b->cities) return;
    hair(fb, 117, 0);
    int step = b->cities == CITIES ? 10 : 12, y0 = b->cities == CITIES ? 127 : 130, most = beside_room(y0 - 8, y0 - 7).x1, to, brief = 0;
    for (;; brief++) {
        to = l.x0 + WIDE;
        for (int i = 0; i < b->cities; i++) {
            int w = l.x0 + text_px(&F_TINY, place_name(&PLACES[b->city[i].place])) + text_px(&F_TINY, day_of(&b->city[i])) + 4;
            *city_hour(buf, b->city[i].minute, brief) = 0;
            w += text_px(&F_TINY, buf);
            if (w > to) to = w;
        }
        if (to <= most || brief == hours12) break;
    }
    if (to > most) to = most;
    for (int i = 0; i < b->cities; i++) {
        int y = y0 + step * i;
        const char *name = place_name(&PLACES[b->city[i].place]), *day = day_of(&b->city[i]);
        *city_hour(buf, b->city[i].minute, brief) = 0;
        l = line(y - 8, y + 2);
        if (!form_part(fb, l.r, says_n(says(says(says(1, name), day), buf), to))) continue;
        int wide = to - 4 - text_px(&F_TINY, buf) - l.x0 - text_px(&F_TINY, day), w = text_px(&F_TINY, name);
        text_fit(fb, l.r, l.x0, y, name, &F_TINY, INK_2, wide);
        text_left(fb, l.r, l.x0 + (w < wide ? w : wide), y, day, &F_TINY, INK_2);
        text_right(fb, l.r, to, y, buf, &F_TINY, INK);
    }
}
