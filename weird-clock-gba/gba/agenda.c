/* agenda.c — the alarms and the calendar, their days and editors, and what
 * rings (app.h). The cards themselves are src/'s: buttons in, a picture
 * out; this is when, and what comes of it. */
#include "app.h"
#include "sound.h"
#include "sprites.h"
#include "../src/alarmui.h"
#include "../src/calendar.h"
#include "../src/form.h"
#include "../src/remindui.h"
#include "../src/setclock.h"
#include "../src/shape.h"

static const Rect ALL = {0, 0, SCR_W, SCR_H};

static int stale;                    /* the list or form on the screen is */
static u32 minute_shown;             /* and what it says of the time, as of when */

void form_marks(void)
{
    Rect r;
    while (form_changed(&r)) mark(r);
}

/* The next whole hour: where a new one starts. */
static int next_hour(void) { return (int)((now_secs % 86400u / 3600 + 1) % 24) * 60; }

/* ---- what rings next --------------------------------------------------------------- */

static u32 next_at = NEVER;
static int next_idx = -1;
static u32 rem_at = NEVER;
static int rem_idx = -1;
u32 snooze_at = NEVER;
static int snooze_idx = -1, snooze_count, snooze_minute;

void recompute_next(void)
{
    int changed = 0;
    for (int i = 0; i < MAX_ALARMS; i++)
        if (alarms.a[i].used) changed |= alarm_since_when(&alarms.a[i], now_secs);
    changed |= rems_purge(&reminders, now_secs);
    if (changed) save_now();
    next_idx = alarms_next(&alarms, now_secs, &next_at);
    rem_idx = rems_next_ring(&reminders, now_secs, &rem_at);
}

u32 next_ring(void)
{
    u32 at = next_idx >= 0 ? next_at : NEVER;
    return snooze_at < at ? snooze_at : at;
}

static const char *name_of(int idx, int rem)
{
    const char *name = rem ? reminders.r[idx].label : alarms.a[idx].label;
    return name[0] ? name : rem ? "Recordatorio" : "Alarma";
}

u32 ring_next(const char **what)
{
    u32 at = next_ring(), watch = watches_due();
    if (at != NEVER) *what = name_of(at == snooze_at ? snooze_idx : next_idx, 0);
    if (rem_idx >= 0 && rem_at < at) { at = rem_at; *what = name_of(rem_idx, 1); }
    if (watch < at) { at = watch; *what = "Cuenta atrás"; }
    return at;
}

void snooze_forget(void) { snooze_at = NEVER; }
void snooze_shift(int by) { if (snooze_at != NEVER) snooze_at += (u32)by; }
static void snooze_drop(int alarm) { if (snooze_idx == alarm) snooze_at = NEVER; }

/* ---- ringing ------------------------------------------------------------------------- */

#define RING_MS (3 * 60000)
static struct {
    int idx, rem;                    /* which, and of which list: a reminder */
    int minute, snoozes;
    int before;                      /* the card it came over */
    int waiting;                     /* frames left to see if the other shoulder comes */
} ring;

/* Whether it can be put off once more. */
static int can_snooze(void)
{
    const Alarm *a = &alarms.a[ring.idx];
    return !ring.rem && a->snooze && (!a->snooze_limit || ring.snoozes < a->snooze_limit);
}

static void begin(int idx, int rem, int minute, int snoozes)
{
    ring.before = scr.mode;
    ring.idx = idx;
    ring.rem = rem;
    ring.minute = minute;
    ring.snoozes = snoozes;
    ring.waiting = 0;
    alarm_start(rem ? SOUND_BELLS : alarms.a[idx].sound, in.now, RING_MS);
    dock_none();
    go(MODE_RING, DISSOLVE);
    in.hit = in.released = 0;
}

/* Looked at when the second changes. An alarm more than a minute late (the
 * time was set past it) does not ring: the next one is found. */
void ring_tick(void)
{
    static u32 last;
    if (now_secs == last) return;
    last = now_secs;
    if (scr.mode == MODE_RING) return;
    if (snooze_at != NEVER && now_secs >= snooze_at) {
        u32 late = now_secs - snooze_at;
        snooze_at = NEVER;
        if (late < 60 && alarms.a[snooze_idx].used) begin(snooze_idx, 0, snooze_minute, snooze_count);
    } else if (next_idx >= 0 && now_secs >= next_at) {
        int idx = next_idx, minute = (int)(next_at % 86400u / 60), due = now_secs - next_at < 60;
        if (due) { alarm_rang(&alarms.a[idx], now_secs); save_now(); }
        recompute_next();
        if (due) begin(idx, 0, minute, 0);
    } else if (rem_idx >= 0 && now_secs >= rem_at) {
        /* A reminder may be as late as an alarm takes to ring out, so that
         * one at the same minute as an alarm still rings. */
        int idx = rem_idx, due = now_secs - rem_at < 60 + RING_MS / 1000;
        recompute_next();
        if (due) begin(idx, 1, reminders.r[idx].minute, 0);
    }
}

static void ring_draw(void)
{
    Rect corner = {0, 0, BELL_SIZE, BELL_SIZE};
    fill_rect(plain, corner, PAGE_BG);
    bell_put(plain, BELL_SIZE / 2, BELL_SIZE / 2);
    bell_take(plain, PAGE_BG);
    const Alarm *a = &alarms.a[ring.rem ? 0 : ring.idx];
    alarmui_draw_ring(back, name_of(ring.idx, ring.rem), ring.minute, ring.snoozes, a->snooze, can_snooze(), 0);
    bell_swing(120, 28);
    glow_begin();
}

static void ring_update(void) {}

/* L or R puts it off, L and R together stop it. A shoulder alone waits nine
 * frames (150 ms) for the other, or someone half asleep pressing both a
 * moment apart would put it off instead of stopping it. */
static void ring_keys(void)
{
    int sounding = alarm_update(in.now), can = can_snooze(), stop = 0, put_off = 0;
    if ((in.held & (K_L | K_R)) == (K_L | K_R)) stop = 1;
    else if (in.hit & (K_L | K_R)) { if (can) ring.waiting = 9; else stop = 1; }
    else if (ring.waiting && (ring.waiting -= in.frames) <= 0) put_off = 1;
    if (!sounding) stop = 1;                         /* it has rung itself out */
    if (!stop && !put_off) return;
    alarm_stop();
    glow_end();
    bell_none();
    if (put_off && !stop) {
        snooze_at = now_secs + (u32)alarms.a[ring.idx].snooze * 60;
        snooze_idx = ring.idx;
        snooze_count = ring.snoozes + 1;
        snooze_minute = ring.minute;
    } else if (!ring.rem) snooze_drop(ring.idx);
    /* Rung over the dark and stopped by somebody: they are awake too. */
    if (ring.before == MODE_ASLEEP && stop && sounding) sleep_rung();
    else go(ring.before, DISSOLVE);
}

const Card RING_CARD = {ring_draw, ring_update, ring_keys, 0, PAGE_BG};

/* ---- the alarms' list ------------------------------------------------------------------- */

static AlarmList list;
static AlarmEdit ed;
static int new_slot;                 /* where a new one goes */
static int knob;                     /* where the switch's was drawn */

static void alarms_say(void)
{
    stale = 0;
    minute_shown = now_secs / 60;
    knob = list.knob;
    alarmui_draw_list(back, &alarms, &list, now_secs);
}

static void alarms_draw(void)
{
    form_forget();
    alarms_say();
}

static void alarms_update(void)
{
    if (stale || now_secs / 60 != minute_shown) {
        alarms_say();
        form_marks();
    } else if (list.knob != knob) {
        knob = list.knob;
        alarmui_draw_switch(back, &alarms, &list);
        mark(alarmui_switch_rect(&list, &alarms));
    }
}

static void alarms_keys(void)
{
    if (in.hit & (K_LEFT | K_B)) { go_card(1, 0, FROM_LEFT); return; }
    int slot = -1;
    switch (list_step(&list, &alarms, in.held, in.hit, now_secs, &slot)) {
    case LIST_CHANGED:
        save_now();
        recompute_next();
        stale = 1;
        break;
    case LIST_MOVED:
        stale = 1;
        break;
    case LIST_EDIT:
        edit_open(&ed, &alarms, slot, 0, 0);
        go(MODE_ALARM_EDIT, DISSOLVE);
        break;
    case LIST_NEW:
        new_slot = slot;
        edit_open(&ed, &alarms, -1, alarms_next_id(&alarms), next_hour());
        go(MODE_ALARM_EDIT, DISSOLVE);
        break;
    }
}

const Card ALARMS_CARD = {alarms_draw, alarms_update, alarms_keys, 0, PAGE_BG};

/* ---- the two editors ---------------------------------------------------------------------- */

static int typing;                   /* the keyboard is what is on the screen */

/* What an editor does every frame. The form's dial goes to its minute by
 * itself; the keyboard comes up over the form, and goes down again. */
static void editor_update(int types, int minute, void (*form)(void), void (*whole)(void))
{
    if (types != typing) {
        whole();
        push(ALL, typing ? FROM_BELOW : FROM_ABOVE);
        return;
    }
    if (!typing) form_dial_move(minute);
    if (!stale) return;
    stale = 0;
    form();
    form_marks();
}

/* Any button may have changed something in it. */
static void editor_touched(void)
{
    if (in.hit || in.released || (in.held & (K_UP | K_DOWN | K_LEFT | K_RIGHT))) stale = 1;
}

static int heard;                    /* its sound was asked for, and may be sounding yet */

static void alarm_form(void) { alarmui_draw_edit(back, &ed); }

static void alarm_edit_draw(void)
{
    stale = 0;
    typing = ed.typing;
    form_forget();
    if (!typing) form_dial_draw(edit_minute(&ed));
    alarm_form();
}

static void alarm_edit_update(void) { editor_update(ed.typing, edit_minute(&ed), alarm_form, alarm_edit_draw); }

static void alarm_edit_keys(void)
{
    int res = edit_step(&ed, in.held, in.hit, in.released), hearing = ed.field == F_SOUND;
    if (res == AE_HEAR) alarm_example(ed.w.sound);
    else if (in.hit && heard) sound_hush();
    heard = hearing && (res == AE_HEAR || (heard && !in.hit));
    if (res == AE_EDITING || res == AE_HEAR) { editor_touched(); return; }
    int at = ed.slot >= 0 ? ed.slot : new_slot;
    if (res == AE_SAVE) {
        /* Kept, and on: whoever edits an alarm means it to ring. */
        Alarm w = ed.w;
        w.used = 1;
        alarm_switch(&w, 1, now_secs);
        alarms.a[at] = w;
        snooze_drop(at);
        int order[MAX_ALARMS], n = alarms_sorted(&alarms, order);
        for (int k = 0; k < n; k++) if (order[k] == at) list.sel = k;
    } else if (res == AE_DELETE) {
        alarms.a[at].used = 0;
        snooze_drop(at);
    }
    if (res != AE_CANCEL) { save_now(); recompute_next(); }
    go(MODE_ALARMS, DISSOLVE);
}

const Card ALARM_EDIT_CARD = {alarm_edit_draw, alarm_edit_update, alarm_edit_keys, 0, PAGE_BG};

static DayList dl;
static RemEdit re;

static void rem_form(void) { rem_edit_draw(back, &re); }

static void rem_draw(void)
{
    stale = 0;
    typing = re.typing;
    form_forget();
    if (!typing) form_dial_draw(re.w.minute);
    rem_form();
}

static void rem_update(void) { editor_update(re.typing, re.w.minute, rem_form, rem_draw); }

static void rem_keys(void)
{
    int res = rem_edit_step(&re, in.held, in.hit, in.released);
    if (res == AE_EDITING) { editor_touched(); return; }
    int at = re.slot >= 0 ? re.slot : new_slot;
    if (res == AE_SAVE) {
        Reminder w = re.w;
        w.used = 1;
        reminders.r[at] = w;
        /* Back to its day, on it. */
        day_open(&dl, w.year, w.month, w.day);
        int idx[DAY_MAX], n = rems_on_day(&reminders, w.year, w.month, w.day, idx, DAY_MAX);
        for (int k = 0; k < n; k++) if (idx[k] == at) dl.sel = k;
        if (dl.sel >= FORM_ROWS) dl.top = dl.sel - FORM_ROWS + 1;
    } else if (res == AE_DELETE) reminders.r[at].used = 0;
    if (res != AE_CANCEL) { save_now(); recompute_next(); }
    go(MODE_DAY, DISSOLVE);
}

const Card REM_EDIT_CARD = {rem_draw, rem_update, rem_keys, 0, PAGE_BG};

/* ---- the calendar -------------------------------------------------------------------------- */

static Month page;
static int cal_day;                  /* the day the cross is on, or would be */
static int cal_cross, cross_shown;   /* it is on the days, not on the months */
static int day_shown;
static unsigned cal_dir;
static int cal_held;
#define WAIT_RELEASE 0x8000u         /* the arrow that came here is not the calendar's */

int calendar_on_days(void) { return cal_cross; }

static void page_to(int y, int m)
{
    DateTime t;
    civil_from_secs(now_secs, &t);
    page.year = y;
    page.month = m;
    page.today = t.year == y && t.month == m ? t.day : 0;
    rems_month(&reminders, y, m, &page.morning, &page.evening);
}

void calendar_today(void)
{
    DateTime t;
    civil_from_secs(now_secs, &t);
    page_to(t.year, t.month);
    cal_day = t.day;
    cal_cross = 0;
    cal_dir = WAIT_RELEASE;
}

static void put_cross(void)
{
    if (cross_shown && (!cal_cross || day_shown != cal_day)) {
        cal_draw_day(back, &page, day_shown, 0);
        mark(cal_cell(page.year, page.month, day_shown));
    }
    if (cal_cross && (!cross_shown || day_shown != cal_day)) {
        cal_draw_day(back, &page, cal_day, 1);
        mark(cal_cell(page.year, page.month, cal_day));
    }
    cross_shown = cal_cross;
    day_shown = cal_day;
}

static void calendar_draw(void)
{
    page_to(page.year, page.month);
    minute_shown = now_secs / 86400;
    cross_shown = 0;
    cal_draw(back, &page);
    put_cross();
}

/* Another month: its weeks push the last one's out from that side; or are
 * just there, when they are being run through. */
static void turn_page(int y, int m, int from)
{
    if (y < CIVIL_MIN_YEAR || y > CIVIL_MAX_YEAR) return;
    page_to(y, m);
    cross_shown = 0;
    cal_draw_title(back, &page);
    cal_draw_weeks(back, &page);
    if (cal_cross) { cal_draw_day(back, &page, cal_day, 1); cross_shown = 1; day_shown = cal_day; }
    mark(cal_title_rect());
    if (from == CUT) mark(cal_weeks_rect());
    else push(cal_weeks_rect(), from);
}

static void calendar_update(void)
{
    if (now_secs / 86400 != minute_shown) { go(MODE_CALENDAR, CUT); return; }
    put_cross();
}

/* Two ways of holding it. Over the months, as it opens: up and down a month,
 * right back to the clock (and B), A down onto the days. On the days: the
 * cross a day or a week, A opens the day, B back up to the months. L and R a
 * month and START today, both. */
static void calendar_keys(void)
{
    if (in.hit & K_B) {
        if (!cal_cross) { go_card(1, 0, FROM_RIGHT); return; }
        cal_cross = 0;
        help_arrived();
        return;
    }
    if (in.hit & K_A) {
        if (cal_cross) {
            day_open(&dl, page.year, page.month, cal_day);
            go(MODE_DAY, DISSOLVE);
        } else {
            cal_cross = 1;
            cal_dir = WAIT_RELEASE;
            help_arrived();
        }
        return;
    }
    if (!cal_cross && (in.hit & K_RIGHT)) { go_card(1, 0, FROM_RIGHT); return; }
    DateTime t;
    civil_from_secs(now_secs, &t);
    int y = page.year, m = page.month, d = cal_day, from = CUT;
    unsigned dir = in.held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (!cal_cross) dir &= K_UP | K_DOWN;
    if (cal_dir == WAIT_RELEASE) { if (!dir) cal_dir = 0; dir = 0; }
    else if (dir != cal_dir) { cal_dir = dir; cal_held = 0; }
    else if (dir) cal_held++;
    if (dir && key_repeat(cal_held)) {
        if (cal_cross) {
            int step = dir == K_LEFT ? -1 : dir == K_RIGHT ? 1 : dir == K_UP ? -7 : dir == K_DOWN ? 7 : 0;
            civil_from_days(civil_days(y, m, d) + step, &y, &m, &d);
            from = step < 0 ? FROM_ABOVE : FROM_BELOW;
        } else {
            int by = dir == K_DOWN ? 1 : -1;
            m += by;
            from = cal_held ? CUT : by > 0 ? FROM_BELOW : FROM_ABOVE;
        }
    }
    if (in.hit & (K_L | K_R)) {
        m += (in.hit & K_R) ? 1 : -1;
        from = (in.hit & K_R) ? FROM_RIGHT : FROM_LEFT;
    }
    if (m < 1) { m = 12; y--; }
    if (m > 12) { m = 1; y++; }
    /* Over the months the day is today's in this one, or the 1st. */
    if (!cal_cross && (m != page.month || y != page.year)) d = t.year == y && t.month == m ? t.day : 1;
    if (in.hit & K_START) {
        from = t.year * 12 + t.month > y * 12 + m ? FROM_RIGHT : FROM_LEFT;
        y = t.year; m = t.month; d = t.day;
    }
    if (d > civil_days_in_month(y, m)) d = civil_days_in_month(y, m);
    cal_day = d;
    if (y != page.year || m != page.month) turn_page(y, m, from);
}

const Card CALENDAR_CARD = {calendar_draw, calendar_update, calendar_keys, 0, PAGE_BG};

/* ---- a day of it ------------------------------------------------------------------------------ */

static void day_list_draw(void)
{
    stale = 0;
    form_forget();
    day_draw(back, &dl, &reminders);
}

static void day_update(void)
{
    if (!stale) return;
    stale = 0;
    day_draw(back, &dl, &reminders);
    form_marks();
}

static void day_keys(void)
{
    int slot = -1, res = day_step(&dl, &reminders, in.held, in.hit, &slot);
    switch (res) {
    case DAY_BACK:
        page_to(dl.y, dl.m);
        cal_day = dl.d;
        go(MODE_CALENDAR, DISSOLVE);
        break;
    case DAY_EDIT: case DAY_NEW:
        new_slot = slot;
        rem_edit_open(&re, &reminders, res == DAY_EDIT ? slot : -1, rems_next_id(&reminders),
                      dl.y, dl.m, dl.d, next_hour());
        go(MODE_REM_EDIT, DISSOLVE);
        break;
    case DAY_MOVED:
        stale = 1;
        break;
    }
}

const Card DAY_CARD = {day_list_draw, day_update, day_keys, 0, PAGE_BG};
