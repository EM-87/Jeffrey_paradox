/* screens.c — see screens.h. */
#include "screens.h"

static const char *const WDAY[] = {"DOM", "LUN", "MAR", "MIE", "JUE", "VIE", "SAB"};
static const char *const MONTH[] = {"ENE", "FEB", "MAR", "ABR", "MAY", "JUN",
                                    "JUL", "AGO", "SEP", "OCT", "NOV", "DIC"};

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};
#define UNLIT HEX(0x1C2030)      /* the seven-segment digits that are off */
#define LIT   TEXT_1

static char *put2(char *p, int v) { *p++ = (char)('0' + v / 10 % 10); *p++ = (char)('0' + v % 10); return p; }
static char *puts_(char *p, const char *s) { while (*s) *p++ = *s++; return p; }

void fmt_hhmm(char *buf, int hour, int min)
{
    char *p = put2(buf, hour);
    *p++ = ':';
    p = put2(p, min);
    *p = 0;
}

void fmt_date(char *buf, const DateTime *t)
{
    char *p = puts_(buf, WDAY[t->wday]);
    *p++ = ' ';
    p = put2(p, t->day);
    *p++ = ' ';
    p = puts_(p, MONTH[t->month - 1]);
    *p = 0;
}

static void fmt_year(char *buf, int y)
{
    char *p = put2(buf, y / 100);
    put2(p, y % 100);
    buf[4] = 0;
}

void screen_init(Screen *s, int mode, int source, const Theme *theme)
{
    s->mode = mode;
    s->source = source;
    s->label[0] = 0;
    Dial d = {160, 80, 736 * 256 / 10, 0, 12, NUM_ARABIC, FONT_5X7, theme,
              -1, s->label, 0, mode == MODE_SET};
    s->dial = d;
}

int screen_set_label(Screen *s, const DateTime *t)
{
    char buf[12], *p = puts_(buf, WDAY[t->wday]);
    *p++ = ' ';
    p = put2(p, t->day);
    *p = 0;
    int changed = 0;
    for (int i = 0; i < 12; i++) {
        if (s->label[i] != buf[i]) changed = 1;
        s->label[i] = buf[i];
        if (!buf[i]) break;
    }
    return changed;
}

/* ---- the clock card ----------------------------------------------------
 *
 *   y   8  HORA LOCAL
 *      22  10:09          seven segments, 22 high
 *      50     30          the seconds, 12 high
 *      70  SAB 26 DIC
 *      80  2026
 *     104  RELOJ          where the time comes from
 *     114  CARTUCHO
 *     144  START: HORA
 */

/* ---- setting the time ---------------------------------------------------
 *
 *   y   6  PONER EN HORA
 *      18  10:09          seven segments, 22 high, no seconds
 *      46  SAB 26 DIC
 *      56  2026
 *      72  the buttons, one line each
 */
static const char *const HELP[] = {
    "↑↓  MINUTO", "A+↑↓  HORA", "←→  DÍA", "A+←→  MES",
    "L R  AÑO", "START  GUARDA", "B  SALE",
};

/* The panel's digits, drawn once (render.h, segments_cache). */
#define BIG 22
#define SMALL 12
static u16 strip[SCR_W * (BIG + SMALL)] EWRAM_BSS;
static int strip_ready;

void screen_prerender(u16 *fb, const Screen *s)
{
    if (!strip_ready) {
        segments_cache(strip, 0, BIG, LIT, UNLIT, PAGE_BG);
        segments_cache(strip, BIG, SMALL, LIT, UNLIT, PAGE_BG);
        strip_ready = 1;
    }
    fill_rect(fb, SCREEN, PAGE_BG);
    dial_prerender(fb, &s->dial);
    if (s->mode == MODE_CLOCK) {
        draw_text(fb, SCREEN, 6, 8, "HORA LOCAL", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 6, 104, "RELOJ", FONT_5X7, TEXT_2);
        switch (s->source) {
        case SOURCE_RTC:
            draw_text(fb, SCREEN, 6, 114, "CARTUCHO", FONT_5X7, TEXT_1);
            break;
        case SOURCE_RTC_LOST:
            draw_text(fb, SCREEN, 6, 114, "SIN PONER", FONT_5X7, ACCENT);
            draw_text(fb, SCREEN, 6, 124, "EN HORA", FONT_5X7, ACCENT);
            break;
        default:
            draw_text(fb, SCREEN, 6, 114, "SIN RTC", FONT_5X7, ACCENT);
            draw_text(fb, SCREEN, 6, 124, "PUESTO A MANO", FONT_5X7, TEXT_2);
            break;
        }
        draw_text(fb, SCREEN, 6, 144, "START: HORA", FONT_5X7, TEXT_2);
    } else {
        draw_text(fb, SCREEN, 4, 6, "PONER EN HORA", FONT_5X7, ACCENT);
        for (unsigned i = 0; i < sizeof HELP / sizeof *HELP; i++)
            draw_text(fb, SCREEN, 4, 76 + 10 * (int)i, HELP[i], FONT_5X7, TEXT_2);
    }
}

Rect screen_panel_rect(const Screen *s, int level)
{
    Rect clock = {0, 18, 86, 92}, set = {0, 16, 86, 66};
    if (level == PANEL_SECONDS) return screen_seconds_rect(s);
    if (level == PANEL_TIME) { clock.y1 = 63; set.y1 = 18 + BIG; }
    return s->mode == MODE_CLOCK ? clock : set;
}

Rect screen_seconds_rect(const Screen *s)
{
    Rect none = {0, 0, 0, 0};
    if (s->mode != MODE_CLOCK) return none;
    int x1 = 6 + segments_width("00:00", 22);
    Rect r = {x1 - segments_width("00", 12) - 1, 49, x1 + 1, 63};
    return r;
}

void screen_draw_panel(u16 *fb, const Screen *s, const DateTime *t, int level)
{
    char buf[24];
    Rect clip = screen_panel_rect(s, level);
    if (rect_empty(clip)) return;
    if (level == PANEL_ALL) fill_rect(fb, clip, PAGE_BG);
    int x = s->mode == MODE_CLOCK ? 6 : 4, y = s->mode == MODE_CLOCK ? 22 : 18;
    fmt_hhmm(buf, t->hour, t->min);
    if (level != PANEL_SECONDS) segments_blit(fb, clip, x, y, BIG, buf, strip, 0);
    if (s->mode == MODE_CLOCK) {
        put2(buf, t->sec);
        buf[2] = 0;
        segments_blit(fb, clip, x + segments_width("00:00", BIG) - segments_width(buf, SMALL),
                      50, SMALL, buf, strip, BIG);
    }
    if (level != PANEL_ALL) return;
    y += s->mode == MODE_CLOCK ? 48 : 28;
    fmt_date(buf, t);
    draw_text(fb, clip, x, y, buf, FONT_5X7, TEXT_1);
    fmt_year(buf, t->year);
    draw_text(fb, clip, x, y + 10, buf, FONT_5X7, TEXT_2);
}
