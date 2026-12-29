/* bubbles.c — the other cities' small dials (world.h) round the clock's.
 *
 * They are not on the card when it comes: they rise from under the screen,
 * the first ones first, and bob into their places on a spring a little under
 * critically damped (WorldBubbles.riseInto). The two at the foot stand where
 * the hints come up: they wait for them to go, and sink out of
 * their way.
 *
 * Each is drawn once, in its place on an empty page in `plain`, which the
 * clock has no use for in the corners once it is still; and when its minute
 * hand moves, from a dial with no hands, the day's or the night's, kept at the
 * sides of that page. In motion it is copied from there, row by row, into `back`, and what
 * it leaves is put back from the cache, where there are none. One at a time
 * is drawn, and nothing at all while they are still. */
#include "app.h"
#include "hw.h"
#include "sprites.h"
#include "../src/world.h"

enum { OUT, COMING, HERE, GOING };

typedef struct {
    City city;
    u8 there;                    /* there is one */
    u8 stale;                    /* it is to be drawn: 2, its name too */
    u8 state;
    u8 whole;                    /* its name is all of it on the screen */
    u8 on;                       /* and it is itself, */
    short at;                    /* so many pixels under its place */
    int y, v;                    /* where it is going, Q8, and how fast, a frame */
    u8 lo[CITY_H], hi[CITY_H];   /* what it takes of each row of its rectangle */
} Bubble;

static Bubble b[CITIES] EWRAM_BSS;
static int count;                /* how many there are; -1: not known yet */
static u32 minute;               /* the one they show */
static int wait;                 /* passes since the first could come */
static u8 bare;                  /* the dials there are with no hands, a bit each */

/* Where they come from, and between which columns of its rectangle one keeps
 * while it moves: clear of the big dial's middle, which it goes past. */
#define SLIM 56

static int depth(int k) { return SCR_H - world_rect(k).y0; }

void bubbles_leave(void)
{
    count = -1;
    wait = 0;
    bare = 0;
    for (int k = 0; k < CITIES; k++) b[k].there = b[k].state = b[k].on = 0;
}

/* Who they are, and what their clocks say. */
static void ask(void)
{
    City c[CITIES];
    minute = face_secs() / 60;
    count = world_any(&sd) ? world_cities(&sd, face_utc(), face_secs(), sun_now(), c) : 0;
    for (int i = 0; i < count; i++) {
        Bubble *u = &b[c[i].slot];
        if (!u->there || u->city.days != c[i].days) u->stale = 2;
        else if (!u->stale && (u->city.minute != c[i].minute || u->city.up != c[i].up)) u->stale = 1;
        u->city = c[i];
        u->there = 1;
    }
}

/* The dial with no hands, by day or by night: where it is kept, at the
 * sides, clear of what is put back on the clock's from there (party.c). */
static Rect bare_rect(int up)
{
    Rect r = world_dial_rect(0);
    int w = r.x1 - r.x0, h = r.y1 - r.y0, x = up ? 1 : SCR_W - 1 - w, y = (SCR_H - h) / 2;
    return (Rect){x, y, x + w, y + h};
}

/* One, onto its empty page; and which columns it takes of each row, which
 * are the same ones as long as its name is. */
static void bubble_put(int k)
{
    Bubble *u = &b[k];
    Rect r = world_rect(k), to = world_dial_rect(k), from = bare_rect(u->city.up);
    if (!(bare >> u->city.up & 1)) {
        bare |= 1 << u->city.up;
        fill_rect(plain, from, PAGE_BG);
        world_dial(plain, &scr.dial, (from.x0 + from.x1) / 2, (from.y0 + from.y1) / 2, u->city.up);
    }
    if (u->stale > 1) {
        fill_rect(plain, r, PAGE_BG);
        world_name(plain, &u->city);
    }
    for (int y = to.y0; y < to.y1; y++)
        dma_copy16(plain + y * SCR_W + to.x0, plain + (from.y0 + y - to.y0) * SCR_W + from.x0, to.x1 - to.x0);
    world_hands(plain, &scr.dial, &u->city);
    if (u->stale > 1)
        for (int y = 0; y < CITY_H; y++) {
            const u16 *p = plain + (r.y0 + y) * SCR_W + r.x0;
            int lo = 0, hi = CITY_W - 1;
            while (lo < CITY_W && p[lo] == PAGE_BG) lo++;
            while (hi > lo && p[hi] == PAGE_BG) hi--;
            u->lo[y] = (u8)lo;
            u->hi[y] = (u8)hi;                                /* lo is CITY_W: nothing */
        }
    u->stale = 0;
}

/* Its rows, from one buffer to `back`, where it is; the picture's own, or
 * what is under it. */
static void rows(int k, int from_plain)
{
    const Bubble *u = &b[k];
    Rect r = world_rect(k);
    int right = k & 1, least = !u->whole && right ? CITY_W - SLIM : 0, most = !u->whole && !right ? SLIM - 1 : CITY_W - 1;
    for (int y = 0; y < CITY_H; y++) {
        int to = r.y0 + y + u->at, lo = u->lo[y], hi = u->hi[y];
        if (to < 0) continue;
        if (to >= SCR_H) break;
        if (lo < least) lo = least;
        if (hi > most) hi = most;
        if (lo > hi) continue;
        const u16 *from = from_plain ? plain + (r.y0 + y) * SCR_W : cache + to * SCR_W;
        dma_copy16(back + to * SCR_W + r.x0 + lo, from + r.x0 + lo, hi - lo + 1);
    }
}

/* What of the screen it takes. */
static Rect taken(int k)
{
    const Bubble *u = &b[k];
    Rect r = world_rect(k);
    if (!u->whole) { if (k & 1) r.x0 = r.x1 - SLIM; else r.x1 = r.x0 + SLIM; }
    r.y0 += u->at;
    r.y1 += u->at;
    return rect_clip(r, (Rect){0, 0, SCR_W, SCR_H});
}

static void lift(int k)
{
    if (!b[k].on) return;
    rows(k, 0);
    mark(taken(k));
    b[k].on = 0;
}

static void put(int k)
{
    Bubble *u = &b[k];
    if (u->state == OUT) return;
    u->at = (short)((u->y + 128) >> 8);
    u->whole = u->state == HERE;
    u->on = 1;
    rows(k, 1);
    mark(taken(k));
}

/* At once: there is only the clock. */
void bubbles_off(void)
{
    for (int k = 0; k < CITIES; k++) lift(k);
    bubbles_leave();
}

/* The clock has been drawn again where they were. */
void bubbles_again(void)
{
    if (count <= 0) return;
    ask();
    bare = 0;
    for (int k = 0; k < CITIES; k++) {
        if (!b[k].there) continue;
        b[k].stale = 2;
        bubble_put(k);
        put(k);
    }
}

/* Whether one may be there now. The two at the foot, only when nothing is
 * said there, and after the one that goes over them has gone by. */
static int may(int k)
{
    if (k < 2) return wait > 5 * k;
    const Bubble *over = &b[k - 2];
    return !sprites_busy() && (!over->there || over->state == HERE || (over->state == COMING && over->y < 24 * 256)) &&
           (k == 2 || !b[2].there || b[2].state == HERE || (b[2].state == COMING && b[2].y < 40 * 256));
}

/* A frame of its way: up on a spring, 6.5 radians a second and 0.72 of what
 * would stop it dead; or down, falling. */
static void move(int k)
{
    Bubble *u = &b[k];
    if (u->state == COMING) {
        u->v -= (u->y * 776 + u->v * 10270) / 65536;
        u->y += u->v;
        if (u->y < 100 && u->y > -100 && u->v < 10 && u->v > -10) { u->y = u->v = 0; u->state = HERE; }
    } else {
        u->v += 72;
        u->y += u->v;
        if (u->y >= depth(k) * 256) u->state = OUT;
    }
}

/* They go, if they are there: how many frames it takes them. */
int bubbles_sink(void)
{
    int n = 0;
    for (int k = 2; k < CITIES; k++) {
        if (b[k].state != HERE && b[k].state != COMING) continue;
        b[k].state = GOING;
        if (b[k].v < 0) b[k].v = 0;
        n = 14;
    }
    return n;
}

int bubbles_still(void)
{
    if (aside_side()) return 1;
    if (count < 0 || (count && face_secs() / 60 != minute)) return 0;
    for (int k = 0; k < CITIES; k++) if (b[k].there && (b[k].state != HERE || b[k].stale)) return 0;
    return 1;
}

void bubbles_step(void)
{
    if (gliding() || aside_side() || aside_quiet()) return;
    if (count < 0) { ask(); return; }
    if (!count) return;
    wait++;
    /* Another minute: not on the second itself, which is the hands'. */
    if (face_secs() / 60 != minute && in.frac > 8192) { ask(); return; }
    int moved = 0;
    for (int k = 0; k < CITIES; k++) {
        Bubble *u = &b[k];
        if (!u->there) continue;
        if (u->state == OUT && !u->stale && may(k)) {
            u->state = COMING;
            u->y = depth(k) * 256;
            u->v = 0;
        }
        if (u->state == COMING || u->state == GOING) moved |= 1 << k;
    }
    for (int k = 0; k < CITIES; k++) if (moved >> k & 1) lift(k);
    for (int k = 0; k < CITIES; k++) {
        if (!(moved >> k & 1)) continue;
        for (int i = 0; i < in.frames && i < 4 && (b[k].state == COMING || b[k].state == GOING); i++) move(k);
        put(k);
    }
    for (int k = 0; k < CITIES; k++) {
        if (!b[k].there || !b[k].stale) continue;
        bubble_put(k);
        if (b[k].on) put(k);
        break;
    }
}
