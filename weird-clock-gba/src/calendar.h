/* calendar.h — the month on its card, the whole screen (CalendarPageView):
 * a title between two arrows, the weekdays from Monday, and each day with
 * its number and its moon as it stands at noon; Sundays in red, today in a
 * ring, and the days that have gone by, dim (PastStyle.DIM); a dot for a
 * note, of the colour of its time, and a mark for what the sky has that
 * night (skyevents.h). Always six weeks tall, so that turning a page moves
 * nothing but the days. */
#ifndef CALENDAR_H
#define CALENDAR_H

#include "render.h"

typedef struct {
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
void cal_draw_title(u16 *fb, const Month *m);
Rect cal_weeks_rect(void);
void cal_draw_weeks(u16 *fb, const Month *m);
/* A day's square, and the day in it, with the cursor on it or not. */
Rect cal_cell(int year, int month, int day);
void cal_draw_day(u16 *fb, const Month *m, int day, int cursor);

#endif
