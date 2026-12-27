/* bells.h — what the clock strikes, and when (Bells.kt), and what each of
 * the alarms' sounds is made of (ChimePlayer.kt). */
#ifndef BELLS_H
#define BELLS_H

#include "types.h"

/* The same thing, so many times, every so many ms, from `at`. */
typedef struct { u8 what, times; u16 at, every; } Ring;
#define RINGS 2

/* What is struck at that time of day: `chimes` how much of the hour is
 * marked and `bell` with what (save.h, CHIME_* and BELL_*). How many parts
 * it has, or 0: nothing. */
int bells_peal(int bell, int chimes, int hour, int minute, Ring out[RINGS]);
/* One go of an alarm's sound (alarm.h, SOUND_*), and how long until the
 * next, ms: the pause is part of it. */
int bells_alarm(int sound, Ring out[RINGS], int *again);
/* How long it all takes, ms. */
int bells_ms(const Ring *r, int n);

#endif
