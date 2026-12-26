/* scenes.c — see scenes.h. */
#include "scenes.h"

#define R_Q8(px10) ((px10) * 256 / 10)   /* radius given in tenths of a pixel */

/* DIAL_FILL is 0.92 of the half-side: 73.6 px on a 160 dial, 55.2 on a
 * 120 one, 36.8 on an 80 one. The hexagon's corners are pulled in to fit
 * the screen's height, where the Android app boosts it by 1.12. */
Scene SCENES[] = {
    {"ESFERA 160 + PANEL", 1,
     {{160, 80, R_Q8(736), 0, 12, NUM_ARABIC, FONT_5X7, &THEMES[0], 7 * 60 + 30, "VIE 18", 0}},
     0, HEX(0xE8E8E8), {0, 18, 86, 92}, 151},
    {"ESFERA 160 + SUBESFERA 80", 2,
     {{160, 80, R_Q8(736), 0, 12, NUM_ARABIC, FONT_5X7, &THEMES[0], 7 * 60 + 30, 0, 0},
      {40, 40, R_Q8(368), 0, 12, NUM_ARABIC, FONT_3X5, &THEMES[0], -1, 0, 8 * 60}},
     1, HEX(0xE8E8E8), {0, 104, 86, 136}, 151},
    {"DOS ESFERAS DE 120", 2,
     {{60, 72, R_Q8(552), 0, 12, NUM_ARABIC, FONT_5X7, &THEMES[0], -1, 0, 0},
      {180, 72, R_Q8(552), 0, 12, NUM_ROMAN, FONT_5X7, &THEMES[1], -1, 0, -6 * 60}},
     2, HEX(0xE8E8E8), {0, 147, 240, 156}, 2},
    {"24 HORAS, NUMERALES 3X5", 1,
     {{160, 80, R_Q8(736), 0, 24, NUM_ARABIC, FONT_3X5, &THEMES[3], 7 * 60 + 30, 0, 0}},
     0, HEX(0x33FF33), {0, 18, 86, 92}, 151},
    {"HEXAGONO ROMANO", 1,
     {{160, 80, R_Q8(790), 6, 12, NUM_ROMAN, FONT_5X7, &THEMES[4], 7 * 60 + 30, 0, 0}},
     0, HEX(0xFFD8A8), {0, 18, 86, 92}, 151},
};
const int SCENE_COUNT = sizeof SCENES / sizeof *SCENES;

static const char *WDAY[] = {"DOM", "LUN", "MAR", "MIE", "JUE", "VIE", "SAB"};
static const char *MONTH[] = {"ENE", "FEB", "MAR", "ABR", "MAY", "JUN",
                              "JUL", "AGO", "SEP", "OCT", "NOV", "DIC"};

static int days_in(int y, int m)
{
    static const int D[12] = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    if (m == 2 && ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0)) return 29;
    return D[m - 1];
}

void clock_init(Clock *c)
{
    c->year = 2026; c->month = 12; c->day = 18; c->wday = 5;
    c->sec = 10 * 3600 + 9 * 60 + 30;
    c->frac = 0;
}

void clock_add_seconds(Clock *c, int n)
{
    c->sec += n;
    while (c->sec >= 86400) {
        c->sec -= 86400;
        c->wday = (c->wday + 1) % 7;
        if (++c->day > days_in(c->year, c->month)) {
            c->day = 1;
            if (++c->month > 12) { c->month = 1; c->year++; }
        }
    }
}

/* Small formatting, with no printf on the GBA. */
static char *put2(char *p, int v) { *p++ = (char)('0' + v / 10 % 10); *p++ = (char)('0' + v % 10); return p; }
static char *puts_(char *p, const char *s) { while (*s) *p++ = *s++; return p; }

static void hhmm(char *buf, int sec, int with_seconds)
{
    char *p = put2(buf, sec / 3600);
    *p++ = ':';
    p = put2(p, sec / 60 % 60);
    if (with_seconds) { *p++ = ':'; p = put2(p, sec % 60); }
    *p = 0;
}

static void date_text(char *buf, const Clock *c)
{
    char *p = puts_(buf, WDAY[c->wday]);
    *p++ = ' ';
    p = put2(p, c->day);
    *p++ = ' ';
    p = puts_(p, MONTH[c->month - 1]);
    *p = 0;
}

static int center_x(const char *s, int cx) { return cx - text_width(s, FONT_5X7) / 2; }

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};
#define UNLIT HEX(0x1C2030)

void scene_prerender(u16 *fb, const Scene *s, const Clock *c)
{
    (void)c;
    fill_rect(fb, SCREEN, PAGE_BG);
    for (int i = 0; i < s->ndials; i++) dial_prerender(fb, &s->dials[i]);
    switch (s->layout) {
    case 0:
        draw_text(fb, SCREEN, 6, 8, "MADRID", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 6, 104, "ALARMA", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 6, 114, "07:30", FONT_5X7, ACCENT);
        draw_text(fb, SCREEN, 6, 124, "LAB", FONT_5X7, TEXT_2);
        break;
    case 1:
        draw_text(fb, SCREEN, center_x("TOKIO +8", 40), 82, "TOKIO +8", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 4, 96, "MADRID", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 4, 140, "ALARMA 07:30", FONT_5X7, ACCENT);
        break;
    case 2:
        draw_text(fb, SCREEN, center_x("MADRID", 60), 136, "MADRID", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, center_x("NUEVA YORK -6", 180), 136, "NUEVA YORK -6", FONT_5X7, TEXT_2);
        break;
    }
}

Rect scene_seconds_rect(const Scene *s)
{
    Rect none = {0, 0, 0, 0};
    switch (s->layout) {
    case 0: {
        int x1 = 6 + segments_width("00:00", 22);
        Rect r = {x1 - segments_width("00", 12) - 1, 49, x1 + 1, 63};
        return r;
    }
    case 1: {
        int x0 = 4 + segments_width("00:00:", 16) + 16 / 6 + 1;
        Rect r = {x0 - 1, 106, x0 + segments_width("00", 16) + 1, 124};
        return r;
    }
    }
    return none;
}

void scene_draw_panel(u16 *fb, const Scene *s, const Clock *c, int seconds_only)
{
    char buf[24];
    Rect clip = s->panel;
    if (seconds_only) {
        clip = scene_seconds_rect(s);
        if (rect_empty(clip)) return;
    }
    fill_rect(fb, clip, PAGE_BG);
    switch (s->layout) {
    case 0: {
        hhmm(buf, c->sec, 0);
        draw_segments(fb, clip, 6, 22, 22, buf, s->panel_lit, UNLIT);
        buf[0] = (char)('0' + c->sec % 60 / 10); buf[1] = (char)('0' + c->sec % 10); buf[2] = 0;
        int w = segments_width(buf, 12);
        draw_segments(fb, clip, 6 + segments_width("00:00", 22) - w, 50, 12, buf, s->panel_lit, UNLIT);
        date_text(buf, c);
        draw_text(fb, clip, 6, 70, buf, FONT_5X7, TEXT_1);
        char *p = put2(buf, c->year / 100);
        put2(p, c->year % 100);
        buf[4] = 0;
        draw_text(fb, clip, 6, 80, buf, FONT_5X7, TEXT_2);
        break;
    }
    case 1:
        hhmm(buf, c->sec, 1);
        draw_segments(fb, clip, 4, 107, 16, buf, s->panel_lit, UNLIT);
        date_text(buf, c);
        draw_text(fb, clip, 4, 128, buf, FONT_5X7, TEXT_1);
        break;
    case 2:
        for (int i = 0; i < 2; i++) {
            int sec = c->sec + s->dials[i].offset_min * 60;
            sec = (sec % 86400 + 86400) % 86400;
            hhmm(buf, sec, 0);
            draw_text(fb, clip, center_x(buf, s->dials[i].cx), 148, buf, FONT_5X7, TEXT_1);
        }
        break;
    }
}
