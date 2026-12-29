/* remindui.c — see remindui.h. */
#include "remindui.h"
#include "alarmui.h"
#include "form.h"
#include "shape.h"
#include "skyevents.h"
#include "text.h"
#include "words.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

/* ---- the day ----------------------------------------------------------- */

void day_open(DayList *l, int y, int m, int d, int today)
{
    DayList z = {0};
    *l = z;
    l->y = y; l->m = m; l->d = d;
    l->past = civil_days(y, m, d) < today;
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
    if ((hit & K_START) && !l->past && n < DAY_MAX) {
        for (int i = 0; i < MAX_REMINDERS; i++)
            if (!rs->r[i].used) { *slot = i; return DAY_NEW; }
    }
    if (n && (hit & K_A)) { *slot = idx[l->sel]; return l->past ? DAY_READ : DAY_EDIT; }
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

/* When it rings, of its hour. */
static char *w_lead(char *p, int lead)
{
    if (!lead) return w_str(p, T("a la hora", "on the dot"));
    if (lead < 60) return w_str(w_num(p, lead), T(" min antes", " min before"));
    if (lead < 1440) return w_str(w_num(p, lead / 60), T(" h antes", " h before"));
    return w_str(p, lead < 10080 ? T("el día antes", "the day before") : T("7 días antes", "a week before"));
}

static const char *const REPEAT_NAME[LANGUAGES][REPEATS] = {
    {"nunca", "cada semana", "cada mes", "cada año"}, {"never", "every week", "every month", "every year"}};

/* What is said of it besides, a dot between the parts there are: in the list,
 * where its hour is said apart, whether it comes back and when it rings; on
 * its paper, its hour, and whether it comes back. */
static void about(char *buf, const Reminder *r, int paper)
{
    char *p = buf;
    if (paper && r->timed) p = w_hour(p, r->minute);
    if (r->repeat) p = w_str(w_str(p, p > buf ? " · " : ""), REPEAT_NAME[lang][r->repeat]);
    if (!paper && r->rings && r->timed) p = w_lead(w_str(w_str(p, p > buf ? " · " : ""), T("suena ", "rings ")), r->lead);
    *p = 0;
}

void note_about(char *buf, const Reminder *r) { about(buf, r, 1); }

static const char *or_note(const char *text) { return text[0] ? text : T("Nota", "Note"); }

static void put_note(u16 *fb, int row, const Reminder *m, const char *text, const char *under, int sel, int past)
{
    Rect c = form_card_rect(row);
    int x = c.x0 + 43, mid = (c.y0 + c.y1) / 2, room = c.x1 - 9 - x;
    form_card(fb, row, sel);
    /* Its hour, or that it is the whole day's. */
    if (m->timed) {
        dial_draw_coin(fb, SCREEN, c.x0 + 22, mid, 15, m->minute, past);
        room = form_card_hour(fb, row, m->rings ? c.x1 - 25 : c.x1 - 9, m->minute, past ? INK_2 : INK) - 6 - x;
        if (m->rings) icon_put(fb, SCREEN, c.x1 - 14, c.y0 + 16, ICON_BELL, &F_ICON, past ? INK_3 : PRIMARY, 256);
    } else {
        disc_put(fb, SCREEN, (c.x0 + 22) * 256 + 128, mid * 256, 15 * 256, QUIET_BOX, 256);
        icon_put(fb, SCREEN, c.x0 + 22, mid, ICON_NOTE, &F_ICON_BIG, past ? INK_3 : AMBER, 256);
    }
    int lines = text_lines(&F_TEXT, text, room), two = lines > 1;
    int y = *under ? (two ? c.y0 + 13 : c.y0 + 19) : two ? c.y0 + 19 : mid + 4;
    text_wrap(fb, SCREEN, x, y, text, &F_TEXT, past ? INK_2 : INK, room, 12, 2, 0);
    if (*under) text_fit(fb, SCREEN, x, two ? c.y0 + 37 : c.y0 + 32, under, &F_SMALL, past ? INK_3 : ACCENT, c.x1 - 9 - x);
}

void day_draw(u16 *fb, const DayList *l, const Reminders *rs)
{
    char buf[64], text[NOTE_BYTES], *p = buf;
    int day = civil_days(l->y, l->m, l->d);
    p = w_str(p, DAY_NAMES[lang][civil_weekday(day)]);
    *p++ = ' ';
    p = w_num(p, l->d);
    p = w_str(p, T(" de ", " "));
    p = w_str(p, MONTH_NAMES[lang][l->m - 1]);
    *p = 0;
    int idx[DAY_MAX], n = rems_on_day(rs, l->y, l->m, l->d, idx, DAY_MAX);
    if (form_page(fb, &SCREEN, 1, says(says_n((u32)((n == 0) | l->past << 1), day), buf))) {
        form_title(fb, buf);
        if (!l->past) form_new(fb, "");
        else if (n) {
            const char *read = T(GA " leer", GA " read");
            keys_put(fb, SCREEN, 231 - keys_wide(read, &F_TINY), 14, read, &F_TINY, INK_2, INK_2);
        }
        if (!n) {
            fmt_sky(buf, day);
            form_empty(fb, ICON_CALENDAR, buf[0] ? buf : l->past ? T("Nada ese día", "Nothing on that day") :
                                                         T("Nada para este día", "Nothing for this day"),
                       l->past ? "" : T(GSTART " para escribir una nota", GSTART " to write a note"));
        }
    }
    form_scroll(fb, l->top, n);
    for (int k = 0; k < ROWS; k++) {
        Rect c = form_card_rect(k);
        if (l->top + k >= n) { form_part(fb, c, 0); continue; }
        const Reminder *m = &rs->r[idx[l->top + k]];
        int sel = l->top + k == l->sel;
        note_text(m, text);
        about(buf, m, 0);
        u32 what = says(says((u32)(1 | sel << 1 | (m->rings != 0) << 2 | m->timed << 3), text), buf);
        if (form_part(fb, c, says_n(what, m->minute))) put_note(fb, k, m, or_note(text), buf, sel, l->past);
    }
}

/* ---- the editor -------------------------------------------------------- */

static const int LEADS[] = {0, 5, 10, 15, 30, 60, 120, 1440, 10080};
#define NLEADS 9

void rem_edit_open(RemEdit *e, const Reminders *rs, int slot, u16 id, int y, int m, int d, int today, int minute)
{
    RemEdit z = {0};
    *e = z;
    e->slot = slot;
    if (slot >= 0 && rs->r[slot].used) {
        e->w = rs->r[slot];
        note_text(&e->w, e->text);
    } else {
        rem_new(&e->w, id, y, m, d, minute);
        kb_open(&e->kb, "", NOTE_LEN);
        e->typing = 1;
    }
    int had = civil_days(e->w.year, e->w.month, e->w.day);
    e->first = had < today ? had : today;
}

static int nfields(const RemEdit *e) { return e->slot >= 0 ? R_DELETE + 1 : R_DELETE; }

/* No; and then, how long before its hour. */
static int ring_index(const Reminder *w)
{
    int i = 0;
    while (i < NLEADS - 1 && LEADS[i] < w->lead) i++;
    return w->rings && w->timed ? i + 1 : 0;
}

static void ring_by(Reminder *w, int by)
{
    int i = ring_index(w) + by;
    if (i < 0) i = 0;
    if (i > NLEADS) i = NLEADS;
    w->rings = i > 0;
    if (i) { w->timed = 1; w->lead = (u16)LEADS[i - 1]; }
}

int rem_edit_step(RemEdit *e, unsigned held, unsigned hit)
{
    Reminder *w = &e->w;
    if (e->typing) {
        if (kb_step(&e->kb, held, hit) == KB_DONE) {
            str_take(e->text, e->kb.text);
            e->typing = 0;
        }
        e->f.dir = held & K_CROSS;
        e->f.held = 1;
        return AE_EDITING;
    }
    if (hit & K_START) return AE_SAVE;
    if (hit & K_B) return AE_CANCEL;
    int at = e->f.at, by = fields_step(&e->f, nfields(e), held), a = (hit & K_A) != 0;
    /* Without an hour there are no minutes to stop at. */
    if (e->f.at == R_MINUTE && !w->timed) e->f.at += e->f.at > at ? 1 : -1;

    switch (e->f.at) {
    case R_TEXT:
        if (a) { kb_open(&e->kb, e->text, NOTE_LEN); e->typing = 1; }
        break;
    case R_DAY: {
        int day = civil_days(w->year, w->month, w->day) + by, y, m, d;
        civil_from_days(day, &y, &m, &d);
        if (!by || day < e->first || y > CIVIL_MAX_YEAR) break;
        w->year = (u16)y; w->month = (u8)m; w->day = (u8)d;
        break;
    }
    case R_REPEAT:
        w->repeat = (u8)((w->repeat + REPEATS + (a ? 1 : by)) % REPEATS);
        break;
    case R_HOUR:
        if (a) { w->timed = !w->timed; w->rings &= w->timed; }
        else if (by && !w->timed) w->timed = 1;
        else w->minute = (u16)((w->minute + by * 60 + 1440) % 1440);
        break;
    case R_MINUTE:
        w->minute = (u16)((w->minute + by + 1440) % 1440);
        if (a) e->f.at = R_HOUR;
        break;
    case R_RINGS:
        if (a) ring_by(w, w->rings ? -NLEADS : 1);
        else if (by) ring_by(w, by);
        break;
    case R_DELETE:
        if (a) return AE_DELETE;
        break;
    }
    return AE_EDITING;
}

/* The hour, its two halves apart: the one with the cursor lit, and a line
 * under it. */
static void hour_row(u16 *fb, Rect r, const Reminder *w, int cursor)
{
    if (!w->timed) { form_row(fb, r, T("Hora", "Time"), T("todo el día", "all day"), cursor == R_HOUR, 0); return; }
    char buf[8], *p = buf;
    *w_figures(buf, w->minute) = 0;
    int on = cursor == R_HOUR || cursor == R_MINUTE;
    if (!form_part(fb, r, says_n((u32)cursor, w->minute))) return;
    if (on) form_cursor(fb, r);
    int y = (r.y0 + r.y1) / 2 + 4, x = r.x1 - 6;
    text_left(fb, SCREEN, r.x0 + 6, y, T("Hora", "Time"), &F_SMALL, on ? INK : INK_2);
    if (hours12) x -= text_px(&F_SMALL, "pm") + 3;
    x -= text_px(&F_SMALL, buf);
    while (*p != ':') p++;
    char half[2][4] = {{0}};
    for (int i = 0; buf + i < p; i++) half[0][i] = buf[i];
    str_take(half[1], p + 1);
    for (int k = 0; k < 2; k++) {
        int lit = cursor == (k ? R_MINUTE : R_HOUR), from = x;
        x = (text_put(fb, SCREEN, x * 256, y, half[k], &F_SMALL, lit ? CYAN : INK, 256) + 128) >> 8;
        if (lit) fill_rect(fb, (Rect){from, y + 1, x, y + 2}, CYAN);
        if (!k) x = (text_put(fb, SCREEN, x * 256, y, ":", &F_SMALL, INK, 256) + 128) >> 8;
    }
    if (hours12) text_left(fb, SCREEN, x + 3, y, HALF_OF(w->minute), &F_SMALL, INK);
}

void rem_edit_draw(u16 *fb, const RemEdit *e)
{
    if (e->typing) { kb_draw(fb, &e->kb, e->slot >= 0 ? T("Nota", "Note") : T("Nueva nota", "New note")); return; }
    const Reminder *w = &e->w;
    const char *title = e->slot >= 0 ? T("Nota", "Note") : T("Nueva nota", "New note");
    char buf[32];
    int at = e->f.at;
    if (form_page(fb, &SCREEN, 1, says(5, title))) form_title(fb, title);
    /* What it says: three lines hold all there can be. */
    Rect box = {5, 20, 235, 64};
    if (form_part(fb, box, says((u32)(at == R_TEXT), e->text))) {
        if (at == R_TEXT) form_cursor(fb, box);
        else box_round(fb, SCREEN, box, 5, CARD, 256);
        const char *say = e->text[0] ? e->text : T("Sin nada escrito", "Nothing written");
        int n = text_lines(&F_TEXT, say, 212);
        text_wrap(fb, SCREEN, 14, 46 - 7 * (n < 3 ? n - 1 : 2), say, &F_TEXT, e->text[0] ? INK : INK_3, 212, 14, 3, 0);
    }
#define LINE(k) ((Rect){5, 67 + 14 * (k), 235, 67 + 14 * ((k) + 1)})
    fmt_day(buf, w->year, w->month, w->day, 1);
    form_row(fb, LINE(0), T("Día", "Day"), buf, at == R_DAY, 0);
    form_row(fb, LINE(1), T("Se repite", "Repeats"), REPEAT_NAME[lang][w->repeat], at == R_REPEAT, 0);
    hour_row(fb, LINE(2), w, at);
    if (ring_index(w)) *w_lead(buf, w->lead) = 0;
    form_row(fb, LINE(3), T("Suena", "Rings"), ring_index(w) ? buf : T("no", "no"), at == R_RINGS, 0);
    if (nfields(e) > R_DELETE) form_delete(fb, LINE(4), at == R_DELETE);
    const char *h = "";
    switch (at) {
    case R_TEXT: h = T(GA " escribir", GA " write"); break;
    case R_DAY: h = T("El día en que el reloj te la enseña", "The day the clock shows it to you"); break;
    case R_REPEAT: h = T("Y otra vez cada semana, mes o año", "And again every week, month or year"); break;
    case R_HOUR: h = w->timed ? T(GLR " la hora   " GA " quitarla", GLR " the hour   " GA " take it away") : T(GA " ponerle hora", GA " give it a time"); break;
    case R_MINUTE: h = T(GLR " los minutos   " GA " a la hora", GLR " the minutes   " GA " to the hour"); break;
    case R_RINGS: h = T(GA " que suene, o no", GA " to ring, or not"); break;
    case R_DELETE: h = T(GA " eliminar esta nota", GA " delete this note"); break;
    }
    form_legend(fb, h, FORM_KEYS);
}

/* ---- a note on its paper ------------------------------------------------- */

void note_paper(u16 *fb, Rect r, const char *text, const char *under)
{
    enum { FOLD = 12, MARGIN = 12 };
    /* Its shadow, and the corner that is turned up, where the page is seen. */
    for (int i = 0; i < 3; i++) {
        const u16 shade = mix(PAGE_BG, 0, 80 >> i);
        fill_rect(fb, (Rect){r.x0 + 3 + i, r.y1 + i, r.x1 - FOLD + 2 - i, r.y1 + i + 1}, shade);
        fill_rect(fb, (Rect){r.x1 + i, r.y0 + 3 + i, r.x1 + i + 1, r.y1 - FOLD + 2 - i}, shade);
    }
    for (int y = r.y0; y < r.y1; y++) {
        int cut = y - (r.y1 - FOLD);
        fill_rect(fb, (Rect){r.x0, y, r.x1 - (cut > 0 ? cut : 0), y + 1}, SHEET);
        if (cut >= 0) fill_rect(fb, (Rect){r.x1 - FOLD, y, r.x1 - cut, y + 1}, SHEET_FOLD);
    }
    /* The pin. */
    int px = (r.x0 + r.x1) * 128, py = (r.y0 + 5) * 256;
    disc_put(fb, SCREEN, px + 220, py + 330, 4 * 256, mix(SHEET, 0, 80), 256);
    disc_put(fb, SCREEN, px, py, 4 * 256 + 60, RED, 256);
    disc_put(fb, SCREEN, px - 330, py - 360, 300, 0x7FFF, 170);
    /* As large as there is room for. */
    int room = r.x1 - r.x0 - 2 * MARGIN, top = r.y0 + 12, foot = r.y1 - (under && *under ? 18 : 6);
    const Font *f = text_lines(&F_NOTE, text, room) * 18 <= foot - top ? &F_NOTE : &F_TEXT;
    int leading = f == &F_NOTE ? 18 : 13, n = text_lines(f, text, room), most = (foot - top) / leading;
    if (n > most) n = most;
    int y = (top + foot - (n - 1) * leading + f->cap) / 2;
    text_wrap(fb, SCREEN, (r.x0 + r.x1) / 2, y, text, f, SHEET_INK, room, leading, most, 1);
    if (under && *under) text_fit(fb, SCREEN, r.x0 + MARGIN, r.y1 - 7, under, &F_SMALL, SHEET_INK_2, room - 8);
}

void note_draw(u16 *fb, const NoteLook *l)
{
    static const Rect SHEET_AT = {26, 27, 214, 135};
    char buf[64], *p;
    int y, m, d, own = l->minute >= 0;
    fill_rect(fb, SCREEN, PAGE_BG);
    civil_from_days(l->day, &y, &m, &d);
    fmt_day(buf, y, m, d, 1);
    if (own) {
        /* It is over the clock: what time it is goes on being said. */
        hour_put(fb, SCREEN, 26, 20, l->minute, &F_MID, INK);
        text_right(fb, SCREEN, 214, 20, buf, &F_TEXT, INK_2);
    } else form_title(fb, buf);
    if (l->n > 1) {
        p = w_num(buf, l->k + 1);
        *w_num(w_str(p, T(" de ", " of ")), l->n) = 0;
        if (own) text_mid(fb, SCREEN, 128, 20, buf, &F_SMALL, INK_2);
        else text_right(fb, SCREEN, 231, 15, buf, &F_SMALL, INK_2);
    }
    note_about(buf, l->r);
    note_paper(fb, SHEET_AT, or_note(l->text), buf);
    const char *keys = l->sure ? T(GSELECT " borrarla del todo   " GB " no", GSELECT " delete it for good   " GB " no") : own ? T(GA " leída   " GB " luego", GA " done   " GB " later") :
                             T(GSELECT " borrarla   " GB " volver", GSELECT " delete it   " GB " back");
    keys_put(fb, SCREEN, 120 - keys_wide(keys, &F_TINY) / 2, 153, keys, &F_TINY, INK_2, INK_2);
}

void note_draw_rung(u16 *fb, const Reminder *r, const char *text, int early)
{
    static const Rect SHEET_AT = {84, 14, 230, 110};
    char buf[48], *p = buf;
    if (early >= 1440) {
        if (early < 2880) p = w_str(p, T("mañana", "tomorrow"));
        else p = w_str(w_num(w_str(p, T("dentro de ", "in ")), early / 1440), T(" días", " days"));
    } else if (early >= 60) p = w_str(w_num(w_str(p, T("dentro de ", "in ")), early / 60), " h");
    else if (early) p = w_str(w_num(w_str(p, T("dentro de ", "in ")), early), " min");
    else if (r->repeat) p = w_str(p, REPEAT_NAME[lang][r->repeat]);
    *p = 0;
    note_paper(fb, SHEET_AT, or_note(text), buf);
    hour_mid(fb, SCREEN, NOTE_BELL_X, 92, r->minute, &F_MID, INK);
}
