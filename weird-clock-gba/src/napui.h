/* napui.h — the card that puts the console to sleep: what rings next, and
 * what will become of it.
 *
 * Asleep the console spends next to nothing, and nothing in it goes on: it
 * is the cartridge's clock that has to wake it, down a wire that most
 * cartridges do not have (gba/power.h). With it there is nothing to choose.
 * Without it, and something to ring, there is: awake with the screen dark,
 * and it rings; or asleep, and it does not. The first is the one offered. */
#ifndef NAPUI_H
#define NAPUI_H

#include "render.h"

typedef struct {
    int wakes;               /* the cartridge can wake the console */
    int clock;               /* and has a clock at all: without it the time would stop */
    u32 at;                  /* what rings next, local seconds, or NEVER (alarm.h) */
    const char *what;        /* its name */
    int deep;                /* chosen: asleep, or only dark */
} Nap;

enum { NAP_NONE, NAP_MOVED, NAP_GO, NAP_BACK };

/* The rest is known: the one of the two that loses nothing is chosen. */
void nap_open(Nap *n);
/* Whether there is anything to choose. */
int nap_choice(const Nap *n);
int nap_step(Nap *n, unsigned hit);
void nap_draw(u16 *fb, const Nap *n, u32 now);

#endif
