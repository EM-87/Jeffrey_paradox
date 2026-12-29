/* agenda.c — the alarms and the calendar, their days and editors, and a note
 * on its day (app.h). The cards themselves are src/'s: buttons in, a picture
 * out; this is when, and what comes of it. */
#include "app.h"
#include "sound.h"
#include "../src/alarmui.h"
#include "../src/calendar.h"
#include "../src/form.h"
#include "../src/lunation.h"
#include "../src/remindui.h"
#include "../src/settings.h"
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
static AlarmEdit ed EWRAM_BSS;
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
    if (in.hit & (K_LEFT | K_B)) { go_card(face_mode(), FROM_LEFT); return; }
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
 * itself, if it has one (or minute is -1); the keyboard comes up over the
 * form, and goes down again. */
static void editor_update(int types, int minute, void (*form)(void), void (*whole)(void))
{
    if (types != typing) {
        whole();
        push(ALL, typing ? FROM_BELOW : FROM_ABOVE);
        return;
    }
    if (!typing && minute >= 0) form_dial_move(minute);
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
    int res = edit_step(&ed, in.held, in.hit), hearing = ed.f.at == F_SOUND;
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
static RemEdit re EWRAM_BSS;
static int from_day;                 /* it was opened from its day's list; if not, from the month */

static int today(void) { return (int)(now_secs / 86400); }

static void rem_draw(void)
{
    stale = 0;
    typing = re.typing;
    form_forget();
    rem_edit_draw(back, &re);
}

static void rem_form(void) { rem_edit_draw(back, &re); }

static void rem_update(void) { editor_update(re.typing, -1, rem_form, rem_draw); }

/* What a note says is written before the note that says it, where no other's
 * is: whatever happens between the two, every one of them says its own. */
static u8 text_kept(void)
{
    char was[NOTE_BYTES];
    note_text(&re.w, was);
    if (!re.text[0]) return 0;
    if (str_same(was, re.text)) return re.w.text;
    int k = rems_free_text(&reminders);
    note_store(k, re.text);
    return (u8)k;
}

static void rem_keys(void)
{
    int res = rem_edit_step(&re, in.held, in.hit);
    if (res == AE_EDITING) { editor_touched(); return; }
    int at = re.slot >= 0 ? re.slot : new_slot;
    /* Nothing said, and at no time: there is no note. */
    if (res == AE_SAVE && re.slot < 0 && !re.text[0] && !re.w.timed) res = AE_CANCEL;
    if (res == AE_SAVE) {
        Reminder w = re.w;
        w.text = text_kept();
        w.used = 1;
        w.read = 0;
        reminders.r[at] = w;
        /* Back to the day it was opened on, if it is one of its own; or to
         * its day; on it. */
        if (!from_day || !rem_occurs_on(&w, dl.y, dl.m, dl.d)) day_open(&dl, w.year, w.month, w.day, today());
        int idx[DAY_MAX], n = rems_on_day(&reminders, dl.y, dl.m, dl.d, idx, DAY_MAX);
        for (int k = 0; k < n; k++) if (idx[k] == at) dl.sel = k;
        if (dl.sel >= FORM_ROWS) dl.top = dl.sel - FORM_ROWS + 1;
        from_day = 1;
    } else if (res == AE_DELETE) reminders.r[at].used = 0;
    if (res != AE_CANCEL) { save_now(); recompute_next(); }
    go(from_day ? MODE_DAY : MODE_CALENDAR, DISSOLVE);
}

const Card REM_EDIT_CARD = {rem_draw, rem_update, rem_keys, 0, ON_PAPER};

/* A new one, for a day: if it is not gone by, and there is room. */
static int note_new(int day)
{
    int slot = 0, y, m, d;
    while (slot < MAX_REMINDERS && reminders.r[slot].used) slot++;
    if (slot == MAX_REMINDERS || day < today()) return 0;
    new_slot = slot;
    civil_from_days(day, &y, &m, &d);
    rem_edit_open(&re, &reminders, -1, rems_next_id(&reminders), y, m, d, today(), next_hour());
    go(MODE_REM_EDIT, DISSOLVE);
    return 1;
}

/* ---- the calendar --------------------------------------------------------------------------
 * Each face's own (calendar.h). A page of it is so many days from one on: a
 * month; or, the Moon's, a moon (lunation.h), and then `cache` is where the one
 * in the middle is drawn. */

static Month month EWRAM_BSS;
static Lunation moon EWRAM_BSS;
static MoonDay told EWRAM_BSS;       /* the day of it that is told about */
static int page_first, page_days;
static int chosen;                   /* the day the cross is on, or would be */
static int cal_cross, cross_shown;   /* it is on the days, not on the pages */
static int day_shown;
static unsigned cal_dir;
static int cal_held, cal_wait;       /* for so many frames; and those until it does it again */
#define WAIT_RELEASE 0x8000u         /* the arrow that came here is not the calendar's */
static int unswept, sweep_back;      /* moons that are not yet in the wreath; and it is filled from its end */
static int rough;                    /* the one in the middle is drawn in haste, and is to be seen to */
#define SWEEP 4                      /* how many are in a pass */

int calendar_lunar(void) { return face_mode() == MODE_MOON; }
int calendar_on(void) { return calendar_lunar() ? ON_SKY : face_mode() == MODE_DIGITAL ? ON_DIGITS : ON_PAPER; }
u16 calendar_card(void) { return calendar_lunar() ? card_page() : cal_card(month.kind); }
int calendar_on_days(void) { return cal_cross; }
static int on_page(int day) { return day >= page_first && day < page_first + page_days; }
int calendar_of_today(void) { return on_page(today()); }
/* Those there can be notes on. */
static int known(int day) { return day >= 0 && day <= civil_days(CIVIL_MAX_YEAR, 12, 31); }

/* The page a day is on. */
static void page_to(int day)
{
    const Place *home = &PLACES[sd.place];
    if (calendar_lunar()) {
        lunation_of(day, home, &moon);
        moon.today = today();
        page_first = lunation_first(&moon);
        page_days = lunation_days(&moon);
        rems_days(&reminders, page_first, page_days, &moon.morning, &moon.evening, &moon.whole);
        return;
    }
    int d;
    civil_from_days(day, &month.year, &month.month, &d);
    month.kind = face_mode() == MODE_DIGITAL ? CAL_PLAIN : face_mode() == MODE_SUNDIAL ? CAL_LATIN : CAL_SKY;
    month.south = home->lat < 0;
    page_first = day - d + 1;
    page_days = civil_days_in_month(month.year, month.month);
    int gone = today() - page_first;
    month.past = gone < 0 ? 0 : gone < page_days ? gone : page_days;
    month.today = calendar_of_today() ? gone + 1 : 0;
    rems_days(&reminders, page_first, page_days, &month.morning, &month.evening, &month.whole);
}

/* The day of a page when nobody has chosen one: today, if it is of it; or the
 * first; or when that moon is full. */
static int page_day(void)
{
    int day = calendar_of_today() ? today() : calendar_lunar() ? moon.on[FULL_MOON] : page_first;
    return day < 0 ? 0 : known(day) ? day : page_first;
}

void calendar_today(void)
{
    page_to(today());
    chosen = today();
    cal_cross = 0;
    cal_dir = WAIT_RELEASE;
}

/* The next so many moons in the wreath. */
static void sweep(int n)
{
    for (; n && unswept; n--, unswept--) mark(lunation_draw_moon(back, &moon, sweep_back ? unswept - 1 : page_days - unswept, &told));
}

static void look_at_moon(MoonDay *d)
{
    lunation_day(&moon, &PLACES[sd.place], chosen, utc_now(), d);
    d->cross = cal_cross;
}

static void put_cross(void)
{
    if (cross_shown == cal_cross && (!cal_cross || day_shown == chosen)) return;
    if (calendar_lunar()) {
        MoonDay to;
        Rect dirty[LUNATION_PARTS];
        sweep(unswept);
        look_at_moon(&to);
        if (to.day != told.day) { lunation_draw_hub(back, cache, &to, 0); rough = 1; }
        for (int n = lunation_move(back, &moon, &told, &to, dirty); n; n--) mark(dirty[n - 1]);
        told = to;
    } else {
        int d = chosen - page_first + 1, was = day_shown - page_first + 1;
        if (cross_shown) { cal_draw_day(back, &month, was, 0); mark(cal_cell(month.year, month.month, was)); }
        if (cal_cross) { cal_draw_day(back, &month, d, 1); mark(cal_cell(month.year, month.month, d)); }
        /* What they called it. */
        if (month.kind == CAL_LATIN) { cal_draw_title(back, &month, cal_cross ? d : 0); mark(cal_title_rect()); }
    }
    cross_shown = cal_cross;
    day_shown = chosen;
}

/* A moon's page, but for its wreath, which is on its way. */
static void moon_page(int from)
{
    look_at_moon(&told);
    lunation_draw_page(back, &moon, &told);
    lunation_draw_hub(back, cache, &told, 0);
    rough = 1;
    unswept = page_days;
    sweep_back = from == FROM_ABOVE || from == FROM_LEFT;
    cross_shown = cal_cross;
    day_shown = chosen;
}

static void calendar_draw(void)
{
    sky_from(&PLACES[sd.place]);
    page_to(chosen);
    minute_shown = now_secs / 86400;
    unswept = rough = 0;
    cross_shown = 0;
    if (calendar_lunar()) { moon_page(CUT); return; }
    cal_draw(back, &month);
    put_cross();
}

/* Another page. A month's weeks push the last one's out from that side, or are
 * just there, when the pages are being run through; and a moon's wreath is
 * filled again, once they are not. */
static void turn_page(int from)
{
    if (calendar_lunar()) {
        moon_page(from);
        mark_all();
        return;
    }
    int d = cal_cross ? chosen - page_first + 1 : 0;
    cal_draw_title(back, &month, d);
    cal_draw_weeks(back, &month);
    if (d) cal_draw_day(back, &month, d, 1);
    cross_shown = cal_cross;
    day_shown = chosen;
    mark(cal_title_rect());
    if (from == CUT) mark(cal_weeks_rect());
    else push(cal_weeks_rect(), from);
}

/* An arrow has just been pressed, or is held and does it again: after a while,
 * and then every so often. By the frame, for a page may take some. */
static int again(void)
{
    if (!cal_held) { cal_held = 1; cal_wait = 24; return 1; }
    cal_held += in.frames;
    cal_wait -= in.frames;
    if (cal_wait > 0) return 0;
    cal_wait = cal_held < 84 ? 6 : 3;
    return 1;
}
static int running(void) { return cal_dir && cal_dir != WAIT_RELEASE && cal_held > 24; }

static void calendar_update(void)
{
    if (now_secs / 86400 != minute_shown) { go(MODE_CALENDAR, CUT); return; }
    put_cross();
    if (running()) return;
    if (unswept) { sweep(SWEEP); return; }
    if (rough) { rough = 0; mark(lunation_draw_hub(back, cache, &told, 1)); return; }
    in.rest = AT_REST;
}

/* Two ways of holding it. Over the pages, as it opens: up and down one, right
 * back to the clock (and B), A down onto the days. On the days: the cross a
 * day or a week, A opens the day, B back up to the pages. Both: L and R a
 * page, SELECT today, and START a note for the day. */
static void calendar_keys(void)
{
    if (in.hit & K_B) {
        if (!cal_cross) { go_card(face_mode(), FROM_RIGHT); return; }
        cal_cross = 0;
        help_arrived();
        return;
    }
    if (in.hit & K_A) {
        if (cal_cross) {
            int y, m, d;
            civil_from_days(chosen, &y, &m, &d);
            day_open(&dl, y, m, d, today());
            go(MODE_DAY, DISSOLVE);
        } else {
            cal_cross = 1;
            cal_dir = WAIT_RELEASE;
            help_arrived();
        }
        return;
    }
    if (in.hit & K_START) {
        from_day = 0;
        if (!note_new(chosen)) help_wanted();
        return;
    }
    if (!cal_cross && (in.hit & K_RIGHT)) { go_card(face_mode(), FROM_RIGHT); return; }
    int day = chosen, by = 0, from = CUT, was = page_first;
    unsigned dir = in.held & (K_UP | K_DOWN | K_LEFT | K_RIGHT);
    if (!cal_cross) dir &= K_UP | K_DOWN;
    if (cal_dir == WAIT_RELEASE) { if (!dir) cal_dir = 0; dir = 0; }
    else if (dir != cal_dir) { cal_dir = dir; cal_held = 0; }
    if (dir && again()) {
        if (cal_cross) {
            int step = dir == K_LEFT ? -1 : dir == K_RIGHT ? 1 : dir == K_UP ? -7 : dir == K_DOWN ? 7 : 0;
            day += step;
            from = step < 0 ? FROM_ABOVE : FROM_BELOW;
        } else {
            by = dir == K_DOWN ? 1 : -1;
            from = running() ? CUT : by > 0 ? FROM_BELOW : FROM_ABOVE;
        }
    }
    if (in.hit & (K_L | K_R)) {
        by = (in.hit & K_R) ? 1 : -1;
        from = by > 0 ? FROM_RIGHT : FROM_LEFT;
    }
    if (in.hit & K_SELECT) {
        day = today();
        by = 0;
        from = day > chosen ? FROM_RIGHT : FROM_LEFT;
    }
    if (by) {
        /* On the days, as far into that one as into this. */
        int to = by > 0 ? page_first + page_days : page_first - 1, into = chosen - page_first;
        if (!known(to)) return;
        page_to(to);
        day = page_first + (into < page_days ? into : page_days - 1);
        if (!cal_cross || !known(day)) day = page_day();
    }
    if (!known(day)) return;
    if (!on_page(day)) page_to(day);
    chosen = day;
    if (page_first != was) { turn_page(from); help_changed(); }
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

static void note_read(int slot);

static void day_keys(void)
{
    int slot = -1, res = day_step(&dl, &reminders, in.held, in.hit, &slot);
    switch (res) {
    case DAY_BACK:
        chosen = civil_days(dl.y, dl.m, dl.d);
        go(MODE_CALENDAR, DISSOLVE);
        break;
    case DAY_NEW:
        from_day = 1;
        note_new(civil_days(dl.y, dl.m, dl.d));
        break;
    case DAY_EDIT:
        from_day = 1;
        rem_edit_open(&re, &reminders, slot, 0, 0, 0, 0, today(), next_hour());
        go(MODE_REM_EDIT, DISSOLVE);
        break;
    case DAY_READ:
        note_read(slot);
        break;
    case DAY_MOVED:
        stale = 1;
        break;
    }
}

const Card DAY_CARD = {day_list_draw, day_update, day_keys, 0, ON_PAPER};

/* ---- a note on its paper ------------------------------------------------------------------------
 *
 * There is nobody to send anybody a message here: the clock itself says what
 * there is for a day. Its notes come up over the face, one after another,
 * the first time that day that there is somebody to see them: when it is
 * switched on or wakes, when a button is pressed after a while with nobody,
 * or, on a clock that nobody ever touches, when the night is over. One with
 * an hour that is not to ring comes up again when it is time.
 *
 * A puts it away, for that day; B leaves it for an hour, or for the next
 * time there is somebody. */

static struct {
    int slot;
    int back;                        /* the card it came over */
    int reading;                     /* one of a day gone by, from its list */
    int sure;                        /* and whether it is to be deleted has been asked */
    int k, n;
} note;
static int notes_wanted;             /* they are to be shown, once there is a face to do it over */
static ms_t notes_later;             /* but not before */
#define AN_HOUR_MS 3600000

static void note_draw_card(void)
{
    char text[NOTE_BYTES];
    const Reminder *r = &reminders.r[note.slot];
    minute_shown = now_secs / 60;
    note_text(r, text);
    NoteLook look = {r, text, note.reading ? civil_days(dl.y, dl.m, dl.d) : today(),
                     note.reading ? -1 : (int)(now_secs % 86400 / 60), note.k, note.n, note.sure};
    note_draw(back, &look);
}

static void note_again(void)
{
    note_draw_card();
    mark_all();
}

static void note_update(void)
{
    if (!note.reading && now_secs / 60 != minute_shown) note_again();
    else in.rest = AT_REST;
}

/* The first of today's that has not been put away, on the screen; whether
 * there is any. */
static int note_next(int how)
{
    int y, m, d, idx[DAY_MAX];
    civil_from_days(today(), &y, &m, &d);
    int slot = rems_unread(&reminders, y, m, d), n = rems_on_day(&reminders, y, m, d, idx, DAY_MAX);
    if (slot < 0) return 0;
    note.slot = slot;
    note.reading = note.sure = 0;
    note.n = n;
    for (int k = 0; k < n; k++) if (idx[k] == slot) note.k = k;
    go(MODE_NOTE, how);
    return 1;
}

static void note_read(int slot)
{
    note.slot = slot;
    note.reading = 1;
    note.sure = 0;
    note.n = 1;
    note.back = MODE_DAY;
    go(MODE_NOTE, DISSOLVE);
}

static void note_keys(void)
{
    Reminder *r = &reminders.r[note.slot];
    if (note.reading) {
        if (in.hit & K_SELECT) {
            if (!note.sure) { note.sure = 1; note_again(); return; }
            r->used = 0;
            save_now();
            recompute_next();
        } else if (note.sure && in.hit) { note.sure = 0; note_again(); return; }
        else if (!(in.hit & (K_A | K_B))) return;
        go(MODE_DAY, DISSOLVE);
        return;
    }
    if (in.hit & K_A) {
        int y, m, d;
        civil_from_days(today(), &y, &m, &d);
        rem_put_away(r, y, m, d);
        save_now();
        if (note_next(FROM_RIGHT)) return;
    } else if (in.hit & K_B) notes_later = in.now + AN_HOUR_MS;
    else return;
    go(note.back, FROM_ABOVE);
}

const Card NOTE_CARD = {note_draw_card, note_update, note_keys, 0, ON_PAPER};

void notes_look(void)
{
    notes_wanted = 1;
    notes_later = 0;
}

void notes_tick(void)
{
    static u32 minute;
    static int alone, night;
    if (in.hit && alone) notes_wanted = 1;
    alone = left_alone();
    if (now_secs / 60 != minute) {
        int y, m, d, now = (int)(now_secs % 86400 / 60), dark = settings_night(&sd, now_secs);
        minute = now_secs / 60;
        civil_from_days(today(), &y, &m, &d);
        for (int i = 0; i < MAX_REMINDERS; i++) {
            Reminder *r = &reminders.r[i];
            if (!r->used || !r->timed || r->rings || r->minute != now || !rem_occurs_on(r, y, m, d)) continue;
            r->read = 0;
            notes_look();
        }
        if (night && !dark) notes_wanted = 1;
        night = dark;
        if (notes_later && in.now >= notes_later) notes_look();
    }
    if (!notes_wanted || !IS_FACE(scr.mode) || starting() || travelling() || party_near()) return;
    notes_wanted = 0;
    if (in.now < notes_later) return;
    note.back = scr.mode;
    if (note_next(FROM_BELOW)) in.hit = in.released = 0;
}
