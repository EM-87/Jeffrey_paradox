/* planets.c — the planets' card (app.h): their sky, wound through time with
 * the weight that has (flight.h), what they sing meanwhile (song.h), and
 * what there is to be seen and heard when they come into tune, or into a
 * line. */
#include "app.h"
#include "hw.h"
#include "sound.h"
#include "../src/flight.h"
#include "../src/organ.h"
#include "../src/orrery.h"

/* From Kepler's day of Creation, or so, to the year 3000: days from 2000. */
#define FIRST_DAY (-2189000L)
#define LAST_DAY 365242L

static Flight fly;
static u32 minute_seen;
static OrrerySky sky;
static OrreryDate said;
static Rect bodies[ORRERY_PARTS];    /* where they are drawn */
static int going_to;                 /* the chord it was sent to, + 1 */

static int today(void) { return (int)(face_secs() / 86400); }
static long long now_utc(void) { return place_to_utc(&PLACES[sd.place], face_secs()); }
static long long in_secs(s64 days) { return (long long)(days * 86400 >> 16); }

/* ---- what they sing -------------------------------------------------------------- */

#define ARRIVED 1600                 /* ms it goes on for once the sky is still */
#define IN_TUNE 9000                 /* and in a chord */
static Song song;
static int sings;                    /* ms that it is yet to; or 0 */
static int unasked;                  /* nobody has touched it: it goes round by itself, on being switched on */
static short lit[PIPES + 1];         /* how bright their rings are, of 256; and the Sun */
static u8 drawn[PIPES + 1];          /* and are drawn, of LIGHTS */
#define LIGHTS 8
/* Of `cache`, which is a dial's without its hands, and there is none here:
 * the church first, and then the pixels that are lit. */
#define CHURCH ((short *)(void *)cache)
#define TRACE ((u32 *)(void *)(cache + (ECHO_ROOM + 1) / 2 * 2))
typedef char room_for_both[(ECHO_ROOM + 1) / 2 * 2 + ORRERY_TRACE * 2 <= SCR_W * SCR_H ? 1 : -1];
static u16 ends[LIT_RINGS + 1];
static unsigned lined;               /* those that were in a line */
/* The same, as the picture counts them. */
static const u8 BODY[PIPES + 1] = {OR_SATURN, OR_JUPITER, OR_MARS, OR_EARTH, OR_VENUS, OR_MERCURY, OR_SUN};

/* Their song is of whoever winds them. */
static int loudness(void) { return unasked ? 0 : planets_loud(); }

static void sing(int ms, int moved)
{
    if (moved) {
        Part p;
        float pace = fly.speed < 0 ? -fly.speed : fly.speed;
        song_at(&song, sky.day, pace, ms, SING_ALL, &p);
        int loud = loudness();
        if (loud) {
            if (!sound_singing()) sound_church(CHURCH);
            p.loud = (short)(p.loud * 3 / 4 * loud >> 8);
            sound_sing(&p);
        }
        sings = song.chord >= 0 ? IN_TUNE : ARRIVED;
        if (fly.how == FLY_STILL) sound_sung(sings);
    } else if (sings) {
        sings = sings > ms ? sings - ms : 0;
        if (!sings) sound_sung(0);
    }
}

/* Up fast, and down as an ember goes. Whether any is to be drawn anew. */
static int lights(int ms)
{
    int any = 0;
    for (int i = 0; i <= PIPES; i++) {
        int to = !sings ? 0 : i < PIPES ? song.share[i] : song.chord >= 0 ? 256 : 0, by = to - lit[i];
        by = by * ms / (ms + (by > 0 ? 160 : 600));
        lit[i] = (short)(by ? lit[i] + by : to);
        any |= (lit[i] * LIGHTS + 128) >> 8 != drawn[i];
    }
    return any;
}

/* They fall into a line as they go by slowly, or as they stop: a glass for
 * each of them. */
static void line_up(void)
{
    int n = 0, slow = fly.speed < 40 && fly.speed > -40;
    if (!slow) { lined = 0; return; }
    if (sky.aligned & ~lined) {
        for (int b = 0; b < 8; b++) n += sky.aligned >> b & 1;
        int loud = loudness();
        if (loud) sound_glasses(n, 0, 95, loud);
    }
    lined = sky.aligned;
}

/* Nobody is to be in the church by the time there is a dial there. */
void planets_leave(void)
{
    if (beyond()) { beyond_leave(); fly = (Flight){0}; }
    flight_wound(&fly, 0);
    sound_unsung();
    while (sound_singing()) {}
    sings = 0;
    for (int i = 0; i <= PIPES; i++) lit[i] = 0;
}

/* ---- the picture ------------------------------------------------------------------- */

static int write(Rect *dirty)
{
    OrreryDate d;
    long long local = (long long)face_secs() + in_secs(fly.at);
    int day = (int)((local + 86400LL * 4000000) / 86400) - 4000000;
    history_from_days(day, &d.year, &d.month, &d.day);
    d.wday = civil_weekday(day);
    d.offset = day - today();
    d.aligned = sky.aligned;
    d.here = song.chord >= 0 && fly.how == FLY_STILL;
    d.chord = d.here ? song.chord + 1 : fly.how == FLY_CHORD ? going_to : 0;
    return orrery_write(back, &said, &d, dirty);
}

static void look(void)
{
    minute_seen = face_secs() / 60;
    orrery_sky(now_utc() + in_secs(fly.at), &sky);
}

static void calendar(void)
{
    Rect dirty[ORRERY_LINES];
    for (int i = 0; i <= PIPES; i++) lit[i] = drawn[i] = 0;
    song.chord = -1;
    orrery_draw_still(back);
    stage_copy(plain, back, orrery_rect());
    orrery_trace(plain, TRACE, ends);
    said = (OrreryDate){0};
    look();
    lined = sky.aligned;
    orrery_draw(back, &sky, bodies);
    write(dirty);
}

static void orrery_open(void)
{
    if (beyond()) { beyond_draw(); return; }
    /* Switched on, from a year ago: once round for us, and here. */
    if (starting()) { fly.at = -365LL * A_DAY; flight_to(&fly, 0, FLY_THERE); unasked = 1; }
    calendar();
}

/* ---- its ends ------------------------------------------------------------------------- */

/* How far from today, and what there is to be seen there. */
static s64 end(int side) { return ((side < 0 ? FIRST_DAY : LAST_DAY) - (s64)today()) * A_DAY; }
void planets_at_end(int side, OrrerySky *s) { orrery_sky(now_utc() + in_secs(end(side)), s); }

/* Held against one, or pressed again at it, it goes on (beyond.c). */
static int leaves(void)
{
    int way = fly.way, run = fly.held >= HOLDS;
    if (!way || fly.how != FLY_STILL || fly.at != end(way)) return 0;
    if (!run && (way > 0 ? fly.goal <= fly.at : fly.goal >= fly.at)) return 0;
    short rings[8] = {0};
    for (int i = 0; i < PIPES; i++) rings[BODY[i]] = lit[i];
    beyond_go(way, run, rings, lit[PIPES]);
    sings = 0;
    return 1;
}

/* And here it is again: on its way to today, or on, if it is held. */
static void comes_back(void)
{
    int way, home = beyond_home(&way);
    fly = (Flight){.at = end(beyond_side())};
    if (home) flight_to(&fly, 0, FLY_THERE);
    else if (way) { fly.way = (signed char)way; fly.held = HOLDS; fly.how = FLY_HELD; }
    calendar();
    mark_all();
}

static void orrery_update(void)
{
    int ms = (in.frames * 16743 + 500) / 1000, moved = 0, still;
    if (beyond()) {
        if (!beyond_update()) comes_back();
        return;
    }
    if (!starting()) {
        moved = flight_step(&fly, ms, flight_centuries(fly.held), end(-1), end(1));
        if (!moved && leaves()) return;
    }
    still = fly.how == FLY_STILL && !fly.way;
    int minute = face_secs() / 60 != minute_seen;
    if (moved || minute) look();
    sing(ms, moved);
    if (moved) line_up();
    int glow = lights(ms);
    if (!moved && !minute && !glow) {
        if (still && !sings) {
            in.rest = AT_REST;
            for (int i = 0; i <= PIPES; i++) if (lit[i]) in.rest = 0;
        } else in.rest = 2;
        return;
    }
    /* They leave where they were, their rings are lit, and they are drawn
     * again: and nothing else is touched. */
    Rect were[ORRERY_PARTS];
    for (int i = 0; i < ORRERY_PARTS; i++) stage_copy(back, plain, were[i] = bodies[i]);
    Rect all = {0, 0, 0, 0};
    static int whose;                /* two rings at a time, by turns: each is as many pixels as all the rest */
    for (int k = 0, n = 0; glow && k <= PIPES && n < 2; k++) {
        int i = whose, to = (lit[i] * LIGHTS + 128) >> 8;
        whose = whose == 0 ? PIPES : whose - 1;
        if (to == drawn[i]) continue;
        n++;
        drawn[i] = (u8)to;
        Rect r = orrery_lit_rect(BODY[i]);
        if (i < PIPES) orrery_light(plain, back, TRACE, ends, BODY[i], to * 256 / LIGHTS);
        else {
            orrery_light_sun(plain, to * 256 / LIGHTS);
            stage_copy(back, plain, r);
        }
        all = rect_union(all, r);
    }
    if (!rect_empty(all)) mark(all);
    orrery_draw(back, &sky, bodies);
    for (int i = 0; i < ORRERY_PARTS; i++) {
        /* Most have moved less than what they take. */
        if (!rect_empty(rect_clip(were[i], bodies[i]))) mark(rect_union(were[i], bodies[i]));
        else { mark(were[i]); mark(bodies[i]); }
    }
    Rect dirty[ORRERY_LINES];
    int n = write(dirty);
    for (int i = 0; i < n; i++) mark(dirty[i]);
}

/* ---- the buttons ---------------------------------------------------------------------- */

/* To the chord after this moment, or after the one it is on its way to. */
static void to_a_chord(void)
{
    s64 after = sky.day;
    if (fly.how == FLY_CHORD && going_to) after = song_chord(going_to - 1);
    going_to = song_chord_after(after) + 1;
    /* Its day by the planets' time is not quite ours. */
    s64 day = song_chord(going_to - 1);
    long long utc = in_secs(day + A_DAY / 2);
    OrrerySky s;
    orrery_sky(utc, &s);
    utc -= in_secs(s.day - day);
    flight_to(&fly, (s64)((utc - now_utc()) * A_DAY / 86400), FLY_CHORD);
}

static void orrery_keys(void)
{
    if (face_keys()) return;
    if (beyond()) { beyond_keys(); return; }
    unsigned dir = in.held & (K_UP | K_DOWN);
    if (dir | (in.hit & (K_A | K_B))) unasked = 0;
    flight_wound(&fly, dir == K_UP ? 1 : dir == K_DOWN ? -1 : 0);
    if (in.hit & K_A) { if (fly.at) flight_to(&fly, 0, FLY_THERE); else help_wanted(); }
    if (in.hit & K_B) to_a_chord();
}

const Card ORRERY_CARD = {orrery_open, orrery_update, orrery_keys, 0, ON_NIGHT};
