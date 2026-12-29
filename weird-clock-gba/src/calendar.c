/* calendar.c — see calendar.h. */
#include "calendar.h"
#include "civil.h"
#include "moonsky.h"
#include "shape.h"
#include "skyevents.h"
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

Rect cal_title_rect(void) { Rect r = {48, 4, 192, 21}; return r; }

Rect cal_weeks_rect(void) { Rect r = {LEFT - 3, TOP, LEFT + 7 * COL + 3, TOP + WEEKS * ROW}; return r; }

void cal_draw_title(u16 *fb, const Month *m)
{
    Rect r = cal_title_rect();
    fill_rect(fb, r, CARD);
    char buf[24], *p = w_str(buf, MONTH_NAMES[lang][m->month - 1]);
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

/* A day, on the card or on the cursor's box. */
static void put_day(u16 *fb, const Month *m, int d, Rect c)
{
    int cx = (c.x0 + c.x1) * 128, day = civil_days(m->year, m->month, d);
    int sunday = c.x0 == LEFT + 6 * COL, today = d == m->today, past = d <= m->past;
    int seen = past ? 96 : 256;
    if (today) ring_put(fb, c, cx, c.y0 * 256 + 2176, 2048, 140, CYAN, 256);
    char buf[4];
    *w_num(buf, d) = 0;
    const Font *f = today ? &F_TEXT : &F_SMALL;
    text_put(fb, c, cx - text_wide(f, buf) / 2, c.y0 + 12, buf, f, sunday ? RED : INK, seen);
    int age = (moon_phase((u32)day * 86400u + 43200u) * MOON_AGES + 32768) >> 16;
    icon_put(fb, c, c.x0, c.y0, MOON_WHOLE, &F_MOON, MOON_DARK, seen);
    icon_put(fb, c, c.x0, c.y0, MOON_NEW + age % MOON_AGES, &F_MOON, MOON_LIT, seen);
    if (!past) sky_mark(fb, c, cx - 9 * 256, c.y0 * 256 + 4140, sky_event(day));
    /* Its notes', side by side, from the one that is the whole day's. */
    const struct { u32 has; u16 ink; } DOT[3] = {{m->whole, AMBER}, {m->morning, MORNING}, {m->evening, EVENING}};
    int n = 0, x = cx + 2700;
    for (int k = 0; k < 3; k++) n += DOT[k].has >> (d - 1) & 1;
    x -= (n - 1) * 500;
    for (int k = 0; k < 3; k++)
        if (DOT[k].has >> (d - 1) & 1) { disc_put(fb, c, x, c.y0 * 256 + 4 * 256, 380, DOT[k].ink, past ? 150 : 256); x += 1000; }
}

void cal_draw_day(u16 *fb, const Month *m, int d, int cursor)
{
    Rect c = cal_cell(m->year, m->month, d);
    fill_rect(fb, c, CARD);
    if (cursor) box_lined(fb, SCREEN, c, 6, 256, PRIMARY, mix(CARD_UP, PRIMARY, 20));
    put_day(fb, m, d, c);
}

void cal_draw_weeks(u16 *fb, const Month *m)
{
    fill_rect(fb, cal_weeks_rect(), CARD);
    int days = civil_days_in_month(m->year, m->month);
    for (int d = 1; d <= days; d++) put_day(fb, m, d, cal_cell(m->year, m->month, d));
}

void cal_draw(u16 *fb, const Month *m)
{
    static const char *const NAME[LANGUAGES][7] = {
        {"LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM"}, {"MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"}};
    fill_rect(fb, SCREEN, PAGE_BG);
    box_round(fb, SCREEN, (Rect){4, 3, 236, 157}, 12, CARD, 256);
    cal_draw_title(fb, m);
    icon_put(fb, SCREEN, 34, 12, ICON_LEFT, &F_ICON, CYAN, 256);
    icon_put(fb, SCREEN, 206, 12, ICON_RIGHT, &F_ICON, CYAN, 256);
    for (int c = 0; c < 7; c++) {
        const char *day = NAME[lang][c];
        text_put(fb, SCREEN, (LEFT * 2 + COL * (2 * c + 1)) * 128 - text_wide(&F_TINY, day) / 2, 29, day, &F_TINY, MINOR, 256);
    }
    cal_draw_weeks(fb, m);
}
