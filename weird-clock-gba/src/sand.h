/* sand.h — the hourglass, with sand in it (SandHourglassView.kt).
 *
 * Two thousand grains, a pixel each, that fall if there is nothing under
 * them, slide down a slope, and now and then roll along the flat; and a
 * neck that lets through as many as the countdown says, so that the last
 * one falls when the time is up. On the phone each grain is looked at in
 * turn; here a row is ninety-six bits and all of its grains are moved at
 * once, which is what lets the console do it sixty times a second.
 *
 * No platform: it moves and draws into a buffer. Turning the glass over is
 * the console's (gba/main.c, which has the screen rotated by its hardware)
 * and then sand_turn, which leaves every grain where it had got to, upside
 * down, to fall again. */
#ifndef SAND_H
#define SAND_H

#include "render.h"
#include "chrono.h"

#define GLASS_W 79                   /* columns of grains, and rows */
#define GLASS_H 136
#define GLASS_X 81                   /* where the first one is on the screen */
#define GLASS_Y 12
#define GLASS_NECK (GLASS_H / 2)     /* the first row under the neck */

typedef struct {
    u32 grain[GLASS_H][3];           /* a bit a grain, the first column the lowest */
    u32 drawn[GLASS_H][3];           /* and as they are on the screen */
    int total, above;                /* how many, and how many over the neck */
    int per, shift;                  /* milliseconds (shifted) a grain, Q8 */
    int rate;                        /* passes a second, Q8 */
    int carry;
    int loose;                       /* frames since it was turned over, and it all falls; or 0 */
    u32 random;
} Sand;

/* The glass filled as it is with this much left. */
void sand_fill(Sand *s, ms_t total, ms_t remaining);
/* This many frames of falling (a sixtieth of a second each), letting
 * through what makes the grains above match the time left. Whether
 * anything moved. */
int sand_fall(Sand *s, ms_t remaining, int frames);
/* Turned over: the same grains, seen from the other end. */
void sand_turn(Sand *s);
/* How many grains are over the neck: counted, for the tests. */
int sand_count(const Sand *s, int upper);

/* The glass and its frame, over the page: once. */
void sand_draw_glass(u16 *fb, const Theme *t);
Rect sand_glass_rect(void);
/* The grains: those that moved since they were last drawn (all of them
 * after sand_fill), their rows added to dirty. Where there is none any more
 * there is what bare has, the glass with nothing in it. */
void sand_draw(u16 *fb, const u16 *bare, Sand *s, Mask *dirty);
/* Forget what was drawn: the buffer has only the glass in it. */
void sand_undrawn(Sand *s);

#endif
