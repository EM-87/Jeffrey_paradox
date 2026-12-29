/* agenda.c — the alarms and the calendar, their days and editors (app.h).
 * The cards themselves are src/'s: buttons in, a picture out; this is when,
 * and what comes of it. */
#include "app.h"
#include "sound.h"
#include "../src/alarmui.h"
#include "../src/calendar.h"
#include "../src/form.h"
#include "../src/remindui.h"
#include "../src/setclock.h"
#include "../src/shape.h"
#include "../src/skyevents.h"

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
    for (int i = 0; i < MAX_ALARMS; i++) {
        if (alarms.a[i].used) list.in[i] = rings_in(i);
        list.back[i] = snooze_due(i);
    }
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
    } else in.rest = AT_REST;
}

static void alarms_keys(void)
{
    if (in.hit & (K_LEFT | K_B)) { go_card(1, 0, FROM_LEFT); return; }
    int slot = -1;
    for (int i = 0; i < MAX_ALARMS; i++) list.back[i] = snooze_due(i);
    switch (list_step(&list, &alarms, in.held, in.hit, now_secs, &slot)) {
    case LIST_CHANGED:
        for (int i = 0; i < MAX_ALARMS; i++) if (!list.back[i]) snooze_drop(i);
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

const Card ALARMS_CARD = {alarms_draw, alarms_update, alarms_keys, 0, ON_PAPER};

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
    if (!stale) { in.rest = AT_REST; return; }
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
    if (res == AE_SEE) { dawn_try(&ed.w); return; }
    if (res == AE_TRY) { mission_try(&ed.w); return; }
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

const Card ALARM_EDIT_CARD = {alarm_edit_draw, alarm_edit_update, alarm_edit_keys, 0, ON_PAPER};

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

const Card REM_EDIT_CARD = {rem_draw, rem_update, rem_keys, 0, ON_PAPER};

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
    sky_from(&PLACES[sd.place]);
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
    in.rest = AT_REST;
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

const Card CALENDAR_CARD = {calendar_draw, calendar_update, calendar_keys, 0, ON_PAPER};

/* ---- a day of it ------------------------------------------------------------------------------ */

static void day_list_draw(void)
{
    stale = 0;
    form_forget();
    day_draw(back, &dl, &reminders);
}

static void day_update(void)
{
    if (!stale) { in.rest = AT_REST; return; }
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

const Card DAY_CARD = {day_list_draw, day_update, day_keys, 0, ON_PAPER};
