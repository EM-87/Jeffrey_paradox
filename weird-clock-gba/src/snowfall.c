/* snowfall.c — see snowfall.h. */
#include "snowfall.h"
#include "nighttab.h"
#include "shape.h"

enum { DOT, FLAKE_BIG, STAR, PAPER };
enum { OUT, FALLS, LIES };

#define PER_SECOND 14                /* that come down when it snows */
#define PX 4096

static int some(Snow *s, int n)      /* 0 .. n - 1 */
{
    s->seed = s->seed * 1664525u + 1013904223u;
    return (int)((s->seed >> 16) * (u32)n >> 16);
}

/* So many thousandths of the radius in a second, in a frame. */
static int speed(const Snow *s, int thousandths) { return thousandths * s->unit * (PX / 60) / 1000; }

/* And so many of a radian, in a frame. */
static u16 turns(int thousandths) { return (u16)(thousandths * 1043 / 6000); }

static void begin(Snow *s, u32 seed)
{
    s->x0 = SCR_W;
    s->x1 = -1;
    for (int x = 0; x < SCR_W; x++) {
        if (s->top[x] > s->foot[x]) continue;
        if (s->x0 == SCR_W) s->x0 = (short)x;
        s->x1 = (short)x;
    }
    s->level = SCR_H * 256;
    s->due = s->paper = s->shown = 0;
    s->seed = seed;
    for (int i = 0; i < FLAKES; i++) s->flake[i].state = OUT;
}

void snow_in_dial(Snow *s, const Dial *d, u32 seed)
{
    dial_room(d, 256, s->top, s->foot);
    s->cx = (short)d->cx;
    s->cy = (short)d->cy;
    s->unit = (short)(dial_apothem(d) >> 8);
    s->wave = (short)d->cx;
    begin(s, seed);
}

void snow_in_screen(Snow *s, u32 seed)
{
    for (int x = 0; x < SCR_W; x++) { s->top[x] = 0; s->foot[x] = SCR_H - 1; }
    s->cx = SCR_W / 2;
    s->cy = s->unit = SCR_H / 2;
    s->wave = 0;
    begin(s, seed);
}

/* One more, from above: most are small and go down slowly, and one in ten
 * is a star. */
static void fall(Snow *s, Flake *f)
{
    int which = some(s, 10), much = some(s, 1000), x = s->x0 + some(s, s->x1 - s->x0 + 1);
    f->kind = which < 6 ? DOT : which < 9 ? FLAKE_BIG : STAR;
    f->vy = (short)speed(s, which < 6 ? 200 + 120 * much / 1000 : which < 9 ? 280 + 140 * much / 1000 : 340 + 120 * much / 1000);
    f->vx = (short)speed(s, which < 6 ? 50 : which < 9 ? 80 : 120);
    f->phase = (u16)some(s, 65536);
    f->rate = turns(1100 + some(s, 1700));
    f->x = x * PX + some(s, PX);
    f->y = s->top[x] * PX;
    f->state = FALLS;
}

void snow_falling(Snow *s)
{
    for (int i = 0; i < FLAKES; i++) {
        Flake *f = &s->flake[i];
        fall(s, f);
        f->y += some(s, s->foot[f->x / PX] - s->top[f->x / PX] + 1) * PX;
    }
}

void snow_throw(Snow *s)
{
    s->paper = 1;
    s->shown = FLAKES;
    for (int i = 0; i < FLAKES; i++) {
        Flake *f = &s->flake[i];
        u16 a = (u16)some(s, 65536);
        int v = speed(s, 800 + some(s, 4400));
        f->kind = PAPER;
        f->state = FALLS;
        f->x = s->cx * PX;
        f->y = s->cy * PX;
        f->vx = (short)(v * isin(a) >> 14);
        f->vy = (short)(v * icos(a) >> 14);
        f->least = (short)speed(s, 220 + some(s, 200));
        f->phase = (u16)some(s, 65536);
        f->rate = turns(3000 + some(s, 4000));
    }
}

/* The last row there is air in, of a column. */
static int down_to(const Snow *s, int x)
{
    int level = (s->level - BUMP[(x - s->wave) & (WAVE - 1)] * 4) >> 8;
    return level < s->foot[x] ? level : s->foot[x];
}

static void snow_moves(Snow *s, Flake *f)
{
    /* Not out through the side of the case. */
    int x = f->x + (f->vx * icos(f->phase) >> 14);
    if (x >> 12 >= s->x0 && x >> 12 <= s->x1 && s->top[x >> 12] <= f->y >> 12) f->x = x;
    f->y += f->vy;
    if (f->y >> 12 >= down_to(s, f->x >> 12)) f->state = OUT;
}

/* Thrown, the air stops it in a third of a second, and it comes down. Off
 * what is over it; and what it comes down on, if it is steep, it slides
 * down. */
static void paper_moves(Snow *s, Flake *f)
{
    int sway = speed(s, 200) * icos(f->phase) >> 14;
    f->vx = (short)(f->vx + ((sway - f->vx) * 14 >> 8));
    f->vy = (short)(f->vy + ((f->least - f->vy) * 14 >> 8));
    f->x += f->vx;
    f->y += f->vy;
    if (f->x < s->x0 * PX || f->x > s->x1 * PX) {
        f->x = clampi(f->x, s->x0 * PX, s->x1 * PX);
        f->vx = (short)(-f->vx * 3 / 10);
    }
    int x = f->x >> 12, foot = s->foot[x];
    if (f->y < s->top[x] * PX) {
        f->y = s->top[x] * PX;
        if (f->vy < 0) f->vy = (short)(-f->vy * 3 / 10);
        f->vx = (short)(f->vx * 7 / 10);
    }
    if (f->y < foot * PX) return;
    f->y = foot * PX;
    int in = x < s->cx ? 4 : -4;
    if (x + in >= s->x0 && x + in <= s->x1 && s->foot[x + in] - foot >= 4) {
        f->vy = f->least;
        f->vx = (short)(in > 0 ? f->least : -f->least);
        return;
    }
    f->state = LIES;
}

int snow_step(Snow *s, int falls, int stays, int level)
{
    s->level = level;
    if (stays) { if (s->shown < FLAKES) s->shown++; }
    else if (s->shown > 0) s->shown--;
    int come = 0, left = 0, moves = 0;
    if (falls && !s->paper) {
        s->due += PER_SECOND;
        if (s->due >= 60) { s->due -= 60; come = 1; }
    }
    for (int i = 0; i < FLAKES; i++) {
        Flake *f = &s->flake[i];
        if (f->state == OUT) {
            if (!come) continue;
            come = 0;
            fall(s, f);
        }
        left++;
        if (f->state == LIES) continue;
        moves = 1;
        f->phase = (u16)(f->phase + f->rate);
        if (f->kind == PAPER) paper_moves(s, f);
        else snow_moves(s, f);
    }
    return s->shown && (left || falls) ? 1 + moves : 0;
}

int snow_look(const Snow *s, int i, Falling *to)
{
    const Flake *f = &s->flake[i];
    if (i >= s->shown || f->state == OUT) return 0;
    to->x = (short)((f->x >> 12) - 4);
    to->flip = 0;
    if (f->kind == PAPER) {
        to->y = (short)((f->y >> 12) - 4);
        to->hue = (u8)(1 + i % HUES);
        to->tile = (u8)(TILES_PAPER + (f->state == LIES ? 16 + (i >> 3 & 1) : f->phase >> 12));
        to->flip = (u8)(i >> 4 & 1);
        return 1;
    }
    /* The slow ones, to a quarter of a pixel. */
    int y = f->y - PX / 2;
    to->y = (short)((y >> 12) - 3);
    to->hue = 0;
    if (f->kind != STAR) {
        to->tile = (u8)(TILES_FLAKES + 4 * f->kind + (y >> 10 & 3));
        return 1;
    }
    int c = icos(f->phase);
    if (c < 0) c = -c;
    to->y = (short)((f->y >> 12) - 4);
    to->tile = (u8)(TILES_FLAKES + 8 + 4 * (i & 1) + (c > 13100 ? 0 : c > 8200 ? 1 : c > 3300 ? 2 : 3));
    return 1;
}
