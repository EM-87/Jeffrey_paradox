/* calendar.c — see calendar.h. */
#include "calendar.h"
#include "civil.h"

const char *const MONTH_NAME[12] = {"ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO",
                                    "JULIO", "AGOSTO", "SEPTIEMBRE", "OCTUBRE", "NOVIEMBRE",
                                    "DICIEMBRE"};
static const char WD[7] = {'L', 'M', 'X', 'J', 'V', 'S', 'D'};

#define TOP 26
#define ROW 22
#define COL 34
#define LEFT 1
#define TODAY_BG HEX(0x1E2436)
#define MOON_LIT HEX(0xD8DCE6)
#define MOON_DARK HEX(0x2A3044)
#define DOT_AM HEX(0xFFC857)        /* a morning's: the sun's */
#define DOT_PM HEX(0x7C9CFF)        /* an evening's */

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

Rect cal_hint_rect(void) { Rect r = {148, 2, SCR_W, 12}; return r; }

void cal_draw_hint(u16 *fb, int cursor_mode)
{
    Rect r = cal_hint_rect();
    fill_rect(fb, r, PAGE_BG);
    const char *h = cursor_mode ? "A ABRE  B SALE" : "L R MES  B SALE";
    draw_text(fb, r, SCR_W - 2 - text_width(h, FONT_5X7), 4, h, FONT_5X7, TEXT_2);
}

static void dot(u16 *fb, int x, int y, u16 c)
{
    /* x, y in pixels; a disc of a pixel and a half. */
    Rect r = {x - 1, y - 1, x + 2, y + 2};
    fill_rect(fb, r, c);
    Rect cr[4] = {{x - 1, y - 1, x, y}, {x + 1, y - 1, x + 2, y}, {x - 1, y + 1, x, y + 2}, {x + 1, y + 1, x + 2, y + 2}};
    for (int i = 0; i < 4; i++) fill_rect(fb, cr[i], mix(c, PAGE_BG, 140));
}

void cal_draw(u16 *fb, int y, int m, int today, u32 morning, u32 evening, int cursor_mode)
{
    fill_rect(fb, SCREEN, PAGE_BG);
    char buf[24], *p = buf;
    const char *s = MONTH_NAME[m - 1];
    while (*s) *p++ = *s++;
    *p++ = ' ';
    *p++ = (char)('0' + y / 1000); *p++ = (char)('0' + y / 100 % 10);
    *p++ = (char)('0' + y / 10 % 10); *p++ = (char)('0' + y % 10);
    *p = 0;
    draw_text(fb, SCREEN, 6, 4, buf, FONT_5X7, TEXT_1);
    cal_draw_hint(fb, cursor_mode);
    for (int c = 0; c < 7; c++) {
        char ch[2] = {WD[c], 0};
        draw_text(fb, SCREEN, LEFT + COL * c + COL / 2 - 2, 15, ch, FONT_5X7, c >= 5 ? ACCENT : TEXT_2);
    }
    Rect line = {LEFT, 24, LEFT + 7 * COL, 25};
    fill_rect(fb, line, HEX(0x22283A));
    int days = civil_days_in_month(y, m);
    for (int d = 1; d <= days; d++) {
        Rect c = cal_cell(y, m, d);
        int cx = (c.x0 + c.x1) / 2;
        if (d == today) {
            Rect bg = {c.x0 + 1, c.y0 + 1, c.x1 - 1, c.y1 - 1};
            fill_rect(fb, bg, TODAY_BG);
        }
        p = buf;
        if (d >= 10) *p++ = (char)('0' + d / 10);
        *p++ = (char)('0' + d % 10);
        *p = 0;
        int col = (c.x0 - LEFT) / COL;
        u16 nc = d == today ? ACCENT : col >= 5 ? TEXT_2 : TEXT_1;
        draw_text(fb, c, cx - text_width(buf, FONT_5X7) / 2, c.y0 + 3, buf, FONT_5X7, nc);
        u32 noon = (u32)civil_days(y, m, d) * 86400u + 43200u;
        draw_moon(fb, c, cx * 256 + 128, (c.y0 + 16) * 256, 4 * 256, moon_phase(noon),
                  MOON_LIT, MOON_DARK);
        int am = morning >> (d - 1) & 1, pm = evening >> (d - 1) & 1;
        if (am && pm) { dot(fb, cx + 10, c.y0 + 6, DOT_AM); dot(fb, cx + 14, c.y0 + 6, DOT_PM); }
        else if (am) dot(fb, cx + 11, c.y0 + 6, DOT_AM);
        else if (pm) dot(fb, cx + 11, c.y0 + 6, DOT_PM);
    }
}

void cal_draw_cursor(u16 *fb, int y, int m, int d)
{
    Rect c = cal_cell(y, m, d);
    Rect e[4] = {{c.x0, c.y0, c.x1, c.y0 + 1}, {c.x0, c.y1 - 1, c.x1, c.y1},
                 {c.x0, c.y0, c.x0 + 1, c.y1}, {c.x1 - 1, c.y0, c.x1, c.y1}};
    for (int i = 0; i < 4; i++) fill_rect(fb, e[i], ACCENT);
}
