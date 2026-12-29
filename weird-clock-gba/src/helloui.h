/* helloui.h — the first time the clock is switched on, with nothing kept: its
 * name, its dial, and on either side of it the two languages it speaks.
 *
 *   LEFT / RIGHT, L / R    that one
 *   UP / DOWN              the other
 *   A, START               this one
 *
 * All it says is in the one that is chosen (words.h, lang). */
#ifndef HELLOUI_H
#define HELLOUI_H

#include "types.h"

enum { HE_NONE, HE_OTHER, HE_CHOSEN };
int hello_step(unsigned hit);
/* Where the list of places is opened, for who speaks it. */
int hello_place(void);
/* All but the dial, which is the card's (screens.h): only what changes
 * (form.h). */
void hello_draw(u16 *fb);

#endif
