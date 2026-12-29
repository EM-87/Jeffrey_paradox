/* screens.c — see screens.h. */
#include "screens.h"
#include "form.h"
#include "sand.h"
#include "shape.h"
#include "text.h"
#include "words.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* The dial's shape, hours and numerals, as the settings have them. */
static int look_sides, look_hours = 12, look_numerals = NUM_ARABIC, look_date = 1, look_seconds = 1;

void screen_look(int sides, int hours, int numerals, int date, int seconds)
{
    look_date = date;
    look_seconds = seconds;
    look_sides = sides;
    look_hours = hours;
    look_numerals = numerals;
}

/* Where each card has its dial. The chronographs' is the clock's, moved
 * aside and down to leave its crown room. */
#define DIAL_R (736 * 256 / 10)
static void place_dial(Dial *d, int mode)
{
    d->cx = 120; d->cy = 80; d->r = DIAL_R;
    if (mode == MODE_STOPWATCH || mode == MODE_COUNTDOWN) { d->cx = 80; d->cy = 84; }
    else if (mode == MODE_SETTINGS) { d->cx = 191; d->cy = 74; d->r = 41 * 256; }
    else if (mode == MODE_HELLO) { d->cx = 120; d->cy = 87; d->r = 49 * 256; }
    else if (mode == MODE_SET || mode == MODE_ALARM_EDIT) {
        d->cx = 58; d->cy = 83; d->r = 52 * 256;
    }
}

void screen_init(Screen *s, int mode, const Theme *theme)
{
    s->mode = mode;
    s->label[0] = 0;
    s->nmarks = 0;
    s->rem_from = MAX_MARKS;
    s->late = 0;
    int watch = mode == MODE_STOPWATCH || mode == MODE_COUNTDOWN;
    Dial d = {.hours = 12, .numerals = NUM_ARABIC, .theme = theme, .sides = look_sides,
              .no_seconds = NO_SECONDS(mode) || (!watch && !look_seconds), .fast = watch, .watch = watch};
    place_dial(&d, mode);
    /* The shape on every dial; the hours and numerals on those that tell
     * the time, not on the chronographs', which count minutes. The date on
     * the clock's and where it is being set, which carry one. */
    if (!watch) {
        d.hours = look_hours;
        d.numerals = look_numerals;
        if (mode == MODE_SET || (look_date && mode != MODE_ALARM_EDIT)) d.label = s->label;
    }
    s->dial = d;
}

int screen_set_label(Screen *s, const DateTime *t)
{
    char buf[16];
    if (s->dial.r < 50 * 256) {
        /* A small one has room for "sáb 26", as a watch's window. */
        char *p = w_str(buf, DAY_3[lang][t->wday]);
        *p++ = ' ';
        *w_num(p, t->day) = 0;
    } else fmt_date(buf, t);
    return str_take(s->label, buf);
}

void screen_prerender(u16 *fb, const Screen *s)
{
    fill_rect(fb, SCREEN, PAGE_BG);
    if (s->mode == MODE_HOURGLASS) {
        sand_draw_glass(fb, s->dial.theme);
        return;
    }
    dial_prerender(fb, &s->dial);
    if (s->dial.fast) dial_draw_fast_scale(fb, &s->dial);
    for (int i = 0; i < s->nmarks; i++)
        dial_draw_mark(fb, &s->dial, s->marks[i], i >= s->rem_from ? MARK_REMINDER : MARK_ALARM,
                       s->late >> i & 1 ? s->dial.theme->pm : s->dial.theme->am);
}

/* ---- the chronographs' column ---------------------------------------------
 *
 *   x 159..238   y  44..60   the reading, sixteen high
 *                   68..78   the first lap, or what the countdown has run
 *                    +13     and five more, each fainter
 */
#define COLUMN_X 159
#define READING_Y 60
#define SIGN_W 11
#define LAP_Y 79
#define LAP_STEP 13
#define GLASS_READING_X 184
#define GLASS_READING_Y 88

Rect screen_draw_reading(u16 *fb, char was[READING_LEN], const char *now, int glass)
{
    Rect none = {0, 0, 0, 0};
    int k = 0;
    while (now[k] && now[k] == was[k]) k++;
    if (now[k] == was[k]) return none;
    /* From the first figure that is another: they are all as wide. The
     * degree sign is two bytes, and starts at the first. */
    if (k && (now[k] & 0xC0) == 0x80) k--;
    int longer = 0;
    while (now[longer]) longer++;
    for (int n = 0; was[n]; n++) if (n >= longer) longer = n + 1;
    /* The sign hangs out of the column, in the room the dial leaves: with
     * it in, the figures would not fit. */
    int x0 = glass ? GLASS_READING_X : COLUMN_X, y = glass ? GLASS_READING_Y : READING_Y;
    int sign = now[0] == '-', first = k == 0 && (sign || was[0] == '-');
    char head[READING_LEN];
    if (first) k = sign;
    for (int i = sign; i < k; i++) head[i - sign] = now[i];
    head[k - sign] = 0;
    int x = x0 * 256 + text_wide(&F_SEG, head);
    Rect r = {(x >> 8) - 1, y - 20, SCR_W, y + 1};
    fill_rect(fb, r, PAGE_BG);
    text_put(fb, r, x, y, now + k, &F_SEG, CYAN, 256);
    if (first) {
        Rect hung = {x0 - SIGN_W, y - 12, x0 - 1, y - 5};
        fill_rect(fb, hung, PAGE_BG);
        if (sign) text_put(fb, hung, x0 * 256 - text_wide(&F_SEG, "-"), y, "-", &F_SEG, CYAN, 256);
        r.x0 = hung.x0;
    }
    for (int i = 0; (was[i] = now[i]) != 0; i++) {}
    return r;
}

Rect screen_laps_rect(void)
{
    Rect r = {COLUMN_X - 1, LAP_Y - 14, SCR_W, LAP_Y + LAP_STEP * (LAPS_SHOWN - 1) + 2};
    return r;
}

void screen_draw_laps(u16 *fb, const Screen *s, const Stopwatch *w)
{
    Rect r = screen_laps_rect();
    fill_rect(fb, r, PAGE_BG);
    int alpha = 200;
    for (int i = 0; i < LAPS_SHOWN && i < w->nlaps; i++) {
        const Lap *l = &w->laps[w->nlaps - 1 - i];
        char buf[READING_LEN];
        fmt_duration(buf, l->ms);
        /* Faded against the page, at least as much as the dimmest Android
         * keeps (45 of 255). */
        text_put(fb, r, COLUMN_X * 256, LAP_Y + LAP_STEP * i, buf, &F_SEG_S,
                 l->fake ? s->dial.theme->second : CYAN, alpha < 60 ? 60 : alpha);
        alpha = alpha * 85 / 100;
    }
}

/* Where the column is, by what stands beside it. */
static int column_of(int by) { return by == BY_RINGS ? 167 : COLUMN_X; }

Rect screen_under_rect(int by) { Rect r = {column_of(by) - 1, LAP_Y - 14, SCR_W, LAP_Y + 16}; return r; }

void screen_draw_under(u16 *fb, const char *text)
{
    Rect r = screen_under_rect(BY_DIAL);
    fill_rect(fb, r, PAGE_BG);
    text_put(fb, r, COLUMN_X * 256, LAP_Y, text, &F_SEG_S, CYAN, 170);
}

void screen_draw_unit(u16 *fb, int hand, int by)
{
    static const char *const UNIT[LANGUAGES][3] = {{GUD " horas", GUD " minutos", GUD " segundos"},
                                                   {GUD " hours", GUD " minutes", GUD " seconds"}};
    Rect r = screen_under_rect(by);
    fill_rect(fb, r, PAGE_BG);
    if (hand < 0) return;
    keys_put(fb, r, r.x0 + 1, LAP_Y - 3, UNIT[lang][hand == HAND_HOUR ? 0 : hand == HAND_MINUTE ? 1 : 2], &F_SMALL, INK, INK_2);
    keys_put(fb, r, r.x0 + 1, LAP_Y + 11, T(GSTART " otra", GSTART " another"), &F_TINY, INK_3, INK_3);
}

#define ENDED_STEP 12
Rect screen_ended_rect(int by)
{
    int y = by == BY_GLASS ? GLASS_READING_Y + 18 : LAP_Y;
    Rect r = {by == BY_GLASS ? 172 : column_of(by) - 1, y - 14, SCR_W, y + 2 * ENDED_STEP + 4};
    return r;
}

void screen_draw_ended(u16 *fb, int by, const char *day, const char *at)
{
    Rect r = screen_ended_rect(by);
    fill_rect(fb, r, PAGE_BG);
    if (!at) return;
    const char *line[3] = {T("terminó", "ended"), day && day[0] ? day : at, day && day[0] ? at : ""};
    /* Beside the glass there is less room: from the right. */
    for (int i = 0; i < 3; i++) {
        int y = r.y0 + 14 + i * ENDED_STEP;
        if (by == BY_GLASS) text_right(fb, r, 237, y, line[i], &F_SMALL, INK_2);
        else text_left(fb, r, r.x0 + 1, y, line[i], &F_SMALL, INK_2);
    }
}

void fmt_glass(char *buf, ms_t left)
{
    /* The second it is in: five minutes to the end of the first, nothing
     * only when there is nothing. */
    int s = (int)((left + 999) / 1000), a = s / 60, b = s % 60;
    int hours = a >= 60;
    if (hours) { b = a % 60; a /= 60; }
    char *p = w_2(buf, a);
    p = w_str(p, hours ? "°:" : "':");
    p = w_2(p, b);
    *p++ = hours ? '\'' : '"';
    *p = 0;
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
    if (a)
        icon_put(fb, SCREEN, s->dial.cx, s->dial.cy, T(ENGRAVED_CHEATER, ENGRAVED_CHEATER_EN), &F_ENGRAVED, s->dial.theme->second, a);
}

/* ---- the glass's lengths --------------------------------------------------- */

const int GLASS_MINUTES[LENGTHS] = {3, 5, 10, 15};
#define PILL_X 14
#define PILL_Y 32
#define PILL_W 38
#define PILL_STEP 24
#define LENGTH_LINE INK_2
#define LENGTH_ON PRIMARY_BOX

int glass_length(ms_t total)
{
    for (int i = 0; i < LENGTHS; i++) if (total == GLASS_MINUTES[i] * 60000) return i;
    return -1;
}

Rect screen_lengths_rect(void)
{
    Rect r = {PILL_X, PILL_Y, PILL_X + PILL_W, PILL_Y + PILL_STEP * LENGTHS};
    return r;
}

void screen_draw_lengths(u16 *fb, ms_t total, int shown)
{
    Rect r = screen_lengths_rect();
    fill_rect(fb, r, PAGE_BG);
    if (!shown) return;
    int on = glass_length(total);
    box_lined(fb, SCREEN, r, 16, 256, LENGTH_LINE, PAGE_BG);
    for (int i = 0; i < LENGTHS; i++) {
        Rect c = {r.x0, r.y0 + i * PILL_STEP, r.x1, r.y0 + (i + 1) * PILL_STEP};
        if (i == on) box_lined(fb, c, r, 16, 256, LENGTH_LINE, LENGTH_ON);
        if (i) fill_rect(fb, (Rect){c.x0 + 1, c.y0, c.x1 - 1, c.y0 + 1}, LENGTH_LINE);
        char buf[8], *p = w_num(buf, GLASS_MINUTES[i]);
        *p++ = '\'';
        *p = 0;
        text_mid(fb, c, r.x0 + PILL_W / 2, c.y0 + 16, buf, &F_TEXT, i == on ? INK : INK_2);
    }
}
