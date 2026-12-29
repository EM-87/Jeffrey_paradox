/* stage.h — the picture on its way to the screen.
 *
 * Mode 3: a pixel is its colour, and there is one page of it, so nothing is
 * ever drawn on the screen itself. It is composed in `back`, in the
 * external memory, what changed is noted, and at the vertical blank that,
 * and only that, is copied over. `cache` has the same picture without what
 * moves over it (a dial without its hands); `plain` is for whatever a card
 * wants to keep besides. */
#ifndef STAGE_H
#define STAGE_H

#include "../src/render.h"

extern u16 cache[SCR_W * SCR_H], back[SCR_W * SCR_H], plain[SCR_W * SCR_H];

/* The console's display on, showing the page and nothing over it. */
void stage_init(u16 page);
/* The page's colour, which is what there is behind the picture. */
void stage_page(u16 page);

/* What of `back` is to go to the screen: rectangles, and a stretch of each
 * row (the hands', the sand's). */
extern Mask to_screen;
void mark(Rect r);
void mark_all(void);
/* At the vertical blank: it goes. Faster than the beam from the top down,
 * so that a whole screen does not tear either. */
void present(void);
/* And something that a card puts there itself, the next time and once: when
 * the rest has gone. */
void stage_then(void (*put)(void));
/* Whether there is anything to go. */
int stage_waiting(void);
/* All of it off but the page's colour, which is black: with nothing to read
 * from memory for it; and on again. */
void stage_dark(int dark);

/* A face may stand aside (aside.c). Its card goes on as if it were in the
 * middle: what it keeps, in `cache` and in `plain`, is where it always was;
 * and what it draws in the picture, or on the screen, it draws in these, so
 * many pixels further along. What it marks, and what it has in to_screen, goes
 * with it. */
extern int stage_by;
#define THERE(fb) ((fb) + stage_by)
/* A whole picture of it, to where it stands. */
void stage_put(const u16 *picture, u16 page);
/* It is to stand there from now on, and there is to be nothing but it: in
 * the picture at once, and on the screen at the next vertical blank, before
 * anything else. row says what it has of each. */
void stage_stand(int by, Rect (*row)(int y), u16 page);
/* And what is beside it, which is always where it says, to go as well. */
void mark_beside(Rect r);

/* One buffer's rectangle to another. */
void stage_copy(u16 *dst, const u16 *src, Rect r);
/* All of it, moved by (dx, dy), the page's colour where nothing comes. */
void stage_shift(u16 *dst, const u16 *src, int dx, int dy, u16 page);

/* What is in `back` pushes what is on the screen out of a rectangle: in
 * from that side, slowing down as it comes, in ten frames. The rectangle
 * need not be marked. */
enum { FROM_RIGHT, FROM_LEFT, FROM_BELOW, FROM_ABOVE };
void push(Rect r, int from);

/* The whole picture moved, or turned, by the hardware, for nothing: moved
 * by (dx, dy) pixels; turned by an angle (65536 a turn, clockwise) about a
 * point, in half pixels. */
void picture_still(void);
void picture_moved(int dx, int dy);
void picture_turned(u16 angle, int cx2, int cy2);

#endif
