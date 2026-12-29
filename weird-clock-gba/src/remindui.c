/* remindui.c — see remindui.h. */
#include "remindui.h"
#include "alarmui.h"
#include "form.h"
#include "keys.h"
#include "setclock.h"
#include "shape.h"
#include "skyevents.h"
#include "text.h"
#include "words.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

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

#define ROWS FORM_ROWS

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

static void lead_text(char *buf, int lead)
{
    char *p = buf;
    if (!lead) p = w_str(p, T("a la hora", "on the dot"));
    else if (lead < 60) p = w_str(w_num(p, lead), T(" min antes", " min early"));
    else if (lead < 1440) p = w_str(w_num(p, lead / 60), T(" h antes", " h early"));
    else if (lead < 10080) p = w_str(p, T("el día antes", "a day early"));
    else p = w_str(p, T("7 días antes", "a week early"));
    *p = 0;
}

/* On its card, where there is less room, in a word. */
static const char *const EACH[LANGUAGES][REPEATS] = {
    {"", "semanal", "mensual", "anual"}, {"", "weekly", "monthly", "yearly"}};
static const char *const REPEAT_NAME[LANGUAGES][REPEATS] = {
    {"nunca", "cada semana", "cada mes", "cada año"}, {"never", "every week", "every month", "every year"}};

void day_draw(u16 *fb, const DayList *l, const Reminders *rs)
{
    char buf[64], *p = buf;
    int day = civil_days(l->y, l->m, l->d);
    p = w_str(p, DAY_NAMES[lang][civil_weekday(day)]);
    *p++ = ' ';
    p = w_num(p, l->d);
    p = w_str(p, T(" de ", " "));
    p = w_str(p, MONTH_NAMES[lang][l->m - 1]);
    *p = 0;
    int idx[DAY_MAX], n = rems_on_day(rs, l->y, l->m, l->d, idx, DAY_MAX);
    if (form_page(fb, &SCREEN, 1, says(says_n((u32)!n, day), buf))) {
        form_title(fb, buf);
        form_new(fb);
        if (!n) {
            fmt_sky(buf, day);
            form_empty(fb, ICON_CALENDAR, buf[0] ? buf : T("Nada para este día", "Nothing for this day"),
                       T(GR " nuevo recordatorio", GR " new reminder"));
        }
    }
    form_scroll(fb, l->top, n);
    for (int k = 0; k < ROWS; k++) {
        Rect c = form_card_rect(k);
        if (l->top + k >= n) { form_part(fb, c, 0); continue; }
        const Reminder *m = &rs->r[idx[l->top + k]];
        int sel = l->top + k == l->sel;
        u32 what = says((u32)(1 | sel << 1 | (m->rings != 0) << 2 | m->repeat << 3), m->label);
        if (!form_part(fb, c, says_n(what, m->minute | m->lead << 16))) continue;
        form_card(fb, k, sel);
        int x = c.x0 + 43, y = (c.y0 + c.y1) / 2;
        dial_draw_coin(fb, SCREEN, c.x0 + 22, y, 15, m->minute, 0);
        text_fit(fb, SCREEN, x, c.y0 + 18, m->label[0] ? m->label : T("Recordatorio", "Reminder"), &F_TEXT, INK, 104);
        p = buf;
        if (m->repeat) { p = w_str(p, EACH[lang][m->repeat]); if (m->rings && m->lead) p = w_str(p, " · "); }
        else if (!m->rings) p = w_str(p, T("solo marca el día", "it only marks the day"));
        else if (!m->lead) p = w_str(p, T("suena a la hora", "rings on the dot"));
        *p = 0;
        if (m->rings && m->lead) lead_text(p, m->lead);
        text_fit(fb, SCREEN, x, c.y0 + 31, buf, &F_SMALL, m->rings ? ACCENT : INK_2, 112);
        form_card_hour(fb, k, c.x1 - 26, m->minute, INK);
        icon_put(fb, SCREEN, c.x1 - 14, y, ICON_BELL, &F_ICON, m->rings ? PRIMARY : INK_3, m->rings ? 256 : 120);
    }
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

void rem_edit_draw(u16 *fb, const RemEdit *e)
{
    if (e->typing) { kb_draw(fb, &e->kb, T("Nombre del recordatorio", "The reminder's name")); return; }
    const Reminder *w = &e->w;
    char buf[32];
    form_beside(fb, e->slot >= 0 ? T("Recordatorio", "Reminder") : T("Nuevo recordatorio", "New reminder"));
    form_hour(fb, w->minute, "", e->field == R_TIME);
    fmt_day(buf, w->year, w->month, w->day, 1);
    form_row(fb, form_line(0), T("Día", "Day"), buf, e->field == R_DATE, 0);
    form_row(fb, form_line(1), T("Nombre", "Name"), w->label[0] ? w->label : T("ninguno", "none"), e->field == R_LABEL, 0);
    form_row(fb, form_line(2), T("Suena", "It rings"), w->rings ? FORM_ON : FORM_OFF, e->field == R_RINGS, 0);
    lead_text(buf, w->lead);
    form_row(fb, form_line(3), T("Avisa", "Warn me"), buf, e->field == R_LEAD, !w->rings);
    form_row(fb, form_line(4), T("Se repite", "Repeats"), REPEAT_NAME[lang][w->repeat], e->field == R_REPEAT, 0);
    if (nfields(e) > 6) form_delete(fb, form_line(5), e->field == R_DELETE);
    const char *h = "";
    switch (e->field) {
    case R_TIME: h = T(GUD " minuto   " GA GUD " hora", GUD " minute   " GA GUD " hour"); break;
    case R_DATE: h = T(GUD " día   " GA GUD " mes", GUD " day   " GA GUD " month"); break;
    case R_LABEL: h = T(GA " escribirlo", GA " write it"); break;
    case R_RINGS: h = T(GA " sí o no", GA " yes or no"); break;
    case R_LEAD: case R_REPEAT: h = T(GUD " cambiar", GUD " change"); break;
    case R_DELETE: h = T(GA " eliminar este recordatorio", GA " delete this reminder"); break;
    }
    form_legend(fb, h, T(GL GR " campo   " GSTART " guardar   " GB " salir", GL GR " field   " GSTART " save   " GB " leave"));
}
