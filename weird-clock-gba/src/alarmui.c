/* alarmui.c — see alarmui.h. */
#include "alarmui.h"
#include "remindui.h"
#include "civil.h"
#include "dawn.h"
#include "form.h"
#include "mission.h"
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

    if (hit & K_START) {
        int f = free_slot(as);
        if (f >= 0) { *slot = f; return LIST_NEW; }
    }
    if (!n) return res;
    int i = order[l->sel];
    Alarm *a = &as->a[i];
    if (hit & K_SELECT) { *slot = i; return LIST_EDIT; }
    if ((hit & K_RIGHT) && l->offer && l->offer_id == a->id && !a->enabled) {
        l->knob = KNOB_FRAMES;
        l->offer = 0;
        alarm_skip_next(a, now);
        return LIST_CHANGED;
    }
    if ((hit & K_A) && l->back[i]) {
        l->back[i] = 0;
        return LIST_CHANGED;
    }
    if (hit & K_A) {
        l->knob = KNOB_FRAMES;
        if (a->enabled) {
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
}

/* A new hour: an hour after the last. */
int edit_minute(const AlarmEdit *e)
{
    return e->t < e->w.ntimes ? e->w.times[e->t] : (e->w.times[e->w.ntimes - 1] + 60) % 1440;
}

static int nfields(const AlarmEdit *e) { return e->slot >= 0 && e->slot < MAX_ALARMS ? F_DELETE + 1 : F_DELETE; }

/* The rows under the days: five at a time. */
#define LINES 5
static void moved(AlarmEdit *e)
{
    if (e->f.at != F_WHICH && e->t >= e->w.ntimes) e->t = e->w.ntimes - 1;
    int row = e->f.at - F_LABEL;
    if (row < 0) e->top = 0;
    else if (row < e->top) e->top = row;
    else if (row >= e->top + LINES) e->top = row - LINES + 1;
}

static const int SNOOZES[] = {0, 5, 10, 15};
static const int LIMITS[] = {0, 1, 2, 3, 5, 10};
/* What each rung of the mission is like (mission.h). */
static const char *const LIKE[MISSION_LEVELS] = {"3 + 4", "27 + 36", "7 × 14", "13 × 17", "√441"};
static const int PRESETS[] = {ALL_DAYS, WEEKDAYS, WEEKENDS, 0};
static const char *const SOUND_NAME[LANGUAGES][ALARM_SOUNDS] = {
    {"Campanas", "Pitido", "Ring", "Gallo", "Serpiente", "Lobos", "Perro", "Bebé"},
    {"Bells", "Beep", "Ring bell", "Cockerel", "Rattlesnake", "Wolves", "Dog", "Baby"}};

/* The one after it, or before; or round, from the last to the first. */
static int step_in(const int *v, int n, int cur, int d, int round)
{
    int i = 0;
    while (i < n && v[i] != cur) i++;
    if (i == n) return v[0];         /* not one of them: the first */
    i += d;
    if (round) i = (i + n) % n;
    if (i < 0) i = 0;
    if (i >= n) i = n - 1;
    return v[i];
}

/* From none to so many: or, by A, only the first of them. */
static int more_or_less(int v, int top, int d) { return v + d < 0 ? 0 : v + d > top ? top : v + d; }

int edit_step(AlarmEdit *e, unsigned held, unsigned hit)
{
    Alarm *w = &e->w;
    if (e->typing) {
        if (kb_step(&e->kb, held, hit) == KB_DONE) {
            str_take(w->label, e->kb.text);
            e->typing = 0;
        }
        /* What is held for the one is not for the other. */
        e->f.dir = held & K_CROSS;
        e->f.held = 1;
        return AE_EDITING;
    }
    if (hit & K_START) return AE_SAVE;
    if (hit & K_B) return AE_CANCEL;
    int at = e->f.at, lr = fields_step(&e->f, nfields(e), held), a = (hit & K_A) != 0;
    if (e->f.at != at) moved(e);

    switch (e->f.at) {
    case F_HOUR: case F_MINUTE:
        w->times[e->t] = (u16)((w->times[e->t] + lr * (e->f.at == F_HOUR ? 60 : 1) + 1440) % 1440);
        if (a) e->f.at = e->f.at == F_HOUR ? F_MINUTE : F_HOUR;
        break;
    case F_WHICH:
        if (lr && w->ntimes > 1) e->t = more_or_less(e->t, w->ntimes < MAX_TIMES ? w->ntimes : w->ntimes - 1, lr);
        if (!a) break;
        if (w->ntimes == 1 || e->t == w->ntimes) {
            /* One more; and which it is to be is what comes next. */
            e->t = w->ntimes;
            w->times[e->t] = (u16)edit_minute(e);
            w->ntimes++;
            e->f.at = F_HOUR;
        } else {
            w->ntimes--;
            for (int i = e->t; i < w->ntimes; i++) w->times[i] = w->times[i + 1];
            if (e->t >= w->ntimes) e->t = w->ntimes - 1;
        }
        break;
    case F_DAYS:
        if (lr) e->day = (e->day + lr + 7) % 7;
        if (a) w->days ^= (u8)(1 << day_bit(e->day));
        if (hit & K_SELECT) w->days = (u8)step_in(PRESETS, 4, w->days, 1, 1);
        break;
    case F_LABEL:
        if (a) { kb_open(&e->kb, w->label, LABEL_LEN); e->typing = 1; }
        break;
    case F_SOUND:
        w->sound = (u8)((w->sound + ALARM_SOUNDS + lr) % ALARM_SOUNDS);
        if (lr || a) return AE_HEAR;
        break;
    case F_DAWN:
        if (a && w->dawn) return AE_SEE;
        w->dawn = (u8)more_or_less(w->dawn, DAWNS - 1, a ? 1 : lr);
        break;
    case F_SNOOZE:
        w->snooze = (u8)step_in(SNOOZES, 4, w->snooze, a ? 1 : lr, a);
        break;
    case F_LIMIT:
        w->snooze_limit = (u8)step_in(LIMITS, 6, w->snooze_limit, a ? 1 : lr, a);
        break;
    case F_MISSION:
        if (a && w->mission) return AE_TRY;
        w->mission = (u8)more_or_less(w->mission, MISSION_LEVELS, a ? 1 : lr);
        break;
    case F_DELETE:
        if (a) return AE_DELETE;
        break;
    }
    return AE_EDITING;
}

/* ---- what they say ------------------------------------------------------- */

void alarm_label(char *buf, const Alarm *a, u32 now, u32 in, int brief)
{
    char *p = buf;
    if (!a->enabled) p = w_str(p, T("apagada", "off"));
    else if (alarm_skipping(a, now)) p = w_str(p, brief ? T("salta la próxima", "skips the next") : T("se salta la próxima", "skips the next one"));
    else p = w_in(p, in, brief);
    *p = 0;
}

/* ---- the list --------------------------------------------------------------- */

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

static void put_switch(u16 *fb, int row, int on, int knob)
{
    Rect c = form_card_rect(row);
    int gone = 256 - 256 * knob / KNOB_FRAMES;
    /* The knob slows as it lands. */
    gone = 256 - (256 - gone) * (256 - gone) / 256;
    toggle_put(fb, SCREEN, c.x1 - 30, c.y0 + 9, on ? gone : 256 - gone, 0);
}

static int row_of(const AlarmList *l, const Alarms *as)
{
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    return (l->sel < n ? l->sel : n - 1) - l->top;
}

Rect alarmui_switch_rect(const AlarmList *l, const Alarms *as)
{
    Rect c = form_card_rect(row_of(l, as));
    Rect r = {c.x1 - 31, c.y0 + 8, c.x1 - 7, c.y0 + 22};
    return r;
}

void alarmui_draw_switch(u16 *fb, const Alarms *as, const AlarmList *l)
{
    int i = list_selected(l, as);
    if (i < 0) return;
    fill_rect(fb, alarmui_switch_rect(l, as), CARD_UP);
    put_switch(fb, row_of(l, as), as->a[i].enabled, l->knob);
}

/* The week's letters, the days it rings on lit. */
static int put_days(u16 *fb, int x, int y, int days, u16 lit, u16 off)
{
    for (int d = 0; d < 7; d++, x += 9)
        text_mid(fb, SCREEN, x + 4, y, DAY_LETTER[lang][d], &F_TINY, days >> day_bit(d) & 1 ? lit : off);
    return x;
}

/* What it does, at a glance, as the phone's cards say it (AlarmCards.dress):
 * whether it is of the morning or of the evening, if all its hours are of
 * one; that it can be put off; that the day breaks before it; and that it
 * takes a sum to stop it. Each in a column of its own, under the switch and
 * to the left of it, for the eye to go down them. */
static void put_signs(u16 *fb, Rect c, const Alarm *a, const u16 *t, int n)
{
    int on = a->enabled, evenings = 0, x = c.x1 - 14, y = c.y0 + 32;
    for (int i = 0; i < n; i++) evenings += t[i] >= 720;
    const struct { int has, icon; u16 ink; } SIGNS[] = {
        {evenings == 0 || evenings == n, evenings ? ICON_MOON : ICON_SUN, evenings ? EVENING : MORNING},
        {a->snooze, ICON_SNOOZE, INK_2}, {a->dawn, ICON_SUNRISE, INK_2}, {a->mission, ICON_SIGMA, INK_2}};
    for (int i = 0; i < 4; i++, x -= 15)
        if (SIGNS[i].has) icon_put(fb, SCREEN, x, y, SIGNS[i].icon, &F_ICON, on ? SIGNS[i].ink : INK_3, 256);
}

void alarmui_draw_list(u16 *fb, const Alarms *as, const AlarmList *l, u32 now)
{
    int order[MAX_ALARMS], n = alarms_sorted(as, order);
    if (form_page(fb, &SCREEN, 1, says((u32)!n, "Alarmas"))) {
        form_title(fb, T("Alarmas", "Alarms"));
        form_new(fb, n ? T(GSELECT " editar   ", GSELECT " edit   ") : "");
        if (!n) form_empty(fb, ICON_ALARM, T("Sin alarmas", "No alarms"), T(GSTART " para añadir una", GSTART " to add one"));
    }
    form_scroll(fb, l->top, n);
    for (int k = 0; k < ROWS; k++) {
        Rect c = form_card_rect(k);
        if (l->top + k >= n) { form_part(fb, c, 0); continue; }
        const Alarm *a = &as->a[order[l->top + k]];
        int sel = l->top + k == l->sel, on = a->enabled;
        int offer = sel && l->offer && a->id == l->offer_id && !on;
        u16 t[MAX_TIMES];
        int nt = alarm_all_times(a, t), x = c.x0 + 43, hour = c.x1 - 49;
        /* What it says of itself has the room there is beside its hour: "en
         * 6 h 50 min", if "dentro de" does not fit. */
        int room = hour - hour_wide(t[0], &F_MID) - 4 - x;
        /* One that comes back says so, on or off: rung once, it is off. */
        u32 back = l->back[order[l->top + k]], in = l->in[order[l->top + k]];
        int again = back != 0;
        char next[48];
        if (again) *w_figures(w_str(next, T("vuelve a las ", "back at ")), (int)(back % 86400 / 60)) = 0;
        else {
            alarm_label(next, a, now, in, 0);
            if (text_px(&F_SMALL, next) > room) alarm_label(next, a, now, in, 1);
        }
        /* All it says: these, and what comes of its days. */
        u32 what = says(says((u32)(1 | sel << 1 | on << 2 | offer << 3 | again << 4 | a->days << 8 | nt << 16), next), a->label);
        what = says_n(what, (a->snooze != 0) | (a->dawn != 0) << 1 | (a->mission != 0) << 2);
        if (!form_part(fb, c, says_n(what, t[0] | t[nt > 1] << 16))) continue;
        form_card(fb, k, sel);
        dial_draw_coin(fb, SCREEN, c.x0 + 22, (c.y0 + c.y1) / 2, 15, t[0], !on);
        text_fit(fb, SCREEN, x, c.y0 + 14, a->label[0] ? a->label : T("Alarma", "Alarm"), &F_TEXT, on ? INK : INK_2, room);
        char buf[48], *p;
        if (offer) keys_put(fb, SCREEN, x, c.y0 + 25, T(GRIGHT " saltar solo la próxima", GRIGHT " skip only the next one"), &F_SMALL, ACCENT, ACCENT);
        else text_left(fb, SCREEN, x, c.y0 + 25, next, &F_SMALL, again ? AMBER : on ? ACCENT : INK_3);
        if (alarm_once(a)) x = text_put(fb, SCREEN, x * 256, c.y0 + 36, T("una vez", "once"), &F_TINY, on ? INK_2 : INK_3, 256) >> 8;
        else x = put_days(fb, x, c.y0 + 36, a->days, on ? ACCENT : INK_3, on ? INK_3 : CARD_LINE);
        if (nt > 1) {
            /* The other one, or how many more. */
            if (nt == 2) p = w_hour(w_str(buf, hours12 ? T("y ", "and ") : T("y a las ", "and at ")), t[1]);
            else p = w_str(w_num(w_str(buf, T("y otras ", "and ")), nt - 1), T("", " more"));
            *p = 0;
            text_left(fb, SCREEN, x + 5, c.y0 + 36, buf, &F_TINY, on ? INK_2 : INK_3);
        }
        if (!offer) form_card_hour(fb, k, hour, t[0], on ? INK : INK_3);
        put_signs(fb, c, a, t, nt);
        if (sel) icon_put(fb, SCREEN, c.x1 - 39, c.y0 + 15, KEY_A, &F_KEYS, INK_2, 256);
        put_switch(fb, k, on, sel ? l->knob : 0);
    }
}

/* ---- the editor ------------------------------------------------------------- */

static void draw_days(u16 *fb, const AlarmEdit *e, int y)
{
    Rect all = {COLUMN_LEFT, y - 1, COLUMN_RIGHT, y + 17};
    if (!form_part(fb, all, (u32)(e->w.days | (e->f.at == F_DAYS ? e->day + 1 : 0) << 8))) return;
    for (int d = 0; d < 7; d++) {
        int x = COLUMN_LEFT + 2 + 16 * d, in = e->w.days >> day_bit(d) & 1;
        Rect r = {x, y, x + 15, y + 15};
        if (in) box_round(fb, SCREEN, r, 7, PRIMARY_BOX, 256);
        if (e->f.at == F_DAYS && d == e->day)
            ring_put(fb, SCREEN, x * 256 + 1920, y * 256 + 1920, 7 * 256, 150, PRIMARY, 256);
        text_mid(fb, SCREEN, x + 7, y + 11, DAY_LETTER[lang][d], &F_TINY, in ? ON_BOX : INK_2);
    }
}

void alarmui_draw_edit(u16 *fb, const AlarmEdit *e)
{
    if (e->typing) { kb_draw(fb, &e->kb, T("Nombre de la alarma", "The alarm's name")); return; }
    const Alarm *w = &e->w;
    char buf[48], *p;
    form_beside(fb, e->slot >= 0 && e->slot < MAX_ALARMS ? T("Alarma", "Alarm") : T("Nueva alarma", "New alarm"));

    /* The hour, and which of how many; or the new one, that it does not have
     * yet, and before that only a plus. */
    int there = e->t < w->ntimes, at = e->f.at;
    p = buf;
    if (w->ntimes > 1 && there) p = w_num(w_str(w_num(p, e->t + 1), "/"), w->ntimes);
    *p = 0;
    form_hour(fb, edit_minute(e), at == F_HOUR ? ON_HOUR : at == F_MINUTE ? ON_MINUTE : at == F_WHICH ? ON_WHICH : 0, buf, !there);
    draw_days(fb, e, COLUMN_TOP);
    /* Five rows between the days and the foot, of all there are. */
#define ROW 14
    const int first = COLUMN_TOP + 19, rows = nfields(e) - F_LABEL;
    const char *const NO = T("no", "off");
    for (int k = 0; k < LINES; k++) {
        int f = F_LABEL + e->top + k, on = at == f, dim = 0;
        Rect r = {COLUMN_LEFT, first + ROW * k, COLUMN_RIGHT, first + ROW * (k + 1)};
        const char *name = "", *value = buf;
        *(p = buf) = 0;
        switch (f) {
        case F_LABEL:
            name = T("Nombre", "Name");
            value = w->label[0] ? w->label : T("ninguno", "none");
            break;
        case F_SOUND: name = T("Sonido", "Sound"); value = SOUND_NAME[lang][w->sound % ALARM_SOUNDS]; break;
        case F_DAWN: name = T("Amanecer", "Dawn"); p = w->dawn ? w_str(w_num(p, dawn_minutes(w->dawn)), " min") : w_str(p, NO); break;
        case F_SNOOZE: name = T("Posponer", "Snooze"); p = w->snooze ? w_str(w_num(p, w->snooze), " min") : w_str(p, NO); break;
        case F_LIMIT:
            name = T("Como mucho", "At most");
            dim = !w->snooze;
            if (!w->snooze_limit) p = w_str(p, T("sin límite", "no limit"));
            else p = w_str(w_num(p, w->snooze_limit), w->snooze_limit > 1 ? T(" veces", " times") : T(" vez", " time"));
            break;
        case F_MISSION: name = T("Misión", "Mission"); p = w->mission ? w_num(w_str(p, T("nivel ", "level ")), w->mission) : w_str(p, NO); break;
        case F_DELETE: form_delete(fb, r, on); continue;
        }
        if (value == buf) *p = 0;
        form_row(fb, r, name, value, on, dim);
    }
    form_bar(fb, first + 1, first + ROW * LINES - 1, e->top, LINES, rows);

    const char *h = "";
    switch (at) {
    case F_HOUR: h = T(GLR " la hora   " GA " a los minutos", GLR " the hour   " GA " to the minutes"); break;
    case F_MINUTE: h = T(GLR " los minutos   " GA " a la hora", GLR " the minutes   " GA " to the hour"); break;
    case F_WHICH:
        h = w->ntimes == 1 ? T(GA " que suene también a otra hora", GA " to ring at another time as well") :
            there ? T(GLR " cuál de sus horas   " GA " quitar esta", GLR " which of its times   " GA " remove this one") :
                    T(GLR " cuál de sus horas   " GA " añadir esta", GLR " which of its times   " GA " add this one");
        break;
    case F_DAYS:
        h = T(GLR " día   " GA " sí o no   " GSELECT " laborables, todos…", GLR " day   " GA " yes or no   " GSELECT " weekdays, all…");
        break;
    case F_LABEL: h = T(GA " escribirlo", GA " write it"); break;
    case F_SOUND: h = T(GA " oírlo otra vez", GA " hear it again"); break;
    case F_DAWN:
        h = w->dawn ? T(GA " ver cómo amanece", GA " see the day break") :
                      T("La pantalla amanece antes de que suene", "The screen dawns before it rings");
        break;
    case F_SNOOZE: h = T(GL " o " GR " la posponen mientras suena", GL " or " GR " snoozes it while it rings"); break;
    case F_LIMIT: h = T("Las veces que se puede posponer", "The times it can be snoozed"); break;
    case F_MISSION:
        h = T("Una cuenta que hay que resolver para pararla", "A sum that has to be solved to stop it");
        if (!w->mission) break;
        *w_str(w_str(buf, T(GA " probarla   Cuentas como ", GA " try it   Sums like ")), LIKE[(w->mission - 1) % MISSION_LEVELS]) = 0;
        h = buf;
        break;
    case F_DELETE: h = T(GA " eliminar esta alarma", GA " delete this alarm"); break;
    }
    form_legend(fb, h, FORM_KEYS);
}

/* ---- ringing ------------------------------------------------------------------ */

/* What a shoulder does, or both: as wide as it says. */
static int pill(u16 *fb, int x, const char *s, u16 box, u16 ink)
{
    int w = keys_wide(s, &F_TEXT) + 20;
    if (fb) {
        box_round(fb, SCREEN, (Rect){x, 120, x + w, 148}, 14, box, 256);
        keys_put(fb, SCREEN, x + 10, 138, s, &F_TEXT, ink, ink);
    }
    return w;
}

/* The hour, and under it what is said of it. */
static void put_hour(u16 *fb, int minute, const char *about, u16 ink, u16 less)
{
    hour_mid(fb, SCREEN, 120, 88, minute, &F_BIG, ink);
    text_mid(fb, SCREEN, 120, 106, about, &F_TEXT, less);
}

void alarmui_draw_ring(u16 *fb, const RingLook *r)
{
    char buf[64], *p;
    if (r->day) dawn_sky(fb, DAYLIGHT);
    else fill_rect(fb, SCREEN, PAGE_BG);
    if (r->bell) bell_put(fb, r->note ? NOTE_BELL_X : 120, r->note ? NOTE_BELL_Y : 28);
    if (r->note) note_draw_rung(fb, r->note, r->label, r->early);
    else {
        p = w_str(buf, r->label);
        if (r->snoozes) {
            p = w_str(p, T(" · pospuesta ", " · snoozed "));
            p = w_num(p, r->snoozes);
            p = w_str(p, r->snoozes > 1 ? T(" veces", " times") : T(" vez", " time"));
        }
        *p = 0;
        put_hour(fb, r->minute, buf, r->day ? dawn_ink(DAYLIGHT) : INK, r->day ? dawn_less(DAYLIGHT) : INK_2);
    }
    const char *stop = r->mission ? T("Resolver", "Solve") : T("Parar", "Stop");
    u16 quiet = r->day ? HEX(0x33435E) : QUIET_BOX, on_quiet = r->day ? LIGHT_INK : INK;
    if (r->snooze_min) {
        char both[24];
        /* Both have to fit side by side. */
        p = w_str(buf, r->mission ? GA " " : T(GA " Posponer ", GA " Snooze "));
        p = w_num(p, r->snooze_min);
        *w_str(p, r->mission ? T(" min más", " min more") : " min") = 0;
        *w_str(w_str(both, GL "+" GR " "), stop) = 0;
        int w = pill(0, 0, buf, 0, 0) + 6, x = 120 - (w + pill(0, 0, both, 0, 0)) / 2;
        pill(fb, x, buf, PRIMARY, ON_PRIMARY);
        pill(fb, x + w, both, quiet, on_quiet);
    } else {
        *w_str(w_str(buf, GA " "), stop) = 0;
        pill(fb, 120 - pill(0, 0, buf, 0, 0) / 2, buf, PRIMARY, ON_PRIMARY);
    }
}

void alarmui_draw_dawn(u16 *fb, int light, int minute, const char *label, int rings_at)
{
    char buf[64];
    dawn_sky(fb, light);
    *w_hour(w_str(w_str(buf, label), " · "), rings_at) = 0;
    put_hour(fb, minute, buf, dawn_ink(light), dawn_less(light));
}
