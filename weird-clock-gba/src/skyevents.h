/* skyevents.h — what there is to see in the sky on a day (SkyEvents.kt):
 * the eclipses, of which the app has five years written down and here there
 * is a century; the showers of meteors, which come back every year on their
 * night; and the nights Mars, Jupiter and Saturn are opposite the sun. Days
 * are since 2000-01-01, as in civil.h. */
#ifndef SKYEVENTS_H
#define SKYEVENTS_H

#include "place.h"

enum { SKY_NOTHING, SKY_SUN_ECLIPSE, SKY_MOON_ECLIPSE, SKY_METEORS, SKY_OPPOSITION };

/* Where those days are: an eclipse is at the same time all over the world, so
 * it may be of the day before in one place, or the next. None, Greenwich. */
void sky_from(const Place *home);

/* How much of an eclipse there is. The Sun's may be of a ring, or of a ring
 * in one place and total in another; and the Moon's of the shadow's dusk
 * alone. */
enum { EC_TOTAL, EC_RING, EC_PARTIAL, EC_BOTH, EC_DUSK = EC_BOTH, EC_GRADES };
/* The Moon's first that is at its greatest from a time on, seconds of UTC
 * since 2000, and how much of it there is; or -1. */
int moon_eclipse(long long from, long long *at);

/* The first of what a day has, in that order. */
int sky_event(int day);

/* In words: "Gemínidas, máximo esta noche"; "" for nothing. buf: 48. Of the
 * Moon's eclipses, at what time. */
void fmt_sky(char *buf, int day);
/* The same in two short lines, for that day or for another it is told of on:
 * "Gemínidas", "esta noche"; "Eclipse de sol", "anular, 6 feb". Each: 32. */
void fmt_sky_two(char *what, char *when, int day, int tonight);
/* The first day from one on that has anything, within half a year; or -1. */
int sky_next(int day);

#define SHOWERS 8
/* Which shower falls on a date, or -1. */
int sky_shower(int month, int day_of_month);
/* Which planet is opposite the sun that day: 0 Mars, 1 Jupiter, 2 Saturn;
 * or -1. From a table worked out beforehand (tools/gen_sky.c): on the
 * console it would be thirty-two solar systems a month. */
int sky_opposed(int day);

#endif
