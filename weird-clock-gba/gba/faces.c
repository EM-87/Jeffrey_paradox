/* faces.c — the clock's card: its six faces, and what is behind START, the
 * settings and the screen that sets the time (app.h). */
#include "app.h"
#include "sprites.h"
#include "../src/beside.h"
#include "../src/daynight.h"
#include "../src/digital.h"
#include "../src/form.h"
#include "../src/helloui.h"
#include "../src/hemisphere.h"
#include "../src/flight.h"
#include "../src/lunation.h"
#include "../src/moon.h"
#include "../src/placeui.h"
#include "../src/setclock.h"
#include "../src/settings.h"
#include "../src/shape.h"
#include "../src/skyevents.h"
#include "../src/sundial.h"
#include "../src/swing.h"
#include "../src/world.h"
#include "../src/worldmap.h"

static const Rect ALL = {0, 0, SCR_W, SCR_H};

/* By the number that is saved: the Moon came last, and stands between the
 * earth and the planets. */
int face_mode(void)
{
    static const u8 MODE[FACES] = {MODE_CLOCK, MODE_DIGITAL, MODE_SUNDIAL, MODE_HEMI, MODE_ORRERY, MODE_MOON};
    return MODE[sd.face % FACES];
}

static int face_beside(int face, int by)
{
    static const u8 AT[FACES] = {0, 1, 2, 3, 5, 4};        /* and the other way round it is the same */
    return AT[(AT[face % FACES] + by + FACES) % FACES];
}

void apply_look(void)
{
    lang = sd.lang;
    hours12 = sd.hours12;
    screen_look(settings_sides(&sd), settings_hours(&sd), settings_numerals(&sd), !sd.no_date, !sd.saver);
}

const Theme *theme_now(void) { return theme_worn(sd.theme % THEME_COUNT); }

int look_daylit(void)
{
    static DayNight today;
    if (sd.look != LOOK_AUTO) return sd.look == LOOK_LIGHT;
    daynight_of(&today, sd.place, now_secs);
    int minute = (int)(now_secs % 86400 / 60);
    if (!today.turns) return today.up;
    return today.rise < today.set ? minute >= today.rise && minute < today.set : minute >= today.rise || minute < today.set;
}

void place_changed(void)
{
    sd.rtc_zone = (short)place_zone_of(&PLACES[sd.place], now_secs);
    save_now();
}

/* What every face does with the buttons it has no use for: L and R the face
 * before and after, the sides the cards beside, or first to one side itself,
 * START the settings. Whether any was pressed. */
int face_keys(void)
{
    if (in.hit & (K_L | K_R)) {
        sd.face = (u8)face_beside(sd.face, (in.hit & K_R) ? 1 : -1);
        save_now();
        go(face_mode(), DISSOLVE);
    } else if (in.hit & K_LEFT) { if (!aside_go(-1)) go_card(MODE_CALENDAR, FROM_LEFT); }
    else if (in.hit & K_RIGHT) { if (!aside_go(1)) go_card(MODE_ALARMS, FROM_RIGHT); }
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

static long long live(void) { return (long long)face_secs() * 256 + (in.frac >> 8); }

static void clock_reads(void)
{
    long long t = live() + wind.x;
    if (t < 0) t = 0;
    shown_secs = (u32)(t >> 8);
    shown_frac = (int)(t & 255) << 8;
}

void clock_shows(u32 *secs, int *frac)
{
    *secs = shown_secs;
    *frac = shown_frac;
}

/* The second hand jumps, beats or glides as it is told to; while they are
 * being wound, or on the way back, they all glide. */
static void clock_hands(u16 at[HANDS])
{
    static u16 were[HANDS];
    static u32 secs;
    static int frac = -1, hours;
    int f = shown_frac, glide = 1;
    u32 s = shown_secs;
    if (!wind_busy(&wind)) {
        /* With no second hand the minute's goes from one to the next. */
        if (scr.dial.no_seconds) { s -= s % 60; glide = f = 0; }
        else if (sd.motion == MOTION_TICK) glide = f = 0;
        else if (sd.motion == MOTION_CALIBRE) f = f >> 13 << 13;
    }
    /* From one jump to the next they are where they were. */
    if (secs != s || frac != f || hours != scr.dial.hours) {
        secs = s;
        frac = f;
        hours = scr.dial.hours;
        dial_angles(&scr.dial, (int)(s % 86400u), f, glide, were);
    }
    for (int h = 0; h < HANDS; h++) at[h] = were[h];
    at[HAND_FAST] = 0;
}

/* How many frames they stay where they are: to the next second, or to the
 * beat within it, eight of them. */
static int hands_rest(void)
{
    if (wind_busy(&wind)) return 0;
    if (scr.dial.no_seconds || sd.motion == MOTION_TICK) return AT_REST;
    if (sd.motion != MOTION_CALIBRE) return 0;
    return (8192 - (shown_frac & 8191)) / FRAME_Q16 - 1;
}

/* Where a time of day is on the dial: twelve hours a turn, or 24. */
static u16 mark_angle(u32 secs)
{
    u32 turn = (u32)scr.dial.hours * 3600u;
    return (u16)((unsigned long long)(secs % turn) * 65536u / turn);
}

/* What rings while the hour hand goes round once: alarms, those put off,
 * and then the reminders that ring. Returns a number that is another when
 * any of it is. */
static u32 clock_marks(Screen *s)
{
    u32 r[MAX_MARKS];
    int n = alarms_rings_between(&alarms, face_secs(), 43200 - 60, face_secs(), r, MAX_MARKS);
    for (int i = 0; i < MAX_ALARMS && n < MAX_MARKS; i++) if (snooze_due(i)) r[n++] = snooze_due(i);
    int m = n + rems_rings_between(&reminders, face_secs(), 43200 - 60, r + n, MAX_MARKS - n);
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
static u32 worn;                 /* the second they were last looked up at */
static int clock_wears(void)
{
    DateTime t;
    worn = shown_secs;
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
    party_dress();
    stage_put(cache, PAGE_BG);
    clock_hands(at);
    hands_draw(at);
}

/* Beside it: the day, or the time, that is on the dial, wound or not. */
static u32 told, told_at;        /* the minute, and the one it was told at */
static void clock_says(int how)
{
    if (how == SAYS_NOTHING) return;
    told = shown_secs / 60;
    told_at = face_secs() / 60;
    if (aside_side() == ASIDE_DAY) {
        daynight_of(&sky, sd.place, shown_secs);
        aside_day(shown_secs, &sky);
    } else if (aside_side() == ASIDE_TIME) aside_time(shown_secs, place_name(&PLACES[sd.place]), 0, 0);
}

static void clock_draw(void)
{
    live_was = live();
    clock_reads();
    clock_wears();
    marks_key = clock_marks(&scr);
    screen_prerender(plain, &scr);
    clock_settle();
    bubbles_again();
}

/* Something it wears is another (clock_wears): on it, under the hands; and
 * on the bare dial in `plain`, for whoever takes from there. */
static void clock_dress(int new)
{
    if (new & 1) {
        dial_draw_label(plain, &scr.dial);
        dial_draw_label(cache, &scr.dial);
        hands_over(dial_label_rect(&scr.dial));
        party_again(dial_label_rect(&scr.dial));
    }
    if (new & 2) {
        dial_draw_sky(plain, &scr.dial);
        dial_draw_sky(cache, &scr.dial);
        hands_over(dial_sky_rect(&scr.dial));
        party_again(dial_sky_rect(&scr.dial));
    }
}

static void clock_update(void)
{
    clock_reads();
    /* The next alarm comes round the dial, or one goes: once a minute, and
     * not while it is being wound. */
    static u32 minute;
    if (in.second && face_secs() / 60 != minute && !wind_busy(&wind) && !travelling()) {
        minute = face_secs() / 60;
        if (clock_marks(0) != marks_key) { go(MODE_CLOCK, CUT); return; }
    }
    if (!gliding() && shown_secs != worn) clock_dress(clock_wears());
    u16 at[HANDS];
    clock_hands(at);
    hands_move(at);
    if (aside_side() && !aside_quiet() && (told != shown_secs / 60 || told_at != face_secs() / 60)) clock_says(SAYS_NEWS);
    bubbles_step();
    if (bubbles_still()) in.rest = (short)hands_rest();
}

static void clock_keys(void)
{
    /* A and B are held to wind another hand: pressed and let go, they ask. */
    static int alone;
    if (face_keys()) return;
    if (in.hit & (K_A | K_B)) alone = 1;
    if (in.held & (K_UP | K_DOWN)) alone = 0;
    if (alone && in.released & (K_A | K_B)) { alone = 0; help_wanted(); }
    if (in.hit & (K_UP | K_DOWN)) help_winding();
    /* Once for every frame that went by: when drawing takes longer than one
     * (the hour hand wound fast), the hands still turn, and the spring still
     * swings, at their own speed. */
    long long t = live(), was = live_was + wind.x;
    /* With no second hand to be wound, it is the minute's that is. */
    unsigned keys = in.held | (scr.dial.no_seconds ? K_A : 0);
    for (int i = 0; i < in.frames; i++)
        wind_step(&wind, keys, i ? 0 : (int)(t - live_was), scr.dial.hours);
    live_was = t;
    if (wind_busy(&wind)) hands_wound(was, t + wind.x, wind.hand);
}

const Card CLOCK_CARD = {clock_draw, clock_update, clock_keys, clock_settle, ON_PAPER, clock_says};

/* ---- the digits ------------------------------------------------------------------ */

static Digital dg;
static int dg_half, dg_alarm;     /* the half of a day it is for */
static City dg_city[CITIES];
static int dg_cities, dg_left;   /* how many there are; and are yet to be drawn */
static u32 dg_minute;

static void hhmmss(char *out, u32 secs)
{
    u32 s = secs % 86400u;
    int hour = (int)(s / 3600);
    if (hours12) hour = (hour + 11) % 12 + 1;
    w_2(w_2(w_2(out, hour), (int)(s / 60 % 60)), (int)(s % 60));
    if (sd.saver) out[4] = 0;
}

/* The next alarm, minutes of the day, if it is within one; or -1. It makes
 * room for the last night of a year, and so do the other cities. */
static int next_minute(void)
{
    u32 at = next_ring();
    return at != NEVER && at - now_secs <= 86400u && !party_near() ? (int)(at % 86400u / 60) : -1;
}

static void digital_note(void)
{
    DateTime t;
    char date[16];
    civil_from_secs(face_secs(), &t);
    fmt_date(date, &t);
    dg_half = (int)(face_secs() / 43200u);
    dg_alarm = next_minute();
    digital_draw_note(back, &dg, date, dg_alarm, t.hour * 60 + t.min);
}

static int digital_move(Rect *dirty)
{
    char now[DCELLS + 1];
    hhmmss(now, face_secs());
    int n = digital_step(&dg, now, (int)in.now, back, dirty);
    if (dg.style == DS_CARD && dg.began) cards_turned(dg.began);
    return n;
}

/* What the other cities' clocks say; and the next of them to be drawn. */
static void digital_ask(void)
{
    dg_minute = face_secs() / 60;
    dg_left = dg_cities = world_any(&sd) && !party_near() ? world_cities(&sd, face_utc(), face_secs(), sun_now(), dg_city) : 0;
}

static Rect digital_city(void)
{
    int i = dg_cities - dg_left--;
    char name[48];
    *world_say(name, &dg_city[i]) = 0;
    digital_draw_city(back, &dg, i, dg_cities, name, dg_city[i].minute);
    return digital_city_rect(i, dg_cities);
}

static void digital_draw(void)
{
    /* At rest: all of its bars lit, as they are tried; nothing yet; or at
     * nought. */
    static const char *const REST[DSTYLES] = {[DS_SEGMENT] = "888888", [DS_PLAIN] = "      ", [DS_CARD] = "000000", [DS_ROLLER] = "000000"};
    const char *rest = starting() ? REST[sd.digital_style] : 0;
    char now[DCELLS + 1], at_rest[DCELLS + 1];
    Rect dirty[DCELLS];
    hhmmss(now, face_secs());
    digital_ask();
    if (rest) { *w_str(at_rest, rest) = 0; if (sd.saver) at_rest[4] = 0; }
    digital_open(&dg, sd.digital_style, sd.ink, sd.weight, rest ? at_rest : now, dg_cities, back);
    digital_note();
    if (!rest) digital_move(dirty);
    while (dg_left) digital_city();
}

static void digital_update(void)
{
    Rect dirty[DCELLS];
    if (starting()) return;
    int n = digital_move(dirty);
    for (int i = 0; i < n; i++) mark(dirty[i]);
    if ((int)(face_secs() / 43200u) != dg_half || (n && next_minute() != dg_alarm)) {
        digital_note();
        mark(digital_note_rect());
    }
    /* The cities' once the clock's own have turned: they take their time,
     * and so would the leaves. */
    if (digital_turning(&dg)) return;
    if (face_secs() / 60 != dg_minute) {
        int had = dg_cities;
        digital_ask();
        if (dg_cities != had) go(MODE_DIGITAL, DISSOLVE);
    } else if (dg_left) mark(digital_city());
    else if (!n) in.rest = AT_REST;
}

/* The mechanism; the colour; and how heavy it is, if it is type. */
static void digital_keys(void)
{
    if (in.hit & (K_UP | K_DOWN)) sd.digital_style = (u8)((sd.digital_style + ((in.hit & K_UP) ? DSTYLES - 1 : 1)) % DSTYLES);
    else if (in.hit & K_A) sd.ink = (u8)((sd.ink + 1) % INKS);
    else if ((in.hit & K_B) && sd.digital_style != DS_SEGMENT) sd.weight = (u8)((sd.weight + 1) % DWEIGHTS);
    else {
        if (!face_keys() && (in.hit & K_B)) help_wanted();
        return;
    }
    save_now();
    go(MODE_DIGITAL, DISSOLVE);
}

const Card DIGITAL_CARD = {digital_draw, digital_update, digital_keys, 0, ON_DIGITS};

/* ---- the four that look at the sky -------------------------------------------------
 *
 * All of it is worked out once a minute, in which the shadow and the earth
 * move a quarter of a degree. The first two go round the world as well: the
 * sky and the time in some fifty other places, now. Only to look: the clock
 * stays where it is, and so do these when they are come back to. */

static int away = -1;            /* the place looked at, if it is not the clock's */

void look_home(void) { away = -1; }

int place_seen(void) { return away >= 0 ? away : sd.place; }

/* The time there. */
u32 time_seen(void)
{
    if (away < 0) return face_secs();
    long long utc = face_utc();
    return (u32)(utc + place_offset_utc(&PLACES[away], utc) * 60);
}

/* Worked out once an hour, and it takes a frame and a half. */
SunDay sun_now(void)
{
    static SunDay sun;
    static long long hour = -1;
    long long utc = place_to_utc(&PLACES[sd.place], face_secs()) / 3600;
    if (utc != hour) sun = sun_at((hour = utc) * 3600);
    return sun;
}

void look_on(int dir)
{
    away = place_tour(place_seen(), sd.place, dir);
    if (away == sd.place) away = -1;
}

/* ---- the sundial ---------------------------------------------------------------------
 *
 * What stands still on it is in `plain` by day and in `cache` by night, each
 * drawn when it is first wanted. Up and down send the day on, or back, and
 * let go of it comes to its hour by itself (swing.h): a turn is a day. */

static SunSky sun_sky EWRAM_BSS;                 /* now, in the place that is looked at */
static SunNote sun_note EWRAM_BSS, sun_said EWRAM_BSS;
static SunRun sun_run EWRAM_BSS;                 /* what there is of its plate on the screen */
static u32 sun_minute;           /* the one that is of */
static u32 still_for[2], round_for;  /* what each of the two is of, and what is round the plate */
static Swing sun_way;            /* how far the day is from its hour */
static Swing clock_way;          /* and the clock's shadow: from its hour, or on its way out from the sun's */
static signed char day_wound;    /* which way the button that is held sends it */
static u8 running;               /* something of that is going, or has just come */
/* What there is to be done at rest: the words round the face, and the face.
 * The words come first, on their own, and with the buttons held they are all
 * there is until they are let go. */
static u8 words_due, face_due;
#define RUNS 75.0f               /* degrees a second: five hours */

static void sun_look(void)
{
    sun_minute = face_secs() / 60;
    u32 there = time_seen();
    sundial_sky(&PLACES[place_seen()], there, sun_now(), sd.sun_civil, &sun_sky, &sun_note);
    if (away >= 0) sun_note.there = (int)(there % 86400 / 60);
}

/* The place and the day: the motto is that day's. */
static u32 sun_day(void) { return (u32)place_seen() << 9 | (u32)sun_sky.doy; }

/* By night the ring of hours is turned a quarter of a degree in six hours. */
static const u16 *still(int night)
{
    u32 key = sun_day() << 2 | (night ? (u32)(sun_sky.utc / 21600) & 3 : 0);
    u16 *at = night ? cache : plain;
    if (still_for[night] != key) (night ? sundial_draw_night : sundial_draw_day)(at, &sun_sky);
    still_for[night] = key;
    return at;
}

static void round_it(const u16 *still)
{
    if (sun_day() == round_for) return;
    round_for = sun_day();
    for (int y = 0; y < SCR_H; y++) {
        copy_rect(THERE(back), still, sundial_row(y));
        mask_add_rect(&to_screen, sundial_row(y));
    }
    if (sun_run.on) sun_run.on = ON_BOTH;
}

/* Whether the night has yet to open, or to close. */
static int sun_plate(const SunSky *k, int ms)
{
    int wants = sundial_wants(&sun_run, k);
    const u16 *day = wants & WANTS_DAY ? still(0) : 0, *night = wants & WANTS_NIGHT ? still(1) : 0;
    round_it(day ? day : night);
    return sundial_draw_plate(THERE(back), &sun_run, day, night, k, ms, &to_screen);
}

/* As much as there is to know of it, beside it, so many minutes before its
 * hour or after. */
static void sun_beside(const SunNote *n, int later)
{
    static DayNight sky EWRAM_BSS;
    const Place *p = &PLACES[place_seen()];
    const u32 there = time_seen();
    if (aside_side() == ASIDE_TIME) {
        char solar[32];
        if (n->solar >= 0) *w_hour(w_str(solar, hours12 ? "solar " : T("hora solar ", "solar time ")), n->solar) = 0;
        aside_time(face_secs(), n->name, away >= 0, n->solar >= 0 ? solar : 0);
        return;
    }
    daynight_of(&sky, place_seen(), there);
    long long utc = face_utc();
    BesidePlace b = {
        .name = n->name, .lat = n->lat, .lon = n->lon, .away = away >= 0,
        .ahead = place_offset_utc(p, utc) - (away >= 0 ? place_offset_utc(&PLACES[sd.place], utc) : 0),
        .solar = n->solar, .clock = ((int)(there % 86400 / 60) + later + 2880) % 1440, .solar_first = n->solar >= 0,
        .solar_ink = INK_2, .clock_ink = sd.sun_civil ? sundial_stone()->clock_said : INK_2, .sun = &sky};
    civil_from_secs(there, &b.t);
    beside_place(back, &b);
    aside_mark();
}

/* All of it, or what is new. */
static void sun_say(const SunNote *n, int later, int all)
{
    if (!all && aside_quiet()) return;
    if (aside_side()) { sun_beside(n, later); return; }
    Rect dirty[SUN_LINES];
    if (all) sun_said = (SunNote){0};
    int k = sundial_write(back, &sun_said, n, dirty);
    for (int i = 0; i < k && !all; i++) mark(dirty[i]);
}

static void sun_words(int all)
{
    SunSky k = sun_sky;
    SunNote n = sun_note;
    if (sun_way.at != 0) sundial_later(&k, &n, sun_way.at);
    sun_say(&n, (int)(sun_way.at * 4), all);
}

static void sundial_says(int how) { if (how != SAYS_NOTHING) sun_words(how == SAYS_ALL); }

/* As it goes by. */
static int sun_going(int ms)
{
    SunSky k = sun_sky;
    SunNote n = sun_note;
    sundial_later(&k, &n, sun_way.at);
    if (clock_way.how != SWING_HOME) sundial_clock_at(&k, (sd.sun_civil ? k.clock_hours : k.hours) + clock_way.at / 15.0);
    int yet = sun_plate(&k, ms);
    sun_say(&n, (int)(sun_way.at * 4), 0);
    return yet;
}

/* It comes to its hour from a few before, as long as those are of the same
 * light: from a whole day before, when it is switched on. */
static void sun_comes(void)
{
    float far = starting() ? 360 : 60;
    while (!starting() && far > 4) {
        SunSky k = sun_sky;
        SunNote n = sun_note;
        sundial_later(&k, &n, -far);
        if (sundial_regime(&k) == sundial_regime(&sun_sky)) break;
        far /= 2;
    }
    if (far > 4) swing_roll(&sun_way, -far);
}

static void sundial_draw(void)
{
    still_for[0] = still_for[1] = 0;
    sun_way = clock_way = (Swing){0};
    sun_run = (SunRun){0};
    sun_said = (SunNote){0};
    day_wound = running = words_due = face_due = 0;
    sun_look();
    round_for = sun_day();
    stage_put(still(sundial_regime(&sun_sky) == SUN_NIGHT), PAGE_BG);
    if (starting()) { still(0); still(1); }
    if (arriving()) sun_comes();
    running = sun_way.how != SWING_HOME;
    sun_going(0);
}

static void sundial_update(void)
{
    if (in.second && face_secs() / 60 != sun_minute && face_due != 2) {
        sun_look();
        words_due = face_due = 1;
    }
    if (starting()) return;
    static u8 opening;
    int ms = (in.frames * 16743 + 500) / 1000;
    int moved = swing_step(&sun_way, day_wound, sun_way.how == SWING_ROLLS ? 4 * RUNS : RUNS, ms);
    if (sun_way.how == SWING_HELD) {
        /* Half a day on is half a day back. */
        if (sun_way.at > 180) sun_way.at -= 360;
        if (sun_way.at < -180) sun_way.at += 360;
    }
    moved |= swing_step(&clock_way, 0, 4 * RUNS, ms);
    if (sun_way.how != SWING_HOME || clock_way.how != SWING_HOME || opening) {
        running = 1;
        if (moved || opening) opening = (u8)sun_going(ms);
        return;
    }
    if (running) { running = 0; words_due = face_due = 1; }
    if (words_due) {
        words_due = 0;
        sun_words(0);
    } else if (face_due == 1) {
        face_due = 0;
        sun_plate(&sun_sky, 1000);
    } else if (!face_due) {
        /* And then the other of the two, for the day to be wound. */
        still(0);
        still(1);
        in.rest = AT_REST;
    }
}

/* Another place, or home again: what is said of it, at once; and once that is
 * all, it goes from the hour there was to the one there is there. */
static void sun_elsewhere(int going_by)
{
    static double was;
    if (face_due != 2) was = sun_sky.hours + sun_way.at / 15.0;
    sun_look();
    words_due = 1;
    face_due = 2;
    if (going_by) return;
    face_due = 1;
    float far = (float)((was - sun_sky.hours) * 15.0);
    while (far > 180) far -= 360;
    while (far < -180) far += 360;
    if (far > 1 || far < -1) swing_roll(&sun_way, far);
}

/* Up and down wind the day; with A held they go round the world; and A by
 * itself, or it back again, is the shadow of the clock's own hour. */
static void sundial_keys(void)
{
    static u8 alone, chosen;
    static int held;
    unsigned dir = in.held & (K_UP | K_DOWN);
    day_wound = 0;
    if (in.hit & K_A) alone = 1, held = 0;
    if (in.held & K_A) {
        if (dir) alone = 0;
        held = (in.hit & dir) ? 0 : held + 1;
        if ((dir == K_UP || dir == K_DOWN) && key_repeat(held)) {
            if (away < 0) help_away();
            look_on(dir == K_UP ? 1 : -1);
            sun_elsewhere(1);
            chosen = 1;
        } else if (!dir && chosen) { chosen = 0; sun_elsewhere(0); }
        return;
    }
    if (chosen) { chosen = 0; sun_elsewhere(0); held = -1; }
    if (alone) {
        /* The clock's shadow comes out of the sun's, and goes back into it. */
        float apart = (float)((sun_sky.clock_hours - sun_sky.hours) * 15.0);
        alone = 0;
        sd.sun_civil = !sd.sun_civil;
        save_now();
        sun_look();
        words_due = face_due = 1;
        if (sun_sky.alt > 0) swing_roll(&clock_way, clock_way.at + (sd.sun_civil ? -apart : apart));
        return;
    }
    /* What was held with it does not wind the day, once it is let go. */
    if (held < 0) { if (dir) return; held = 0; }
    if (dir == K_UP || dir == K_DOWN) day_wound = dir == K_UP ? 1 : -1;
    else if ((in.hit & K_B) && away >= 0) { away = -1; sun_elsewhere(0); }
    else if (!face_keys() && (in.hit & K_B)) help_wanted();
}

const Card SUNDIAL_CARD = {sundial_draw, sundial_update, sundial_keys, 0, ON_PAPER, sundial_says};

static long today(void) { return (long)(face_secs() / 86400); }

/* The Moon: as it is held in the sky while it is up, and as at its highest
 * otherwise, or on another day: ↑ and ↓ wind them, as the planets' (flight.h).
 * When it comes up and goes down is worked out once they are still. */
static Flight moon_fly;
static long moon_drawn;          /* the day that is on the screen */
static MoonSky moon_seen;
static u16 moon_turn;            /* as it is held there */
static int moon_those;           /* whose turn it is of its pixels, while it moves */
static MoonNote moon_said;
static int moon_shadow;          /* how much of an eclipse there is to tell of, or -1; and when */
static long long moon_shadow_at;

/* The years the cartridge's clock counts, days from 2000. */
#define MOON_FIRST 0L
#define MOON_LAST 36524L

static long long moon_when(void) { return place_to_utc(&PLACES[sd.place], face_secs()) + (moon_fly.at * 86400 >> 16); }

/* The day it is there, from today. */
static long moon_days(void)
{
    if (!(moon_fly.at & (A_DAY - 1))) return (long)(moon_fly.at / A_DAY);
    long long utc = moon_when();
    return (long)((u32)(utc + place_offset_utc(&PLACES[sd.place], utc) * 60) / 86400) - today();
}

static int moon_still(void) { return moon_fly.how == FLY_STILL && !moon_fly.way; }

static u16 moon_held(void) { return !moon_fly.at && moon_seen.alt > 0 ? moon_seen.lean : 0; }

static int moon_minute(long long utc)
{
    if (utc == NEVER_MOON) return MOON_NEVER;
    return (int)((utc + 30) / 60 + place_offset_utc(&PLACES[sd.place], utc)) % 1440;
}

/* What days it is new and full next, from the one it is shown on: looked for
 * once it is still. */
static void moon_turns(int day, int *renewed, int *full)
{
    static Lunation l EWRAM_BSS;
    static int of = NO_DAY, at, new_on, full_on;
    if (of != day || at != sd.place) {
        of = day;
        at = sd.place;
        lunation_of(day, &PLACES[at], &l);
        new_on = l.on[NEW_MOON] == day ? day : l.on[QUARTERS];
        if (l.on[FULL_MOON] < day) lunation_of(l.on[QUARTERS], &PLACES[at], &l);
        full_on = l.on[FULL_MOON];
    }
    *renewed = new_on;
    *full = full_on;
}

/* It says so, round it or beside it; or not yet: and that is what is said from
 * now on. All of it, or what is new. */
static void moon_say(MoonNote m, int all)
{
    if (all) moon_said = (MoonNote){0};
    if (!all && aside_quiet()) ;
    else if (aside_side() == ASIDE_DAY) {
        int renewed = NO_DAY, full = NO_DAY;
        if (moon_still()) moon_turns((int)(today() + m.days), &renewed, &full);
        beside_moon(back, &m, moon_seen.km, renewed, full);
        aside_mark();
    } else if (aside_side() == ASIDE_TIME) {
        /* What it does next; or of another day, which, and how much there was
         * of it. */
        char day[24], lit[24] = "", *p;
        const char *where = m.place;
        int when = m.next == 1 ? m.rise : m.next == 0 ? m.set : -1;
        if (when >= 0) *w_hour(w_str(lit, m.next ? T("sale ", "rises ") : T("se pone ", "sets ")), when) = 0;
        if (m.days) {
            fmt_day(day, m.year, m.month, m.day, 1);
            for (p = day; *p; p++) { }
            if (m.other_year) *w_num(w_str(p, " "), m.year) = 0;
            *w_str(w_num(lit, m.lit), T(" % de luna", " % moon")) = 0;
            where = day;
        }
        aside_time(face_secs(), where, m.days != 0, lit);
    } else {
        Rect dirty[MOON_LINES];
        int n = moon_write(back, &moon_said, &m, dirty);
        for (int i = 0; i < n && !all; i++) mark(dirty[i]);
    }
    moon_said = m;
}

static void moon_says(int how) { if (how != SAYS_NOTHING) moon_say(moon_said, how == SAYS_ALL); }

static void moon_words(int times)
{
    const Place *p = &PLACES[sd.place];
    MoonNote m = {place_name(p), moon_name(moon_seen.phase), moon_seen.lit};
    DateTime t;
    m.days = (int)moon_drawn;
    if (!m.days) { m.alt = moon_seen.alt; m.az = moon_seen.az; }
    m.minute = (int)(face_secs() % 86400 / 60);
    civil_from_days((int)today(), &t.year, &t.month, &t.day);
    civil_from_days((int)(today() + m.days), &m.year, &m.month, &m.day);
    m.other_year = m.year != t.year;
    m.rise = moon_said.rise;
    m.set = moon_said.set;
    m.next = moon_said.next;
    if (moon_shadow >= 0) { m.eclipse = moon_shadow + 1; m.eclipse_at = moon_minute(moon_shadow_at); }
    if (moon_said.place && (moon_fly.speed > 3 || moon_fly.speed < -3)) {
        /* Too fast to be read: which moon it is, and of what day, by turns. */
        if (moon_those) {
            m.phase = moon_said.phase;
            m.lit = moon_said.lit;
            m.eclipse = moon_said.eclipse;
            m.eclipse_at = moon_said.eclipse_at;
        } else {
            m.days = moon_said.days;
            m.year = moon_said.year;
            m.month = moon_said.month;
            m.day = moon_said.day;
            m.other_year = moon_said.other_year;
        }
    }
    if (!times) { m.rise = m.set = MOON_UNSAID; m.next = -1; }
    else if (times > 0) {
        /* This time that it is up, or the next; or of another day, that day's. */
        long long rise, set;
        int up = m.days ? moon_rise_set(place_to_utc(p, (u32)(today() + m.days) * 86400u), p->lat, p->lon, &rise, &set)
                        : moon_pass(moon_when(), p->lat, p->lon, &rise, &set);
        m.rise = moon_minute(rise);
        m.set = moon_minute(set);
        m.next = m.days ? -1 : !up;
        /* Up or down for days: one of the two is enough to say so. */
        if (up && rise == NEVER_MOON) m.rise = MOON_UNSAID;
        if (!up && rise == NEVER_MOON) m.set = MOON_UNSAID;
    }
    moon_say(m, 0);
}

/* An eclipse is told of a day before, and until its dark is gone. Another day
 * that has one is shown not at this time of it but at that one's. */
static u32 moon_for;             /* the minute that is of */
static void moon_picture(void)
{
    const Place *p = &PLACES[sd.place];
    long long utc = moon_when(), from = utc - 7200, to = utc + 86400;
    moon_drawn = moon_days();
    if (moon_drawn) {
        u32 day = (u32)(today() + moon_drawn);
        from = place_to_utc(p, day * 86400u);
        to = place_to_utc(p, (day + 1) * 86400u);
    }
    moon_shadow = moon_eclipse(from, &moon_shadow_at);
    if (moon_shadow >= 0 && moon_shadow_at >= to) moon_shadow = -1;
    if (moon_shadow >= 0 && moon_drawn && moon_fly.how == FLY_STILL) utc = moon_shadow_at;
    moon_sky(utc, p->lat, p->lon, &moon_seen);
    moon_for = face_secs() / 60;
}

/* To an instant: slowly at the end, for the Earth's shadow to be seen coming
 * over it. */
static void moon_to(long long utc)
{
    long long from = place_to_utc(&PLACES[sd.place], face_secs());
    flight_to(&moon_fly, (s64)((utc - from) * A_DAY / 86400), FLY_SHADOW);
}

/* It has come to rest: on a day, if it is not on one; and if that has an
 * eclipse, the hours there are to it go by as well. */
static void moon_lands(int how)
{
    if (how == FLY_SHADOW) moon_fly.at = (s64)moon_days() * A_DAY;
    moon_picture();
    if (how != FLY_SHADOW && moon_shadow >= 0 && moon_drawn) {
        moon_to(moon_shadow_at);
        moon_picture();
    }
}

/* Held, a moon a second; and from three on, faster and faster. */
static float moon_most(int held)
{
    float v = 30;
    if (moon_fly.how != FLY_HELD) return 1e6f;
    for (int ms = 3000; ms < held && v < 4000; ms += 100) v *= 1.17f;
    return v;
}

static void moon_open(void)
{
    /* Switched on, from a month ago. */
    if (starting()) { moon_fly.at = -29 * A_DAY; flight_to(&moon_fly, 0, FLY_THERE); }
    fill_rect(back, ALL, MOON_PAGE);
    moon_picture();
    moon_turn = moon_held();
    moon_draw(THERE(back), &moon_seen, moon_turn);
    moon_said = (MoonNote){0};
    moon_words(moon_still());
}

static void moon_update(void)
{
    int minute = face_secs() / 60 != moon_for, how = moon_fly.how, gone = 0;
    if (!starting()) {
        s64 now = (s64)today() * A_DAY;
        gone = flight_step(&moon_fly, (in.frames * 16743 + 500) / 1000, moon_most(moon_fly.held),
                           MOON_FIRST * (s64)A_DAY - now, MOON_LAST * (s64)A_DAY - now);
    }
    int still = moon_still(), times = moon_said.rise == MOON_UNSAID && moon_said.set == MOON_UNSAID;
    if (!minute && !gone && moon_turn == moon_held() && !(times && still)) {
        if (still) in.rest = AT_REST;
        return;
    }
    /* What is said goes before the ball: the screen is being read by the time
     * that is over. */
    int turning = moon_turn != moon_held();
    if (minute || gone || turning) {
        if (gone && moon_fly.how == FLY_STILL) moon_lands(how);
        else if (minute || gone) moon_picture();
        /* Round to how it is held there: a third of the way at a time. */
        int left = (short)(moon_held() - moon_turn);
        moon_turn = (u16)(left > -400 && left < 400 ? moon_held() : moon_turn + left / 3);
        int moves = moon_fly.how != FLY_STILL || moon_turn != moon_held();
        moon_draw_part(THERE(back), &moon_seen, moon_turn, !moves ? MOON_ALL : (moon_those ^= 1) ? MOON_THOSE : MOON_THESE);
        moon_words(gone ? 0 : minute && still ? 1 : -1);
        moon_mark(&to_screen);
    } else moon_words(1);
}

/* To the next eclipse from the day that is shown, or that is on its way, but
 * for those of which there is next to nothing to be seen. */
static void moon_to_eclipse(void)
{
    const Place *p = &PLACES[sd.place];
    long long at = place_to_utc(p, (u32)(today() + moon_days() + 1) * 86400u) - 60;
    if (moon_fly.how == FLY_SHADOW) at = place_to_utc(p, face_secs()) + (moon_fly.goal * 86400 >> 16) + 43200;
    int grade;
    do grade = moon_eclipse(at + 60, &at); while (grade == EC_DUSK);
    if (grade < 0) { help_wanted(); return; }
    moon_to(at);
}

static void moon_keys(void)
{
    if (face_keys()) return;
    unsigned dir = in.held & (K_UP | K_DOWN);
    flight_wound(&moon_fly, dir == K_UP ? 1 : dir == K_DOWN ? -1 : 0);
    if ((in.hit & K_A) && moon_fly.at) flight_to(&moon_fly, 0, FLY_THERE);
    if (in.hit & K_B) moon_to_eclipse();
}

const Card MOON_CARD = {moon_open, moon_update, moon_keys, 0, ON_SKY, moon_says};

/* ---- the settings ------------------------------------------------------------------ */

static SettingsUI setui;
static int setui_open;           /* they have been opened, and not closed since */
static int list_stale;

int settings_asked(void) { return scr.mode == MODE_SETTINGS ? setui.row : -1; }

static void settings_card_draw(void)
{
    if (!setui_open) settings_open(&setui);
    setui_open = 1;
    clock_draw();
    form_forget();
    settings_draw(back, &setui, &sd, now_secs, source);
    list_stale = 0;
}

/* Another look for the dial: it alone is drawn again, beside the list. */
static void settings_look(void)
{
    u16 at[HANDS];
    Rect r = {settings_list_rect().x1, settings_list_rect().y0, SCR_W, settings_note_rect().y0};
    apply_look();
    screen_init(&scr, MODE_SETTINGS, theme_now());
    clock_reads();
    clock_wears();
    screen_prerender(plain, &scr);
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
    in.rest = (short)hands_rest();
}

static SetClock editor;
static int set_first;            /* there is no time yet to go back to */
static PlaceUI chooser;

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
        placeui_open(&chooser, &sd, -1);
        go(MODE_PLACES, DISSOLVE);
        break;
    case SET_CITY:
        placeui_open(&chooser, &sd, setui.row - ST_CITY);
        go(MODE_PLACES, DISSOLVE);
        break;
    case SET_SLEEP:
        go(MODE_SLEEP, DISSOLVE);
        break;
    case SET_LOOK:
        save_now();
        settings_look();
        break;
    case SET_PAINT:
        save_now();
        go(MODE_SETTINGS, DISSOLVE);
        break;
    case SET_KEPT:
        save_now();
        list_stale = 1;
        break;
    case SET_HEARD:
        save_now();
        list_stale = 1;
        /* fall through */
    case SET_HEAR:
        chimes_example(setui.row);
        break;
    case SET_MOVED:
        list_stale = 1;
        break;
    }
}

const Card SETTINGS_CARD = {settings_card_draw, settings_card_update, settings_card_keys, 0, ON_PAPER};

/* ---- choosing the place ---------------------------------------------------------------
 *
 * The clock's, or another city's. The map is in the cache, with the clock's
 * place on it, and the other cities, each in its colour; the one under the
 * cursor goes over it, and its rings go out from it all the while. */

static const Rect MAP = {0, 0, SCR_W, PU_MAP_H};
static u32 map_minute;
static int map_zone;             /* the clock's, as of then */
static int map_from;             /* its first row there is */
static Rect ping;                /* where the last rings are */
static ms_t ping_from;
static int ping_wait;            /* passes to the next look at them */
static int list_moved;

static void map_put(void)
{
    int x, y;
    map_minute = now_secs / 60;
    map_zone = sd.rtc_zone;
    map_from = map_top(&PLACES[placeui_place(&chooser)], PU_MAP_H);
    map_draw(cache, 0, PU_MAP_H, map_from, utc_now());
    if (chooser.first) {
        placeui_ask(cache);
        stage_copy(back, cache, MAP);
        return;
    }
    for (int i = 0; i < CITIES; i++) {
        if (sd.city[i] >= PLACE_COUNT) continue;
        map_spot(&PLACES[sd.city[i]], 0, map_from, &x, &y);
        map_dot(cache, MAP, x, y, world_colour(i));
    }
    map_spot(&PLACES[sd.place], 0, map_from, &x, &y);
    map_dot(cache, MAP, x, y, HEX(0xFFFFFF));
    stage_copy(back, cache, MAP);
}

static void ping_put(void)
{
    int x, y;
    stage_copy(back, cache, ping);
    mark(ping);
    map_spot(&PLACES[placeui_place(&chooser)], 0, map_from, &x, &y);
    int px = x >> 8, py = y >> 8;
    ping = rect_clip((Rect){px - MAP_PING, py - MAP_PING, px + MAP_PING + 1, py + MAP_PING + 1}, MAP);
    map_mark(back, ping, x, y, (u32)(in.now - ping_from));
    mark(ping);
    ping_wait = 0;
}

static void places_draw(void)
{
    map_put();
    ping = (Rect){0, 0, 0, 0};
    ping_from = in.now;
    ping_put();
    form_forget();
    placeui_draw(back, &chooser, sd.place, now_secs);
    list_moved = 0;
}

static void places_update(void)
{
    /* The first time, the place under the cursor is where the clock is: once
     * it stops there, so does the night. */
    int minute = now_secs / 60 != map_minute || (sd.rtc_zone != map_zone && !in.held);
    if (list_moved || minute) {
        if (minute || map_top(&PLACES[placeui_place(&chooser)], PU_MAP_H) != map_from) {
            map_put();
            mark(MAP);
        }
        if (list_moved) ping_from = in.now;
        list_moved = 0;
        ping_put();
        placeui_draw(back, &chooser, sd.place, now_secs);
        form_marks();
    } else if ((ping_wait += in.frames) >= 3) ping_put();
}

/* The first time: whether the cartridge can tell what time it is, which is
 * not if it says a year before there was a clock like this. */
static int first_knows(void)
{
    static const DateTime MADE = {2026, 1, 1, 0, 0, 0, 0};
    return source == SOURCE_RTC && now_secs >= civil_to_secs(&MADE);
}

/* It is where the cursor is; and that is it. */
static void first_place(void)
{
    sd.place = (u16)placeui_place(&chooser);
    place_changed();
}

static void first_chosen(void)
{
    first_place();
    sd.hours12 = (u8)place_twelve(&PLACES[sd.place]);
    apply_look();
    /* The alarms that most people want, called what they are in its language. */
    alarm_examples(&alarms, sd.lang);
    if (first_knows()) {
        first_over();
        go(face_mode(), DISSOLVE);
        return;
    }
    set_clock_first();
    go(MODE_SET, DISSOLVE);
}

static void places_keys(void)
{
    int to = placeui_place(&chooser);
    long long utc = utc_now();
    switch (placeui_step(&chooser, in.held, in.hit, sd.place, utc)) {
    case PU_NONE:
        return;
    case PU_MOVED:
        list_moved = 1;
        if (chooser.first) first_place();
        return;
    case PU_BACK:
        if (!chooser.first) break;
        go(MODE_HELLO, DISSOLVE);
        return;
    case PU_TRAVELLED: {
        /* The same instant by the clocks there. */
        int off = place_offset_utc(&PLACES[to], utc), by = (int)((long long)now_secs - utc) / 60;
        sd.place = (u16)to;
        sd.rtc_zone = (short)off;
        time_shift((off - by) * 60);
        rings_anew();
        break;
    }
    case PU_CHOSEN:
        if (chooser.first) { first_chosen(); return; }
        if (chooser.slot >= 0) { world_put(&sd, chooser.slot, to); save_now(); break; }
        if (to == sd.place) break;
        sd.place = (u16)to;
        place_changed();
        break;
    }
    go(MODE_SETTINGS, DISSOLVE);
}

const Card PLACES_CARD = {places_draw, places_update, places_keys, 0, ON_PAPER};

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
    set_field = editor.f.at;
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
    if (editor.secs == set_shown && editor.f.at == set_field) { in.rest = AT_REST; return; }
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
        rings_anew();
        save_now();
    }
    in.frac = clock_tick();
    if (first_start()) first_over();
    go(set_first ? face_mode() : MODE_SETTINGS, DISSOLVE);
    set_first = 0;
}

const Card SET_CARD = {set_draw, set_update, set_keys, 0, ON_PAPER};

/* ---- the first start --------------------------------------------------------------------
 *
 * Which language; then where it is, on the map (places_keys); and then, if
 * the cartridge cannot tell, what time. Its dial sets itself, as the clock's
 * does when it is switched on. With no time to show it is at ten past ten,
 * as in any shop window, and has no date. */

static void hello_hands(u16 at[HANDS])
{
    if (first_knows()) clock_hands(at);
    else dial_angles(&scr.dial, (10 * 60 + 9) * 60 + 36, 0, 0, at);
}

static void hello_open(void)
{
    u16 at[HANDS];
    if (first_knows()) { clock_reads(); clock_wears(); }
    else scr.dial.label = 0;
    screen_prerender(plain, &scr);
    stage_copy(cache, plain, ALL);
    stage_copy(back, plain, ALL);
    hello_hands(at);
    hands_draw(at);
    form_forget();
    hello_draw(back);
}

static void hello_update(void)
{
    u16 at[HANDS];
    if (first_knows()) {
        clock_reads();
        if (shown_secs != worn) clock_dress(clock_wears());
    }
    hello_hands(at);
    hands_move(at);
    in.rest = first_knows() ? (short)hands_rest() : AT_REST;
}

static void hello_keys(void)
{
    switch (hello_step(in.hit)) {
    case HE_OTHER:
        sd.lang = !sd.lang;
        apply_look();
        sd.place = (u16)hello_place();
        place_changed();
        if (first_knows()) clock_dress(clock_wears());
        hello_draw(back);
        form_marks();
        break;
    case HE_CHOSEN:
        placeui_open_first(&chooser, &sd);
        go(MODE_PLACES, DISSOLVE);
        break;
    }
}

const Card HELLO_CARD = {hello_open, hello_update, hello_keys, 0, ON_PAPER};
