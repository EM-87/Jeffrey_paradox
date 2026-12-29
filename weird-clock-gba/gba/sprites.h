/* sprites.h — what is said over a card without touching it: what the
 * buttons do on it, for a few seconds, and which of the six cards it is;
 * and the bell of an alarm, which swings.
 *
 * All of it is the console's sprites, so that the card underneath is never
 * drawn again for them. They come and go with the blending unit. */
#ifndef SPRITES_H
#define SPRITES_H

#include "../src/render.h"
#include "../src/text.h"
#include "../src/words.h"

typedef struct {
    short x, y;                  /* where it starts, and its baseline */
    u8 right;                    /* or where it ends */
    const char *say[LANGUAGES];          /* with the buttons in it (form.h), in each language */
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
/* Whether there is any of either, or there is going to be; and whether the
 * hints are on the screen, or coming to it. */
int sprites_busy(void);
int hints_there(void);
/* For how many frames nothing of all this changes by itself: many, if there
 * is nothing. */
int sprites_still(void);
/* Something said in gold over a card, in a face of its own, up to four pieces
 * of thirty-two pixels: from x, ending there (2) or in the middle of it (1).
 * It is seen as much as gold_seen says, of 16; 0, and there is none. */
typedef struct { short x, y; u8 at; const char *say; const Font *f; } Gold;
void gold_say(const Gold *g, int n, u16 page, u16 ink);
void gold_seen(int level);
/* The bell, from a picture of it (BELL_SIZE a side, its corner at 0, 0)
 * over the page's colour in fb; then its middle at (x, y), swinging. */
void bell_take(const u16 *fb, u16 page);
void bell_swing(int x, int y);
void bell_none(void);
/* The light that swells with the beeps, once a second. */
void glow_begin(void);
void glow_end(void);
/* At the vertical blank, and before anything long: they are put on the
 * screen as they are that frame. And what is no longer on, taken off it now. */
void sprites_present(void);
void sprites_off(void);
/* The last night of a year's (party.c), from the n-th on, which are its own
 * tiles and colours; and how many there are then. */
#define NIGHT_AT 448                 /* of thirty-two bytes */
#define SPRITES 128                  /* that there can be */
int party_sprites(int n);

#endif
