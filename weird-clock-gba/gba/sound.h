/* sound.h — what is heard: the mixer (src/mix.h) fed to the console's
 * converter, and its square wave; and what rings, over and over until it is
 * stopped.
 *
 * It runs by itself, on an interrupt each 7.8 milliseconds, while there is
 * anything to hear, and is stopped when there is not: a tick a second costs
 * nothing between one and the next. What has to sound at an exact moment is
 * asked for by cycles() (frame.h), some way ahead, and does whatever the
 * program is drawing by then. */
#ifndef SOUND_H
#define SOUND_H

#include "../src/bells.h"
#include "../src/chrono.h"
#include "../src/mix.h"
#include "../src/song.h"
#include "../src/types.h"

void sound_init(void);
void sound_off(void);                /* all of it, there and then: before the console stops */
void sound_on(void);
/* Nothing is to sound for a while: if nothing has for a second, the hardware
 * is switched off until something does. */
void sound_idle(void);

/* From being asked for to being heard, cycles: what is for sooner is late. */
#define SOUND_LAG (272 * 1024)
#define LOUD 256                     /* a sound as it is */
void sound_at(int what, int vol, u32 at, int times, int every);     /* every: ms */
void sound_now(int what, int vol);
/* Something made of parts (bells.h), and when it is over. */
u32 sound_ring(const Ring *r, int n, int vol, u32 at);
/* The ball of the last night of a year (newyear.h): how it begins, so many
 * turns and how it ends, each from the very sample the last one stops at.
 * at: when all of it began, or would have, if it is taken up at a turn. */
void sound_roll(u32 at, int turn);
/* The planets (song.h, organ.h): this, until something else is asked of
 * them; for so long yet, ms; no more of it, now; and whether there is any
 * of it to be heard. */
void sound_sing(const Part *p);
void sound_sung(int ms);
/* So many glasses, one after another; and where the church is that all of it
 * sounds in, ECHO_ROOM of it, until sound_unsung. */
void sound_glasses(int n, int minor, int ms, int loud);
void sound_church(short *room);
void sound_unsung(void);
int sound_singing(void);
void sound_hush(void);               /* everything dies away */
int sound_busy(void);                /* there is something to hear yet */

/* An alarm's sound (alarm.h, SOUND_*), again and again for so long at most:
 * a minute for the countdown, three for an alarm. Rising, it begins at a
 * seventh of its loudness and gets to all of it in a minute. */
void alarm_start(int sound, ms_t now, ms_t ms, int rising);
void alarm_stop(void);
/* Every frame. Whether it is still sounding. */
int alarm_update(ms_t now);

/* The interrupt's (frame.c): first what cannot wait, and then the next lot. */
void sound_turned(void);
void sound_mix(void);

#endif
