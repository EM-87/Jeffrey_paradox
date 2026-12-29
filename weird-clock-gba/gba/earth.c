/* earth.c — the Earth's card (app.h): the world as it is now, and the turning
 * of it (hemisphere.h).
 *
 * It is one ball, seen from over somewhere, and whatever is asked of it, it
 * rolls there: to another way of looking at it, to a city, to the side of it
 * that has come round. And A held, the cross turns it by hand, with the
 * weight Android's has (swing.h): from over you, it is you who goes round it;
 * and where the sun is nailed at one side of it, turning it is winding the
 * day, a degree four minutes, and the hours go with it. Let go of, it comes
 * home, which is now.
 *
 * While anything moves, a picture is the quick one, straight onto the screen,
 * and what is written over the world is gone but for the dots. Then it is
 * drawn once well, some rows a pass, out of sight; and with the names on it,
 * shown. */
#include "app.h"
#include "hw.h"
#include "../src/around.h"
#include "../src/beside.h"
#include "../src/hemisphere.h"
#include "../src/swing.h"

/* What the quick pictures want at hand, in `cache`, which is a dial's without
 * its hands, and there is none here. In `plain`, the world drawn well, and
 * what there is round it. */
typedef struct { Dyes dyes; Dots dots; BallQuick ball; } Quick;
#define QUICK ((Quick *)(void *)cache)
typedef char room_for_it[sizeof(Quick) <= SCR_W * SCR_H * 2 ? 1 : -1];

static Earth now;                /* this minute's, */
static EarthNote note, said;     /* what to write of it, and what there is written */
static City city[CITIES];
static int cities;
static u32 minute;
static int dyed;                 /* the month the dyes are of, or 0 */

/* What moves: the day wound by hand; the world turned from over you, and
 * tipped; how far it is from where it is to be seen from, to the east and to
 * the north; and how large it is, against how large it is to be, in fifths
 * of a pixel. */
enum { DAY, TURNED, TIPPED, EAST, NORTH, SIZE, SWINGS };
static Swing sw[SWINGS];
static const short MOST[SWINGS] = {480, 480, 170, 330, 220, 260};

static Look look;                /* how it is looked at; */
static Look kept;                /* what plain has round it, */
static u8 has_round;             /* if anything */
static u8 round_up;              /* there is that round it on the screen, too */
static u8 loose;                 /* on the screen is a quick one, */
static u8 shown;                 /* as large as that */
static u8 turn;                  /* which rows of it the next is to be of, and which of its edge, */
static u8 stale;                 /* of which so many halves are not as they should be */
static short row;                /* the next of the good one to be drawn; or none, there it is */
#define DRAWN (-1)
#define FAST 40.0f               /* degrees a second */
#define EDGES 2
#define ROWS 14                  /* a pass */

static int way_x, way_y;         /* the cross, while A is held */
static u8 alone;                 /* and whether A is, so far */

/* ---- where it is seen from ------------------------------------------------------- */

static int parallel(float degrees) { return (int)(degrees * (65536 / 360.0f)); }

static void camera(const Earth *e, u32 *lon, int *lat)
{
    hemi_over(e, look, lon, lat);
    *lon += hemi_turn(sw[EAST].at - sw[TURNED].at);
    *lat += parallel(sw[NORTH].at - sw[TIPPED].at);
    if (*lat > 16384) *lat = 16384;
    if (*lat < -16384) *lat = -16384;
}

static int radius(void)
{
    int r = hemi_radius(look) + (int)(sw[SIZE].at * 0.2f);
    return r > 76 ? 76 : r;
}

static Ball ball(const Earth *e)
{
    u32 lon;
    int lat;
    camera(e, &lon, &lat);
    Ball b = hemi_ball(e, lon, lat, radius());
    b.dyes = &QUICK->dyes;
    return b;
}

/* Its map is another every month. */
static void dye(const Ball *b)
{
    if (dyed == now.month) return;
    ball_dye(&QUICK->dyes, b->day, b->night);
    dyed = now.month;
}

/* It is to be seen otherwise: from here on it rolls to that. */
static void roll_to(Look k)
{
    Earth e = hemi_later(&now, sw[DAY].at);
    u32 from, to;
    int low, high, r = radius();
    camera(&e, &from, &low);
    look = k;
    hemi_over(&e, look, &to, &high);
    sw[EAST].rate -= sw[TURNED].rate;
    sw[TURNED] = (Swing){0};
    float far = (float)(int)(from - to) * (360 / 4294967296.0f), up = (float)(low - high) * (360 / 65536.0f) + sw[TIPPED].at;
    if (far > 0.2f || far < -0.2f) swing_roll(&sw[EAST], far);
    if (up > 0.2f || up < -0.2f) swing_roll(&sw[NORTH], up);
    if (r != hemi_radius(look)) swing_roll(&sw[SIZE], (float)(r - hemi_radius(look)) * 5);
}

/* ---- the minute ------------------------------------------------------------------- */

/* The world there is now, where it is looked at. */
static void look_out(void)
{
    minute = face_secs() / 60;
    hemi_sky(&PLACES[place_seen()], time_seen(), sun_now(), &now, &note);
    note.away = place_seen() != sd.place;
    cities = world_any(&sd) ? world_cities(&sd, face_utc(), face_secs(), sun_now(), city) : 0;
}

/* What there is to know of it, beside it: the hour that is large is the one
 * this is a picture of. */
static void write_beside(const EarthNote *n)
{
    static DayNight sky;
    const Place *p = &PLACES[place_seen()];
    if (aside_side() == ASIDE_TIME) {
        char hour[16];
        *w_hour(hour, n->clock) = 0;
        aside_time(face_secs(), n->name, n->away, n->away ? hour : 0);
        return;
    }
    daynight_of(&sky, place_seen(), time_seen());
    long long utc = face_utc();
    BesidePlace b = {
        .name = n->name, .lat = n->lat, .lon = n->lon, .away = n->away,
        .ahead = place_offset_utc(p, utc) - (n->away ? place_offset_utc(&PLACES[sd.place], utc) : 0),
        .solar = n->solar, .clock = n->clock, .solar_ink = HEMI_SOLAR, .clock_ink = HEMI_OFFICIAL,
        .shines = look.view == HEMI_GLOBE && !look.left, .sun = &sky};
    civil_from_secs(time_seen(), &b.t);
    beside_place(back, &b);
    aside_mark();
}

/* All of it, or what is new. */
static void write_down(const EarthNote *n, int all)
{
    if (!all && aside_quiet()) return;
    if (aside_side()) { write_beside(n); return; }
    Rect dirty[HEMI_LINES];
    if (all) said = (EarthNote){0};
    int k = hemi_write(back, &said, n, dirty);
    for (int i = 0; i < k && !all; i++) mark(dirty[i]);
}

static EarthNote note_now(void) { return sw[DAY].at != 0 ? hemi_note_later(&note, sw[DAY].at) : note; }

/* The face, and nothing of what is round it. */
static void mark_face(void)
{
    for (int y = 0; y < SCR_H; y++) mask_add_rect(&to_screen, around_row(y, hemi_rect().x0, hemi_rect().x1));
}

/* ---- on the move --------------------------------------------------------------------- */

/* What there is round it can be there while only the day is wound. */
static int round_may(void)
{
    return sw[EAST].how == SWING_HOME && sw[NORTH].how == SWING_HOME && sw[SIZE].how == SWING_HOME &&
           (!look.ring || sw[TIPPED].how == SWING_HOME);
}

static int is_kept(void) { return has_round && look.view == kept.view && look.left == kept.left && look.ring == kept.ring; }

static void keep_round(void)
{
    hemi_draw_round(plain, look, 0);
    kept = look;
    has_round = 1;
}

/* A picture that is to go on the screen; `back` has no world, while it
 * turns, but only what there is round it. */
static struct {
    Earth e;
    Ball b;
    Look k;
    int around;                      /* what is round it further than that is new; */
    int edge, of;                    /* and of its edge, which rows */
    Rect dirty[HEMI_LINES];
    int lines;                       /* and of what is written */
} next;

static void put(void)
{
    u16 *to = THERE(VRAM);
    const u16 *is = THERE(back);
    if (next.around) hemi_round(to, is, next.around);
    hemi_show(to, is, &QUICK->ball, &next.b, next.edge, next.of);
    hemi_dots(to, &next.e, &next.b, next.k, city, cities, &QUICK->dots);
    for (int i = 0; i < next.lines; i++) around_show(to, is, next.dirty[i]);
}

/* What moved it has said where: before the dots are, they are lifted. */
static void put_down(void)
{
    hemi_lift(THERE(VRAM), &QUICK->dots);
    put();
}

static void picture(void)
{
    next.e = hemi_later(&now, sw[DAY].at);
    next.b = ball(&next.e);
    dye(&next.b);
    next.around = 0;
    const int r = next.b.r;
    if (!loose) {
        /* The first of them: the names go, and the moon. */
        hemi_undress(THERE(back), plain);
        QUICK->dots.n = 0;
        loose = 1;
        round_up = has_round;
        shown = (u8)hemi_radius(kept);
        mark_face();
    }
    int may = round_may();
    if (round_up && !(may && is_kept())) {
        hemi_round(THERE(back), 0, next.around = shown + BALL_AIR);
        round_up = 0;
    } else if (!round_up && may) {
        if (!is_kept()) keep_round();
        hemi_round(THERE(back), plain, next.around = r + BALL_AIR);
        round_up = 1;
    }
    if (r < shown) hemi_round(THERE(back), 0, next.around = r);
    next.k = look;
    next.k.ring = look.ring && round_up;
    /* Going fast, it is seen as fast and not as fine. */
    int fast = r != shown;
    for (int i = 0; i < SIZE; i++) fast |= sw[i].rate > FAST || sw[i].rate < -FAST;
    turn++;
    ball_spin(&QUICK->ball, &next.b, fast ? BALL_COARSE : turn & 1 ? BALL_ODD : BALL_EVEN);
    /* Its edge has another light, some of it a time; or all of it is new. */
    if (look.view == HEMI_HERE || sw[EAST].how != SWING_HOME || sw[NORTH].how != SWING_HOME || sw[TIPPED].how != SWING_HOME)
        stale = EDGES;
    next.of = r != shown ? 1 : EDGES;
    next.edge = r != shown ? 0 : stale ? turn % EDGES : -1;
    if (next.edge >= 0) ball_edge(THERE(back), &next.b, next.edge, next.of);
    if (stale) stale--;
    shown = (u8)r;
    row = 0;
    EarthNote n = note_now();
    next.lines = 0;
    if (!aside_side() && !aside_quiet()) next.lines = hemi_write(back, &said, &n, next.dirty);
    else write_down(&n, 0);
    stage_then(put_down);
}

/* Whether anything has. */
static int moved(void)
{
    int ms = in.frames * 16743 / 1000, by = 0;
    const int ways[SWINGS] = {[DAY] = look.view == HEMI_HERE ? 0 : way_x, [TURNED] = look.view == HEMI_HERE ? way_x : 0, [TIPPED] = way_y};
    for (int i = 0; i < SWINGS; i++) by |= swing_step(&sw[i], ways[i], MOST[i], ms);
    /* Over a pole it goes no further. */
    u32 lon;
    int lat;
    hemi_over(&now, look, &lon, &lat);
    float at = (float)lat * (360 / 65536.0f) + sw[NORTH].at - sw[TIPPED].at;
    if (at > 90 || at < -90) {
        sw[TIPPED].at += at > 90 ? at - 90 : at + 90;
        if ((at > 90) == (sw[TIPPED].rate < 0)) sw[TIPPED].rate = 0;
    }
    return by;
}

/* ---- at rest ---------------------------------------------------------------------------- */

static void dress(void)
{
    Ball b = ball(&now);
    hemi_dress(THERE(back), plain, &now, &b, look, city, cities);
    loose = 0;
    round_up = 1;
}

/* Some more of the good picture; and with the last of it, there it is. */
static void draw_on(void)
{
    if (!row && !is_kept()) {
        keep_round();
        if (look.ring) return;       /* a pass of its own */
    }
    Ball b = ball(&now);
    ball_draw(plain, &b, row, row + ROWS);
    row += ROWS;
    if (row < BALL_ROWS(b.r)) return;
    row = DRAWN;
    dress();
    mark_face();
}

/* ---- the card ------------------------------------------------------------------------------ */

/* It comes rolling: from over you, once round on being switched on, or from
 * a sixth of the way there; where the sun is nailed, from its midnight, or
 * from four hours ago. */
static void come_rolling(void)
{
    if (look.view == HEMI_HERE) swing_roll(&sw[EAST], starting() ? -360 : -60);
    else swing_roll(&sw[DAY], starting() ? note.solar * -0.25f : -60);
}

static void hemisphere_draw(void)
{
    look_out();
    look = hemi_look(&now, sd.hemi_view, !sd.no_ring);
    for (int i = 0; i < SWINGS; i++) sw[i] = (Swing){0};
    way_x = way_y = alone = 0;
    if (arriving()) come_rolling();
    Earth e = hemi_later(&now, sw[DAY].at);
    EarthNote n = hemi_note_later(&note, sw[DAY].at);
    Ball b = ball(&e);
    if (arriving()) dyed = 0;
    dye(&b);
    keep_round();
    fill_rect(back, (Rect){0, 0, SCR_W, SCR_H}, SPACE);
    if (!aside_side()) write_down(&n, 1);
    if (arriving()) {
        ball_spin(&QUICK->ball, &b, BALL_COARSE);
        ball_edge(plain, &b, 0, 1);
        hemi_show(plain, 0, &QUICK->ball, &b, -1, 1);
        hemi_undress(THERE(back), plain);
        QUICK->dots.n = 0;
        hemi_dots(THERE(back), &e, &b, look, city, cities, &QUICK->dots);
        loose = 0;
        round_up = 1;
        row = 0;
    } else {
        ball_draw(plain, &b, 0, SCR_H);
        row = DRAWN;
        dress();
    }
}

/* With the sun, if it stands to one side in the middle, further out than there
 * is anything of the face. The cities' names may be out there as well: they
 * are put where there is room for them without it. */
static void hemisphere_says(int how)
{
    int anew = how == SAYS_ALL;
    if (how == SAYS_NOTHING) {
        int out = 0;
        for (int i = 0; i < cities; i++) {
            Rect w = hemi_word(city[i].slot), top = around_row(w.y0, 0, 0), foot = around_row(w.y1 - 1, 0, 0);
            out |= w.x0 < top.x0 || w.x0 < foot.x0 || w.x1 > top.x1 || w.x1 > foot.x1;
        }
        if (row != DRAWN || loose || !out) return;
        dress();
        mark_face();
        return;
    }
    EarthNote n = note_now();
    write_down(&n, anew);
    if (aside_side() || !round_up) return;
    for (int left = 0; left < 2; left++) {
        Rect r = {left ? hemi_rect().x0 : AROUND_X + AROUND_R + 1, 46, left ? AROUND_X - AROUND_R - 1 : hemi_rect().x1, 130};
        copy_rect(back, plain, r);
        if (!anew) mark(r);
    }
}

static void hemisphere_update(void)
{
    if (in.second && face_secs() / 60 != minute) {
        look_out();
        Look k = hemi_look(&now, sd.hemi_view, !sd.no_ring);
        if (k.left != look.left) roll_to(k);
        if (sw[DAY].how == SWING_HOME) write_down(&note, 0);
        if (row == DRAWN) row = 0;
    }
    if (starting()) return;          /* it is about to come rolling */
    if (moved()) { picture(); return; }
    if (row != DRAWN) draw_on();
    else in.rest = AT_REST;
}

/* Another city, or home again. */
static void elsewhere(void)
{
    look_out();
    roll_to(hemi_look(&now, sd.hemi_view, !sd.no_ring));
    if (sw[DAY].how == SWING_HOME) write_down(&note, 0);
    row = 0;
}

static void hemisphere_keys(void)
{
    static const u8 NEXT[HEMI_VIEWS] = {[HEMI_HERE] = HEMI_GLOBE, [HEMI_GLOBE] = HEMI_NORTH, [HEMI_NORTH] = HEMI_SOUTH, [HEMI_SOUTH] = HEMI_HERE};
    static int held;
    unsigned dir = in.held & (K_UP | K_DOWN);
    way_x = way_y = 0;
    if (in.hit & K_A) alone = 1;
    if (in.held & K_A) {
        way_x = !!(in.held & K_RIGHT) - !!(in.held & K_LEFT);
        way_y = !!(in.held & K_UP) - !!(in.held & K_DOWN);
        if (way_x || way_y) alone = 0;
        held = -1;
        return;
    }
    if (alone) {
        alone = 0;
        sd.hemi_view = NEXT[sd.hemi_view];
        save_now();
        roll_to(hemi_look(&now, sd.hemi_view, !sd.no_ring));
        help_changed();
        return;
    }
    /* What was held with it is not to be a city, once it is let go. */
    if (held < 0) { if (dir) return; held = 0; }
    held = (in.hit & dir) ? 0 : held + 1;
    if (dir == K_UP || dir == K_DOWN) {
        if (!key_repeat(held)) return;
        if (place_seen() == sd.place) help_away();
        look_on(dir == K_UP ? 1 : -1);
        elsewhere();
    } else if (in.hit & K_B) {
        if (place_seen() != sd.place) { look_home(); elsewhere(); }
        else if (look.view == HEMI_NORTH || look.view == HEMI_SOUTH) {
            sd.no_ring = !sd.no_ring;
            save_now();
            roll_to(hemi_look(&now, sd.hemi_view, !sd.no_ring));
        } else help_wanted();
    } else face_keys();
}

const Card HEMI_CARD = {hemisphere_draw, hemisphere_update, hemisphere_keys, 0, ON_SKY, hemisphere_says};
