/* sprites.h — what is said over a card without touching it: what the
 * buttons do on it, for a few seconds, and which of the six cards it is;
 * and the bell of an alarm, which swings.
 *
 * All of it is the console's sprites, so that the card underneath is never
 * drawn again for them. They come and go with the blending unit. */
#ifndef SPRITES_H
#define SPRITES_H

#include "../src/render.h"

typedef struct {
    short x, y;                  /* where it starts, and its baseline */
    u8 right;                    /* or where it ends */
    const char *say;             /* with the buttons in it (form.h) */
} Hint;
#define HINTS_MAX 7

void sprites_init(void);
/* What to say on this card, over this colour; not shown yet. The same ones
 * again cost nothing. Under them, and gone while they are there, whatever
 * is in a rectangle. */
void hints_say(const Hint *h, int n, u16 page, Rect over);
/* It is: it comes, stays some four seconds and goes. */
void hints_show(void);
void hints_none(void);           /* at once: the card is going */
/* They are to wait so many frames before they come, this time. */
void hints_after(int frames);
/* The six cards, with this one lit, for a second and a half: at once, before
 * the card it lights has been drawn. */
void dock_show(int col, int row, u16 page);
void dock_none(void);
/* Whether there is any of either, or there is going to be. */
int sprites_busy(void);
/* The bell, from a picture of it (BELL_SIZE a side, its corner at 0, 0)
 * over the page's colour in fb; then its middle at (x, y), swinging. */
void bell_take(const u16 *fb, u16 page);
void bell_swing(int x, int y);
void bell_none(void);
/* The light that swells with the beeps, once a second. */
void glow_begin(void);
void glow_end(void);
/* At the vertical blank, after the picture: they are put on the screen as
 * they are that frame. */
void sprites_present(void);

#endif
