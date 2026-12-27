/* party.c — the last night of a year (src/newyear.h) over whatever face the
 * clock has, and its rehearsal on any other day (app.h).
 *
 * What falls is sprites, of the console's own, and so is all of it on the
 * faces with no hands, which never know. On a dial the grapes stand where the
 * numerals do and the snow lies behind the hands: they are drawn into the
 * cache, each when it changes and only there, over what the bare dial in
 * `plain` has, and the hands are put back on top.
 *
 * It goes by the time the card shows, wound hands and all. A grape comes and
 * goes a step at a time whatever that does, so that a clock that is opened
 * at five to twelve has them come up round the dial one after another. */
#include "app.h"
#include "frame.h"
#include "hw.h"
#include "sound.h"
#include "sprites.h"
#include "../src/newyear.h"
#include "../src/nighttab.h"
#include "../src/shape.h"
#include "../src/snowfall.h"
#include "../src/world.h"

static u32 ahead;                    /* seconds the faces are ahead of the clock: it is being rehearsed */

u32 face_secs(void) { return now_secs + ahead; }
long long face_utc(void) { return utc_now() + ahead; }
int party_rehearsing(void) { return ahead != 0; }

/* How long ago the year began, by a time and so much of a second (Q16). It
 * is asked several times a pass on every day there is: one that has nothing
 * of it is known whole. */
static int since_at(u32 secs, int frac, int *year)
{
    static u32 dull_from, dull_to;
    if (secs >= dull_from && secs < dull_to) return NIGHT_FAR;
    if (!ahead && sd.no_party) return NIGHT_FAR;
    int t = newyear_since(secs, frac * 1000 >> 16, year);
    if (t == NIGHT_FAR) {
        dull_from = secs;
        dull_to = secs - secs % 86400 + 86400;
    }
    return t;
}

int party_since(int frac)
{
    int year;
    return since_at(face_secs(), frac, &year);
}

int party_near(void)
{
    int t = party_since(0);
    return t != NIGHT_FAR && t >= -13 * 60000;
}

/* ---- what there is on the card ------------------------------------------------- */

static int since = NIGHT_FAR, year;  /* on the card, wound or not */
static u8 grape[STROKES];            /* how much of each, of GRAPE_STEPS; off a dial, by its place */
static int depth;                    /* of what lies, Q8 */
static int said, said_seen;          /* what is said, and how much it is seen, of 16 */
static u32 came, touched;            /* the frame the card came, and a button was last pressed at */
static u8 here;                      /* it is a face, it has come, and there is something of this on it */
static u8 glided;                    /* its dial came bare from another's place */
static u8 falling;                   /* there is something in the air, or on its way there: 2, moving */
static int sunk;                     /* how far the drift has gone down for the hints, pixels */
static Snow snow EWRAM_BSS;

static int on_dial(void) { return scr.mode == MODE_CLOCK; }

static void look(void)
{
    u32 secs = face_secs();
    int frac = in.frac;
    if (on_dial()) clock_shows(&secs, &frac);
    since = since_at(secs, frac, &year);
}

/* How deep it is to lie: on a dial, as far as the second hand; under the
 * digits, for the row of grapes to stand in and the seconds to be clear of;
 * and under a sky, or under the other cities, a little. */
static int deep(void)
{
    int all = newyear_lying(since), most = scr.mode == MODE_DIGITAL && (party_near() || !world_any(&sd)) ? 7 : 2;
    return (on_dial() ? lying_depth(&scr.dial, all) : most * 256 * all >> 12) & ~15;
}

/* ---- on a dial ------------------------------------------------------------------- */

static int stands_in(int k, Rect r) { return !rect_empty(rect_clip(grape_rect(&scr.dial, k), r)); }

static void grape_put(int k)
{
    Rect r = grape_rect(&scr.dial, k);
    stage_copy(cache, plain, r);
    grape_draw(cache, &scr.dial, k, grape[k - 1]);
    hands_over(r);
}

/* The foot of the case: whatever stands in the snow, and the snow. */
static void foot_put(int deepest)
{
    Rect r = dial_lying_rect(&scr.dial, deepest);
    stage_copy(cache, plain, r);
    for (int k = 1; k <= STROKES; k++) if (stands_in(k, r)) stage_copy(cache, plain, grape_rect(&scr.dial, k));
    for (int k = 1; k <= STROKES; k++) if (stands_in(k, r)) grape_draw(cache, &scr.dial, k, grape[k - 1]);
    lying_draw(cache, &scr.dial, depth);
    hands_over(r);
    for (int k = 1; k <= STROKES; k++) if (stands_in(k, r)) hands_over(grape_rect(&scr.dial, k));
}

static void said_put(int was)
{
    if (was && was != said) {
        stage_copy(cache, plain, said_rect(&scr.dial, was));
        hands_over(said_rect(&scr.dial, was));
    }
    if (!said) return;
    Rect r = said_rect(&scr.dial, said);
    stage_copy(cache, plain, r);
    said_draw(cache, &scr.dial, said, year, said_seen);
    hands_over(r);
}

void party_dress(void)
{
    if (!on_dial()) return;
    if (!here) {
        /* The snow has been lying all along; the grapes come. */
        look();
        said = newyear_said(since, &said_seen);
        depth = glided ? 0 : deep();
    }
    for (int k = 1; k <= STROKES; k++) grape_draw(cache, &scr.dial, k, grape[k - 1]);
    lying_draw(cache, &scr.dial, depth);
    said_draw(cache, &scr.dial, said, year, said_seen);
}

/* The date and the moon are redrawn over whatever leans on them. */
void party_again(Rect r)
{
    for (int k = 1; k <= STROKES; k++) if (here && grape[k - 1] && stands_in(k, r)) grape_put(k);
}

/* ---- with no hands ----------------------------------------------------------------
 *
 * On the digits, the twelve in a row under the date; on the others, hung in
 * a bunch in the room the instrument leaves on the left. */

static int in_row(void) { return scr.mode == MODE_DIGITAL; }

static void place(int n, int *x, int *y)
{
    static const signed char BUNCH[STROKES][2] = {
        {-6, 29}, {5, 29}, {-11, 20}, {0, 20}, {11, 20}, {-17, 10}, {-6, 10}, {5, 10}, {16, 10}, {-11, 0}, {0, 0}, {11, 0}};
    if (in_row()) { *x = 15 + 14 * n; *y = 149; }
    else { *x = 24 + BUNCH[n][0]; *y = 48 + BUNCH[n][1]; }
}

/* Which of them stands at a place, 1 to 12: at its hour; in a row as it is
 * read, coming and going; and the last to come to a bunch is at the end of
 * it, and the first to go. */
static int whose(int n) { return on_dial() || in_row() || since >= 0 ? n + 1 : STROKES - n; }

/* The hints come up where the row is, and beside the end of the bunch: those
 * make way for them, and come back. */
static int in_the_way(int n) { return !on_dial() && hints_there() && (in_row() || n < 5); }

/* The quarters', beside the date or the instrument; and the year's where
 * the grapes were. */
static void say(void)
{
    static char words[48];
    char *under;
    newyear_words(words, said, year);
    if (in_row()) {
        gold_say(&(Gold){said == SAID_HAPPY ? 8 : 70, said == SAID_HAPPY ? 152 : 136, 0, words,
                         said == SAID_HAPPY ? &F_BOLD : &F_TINY}, 1, card_page(), GOLD);
    } else if ((under = said_split(words)) != 0) {
        gold_say((Gold[2]){{237, 47, 2, words, &F_TINY}, {237, 57, 2, under, &F_TINY}}, 2, card_page(), GOLD);
    } else if (said) {
        for (under = words; *under != ' '; under++) { }
        *under++ = 0;
        gold_say((Gold[2]){{24, 60, 1, words, &F_BOLD}, {24, 73, 1, under, &F_BOLD}}, 2, card_page(), GOLD);
    }
}

/* ---- the sprites ------------------------------------------------------------------- */

/* Their colours, sixteen each: the flakes and the drift, the ball, each
 * paper, and a grape by itself. */
enum { OF_SNOW = 6, OF_BALL, OF_PAPER, OF_GRAPE = OF_PAPER + HUES };

static void colours(void)
{
    static const u16 PAPER_OF[HUES] = {HEX(0xE8505B), HEX(0xF5B82E), HEX(0x2EB67D), HEX(0x3C8DDE), HEX(0xB565D9), HEX(0xF4F1E8)};
    int pale = on_dial() && face_pale(scr.dial.theme);
    u16 behind = on_dial() ? scr.dial.theme->face : card_page();
    volatile u16 *of = OBJ_PALETTE + 16 * OF_SNOW;
    for (int i = 1; i < 5; i++) of[i] = blend(behind, pale ? FLAKE_DARK : FLAKE, i * 64);
    for (int i = 0; i < 11; i++) of[5 + i] = blend(HEX(0xFFFFFF), HEX(0xAFC0D8), i * 256 / 10);
    of = OBJ_PALETTE + 16 * OF_BALL;
    for (int i = 1; i < 5; i++) of[i] = blend(behind, HEX(0x5A3A0C), i * 51);
    for (int i = 0; i < BALL_GOLDS; i++) of[5 + i] = BALL_COLOURS[i];
    of = OBJ_PALETTE + 16 * OF_GRAPE;
    for (int i = 0; i < 15; i++) of[1 + i] = blend(behind, LOOSE_COLOURS[i], LOOSE_COVER[i] * 8);
    for (int h = 0; h < HUES; h++) {
        of = OBJ_PALETTE + 16 * (OF_PAPER + h);
        u16 other = blend(0, PAPER_OF[h], 180);              /* the side that is in the shade */
        for (int i = 1; i < 8; i++) {
            of[i] = blend(behind, PAPER_OF[h], i * 256 / 7);
            of[7 + i] = blend(behind, other, i * 256 / 7);
        }
    }
}

/* What goes to the console's list of sprites at the next blank; what falls
 * the first, which is in front, and as much of it as there is room for. */
typedef struct { u16 a, b, c; } Ready;
static Ready ready[SPRITES] EWRAM_BSS;
static int readied, in_air;
/* Those that are swelling or going, each by its matrix: 256 to its size. */
static short sized[STROKES + 1];

static void add(int x, int y, int shape, int size, int tile, int colours_, int more)
{
    if (readied == SPRITES || x <= -32 || x >= SCR_W || y <= -16 || y >= SCR_H) return;
    ready[readied++] = (Ready){(u16)((y & 255) | shape << 14 | (more & 0x0100)),
                               (u16)((x & 511) | size << 14 | (more & 0x3E) << 8 | (more & 1) << 12),
                               (u16)((512 + NIGHT_AT + tile) | colours_ << 12)};
}

/* A grape or the ball, about its middle: over its size, and back
 * (NewYearArt.kt). */
static void add_round(int m, int x, int y, int tile, int colours_, int step)
{
    static const short BY[GRAPE_STEPS] = {667, 384, 297, 260, 244, 239, 241, 247, 253, 256};
    if (!step) return;
    int whole = step >= GRAPE_STEPS;
    if (!whole) sized[m] = BY[step - 1];
    add(x - 8, y - 8, 0, 1, tile, colours_, whole ? 0 : 0x0100 | (m + 1) << 1);
}

/* The ball: how much of it, and how many pixels over the middle; not before
 * the hands are there, which are its mast. */
static int ball_step(void) { return on_dial() && !travelling() ? grape_step(newyear_ball(since)) : 0; }
static int ball_up(void) { return ((dial_apothem(&scr.dial) * 6 / 10 * (4096 - newyear_fall(since)) >> 12) + 128) >> 8; }

static void make_ready(void)
{
    readied = 0;
    for (int m = 0; m <= STROKES; m++) sized[m] = 0;
    if (falling)
        for (int i = 0; i < FLAKES; i++) {
            Falling f;
            if (snow_look(&snow, i, &f)) add(f.x, f.y, 0, 0, f.tile, f.hue ? OF_PAPER + f.hue - 1 : OF_SNOW, f.flip);
        }
    in_air = readied;
    if (on_dial()) {
        add_round(STROKES, scr.dial.cx, scr.dial.cy - ball_up(), TILES_BALL, OF_BALL, ball_step());
        return;
    }
    if (depth)
        for (int i = 0; i < 8; i++)
            add(32 * i, SCR_H - DRIFT_LEVEL - ((depth + 255) >> 8) + sunk, 1, 2, TILES_DRIFT + 8 * (i & 1), OF_SNOW, 0);
    for (int n = 0; n < STROKES; n++) {
        int x, y;
        place(n, &x, &y);
        add_round(n, x, y, TILES_LOOSE, OF_GRAPE, grape[n]);
    }
}

static int put_all(int n, const Ready *from, int many)
{
    for (; many > 0; many--, from++, n++) {
        OAM[4 * n] = from->a;
        OAM[4 * n + 1] = from->b;
        OAM[4 * n + 2] = from->c;
    }
    return n;
}

int party_sprites(int n)
{
    if (!here || gliding()) return n;
    int others = readied - in_air, room = SPRITES - n - others;
    n = put_all(n, ready, in_air < room ? in_air : room);
    n = put_all(n, ready + in_air, others);
    for (int m = 0; m <= STROKES; m++) {
        if (!sized[m]) continue;
        volatile u16 *o = OAM + 16 * (m + 1);
        o[3] = o[15] = (u16)sized[m];
        o[7] = o[11] = 0;
    }
    return n;
}

/* ---- each pass -------------------------------------------------------------------- */

#define FLOURISH 3                       /* frames from a grape to the next, when they are to come all at once */
#define SHAKEN 600                       /* that it snows for once a button has been pressed */
#define AWAKE (90 * 60)                  /* and that it goes on snowing at all, with nobody there */

static void nothing(void)
{
    for (int n = 0; n < STROKES; n++) grape[n] = 0;
    depth = said = said_seen = sunk = 0;
    gold_seen(0);
}

/* A card is going. Its sprites go now, and with the faces the rehearsal. */
void party_leave(int mode)
{
    if (ahead && !IS_FACE(mode)) { ahead = 0; sound_hush(); }
    nothing();
    glided = falling = 0;
    if (!here) return;
    here = 0;
    sprites_off();
}

static void arrive(void)
{
    here = 1;
    came = touched = frame_count();
    dma_copy16(OBJ_TILES + NIGHT_AT * 16, NIGHT_PIX, NIGHT_TILES * 16);
    colours();
    u32 seed = now_secs * 2654435761u + came;
    if (on_dial()) snow_in_dial(&snow, &scr.dial, seed);
    else snow_in_screen(&snow, seed);
    if (newyear_air(since) == AIR_SNOW) { snow_falling(&snow); falling = 1; }
    readied = in_air = 0;
    /* What there was before anybody looked. */
    if (!on_dial()) depth = deep();
}

static int towards(int at, int to, int by) { return at < to - by ? at + by : at > to + by ? at - by : to; }

/* Each grape a step nearer to how much of it there is to be; on a dial, so
 * many at a time. Which of the round have changed, a bit each. */
static unsigned grapes_step(void)
{
    unsigned changed = 0;
    int most = on_dial() ? 4 : STROKES;
    for (int n = 0; n < STROKES && most; n++) {
        int k = whose(n), want = in_the_way(n) ? 0 : grape_step(newyear_grape(k, since));
        if (grape[n] == want || frame_count() - came < (u32)(FLOURISH * k)) continue;
        grape[n] = (u8)towards(grape[n], want, in.frames);
        changed |= 1u << k;
        most--;
    }
    return changed;
}

static void air_step(void)
{
    int air = newyear_air(since);
    u32 still = frame_count() - touched;
    if (air == AIR_PAPER && !snow.paper) { snow_throw(&snow); falling = 2; }
    int stays = air == (snow.paper ? AIR_PAPER : AIR_SNOW);
    int falls = air == AIR_SNOW && !snow.paper && (still < SHAKEN || (newyear_snows(since) && (still < AWAKE || party_near())));
    /* All the paper is down, and stays there: it need not be asked. */
    if ((!falling && !falls) || (falling == 1 && snow.paper && stays && snow.shown == FLAKES)) return;
    int level = on_dial() ? scr.dial.cy * 256 + dial_apothem(&scr.dial) * 99 / 100 - depth : SCR_H * 256 - depth;
    for (int i = 0; i < in.frames && i < 4; i++) falling = (u8)snow_step(&snow, falls, stays, level);
    if (!falling && snow.paper && !stays) snow.paper = 0;
}

void party_step(void)
{
    if (!IS_FACE(scr.mode)) return;
    if (gliding()) { glided = 1; return; }
    if (!here && veil_busy()) return;
    if (ahead && newyear_rehearsed(party_since(in.frac))) { party_over(); return; }
    look();
    if (!here) {
        if (since == NIGHT_FAR) return;
        arrive();
    }
    if (in.hit) touched = frame_count();
    unsigned changed = grapes_step();
    int was = depth, to = deep(), spoke = said, seen = said_seen;
    /* It is laid at its own pace, and swept away in a second. */
    depth = towards(depth, to, (to ? 48 : 44) * in.frames);
    said = newyear_said(since, &said_seen);
    if (on_dial()) {
        Rect foot = dial_lying_rect(&scr.dial, was > depth ? was : depth);
        int snowed = was != depth;
        for (int k = 1; k <= STROKES; k++) {
            if (!(changed >> k & 1)) continue;
            if (depth && stands_in(k, foot)) snowed = 1;
            else grape_put(k);
        }
        if (snowed) foot_put(was > depth ? was : depth);
        if (said != spoke || said_seen != seen) said_put(spoke);
    } else {
        if (said != spoke && said) say();
        if (said != spoke || said_seen != seen) gold_seen(said_seen);
        sunk = towards(sunk, hints_there() ? (depth >> 8) + 6 : 0, 1);
    }
    int flew = falling;
    air_step();
    /* As it was, and it need not be told again: most of the first ten
     * minutes of the year the paper only lies there. */
    static int ball;
    int now = on_dial() ? ball_step() << 8 | ball_up() : sunk;
    if (flew != falling || falling == 2 || changed || was != depth || now != ball) make_ready();
    ball = now;
    if (since == NIGHT_FAR && !falling && !changed && !depth) here = 0;
}

/* ---- the rehearsal ------------------------------------------------------------------- */

void party_rehearse(void)
{
    int mode = face_mode();
    if (mode == MODE_CLOCK) {
        /* From now, for the hands to go there. */
        go(mode, FROM_ABOVE);
        ahead = newyear_ahead(now_secs);
        go(mode, HAND_OVER);
    } else {
        ahead = newyear_ahead(now_secs);
        go(mode, FROM_ABOVE);
    }
    help_wanted();
}

/* And back to now; the paper goes little by little. */
void party_over(void)
{
    if (!ahead) return;
    ahead = 0;
    sound_hush();
    nothing();
    go(scr.mode, on_dial() ? HAND_OVER : DISSOLVE);
}
