/* around.h — what is said about a round face, in the corners it leaves.
 *
 * The sundial, the earth and the orrery are a disc in the middle of the
 * screen, as big as it goes. Where and when they are is written in the
 * corners, always the same way: the place, or the date, at the top left;
 * a time at the top right; the rest at the bottom right. The bottom left is
 * the hints', which come and go (gba/hints.c). */
#ifndef AROUND_H
#define AROUND_H

#include "render.h"
#include "text.h"

/* The disc: its middle, and how far it reaches with whatever is round it. */
#define AROUND_X 120
#define AROUND_Y 80
#define AROUND_R 78

enum { TOP_LEFT, TOP_RIGHT, LOW_RIGHT };

/* The room for a line between two rows, clear of the disc. */
Rect around_room(int corner, int y0, int y1);
/* A line there: s on its baseline y in f, over the page's colour, cut if it
 * does not fit; between rows y0 and y1, which are what it clears. Returns
 * the rectangle. */
Rect around_line(u16 *fb, int corner, int y0, int y1, int y, const char *s, const Font *f, u16 c, u16 page);
/* A name in two: as evenly as its spaces and hyphens let it, the first part
 * no wider than one, nor the second than two. The first is copied (64 at
 * most); returns the second, or 0 if it cannot be done. */
const char *broken(const char *s, char *first, int one, int two, const Font *f);
/* What it is mostly made of: the name of the thing and two lines about it,
 * top left; and lines about it at the bottom right, from the last, n = 0,
 * up. */
Rect around_name(u16 *fb, const char *s, u16 c, u16 page);
/* Small, under what is at the top right: a line and another, or if there is
 * no other and it does not fit, the one in two. */
void around_under(u16 *fb, const char *one, const char *two, u16 page, Rect dirty[2]);
/* The same with a name as large as there is room for, in two lines if it has
 * to be, and two lines about it under it, whatever that takes. Drawn into
 * AROUND_PLACE rectangles of dirty; returns whether all of it fitted. */
#define AROUND_PLACE 5
int around_title(u16 *fb, const char *name, const char *one, const char *two, u16 c, u16 page, Rect *dirty);
/* Of a place: its name, and where it is (hundredths of a degree). */
int around_place(u16 *fb, const char *name, int lat, int lon, u16 c, u16 page, Rect *dirty);
/* What stands still under the disc, back in its place, without touching
 * what is written round it: rows of still, from x0 to x1 where nothing is
 * written, and elsewhere no further than the disc. */
void around_restore(u16 *fb, const u16 *still, int x0, int x1);
/* Of a row, what that puts back: whatever moves is to be kept within it. */
Rect around_row(int y, int x0, int x1);
/* Its card has the disc to one side, or on its way there (gba/aside.c): there
 * is nothing in the corners, and it is all that these two put back. */
void around_alone(int alone);
/* And of a rectangle, the other way about: what is written in the corners,
 * and nothing that is within reach of the disc. */
void around_show(u16 *fb, const u16 *from, Rect r);
Rect around_about(u16 *fb, int n, const char *s, u16 page);
Rect around_low(u16 *fb, int n, const char *s, u16 c, u16 page);
/* One of those with an hour in it, which is longer out of twelve. */
Rect around_when(u16 *fb, int n, const char *s, u16 c, u16 page);

#endif
