/* calendar.h — the month, the whole screen (PLAN.md: a month with its moons
 * needs all of it, some 34x22 a day): a title, the weekdays from Monday,
 * and each day with its number, its moon (at noon), a dot for reminders
 * before noon and another for after, and today lit (CalendarPageView).
 */
#ifndef CALENDAR_H
#define CALENDAR_H

#include "render.h"

/* The month, into fb. today: the day of this month that is today, or 0.
 * morning/evening: bit d-1 for a day with reminders before/after noon.
 * cursor_mode chooses the hint in the corner. */
void cal_draw(u16 *fb, int year, int month, int today, u32 morning, u32 evening, int cursor_mode);
/* A day's square, and the cursor round it. */
Rect cal_cell(int year, int month, int day);
void cal_draw_cursor(u16 *fb, int year, int month, int day);
/* The hint in the corner, by itself. */
Rect cal_hint_rect(void);
void cal_draw_hint(u16 *fb, int cursor_mode);

extern const char *const MONTH_NAME[12];

#endif
