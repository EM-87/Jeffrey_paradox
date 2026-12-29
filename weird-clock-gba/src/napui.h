/* napui.h — the card that puts the console to sleep: what rings next, and
 * what will become of it.
 *
 * Asleep the console spends next to nothing, and nothing in it goes on: it
 * is the cartridge that has to wake it, and hardly any does (gba/power.h).
 * With one that does there is nothing to choose. Without, and something to
 * ring, there is: asleep, and it will not ring; or awake with the screen
 * dark, and it will. Asleep is what was asked for, and what is offered: with
 * the hour that is not going to ring put out, for it to be seen. */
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

/* The rest is known: asleep is chosen, if the time goes on without the
 * console. */
void nap_open(Nap *n);
/* And for when nobody is there to choose: whether nothing is lost by it. */
int nap_safe(const Nap *n);
/* Whether there is anything to choose. */
int nap_choice(const Nap *n);
int nap_step(Nap *n, unsigned hit);
void nap_draw(u16 *fb, const Nap *n, u32 now);

#endif
