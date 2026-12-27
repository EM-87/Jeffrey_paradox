/* shape.h — what the app's furniture is made of: rounded boxes, rings,
 * discs and switches, antialiased; and the colours all of it is in.
 *
 * The colours are the app's own (res/values-night/colors.xml), by the part
 * each one plays. Screens name the part, never the colour. */
#ifndef SHAPE_H
#define SHAPE_H

#include "render.h"

static inline int clampi(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }

#define CARD         HEX(0x1B1E28)     /* what lies on the page */
#define CARD_LINE    HEX(0x343A47)     /* round it */
#define CARD_UP      HEX(0x262B38)     /* a card with the cursor on it, a key */
#define INK          TEXT_1            /* E8E8E8: what is said */
#define INK_2        TEXT_2            /* 8A93A8: what is said about it */
#define INK_3        HEX(0x5A6172)     /* and what only has to be there */
#define CYAN         HEX(0x00E5FF)     /* the dial's own: today, what is lit */
#define PRIMARY      HEX(0x97CBFF)     /* what can be pressed, and is on */
#define ON_PRIMARY   HEX(0x003353)
#define PRIMARY_BOX  HEX(0x004A76)     /* what is chosen */
#define ON_BOX       HEX(0xCDE5FF)
#define QUIET_BOX    HEX(0x41484D)     /* what is not */
#define RED          HEX(0xFF5252)     /* Sundays, and what is wrong */
#define MORNING      HEX(0x43C463)     /* a mark of the first half of the day */
#define EVENING      HEX(0x5C8DF6)     /* and of the second */
#define AMBER        HEX(0xFFB74D)     /* what has not been seen to yet */

/* A box with round corners, rad pixels, filled, alpha of 256. */
void box_round(u16 *fb, Rect clip, Rect r, int rad, u16 c, int alpha);
/* The same with a line of width Q8 round it, inside its edge. */
void box_lined(u16 *fb, Rect clip, Rect r, int rad, int width, u16 line, u16 fill);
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
