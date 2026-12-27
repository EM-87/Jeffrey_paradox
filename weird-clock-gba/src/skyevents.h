/* skyevents.h — what there is to see in the sky on a day (SkyEvents.kt):
 * the eclipses the app has written down, the showers of meteors, which come
 * back every year on their night, and the nights Mars, Jupiter and Saturn
 * are opposite the sun. Days are since 2000-01-01, as in civil.h. */
#ifndef SKYEVENTS_H
#define SKYEVENTS_H

enum { SKY_NOTHING, SKY_SUN_ECLIPSE, SKY_MOON_ECLIPSE, SKY_METEORS, SKY_OPPOSITION };

/* The first of what a day has, in that order. */
int sky_event(int day);

/* In words: "Gemínidas, máximo esta noche"; "" for nothing. buf: 48. */
void fmt_sky(char *buf, int day);

#define SHOWERS 8
/* Which shower falls on a date, or -1. */
int sky_shower(int month, int day_of_month);
/* Which planet is opposite the sun that day: 0 Mars, 1 Jupiter, 2 Saturn;
 * or -1. From a table worked out beforehand (tools/gen_sky.c): on the
 * console it would be thirty-two solar systems a month. */
int sky_opposed(int day);

#endif
