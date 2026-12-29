/* shape.h — what the app's furniture is made of: rounded boxes, rings,
 * discs and switches, antialiased; and the colours all of it is in.
 *
 * The parts each of them plays are here; what they are, in render.h. */
#ifndef SHAPE_H
#define SHAPE_H

#include "render.h"

static inline int clampi(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }

#define CARD         (paint->card)         /* what lies on the page */
#define CARD_LINE    (paint->card_line)    /* round it */
#define CARD_UP      (paint->card_up)      /* a card with the cursor on it, a key */
#define PILL         (paint->pill)         /* what floats over it all */
#define INK          (paint->ink)          /* what is said */
#define INK_2        (paint->ink_2)        /* what is said about it */
#define INK_3        (paint->ink_3)        /* and what only has to be there */
#define LIGHT_INK    (PAINTS[0].ink)       /* what is said on what is dark by day too */
#define CYAN         (paint->cyan)         /* the dial's own: today, what is lit */
#define PRIMARY      (paint->primary)      /* what can be pressed, and is on */
#define ON_PRIMARY   (paint->on_primary)
#define PRIMARY_BOX  (paint->primary_box)  /* what is chosen */
#define ON_BOX       (paint->on_box)
#define QUIET_BOX    (paint->quiet_box)    /* what is not */
#define RED          (paint->red)          /* Sundays, and what is wrong */
#define MORNING      (paint->morning)      /* a mark of the first half of the day */
#define EVENING      (paint->evening)      /* and of the second */
#define AMBER        (paint->amber)        /* what has not been seen to yet; and a note */
#define SHEET        (paint->paper)        /* what a note is written on, */
#define SHEET_FOLD   (paint->paper_fold)
#define SHEET_INK    (paint->paper_ink)    /* and what with */
#define SHEET_INK_2  (paint->paper_ink_2)

/* A box with round corners, rad pixels, filled, alpha of 256. */
void box_round(u16 *fb, Rect clip, Rect r, int rad, u16 c, int alpha);
/* The same with a line of width Q8 round it, inside its edge. */
void box_lined(u16 *fb, Rect clip, Rect r, int rad, int width, u16 line, u16 fill);
/* And with a little of the line's light let in, three pixels of it: what has
 * the cursor on it. */
void box_lit(u16 *fb, Rect clip, Rect r, int rad, int width, u16 line, u16 fill);
/* A disc, and a ring whose line is half wide either side of r; all Q8. */
void disc_put(u16 *fb, Rect clip, int cx, int cy, int r, u16 c, int alpha);
HOT void ring_put(u16 *fb, Rect clip, int cx, int cy, int r, int half, u16 c, int alpha);
/* The app's switch, 22 pixels by 12, its corner at (x, y); at is how far
 * across the knob is, of 256. */
#define TOGGLE_W 22
#define TOGGLE_H 12
void toggle_put(u16 *fb, Rect clip, int x, int y, int at, int dim);
/* The bell of an alarm that rings, 44 pixels, its middle at (cx, cy); and
 * the colour of one of its parts (icontab.h) at a row of it, for whoever
 * draws it otherwise. */
#define BELL_SIZE 44
void bell_put(u16 *fb, int cx, int cy);
u16 bell_colour(int part, int row);

#endif
