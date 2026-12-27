/* alarmui.c — see alarmui.h. */
#include "alarmui.h"
#include "civil.h"
#include "form.h"
#include "keys.h"
#include "setclock.h"
#include "shape.h"
#include "text.h"
#include "words.h"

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

#define ROWS FORM_ROWS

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
    if (l->knob) l->knob--;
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
        l->knob = KNOB_FRAMES;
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

static int nfields(const AlarmEdit *e) { return e->slot >= 0 && e->slot < MAX_ALARMS ? 7 : 6; }

static const int SNOOZES[] = {0, 5, 10};
static const int LIMITS[] = {0, 1, 2, 3, 5, 10};
static const int PRESETS[] = {ALL_DAYS, WEEKDAYS, WEEKENDS, 0};
static const char *const SOUND_NAME[ALARM_SOUNDS] = {
    "Campanas", "Pitido", "Ring", "Gallo", "Serpiente", "Lobos", "Perro", "Bebé"};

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
    case F_SOUND:
        if (fire && ud) w->sound = (u8)((w->sound + ALARM_SOUNDS - ud) % ALARM_SOUNDS);
        if ((fire && ud) || tap) return AE_HEAR;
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

/* ---- what they say ------------------------------------------------------- */

void alarm_label(char *buf, const Alarm *a, u32 now)
{
    char *p = buf;
    if (!a->enabled) p = w_str(p, "apagada");
    else if (alarm_skipping(a, now)) p = w_str(p, "se salta la próxima");
    else p = w_in(p, alarm_next(a, now) - now);
    *p = 0;
}

int alarm_note(char *buf, const Alarms *as, u32 now)
{
    u32 at;
    buf[0] = 0;
    if (alarms_next(as, now, &at) < 0 || at - now > 86400u) return 0;
    *w_hhmm(buf, (int)(at % 86400u / 60)) = 0;
    return 1;
}

/* ---- the list --------------------------------------------------------------- */

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

static void put_switch(u16 *fb, int row, int on, int knob)
{
    Rect c = form_card_rect(row);
    int gone = 256 - 256 * knob / KNOB_FRAMES;
    /* The knob slows as it lands. */
    gone = 256 - (256 - gone) * (256 - gone) / 256;
    toggle_put(fb, SCREEN, c.x1 - 30, c.y0 + 15, on ? gone : 256 - gone, 0);
}

static int row_of(const AlarmList *l, const Alarms *as)
{
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    return (l->sel < n ? l->sel : n - 1) - l->top;
}

Rect alarmui_switch_rect(const AlarmList *l, const Alarms *as)
{
    Rect c = form_card_rect(row_of(l, as));
    Rect r = {c.x1 - 31, c.y0 + 14, c.x1 - 7, c.y0 + 28};
    return r;
}

void alarmui_draw_switch(u16 *fb, const Alarms *as, const AlarmList *l)
{
    int i = list_selected(l, as);
    if (i < 0) return;
    fill_rect(fb, alarmui_switch_rect(l, as), CARD_UP);
    put_switch(fb, row_of(l, as), as->a[i].enabled, l->knob);
}

/* What it says of itself, beside its hour: "en 6 h 50 min" when there is no
 * room for "dentro de". */
#define SAY_ROOM 84
static const char *shorter(char *next)
{
    static const char LONG[] = "dentro de ";
    if (text_px(&F_SMALL, next) <= SAY_ROOM) return next;
    for (int i = 0; LONG[i]; i++) if (next[i] != LONG[i]) return next;
    next[7] = 'e'; next[8] = 'n';
    return next + 7;
}

/* The week's letters, the days it rings on lit. */
static int put_days(u16 *fb, int x, int y, int days, u16 lit, u16 off)
{
    for (int d = 0; d < 7; d++, x += 9)
        text_mid(fb, SCREEN, x + 4, y, DAY_LETTER[d], &F_TINY, days >> day_bit(d) & 1 ? lit : off);
    return x;
}

void alarmui_draw_list(u16 *fb, const Alarms *as, const AlarmList *l, u32 now)
{
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    if (form_page(fb, &SCREEN, 1, says((u32)!n, "Alarmas"))) {
        form_title(fb, "Alarmas");
        form_new(fb);
        if (!n) form_empty(fb, ICON_ALARM, "Sin alarmas", GR " para añadir una");
    }
    form_scroll(fb, l->top, n);
    for (int k = 0; k < ROWS; k++) {
        Rect c = form_card_rect(k);
        if (l->top + k >= n) { form_part(fb, c, 0); continue; }
        const Alarm *a = &as->a[order[l->top + k]];
        int sel = l->top + k == l->sel, on = a->enabled;
        int offer = sel && l->offer && a->id == l->offer_id && !on;
        char next[48];
        alarm_label(next, a, now);
        u16 t[MAX_TIMES];
        int nt = alarm_all_times(a, t), x = c.x0 + 43;
        /* All it says: these, and what comes of its days. */
        u32 what = says(says((u32)(1 | sel << 1 | on << 2 | offer << 3 | a->days << 8 | nt << 16), next), a->label);
        if (!form_part(fb, c, says_n(what, t[0] | t[nt > 1] << 16))) continue;
        form_card(fb, k, sel);
        dial_draw_coin(fb, SCREEN, c.x0 + 22, (c.y0 + c.y1) / 2, 15, t[0], !on);
        text_fit(fb, SCREEN, x, c.y0 + 14, a->label[0] ? a->label : "Alarma", &F_TEXT, on ? INK : INK_2, 92);
        char buf[48], *p;
        if (offer) keys_put(fb, SCREEN, x, c.y0 + 25, GL " saltar solo la próxima", &F_SMALL, ACCENT, ACCENT);
        else text_left(fb, SCREEN, x, c.y0 + 25, shorter(next), &F_SMALL, on ? ACCENT : INK_3);
        if (alarm_once(a)) x = text_put(fb, SCREEN, x * 256, c.y0 + 36, "una vez", &F_TINY, on ? INK_2 : INK_3, 256) >> 8;
        else x = put_days(fb, x, c.y0 + 36, a->days, on ? ACCENT : INK_3, on ? INK_3 : CARD_LINE);
        if (nt > 1) {
            /* The other one, or how many more. */
            p = w_str(buf, nt == 2 ? "y a las " : "y otras ");
            p = nt == 2 ? w_hhmm(p, t[1]) : w_num(p, nt - 1);
            *p = 0;
            text_left(fb, SCREEN, x + 5, c.y0 + 36, buf, &F_TINY, on ? INK_2 : INK_3);
        }
        if (!offer) {
            *w_hhmm(buf, t[0]) = 0;
            text_right(fb, SCREEN, c.x1 - 49, c.y0 + 28, buf, &F_MID, on ? INK : INK_3);
        }
        if (sel) icon_put(fb, SCREEN, c.x1 - 39, c.y0 + 21, KEY_L, &F_KEYS, INK_2, 256);
        put_switch(fb, k, on, sel ? l->knob : 0);
    }
}

/* ---- the editor ------------------------------------------------------------- */

Rect form_line(int k)
{
    int y = COLUMN_TOP + FORM_ROW_H * k;
    Rect r = {COLUMN_LEFT, y, COLUMN_RIGHT, y + FORM_ROW_H};
    return r;
}

void form_beside(u16 *fb, const char *title)
{
    const Rect r[3] = {{0, 0, SCR_W, 20}, {COLUMN_LEFT - 2, 20, SCR_W, 138}, form_legend_rect()};
    if (form_page(fb, r, 3, says(3, title))) form_title(fb, title);
}

void form_delete(u16 *fb, Rect r, int on)
{
    if (!form_part(fb, r, (u32)on)) return;
    if (on) form_cursor(fb, r);
    text_left(fb, SCREEN, r.x0 + 6, r.y0 + 11, "Eliminar", &F_SMALL, on ? RED : INK_2);
}

void form_hour(u16 *fb, int minute, const char *aside, int on)
{
    Rect r = {COLUMN_LEFT, 20, COLUMN_RIGHT, COLUMN_TOP - 2};
    if (!form_part(fb, r, says((u32)(minute + 1) << 1 | (u32)on, aside ? aside : ""))) return;
    if (on) form_cursor(fb, r);
    if (minute >= 0) {
        char buf[8];
        *w_hhmm(buf, minute) = 0;
        text_left(fb, SCREEN, r.x0 + 6, r.y0 + 21, buf, &F_MID, on ? CYAN : INK);
    } else {
        icon_put(fb, SCREEN, r.x0 + 13, r.y0 + 13, ICON_PLUS, &F_ICON, CYAN, 256);
        text_left(fb, SCREEN, r.x0 + 23, r.y0 + 17, "otra hora", &F_TEXT, CYAN);
    }
    if (aside) text_right(fb, SCREEN, r.x1 - 7, r.y0 + 17, aside, &F_SMALL, INK_2);
}

static void draw_days(u16 *fb, const AlarmEdit *e, int y)
{
    Rect all = {COLUMN_LEFT, y - 1, COLUMN_RIGHT, y + 17};
    if (!form_part(fb, all, (u32)(e->w.days | (e->field == F_DAYS ? e->day + 1 : 0) << 8))) return;
    for (int d = 0; d < 7; d++) {
        int x = COLUMN_LEFT + 2 + 16 * d, in = e->w.days >> day_bit(d) & 1;
        Rect r = {x, y, x + 15, y + 15};
        if (in) box_round(fb, SCREEN, r, 7, PRIMARY_BOX, 256);
        if (e->field == F_DAYS && d == e->day)
            ring_put(fb, SCREEN, x * 256 + 1920, y * 256 + 1920, 7 * 256, 150, PRIMARY, 256);
        text_mid(fb, SCREEN, x + 7, y + 11, DAY_LETTER[d], &F_TINY, in ? ON_BOX : INK_2);
    }
}

void alarmui_draw_edit(u16 *fb, const AlarmEdit *e)
{
    if (e->typing) { kb_draw(fb, &e->kb, "Nombre de la alarma"); return; }
    const Alarm *w = &e->w;
    char buf[32], *p;
    form_beside(fb, e->slot >= 0 && e->slot < MAX_ALARMS ? "Alarma" : "Nueva alarma");

    /* The hour, and which of how many; or the new one. */
    int there = e->t < w->ntimes;
    p = buf;
    if (w->ntimes > 1 && there) {
        p = w_num(p, e->t + 1);
        p = w_str(p, " de ");
        p = w_num(p, w->ntimes);
    }
    *p = 0;
    form_hour(fb, there ? w->times[e->t] : -1, buf, e->field == F_TIME);
    draw_days(fb, e, COLUMN_TOP);
    /* Five rows between the days and the foot. */
#define ROW 14
    Rect r = {COLUMN_LEFT, COLUMN_TOP + 19, COLUMN_RIGHT, COLUMN_TOP + 19 + ROW};
#define NEXT r.y0 += ROW, r.y1 += ROW
    form_row(fb, r, "Nombre", w->label[0] ? w->label : "ninguno", e->field == F_LABEL, 0);
    NEXT;
    form_row(fb, r, "Sonido", SOUND_NAME[w->sound % ALARM_SOUNDS], e->field == F_SOUND, 0);
    NEXT;
    p = buf;
    if (w->snooze) { p = w_num(p, w->snooze); p = w_str(p, " min"); }
    else p = w_str(p, "no");
    *p = 0;
    form_row(fb, r, "Posponer", buf, e->field == F_SNOOZE, 0);
    NEXT;
    p = buf;
    if (w->snooze_limit) { p = w_num(p, w->snooze_limit); p = w_str(p, w->snooze_limit > 1 ? " veces" : " vez"); }
    else p = w_str(p, "sin límite");
    *p = 0;
    form_row(fb, r, "Como mucho", buf, e->field == F_LIMIT, !w->snooze);
    NEXT;
    if (nfields(e) > 6) form_delete(fb, r, e->field == F_DELETE);

    const char *h = "";
    switch (e->field) {
    case F_TIME:
        if (!there) h = GA " la añade   " GLR " las horas";
        else if (e->t > 0) h = GUD " minuto   " GA GUD " hora   " GA " la quita";
        else h = GUD " minuto   " GA GUD " hora   " GLR " otra hora";
        break;
    case F_DAYS: h = GLR " día   " GA " sí o no   " GUD " laborables, todos…"; break;
    case F_LABEL: h = GA " escribirlo"; break;
    case F_SOUND: h = GUD " cambiar   " GA " oírlo"; break;
    case F_SNOOZE: case F_LIMIT: h = GUD " cambiar"; break;
    case F_DELETE: h = GA " eliminar esta alarma"; break;
    }
    form_legend(fb, h, GL GR " campo   " GSTART " guardar   " GB " salir");
}

/* ---- ringing ------------------------------------------------------------------ */

static void pill(u16 *fb, Rect r, const char *s, u16 box, u16 ink)
{
    box_round(fb, SCREEN, r, (r.y1 - r.y0) / 2, box, 256);
    keys_put(fb, SCREEN, (r.x0 + r.x1 - keys_wide(s, &F_TEXT)) / 2, (r.y0 + r.y1) / 2 + 4, s, &F_TEXT, ink, ink);
}

void alarmui_draw_ring(u16 *fb, const char *label, int minute, int snoozes, int snooze_min, int can, int bell)
{
    fill_rect(fb, SCREEN, PAGE_BG);
    if (bell) bell_put(fb, 120, 28);
    char buf[48], *p;
    *w_hhmm(buf, minute) = 0;
    text_mid(fb, SCREEN, 120, 88, buf, &F_BIG, INK);
    p = w_str(buf, label);
    if (snoozes) {
        p = w_str(p, " · pospuesta ");
        p = w_num(p, snoozes);
        p = w_str(p, snoozes > 1 ? " veces" : " vez");
    }
    *p = 0;
    text_mid(fb, SCREEN, 120, 106, buf, &F_TEXT, INK_2);
    if (can) {
        p = w_str(buf, GL " " GR " Posponer ");
        p = w_num(p, snooze_min);
        p = w_str(p, " min");
        *p = 0;
        pill(fb, (Rect){10, 120, 148, 148}, buf, PRIMARY, ON_PRIMARY);
        pill(fb, (Rect){156, 120, 230, 148}, GL "+" GR " Parar", QUIET_BOX, INK);
    } else pill(fb, (Rect){58, 120, 182, 148}, GL " " GR " Parar", PRIMARY, ON_PRIMARY);
}
