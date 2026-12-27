/* worldmap.h — the whole world, flat, as wide as the screen: where it is
 * day, as it looks that month from space, and where it is night, with its
 * lamps. The maps are NASA's (tools/gen_earth.py).
 *
 * A degree and a half to a pixel, both ways, Greenwich in the middle. What
 * is shown of it is a window of so many rows; the poles have nothing much. */
#ifndef WORLDMAP_H
#define WORLDMAP_H

#include "render.h"
#include "place.h"

/* The window that has a place in it, of this many rows: its first. From
 * the 81st parallel, but for the south pole's. */
int map_top(const Place *p, int rows);
/* The map from its row `top`, into rows y0 .. y1 of fb, as it is at an
 * instant (seconds since 2000, universal). */
void map_draw(u16 *fb, int y0, int y1, int top, long long utc);
/* Where a place is on the map, Q8, with that top on the screen's row y0. */
void map_spot(const Place *p, int y0, int top, int *x, int *y);

/* A place on it, as "you" are on the earth (hemisphere.h): a dot in a ring,
 * and two rings going out from it, ms since any moment, each a couple of
 * seconds (HemisphereView's ping). In a square of this many pixels either
 * side of it. */
#define MAP_PING 16
void map_mark(u16 *fb, Rect clip, int x, int y, u32 ms);
/* And a dot that only is there. */
void map_dot(u16 *fb, Rect clip, int x, int y, u16 c);

#endif
