/* ringing.c — what rings (app.h): which of all there is comes next; the day
 * that breaks on the screen before an alarm that asks for it (src/dawn.h);
 * the card while it rings; and the sum that stops it, if it has to be got
 * right (src/mission.h). */
#include "app.h"
#include "frame.h"
#include "sound.h"
#include "sprites.h"
#include "../src/alarmui.h"
#include "../src/beside.h"
#include "../src/dawn.h"
#include "../src/form.h"
#include "../src/mission.h"
#include "../src/nextring.h"
#include "../src/remindui.h"
#include "../src/shape.h"

#define A_MINUTE 60

/* ---- what is next ------------------------------------------------------------------- */

static NextRing next = {.alarm = -1, .rem = -1, .alarm_at = NEVER, .rem_at = NEVER};

/* Those that come back without having been set to: put off by somebody, so
 * many times; or by nobody, and rung out so many times with their sum undone
 * (Nag.kt). When, or 0; and the minute it was for. */
static struct { u32 at; u16 minute; u8 count, rounds; } again[MAX_ALARMS];

/* Which of them is first, or -1. */
static int first_back(void)
{
    int f = -1;
    for (int i = 0; i < MAX_ALARMS; i++)
        if (again[i].at && (f < 0 || again[i].at < again[f].at)) f = i;
    return f;
}

void recompute_next(void) { if (next_find(&next, &alarms, &reminders, now_secs)) save_now(); }

void rings_anew(void)
{
    next_forget(&next);
    recompute_next();
}

void rings_jumped(int by)
{
    if (next_jumped(&next, &alarms, &reminders, now_secs, &PLACES[sd.place], sd.rtc_zone, by)) save_now();
}

u32 rings_in(int alarm)
{
    const Alarm *a = &alarms.a[alarm];
    return sd.rtc_zone == ZONE_UNKNOWN ? next_of(&next, a, now_secs) - now_secs : next_in(&next, a, now_secs, &PLACES[sd.place], sd.rtc_zone);
}

u32 next_ring(void)
{
    int back = first_back();
    return back >= 0 && again[back].at < next.alarm_at ? again[back].at : next.alarm_at;
}

/* A note's name is what it says, brought from where it is kept. */
static const char *name_of(int idx, int rem)
{
    static char text[NOTE_BYTES];
    if (rem) note_text(&reminders.r[idx], text);
    const char *name = rem ? text : alarms.a[idx].label;
    return name[0] ? name : rem ? T("Nota", "Note") : T("Alarma", "Alarm");
}

u32 ring_next(const char **what, int *kind)
{
    u32 at = next_ring(), watch = watches_due();
    *kind = at != NEVER ? RINGS_ALARM : RINGS_NOTHING;
    if (at != NEVER) *what = name_of(at < next.alarm_at ? first_back() : next.alarm, 0);
    if (next.rem_at < at) { at = next.rem_at; *kind = RINGS_NOTE; *what = name_of(next.rem, 1); }
    if (watch < at) { at = watch; *kind = RINGS_TIMER; *what = T("Cuenta atrás", "Countdown"); }
    return at;
}

u32 ring_wait(u32 at) { return at == next.alarm_at && at != NEVER ? rings_in(next.alarm) : at - now_secs; }

u32 snooze_due(int alarm) { return again[alarm].at; }
void snooze_drop(int alarm) { again[alarm].at = 0; }
void snooze_forget(void) { for (int i = 0; i < MAX_ALARMS; i++) snooze_drop(i); }
void snooze_shift(int by) { for (int i = 0; i < MAX_ALARMS; i++) if (again[i].at) again[i].at += (u32)by; }

static void come_back(int idx, int minutes, int count, int rounds, int minute)
{
    again[idx].at = now_secs + (u32)minutes * A_MINUTE;
    again[idx].minute = (u16)minute;
    again[idx].count = (u8)count;
    again[idx].rounds = (u8)rounds;
}

/* ---- the day before it --------------------------------------------------------------- */

static struct {
    int before;                      /* the card it came over */
    u32 at;                          /* when it is over, and that rings */
    ms_t of;                         /* how long it takes */
    int light, minute;               /* what is on the screen */
    int alarm_minute;
    const char *label;
    int tried;                       /* only to be seen: then, since when, */
    ms_t began;
    int minutes;                     /* and as if it were so many minutes */
} dawn;
static u32 sent_away = NEVER;        /* the ring whose day a button did not want */

/* When the next alarm's begins, or NEVER. */
static u32 dawn_due(void)
{
    int minutes = next.alarm < 0 || next.alarm_at == sent_away ? 0 : dawn_minutes(alarms.a[next.alarm].dawn);
    return minutes ? next.alarm_at - (u32)minutes * A_MINUTE : NEVER;
}

u32 ring_wake(const char **what)
{
    int kind;
    u32 at = ring_next(what, &kind), day = dawn_due();
    return day < at ? day : at;
}

static void dawn_now(int *light, int *minute)
{
    ms_t gone;
    if (dawn.tried) {
        gone = in.now - dawn.began;
        int m = (int)((gone < dawn.of ? gone : dawn.of) * dawn.minutes / dawn.of);
        *minute = (dawn.alarm_minute - dawn.minutes + m + 1440) % 1440;
    } else {
        gone = dawn.of - (ms_t)(int)(dawn.at - now_secs) * 1000 + (in.frac * 1000 >> 16);
        *minute = (int)(now_secs % 86400u / 60);
    }
    *light = dawn_light(gone, dawn.of);
}

static void dawn_put(void) { alarmui_draw_dawn(back, dawn.light, dawn.minute, dawn.label, dawn.alarm_minute); }

static void dawn_draw(void)
{
    dawn_now(&dawn.light, &dawn.minute);
    dawn_put();
}

static void dawn_begin(void)
{
    dawn.before = scr.mode;
    dawn.at = next.alarm_at;
    dawn.of = (ms_t)(next.alarm_at - dawn_due()) * 1000;
    dawn.label = name_of(next.alarm, 0);
    dawn.alarm_minute = (int)(next.alarm_at % 86400u / 60);
    dawn.tried = 0;
    go(MODE_DAWN, DISSOLVE);
    in.hit = in.released = 0;
}

/* An editor's, in a few seconds. */
void dawn_try(const Alarm *a)
{
    dawn.before = scr.mode;
    dawn.label = a->label[0] ? a->label : T("Alarma", "Alarm");
    dawn.alarm_minute = a->times[0];
    dawn.tried = 1;
    dawn.minutes = dawn_minutes(a->dawn);
    dawn.of = 8000;
    look_at_clock();
    dawn.began = in.now + 300;
    go(MODE_DAWN, DISSOLVE);
}

/* Drawn again when there is as much more light as makes a colour another,
 * or moves the sun by a row. */
static void dawn_update(void)
{
    int light, minute;
    dawn_now(&light, &minute);
    if (light >> 2 == dawn.light >> 2 && minute == dawn.minute) return;
    dawn.light = light;
    dawn.minute = minute;
    dawn_put();
    mark_all();
}

/* Any button: whoever is there is awake already, and it rings at its time
 * all the same. */
static void dawn_keys(void)
{
    int over = dawn.tried ? in.now - dawn.began > dawn.of + 1500 : now_secs > dawn.at + 1;
    if (!in.hit && !over) return;
    if (!dawn.tried) sent_away = dawn.at;
    in.hit = in.released = 0;
    if (dawn.before == MODE_ASLEEP) sleep_rung();
    else go(dawn.before, DISSOLVE);
}

const Card DAWN_CARD = {dawn_draw, dawn_update, dawn_keys, 0, ON_BLACK};

/* ---- ringing -------------------------------------------------------------------------- */

#define RING_MS (3 * 60000)
#define ROUNDS 12                    /* an hour of it, and it gives up (Nag.kt) */
#define ROUND_MIN 5
static struct {
    int idx, rem;                    /* which, and of which list: a reminder */
    int minute, snoozes, rounds;
    int before;                      /* the card it came over */
    int waiting;                     /* frames left to see if the other shoulder comes */
} ring;

static Mission sum;
static int trying;                   /* it is only an editor's: that rung */

int ringing(void) { return scr.mode == MODE_RING || (scr.mode == MODE_MISSION && !trying); }

static const Alarm *it(void) { return &alarms.a[ring.idx]; }

/* For how long it can be put off once more, minutes, or 0. */
static int can_snooze(void)
{
    if (ring.rem || (it()->snooze_limit && ring.snoozes >= it()->snooze_limit)) return 0;
    return it()->snooze;
}

static void begin(int idx, int rem, int minute, int snoozes, int rounds)
{
    /* Out of the day that broke for it, which goes on being day; or of the
     * dark, that the countdown was sounding over. */
    int day = scr.mode == MODE_DAWN && !dawn.tried, dark = watches_hush();
    ring.before = dark ? MODE_ASLEEP : scr.mode == MODE_DAWN ? dawn.before : scr.mode == MODE_MISSION ? MODE_ALARM_EDIT : scr.mode;
    ring.idx = idx;
    ring.rem = rem;
    ring.minute = minute;
    ring.snoozes = snoozes;
    ring.rounds = rounds;
    ring.waiting = 0;
    trying = 0;
    alarm_start(rem ? SOUND_BELLS : alarms.a[idx].sound, in.now, RING_MS, !sd.no_rise);
    go(MODE_RING, day && !rem && it()->dawn ? CUT : DISSOLVE);
    in.hit = in.released = 0;
}

/* Whether it is too late for something: the console was asleep with nobody
 * to call it. Not if it has been waiting for another to stop ringing, which
 * was until then. */
static u32 rang_to;
static int too_late(u32 at) { return (int)(now_secs - (at > rang_to ? at : rang_to)) >= A_MINUTE; }

/* Looked at when the second changes. */
void ring_tick(void)
{
    static u32 last;
    if (now_secs == last) return;
    last = now_secs;
    if (ringing()) { rang_to = now_secs; return; }
    int back = first_back();
    if (back >= 0 && now_secs >= again[back].at) {
        int late = too_late(again[back].at);
        snooze_drop(back);
        if (!late && alarms.a[back].used) begin(back, 0, again[back].minute, again[back].count, again[back].rounds);
    } else if (next.alarm >= 0 && now_secs >= next.alarm_at) {
        int idx = next.alarm, minute = (int)(next.alarm_at % 86400u / 60);
        if (too_late(next.alarm_at)) { recompute_next(); return; }
        if (next_rang(&next, &alarms, &reminders, now_secs, 0)) save_now();
        begin(idx, 0, minute, 0, 0);
    } else if (next.rem >= 0 && now_secs >= next.rem_at) {
        int idx = next.rem;
        if (too_late(next.rem_at)) { recompute_next(); return; }
        if (next_rang(&next, &alarms, &reminders, now_secs, 1)) save_now();
        begin(idx, 1, reminders.r[idx].minute, 0, 0);
    } else if (scr.mode != MODE_DAWN && now_secs >= dawn_due() && left_alone() && !party_near()) dawn_begin();
}

static void ring_draw(void)
{
    Rect corner = {0, 0, BELL_SIZE, BELL_SIZE};
    int day = !ring.rem && it()->dawn;
    u16 under = day ? DAWN_SUN : PAGE_BG;
    fill_rect(plain, corner, under);
    bell_put(plain, BELL_SIZE / 2, BELL_SIZE / 2);
    bell_take(plain, under);
    RingLook look = {name_of(ring.idx, ring.rem), ring.minute, ring.snoozes, can_snooze(), !ring.rem && it()->mission, day};
    if (ring.rem) { look.note = &reminders.r[ring.idx]; look.early = look.note->lead; }
    alarmui_draw_ring(back, &look);
    bell_swing(ring.rem ? NOTE_BELL_X : 120, ring.rem ? NOTE_BELL_Y : 28);
    glow_begin();
}

static void ring_update(void) {}

static void bell_gone(void)
{
    glow_end();
    bell_none();
}

/* It is over, by a button or by itself. */
static void rung(int by_hand)
{
    alarm_stop();
    bell_gone();
    /* Rung over the dark and stopped by somebody: they are awake too. */
    if (ring.before == MODE_ASLEEP && by_hand) sleep_rung();
    else go(ring.before, DISSOLVE);
}

/* Nobody came. One with a sum comes back in a while: or it would be enough
 * to let it ring. */
static void rung_out(void)
{
    if (ring.rem) {}
    else if (it()->mission && ring.rounds < ROUNDS) come_back(ring.idx, ROUND_MIN, ring.snoozes, ring.rounds + 1, ring.minute);
    else snooze_drop(ring.idx);
    rung(0);
}

/* Any of them puts it off, for somebody half asleep, and L and R together
 * stop it; or any, when it cannot be put off. A shoulder alone waits nine
 * frames (150 ms) for the other, or pressing both a moment apart would put
 * it off instead of stopping it. */
static void ring_keys(void)
{
    int can = can_snooze(), stop = 0, put_off = 0;
    if (!alarm_update(in.now)) { rung_out(); return; }
    if ((in.held & (K_L | K_R)) == (K_L | K_R)) stop = 1;
    else if (in.hit & (K_A | K_B)) { if (can) put_off = 1; else stop = 1; }
    else if (in.hit & (K_L | K_R)) { if (can) ring.waiting = 9; else stop = 1; }
    else if (ring.waiting && (ring.waiting -= in.frames) <= 0) put_off = 1;
    if (stop && !ring.rem && it()->mission) {
        ring.waiting = 0;
        bell_gone();
        mission_open(&sum, it()->mission, cycles());
        go(MODE_MISSION, DISSOLVE);
        return;
    }
    if (put_off) {
        come_back(ring.idx, can, ring.snoozes + 1, 0, ring.minute);
        alarm_stop();
        bell_gone();
        go(ring.before, DISSOLVE);
        return;
    }
    if (!stop) return;
    if (!ring.rem) snooze_drop(ring.idx);
    else {
        /* On its day, it has been seen. */
        DateTime t;
        civil_from_secs(now_secs, &t);
        Reminder *r = &reminders.r[ring.idx];
        if (rem_occurs_on(r, t.year, t.month, t.day)) { rem_put_away(r, t.year, t.month, t.day); save_now(); }
    }
    rung(1);
}

const Card RING_CARD = {ring_draw, ring_update, ring_keys, 0, ON_PAPER};

/* ---- the sum --------------------------------------------------------------------------------- */

static char about[LABEL_LEN * 2 + 16];

void mission_try(const Alarm *a)
{
    trying = 1;
    mission_open(&sum, a->mission, cycles());
    go(MODE_MISSION, DISSOLVE);
}

static void sum_draw(void)
{
    char *p = w_str(about, trying ? T("De prueba", "To try it") : name_of(ring.idx, 0));
    if (!trying) p = w_hour(w_str(p, " · "), ring.minute);
    *p = 0;
    form_forget();
    mission_draw(back, &sum, about);
}

static void sum_update(void)
{
    if (!mission_pass(&sum, in.frames)) return;
    mission_draw(back, &sum, about);
    form_marks();
}

static void sum_over(void)
{
    if (trying) { trying = 0; go(MODE_ALARM_EDIT, DISSOLVE); return; }
    snooze_drop(ring.idx);
    rung(1);
}

/* It goes on ringing until it is right, and is quiet as soon as it is. */
static void sum_keys(void)
{
    if (!trying && !sum.yes && !alarm_update(in.now)) { rung_out(); return; }
    if (sum.yes > YES_FRAMES) { sum_over(); return; }
    switch (mission_step(&sum, in.held, in.hit)) {
    case MS_NONE: return;
    case MS_LEFT: go(trying ? MODE_ALARM_EDIT : MODE_RING, DISSOLVE); trying = 0; return;
    case MS_RIGHT: if (!trying) alarm_stop(); break;
    case MS_WRONG: click(1); break;
    }
    mission_draw(back, &sum, about);
    form_marks();
}

const Card MISSION_CARD = {sum_draw, sum_update, sum_keys, 0, ON_PAPER};
