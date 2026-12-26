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

/* A reminder's mark: the calendar's morning dot. */
#define REMIND_MARK HEX(0xFFC857)

/* The dial's shape, hours and numerals, as the settings have them. */
static int look_sides, look_hours = 12, look_numerals = NUM_ARABIC;

void screen_look(int sides, int hours, int numerals)
{
    look_sides = sides;
    look_hours = hours;
    look_numerals = numerals;
}

void screen_init(Screen *s, int mode, int source, const Theme *theme)
{
    s->mode = mode;
    s->source = source;
    s->label[0] = 0;
    s->note[0] = 0;
    s->nmarks = 0;
    s->rem_from = MAX_MARKS;
    /* The chronographs carry no date (ClockView.drawFaceFurniture: not on
     * a dial with a chrono provider), and both of them a tenths hand. */
    Dial d = {160, 80, 736 * 256 / 10, 0, 12, NUM_ARABIC, FONT_5X7, theme,
              -1, IS_CHRONO(mode) || mode == MODE_ALARM_EDIT ? 0 : s->label, 0, NO_SECONDS(mode),
              mode == MODE_STOPWATCH || mode == MODE_COUNTDOWN};
    /* The shape on every dial; the hours and numerals on those that tell
     * the time, not on the chronographs', which count minutes. */
    d.sides = look_sides;
    if (!IS_CHRONO(mode)) {
        d.hours = look_hours;
        d.numerals = look_numerals;
        /* Twenty-four numerals in the big font crowd each other and the
         * date: the small one, nearer the edge. */
        if (look_hours == 24 && look_numerals == NUM_ARABIC) d.font = FONT_3X5;
    }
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

/* ---- the hourglass's glass ------------------------------------------------
 * HourglassView's proportions across the 160 pixels on the right: the
 * bulbs from 0.18 to 0.82 of the width, a neck 0.035 of it either side,
 * caps 0.06 wider than the glass. Taller than there, from 18 to 142, as
 * there is no label under it (the panel has the time). Q8. */
#define G_CX    (160 * 256)
#define G_LEFT  (109 * 256)
#define G_RIGHT (211 * 256)
#define G_NECK  (56 * 256 / 10)
#define G_TOP   (18 * 256)
#define G_BOT   (142 * 256)
#define G_MID   ((G_TOP + G_BOT) / 2)
#define G_LINE  (192)                 /* the glass's half-width: 1.5 px */
#define SAND    HEX(0xD7BD8E)         /* Sand.MIDDLE: the grains' colours averaged in light */

static void glass_prerender(u16 *fb, const Screen *s)
{
    const Theme *t = s->dial.theme;
    int half = (G_RIGHT - G_LEFT) / 2;
    /* The caps, as thick round strokes: a rounded bar each. */
    int cap = 7 * 128, wide = half + 160 * 256 * 6 / 100 - cap;
    draw_stroke(fb, SCREEN, G_CX - wide, G_TOP - cap, G_CX + wide, G_TOP - cap, cap, 1, t->tick);
    draw_stroke(fb, SCREEN, G_CX - wide, G_BOT + cap, G_CX + wide, G_BOT + cap, cap, 1, t->tick);
    /* The two bulbs' outlines. */
    int lx = G_CX - half, rx = G_CX + half;
    draw_stroke(fb, SCREEN, lx, G_TOP, rx, G_TOP, G_LINE, 1, t->rim);
    draw_stroke(fb, SCREEN, lx, G_TOP, G_CX - G_NECK, G_MID, G_LINE, 1, t->rim);
    draw_stroke(fb, SCREEN, rx, G_TOP, G_CX + G_NECK, G_MID, G_LINE, 1, t->rim);
    draw_stroke(fb, SCREEN, lx, G_BOT, rx, G_BOT, G_LINE, 1, t->rim);
    draw_stroke(fb, SCREEN, lx, G_BOT, G_CX - G_NECK, G_MID, G_LINE, 1, t->rim);
    draw_stroke(fb, SCREEN, rx, G_BOT, G_CX + G_NECK, G_MID, G_LINE, 1, t->rim);
}

Rect screen_draw_sand(u16 *fb, const Screen *s, ms_t total, ms_t remaining, int stream)
{
    (void)s;
    int half = (G_RIGHT - G_LEFT) / 2, bulb = (G_MID - G_TOP) >> 8;
    int top = hourglass_level(total, remaining, bulb);          /* Q8 pixels */
    int bottom = bulb * 256 - top;
    int sand_top = G_MID - top, sand_bottom = G_BOT - bottom;
    /* The inside of the glass, row by row, kept clear of its outline. The
     * outline is drawn slanted: inset by the line's width across it, which
     * is a little more along the row. */
    int inset = G_LINE + 256 + 64;
    Rect all = {(G_LEFT >> 8) + 1, (G_TOP >> 8) + 2, (G_RIGHT >> 8), (G_BOT >> 8) - 1};
    for (int y = all.y0; y < all.y1; y++) {
        int yc = y * 256 + 128;
        int upper = yc < G_MID;
        /* The half-width of the glass at this row: from the rim to the neck. */
        int t = upper ? (yc - G_TOP) : (G_BOT - yc);           /* from the wide end */
        /* In 32 bits: no 64-bit division on the console, slow from ROM. */
        int w = half - (half - G_NECK) * t / (G_MID - G_TOP) - inset;
        if (w <= 0) continue;
        /* How much of the row is sand: the top bulb's sand lies from its
         * level down to the neck, the bottom's from its level to the base. */
        int from = upper ? sand_top : sand_bottom, to = upper ? G_MID : G_BOT;
        int cov = 0;
        if (yc + 128 > from && yc - 128 < to) {
            int a = yc - 128 > from ? yc - 128 : from, b = yc + 128 < to ? yc + 128 : to;
            cov = b - a;
        }
        u16 c = cov >= 256 ? SAND : cov <= 0 ? PAGE_BG : mix(PAGE_BG, SAND, cov);
        Rect row = {(G_CX - w + 255) >> 8, y, (G_CX + w) >> 8, y + 1};
        fill_rect(fb, row, c);
        /* The stream, from the neck down to the pile, while it runs. */
        if (stream && !upper && yc < sand_bottom && top > 0) {
            Rect st = {(G_CX >> 8) - 2, y, (G_CX >> 8) + 2, y + 1};
            fill_rect(fb, st, stream == 1 ? SAND : mix(PAGE_BG, SAND, 170));
        }
    }
    return all;
}

static void strip_make(void)
{
    if (!strip_ready) {
        segments_cache(strip, 0, BIG, LIT, UNLIT, PAGE_BG);
        segments_cache(strip, BIG, SMALL, LIT, UNLIT, PAGE_BG);
        strip_ready = 1;
    }
}

void screen_big_digits(u16 *fb, Rect clip, int x, int y, const char *s)
{
    strip_make();
    segments_blit(fb, clip, x, y, BIG, s, strip, 0);
}

void screen_prerender(u16 *fb, const Screen *s)
{
    strip_make();
    fill_rect(fb, SCREEN, PAGE_BG);
    if (IS_CHRONO(s->mode)) {
        static const char *const TITLE[] = {"CRONÓMETRO", "CUENTA ATRÁS", "RELOJ DE ARENA"};
        draw_text(fb, SCREEN, 6, 8, TITLE[s->mode - MODE_STOPWATCH], FONT_5X7, TEXT_2);
        if (s->mode == MODE_HOURGLASS) glass_prerender(fb, s);
        else {
            dial_prerender(fb, &s->dial);
            dial_draw_fast_scale(fb, &s->dial);
        }
        return;
    }
    dial_prerender(fb, &s->dial);
    for (int i = 0; i < s->nmarks; i++)
        dial_draw_mark(fb, &s->dial, s->marks[i], i >= s->rem_from ? REMIND_MARK : ACCENT);
    if (s->mode == MODE_CLOCK) {
        draw_text(fb, SCREEN, 6, 8, "HORA LOCAL", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 6, 100, "ALARMA", FONT_5X7, TEXT_2);
        draw_text(fb, SCREEN, 6, 110, s->note, FONT_5X7, s->note[0] == 'N' ? TEXT_2 : TEXT_1);
        switch (s->source) {
        case SOURCE_RTC:
            draw_text(fb, SCREEN, 6, 126, "RTC CARTUCHO", FONT_5X7, TEXT_2);
            break;
        case SOURCE_RTC_LOST:
            draw_text(fb, SCREEN, 6, 126, "RTC SIN PONER", FONT_5X7, ACCENT);
            break;
        default:
            draw_text(fb, SCREEN, 6, 126, "SIN RTC", FONT_5X7, ACCENT);
            break;
        }
        draw_text(fb, SCREEN, 6, 144, "START: AJUSTES", FONT_5X7, TEXT_2);
    } else if (s->mode == MODE_SET) {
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
    return s->mode != MODE_SET ? clock : set;
}

Rect screen_seconds_rect(const Screen *s)
{
    Rect none = {0, 0, 0, 0};
    if (s->mode == MODE_SET) return none;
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

/* ---- the chronographs' panel ------------------------------------------------
 *
 *   y   8  CRONÓMETRO
 *      22  01:23           minutes and seconds, 22 high
 *      50     45           hundredths, 12 high
 *      70  the laps, ten apart, newest first (or what the countdown has run)
 *     134  R  MARCHA       the pushers
 *     144  L  VUELTA
 */

/* The two parts of a reading: big and small. Under the hour, MM:SS and
 * hundredths; from it, HH:MM and seconds (formatDuration's two forms).
 * Below zero (the stopwatch wound back) a minus takes the first digit. */
static void readout_parts(ms_t ms, char *big, char *small)
{
    /* In 32 bits (to 596 hours): two of these every frame, and a 64-bit
     * division is slow on the console. */
    ms_t a64 = ms < 0 ? -ms : ms;
    int a = a64 > 0x7FFFFFFF ? 0x7FFFFFFF : (int)a64;
    int hi, mid, lo;
    if (a < 3600000) { hi = (int)(a / 60000); mid = (int)(a / 1000 % 60); lo = (int)(a / 10 % 100); }
    else { hi = (int)(a / 3600000 % 100); mid = (int)(a / 60000 % 60); lo = (int)(a / 1000 % 60); }
    char *p = put2(big, hi);
    if (ms < 0) big[0] = '-';
    *p++ = ':';
    p = put2(p, mid);
    *p = 0;
    p = put2(small, lo);
    *p = 0;
}

int screen_readout_level(ms_t a, ms_t b)
{
    char ba[8], sa[4], bb[8], sb[4];
    readout_parts(a, ba, sa);
    readout_parts(b, bb, sb);
    for (int i = 0; ba[i] || bb[i]; i++) if (ba[i] != bb[i]) return PANEL_TIME;
    if (sa[0] != sb[0] || sa[1] != sb[1]) return PANEL_SECONDS;
    return -1;
}

void screen_draw_readout(u16 *fb, const Screen *s, ms_t ms, int level)
{
    char big[8], small[4];
    readout_parts(ms, big, small);
    Rect clip = screen_panel_rect(s, level);
    int x = 6;
    if (level != PANEL_SECONDS) segments_blit(fb, clip, x, 22, BIG, big, strip, 0);
    segments_blit(fb, clip, x + segments_width("00:00", BIG) - segments_width(small, SMALL),
                  50, SMALL, small, strip, BIG);
}

Rect screen_laps_rect(void) { Rect r = {0, 68, 86, 130}; return r; }

void screen_draw_laps(u16 *fb, const Screen *s, const Stopwatch *w)
{
    Rect r = screen_laps_rect();
    fill_rect(fb, r, PAGE_BG);
    /* Six rungs, each fainter: Android's alpha, 200 shrinking by 0.88. */
    int alpha = 200 * 256 / 255;
    for (int i = 0; i < 6 && i < w->nlaps; i++) {
        const Lap *l = &w->laps[w->nlaps - 1 - i];
        char buf[12];
        fmt_duration(buf, l->ms);
        u16 c = l->fake ? s->dial.theme->second : TEXT_1;
        /* Faded against the page, at least as much as the dimmest Android
         * keeps (45 of 255). */
        int a = alpha < 45 ? 45 : alpha;
        draw_text(fb, r, 6, 70 + 10 * i, buf, FONT_5X7, mix(PAGE_BG, c, a));
        alpha = alpha * 88 / 100;
    }
}

void screen_draw_under(u16 *fb, const Screen *s, const char *text)
{
    (void)s;
    Rect r = {0, 68, 86, 78};
    fill_rect(fb, r, PAGE_BG);
    draw_text(fb, r, 6, 70, text, FONT_5X7, TEXT_2);
}

Rect screen_help_rect(void) { Rect r = {0, 132, 86, 152}; return r; }

void screen_draw_help(u16 *fb, const Screen *s, int running)
{
    Rect r = screen_help_rect();
    fill_rect(fb, r, PAGE_BG);
    draw_text(fb, r, 6, 134, running ? "R  PARA" : "R  MARCHA", FONT_5X7, TEXT_2);
    const char *l = s->mode == MODE_STOPWATCH && running ? "L  VUELTA" :
                    s->mode == MODE_HOURGLASS && running ? "↑↓  LA VUELTA" : "L  A CERO";
    draw_text(fb, r, 6, 144, l, FONT_5X7, TEXT_2);
}

/* ---- the stopwatch's dial ------------------------------------------------- */

void chrono_angles(const Dial *d, ms_t v, u16 out[HANDS])
{
    ms_t secs = v >= 0 ? v / 1000 : -((-v + 999) / 1000);
    int ms = (int)(v - secs * 1000);                    /* 0..999 */
    int sod = (int)(((secs % 86400) + 86400) % 86400);
    int frac = ms * 65536 / 1000;
    dial_angles(d, sod, frac, 1, out);
    out[HAND_FAST] = (u16)frac;
}

void screen_draw_ghosts(u16 *fb, const Screen *s, const Stopwatch *w, ms_t now)
{
    int n = w->nlaps;
    for (int i = n > GHOSTS ? n - GHOSTS : 0; i < n; i++)
        dial_draw_ghost(fb, &s->dial, w->laps[i].ang, (60 + 150 * (i + 1) / n) * 256 / 255);
    int a = stopwatch_stamp(w, now);
    /* The stamp: in the second hand's red, a quarter of the radius high,
     * turned 18 degrees back, over the middle of the dial. */
    if (a) {
        Rect screen = {0, 0, SCR_W, SCR_H};
        draw_text_turned(fb, screen, s->dial.cx, s->dial.cy, "CHEATER", 2,
                         (u16)(65536 - 65536 * 18 / 360), s->dial.theme->second, a, FONT_5X7);
    }
}
