/* calendar.c — see calendar.h. */
#include "calendar.h"
#include "civil.h"
#include "latin.h"
#include "moonsky.h"
#include "shape.h"
#include "skyevents.h"
#include "sundial.h"
#include "text.h"
#include "words.h"

#define LEFT 12
#define COL 31
#define TOP 33
#define ROW 20
#define WEEKS 6

#define MINOR     (paint->minor)
#define MOON_LIT  (paint->moon_lit)
#define MOON_DARK (paint->moon_dark)

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* Column of the 1st, Monday first. */
static int first_col(int y, int m) { return (civil_weekday(civil_days(y, m, 1)) + 6) % 7; }

Rect cal_cell(int y, int m, int d)
{
    int k = first_col(y, m) + d - 1;
    int x = LEFT + COL * (k % 7), yy = TOP + ROW * (k / 7);
    Rect r = {x, yy, x + COL, yy + ROW};
    return r;
}

Rect cal_title_rect(void) { Rect r = {42, 4, 198, 21}; return r; }

Rect cal_weeks_rect(void) { Rect r = {LEFT - 3, TOP, LEFT + 7 * COL + 3, TOP + WEEKS * ROW}; return r; }

u16 cal_card(int kind) { return kind == CAL_LATIN ? sundial_stone()->plate : kind == CAL_PLAIN ? paint->digits : CARD; }
/* What is written on it, and what only has to be there. */
static u16 ink_on(int kind) { return kind == CAL_LATIN ? sundial_stone()->tick : INK; }
static u16 minor_on(int kind) { return kind == CAL_LATIN ? sundial_stone()->minor : MINOR; }

void cal_draw_title(u16 *fb, const Month *m, int on)
{
    Rect r = cal_title_rect();
    fill_rect(fb, r, cal_card(m->kind));
    char buf[32], *p = buf;
    if (m->kind == CAL_LATIN) {
        if (on) w_latin(p, m->year, m->month, on);
        else w_roman(w_str(w_str(p, LATIN_MONTHS[m->month - 1]), " "), m->year);
        text_mid(fb, r, 120, 17, buf, &F_CUT_L, ink_on(m->kind));
        return;
    }
    p = w_str(p, MONTH_NAMES[lang][m->month - 1]);
    *p++ = ' ';
    *w_num(p, m->year) = 0;
    text_mid(fb, r, 120, 17, buf, &F_BOLD, INK);
}

/* What the sky has that night, small, on the left of the moon: a streak, a
 * ring for an eclipse, and two in line for a planet and the sun either side
 * of us (CalendarPageView.drawSkyMark). */
static void sky_mark(u16 *fb, Rect clip, int cx, int cy, int what)
{
    switch (what) {
    case SKY_METEORS:
        draw_stroke(fb, clip, cx - 420, cy + 420, cx + 420, cy - 420, 130, 1, CYAN);
        break;
    case SKY_SUN_ECLIPSE: case SKY_MOON_ECLIPSE:
        ring_put(fb, clip, cx, cy, 520, 125, CYAN, 256);
        break;
    case SKY_OPPOSITION:
        disc_put(fb, clip, cx - 420, cy, 250, CYAN, 256);
        disc_put(fb, clip, cx + 420, cy, 250, CYAN, 256);
        break;
    }
}

/* Its moon, under it. */
static void put_moon(u16 *fb, const Month *m, int day, Rect c, int seen)
{
    int age = (moon_phase(day * 86400LL + 43200) * MOON_AGES + 32768) >> 16;
    if (m->south) age = MOON_AGES - age;
    icon_put(fb, c, c.x0, c.y0, MOON_WHOLE, &F_MOON, MOON_DARK, seen);
    icon_put(fb, c, c.x0, c.y0, MOON_NEW + age % MOON_AGES, &F_MOON, MOON_LIT, seen);
}

/* A day, on the card or on the cursor's box. */
static void put_day(u16 *fb, const Month *m, int d, Rect c)
{
    int cx = (c.x0 + c.x1) * 128, day = civil_days(m->year, m->month, d);
    int sunday = c.x0 == LEFT + 6 * COL, today = d == m->today, past = d <= m->past;
    int seen = past ? 96 : 256;
    u16 ink = sunday ? RED : ink_on(m->kind);
    char buf[12];
    const char *mark = m->kind == CAL_LATIN ? latin_mark(m->month, d) : 0;
    if (m->kind == CAL_LATIN) w_roman(buf, d);
    else *w_num(buf, d) = 0;
    if (mark) str_take(buf, mark);

    const Font *f = m->kind == CAL_LATIN ? &F_CUT : m->kind == CAL_PLAIN ? &F_DAY : today ? &F_TEXT : &F_SMALL;
    int y = c.y0 + (m->kind == CAL_PLAIN ? 16 : 12);
    if (today && m->kind == CAL_SKY) ring_put(fb, c, cx, c.y0 * 256 + 2176, 2048, 140, CYAN, 256);
    else if (today && m->kind == CAL_PLAIN) { box_round(fb, c, (Rect){c.x0 + 1, c.y0, c.x1 - 1, c.y1 - 1}, 6, CYAN, 256); ink = paint->digits; }
    else if (today) box_lined(fb, c, (Rect){c.x0, c.y0 + 2, c.x1, c.y0 + 14}, 3, 256, ink, mix(cal_card(m->kind), ink, 26));
    text_put(fb, c, cx - text_wide(f, buf) / 2, y, buf, f, mark ? RED : ink, seen);

    if (m->kind != CAL_PLAIN) put_moon(fb, m, day, c, seen);
    if (m->kind == CAL_SKY && !past) sky_mark(fb, c, cx - 9 * 256, c.y0 * 256 + 4140, sky_event(day));
    /* Its notes', from the one that is the whole day's: side by side by the
     * moon, or one over the other by a number there is nothing else beside. */
    const struct { u32 has; u16 ink; } DOT[3] = {{m->whole, AMBER}, {m->morning, MORNING}, {m->evening, EVENING}};
    int n = -1, plain = m->kind == CAL_PLAIN, apart = plain ? 1200 : 1000;
    for (int k = 0; k < 3; k++) n += DOT[k].has >> (d - 1) & 1;
    int x = plain ? c.x1 * 256 - 800 : cx + (m->kind == CAL_SKY ? 2700 : 3400) - n * (m->kind == CAL_SKY ? 500 : 1000);
    int at = plain ? c.y0 * 256 + 2560 - n * 600 : c.y0 * 256 + (m->kind == CAL_SKY ? 1024 : 4300);
    for (int k = 0; k < 3; k++) {
        if (!(DOT[k].has >> (d - 1) & 1)) continue;
        disc_put(fb, c, x, at, 380, DOT[k].ink, past ? 150 : 256);
        *(plain ? &at : &x) += apart;
    }
}

void cal_draw_day(u16 *fb, const Month *m, int d, int cursor)
{
    Rect c = cal_cell(m->year, m->month, d);
    u16 card = cal_card(m->kind);
    fill_rect(fb, c, card);
    if (cursor && m->kind == CAL_LATIN) box_lined(fb, SCREEN, c, 3, 256, minor_on(m->kind), mix(card, minor_on(m->kind), 80));
    else if (cursor) box_lined(fb, SCREEN, c, 6, 256, PRIMARY, m->kind == CAL_PLAIN ? mix(card, PRIMARY, 60) : mix(CARD_UP, PRIMARY, 20));
    put_day(fb, m, d, c);
}

void cal_draw_weeks(u16 *fb, const Month *m)
{
    fill_rect(fb, cal_weeks_rect(), cal_card(m->kind));
    int days = civil_days_in_month(m->year, m->month);
    for (int d = 1; d <= days; d++) put_day(fb, m, d, cal_cell(m->year, m->month, d));
}

void cal_draw(u16 *fb, const Month *m)
{
    static const char *const NAME[LANGUAGES][7] = {
        {"LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM"}, {"MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"}};
    int latin = m->kind == CAL_LATIN;
    u16 arrow = latin ? minor_on(m->kind) : CYAN;
    fill_rect(fb, SCREEN, m->kind == CAL_PLAIN ? cal_card(CAL_PLAIN) : PAGE_BG);
    if (latin) box_lined(fb, SCREEN, (Rect){3, 2, 237, 158}, 5, 512, sundial_stone()->rim, cal_card(CAL_LATIN));
    else if (m->kind == CAL_SKY) box_round(fb, SCREEN, (Rect){4, 3, 236, 157}, 12, CARD, 256);
    cal_draw_title(fb, m, 0);
    icon_put(fb, SCREEN, latin ? 22 : 34, 12, ICON_LEFT, &F_ICON, arrow, 256);
    icon_put(fb, SCREEN, latin ? 217 : 206, 12, ICON_RIGHT, &F_ICON, arrow, 256);
    for (int c = 0; c < 7; c++) {
        const char *day = latin ? LATIN_DAYS[(c + 1) % 7] : NAME[lang][c];
        const Font *f = latin ? &F_CUT : &F_TINY;
        text_put(fb, SCREEN, (LEFT * 2 + COL * (2 * c + 1)) * 128 - text_wide(f, day) / 2, 29, day, f, minor_on(m->kind), 256);
    }
    cal_draw_weeks(fb, m);
}
