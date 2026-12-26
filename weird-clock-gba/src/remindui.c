/* remindui.c — see remindui.h. */
#include "remindui.h"
#include "alarmui.h"
#include "keys.h"
#include "setclock.h"

#define DIM HEX(0x3A4258)
#define SEL_BG HEX(0x1E2436)

static const char *const WDAY[] = {"DOM", "LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB"};
static const char *const MON[] = {"ENE", "FEB", "MAR", "ABR", "MAY", "JUN",
                                  "JUL", "AGO", "SEP", "OCT", "NOV", "DIC"};

static char *put2(char *p, int v) { *p++ = (char)('0' + v / 10 % 10); *p++ = (char)('0' + v % 10); return p; }
static char *puts_(char *p, const char *s) { while (*s) *p++ = *s++; return p; }
static char *hhmm(char *p, int m) { p = put2(p, m / 60); *p++ = ':'; return put2(p, m % 60); }

void fmt_day(char *buf, int y, int m, int d, int weekday)
{
    char *p = buf;
    if (weekday) { p = puts_(p, WDAY[civil_weekday(civil_days(y, m, d))]); *p++ = ' '; }
    p = put2(p, d);
    *p++ = ' ';
    p = puts_(p, MON[m - 1]);
    *p = 0;
}

/* ---- the day ----------------------------------------------------------- */

void day_open(DayList *l, int y, int m, int d)
{
    DayList z = {0};
    *l = z;
    l->y = y; l->m = m; l->d = d;
}

int day_selected(const DayList *l, const Reminders *rs)
{
    int idx[DAY_MAX], n = rems_on_day(rs, l->y, l->m, l->d, idx, DAY_MAX);
    if (!n) return -1;
    return idx[l->sel < n ? l->sel : n - 1];
}

#define ROWS 5

int day_step(DayList *l, const Reminders *rs, unsigned held, unsigned hit, int *slot)
{
    int idx[DAY_MAX], n = rems_on_day(rs, l->y, l->m, l->d, idx, DAY_MAX);
    if (l->sel >= n) l->sel = n ? n - 1 : 0;
    if (hit & K_B) return DAY_BACK;
    if (hit & K_R) {
        for (int i = 0; i < MAX_REMINDERS; i++)
            if (!rs->r[i].used) { *slot = i; return DAY_NEW; }
    }
    if (n && (hit & K_A)) { *slot = idx[l->sel]; return DAY_EDIT; }
    unsigned dir = held & (K_UP | K_DOWN);
    if (dir != l->dir) { l->dir = dir; l->held = 0; }
    else if (dir) l->held++;
    int res = DAY_NONE;
    if ((dir == K_UP || dir == K_DOWN) && key_repeat(l->held) && n) {
        int s = l->sel + (dir == K_DOWN ? 1 : -1);
        if (s >= 0 && s < n) { l->sel = s; res = DAY_MOVED; }
    }
    if (l->sel < l->top) l->top = l->sel;
    if (l->sel >= l->top + ROWS) l->top = l->sel - ROWS + 1;
    return res;
}

static const char *const REPEAT_SHORT[] = {"", "SEM", "MES", "AÑO"};

void day_draw(u16 *fb, const DayList *l, const Reminders *rs)
{
    Rect r = {0, 0, 86, 152};
    fill_rect(fb, r, PAGE_BG);
    char buf[24];
    fmt_day(buf, l->y, l->m, l->d, 1);
    draw_text(fb, r, 6, 8, buf, FONT_5X7, ACCENT);
    int idx[DAY_MAX], n = rems_on_day(rs, l->y, l->m, l->d, idx, DAY_MAX);
    if (!n) draw_text(fb, r, 6, 30, "NADA", FONT_5X7, TEXT_2);
    for (int k = 0; k < ROWS && l->top + k < n; k++) {
        const Reminder *m = &rs->r[idx[l->top + k]];
        int y = 22 + 20 * k;
        if (l->top + k == l->sel) {
            Rect row = {0, y - 2, 86, y + 18};
            fill_rect(fb, row, SEL_BG);
            Rect bar = {0, y - 2, 2, y + 18};
            fill_rect(fb, bar, ACCENT);
        }
        char *p = hhmm(buf, m->minute);
        *p = 0;
        draw_text(fb, r, 6, y, buf, FONT_5X7, TEXT_1);
        draw_text(fb, r, 42, y, REPEAT_SHORT[m->repeat], FONT_5X7, TEXT_2);
        /* Whether it rings: the alarms' switch. */
        Rect sw = {74, y + 1, 82, y + 6};
        fill_rect(fb, sw, m->rings ? ACCENT : DIM);
        draw_text(fb, r, 6, y + 9, m->label[0] ? m->label : "SIN NOMBRE", FONT_5X7,
                  m->label[0] ? TEXT_2 : DIM);
    }
    draw_text(fb, r, 6, 124, n ? "A  EDITA" : "", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 134, "R  NUEVO", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 144, "B  EL MES", FONT_5X7, TEXT_2);
}

/* ---- the editor -------------------------------------------------------- */

static const int LEADS[] = {0, 5, 10, 15, 30, 60, 120, 1440, 10080};
#define NLEADS 9

void rem_edit_open(RemEdit *e, const Reminders *rs, int slot, u16 id, int y, int m, int d, int minute)
{
    RemEdit z = {0};
    *e = z;
    e->slot = slot;
    if (slot >= 0 && rs->r[slot].used) e->w = rs->r[slot];
    else rem_new(&e->w, id, y, m, d, minute);
}

static int nfields(const RemEdit *e) { return e->slot >= 0 ? 7 : 6; }

static int lead_index(int lead)
{
    int i = 0;
    while (i < NLEADS - 1 && LEADS[i] < lead) i++;
    return i;
}

int rem_edit_step(RemEdit *e, unsigned held, unsigned hit, unsigned released)
{
    Reminder *w = &e->w;
    if (e->typing) {
        if (kb_step(&e->kb, held, hit) == KB_DONE) {
            for (int i = 0; (w->label[i] = e->kb.text[i]) != 0; i++) {}
            e->typing = 0;
        }
        e->dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
        return AE_EDITING;
    }
    if (hit & K_START) return AE_SAVE;
    if (hit & K_B) return AE_CANCEL;
    if (hit & K_R) { e->field = (e->field + 1) % nfields(e); e->a_alone = 0; }
    if (hit & K_L) { e->field = (e->field + nfields(e) - 1) % nfields(e); e->a_alone = 0; }
    if (hit & K_A) e->a_alone = 1;
    unsigned dir = held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (dir) e->a_alone = 0;
    unsigned key = dir | (held & K_A);
    if (key != e->dir) { e->dir = key; e->held = 0; }
    else if (dir) e->held++;
    int fire = dir && key_repeat(e->held);
    int ud = dir == K_UP ? 1 : dir == K_DOWN ? -1 : 0;
    int tap = (released & K_A) && e->a_alone;
    if (tap) e->a_alone = 0;

    switch (e->field) {
    case R_TIME:
        if (fire && ud) w->minute = (u16)((w->minute + ud * ((held & K_A) ? 60 : 1) + 1440) % 1440);
        break;
    case R_DATE:
        if (fire && ud) {
            int y = w->year, m = w->month, d = w->day;
            if (held & K_A) {
                m += ud;
                if (m < 1) { m = 12; y--; }
                if (m > 12) { m = 1; y++; }
                int dim = civil_days_in_month(y, m);
                if (d > dim) d = dim;
            } else civil_from_days(civil_days(y, m, d) + ud, &y, &m, &d);
            if (y >= CIVIL_MIN_YEAR && y <= CIVIL_MAX_YEAR) {
                w->year = (u16)y; w->month = (u8)m; w->day = (u8)d;
            }
        }
        break;
    case R_LABEL:
        if (tap) { kb_open(&e->kb, w->label, LABEL_LEN); e->typing = 1; }
        break;
    case R_RINGS:
        if ((fire && ud) || tap) w->rings = (u8)!w->rings;
        break;
    case R_LEAD:
        if (fire && ud) {
            int i = lead_index(w->lead) + ud;
            if (i < 0) i = 0;
            if (i >= NLEADS) i = NLEADS - 1;
            w->lead = (u16)LEADS[i];
        }
        break;
    case R_REPEAT:
        if (fire && ud) w->repeat = (u8)((w->repeat + ud + REPEATS) % REPEATS);
        break;
    case R_DELETE:
        if (tap) return AE_DELETE;
        break;
    }
    return AE_EDITING;
}

static void lead_text(char *buf, int lead)
{
    char *p = buf;
    if (!lead) p = puts_(p, "A LA HORA");
    else if (lead < 60) { p = put2(p, lead); p = puts_(p, "' ANTES"); if (buf[0] == '0') { buf[0] = ' '; } }
    else if (lead < 1440) { *p++ = (char)('0' + lead / 60); p = puts_(p, " H ANTES"); }
    else if (lead < 10080) p = puts_(p, "1 DÍA ANTES");
    else p = puts_(p, "7 DÍAS ANTES");
    *p = 0;
}

static const char *const REPEAT_NAME[] = {"UNA VEZ", "CADA SEMANA", "CADA MES", "CADA AÑO"};

void rem_edit_draw(u16 *fb, const RemEdit *e)
{
    if (e->typing) { kb_draw(fb, &e->kb, "NOMBRE"); return; }
    Rect r = {0, 0, 86, 152};
    fill_rect(fb, r, PAGE_BG);
    const Reminder *w = &e->w;
    char buf[24], *p;
    draw_text(fb, r, 6, 6, e->slot >= 0 ? "RECORDATORIO" : "NUEVO", FONT_5X7, ACCENT);
    int ys[7] = {17, 27, 37, 47, 57, 67, 79};
#define FC(f) (e->field == (f) ? ACCENT : TEXT_1)
    for (int f = 0; f < nfields(e); f++)
        if (e->field == f) draw_text(fb, r, 0, ys[f], ">", FONT_5X7, ACCENT);
    p = hhmm(buf, w->minute);
    *p = 0;
    draw_text(fb, r, 8, ys[R_TIME], buf, FONT_5X7, FC(R_TIME));
    fmt_day(buf, w->year, w->month, w->day, 1);
    draw_text(fb, r, 8, ys[R_DATE], buf, FONT_5X7, FC(R_DATE));
    draw_text(fb, r, 8, ys[R_LABEL], w->label[0] ? w->label : "SIN NOMBRE", FONT_5X7,
              w->label[0] ? FC(R_LABEL) : (e->field == R_LABEL ? ACCENT : TEXT_2));
    draw_text(fb, r, 8, ys[R_RINGS], w->rings ? "SUENA" : "SOLO MARCA", FONT_5X7, FC(R_RINGS));
    lead_text(buf, w->lead);
    draw_text(fb, r, 8, ys[R_LEAD], buf, FONT_5X7, w->rings ? FC(R_LEAD) : DIM);
    draw_text(fb, r, 8, ys[R_REPEAT], REPEAT_NAME[w->repeat], FONT_5X7, FC(R_REPEAT));
    if (nfields(e) > 6)
        draw_text(fb, r, 8, ys[R_DELETE], "BORRAR", FONT_5X7, e->field == R_DELETE ? HEX(0xFF5252) : TEXT_2);
    const char *h[3] = {"", "", ""};
    switch (e->field) {
    case R_TIME: h[0] = "↑↓  MINUTO"; h[1] = "A+↑↓  HORA"; break;
    case R_DATE: h[0] = "↑↓  DÍA"; h[1] = "A+↑↓  MES"; break;
    case R_LABEL: h[0] = "A  ESCRIBE"; break;
    case R_RINGS: h[0] = "A  SÍ / NO"; break;
    case R_LEAD: case R_REPEAT: h[0] = "↑↓  CAMBIA"; break;
    case R_DELETE: h[0] = "A  BORRA"; break;
    }
    for (int i = 0; i < 3; i++) draw_text(fb, r, 6, 93 + 10 * i, h[i], FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 124, "L R  CAMPO", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 134, "START  GUARDA", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 144, "B  SALE", FONT_5X7, TEXT_2);
}
