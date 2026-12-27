/* frame.h — a frame at a time: asleep until the vertical blank, and what is
 * done in it whatever the program is doing: the buttons, and the picture
 * dissolving into the page. */
#ifndef FRAME_H
#define FRAME_H

#include "../src/types.h"

void frame_init(void);
/* The processor stops until the next vertical blank begins. Most of what a
 * clock does is this. */
void frame_wait(void);
/* How many have gone by, since the start; and since this was last asked, 8
 * at most, 1 at least: what moves by the frame moves for all of them. */
u32 frame_count(void);
int frames_gone(void);
/* As if none had, after something long. */
void frames_forget(void);
/* Cycles since the start, 2^24 a second: round every 256 s. */
u32 cycles(void);

/* The buttons (keys.h) as they are, those pressed since this was last
 * asked, however short the press or long the drawing, and those let go. */
void keys_read(unsigned *held, unsigned *hit, unsigned *released);
/* What is down now counts as already seen. */
void keys_forget(void);

/* The veil. The blending unit mixes the picture with the colour behind it
 * (the first of the palette, which is the page's), a step each frame, by
 * the interrupt: a card dissolves while the next is being drawn. */
void veil_set(int level);        /* at once: 16 the picture, 0 the page alone */
void veil_drop(void);            /* it goes, in 6 frames */
void veil_lift(void);            /* it comes, in 8 */
void veil_wait(void);            /* until it has */
/* Whether the blending unit is the veil's now, or free. */
int veil_busy(void);

#endif
