/* words.h — what the clock says, in the app's two languages, and small
 * formatting: there is no printf on the console. Everything here writes at p
 * and returns where it ends; none of it closes the string but the fmt_ ones.
 *
 * Both languages are side by side where a thing is said, with T(), and a
 * table of names has a row for each. */
#ifndef WORDS_H
#define WORDS_H

#include "civil.h"

enum { SPANISH, ENGLISH, LANGUAGES };
/* Which of them it speaks, and whether the hours are out of twelve, with
 * which half of the day it is, and not out of twenty-four; from the save
 * (gba/faces.c, apply_look). */
extern int lang, hours12;
#define T(es, en) (lang ? (en) : (es))

extern const char *const DAY_3[LANGUAGES][7];       /* "dom" .. "sáb", Sunday first */
extern const char *const DAY_NAMES[LANGUAGES][7];   /* "domingo" */
extern const char *const MONTH_3[LANGUAGES][12];    /* "ene" */
extern const char *const MONTH_NAMES[LANGUAGES][12];
extern const char *const DAY_LETTER[LANGUAGES][7];  /* "L" .. "D", Monday first */

char *w_str(char *p, const char *s);
char *w_num(char *p, int v);             /* any whole number, with its sign */
char *w_2(char *p, int v);               /* two figures */
/* A time of day: "07:30", or "7:30 am"; and without which half of the day,
 * for what says that some other way. */
char *w_hour(char *p, int minute_of_day);
char *w_figures(char *p, int minute_of_day);
#define HALF_OF(minute) ((minute) < 720 ? "am" : "pm")

void fmt_date(char *buf, const DateTime *t);              /* "sáb 26 dic" */
void fmt_day(char *buf, int y, int m, int d, int weekday);/* the same, or "26 dic" */
char *w_date(char *p, int wday, int month, int day);       /* of the day of the week given, or, less than 0, of none */
char *w_year(char *p, int year);                          /* as civil.h's history has it: "1582", "44 a. C." */
/* How long until something: "dentro de 7 h 40 min", "dentro de 3 días"; or,
 * where there is no room for that, "en 7 h 40 min". */
char *w_in(char *p, u32 secs, int brief);
/* The bit of a day (Alarm.days, Sunday the first) of a column that starts
 * on Monday. */
static inline int day_bit(int col) { return (col + 1) % 7; }

int str_same(const char *a, const char *b);
/* a takes b's; whether that changed it. */
int str_take(char *a, const char *b);

#endif
