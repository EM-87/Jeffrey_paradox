/* placeui.h — choosing a place: the world as it is now, with its night, and
 * under it every place there is, by name, with the time in each.
 *
 *   UP / DOWN      one by one, faster and faster
 *   LEFT / RIGHT   a listful
 *   L / R          the letter before, and the next
 *   A              this one
 *   B, START       as it was
 *
 * If it is another time there than here there is a doubt, and it is asked:
 * whether the clock is to change with the place, as a traveller's does, or
 * it said the time there all along and only the place was wrong. */
#ifndef PLACEUI_H
#define PLACEUI_H

#include "place.h"
#include "render.h"

/* The map's part of the screen; the list has the rest. */
#define PU_MAP_H 94

typedef struct {
    int row, top;            /* in the order of the names; the first one shown */
    int asking, right;       /* it is being asked, and the second answer is chosen */
    unsigned dir;
    int held;
} PlaceUI;

enum { PU_NONE, PU_MOVED, PU_BACK,
       PU_CHOSEN,            /* it: the clock says the time there already */
       PU_TRAVELLED };       /* it: and the clock is to change with it */

void placeui_open(PlaceUI *u, int place);
/* The one the cursor is on. */
int placeui_place(const PlaceUI *u);
/* One frame of buttons. home: the clock's place; utc: now. */
int placeui_step(PlaceUI *u, unsigned held, unsigned hit, int home, long long utc);
/* The list, or the question (form.h, only what changes). now: the clock's
 * local time. */
void placeui_draw(u16 *fb, const PlaceUI *u, int home, u32 now);

#endif
