/* civil.h — dates and times in the proleptic Gregorian calendar.
 *
 * The clock keeps one number, the seconds since 2000-01-01 00:00:00 local
 * time, in 32 unsigned bits: that covers 2000..2136, and the cartridge's
 * RTC only knows 2000..2099. Everything the screen shows is worked out from
 * it. Integer only: the GBA has no FPU.
 */
#ifndef CIVIL_H
#define CIVIL_H

#include "types.h"

typedef struct {
    int year, month, day;        /* month 1..12, day 1..31 */
    int hour, min, sec;
    int wday;                    /* 0 = Sunday; filled in by civil_from_secs */
} DateTime;

#define CIVIL_MIN_YEAR 2000
#define CIVIL_MAX_YEAR 2099      /* the RTC's range */

int civil_is_leap(int year);
int civil_days_in_month(int year, int month);
/* Days since 2000-01-01 and back. */
int civil_days(int year, int month, int day);
void civil_from_days(int days, int *year, int *month, int *day);
/* The date people went by then: the Julian one until the 4th of October of
 * 1582, the day after which was the 15th; and the years as astronomers count
 * them, nought being 1 BC. */
void history_from_days(int days, int *year, int *month, int *day);
/* 0 = Sunday. */
int civil_weekday(int days);

u32 civil_to_secs(const DateTime *t);
void civil_from_secs(u32 secs, DateTime *t);
/* Year, month, day, hour, minute and second all in range. */
int civil_valid(const DateTime *t);

/* Moves by whole months, keeping the day if the month has it and the last
 * day of the month if it has not (31 January + 1 month = 28/29 February),
 * and keeping the time of day. A move that would leave
 * CIVIL_MIN_YEAR..CIVIL_MAX_YEAR does not happen. */
u32 civil_add_months(u32 secs, int months);

/* Packed BCD, as the RTC speaks it. */
int civil_from_bcd(int b);
int civil_to_bcd(int v);

#endif
