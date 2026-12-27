/* words.h — the clock's Spanish, and small formatting: there is no printf
 * on the console. Everything here writes at p and returns where it ends;
 * none of it closes the string but the fmt_ ones. */
#ifndef WORDS_H
#define WORDS_H

#include "civil.h"

extern const char *const DAY_3[7];       /* "dom" .. "sáb", Sunday first */
extern const char *const DAY_NAMES[7];   /* "domingo" */
extern const char *const MONTH_3[12];    /* "ene" */
extern const char *const MONTH_NAMES[12];
extern const char *const DAY_LETTER[7];  /* "L" .. "D", Monday first */

char *w_str(char *p, const char *s);
char *w_num(char *p, int v);             /* any whole number, with its sign */
char *w_2(char *p, int v);               /* two figures */
char *w_hhmm(char *p, int minute_of_day);

void fmt_hhmm(char *buf, int hour, int min);              /* "07:30" */
void fmt_date(char *buf, const DateTime *t);              /* "sáb 26 dic" */
void fmt_day(char *buf, int y, int m, int d, int weekday);/* the same, or "26 dic" */
/* How long until something: "dentro de 7 h 40 min", "dentro de 3 días". */
char *w_in(char *p, u32 secs);
/* The bit of a day (Alarm.days, Sunday the first) of a column that starts
 * on Monday. */
static inline int day_bit(int col) { return (col + 1) % 7; }

int str_same(const char *a, const char *b);
/* a takes b's; whether that changed it. */
int str_take(char *a, const char *b);

#endif
