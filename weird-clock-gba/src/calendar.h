/* calendar.h — the month on its card, the whole screen (CalendarPageView):
 * a title between two arrows, the weekdays from Monday, and each day;
 * Sundays in red, today in a ring, and the days that have gone by, dim
 * (PastStyle.DIM); a dot for a note, of the colour of its time. Always six
 * weeks tall, so that turning a page moves nothing but the days.
 *
 * Each face has its own (gba/agenda.c). The one with a sky has every day's
 * moon as it stands at noon under its number, and a mark for what there is
 * to be seen that night (skyevents.h). The digits' is its numbers and
 * nothing else, as large as they can be. The sundial's is cut in the stone
 * of its plate, in Latin and in Roman numerals (latin.h), with the moon,
 * for they counted by it, and with none of what they could not foretell. And
 * the Moon's own is not of months: lunation.h. */
#ifndef CALENDAR_H
#define CALENDAR_H

#include "render.h"

enum { CAL_SKY, CAL_PLAIN, CAL_LATIN };
typedef struct {
    int kind;
    int south;               /* the moons as they are seen from there */
    int year, month;
    int today;               /* the day of it that is today, or 0 */
    int past;                /* how many of its days have gone by */
    u32 morning, evening, whole;     /* bit d-1: a note with an hour before noon, or after; or with none */
} Month;

/* The page, the card, and the month on it. */
void cal_draw(u16 *fb, const Month *m);
/* Its two parts, for turning the page: the title, and the weeks, which are
 * what slides. Each fills its own rectangle. */
Rect cal_title_rect(void);
/* on: the day the cursor is on, or 0: in Latin, what they called it. */
void cal_draw_title(u16 *fb, const Month *m, int on);
Rect cal_weeks_rect(void);
void cal_draw_weeks(u16 *fb, const Month *m);
/* A day's square, and the day in it, with the cursor on it or not. */
Rect cal_cell(int year, int month, int day);
void cal_draw_day(u16 *fb, const Month *m, int day, int cursor);
/* What the days are on, of each kind. */
u16 cal_card(int kind);

#endif
