/* beyond.c — the planets' card past either end of its calendar (app.h): all
 * the time there is, by stops (src/deeptime.h), with its sky and what befell
 * at each (src/deepsky.h), and what is told of it (src/deepsays.h).
 *
 * The disc is the calendar's, which goes to the left as the calendar is left
 * behind, for the words to be beside it, and comes back with it. All of it
 * is drawn again for anything that moves in it; and once the road is at rest
 * and its story over, nothing is drawn at all. */
#include "app.h"
#include "frame.h"
#include "hw.h"
#include "sound.h"
#include "sprites.h"
#include "../src/around.h"
#include "../src/deepsays.h"
#include "../src/deepsky.h"
#include "../src/flight.h"

/* Of `cache`: the organ's church was there, and it is silent out here. */
#define ROOM ((DeepRoom *)(void *)cache)
typedef char room_for_it[sizeof(DeepRoom) <= sizeof cache ? 1 : -1];

#define COMES 8                      /* of a share, each ms: a world comes near in half a second, */
#define GOES 14                      /* and goes in a third of one */
#define ANEW 420                     /* ms from which a story is told again: the world is there already */
#define SETTLES 5                    /* pictures after it is over: the world is painted a quarter at a time */
#define TOLD_AT 250                  /* ms until the first line of it comes, */
#define TOLD_EVERY 90                /* the next, */
#define TOLD_IN 150                  /* and what each takes */
#define LEVELS 8                     /* that a line is seen by */

static u8 on, homeward, asked;
static DeepRoad road;
static int at, drawn_at;             /* where on it, Q16; and in the picture there is */
static int cx;                       /* the middle of its disc */
static u32 turn[OR_BODIES];          /* the sky at that end of the calendar */
static int side;                     /* and which end */
static int stop, since, near, told, settling;            /* deepsky.h's DeepScene */
static short lit[8], sun_lit;
EWRAM_BSS static DeepSaid said;
static u8 seen[DEEP_LINES];          /* of each of its lines, of LEVELS */
static int heard_for, fades;         /* ms that this one has been told for; and of the last one, to be gone */
EWRAM_BSS static char counted[DEEP_WHEN];            /* when it was, as it is written */
static short held;                   /* ms that ↑ or ↓ has been */

int beyond(void) { return on; }

/* Whichever end of the calendar it is on the side of, the planets are as they
 * are there. */
static void side_is(int which)
{
    OrrerySky s;
    planets_at_end(which, &s);
    side = which;
    for (int b = 0; b < OR_BODIES; b++) turn[b] = s.turn[b];
}

void beyond_go(int way, int running, const short rings[8], int sun)
{
    /* Nobody is to be in the church by the time there is something else. */
    sound_unsung();
    while (sound_singing()) {}
    on = 1;
    homeward = 0;
    road = (DeepRoad){0};
    if (running) road_run(&road, way); else road_step_on(&road, way);
    held = running ? HOLDS : 0;
    side_is(way);
    at = drawn_at = 0;
    cx = AROUND_X;
    stop = since = near = told = settling = 0;
    for (int b = 0; b < 8; b++) lit[b] = rings[b];
    sun_lit = (short)sun;
    said.stop = 0;
    said.lines = 0;
    counted[0] = 0;
    asked = 0;
    deep_room(ROOM);
    /* What is written round the calendar's goes. */
    for (int y = 0; y < SCR_H; y++) {
        int d = y < DEEP_Y ? DEEP_Y - 1 - y : y - DEEP_Y, n = d < DEEP_EDGE ? (int)isqrt((u32)(DEEP_EDGE * DEEP_EDGE - d * d)) : 0;
        fill_rect(back, (Rect){0, y, cx - n, y + 1}, PAGE_BG);
        fill_rect(back, (Rect){cx + n, y, SCR_W, y + 1}, PAGE_BG);
    }
    mark_all();
}

void beyond_leave(void) { on = 0; }

/* ---- the picture ----------------------------------------------------------------------- */

static void picture(int went_on)
{
    int was = cx;
    cx = AROUND_X - deep_aside(at);
    /* It has gone round by so much since the last one, if that was not at
     * the other end of the road. */
    int by = at - drawn_at, swept = by < 8 * A_STOP && by > -8 * A_STOP ? (int)((s64)by * 83231 >> 16) : 0;
    DeepScene k = {.s = at, .turn = turn, .cx = cx, .was = was, .swept = went_on ? swept : 0,
                   .stop = stop, .since = since, .near = near, .told = told, .sun_lit = sun_lit};
    for (int b = 0; b < 8; b++) k.lit[b] = lit[b];
    deep_picture(back, ROOM, &k);
    drawn_at = at;
    Ball disc = {.cx = cx, .cy = DEEP_Y, .r = DEEP_EDGE - BALL_AIR};
    ball_mark(&disc, &to_screen);
    if (was != cx) { disc.cx = was; ball_mark(&disc, &to_screen); }
}

/* The whole card anew, wherever on the road it is. */
void beyond_draw(void)
{
    fill_rect(back, (Rect){0, 0, SCR_W, SCR_H}, PAGE_BG);
    deep_room(ROOM);
    said.stop = 0;
    said.lines = 0;
    counted[0] = 0;
    for (int i = 0; i < SETTLES; i++) picture(0);
}

/* The words: what the nearest stop is called, as it comes near; and once it
 * is got to, what is told of it. */
static void words(int ms, int moved)
{
    int here = deep_nearest(at), there = deep_beside(at);
    Rect took[2];
    if (here != said.stop) {
        for (int i = 0; i < said.lines; i++) if (seen[i]) mark(deep_line(back, &said, i, 0));
        deep_set(&said, here);
        for (int i = 0; i < DEEP_LINES; i++) seen[i] = 0;
        heard_for = fades = 0;
    }
    if (stop && !moved) heard_for += ms;
    else if (heard_for) { heard_for = 0; fades = LEVELS; }
    if (moved && fades) fades = fades > 3 ? fades - 3 : 0;
    int name = (there * deep_nearness(at) >> 12) * LEVELS + ALL_OF / 2;
    for (int i = 0; i < said.lines; i++) {
        int to = name >> 12;
        if (i >= said.names) {
            to = (heard_for - TOLD_AT - TOLD_EVERY * (i - said.names)) * LEVELS / TOLD_IN;
            to = to < 0 ? 0 : to > LEVELS ? LEVELS : to;
            if (!heard_for) to = seen[i] < fades ? seen[i] : fades;
        }
        if (to == seen[i]) continue;
        seen[i] = (u8)to;
        mark(deep_line(back, &said, i, to * 256 / LEVELS));
    }
    int when = (there * LEVELS + ALL_OF / 2) >> 12;
    if (when ? deep_counter(back, at, when * 256 / LEVELS, counted, took) : counted[0] > 1) {
        if (!when) deep_counter(back, 0, 0, counted, took);
        mark(took[0]);
        mark(took[1]);
    }
}

/* All that is told has been. */
static int words_out(void)
{
    for (int i = 0; i < said.lines; i++) if (seen[i] < LEVELS) return 0;
    return 1;
}

/* ---- what is heard ------------------------------------------------------------------------ */

static void sounds(int what)
{
    int loud = planets_loud();
    u32 now = cycles() + SOUND_LAG;
    if (!loud) return;
    switch (what) {
    case DEEP_BLOW: sound_now(SND_BLOW, loud * 5 / 8); break;
    case DEEP_GREAT_BLOW:
        sound_now(SND_BLOW, loud);
        sound_at(SND_BLOW, loud / 2, now + 190 * 16780, 1, 0);
        break;
    case DEEP_GLASS: sound_now(SND_QUARTER_2, loud * 3 / 4); break;
    case DEEP_GLASSES:
        sound_at(SND_HALF, loud * 5 / 8, now, 1, 0);
        sound_at(SND_QUARTER_1, loud * 5 / 8, now + 110 * 16780, 1, 0);
        sound_at(SND_QUARTER_2, loud * 5 / 8, now + 220 * 16780, 1, 0);
        break;
    case DEEP_LOW: sound_now(SND_GONG, loud * 5 / 8); break;
    }
}

/* ---- a pass ----------------------------------------------------------------------------------- */

int beyond_update(void)
{
    int ms = (in.frames * 16743 + 500) / 1000, was = at, before = near, then = since;
    if (ms > 100) ms = 100;
    int moved = road_step(&road, ms), way = road.at > (float)was / A_STOP ? 1 : -1;
    at = road_at(&road);
    if (!at && road_still(&road)) { on = 0; return 0; }
    if ((at < 0 ? -1 : 1) != side) side_is(-side);
    /* Each stop gone by is a tooth of it. */
    if (moved && (way > 0 ? at >> 16 != was >> 16 : (at + A_STOP - 1) >> 16 != (was + A_STOP - 1) >> 16)) click(1);
    if (road_still(&road)) {
        if (stop != at >> 16) {
            stop = at >> 16;
            since = then = near = 0;
            hints_none();
        }
        near += ms * COMES;
        if (near > ALL_OF) near = ALL_OF;
    } else if (stop) {
        near -= ms * GOES;
        if (near <= 0) {
            told = since >= deep_lasts(stop) ? stop : 0;
            stop = near = 0;
        }
    }
    int lasts = stop ? deep_lasts(stop) : 0, glows = 0;
    if (stop && since < lasts) {
        since += ms;
        if (since >= lasts) { since = lasts; settling = SETTLES; }
        if (road_still(&road)) sounds(deep_heard(stop, then, since));
    }
    for (int b = 0; b < 8; b++) { glows |= lit[b]; lit[b] = (short)(lit[b] * 300 / (300 + ms)); }
    glows |= sun_lit;
    sun_lit = (short)(sun_lit * 300 / (300 + ms));
    /* Once there is room for them beside it. */
    if (!asked && cx < AROUND_X - DEEP_ASIDE * 3 / 4) { asked = 1; help_beyond(); }
    /* The words first: as they go the disc comes back, over where they were. */
    words(ms, moved);
    if (moved || since != then || near != before || glows || settling) {
        picture(moved);
        if (settling) settling--;
    }
    if (road_still(&road) && since >= lasts && near == ALL_OF && !settling && words_out()) in.rest = AT_REST;
    return 1;
}

int beyond_home(int *way)
{
    *way = homeward ? 0 : in.held & K_UP ? 1 : in.held & K_DOWN ? -1 : 0;
    return homeward;
}
int beyond_side(void) { return side; }

void beyond_keys(void)
{
    int dir = in.held & K_UP ? 1 : in.held & K_DOWN ? -1 : 0;
    if (in.hit & (K_UP | K_DOWN)) {
        held = 0;
        homeward = 0;
        road_step_on(&road, dir);
    } else if (dir) {
        if (held < HOLDS) held = (short)(held + in.frames * 17);
        if (held >= HOLDS && road.way != dir && !homeward) road_run(&road, dir);
    } else if (road.way) road_let_go(&road);
    if (in.hit & K_A) { homeward = 1; road_home(&road); }
    if (in.hit & K_B && stop && road_still(&road)) { since = ANEW; settling = 0; }
}
