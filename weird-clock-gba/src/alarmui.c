/* alarmui.c — see alarmui.h. */
#include "alarmui.h"
#include "civil.h"
#include "keys.h"
#include "setclock.h"

#define DIM HEX(0x3A4258)            /* a day not in the alarm */
#define SEL_BG HEX(0x1E2436)         /* the selected row */

static char *put2(char *p, int v) { *p++ = (char)('0' + v / 10 % 10); *p++ = (char)('0' + v % 10); return p; }
static char *puts_(char *p, const char *s) { while (*s) *p++ = *s++; return p; }
static char *putn(char *p, int v)
{
    char t[12];
    int n = 0;
    do { t[n++] = (char)('0' + v % 10); v /= 10; } while (v);
    while (n) *p++ = t[--n];
    return p;
}
static char *hhmm(char *p, int m) { p = put2(p, m / 60); *p++ = ':'; return put2(p, m % 60); }

static const char *const WDAY[] = {"DOM", "LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB"};
/* Monday first, as a Spanish week: the letter and its bit. */
static const char DAYCH[7] = {'L', 'M', 'X', 'J', 'V', 'S', 'D'};
static int day_bit(int d) { return (d + 1) % 7; }

/* ---- the card ---------------------------------------------------------- */

void list_open(AlarmList *l)
{
    AlarmList z = {0};
    *l = z;
}

int list_selected(const AlarmList *l, const Alarms *as)
{
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    if (!n) return -1;
    return order[l->sel < n ? l->sel : n - 1];
}

#define ROWS 5

static int free_slot(const Alarms *as)
{
    for (int i = 0; i < MAX_ALARMS; i++) if (!as->a[i].used) return i;
    return -1;
}

int list_step(AlarmList *l, Alarms *as, unsigned held, unsigned hit, u32 now, int *slot)
{
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    int res = LIST_NONE;
    if (l->sel >= n) l->sel = n ? n - 1 : 0;
    if (l->offer) {
        l->offer--;
        if (!l->offer) res = LIST_MOVED;
    }

    unsigned dir = held & (K_UP | K_DOWN);
    if (dir != l->dir) { l->dir = dir; l->held = 0; }
    else if (dir) l->held++;
    if (dir == K_UP || dir == K_DOWN) {
        if (key_repeat(l->held) && n) {
            int s = l->sel + (dir == K_DOWN ? 1 : -1);
            if (s >= 0 && s < n) { l->sel = s; l->offer = 0; res = LIST_MOVED; }
        }
    }
    if (l->sel < l->top) l->top = l->sel;
    if (l->sel >= l->top + ROWS) l->top = l->sel - ROWS + 1;

    if (hit & K_R) {
        int f = free_slot(as);
        if (f >= 0) { *slot = f; return LIST_NEW; }
    }
    if (!n) return res;
    int i = order[l->sel];
    Alarm *a = &as->a[i];
    if (hit & K_A) { *slot = i; return LIST_EDIT; }
    if (hit & K_L) {
        if (l->offer && l->offer_id == a->id && !a->enabled) {
            alarm_skip_next(a, now);
            l->offer = 0;
        } else if (a->enabled) {
            alarm_switch(a, 0, now);
            /* Off, and the offer, if it repeats: a one-shot has only one
             * occurrence, and letting it off is switching it off. */
            if (!alarm_once(a)) { l->offer = OFFER_FRAMES; l->offer_id = a->id; }
        } else {
            alarm_switch(a, 1, now);
            l->offer = 0;
        }
        return LIST_CHANGED;
    }
    return res;
}

/* ---- the editor -------------------------------------------------------- */

void edit_open(AlarmEdit *e, const Alarms *as, int slot, u16 id, int minute_of_day)
{
    AlarmEdit z = {0};
    *e = z;
    e->slot = slot;
    if (slot >= 0 && as->a[slot].used) e->w = as->a[slot];
    else alarm_new(&e->w, id, minute_of_day);
    e->field = F_TIME;
}

int edit_minute(const AlarmEdit *e)
{
    int t = e->t < e->w.ntimes ? e->t : e->w.ntimes - 1;
    return e->w.times[t];
}

static int nfields(const AlarmEdit *e) { return e->slot >= 0 && e->slot < MAX_ALARMS ? 6 : 5; }

static const int SNOOZES[] = {0, 5, 10};
static const int LIMITS[] = {0, 1, 2, 3, 5, 10};
static const int PRESETS[] = {ALL_DAYS, WEEKDAYS, WEEKENDS, 0};

static int step_in(const int *v, int n, int cur, int d)
{
    int i = 0;
    while (i < n && v[i] != cur) i++;
    if (i == n) return v[0];         /* not one of them: the first */
    i += d;
    if (i < 0) i = 0;
    if (i >= n) i = n - 1;
    return v[i];
}

int edit_step(AlarmEdit *e, unsigned held, unsigned hit, unsigned released)
{
    Alarm *w = &e->w;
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
    int lr = dir == K_RIGHT ? 1 : dir == K_LEFT ? -1 : 0;
    int tap = (released & K_A) && e->a_alone;
    if (tap) e->a_alone = 0;

    switch (e->field) {
    case F_TIME:
        if (fire && lr) {
            int t = e->t + lr, top = w->ntimes < MAX_TIMES ? w->ntimes : w->ntimes - 1;
            e->t = t < 0 ? 0 : t > top ? top : t;
        }
        if (fire && ud && e->t < w->ntimes) {
            int step = (held & K_A) ? 60 : 1;
            w->times[e->t] = (u16)((w->times[e->t] + ud * step + 1440) % 1440);
        }
        if (tap) {
            if (e->t == w->ntimes && w->ntimes < MAX_TIMES) {
                /* A new hour: an hour after the last. */
                w->times[w->ntimes] = (u16)((w->times[w->ntimes - 1] + 60) % 1440);
                w->ntimes++;
            } else if (e->t > 0 && e->t < w->ntimes) {
                for (int i = e->t; i + 1 < w->ntimes; i++) w->times[i] = w->times[i + 1];
                w->ntimes--;
                if (e->t > w->ntimes) e->t = w->ntimes;
            }
        }
        break;
    case F_DAYS:
        if (fire && lr) e->day = (e->day + lr + 7) % 7;
        if (fire && ud) w->days = (u8)step_in(PRESETS, 4, w->days, -ud);
        if (tap) w->days ^= (u8)(1 << day_bit(e->day));
        break;
    case F_LABEL:
        if (tap) { kb_open(&e->kb, w->label, LABEL_LEN); e->typing = 1; }
        break;
    case F_SNOOZE:
        if (fire && ud) w->snooze = (u8)step_in(SNOOZES, 3, w->snooze, ud);
        break;
    case F_LIMIT:
        if (fire && ud) w->snooze_limit = (u8)step_in(LIMITS, 6, w->snooze_limit, ud);
        break;
    case F_DELETE:
        if (tap) return AE_DELETE;
        break;
    }
    return AE_EDITING;
}

/* ---- labels ------------------------------------------------------------ */

void alarm_label(char *buf, const Alarm *a, u32 now)
{
    char *p = buf;
    if (!a->enabled) { p = puts_(p, "APAGADA"); *p = 0; return; }
    u32 d = alarm_next(a, now) - now;
    p = puts_(p, "EN ");
    if (d >= 2 * 86400u) { p = putn(p, (int)(d / 86400u)); p = puts_(p, " DÍAS"); }
    else {
        u32 m = (d + 59) / 60;
        p = putn(p, (int)(m / 60));
        *p++ = 'H';
        p = put2(p, (int)(m % 60));
    }
    *p = 0;
}

void alarm_note(char *buf, const Alarms *as, u32 now)
{
    u32 at;
    char *p = buf;
    if (alarms_next(as, now, &at) < 0) { p = puts_(p, "NINGUNA"); *p = 0; return; }
    DateTime t;
    civil_from_secs(at, &t);
    p = puts_(p, WDAY[t.wday]);
    *p++ = ' ';
    p = hhmm(p, t.hour * 60 + t.min);
    *p = 0;
}

/* ---- drawing ----------------------------------------------------------- */

Rect alarmui_panel(void) { Rect r = {0, 0, 86, 152}; return r; }

static void days_text(char *buf, int days)
{
    char *p = buf;
    for (int d = 0; d < 7; d++) *p++ = (days >> day_bit(d) & 1) ? DAYCH[d] : '.';
    *p = 0;
}

static const char *days_name(int days)
{
    return days == ALL_DAYS ? "CADA DÍA" : days == WEEKDAYS ? "LABORABLES" :
           days == WEEKENDS ? "FIN DE SEMANA" : days == 0 ? "UNA VEZ" : "";
}

void alarmui_draw_list(u16 *fb, const Alarms *as, const AlarmList *l, u32 now)
{
    Rect r = alarmui_panel();
    fill_rect(fb, r, PAGE_BG);
    draw_text(fb, r, 6, 8, "ALARMAS", FONT_5X7, TEXT_2);
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    char buf[24];
    if (!n) {
        draw_text(fb, r, 6, 30, "NINGUNA", FONT_5X7, TEXT_1);
    }
    for (int k = 0; k < ROWS && l->top + k < n; k++) {
        int i = order[l->top + k];
        const Alarm *a = &as->a[i];
        int y = 22 + 20 * k;
        if (l->top + k == l->sel) {
            Rect row = {0, y - 2, 86, y + 18};
            fill_rect(fb, row, SEL_BG);
            Rect bar = {0, y - 2, 2, y + 18};
            fill_rect(fb, bar, ACCENT);
        }
        u16 c = a->enabled ? TEXT_1 : DIM;
        u16 t[MAX_TIMES];
        int nt = alarm_all_times(a, t);
        char *p = hhmm(buf, t[0]);
        if (nt > 1) { p = puts_(p, " +"); p = putn(p, nt - 1); }
        *p = 0;
        draw_text(fb, r, 6, y, buf, FONT_5X7, c);
        /* The switch: lit or not. */
        Rect sw = {74, y + 1, 82, y + 6};
        fill_rect(fb, sw, a->enabled ? ACCENT : DIM);
        if (a->enabled && alarm_skipping(a, now)) {
            draw_text(fb, r, 6, y + 9, "SALTA LA PRÓX", FONT_5X7, ACCENT);
        } else {
            if (a->label[0]) draw_text(fb, r, 6, y + 9, a->label, FONT_5X7, a->enabled ? TEXT_2 : DIM);
            else {
                if (alarm_once(a)) puts_(buf, "UNA VEZ")[0] = 0;
                else days_text(buf, a->days);
                draw_text(fb, r, 6, y + 9, buf, FONT_5X7, a->enabled ? TEXT_2 : DIM);
            }
        }
    }
    int sel = list_selected(l, as);
    int offer = l->offer && sel >= 0 && as->a[sel].id == l->offer_id && !as->a[sel].enabled;
    draw_text(fb, r, 6, 124, n ? "A  EDITA" : "", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 134, "R  NUEVA", FONT_5X7, TEXT_2);
    if (offer) draw_text(fb, r, 2, 144, "L SOLO PRÓXIMA", FONT_5X7, ACCENT);
    else if (sel >= 0)
        draw_text(fb, r, 6, 144, as->a[sel].enabled ? "L  APAGA" : "L  ENCIENDE", FONT_5X7, TEXT_2);
}

void alarmui_draw_edit(u16 *fb, const AlarmEdit *e)
{
    if (e->typing) { kb_draw(fb, &e->kb, "NOMBRE"); return; }
    Rect r = alarmui_panel();
    fill_rect(fb, r, PAGE_BG);
    const Alarm *w = &e->w;
    char buf[24], *p;
    draw_text(fb, r, 6, 6, e->slot >= 0 && e->slot < MAX_ALARMS ? "ALARMA" : "NUEVA ALARMA",
              FONT_5X7, ACCENT);
#define FC(f) (e->field == (f) ? ACCENT : TEXT_1)
#define MARK(f, y) if (e->field == (f)) draw_text(fb, r, 0, (y), ">", FONT_5X7, ACCENT)
    /* The hours: the one shown, which of how many, or the new one. */
    MARK(F_TIME, 17);
    if (e->t < w->ntimes) {
        p = hhmm(buf, w->times[e->t]);
        if (w->ntimes > 1) { p = puts_(p, "  "); p = putn(p, e->t + 1); *p++ = '/'; p = putn(p, w->ntimes); }
    } else p = puts_(buf, "+ OTRA HORA");
    *p = 0;
    draw_text(fb, r, 8, 17, buf, FONT_5X7, FC(F_TIME));

    MARK(F_DAYS, 28);
    for (int d = 0; d < 7; d++) {
        char ch[2] = {DAYCH[d], 0};
        int x = 8 + 11 * d;
        draw_text(fb, r, x, 28, ch, FONT_5X7, (w->days >> day_bit(d) & 1) ? FC(F_DAYS) : DIM);
        if (e->field == F_DAYS && d == e->day) {
            Rect u = {x, 36, x + 5, 37};
            fill_rect(fb, u, ACCENT);
        }
    }
    draw_text(fb, r, 8, 38, days_name(w->days), FONT_5X7, TEXT_2);

    MARK(F_LABEL, 50);
    draw_text(fb, r, 8, 50, w->label[0] ? w->label : "SIN NOMBRE", FONT_5X7,
              w->label[0] ? FC(F_LABEL) : (e->field == F_LABEL ? ACCENT : TEXT_2));
    MARK(F_SNOOZE, 60);
    if (w->snooze) { p = puts_(buf, "POSPONER "); p = putn(p, w->snooze); p = puts_(p, "'"); }
    else p = puts_(buf, "SIN POSPONER");
    *p = 0;
    draw_text(fb, r, 8, 60, buf, FONT_5X7, FC(F_SNOOZE));

    MARK(F_LIMIT, 70);
    if (w->snooze_limit) { p = puts_(buf, "HASTA "); p = putn(p, w->snooze_limit); p = puts_(p, " VECES"); }
    else p = puts_(buf, "SIN LÍMITE");
    *p = 0;
    draw_text(fb, r, 8, 70, buf, FONT_5X7, w->snooze ? FC(F_LIMIT) : DIM);

    if (nfields(e) > 5) {
        MARK(F_DELETE, 80);
        draw_text(fb, r, 8, 80, "BORRAR", FONT_5X7, e->field == F_DELETE ? HEX(0xFF5252) : TEXT_2);
    }

    /* What the buttons do here: three lines for the field, then the rest. */
    const char *h[3] = {"", "", ""};
    switch (e->field) {
    case F_TIME:
        if (e->t < w->ntimes) {
            h[0] = "↑↓  MINUTO"; h[1] = "A+↑↓  HORA";
            h[2] = e->t > 0 ? "A  LA QUITA" : "←→  OTRA HORA";
        } else { h[0] = "A  LA AÑADE"; h[1] = "←→  LAS HORAS"; }
        break;
    case F_DAYS: h[0] = "←→  DÍA"; h[1] = "A  SÍ / NO"; h[2] = "↑↓  SEMANA"; break;
    case F_LABEL: h[0] = "A  ESCRIBE"; break;
    case F_SNOOZE: case F_LIMIT: h[0] = "↑↓  CAMBIA"; break;
    case F_DELETE: h[0] = "A  BORRA"; break;
    }
    for (int i = 0; i < 3; i++) draw_text(fb, r, 6, 93 + 10 * i, h[i], FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 124, "L R  CAMPO", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 134, "START  GUARDA", FONT_5X7, TEXT_2);
    draw_text(fb, r, 6, 144, "B  SALE", FONT_5X7, TEXT_2);
}

void alarmui_draw_ring(u16 *fb, const char *title, const char *label, int minute_of_day,
                       int snoozes, int snooze_min, int can_snooze)
{
    Rect r = alarmui_panel();
    fill_rect(fb, r, PAGE_BG);
    char buf[24], *p;
    draw_text(fb, r, 6, 8, title, FONT_5X7, ACCENT);
    if (label && label[0]) draw_text(fb, r, 6, 56, label, FONT_5X7, TEXT_1);
    p = hhmm(buf, minute_of_day);
    *p = 0;
    draw_text_turned(fb, r, 40, 36, buf, 2, 0, TEXT_1, 256, FONT_5X7);
    if (snoozes) {
        p = puts_(buf, "POSPUESTA ");
        p = putn(p, snoozes);
        *p = 0;
        draw_text(fb, r, 6, 70, buf, FONT_5X7, TEXT_2);
    }
    if (can_snooze) {
        draw_text(fb, r, 6, 112, "L O R", FONT_5X7, TEXT_1);
        p = puts_(buf, "POSPONE ");
        p = putn(p, snooze_min);
        p = puts_(p, " MIN");
        *p = 0;
        draw_text(fb, r, 6, 122, buf, FONT_5X7, TEXT_2);
        draw_text(fb, r, 6, 136, "L+R", FONT_5X7, TEXT_1);
        draw_text(fb, r, 6, 146, "APAGA", FONT_5X7, TEXT_2);
    } else {
        /* Nothing to put off: either shoulder stops it. */
        draw_text(fb, r, 6, 112, "L O R", FONT_5X7, TEXT_1);
        draw_text(fb, r, 6, 122, "APAGA", FONT_5X7, TEXT_2);
    }
}
