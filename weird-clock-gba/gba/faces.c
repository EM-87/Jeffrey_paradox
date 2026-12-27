/* faces.c — the clock's card: its five faces, and what is behind START, the
 * settings and the screen that sets the time (app.h). */
#include "app.h"
#include "sprites.h"
#include "../src/daynight.h"
#include "../src/digital.h"
#include "../src/form.h"
#include "../src/hemisphere.h"
#include "../src/orrery.h"
#include "../src/setclock.h"
#include "../src/settings.h"
#include "../src/sundial.h"

static const Rect ALL = {0, 0, SCR_W, SCR_H};

int face_mode(void)
{
    static const u8 MODE[FACES] = {MODE_CLOCK, MODE_DIGITAL, MODE_SUNDIAL, MODE_HEMI, MODE_ORRERY};
    return MODE[sd.face % FACES];
}

void apply_look(void)
{
    screen_look(settings_sides(&sd), settings_hours(&sd), settings_numerals(&sd), !sd.no_date);
}

const Theme *theme_now(void) { return &THEMES[sd.theme % THEME_COUNT]; }

void place_changed(void)
{
    sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], now_secs);
    save_now();
}

/* What every face does with the buttons it has no use for: L and R the face
 * before and after, the sides the cards beside, START the settings. Whether
 * any was pressed. */
static int face_keys(void)
{
    if (in.hit & (K_L | K_R)) {
        sd.face = (u8)((sd.face + ((in.hit & K_R) ? 1 : FACES - 1)) % FACES);
        save_now();
        go(face_mode(), DISSOLVE);
    } else if (in.hit & K_LEFT) go_card(0, 0, FROM_LEFT);
    else if (in.hit & K_RIGHT) go_card(2, 0, FROM_RIGHT);
    else if (in.hit & K_START) go(MODE_SETTINGS, FROM_BELOW);
    else return 0;
    return 1;
}

/* ---- the hands ------------------------------------------------------------------- */

static u32 shown_secs;           /* the time on the dial, wound or not */
static int shown_frac;
static long long live_was;       /* the real time at the last frame, seconds Q8 */
static DayNight sky;
static u32 marks_key;

static long long live(void) { return (long long)now_secs * 256 + (in.frac >> 8); }

static void clock_reads(void)
{
    long long t = live() + wind.x;
    if (t < 0) t = 0;
    shown_secs = (u32)(t >> 8);
    shown_frac = (int)(t & 255) << 8;
}

/* The second hand jumps, beats or glides as it is told to; while they are
 * being wound, or on the way back, they all glide. */
static void clock_hands(u16 at[HANDS])
{
    int f = shown_frac, glide = 1;
    if (!wind_busy(&wind)) {
        if (sd.motion == MOTION_TICK) glide = 0;
        else if (sd.motion == MOTION_CALIBRE) f = f >> 13 << 13;
    }
    dial_angles(&scr.dial, (int)(shown_secs % 86400u), f, glide, at);
    at[HAND_FAST] = 0;
}

/* Where a time of day is on the dial: twelve hours a turn, or 24. */
static u16 mark_angle(u32 secs)
{
    u32 turn = (u32)scr.dial.hours * 3600u;
    return (u16)((unsigned long long)(secs % turn) * 65536u / turn);
}

/* What rings while the hour hand goes round once: alarms, the one put off,
 * and then the reminders that ring. Returns a number that is another when
 * any of it is. */
static u32 clock_marks(Screen *s)
{
    u32 r[MAX_MARKS];
    int n = alarms_rings_between(&alarms, now_secs, 43200 - 60, now_secs, r, MAX_MARKS);
    if (snooze_at != NEVER && n < MAX_MARKS) r[n++] = snooze_at;
    int m = n + rems_rings_between(&reminders, now_secs, 43200 - 60, r + n, MAX_MARKS - n);
    u32 key = (u32)n;
    if (s) { s->nmarks = m; s->rem_from = n; s->late = 0; }
    for (int i = 0; i < m; i++) {
        key = key * 31 + r[i];
        if (!s) continue;
        s->marks[i] = mark_angle(r[i]);
        if (r[i] % 86400u >= 43200u) s->late |= 1u << i;
    }
    return key;
}

/* The date and the little sky, as they are at the time shown; which of the
 * two has changed, a bit each. */
static int clock_wears(void)
{
    DateTime t;
    civil_from_secs(shown_secs, &t);
    int changed = scr.dial.label && screen_set_label(&scr, &t);
    if (!sd.no_sky) {
        daynight_of(&sky, sd.place, shown_secs);
        DialSky g = daynight_sky(&sky, shown_secs);
        if (!sky_same(g, scr.dial.sky)) { scr.dial.sky = g; changed |= 2; }
    }
    return changed;
}

static void clock_settle(void)
{
    u16 at[HANDS];
    stage_copy(cache, plain, ALL);
    stage_copy(back, cache, ALL);
    clock_hands(at);
    hands_draw(at);
}

static void clock_draw(void)
{
    live_was = live();
    clock_reads();
    clock_wears();
    marks_key = clock_marks(&scr);
    screen_prerender(plain, &scr);
    clock_settle();
}

static void clock_update(void)
{
    clock_reads();
    /* The next alarm comes round the dial, or one goes: once a minute, and
     * not while it is being wound. */
    static u32 minute;
    if (now_secs / 60 != minute && !wind_busy(&wind) && !travelling()) {
        minute = now_secs / 60;
        if (clock_marks(0) != marks_key) { go(MODE_CLOCK, CUT); return; }
    }
    if (!gliding()) {
        int new = clock_wears();
        if (new & 1) {
            dial_draw_label(cache, &scr.dial);
            hands_over(dial_label_rect(&scr.dial));
        }
        if (new & 2) {
            dial_draw_sky(cache, &scr.dial);
            hands_over(dial_sky_rect(&scr.dial));
        }
    }
    u16 at[HANDS];
    clock_hands(at);
    hands_move(at);
}

static void clock_keys(void)
{
    if (face_keys()) return;
    /* Once for every frame that went by: when drawing takes longer than one
     * (the hour hand wound fast), the hands still turn, and the spring still
     * swings, at their own speed. */
    long long t = live();
    for (int i = 0; i < in.frames; i++)
        wind_step(&wind, in.held, i ? 0 : (int)(t - live_was), scr.dial.hours);
    live_was = t;
}

const Card CLOCK_CARD = {clock_draw, clock_update, clock_keys, clock_settle, PAGE_BG};

/* ---- the digits ------------------------------------------------------------------ */

static Digital dg;
static int dg_day, dg_alarm;

static void hhmmss(char *out, u32 secs)
{
    u32 s = secs % 86400u;
    w_2(w_2(w_2(out, (int)(s / 3600)), (int)(s / 60 % 60)), (int)(s % 60));
}

/* The next alarm, minutes of the day, if it is within one; or -1. */
static int next_minute(void)
{
    u32 at = next_ring();
    return at != NEVER && at - now_secs <= 86400u ? (int)(at % 86400u / 60) : -1;
}

static void digital_note(void)
{
    DateTime t;
    char date[16];
    civil_from_secs(now_secs, &t);
    fmt_date(date, &t);
    dg_day = (int)(now_secs / 86400u);
    dg_alarm = next_minute();
    digital_draw_note(back, &dg, date, dg_alarm);
}

static int digital_move(Rect *dirty)
{
    char now[DCELLS + 1];
    hhmmss(now, now_secs);
    int star = (int)(now_secs % 480u) * 1000 + (in.frac * 1000 >> 16);
    return digital_step(&dg, now, (int)in.now, star, back, dirty);
}

static void digital_draw(void)
{
    char now[DCELLS + 1];
    Rect dirty[DCELLS + 1];
    hhmmss(now, now_secs);
    digital_open(&dg, sd.digital_style, theme_now(), now, back);
    digital_note();
    digital_move(dirty);
}

static void digital_update(void)
{
    Rect dirty[DCELLS + 1];
    int n = digital_move(dirty);
    for (int i = 0; i < n; i++) mark(dirty[i]);
    if ((int)(now_secs / 86400u) != dg_day || (n && next_minute() != dg_alarm)) {
        digital_note();
        mark(digital_note_rect());
    }
}

static void digital_keys(void)
{
    if (in.hit & (K_UP | K_DOWN)) {
        sd.digital_style = (u8)((sd.digital_style + ((in.hit & K_UP) ? DSTYLES - 1 : 1)) % DSTYLES);
        save_now();
        go(MODE_DIGITAL, DISSOLVE);
    } else if (!face_keys() && (in.hit & (K_A | K_B))) help_wanted();
}

const Card DIGITAL_CARD = {digital_draw, digital_update, digital_keys, 0, DIGITAL_BG};

/* ---- the three that look at the sky ------------------------------------------------
 *
 * What stands still in each of them is in `plain`, and all of it is worked
 * out once a minute, in which the shadow and the earth move a quarter of a
 * degree. The place is one for all, and up and down change it. */

static u32 sky_minute;           /* the one on the screen */

static void step_place(void)
{
    int by = (in.hit & K_UP) ? PLACE_COUNT - 1 : 1;
    sd.place = (u8)((sd.place + by) % PLACE_COUNT);
    place_changed();
    go(scr.mode, CUT);
}

static SunNote sun_said;
static u32 sun_still;            /* what plain has: the place, the day and the regime */

static void sundial_put(Rect *dirty, int *n, int first)
{
    const Place *p = &PLACES[sd.place];
    sky_minute = now_secs / 60;
    SunDay sun = sun_at(place_to_utc(p, sky_minute * 60));
    SunSky k;
    SunNote note;
    sundial_sky(p, now_secs, sun, sd.sun_civil, &k, &note);
    u32 key = (u32)sd.place << 16 | (u32)k.doy << 2 | (u32)sundial_regime(&k);
    if (first) {
        sundial_draw_still(back, &k);
        stage_copy(plain, back, sundial_plate_rect());
    } else if (key != sun_still) sundial_draw_still(plain, &k);
    sun_still = key;
    sundial_draw_plate(back, first ? 0 : plain, cache, &k);
    *n = sundial_write(back, &sun_said, &note, dirty);
}

static void sundial_draw(void)
{
    Rect dirty[SUN_LINES];
    int n;
    sun_said = (SunNote){0};
    sundial_put(dirty, &n, 1);
}

static void sundial_update(void)
{
    if (now_secs / 60 == sky_minute) return;
    Rect dirty[SUN_LINES];
    int n;
    sundial_put(dirty, &n, 0);
    mark(sundial_plate_rect());
    for (int i = 0; i < n; i++) mark(dirty[i]);
}

static void sundial_keys(void)
{
    if (in.hit & (K_UP | K_DOWN)) step_place();
    else if (in.hit & K_A) {
        sd.sun_civil = !sd.sun_civil;
        save_now();
        go(MODE_SUNDIAL, CUT);
    } else if (!face_keys() && (in.hit & K_B)) help_wanted();
}

const Card SUNDIAL_CARD = {sundial_draw, sundial_update, sundial_keys, 0, PAGE_BG};

static EarthNote hemi_said;

static int hemi_put(Rect *dirty, int first)
{
    const Place *p = &PLACES[sd.place];
    sky_minute = now_secs / 60;
    SunDay sun = sun_at(place_to_utc(p, sky_minute * 60));
    Earth e;
    EarthNote note;
    hemi_sky(p, now_secs, sun, sd.hemi_view, &e, &note);
    hemi_draw(back, first ? 0 : plain, &e);
    return hemi_write(back, &hemi_said, &note, dirty);
}

static void hemisphere_draw(void)
{
    Rect dirty[HEMI_LINES];
    hemi_draw_still(back, sd.hemi_view);
    stage_copy(plain, back, hemi_rect());
    hemi_said = (EarthNote){0};
    hemi_put(dirty, 1);
}

static void hemisphere_update(void)
{
    if (now_secs / 60 == sky_minute) return;
    Rect dirty[HEMI_LINES];
    int n = hemi_put(dirty, 0);
    mark(hemi_rect());
    for (int i = 0; i < n; i++) mark(dirty[i]);
}

static void hemisphere_keys(void)
{
    if (in.hit & (K_UP | K_DOWN)) step_place();
    else if (in.hit & K_A) {
        sd.hemi_view = (u8)((sd.hemi_view + 1) % HEMI_VIEWS);
        save_now();
        go(MODE_HEMI, DISSOLVE);
    } else if (!face_keys() && (in.hit & K_B)) help_wanted();
}

const Card HEMI_CARD = {hemisphere_draw, hemisphere_update, hemisphere_keys, 0, EARTH_BG};

/* The planets, today plus as many days as the years have been wound. */
static long orr_days, orr_drawn;
static int orr_held;             /* passes ↑ or ↓ has been held */
static int orr_home;             /* passes since A, on the way back to today; 0 if not */
static OrreryDate orr_said;
static Rect orr_at[ORRERY_PARTS];    /* where the bodies are drawn */
/* The Gregorian calendar carried back, and kept within the years 1 to 2999,
 * Standish's table's. */
#define ORR_FIRST (-730119L)     /* 0001-01-01, days from 2000 */
#define ORR_LAST (365242L)       /* 2999-12-31 */

static int orrery_put(Rect *dirty, int first)
{
    sky_minute = now_secs / 60;
    orr_drawn = orr_days;
    long day = (long)(now_secs / 86400) + orr_days;
    OrrerySky s;
    orrery_sky(place_to_utc(&PLACES[sd.place], now_secs) + (long long)orr_days * 86400, &s);
    OrreryDate d;
    civil_from_days((int)day, &d.year, &d.month, &d.day);
    d.wday = civil_weekday((int)day);
    d.offset = orr_days;
    d.aligned = s.aligned;
    /* They leave where they were, and nothing else is touched. */
    if (!first) for (int i = 0; i < ORRERY_PARTS; i++) { stage_copy(back, plain, orr_at[i]); mark(orr_at[i]); }
    orrery_draw(back, &s, orr_at);
    if (!first) for (int i = 0; i < ORRERY_PARTS; i++) mark(orr_at[i]);
    return orrery_write(back, &orr_said, &d, dirty);
}

static void orrery_open(void)
{
    Rect dirty[ORRERY_LINES];
    orrery_draw_still(back);
    stage_copy(plain, back, orrery_rect());
    orr_said = (OrreryDate){0};
    orrery_put(dirty, 1);
}

static void orrery_update(void)
{
    if (now_secs / 60 == sky_minute && orr_days == orr_drawn) return;
    Rect dirty[ORRERY_LINES];
    int n = orrery_put(dirty, 0);
    for (int i = 0; i < n; i++) mark(dirty[i]);
}

static void orrery_keys(void)
{
    if (face_keys()) return;
    /* Up and down wind the years: a day a press, and held, a day a pass
     * doubling every eight passes (a pass is some three frames), to some
     * twenty years a pass: a month in three seconds, a century in six. A
     * today, wound back the same way: from a day a pass, doubling every
     * three, and slowing to a quarter of what is left, so that it gathers
     * speed and comes in to land. */
    unsigned dir = in.held & (K_UP | K_DOWN);
    if (dir == K_UP || dir == K_DOWN) {
        orr_home = 0;
        long step = 0;
        if (orr_held == 0) step = 1;
        else if (orr_held >= 10) {
            int k = (orr_held - 10) / 8;
            step = 1L << (k > 13 ? 13 : k);
        }
        orr_held++;
        orr_days += dir == K_UP ? step : -step;
        long today = (long)(now_secs / 86400);
        if (today + orr_days > ORR_LAST) orr_days = ORR_LAST - today;
        if (today + orr_days < ORR_FIRST) orr_days = ORR_FIRST - today;
    } else orr_held = 0;
    if ((in.hit & K_A) && orr_days) orr_home = 1;
    if (orr_home && !dir) {
        long left = orr_days < 0 ? -orr_days : orr_days;
        long speed = 1L << (orr_home / 3 > 13 ? 13 : orr_home / 3);
        long landing = (left + 3) / 4;
        long step = speed < landing ? speed : landing;
        orr_days += orr_days > 0 ? -step : step;
        orr_home = orr_days ? orr_home + 1 : 0;
    }
    if (in.hit & K_B) help_wanted();
}

const Card ORRERY_CARD = {orrery_open, orrery_update, orrery_keys, 0, PAGE_BG};

/* ---- the settings ------------------------------------------------------------------ */

static SettingsUI setui;
static int setui_open;           /* they have been opened, and not closed since */
static int list_stale;

static void settings_card_draw(void)
{
    if (!setui_open) settings_open(&setui);
    setui_open = 1;
    clock_draw();
    form_forget();
    settings_draw(back, &setui, &sd, now_secs, source);
    list_stale = 0;
}

static Rect dial_place(const Dial *d)
{
    int r = dial_reach(d);
    return rect_clip((Rect){d->cx - r, d->cy - r, d->cx + r, d->cy + r}, ALL);
}

/* Another look for the dial: it alone is drawn again, where it is. */
static void settings_look(void)
{
    u16 at[HANDS];
    Rect was = dial_place(&scr.dial);
    apply_look();
    screen_init(&scr, MODE_SETTINGS, theme_now());
    clock_reads();
    clock_wears();
    screen_prerender(plain, &scr);
    Rect r = rect_union(was, dial_place(&scr.dial));
    stage_copy(cache, plain, r);
    stage_copy(back, cache, r);
    clock_hands(at);
    hands_draw(at);
    mark(r);
    list_stale = 1;
}

static void settings_card_update(void)
{
    static u32 minute;
    clock_reads();
    if (clock_wears()) { go(MODE_SETTINGS, CUT); return; }
    u16 at[HANDS];
    clock_hands(at);
    hands_move(at);
    if (list_stale || now_secs / 60 != minute) {
        minute = now_secs / 60;
        list_stale = 0;
        settings_draw(back, &setui, &sd, now_secs, source);
        form_marks();
    }
}

static SetClock editor;
static int set_first;            /* there is no time yet to go back to */

static void settings_card_keys(void)
{
    switch (settings_step(&setui, in.held, in.hit, &sd)) {
    case SET_BACK:
        setui_open = 0;
        go(face_mode(), FROM_ABOVE);
        break;
    case SET_CLOCK:
        setclock_open(&editor, now_secs);
        go(MODE_SET, DISSOLVE);
        break;
    case SET_PLACE:
        place_changed();
        list_stale = 1;
        break;
    case SET_LOOK:
        save_now();
        settings_look();
        break;
    case SET_MOVED:
        list_stale = 1;
        break;
    }
}

const Card SETTINGS_CARD = {settings_card_draw, settings_card_update, settings_card_keys, 0, PAGE_BG};

/* ---- setting the time ----------------------------------------------------------------- */

static u32 set_shown;
static int set_field;

void set_clock_first(void)
{
    set_first = 1;
    setclock_open(&editor, source == SOURCE_SOFT ? now_secs : clock_build_time());
}

static void set_form(void)
{
    set_shown = editor.secs;
    set_field = editor.field;
    setclock_draw(back, &editor, source);
}

static void set_draw(void)
{
    DateTime t;
    civil_from_secs(editor.secs, &t);
    screen_set_label(&scr, &t);
    form_dial_draw((int)(editor.secs % 86400u / 60));
    form_forget();
    set_form();
}

static void set_update(void)
{
    if (editor.secs == set_shown && editor.field == set_field) return;
    DateTime t;
    civil_from_secs(editor.secs, &t);
    if (screen_set_label(&scr, &t)) {
        dial_draw_label(cache, &scr.dial);
        hands_over(dial_label_rect(&scr.dial));
    }
    form_dial_move((int)(editor.secs % 86400u / 60));
    set_form();
    form_marks();
}

static void set_keys(void)
{
    int res = setclock_step(&editor, in.held, in.hit);
    if (res == SC_EDITING) return;
    if (res == SC_SAVE) {
        clock_set(editor.secs);
        sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], editor.secs);
        snooze_forget();
        recompute_next();
        save_now();
    }
    in.frac = clock_tick();
    go(set_first ? face_mode() : MODE_SETTINGS, DISSOLVE);
    set_first = 0;
}

const Card SET_CARD = {set_draw, set_update, set_keys, 0, PAGE_BG};
