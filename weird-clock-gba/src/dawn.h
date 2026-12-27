/* dawn.h — the day breaking on the screen, for an alarm to wake up to
 * (GentleWake.kt).
 *
 * The phone brings its screen up little by little once the alarm has gone
 * off. The light behind this one is not a program's to turn up or down, and
 * what it gives is what is drawn on it: so it is a sky, from a black one to
 * broad daylight, with the sun going up it. And as the cartridge can call
 * the console early, it is over by the time the alarm goes off. */
#ifndef DAWN_H
#define DAWN_H

#include "chrono.h"
#include "render.h"

/* How long it takes, minutes, by what an alarm has chosen (alarm.h); 0,
 * there is none. */
#define DAWNS 5
int dawn_minutes(int choice);
/* How light it is, of DAYLIGHT, so long after it began, of all it takes:
 * slowly at first (GentleWake.brightness), for it is somebody asleep who has
 * it before them. */
#define DAYLIGHT 1024
int dawn_light(ms_t gone, ms_t of);
/* The sky, all of the screen. By day the sun is where a bell hangs, and is
 * of this colour. */
#define DAWN_SUN_Y 28
#define DAWN_SUN HEX(0xFFFDF2)
void dawn_sky(u16 *fb, int light);
/* What is written on it: hardly there at first, then white, and by day the
 * dark of the night that was; and what is said under that. */
u16 dawn_ink(int light);
u16 dawn_less(int light);

#endif
