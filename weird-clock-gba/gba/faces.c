/* faces.c — the clock's card: its six faces, and what is behind START, the
 * settings and the screen that sets the time (app.h). */
#include "app.h"
#include "sprites.h"
#include "../src/daynight.h"
#include "../src/digital.h"
#include "../src/form.h"
#include "../src/helloui.h"
#include "../src/hemisphere.h"
#include "../src/moon.h"
#include "../src/orrery.h"
#include "../src/placeui.h"
#include "../src/setclock.h"
#include "../src/settings.h"
#include "../src/skyevents.h"
#include "../src/sundial.h"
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
 * before and after, the sides the cards beside, START the settings. Whether
 * any was pressed. */
static int face_keys(void)
{
    if (in.hit & (K_L | K_R)) {
        sd.face = (u8)face_beside(sd.face, (in.hit & K_R) ? 1 : -1);
        save_now();
        go(face_mode(), DISSOLVE);
    } else if (in.hit & K_LEFT) go_card(MODE_CALENDAR, FROM_LEFT);
    else if (in.hit & K_RIGHT) go_card(MODE_ALARMS, FROM_RIGHT);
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

const Card CLOCK_CARD = {clock_draw, clock_update, clock_keys, clock_settle, ON_PAPER};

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
    int star = (int)(face_secs() % 480u) * 1000 + (in.frac * 1000 >> 16);
    int n = digital_step(&dg, now, (int)in.now, star, back, dirty);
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
    /* At rest: all of its bars lit, as they are tried; or at nought. */
    static const char *const REST[DSTYLES] = {[DS_SEGMENT] = "888888", [DS_CARD] = "000000",
                                              [DS_ROLLER] = "000000", [DS_LUMITIME] = "000000"};
    const char *rest = starting() ? REST[sd.digital_style] : 0;
    char now[DCELLS + 1], at_rest[DCELLS + 1];
    Rect dirty[DCELLS + 1];
    hhmmss(now, face_secs());
    digital_ask();
    if (rest) { *w_str(at_rest, rest) = 0; if (sd.saver) at_rest[4] = 0; }
    digital_open(&dg, sd.digital_style, theme_now(), rest ? at_rest : now, dg_cities, back);
    digital_note();
    if (!rest) digital_move(dirty);
    while (dg_left) digital_city();
}

static void digital_update(void)
{
    Rect dirty[DCELLS + 1];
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

static void digital_keys(void)
{
    if (in.hit & (K_UP | K_DOWN)) {
        sd.digital_style = (u8)((sd.digital_style + ((in.hit & K_UP) ? DSTYLES - 1 : 1)) % DSTYLES);
        save_now();
        go(MODE_DIGITAL, DISSOLVE);
    } else if (!face_keys() && (in.hit & (K_A | K_B))) help_wanted();
}

const Card DIGITAL_CARD = {digital_draw, digital_update, digital_keys, 0, ON_DIGITS};

/* ---- the four that look at the sky -------------------------------------------------
 *
 * What stands still in each of them is in `plain`, and all of it is worked
 * out once a minute, in which the shadow and the earth move a quarter of a
 * degree.
 *
 * Up and down go round the world on the first two: the sky and the time in
 * some fifty other places, now. Only to look: the clock stays where it is,
 * and so do these when they are come back to. */

static int away = -1;            /* the place looked at, if it is not the clock's */
static u32 sky_minute;           /* the one on the screen */
/* What is not of the place, or the minute, there is now: the words round
 * the face, and the face. The words come first, on their own, and with the
 * button held they are all there is until it is let go: a face takes some
 * ten frames. */
static int words_due, face_due;

void look_home(void) { away = -1; }

static int place_seen(void) { return away >= 0 ? away : sd.place; }

/* The time there. */
static u32 time_seen(void)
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

/* The buttons of both; whether any of them was pressed. */
static int look_keys(void)
{
    static int held;
    unsigned dir = in.held & (K_UP | K_DOWN);
    held = (in.hit & dir) ? 0 : held + 1;
    if (dir == K_UP || dir == K_DOWN) {
        if (!key_repeat(held)) return held > 0;
        if (away < 0) help_away();
        away = place_tour(place_seen(), sd.place, dir == K_UP ? 1 : -1);
        if (away == sd.place) away = -1;
        words_due = 1;
        face_due = held > 0 ? 2 : 1;             /* 2: going by */
        return 1;
    }
    if (face_due == 2) face_due = 1;
    if (!(in.hit & K_B) || away < 0) return 0;
    away = -1;
    words_due = face_due = 1;
    return 1;
}

/* What there is to do this pass: the words, the face, or neither. */
enum { WORDS = 1, FACE = 2 };
static int look_due(void)
{
    if (in.second && face_secs() / 60 != sky_minute) {
        words_due = face_due = 1;
        sky_minute = face_secs() / 60;
    }
    if (words_due) { words_due = 0; return WORDS; }
    if (!face_due) in.rest = AT_REST;
    if (face_due != 1) return 0;
    face_due = 0;
    return FACE;
}

static void look_opened(void)
{
    sky_minute = face_secs() / 60;
    words_due = face_due = 0;
}

static SunNote sun_said;
static u32 sun_still;            /* what plain has: the place, the day and the regime */

static u32 sundial_now(SunSky *k, SunNote *note)
{
    u32 there = time_seen();
    sundial_sky(&PLACES[place_seen()], there, sun_now(), sd.sun_civil, k, note);
    if (away >= 0) note->there = (int)(there % 86400 / 60);
    return (u32)place_seen() << 16 | (u32)k->doy << 2 | (u32)sundial_regime(k);
}

static void sundial_draw(void)
{
    Rect dirty[SUN_LINES];
    SunSky k;
    SunNote note;
    look_opened();
    sun_still = sundial_now(&k, &note);
    sundial_draw_still(back, &k);
    stage_copy(plain, back, sundial_plate_rect());
    sundial_draw_plate(back, 0, cache, &k);
    sun_said = (SunNote){0};
    sundial_write(back, &sun_said, &note, dirty);
}

static void sundial_update(void)
{
    int due = look_due();
    if (!due) return;
    SunSky k;
    SunNote note;
    u32 key = sundial_now(&k, &note);
    if (due == WORDS) {
        Rect dirty[SUN_LINES];
        int n = sundial_write(back, &sun_said, &note, dirty);
        for (int i = 0; i < n; i++) mark(dirty[i]);
        return;
    }
    if (key != sun_still) sundial_draw_still(plain, &k);
    sun_still = key;
    sundial_draw_plate(back, plain, cache, &k);
    mark(sundial_plate_rect());
}

static void sundial_keys(void)
{
    if (look_keys()) return;
    if (in.hit & K_A) {
        sd.sun_civil = !sd.sun_civil;
        save_now();
        words_due = face_due = 1;
    } else if (!face_keys() && (in.hit & K_B)) help_wanted();
}

const Card SUNDIAL_CARD = {sundial_draw, sundial_update, sundial_keys, 0, ON_PAPER};

static EarthNote hemi_said;

static void hemi_now(Earth *e, EarthNote *note)
{
    hemi_sky(&PLACES[place_seen()], time_seen(), sun_now(), sd.hemi_view, e, note);
    note->away = away >= 0;
}

static void hemi_world(const u16 *still, const Earth *e)
{
    City c[CITIES];
    hemi_draw(back, still, e, c, world_cities(&sd, face_utc(), face_secs(), sun_now(), c));
}

static void hemisphere_draw(void)
{
    Rect dirty[HEMI_LINES];
    Earth e;
    EarthNote note;
    look_opened();
    hemi_draw_still(back, sd.hemi_view);
    stage_copy(plain, back, hemi_rect());
    hemi_now(&e, &note);
    hemi_world(0, &e);
    hemi_said = (EarthNote){0};
    hemi_write(back, &hemi_said, &note, dirty);
}

static void hemisphere_update(void)
{
    int due = look_due();
    if (!due) return;
    Earth e;
    EarthNote note;
    hemi_now(&e, &note);
    if (due == WORDS) {
        Rect dirty[HEMI_LINES];
        int n = hemi_write(back, &hemi_said, &note, dirty);
        for (int i = 0; i < n; i++) mark(dirty[i]);
        return;
    }
    hemi_world(plain, &e);
    mark(hemi_rect());
}

static void hemisphere_keys(void)
{
    if (look_keys()) return;
    if (in.hit & K_A) {
        sd.hemi_view = (u8)((sd.hemi_view + 1) % HEMI_VIEWS);
        save_now();
        go(MODE_HEMI, DISSOLVE);
    } else if (!face_keys() && (in.hit & K_B)) help_wanted();
}

const Card HEMI_CARD = {hemisphere_draw, hemisphere_update, hemisphere_keys, 0, ON_SKY};

/* And on the other two they wind the days: as many from today. A day a
 * press, and held, a day a pass, doubling every so many passes up to a
 * most; and A today, wound back the same way: from a day a pass, doubling
 * every three, and slowing to a quarter of what is left, so that it gathers
 * speed and comes in to land. */
typedef struct {
    long days;
    int held;                    /* passes ↑ or ↓ has been held */
    int home;                    /* passes since A, on the way back to today; 0 if not */
    long goal;                   /* or to another day, as many from today */
} Trip;

static long today(void) { return (long)(face_secs() / 86400); }

static void trip_keys(Trip *t, long first, long last, int passes, int most)
{
    unsigned dir = in.held & (K_UP | K_DOWN);
    if (dir == K_UP || dir == K_DOWN) {
        t->home = 0;
        long step = 0;
        if (t->held == 0) step = 1;
        else if (t->held >= 10) {
            int k = (t->held - 10) / passes;
            step = 1L << (k > most ? most : k);
        }
        t->held++;
        t->days += dir == K_UP ? step : -step;
        if (today() + t->days > last) t->days = last - today();
        if (today() + t->days < first) t->days = first - today();
    } else t->held = 0;
    if ((in.hit & K_A) && t->days) { t->home = 1; t->goal = 0; }
    if (t->home && !dir && !starting()) {
        long left = t->days < t->goal ? t->goal - t->days : t->days - t->goal;
        long speed = 1L << (t->home / 3 > 13 ? 13 : t->home / 3);
        long landing = (left + 3) / 4;
        long step = speed < landing ? speed : landing;
        t->days += t->days > t->goal ? -step : step;
        t->home = t->days != t->goal ? t->home + 1 : 0;
    }
}

/* The Moon: as it is held in the sky while it is up, and as at its highest
 * otherwise, or on another day. A picture of it takes some six frames, and
 * so many a second are to be seen while it turns or the days go by; when
 * they no longer do it is worked out when it comes up and goes down. */
static Trip moon_trip;
static long moon_drawn;          /* the day that is on the screen */
static MoonSky moon_seen;
static u16 moon_turn;            /* as it is held there */
static MoonNote moon_said;
static int moon_shadow;          /* how much of an eclipse there is to tell of, or -1; and when */
static long long moon_shadow_at;

/* The years the cartridge's clock counts, days from 2000. */
#define MOON_FIRST 0L
#define MOON_LAST 36524L

static long long moon_when(void) { return place_to_utc(&PLACES[sd.place], face_secs()) + (long long)moon_trip.days * 86400; }

static u16 moon_held(void) { return !moon_trip.days && moon_seen.alt > 0 ? moon_seen.lean : 0; }

static int moon_minute(long long utc)
{
    if (utc == NEVER_MOON) return MOON_NEVER;
    return (int)((utc + 30) / 60 + place_offset_utc(&PLACES[sd.place], utc)) % 1440;
}

static int moon_words(int times, Rect *dirty)
{
    const Place *p = &PLACES[sd.place];
    MoonNote m = {place_name(p), moon_name(moon_seen.phase), moon_seen.lit};
    DateTime t;
    m.days = (int)moon_trip.days;
    if (!m.days) { m.alt = moon_seen.alt; m.az = moon_seen.az; }
    m.minute = (int)(face_secs() % 86400 / 60);
    civil_from_days((int)today(), &t.year, &t.month, &t.day);
    civil_from_days((int)(today() + m.days), &m.year, &m.month, &m.day);
    m.other_year = m.year != t.year;
    m.rise = moon_said.rise;
    m.set = moon_said.set;
    m.next = moon_said.next;
    if (moon_shadow >= 0) { m.eclipse = moon_shadow + 1; m.eclipse_at = moon_minute(moon_shadow_at); }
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
    return moon_write(back, &moon_said, &m, dirty);
}

/* An eclipse is told of a day before, and until its dark is gone. Another day
 * that has one is shown not at this time of it but at that one's. */
static void moon_picture(void)
{
    const Place *p = &PLACES[sd.place];
    long long utc = moon_when(), from = utc - 7200, to = utc + 86400;
    if (moon_trip.days) {
        u32 day = (u32)(today() + moon_trip.days);
        from = place_to_utc(p, day * 86400u);
        to = place_to_utc(p, (day + 1) * 86400u);
    }
    moon_shadow = moon_eclipse(from, &moon_shadow_at);
    if (moon_shadow >= 0 && moon_shadow_at >= to) moon_shadow = -1;
    if (moon_shadow >= 0 && moon_trip.days) utc = moon_shadow_at;
    moon_sky(utc, p->lat, p->lon, &moon_seen);
    moon_drawn = moon_trip.days;
    sky_minute = face_secs() / 60;
}

static void moon_open(void)
{
    Rect dirty[MOON_LINES];
    /* Switched on, from a month ago. */
    if (starting()) { moon_trip.days = -29; moon_trip.home = 1; }
    fill_rect(back, ALL, MOON_PAGE);
    moon_picture();
    moon_turn = moon_held();
    moon_draw(back, &moon_seen, moon_turn);
    moon_said = (MoonNote){0};
    moon_words(!moon_trip.home, dirty);
}

static void moon_update(void)
{
    int minute = face_secs() / 60 != sky_minute, gone = moon_trip.days != moon_drawn;
    int still = !moon_trip.home && !(in.held & (K_UP | K_DOWN));
    int times = moon_said.rise == MOON_UNSAID && moon_said.set == MOON_UNSAID;
    if (!minute && !gone && moon_turn == moon_held() && !(times && still)) {
        if (still) in.rest = AT_REST;
        return;
    }
    Rect dirty[MOON_LINES];
    int n = 0;
    if (minute || gone || moon_turn != moon_held()) {
        if (minute || gone) moon_picture();
        /* Round to how it is held there: a third of the way at a time. */
        int left = (short)(moon_held() - moon_turn);
        moon_turn = (u16)(left > -400 && left < 400 ? moon_held() : moon_turn + left / 3);
        moon_draw(back, &moon_seen, moon_turn);
        mark(moon_rect());
        n = moon_words(gone ? 0 : minute && still ? 1 : -1, dirty);
    } else n = moon_words(1, dirty);
    for (int i = 0; i < n; i++) mark(dirty[i]);
}

/* To the next eclipse from the day that is shown, or that is on its way, but
 * for those of which there is next to nothing to be seen. */
static void moon_to_eclipse(void)
{
    const Place *p = &PLACES[sd.place];
    long after = moon_trip.home ? moon_trip.goal : moon_trip.days;
    long long at = place_to_utc(p, (u32)(today() + after + 1) * 86400u) - 60;
    int grade;
    do grade = moon_eclipse(at + 60, &at); while (grade == EC_DUSK);
    if (grade < 0) { help_wanted(); return; }
    moon_trip.goal = (long)((at + place_offset_utc(p, at) * 60) / 86400) - today();
    moon_trip.home = 1;
}

static void moon_keys(void)
{
    if (face_keys()) return;
    if (in.hit & K_B) moon_to_eclipse();
    trip_keys(&moon_trip, MOON_FIRST, MOON_LAST, 24, 2);
}

const Card MOON_CARD = {moon_open, moon_update, moon_keys, 0, ON_SKY};

/* The planets. */
static Trip orr_trip;
static long orr_drawn;
static OrreryDate orr_said;
static Rect orr_at[ORRERY_PARTS];    /* where the bodies are drawn */
/* The Gregorian calendar carried back, and kept within the years 1 to 2999,
 * Standish's table's. */
#define ORR_FIRST (-730119L)     /* 0001-01-01, days from 2000 */
#define ORR_LAST (365242L)       /* 2999-12-31 */

static int orrery_put(Rect *dirty, int first)
{
    sky_minute = face_secs() / 60;
    orr_drawn = orr_trip.days;
    long day = today() + orr_trip.days;
    OrrerySky s;
    orrery_sky(place_to_utc(&PLACES[sd.place], face_secs()) + (long long)orr_trip.days * 86400, &s);
    OrreryDate d;
    civil_from_days((int)day, &d.year, &d.month, &d.day);
    d.wday = civil_weekday((int)day);
    d.offset = orr_trip.days;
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
    /* Switched on, from a year ago: once round for us, and here. */
    if (starting()) { orr_trip.days = -365; orr_trip.home = 1; }
    orrery_draw_still(back);
    stage_copy(plain, back, orrery_rect());
    orr_said = (OrreryDate){0};
    orrery_put(dirty, 1);
}

static void orrery_update(void)
{
    if (face_secs() / 60 == sky_minute && orr_trip.days == orr_drawn) {
        if (!orr_trip.home) in.rest = AT_REST;
        return;
    }
    Rect dirty[ORRERY_LINES];
    int n = orrery_put(dirty, 0);
    for (int i = 0; i < n; i++) mark(dirty[i]);
}

/* Held, to some twenty years a pass, which is some three frames: a month in
 * three seconds, a century in six. */
static void orrery_keys(void)
{
    if (face_keys()) return;
    trip_keys(&orr_trip, ORR_FIRST, ORR_LAST, 8, 13);
    if (in.hit & K_B) help_wanted();
}

const Card ORRERY_CARD = {orrery_open, orrery_update, orrery_keys, 0, ON_NIGHT};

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
