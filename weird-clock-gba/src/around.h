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
/* A line there: s on its baseline y in f, over the page's colour; between
 * rows y0 and y1, which are what it clears. Returns the rectangle. */
Rect around_line(u16 *fb, int corner, int y0, int y1, int y, const char *s, const Font *f, u16 c, u16 page);
/* The three it is always made of: the name of the thing and two lines about
 * it, top left; a time and what time it is, top right; and lines about it
 * from the bottom up, n = 0 the last. */
Rect around_name(u16 *fb, const char *s, u16 c, u16 page);
Rect around_about(u16 *fb, int n, const char *s, u16 page);
Rect around_time(u16 *fb, const char *s, u16 page);
Rect around_which(u16 *fb, const char *s, u16 page);
Rect around_low(u16 *fb, int n, const char *s, u16 c, u16 page);

#endif
